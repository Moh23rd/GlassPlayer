package dev.moh23rd.glassplayer.onboarding

/**
 * Pure Segment 17 onboarding and splash logic: the setup wizard steps, the
 * saved onboarding state, the What's New version check and the splash timing.
 * No Android types, so all of it runs in JVM unit tests.
 */

/** The pages of the first-run setup wizard, in order. */
enum class SetupStep(val position: Int) {
    Welcome(0),
    Language(1),
    Look(2),
    Music(3),
    Ready(4),
    ;

    companion object {
        val all: List<SetupStep> = entries.toList()
        val lastIndex: Int = entries.lastIndex
    }
}

/** Saved onboarding state: whether setup is done and the last version noted. */
data class OnboardingState(
    val setupDone: Boolean = false,
    val lastSeenVersionCode: Int = 0,
)

/**
 * Builds the onboarding state from saved values. When no setup flag was saved
 * yet, an existing install (not a fresh install) counts as set up, so an
 * upgrade does not show the first-run wizard to a returning listener.
 */
fun onboardingStateFor(
    setupDone: Boolean?,
    lastSeenVersionCode: Int,
    freshInstall: Boolean,
): OnboardingState = OnboardingState(
    setupDone = setupDone ?: !freshInstall,
    lastSeenVersionCode = lastSeenVersionCode.coerceAtLeast(0),
)

/** Clamps a saved wizard step index to a real step. */
fun sanitizeSetupStep(position: Int): SetupStep =
    SetupStep.entries[position.coerceIn(0, SetupStep.lastIndex)]

/** The step [delta] pages before or after [step], stopping at the ends. */
fun stepAfter(step: SetupStep, delta: Int): SetupStep =
    sanitizeSetupStep(step.position + delta)

/** The plain step label ("Step 2 of 5"). The UI uses a translated string resource. */
fun setupProgressText(step: SetupStep, total: Int = SetupStep.entries.size): String =
    "Step ${step.position + 1} of ${total.coerceAtLeast(1)}"

/** The setup wizard opens on a fresh install until it is finished or skipped. */
fun shouldShowSetup(state: OnboardingState): Boolean = !state.setupDone

/** What's New opens once when the installed version code is newer than the last seen one. */
fun shouldShowWhatsNew(state: OnboardingState, installedVersionCode: Int): Boolean =
    state.setupDone && installedVersionCode > state.lastSeenVersionCode

/** Finishing or skipping setup marks it done and notes the installed version. */
fun afterSetupDone(state: OnboardingState, installedVersionCode: Int): OnboardingState =
    state.copy(setupDone = true, lastSeenVersionCode = installedVersionCode.coerceAtLeast(0))

/** Closing What's New notes the installed version so it does not open again for it. */
fun afterWhatsNewSeen(state: OnboardingState, installedVersionCode: Int): OnboardingState =
    state.copy(setupDone = true, lastSeenVersionCode = installedVersionCode.coerceAtLeast(0))

/** The shortest time the in-app splash stays up, so the start does not flash. */
const val SPLASH_MIN_DURATION_MS = 650L

/** How long the splash still waits after [elapsedMs]. */
fun splashRemainingMs(elapsedMs: Long, minMs: Long = SPLASH_MIN_DURATION_MS): Long =
    (minMs - elapsedMs).coerceAtLeast(0L)

/** The splash can finish once the player is connected and the shortest time has passed. */
fun canFinishSplash(
    playerConnected: Boolean,
    elapsedMs: Long,
    minMs: Long = SPLASH_MIN_DURATION_MS,
): Boolean = playerConnected && elapsedMs >= minMs
