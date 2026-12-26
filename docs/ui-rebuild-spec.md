# Nacre UI rebuild spec: Apple Music as the model

Status: draft for build. Date: 2026-12-26. Owner: Nacre UI.
Scope: rebuild the whole UI layer of Nacre (`app/src/main/java/app/nacre/player/ui/`, about 23,000 lines in 56 files) from scratch. Keep all feature logic and every current feature.

## How to read this spec

Every claim about Apple Music carries a tag:

- **[A]** Confirmed in Apple's own material (Human Interface Guidelines, Apple Support, Apple Newsroom, WWDC sessions) or in a measured review.
- **[E]** Estimate. The value was measured from screenshots or reviews by third parties, or is an informed guess. Tune it on a real phone.
- **[O]** Our decision. Apple does not publish this, or we choose differently for Android, for GlassPlayer's features, or for the Nacre brand.

Apple does not publish exact spacing, spring constants, or many animation curves. Do not treat any number here as Apple's source value. Use the tags and tune on device.

## 1. Goal, rules, limits

### 1.1 Goal

Nacre must feel like a well-designed system music app: calm, dense with music, direct, and quiet in its chrome. Apple Music is the model for layout, hierarchy, navigation, motion, and components. GlassPlayer is a local offline player. It has more tools than Apple Music (equaliser, speed, A-B repeat, widgets, bookmarks, stats, smart playlists, and so on). The rebuild must make those tools feel native to the new design, not bolted on.

### 1.2 Hard rules

1. **Keep every feature.** Section 10 is the checklist. A build does not ship if an item there has no home.
2. **Do not copy Apple assets.** No SF Pro, no SF Symbols, no Apple icons, artwork, screenshots, strings, or code. Copy design principles only. Use the app's own fonts, `GenIcons` and `Lucide`, and our own artwork.
3. **Rebuild only the UI layer.** Do not rewrite the logic packages: `player/`, `playback/`, `library/`, `playlist/`, `lyrics/`, `settings/`, `stats/`, `mixes/`, `backup/`, `share/`, `sleep/`, `bookmarks/`, `artwork/`, `widget/` (data part), `ux/`, `system/`, `data/`, `i18n/`. Call them the same way the current UI does.
4. **One design system.** No screen defines its own colours, text sizes, shapes, or durations. All values come from the tokens in section 3.
5. **Light and dark are equal.** Every screen must work in both, with dynamic colour, AMOLED black, and artwork-derived colour.
6. **Android first.** Follow Apple's hierarchy and behaviour, but use Android patterns where the platform differs: predictive back, Material ripple off for Apple-like press fills (use pressed-fill and scale), TalkBack, 48 dp minimum touch targets, edge-to-edge with system bar insets, and Android widgets (Glance).
7. **No dead ends.** Every overlay, sheet, and detail page has one clear way back.

### 1.3 Non-goals

- No streaming catalogue, no social features, no radio shows, no Apple account, no cloud sync.
- Do not add new features in this rebuild. The only additions allowed are those needed to make existing features reachable in the new layout (for example a queue sheet header control if a control has no other home).
- Do not change the package name, app name, database, or settings keys.

## 2. Research summary: what Apple Music does

This section records the findings that drive the design. Sources are listed in section 13.

### 2.1 Shell and navigation (iOS 18–26)

- Tabs are Home, New, Radio, Library, and Search. **[A]**
- Since iOS 26 the tab bar is a floating glass pill, with Search as a separate round glass button at the trailing side. **[A]**
- A mini player sits above the tab bar as an accessory. It shows artwork, title (and artist), play/pause, and next. It is not a glass slab: it is a compact bar that joins the glass system. Tap opens Now Playing. **[A]** Swipe left or right skips tracks (iOS 26.1). **[A]**
- On scroll, the mini player moves inline with the tab bar and the tab bar shrinks to a circle. **[A]** Because Nacre has only two main tabs, we cannot shrink the same way; use the rules in section 4.3. **[O]**
- Opening Now Playing morphs the artwork out of the mini player and the tab bar slides away. **[A]** Do not put glass on scrolling content; glass belongs to the control layer only. **[A]**
- Large titles (34 pt bold) sit above the content and collapse to an inline 17 pt semibold title in a glass top bar on scroll. A profile avatar sits at the top right of Home and Library in Apple Music; in Nacre the avatar or Settings button opens Settings. **[A]** for the title, **[O]** for the avatar use.

### 2.2 Home

- Home is a vertical stack of sections, each with a large section header and a horizontal carousel of square artwork tiles (artwork above two lines of text: title and subtitle), plus a "See All" link where a full list exists. **[A]**
- Sections in Apple Music include Top Picks, Recently Played, New Releases, Made for You (Heavy Rotation, Favourites Mix, and others), Stations for You, and Replay. **[A]**
- Nacre has no store catalogue. Map the existing Home cards to this layout: Smart Mix, Daily Mix, Your Mix, 9-up mix collage, listening card (month stats, opens Stats), recently played, and the rest. **[O]**

### 2.3 Library

- Library opens as a category list: Playlists, Artists, Albums, Songs, Genres, Downloaded, and more. The list is editable (Edit Sections). On iOS 26 up to six Pins sit above the categories. Recently Added shows as a two-up artwork grid. **[A]**
- Each library sub-screen has a large title, a local search field, a sort control, and (in some lists) a filter (for example, Favourites). **[A]**
- **Albums:** two-column grid of cover, title, artist. **Artists:** list with round avatars. **Songs:** rows with about 44–48 pt artwork, 17 pt semibold title, 15 pt secondary artist/album line, duration, explicit badge (E), and a ••• button. **[A]**
- **Album page:** large cover, large title, artist as an accent-coloured link, a metadata line (year, genre, count, duration), wide Play and Shuffle buttons plus •••, numbered track rows with E badge, duration, and •••, then a recommendations carousel. iOS 26.4 adds a cover-derived full-screen colour background. **[A]**
- **Artist page:** header image, name, Play button, Top Songs, Albums, Singles & EPs, Appears On, About and Similar Artists. **[A]**
- **Playlist page:** cover, title, description, owner, Play and Shuffle, track list, Edit, Add Music, •••. **[A]**
- **Context menu** (long-press): Play Next, Play After / Add to Queue, Favourite, Suggest Less (skip in Nacre), Add to Playlist, Pin, Share, View Credits, Go to Album, Go to Artist, Delete or Remove. **[A]** Pressed row fill is about 5% black in light mode and 10% white in dark mode. **[E]**

### 2.4 Search

- A search field sits at the top. Before typing, Search shows Recently Searched and a two-column grid of Browse Categories tiles. **[A]**
- Results show Top Results first, then filter chips (for example Songs, Albums, Artists, Playlists). **[A]**
- Nacre searches the local library only. Browse categories are not applicable; use the local category shortcuts instead. **[O]**

### 2.5 Now Playing

Top to bottom on iPhone **[A]**:

1. No persistent top bar in Apple Music. A grabber sits at the top and the sheet can be pulled down. Opening comes from the mini player. (Nacre currently has a glass top bar with back, more, and so on; see 6.5 for our layout. **[O]**)
2. Large artwork, about 80–85% of screen width **[E]**, rounded corners, soft shadow that grows with playback.
3. Title (bold, single line, marquee if long **[E]**) and artist as a tappable accent link that opens the artist page.
4. A row with the favourite button and ••• at the right of the title block.
5. Scrubber: elapsed time at left, remaining time at right, no knob at rest. The capsule track swells while dragging. **[E]** for sizes; behaviour **[A]**.
6. Transport: Previous, Play/Pause, Next only. Previous restarts the current track, then goes to the previous track on the next tap; hold Previous rewinds. Hold Next fast-forwards. **[A]**
7. Bottom row: Lyrics (left), AirPlay/output (right), Playing Next/queue (far right). Shuffle and Repeat live inside Playing Next, not in the transport row. **[A]**
8. Background: always dark, tinted from the artwork. **[A]** (Nacre already derives colours from the cover; keep this.)
9. Motion: the artwork expands out of the mini player on open. On pause the artwork shrinks to about 86% and the shadow contracts. **[E]**
10. ••• menu: Share, Add to Playlist, View Credits, Create Station, Report a Concern, Share Lyrics. **[A]** Nacre adds its own tools here (see 6.6).

### 2.6 Lyrics

- Lyrics is a state of the player, not a separate page. Toggling Lyrics makes the artwork shrink to a small header at the top (with title/artist) and the lyrics fade and slide in over a blurred artwork backdrop. **[A]**
- The active line is full white and larger. Nearby lines are dimmer, smaller, and blurred in proportion to their distance from the active line. The view auto-scrolls to keep the active line near the centre. **[A]**
- Word-by-word highlight where timing exists; duet lines sit left and right; tapping a line seeks to it; long-press shares up to 150 characters of lyrics. Translating and pronunciation are available for some content. **[A]**
- No verified Back, Share, or More bar at the top of lyrics; Apple toggles back to the artwork view. Nacre needs Back, Edit, and Display controls. Use a minimal glass top bar (back, title, •••) over the lyric stage. **[O]**

### 2.7 Queue (Playing Next)

- Top: Shuffle, Repeat, and AutoPlay controls. **[A]**
- Two areas: Queue (Up Next) and Continue Playing. History is reached by swiping. **[A]**
- Drag to reorder; swipe left to remove; Clear; Add Songs to Queue; Play Next, Play After, and Add to Queue from menus. **[A]**

### 2.8 Menus, sheets, controls

- Sheets are rounded, around 34–38 pt corner radius, with a grabber, a medium detent at about 50% height, and a large detent. **[A]** for radius and detents per a measured review; **[E]** for the exact numbers.
- Buttons in content are tinted or plain; capsule controls appear in the control layer. The main call to action (Play) is a filled capsule in the accent colour.
- Lists use inset-grouped cards with a radius of about 26 pt and concentric corners: inner radius = outer radius minus padding. **[E]**
- Apple Music's accent is a pink-red. Values reported by third parties cluster around `#FA2D48`, `#FA243C`, and `#FC3C44`. **[E]** Apple does not publish the token.

### 2.9 Motion and haptics

- Apple's default springs: `smooth` response 0.5 s bounce 0; `snappy` 0.5 s bounce 0.15; `bouncy` 0.5 s bounce 0.3. Legacy default: response 0.5 s, damping 0.825. Default animation: response 0.55 s, damping 1.0. **[A]**
- Reduce Motion: replace spatial movement with cross-fades, tighten springs, drop zoom transitions, and drop the glass bounce. **[A]**
- Haptics: light or soft impact on presses, selection ticks on value changes, and do not overuse. **[A]**
- Glass (Liquid Glass): two styles, regular (blur plus luminosity) and clear (dim the backdrop when it is bright, about 35% in dark areas). Do not mix the two styles in one screen. No glass on the content layer. Glass needs specular edges and adaptive shadows. **[A]**

### 2.10 Widgets

- Apple Music widgets: Recently Played (small, medium, large), Recommendations (large), Top Charts (large, five entries), Pins (medium 4, large 6), Live Radio (large), and Ambient Music (iOS 26.4). No true Now Playing home widget and no skip, scrubber, or progress. Tapping a row plays that item. **[A]**
- Widgets use an artwork-derived tinted gradient background and 16 pt margins, with corner radius derived from the container. They reload when Now Playing changes; this reload does not count against the budget while audio is active. **[A]**
- Android limits: `updatePeriodMillis` cannot go below 30 minutes; no system-driven ProgressBar; Glance supports `LinearProgressIndicator` but it does not tick on its own; touch targets 48×48 dp; widget background radius at most 28 dp on most launchers; common sizes are 2×1, 2×2, 4×1, 4×2, 4×3, and 4×4. **[A]**

## 3. Design system: tokens

Create one package, `ui/design/`, that holds every token and has no UI imports beyond Compose foundation. Names below are final unless a build note says otherwise.

### 3.1 Typography (`NacreType`)

Apple's scale is in points on a 17 pt body. On Android, 1 pt maps to 1 sp. Keep the existing app font (no SF Pro). Set the weight of the base styles to Regular. Large titles and headers use Bold. Rows and buttons use SemiBold where Apple does. Tracking is in sp and applies to the base style.

| Token | Size / line | Weight (base → emphasized) | Tracking | Use |
|---|---|---|---|---|
| `LargeTitle` | 34 / 41 | Regular → Bold | +0.40 | Root screen titles (Home, Library, Search idle, Settings hub, Stats) |
| `Title1` | 28 / 34 | Regular → Bold | +0.38 | Album and playlist titles in headers |
| `Title2` | 22 / 28 | Regular → Bold | −0.26 | Sheet titles, Stats numbers, section headers on detail pages |
| `Title3` | 20 / 25 | Regular → SemiBold | −0.45 | Now Playing song title, artist page name, hero labels |
| `Headline` | 17 / 22 | SemiBold | −0.43 | Top bar inline title, emphasized row titles, button labels |
| `Body` | 17 / 22 | Regular → SemiBold | −0.43 | Row titles, lyric active line base, body text |
| `Callout` | 16 / 21 | Regular → SemiBold | −0.31 | Prominent secondary text, wide buttons |
| `Subhead` | 15 / 20 | Regular → SemiBold | −0.23 | Row subtitle, artwork tile title (emphasis), artist link under Now Playing title |
| `Footnote` | 13 / 18 | Regular → SemiBold | −0.08 | Artwork tile subtitle, durations, metadata line, captions under sections |
| `Caption1` | 12 / 16 | Regular → SemiBold | 0 | Badges, scrubber time labels, chip labels, tab labels |
| `Caption2` | 11 / 13 | Regular → SemiBold | +0.06 | Minimum size: E badges, widget micro labels, footnotes |

Rules:

