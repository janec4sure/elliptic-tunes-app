package elliptic

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import kotlin.test.*

/** Opt-in host export. Set DNB_BASELINE_DIR to a directory outside the repository. */
class DnbBaselineExportTest {
    private fun root(): File = listOf(File("."),File("..")).first {
        File(it,"src/commonMain/composeResources/files/samples").isDirectory ||
            File(it,"shared/src/commonMain/composeResources/files/samples").isDirectory
    }
    private fun bank(configs: List<GenerationConfig>): SampleBank {
        val root = root()
        val shared = if (File(root,"src").isDirectory) root else File(root,"shared")
        val samples = File(shared,"src/commonMain/composeResources/files/samples")
        val packs = listOf(File(root,"sound-packs"),File(root,"../sound-packs")).first { it.isDirectory }
        val result = mutableMapOf<String,List<Sample>>()
        val breakSources = configs.filter { it.breakSettings.enabled || it.breakSettings.allowEvolution }
            .map { it.breakSettings.source }.distinct()
        for (source in breakSources) {
            val raw = when (source) {
                BreakSource.Original -> File(samples.parentFile,"breaks/original-174.wav").readBytes()
                BreakSource.EatMe -> {
                    val spec = requireNotNull(PackCatalog.find("break-recordings"))
                    val bytes = File(packs,spec.asset).readBytes()
                    verifyPack(spec,bytes)
                    unpackSoundPack(bytes,spec.id).getValue("eatme-108.wav")
                }
            }
            result[source.sampleId] = listOf(decodeWave(raw,60))
        }
        for (id in listOf("kit-kick","kit-snare","kit-hat","kit-shaker"))
            result[id] = normalizeSamples(listOf(decodeWave(File(samples,"$id-C4.wav").readBytes(),60)))
        val patches = configs.flatMap { listOf(it.melody,it.bass,it.harmony)+it.tracks.orEmpty().map { t -> t.instrument } }
            .mapNotNull { InstrumentCatalog.find(it.sample) }.distinctBy { it.id }
        for ((pack, group) in patches.groupBy { it.pack }) {
            val files = if (pack != null) {
                val spec = requireNotNull(PackCatalog.find(pack))
                val bytes = File(packs,spec.asset).readBytes()
                verifyPack(spec,bytes)
                unpackSoundPack(bytes,pack)
            } else emptyMap()
            for (patch in group) result[patch.id] = normalizeSamples(patch.roots.map { (label,rootNote) ->
                val file = "${patch.id}-$label.wav"
                prepareSample(if (pack == null) File(samples,file).readBytes() else files.getValue(file),
                    patch,rootNote,label)
            })
        }
        return result
    }

