package dev.supergooey.materialglass.ui.theme

/**
 * Material 3's type scale.
 *
 * Material Glass set this scale in Google Sans Flex and IBM Plex Mono, bundled
 * as font files. Glass Player keeps the stock M3 scale in the platform's
 * variable system font instead, so the APK stays small and the repo has no
 * binary font assets. The design rule from docs/appearance.md still holds:
 * one variable family across the scale, with headings getting emphasis from
 * weight rather than size.
 */
val Typography: androidx.compose.material3.Typography = androidx.compose.material3.Typography()