- Letter spacing for non-Latin scripts is 0. Detect the script or use the existing locale check. **[O]**
- Use `sp` and honour font scale. Cap the large title at font scale 1.3 so it does not wrap to three lines. **[O]**
- Line height is the second number and is fixed in sp, not a multiplier. **[A]**
- Numbers that tick (scrubber, timers) use `fontFeatureSettings = "tnum"`. **[O]**
- No ALL-CAPS labels except the E badge. Section headers are title case, like Apple Music. **[A]**
- Marquee: titles that do not fit scroll slowly after 1.5 s of being focused or shown. Reduce Motion stops it. **[E]**

### 3.2 Layout and spacing (`NacreSpace`)

| Token | Value | Use |
|---|---|---|
| `screenH` | 16 dp | Default left and right margin on phones (20 dp on windows ≥ 600 dp) **[A]** |
| `xs` / `s` / `m` / `l` / `xl` / `xxl` | 4 / 8 / 12 / 16 / 24 / 32 dp | 4 dp rhythm |
| `sectionGap` | 28 dp | Between top-level sections on Home and detail pages **[O]** |
| `headerGap` | 12 dp | Section header to its content |
| `rowMin` | 52 dp | Single-line list row (two-line rows: 64 dp; Now Playing mini row: 56 dp) **[E]** for Apple, **[O]** for our sizes |
| `touch` | 48 dp | Minimum touch target; icon glyphs 22–24 dp; Apple uses 44 pt with 28 pt minimum **[A]** |
| `barHeight` | 64 dp | Glass tab pill and mini player bar; top bar 56 dp with status bar inset |
| `artRow` | 48 dp | Artwork in a song row, corner 6 dp |
| `artTile` | width of grid cell | Corner 8 dp for grid tiles, 12 dp for Now Playing and album hero **[E]** |
| `cardRadius` | 26 dp | Inset-grouped section cards and tiles with a background **[E]** |
| `sheetRadius` | 34 dp | Top corners of every sheet **[E]** |
| `buttonHeight` | 50 dp | Filled and tinted wide buttons; 44 dp for compact buttons |
| `capsule` | 50% | All pill controls, chips, buttons, scrubber track (4 dp at rest, 10 dp while dragging) |

Concentric corners: any control inside a rounded container uses `inner = outer − padding`. A 26 dp card with 12 dp padding holds artwork with a 14 dp corner. **[A]** for the rule, values **[O]**.

Grids: Albums, Playlists, and similar 2 columns (3 columns on ≥ 600 dp). Grid gap 16 dp horizontal, 20 dp vertical. Column width = (width − 2×16 − gap) / columns.

### 3.3 Colour (`NacreColors`)

Start from the current theme system (light, dark, AMOLED black, dynamic colour, presets, seed, palette from artwork). Keep it. Add a fixed semantic layer so screens never read raw theme colours.

| Semantic token | Light | Dark | Note |
|---|---|---|---|
| `bg` | `#FFFFFF` | `#000000` (AMOLED: true black) | Page background **[A]** |
| `bgGrouped` | `#F2F2F7` | `#1C1C1E` | Grouped pages: Settings, sheets, Library hub card backdrops **[A]** |
| `surface` | `#FFFFFF` | `#2C2C2E` | Rows and cards on grouped background **[A]** |
| `label` | black 100% | white 100% | Primary text **[A]** |
| `label2` | black 60% | white 60% | Secondary text, artist line, durations **[A]** |
| `label3` | black 30% | white 30% | Placeholders, disabled, chevrons **[A]** |
| `label4` | black 18% | white 16% | Hairlines, separator on cards, inactive controls **[A]** |
| `separator` | black 12% | white 15% | Row hairlines, inset from text leading **[O]** |
| `fill` | black 6% | white 10% | Pressed fill, chip background, field background **[O]** |
| `accent` | `#FA2D48` (Music Red, approximate) | same, slightly lifted `#FF3750` for contrast | Links, Play buttons, active tab, liked hearts, playing indicator **[E]** |
| `accentInk` | `#FFFFFF` | `#FFFFFF` | Text on filled accent |
| `destructive` | `#FF3B30` | `#FF453A` | Delete, Remove, Clear **[E]** |
| `glassTint` | `surface@0.80` | `surface@0.80` | Shell bars and top bars (see 3.4) |
| `stageTint` | dynamic | dynamic | Now Playing and Lyrics chrome: `White @ 0.14` over the artwork stage |

Rules:

- The default accent becomes Music Red so the first launch reads as the model. The Theme settings card keeps every existing accent and seed option; when the user picks one, `accent` follows it. **[O]**
- Liked heart, explicit badge E, and playing indicator use `accent`. The E badge is an 11 sp bold glyph in a 14×14 dp rounded square with `label3` fill and `label2` text. **[E]**
- Artwork-derived colour pages (iOS 26.4 style): Album, Playlist, Artist, and Mix detail pages pull a two-colour gradient from the cover. It fades to `bg` by 55% of the page height. Text on the tinted area uses white with a dark scrim of at least 35% if contrast is under 4.5:1. In light mode the tint is soft (opacity 0.28 on white); in dark mode it is deep (opacity 0.55 over black). Use the existing cover colour extractor. **[A]** for the pattern, values **[O]**
- Contrast: all text meets 4.5:1, large text 3:1. `label2` at 60% is allowed for text 15 sp or larger only; smaller secondary text uses `label2` merged toward `label` until it passes. Widget check: run the existing contrast helper. **[O]**
- Never use colour alone to show state. Liked also changes the heart shape; playing also shows the bars; selected tab also has the pill.

### 3.4 Glass and materials (`NacreGlass`)

One lens for the whole app. Keep the current values, which are already aligned in `NacreDesign.kt`:

| Token | Value |
|---|---|
| `Lens` | bevel 12 dp, extrusion 4 dp, strength 72, aberration 10, blur 12 dp |
| `TintAlpha` | 0.80 |
| `StageTint` | `Color.White.copy(alpha = 0.14f)` |
| Shell and top-bar chrome | `surfaceContainerLow @ 0.80` (or `bg @ 0.80` where there is no container) |
| Stage chrome (Now Playing top bar buttons, transport sides, dock) | `StageTint` with white icons |
| Panels, menus, sheets, mini player, tab pill | `halo @ 0.80` |

