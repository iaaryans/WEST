package it.vfsfitvnm.vimusic.ui.screens.settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import it.vfsfitvnm.vimusic.BuildConfig
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.components.themed.IconButton


import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import it.vfsfitvnm.vimusic.WestSync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.compose.routing.RouteHandler
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.ui.components.themed.Scaffold
import it.vfsfitvnm.vimusic.ui.components.themed.Switch
import it.vfsfitvnm.vimusic.ui.components.themed.ValueSelectorDialog
import it.vfsfitvnm.vimusic.ui.screens.globalRoutes
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.color
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold

@ExperimentalFoundationApi
@ExperimentalAnimationApi
@Composable
fun SettingsScreen(initialSection: Int = 0, onSpotify: () -> Unit) {
    var showTogether by remember { mutableStateOf(false) }
    if (showTogether) it.vfsfitvnm.vimusic.together.WestTogetherDialog { showTogether = false }
    val saveableStateHolder = rememberSaveableStateHolder()

    val (tabIndex, onTabChanged) = rememberSaveable {
        mutableStateOf(initialSection)
    }

    RouteHandler(listenToGlobalEmitter = true) {
        globalRoutes()

        host {
            val sections = listOf("Playback & audio", "Appearance & motion", "Storage & backup",
                "Privacy & history", "Devices & background playback", "About & support")
            val hints = listOf("Queue, playback and equalizer", "Theme, text and animations", "Cached media, export and restore",
                "Search history and recommendations", "Android Auto and background service", "Version, feedback and support")
            val insets = LocalPlayerAwareWindowInsets.current
            Column(Modifier.fillMaxSize().padding(insets.asPaddingValues())) {
                val goBack: () -> Unit = { if (tabIndex == 0) pop() else if (tabIndex in 7..8) onTabChanged(3) else onTabChanged(0) }
                androidx.activity.compose.BackHandler(enabled = tabIndex != 0, onBack = goBack)
                CompositionLocalProvider(
                    LocalPlayerAwareWindowInsets provides WindowInsets(0, 0, 0, 0),
                    LocalSettingsBack provides goBack
                ) {
                    saveableStateHolder.SaveableStateProvider(tabIndex) {
                        when (tabIndex) {
                            0 -> SettingsOverview(sections, hints, onTabChanged) { showTogether = true }
                            1 -> PlayerSettings()
                            2 -> AppearanceSettings()
                            3 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                SettingsHeader("Storage & backup")
                                SettingsGroup("Manage data") {
                                    SettingsEntry("Storage", "Manage cached songs and artwork", onClick = { onTabChanged(7) })
                                    SettingsEntry("Backup & restore", "Export or restore your music database", onClick = { onTabChanged(8) })
                                }
                            }
                            4 -> PrivacySettings()
                            5 -> OtherSettings()
                            6 -> About()
                            7 -> CacheSettings()
                            8 -> DatabaseSettings()
                            9 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                SettingsHeader("Account & integrations")
                                SettingsGroup("WEST account") { CloudAccount() }
                                SettingsGroup("Music services") {
                                    SettingsEntry("Spotify", "Import music into WEST", onClick = onSpotify)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOverview(sections: List<String>, hints: List<String>, navigate: (Int) -> Unit, together: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    val back = LocalSettingsBack.current
    val context = LocalContext.current
    val account = if (WestSync.connected)
        com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(context)
    else null
    var query by rememberSaveable { mutableStateOf("") }
    fun matches(vararg text: String) = query.isBlank() || text.any { it.contains(query.trim(), ignoreCase = true) }
    val accountsVisible = matches("Account & integrations Google Spotify profile login sign in switch sign out", account?.email.orEmpty())
    val togetherVisible = matches("WEST Together", "Listen with friends in a shared session")
    val audio = matches(sections[0], hints[0], "Audio quality, current audio stream, codec, sample rate, bitrate, equalizer, volume, Dolby Atmos, playback, queue")
    val storage = matches(sections[2], hints[2], "Downloads, cache, backup, export, restore")
    val general = listOf(1, 3, 4, 5).filter { matches(sections[it], hints[it]) || (it == 3 && matches("Sync listening history & Insights", "Incognito listening")) }

    Column(Modifier.fillMaxSize().background(palette.background0).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Box(Modifier.padding(top = 10.dp, bottom = 16.dp).size(44.dp).clip(CircleShape)
                .background(palette.background1).clickable(onClickLabel = "Back", onClick = back),
                contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.chevron_back), "Back", Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(palette.text))
            }
            BasicText("Settings", style = type.xxl.semiBold.copy(fontSize = 33.sp))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(palette.background1)
                .padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(painterResource(R.drawable.search), null, Modifier.size(19.dp),
                    colorFilter = ColorFilter.tint(palette.textSecondary))
                BasicTextField(query, { query = it }, Modifier.weight(1f), singleLine = true,
                    textStyle = type.s, cursorBrush = SolidColor(palette.accent),
                    decorationBox = { input ->
                        Box {
                            if (query.isEmpty()) BasicText("Search settings", style = type.s.secondary)
                            input()
                        }
                    })
                if (query.isNotEmpty()) Image(painterResource(R.drawable.close), "Clear search",
                    Modifier.size(24.dp).clickable { query = "" }, colorFilter = ColorFilter.tint(palette.text))
            }
            Spacer(Modifier.height(14.dp))
        }
        val login = rememberWestLogin()
        if (accountsVisible && WestSync.available && !WestSync.connected) {
            SettingsGroup("WEST account") {
                SettingsEntry("Continue with Google",
                    "Automatically sync your library and listening history", onClick = login)
            }
        }
        if (accountsVisible || togetherVisible) SettingsGroup("") {
            if (accountsVisible) SettingsEntry("Account & integrations",
                account?.email ?: if (WestSync.available) "Google sign-in and WEST Cloud" else "Local library · Cloud unavailable", onClick = { navigate(9) })
            if (togetherVisible) SettingsEntry("WEST Together", "Listen with friends in a shared session", onClick = together)
        }
        if (audio) SettingsGroup("Audio & playback") {
            SettingsEntry(sections[0], hints[0], onClick = { navigate(1) })
        }
        if (storage || general.isNotEmpty()) SettingsGroup("Preferences") {
            if (storage) SettingsEntry(sections[2], hints[2], onClick = { navigate(3) })
            general.forEach { index -> SettingsEntry(sections[index], hints[index], onClick = { navigate(index + 1) }) }
        }
        if (!accountsVisible && !togetherVisible && !audio && !storage && general.isEmpty()) {
            BasicText("No matching settings", style = type.s.secondary, modifier = Modifier.padding(20.dp))
        }
        if (query.isBlank()) SettingsBrand(Modifier.padding(top = 20.dp, bottom = 24.dp), showVersion = true)
    }
}

@Composable
inline fun <reified T : Enum<T>> EnumValueSelectorSettingsEntry(
    title: String,
    selectedValue: T,
    crossinline onValueSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    crossinline valueText: (T) -> String = Enum<T>::name,
    noinline trailingContent: (@Composable () -> Unit)? = null
) {
    ValueSelectorSettingsEntry(
        title = title,
        selectedValue = selectedValue,
        values = enumValues<T>().toList(),
        onValueSelected = onValueSelected,
        modifier = modifier,
        isEnabled = isEnabled,
        valueText = valueText,
        trailingContent = trailingContent,
    )
}

@Composable
inline fun <T> ValueSelectorSettingsEntry(
    title: String,
    selectedValue: T,
    values: List<T>,
    crossinline onValueSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    crossinline valueText: (T) -> String = { it.toString() },
    noinline trailingContent: (@Composable () -> Unit)? = null
) {
    var isShowingDialog by remember {
        mutableStateOf(false)
    }

    if (isShowingDialog) {
        ValueSelectorDialog(
            onDismiss = { isShowingDialog = false },
            title = title,
            selectedValue = selectedValue,
            values = values,
            onValueSelected = onValueSelected,
            valueText = valueText
        )
    }

    SettingsEntry(
        title = title,
        text = valueText(selectedValue),
        modifier = modifier,
        isEnabled = isEnabled,
        onClick = { isShowingDialog = true },
        trailingContent = trailingContent
    )
}

@Composable
fun SwitchSettingEntry(
    title: String,
    text: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true
) {
    SettingsEntry(
        title = title,
        text = text,
        isEnabled = isEnabled,
        onClick = { onCheckedChange(!isChecked) },
        trailingContent = { SettingsToggle(isChecked) },
        modifier = modifier,
        checked = isChecked
    )
}

private val LocalSettingsBack = staticCompositionLocalOf<() -> Unit> { {} }
private val LocalSettingsGrouped = staticCompositionLocalOf { false }

@Composable
internal fun SettingsHeader(title: String) {
    val (palette, type) = LocalAppearance.current
    val back = LocalSettingsBack.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(palette.background1)
            .clickable(onClickLabel = "Back", onClick = back), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.chevron_back), "Back", Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(palette.text))
        }
        BasicText(title, style = type.l.semiBold, modifier = Modifier.weight(1f))
    }
}

