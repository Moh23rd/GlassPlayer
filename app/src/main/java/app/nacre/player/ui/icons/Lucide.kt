package app.nacre.player.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Nacre's one icon language: Lucide (https://lucide.dev, ISC licence) on the
 * 24 px grid, with a single 2 px stroke, round caps and round joins.
 *
 * Every in-app icon goes through this file. The [Rounded] and [Filled] names
 * mirror the Material names the screens used before, so the whole app can be
 * checked for one source and one stroke weight. No Material icon font or
 * icon pack is bundled.
 */
internal object LucideVectors {
    val arrowdown: ImageVector by lazy { lucideVector("arrow-down", listOf(
        "M12 5v14",
        "m19 12-7 7-7-7"
    )) }
    val arrowdownaz: ImageVector by lazy { lucideVector("arrow-down-a-z", listOf(
        "m3 16 4 4 4-4",
        "M7 20V4",
        "M20 8h-5",
        "M15 10V6.5a2.5 2.5 0 0 1 5 0V10",
        "M15 14h5l-5 6h5"
    )) }
    val arrowleft: ImageVector by lazy { lucideVector("arrow-left", listOf(
        "m12 19-7-7 7-7",
        "M19 12H5"
    )) }
    val arrowright: ImageVector by lazy { lucideVector("arrow-right", listOf(
        "M5 12h14",
        "m12 5 7 7-7 7"
    )) }
    val arrowup: ImageVector by lazy { lucideVector("arrow-up", listOf(
        "m5 12 7-7 7 7",
        "M12 19V5"
    )) }
    val arrowupdown: ImageVector by lazy { lucideVector("arrow-up-down", listOf(
        "m21 16-4 4-4-4",
        "M17 20V4",
        "m3 8 4-4 4 4",
        "M7 4v16"
    )) }
    val arrowupright: ImageVector by lazy { lucideVector("arrow-up-right", listOf(
        "M7 7h10v10",
        "M7 17 17 7"
    )) }
    val audiolines: ImageVector by lazy { lucideVector("audio-lines", listOf(
        "M2 10v3",
        "M6 6v11",
        "M10 3v18",
        "M14 8v7",
        "M18 5v13",
        "M22 10v3"
    )) }
    val audiowaveform: ImageVector by lazy { lucideVector("audio-waveform", listOf(
        "M2 13a2 2 0 0 0 2-2V7a2 2 0 0 1 4 0v13a2 2 0 0 0 4 0V4a2 2 0 0 1 4 0v13a2 2 0 0 0 4 0v-4a2 2 0 0 1 2-2"
    )) }
    val badgecheck: ImageVector by lazy { lucideVector("badge-check", listOf(
        "M3.85 8.62a4 4 0 0 1 4.78-4.77 4 4 0 0 1 6.74 0 4 4 0 0 1 4.78 4.78 4 4 0 0 1 0 6.74 4 4 0 0 1-4.77 4.78 4 4 0 0 1-6.75 0 4 4 0 0 1-4.78-4.77 4 4 0 0 1 0-6.76",
        "m16 9-5.5 5.5L8 12"
    )) }
    val bluetooth: ImageVector by lazy { lucideVector("bluetooth", listOf(
        "m7 7 10 10-5 5V2l5 5L7 17"
    )) }
    val bookmark: ImageVector by lazy { lucideVector("bookmark", listOf(
        "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z"
    )) }
    val bookmarkplus: ImageVector by lazy { lucideVector("bookmark-plus", listOf(
        "M12 7v6",
        "M15 10H9",
        "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z"
    )) }
    val calendardays: ImageVector by lazy { lucideVector("calendar-days", listOf(
        "M8 2v3",
        "M16 2v3",
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
        "M3 9h18",
        "M8 13h.01",
        "M12 13h.01",
        "M16 13h.01",
        "M8 17h.01",
        "M12 17h.01",
        "M16 17h.01"
    )) }
    val captions: ImageVector by lazy { lucideVector("captions", listOf(
        "M5 5H19A2 2 0 0 1 21 7V17A2 2 0 0 1 19 19H5A2 2 0 0 1 3 17V7A2 2 0 0 1 5 5Z",
        "M7 15h4m4 0h2M7 11h2m4 0h4"
    )) }
    val chartnoaxescolumn: ImageVector by lazy { lucideVector("chart-no-axes-column", listOf(
        "M5 21v-6",
        "M12 21V3",
        "M19 21V9"
    )) }
    val check: ImageVector by lazy { lucideVector("check", listOf(
        "M20 6 9 17l-5-5"
    )) }
    val chevrondown: ImageVector by lazy { lucideVector("chevron-down", listOf(
        "m6 9 6 6 6-6"
    )) }
    val chevronleft: ImageVector by lazy { lucideVector("chevron-left", listOf(
        "m15 18-6-6 6-6"
    )) }
    val chevronright: ImageVector by lazy { lucideVector("chevron-right", listOf(
        "m9 18 6-6-6-6"
    )) }
    val chevronup: ImageVector by lazy { lucideVector("chevron-up", listOf(
        "m18 15-6-6-6 6"
    )) }
    val circlealert: ImageVector by lazy { lucideVector("circle-alert", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "M12 8L12 12",
        "M12 16L12.01 16"
    )) }
    val circlecheck: ImageVector by lazy { lucideVector("circle-check", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "m16 9-5.5 5.5L8 12"
    )) }
    val circledot: ImageVector by lazy { lucideVector("circle-dot", listOf(
        "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z"
    )) }
    val circlehelp: ImageVector by lazy { lucideVector("circle-help", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "M9 9.5a3 2.5 0 0 1 6 0c0 2-2 2-3 3.5",
        "M12 17h.01"
    )) }
    val circlepause: ImageVector by lazy { lucideVector("circle-pause", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "M10 15L10 9",
        "M14 15L14 9"
    )) }
    val circleplay: ImageVector by lazy { lucideVector("circle-play", listOf(
        "M9 9.003a1 1 0 0 1 1.517-.859l4.997 2.997a1 1 0 0 1 0 1.718l-4.997 2.997A1 1 0 0 1 9 14.996z",
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z"
    )) }
    val clock: ImageVector by lazy { lucideVector("clock", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "M12 6v6l4 2"
    )) }
    val disc3: ImageVector by lazy { lucideVector("disc-3", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "M6 12c0-1.7.7-3.2 1.8-4.2",
        "M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z",
        "M18 12c0 1.7-.7 3.2-1.8 4.2"
    )) }
    val download: ImageVector by lazy { lucideVector("download", listOf(
        "M12 15V3",
        "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
        "m7 10 5 5 5-5"
    )) }
    val ear: ImageVector by lazy { lucideVector("ear", listOf(
        "M6 8.5a6.5 6.5 0 1 1 13 0c0 6-6 6-6 10a3.5 3.5 0 1 1-7 0",
        "M15 8.5a2.5 2.5 0 0 0-5 0v1a2 2 0 1 1 0 4"
    )) }
    val ellipsis: ImageVector by lazy { lucideVector("ellipsis", listOf(
        "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M18 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M4 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z"
    )) }
    val ellipsisvertical: ImageVector by lazy { lucideVector("ellipsis-vertical", listOf(
        "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M11 5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M11 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z"
    )) }
    val eyeoff: ImageVector by lazy { lucideVector("eye-off", listOf(
        "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.8 10.8 0 0 1-1.444 2.49",
        "M14.084 14.158a3 3 0 0 1-4.242-4.242",
        "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
        "m2 2 20 20"
    )) }
    val filedown: ImageVector by lazy { lucideVector("file-down", listOf(
        "M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z",
        "M14 2v5a1 1 0 0 0 1 1h5",
        "M12 18v-6",
        "m9 15 3 3 3-3"
    )) }
    val folder: ImageVector by lazy { lucideVector("folder", listOf(
        "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"
    )) }
    val folderopen: ImageVector by lazy { lucideVector("folder-open", listOf(
        "m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2"
    )) }
    val gauge: ImageVector by lazy { lucideVector("gauge", listOf(
        "m12 14 4-4",
        "M3.34 19a10 10 0 1 1 17.32 0"
    )) }
    val headphones: ImageVector by lazy { lucideVector("headphones", listOf(
        "M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3"
    )) }
    val heart: ImageVector by lazy { lucideVector("heart", listOf(
        "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5"
    )) }
    val history: ImageVector by lazy { lucideVector("history", listOf(
        "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
        "M3 3v5h5",
        "M12 7v5l4 2"
    )) }
    val house: ImageVector by lazy { lucideVector("house", listOf(
        "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
        "M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"
    )) }
    val image: ImageVector by lazy { lucideVector("image", listOf(
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
        "M7 9a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z",
        "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21"
    )) }
    val images: ImageVector by lazy { lucideVector("images", listOf(
        "m22 11-1.296-1.296a2.4 2.4 0 0 0-3.408 0L11 16",
        "M4 8a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2",
        "M12 7a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M10 2H20A2 2 0 0 1 22 4V14A2 2 0 0 1 20 16H10A2 2 0 0 1 8 14V4A2 2 0 0 1 10 2Z"
    )) }
    val info: ImageVector by lazy { lucideVector("info", listOf(
        "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z",
        "M12 16v-4",
        "M12 8h.01"
    )) }
    val iterationcw: ImageVector by lazy { lucideVector("iteration-cw", listOf(
        "M4 10a8 8 0 1 1 8 8H4",
        "m8 22-4-4 4-4"
    )) }
    val layoutgrid: ImageVector by lazy { lucideVector("layout-grid", listOf(
        "M4 3H9A1 1 0 0 1 10 4V9A1 1 0 0 1 9 10H4A1 1 0 0 1 3 9V4A1 1 0 0 1 4 3Z",
        "M15 3H20A1 1 0 0 1 21 4V9A1 1 0 0 1 20 10H15A1 1 0 0 1 14 9V4A1 1 0 0 1 15 3Z",
        "M15 14H20A1 1 0 0 1 21 15V20A1 1 0 0 1 20 21H15A1 1 0 0 1 14 20V15A1 1 0 0 1 15 14Z",
        "M4 14H9A1 1 0 0 1 10 15V20A1 1 0 0 1 9 21H4A1 1 0 0 1 3 20V15A1 1 0 0 1 4 14Z"
    )) }
    val library: ImageVector by lazy { lucideVector("library", listOf(
        "m16 6 4 14",
        "M12 6v14",
        "M8 8v12",
        "M4 4v16"
    )) }
    val lightbulb: ImageVector by lazy { lucideVector("lightbulb", listOf(
        "M15 14c.2-1 .7-1.7 1.5-2.5 1-.9 1.5-2.2 1.5-3.5A6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5",
        "M9 18h6",
        "M10 22h4"
    )) }
    val list: ImageVector by lazy { lucideVector("list", listOf(
        "M3 5h.01",
        "M3 12h.01",
        "M3 19h.01",
        "M8 5h13",
        "M8 12h13",
        "M8 19h13"
    )) }
    val listend: ImageVector by lazy { lucideVector("list-end", listOf(
        "M16 5H3",
        "M16 12H3",
        "M9 19H3",
        "m16 16-3 3 3 3",
        "M21 5v12a2 2 0 0 1-2 2h-6"
    )) }
    val listmusic: ImageVector by lazy { lucideVector("list-music", listOf(
        "M16 5H3",
        "M11 12H3",
        "M11 19H3",
        "M21 16V5",
        "M15 16a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z"
    )) }
    val listplus: ImageVector by lazy { lucideVector("list-plus", listOf(
        "M16 5H3",
        "M11 12H3",
        "M16 19H3",
        "M18 9v6",
        "M21 12h-6"
    )) }
    val listx: ImageVector by lazy { lucideVector("list-x", listOf(
        "M16 5H3",
        "M11 12H3",
        "M16 19H3",
        "m15.5 9.5 5 5",
        "m20.5 9.5-5 5"
    )) }
    val locatefixed: ImageVector by lazy { lucideVector("locate-fixed", listOf(
        "M2 12L5 12",
        "M19 12L22 12",
        "M12 2L12 5",
        "M12 19L12 22",
        "M5 12a7 7 0 1 0 14 0a7 7 0 1 0 -14 0Z",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z"
    )) }
    val menu: ImageVector by lazy { lucideVector("menu", listOf(
        "M4 5h16",
        "M4 12h16",
        "M4 19h16"
    )) }
    val micvocal: ImageVector by lazy { lucideVector("mic-vocal", listOf(
        "m11 7.601-5.994 8.19a1 1 0 0 0 .1 1.298l.817.818a1 1 0 0 0 1.314.087L15.09 12",
        "M16.5 21.174C15.5 20.5 14.372 20 13 20c-2.058 0-3.928 2.356-6 2s-2.775-3.369-1.5-4.5",
        "M11 7a5 5 0 1 0 10 0a5 5 0 1 0 -10 0Z"
    )) }
    val moon: ImageVector by lazy { lucideVector("moon", listOf(
        "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"
    )) }
    val moonstar: ImageVector by lazy { lucideVector("moon-star", listOf(
        "M18 5h4",
        "M20 3v4",
        "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"
    )) }
    val music2: ImageVector by lazy { lucideVector("music-2", listOf(
        "m19 6-5.2-3.9a.5.5 0 0 0-.8.4V18",
        "M5 18a4 4 0 1 0 8 0a4 4 0 1 0 -8 0Z"
    )) }
    val panelright: ImageVector by lazy { lucideVector("panel-right", listOf(
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
        "M15 3v18"
    )) }
    val pause: ImageVector by lazy { lucideVector("pause", listOf(
        "M15 3H18A1 1 0 0 1 19 4V20A1 1 0 0 1 18 21H15A1 1 0 0 1 14 20V4A1 1 0 0 1 15 3Z",
        "M6 3H9A1 1 0 0 1 10 4V20A1 1 0 0 1 9 21H6A1 1 0 0 1 5 20V4A1 1 0 0 1 6 3Z"
    )) }
    val pencil: ImageVector by lazy { lucideVector("pencil", listOf(
        "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
        "m15 5 4 4"
    )) }
    val play: ImageVector by lazy { lucideVector("play", listOf(
        "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z"
    )) }
    val plus: ImageVector by lazy { lucideVector("plus", listOf(
        "M5 12h14",
        "M12 5v14"
    )) }
    val radio: ImageVector by lazy { lucideVector("radio", listOf(
        "M16.247 7.761a6 6 0 0 1 0 8.478",
        "M19.075 4.933a10 10 0 0 1 0 14.134",
        "M4.925 19.067a10 10 0 0 1 0-14.134",
        "M7.753 16.239a6 6 0 0 1 0-8.478",
        "M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z"
    )) }
    val refreshcw: ImageVector by lazy { lucideVector("refresh-cw", listOf(
        "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
        "M21 3v5h-5",
        "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
        "M8 16H3v5"
    )) }
    val repeat: ImageVector by lazy { lucideVector("repeat", listOf(
        "m17 2 4 4-4 4",
        "M3 11v-1a4 4 0 0 1 4-4h14",
        "m7 22-4-4 4-4",
        "M21 13v1a4 4 0 0 1-4 4H3"
    )) }
    val repeat1: ImageVector by lazy { lucideVector("repeat-1", listOf(
        "m17 2 4 4-4 4",
        "M3 11v-1a4 4 0 0 1 4-4h14",
        "m7 22-4-4 4-4",
        "M21 13v1a4 4 0 0 1-4 4H3",
        "M11 10h1v4"
    )) }
    val rotateccw: ImageVector by lazy { lucideVector("rotate-ccw", listOf(
        "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
        "M3 3v5h5"
    )) }
    val rotatecw: ImageVector by lazy { lucideVector("rotate-cw", listOf(
        "M21 12a9 9 0 1 1-9-9c2.52 0 4.93 1 6.74 2.74L21 8",
        "M21 3v5h-5"
    )) }
    val scansearch: ImageVector by lazy { lucideVector("scan-search", listOf(
        "M3 7V5a2 2 0 0 1 2-2h2",
        "M17 3h2a2 2 0 0 1 2 2v2",
        "M21 17v2a2 2 0 0 1-2 2h-2",
        "M7 21H5a2 2 0 0 1-2-2v-2",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z",
        "m16 16-1.9-1.9"
    )) }
    val search: ImageVector by lazy { lucideVector("search", listOf(
        "m21 21-4.34-4.34",
        "M3 11a8 8 0 1 0 16 0a8 8 0 1 0 -16 0Z"
    )) }
    val settings: ImageVector by lazy { lucideVector("settings", listOf(
        "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
        "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z"
    )) }
    val shapes: ImageVector by lazy { lucideVector("shapes", listOf(
        "M8.3 10a.7.7 0 0 1-.626-1.079L11.4 3a.7.7 0 0 1 1.198-.043L16.3 8.9a.7.7 0 0 1-.572 1.1Z",
        "M4 14H9A1 1 0 0 1 10 15V20A1 1 0 0 1 9 21H4A1 1 0 0 1 3 20V15A1 1 0 0 1 4 14Z",
        "M14 17.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0Z"
    )) }
    val share2: ImageVector by lazy { lucideVector("share-2", listOf(
        "M15 5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z",
        "M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z",
        "M15 19a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z",
        "M8.59 13.51L15.42 17.49",
        "M15.41 6.51L8.59 10.49"
    )) }
    val shuffle: ImageVector by lazy { lucideVector("shuffle", listOf(
        "m18 14 4 4-4 4",
        "m18 2 4 4-4 4",
        "M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22",
        "M2 6h1.972a4 4 0 0 1 3.6 2.2",
        "M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45"
    )) }
    val skipback: ImageVector by lazy { lucideVector("skip-back", listOf(
        "M17.971 4.285A2 2 0 0 1 21 6v12a2 2 0 0 1-3.029 1.715l-9.997-5.998a2 2 0 0 1-.003-3.432z",
        "M3 20V4"
    )) }
    val skipforward: ImageVector by lazy { lucideVector("skip-forward", listOf(
        "M21 4v16",
        "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z"
    )) }
    val slidershorizontal: ImageVector by lazy { lucideVector("sliders-horizontal", listOf(
        "M10 5H3",
        "M12 19H3",
        "M14 3v4",
        "M16 17v4",
        "M21 12h-9",
        "M21 19h-5",
        "M21 5h-7",
        "M8 10v4",
        "M8 12H3"
    )) }
    val slidersvertical: ImageVector by lazy { lucideVector("sliders-vertical", listOf(
        "M10 8h4",
        "M12 21v-9",
        "M12 8V3",
        "M17 16h4",
        "M19 12V3",
        "M19 21v-5",
        "M3 14h4",
        "M5 10V3",
        "M5 21v-7"
    )) }
    val smartphone: ImageVector by lazy { lucideVector("smartphone", listOf(
        "M8 2H16A2 2 0 0 1 18 4V20A2 2 0 0 1 16 22H8A2 2 0 0 1 6 20V4A2 2 0 0 1 8 2Z",
        "M12 18h.01"
    )) }
    val sparkles: ImageVector by lazy { lucideVector("sparkles", listOf(
        "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z",
        "M20 2v4",
        "M22 4h-4",
        "M2 20a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z"
    )) }
    val speaker: ImageVector by lazy { lucideVector("speaker", listOf(
        "M6 2H18A2 2 0 0 1 20 4V20A2 2 0 0 1 18 22H6A2 2 0 0 1 4 20V4A2 2 0 0 1 6 2Z",
        "M12 6h.01",
        "M8 14a4 4 0 1 0 8 0a4 4 0 1 0 -8 0Z",
        "M12 14h.01"
    )) }
    val sun: ImageVector by lazy { lucideVector("sun", listOf(
        "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0Z",
        "M12 2v2",
        "M12 20v2",
        "m4.93 4.93 1.41 1.41",
        "m17.66 17.66 1.41 1.41",
        "M2 12h2",
        "M20 12h2",
        "m6.34 17.66-1.41 1.41",
        "m19.07 4.93-1.41 1.41"
    )) }
    val trash2: ImageVector by lazy { lucideVector("trash-2", listOf(
        "M10 11v6",
        "M14 11v6",
        "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
        "M3 6h18",
        "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"
    )) }
    val usb: ImageVector by lazy { lucideVector("usb", listOf(
        "M9 7a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M3 20a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z",
        "M4.7 19.3 19 5",
        "m21 3-3 1 2 2Z",
        "M9.26 7.68 5 12l2 5",
        "m10 14 5 2 3.5-3.5",
        "m18 12 1-1 1 1-1 1Z"
    )) }
    val userround: ImageVector by lazy { lucideVector("user-round", listOf(
        "M7 8a5 5 0 1 0 10 0a5 5 0 1 0 -10 0Z",
        "M20 21a8 8 0 0 0-16 0"
    )) }
    val x: ImageVector by lazy { lucideVector("x", listOf(
        "M18 6 6 18",
        "m6 6 12 12"
    )) }
    val heartFilled: ImageVector by lazy { lucideVector("heart-filled", listOf(
        "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5"
    ), filled = true) }
}

