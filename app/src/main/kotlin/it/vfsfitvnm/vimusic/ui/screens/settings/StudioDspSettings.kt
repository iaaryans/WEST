package it.vfsfitvnm.vimusic.ui.screens.settings

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import it.vfsfitvnm.vimusic.audio.*
import it.vfsfitvnm.vimusic.utils.rememberPreference

@Composable
internal fun StudioDspSettings(enabled: Boolean) {
    var raw by rememberPreference(studioEqKey,List(10){0}.joinToString(","))
    var balance by rememberPreference(studioBalanceKey,0)
    var mono by rememberPreference(studioMonoKey,false)
    var preamp by rememberPreference(studioPreampKey,0)
    var bass by rememberPreference(studioBassKey,0)
    var vocal by rememberPreference(studioVocalKey,0)
    var frequency by rememberPreference(studioFrequencyKey,1000)
    var paramGain by rememberPreference(studioParamGainKey,0)
    var q by rememberPreference(studioQKey,140)
    var crossfeed by rememberPreference(studioCrossfeedKey,0)
    var eqExpanded by rememberSaveable { mutableStateOf(false) }
    var paramExpanded by rememberSaveable { mutableStateOf(false) }
    val presets = linkedMapOf(
        "Original" to List(10){0},
        "Balanced" to listOf(0,0,-1,-1,0,0,1,1,0,0),
        "Deep Bass" to listOf(4,4,2,0,0,0,0,0,0,0),
        "Vocal" to listOf(-2,-2,-1,0,1,2,2,1,0,0),
        "Acoustic" to listOf(0,0,0,0,0,1,1,2,1,0),
        "Rock" to listOf(2,2,1,0,-1,0,1,2,1,0)
    )
    val bands = parseStudioBands(raw)
    val preset = presets.entries.firstOrNull { it.value == bands }?.key ?: "Custom"
    SettingsDescription(if (enabled) "WEST SOUND CONTROLS" else "WEST SOUND CONTROLS · bypassed in Original mode")
    ValueSelectorSettingsEntry("Sound profile",preset,presets.keys.toList()+"Custom",
        onValueSelected = { choice -> presets[choice]?.let { raw=it.joinToString(",") }; if(choice=="Custom") eqExpanded=true },
        isEnabled=enabled)
    SettingsEntry("Graphic equalizer",if(bands.all{it==0}) "Flat" else preset,onClick={eqExpanded=!eqExpanded},isEnabled=enabled)
    if (eqExpanded) studioBandHz.forEachIndexed { i,hz ->
        ValueSelectorSettingsEntry(if(hz>=1000) "${hz/1000f} kHz" else "$hz Hz",bands[i],(-6..6).toList(),
            onValueSelected={ raw=bands.toMutableList().apply{this[i]=it}.joinToString(",") },
            valueText={"$it dB"},isEnabled=enabled)
    }
    SettingsEntry("Parametric EQ","One adjustable band",onClick={paramExpanded=!paramExpanded},isEnabled=enabled)
    if(paramExpanded) {
        ValueSelectorSettingsEntry("Frequency",frequency,listOf(31,63,125,250,500,1000,2000,4000,8000,16000),onValueSelected={frequency=it},valueText={"$it Hz"},isEnabled=enabled)
        ValueSelectorSettingsEntry("Gain",paramGain,(-6..6).toList(),onValueSelected={paramGain=it},valueText={"$it dB"},isEnabled=enabled)
        ValueSelectorSettingsEntry("Q factor",q,listOf(50,70,100,140,200,300,400),onValueSelected={q=it},valueText={(it/100f).toString()},isEnabled=enabled)
    }
    ValueSelectorSettingsEntry("Bass",bass,(0..6).toList(),onValueSelected={bass=it},valueText={"$it dB"},isEnabled=enabled)
    ValueSelectorSettingsEntry("Vocal clarity",vocal,(0..6).toList(),onValueSelected={vocal=it},valueText={"$it dB"},isEnabled=enabled)
    ValueSelectorSettingsEntry("Headphone crossfeed",crossfeed,(0..30 step 5).toList(),onValueSelected={crossfeed=it},valueText={"$it%"},isEnabled=enabled)
    ValueSelectorSettingsEntry("Audio balance",balance,(-100..100 step 10).toList(),onValueSelected={balance=it},valueText={
        when { it<0 -> "${-it}% left"; it>0 -> "$it% right"; else -> "Center" }
    },isEnabled=enabled)
    SwitchSettingEntry("Mono audio","",mono,onCheckedChange={mono=it},isEnabled=enabled)
    ValueSelectorSettingsEntry("Preamp",preamp,(-12..0).toList(),onValueSelected={preamp=it},valueText={"$it dB"},isEnabled=enabled)
    SettingsEntry("Reset WEST sound","",onClick={
        raw=List(10){0}.joinToString(","); balance=0; mono=false; preamp=0; bass=0; vocal=0; frequency=1000; paramGain=0; q=140; crossfeed=0
    })
    SettingsDescription("Optional stereo PCM effects only. Bypassed in Original mode and Listen Together. Headroom reduces clipping risk; crossfeed is not Dolby Atmos.")
}