@Composable
internal fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    val palette = LocalAppearance.current.colorPalette
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title.isNotBlank()) SettingsEntryGroupText(title)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.background2),
            verticalArrangement = Arrangement.spacedBy(1.dp)) {
            CompositionLocalProvider(LocalSettingsGrouped provides true) { content() }
        }
    }
}

@Composable
internal fun SettingsBrand(modifier: Modifier = Modifier, showVersion: Boolean = true) {
    val (palette, type) = LocalAppearance.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(if (palette.isDark) R.drawable.west_logo_wordmark_dark else R.drawable.west_logo_wordmark_light),
            "WEST", Modifier.width(112.dp).height(38.dp), contentScale = ContentScale.Fit)
        if (showVersion) BasicText("v${BuildConfig.VERSION_NAME}", style = type.xxs.secondary)
    }
}

private fun settingsIcon(title: String): Int? = when (title) {
    "Account & integrations" -> R.drawable.person
    "WEST Together" -> R.drawable.radio
    "Playback & audio", "Equalizer" -> R.drawable.equalizer
    "Appearance & motion" -> R.drawable.color_palette
    "Storage & backup", "Storage" -> R.drawable.server
    "Backup & restore", "Restore" -> R.drawable.sync
    "Backup" -> R.drawable.download
    "Privacy & history" -> R.drawable.bookmark
    "Devices & background playback" -> R.drawable.radio
    "About & support" -> R.drawable.information
    "Check for updates" -> R.drawable.download
    "Aaryan" -> R.drawable.person
    "Adarsh", "Adarsh Singh" -> R.drawable.person
    "Jitpaul Baishya" -> R.drawable.color_palette
    else -> null
}

