package it.vfsfitvnm.vimusic.ui.screens.settings

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SnapshotMutationPolicy
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.intelligence.IntelligencePreferences
import it.vfsfitvnm.vimusic.personalization.TasteProfileStore
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.WestAnalytics
import it.vfsfitvnm.vimusic.utils.LocalCrashReport
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.query
import it.vfsfitvnm.vimusic.service.PlayerMediaBrowserService
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.updater.AppUpdateManager
import it.vfsfitvnm.vimusic.updater.UpdateBackgroundWorker
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid12
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid6
import it.vfsfitvnm.vimusic.utils.isIgnoringBatteryOptimizations
import it.vfsfitvnm.vimusic.utils.isInvincibilityEnabledKey
import it.vfsfitvnm.vimusic.utils.pauseSearchHistoryKey
import it.vfsfitvnm.vimusic.ui.screens.search.SearchPlays
import it.vfsfitvnm.vimusic.utils.rememberPreference
import it.vfsfitvnm.vimusic.utils.toast
import kotlinx.coroutines.flow.distinctUntilChanged

@SuppressLint("BatteryLife")
@ExperimentalAnimationApi
@Composable
fun OtherSettings() {
    val context = LocalContext.current
    val (colorPalette) = LocalAppearance.current

    var isAndroidAutoEnabled by remember {
        val component = ComponentName(context, PlayerMediaBrowserService::class.java)
        val disabledFlag = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val enabledFlag = PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        mutableStateOf(
            value = context.packageManager.getComponentEnabledSetting(component) == enabledFlag,
            policy = object : SnapshotMutationPolicy<Boolean> {
                override fun equivalent(a: Boolean, b: Boolean): Boolean {
                    context.packageManager.setComponentEnabledSetting(
                        component,
                        if (b) enabledFlag else disabledFlag,
                        PackageManager.DONT_KILL_APP
                    )
                    return a == b
                }
            }
        )
    }

    var isInvincibilityEnabled by rememberPreference(isInvincibilityEnabledKey, false)

    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(context.isIgnoringBatteryOptimizations)
    }

    val activityResultLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            isIgnoringBatteryOptimizations = context.isIgnoringBatteryOptimizations
        }

    Column(
        modifier = Modifier
            .background(colorPalette.background0)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                    .asPaddingValues()
            )
    ) {
        SettingsHeader("Devices & background")

        SettingsGroup("Android Auto") {

            SettingsDescription(text = "Remember to enable \"Unknown sources\" in the Developer Settings of Android Auto.")

            SwitchSettingEntry(
                title = "Android Auto",
                text = "Enable Android Auto support",
                isChecked = isAndroidAutoEnabled,
                onCheckedChange = { isAndroidAutoEnabled = it }
            )

        }

        SettingsGroup("Service lifetime") {

            ImportantSettingsDescription(text = "If battery optimizations are applied, the playback notification can suddenly disappear when paused.")

            if (isAtLeastAndroid12) {
                SettingsDescription(text = "Since Android 12, disabling battery optimizations is required for the \"Invincible service\" option to take effect.")
            }

            SettingsEntry(
                title = "Ignore battery optimizations",
                isEnabled = !isIgnoringBatteryOptimizations,
                text = if (isIgnoringBatteryOptimizations) {
                    "Already unrestricted"
                } else {
                    "Disable background restrictions"
                },
                onClick = {
                    if (!isAtLeastAndroid6) return@SettingsEntry

                    try {
                        activityResultLauncher.launch(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    } catch (e: ActivityNotFoundException) {
                        try {
                            activityResultLauncher.launch(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            )
                        } catch (e: ActivityNotFoundException) {
                            context.toast("Couldn't find battery optimization settings, please whitelist ViMusic manually")
                        }
                    }
                }
            )

            SwitchSettingEntry(
                title = "Invincible service",
                text = "When turning off battery optimizations is not enough",
                isChecked = isInvincibilityEnabled,
                onCheckedChange = { isInvincibilityEnabled = it }
            )
        }
    }
}

