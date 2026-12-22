package elliptic

import java.io.File
import kotlin.math.abs
import kotlin.test.*

class SampleBankTest {
    @Test fun optionalPacksMatchCatalogAndDecode() {
        val dir = listOf(File("sound-packs"),File("../sound-packs")).first { it.isDirectory }
        for (spec in PackCatalog.packs) {
            val bytes = File(dir,spec.asset).readBytes()
            verifyPack(spec,bytes)
            val files = unpackSoundPack(bytes,spec.id)
            for (patch in InstrumentCatalog.patches.filter { it.pack == spec.id })
                for ((label,root) in patch.roots) {
                    val sample = decodeWave(files.getValue("${patch.id}-$label.wav"),root)
                    assertTrue(sample.pcm.any { abs(it) > 0.001f })
                }
            val corrupt = bytes.copyOf()
            corrupt[corrupt.lastIndex] = (corrupt.last().toInt() xor 1).toByte()
            assertFails { verifyPack(spec,corrupt) }
        }
    }

    @Test fun everyBundledPatchProducesSignal() {
        val relative = "src/commonMain/composeResources/files/samples"
        val dir = listOf(File(relative), File("shared/$relative")).first { it.isDirectory }
        for (patch in InstrumentCatalog.patches.filter { it.pack == null }) {
            val samples = patch.roots.map { (label, root) ->
                decodeWave(File(dir,"${patch.id}-$label.wav").readBytes(),root)
            }
            if (patch.stereo) {
                assertTrue(samples.all { it.right != null }, "${patch.id} lost its stereo channels")
                assertTrue(samples.any { sample ->
                    sample.pcm.indices.any { abs(sample.pcm[it]-sample.right!![it]) > 0.001f }
                }, "${patch.id} has identical channels")
            }
            val normalized = normalizeSamples(samples)
            assertTrue(normalized.any { sample -> sample.pcm.any { abs(it) > 0.5f } }, patch.id)
            val renderer = PcmRenderer(44100,mapOf(patch.id to normalized))
            renderer.enqueue(listOf(RenderEvent(0,22050,60,0.8,InstrumentCatalog.instrument(patch,Instrument()))))
            val buffer = FloatArray(32768)
            renderer.render(buffer)
            assertTrue(buffer.any { abs(it) > 0.005f }, "Silent patch: ${patch.id}")
            assertTrue(buffer.all { it.isFinite() && abs(it) <= 1f }, patch.id)
        }
    }
}
