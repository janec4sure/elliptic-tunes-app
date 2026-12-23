package elliptic

import elliptic.resources.Res
import kotlin.math.*
import org.jetbrains.compose.resources.ExperimentalResourceApi

data class Sample(val root: Int, val rate: Int, val pcm: FloatArray,
    val loopStart: Int = 0, val loopEnd: Int = 0, val right: FloatArray? = null,
    val velocityRange: IntRange = 0..127, val roundRobin: Int = 0, val keyRange: IntRange = 0..127) {
    init { require(right == null || right.size == pcm.size) }
}
typealias SampleBank = Map<String, List<Sample>>

internal fun prepareSample(bytes: ByteArray, patch: SamplePatch, root: Int, label: String): Sample {
    val sample = decodeWave(bytes,root).copy(velocityRange = patch.velocityBands[label] ?: 0..127, keyRange = patch.keyRanges[label] ?: 0..127)
    patch.loops[label]?.let { loop ->
        if (loop.first >= 0 && loop.last < sample.pcm.size && loop.last > loop.first)
            return sample.copy(loopStart = loop.first,loopEnd = loop.last)
    }
    return if (patch.sustained && sample.pcm.size > sample.rate)
        sample.copy(loopStart = (sample.rate*0.35).toInt(), loopEnd = (sample.pcm.size*0.8).toInt())
    else sample
}

suspend fun loadSamples(config: GenerationConfig? = null, preview: Instrument? = null): MutableMap<String,List<Sample>> {
    val bank = mutableMapOf<String,List<Sample>>()
    loadRequiredSamples(bank,config,preview)
    return bank
}

/** Load only the instruments needed by the current and queued scenes. */
@OptIn(ExperimentalResourceApi::class)
suspend fun loadRequiredSamples(bank: MutableMap<String,List<Sample>>, config: GenerationConfig? = null,
    preview: Instrument? = null, previewOnly: Boolean = false) {
    val breaks = config?.breakSettings
    if (!previewOnly && breaks != null && (breaks.enabled || breaks.allowEvolution)) {
        when (breaks.source) {
            BreakSource.Original -> if ("break-original" !in bank)
                bank["break-original"] = listOf(decodeWave(Res.readBytes("files/breaks/original-174.wav"),60))
            BreakSource.EatMe -> if ("break-eatme" !in bank) {
                val raw = SoundPacks.readBreak()
                bank["break-eatme"] = listOf(decodeWave(raw,60))
            }
        }
    }
    for (id in if (previewOnly) emptyList() else listOf("kit-kick","kit-snare","kit-hat","kit-shaker")) {
        if (id !in bank) bank[id] = normalizeSamples(listOf(decodeWave(Res.readBytes("files/samples/$id-C4.wav"),60)))
    }
    val instruments = if (config == null) listOfNotNull(preview)
        else listOf(config.melody,config.bass,config.harmony)+config.tracks.orEmpty().map { it.instrument }+listOfNotNull(preview)
    val patches = (instruments.mapNotNull { InstrumentCatalog.find(it.sample) } +
        if (previewOnly) emptyList() else listOfNotNull(InstrumentCatalog.find("shakuhachi")))
        .distinctBy { it.id }.filter { it.id !in bank }
    for (patch in patches.filter { it.pack == null }) {
        bank[patch.id] = normalizeSamples(patch.roots.map { (label,root) ->
            prepareSample(Res.readBytes("files/samples/${patch.id}-$label.wav"),patch,root,label)
        })
    }
    for ((pack, selected) in patches.filter { it.pack != null }.groupBy { it.pack!! }) {
        val files = SoundPacks.read(pack,selected)
        for (patch in selected) {
            bank[patch.id] = normalizeSamples(patch.roots.map { (label,root) ->
                prepareSample(requireNotNull(files["${patch.id}-$label.wav"]),patch,root,label)
            })
        }
    }
}

/** Match patch levels while retaining the relative dynamics between its notes. */
fun normalizeSamples(samples: List<Sample>): List<Sample> {
    val peak = samples.maxOfOrNull { s -> maxOf(s.pcm.maxOfOrNull { abs(it).toDouble() } ?: 0.0,
        s.right?.maxOfOrNull { abs(it).toDouble() } ?: 0.0) } ?: 0.0
    if (peak < 0.00001) return samples
    val gain = (0.72/peak).coerceAtMost(80.0).toFloat()
    return samples.map { s -> s.copy(pcm = FloatArray(s.pcm.size) { s.pcm[it]*gain },
        right = s.right?.let { channel -> FloatArray(channel.size) { channel[it]*gain } }) }
}

fun decodeWave(bytes: ByteArray, root: Int): Sample {
    fun u(i: Int) = bytes[i].toInt() and 255
    fun short(i: Int) = u(i) or (u(i+1) shl 8)
    fun int(i: Int) = short(i) or (short(i+2) shl 16)
    fun tag(i: Int) = (0..3).map { u(i+it).toChar() }.joinToString("")
    require(bytes.size >= 44 && tag(0) == "RIFF" && tag(8) == "WAVE")
    var pos = 12
    var rate = 0
    var channels = 0
    while (pos+8 <= bytes.size) {
        val size = int(pos+4)
        require(size >= 0 && size <= bytes.size-pos-8)
        when(tag(pos)) {
            "fmt " -> { require(size >= 16 && short(pos+8) == 1 && short(pos+22) == 16)
                channels = short(pos+10); rate = int(pos+12) }
            "data" -> {
                require(channels in 1..2 && rate > 0 && size % (2*channels) == 0)
                val frames = size/(2*channels)
                fun channel(ch: Int) = FloatArray(frames) { n ->
                    short(pos+8+(n*channels+ch)*2).toShort().toInt()/32768f
                }
                return Sample(root,rate,channel(0),right = if (channels == 2) channel(1) else null)
            }
        }
        pos += 8 + size + (size and 1)
    }
    error("Missing wave data")
}

data class RenderEvent(val frame: Long, val length: Long, val pitch: Int, val velocity: Double, val instrument: Instrument,
    val drum: Drum? = null, val layer: Voice = Voice.Melody, val fadeInFrames: Int = 0, val trackId: String? = null,
    val bpm: Double = 120.0, val breakSlice: BreakSlice? = null)
