package it.vfsfitvnm.vimusic

import android.content.*
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import it.vfsfitvnm.vimusic.sharing.songShareLink
import it.vfsfitvnm.vimusic.utils.asMediaItem
import it.vfsfitvnm.vimusic.ui.performance.MusicBrowseCache
import java.time.*
import java.io.File
import kotlin.math.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal object Frost {
    var open by mutableStateOf(false)
    var globe by mutableStateOf(false)
    var level by mutableStateOf(0)
    var hour by mutableStateOf(12)
    var wind=0f
    var taps=0
    var last=0L
    var storm=0L
    var chime:((Int)->Unit)?=null
    fun touch(){
        val now=android.os.SystemClock.elapsedRealtime()
        taps=if(now-last>650) 1 else taps+1
        last=now
        if(taps>=5){ storm=now+6500; taps=0 }
        chime?.invoke(1)
    }
}
private val cream=Color(0xffffd999)
private val fog=Color(0xffd1dded)
@Composable private fun Label(text:String,size:Int=14,color:Color=fog) {
    BasicText(text,style=TextStyle(color=color,fontSize=size.sp,lineHeight=(size+6).sp,
        fontWeight=if(size>=17) FontWeight.Bold else FontWeight.Normal))
}
@Composable private fun Action(text:String,modifier:Modifier=Modifier,click:()->Unit) {
    Box(modifier.background(Color(0xff293750),RoundedCornerShape(14.dp)).clickable(onClick=click)
        .padding(horizontal=13.dp,vertical=12.dp)) { Label(text,14,cream) }
}
private fun share(c:Context,title:String,lines:String,gift:String?=null){
    fun safe(s:String)=android.text.TextUtils.htmlEncode(s)
    val html="""<!doctype html><html><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>WEST Winter</title><style>body{margin:0;background:radial-gradient(ellipse at top,#355969,#0f1326 75%);color:white;display:grid;min-height:100vh;place-items:center;text-align:center;font:18px/1.55 system-ui}
    main{max-width:480px;padding:8%;overflow-wrap:anywhere}p{white-space:pre-wrap}b,a,summary{color:#ffdc99}summary{cursor:pointer;padding:24px}h1{line-height:1.12}i{display:block;font-size:42px;animation:float 3s ease-in-out infinite alternate}
    @keyframes float{to{transform:translateY(-14px) rotate(12deg)}}@keyframes rise{from{opacity:0;transform:translateY(18px)}}section{animation:rise 1.3s both}
    @media(prefers-reduced-motion:reduce){*{animation:none!important}}</style><main><i>❄</i><b>WEST · WINTER 26/27</b>"""+
        (if(gift!=null) "<details><summary>🎁 Unwrap a song</summary>" else "")+
        "<section><h1>"+safe(title)+"</h1><p>"+safe(lines)+"</p>"+
        (if(gift!=null) "<a href=\""+safe(gift)+"\">Listen on WEST ↗</a>" else "")+
        "</section>"+(if(gift!=null) "</details>" else "")+"</main></html>"
    runCatching {
        val dir=File(c.cacheDir,"shared").apply{mkdirs()}
        dir.listFiles()?.filter { it.name.startsWith("Winter-") && it.extension=="html" && System.currentTimeMillis()-it.lastModified()>86400000L }?.forEach { it.delete() }
        val file=File(dir,"Winter-"+java.util.UUID.randomUUID()+".html").apply{writeText(html)}
        val uri=FileProvider.getUriForFile(c,c.packageName+".fileprovider",file)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{
            type="text/html";putExtra(Intent.EXTRA_STREAM,uri);clipData=ClipData.newRawUri("WEST",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        },"Share winter card"))
    }.onFailure { Toast.makeText(c,"Could not open sharing",Toast.LENGTH_SHORT).show() }
}

