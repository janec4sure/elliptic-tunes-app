package elliptic

import okio.Buffer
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

    @Test fun streamingReadKeepsOnlyRequestedSamples() {
        val dir = listOf(File("sound-packs"),File("../sound-packs")).first { it.isDirectory }
        val spec = requireNotNull(PackCatalog.find("rk-keys"))
        val bytes = File(dir,spec.asset).readBytes()
        val all = unpackSoundPack(bytes,spec.id)
        val wanted = setOf(all.keys.first())
        val selected = readSelectedPack(Buffer().write(bytes),spec,all.keys,wanted)
        assertEquals(wanted,selected.keys)
        assertTrue(selected.values.first().contentEquals(all.getValue(wanted.first())))
        val corrupted = bytes.copyOf()
        corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 1).toByte()
        assertFails { readSelectedPack(Buffer().write(corrupted),spec,all.keys,wanted) }
    }

    @Test fun atmosphericVoicesRenderWithStereoAndMonoEnergy() {
        val dir = listOf(File("sound-packs"),File("../sound-packs")).first { it.isDirectory }
        val spec = requireNotNull(PackCatalog.find("atmospheric-voices"))
        val bytes = File(dir,spec.asset).readBytes()
        verifyPack(spec,bytes)
        val files = unpackSoundPack(bytes,spec.id)
        val patches = InstrumentCatalog.patches.filter { it.pack == spec.id }
        val bank = patches.associate { patch ->
            patch.id to normalizeSamples(patch.roots.map { (label,root) ->
                decodeWave(files.getValue("${patch.id}-$label.wav"),root)
            })
        }
        val renderer = PcmRenderer(22050,bank)
        renderer.enqueue(patches.mapIndexed { index, patch ->
            RenderEvent(index*500L,6000,patch.roots.values.first(),0.5,
                InstrumentCatalog.instrument(patch,Instrument()).copy(pan = if (index%2 == 0) -0.4 else 0.4,gain = 0.18))
        })
        val out = FloatArray(16000)
        renderer.render(out)
        assertTrue(out.all { it.isFinite() && abs(it) <= 1f })
        assertTrue((out.indices step 2).any { abs(out[it]-out[it+1]) > 0.001f })
        assertTrue((out.indices step 2).any { abs((out[it]+out[it+1])*0.5f) > 0.001f })
    }

    @Test fun everyBundledPatchProducesSignal() {
        val relative = "src/commonMain/composeResources/files/samples"
        val dir = listOf(File(relative), File("shared/$relative")).first { it.isDirectory }
        for (patch in InstrumentCatalog.patches.filter { it.pack == null && !InstrumentLibrary.isRetired(it.id) }) {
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