private class Slot {
    var bassVoice: BassMidVoice? = null
    val vocalPartials = DoubleArray(24)
    var active = false
    var age = 0L
    var length = 0L
    var phase = 0.0
    var cyclesL = 0.0
    var cyclesR = 0.0
    var step = 0.0
    var samplePos = 0.0
    var sampleStep = 0.0
    var sliceEnd = 0
    var sliceFade = 0.0
    var sample: Sample? = null
    var inst = Instrument()
    var velocity = 0.0
    var drum: Drum? = null
    var layer = Voice.Melody
    var trackId: String? = null
    var noise = 1u
    var lastNoise = 0.0
    var softNoise = 0.0
    var drumFilterState = 0.0
    var drumFilterCoefficient = 1.0
    var drumAttackFrames = 1.0
    var fadeRemaining = 0
    var fadeTotal = 0
    var fadeInFrames = 0
    var xr1 = 0.0
    var xr2 = 0.0
    var yr1 = 0.0
    var yr2 = 0.0
    var width = 1.0
    var targetWidth = 1.0
    var spread = 0.0
    var targetSpread = 0.0
    var x1 = 0.0
    var x2 = 0.0
    var y1 = 0.0
    var y2 = 0.0
    var b0 = 1.0
    var b1 = 0.0
    var b2 = 0.0
    var a1 = 0.0
    var a2 = 0.0
    var level = 1.0
    var targetLevel = 1.0
    var targetLeft = 1.0
    var targetRight = 1.0
    var tb0 = 1.0; var tb1 = 0.0; var tb2 = 0.0; var ta1 = 0.0; var ta2 = 0.0
    var ramp = 0
    var left = 1.0
    var right = 1.0
}

/** Render on a dedicated worker. All sample data is loaded before playback. */
class PcmRenderer(private val rate: Int, private val samples: SampleBank, voices: Int = 48, initialFrame: Long = 0, private val rawOutput: Boolean = false) {
    private val slots = Array(voices) { Slot() }
    private val noiseCoefficient = 1.0-exp(-2.0*PI*4200.0/rate)
    private val buses = Array(Voice.entries.size) { LayerEffects(rate).also { it.smoothChanges = true } }
    private class TrackBus(var role: TrackRole, var effects: LayerEffects? = null,
        var reverb: Double = 0.0, var delay: Double = 0.0, var retiredAt: Long? = null, var effectsOffAt: Long? = null) {
        var inputL = 0.0
        var inputR = 0.0
        var smoothReverb = 0.0
        var smoothDelay = 0.0
        var eq: StereoEq? = null
        var duckDepth: Double? = null
        var chorus: ChorusProcessor? = null
        var chorusOffAt: Long? = null
        fun process() {
            eq?.let { it.process(inputL,inputR); inputL = it.left; inputR = it.right }
            chorus?.let {
                it.process(inputL,inputR)
                inputL = it.outputL; inputR = it.outputR
            }
            val fx = effects
            if (fx != null) {
                fx.inputL += inputL; fx.inputR += inputR; fx.process()
                inputL = fx.outputL; inputR = fx.outputR
            }
        }
    }
    private val roleL = DoubleArray(TrackRole.entries.size)
    private val roleR = DoubleArray(TrackRole.entries.size)
    private val roleGain = DoubleArray(TrackRole.entries.size) { 1.0 }
    private var mix = TrackMixSettings()
    private val roleTarget = DoubleArray(TrackRole.entries.size) { 1.0 }
    private var sharedTail = 0
    private var reverbGain = 1.0
    private var delayGain = 1.0
    private val sharedRoom = LayerEffects(rate,wetOnly = true).also {
        it.settings = Effects(reverb = 1.0); it.smoothChanges = true
    }
    private val sharedDelay = LayerEffects(rate,wetOnly = true).also {
        it.settings = Effects(echo = 1.0, delayMs = 320.0, feedback = 0.32); it.smoothChanges = true
    }
    private val trackBuses = mutableMapOf<String,TrackBus>()
    private val drumBus = LayerEffects(rate).also { it.smoothChanges = true }
    private val drumPartBuses = arrayOfNulls<LayerEffects>(Drum.entries.size)
    private var drumLevels: Map<Drum,Double> = emptyMap()
    private var soloDrum: Drum? = null
    private var drumKit = DrumKit.Synth
    private val kitSamples = listOf("kit-kick","kit-snare","kit-hat","kit-shaker").map { samples[it]?.firstOrNull() }
    private var drumTone = 0.45
    private var drumDetail = DnbDrumDetail()
    private var drumLowL = 0.0
    private var drumLowR = 0.0
    fun setDrumParts(levels: Map<Drum,Double>, solo: Drum?, tone: Double, effects: Map<Drum,Effects> = emptyMap()) {
        drumLevels = levels; soloDrum = solo; drumTone = tone.coerceIn(0.0,1.0)
        for (drum in Drum.entries) {
            val settings = effects[drum] ?: Effects()
            val bus = drumPartBuses[drum.ordinal]
            if (bus != null) bus.settings = settings
            else if (settings.echo > 0 || settings.reverb > 0) {
                drumPartBuses[drum.ordinal] = LayerEffects(rate,wetOnly = true).also { it.smoothChanges = true; it.settings = settings }
            }
        }
    }
    private var smoothDuckDepth = 0.0
    private val ducker = KickDucker(rate)
    private val drumCompressor = DrumCompressor(rate)
    private val roleEqs = Array(TrackRole.entries.size) { StereoEq(rate) }
    private val loFi = LoFiProcessor(rate)
    fun setEffects(layer: Voice, effects: Effects) { buses[layer.ordinal].settings = effects }
    fun setDrumEffects(effects: Effects) { drumBus.settings = effects }
    fun setLoFi(effects: LoFiEffects) { loFi.settings = effects }
    private data class SceneChange(val frame: Long, val config: GenerationConfig, val fade: Set<Voice>, val bar: Long)
    private var scenes = emptyList<SceneChange>()
    fun scheduleScene(at: Long, config: GenerationConfig, fade: Set<Voice>, bar: Long = 0) {
        if (spatialConfig != null) spatialUntil = minOf(spatialUntil,at)
        scenes = (scenes.filter { it.frame < at } + SceneChange(at,config,fade,bar)).sortedBy { it.frame }
    }
    private fun applyScene(scene: SceneChange) {
        if (scene.frame >= spatialUntil) { spatialConfig = null; spatialUntil = Long.MAX_VALUE }
        val spatial = spatialConfig ?: scene.config
        updateMix(spatial.copy(bpm = scene.config.bpm))
        for (role in TrackRole.entries) roleTarget[role.ordinal] = mix.roleGains[role] ?: 1.0
        Voice.entries.forEach { setEffects(it,scene.config.instrument(it).effects) }
        val tracks = scene.config.tracks.orEmpty()
        val ids = tracks.map { it.id }.toSet()
        trackBuses.forEach { (id,bus) -> if (id !in ids && bus.retiredAt == null) bus.retiredAt = frame+rate*8L }
        for (t in tracks) {
            val fx = t.instrument.effects
            var bus = trackBuses[t.id]
            if (bus == null) {
                if (trackBuses.size >= MAX_TRACKS*2) {
                    val retired = trackBuses.entries.firstOrNull { it.value.retiredAt != null }
                    if (retired != null) trackBuses.remove(retired.key)
                }
                if (trackBuses.size >= MAX_TRACKS*2) continue
                bus = TrackBus(t.role).also { trackBuses[t.id] = it }
            }
            bus.retiredAt = null; bus.role = t.role
            val spatialTrack = spatial.tracks?.firstOrNull { it.id == t.id } ?: t
            bus.reverb = spatialTrack.reverbSend; bus.delay = spatialTrack.delaySend
            configureTrackMix(bus,spatialTrack,spatial.trackMix.dynamics)
            updateChorus(bus,spatialTrack.instrument.chorus)
            if (bus.effects == null && (fx.echo > 0 || fx.reverb > 0) &&
                trackBuses.values.count { it.effects != null } < MAX_TRACKS)
                bus.effects = LayerEffects(rate).also { it.smoothChanges = true }
            bus.effects?.settings = fx
            if (fx.echo > 0 || fx.reverb > 0) bus.effectsOffAt = null
            else if (bus.effects != null && bus.effectsOffAt == null) bus.effectsOffAt = frame+rate*8L
        }
        setDrumEffects(scene.config.drumEffects)
        drumKit = scene.config.drumKit
        drumDetail = scene.config.dnbDrumDetail
        setDrumParts(scene.config.drumLevels,scene.config.soloDrum,scene.config.drumTone,scene.config.drumPartEffects)
        setLoFi(scene.config.loFi)
        val section = scene.config.arrangement.timeline()[scene.config.arrangement.position(scene.bar,scene.config.phraseBars).section]
        for (s in slots) if (s.active) {
            val track = s.trackId?.let { id -> tracks.firstOrNull { it.id == id } }
            val inactive = s.trackId != null && (track == null || !track.participates(section,scene.config.arrangement.enabled))
            val changedSound = track != null && s.drum == null &&
                listOf(s.inst.sample,s.inst.timbre,s.inst.wave,s.inst.envelope,s.inst.octave,s.inst.harmonicContent) !=
                listOf(track.instrument.sample,track.instrument.timbre,track.instrument.wave,track.instrument.envelope,track.instrument.octave,track.instrument.harmonicContent)
            if (inactive || changedSound || (s.trackId == null && s.drum == null && s.layer in scene.fade)) {
                val duration = roleFadeFrames(rate,track?.role ?: if (s.drum != null) TrackRole.Drums else TrackRole.Harmony,scene.config.bpm)
                if (s.fadeRemaining == 0 || duration < s.fadeRemaining) {
                    s.fadeTotal = duration; s.fadeRemaining = duration
                }
            } else if (s.drum == null) {
                val i = track?.instrument ?: scene.config.instrument(s.layer)
                s.targetLevel = i.gain
                val stereo = s.sample?.right != null
                val spatial = spatialInstrument(s.trackId,s.layer) ?: i
                if (s.inst.timbre == SynthTimbre.FoundationMid)
                    s.bassVoice?.update(i.bassDesign,i.cutoff,spatial.stereoWidth,scene.config.bpm.toDouble())
                val pan = if (s.inst.timbre == SynthTimbre.FoundationSub) 0.0 else spatial.pan
                s.targetLeft = if (stereo) sqrt(1-pan.coerceAtLeast(0.0)) else sqrt((1-pan)/2)
                s.targetRight = if (stereo) sqrt(1+pan.coerceAtMost(0.0)) else sqrt((1+pan)/2)
                s.targetWidth = spatial.stereoWidth; s.targetSpread = spatial.synthSpread
                val omega = 2*PI*i.cutoff.coerceAtMost(rate*0.45)/rate
                val cosine = cos(omega); val alpha = sin(omega)/(2*i.resonance); val norm = 1/(1+alpha)
                if (s.inst.timbre in setOf(SynthTimbre.FoundationMid,SynthTimbre.FoundationSub)) {
                    s.tb0 = 1.0; s.tb1 = 0.0; s.tb2 = 0.0; s.ta1 = 0.0; s.ta2 = 0.0
                } else {
                    s.tb0 = (1-cosine)*0.5*norm; s.tb1 = (1-cosine)*norm; s.tb2 = s.tb0
                    s.ta1 = -2*cosine*norm; s.ta2 = (1-alpha)*norm
                }
                s.ramp = (rate*0.08).toInt().coerceAtLeast(1)
            }
        }
    }
    private fun configureTrackMix(bus: TrackBus, track: MusicTrack, dynamics: DynamicsMix) {
        val eq = track.eq ?: (if (track.role == TrackRole.Drums) null else dynamics.roleEq[track.role]) ?: TrackEq()
        if (bus.eq == null && (eq != TrackEq())) bus.eq = StereoEq(rate)
        bus.eq?.configure(eq)
        bus.duckDepth = track.duckDepthDb
    }
    private fun updateChorus(bus: TrackBus, settings: ChorusSettings) {
        if (settings.mix > 0 && bus.chorus == null)
            bus.chorus = ChorusProcessor(rate)
        bus.chorus?.settings = settings
        if (settings.mix > 0) bus.chorusOffAt = null
        else if (bus.chorus != null && bus.chorusOffAt == null) bus.chorusOffAt = frame+rate
    }

