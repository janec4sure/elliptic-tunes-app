package elliptic

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

expect class PlatformOutput(rate: Int) {
    fun start()
    suspend fun write(buffer: FloatArray)
    fun pause()
    fun close()
}
expect class SettingsStore() {
    fun read(): String?
    fun write(value: String)
}
expect fun playbackStatusChanged(status: PlayStatus)

enum class PlayStatus { Stopped, Playing, Paused, Loading, Error }
data class PlayerState(val status: PlayStatus = PlayStatus.Stopped, val config: GenerationConfig = GenerationConfig(),
    val activeConfig: GenerationConfig = GenerationConfig(), val bar: Long = 0, val degree: Int = 0,
    val chords: List<Int> = emptyList(), val preview: List<ScoreEvent> = emptyList(), val error: String? = null)
@Serializable data class SavedSettings(val version: Int = 1, val current: GenerationConfig = GenerationConfig(),
    val presets: Map<String,GenerationConfig> = emptyMap())
object FactoryPresets {
    val all = mapOf(
        "Ambient" to GenerationConfig(),
        "Reflective" to GenerationConfig(tonic = 2, bpm = 68, texture = Texture.Blocks, contour = Contour.Descending,
            restChance = 0.25, melody = Instrument(Wave.Sine), progression = listOf(0,5,3,4)),
        "Cinematic" to GenerationConfig(tonic = 0, bpm = 96, scale = Scale.HarmonicMinor,
            chordSize = 4, progression = listOf(0,3,5,4), contour = Contour.Arch, chordBars = 2),
        "Koto Dawn" to GenerationConfig(tonic = 2, scale = Scale.Hirajoshi, bpm = 72,
            fixedChord = true, progression = listOf(0), texture = Texture.Blocks,
            melody = Instrument(sample = "koto", envelope = InstrumentCatalog.find("koto")!!.envelope),
            harmony = Instrument(sample = "harp", gain = 0.25, envelope = InstrumentCatalog.find("harp")!!.envelope)),
        "Bamboo Night" to GenerationConfig(tonic = 4, scale = Scale.InSen, bpm = 64,
            fixedChord = true, progression = listOf(0), texture = Texture.Off,
            melody = Instrument(sample = "shakuhachi", envelope = InstrumentCatalog.find("shakuhachi")!!.envelope)),
        "Playful" to GenerationConfig(tonic = 0, bpm = 125, scale = Scale.Major, progression = listOf(0,4,5,3),
            swing = 0.22, variation = 0.45, restChance = 0.08, melody = Instrument(sample = "marimba"))
    )
}
class PlaybackController {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val store = SettingsStore()
    private val saved = runCatching { store.read()?.let { json.decodeFromString<SavedSettings>(it) } }
        .getOrNull()?.takeIf { it.version == 1 } ?: SavedSettings()
    private val mutable = MutableStateFlow(PlayerState(config = saved.current.validated(), activeConfig = saved.current.validated()))
    val state: StateFlow<PlayerState> = mutable.asStateFlow()
    private val presetFlow = MutableStateFlow(saved.presets.mapValues { it.value.validated() })
    val presets: StateFlow<Map<String,GenerationConfig>> = presetFlow.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var audition: Job? = null
    private val previews = Channel<Instrument>(Channel.CONFLATED)
    private var output: PlatformOutput? = null
    private fun persist() = store.write(json.encodeToString(SavedSettings(current = mutable.value.config, presets = presetFlow.value)))
    fun configure(config: GenerationConfig) {
        val c = config.validated()
        mutable.update { it.copy(config = c) }
        persist()
    }
    fun preset(name: String) { (FactoryPresets.all[name] ?: presetFlow.value[name])?.let { configure(it) } }
    fun savePreset(name: String) {
        val n = name.trim().take(60)
        if (n.isNotEmpty() && n !in FactoryPresets.all) { presetFlow.value = presetFlow.value + (n to mutable.value.config); persist() }
    }
    fun deletePreset(name: String) { presetFlow.value = presetFlow.value - name; persist() }
    fun renamePreset(old: String, new: String) {
        val n = new.trim().take(60)
        val value = presetFlow.value[old] ?: return
        if (n.isEmpty() || n in FactoryPresets.all || (n != old && n in presetFlow.value)) return
        presetFlow.value = (presetFlow.value - old) + (n to value)
        persist()
    }
    fun preview(instrument: Instrument) {
        when (mutable.value.status) {
            PlayStatus.Playing -> previews.trySend(instrument)
            PlayStatus.Stopped, PlayStatus.Error -> {
                audition?.cancel()
                audition = scope.launch {
                    var sink: PlatformOutput? = null
                    try {
                        val bank = withContext(Dispatchers.Default) { loadSamples() }
                        val out = PlatformOutput(44100)
                        sink = out
                        out.start()
                        withContext(Dispatchers.Default) {
                            val renderer = PcmRenderer(44100,bank)
                            renderer.enqueue(listOf(RenderEvent(0,44100,60,0.8,instrument)))
                            val buffer = FloatArray(1024)
                            repeat(150) {
                                ensureActive()
                                renderer.render(buffer)
                                out.write(buffer)
                            }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: Throwable) { mutable.update { it.copy(error = e.message ?: "Preview failed") } }
                    finally { sink?.close() }
                }
            }
            else -> Unit
        }
    }
    fun regenerate() = configure(mutable.value.config.copy(seed = kotlin.random.Random.nextInt()))
    private fun status(s: PlayStatus) {
        mutable.update { it.copy(status = s) }
        playbackStatusChanged(s)
    }
    fun play() {
        if (mutable.value.status == PlayStatus.Playing || mutable.value.status == PlayStatus.Loading) return
        if (mutable.value.status == PlayStatus.Paused) {
            output?.start(); status(PlayStatus.Playing); return
        }
        status(PlayStatus.Loading)
        job = scope.launch {
            var owned: PlatformOutput? = null
            try {
                audition?.cancelAndJoin()
                val bank = withContext(Dispatchers.Default) { loadSamples() }
                ensureActive()
                val rate = 44100
                val sink = PlatformOutput(rate)
                owned = sink
                output = sink
                sink.start()
                status(PlayStatus.Playing)
                withContext(Dispatchers.Default) {
                    data class Timeline(val start: Long, val end: Long, val bar: Long,
                        val barFrames: Double, val config: GenerationConfig, val segment: Segment,
                        val firstIndex: Int = 0, val bars: Int = config.phraseBars)
                    val renderer = PcmRenderer(rate, bank)
                    val engine = CompositionEngine()
                    var config = mutable.value.config
                    var composition = engine.initial(config.seed)
                    var nextFrame = 0L
                    val timeline = mutableListOf<Timeline>()
                    val buffer = FloatArray(1024)
                    while (isActive) {
                        if (mutable.value.status == PlayStatus.Paused) { delay(20); continue }
                        val requested = mutable.value.config
                        renderer.volume = requested.volume
                        previews.tryReceive().getOrNull()?.let { instrument ->
                            renderer.enqueue(listOf(RenderEvent(renderer.frame+512,rate.toLong(),60,0.8,instrument)))
                        }
                        val lookahead = (rate*60.0/config.bpm * config.meter.ticks/QUARTER * 2).toLong()
                        while (nextFrame <= renderer.frame+lookahead) {
                            val musicalRequest = requested.copy(volume = config.volume, bpm = config.bpm)
                            if (musicalRequest != config) {
                                val resetSeed = requested.seed != config.seed
                                config = musicalRequest
                                composition = if (resetSeed) engine.initial(config.seed).copy(bar = composition.bar)
                                    else composition.copy(motif = emptyList(), currentDegree = 0, lastPhrase = emptyList())
                            }
                            val segment = engine.generate(config, composition)
                            val framesPerTick = rate*60.0/config.bpm/QUARTER
                            val barFrames = config.meter.ticks*framesPerTick
                            val tickStart = composition.bar*config.meter.ticks
                            val end = nextFrame+(config.phraseBars*barFrames).toLong()
                            renderer.enqueue(segment.events.map { e ->
                                RenderEvent(nextFrame+((e.start-tickStart)*framesPerTick).toLong(),
                                    (e.duration*framesPerTick).toLong(), e.pitch, e.velocity, config.instrument(e.voice))
                            })
                            timeline += Timeline(nextFrame,end,composition.bar,barFrames,config,segment)
                            nextFrame = end
                            composition = segment.next
                        }
                        while (timeline.size > 1 && timeline[0].end <= renderer.frame) timeline.removeAt(0)
                        if (requested.bpm != config.bpm) {
                            val current = timeline.first()
                            val used = (((renderer.frame-current.start)/current.barFrames).toInt()+1).coerceIn(1,current.bars)
                            val boundary = if (used == current.bars) current.end else current.start+(used*current.barFrames).toLong()
                            val future = timeline.firstOrNull { it.start >= boundary || it.end > boundary }
                            val oldBpm = if (boundary >= current.end) {
                                timeline.firstOrNull { it.start >= boundary }?.config?.bpm ?: config.bpm
                            } else current.config.bpm
                            if (future != null && boundary < nextFrame && oldBpm != requested.bpm) {
                                val ratio = oldBpm.toDouble()/requested.bpm
                                val revised = mutableListOf<Timeline>()
                                for (part in timeline) {
                                    when {
                                        part.end <= boundary -> revised += part
                                        part.start >= boundary -> revised += part.copy(
                                            start = boundary+((part.start-boundary)*ratio).toLong(),
                                            end = boundary+((part.end-boundary)*ratio).toLong(),
                                            barFrames = part.barFrames*ratio, config = part.config.copy(bpm = requested.bpm))
                                        else -> {
                                            val remaining = part.bars-used
                                            revised += part.copy(end = boundary, bars = used)
                                            revised += part.copy(start = boundary, end = boundary+((part.end-boundary)*ratio).toLong(),
                                                bar = part.bar+used, firstIndex = part.firstIndex+used, bars = remaining,
                                                barFrames = part.barFrames*ratio, config = part.config.copy(bpm = requested.bpm))
                                        }
                                    }
                                }
                                timeline.clear(); timeline.addAll(revised)
                                renderer.retimeFrom(boundary,ratio)
                                nextFrame = boundary+((nextFrame-boundary)*ratio).toLong()
                            }
                            config = config.copy(bpm = requested.bpm)
                        }
                        val current = timeline.first()
                        val localBar = ((renderer.frame-current.start)/current.barFrames).toLong().coerceIn(0, (current.bars-1).toLong())
                        val bar = current.bar+localBar
                        val degree = current.segment.chords[current.firstIndex+localBar.toInt()].second
                        if (mutable.value.bar != bar || mutable.value.degree != degree || mutable.value.activeConfig != current.config ||
                            mutable.value.preview !== current.segment.events) {
                            mutable.update { it.copy(bar = bar, degree = degree, activeConfig = current.config,
                                chords = current.segment.chords.map { mark -> mark.second }, preview = current.segment.events) }
                        }
                        renderer.render(buffer)
                        sink.write(buffer)
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Throwable) {
                mutable.update { it.copy(error = e.message ?: "Audio output failed") }
                status(PlayStatus.Error)
            } finally {
                owned?.close()
                if (output === owned) output = null
            }
        }
    }
    fun pause() {
        if (mutable.value.status == PlayStatus.Playing) { status(PlayStatus.Paused); output?.pause() }
    }
    fun stop() {
        audition?.cancel()
        job?.cancel()
        status(PlayStatus.Stopped)
        mutable.update { it.copy(bar = 0, degree = 0, chords = emptyList(), preview = emptyList(), activeConfig = it.config, error = null) }
    }
}
object Tunes {
    val controller by lazy { PlaybackController() }
}
