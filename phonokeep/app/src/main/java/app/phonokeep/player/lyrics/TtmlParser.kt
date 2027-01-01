package app.phonokeep.player.lyrics

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong

/**
 * Parses TTML lyric files (the word-by-word format that many `.ttml` lyric
 * files use). Pure Kotlin over the platform XML parser, so it is unit tested
 * on the JVM.
 *
 * Each `<p>` element becomes a line: `begin` and `end` give its times,
 * `ttm:agent` names the singer (duet layout) and `ttm:role="x-bg"` marks
 * background vocals. Timed `<span>` elements inside a line become
 * [LyricWord]s. A background `<span ttm:role="x-bg">` inside a line becomes
 * its own background line. Clock times (`hh:mm:ss.mmm`, `mm:ss.mmm`,
 * `ss.mmm`) and offset times (`1.5s`, `1250ms`, `1.5m`, `1h`) are read.
 *
 * Translated lines are kept as [LyricTranslation]s: inline
 * `<span ttm:role="x-translation" xml:lang="...">` (or a plain `<translation>`
 * element) inside a line, and an Apple `iTunesMetadata` block with
 * `<translations><translation xml:lang="..."><text for="L1">` linked to the
 * line's `itunes:key`. Other `x-` roles (a romanised reading, `x-roman`) are not
 * sung text and are left out of the line.
 */
object TtmlParser {
    private val spaces = Regex("""\s+""")
    private const val LAST_WORD_MS = 1_000L

    /** True when [raw] looks like a TTML document. */
    fun looksLikeTtml(raw: String): Boolean {
        val text = raw.trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase(Locale.ROOT)
        if (!text.startsWith("<")) return false
        val head = text.take(800)
        return "<tt" in head && (text.startsWith("<?xml") || text.startsWith("<tt"))
    }