    private fun updateMix(config: GenerationConfig) {
        mix = config.trackMix
        ducker.configure(mix.dynamics.duck)
        drumCompressor.configure(mix.dynamics.drums)
        for (role in TrackRole.entries) roleEqs[role.ordinal].configure(mix.dynamics.roleEq[role] ?: TrackEq())
        val delay = mix.delaySettings
        val ms = if (delay.syncBeats > 0) 60000.0/config.bpm*delay.syncBeats else delay.delayMs
        sharedDelay.settings = delay.copy(echo = 1.0, reverb = 0.0, delayMs = ms.coerceIn(40.0,1500.0))
        sharedRoom.settings = mix.roomSettings.copy(echo = 0.0, reverb = 1.0)
    }
    private var spatialConfig: GenerationConfig? = null
    private var spatialUntil = Long.MAX_VALUE
    private fun spatialInstrument(id: String?, layer: Voice): Instrument? {
        val c = spatialConfig ?: return null
        return if (id != null) c.tracks?.firstOrNull { it.id == id }?.instrument else c.instrument(layer)
    }

    /** Change width and spread in place while preserving voice and effect state. */
    fun updateSpatial(config: GenerationConfig?) {
        spatialConfig = config
        spatialUntil = Long.MAX_VALUE
        if (config == null) return
        updateMix(config)
        for (t in config.tracks.orEmpty()) trackBuses[t.id]?.let { bus ->
            bus.reverb = t.reverbSend; bus.delay = t.delaySend
            configureTrackMix(bus,t,config.trackMix.dynamics)
            updateChorus(bus,t.instrument.chorus)
        }
        for (s in slots) if (s.active && (s.drum == null || s.trackId != null)) {
            val i = spatialInstrument(s.trackId,s.layer) ?: continue
            if (s.inst.timbre == SynthTimbre.FoundationMid)
                s.bassVoice?.update(i.bassDesign,i.cutoff,i.stereoWidth,config.bpm.toDouble())
            s.targetWidth = i.stereoWidth; s.targetSpread = i.synthSpread
            if (s.ramp == 0) {
                s.targetLevel = s.level
                s.tb0 = s.b0; s.tb1 = s.b1; s.tb2 = s.b2; s.ta1 = s.a1; s.ta2 = s.a2
            }
            val stereo = s.sample?.right != null
            val pan = if (s.inst.timbre == SynthTimbre.FoundationSub) 0.0 else i.pan
            s.targetLeft = if (stereo) sqrt(1-pan.coerceAtLeast(0.0)) else sqrt((1-pan)/2)
            s.targetRight = if (stereo) sqrt(1+pan.coerceAtMost(0.0)) else sqrt((1+pan)/2)
            s.ramp = (rate*0.08).toInt().coerceAtLeast(1)
        }
    }
    private var pending = emptyList<RenderEvent>()
    private var index = 0
    var frame = initialFrame
        private set
    var bassGain = 1.0
    var melodyGain = 1.0
    var volume = 1.0
    private var smoothedVolume = 1.0
    fun enqueue(events: List<RenderEvent>) {
        pending = pending.drop(index) + events
        pending = pending.sortedBy { it.frame }
        index = 0
    }
    /** Retimes queued notes from a bar boundary. Already sounding notes retain their release. */
    fun retimeFrom(boundary: Long, ratio: Double) {
        pending = pending.drop(index).map { e ->
            if (e.frame >= boundary) e.copy(frame = boundary+((e.frame-boundary)*ratio).toLong(),
                length = (e.length*ratio).toLong().coerceAtLeast(1)) else e
        }.sortedBy { it.frame }
        index = 0
    }
    private var scheduledFadeFrame: Long? = null
    private var scheduledFadeLength = 0

