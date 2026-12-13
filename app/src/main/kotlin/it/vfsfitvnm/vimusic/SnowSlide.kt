package it.vfsfitvnm.vimusic

import kotlin.math.abs

/** Input is filtered lateral gravity in screen coordinates, in m/s². */
internal class SnowSlide {
    var direction=0
        private set
    var front=0
        private set
    private var held=0f
    private var candidate=0
    private var elapsed=0f
    fun reset() {
        direction=0; front=0; held=0f; candidate=0; elapsed=0f
    }
    fun step(gravity:Float,dt:Float) {
        if(dt<=0f) return
        if(direction==0) {
            val side=when {
                gravity>=3.6f -> 1
                gravity<=-3.6f -> -1
                else -> 0
            }
            if(candidate!=side || side==0) held=0f
            candidate=side
            if(side==0) return
            held+=dt
            if(held<.11f) return
            direction=side
        }
        elapsed+=dt
        front=(96f*elapsed/.46f).toInt().coerceAtMost(96)
        if(elapsed>.75f && (abs(gravity)<1.9f || direction*gravity<0f)) reset()
    }
}