@ExperimentalAnimationApi
@Composable
fun PrivacySettings() {
    val context = LocalContext.current
    val prefs = context.preferences
    var intelligenceEnabled by rememberPreference(IntelligencePreferences.ENABLED, true)
    var intelligenceDiscovery by rememberPreference(IntelligencePreferences.DISCOVERY, 35)
    var pauseSearchHistory by rememberPreference(pauseSearchHistoryKey, false)
    var autoCheckUpdates by rememberPreference(AppUpdateManager.PREF_AUTO_CHECK, true)
    var analyticsEnabled by rememberPreference(WestAnalytics.PREF_ENABLED, false)
    var crashEnabled by rememberPreference(LocalCrashReport.PREF_ENABLED, false)
    var reportAvailable by remember { mutableStateOf(LocalCrashReport.read(context).isNotBlank()) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) UpdateBackgroundWorker.schedule(context, autoCheckUpdates)
    }

    val playedCount = SearchPlays.rows(context.preferences,true).size
    val queriesCount by remember<kotlinx.coroutines.flow.Flow<Int>> {
        Database.queriesCount().distinctUntilChanged()
    }.collectAsState(initial = 0)

    val eventsCount by remember<kotlinx.coroutines.flow.Flow<Int>> {
        Database.eventsCount().distinctUntilChanged()
    }.collectAsState(initial = 0)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsHeader("Privacy & history")
        var privateListening by rememberPreference(it.vfsfitvnm.vimusic.InsightsSync.PRIVATE, false)
        SettingsGroup("Listening history") {
            InsightsPrivacySwitch()
            SwitchSettingEntry("Incognito listening", "Exclude private plays from Insights and pause history sync.",
                privateListening, { privateListening = it })
        }
        SettingsGroup("Diagnostics & privacy") {
            SwitchSettingEntry(title = "Optional usage analytics", text = "Off by default. Sends app events and device/app information to Aptabase when enabled.", isChecked = analyticsEnabled, onCheckedChange = { analyticsEnabled = it })
            SwitchSettingEntry(title = "Local crash report", text = "Keep only the latest crash type and stack frames on this device. Nothing is uploaded automatically.", isChecked = crashEnabled, onCheckedChange = { crashEnabled = it; if (!it) { LocalCrashReport.clear(context); reportAvailable = false } })
            SettingsEntry(title = "Share last crash report", text = "Review in your share target. No account, search or playback data is intentionally included.", isEnabled = reportAvailable, onClick = {
                val report = LocalCrashReport.read(context)
                if (report.isNotBlank()) context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, report) }, "Share WEST crash report"))
            })
            SettingsEntry(title = "Delete local crash report", text = "Remove the saved diagnostic report", isEnabled = reportAvailable, onClick = { LocalCrashReport.clear(context); reportAvailable = false })
        }
        SettingsGroup("Search history") {

            SwitchSettingEntry(
                title = "Pause search history",
                text = "Stop saving and showing searches and songs played from search",
                isChecked = pauseSearchHistory,
                onCheckedChange = { pauseSearchHistory = it }
            )

            SettingsEntry(
                title = "Clear search history",
                text = if (queriesCount > 0 || playedCount > 0) {
                    "Delete $queriesCount searches and $playedCount songs from search history"
                } else {
                    "History is empty"
                },
                isEnabled = queriesCount > 0 || playedCount > 0,
                onClick = { context.preferences.edit().remove(SearchPlays.KEY).apply(); query(Database::clearQueries) }
            )

        }

        SettingsGroup("WEST intelligence") {

            SwitchSettingEntry(
                title = "Personalized recommendations",
                text = "Use favorites and listening history to make local music recommendations",
                isChecked = intelligenceEnabled,
                onCheckedChange = { intelligenceEnabled = it }
            )

            ValueSelectorSettingsEntry(
                title = "New music discovery",
                selectedValue = intelligenceDiscovery,
                values = listOf(0, 25, 35, 50, 75, 100),
                onValueSelected = { intelligenceDiscovery = it },
                valueText = { "$it% exploration" }
            )

            SettingsEntry(
                title = "Edit music taste & favorite artists",
                text = "Change your languages, artists, songs and Moodspace preferences",
                onClick = { TasteProfileStore.requestEdit(prefs) }
            )

            SettingsEntry(
                title = "Reset music taste profile",
                text = "Clear onboarding choices without clearing listening history or favorites",
                onClick = { TasteProfileStore.reset(prefs) }
            )

            SettingsEntry(
                title = "Reset WEST Intelligence feedback",
                text = "Clear More like this / Less like this choices; keep your favorites and history",
                onClick = {
                    IntelligencePreferences.reset(prefs)
                    intelligenceDiscovery = 35
                }
            )

        }
        SettingsGroup("Updates") {

            SwitchSettingEntry(
                title = "Automatically check for updates",
                text = "Check on launch, while WEST is open and periodically in the background",
                isChecked = autoCheckUpdates,
                onCheckedChange = { enabled ->
                    autoCheckUpdates = enabled
                    UpdateBackgroundWorker.schedule(context, enabled)
                    if (enabled) AppUpdateManager.maybeAutoCheck(context)
                }
            )

            if (android.os.Build.VERSION.SDK_INT >= 33 && autoCheckUpdates) {
                SettingsEntry(
                    title = "Enable update notifications",
                    text = "Allow WEST to notify you of new releases when the app is closed",
                    onClick = {
                        if (context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            })
                        }
                    }
                )
            }

        }
        SettingsGroup("Existing quick picks") {

            SettingsEntry(
                title = "Reset quick picks",
                text = if (eventsCount > 0) {
                    "Delete $eventsCount playback events"
                } else {
                    "Quick picks are cleared"
                },
                isEnabled = eventsCount > 0,
                onClick = { query(Database::clearEvents) }
            )

        }

    }
}