    /** Keep outgoing notes before the beat and fade their sounding tails at the switch. */
    fun replaceScheduleAt(boundary: Long, fadeFrames: Int) {
        require(boundary >= frame)
        pending = pending.drop(index).filter { it.frame < boundary }
        index = 0
        scenes = scenes.filter { it.frame < boundary }
        scheduledFadeFrame = boundary
        scheduledFadeLength = fadeFrames.coerceAtLeast(1)
    }

    /** Drop future notes and briefly fade sounding voices without resetting the audio clock. */
    fun replaceSchedule(fadeFrames: Int) {
        scheduledFadeFrame = null
        spatialConfig = null
        spatialUntil = Long.MAX_VALUE
        scenes = emptyList()
        pending = emptyList()
        index = 0
        val length = fadeFrames.coerceAtLeast(1)
        for (slot in slots) {
            if (slot.active) {
                slot.fadeTotal = length
                slot.fadeRemaining = length
            }
        }
    }
    fun reset() {
        scheduledFadeFrame = null
        scenes = emptyList()
        pending = emptyList(); index = 0; frame = 0
        slots.forEach { it.active = false }
        buses.forEach { it.reset() }
        trackBuses.clear()
        sharedRoom.reset(); sharedDelay.reset(); sharedTail = 0
        drumBus.reset(); loFi.reset()
        drumPartBuses.forEach { it?.reset() }
        drumLowL = 0.0; drumLowR = 0.0
    }
    private fun envelope(s: Slot, age: Long): Double {
        val e = s.inst.envelope
        val seconds = age.toDouble()/rate
        return when {
            seconds < e.attack -> seconds/e.attack
            seconds < e.attack+e.decay -> 1.0-(1.0-e.sustain)*(seconds-e.attack)/e.decay
            else -> e.sustain
        }.coerceIn(0.0,1.0)
    }
    private fun trigger(e: RenderEvent) {
        val s = slots.firstOrNull { !it.active } ?: slots.maxBy { it.age }
        val i = e.instrument
        s.active = true; s.age = 0; s.length = e.length.coerceAtLeast(1)
        s.fadeRemaining = 0; s.fadeTotal = 0; s.fadeInFrames = e.fadeInFrames
        s.phase = 0.0; s.cyclesL = 0.0; s.cyclesR = 0.0
        s.samplePos = 0.0; s.inst = i; s.velocity = e.velocity
        s.level = i.gain; s.ramp = 0
        s.drum = e.drum
        s.layer = e.layer
        s.trackId = e.trackId
        if (e.drum == null && e.trackId == null) setEffects(e.layer,i.effects)
        s.noise = (e.frame.toUInt() xor 0x9e3779b9u) or 1u
        s.lastNoise = 0.0
        s.softNoise = 0.0
        s.drumFilterState = 0.0
        if (e.drum != null && drumDetail.enabled) {
            val brightness = (0.5+(e.velocity-0.5)*drumDetail.intensity).coerceIn(0.0,1.0)
            val hz = 7000.0+brightness*minOf(13000.0,rate*0.43-7000.0).coerceAtLeast(0.0)
            s.drumFilterCoefficient = 1.0-kotlin.math.exp(-2.0*PI*hz/rate)
            s.drumAttackFrames = maxOf(1.0,rate*0.0008*(1.0-brightness))
        } else {
            s.drumFilterCoefficient = 1.0
            s.drumAttackFrames = 1.0
        }
        val pitch = (e.pitch + i.octave*12).toDouble()
        s.step = (midiFrequency(pitch)/rate).coerceAtMost(0.45)
        if (i.timbre == SynthTimbre.VocalFormant && i.sample == null) {
            val vowel = i.harmonicContent
            val centers = doubleArrayOf(350.0+400*vowel,850.0+950*vowel,2400.0+300*vowel)
            val widths = doubleArrayOf(100.0,160.0,230.0)
            var total = 0.0
            for (n in 1..24) {
                val hz = s.step*rate*n
                var resonance = 0.0
                if (s.step*n < 0.45) for (j in centers.indices)
                    resonance += exp(-0.5*((hz-centers[j])/widths[j]).pow(2))
                val amplitude = if (s.step*n < 0.45) (0.05+resonance)/sqrt(n.toDouble()) else 0.0
                s.vocalPartials[n-1] = amplitude
                total += amplitude
            }
            if (total > 0) for (n in s.vocalPartials.indices) s.vocalPartials[n] *= 1.8/total
        }
        s.sliceEnd = 0
        s.sliceFade = 0.0
        s.sample = if (e.breakSlice != null) {
            val slice = e.breakSlice
            val sample = requireNotNull(samples[slice.sampleId]?.firstOrNull()) { "Missing break: ${slice.sampleId}" }
            require(slice.start >= 0 && slice.end <= sample.pcm.size && slice.end > slice.start+1)
            s.samplePos = slice.start.toDouble()
            s.sliceEnd = slice.end
            s.sliceFade = (rate*slice.fadeMs/1000.0).coerceAtLeast(1.0)
            sample
        } else i.sample?.let { name ->
            val candidates = requireNotNull(samples[name]) { "Missing sample patch: $name" }
            val velocity = (e.velocity*127).toInt().coerceIn(0,127)
            val best = candidates.minWithOrNull(compareBy<Sample> {
                if (pitch >= it.keyRange.first && pitch <= it.keyRange.last) 0 else 1
            }.thenBy { if (velocity in it.velocityRange) 0 else 1 }.thenBy { abs(it.root-pitch) })
            requireNotNull(best) { "Missing sample patch: $name" }
            val alternatives = candidates.filter { it.root == best.root && it.keyRange == best.keyRange &&
                it.velocityRange == best.velocityRange }
            alternatives[((e.frame xor e.pitch.toLong()) and Long.MAX_VALUE).rem(alternatives.size).toInt()]
        }
        s.sampleStep = s.sample?.let { it.rate.toDouble()/rate *
            (e.breakSlice?.let { slice -> (slice.rate*e.bpm/slice.targetBpm).coerceIn(0.5,2.0) }
                ?: 2.0.pow((pitch-it.root)/12.0)) } ?: 1.0
        s.x1 = 0.0; s.x2 = 0.0; s.y1 = 0.0; s.y2 = 0.0
        s.xr1 = 0.0; s.xr2 = 0.0; s.yr1 = 0.0; s.yr2 = 0.0
        val spatial = spatialInstrument(e.trackId,e.layer) ?: i
        s.width = spatial.stereoWidth; s.targetWidth = spatial.stereoWidth
        s.spread = spatial.synthSpread; s.targetSpread = spatial.synthSpread
        if (i.sample == null && i.timbre == SynthTimbre.FoundationMid) {
            val voice = s.bassVoice ?: BassMidVoice(rate).also { s.bassVoice = it }
            voice.start(i.bassDesign,i.cutoff,spatial.stereoWidth,e.bpm,e.frame)
        }
        val omega = 2.0*PI*i.cutoff.coerceAtMost(rate*0.45)/rate
        val cosine = cos(omega)
        val alpha = sin(omega)/(2.0*i.resonance)
        val norm = 1.0/(1.0+alpha)
        s.b0 = (1.0-cosine)*0.5*norm; s.b1 = (1.0-cosine)*norm; s.b2 = s.b0
        s.a1 = -2.0*cosine*norm; s.a2 = (1.0-alpha)*norm
        if (i.sample == null && i.timbre in setOf(SynthTimbre.FoundationMid,SynthTimbre.FoundationSub)) {
            s.b0 = 1.0; s.b1 = 0.0; s.b2 = 0.0; s.a1 = 0.0; s.a2 = 0.0
        }
        if (i.timbre == SynthTimbre.FoundationSub && i.sample == null) {
            s.left = sqrt(0.5); s.right = sqrt(0.5)
        } else if (s.sample?.right != null) {
            s.left = sqrt(1-spatial.pan.coerceAtLeast(0.0)); s.right = sqrt(1+spatial.pan.coerceAtMost(0.0))
        } else {
            s.left = sqrt((1.0-spatial.pan)/2.0); s.right = sqrt((1.0+spatial.pan)/2.0)
        }
    }
    private fun blep(t: Double, dt: Double): Double = when {
        t < dt -> { val x=t/dt; x+x-x*x-1.0 }
        t > 1.0-dt -> { val x=(t-1.0)/dt; x*x+x+x+1.0 }
        else -> 0.0
    }
    private fun drumSignal(s: Slot, drum: Drum): Double {
        val synthetic = syntheticDrumSignal(s,drum)
        if (drumKit == DrumKit.Synth) return synthetic
        val index = when (drum) {
            Drum.Kick -> 0
            Drum.Snare, Drum.Clap -> 1
            Drum.Hat, Drum.ClosedHat, Drum.OpenHat -> 2
            Drum.Rim -> 3
        }
        val sample = kitSamples[index] ?: return synthetic
        val speed = when (drum) { Drum.Clap -> 1.18; Drum.OpenHat -> 0.78; Drum.Rim -> 1.25; else -> 1.0 }
        val pos = s.age*sample.rate.toDouble()/rate*speed
        val n = pos.toInt()
        if (n+1 >= sample.pcm.size) return synthetic
        val wet = sample.pcm[n]+(sample.pcm[n+1]-sample.pcm[n])*(pos-n)
        val blend = when (drumKit) {
            DrumKit.Liquid -> when (drum) { Drum.Kick -> 0.22; Drum.Snare -> 0.52; else -> 0.38 }
            DrumKit.House -> when (drum) { Drum.Kick -> 0.12; Drum.Clap, Drum.Snare -> 0.42; else -> 0.52 }
            DrumKit.Dusty -> 0.58
            DrumKit.Studio -> 0.42
            DrumKit.Synth -> 0.0
        }
        return synthetic*(1-blend)+wet*blend
    }
    private fun syntheticDrumSignal(s: Slot, drum: Drum): Double {
        val t = s.age.toDouble()/rate
        if (drum == Drum.Kick) {
            // A falling pitch and amplitude create a short analogue-style kick.
            val phase = 2*PI*(48*t + 110*0.025*(1-exp(-t/0.025)))
            return (sin(phase)+0.3*sin(2*phase)*exp(-t/0.045)+0.14*sin(3*phase)*exp(-t/0.025))*
                exp(-t/0.085)*minOf(1.0,t/0.001)
        }
        var x = s.noise
        x = x xor (x shl 13); x = x xor (x shr 17); x = x xor (x shl 5)
        s.noise = x
        val raw = x.toDouble()/4294967296.0*2-1
        // Band-limit the noise before shaping it so hats and claps retain a softer top end.
        s.softNoise += noiseCoefficient*(raw-s.softNoise)
        val bright = (s.softNoise-s.lastNoise)*0.9
        s.lastNoise = s.softNoise
        val shape = when (drum) {
            Drum.Clap -> {
                val burst = if (t < 0.035) exp(-(t % 0.012)/0.004) else 0.0
                maxOf(burst,exp(-t/0.038))
            }
            Drum.Hat -> exp(-t/0.045)
            Drum.ClosedHat -> exp(-t/0.014)
            Drum.OpenHat -> exp(-t/0.12)
            Drum.Snare -> exp(-t/0.065)
            Drum.Rim -> exp(-t/0.018)
            Drum.Kick -> 0.0
        }
        val body = when (drum) {
            Drum.Clap -> sin(2*PI*220*t)*exp(-t/0.022)*0.16
            Drum.Snare -> sin(2*PI*185*t)*exp(-t/0.035)*0.55
            Drum.Rim -> (sin(2*PI*820*t)+0.5*sin(2*PI*1320*t))*0.5*exp(-t/0.012)
            else -> 0.0
        }
        return (bright*shape+body)*minOf(1.0,t/0.001)
    }
    private fun synthSignal(s: Slot, cycles: Double? = null, step: Double = s.step): Double {
        val p = cycles?.rem(1.0) ?: s.phase
        return when(s.inst.timbre) {
            SynthTimbre.ElectricPiano -> {
                val t = s.age.toDouble()/rate
                val brightness = (0.25+0.75*s.velocity)*exp(-t/0.35)
                fun partial(n: Int) = if (step*n < 0.45) sin(2*PI*p*n) else 0.0
                (partial(1)+brightness*(0.32*partial(2)+0.19*partial(3)+0.10*partial(4)))*0.8
            }
            SynthTimbre.VocalFormant -> {
                // Recurrence avoids evaluating a sine for every harmonic.
                val angle = 2*PI*p
                val twiceCos = 2*cos(angle)
                var previous = 0.0
                var current = sin(angle)
                var signal = 0.0
                for (amplitude in s.vocalPartials) {
                    signal += amplitude*current
                    val next = twiceCos*current-previous
                    previous = current
                    current = next
                }
                signal
            }
            SynthTimbre.DrawbarOrgan -> {
                fun partial(n: Int) = if (step*n < 0.45) sin(2*PI*p*n) else 0.0
                val color = s.inst.harmonicContent
                (partial(1)+0.32*partial(2)+0.22*partial(3)+
                    color*(0.22*partial(4)+0.12*partial(6)))*0.62
            }
            SynthTimbre.MutedGuitar -> {
                val t = s.age.toDouble()/rate
                fun partial(n: Int) = if (step*n < 0.45) sin(2*PI*p*n) else 0.0
                val pick = exp(-t/(0.025+0.09*s.inst.harmonicContent))
                (partial(1)+0.48*partial(2)*exp(-t/0.13)+
                    pick*(0.35*partial(3)+0.22*partial(4)+0.12*partial(5)))*0.75
            }
            SynthTimbre.Reese -> {
                // Band-limited detuned saws. Keep stereo spread optional for mono bass.
                val spread = 0.002+0.012*s.inst.harmonicContent
                fun saw(ratio: Double): Double {
                    val dt = (step*ratio).coerceAtMost(0.45)
                    val phase = if (cycles == null) (s.age*dt)%1.0 else (cycles*ratio)%1.0
                    return 2*phase-1.0-blep(phase,dt)
                }
                (saw(1.0-spread)+saw(1.0+spread)+0.6*saw(1.0))/2.6
            }
            SynthTimbre.Growl -> {
                // Limit harmonic generation to below Nyquist at higher pitches.
                val t = s.age.toDouble()/rate
                val color = s.inst.harmonicContent
                val motion = 0.55+0.45*sin(2*PI*5.8*t)
                val angle = 2*PI*p
                var signal = 0.0
                for (n in 1..8) if (step*n < 0.45) {
                    val amplitude = if (n == 1) 0.75 else
                        color*motion*if (n%2 == 0) 0.8/n else 0.45/n
                    signal += amplitude*sin(angle*n)
                }
                signal
            }
            SynthTimbre.WarmBass -> {
                fun partial(n: Int) = if (step*n < 0.45) sin(2*PI*p*n) else 0.0
                val color = s.inst.harmonicContent*2
                (partial(1)+color*(0.22*partial(2)+0.08*partial(3)))*0.85
            }
            SynthTimbre.FoundationSub -> sin(2*PI*p)
            SynthTimbre.FoundationMid -> 0.0 // Rendered as a stereo voice in render().
            SynthTimbre.Supersaw, SynthTimbre.CloudPad -> {
                val spread = 0.001+0.009*s.inst.harmonicContent
                fun saw(ratio: Double): Double {
                    val dt = (step*ratio).coerceAtMost(0.45)
                    val phase = if (cycles == null) (s.age*dt)%1.0 else (cycles*ratio)%1.0
                    return 2*phase-1.0-blep(phase,dt)
                }
                if (s.inst.timbre == SynthTimbre.Supersaw)
                    (saw(1.0)+saw(1.0-spread)+saw(1.0+spread))/3
                else {
                    val t = s.age.toDouble()/rate
                    val a = 2*PI*(cycles ?: (s.age*step))
                    (sin(a)+0.5*sin(a*(1-spread))+0.5*sin(a*(1+spread)))*
                        (0.8+0.2*sin(2*PI*0.4*t))*0.5
                }
            }
            SynthTimbre.Pluck -> {
                val t = s.age.toDouble()/rate
                val brightness = (0.2+0.8*s.inst.harmonicContent)*exp(-t/0.12)
                sin(2*PI*p)+if (step*2 < 0.45) brightness*0.5*sin(4*PI*p) else 0.0
            }
            SynthTimbre.Basic -> when(s.inst.wave) {
            Wave.Sine -> sin(2*PI*p)
            Wave.Triangle -> 1.0-4.0*abs(p-0.5)
            Wave.Saw -> 2*p-1.0-blep(p,step)
            Wave.Square -> (if (p < 0.5) 1.0 else -1.0) + blep(p,step) - blep((p+0.5)%1.0,step)
            }
        }
    }


