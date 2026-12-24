package dev.moh23rd.glassplayer.onboarding

import android.content.Context

/**
 * Saves the Segment 17 onboarding state: whether the setup wizard is done, the
 * last version code noted by What's New, and the wizard page for a resume
 * after the activity is recreated (for example after a language change).
 */
object OnboardingStore {
    private const val PREFS = "glass_player_onboarding"
    private const val KEY_SETUP_DONE = "setup_done"
    private const val KEY_LAST_SEEN = "last_seen_version_code"
    private const val KEY_WIZARD_STEP = "wizard_step"

    /** True when the app was just installed and never updated. */
    fun isFreshInstall(context: Context): Boolean = runCatching {
        val info = packageInfo(context)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(true)

    /** The installed version code. */
    fun versionCode(context: Context): Int = runCatching {
        packageInfo(context).longVersionCode.toInt()
    }.getOrDefault(1)

    /** The installed version name, such as "1.1". */
    fun versionName(context: Context): String = runCatching {
        packageInfo(context).versionName?.takeIf { it.isNotBlank() } ?: "1.0"
    }.getOrDefault("1.0")

    /** Reads the saved onboarding state and fills in the upgrade case. */
    fun state(context: Context): OnboardingState {
        val prefs = prefs(context)
        val setupDone = if (prefs.contains(KEY_SETUP_DONE)) {
            prefs.getBoolean(KEY_SETUP_DONE, false)
        } else {
            null
        }
        return onboardingStateFor(
            setupDone = setupDone,
            lastSeenVersionCode = prefs.getInt(KEY_LAST_SEEN, 0),
            freshInstall = isFreshInstall(context),
        )
    }

    /** Marks setup done, notes the installed version and forgets the wizard page. */
    fun markSetupDone(context: Context, installedVersionCode: Int = versionCode(context)) {
        prefs(context).edit()
            .putBoolean(KEY_SETUP_DONE, true)
            .putInt(KEY_LAST_SEEN, installedVersionCode)
            .putInt(KEY_WIZARD_STEP, 0)
            .apply()
    }

    /** Notes the installed version after What's New closes. */
    fun markWhatsNewSeen(context: Context, installedVersionCode: Int = versionCode(context)) {
        prefs(context).edit()
            .putBoolean(KEY_SETUP_DONE, true)
            .putInt(KEY_LAST_SEEN, installedVersionCode)
            .apply()
    }

    /** The saved setup wizard page, for a resume after recreation. */
    fun wizardStep(context: Context): Int =
        prefs(context).getInt(KEY_WIZARD_STEP, 0).coerceIn(0, SetupStep.lastIndex)

    /** Saves the setup wizard page. */
    fun setWizardStep(context: Context, position: Int) {
        prefs(context).edit().putInt(KEY_WIZARD_STEP, position.coerceIn(0, SetupStep.lastIndex)).apply()
    }

    private fun packageInfo(context: Context) =
        context.applicationContext.packageManager.getPackageInfo(context.packageName, 0)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
