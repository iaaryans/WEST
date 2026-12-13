package it.vfsfitvnm.vimusic

import android.app.AlertDialog
import android.graphics.*
import android.hardware.*
import android.os.*
import android.view.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.Dp
import androidx.media3.common.Player
import java.time.*
import kotlin.math.*
import kotlin.random.Random
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@Composable
internal fun WinterLayer(activity: MainActivity, player: Player?, bottom: Dp, lift: Dp,
    sheet: Dp, expanded: Boolean, reduced: Boolean, low: Boolean, dark: Boolean) {
    WinterStudio()
    val snow = remember(activity) { WinterView(activity) }
    DisposableEffect(snow) {
        Frost.chime=snow::sound
        Frost.globe=activity.getSharedPreferences("winter26",0).getBoolean("globe",false)
        activity.addContentView(snow, ViewGroup.LayoutParams(-1,-1))
        onDispose { Frost.chime=null; (snow.parent as? ViewGroup)?.removeView(snow) }
    }
    LaunchedEffect(player, Season.day in 0..14) {
        if(player==null || Season.day !in 0..14) return@LaunchedEffect
        var watching:kotlinx.coroutines.Job?=null
        fun observe() {
            watching?.cancel()
            val id=player.currentMediaItem?.mediaId ?: return
            watching=launch {
                var loaded=false
                var liked=false
                Database.likedAt(id).collect { value ->
                    if(loaded && !liked && value!=null) snow.hearts=1.9f
                    liked=value!=null
                    loaded=true
                }
            }
        }
        val listener=object:Player.Listener {
            override fun onMediaItemTransition(mediaItem:androidx.media3.common.MediaItem?,reason:Int)=observe()
        }
        player.addListener(listener)
        observe()
        try { kotlinx.coroutines.awaitCancellation() } finally { player.removeListener(listener); watching?.cancel() }
    }
    SideEffect {
        Season.expanded=expanded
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
    private val sensors=host.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
    private val gravity=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var sensing=false
    private val prefs=host.getSharedPreferences("winter26",0)
    private var homeX=prefs.getFloat("position",.73f).coerceIn(.08f,.92f)
    private var slip=0f
    private var feel=0
    private var lastShake=0L
    private var lastSound=0L
    private var fxPool:android.media.SoundPool?=null
    private val sounds=IntArray(3)
    private val acceleration=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var farewell=0f
    private var previousDay=Int.MIN_VALUE
    private val transferred=FloatArray(96)
    private val trails=FloatArray(3)
    private val trailX=FloatArray(3)
    private var wind=0f
    fun sound(index:Int) {
        if(!prefs.getBoolean("sound",false) || day !in 0..14) return
        val now=SystemClock.elapsedRealtime()
        if(now-lastSound<170) return
        lastSound=now
        if(fxPool==null) {
            val pool=android.media.SoundPool.Builder().setMaxStreams(2).build()
            fxPool=pool
            pool.setOnLoadCompleteListener { sp,key,status ->
                if(status==0 && sp===fxPool && sounds[index]==key && prefs.getBoolean("sound",false))
                    sp.play(key,.19f,.19f,1,0,1f)
            }
            listOf(R.raw.winter_crunch,R.raw.winter_chime,R.raw.winter_present).forEachIndexed { i,r -> sounds[i]=pool.load(host,r,1) }
        } else fxPool?.play(sounds[index],.19f,.19f,1,0,1f)
    }
    private fun mark(name:String) { prefs.edit().putInt(name,prefs.getInt(name,0)+1).apply() }
    private val slide=SnowSlide()
    private var slideTest=0f

    private var nextDrop=0
    private var gathering=0f
    private var previewHour:Int?=null
    private var glowKey=-1
    private var glow:Shader?=null
    private val tilt=object:SensorEventListener {
        override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
        override fun onSensorChanged(e:SensorEvent) {
            if(e.sensor.type==Sensor.TYPE_ACCELEROMETER) {
                val now=SystemClock.elapsedRealtime()
                val v=e.values
                if(v[0]*v[0]+v[1]*v[1]+v[2]*v[2]>440f && now-lastShake>1600) {
                    lastShake=now
                    for(j in 0..2) if(edges[j]>0) {
                        for(i in 4..92 step 12) if(relief[j][i]>.5f) burst(w*i/96f,edges[j],wind,5)
                        banks[j].fill(0f)
                    }
                    shiver=1f; sound(0)
                }
                if(gravity?.type!=Sensor.TYPE_ACCELEROMETER) return
            }
            val x=when(host.windowManager.defaultDisplay.rotation) {
                Surface.ROTATION_90 -> e.values[1]
                Surface.ROTATION_180 -> e.values[0]
                Surface.ROTATION_270 -> -e.values[1]
                else -> -e.values[0]
            }
            wind=wind*.85f+x.coerceIn(-6f,6f)*1.8f
        }
    }
    private fun sense(enable:Boolean) {
        if(gravity==null || sensing==enable) return
        if(enable) {
            sensing=sensors.registerListener(tilt,gravity,SensorManager.SENSOR_DELAY_UI)
            if(sensing && acceleration!=null && gravity.type!=Sensor.TYPE_ACCELEROMETER)
                sensors.registerListener(tilt,acceleration,SensorManager.SENSOR_DELAY_UI)
        }
        else { sensors.unregisterListener(tilt); sensing=false; wind=0f }
    }
    override fun onDetachedFromWindow() { sense(false); fxPool?.release(); fxPool=null; super.onDetachedFromWindow() }
    private val random = Random(26)
    private val dates = arrayOf("Device clock","19 Dec • Snow","24 Dec • Lights","25 Dec • Christmas",
        "27 Dec • Aurora","30 Dec • Gold","31 Dec • 23:59:50","1 Jan • Fireworks","2 Jan • Farewell","3 Jan • Original")
    var hearts=0f
    private var opening=1.55f
    private val introLogo by lazy { androidx.core.content.ContextCompat.getDrawable(host,R.drawable.west_logo_wordmark_dark)?.mutate() }
    private var meltScale=1f
    private val winterClock=WinterClock({LocalDateTime.now()},{SystemClock.elapsedRealtime()}).apply {
        if(Season.preview) select(LocalDateTime.of(2026,12,19,12,0))
    }
    private var fast = Season.preview
    private var lite = false
    private var age = 0f
    private var time = 0f
    private var last = 0L
    private var jump = 0f
    private var dance = 0f
    private var wave = 0f
    private var shiver = 0f
    private var smile = 0f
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
        var radius=0f
        var source=0
    }
    private val drops=Array(288) { Flake(random) }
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
        age=0f; gathering=0f; progress=0f; fireworks=0f
        spray.forEach { it.life=0f }
        slide.reset(); slideTest=0f
        drops.forEach { it.life=0f }
    }
    private fun preview() {
        val choices = dates + arrayOf("Fast growth ×8 • $fast","Low power • $lite","Finish Frosty","Dance","Reset snow","Hearts","Greeting","Shiver","Jump","Rebuild","Morning","Afternoon","Evening","Night","Daily surprise • next day","Tilt left • test","Tilt right • test")
        AlertDialog.Builder(host).setTitle("WEST Winter • debug").setItems(choices) { _,i ->
            when(i) {
                10 -> fast=!fast
                11 -> lite=!lite
                12 -> { age=120f; banks.forEach { it.fill(1f) } }
                13 -> { age=120f; dance=5f }
                14 -> reset()
                15 -> { age=120f; hearts=2f }
                16 -> { age=120f; wave=3f }
                17 -> { age=120f; shiver=3f }
                18 -> { age=120f; jump=.65f }
                in 20..23 -> previewHour=intArrayOf(8,13,18,23)[i-20]
                25,26 -> {
                    slide.reset()
                    banks.forEach { it.fill(1f) }
                    slideTest=if(i==25) -1.2f else 1.2f
                }
                24 -> { reset(); previewHour=null; winterClock.select(LocalDateTime.of(2026,12,19,12,0).plusDays(((day+1)%15).toLong())) }
                19 -> { burst(mx,my,0f,60); age=40f }
                else -> {
                    reset()
                    val choice=when(i) {
                        0 -> null
                        6 -> LocalDateTime.of(2026,12,31,23,59,50)
                        7 -> LocalDateTime.of(2027,1,1,0,0)
                        else -> LocalDateTime.of(2026,12,19,12,0).plusDays(intArrayOf(0,0,5,6,8,11,12,13,14,15)[i].toLong())
                    }
                    previewHour=null; winterClock.select(choice)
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
                    Season.preview && x>w-44 && y in 60f..96f -> 4
                    day !in 0..14 -> -1
                    !(day==14 && farewell>7) && (dock>0 || Season.home && !Season.expanded) && progress>.35f && abs(x-mx)<17 && abs(y-my)<18 -> 3
                    day==14 && farewell>7 && abs(x-mx)<23 && abs(y-my)<22 -> 7
                    day in 12..13 && x<12 && y in h*.2f..h*.7f -> 6
                    else -> edges.indices.firstOrNull { onSnow(it,x,y) } ?: -1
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
                        trails[hit]=1f; trailX[hit]=x; sound(0)
                        val front=(bin(x)+if(dx>=0) 6 else -6).coerceIn(0,95)
                        bank[front]=min(1f,bank[front]+bank[bin(x)]*.27f)
                        for(i in bank.indices) if(abs(bin(x)-i)<=5) bank[i]*=(abs(bin(x)-i)/5f).let { it*it }
                        if(hit==0 && progress<1f && moved && abs(x-mx)<40f && abs(x0-mx)>42f) {
                            gathering+=35f; age=max(age,45f)+35f; smile=2f; burst(mx,my,0f,24); hit=-1
                        } else if(hit==0 && progress<1f && !moved) age=min(age,20f)
                        burst(x,y,dx*1000/(duration+1),6)
                    }
                    3 -> if(moved) {
                        if(y0-y>58f) {
                            burst(mx,my,dx*6,56); age=0f; banks[0].fill(0f); hit=-1
                        } else {
                            homeX=(x/w).coerceIn(.08f,.92f); mx=w*homeX; slip=0f
                            if(e.actionMasked==MotionEvent.ACTION_UP) {
                                prefs.edit().putFloat("position",homeX).apply();mark("Drag");hit=-1
                            }
                        }
                    } else if(e.actionMasked==MotionEvent.ACTION_UP) {
                        when {
                            duration>500 -> { shiver=2f; mark("Shiver") }
                            e.eventTime-tap<350 -> { dance=4f; mark("Dance") }
                            else -> { smile=1f;mark("Smile"); if(day==6) sound(2) }
                        }
                        tap=e.eventTime; hit=-1
                    }
                    7 -> if(!moved && e.actionMasked==MotionEvent.ACTION_UP) Frost.open=true
                    4 -> if(!moved && e.actionMasked==MotionEvent.ACTION_UP) preview()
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
        if(!hasWindowFocus) sense(false)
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
    // Crystal geometry is cached in local units. Small flakes keep just the six rays.
    private val crystals = Array(2) { detail ->
        Path().apply {
            repeat(6) { arm ->
                val a=arm*PI/3
                val u=cos(a).toFloat()
                val v=sin(a).toFloat()
                moveTo(0f,0f); lineTo(u,v)
                if(detail==1) {
                    moveTo(.77f*u-.22f*v,.77f*v+.22f*u)
                    lineTo(.49f*u,.49f*v)
                    lineTo(.77f*u+.22f*v,.77f*v-.22f*u)
                }
            }
        }
    }
    private val starPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    private val halo=Paint().apply {
        shader=RadialGradient(0f,0f,1.85f,0x50fff3d9,Color.TRANSPARENT,Shader.TileMode.CLAMP)
    }
    private fun Canvas.crystal(x:Float,y:Float,r:Float,angle:Float,tint:Int,opacity:Int) {
        if(opacity<4) return
        save()
        translate(x,y); rotate(angle); scale(r,r)
        val detailed=r>=3.65f
        if(detailed && dark) {
            halo.alpha=opacity
            drawCircle(0f,0f,1.85f,halo)
        }
        starPaint.color=tint
        starPaint.alpha=opacity
        starPaint.strokeWidth=if(detailed) .79f/r else .67f/r
        drawPath(crystals[if(detailed) 1 else 0],starPaint)
        restore()
    }

    private val contour=Path()
    private val ridge=Path()
    private val baseLine=FloatArray(96)
    private val relief=Array(3) { FloatArray(96) }
    private val snowPaint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val ice=LinearGradient(0f,-10f,0f,2f,
        intArrayOf(0xfffffaff.toInt(),0xfff3f5ff.toInt(),0xffbec9df.toInt(),0x88778299.toInt()),
        floatArrayOf(0f,.48f,.82f,1f),Shader.TileMode.CLAMP)
    private val rim=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style=Paint.Style.STROKE
        strokeCap=Paint.Cap.ROUND
        strokeWidth=.68f
    }
    private fun hill(x:Float,center:Float,r:Float):Float {
        val t=((x-center)/r).coerceIn(-1f,1f)
        return (1-t*t)*(1-t*t)
    }
    // Drifts have separate wind profiles. The middle of each glass edge stays exposed.
    private val shape=Array(3) { layer -> FloatArray(96) { i ->
        val t=(i+.5f)/96
        val peak=when(layer) {
            0 -> 8*hill(t,.075f,.13f)+5*hill(t,.19f,.085f)+3*hill(t,.38f,.065f)+
                4*hill(t,.55f,.083f)+7*hill(t,.73f,.12f)+10*hill(t,.94f,.14f)
            1 -> 5*hill(t,.105f,.086f)+2*hill(t,.29f,.054f)+
                1.65f*hill(t,.61f,.045f)+6*hill(t,.875f,.11f)
            else -> 9*hill(t,.115f,.13f)+4*hill(t,.245f,.095f)+
                2*hill(t,.44f,.062f)+1.8f*hill(t,.705f,.042f)+10*hill(t,.902f,.155f)
        }
        peak*(1+.12f*sin(i*.89f+layer)+.078f*sin(i*2.22f-layer))
    } }
    private val offsets=Array(3) { FloatArray(96) }
    private fun Canvas.drift(j:Int,growth:Float,motion:Boolean) {
        val b=banks[j]
        val heights=relief[j]
        val step=w/b.size
        val radius=if(j==1) 30f else 24f
        val melt=meltScale
        for(i in b.indices) {
            val x=(i+.5f)*step
            val margin=min(x,w-x)
            val arc=(14+radius-margin).coerceIn(0f,radius)
            baseLine[i]=if(j==0) 0f else radius-sqrt(max(0f,radius*radius-arc*arc))
            offsets[j][i]=baseLine[i]
            val taper=if(j==0) 1f else ((margin-16)/12).coerceIn(0f,1f)
            val target=shape[j][i]*taper
            b[i]=if(!motion) .9f else min(1f,b[i]+growth*(.005f+.0021f*target))
            val coverage=(b[max(0,i-1)]+2*b[i]+b[min(i+1,95)])*.25f
            heights[i]=min(11.5f,(target*coverage+if(j==1) transferred[i] else 0f)*melt)
        }
        save(); translate(0f,edges[j])
        var i=0
        while(i<b.size) {
            if(heights[i]<.45f) { i++; continue }
            val begin=i
            while(i<b.size && heights[i]>=.45f) i++
            val end=i-1
            contour.rewind()
            contour.moveTo(begin*step,baseLine[begin])
            for(k in begin..end) {
                val nx=min(k+1,end)
                val y=baseLine[k]-heights[k]
                val next=if(k==end) baseLine[k] else (y+baseLine[nx]-heights[nx])*.5f
                contour.quadTo((k+.5f)*step,y,(k+1)*step,next)
            }
            ridge.set(contour)
            for(k in end downTo begin) contour.lineTo((k+.5f)*step,baseLine[k]+.6f)
            contour.close()
            snowPaint.shader=null
            snowPaint.color=if(dark) 0x492b3247 else 0x60354760
            save(); translate(0f,1.25f); drawPath(contour,snowPaint); restore()
            snowPaint.shader=ice; snowPaint.alpha=246
            drawPath(contour,snowPaint)
            rim.color=if(dark) 0xdafff5e7.toInt() else 0xffe9f3ff.toInt()
            drawPath(ridge,rim)
            for(k in begin..end) if(heights[k]>2) {
                val y=baseLine[k]-heights[k]*.78f
                dot((k+.48f)*step,y,.45f,white,130)
                dot((k+.15f)*step,y+1,.34f,white,95)
            }
        }
        restore()
    }
    private fun releaseSnow(dt:Float,motion:Boolean) {
        if(!motion) { slide.reset(); drops.forEach { it.life=0f }; return }
        if(!hasWindowFocus()) return
        val gravityX=if(slideTest!=0f) sign(slideTest)*5f else wind/12f
        slideTest=sign(slideTest)*max(0f,abs(slideTest)-dt)
        val previous=slide.front
        slide.step(gravityX,dt)
        if(slide.direction==0) return
        // Detach downhill first. Do not clear the base supporting Frosty.
        for(j in 1..2) {
            if(edges[j]<=0f) continue
            for(n in previous until slide.front) {
                val k=if(slide.direction>0) 95-n else n
                val depth=relief[j][k]
                banks[j][k]=0f
                if(depth<.45f) continue
                val drop=drops[nextDrop]
                nextDrop=(nextDrop+1)%drops.size
                drop.source=j
                drop.x=(k+.5f)*w/96
                drop.y=edges[j]+offsets[j][k]-depth*.52f
                drop.vx=slide.direction*(48f+abs(gravityX)*13f+drop.z*28f)
                drop.vy=6f+random.nextFloat()*18f
                drop.radius=min(4.5f,depth*.42f+.55f)
                drop.life=.83f
            }
            if(slide.front==96) banks[j].fill(0f)
        }
    }
    private fun Canvas.fallingSnow(dt:Float) {
        for(drop in drops) if(drop.life>0f) {
            drop.life-=dt
            val prior=drop.y
            if(drop.life<.71f) drop.vy+=dt*665f
            if(drop.life in .66f.. .70f && drop.radius>2.5f) {
                burst(drop.x,drop.y,drop.vx*.3f,2); drop.radius*=.74f
            }
            drop.x+=drop.vx*dt
            drop.y+=drop.vy*dt
            if(drop.source==2 && edges[1]>0 && drop.x in 16f..w-16f) {
                val i=bin(drop.x)
                val contact=edges[1]+offsets[1][i]-relief[1][i]
                if(prior<contact && drop.y>=contact) {
                    for(k in max(0,i-2)..min(95,i+2)) transferred[k]=min(5f,transferred[k]+drop.radius*.36f)
                    drop.life=0f
                    continue
                }
            }
            val alpha=(drop.life*285f).toInt().coerceIn(0,230)
            dot(drop.x,drop.y,drop.radius,white,alpha)
            dot(drop.x-drop.vx*.035f,drop.y-4f,drop.radius*.46f,0xffcdeaff.toInt(),alpha)
        }
    }
    private fun onSnow(j:Int,x:Float,y:Float):Boolean {
        val i=bin(x)
        val base=edges[j]+offsets[j][i]
        return edges[j]>0 && relief[j][i]>1 && y in (base-relief[j][i]-2)..(base+.7f)
    }

    override fun onDraw(c: Canvas) {
        w=width/dp; h=height/dp
        if(w<1 || h<1) return
        c.save(); c.scale(dp,dp)
        if(Season.preview) c.badge(if(still || (Build.VERSION.SDK_INT>=26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) "❄ off" else "❄",w-23,78f)
        val now=SystemClock.elapsedRealtime()
        val clock=winterClock.now()
        day=WinterClock.dayAt(clock)
        Season.day=day
        if(previousDay!=day) {
            previousDay=day; farewell=0f
            if(day in 0..14) {
                val favorite=listOf("Dance","Smile","Shiver","Drag").maxByOrNull { prefs.getInt(it,0) }
                if(prefs.getBoolean("formed",false)) age=120f
                if(favorite=="Dance" && prefs.getInt("Dance",0)>0) dance=3f else wave=3f
                if(day==6 && clock.hour==0) { burst(w/2,h*.35f,0f,70); dance=6f }
            }
        }
        if(day !in 0..14) {
            sense(false); Season.phase=0f
            c.restore()
            if(hasWindowFocus() && day<0) postInvalidateDelayed(1000L*(86400-clock.toLocalTime().toSecondOfDay()))
            return
        }
        val saving=low || lite || power.isPowerSaveMode
        val motion=!still && (Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled())
        sense(motion && !saving && hasWindowFocus() && isShown)
        val hour=previewHour ?: clock.hour
        Frost.hour=hour
        Frost.wind=wind
        val period=WinterCycle.period(hour)
        val late=hour<3
        if(late) c.drawColor(0x28051130)
        if(period==3 || feel==3) {
            c.dot(w*.81f,37f,15f,0xfffff2c7.toInt(),100)
            c.dot(w*.81f,37f,10f,0xfffff2c7.toInt(),220)
            repeat(22) { i -> c.dot(w*((i*.618f)%1),24f+i*37%71,.9f,white,(110+80*sin(time*1.8f+i)).toInt()) }
        }
        val key=period*10000+w.toInt()
        if(key!=glowKey) {
            glowKey=key
            val tint=when(period) { 0 -> 0x40ffd095; 1 -> 0x216ebdf6; 2 -> 0x45ff9940; else -> 0x485253c9 }
            glow=RadialGradient(w*.7f,0f,w*.89f,tint,Color.TRANSPARENT,Shader.TileMode.CLAMP)
        }
        paint.shader=glow; paint.alpha=if(dark) 230 else 155
        c.drawRect(0f,0f,w,min(h,w*.9f),paint); paint.shader=null
        if((period==3 || Frost.level>=4) && !saving) repeat(3) { j ->
            repeat(28) { k -> c.dot(k*w/27,18f+10*j+sin(time*.55f+k*.23f+j)*11,24f,if(j==1) 0xff9584ff.toInt() else 0xff49dbbf.toInt(),9) }
        }
        val thaw=WinterCycle.thaw(day,clock.toLocalTime().toSecondOfDay(),clock.nano/1e9f)
        val dt=if(last==0L || !motion) 0f else ((now-last)/1000f).coerceIn(0f,.1f)
        last=now; time+=dt
        Season.motion=motion
        Season.quiet=saving
        Season.playing=music?.isPlaying==true
        Season.phase=if(motion) time else 0f
        opening-=dt
        hearts-=dt
        if(day==14 && dock>0 && progress>=1f) farewell+=if(motion) dt else 8f
        if(day==6 && clock.hour==0 && clock.minute==0 && motion)
            repeat(14) { i -> c.crystal(w*(i+.5f)/14,45f+19*sin(time*2+i),5f,time*60,gold,190) }
        val fraction=clock.toLocalTime().toSecondOfDay()/86400f
        meltScale=if(day<11) 1f else (1f-.19f*(day-11+fraction)-.12f*min(time/15f,1f)).coerceIn(.15f,1f)
        meltScale*=1f-.8f*thaw
        if(day==14) meltScale*=1f-(farewell/9f).coerceIn(0f,.95f)
        val growth=dt*(if(fast) 8 else 1)
        age+=growth
        val id=music?.currentMediaItem?.mediaId
        if(id!=track && track!=null) jump=.65f
        if(track!=id) {
            val m=music?.currentMediaItem?.mediaMetadata
            feel=Journey.weather(listOf(m?.title,m?.artist,m?.albumTitle).joinToString(" "))
        }
        track=id
        jump-=dt; dance-=dt; smile-=dt; shiver-=dt; wave-=dt; fireworks-=dt
        edges[0]=h-inset
        edges[1]=if(dock>0) edges[0]-dock+4 else -100f
        edges[2]=if(mini && id!=null) edges[0]-dock-60 else -100f
        val stride=((time%26f-13f)/10f).coerceIn(0f,1f)
        val walk=if(motion && progress>=1 && hit!=3) sin(stride*PI.toFloat()) else 0f
        slip+=(if(abs(wind)>49f) wind*.002f else -slip*2f)*dt
        slip=slip.coerceIn(-.23f,.23f)
        if(hit!=3) mx=w*(homeX+(if(homeX>.5f) -.20f else .20f)*walk+slip).coerceIn(.07f,.93f)
        my=edges[0]-18-abs(sin(time*9))*walk*3
        val pulse=if(Season.playing && motion) sin(time*4.1f) else 0f
        val storm=now<Frost.storm
        val breeze=sin(time*.24f)*.17f+sin(time*.11f)*.14f
        val mood=if(Season.playing) feel else 0
        val speed=(1f+breeze+pulse*.08f)*(when { storm -> 2.6f; mood==5 -> 1.6f; mood==4 || mood==3 -> .65f; else -> 1f })
        val tone=if(mood==1) gold else if(mood==2) 0xff88bfff.toInt() else if(Season.expanded && Season.artTint!=0) android.graphics.Color.rgb(
            150+Color.red(Season.artTint)*105/255,150+Color.green(Season.artTint)*105/255,150+Color.blue(Season.artTint)*105/255)
            else if(dark) white else Color.rgb(109,142,176)
        val count=if(saving) 18 else if(storm) flakes.size else ((if(Season.home || Season.expanded) 52 else 22)*(1f+breeze)).toInt()
        if(Season.playing) c.dot(w*.1f,23f,w*.21f,tone,(11+pulse*6).toInt())
        if(time%26f in 20f..23f && progress>=1f && dock>0 && motion) {
            val t=(time%26f-20f)/3f
            c.dot(mx+(if(mx>w/2) -1 else 1)*(12+t*64),my-7-22*sin(t*3.14159f),3f,white)
        }
        for(i in 0 until count) {
            val f=flakes[i]
            val old=f.y*h
            f.vy=min(14+f.z*39,f.vy+dt*22)
            f.y+=dt*f.vy*speed/h
            f.x=(f.x+dt*(sin(time*.68f+i)*12+sin(time*.27f)*12+wind*f.z)/w+1)%1
            val x=f.x*w
            val y=f.y*h
            val k=bin(x)
            var landed=false
            for(j in 2 downTo 0) {
                val surface=edges[j]+offsets[j][k]-relief[j][k]
                if(old<surface && y>=surface && shape[j][k]>.5f && (j==0 || min(x,w-x)>20)) {
                    if(j>0 && slide.direction!=0) continue
                    val b=banks[j]
                    for(n in max(0,k-2)..min(95,k+2))
                        b[n]=min(1f,b[n]+.022f*(3-abs(n-k)))
                    landed=true
                    break
                }
            }
            if(landed || f.y>1) {
                f.y=0f; f.vy=0f; f.x=random.nextFloat()
                continue
            }
            val z=f.z
            val size=1.35f+5.1f*z*z
            val fade=((y-28)/46).coerceIn(0f,1f)*((edges[0]-y)/26).coerceIn(0f,1f)
            val opacity=(fade*(68+145*z)*(if(x in w*.16f..w*.84f) .66f else 1f)).toInt()
            val angle=i*37f+time*(if(i%2==0) 13 else -17)*z
            if(day>=11 && (i%4!=0 || (i%100)/100f<thaw)) {
                c.line(x,y,x+sin(time+i)*2,y-size*1.8f,1f,Color.argb(opacity/2,255,198,99))
                c.dot(x,y,size*.36f,gold,opacity)
            } else c.crystal(x,y,size,angle,tone,opacity)
        }
        for(i in transferred.indices) transferred[i]=max(0f,transferred[i]-dt*(if(slide.direction==0) .85f else 4f))
        releaseSnow(dt,motion)
        for(j in 1..2) if(edges[j]>0) {
            val y=edges[j]+6
            val x=w*(.5f+wind*.004f)
            c.line(x-w*.15f,y,x+w*.15f,y,1.4f,0x52ffffff)
            c.line(x-w*.10f,y+2,x+w*.12f,y+2,1f,0x27cffaff)
            if(trails[j]>0) {
                trails[j]-=dt
                c.line(max(17f,trailX[j]-21),y-3,min(w-17,trailX[j]+21),y-3,4f,Color.argb((trails[j]*80).toInt().coerceAtLeast(0),12,22,37))
            }
        }
        for(j in 1..2) if(edges[j]>0) c.drift(j,if(slide.direction==0) growth else 0f,motion)
        if(motion) c.fallingSnow(dt)
        progress=if(!motion) 1f else ((age-45)/65).coerceIn(0f,1f)
        if(progress>=1 && !prefs.getBoolean("formed",false)) prefs.edit().putBoolean("formed",true).apply()
        if(day==14 && farewell>7 && dock>0) {
            c.line(mx-6,my,mx+6,my,12f,0xffbd4050.toInt())
            c.line(mx,my-7,mx,my+7,2f,gold); c.line(mx-7,my,mx+7,my,2f,gold)
        } else if(progress>0 && w>=260 && (dock>0 || Season.home && !Season.expanded)) frosty(c)
        if(opening>0 && motion && Season.home) {
            val t=1.55f-opening
            repeat(14) { i ->
                val a=i*.449f
                c.dot(83+cos(a)*(22+54*t),68+sin(a)*(18+26*t),1.7f,gold,(opening*146).toInt())
            }
        }
        c.drift(0,growth,motion)
        festive(c,clock,motion)
        if(opening>0f && motion && Season.home) {
            val alpha=min(1f,opening*2f)
            val rise=(1f-alpha)*22f
            c.save(); c.translate(w*.5f,h*.41f-rise)
            paint.color=Color.argb((218*alpha).toInt(),20,29,45)
            c.drawRoundRect(-97f,-38f,97f,38f,22f,22f,paint)
            introLogo?.let { logo ->
                val width=(61f+sin(time*4)*3).toInt()
                val height=(width*logo.intrinsicHeight/logo.intrinsicWidth.coerceAtLeast(1)).coerceIn(8,19)
                logo.alpha=(255*alpha).toInt(); logo.setBounds(-width,-9-height,width,-9+height); logo.draw(c)
            }
            paint.color=Color.argb((255*alpha).toInt(),255,211,140); paint.textSize=12f
            paint.textAlign=Paint.Align.CENTER; c.drawText(Season.title(),0f,23f,paint); c.restore()
        }
        for(f in spray) if(f.life>0 && motion) {
            f.x+=dt*f.vx; f.y+=dt*f.vy; f.vy+=dt*320; f.life-=dt
            c.crystal(f.x,f.y,1+2*f.z,f.life*210,tone,(f.life*310).toInt())
        }
        c.restore()
        if(!hasWindowFocus() && Season.foreground && isShown) postInvalidateDelayed(1000L)
        if(hasWindowFocus() && isShown) {
            if(!motion || saving) postInvalidateDelayed(if(motion) 55L else 1000L)
            else postInvalidateOnAnimation()
        }
    }
    private fun frosty(c:Canvas)=with(c) {
        val playing=music?.isPlaying==true
        val scarf=when(prefs.getInt("outfit",0)) {
            1 -> 0xffce3346.toInt()
            2 -> 0xff218870.toInt()
            3 -> 0xff406fb8.toInt()
            else -> when(day) {
            in 7..10 -> Color.rgb(44,98,161)
            in 11..14 -> Color.rgb(184,113,28)
            else -> Color.rgb(157,49,35)
            }
        }
        save()
        translate(mx+if(shiver>0) sin(time*48)*2 else 0f,my+7-max(0f,sin(jump.coerceAtLeast(0f)*4.83f))*9)
        rotate((-wind*.24f).coerceIn(-15f,15f))
        if(day==14) {
            translate(min(w*.08f, farewell*3),0f)
            line(-23f,2f,-15f,2f,9f,0xff9a6141.toInt());line(-21f,-4f,-17f,-4f,1.5f,gold)
        }
        if(Frost.level>=2 || Frost.hour>=20 || Frost.hour<6) {
            dot(-17f,-2f,9f,gold,46);line(-17f,-8f,-17f,1f,5f,ink);dot(-17f,-3f,2.3f,gold)
        }
        if(time%18>14) {
            val u=(time%18-14)/4
            dot(-32+22*u,5-10*sin(u*3.14f),1+4*u,white)
        }
        val size=min(1f,progress*2)*(if(day==14) .9f else 1.12f)
        if(hearts>0 && Season.motion) {
            paint.textSize=13f; paint.color=Color.rgb(241,76,101)
            repeat(3) { i -> drawText("♥",sin(time*4+i)*9,-27-(1.9f-hearts)*22-i*9,paint) }
        }
        translate(0f, if(playing) 2.3f*sin(time*5) else 1.1f*sin(time*2))
        dot(0f,7f,10f,ink,35)
        scale(size,size)
        rotate(when { dance>0 || day==13 -> sin(time*10)*14; playing -> sin(time*4)*5; else -> 0f })
        fun snow(y:Float,r:Float) {
            save(); translate(0f,y); scale(r,r)
            paint.shader=if(Frost.level>=5) null else ball; dot(0f,0f,1f,if(Frost.level>=5) gold else white); paint.shader=null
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
                if(playing || Frost.level>=1) line(side*8,-16f,side*8,-12f,3f,ink)
            }
            line(-1f,-12f,2f,-12f,1.6f,Color.rgb(229,106,19))
            if(smile>0 || dance>0) for(i in -2..2) dot(i.toFloat(),-10f-i*i*.25f,.5f,ink)
            dot(0f,-2f,1.2f,ink); dot(0f,3f,1.2f,ink)
            line(-7f,-7f,7f,-7f,4f,scarf); line(5f,-6f,8f,3f,3f,scarf)
            dot(0f,-20f,6f,scarf)
            line(-7f,-19f,7f,-19f,3f,if(day==6) white else scarf)
            for(i in -4..4) line(i*1.45f,-20f,i*1.45f,-18f,.45f,gold)
            dot(3f,-26f,2.8f,white)
            if(day==6) {
                val gx=if(smile>0) 19f else 14f
                line(gx-3,-7f,gx+3,-7f,6f,Color.rgb(196,32,56))
                line(gx,-10f,gx,-4f,1.4f,gold)
                line(gx-4,-10f,gx+4,-10f,1.4f,gold)
            }
            if(day>=11) {
                repeat(9) { i -> line(-5f+i*.6f,-20f-i,5f-i*.6f,-20f-i,1.5f,gold) }
                dot(0f,-30f,2f,white)
            }
            if(day==5 || day==6) repeat(5) { i -> dot(-6f+3*i,-7f,1f,if(i%2==0) gold else white,(180+65*sin(time*4+i)).toInt()) }
            if(!playing && dance<=0 && smile<=0 && wave<=0 && day!=13 && day!=14) {
                paint.color=if(dark) white else ink
                paint.textSize=8f
                drawText("z",13f,-18f-5*(time%2),paint)
            }
            if(time%16<2) crystal(14f,-15f-5*(2-time%16),3f,time*20,white,215)
            restore()
        }
        restore()
    }
    private fun festive(c:Canvas,date:LocalDateTime,motion:Boolean)=with(c) {
        val seconds=date.toLocalTime().toSecondOfDay()
        val left=86400-seconds
        if(day in 5..6 || Frost.level>=3) for(i in 0..18) {
            val x=i*w/18; val y=25f+15*sin(i*PI.toFloat()/18)
            if(i>0) line(x-w/18,25f+15*sin((i-1)*PI.toFloat()/18),x,y,.7f,0x88987549.toInt())
            if(i%3==1) crystal(x,y+8,4f,time*15,gold,195)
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
            6 -> if(Season.home && !Season.expanded) "" else "Merry Christmas"
            13 -> "Happy New Year 2027"
            14 -> "See you next winter"
            else -> ""
        }
        if(label.isNotEmpty()) badge(label,w/2,44f)
        if(day==12 && left<=10) {
            save(); translate(w/2,h*.25f)
            val pulse=if(motion) 2.5f+.3f*sin(time*6) else 2.5f
            scale(pulse,pulse); badge(left.toString(),0f,0f); restore()
        }
        if(day==13 && seconds<6 && motion) {
            val u=(seconds+date.nano/1e9f)/6f
            paint.textSize=34f+8f*u; paint.textAlign=Paint.Align.CENTER
            paint.setShadowLayer(7f,0f,1f,ink)
            paint.color=Color.argb((255*min(1f,(1-u)*4)).toInt(),255,218,149)
            drawText("WEST  2027",w*.5f,h*.3f-20*u,paint); paint.clearShadowLayer()
        }
        if(day==13 && motion) repeat(34) { i ->
            val x=w*((i*.618f+.03f*sin(time+i)+1)%1)
            val y=h*((time*.13f+i*.371f)%1)
            line(x,y,x+3*cos(i+time*3),y+4,1.8f,if(i%2==0) gold else 0xffcb9eff.toInt())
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