    /** The side voices add one oscillator each to the existing center voice. */
    private fun spreadSignal(s: Slot, cycles: Double, step: Double): Double {
        val phase = cycles % 1.0
        return when (s.inst.timbre) {
            SynthTimbre.Supersaw -> 2*phase-1.0-blep(phase,step)
            SynthTimbre.CloudPad -> sin(2*PI*cycles)*
                (0.8+0.2*sin(2*PI*0.4*s.age/rate))
            else -> synthSignal(s,cycles,step)
        }
    }

    private fun sampleAt(channel: FloatArray, pos: Double, sample: Sample, looping: Boolean, cross: Int): Double {
        val p = pos.toInt().coerceIn(0,channel.lastIndex-1)
        val f = pos-p
        var v = channel[p]*(1.0-f)+channel[p+1]*f
        if (looping && pos >= sample.loopEnd-cross) {
            val mix = ((pos-(sample.loopEnd-cross))/cross).coerceIn(0.0,1.0)
            val other = (sample.loopStart+pos-(sample.loopEnd-cross)).coerceIn(0.0,(channel.size-2).toDouble())
            val q = other.toInt()
            val g = other-q
            v = v*(1.0-mix)+(channel[q]*(1.0-g)+channel[q+1]*g)*mix
        } else if (!looping) {
            v *= ((channel.size-1-pos)/(sample.rate*0.015)).coerceIn(0.0,1.0)
        }
        return v
    }

