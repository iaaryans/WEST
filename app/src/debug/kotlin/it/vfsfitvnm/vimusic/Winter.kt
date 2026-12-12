package it.vfsfitvnm.vimusic

import android.app.AlertDialog
import android.graphics.*
import android.os.*
import android.view.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.Dp
import androidx.media3.common.Player
import java.time.*
import kotlin.math.*
import kotlin.random.Random

@Composable
internal fun WinterLayer(activity: MainActivity, player: Player?, bottom: Dp, lift: Dp,
    sheet: Dp, expanded: Boolean, reduced: Boolean, low: Boolean, dark: Boolean) {
    val snow = remember(activity) { WinterView(activity) }
    DisposableEffect(snow) {
        activity.addContentView(snow, ViewGroup.LayoutParams(-1,-1))
        onDispose { (snow.parent as? ViewGroup)?.removeView(snow) }
    }
    SideEffect {
        snow.music = player
        snow.inset = bottom.value
        snow.dock = if (expanded) 0f else lift.value
        snow.mini = !expanded && abs(sheet.value-bottom.value-64f)<1f
        snow.still = reduced
        snow.low = low
        snow.dark = dark
        snow.invalidate()
    }
}

private class WinterView(val host: MainActivity) : View(host) {
    var music: Player? = null
    var inset = 0f
    var dock = 0f
    var mini = false
    var dark = true
    var still = false
    var low = false
    private val dp = resources.displayMetrics.density
    private val power = host.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val random = Random(26)
    private val dates = arrayOf("Device clock","19 Dec • Snow","24 Dec • Lights","25 Dec • Christmas",
        "27 Dec • Aurora","30 Dec • Gold","31 Dec • 23:59:50","1 Jan • Fireworks","2 Jan • Farewell","3 Jan • Original")
    private var anchor: LocalDateTime? = LocalDateTime.of(2026,12,19,12,0)
    private var start = SystemClock.elapsedRealtime()
    private var fast = true
    private var lite = false
    private var age = 0f
    private var time = 0f
    private var last = 0L
    private var jump = 0f
    private var dance = 0f
    private var wave = 0f
    private var shiver = 0f
    private var smile = 0f
    private var gift = false
    private var track: String? = null
    private var fireworks = 0f
    private var fx = 0f
    private var fy = 0f
    private val banks = Array(3) { FloatArray(96) }
    private val edges = FloatArray(3)
    private val white = Color.rgb(250,251,255)
    private val gold = Color.rgb(255,201,118)
    private val ink = Color.rgb(52,36,33)
    private val ball = RadialGradient(-.36f,-.48f,1.58f,white,Color.rgb(160,172,199),Shader.TileMode.CLAMP)
    private var w = 0f
    private var h = 0f
    private var mx = 0f
    private var my = 0f
    private var progress = 0f
    private var day = 0
    private class Flake(r: Random) {
        var x = r.nextFloat()
        var y = r.nextFloat()
        val z = .25f+r.nextFloat()*.75f
        var vx = 0f
        var vy = 0f
        var life = 0f
    }
    private val flakes = Array(92) { Flake(random) }
    private val spray = Array(96) { Flake(random) }
    private var cursor = 0
    private fun burst(x: Float,y: Float,v: Float=0f,count: Int=16) {
        repeat(count) {
            val f = spray[cursor]
            cursor=(cursor+1)%spray.size
            f.x=x; f.y=y; f.vx=v.coerceIn(-200f,200f)+random.nextFloat()*160-80
            f.vy=-30-random.nextFloat()*120; f.life=.75f
        }
    }
    private fun reset() {
        banks.forEach { it.fill(0f) }
        age=0f; progress=0f; gift=false; fireworks=0f
        spray.forEach { it.life=0f }
    }
    private fun preview() {
        val choices = dates + arrayOf("Fast growth ×8 • $fast","Low power • $lite","Finish Frosty","Dance","Reset snow")
        AlertDialog.Builder(host).setTitle("WEST Winter • debug").setItems(choices) { _,i ->
            when(i) {
                10 -> fast=!fast
                11 -> lite=!lite
                12 -> { age=120f; banks.forEach { it.fill(1f) } }
                13 -> dance=5f
                14 -> reset()
                else -> {
                    reset()
                    start=SystemClock.elapsedRealtime()
                    anchor=when(i) {
                        0 -> null
                        6 -> LocalDateTime.of(2026,12,31,23,59,50)
                        7 -> LocalDateTime.of(2027,1,1,0,0)
                        else -> LocalDateTime.of(2026,12,19,12,0).plusDays(intArrayOf(0,0,5,6,8,11,12,13,14,15)[i].toLong())
                    }
                }
            }
            invalidate()
        }.show()
    }
    private var hit = -1
    private var x0 = 0f
    private var y0 = 0f
    private var tap = 0L
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x=e.x/dp
        val y=e.y/dp
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0=x; y0=y
                hit=when {
                    x>w-44 && y in 60f..96f -> 4
                    day !in 0..14 -> -1
                    progress>.35f && abs(x-mx)<17 && abs(y-my)<18 -> 3
                    day==6 && abs(x-26)<17 && abs(y-h*.32f)<19 -> 5
                    day in 12..13 && x<12 && y in h*.2f..h*.7f -> 6
                    else -> edges.indices.firstOrNull { y<=edges[it] && y>=edges[it]-10 && banks[it][bin(x)]>.12f } ?: -1
                }
                return hit>=0
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val dx=x-x0
                val moved=abs(dx)+abs(y-y0)>9
                val duration=e.eventTime-e.downTime
                when(hit) {
                    in 0..2 -> {
                        val bank=banks[hit]
                        for(i in bank.indices) if(abs(bin(x)-i)<=5) bank[i]*=.09f
                        if(hit==0 && progress<1f) age=min(age,20f)
                        burst(x,y,dx*1000/(duration+1),6)
                    }
                    3 -> if(moved) {
                        burst(mx,my,dx*6,56); age=0f; banks[0].fill(0f); hit=-1
                    } else if(e.actionMasked==MotionEvent.ACTION_UP) {
                        when {
                            duration>500 -> shiver=2f
                            e.eventTime-tap<350 -> dance=4f
                            else -> smile=1f
                        }
                        tap=e.eventTime
                    }
                    4 -> if(!moved && e.actionMasked==MotionEvent.ACTION_UP) preview()
                    5 -> if(e.actionMasked==MotionEvent.ACTION_UP) { gift=!gift; burst(x,y,0f,60) }
                    6 -> { fx=x; fy=y; fireworks=1f }
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> hit=-1
        }
        return true
    }
    private fun bin(x: Float)=(x*96/w).toInt().coerceIn(0,95)
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        last=0L
        if(hasWindowFocus) { wave=2f; invalidate() }
    }
    private fun Canvas.dot(x:Float,y:Float,r:Float,c:Int,a:Int=255) {
        paint.color=c; paint.alpha=a.coerceIn(0,255)
        drawCircle(x,y,r,paint)
    }
    private fun Canvas.line(x:Float,y:Float,u:Float,v:Float,b:Float,c:Int) {
        paint.strokeWidth=b; paint.color=c; paint.strokeCap=Paint.Cap.ROUND
        drawLine(x,y,u,v,paint)
    }
    private fun Canvas.badge(s:String,x:Float,y:Float) {
        paint.textSize=11f; paint.textAlign=Paint.Align.CENTER
        val half=paint.measureText(s)/2+7
        paint.color=Color.argb(211,40,32,41)
        drawRoundRect(x-half,y-11,x+half,y+11,11f,11f,paint)
        paint.color=gold; drawText(s,x,y+4,paint)
    }
    override fun onDraw(c: Canvas) {
        w=width/dp; h=height/dp
        if(w<1 || h<1) return
        c.save(); c.scale(dp,dp)
        c.badge("❄",w-23,78f)
        val now=SystemClock.elapsedRealtime()
        val clock=anchor?.plusNanos((now-start)*1000000L) ?: LocalDateTime.now()
        day=(clock.toLocalDate().toEpochDay()-LocalDate.of(2026,12,19).toEpochDay()).toInt()
        if(day !in 0..14) {
            c.restore()
            if(hasWindowFocus() && day<0) postInvalidateDelayed(1000L*(86400-clock.toLocalTime().toSecondOfDay()))
            return
        }
        val saving=low || lite || power.isPowerSaveMode
        val motion=!still && (Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled())
        val dt=if(last==0L || !motion) 0f else ((now-last)/1000f).coerceIn(0f,.1f)
        last=now; time+=dt
        val growth=dt*(if(fast) 8 else 1)
        age+=growth
        val id=music?.currentMediaItem?.mediaId
        if(id!=track && track!=null) jump=.65f
        track=id
        jump-=dt; dance-=dt; smile-=dt; shiver-=dt; wave-=dt; fireworks-=dt
        edges[0]=h-inset
        edges[1]=if(dock>0) edges[0]-dock+4 else -100f
        edges[2]=if(mini && id!=null) edges[0]-dock-60 else -100f
        mx=w*.73f; my=edges[0]-18
        val tone=if(day>=11) gold else if(dark) white else Color.rgb(167,194,221)
        val count=if(saving) 26 else if(dock>0) 92 else 46
        for(i in 0 until count) {
            val f=flakes[i]
            val old=f.y*h
            f.vy=min(25+f.z*55,f.vy+dt*30)
            f.y+=dt*f.vy/h; f.x=(f.x+dt*(sin(time*.7f+i)*9+5)/w+1)%1
            val x=f.x*w
            val y=f.y*h
            for(j in edges.indices) if(old<edges[j] && y>=edges[j] && x in 22f..w-22f) {
                val b=banks[j]; val k=bin(x)
                b[k]=min(1f,b[k]+.18f)
                if((i+j)%3==0) f.y=0f
            }
            if(f.y>1) { f.y=0f; f.vy=0f }
            c.dot(x,y,.35f+f.z*1.1f,tone,(f.z*165).toInt())
        }
        for(j in edges.indices) {
            if(edges[j]<0) continue
            val b=banks[j]
            for(i in b.indices) {
                val x=(i+.5f)*w/b.size
                if(j!=0 && (x<24 || x>w-24)) continue
                b[i]=if(!motion) .7f else min(1f,b[i]+growth/55)
                val edge=abs(x/w-.5f)*2
                val depth=(if(j==0) 8f else 2+7*edge*edge)*b[i]*(if(day>=11) .55f else 1f)
                if(depth<.25f) continue
                val y=edges[j] - depth*(.65f+.17f*sin(i*.54f)+.12f*cos(i*1.43f))
                val r=w/190+1
                c.line(x,edges[j],x,y,r*2,Color.rgb(148,157,181))
                c.dot(x,y,r,tone,235)
                c.dot(x-1,y-1,1f,white,200)
            }
        }
        progress=if(!motion) 1f else ((age-45)/65).coerceIn(0f,1f)
        if(dock>0 && progress>0 && w>=300) frosty(c)
        festive(c,clock,motion)
        for(f in spray) if(f.life>0 && motion) {
            f.x+=dt*f.vx; f.y+=dt*f.vy; f.vy+=dt*320; f.life-=dt
            c.dot(f.x,f.y,1.5f*f.z,tone,(f.life*310).toInt())
        }
        c.restore()
        if(hasWindowFocus() && visibility==VISIBLE) postInvalidateDelayed(if(!motion) 1000L else if(saving) 55L else 16L)
    }
    private fun frosty(c:Canvas)=with(c) {
        val playing=music?.isPlaying==true
        val scarf=when(day) {
            in 7..10 -> Color.rgb(44,98,161)
            in 11..14 -> Color.rgb(184,113,28)
            else -> Color.rgb(157,49,35)
        }
        save()
        translate(mx+if(shiver>0) sin(time*48)*2 else 0f,my+7-max(0f,sin(jump.coerceAtLeast(0f)*4.83f))*9)
        val size=min(1f,progress*2)
        scale(size,size)
        rotate(when { dance>0 -> sin(time*10)*14; playing -> sin(time*4)*5; else -> 0f })
        fun snow(y:Float,r:Float) {
            save(); translate(0f,y); scale(r,r)
            paint.shader=ball; dot(0f,0f,1f,white); paint.shader=null
            repeat(26) { i -> dot(.72f*sin(i*14f),.65f*cos(i*8f),.05f,white,90) }
            restore()
        }
        if(progress<.6f) repeat(8) {
            val t=(progress*1.65f+it*.125f)%1f
            dot((1-t)*40*(if(it%2==0) 1 else -1),4-7*sin(t*3.14f),1.6f,white)
        }
        snow(0f,10f)
        if(progress>.3f) {
            save()
            val head=min(1f,(progress-.3f)*2.3f)
            scale(head,head)
            snow(-14f,8f)
            restore()
        }
        if(progress>.65f) {
            save(); val s=min(1f,(progress-.65f)*3); scale(s,s)
            for(side in listOf(-1f,1f)) {
                val tip=if(side>0 && (wave>0 || day==14 || time%16<2)) -11+sin(time*8)*3 else -7f
                line(side*7,-2f,side*14,tip,1.3f,ink)
                line(side*12,tip+1,side*12,tip-2,1f,ink)
                val x=side*3
                if((!playing && smile<=0 && dance<=0 && wave<=0) || time%4<.14f)
                    line(x-1,-14f,x+1,-14f,1f,ink)
                else dot(x,-14f,1.1f,ink)
                if(playing) line(side*8,-16f,side*8,-12f,3f,ink)
            }
            line(-1f,-12f,2f,-12f,1.6f,Color.rgb(229,106,19))
            if(smile>0 || dance>0) for(i in -2..2) dot(i.toFloat(),-10f-i*i*.25f,.5f,ink)
            dot(0f,-2f,1.2f,ink); dot(0f,3f,1.2f,ink)
            line(-7f,-7f,7f,-7f,4f,scarf); line(5f,-6f,8f,3f,3f,scarf)
            dot(0f,-20f,6f,scarf)
            line(-7f,-19f,7f,-19f,3f,if(day==6) white else scarf)
            for(i in -4..4) line(i*1.45f,-20f,i*1.45f,-18f,.45f,gold)
            dot(3f,-26f,2.8f,white)
            restore()
        }
        restore()
    }
    private fun festive(c:Canvas,date:LocalDateTime,motion:Boolean)=with(c) {
        val seconds=date.toLocalTime().toSecondOfDay()
        val left=86400-seconds
        if(day in 5..6) for(i in 0..18) {
            val x=i*w/18; val y=36f+sin(i*.7f)*4
            dot(x,y,6f,gold,38); dot(x,y,2f,gold,(190+60*sin(time*2+i)).toInt())
        }
        if(day in 7..10) for(i in 0..50) {
            dot(i*w/50,48+18*sin(time*.4f+i*.12f),25f,Color.CYAN,7)
        }
        val label=when(day) {
            5,11,12 -> {
                val n=left+if(day==11) 86400 else 0
                (if(day==5) "Christmas " else "2027 ")+"%02d:%02d:%02d".format(n/3600,n/60%60,n%60)
            }
            6 -> if(gift) "Merry Christmas  •  ♫" else "Merry Christmas"
            13 -> "Happy New Year 2027"
            14 -> "See you next winter"
            else -> ""
        }
        if(label.isNotEmpty()) badge(label,w/2,44f)
        if(day==6) {
            val y=h*.32f
            for(i in 0..3) line(24f-i*3,y-38+i*6,28f+i*3,y-38+i*6,6f,Color.rgb(35,120,81))
            dot(26f,y-44,3f,gold)
            line(20f,y,32f,y,12f,Color.RED)
            line(26f,y-6,26f,y+6,3f,gold)
            line(16f,y-if(gift) 15 else 6,36f,y-if(gift) 15 else 6,3f,gold)
        }
        if(motion && (fireworks>0 || day==13 && seconds<22 || day==12 && left<=10)) {
            repeat(3) { j ->
                val t=(time*.73f+j*.33f)%1
                val x=if(fireworks>0) fx else w*(.24f+.26f*j)
                val y=if(fireworks>0) fy else h*(.23f+.11f*(j%2))
                repeat(32) { k ->
                    val a=k*.19635f
                    dot(x+cos(a)*85*t,y+sin(a)*85*t+28*t*t,1.7f,if(j==1) white else gold,((1-t)*230).toInt())
                }
            }
        }
    }
}