@Composable
internal fun WinterStudio() {
    val c=LocalContext.current
    val prefs=remember(c){c.getSharedPreferences("winter26",0)}
    val binder=LocalPlayerServiceBinder.current
    val zone=ZoneId.systemDefault()
    val events by remember(zone) { Database.winterPlays(Journey.first.atStartOfDay(zone).toInstant().toEpochMilli(),
        Journey.first.plusDays(15).atStartOfDay(zone).toInstant().toEpochMilli()) }.collectAsState(emptyList())
    val total=remember<Long>(events){events.sumOf { it.playTime }}
    SideEffect { Frost.level=Journey.level(total) }
    if(!Frost.open) return
    val scope=rememberCoroutineScope()
    val songs by remember { Database.songsByPlayTimeDesc() }.collectAsState(emptyList())
    val ranked=remember(songs){songs.filter { it.totalPlayTimeMs>0 || it.likedAt!=null }.take(60)}
    val artist=remember(ranked){ranked.filter { !it.artistsText.isNullOrBlank() }.groupBy { it.artistsText }.maxByOrNull { it.value.sumOf { s->s.totalPlayTimeMs } }?.key}
    val top=remember(events){events.groupBy { it.songId }.values.maxByOrNull { it.size }?.first()?.title}
    val stars=ranked.take(7)
    val stamp=remember(events){events.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }.toSet()}
    val night=remember<Long>(events, zone){events.sumOf { Journey.nightMs(it.timestamp,it.playTime,zone) }}
    val fav=remember(events){events.filter { !it.artistsText.isNullOrBlank() }.groupBy { it.artistsText }.maxByOrNull { it.value.sumOf { p->p.playTime } }?.key}
    val identity=when { total==0L -> "Your winter awaits"; night*3>total -> "Midnight listener"; events.map { it.songId }.distinct().size*2>events.size -> "Snow explorer"; else -> "Winter loyalist" }
    val story="Listening time   "+total/60000+" min\nMidnight   "+night/60000+" min\nTop track   "+(top?:"—")+"\nTop artist   "+(fav?:"—")+"\nPassport   "+stamp.size+" / 15"
    var page by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var envelope by remember { mutableStateOf(prefs.getString("capsule",null)) }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound",false)) }
    var outfit by remember { mutableStateOf(prefs.getInt("outfit",0)) }
    val current=binder?.player?.currentMediaItem
    val favouriteMood=remember(ranked) {
        ranked.groupBy { Journey.weather(it.title) }.filterKeys { it!=0 }.maxByOrNull { group -> group.value.sumOf { it.totalPlayTimeMs } }?.key
    }
    val moodName=listOf("winter","dance","slow","lo-fi","romantic","energetic")[favouriteMood ?: 0]
    val day=Season.day
    val active=day in 0..14
    fun play(id:String) {
        scope.launch {
            val song=Database.song(id).first()
            if(song!=null && binder!=null){ binder.playSmartQueue(song.asMediaItem); Frost.open=false }
            else status="Track unavailable"
        }
    }
    fun discover(q:String) {
        status="Finding songs…"
        scope.launch {
            try {
                val mix=MusicBrowseCache.songs(q).map { it.asMediaItem }
                if(mix.isNotEmpty() && binder!=null) { binder.playSmartQueue(mix.first(),mix); Frost.open=false }
                else status="No tracks available"
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
              catch(_:Exception){status="Music unavailable offline"}
        }
    }
    Dialog(onDismissRequest={Frost.open=false}) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.84f).background(Brush.verticalGradient(listOf(Color(0xff20354b),Color(0xff101627))),RoundedCornerShape(26.dp)).padding(17.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                Label("WEST Winter",21,Color.White); Action("Close"){Frost.open=false}
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Journey","Stars","Wrapped","Gifts","Frosty").forEachIndexed { i,label->Action(if(page==i) "• "+label else label){page=i;status=""} }
            }
            key(page) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(11.dp)){
                    when(page) {
                        0 -> {
                            Label(if(day==6) "Merry Christmas!" else if(day==14) "Until next winter" else "Winter passport",20,cream)
                            if(active) Label("Day "+(day+1)+"  ·  "+WinterCycle.mix(day)?.first,14,cream)
                            Label(if(artist!=null) "Frosty remembers your love for $artist." else "Listen for over 30 seconds to collect a stamp.")
                            repeat(3){ row-> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                                repeat(5){ col->
                                    val date=Journey.first.plusDays((row*5+col).toLong())
                                    Box(Modifier.size(39.dp).background(if(date in stamp) cream else Color(0xff34465d),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
                                        Label(date.dayOfMonth.toString(),14,if(date in stamp) Color.Black else fog)
                                    }
                                }
                            }}
                            Label("19 Dec 2026 – 2 Jan 2027  ·  "+stamp.size+" days",12)
                            Label("Listening journey",18,Color.White)
                            Label("Recorded plays  ·  "+total/60000+" min")
                            Journey.rewards.forEachIndexed { i,r-> Label((if(i<Frost.level) "✓  " else "○  ")+r+"   "+Journey.limits[i]+" min",14,if(i<Frost.level) cream else fog) }
                            if(day==6 && artist!=null) Action("Your Christmas mix  ·  "+artist){discover(artist+" "+moodName+" Christmas songs")}
                            if(active) WinterCycle.mix(day)?.let { mix -> Action("Play today’s mix  ·  "+mix.first){discover(mix.second)} }
                            if(active && Frost.hour<3) Action("Midnight Club  ·  Play"){discover("midnight chill ambient slow songs")}
                        }
                        1 -> {
                            Label("Your constellation",19,cream)
                            if(stars.isEmpty()) Label("Play or like songs to build your sky.")
                            else {
                                val points=listOf(.12f to .49f,.29f to .19f,.49f to .42f,.74f to .18f,.86f to .57f,.56f to .82f,.27f to .77f)
                                BoxWithConstraints(Modifier.fillMaxWidth().height(210.dp)) {
                                    val ww=maxWidth;val hh=maxHeight
                                    Canvas(Modifier.fillMaxSize()) {
                                        fun pos(i:Int)=Offset(points[i].first*size.width,points[i].second*size.height)
                                        for(i in 1 until stars.size) drawLine(fog.copy(alpha=.36f),pos(i-1),pos(i),2f)
                                    }
                                    stars.forEachIndexed { i,s->
                                        Box(Modifier.offset(ww*points[i].first-20.dp,hh*points[i].second-20.dp).size(40.dp)
                                            .background(Color(0xff35536a),RoundedCornerShape(20.dp)).clickable { play(s.id) },contentAlignment=Alignment.Center){Label("✦"+(i+1),13,cream)}
                                    }
                                }
                                stars.forEachIndexed { i,s->Action((i+1).toString()+"  "+s.title+"  ·  "+s.artistsText.orEmpty()){play(s.id)} }
                            }
                            artist?.let { name -> Action("Frosty’s picks  ·  "+name){discover(name+" "+moodName+if(day==6) " Christmas acoustic songs" else " best songs")} }
                        }
                        2 -> {
                            Label(identity,21,cream)
                            if(total>0) {
                                Label(story,16)
                                Label("Based on completed listening events over 30 seconds. Midnight time is estimated from event end times.",12)
                                Action("Share animated story"){share(c,identity,story)}
                                if(Frost.level>=6) Action("Share gold souvenir"){share(c,"Golden Winter ✦",story)}
                            } else Label("Your real festival history will appear here. Preview dates do not change the listening log.")
                        }
                        3 -> {
                            Label("Gift a song",19,cream)
                            Label(current?.mediaMetadata?.title?.toString()?:"Select a song in the player first.")
                            BasicTextField(message,{message=it.take(240)},modifier=Modifier.fillMaxWidth().background(Color(0xff35465b),RoundedCornerShape(12.dp)).padding(14.dp),
                                textStyle=TextStyle(color=Color.White,fontSize=16.sp),cursorBrush=SolidColor(cream),
                                decorationBox={ field-> if(message.isEmpty()) Label("Your message…"); field() })
                            if(current!=null) {
                                val link=songShareLink(current.mediaId)
                                if(link!=null) Action("Share unwrap card"){ Frost.chime?.invoke(2);share(c,current.mediaMetadata.title.toString(),message,link) }
                                else Label("This song has no shareable WEST link.")
                            }
                            Label("Christmas capsule",18,cream)
                            Label("Stored only on this installation. Uses the real device date. Clearing app data removes it.",12)
                            if(envelope==null && current!=null) {
                                val unlock=Journey.unlock(LocalDate.now())
                                Action("Seal until "+unlock) {
                                    val data=org.json.JSONObject().put("day",unlock.toString()).put("id",current.mediaId)
                                        .put("title",current.mediaMetadata.title.toString()).put("note",message).toString()
                                    prefs.edit().putString("capsule",data).apply();envelope=data;message="";Frost.chime?.invoke(2)
                                }
                            }
                            envelope?.let { raw->
                                val data=org.json.JSONObject(raw)
                                if(LocalDate.now().toString()>=data.getString("day")) {
                                    Label(data.getString("note"))
                                    Action("Play "+data.getString("title")){play(data.getString("id"))}
                                    Action("Remove opened capsule"){prefs.edit().remove("capsule").apply();envelope=null}
                                } else Label("Sealed until "+data.getString("day"))
                            }
                        }
                        else -> {
                            Label("Frosty’s corner",19,cream)
                            if(active) {
                                Action("Snow globe  ·  "+if(Frost.globe) "On" else "Off"){ Frost.globe=!Frost.globe;prefs.edit().putBoolean("globe",Frost.globe).apply() }
                                Action("Winter sounds  ·  "+if(sound) "On" else "Off"){sound=!sound;prefs.edit().putBoolean("sound",sound).apply();Frost.chime?.invoke(1)}
                                Action("Scarf  ·  "+listOf("Seasonal","Ruby","Mint","Blue")[outfit]){ outfit=(outfit+1)%4;prefs.edit().putInt("outfit",outfit).apply() }
                                Label("Drag Frosty along the snowbank. Shake gently or tap WEST five times for a storm. Snow globe appears in Now Playing.")
                            }
                            val favorite=listOf("Smile","Dance","Drag","Shiver").maxByOrNull { prefs.getInt(it,0) }
                            if(favorite!=null && prefs.getInt(favorite,0)>0) Label("Favourite interaction  ·  "+favorite)
                        }
                    }
                    if(status.isNotBlank()) Label(status)
                }
            }
        }
    }
}