Rules (from Apple's glass guidance, mapped to Nacre):

1. **Two families only.** *Regular* glass (blur plus tint) for floating bars, sheets, and menus. *Clear* glass (light tint over the stage) for controls over artwork, that is, Now Playing and Lyrics chrome. A screen uses one family. **[A]**
2. **No glass on content.** Lists, grids, and cards are opaque or translucent plain colour. Glass is only for controls that float above content. **[A]**
3. **Scroll edge.** Content scrolls under glass bars. A soft fade of 24 dp (no blur on low-end devices) sits behind the top bar and above the bottom bars so text does not collide with icons. **[A]** for Apple's edge effect, **[O]** for the fade on Android.
4. **Fallback.** When the device lacks blur support, when the user turns on Reduce Transparency, or in Battery Saver, replace the lens with an opaque `surface` at 96% and keep the border hairline (`label4`). The layout must not change. Hook this to the existing glass support check. **[O]**
5. **No glass in glass.** Do not nest a glass control inside a glass bar except the clear-styled circular buttons that already sit on the Now Playing dock; those use plain `fill` circles at 12%, not a second lens.
6. **Light and dark.** Tint colour follows the theme; on the artwork stage, glass stays clear/white-tinted in both modes.
7. **Motion.** Glass does not scale, bounce, or wobble. Only its tint and content cross-fade (180 ms). Reduce Motion makes the tint change instant. **[A]**

### 3.5 Motion (`NacreMotion`)

Keep the current token names and add the Apple-style set. Every function takes `reduced: Boolean` and returns an instant or fade spec when true.

| Token | Duration / spec | Use |
|---|---|---|
| `Quick` | 140 ms, `NacreCurve.Standard` | Press feedback, tint swaps, icon toggles |
| `Short` | 200 ms, `NacreCurve.Exit` | Leaving content, fade-out of sheets and overlays |
| `Medium` | 300 ms, `NacreCurve.Enter` | Rows and sections entering, chip selection |
| `Page` | 340 ms | Tab content swap, detail push fade-through |
| `Colour` | 480 ms | Artwork-derived colour blends between tracks |
| `Spring.standard` | `spring(dampingRatio = 1.0f, stiffness = 420f)` | Default movement: chips, artwork shrink, mini player expand |
| `Spring.snappy` | `spring(dampingRatio = 0.86f, stiffness = 560f)` | Buttons pressing back, toggles, like pop |
| `Spring.bouncy` | `spring(dampingRatio = 0.72f, stiffness = 420f)` | Like button pop only, sheet settle bounce ≤ 0.15 |
| `Spring.page` | `spring(dampingRatio = 0.95f, stiffness = 380f)` | Page and artwork-open morph |
| `Press` | scale 0.96 on down over 90 ms; release uses `Spring.snappy`; pressed fill `fill` | Every tappable row, tile, and button |
| `LikePop` | scale 1 → 1.18 → 1.0 with `Spring.bouncy`; no particle effects | Like/favourite only **[E]** |
| `PlayingBars` | 220 ms per step, `NacreCurve.Linear`, 3 bars | Now Playing indicator |
| `ArtworkPaused` | scale 1.0 → 0.86 with `Spring.standard`; shadow alpha 0.32 → 0.16 | Pause/play on Now Playing **[E]** |
| `Sheet` | slide with `Spring.page`, scrim fades 0 → 0.28 over `Quick` | All sheets |
| `OverlayOpen` | shared-bounds artwork morph from mini player or row to Now Playing hero over 380 ms `Spring.page`; background fades to stage; tab bar slides down 24 dp and fades | Opening Now Playing **[A]** for the morph |
| `OverlayClose` | reverse over 280 ms; drag-to-dismiss follows the finger 1:1 and finishes by velocity (> 600 dp/s) or 30% travel | Closing Now Playing |
| `LyricsEnter` | 360 ms: artwork moves and shrinks to header (shared bounds), lines fade up with 20 ms stagger, cap 8 lines | Lyrics toggle **[A]** |
| `LyricsLine` | font size `bodyLarge ↔ titleLarge` with `Spring.standard`; colour 260 ms; blur 0 → 6 dp by distance | Active line change **[A]** |

Reduce Motion rules **[A]** for principle, **[O]** for values:

- Spatial moves become 180 ms cross-fades. No shared-bounds morph; Now Playing just fades in.
- No artwork shrink on pause. No like scale pop. Glass tint swaps instantly.
- Lyrics auto-scroll jumps without animation. Marquee and playing bars stop.
- Springs become `Spring.standard` with damping 1.0 (or tweens where no movement remains).

Haptics (§2.9) map to the existing `HapticKind` and the Haptics setting:

| Action | Haptic |
|---|---|
| Press on Play/Pause, transport, Like, tab pill | Light impact |
| Selection of chip, sort option, sheet detent snap | Selection tick |
| Long-press opens context menu | Medium impact |
| Drag reorder takes hold / drops | Light impact / Soft impact |
| Scrubber crosses a synced lyric line | Selection tick (only if lyrics are visible) |
| Error (nothing to undo) | none; use a snackbar |

## 4. Navigation model and shell

### 4.1 Destinations

Keep the three existing `AppTab` values: **Home**, **Library**, and **Search**. Order in the bar: Home, Library, then Search as the separate trailing circle. This mirrors Apple Music's pill plus Search circle. **[O]** (Apple has five tabs; ours are set by our feature set.)

- The pill holds Home and Library: icon (22 dp) above an 11 sp label, each in a 64×52 dp zone inside the 64 dp glass pill.
- Search is a 56 dp round glass button, 8 dp from the pill, with a 22 dp magnifier and a 12 dp gap. It has no label at rest; long-press shows a tooltip "Search" for accessibility.
- The active tab has a filled capsule behind icon and label in `accent @ 0.16` (light) / `accent @ 0.30` (dark) and an accent icon and label; inactive tabs use `label2`.
- Selecting the current tab again scrolls its list to the top with `Spring.standard`. **[E]** (common iOS pattern)
- Back behaviour: on a library detail page, back returns to the library list. On a root tab, back returns to the previous tab if history exists, else exits. Keep Android predictive back working; overlays intercept back first. **[O]**

### 4.2 Structure

```
AppShell
├─ Tab content (Home | Library | Search)
│   ├─ Large-title header collapsing into glass top bar
│   └─ Lazy list / grid (content draws edge-to-edge under bars)
├─ Bottom chrome (when an overlay is not open)
│   ├─ MiniPlayer (if a track is loaded)   ← 56 dp glass bar, pill radius
│   └─ Row: TabPill (two tabs) + SearchCircle
├─ Overlays (full screen, over the shell)
│   ├─ NowPlaying (with Lyrics as a state inside it)
│   ├─ Settings hub (with detail pages and info panels)
│   ├─ Stats, Recap
│   └─ DailyMix, YourMix
└─ Sheets (queue, sleep timer, speed, A-B repeat, output, bookmarks, share card,
            why song, lyrics editor, metadata editor, file info, EQ, playlist tools)
```

The existing `Overlay` enum stays. `LibraryDetail` pages stay as in-tab stacked pages, not overlays (they are part of the Library navigation stack).

### 4.3 Bottom chrome behaviour

- **Mini player** (`MiniPlayerBar`): a glass bar above the tab row, 8 dp inset from both sides, 16 dp horizontal padding, 56 dp tall, capsule. Contents: 40 dp artwork (corner 6 dp), title (15 sp semibold) over artist (13 sp `label2`), then Play/Pause and Next (44 dp targets, 20 dp glyphs). A 2 dp progress line sits on the bottom edge of the pill (`accent`, no track) and updates every second. Tap opens Now Playing. Swipe left/right skips (threshold 72 dp or 500 dp/s). Swipe up opens Now Playing. Long-press opens the context menu. When nothing is loaded, the bar is absent and the tab row keeps the same bottom inset. **[A]** for contents and swipe, **[O]** for the progress line (Android users expect progress; Apple shows it on the lock screen only).
- **Collapse on scroll:** when the user scrolls down more than 24 dp, the bottom chrome slides down by 12 dp and the bars fade to 92% over `Quick`; at rest it returns fully. Do not hide it fully: the mini player is the main way back to the player. On screens wider than 600 dp, use the existing navigation rail layout and move the mini player to the bottom of the content area as a wide bar. **[O]**
- **Now Playing open:** bottom chrome slides down 24 dp and fades out over `Quick`; content stays behind. On close, it returns after the artwork lands. **[A]** for Apple's behaviour.
- **Insets:** content lists add bottom padding = status area of chrome (tab row 64 + 12 + mini player 56 + 8 = 148 dp when a track is loaded, else 84 dp) plus the system navigation inset.
- **Keyboard:** when the keyboard is open (Search, Settings search, sheet text fields), the mini player hides and the tab row stays above the keyboard except in full-screen sheets, where the sheet handles it.

### 4.4 Sheets and overlays

- **Sheets** (`GlassSheet`): regular glass panel, 34 dp top corners, scrim 28% black, grabber 36×5 dp at top centre (`label3`), dynamic detents: medium (content height, capped at 50% of screen) and large (up to 92%). Drag on the grabber or header to move between detents; drag down from the top detent to dismiss. Back closes. Rounded corners stay while dragging. Sheets that hold text input lift above the keyboard. **[A]** for Apple behaviour, **[E]** for sizes.
- **Full-height sheets** (queue, bookmarks, lyrics editor, metadata editor, EQ) open at the large detent only, with a title row (title 17 sp semibold, Done/Close tinted 17 sp regular at right). **[O]**
- **Context menus** (`AmContextMenu`): floating glass panel with 12 dp corner radius, 12 dp vertical padding, rows 44 dp tall (icon 20 dp, label 17 sp, optional trailing check), grouped with 8 dp gaps, destructive rows in `destructive`, anchored to the pressed element (popup position provider) on long-press or on the ••• button, with a scale-from-anchor spring (`Spring.snappy`) and a 20% scrim. No nested submenus except "Add to playlist" which opens a sheet. **[A]** for content style, **[O]** for glass.
- **Snackbars / toasts:** one capsule at the bottom above the chrome, `surface @ 0.92` glass, 15 sp text, optional action in `accent`, 3.5 s. Never cover the mini player controls.

## 5. Component library

All components live in `ui/components/` and take tokens only. They replace the shared widgets in `UxComponents.kt`, `Common.kt`, `NacreDesign.kt`, `GlassSheet.kt`, `PageTopBar.kt`, `ShellBottomBar.kt`, `NowPlayingParts.kt`, and `SongControls.kt`.

| Component | Anatomy and states |
|---|---|
| `AmTopBar` | 56 dp glass bar under the status inset. Collapsed: back chevron or leading icon (44 dp target, 22 dp glyph), inline title 17 sp semibold centred with fade, optional trailing actions (22 dp glyphs in 44 dp targets). Expanded state (large-title pages): only trailing actions, transparent background. Switches from expanded to collapsed when the large title scrolls under the bar (threshold: title bottom passes bar bottom), cross-fade 180 ms. Scroll-edge fade sits behind it. |
| `AmLargeTitleHeader` | Content padding 16 dp top, 16 dp sides, 8 dp bottom. Large title in `LargeTitle` emphasized. Optional eyebrow (13 sp semibold `label2`, for example "PLAYLIST"), and optional subtitle or description (15 sp `label2`). Participates in the collapse behaviour. |
| `AmSectionHeader` | Title 22 sp bold (`Title2`) at left, optional "See All" 15 sp `accent` at right (44 dp target). 12 dp below to content. On grouped cards the header is 13 sp semibold `label2` above the card. |
| `AmArtwork` | Square artwork with corner radius passed in, clipped to shape, placeholder = tile colour from cover extractor with a music-note glyph (`label3`), 1 dp hairline `label4` in light mode, optional shadow. Cross-fades artwork changes over 260 ms. Handles rounded-corner smoothing as today (`smoothCornerDp`). |
| `AmSongRow` | Height 64 dp (single-line variant 52 dp). Leading: 48 dp artwork (corner 6 dp) or index number (17 sp `label2`, centred, 24 dp wide) on album pages, or playing-bars indicator in accent when this is the current track (bars replace the number or overlay the artwork corner with a 16 dp badge). Title 17 sp (`Headline` when current, else `Body`) single line ellipsis; second line 15 sp `label2`: artist · album (artist part tappable, opens artist); explicit badge after title. Trailing: duration 13 sp `label2` tabular (hidden on narrow Now Playing-adjacent lists if needed) and ••• 44 dp target. Liked songs show a small accent heart before the duration. States: pressed fill (`fill`), current track (accent title + bars), disabled (`label3`). Long-press and ••• open `AmContextMenu`. Swipe actions optional per the Gestures setting. |
| `AmArtworkTile` | Vertical card: `AmArtwork` square (corner 8 dp, shadow in dark mode), 8 dp gap, title 15 sp semibold (`Subhead` emphasized) up to 2 lines, subtitle 13 sp `label2` up to 1 line. Pressed: artwork scales 0.97 (`Press`). Used in carousels and grids. Optional round variant for artists (56–96 dp circle, centred text). Optional badge overlay (playing bars, pinned pin). |
| `AmCarousel` | `LazyRow` with 16 dp start padding, 12 dp gap, 8 dp end padding, content padding so the last card peeks at the right edge. Tile width 152 dp (medium) or 132 dp (compact) so about 2.2 tiles show on a 360 dp screen. Snap fling behaviour off; free scroll. |
| `AmGrid` | 2-column (3 on ≥ 600 dp) `LazyVerticalGrid` with 16 dp margins, 16 dp column gap, 20 dp row gap. |
| `AmButton` | Three kinds. **Filled**: capsule, height 50 dp, `accent` fill, `accentInk` label 17 sp semibold, optional 18 dp icon with 6 dp gap; pressed fill 10% black overlay and scale 0.97. **Tinted**: capsule, `accent @ 0.16` (light) / `0.30` (dark) fill, `accent` label. **Plain**: text-only `accent` 17 sp, 44 dp target. Disabled: 35% opacity. Wide variant fills the row with equal widths for Play + Shuffle pairs. |
| `AmIconButton` | 44 dp target, 22 dp glyph, `label` tint in content. `glass` variant: circular clear-glass on the stage with white glyph. `accent` variant: accent glyph (like, shuffle active). Toggles animate the glyph with `Spring.snappy` (`LikePop` for like). |
| `AmPlaySplit` | Detail-page header actions: wide `AmButton` Filled "Play" with play glyph and Tinted "Shuffle" with shuffle glyph, plus `AmIconButton` ••• beside them. Mini variant for artist pages (single Filled Play + •••). |
| `AmScrubber` | Track 4 dp capsule (`label4`), progress `accent` (white on the stage) capsule. No thumb at rest. On drag: track grows to 10 dp, a 14 dp white knob fades in, haptic tick when crossing a lyric line, elapsed time text switches to tabular and grows to 15 sp. Tap anywhere on the track seeks. Elapsed left, remaining right, 12 sp `label2` (white 60% on stage), tabular. |
| `AmTransport` | Three controls, equal spacing: Previous, Play/Pause, Next. Sizes 56 / 84 / 56 dp targets with 28 / 44 / 28 dp glyphs (scale up to 96 dp play on ≥ 600 dp). Play/Pause glyphs swap with a 140 ms cross-fade and 0.9 → 1.0 scale. Previous/Next show a 1.6 s circular "hold" ring; after hold 500 ms they seek (-/+10 s) repeating. On Now Playing they sit on the stage with `StageTint` circular backplates (56 dp) and white glyphs. |
| `AmChip` | Filter chip: capsule 32 dp tall, 12 dp horizontal padding, 13 sp semibold. Unselected: `fill` background, `label` text. Selected: `accent` text on `accent @ 0.16/0.30`. Checkmark optional in sort menus. |
| `AmListRow` | Generic settings and hub row: min 52 dp, 16 dp horizontal padding, label 17 sp `label` at left (optional 28 dp coloured icon tile with 8 dp gap), value 17 sp `label2` right-aligned, chevron 13 dp `label3` (or switch, or checkmark). Hairline separator inset to the label leading. Grouped in `AmGroupCard`. |
| `AmGroupCard` | Inset-grouped card: 26 dp corners, `surface` fill, 16 dp page margins, rows inside with inset separators, 10 dp section gaps, optional 13 sp `label2` group header above and footer caption below. |
| `AmSwitch` | Material 3 Switch styled to tokens: accent = `accent`, track off = `fill`, haptic selection on toggle. |
| `AmSheet` | The glass sheet frame described in 4.4. `AmSheetHeader(title, subtitle?, onClose?)`, `AmSheetGrabber`, `AmSheetActionRow` (icon + label + chevron for sheet menus). |
| `AmContextMenu` | List of `AmContextItem(label, icon, trailing?, destructive?, enabled, onClick)` in a glass popup, grouped, with optional leading header (artwork + title + artist). |
| `AmEmptyState` | Centred: 56 dp glyph in `label3`, title 17 sp semibold, message 15 sp `label2`, optional plain action. 32 dp vertical padding. |
| `AmSnackbar` | Host as described in 4.4. |
| `AmSearchField` | Height 44 dp capsule, `fill` background, 18 dp magnifier `label2`, text 17 sp `label` without placeholder float; placeholder 17 sp `label3`; clear button (16 dp circle x) when not empty. A Cancel plain button ("Cancel") appears to the right while active on root Search, and is hidden on local filter fields. |
| `AmSegmented` | Segmented capsule control (two or three segments, 36 dp tall) with glass thumb sliding with `Spring.snappy`. Used for sort direction, Stats ranges, Lyrics display options. |
| `AmSlider` | Track 4 dp (`label4`/`accent`), 12 dp knob appears on touch; height 44 dp; value label optional. Used for volume, speed fine tune, timers. |
| `AmBars` | 3-bar playing indicator, 12 dp tall, `accent` (or white on stage); pauses to half-height when playback pauses. |
| `AmProgressLine` | 2 dp line with `accent` fill for the mini player and tiles. |
| `AmMoveHandle` | Drag handle icon 20 dp `label3` for reorder rows in the queue and editors. |

Accessibility contract for every component: content description on icon-only buttons; toggle state via `Modifier.semantics`; `AmSongRow` is one node whose label reads "Title, Artist, Album, 3 minutes 20 seconds, Explicit"; minimum 48 dp target with 8 dp spacing; state changes announced ("Liked", "Paused").

## 6. Screen-by-screen spec

Screens are listed in the order they should be built. Each item names the features in brackets that the screen must host.

### 6.1 Launch: splash and setup wizard

*Existing: `SplashScreen`, SetupWizard, onboarding steps, permissions.*

- **Splash:** plain `bg` with the Nacre launcher mark (ivory disc, jade play) at 96 dp, centred, and the name in `Title3` below. The background colour blends from the app theme to `bg` over 240 ms when the first frame is ready. No glass, no spinner unless start-up takes more than 800 ms, then a 20 dp `accent` circular indicator under the name. **[O]**
- **Setup wizard:** full-screen pages on `bg`, 32 dp top inset, large title `LargeTitle`, body 17 sp `label2`, one primary `AmButton` Filled at the bottom (above the nav inset, 16 dp margins), and a plain "Skip" where the step allows it. Steps keep their current logic and order (welcome, permissions for audio and notifications, music folder picker, library scan with progress in `AmScrubber`-style bar, finish). Progress dots at top (8 dp, accent for current). **[O]**

### 6.2 Home

*Existing: HomeTab, Home cards (Smart Mix, Daily Mix, Your Mix, 9-up collage, listening card, recently played, and the rest controlled by `HomeCard` in Settings), greeting, listen-now, Stats/Recap entries.*

Layout, top to bottom:

1. `AmTopBar` expanded: at left the greeting title ("Good evening") shown as a 15 sp semibold `label2` eyebrow above `LargeTitle` "Home"; at right a 36 dp round profile/avatar button (artwork of the most played artist this month if one exists, else a gradient circle with the user's initial; opens **Settings**). **[A]** for avatar position, **[O]** for content.
2. **Hero "Listen Now" card** (replaces the current listen/continue card): full-width rounded 26 dp tile with a 4:3 artwork collage of recently played covers under a dark gradient; over it: eyebrow 13 sp semibold white 70% "PICK UP WHERE YOU LEFT OFF" (or "START LISTENING" when nothing is loaded), title `Title2` white, subtitle 15 sp white 70% (last track or song count), and a white 44 dp round play button at the bottom-right. Tap the card body plays the mix; tap the button plays. If there is no history, show the 9-up Your Mix / shuffle-all variant. **[O]**
3. **Listening card** (month stats): a 26 dp card, `surface` on `bgGrouped`-like pool; left: "Listening" 17 sp semibold + big number `Title1` (for example "1,284 minutes") + 15 sp `label2` "in December · 312 plays, 96 songs"; right: a small 64 dp circular progress ring or a mini bar chart in `accent`; chevron. Tap opens **Stats**. A second small link "Your Recap" opens **Recap** when a recap exists. Keep the exact numbers from the stats package. **[O]**
4. **Made for You**: sections for the cards the user enabled in Settings → Home:
   - **Smart Mix**: a wide 26 dp cover tile (the mix cover with the play overlay), 15 sp semibold title "Smart Mix", 13 sp `label2` description (from `HomeCard`), tap to play, ••• for options if the current card has any.
   - **Daily Mix**: same tile treatment; cover with day label; tap opens the **DailyMix** overlay/screen; play button on the cover plays it.
   - **Your Mix**: same tile; tap opens **YourMix** overlay; play button plays it.
   - **Your Mix Collage**: a 9-up 3×3 tile sized one grid cell; tap opens Your Mix.
   Present these as a horizontal carousel of 168 dp wide tall tiles when there are 2 or more enabled cards, or a single wide card when only one is enabled. Order follows the `HomeCard` order and the Settings toggle order. **[O]**
5. **Recently Played**: `AmCarousel` of `AmArtworkTile` (albums, playlists, and mixes, newest first, deduplicated as today), "See All" opens the recently played list if one exists today; if not, omit "See All".
6. **Top Picks (optional section, only if the current Home computes recommendations)**: same carousel.
7. **Explore Library**: a 2-up row of two 26 dp shortcut cards "Songs" and "Albums" (or "Playlists" if the user has none) with accent glyph and count, opening the matching Library section. **[O]**
8. End padding as in 4.3. Pull-to-refresh is not needed (local library); use a manual rescan action in the top bar overflow instead.

Motion and states: sections enter with a 20 ms stagger fade-up (max 6) on first load; Reduce Motion shows them at once. Home recomputes without a loading spinner if the cache is warm; on a cold scan show 3 skeleton tiles (shimmer disabled under Reduce Motion). Empty library: `AmEmptyState` "Your library is empty" with Filled button "Set up music folders" opening the setup wizard, plus Plain "Rescan".

### 6.3 Library hub

*Existing: LibraryScreen categories (Songs, Albums, Artists, Genres, Folders, Liked, Playlists), library totals, tools.*

Layout:

1. Expanded `AmTopBar`: `LargeTitle` "Library" at left; right: search glyph button (only on ≥ 600 dp where the Search tab is in the rail) and the Settings avatar button as on Home. **[A]** for large title, **[O]** for buttons.
2. Optional **Pinned row** (only if pins exist in the data layer today; otherwise skip): up to 6 round 64 dp shortcut icons in a horizontally scrolling row above the list (pinned playlists or albums, unpin via long-press). Pinning is already reachable from context menus; if the data layer has no pins, do not add them. **[A]** for the pattern, **[O]** for scope.
3. **Category list** as an inset-grouped `AmGroupCard` (one card, 7 rows):
   - Playlists — list glyph, accent; value "12".
   - Artists — person/mic glyph, value count.
   - Albums — disc glyph, value count.
   - Songs — note glyph, value count.
   - Genres — tag glyph, value count.
   - Folders — folder glyph, value count.
   - Liked — heart glyph, value count.
   Rows 52 dp, label 17 sp, value 17 sp `label2`, chevron. Icons are plain accent glyphs without tiles, like Apple Music's Library list. **[A]** for Apple's plain accent icons.
4. **Recently Added** below: `AmSectionHeader` "Recently Added" + "See All" (opens Songs sorted by date added), then a 2-up `AmGrid` of the first 4 albums or songs added (artwork tiles, max 2 rows). Empty state on first run hidden.
5. Bottom: a plain "Edit" action is not needed because sections are fixed. Keep any existing library tool buttons (rescan, duplicates, artist parsing) inside Settings → Library and in the top bar overflow if they are currently on the Library screen.

### 6.4 Library lists (Songs, Albums, Artists, Genres, Folders, Liked, Playlists)

All seven lists share one frame, `AmLibraryListScaffold`:

- `AmTopBar` with back and inline title (collapses from the large title). The large title is the list name (`LargeTitle`), with a count line under it (15 sp `label2`, for example "312 songs · 21 hours").
- A row under the title: `AmSearchField` (local filter, placeholder "Search Songs") and two `AmIconButton`s at right: **Sort** (arrow.up.arrow.down) and **Filter** (line.3.horizontal.decrease, only where the current list has filters).
- Active sort/filter appear as a single row of `AmChip`s under the field (for example "Title", "Favourites only"), each removable; "Clear" chip resets.
- Content, then the insets from 4.3.
- Sort opens a small glass menu (or sheet on compact) with the options the current list supports: Title, Artist, Album, Date Added, Release Date, Duration, plus Ascending/Descending. Keep the current options per list; do not add new sort keys. Sort choice is remembered per list as today.
- Multi-select is not a current feature in lists except where the current app supports row selection; keep that entry point in the top bar overflow ("Select") only if it exists today.

Per list:

| List | Layout and specifics |
|---|---|
| **Songs** | `AmSongRow` list on `bg` (not grouped cards), separators inset 80 dp (after the 48 dp art + 16 dp margin + 12 dp gap). Groups by nothing by default; if a sort produces sections (for example by artist), use 13 sp `label2` sticky-less section headers with 24 dp top padding. Tapping plays the list from that row (keep the current play-from-row behaviour and queue behaviour). ••• opens the song menu (6.10). Liked rows show the accent heart. |
| **Albums** | `AmGrid` of `AmArtworkTile` (artwork 8 dp corner, title 15 sp semibold, artist 13 sp `label2`). Tap opens Album detail. Long-press opens album context menu (Play, Shuffle, Play Next, Add to Queue, Add to Playlist, Go to Artist, Share, Pin if supported). A list-view toggle is not in Apple Music; omit it. |
| **Artists** | Rows 64 dp: 48 dp circular avatar (most-played album cover as art, or initial circle), name 17 sp `Body`, subtitle 15 sp `label2` "12 albums · 86 songs". Tap opens Artist detail; •••/long-press offers same album-style actions where available. |
| **Genres** | Rows 52 dp in an inset-grouped card (26 dp corners): genre name 17 sp, count 15 sp `label2`, chevron. Tap opens Genre detail. |
| **Folders** | Rows 52 dp: folder glyph tile 28 dp (`accent @ 0.16` background, accent glyph) + folder name 17 sp + track count 15 sp `label2` + chevron; nested folders open a list of folders and songs in the same layout. Tap opens Folder detail. |
| **Liked** | Header hero: a 132 dp gradient tile (accent to pink) with a white 56 dp heart centred, then `LargeTitle` "Liked Songs", a 15 sp `label2` count line, and `AmPlaySplit` (Play, Shuffle, •••). Below: `AmSongRow` list. Empty state: "Songs you like will appear here" with Plain "Find songs" → Songs. |
| **Playlists** | `AmGrid` of `AmArtworkTile` with 2×2 artwork collage covers (corner 8 dp) for user playlists, or a designed gradient cover for smart playlists (glyph + accent colour) and the Liked/auto playlists; title 15 sp semibold; subtitle 13 sp `label2` ("23 songs" or "Smart playlist"). Long-press menu: Play, Shuffle, Edit (smart), Rename, Delete, Share. The top bar has a "+" icon opening **New playlist** and a ••• with **New smart playlist** and any existing playlist tools (import? keep current options). |

Empty states per list use `AmEmptyState` with the existing messages where they exist, and actions that close the loop (for example Liked → "Find songs").

### 6.5 Detail pages

All detail pages share `AmDetailScaffold`: a scrollable `LazyColumn` with a collapsing top bar; a header block; then content. The header background is the artwork-derived gradient from 3.3 that fades into `bg`. The top bar starts transparent with white icons over the gradient and turns into the glass bar with `label` icons as the header scrolls away (cross-fade over the last 80 dp of the header). **[A]** for Apple's iOS 26.4 colour background, **[O]** for our exact fade.

**Album detail** *(`LibraryDetail.Album`; features: play album, shuffle, track list, per-track menu, artist link, album context menu, metadata editor entry, Go to artist/album.)*

1. Hero: 160 dp cover centred (corner 12 dp, shadow 0.35 → grows slightly on scroll parallax, max 8 dp translation), 20 dp below.
2. Title `Title1` emphasized at left (2 lines max; long titles may centre like Apple Music — use left-aligned for all detail types for consistency **[O]**), 8 dp below the hero.
3. Artist line: 20 sp `accent` link (opens Artist), 4 dp below. For compilations show "Various Artists" as plain `label2`.
4. Metadata line: 13 sp `label2`: "2024 · Pop · 12 songs, 46 minutes" with E badge if the album is explicit.
5. `AmPlaySplit` row: wide Play, wide Shuffle, ••• (44 dp) — 16 dp margins, 16 dp below metadata.
6. Track list: `AmSongRow` list with index numbers replacing artwork (current track shows `AmBars` in accent), separators inset 56 dp, disc headers "Disc 2" (`Headline`, 24 dp top padding) for multi-disc albums. Row ••• opens the song menu.
7. Footer: 13 sp `label2` centred "12 songs, 46 minutes" plus 32 dp bottom gap. (Keep any extra current sections such as album credits or bookmarks if present.)

**Artist detail** *(`LibraryDetail.Artist`; features: top songs, albums, play/shuffle, mix entry if any, search within artist if present.)*

1. Hero banner: 240 dp tall edge-to-edge artwork from the most recent album (art blurred and darkened under a gradient), artist name `LargeTitle` white at the bottom-left with 16 dp margins, 8 dp above the Play row; if no artwork, a solid gradient from the cover palette.
2. `AmPlaySplit`: Play (fills row or auto width 160 dp), Shuffle, ••• below the banner on the tinted background.
3. **Top Songs** section: up to 5 `AmSongRow`s with artwork; "See All" opens the full artist songs list if the current app has one (else show all in place). Rows show title + artist/album second line.
4. **Albums** `AmCarousel` (albums where the artist is album artist, grouped by release type if current data provides it: Albums / Singles & EPs / Appears On). If the current artist page already splits sections, keep its section titles.
5. **About** card if the current app has artist metadata, else omit. **Similar artists** if current data has it, else omit.
6. Footer links "Go to genre" if the genre exists.

**Playlist detail** *(`LibraryDetail.Playlist`; features: play, shuffle, reorder/edit, add music, rename, delete, description, cover, playlist EQ, share, song menus, multi-select if present.)*

1. Hero: 160 dp 2×2 collage cover centred (corner 12 dp).
2. Eyebrow 13 sp semibold `label2` "PLAYLIST" (uppercase here is acceptable as an Apple Music-style eyebrow; keep it small), title `Title1` emphasized, optional description 15 sp `label2` (2 lines, expand on tap), owner line 13 sp `label2` "Nacre · 23 songs, 1 hour 20 minutes".
3. `AmPlaySplit` (Play, Shuffle, •••). Menu: Edit, Add Music (opens song picker sheet), Playlist equaliser (opens existing `PlaylistEqSheet`), Rename, Change cover (if present), Share card (`ShareCardSheet`), Delete playlist.
4. Track list: `AmSongRow` with 48 dp artwork as in Apple Music playlists; long-press opens the song menu and, in Edit mode, starts drag reorder. Swipe left on a row (if the Gestures setting includes row swipe) offers Remove from Playlist (destructive) and Play Next, as the current rows do. Edit mode: top bar shows "Done", rows get `AmMoveHandle` at the trailing edge and red remove circles at the leading edge (tap → Remove, with undo snackbar); show an "Add Music" row at the end while in Edit mode. Reorder and remove call the same playlist store functions as today.
5. Empty playlist: `AmEmptyState` "No songs yet" with Filled "Add Music".

**Smart playlist detail** *(`LibraryDetail.SmartPlaylist`; features: rules summary, play/shuffle, refresh, edit rules, delete, per-track menu.)* — Same header as Playlist with a gradient smart-cover (accent based on the smart playlist colour) and eyebrow "SMART PLAYLIST". Under the metadata, a rules summary card (`AmGroupCard`, 26 dp): "Rules" 13 sp `label2` header, rule lines 15 sp `label`, and a Plain "Edit Rules" action opening the existing `SmartPlaylistEditor`. The song limit and match-all/match-any summary follow the existing wording. Below: track list. •••: Edit Rules, Refresh, Play, Shuffle, Delete. Empty state explains that no songs match the rules with Plain "Edit Rules".

**Genre detail / Folder detail** *(`LibraryDetail.Genre`, `LibraryDetail.Folder`; features: play all, shuffle, lists.)* — Genre: gradient header from the palette, eyebrow "GENRE", title, count line, `AmPlaySplit`, then albums grid for that genre (albums in the genre) and/or song list as today; if the current Genre page shows songs only, keep songs. Folder: eyebrow "FOLDER", title, path line 13 sp `label2`, `AmPlaySplit`, then sub-folder rows (as in 6.4 Folders) and `AmSongRow` list. Folder options menu keeps the existing actions (rescan folder, play, shuffle, if present).

**Liked Songs** is specified in 6.4. **Recently played** list, if the app has one, uses `AmSongRow`/`AmArtworkTile` with a simple large-title header, no gradient.

### 6.6 Search

*Existing: Search tab, local library search across songs/albums/artists/playlists/genres/folders, result filters, recent searches if present.*

- **Idle state** (empty query, field not focused): expanded `AmTopBar` with `LargeTitle` "Search". Under it the `AmSearchField` (16 dp margins). Then **Recently Searched** (if the current app stores recent searches; else omit): 52 dp rows with clock glyph, term 17 sp, and a clear x; tapping fills and searches. Then **Browse Categories**: 2-up `AmGrid` of 104 dp tall gradient cards (accent-family gradient, 22 dp bold white title bottom-left) for Songs, Albums, Artists, Playlists, Genres, Folders; tapping opens the matching Library list (or filters the query if text is already typed). **[A]** for the pattern.
- **Typing:** field moves into the glass top bar (expanded header collapses), with a Plain "Cancel" at right. Results replace the idle content with a 40 ms debounce (existing logic). While the query is short, show the local category shortcuts filtered by name matching the query.
- **Results:** ordered as today. First a **Top Results** block (max 3): best matching song, album, artist in a compact 64 dp row each with 48 dp artwork and a 13 sp `label2` eyebrow ("Song", "Album", "Artist"). Then `AmChip` row: All (selected by default), Songs, Albums, Artists, Playlists, plus Genres/Folders if results exist. Selected chip filters the list below. Counts in chip labels are not shown. Result lists: songs as `AmSongRow` (tap plays with results as queue, as today), albums/artists/playlists as compact rows or 2-up grid — use rows for mixed results, grid when a single category chip is selected. Empty: `AmEmptyState` with title "No results for \"query\"" and message "Check the spelling or try a different word."
- Keyboard: IME action is Search (shows the search key); submit hides the keyboard and keeps results. Back from an active search clears the query first, then leaves Search.

### 6.7 Now Playing

*Existing features to host: play/pause, next, previous (restart then previous, hold to seek), scrubber, artwork, title, artist link, like/favourite, queue, shuffle/repeat, speed, A-B repeat, sleep timer, bookmarks, output/device, equaliser, crossfade state, lyrics mode, share card, why-this-song, file info/details, metadata editor, add to playlist, go to album/artist, song swipe between tracks, volume, playback settings, mini player.*

The Now Playing overlay is full screen, above the shell and below system dialogs and sheets. Keep the `Overlay.NowPlaying` state and the existing `NowPlayingColours` stage logic (artwork colours, dark stage).

**Stage.** Background = the existing artwork-derived dark gradient, with the blurred artwork at 35% under a vertical scrim (black 25% top → 55% bottom) so white text always passes 4.5:1. Colours blend over `Colour` (480 ms) when the track changes. Edge-to-edge: artwork and glass reach under the system bars; the status bar icons are light. In AMOLED mode the gradient is darker but still tinted; never pure black behind the artwork area. **[A]** for the dark tinted background.

**Layout, top to bottom (portrait phone, 360×640 dp baseline):**

1. **Top bar** (over the stage, no glass slab): 56 dp below the status inset; left `NowGlassIconButton` chevron.down (closes; also swipe down anywhere on the header/artwork when not scrolled) + centred small title (13 sp semibold white 70%, "NOW PLAYING" only while idle, else nothing); right `NowGlassIconButton` ••• (opens 6.10 now-playing menu). When the source is a queue or mix, a small 13 sp white 60% subtitle under the bar can name it (optional, only if currently shown).
2. **Artwork** (`NowPlayingArtwork`): width = 82% of screen width, max 420 dp, centred, top gap 12 dp, corner 12 dp (continuous), shadow: black 40% blur 36 dp, offset y 16 dp. Tap toggles Lyrics (see 6.8) with a 140 ms double-tap guard; long-press opens the context menu (6.10.2). Swipe left = next, right = previous; drag follows the finger with 0.35 parallax and rotation-free slide, releases past 25% width or 500 dp/s, else springs back (`Spring.standard`); the incoming track's artwork slides in from the side at 25% scale with fade. **[E]** for size, **[A]** for behaviour on Apple (Apple's artwork tap behaviour is unverified; we use tap = lyrics toggle, matching current Nacre and discovered easily). Pause: artwork scales to 0.86 and shadow alpha halves (`ArtworkPaused`).
3. **Title row** (16 dp margins, top gap 24 dp): a row with the title block at left (weight 1) and two icon buttons at right. Title: `Title3` emphasized white, single line with marquee if it overflows. Artist line under it: 15 sp (`Subhead`) white 70%, tappable, followed by a 12 dp chevron.right white 50% when the artist exists (opens Artist detail via `openArtistFromOverlay`); if the artist is unknown, show "Unknown Artist" in white 50% with no chevron. Right buttons: like (heart glyph 24 dp; outline white 80% → filled accent red with `LikePop` and Light haptic; long-press nothing) and ••• (white 80%). Keep the existing favourite/like data hook.
4. **Scrubber** (16 dp margins, top gap 20 dp): `AmScrubber` on the stage. Elapsed left and remaining right, 12 sp white 60%, tabular. Dragging only swells the track and adds the knob. A small 13 sp white 60% line under the scrubber shows the current mode chips only when active: "Shuffle", "Repeat All", "Repeat One", "Speed 1.2×", "A-B", "Sleep 12:30", each with a tiny glyph, in a wrapped row; tapping a chip opens its sheet/toggles off with a snackbar. This replaces the old always-visible badges and keeps every state visible without crowding the transport. **[O]**
5. **Transport** (top gap 20 dp): `AmTransport` — Previous, Play/Pause, Next. Previous: if position > 3 s, seek to 0; else previous track. Hold: rewind at 3× while held (existing controller function), with a ring. Next: next track; hold: fast-forward. Haptic Light on each press. Play/Pause is a solid white 76 dp circle with a 34 dp dark stage-coloured glyph (high contrast, and it reads as the primary control on any artwork); Previous and Next are 56 dp clear-stage glass circles with white 28 dp glyphs. Previous/Next disabled at 40% when there is no previous or next item (repeat off, queue ends). **[O]** (Apple uses plain white glyphs with no circles; our glass circles follow the existing `NowGlassIconButton` system while keeping the visual weight hierarchy of Apple's transport.)
6. **Bottom dock** (top gap 28 dp, bottom = nav inset + 16 dp): four equal 56 dp clear-stage glass circles in one row, 16 dp margins, 16 dp gaps, with a 13 sp white 80% label below each. Left to right:
   - **Lyrics** (quote glyph): opens the lyrics view. Accent-tinted with a filled glyph when the track has synced lyrics; white 50% when it has none (tap still opens lyrics view, which shows the no-lyrics prompt).
   - **Speed** (slider glyph): opens `SpeedSheet`. Shows a small 6 dp accent dot badge when speed is not 1×.
   - **Output** (speaker glyph): opens `OutputSheet`. Shows an accent dot badge when audio plays on an external device.
   - **Queue** (list glyph): opens the Queue sheet; shows the number of upcoming tracks as a 11 sp accent badge when the queue has items.
   Apple's dock is Lyrics / AirPlay / Playing Next. Our fourth circle (Speed) takes the place of Apple's "Playing Next" label position and is justified by the feature. A-B repeat, Sleep timer, Bookmarks, Equaliser, and all other tools live in the ••• menu (6.10.2). **[O]**

The **compact layout** (height < 560 dp in landscape or small screens): artwork moves to the left at 40% width, the right column holds title, scrubber, transport, and dock; the top bar stays full width. On tablets (≥ 600 dp wide, portrait): max content width 520 dp centred; on landscape tablets: two columns, artwork left at 46%, controls right.

**Volume:** hardware keys control media volume as today. No on-screen volume slider (Apple Music has none in Now Playing). If the existing Now Playing settings include a volume slider option, place the slider under the scrubber and show it only when that setting is on; default off. **[O]**

**States:** no track loaded → opening Now Playing is not possible (mini player absent). Buffering/paused/playing: only the pause artwork scale, bars, and Play glyph change. Song end with repeat off and queue empty: playback stops, Play glyph shows, artwork returns to 1.0. Errors (file missing): title row shows a 13 sp red "Can't play this file" line and a Plain "Next" button. Output device change (headphones unplugged) keeps the existing pause behaviour and shows a snackbar.

**Motion on open/close:** `OverlayOpen` shared-bounds morph of the artwork from the mini player (or from the source row if the app opens Now Playing without a mini player) into the hero; on close the reverse to the mini player. Back closes; vertical drag down from the top bar or upper artwork follows the finger with 1:1 translation and scrim fade; release past 30% or 700 dp/s closes, else springs back. Reduce Motion: 180 ms fade, no morph, no drag-follow (drag still closes but with instant content change). **[A]** for Apple's morph, **[O]** for values.

### 6.8 Lyrics (state of Now Playing)

*Existing features to host: synced and plain lyrics, word-by-word timing, duet (left/right) lines, background vocals, active-line size/colour/blur animation, auto-scroll focus line, tap line to seek, shared lyric card with 150-char limit, lyric display settings (size, blur, animation toggle, alignment?), lyrics editor/import, timing offset, "search lyrics in folder" rescan, no-lyrics state.*

Lyrics is not a separate overlay. It is `lyricsVisible` state inside Now Playing, toggled by the dock Lyrics button or the artwork tap. The existing `Overlay.Lyrics` value is kept as a routing alias that opens Now Playing with lyrics visible (deep links, widgets, intents keep working).

**Layout when lyrics are visible:**

1. **Header** (top, 16 dp margins, below the status inset): a row of `NowGlassIconButton`s — back chevron.down (closes the player), ••• (opens the Lyrics Display menu described below), and Edit (square.and.pencil; opens the existing `LyricsEditorSheet`) when lyrics exist; the 48 dp artwork thumbnail (corner 6 dp) with artwork-derived blurred backdrop; next to it title 15 sp semibold white single line and artist 13 sp white 65% single line. Common controls share one glass header row. **[O]** for our bar, **[A]** for Apple's shrunken artwork header.
2. **Backdrop:** the same artwork stage, more blurred (the existing blurred artwork layer at higher radius) and darkened so lines pass 4.5:1. Colours shift with the track (`Colour`).
3. **Lyrics list** (`LazyColumn`, fills the space between header and dock, 16 dp margins; 160 dp top and bottom padding so the first and last lines can centre): rendered by `LyricsLineRow`.
   - Active line: `Title3`-sized emphasized white, scaled with font size from `Body` 17 sp up to 24 sp? Keep the existing animated font-size behaviour (titleLarge ↔ bodyLarge) mapped to 24 sp ↔ 17 sp, weight Bold for the active line; blur 0.
   - Neighbour lines: 17 sp, white 60% at ±1 line, 40% at ±2, 28% at ±3, 18% beyond; blur 0 dp at 0, 1.5 dp at ±1, 3 dp at ±2, 6 dp beyond ±3 (smooth blur when supported; otherwise only alpha and size). Font size shrinks 17 sp → 15 sp beyond ±3. **[A]** for Apple's distance-based dimming/blur, numbers **[E]**.
   - Duet lines: aligned to the leading (main) or trailing (second voice) edge with 24 dp extra inset and a 2 dp accent vertical bar on the outer edge; background vocals in parentheses style at 85% size, white 50%, italic where the font supports it. Use the existing flags in the lyric model.
   - Word highlight: for word-timed lines, words fill from white 45% to 100% left-to-right in sync with playback (existing timing hook; simple per-word colour clip, no per-word scale). The active line stays above 4.5:1.
   - Tap a line: seeks and plays, with Selection haptic; short press only. Long-press a line: opens `ShareCardSheet` in Lyrics mode with up to 150 characters from that line forward (existing share card feature).
   - Auto-scroll: keeps the active line at 42% of the list height (slightly above centre so upcoming lines show), using `animateScrollToItem` with the offset animation over `Medium`; user drag pauses auto-scroll for 4 s, then a small floating "Jump to current line" glass circle (arrow.down) appears at bottom right for a tap, and auto-scroll resumes on the next line change. Below 3 lines from the end, the active line scrolls smoothly to the top third. **[E]**
4. **Bottom dock:** Lyrics button becomes "Artwork" (photo glyph) to return to the artwork view; other three dock circles remain (Speed, Output, Queue). Transport is not shown in lyrics view (Apple shows no transport in lyrics); playback controls remain reachable by returning to artwork. Header left chevron.down closes the player. The dock Lyrics button becomes "Artwork" and returns to the artwork view. Hardware/system Back while in lyrics view returns to the artwork view first, then closes Now Playing. **[O]**

**States:**

- **Plain (unsynced) lyrics:** show all lines as static text centred vertically, 20 sp, white 85%, line spacing 1.5; no active line, no auto-scroll; tap/long-press still share. The header shows an "Unsynced" 11 sp chip.
- **No lyrics:** the dock Lyrics button is white 50%; tapping shows a glass capsule "No lyrics for this song" above the dock with actions "Search folder" (runs the existing folder rescan) and "Edit" (opens editor/import). The artwork view stays.
- **Synced but offset/paused:** active line is computed from position; if paused, no word animation.
- **Editor open:** `LyricsEditorSheet` large detent above the lyrics; on save, recompute lines and keep the current scroll.
- **Display menu** (••• in header): opens a sheet with: Text size (Segmented S/M/L → 17/20/24 sp base), Animate active line (AmSwitch, current animation toggle), Blur distant lines (AmSwitch, only when blur is supported), Show timestamps? no — instead "Timing offset" row with − / + 0.1 s stepper (existing offset setting), "Edit lyrics", "Search lyrics in folder", "Share lyrics". All map to existing settings/logic. **[O]**
- Background: the existing lyrics background style setting (if the app has options such as blurred artwork vs cover colours) lives in the Display menu as "Backdrop: Artwork / Colours".
- Landscape: header stays; lyrics list gets 25% side margins; dock moves to the right edge as a vertical column of 48 dp circles if height < 420 dp.

### 6.9 Queue sheet (Playing Next)

*Existing features to host: queue list, now playing row, history, shuffle, repeat, queue settings (shuffle mode), remove, reorder, clear, play next/add to queue/add to playlist entry points, keep-playing / auto-add behaviour indicators.*

`QueueSheet` is a full-height `AmSheet` (large detent only) opened from the dock Queue circle and the "Queue" item in menus.

1. **Header:** title "Playing Next" 17 sp semibold centred with subtitle "Playing from <source>" 13 sp `label2` where a source exists; grabber above; close x at left, "Clear" plain destructive text button at right (disabled when queue is empty; confirms with an `AlertDialog`-style glass confirm only when more than 5 items are queued). **[O]**
2. **Controls row** (inside a 26 dp inset card or as three equal capsule segments — use one `AmGroupCard` row with three plain buttons): **Shuffle** (shuffle glyph + "Shuffle"; accent when on; long-press cycles the existing shuffle modes? tap toggles; the Shuffle settings live in Settings → Playback → Shuffle, and the mode name appears as the 13 sp sub-label, for example "Smart"), **Repeat** (repeat glyph + "Off / All / One"; accent when on; tap cycles Off → All → One), **Auto-queue / Keep playing** if the app has an auto-add similar-songs feature (`keep_playing` setting): show "Auto-play" toggle chip reflecting it (tap opens Settings → Playback when disabled? tap toggles via the existing setting). If there is no queue-level behaviour behind it, omit Auto-play here. Haptics Selection. **[A]** for Apple's control placement (Shuffle/Repeat/AutoPlay at top of playing next), **[O]** for keep-playing mapping.
3. **"Up Next"** label (13 sp semibold `label2`, 16 dp top padding): rows 56 dp — 40 dp artwork (corner 6 dp), title 15 sp semibold single line, artist 13 sp `label2`, `AmMoveHandle` at right (20 dp, `label3`). Keep queue rows uniform; the currently playing track sits in its own block above. Tapping a row plays it (jumping the queue). Swipe left reveals Remove (destructive, 80 dp red area); full swipe removes. Drag by the handle reorders with a lifted shadow (2 dp, scale 1.02) and haptic on take-hold/drop; other rows shift with `Spring.snappy`. Empty queue: "Nothing up next" 15 sp `label2` centred with Plain "Add songs" (opens the add-music picker, if present, else focus Songs in Search).
4. **"Now Playing"** separator block: 13 sp semibold `label2` label, then the current track row (56 dp) with `AmBars` in accent at right instead of a handle. Separators 0.5 dp `separator` inset 16 dp.
5. **"History"** section at the bottom (label + up to 20 previous tracks as 56 dp rows with a small clock glyph replacing the handle; if the current data layer stores history; else omit the section). Row tap plays it again. History rows cannot be reordered.
6. **Mini transport strip** at the bottom of the sheet (above nav inset, inside the glass): a compact row — 40 dp artwork, title/artist two lines, Previous (44 dp), Play/Pause (48 dp, accent), Next (44 dp). Include this strip: the sheet covers the shell mini player, so playback stays controllable while the queue is open. **[O]**
7. **Add songs:** the header ••• or a Plain "Add songs to queue" button at the end of Up Next opens the existing add-to-queue picker/sheet (Songs list with a + per row, or the menu sheet). The song menu's Play Next / Play After / Add to Queue paths remain unchanged.

Motion: sheet slides with `Spring.page`; row removal collapses height over `Medium` with the rest shifting; undo snackbar "Removed from queue" with "Undo" for single-swipe removals (keep current undo if it exists). Haptics as in 3.5.

### 6.10 Menus and sheets

Every menu uses `AmContextMenu`; every sheet uses the `AmSheet` frame. Rows inside sheets are 52 dp with 20 dp leading icons in `accent` for actions and `label2` for neutral ones; destructive rows use `destructive`.

**6.10.1 Song menu** (••• on a song row, or long-press a row). Header: 40 dp artwork + title 15 sp semibold + artist 13 sp `label2`. Groups:

- Group 1: **Play Next**, **Play Last / Add to Queue**, **Add to Playlist** (opens existing playlist picker sheet).
- Group 2: **Like / Unlike** (heart; accent), **Add to Bookmarks** (if bookmarks exist for tracks; opens `BookmarkSheet` or adds at current position per current behaviour), **Go to Artist**, **Go to Album**.
- Group 3: **Why this song** (only on Home mixes / smart mixes where the current app offers it), **Share** (opens `ShareCardSheet`), **Details** (opens the existing track details / `FileInfoSheet`; "Edit Metadata" -> `MetadataEditorDialog` where the app allows editing), **Remove from playlist** (only in playlist context, destructive).

Keep exactly the actions the current menus expose for each context; do not invent new ones. Omit a row if its feature does not exist.

**6.10.2 Now Playing menu** (••• in the Now Playing top bar). Groups:

- Group 1: **Like / Unlike**, **Add to Playlist**, **Share** (Share Card).
- Group 2: **Go to Artist**, **Go to Album**, **View Details** (track details/File info), **Edit Metadata**.
- Group 3 (tools): **Speed** (-> `SpeedSheet`), **A-B Repeat** (-> `ABRepeatSheet`), **Sleep Timer** (-> `SleepTimerSheet`), **Bookmarks** (-> `BookmarkSheet`), **Equaliser** (-> equaliser/EQ sheet), **Output**? (already on dock; skip), **Crossfade**: show as a toggle row reflecting the setting (tap toggles on/off at the current duration; long-press opens Settings → Playback → Crossfade), **Why this song** (if the current track started from a mix where that applies).
- Group 4: **Queue settings**? no; **Playback settings** (opens Settings → Playback) as the last neutral row.

If a current Now Playing control is not listed here or on the dock (volume slider when enabled, playback speed indicator, output, lyrics display, sleep timer, A-B repeat, bookmarks, equaliser, share, metadata, file info), it must be reachable from the dock, the active chips row (6.7), or this menu. Check the current Now Playing code and keep every entry point.

**6.10.3 Sheet catalogue.** Each existing sheet is reskinned to `AmSheet` and keeps its logic and controls; layout rules: primary controls 48 dp targets, values 17 sp tabular, sliders via `AmSlider`, steppers as −/+ 44 dp plain icon buttons around a value.

| Sheet / dialog | Detent | Rebuild notes |
|---|---|---|
| `SleepTimerSheet` | medium | Title "Sleep Timer"; preset list (existing presets: 5/10/15/30/45/60 min, end of track, end of queue if present) as 52 dp rows with checkmark for the active one; custom minutes with stepper; remaining time countdown `Title2` tabular at top when running; Cancel timer row (destructive). |
| `SpeedSheet` | medium | Big speed value `LargeTitle` tabular, `AmSlider` (existing range and step; include presets chips 0.5×/0.75×/1×/1.25×/1.5×/2× if the current sheet has them), Reset plain button, pitch-preserve switch if the current sheet has it. |
| `ABRepeatSheet` | medium | Title "A-B Repeat"; A and B time rows (17 sp tabular, set/clear buttons, accent when set), `AmScrubber`-like position bar, Active switch, hints 13 sp `label2`. |
| `OutputSheet` | medium | Title "Playing On"/"Output"; device rows 56 dp with device glyph, name, "This phone" checkmark; state for speaker/headphones/Bluetooth; refresh/scan action if present. |
| `BookmarkSheet` | large | Title "Bookmarks"; list rows with time 13 sp `label2`, title 17 sp, note 15 sp `label2`, name/note edit via •••; play from bookmark button (accent); rename (dialog) and delete (confirm); "Add bookmark at current position" Filled button at top or floating in footer. Time label uses the track's bookmark naming. |
| `ShareCardSheet` | medium/large | Preview card on a tinted backdrop, format options Segmented (story/square/wide as currently supported), include-lyrics toggle when sharing lyrics, background style choices, Share Filled button and Save plain button. Keep the 150-char lyric limit for lyrics shares. |
| `WhySongSheet` | medium | Title "Why this song?"; artwork + song title; explanation rows with icons (matched genre, mood, play count, liked artists, etc. from the existing code); Plain "Play next time"? keep existing actions. |
| `FileInfoSheet` / track details | medium | Title "Details"; `AmGroupCard` with label/value rows (13 sp `label2` label, 15 sp `label` value, selectable text), artwork and file path with copy action if present. |
| `LyricsEditorSheet` | large | Full-height editor: timing mode tabs if present (synced editor with timestamp buttons and LRC import/paste), text field 17 sp, Save Filled at top right, delete/clear destructive. |
| `MetadataEditorDialog` | large sheet | Fields in `AmGroupCard`s (title, artist, album, album artist, track, disc, year, genre, comment, artwork), 52 dp rows, Save/Cancel; validation errors 13 sp `destructive` under the field; keyboard lifts the sheet. |
| Equaliser sheet | large | Preset chips row (AmChip), 5–10 band sliders vertical with labels 11 sp `label2`? Use vertical `AmSlider`s with gain values 13 sp tabular, Enable switch, Reset plain; curve response toggle if present. |
| `PlaylistEqSheet` | medium | Same as equaliser for playlist override; "Use app equaliser" default row. |
| `SmartPlaylistEditor` | large | Name field, match-all/match-any `AmSegmented`, rule rows (field, operator, value in capsules) with add/remove, limit switch + stepper, live count "Matches 42 songs". |
| `UxSettings` sheet / panel | medium | Swipe action picker, haptics switch, scrollbar switch, animation switch — as `AmGroupCard` rows inside `AmSheet`. |
| Playlist picker (Add to playlist) | medium | "New playlist" row at top, existing playlists with 40 dp cover and count, tap adds with snackbar "Added to <name>" and Undo if current logic allows. |
| Confirms (delete playlist, clear queue, remove bookmark) | dialog | Glass card 26 dp, title 17 sp semibold, message 13 sp `label2`, Cancel plain + destructive Filled-or-plain button ("Delete"), 16 dp padding, width 300 dp. |

Any sheet available today that is not listed here (for example recorder, bug report, changelog panels are Info panels, not sheets) keeps its existing content inside the `AmSheet` frame.

## 7. Settings

*Existing: `SettingsScreen`, category enum `SettingsCategory` (Appearance, Player, Playback, Home, Library, App), 35 setting cards across the categories (theme, language, app shell, layout, widgets, now playing, now playing look, now playing buttons, gestures, lyrics, playback overview, crossfade, shuffle, keep playing, loudness, playlists, playback tools, device, equaliser, home cards, your mix, share cards, library filters, artist parsing, duplicates, lyrics files, artwork, album art cache, metadata editor, listening stats, bookmarks, mixes, about, report bug, backup, experimental), settings search, info panels, setup wizard entry, What's new.*

Keep the six categories and every card, its controls, and its setting keys. Reskin only.

**Hub** (`Overlay.Settings`):

1. `AmTopBar` with back chevron and inline title "Settings"; expanded large title "Settings" above. **[O]**
2. `AmSearchField` (local search across the existing card index and keywords) under the title. Focusing it collapses the large title. Results show as an inset-grouped list of matching cards (icon tile + card title 17 sp + category name 13 sp `label2`); tapping jumps to the hub scrolled so the matching card is highlighted with an accent ring for 1.2 s. Clear returns the normal hub.
3. The hub has no profile or account row; the About card in the App category covers app identity.
4. **Category list** (`AmGroupCard`, one card, 6 rows like the Library hub): Appearance (sun glyph, orange tile), Player (sliders glyph, pink tile), Playback (headphones glyph, green tile), Home (house glyph, blue tile), Library (books glyph, purple tile), App (gear glyph, grey tile). Icons sit in 28 dp rounded-square (8 dp corner) tiles with white 16 dp glyphs — the one place we borrow the iOS Settings coloured-tile look, because it makes the categories scannable. **[O]**
5. Tapping a category pushes a **category page** inside the Settings overlay: top bar back + inline category name; large header icon tile 44 dp + category name `LargeTitle` + 15 sp `label2` summary line (the existing summaries, for example "Crossfade: Off", "Songs: 312"); then each existing setting card as an `AmGroupCard` (26 dp corners) with its title as a 17 sp semibold header row, its controls inside, descriptions 13 sp `label2` footers. Cards keep their order.
6. Inside cards, rebuild every control with tokens: toggles → trailing `AmSwitch` rows (52 dp); choice lists → 52 dp rows with checkmark or a trailing value + chevron that opens a small single-select glass sheet (radio list 52 dp rows, checkmark accent; Selection haptic); sliders → `AmSlider` with value 17 sp tabular; steppers → −/+ 44 dp buttons; colour swatches → 44 dp circles with 2 dp accent ring for selected; seed colour picker keeps its dialog/grid but in a sheet frame; buttons → Plain accent or Tinted capsule; longer explanations → 13 sp `label2` text under the control with 8 dp inset.
7. **Theme card** gets a visual polish: three preset preview tiles (Light, Dark, System) as small phone-frame thumbnails 72×96 dp with radio outline, then the existing dynamic colour, AMOLED, presets, seed, palette style, cover-art accuracy controls as inset rows.
8. The **Widgets** card explains the five widgets with a thumbnail row (drawn previews, not bitmaps) and a Plain "Add widget" hint that opens the launcher widget picker via the existing app widget request if present; keep the existing buttons.
9. **About / Report bug** rows at the end of App open the existing Info panels; **Backup** keeps export/import flows (file pickers unchanged) with Filled primary "Export backup" and Tinted "Import backup"; **What's new** stays reachable from About and after an update.
10. Footer: app name + version 13 sp `label3` centred, 24 dp bottom padding.

**Top bar rules in Settings:** all pushed pages (category, backup, what's new, info panels) use the same glass top bar with back + inline title; no glass on content.

## 8. Stats, Recap, mixes, info panels, What's new

*Existing: `StatsScreen`, listening stats cards, `RecapScreen`, `DailyMixScreen`, `YourMixScreen` (3×3 collage, shape and motion controls), Info panels (Licences, Changelog, Capabilities, Recorder, ReportBug), What's new.*

- **Stats** (`Overlay.Stats`): full-screen overlay on `bg`. Top bar: back + inline "Stats" + ••• (existing stats actions: range? export? settings → Listening stats). Large title "Stats". A hero card (26 dp, accent-tinted gradient) with the headline number: total listening time this month (`LargeTitle` 34 sp bold, tabular) and 15 sp `label2` comparison to last month if the data layer computes it (use the existing stat text). Then `AmSegmented` range switch (Week / Month / Year / All time — only ranges the existing screen supports). Sections as inset cards or chart cards: Top Songs (5 `AmSongRow`-like compact rows with rank number 17 sp `label2`, 40 dp art, plays count 13 sp `label2`), Top Artists (48 dp round avatars, plays), Top Albums (2-up grid or rows), Top Genres (`AmChip`-style bars: genre name, horizontal accent bar scaled to share, percentage 13 sp `label2`), Listening activity (bar chart 7/30/12 bars in `accent` with rounded 3 dp tops, weekday/date labels 11 sp `label3`, no gridlines; tap a bar shows a glass tooltip with the value), and Listening clock/streak if present today. Charts animate bars growing from 0 with 40 ms stagger on first show (`Medium`, no animation under Reduce Motion). Keep every existing card and number format. Tap a song/artist/album row opens its page/plays as today.
- **Recap** (`Overlay.Recap`): a story-like full-screen overlay on the artwork-derived gradient (like the Now Playing stage but from the Recap's featured cover). Vertical paging (horizontal swipe or tap zones left/right; keep the existing pager interaction if there is one), top progress segments 3 dp accent/white 30%, header with back and Share (Share card). Slides use big type: title `LargeTitle` bold white, headline number `LargeTitle` bold 34 sp, secondary stat `Title1` 28 sp, artwork 200 dp with shadow, captions 15 sp white 70%. Slides: the existing recap pages (minutes, top artist, top song, top genre, streak, etc.). Bottom: "See Stats" Tinted glass capsule. Reduced motion: no parallax.
- **Daily Mix** (`Overlay.DailyMix`): full-screen overlay on the artwork gradient; top bar with back, inline title "Daily Mix", ••• (existing actions: refresh/regenerate if present, play next, add to queue). Header: 160 dp mix cover, `Title1` "Daily Mix N", 15 sp `label2` description, `AmPlaySplit` (Play, Shuffle, •••). Track list: `AmSongRow` with artwork and ••• menus. Bottom content inset 32 dp. Keep any controls the current screen has (seed/refresh/why song).
- **Your Mix** (`Overlay.YourMix`): top bar with back, "Your Mix", ••• (existing shape/motion options and add-to-queue). Header: the 3×3 collage hero, sized to the 82% width rule like Now Playing artwork, corner 12 dp, shadow; below `Title1` "Your Mix", 15 sp `label2` description, `AmPlaySplit`. The existing shape and motion controls move to the ••• sheet (`YourMixOptionsSheet`, medium detent: shape choices as `AmChip`s with labels, motion switch, collage shuffle button if present). Tapping a collage cell plays that song; tapping the hero play plays the mix. 3×3 songs list below (`AmSongRow`). Keep the collage animation logic in the mix package; it only renders inside the new frame.
- **Info panels** (`InfoPanelScreen`, `InfoPanel { Licences, Changelog, Capabilities, Recorder, ReportBug }`): a shared `PanelScaffold` using the Settings glass top bar; content on `bg`: Licences and Changelog as scrollable text sections (title 17 sp semibold, body 15 sp `label2`, line spacing 1.35); Capabilities as `AmGroupCard` label/value rows; Recorder as the existing controls on an inset card with big numbers 17 sp tabular; Report bug as form in `AmGroupCard`s with Filled "Copy report" / existing action. No network.
- **What's new**: full-screen page on `bg` with large title, version 13 sp `label2` eyebrow, release sections (title `Title2`, bullets 15 sp `label` with accent dot, 12 dp gaps) and a Filled "Continue" at the bottom.

## 9. Widgets

*Existing widgets in `widget/`: `BarWidget` (4×1 bar: cover, song, progress, play/pause, next), `ControlsWidget` (4×2: full controls with shuffle and repeat), `GridWidget` (2×2: cover, song, playback controls), `PillWidget` (2×1 and 4×1 compact pill), `LyricsWidget` (current and next synced line with play/pause). Shared: `WidgetStore` snapshot, `WidgetPlaybackController` (1 s progress refresh while playing), `WidgetRefresh` (coalesced refresh), `WidgetContent`, `WidgetSettings`.*

Keep all five widgets and their live controls. They are a Nacre feature; Apple Music widgets are launchers only, so use Apple's visual language, not its limits.

**Shared look (all widgets):**

- Container: rounded rectangle with corner radius from the launcher's system value, capped at 28 dp (`system_app_widget_background_radius`). Inside padding 16 dp. No glass lens inside widgets (launchers draw differently and blur is not available); use an opaque artwork-derived gradient: two colours from the cover palette, darkened in dark mode / lightened and softened in light mode, with a black 30% bottom scrim behind white text. When nothing is playing: theme surface with a 32 dp note mark in `label3` and "Nothing playing" 13 sp `label2`; tap opens the app. **[A]** for Apple's tinted artwork-gradient widget background, **[O]** for values.
- Typography inside widgets: title 15 sp SemiBold white, artist 13 sp white 70%, times 11 sp white 60% tabular, all single line with ellipsis. No font download (system font in Glance).
- Artwork: corner radius = container radius − 16 dp padding (concentric rule) on hero artwork, 6–8 dp on small rows.
- Touch: every control 48×48 dp minimum of tap area, glyph 20–24 dp white; pressed state uses Glance's ripple-less highlight as available. Each control is one action target (no double tap, no scrubbing on the widget).
- Progress: a 3 dp capsule line (`white 25%` track, white fill) plus elapsed/remaining 11 sp labels where the size allows. The bar advances through the existing 1 s `WidgetRefresh` while playing and does not run when paused. Launchers cannot interpolate progress bars; do not use `LinearProgressIndicator` for time. **[O]**
- Motion: Glance supports no animations. Use content cross-fade only through the launcher's own widget update. Keep refresh coalescing so a track change redraws once.
- Settings: keep `WidgetSettings` (background style, light/dark/tinted, show progress, show labels — whatever it has today); implement "tinted" as the artwork gradient above, "surface" as theme surface, "monochrome" as translucent white/black.

**Per widget:**

| Widget | Sizes | New layout |
|---|---|---|
| **Bar** (4×1) | 4×1 (also 4×2 if the launcher stretches it — design for top alignment) | Left 56 dp artwork; then title/artist stacked left-aligned; right: Previous (optional, only if it fits at 320 dp width: hide below 300 dp), Play/Pause 48 dp in a white 12% circle, Next 48 dp; 3 dp progress line with elapsed/remaining under the text. At 4×1 minimum (250×56 dp) the progress line moves under the whole row. Tapping the text or artwork opens Now Playing; cover tap opens Now Playing (not the album). |
| **Controls** (4×2) | 250×110, 320×150 | Top row: 64 dp artwork, title/artist, progress line with times under. Middle: `AmScrubber`-like thin bar (display only). Bottom row, five equal 48 dp targets: Shuffle (accent when on), Previous, Play/Pause (white 20% circle 48 dp), Next, Repeat (accent when Repeat All/One; show a small "1" badge for Repeat One). Shuffle and repeat toggle through the existing controller receivers. |
| **Grid** (2×2) | 2×2 (about 150×150 dp) | Artwork fills the top 60% edge-to-edge inside the container (radius = container − 16 dp padding), bottom 40% holds title 15 sp, artist 13 sp, and a centred row of Previous / Play-Pause (40 dp white 20% circle) / Next 48 dp targets. Progress line directly above the text block. At small heights drop Previous. |
| **Pill** (2×1, 4×1) | 120×44, 250×44, 320×44 | One horizontal line: 32 dp artwork (corner 8 dp), title (hidden below 200 dp), Play/Pause, Next. Tapping the pill (not a button) opens Now Playing. 2×1 shows artwork + play/pause only. Capsule shape. |
| **Lyrics** (4×1, 4×2) | 250×100, 320×140 | Artwork-derived gradient. Left 48–64 dp artwork. Right: current lyric line 15 sp SemiBold (2 lines max, ellipsis; if no synced lyrics, show "No synced lyrics" 13 sp white 60%), next line 13 sp white 60% single line. Bottom right: 48 dp Play/Pause in a white 12% circle; tapping the text opens Now Playing in lyrics view. Line updates come from the existing lyrics snapshot on each 1 s refresh; highlight the current line white and next line dim. |

Keep the widget update paths: snapshot write → `WidgetRefresh.request` → Glance update; tapping a widget row uses the existing `PendingIntent`/action callbacks and must start playback in the app process exactly as today. Widgets must work when the app process is dead (snapshot only) — do not add data reads beyond what `WidgetStore` already holds.

## 10. Feature preservation checklist

Each row must have a reachable home after the rebuild. This table is the acceptance list for the rebuild. Tick a row only after the path is seen working (emulator or device) or covered by an existing unit test.

### A. Playback

| # | Feature | New home |
|---|---|---|
| A1 | Play / pause a track from any list or grid | Row/tile tap; Now Playing Play/Pause |
| A2 | Previous / next, restart-then-previous, hold to seek | Now Playing transport; mini player Next; widget controls |
| A3 | Scrub / seek, elapsed and remaining time | Now Playing scrubber |
| A4 | Shuffle (with its modes in Settings → Playback → Shuffle) | Queue sheet control; detail Play/Shuffle; Now Playing active chip |
| A5 | Repeat Off / All / One | Queue sheet control; Now Playing active chip; Controls widget |
| A6 | Queue: view, tap to jump, reorder, remove, clear | Queue sheet |
| A7 | Play Next / Add to Queue from any song | Song menu (6.10.1), row swipe if enabled, playlist edit |
| A8 | Automatic queue behaviour (keep playing / auto-add, Settings → Playback → Keep playing) | Settings card; Queue sheet "Auto-play" chip only if the setting maps to a queue toggle, else Settings only |
| A9 | Playback speed | Dock Speed circle → `SpeedSheet`; Now Playing tools menu; active chip |
| A10 | A-B repeat | Now Playing tools menu → `ABRepeatSheet`; active chip |
| A11 | Sleep timer | Now Playing tools menu → `SleepTimerSheet`; active chip |
| A12 | Crossfade | Setting stays in Settings → Playback → Crossfade; toggle row in Now Playing tools menu; active chip |
| A13 | Loudness normalisation, playback overview tools | Settings → Playback cards (unchanged logic) |
| A14 | Equaliser (app-wide) | Settings → Playback → Equaliser; Now Playing tools menu "Equaliser" |
| A15 | Playlist equaliser | Playlist ••• → Playlist equaliser → `PlaylistEqSheet` |
| A16 | Audio output / device selection | Dock Output circle → `OutputSheet`; Settings → Playback → Device |
| A17 | Gestures on rows (swipe actions per the Gestures setting and UX sheet) | `SwipeActionRow` behaviour inside `AmSongRow` / queue rows; Settings → Player → Gestures |
| A18 | Headphone/audio focus behaviours (pause on unplug, resume) | Logic unchanged; error snackbar on Now Playing |
| A19 | Volume (hardware keys; on-screen slider if the setting exists) | Keys unchanged; optional slider under the scrubber when enabled |

### B. Lyrics

| # | Feature | New home |
|---|---|---|
| B1 | Synced lyrics with active line, auto-scroll, tap line to seek | Lyrics view (6.8) |
| B2 | Plain (unsynced) lyrics | Lyrics view plain state |
| B3 | Word-by-word highlight | Lyrics view word clip |
| B4 | Duet lines (left/right) and background vocals | Lyrics view rendering |
| B5 | Auto-scroll focus, pause on manual scroll, jump-to-line | Lyrics view |
| B6 | Lyrics display settings (size, blur, animation, backdrop) | Lyrics ••• → Display menu; Settings → Player → Lyrics |
| B7 | Timing offset | Lyrics ••• menu → Timing offset stepper |
| B8 | Import / edit lyrics | Lyrics ••• → Edit → `LyricsEditorSheet`; No-lyrics prompt |
| B9 | Lyrics search inside music folders | No-lyrics prompt "Search folder"; Lyrics ••• → "Search lyrics in folder"; Settings → Library → Lyrics files |
| B10 | Share lyrics card (150-char limit) | Long-press a lyric line; Lyrics ••• → Share lyrics; Now Playing menu Share when lyrics are visible |
| B11 | No-lyrics handling | No-lyrics prompt with Search folder and Edit |
| B12 | Lyrics in widgets | `LyricsWidget` (section 9) |

### C. Library

| # | Feature | New home |
|---|---|---|
| C1 | Songs list with sort/filter, search, play from row | Songs list |
| C2 | Albums grid with sort/filter, album detail | Albums list + Album detail |
| C3 | Artists list with sort, artist detail, artist link from Now Playing and album | Artists list + Artist detail |
| C4 | Genres, Folders (nested), Liked Songs | Their lists and detail pages |
| C5 | Playlists: list, create, rename, delete, description, cover, reorder, add/remove songs, play/shuffle | Playlists list + Playlist detail + sheets |
| C6 | Smart playlists: create, edit rules, live count, play, refresh, delete | Playlists list + Smart playlist detail + `SmartPlaylistEditor` |
| C7 | Library filters (Settings → Library → Library filters) and artist parsing, duplicates, album art cache, artwork settings, metadata editor, lyrics files, library tools | Settings → Library cards, same controls reskinned; duplicates list and tools screens keep their content in the new list/card frame |
| C8 | Track details / file info | Track menu → Details → `FileInfoSheet`; Now Playing tools menu |
| C9 | Edit metadata | Track menu → Edit Metadata → `MetadataEditorDialog`; Settings → Library → Metadata editor |
| C10 | Music folders setup/rescan | Setup wizard; Home empty state; Settings → Library / App cards that already hold the folder and rescan controls |

### D. Home, mixes, stats

| # | Feature | New home |
|---|---|---|
| D1 | Home cards toggle and order (Settings → Home cards) | Settings → Home; Home sections follow |
| D2 | Smart Mix | Home Made for You |
| D3 | Daily Mix (list + player) | Home tile → Daily Mix overlay |
| D4 | Your Mix and the 9-up collage with shape/motion controls | Home tiles → Your Mix overlay + options sheet |
| D5 | Recently played | Home Recently Played carousel |
| D6 | Listening card → Stats | Home Listening card |
| D7 | Stats screen with all existing cards | Stats overlay |
| D8 | Recap | Stats/Home entry → Recap overlay |
| D9 | Why this song | Mix song menus, Now Playing tools menu where offered |
| D10 | Listening stats settings, mixes settings | Settings → Home / App cards (unchanged logic) |

### E. Personalisation, data, system

| # | Feature | New home |
|---|---|---|
| E1 | Theme: mode, dynamic colour, AMOLED, presets, seed, palette style, art-colour accuracy | Settings → Appearance → Theme |
| E2 | Language | Settings → Appearance → Language (unchanged) |
| E3 | App shell (tabs, default tab) and Layout | Settings → Appearance → App shell / Layout (shell reads them) |
| E4 | Now Playing look / buttons, Gestures, Haptics, swipe actions | Settings → Player cards; UX sheet; haptics map in 3.5 |
| E5 | Widgets settings (style, content) | Settings → Appearance → Widgets; widget settings screen |
| E6 | Share cards settings | Settings → Home → Share cards; `ShareCardSheet` options |
| E7 | Bookmarks: add, list, play, rename, delete | Now Playing tools menu → `BookmarkSheet`; song menu where present |
| E8 | Backup export/import | Settings → App → Backup |
| E9 | About, Report bug, Licences, Changelog, Capabilities, Recorder, What's new, Experimental | Settings → App cards + Info panels |
| E10 | Setup wizard / onboarding, permissions | Section 6.1 |
| E11 | Splash | Section 6.1 |
| E12 | Five home-screen widgets with live controls and 1 s progress | Section 9 |
| E13 | App shortcuts / deep links / intents to Now Playing, Lyrics, a playlist or mix | Keep existing intent handling; `Overlay.Lyrics` opens Now Playing with lyrics visible |

## 11. Target architecture and file map

The rebuild replaces `ui/*.kt` (56 files). New code lives in sub-packages of `app.nacre.player.ui`. Non-UI packages stay as they are. `AppShell` and the theme entry stay as the public composables called from `MainActivity` and widgets' trampoline activities, so non-UI code keeps compiling without changes.

```
ui/
├─ design/
│   ├─ Tokens.kt        NacreColors, NacreType, NacreSpace, NacreShape, NacreGlass, NacreMotion, NacreHaptics
│   ├─ Theme.kt         reads the existing theme/AppSettings state, exposes tokens (CompositionLocals)
│   └─ Shapes.kt        continuous corner helper (smoothCornerDp), clipping helpers
├─ components/
│   ├─ Glass.kt         GlassScope wrapper pinned to NacreGlass.Lens, blur support check, opaque fallback
│   ├─ TopBar.kt        AmTopBar, AmLargeTitleHeader, scroll-collapse state helper
│   ├─ Headers.kt       AmSectionHeader, group labels
│   ├─ Artwork.kt       AmArtwork (placeholder, cross-fade, palette)
│   ├─ Rows.kt          AmSongRow, AmListRow, AmGroupCard, AmSwitch, AmMoveHandle
│   ├─ Tiles.kt         AmArtworkTile, AmCarousel, AmGrid
│   ├─ Buttons.kt       AmButton, AmIconButton, AmPlaySplit, AmChip
│   ├─ Inputs.kt        AmSearchField, AmSegmented, AmSlider
│   ├─ Playback.kt      AmScrubber, AmTransport, AmBars, AmProgressLine, PlayingBars badge
│   ├─ Sheet.kt         AmSheet frame, detents, grabber, AmSheetHeader
│   ├─ ContextMenu.kt   AmContextMenu, AmContextItem, anchor popup
│   ├─ Feedback.kt      AmEmptyState, AmSnackbar host, haptics helper (moved from UxComponents)
│   └─ Swipe.kt         SwipeActionRow (same gesture, new visuals)
├─ shell/
│   ├─ AppShell.kt      public entry, tab host, Overlay enum, overlay routing, openArtistFromOverlay
│   ├─ BottomChrome.kt  MiniPlayerBar, TabPill, SearchCircle, scroll collapse, insets
│   └─ OverlayHost.kt   AnimatedVisibility wrappers, back handling, shared-bounds artwork
├─ home/                HomeScreen.kt, HomeHero.kt, ListeningCard.kt, MadeForYou.kt, RecentlyPlayed.kt
├─ library/             LibraryHubScreen.kt, LibraryListScaffold.kt, SongsScreen.kt, AlbumsScreen.kt,
│                       ArtistsScreen.kt, GenresScreen.kt, FoldersScreen.kt, LikedScreen.kt, PlaylistsScreen.kt
├─ detail/              DetailScaffold.kt, AlbumDetailScreen.kt, ArtistDetailScreen.kt, PlaylistDetailScreen.kt,
│                       SmartPlaylistDetailScreen.kt, GenreDetailScreen.kt, FolderDetailScreen.kt
├─ search/              SearchScreen.kt, SearchResults.kt
├─ player/              NowPlayingScreen.kt, NowPlayingStage.kt, NowPlayingArtwork.kt, NowPlayingTitleRow.kt,
│                       NowPlayingScrubberArea.kt, NowPlayingDock.kt, LyricsView.kt, LyricsLineRow.kt,
│                       NowPlayingMenu.kt, SongMenu.kt
├─ sheets/              QueueSheet.kt, SleepTimerSheet.kt, SpeedSheet.kt, ABRepeatSheet.kt, OutputSheet.kt,
│                       BookmarkSheet.kt, ShareCardSheet.kt, WhySongSheet.kt, FileInfoSheet.kt,
│                       LyricsEditorSheet.kt, MetadataEditorSheet.kt, EqualizerSheet.kt, PlaylistEqSheet.kt,
│                       SmartPlaylistEditorSheet.kt, PlaylistPickerSheet.kt, UxSheet.kt, ConfirmDialog.kt
├─ settings/            SettingsScreen.kt (hub + search), SettingsCategoryScreen.kt, AppearanceCards.kt,
│                       PlayerCards.kt, PlaybackCards.kt, HomeCardsSettings.kt, LibraryCards.kt, AppCards.kt,
│                       Controls.kt (switch row, choice row, stepper, swatch, slider wrappers)
├─ stats/               StatsScreen.kt, RecapScreen.kt, StatCharts.kt
├─ mixes/               DailyMixScreen.kt, YourMixScreen.kt, YourMixOptionsSheet.kt
├─ info/                InfoPanels.kt, WhatsNewScreen.kt
├─ onboarding/          SplashScreen.kt, SetupWizard.kt
├─ icons/               Lucide.kt, GenIcons.kt (kept; new glyphs added as needed, no new icon library)
└─ util/                small UI-only helpers (time text, count text) that have no logic twin
```

Rules for the tree:

- A file in `ui/` never imports from another legacy file. New packages import only `design/`, `components/`, the logic packages, and their own siblings.
- `design/` imports only Compose foundation and the existing theme/glass libraries.
- All user-visible text comes from `R.string` resources. Reuse existing keys. New keys go into all existing translation files (or the default file if translations are community-driven — follow the current convention).
- Widgets (`widget/` non-UI data parts and `GlassWidgets.kt` content composables) may be restyled in place; they must not import `ui/` except `icons/` and pure token constants, because they run in the launcher process.
- During migration, each old file stays until its replacement is merged in the same phase, then is deleted. No parallel old/new layouts remain at the end.
- Deprecated: `NacreBackdrop` dotted style, any per-screen colour constants, and the mixed glass tints. Delete them in phase 1 once tokens exist.

## 12. Build order, checks, risks

### 12.1 Phases

Each phase ends with a green `:app:assembleDebug` and `:app:testDebugUnitTest` (current count 729 tests, 0 failures; keep it at zero failures), a manual emulator pass in light and dark, and one local commit.

| Phase | Work | Done when |
|---|---|---|
| 0 | Baseline: record current test count, tag commit, copy reference screenshots | Baseline recorded |
| 1 | `design/` tokens + theme mapping + glass wrapper + fallback; `components/` built and previewed via `@Preview` | Tokens compile; existing screens untouched |
| 2 | `shell/` bottom chrome (mini player, tab pill, search circle), overlay host, collapse behaviour; `onboarding/` splash | Components compile and preview; the new splash is live; the shell switches on in phase 3 |
| 3 | Home screen; switch `AppShell` to new shell + Home | Home fully works; mini player and tabs work with the other two legacy tabs temporarily hosted in the new shell |
| 4 | Library hub, the seven lists, `AmLibraryListScaffold`, sort/filter menus, song menu | All lists match section 6.4 |
| 5 | Detail pages (Album, Artist, Playlist, Smart playlist, Genre, Folder, Liked) | Section 6.5 done; playlist editing and smart editor reachable |
| 6 | Now Playing + Lyrics + Queue + sheet catalogue + menus | Sections 6.7–6.10 and 6.9 done; every dock and menu action live |
| 7 | Search | Section 6.6 done |
| 8 | Settings hub, category pages, all 35 cards reskinned with tokens; Info panels; What's new | Section 7 and 8 (info parts) done; search in Settings works |
| 9 | Stats, Recap, Daily Mix, Your Mix (+ options sheet) | Section 8 done |
| 10 | Setup wizard reskin; five widgets restyled | Sections 6.1 and 9 done; widgets work with the app process dead |
| 11 | Delete legacy files, update `docs/appearance.md` and `docs/motion.md` to the new tokens, accessibility pass, light/dark/dynamic/AMOLED screenshot set, performance pass | No legacy imports; checklist in section 10 fully ticked |

If the schedule needs trimming, phases 7 and 9 can land after the rest: Search and Stats are already reachable as legacy bodies inside the new shell only until their phase lands, never after phase 11.

### 12.2 Checks per phase

- Build + unit tests: the Gradle command used throughout the project (`:app:assembleDebug :app:testDebugUnitTest --offline`). Keep 0 failures. Add unit tests only for new pure logic (collapse state math, queue undo, formatting helpers) in the existing test style.
- Static guard: no `Color(0x`, no raw `.sp` for text, and no raw `dp` font sizes outside `ui/design/`. Icons and geometry dp are fine.
- Emulator pass (the emulator is unstable: keep sessions under about 3 minutes, one flow per session): launch, Home, Library, one list, one detail, Now Playing open/close, Lyrics toggle, queue, Settings, one sheet. Repeat in dark mode for any phase with new screens.
- Light and dark, plus one screenshot in AMOLED for Now Playing and Settings.
- Check contrast of secondary text on the artwork-tinted headers.
- Check TalkBack labels on: mini player, tab pill, Search circle, transport, scrubber, dock, song rows, settings switches.
- Check Reduce Motion (Animator duration scale 0 / "Remove animations") for Home, Now Playing open, Lyrics toggle.
- Check large font (1.3×) on Now Playing, a song row, and the Settings hub.

### 12.3 Known risks

| Risk | Mitigation |
|---|---|
| Glass blur cost on low-end phones, especially over lyrics | One lens, one blur layer; fallback to opaque when unsupported; blur radius capped; distant lyric blur only for the 5 lines nearest the active line |
| Emulator kills itself every few minutes | Short scripted sessions, one flow per boot; rely on build + tests for coverage between visits |
| Large rewrite breaks hidden entry points | Section 10 checklist; before deleting a legacy file, grep every caller of its public composables and move or drop deliberately |
| Widgets run in the launcher process | Widgets may use only `WidgetStore` snapshot, local artwork files, and `res/` resources; no ViewModel, no `ui/` screens |
| Glance limits (no animation, no ticking progress, fixed fonts) | 1 s refresh only while playing, text progress labels, no ProgressBar for time |
| Heavy lists (thousands of songs) | `LazyColumn` keys by track id, stable `contentType`, no per-row blur, no per-row palette extraction |
| Colour extraction contrast | Scrim rules in 3.3; verify accent text on tinted headers in light mode |
| RTL and non-Latin scripts | Use start/end padding, letter spacing 0 for non-Latin, mirrored chevrons |
| Scope creep into logic packages | Logic changes only if a feature has no data hook; list them in the phase commit message |

### 12.4 Values to confirm on device [E]

- Type tracking values and line heights with the app's real font.
- Music Red accent (`#FA2D48`) against the theme generator and contrast checks.
- Now Playing artwork width (82%), transport sizes (56/84/56), dock circles (56), mini player height (56).
- Album hero cover (160 dp), artist banner (240 dp), tile width in carousels (152/132 dp).
- Sheet radii (34 dp), card radius (26 dp), row heights (52/64 dp).
- Spring constants in 3.5 (mapped from Apple's response/bounce descriptions to Compose stiffness/damping; Apple's published values are response 0.5–0.55 s with bounce 0–0.3).
- Lyric dimming alphas and blur radii per distance; active-line scroll anchor (42%).
- Widget container radius cap (28 dp) on Samsung One UI, Pixel launcher, and Lawnchair.

### 12.5 Apple behaviours not verified from Apple sources

- Whether tapping the artwork in Apple Music toggles lyrics. Our design uses tap = toggle lyrics, with the dock Lyrics button as the labelled control.
- Exact Now Playing artwork percentage, paused artwork scale, and sheet corner values (third-party measurements only).
- Whether Apple Music shows a progress line on the mini player (third-party screenshots suggest a progress treatment; our line is an Android choice).
- Shuffle/Repeat chip feedback while staying in Now Playing (our active chips row is our design).
- Whether Apple Music's mini player includes Previous (reviews differ); ours shows Play/Pause and Next, with swipe for previous.

## 13. Sources

Apple (primary):

- Human Interface Guidelines: Motion, Materials (Liquid Glass), Color, Typography, Layout, Buttons, Sheets, Tab bars, Toolbars, Context menus, Playing haptics, Accessibility, Widgets, Charts, Searching, Lists and tables, Progress indicators, Launching. https://developer.apple.com/design/human-interface-guidelines/
- Apple Support, iPhone User Guide, Apple Music: Get started (iph850be8527), Play music (iph0138fb328), Use the music player controls (iph676daac9b), Shuffle or repeat (iphe22408524), Use lyrics (109327), Use the queue (109336), Pin music (iph1c41d7ea), Search (iph4b506b24d). https://support.apple.com/guide/iphone/welcome/ios
- Apple Newsroom: Apple Music Sing (2022, duet/lyrics features); iOS 26 announcements (Liquid Glass, tab bar and mini player behaviour). https://www.apple.com/newsroom/
- WWDC23 session 10156 (Animate with springs), session 10158 (Design with SwiftUI spring conventions). https://developer.apple.com/videos/
- WWDC25 sessions 219 (Meet Liquid Glass), 323 (Build a UIKit app with the new design), 284, 356. https://developer.apple.com/videos/

Third-party (used only for measured or described details, marked [E] in this spec):

- MacStories, iOS 26 review; 9to5Mac and AppleInsider coverage of iOS 26 Apple Music and widgets; 60fps.design and losslesslogic teardown-style notes on Apple Music motion and lyrics; Kodeco tutorial 221 on springs.
- Third-party reports of the Apple Music accent colour (values cluster around #FA2D48 / #FA243C / #FC3C44; Apple does not publish the token).

Nacre sources:

- `docs/appearance.md`, `docs/motion.md`, `docs/roadmap.md`.
- This repository's `ui/` screens, `AppSettings`, `UxSettingsStore`, `WidgetSettings`, and the logic packages named in section 11.

