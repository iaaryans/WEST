package it.vfsfitvnm.vimusic

import androidx.compose.runtime.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.*
import kotlinx.coroutines.delay

internal object Season {
    val preview = BuildConfig.APPLICATION_ID.endsWith(".winter2026")
    var day by mutableStateOf(if(preview) 0 else WinterClock.dayAt(java.time.LocalDateTime.now()))
    var phase by mutableStateOf(0f)
    var foreground by mutableStateOf(false)
    var motion by mutableStateOf(true)
    var playing by mutableStateOf(false)
    var quiet by mutableStateOf(false)
    var home by mutableStateOf(false)
    var expanded = false
    var artTint = 0
    fun title() = when(day) {
        in 0..4 -> "Winter Wonderland"
        5 -> "Christmas Eve"
        6 -> "Merry Christmas"
        in 7..10 -> "Frozen Nights"
        11,12 -> "Road to 2027"
        13,14 -> "Happy New Year 2027"
        else -> ""
    }
}

// Transparent gutters in both 917 x 220 WEST wordmark assets.
private val barEdges = intArrayOf(685,732,775,818,866,917)
private val barCenters = intArrayOf(123,122,119,118,119)

internal fun Modifier.winterLogo() = drawWithContent {
    if (!Season.playing || !Season.motion || !Season.foreground || Season.day !in 0..14) {
        drawContent()
        return@drawWithContent
    }
    val unit = min(size.width / 917f, size.height / 220f)
    val x = if(layoutDirection == LayoutDirection.Rtl) size.width-917*unit else 0f
    val y = (size.height-220*unit)/2f
    // Draw the letters exactly once, at the same position as the paused image.
    clipRect(right=x+barEdges.first()*unit) { this@drawWithContent.drawContent() }
    val seconds=Season.phase
    for(i in barCenters.indices) {
        val factor = WaveMotion.height(i,seconds)
        clipRect(left=x+barEdges[i]*unit,right=x+barEdges[i+1]*unit) {
            scale(1f,factor,Offset(x,y+barCenters[i]*unit)) {
                this@drawWithContent.drawContent()
            }
        }
    }
}