@Composable
private fun SettingsToggle(checked: Boolean) {
    val palette = LocalAppearance.current.colorPalette
    Box(Modifier.size(width = 42.dp, height = 24.dp).clip(CircleShape)
        .background(if (checked) palette.accent else palette.text.copy(alpha = 0.16f))
        .padding(3.dp), contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.size(18.dp).background(
            if (checked) palette.onAccent else palette.textSecondary, CircleShape))
    }
}

@Composable
fun SettingsEntry(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)?,
    isEnabled: Boolean = true,
    checked: Boolean? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val (palette, typography) = LocalAppearance.current
    val grouped = LocalSettingsGrouped.current
    val outer = if (grouped) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 3.dp)
        .clip(RoundedCornerShape(16.dp))
    val interaction = when {
        onClick == null -> Modifier
        checked == null -> Modifier.clickable(enabled = isEnabled, onClick = onClick)
        else -> Modifier.toggleable(value = checked, enabled = isEnabled, role = Role.Switch, onValueChange = { onClick() })
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.then(outer).fillMaxWidth().background(palette.background1)
            .then(interaction).alpha(if (isEnabled) 1f else 0.5f)
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        settingsIcon(title)?.let { icon ->
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                .background(palette.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Image(painterResource(icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(palette.accent))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText(title, style = typography.xs.semiBold.copy(color = palette.text))
            if (text.isNotBlank()) BasicText(text, style = typography.xxs.copy(color = palette.textSecondary))
        }
        if (trailingContent != null) trailingContent()
        else if (onClick != null) Image(painterResource(R.drawable.chevron_forward), null, Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(palette.textSecondary))
    }
}

@Composable
fun SettingsDescription(
    text: String,
    modifier: Modifier = Modifier,
) {
    val (_, typography) = LocalAppearance.current
    val grouped = LocalSettingsGrouped.current
    BasicText(text, style = typography.xxs.secondary,
        modifier = modifier.padding(horizontal = if (grouped) 14.dp else 20.dp, vertical = 10.dp))
}

@Composable
fun ImportantSettingsDescription(
    text: String,
    modifier: Modifier = Modifier,
) {
    val (palette, typography) = LocalAppearance.current
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(12.dp)).background(palette.red.copy(alpha = 0.10f)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Image(painterResource(R.drawable.alert_circle), null, Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(palette.red))
        BasicText(text, style = typography.xxs.copy(color = palette.red), modifier = Modifier.weight(1f))
    }
}

@Composable
fun SettingsEntryGroupText(
    title: String,
    modifier: Modifier = Modifier,
) {
    val (colorPalette, typography) = LocalAppearance.current

    BasicText(
        text = title,
        style = typography.xxs.semiBold.copy(colorPalette.accent),
        modifier = modifier
            .padding(horizontal = 4.dp)
    )
}

@Composable
fun SettingsGroupSpacer(
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier
            .height(8.dp)
    )
}
