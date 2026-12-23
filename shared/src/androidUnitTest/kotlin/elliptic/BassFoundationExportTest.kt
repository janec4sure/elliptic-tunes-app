package elliptic

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.test.Test

/** Opt-in isolated renders for audio inspection and host cost measurements. */
class BassFoundationExportTest {
    @Test fun export() {
        val dir = System.getenv("BASS_FOUNDATION_DIR")?.let(::File) ?: return
        require(dir.mkdirs() || dir.isDirectory)
        val rate = 44100
        val frames = rate
        val report = mutableListOf("file,seconds,peak,rms,maxAdjacentStep,hostRenderMs")
        for (pitch in listOf(28,38,50,62,74,86)) for (kind in listOf("sub","mid-static","mid-moving","reference")) {
            val inst = if (kind == "sub") Instrument(timbre = SynthTimbre.FoundationSub,
                envelope = Envelope(0.009,0.1,1.0,0.06))
            else Instrument(timbre = SynthTimbre.FoundationMid,cutoff = 2600.0,stereoWidth = 0.8,
                envelope = Envelope(0.009,0.1,1.0,0.06),
                bassDesign = BassDesign(character = BassCharacter.Neuro,
                    movement = if (kind == "mid-moving") 0.6 else 0.0,
                    detuneCents = if (kind == "reference") 0.0 else 9.0))
            val r = PcmRenderer(rate,emptyMap(),rawOutput = true)
            r.enqueue(listOf(RenderEvent(0,frames*9L/10,pitch,0.8,inst,bpm = 172.0)))
            val out = FloatArray(frames*2)
            val start = System.nanoTime()
            r.render(out)
            val elapsed = (System.nanoTime()-start)/1e6
            val name = "$kind-$pitch.wav"
            val data = ByteBuffer.allocate(44+out.size*2).order(ByteOrder.LITTLE_ENDIAN)
            fun tag(s: String) { data.put(s.toByteArray(Charsets.US_ASCII)) }
            tag("RIFF"); data.putInt(36+out.size*2); tag("WAVEfmt "); data.putInt(16)
            data.putShort(1); data.putShort(2); data.putInt(rate); data.putInt(rate*4)
            data.putShort(4); data.putShort(16); tag("data"); data.putInt(out.size*2)
            var peak = 0.0; var energy = 0.0; var jump = 0.0
            for (n in out.indices) {
                val x = out[n].toDouble()
                peak = maxOf(peak,abs(x)); energy += x*x
                if (n >= 2) jump = maxOf(jump,abs(x-out[n-2]))
                data.putShort((x.coerceIn(-1.0,1.0)*32767).toInt().toShort())
            }
            File(dir,name).writeBytes(data.array())
            report += "$name,1,$peak,${sqrt(energy/out.size)},$jump,$elapsed"
        }
        File(dir,"metrics.csv").writeText(report.joinToString("\n",postfix = "\n"))
    }
}
