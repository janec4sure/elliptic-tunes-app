package elliptic

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.test.Test

/** Optional renders for listening and spectral diagnostics. */
class BassArticulationExportTest {
    @Test fun export() {
        val dir = System.getenv("BASS_ARTICULATION_DIR")?.let(::File) ?: return
        require(dir.mkdirs() || dir.isDirectory)
        val rate = 44100
        val frames = rate * 4 / 5
        val metrics = mutableListOf("file,peak,rms,monoRms,maxStep,hostRenderMs")
        for (patch in BassPatch.entries) for (pitch in listOf(28,43,62,86)) for (reference in listOf(false,true)) {
            val original = patch.applyTo(Instrument(gain = 0.6))
            val sound = if (reference) original.copy(stereoWidth = 0.0,
                bassDesign = original.bassDesign.copy(movement = 0.0,detuneCents = 0.0),
                envelope = Envelope(0.01,0.1,1.0,0.06)) else original
            val renderer = PcmRenderer(rate,emptyMap(),rawOutput = true)
            renderer.enqueue(listOf(RenderEvent(0,frames*9L/10,pitch,0.8,sound,bpm = 172.0)))
            val out = FloatArray(frames*2)
            val start = System.nanoTime()
            renderer.render(out)
            val ms = (System.nanoTime()-start)/1e6
            val name = "${if (reference) "reference" else "patch"}-${patch.name}-$pitch.wav"
            val data = ByteBuffer.allocate(44+out.size*2).order(ByteOrder.LITTLE_ENDIAN)
            fun tag(s: String) { data.put(s.toByteArray(Charsets.US_ASCII)) }
            tag("RIFF"); data.putInt(36+out.size*2); tag("WAVEfmt "); data.putInt(16)
            data.putShort(1); data.putShort(2); data.putInt(rate); data.putInt(rate*4)
            data.putShort(4); data.putShort(16); tag("data"); data.putInt(out.size*2)
            var peak = 0.0; var energy = 0.0; var mono = 0.0; var jump = 0.0
            for (n in out.indices) {
                val x = out[n].toDouble()
                peak = maxOf(peak,abs(x)); energy += x*x
                if (n >= 2) jump = maxOf(jump,abs(x-out[n-2]))
                if (n % 2 == 0) { val m = (x+out[n+1])*0.5; mono += m*m }
                data.putShort((x.coerceIn(-1.0,1.0)*32767).toInt().toShort())
            }
            File(dir,name).writeBytes(data.array())
            metrics += "$name,$peak,${sqrt(energy/out.size)},${sqrt(mono/frames)},$jump,$ms"
        }
        File(dir,"metrics.csv").writeText(metrics.joinToString("\n",postfix = "\n"))
    }
}
