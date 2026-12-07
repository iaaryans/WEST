package it.vfsfitvnm.vimusic.audio
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class StudioDspTest {
    @Test fun defaultIsFlat(){assertTrue(StudioDspConfig().flat);assertEquals(1.0,StudioDspConfig().gain,1e-9)}
    @Test fun invalidPreferencesAreBounded(){assertEquals(List(10){0},parseStudioBands("1,2"));assertEquals(List(10){6},parseStudioBands(List(10){"99"}.joinToString(",")))}
    @Test fun stackedBoostsReserveHeadroom(){assertEquals(10.0.pow(-10.0/20),StudioDspConfig(bass=6,vocal=4).gain,1e-9)}
    @Test fun filtersStayFinite(){for(rate in listOf(44100,48000,96000))for(hz in studioBandHz.filter{it<rate*.45})for(db in listOf(-6,6)){val f=StudioBiquad(rate,StudioBand(hz,db));repeat(48000){assertTrue(f.process(sin(it*.1)*32767).isFinite())}}}
}