@Composable
internal fun WinterScene(together:Boolean=false,roomCode:String="",connected:Set<String> = emptySet()) {
    val d=Season.day
    if(d !in 0..14) return
    val snowball by it.vfsfitvnm.vimusic.together.WestTogether.snowball.collectAsState()
    val diagnostics by it.vfsfitvnm.vimusic.together.WestTogether.diagnostics.collectAsState()
    var previous by remember(roomCode) { mutableStateOf(emptySet<String>()) }
    var arrival by remember(roomCode) { mutableStateOf(-5000L) }
    LaunchedEffect(connected,roomCode) {
        if(roomCode.isNotBlank() && (connected-previous).isNotEmpty()) arrival=android.os.SystemClock.elapsedRealtime()
        previous=connected
    }
    var tick by remember { mutableStateOf(0f) }
    LaunchedEffect(Season.foreground,Season.motion,Season.quiet) {
        if(Season.foreground && Season.motion) while(true) {
            val step = if(Season.quiet) 72L else 33L
            delay(step)
            tick+=step*.001f
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t=tick
        val w=size.width
        val h=size.height
        val ice=Color(0xffbcefff)
        val gold=Color(0xffffcd71)
        if(d in 7..10) repeat(3) { j ->
            repeat(64) { i ->
                drawCircle((if(j==1) Color(0xffab81ff) else Color(0xff53ffce)).copy(alpha=.018f),
                    w*.103f, Offset(w*i/63,h*(.16f+.06f*j+.06f*sin(i*.114f+t*.65f+j))))
            }
        }
        if(d<=6 && !together) {
            repeat(11) { i ->
                val x=w*i/10
                val y=h*(.94f-.042f*cos(i*7f))
                repeat(3) { k -> drawLine(ice.copy(alpha=.12f),Offset(x,y-w*.12f+k*w*.028f),
                    Offset(x,y-w*.11f+k*w*.028f),w*(.045f+.022f*k)) }
            }
            if(d>=5) {
                val x=w*.72f; val y=h*.86f
                drawRect(Color(0xff58403b),Offset(x,y),androidx.compose.ui.geometry.Size(.17f*w,.11f*w))
                repeat(18) { k -> drawLine(ice,Offset(x+w*(.085f-.006f*k),y-.08f*w+k*w*.0045f),
                    Offset(x+w*(.085f+.006f*k),y-.08f*w+k*w*.0045f),2.dp.toPx()) }
                drawCircle(gold,.022f*w,Offset(x+.086f*w,y+.052f*w))
            }
        }
        if(d>=11) repeat(3) { j ->
            val u=(t*.44f+j*.33f)%1f
            repeat(24) { k ->
                val a=k*.2618f
                drawCircle(gold.copy(alpha=.7f*(1-u)),1.6.dp.toPx(),Offset(w*(.19f+j*.3f+.26f*u*cos(a)),h*.19f+.26f*w*u*sin(a)+w*.08f*u*u))
            }
        }
        repeat(if(together || Season.quiet) 22 else 58) { i ->
            drawCircle((if(d>=11) gold else ice).copy(alpha=.42f),(.6f+i%4*.42f).dp.toPx(),
                Offset(w*((i*.618f+.03f*sin(t+i)+1)%1),h*((i*.387f+t*(.021f+.009f*(i%5)))%1)))
        }
        if(together && roomCode.isNotBlank() && Season.motion && tick>=0f) {
            val now=android.os.SystemClock.elapsedRealtime()
            val age=(now-arrival)/1400f
            val offset=diagnostics.offsetMs
            val synced=if(offset!=null) now+offset else System.currentTimeMillis()
            val flight=(synced-snowball)/1450f
            if(flight in 0f..1f) {
                val spot=Offset(w*(.08f+.84f*flight),h*(.43f-.29f*sin(flight*3.14159f)))
                drawCircle(Color.White,11.dp.toPx(),spot)
                repeat(12) { i->drawCircle(ice,1.5.dp.toPx(),spot-Offset(i*5.dp.toPx(),sin(i*7f)*9.dp.toPx())) }
            }
            val cycle=(synced%15000L)/2400f
            for(u in listOf(age,cycle)) if(u in 0f..1f) repeat(40) { i ->
                val angle=i*.15708f
                val radius=w*u*(.16f+i%5*.055f)
                drawCircle((if(i%2==0) gold else Color.White).copy(alpha=1-u),2.dp.toPx(),
                    Offset(w*.5f+radius*cos(angle),h*.22f+radius*sin(angle)+h*.17f*u*u))
            }
        }
        if(together) {
            val p=Offset(w-39.dp.toPx(),48.dp.toPx())
            drawCircle(Color.White,11.dp.toPx(),p)
            drawCircle(Color.White,8.dp.toPx(),p-Offset(0f,15.dp.toPx()))
            for(i in -1..1 step 2) drawCircle(Color.Black,1.dp.toPx(),p+Offset((i*3).dp.toPx(),-16.dp.toPx()))
            drawLine(gold,p-Offset(0f,8.dp.toPx()),p+Offset(9.dp.toPx(),-7.dp.toPx()),4.dp.toPx())
            drawLine(ice,p+Offset(7.dp.toPx(),0f),p+Offset(18.dp.toPx(),(-11+4*sin(t*7)).dp.toPx()),2.dp.toPx())
        }
    }
}

data class WinterPlay(val songId:String,val title:String,val artistsText:String?,val timestamp:Long,val playTime:Long)

@Composable
internal fun WinterMemories(color:Color) {
    val zone=ZoneId.systemDefault()
    fun boundary(year:Int,m:Int,d:Int)=LocalDate.of(year,m,d).atStartOfDay(zone).toInstant().toEpochMilli()
    val begin=boundary(2026,12,19)
    val end=boundary(2027,1,3)
    val split=boundary(2027,1,1)
    val plays by remember(begin,end){ Database.winterPlays(begin,end) }.collectAsState(emptyList())
    val ctx=androidx.compose.ui.platform.LocalContext.current
    if(Season.day in 0..14 || plays.isNotEmpty() || ctx.getSharedPreferences("winter26",0).contains("capsule"))
        BasicText("Winter passport  ·  Stories & gifts  ›",Modifier.fillMaxWidth().clickable { Frost.open=true }.padding(18.dp),style=TextStyle(color=color,fontSize=16.sp))
    if(plays.isEmpty()) return
    val summary = remember<String>(plays, split) {
        val top=plays.groupBy { it.songId }.values.maxByOrNull { it.size }?.first()?.title
        val artist=plays.filter { !it.artistsText.isNullOrBlank() }.groupBy { it.artistsText }.maxByOrNull { it.value.sumOf { p -> p.playTime } }?.key
        buildString {
            append("Winter 2026–27   •   "+plays.sumOf { it.playTime }/1000+" seconds\nMost played   "+top)
            if(artist!=null) append("\nTop artist   "+artist)
            if(System.currentTimeMillis()>=split) plays.lastOrNull { it.timestamp<split }?.let { append("\nLast of 2026   "+it.title) }
            plays.firstOrNull { it.timestamp>=split }?.let { append("\nFirst of 2027   "+it.title) }
            append("\nIncludes plays of 30 seconds or longer")
        }
    }
    BasicText(summary,Modifier.padding(18.dp),style=TextStyle(color=color,fontSize=14.sp,lineHeight=22.sp))
}