private fun lucideVector(name: String, paths: List<String>, filled: Boolean = false): ImageVector {
    val builder = ImageVector.Builder(
        name = "Lucide.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
    paths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}

/** Nacre's Lucide icon set, on one 24 dp grid with one 2 dp stroke. */
object Lucide {
    object Rounded {
        val Add: ImageVector get() = LucideVectors.plus
        val Album: ImageVector get() = LucideVectors.disc3
        val ArrowDownward: ImageVector get() = LucideVectors.arrowdown
        val ArrowUpward: ImageVector get() = LucideVectors.arrowup
        val AutoAwesome: ImageVector get() = LucideVectors.sparkles
        val Autorenew: ImageVector get() = LucideVectors.refreshcw
        val Bedtime: ImageVector get() = LucideVectors.moonstar
        val Bluetooth: ImageVector get() = LucideVectors.bluetooth
        val Bookmark: ImageVector get() = LucideVectors.bookmark
        val BookmarkAdd: ImageVector get() = LucideVectors.bookmarkplus
        val Category: ImageVector get() = LucideVectors.shapes
        val Check: ImageVector get() = LucideVectors.check
        val CheckCircle: ImageVector get() = LucideVectors.circlecheck
        val Close: ImageVector get() = LucideVectors.x
        val DeleteOutline: ImageVector get() = LucideVectors.trash2
        val DeleteSweep: ImageVector get() = LucideVectors.listx
        val Download: ImageVector get() = LucideVectors.download
        val Edit: ImageVector get() = LucideVectors.pencil
        val Equalizer: ImageVector get() = LucideVectors.slidershorizontal
        val ErrorOutline: ImageVector get() = LucideVectors.circlealert
        val Favorite: ImageVector get() = LucideVectors.heartFilled
        val FavoriteBorder: ImageVector get() = LucideVectors.heart
        val FileDownload: ImageVector get() = LucideVectors.filedown
        val Folder: ImageVector get() = LucideVectors.folder
        val GraphicEq: ImageVector get() = LucideVectors.audiolines
        val GridView: ImageVector get() = LucideVectors.layoutgrid
        val Headphones: ImageVector get() = LucideVectors.headphones
        val Hearing: ImageVector get() = LucideVectors.ear
        val HelpOutline: ImageVector get() = LucideVectors.circlehelp
        val History: ImageVector get() = LucideVectors.history
        val Home: ImageVector get() = LucideVectors.house
        val KeyboardArrowDown: ImageVector get() = LucideVectors.chevrondown
        val KeyboardArrowUp: ImageVector get() = LucideVectors.chevronup
        val LibraryMusic: ImageVector get() = LucideVectors.library
        val Lightbulb: ImageVector get() = LucideVectors.lightbulb
        val Loop: ImageVector get() = LucideVectors.iterationcw
        val Lyrics: ImageVector get() = LucideVectors.captions
        val MoreVert: ImageVector get() = LucideVectors.ellipsisvertical
        val MusicNote: ImageVector get() = LucideVectors.music2
        val MyLocation: ImageVector get() = LucideVectors.locatefixed
        val Pause: ImageVector get() = LucideVectors.pause
        val Person: ImageVector get() = LucideVectors.userround
        val PhoneAndroid: ImageVector get() = LucideVectors.smartphone
        val PlayArrow: ImageVector get() = LucideVectors.play
        val PlaylistAdd: ImageVector get() = LucideVectors.listplus
        val PlaylistPlay: ImageVector get() = LucideVectors.listmusic
        val QueueMusic: ImageVector get() = LucideVectors.listend
        val Radio: ImageVector get() = LucideVectors.radio
        val Repeat: ImageVector get() = LucideVectors.repeat
        val RepeatOne: ImageVector get() = LucideVectors.repeat1
        val Schedule: ImageVector get() = LucideVectors.clock
        val Search: ImageVector get() = LucideVectors.search
        val Settings: ImageVector get() = LucideVectors.settings
        val Share: ImageVector get() = LucideVectors.share2
        val Shuffle: ImageVector get() = LucideVectors.shuffle
        val SkipNext: ImageVector get() = LucideVectors.skipforward
        val SortByAlpha: ImageVector get() = LucideVectors.arrowdownaz
        val Speaker: ImageVector get() = LucideVectors.speaker
        val Speed: ImageVector get() = LucideVectors.gauge
        val Today: ImageVector get() = LucideVectors.calendardays
        val Usb: ImageVector get() = LucideVectors.usb
        val ViewList: ImageVector get() = LucideVectors.list
        val ViewSidebar: ImageVector get() = LucideVectors.panelright
        val VisibilityOff: ImageVector get() = LucideVectors.eyeoff
        val Wallpaper: ImageVector get() = LucideVectors.image
        val ArrowBack: ImageVector get() = LucideVectors.arrowleft
        val Sort: ImageVector get() = LucideVectors.arrowupdown
        val SkipPrevious: ImageVector get() = LucideVectors.skipback
        val SkipBack: ImageVector get() = LucideVectors.skipback
        val Heart: ImageVector get() = LucideVectors.heart
        val HeartFilled: ImageVector get() = LucideVectors.heart
        val ListMusic: ImageVector get() = LucideVectors.listmusic
        val ListEnd: ImageVector get() = LucideVectors.listend
        val Menu: ImageVector get() = LucideVectors.menu
        val MoreHorizontal: ImageVector get() = LucideVectors.ellipsis
        val ChevronRight: ImageVector get() = LucideVectors.chevronright
        val ChevronLeft: ImageVector get() = LucideVectors.chevronleft
        val ArrowRight: ImageVector get() = LucideVectors.arrowright
        val ArrowUpRight: ImageVector get() = LucideVectors.arrowupright
        val PlayCircle: ImageVector get() = LucideVectors.circleplay
        val PauseCircle: ImageVector get() = LucideVectors.circlepause
        val Disc: ImageVector get() = LucideVectors.disc3
        val Library: ImageVector get() = LucideVectors.library
        val Mic: ImageVector get() = LucideVectors.micvocal
        val Queue: ImageVector get() = LucideVectors.listend
        val Rewind: ImageVector get() = LucideVectors.rotateccw
        val FastForward: ImageVector get() = LucideVectors.rotatecw
        val Waveform: ImageVector get() = LucideVectors.audiowaveform
        val Bars: ImageVector get() = LucideVectors.chartnoaxescolumn
        val EqualizerBars: ImageVector get() = LucideVectors.slidersvertical
        val Sliders: ImageVector get() = LucideVectors.slidershorizontal
        val BadgeCheck: ImageVector get() = LucideVectors.badgecheck
        val CircleDot: ImageVector get() = LucideVectors.circledot
        val Info: ImageVector get() = LucideVectors.info
        val Sun: ImageVector get() = LucideVectors.sun
        val Moon: ImageVector get() = LucideVectors.moon
        val Clock: ImageVector get() = LucideVectors.clock
        val FolderOpen: ImageVector get() = LucideVectors.folderopen
        val Images: ImageVector get() = LucideVectors.images
        val ScanSearch: ImageVector get() = LucideVectors.scansearch
        val X: ImageVector get() = LucideVectors.x
    }

    object Filled {
        val Add: ImageVector get() = LucideVectors.plus
        val Album: ImageVector get() = LucideVectors.disc3
        val ArrowDownward: ImageVector get() = LucideVectors.arrowdown
        val ArrowUpward: ImageVector get() = LucideVectors.arrowup
        val AutoAwesome: ImageVector get() = LucideVectors.sparkles
        val Autorenew: ImageVector get() = LucideVectors.refreshcw
        val Bedtime: ImageVector get() = LucideVectors.moonstar
        val Bluetooth: ImageVector get() = LucideVectors.bluetooth
        val Bookmark: ImageVector get() = LucideVectors.bookmark
        val BookmarkAdd: ImageVector get() = LucideVectors.bookmarkplus
        val Category: ImageVector get() = LucideVectors.shapes
        val Check: ImageVector get() = LucideVectors.check
        val CheckCircle: ImageVector get() = LucideVectors.circlecheck
        val Close: ImageVector get() = LucideVectors.x
        val DeleteOutline: ImageVector get() = LucideVectors.trash2
        val DeleteSweep: ImageVector get() = LucideVectors.listx
        val Download: ImageVector get() = LucideVectors.download
        val Edit: ImageVector get() = LucideVectors.pencil
        val Equalizer: ImageVector get() = LucideVectors.slidershorizontal
        val ErrorOutline: ImageVector get() = LucideVectors.circlealert
        val Favorite: ImageVector get() = Rounded.Favorite
        val FavoriteBorder: ImageVector get() = LucideVectors.heart
        val FileDownload: ImageVector get() = LucideVectors.filedown
        val Folder: ImageVector get() = LucideVectors.folder
        val GraphicEq: ImageVector get() = LucideVectors.audiolines
        val GridView: ImageVector get() = LucideVectors.layoutgrid
        val Headphones: ImageVector get() = LucideVectors.headphones
        val Hearing: ImageVector get() = LucideVectors.ear
        val HelpOutline: ImageVector get() = LucideVectors.circlehelp
        val History: ImageVector get() = LucideVectors.history
        val Home: ImageVector get() = LucideVectors.house
        val KeyboardArrowDown: ImageVector get() = LucideVectors.chevrondown
        val KeyboardArrowUp: ImageVector get() = LucideVectors.chevronup
        val LibraryMusic: ImageVector get() = LucideVectors.library
        val Lightbulb: ImageVector get() = LucideVectors.lightbulb
        val Loop: ImageVector get() = LucideVectors.iterationcw
        val Lyrics: ImageVector get() = LucideVectors.captions
        val MoreVert: ImageVector get() = LucideVectors.ellipsisvertical
        val MusicNote: ImageVector get() = LucideVectors.music2
        val MyLocation: ImageVector get() = LucideVectors.locatefixed
        val Pause: ImageVector get() = LucideVectors.pause
        val Person: ImageVector get() = LucideVectors.userround
        val PhoneAndroid: ImageVector get() = LucideVectors.smartphone
        val PlayArrow: ImageVector get() = LucideVectors.play
        val PlaylistAdd: ImageVector get() = LucideVectors.listplus
        val PlaylistPlay: ImageVector get() = LucideVectors.listmusic
        val QueueMusic: ImageVector get() = LucideVectors.listend
        val Radio: ImageVector get() = LucideVectors.radio
        val Repeat: ImageVector get() = LucideVectors.repeat
        val RepeatOne: ImageVector get() = LucideVectors.repeat1
        val Schedule: ImageVector get() = LucideVectors.clock
        val Search: ImageVector get() = LucideVectors.search
        val Settings: ImageVector get() = LucideVectors.settings
        val Share: ImageVector get() = LucideVectors.share2
        val Shuffle: ImageVector get() = LucideVectors.shuffle
        val SkipNext: ImageVector get() = LucideVectors.skipforward
        val SortByAlpha: ImageVector get() = LucideVectors.arrowdownaz
        val Speaker: ImageVector get() = LucideVectors.speaker
        val Speed: ImageVector get() = LucideVectors.gauge
        val Today: ImageVector get() = LucideVectors.calendardays
        val Usb: ImageVector get() = LucideVectors.usb
        val ViewList: ImageVector get() = LucideVectors.list
        val ViewSidebar: ImageVector get() = LucideVectors.panelright
        val VisibilityOff: ImageVector get() = LucideVectors.eyeoff
        val Wallpaper: ImageVector get() = LucideVectors.image
        val ArrowBack: ImageVector get() = LucideVectors.arrowleft
        val Sort: ImageVector get() = LucideVectors.arrowupdown
        val SkipPrevious: ImageVector get() = LucideVectors.skipback
        val SkipBack: ImageVector get() = LucideVectors.skipback
    }

    object AutoMirrored {
        object Rounded {
            val ArrowBack: ImageVector get() = LucideVectors.arrowleft
            val PlaylistPlay: ImageVector get() = LucideVectors.listmusic
            val QueueMusic: ImageVector get() = LucideVectors.listend
            val Sort: ImageVector get() = LucideVectors.arrowupdown
            val ChevronRight: ImageVector get() = LucideVectors.chevronright
            val ArrowRight: ImageVector get() = LucideVectors.arrowright
            val ListMusic: ImageVector get() = LucideVectors.listmusic
            val ListEnd: ImageVector get() = LucideVectors.listend
        }
    }
}