    fun render(out: FloatArray, frames: Int = out.size/2) {
        require(frames*2 <= out.size)
        for (n in 0 until frames) {
            while (scenes.isNotEmpty() && scenes[0].frame <= frame) {
                applyScene(scenes[0]); scenes = scenes.drop(1)
            }
            val fadeAt = scheduledFadeFrame
            if (fadeAt != null && frame >= fadeAt) {
                for (slot in slots) if (slot.active) {
                    slot.fadeTotal = scheduledFadeLength
                    slot.fadeRemaining = scheduledFadeLength
                }
                scheduledFadeFrame = null
            }
            while (index < pending.size && pending[index].frame <= frame) trigger(pending[index++])
            var l = 0.0; var r = 0.0
            for (s in slots) {
                if (!s.active) continue
                if (s.ramp > 0) {
                    val n = s.ramp.toDouble()
                    s.level += (s.targetLevel-s.level)/n
                    s.width += (s.targetWidth-s.width)/n; s.spread += (s.targetSpread-s.spread)/n
                    s.left += (s.targetLeft-s.left)/n; s.right += (s.targetRight-s.right)/n
                    s.b0 += (s.tb0-s.b0)/n; s.b1 += (s.tb1-s.b1)/n; s.b2 += (s.tb2-s.b2)/n
                    s.a1 += (s.ta1-s.a1)/n; s.a2 += (s.ta2-s.a2)/n
                    s.ramp--
                }
                val drum = s.drum
                val env = if (s.sliceEnd > 0) {
                    if (s.age >= s.length || s.samplePos+1 >= s.sliceEnd) { s.active = false; continue }
                    val remaining = (s.sliceEnd-1-s.samplePos)/s.sampleStep
                    minOf(1.0,s.age/s.sliceFade,remaining/s.sliceFade,(s.length-s.age)/s.sliceFade).coerceAtLeast(0.0)
                } else if (drum != null) {
                    if (s.age >= s.length) { s.active = false; continue }
                    ((s.length-s.age)/(rate*0.008)).coerceIn(0.0,1.0)
                } else if (s.age < s.length) envelope(s,s.age) else {
                    val release = (s.inst.envelope.release*rate).toLong().coerceAtLeast(1)
                    val elapsed = s.age-s.length
                    if (elapsed >= release) { s.active = false; continue }
                    envelope(s,s.length)*(1.0-elapsed.toDouble()/release)
                }
                val sample = s.sample
                val fade = if (s.fadeTotal > 0) {
                    if (s.fadeRemaining <= 0) { s.active = false; continue }
                    (s.fadeRemaining--).toDouble()/s.fadeTotal
                } else 1.0
                var signalL: Double
                var signalR: Double
                var stereo = false
                if (drum != null) {
                    signalL = drumSignal(s,drum)
                    if (s.drumFilterCoefficient < 1.0) {
                        s.drumFilterState += s.drumFilterCoefficient*(signalL-s.drumFilterState)
                        signalL = s.drumFilterState*minOf(1.0,s.age/s.drumAttackFrames)
                    }
                    signalR = signalL
                } else if (sample != null) {
                    if (sample.pcm.size < 2) { s.active = false; continue }
                    val looping = s.sliceEnd == 0 && sample.loopEnd > sample.loopStart && sample.loopEnd < sample.pcm.size
                    val cross = minOf((sample.rate*0.04).toInt().coerceAtLeast(1),
                        ((sample.loopEnd-sample.loopStart)/2).coerceAtLeast(1))
                    if (looping && s.samplePos >= sample.loopEnd) {
                        val span = sample.loopEnd-sample.loopStart-cross
                        if (span > 0) s.samplePos = sample.loopStart+cross+(s.samplePos-sample.loopEnd)%span
                    }
                    if (s.samplePos.toInt()+1 >= sample.pcm.size) { s.active = false; continue }
                    val left = sampleAt(sample.pcm,s.samplePos,sample,looping,cross)
                    val right = sample.right
                    if (right != null) {
                        val r = sampleAt(right,s.samplePos,sample,looping,cross)
                        val mid = (left+r)*0.5
                        val side = (left-r)*0.5*s.width
                        signalL = mid+side; signalR = mid-side; stereo = true
                    } else { signalL = left; signalR = left }
                    s.samplePos += s.sampleStep
                } else if (s.inst.timbre == SynthTimbre.FoundationMid) {
                    val voice = requireNotNull(s.bassVoice)
                    voice.process(s.step)
                    signalL = voice.left; signalR = voice.right; stereo = true
                } else if (s.inst.timbre == SynthTimbre.FoundationSub) {
                    signalL = sin(2*PI*s.phase); signalR = signalL
                    s.phase = (s.phase+s.step)%1.0
                } else {
                    val center = synthSignal(s)
                    val lowGuard = ((s.step*rate-80.0)/170.0).coerceIn(0.0,1.0)
                    val amount = s.spread*lowGuard
                    val detune = 0.008*amount
                    val stepL = (s.step*(1-detune)).coerceAtMost(0.45)
                    val stepR = (s.step*(1+detune)).coerceAtMost(0.45)
                    if (amount > 0.00001) {
                        val blend = 0.45*amount
                        signalL = center*(1-blend)+spreadSignal(s,s.cyclesL,stepL)*blend
                        signalR = center*(1-blend)+spreadSignal(s,s.cyclesR,stepR)*blend
                        stereo = true
                    } else { signalL = center; signalR = center }
                    s.cyclesL += stepL; s.cyclesR += stepR
                    s.phase = (s.phase+s.step)%1.0
                }
                val filtered = s.b0*signalL+s.b1*s.x1+s.b2*s.x2-s.a1*s.y1-s.a2*s.y2
                s.x2 = s.x1; s.x1 = signalL; s.y2 = s.y1; s.y1 = filtered
                val filteredR = if (stereo) {
                    val v = s.b0*signalR+s.b1*s.xr1+s.b2*s.xr2-s.a1*s.yr1-s.a2*s.yr2
                    s.xr2 = s.xr1; s.xr1 = signalR; s.yr2 = s.yr1; s.yr1 = v
                    v
                } else {
                    s.xr1 = s.x1; s.xr2 = s.x2; s.yr1 = s.y1; s.yr2 = s.y2
                    filtered
                }
                val attackFade = if (s.fadeInFrames > 0) (s.age.toDouble()/s.fadeInFrames).coerceIn(0.0,1.0) else 1.0
                val amplitude = env*fade*attackFade*s.velocity*s.level*0.35 *
                    (if (drum != null) 1.0 else when(s.layer) {
                        Voice.Bass -> bassGain
                        Voice.Melody -> melodyGain
                        Voice.Harmony -> 1.0
                    })
                val v = filtered*amplitude
                val vr = filteredR*amplitude
                if (drum == Drum.Kick && s.age == 0L && (soloDrum == null || soloDrum == Drum.Kick)) {
                    val level = s.velocity*s.level*(drumLevels[Drum.Kick] ?: 1.0)*roleTarget[TrackRole.Drums.ordinal]
                    if (level > 0.0001) ducker.kick((level*1.5).coerceAtMost(1.0))
                }
                if (drum != null) {
                    val level = if (soloDrum == null || soloDrum == drum) drumLevels[drum] ?: 1.0 else 0.0
                    val trackBus = s.trackId?.let { trackBuses[it] }
                    val part = drumPartBuses[drum.ordinal]
                    val dl = v*s.left*level; val dr = vr*s.right*level
                    if (part != null) { part.inputL += dl; part.inputR += dr }
                    if (trackBus != null) { trackBus.inputL += dl; trackBus.inputR += dr }
                    else { drumBus.inputL += dl; drumBus.inputR += dr }
                } else {
                    val trackId = s.trackId
                    val trackBus = trackId?.let { trackBuses[it] }
                    if (trackBus != null) { trackBus.inputL += v*s.left; trackBus.inputR += vr*s.right }
                    else if (trackId == null) { buses[s.layer.ordinal].inputL += v*s.left; buses[s.layer.ordinal].inputR += vr*s.right }
                    else { l += v*s.left; r += vr*s.right }
                }
                s.age++
            }
            val duckEnvelope = ducker.next()
            val duck = mix.dynamics.duck
            smoothDuckDepth += ((if (duck.enabled) duck.depthDb else 0.0)-smoothDuckDepth)*0.002
            val duckGain = if (duckEnvelope > 0.00001 && smoothDuckDepth > 0.00001)
                10.0.pow(-smoothDuckDepth*duckEnvelope/20.0) else 1.0
            for ((index,bus) in buses.withIndex()) {
                bus.process()
                val role = when (index) { Voice.Bass.ordinal -> TrackRole.Bass
                    Voice.Harmony.ordinal -> TrackRole.Harmony else -> TrackRole.Melody }
                val eq = roleEqs[role.ordinal]
                if (mix.dynamics.roleEq[role] != null) eq.process(bus.outputL,bus.outputR)
                val gain = if (index == Voice.Bass.ordinal) duckGain else 1.0
                l += (if (mix.dynamics.roleEq[role] != null) eq.left else bus.outputL)*gain
                r += (if (mix.dynamics.roleEq[role] != null) eq.right else bus.outputR)*gain
            }
            roleL.fill(0.0); roleR.fill(0.0)
            for (i in roleGain.indices) roleGain[i] += (roleTarget[i]-roleGain[i])*0.0015
            for (bus in trackBuses.values) {
                bus.process()
                if (bus.role == TrackRole.Bass) {
                    val gain = if (duck.enabled && bus.duckDepth != null)
                        10.0.pow(-bus.duckDepth!!*duckEnvelope/20.0) else duckGain
                    bus.inputL *= gain; bus.inputR *= gain
                }
                bus.smoothReverb += (bus.reverb-bus.smoothReverb)*0.0015
                bus.smoothDelay += (bus.delay-bus.smoothDelay)*0.0015
                val role = bus.role.ordinal
                roleL[role] += bus.inputL; roleR[role] += bus.inputR
                val gain = roleGain[role]
                sharedRoom.inputL += bus.inputL*bus.smoothReverb*gain; sharedRoom.inputR += bus.inputR*bus.smoothReverb*gain
                sharedDelay.inputL += bus.inputL*bus.smoothDelay*gain; sharedDelay.inputR += bus.inputR*bus.smoothDelay*gain
                bus.inputL = 0.0; bus.inputR = 0.0
            }
            for (i in roleL.indices) {
                roleL[i] *= roleGain[i]; roleR[i] *= roleGain[i]
                if (i == TrackRole.Drums.ordinal) {
                    drumBus.inputL += roleL[i]; drumBus.inputR += roleR[i]
                } else { l += roleL[i]; r += roleR[i] }
            }
            if (kotlin.math.abs(sharedRoom.inputL)+kotlin.math.abs(sharedRoom.inputR)+
                kotlin.math.abs(sharedDelay.inputL)+kotlin.math.abs(sharedDelay.inputR) > 1e-9) sharedTail = rate*8
            reverbGain += (mix.reverbReturn-reverbGain)*0.0015
            delayGain += (mix.delayReturn-delayGain)*0.0015
            if (sharedTail > 0) {
                sharedRoom.process(); sharedDelay.process()
                l += sharedRoom.outputL*reverbGain+sharedDelay.outputL*delayGain
                r += sharedRoom.outputR*reverbGain+sharedDelay.outputR*delayGain
                sharedTail--
            } else {
                sharedRoom.inputL = 0.0; sharedRoom.inputR = 0.0
                sharedDelay.inputL = 0.0; sharedDelay.inputR = 0.0
            }
            if (frame % 128L == 0L) {
                trackBuses.entries.removeAll { (it.value.retiredAt ?: Long.MAX_VALUE) <= frame }
                for (bus in trackBuses.values) {
                    if ((bus.effectsOffAt ?: Long.MAX_VALUE) <= frame) {
                        bus.effects = null; bus.effectsOffAt = null
                    }
                    if ((bus.chorusOffAt ?: Long.MAX_VALUE) <= frame) {
                        bus.chorus = null; bus.chorusOffAt = null
                    }
                }
            }
            for (part in drumPartBuses) {
                if (part == null) continue
                part.process()
                drumBus.inputL += part.outputL; drumBus.inputR += part.outputR
            }
            val drumFilter = 0.12+0.78*drumTone
            drumLowL += (drumBus.inputL-drumLowL)*drumFilter
            drumLowR += (drumBus.inputR-drumLowR)*drumFilter
            drumBus.inputL = drumLowL; drumBus.inputR = drumLowR
            drumBus.process()
            val drumEq = roleEqs[TrackRole.Drums.ordinal]
            val hasDrumEq = mix.dynamics.roleEq[TrackRole.Drums] != null
            if (hasDrumEq) drumEq.process(drumBus.outputL,drumBus.outputR)
            drumCompressor.process(if (hasDrumEq) drumEq.left else drumBus.outputL,
                if (hasDrumEq) drumEq.right else drumBus.outputR)
            l += drumCompressor.left; r += drumCompressor.right
            loFi.process(l,r)
            smoothedVolume += (volume-smoothedVolume)*0.002
            // Soft limiting retains headroom for overlapping voices.
            out[n*2] = (if (rawOutput) loFi.outputL*smoothedVolume else tanh(loFi.outputL*smoothedVolume)).toFloat()
            out[n*2+1] = (if (rawOutput) loFi.outputR*smoothedVolume else tanh(loFi.outputR*smoothedVolume)).toFloat()
            frame++
        }
    }
}

/** Short drum ramps preserve transients; sustained parts breathe over a beat or more. */
internal fun roleFadeFrames(rate: Int, role: TrackRole, bpm: Int): Int {
    val beats = when(role) {
        TrackRole.Drums -> 0.025
        TrackRole.Bass -> 0.12
        TrackRole.Melody -> 0.25
        TrackRole.Harmony -> 0.5
        TrackRole.Atmosphere -> 1.5
        TrackRole.FX -> 0.5
    }
    return (rate*60.0/bpm.coerceAtLeast(40)*beats).toInt().coerceAtLeast(1)
}
