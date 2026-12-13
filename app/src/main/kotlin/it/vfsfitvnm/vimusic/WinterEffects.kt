package it.vfsfitvnm.vimusic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.*

// Each patch follows a separate upper edge in the 917 x 220 wordmark.
private val snowRidges = arrayOf(
    intArrayOf(16,53, 26,53, 43,53, 54,58, 60,65),
    intArrayOf(115,83, 125,63, 135,55, 146,53, 157,55, 166,62),
    intArrayOf(230,64, 241,55, 255,53, 264,53),
    intArrayOf(284,78, 295,67, 315,55, 335,49, 350,49, 370,52, 384,59),
    intArrayOf(431,82, 445,62, 458,55, 480,49, 497,49, 520,53, 541,63, 552,71),
    intArrayOf(576,12, 591,12, 604,12, 613,17),
    intArrayOf(623,53, 637,53, 653,53)
)
private val snowDepth = floatArrayOf(10f,17f,7f,14f,10f,13f,6f)

@Composable
internal fun Modifier.snowCap():Modifier {
    val day=Season.day
    if(day !in 0..14) return this
    var shed by remember(day) { mutableStateOf(-10f) }
    return pointerInput(day) {
        detectTapGestures(onLongPress={Frost.open=true},onTap={ shed=Season.phase; Frost.touch() })
    }.drawWithContent {
        drawContent()
        val t=Season.phase-shed
        val width=min(size.width,size.height*917f/220)
        val top=(size.height-width*220f/917)/2
        val snow=if(Season.motion) ((t-.4f)/5).coerceIn(0f,1f) else 1f
        val unit=width/917f
        val left=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl) size.width-width else 0f
        snowRidges.forEachIndexed { index, ridge ->
            val span=ridge[ridge.size-2]-ridge[0]
            var k=0
            for(offset in 0..span step 4) {
                val px=ridge[0]+offset
                while(k+4<ridge.size && px>ridge[k+2]) k+=2
                val part=(px-ridge[k]).toFloat()/(ridge[k+2]-ridge[k])
                val surface=ridge[k+1]+part*(ridge[k+3]-ridge[k+1])
                val envelope=sin(PI.toFloat()*offset/span).coerceAtLeast(0f)
                val depth=(2f+snowDepth[index]*envelope*(.82f+.18f*sin(px*.15f+index)))*snow
                val x=left+unit*px
                val y=top+unit*surface
                if(depth>0f) {
                    val r=(2f+depth*.47f)*unit*snow
                    val center=Offset(x,y+unit*1.6f-depth*unit*.38f)
                    drawCircle(Color(0xffbad9ed),r,center)
                    drawCircle(Color(0xfff5fbff),r*.89f,center-Offset(0f,unit*2.1f*snow))
                }
                if(t in 0f..0.85f && Season.motion && offset%12==0) {
                    drawCircle(Color.White.copy(alpha=(1-t/.85f).coerceIn(0f,1f)),1.1.dp.toPx(),
                        Offset(x+sin(px*1.7f)*t*28.dp.toPx(),y+t*t*30.dp.toPx()))
                }
            }
        }
        if(Season.playing && Season.motion) repeat(7) { i ->
            val f=(Season.phase*1.4f+i*.147f)%1
            drawCircle(Color.White.copy(alpha=.9f*(1-f)),.85.dp.toPx(),Offset(left+width*(.77f+.19f*i/7f)+sin(i+f*5)*4.dp.toPx(),top+width*(.12f+.12f*f)))
        }
        if(day<=6) {
            val x=left+width*.866f
            val y=top+width*.029f
            val u=width*.053f
            val hat=Path().apply { moveTo(x-u,y); quadraticBezierTo(x,y-1.5f*u,x+1.45f*u,y-.44f*u)
                lineTo(x+.7f*u,y-.48f*u); lineTo(x+u,y); close() }
            drawPath(hat,Color(0xffdd273d))
            drawLine(Color.White,Offset(x-u,y),Offset(x+u,y),u*.34f,StrokeCap.Round)
            drawCircle(Color.White,u*.25f,Offset(x+u*1.45f,y-u*.44f))
        }
    }
}

@Composable
internal fun FrostCorners(tint:Color) {
    if(Season.day !in 0..14) return
    SideEffect { Season.artTint=tint.toArgb() }
    Canvas(Modifier.fillMaxSize()) {
        val edge=min(size.width,size.height)
        val t=Season.phase
        if(Frost.globe) {
            val r=edge*.495f
            drawCircle(Brush.radialGradient(listOf(Color.Transparent,Color.Transparent,tint.copy(alpha=.32f)),center,r),r)
            drawCircle(Color.White.copy(alpha=.62f),r,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            repeat(52) { i ->
                val v=((i*.618f+t*(.09f+i%5*.025f))%1f)*2-1
                val x=sin(i*47f+t*.7f+Frost.wind*.02f)*sqrt(max(0f,1-v*v))
                drawCircle(Color.White.copy(alpha=.7f),(.8f+i%3*.55f).dp.toPx(),center+Offset(x*r,v*r))
            }
        }
        val beam=size.width*(.5f+Frost.wind*.004f+.09f*sin(t*.55f))
        drawLine(tint.copy(alpha=.28f),Offset(beam-edge*.12f,0f),Offset(beam+edge*.12f,0f),7.dp.toPx())
        repeat(4) { k ->
            val x=if(k%2==0) 0f else size.width
            val y=if(k<2) 0f else size.height
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.8f),tint.copy(alpha=.29f),Color.Transparent),
                Offset(x,y),edge*.19f),edge*.19f,Offset(x,y))
            repeat(18) { i ->
                val a=edge*(.025f+i*.006f)
                val b=edge*(.018f+.011f*cos(i*4f))
                val dx=if(x==0f) 1 else -1
                val dy=if(y==0f) 1 else -1
                drawCircle(Color.White.copy(alpha=.69f),1.4.dp.toPx(),Offset(x+dx*a,y+dy*b))
                drawCircle(Color.White.copy(alpha=.69f),1.dp.toPx(),Offset(x+dx*b,y+dy*a))
            }
        }
    }
}

@Composable
internal fun SnowGuest(host:Boolean,id:String) {
    Canvas(Modifier.size(36.dp)) {
        val r=size.width/10
        val ink=Color(0xff25364b)
        val scarf=if(host) Color(0xffec354a) else Color.hsv((id.hashCode() and 255).toFloat(),.72f,.86f)
        fun p(x:Float,y:Float)=Offset(x*r,y*r)
        drawCircle(Color.White,2.65f*r,p(5f,7f))
        drawCircle(Color.White,2.1f*r,p(5f,3.9f))
        for(x in listOf(4.2f,5.8f)) drawCircle(ink,r*.23f,p(x,3.7f))
        drawLine(scarf,p(3.3f,5.6f),p(6.7f,5.6f),.8f*r,StrokeCap.Round)
        drawLine(Color(0xffff8435),p(5f,4.4f),p(6f,4.4f),.43f*r)
        if(host) drawPath(Path().apply { moveTo(r*3,r*.5f); lineTo(r*4,r*1.3f); lineTo(r*5,0f)
            lineTo(r*6,r*1.3f); lineTo(r*7,r*.5f); lineTo(r*6.6f,r*2.4f); lineTo(r*3.4f,r*2.4f); close() },Color(0xffffc342))
    }
}