    /** The parsed lyrics, or null when [raw] is not valid TTML or has no text. */
    fun parse(raw: String): Lyrics? {
        val text = raw.trim('\uFEFF').trim()
        if (text.isEmpty()) return null
        val document = runCatching {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            factory.isExpandEntityReferences = false
            factory.newDocumentBuilder().parse(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        }.getOrNull() ?: return null
        val root = document.documentElement ?: return null
        if (localName(root) != "tt") return null

        val paragraphs = mutableListOf<Element>()
        collect(root, "p", paragraphs)
        val headTranslations = readHeadTranslations(root)
        val lines = mutableListOf<LyricLine>()
        for (paragraph in paragraphs) appendParagraph(paragraph, headTranslations, lines)
        val kept = lines.filter { it.text.isNotBlank() }
        if (kept.isEmpty()) return null
        val sorted = kept.sortedBy { it.timeMs ?: Long.MAX_VALUE }
        return Lyrics(
            lines = sorted,
            synced = sorted.any { it.timeMs != null },
            wordSynced = sorted.any { it.words.isNotEmpty() },
            agents = sorted.mapNotNull { it.agent }.distinct(),
        )
    }

    /**
     * A TTML time value in milliseconds, or null when it cannot be read. Clock
     * values (`hh:mm:ss.mmm`, `mm:ss.mmm`, `ss.mmm`, with a dot or comma) and
     * offset values (`1250ms`, `1.5s`, `1.5m`, `1h`) are accepted.
     */
    fun parseTime(value: String): Long? {
        val text = value.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return null
        val millis: Double = if (':' in text) {
            val parts = text.split(':')
            if (parts.size !in 2..3) return null
            val seconds = parts.last().replace(',', '.').toDoubleOrNull() ?: return null
            val minutes = parts[parts.size - 2].toLongOrNull() ?: return null
            val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
            if (seconds < 0 || minutes < 0 || hours < 0) return null
            (hours * 3600 + minutes * 60) * 1000.0 + seconds * 1000.0
        } else {
            when {
                text.endsWith("ms") -> text.dropLast(2).trim().toDoubleOrNull()
                text.endsWith("s") -> text.dropLast(1).trim().toDoubleOrNull()?.times(1000.0)
                text.endsWith("m") -> text.dropLast(1).trim().toDoubleOrNull()?.times(60_000.0)
                text.endsWith("h") -> text.dropLast(1).trim().toDoubleOrNull()?.times(3_600_000.0)
                else -> text.toDoubleOrNull()?.times(1000.0)
            } ?: return null
        }
        if (millis < 0 || millis.isNaN() || millis.isInfinite()) return null
        return millis.roundToLong()
    }

    /** Formats milliseconds as a TTML clock time, `hh:mm:ss.mmm`. */
    fun formatTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe / 60_000L) % 60L
        val seconds = (safe / 1000L) % 60L
        val millis = safe % 1000L
        return String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    }

    // --- Internals ---------------------------------------------------------------

    private data class Piece(val text: String, val startMs: Long?, val endMs: Long?)

    private data class Draft(var text: String, val startMs: Long, val endMs: Long?)

    /**
     * Translations from an Apple `iTunesMetadata` block, by the `itunes:key` of
     * their line: `<translations><translation xml:lang="..."><text for="L1">`.
     */
    private fun readHeadTranslations(root: Element): Map<String, List<LyricTranslation>> {
        val metadata = mutableListOf<Element>()
        collect(root, "itunesmetadata", metadata)
        if (metadata.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, MutableList<LyricTranslation>>()
        for (block in metadata) {
            val translated = mutableListOf<Element>()
            collect(block, "translation", translated)
            for (translation in translated) {
                val lang = attribute(translation, "lang")?.trim().orEmpty()
                if (lang.isEmpty()) continue
                for (text in childNodes(translation)) {
                    if (text.nodeType != Node.ELEMENT_NODE || localName(text as Element) != "text") continue
                    val key = attribute(text, "for")?.trim().orEmpty()
                    val body = normalise(text.textContent.orEmpty())
                    if (key.isNotEmpty() && body.isNotEmpty()) {
                        out.getOrPut(key) { mutableListOf() } += LyricTranslation(lang, body)
                    }
                }
            }
        }
        return out
    }

    private fun appendParagraph(
        paragraph: Element,
        headTranslations: Map<String, List<LyricTranslation>>,
        out: MutableList<LyricLine>,
    ) {
        val begin = attribute(paragraph, "begin")?.let(::parseTime)
        val end = attribute(paragraph, "end")?.let(::parseTime)
        val agent = attribute(paragraph, "agent")?.trim()?.takeIf { it.isNotEmpty() }
        val background = attribute(paragraph, "role")?.trim() == "x-bg"

        val pieces = mutableListOf<Piece>()
        val backgrounds = mutableListOf<Element>()
        val translations = mutableListOf<LyricTranslation>()
        for (node in childNodes(paragraph)) appendNode(node, pieces, backgrounds, translations)
        val text = normalise(pieces.joinToString("") { it.text })
        val key = attribute(paragraph, "key")?.trim()
        val fromHead = if (key.isNullOrEmpty()) emptyList() else headTranslations[key].orEmpty()
        if (text.isNotEmpty()) {
            out += LyricLine(
                timeMs = begin,
                text = text,
                endMs = end,
                words = buildWords(pieces, end),
                agent = agent,
                background = background,
                translations = mergeTranslations(translations, fromHead),
            )
        }

        for (bg in backgrounds) {
            val bgBegin = attribute(bg, "begin")?.let(::parseTime) ?: begin
            val bgEnd = attribute(bg, "end")?.let(::parseTime) ?: end
            val bgAgent = attribute(bg, "agent")?.trim()?.takeIf { it.isNotEmpty() } ?: agent
            val bgPieces = mutableListOf<Piece>()
            val ignored = mutableListOf<Element>()
            val bgTranslations = mutableListOf<LyricTranslation>()
            for (node in childNodes(bg)) appendNode(node, bgPieces, ignored, bgTranslations)
            val bgText = normalise(bgPieces.joinToString("") { it.text })
            if (bgText.isNotEmpty()) {
                out += LyricLine(
                    timeMs = bgBegin,
                    text = bgText,
                    endMs = bgEnd,
                    words = buildWords(bgPieces, bgEnd),
                    agent = bgAgent,
                    background = true,
                    translations = mergeTranslations(bgTranslations, emptyList()),
                )
            }
        }
    }

    private fun appendNode(
        node: Node,
        pieces: MutableList<Piece>,
        backgrounds: MutableList<Element>,
        translations: MutableList<LyricTranslation>,
    ) {
        when (node.nodeType) {
            Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> pieces += Piece(node.nodeValue.orEmpty(), null, null)
            Node.ELEMENT_NODE -> {
                val element = node as Element
                when (localName(element)) {
                    "br" -> pieces += Piece(" ", null, null)
                    "translation" -> addTranslation(element, translations)
                    "span" -> {
                        val role = attribute(element, "role")?.trim()?.lowercase(Locale.ROOT).orEmpty()
                        when {
                            role == "x-bg" -> backgrounds += element
                            role == "x-translation" -> addTranslation(element, translations)
                            // Other roles (for example x-roman, a romanised reading) are not sung text.
                            role.startsWith("x-") -> Unit
                            else -> {
                                val explicitStart = attribute(element, "begin")?.let(::parseTime)
                                val explicitEnd = attribute(element, "end")?.let(::parseTime)
                                val hasChildren = childNodes(element).any { it.nodeType == Node.ELEMENT_NODE }
                                if (hasChildren) {
                                    for (child in childNodes(element)) appendNode(child, pieces, backgrounds, translations)
                                } else if (explicitStart != null) {
                                    pieces += Piece(element.textContent.orEmpty(), explicitStart, explicitEnd)
                                } else {
                                    pieces += Piece(element.textContent.orEmpty(), null, null)
                                }
                            }
                        }
                    }
                    else -> for (child in childNodes(element)) appendNode(child, pieces, backgrounds, translations)
                }
            }
        }
    }

    /** Adds a translation element to [out] when it names its language and holds words. */
    private fun addTranslation(element: Element, out: MutableList<LyricTranslation>) {
        val lang = attribute(element, "lang")?.trim().orEmpty()
        if (lang.isEmpty()) return
        val text = normalise(element.textContent.orEmpty())
        if (text.isNotEmpty()) out += LyricTranslation(lang, text)
    }

    /** The line's translation in each language: the inline ones first, then those from the head. */
    private fun mergeTranslations(
        inline: List<LyricTranslation>,
        head: List<LyricTranslation>,
    ): List<LyricTranslation> {
        if (inline.isEmpty() && head.isEmpty()) return emptyList()
        val byLang = LinkedHashMap<String, LyricTranslation>()
        for (translation in inline + head) {
            byLang.putIfAbsent(translation.lang.lowercase(Locale.ROOT), translation)
        }
        return byLang.values.toList()
    }

    /** Builds the words of a line from its pieces. Untimed text joins the timed word next to it. */
    private fun buildWords(pieces: List<Piece>, lineEnd: Long?): List<LyricWord> {
        val drafts = mutableListOf<Draft>()
        val carry = StringBuilder()
        for (piece in pieces) {
            if (piece.startMs == null) {
                carry.append(piece.text)
            } else {
                val text = normalise(carry.toString() + piece.text)
                carry.setLength(0)
                if (text.isNotEmpty()) drafts += Draft(text, piece.startMs, piece.endMs)
            }
        }
        val tail = normalise(carry.toString())
        if (tail.isNotEmpty() && drafts.isNotEmpty()) {
            drafts[drafts.lastIndex].text = normalise(drafts.last().text + " " + tail)
        }
        return drafts.mapIndexed { index, draft ->
            val nextStart = drafts.getOrNull(index + 1)?.startMs
            val end = when {
                draft.endMs != null -> draft.endMs
                nextStart != null -> nextStart
                lineEnd != null -> lineEnd
                else -> draft.startMs + LAST_WORD_MS
            }
            LyricWord(startMs = draft.startMs, endMs = end.coerceAtLeast(draft.startMs), text = draft.text)
        }
    }

    private fun normalise(text: String): String =
        text.replace('\n', ' ').replace(spaces, " ").trim()

    private fun collect(element: Element, name: String, out: MutableList<Element>) {
        if (localName(element) == name) out += element
        for (child in childNodes(element)) {
            if (child.nodeType == Node.ELEMENT_NODE) collect(child as Element, name, out)
        }
    }

    private fun childNodes(element: Element): List<Node> {
        val nodes = element.childNodes
        return (0 until nodes.length).map { nodes.item(it) }
    }

    private fun localName(element: Element): String =
        (element.localName ?: element.nodeName.substringAfter(':')).lowercase(Locale.ROOT)

    private fun attribute(element: Element, name: String): String? {
        val attributes = element.attributes
        for (index in 0 until attributes.length) {
            val attr = attributes.item(index)
            val local = (attr.localName ?: attr.nodeName.substringAfter(':')).lowercase(Locale.ROOT)
            if (local == name.lowercase(Locale.ROOT)) return attr.nodeValue
        }
        return null
    }
}