    @Test fun exportBaselines() {
        val destination = System.getenv("DNB_BASELINE_DIR") ?: return
        val dir = File(destination).absoluteFile
        require(dir.mkdirs() || dir.isDirectory)
        val rate = 44100
        val available = listOf("Neuro DnB","Atmospheric Liquid DnB","Jungle DnB","Drumfunk DnB")
        val names = System.getenv("DNB_BASELINE_PRESET")?.let { selected ->
            require(selected in available) { "Unknown baseline preset: $selected" }
            listOf(selected)
        } ?: available
        val seeds = listOf(101,202,303)
        val json = Json { prettyPrint = true; encodeDefaults = true }
        for (name in names) {
            val base = FactoryPresets.all.getValue(name)
            for (seed in seeds) {
                val detailOverride = System.getenv("DNB_BASELINE_DRUM_DETAIL")?.let {
                    when (it) { "on" -> true; "off" -> false; else -> error("Use on or off") }
                }
                val breakOverride = System.getenv("DNB_BASELINE_BREAKS")?.let {
                    when (it) { "on" -> true; "off" -> false; else -> error("Use on or off") }
                }
                val source = System.getenv("DNB_BASELINE_BREAK_SOURCE")?.let {
                    when (it) { "original" -> BreakSource.Original; "eatme" -> BreakSource.EatMe
                        else -> error("Use original or eatme") }
                } ?: base.breakSettings.source
                val config = base.copy(seed = seed, dnbDrumDetail = base.dnbDrumDetail.copy(
                    enabled = detailOverride ?: base.dnbDrumDetail.enabled),
                    breakSettings = if (breakOverride == null) base.breakSettings else
                        base.breakSettings.copy(enabled = breakOverride,allowEvolution = false,source = source))
                val engine = CompositionEngine()
                val evolution = EvolutionPlanner()
                var memory = EvolutionMemory()
                var state = engine.initial(seed)
                var frame = 0L
                var tempo = config.bpm.toDouble()
                val scenes = mutableListOf<Pair<Long,GenerationConfig>>()
                val events = mutableListOf<RenderEvent>()
                val digest = MessageDigest.getInstance("SHA-256")
                val bars = config.arrangement.timeline().sumOf { it.phrases } * config.phraseBars
                require(bars > 0 && bars % config.phraseBars == 0)
                repeat(bars/config.phraseBars) {
                    val (scene,nextMemory) = evolution.plan(config,state.bar,memory)
                    memory = nextMemory
                    val c = scene.config
                    val tick = state.bar*config.meter.ticks
                    val targetTempo = tempo+(c.bpm-tempo).coerceIn(-2.0,2.0)
                    val clock = ScoreClock(frame,tick,rate*60.0/tempo*config.meter.ticks/QUARTER,
                        config.meter.ticks,rate*60.0/targetTempo*config.meter.ticks/QUARTER,
                        config.phraseBars*config.meter.ticks)
                    val segment = engine.generate(c,state)
                    digest.update(segment.events.toString().toByteArray())
                    scenes += frame to c
                    for (e in segment.events) {
                        if (e.trackId == null && (if (e.drum != null) !c.drumsEnabled else e.voice !in c.enabledLayers)) continue
                        val at = clock.frameAt(e.start).roundToLong()
                        val stop = clock.frameAt(e.start+e.duration).roundToLong()
                        val inst = if (e.drum != null && e.trackId == null) Instrument(Wave.Sine,gain = 0.95)
                            else if (e.response && e.trackId == null) c.melody.copy(sample = "shakuhachi",
                                envelope = InstrumentCatalog.find("shakuhachi")!!.envelope,gain = c.melody.gain*0.7)
                            else c.instrumentFor(e).let { it.copy(cutoff = (it.cutoff*e.toneFactor).coerceAtLeast(40.0)) }
                        events += RenderEvent(at,(stop-at).coerceAtLeast(1),e.pitch,e.velocity,inst,e.drum,e.voice,
                            trackId = e.trackId,bpm = tempo,breakSlice = e.breakSlice)
                    }
                    frame = clock.frameAt(tick+config.phraseBars.toLong()*config.meter.ticks).roundToLong()
                    tempo = targetTempo
                    state = segment.next
                }
                val folder = File(dir,"${name.lowercase().replace(" ","-")}-${seed}")
                require(folder.mkdirs() || folder.isDirectory)
                val roles = config.tracks.orEmpty().associate { it.id to it.role }
                fun role(e: RenderEvent) = roles[e.trackId] ?: if (e.drum != null) TrackRole.Drums else when(e.layer) {
                    Voice.Melody -> TrackRole.Melody
                    Voice.Bass -> TrackRole.Bass
                    Voice.Harmony -> TrackRole.Harmony
                }
                val bank = bank(scenes.map { it.second })
                val metrics = buildJsonObject {
                    put("preset",name); put("seed",seed); put("sampleRate",rate); put("frames",frame)
                    put("eventSha256",digest.digest().joinToString("") { "%02x".format(it) })
                    put("config",json.encodeToJsonElement(config))
                    putJsonArray("sampleIds") { bank.keys.sorted().forEach { add(it) } }
                    putJsonObject("packs") {
                        bank.keys.mapNotNull { InstrumentCatalog.find(it)?.pack }.distinct().sorted().forEach { id ->
                            put(id,requireNotNull(PackCatalog.find(id)).sha256)
                        }
                    }
                    put("sourceRevision",System.getenv("DNB_SOURCE_REVISION") ?: "unrecorded")
                    putJsonObject("renders") {
                        val stems = if (System.getenv("DNB_BASELINE_MIX_ONLY") == "1") listOf<TrackRole?>(null)
                            else listOf<TrackRole?>(null)+TrackRole.entries
                        for (stem in stems) {
                            val selected = if (stem == null) events else events.filter { role(it) == stem }
                            val label = stem?.name?.lowercase() ?: "mix"
                            val mixer = SessionMixer(rate,bank)
                            for ((at,c) in scenes) mixer.scheduleScene(at,c,emptySet())
                            mixer.enqueue(selected)
                            val start = System.nanoTime()
                            val buffer = FloatArray(1024*2)
                            RandomAccessFile(File(folder,"$label.wav"),"rw").use { file ->
                                file.setLength(0)
                                fun ascii(s: String) = file.write(s.toByteArray(Charsets.US_ASCII))
                                fun u16(n: Int) { file.write(n and 255); file.write((n ushr 8) and 255) }
                                fun u32(n: Int) { u16(n); u16(n ushr 16) }
                                val bytes = Math.toIntExact(frame*4)
                                ascii("RIFF"); u32(36+bytes); ascii("WAVEfmt "); u32(16); u16(1); u16(2)
                                u32(rate); u32(rate*4); u16(4); u16(16); ascii("data"); u32(bytes)
                                var remaining = frame
                                val pcm = ByteArray(buffer.size*2)
                                while (remaining > 0) {
                                    val count = minOf(1024L,remaining).toInt()
                                    val block = if (count == 1024) buffer else FloatArray(count*2)
                                    mixer.render(block)
                                    for (i in 0 until count*2) {
                                        val v = (block[i].coerceIn(-1f,1f)*32767).roundToInt()
                                        pcm[i*2] = v.toByte(); pcm[i*2+1] = (v shr 8).toByte()
                                    }
                                    file.write(pcm,0,count*4)
                                    remaining -= count
                                }
                            }
                            val elapsed = (System.nanoTime()-start)/1e9
                            putJsonObject(label) {
                                put("hostRenderSeconds",elapsed)
                                put("hostMaxHeapBytes",Runtime.getRuntime().maxMemory())
                                put("integratedLufs",mixer.meter.integratedLufs?.let { JsonPrimitive(it) } ?: JsonNull)
                            }
                        }
                    }
                }
                File(folder,"manifest.json").writeText(json.encodeToString(JsonObject.serializer(),metrics))
                assertTrue(File(folder,"mix.wav").length() > 44)
            }
        }
    }
}
