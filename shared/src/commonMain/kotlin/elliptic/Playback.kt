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
    fun playedFrames(): Long
    fun isBluetooth(): Boolean
    fun pause()
    fun close()
}
expect class SettingsStore() {
    fun read(): String?
    fun write(value: String)
}
expect fun playbackStatusChanged(status: PlayStatus)

/** Cached timestamps must be refreshed before the interpolation window expires. */
internal const val PRESENTATION_WINDOW_NS = 2_000_000_000L
internal const val PRESENTATION_POLL_NS = 1_000_000_000L
internal fun presentationTimestampFresh(timestampNanos: Long, nowNanos: Long): Boolean =
    timestampNanos > 0 && nowNanos-timestampNanos in -PRESENTATION_WINDOW_NS..PRESENTATION_WINDOW_NS

/** Estimate the frame being presented now from a device timestamp. */
internal fun presentationFrame(frame: Long, timestampNanos: Long, nowNanos: Long, rate: Int, submitted: Long): Long {
    val elapsed = (nowNanos-timestampNanos).coerceIn(-PRESENTATION_WINDOW_NS, PRESENTATION_WINDOW_NS)
    return (frame + elapsed.toDouble()*rate/1_000_000_000.0).toLong().coerceIn(0L, submitted)
}

/** Converts between the device frame clock and the score coordinates of one segment. */
internal data class ScoreClock(val startFrame: Long, val startTick: Long, val barFrames: Double,
    val barTicks: Int, val endBarFrames: Double = barFrames, val spanTicks: Int = barTicks) {
    private val a get() = barFrames/barTicks
    private val slope get() = (endBarFrames/barTicks-a)/spanTicks
    private fun frames(x: Double): Double {
        val n = x.coerceIn(0.0,spanTicks.toDouble())
        return a*n+0.5*slope*n*n + (x-n)*if (x < 0) a else a+slope*spanTicks
    }
    fun frameAt(tick: Long): Double = startFrame+frames((tick-startTick).toDouble())
    fun tickAt(frame: Double): Double {
        val y = frame-startFrame
        val end = frames(spanTicks.toDouble())
        val x = when {
            y < 0 -> y/a
            y > end -> spanTicks+(y-end)/(a+slope*spanTicks)
            kotlin.math.abs(slope) < 1e-12 -> y/a
            else -> 2*y/(a+kotlin.math.sqrt((a*a+2*slope*y).coerceAtLeast(0.0)))
        }
        return startTick+x
    }
}

enum class PlayStatus { Stopped, Playing, Paused, Loading, Error }
data class VisibleSection(val type: SectionType, val start: Long, val end: Long, val begins: Boolean)
data class SceneVisual(val name: String, val changes: List<String>, val previous: GenerationConfig? = null)
data class MixVisual(val outgoing: GenerationConfig, val outgoingBar: Double, val progress: Double)
data class PlayerState(val status: PlayStatus = PlayStatus.Stopped, val config: GenerationConfig = GenerationConfig(),
    val activeConfig: GenerationConfig = GenerationConfig(), val bar: Long = 0, val degree: Int = 0,
    val chords: List<Int> = emptyList(), val preview: List<ScoreEvent> = emptyList(), val error: String? = null,
    val missingPacks: Set<String> = emptySet(), val meter: MixMeter = MixMeter(), val playTick: Double = 0.0, val liveEvents: List<ScoreEvent> = emptyList(),
    val liveSections: List<VisibleSection> = emptyList(), val mixVisual: MixVisual? = null,
    val scene: SceneVisual? = null, val upcomingScene: String? = null, val mixCountdownSeconds: Int? = null, val nextMixDelaySeconds: Int = 1)

internal data class SoundPreview(val instrument: Instrument, val pitches: List<Int> = listOf(60),
    val bpm: Double = 60.0, val offsets: List<Double> = listOf(0.0), val lengths: List<Double> = listOf(1.0)) {
    fun events(rate: Int, start: Long): List<RenderEvent> {
        val beat = rate*60.0/bpm.coerceIn(40.0,240.0)
        return pitches.indices.map { n ->
            RenderEvent(start+(offsets[n]*beat).toLong(),(lengths[n]*beat).toLong().coerceAtLeast(1),
                pitches[n].coerceIn(0,127),0.8,instrument,bpm = bpm)
        }
    }
}

internal fun trackSoundPreview(track: MusicTrack, config: GenerationConfig): SoundPreview {
    val octave = when (track.role) {
        TrackRole.Bass -> 2
        TrackRole.Harmony -> 3
        else -> 4
    }
    val root = config.pitch(0,octave)+track.transpose
    val fifth = config.pitch(4,octave)-config.pitch(0,octave)
    val third = config.pitch(2,octave)-config.pitch(0,octave)
    val sound = if (track.instrument.gain <= 0.0) track.instrument.copy(gain = 0.6) else track.instrument
    return SoundPreview(sound, listOf(root,root,root+fifth,root+third),config.bpm.toDouble(),
        listOf(0.0,1.0,1.5,2.5),listOf(0.72,0.38,0.72,1.0))
}
@Serializable data class SavedSettings(val version: Int = 2, val current: GenerationConfig = GenerationConfig(),
    val presets: Map<String,GenerationConfig> = emptyMap(), val bluetoothDelayMs: Int = 0,
    val randomizeFactorySeed: Boolean = true, val favoriteSounds: Set<String> = emptySet())
object FactoryPresets {
    val all = mapOf(
        "Ambient" to GenerationConfig(texture = Texture.Blocks,
            melody = Instrument(timbre = SynthTimbre.CloudPad, gain = 0.42,
                envelope = Envelope(0.35,0.6,0.7,0.8), effects = Effects(reverb = 0.35)),
            harmony = Instrument(timbre = SynthTimbre.CloudPad, gain = 0.3,
                envelope = Envelope(0.6,0.8,0.65,1.0), cutoff = 2400.0)),
        "Pop" to GenerationConfig(tonic = 0, scale = Scale.Major, bpm = 108,
            progression = listOf(0,4,5,3), texture = Texture.Blocks, bassPattern = BassPattern.RootFifth,
            drumGroove = DrumGroove.Backbeat, drumLevel = 0.55, restChance = 0.25,
            melody = Instrument(sample = "piano", gain = 0.52),
            harmony = Instrument(timbre = SynthTimbre.ElectricPiano, gain = 0.36),
            bass = Instrument(timbre = SynthTimbre.WarmBass, gain = 0.7)),
        "Rock" to GenerationConfig(tonic = 4, scale = Scale.NaturalMinor, bpm = 132,
            progression = listOf(0,5,2,6), texture = Texture.Stabs, bassPattern = BassPattern.RootFifth,
            drumGroove = DrumGroove.Backbeat, drumLevel = 0.9, gate = 0.72, restChance = 0.2,
            melody = Instrument(Wave.Saw, gain = 0.42, cutoff = 4200.0),
            harmony = Instrument(Wave.Square, gain = 0.32, cutoff = 1800.0),
            bass = Instrument(timbre = SynthTimbre.WarmBass, harmonicContent = 0.85, gain = 0.8)),
        "R&B Soul" to GenerationConfig(tonic = 5, scale = Scale.Dorian, bpm = 82,
            progression = listOf(0,3,1,0), chordSize = 4, texture = Texture.Metered,
            bassPattern = BassPattern.ChillHop, drumGroove = DrumGroove.ChillHop, swing = 0.12,
            restChance = 0.35, chordWeight = 0.85, ornamentChance = 0.12,
            melody = Instrument(sample = "vibraphone", gain = 0.5, effects = Effects(reverb = 0.2)),
            harmony = Instrument(timbre = SynthTimbre.ElectricPiano, gain = 0.4),
            bass = Instrument(timbre = SynthTimbre.WarmBass, gain = 0.75)),
        "Latin Dance" to GenerationConfig(tonic = 9, scale = Scale.NaturalMinor, bpm = 100,
            progression = listOf(0,5,3,4), texture = Texture.Stabs, bassPattern = BassPattern.ChillHop,
            drumGroove = DrumGroove.Latin, drumLevel = 0.8, syncopation = 0.55,
            melody = Instrument(sample = "marimba", gain = 0.5),
            harmony = Instrument(sample = "piano", gain = 0.32),
            bass = Instrument(timbre = SynthTimbre.WarmBass, gain = 0.75)),
        "Electronic Dance" to GenerationConfig(tonic = 9, scale = Scale.NaturalMinor, bpm = 128,
            progression = listOf(0,5,2,6), texture = Texture.Arpeggio, bassPattern = BassPattern.House,
            drumGroove = DrumGroove.DeepHouse, drumLevel = 0.9, arpUnit = 240, restChance = 0.3,
            melody = Instrument(timbre = SynthTimbre.Supersaw, gain = 0.42, cutoff = 4800.0,
                envelope = Envelope(0.015,0.2,0.75,0.18), effects = Effects(echo = 0.15, reverb = 0.2)),
            harmony = Instrument(Wave.Triangle, gain = 0.45),
            bass = Instrument(timbre = SynthTimbre.WarmBass, gain = 0.85)),
        "Reflective" to GenerationConfig(tonic = 2, bpm = 68, texture = Texture.Blocks, contour = Contour.Descending,
            restChance = 0.25, melody = Instrument(Wave.Sine), progression = listOf(0,5,3,4)),
        "Cinematic" to GenerationConfig(tonic = 0, bpm = 96, scale = Scale.HarmonicMinor,
            chordSize = 4, progression = listOf(0,3,5,4), contour = Contour.Arch, chordBars = 2),
        "Liquid DnB" to GenerationConfig(tonic = 2, scale = Scale.NaturalMinor, bpm = 174,
            progression = listOf(0,5,2,6), chordSize = 4, texture = Texture.Metered,
            bassPattern = BassPattern.DrumAndBass, drumGroove = DrumGroove.DrumAndBass,
            drumLevel = 0.9, swing = 0.02, density = 0.5, restChance = 0.32,
            evolution = EvolutionSettings(rules = mapOf(
                EvolutionKey.DrumGrooveChoice to EvolutionRule(EvolutionMode.Fixed),
                EvolutionKey.BassPatternChoice to EvolutionRule(EvolutionMode.Fixed)))),
        "Deep House" to GenerationConfig(tonic = 2, scale = Scale.Dorian, bpm = 122,
            progression = listOf(0,3,1,0), chordSize = 4, smoothVoicing = true,
            texture = Texture.Metered, bassPattern = BassPattern.House,
            drumGroove = DrumGroove.DeepHouse, drumLevel = 0.82, drumVariation = 0.45,
            swing = 0.08, restChance = 0.48, density = 0.34, syncopation = 0.48,
            chordWeight = 0.86, harmonicTension = 0.46, variation = 0.16,
            motifBars = 2, phraseBars = 4, periodPhrases = 2, lowOctave = 4, highOctave = 5,
            stepWeight = 0.86, maxLeap = 7, gate = 0.83,
            durations = listOf(WeightedDuration(480),WeightedDuration(960,2.0),WeightedDuration(1920)),
            harmonyRhythm = LayerRhythm(durations = listOf(WeightedDuration(240),WeightedDuration(480,2.0),WeightedDuration(960)),
                restDurations = listOf(WeightedDuration(480,2.0),WeightedDuration(960)),
                restChance = 0.42, density = 0.48, syncopation = 0.65),
            evolution = EvolutionSettings(amount = 0.10, phrasesPerChange = 16,
                rules = mapOf(EvolutionKey.DrumGrooveChoice to EvolutionRule(EvolutionMode.Fixed),
                    EvolutionKey.BassPatternChoice to EvolutionRule(EvolutionMode.Fixed),
                    EvolutionKey.TextureChoice to EvolutionRule(EvolutionMode.Fixed)),
                melodySets = listOf(InstrumentSet("House leads",listOf(
                    Instrument(timbre = SynthTimbre.DrawbarOrgan,envelope = Envelope(0.012,0.12,0.72,0.12)),
                    Instrument(timbre = SynthTimbre.MutedGuitar,envelope = Envelope(0.005,0.28,0.2,0.12)),
                    Instrument(timbre = SynthTimbre.ElectricPiano,envelope = Envelope(0.006,0.55,0.38,0.24))))),
                melodySet = "House leads")),
        "Koto Dawn" to GenerationConfig(tonic = 2, scale = Scale.Hirajoshi, bpm = 72,
            fixedChord = true, progression = listOf(0), texture = Texture.Blocks,
            melody = Instrument(sample = "koto", envelope = InstrumentCatalog.find("koto")!!.envelope),
            harmony = Instrument(sample = "harp", gain = 0.25, envelope = InstrumentCatalog.find("harp")!!.envelope)),
        "Bamboo Night" to GenerationConfig(tonic = 4, scale = Scale.InSen, bpm = 64,
            fixedChord = true, progression = listOf(0), texture = Texture.Off,
            melody = Instrument(sample = "shakuhachi", envelope = InstrumentCatalog.find("shakuhachi")!!.envelope)),
        "Japanese Chill Hop" to GenerationConfig(
            tonic = 2, scale = Scale.NaturalMinor, bpm = 74, progression = listOf(0,5,3,4),
            chordSize = 4, texture = Texture.Metered, bassPattern = BassPattern.ChillHop,
            drumGroove = DrumGroove.ChillHop, drumLevel = 0.72, drumVariation = 0.45, swing = 0.18,
            harmonyRhythm = LayerRhythm(durations = listOf(WeightedDuration(960),WeightedDuration(1920)),
                restDurations = listOf(WeightedDuration(480),WeightedDuration(960)), restChance = 0.32,
                density = 0.35, syncopation = 0.45),
            durations = listOf(WeightedDuration(480),WeightedDuration(960,2.0),WeightedDuration(1920,2.0)),
            restDurations = listOf(WeightedDuration(480),WeightedDuration(960),WeightedDuration(1920)),
            restChance = 0.38, density = 0.38, syncopation = 0.4, gate = 0.88,
            motifBars = 2, phraseBars = 4, periodPhrases = 2, variation = 0.22,
            pentatonicMelody = true, ornamentChance = 0.08, fluteResponses = true,
            lowOctave = 4, highOctave = 5, stepWeight = 0.85, maxLeap = 7,
            melody = Instrument(sample = "koto", gain = 0.48, pan = -0.18,
                envelope = InstrumentCatalog.find("koto")!!.envelope,
                effects = Effects(echo = 0.18, delayMs = 304.0, feedback = 0.3, reverb = 0.26, room = 0.65)),
            harmony = Instrument(timbre = SynthTimbre.ElectricPiano, gain = 0.38, pan = 0.18,
                envelope = Envelope(0.008,0.7,0.32,0.3), cutoff = 5200.0,
                effects = Effects(reverb = 0.17, room = 0.5)),
            bass = Instrument(timbre = SynthTimbre.WarmBass, gain = 0.72, cutoff = 1100.0,
                envelope = Envelope(0.012,0.18,0.7,0.1)),
            drumEffects = Effects(reverb = 0.08, room = 0.3),
            loFi = LoFiEffects(warmth = 0.18, noise = 0.025, flutter = 0.015)),
        "Playful" to GenerationConfig(tonic = 0, bpm = 125, scale = Scale.Major, progression = listOf(0,4,5,3),
            swing = 0.22, variation = 0.45, restChance = 0.18,
            melody = Instrument(timbre = SynthTimbre.Pluck, gain = 0.48,
                envelope = Envelope(0.005,0.18,0.25,0.18), effects = Effects(echo = 0.12, reverb = 0.15)))
     ).mapValues { (name, config) ->
        val voiced = config.withDrumVoicing(config.drumGroove)
        when (name) {
            "Rock" -> voiced.copy(drumLevel = 0.9, drumTone = 0.55,
                drumPartEffects = mapOf(Drum.Snare to Effects(reverb = 0.26, room = 0.5)))
            "Pop" -> voiced.copy(drumPartEffects = mapOf(Drum.Snare to Effects(reverb = 0.12, room = 0.3)))
            "R&B Soul" -> voiced.copy(drumTone = 0.36)
            else -> voiced
        }.refineFactorySound(name).copy(volume = 1.0, arrangement = if (name == "Liquid DnB" || name == "Deep House") {
            fun part(type: SectionType, phrases: Int, energy: Double) =
                ArrangementSection(type,phrases,energy,Voice.entries.toSet(),true)
            ArrangementSettings(style = ArrangementStyle.Dance,automatic = false,sections = listOf(
                part(SectionType.Intro,2,0.5),part(SectionType.Main,4,0.75),
                part(SectionType.Build,1,0.85),part(SectionType.Drop,4,0.95),
                part(SectionType.Breakdown,1,0.45),part(SectionType.Main,4,0.75),
                part(SectionType.Return,4,0.9)))
        } else ArrangementSettings(
            style = when(name) {
                "Ambient", "Reflective", "Cinematic", "Koto Dawn", "Bamboo Night" -> ArrangementStyle.Ambient
                "Electronic Dance", "Deep House", "Latin Dance", "Liquid DnB" -> ArrangementStyle.Dance
                else -> ArrangementStyle.Groove
            }))
    }.let { presets ->
        val featured = listOf("Liquid DnB","Deep House","Japanese Chill Hop")
        val seeds = mapOf(
            "Liquid DnB" to 183742591, "Deep House" to -721643089, "Japanese Chill Hop" to 934168207,
            "Ambient" to -1385076421, "Pop" to 670231849, "Rock" to -492810367,
            "R&B Soul" to 1287463901, "Latin Dance" to -870316245, "Electronic Dance" to 341902786,
            "Reflective" to -154702831, "Cinematic" to 1963408725, "Koto Dawn" to -617294803,
            "Bamboo Night" to 780124963, "Playful" to -193824670
        )
        (featured.associateWith { presets.getValue(it) } + presets).mapValues { (name, config) ->
            val tracks = if (name == "Liquid DnB") liquidTracks(config) else config.expandFactoryTracks(name)
            val defaults = tracks.evolution
            val stable = listOf(EvolutionKey.DrumGrooveChoice,EvolutionKey.BassPatternChoice,
                EvolutionKey.BassSound,EvolutionKey.BassPan,EvolutionKey.Tempo)
            tracks.copy(seed = seeds[name] ?: config.seed, evolution = defaults.copy(rules = defaults.rules +
                stable.associateWith { EvolutionRule(EvolutionMode.Fixed) })).withFactorySpatial(name).withFactoryDynamics(name).withStageFourSound(name)
        }.let { legacy ->
            val preserved = legacy.mapKeys { (name, _) -> when(name) {
                "Deep House" -> "Deep House (Legacy)"
                "Liquid DnB" -> "Liquid DnB (Legacy)"
                "Japanese Chill Hop" -> "Japanese Chill Hop (Legacy)"
                else -> name
            } }
            val liquid = preserved.getValue("Liquid DnB (Legacy)").let { dnb ->
                dnb.copy(melodyEngine = MelodyEngine.Phrase,leapRecovery = 0.8,melodyTemperature = 1.05,
                    tracks = dnb.tracks?.map { if (it.role == TrackRole.Melody)
                        it.copy(melodyPart = MelodyPart.Flow) else it })
            }
            (linkedMapOf("Atmospheric Liquid DnB" to atmosphericLiquidDnb(),
                keyboardPresetNames[0] to keyboardPreset(true),
                "Dancefloor DnB" to modernDnb("Dancefloor DnB"),
                "Neuro DnB" to modernDnb("Neuro DnB"),
                "Dance DnB" to modernDnb("Dance DnB"),
                "Dancehall DnB" to modernDnb("Dancehall DnB"),
                "Jungle DnB" to breakStyleDnb(false),
                "Drumfunk DnB" to breakStyleDnb(true),
                "Deep House" to modernDeepHouse(),
                keyboardPresetNames[1] to keyboardPreset(false),
                "Japanese Chill Hop" to japaneseChillHop(),
                "Liquid DnB (Legacy)" to liquid) +
                preserved.filterKeys { it !in setOf("Liquid DnB (Legacy)","Japanese Chill Hop (Legacy)") } +
                ("Japanese Chill Hop (Legacy)" to preserved.getValue("Japanese Chill Hop (Legacy)")))
                .mapValues { (name, config) ->
                    val articulated = config.withDnbArticulations(name)
                    if (name.contains("DnB",ignoreCase = true)) {
                        val detail = if (name in breakStyleNames) config.dnbDrumDetail else
                            dnbDrumDefaults(config.drumGroove).copy(enabled = name == "Neuro DnB")
                        articulated.copy(dnbDrumDetail = detail,
                            breakSettings = config.breakSettings.copy(allowEvolution = true)).withBreakTrack()
                    }
                    else articulated
                }
        }
    }

    fun isLegacy(name: String): Boolean = name in all && name !in (setOf("Deep House","Atmospheric Liquid DnB","Japanese Chill Hop") + modernDnbNames + breakStyleNames + keyboardPresetNames)
}
class PlaybackController {
    private val visualEnabled = MutableStateFlow(false)
    fun showVisualization(enabled: Boolean) { visualEnabled.value = enabled }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val store = SettingsStore()
    private val saved = runCatching { store.read()?.let { json.decodeFromString<SavedSettings>(it) } }
        .getOrNull()?.takeIf { it.version in 1..2 }?.let { old ->
            if (old.version == 1) old.copy(version = 2, current = old.current.migrateTrackMix(),
                presets = old.presets.mapValues { it.value.migrateTrackMix() }) else old
        } ?: SavedSettings()
    private val initialConfig = saved.current.validated().upgradeFactoryArrangement()
    private val mutable = MutableStateFlow(PlayerState(config = initialConfig, activeConfig = initialConfig))
    val state: StateFlow<PlayerState> = mutable.asStateFlow()
    private val presetFlow = MutableStateFlow(saved.presets.mapValues { it.value.validated() })
    val presets: StateFlow<Map<String,GenerationConfig>> = presetFlow.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var audition: Job? = null
    private var metadataSave: Job? = null
    private val previews = Channel<SoundPreview>(Channel.CONFLATED)
    private val presetRevision = MutableStateFlow(0L)
    private val evolutionRevision = MutableStateFlow(0L)
    fun requestEvolution() { evolutionRevision.value += 1 }
    private val nextRevision = MutableStateFlow(0L)
    fun nextComposition() {
        mutable.update { it.copy(mixCountdownSeconds = it.nextMixDelaySeconds.coerceAtLeast(1)) }
        nextRevision.value += 1
    }
    private var output: PlatformOutput? = null
    private val delayFlow = MutableStateFlow(saved.bluetoothDelayMs.coerceIn(0,500))
    val bluetoothDelayMs: StateFlow<Int> = delayFlow.asStateFlow()
    fun setBluetoothDelay(ms: Int) {
        delayFlow.value = ms.coerceIn(0,500)
        persist()
    }
    private val favoriteFlow = MutableStateFlow(saved.favoriteSounds)
    val favoriteSounds = favoriteFlow.asStateFlow()
    fun toggleFavorite(id: String) {
        favoriteFlow.value = if (id in favoriteFlow.value) favoriteFlow.value-id else favoriteFlow.value+id
        persist()
    }
    private val randomizeSeedFlow = MutableStateFlow(saved.randomizeFactorySeed)
    val randomizeFactorySeed: StateFlow<Boolean> = randomizeSeedFlow.asStateFlow()
    fun setRandomizeFactorySeed(enabled: Boolean) {
        randomizeSeedFlow.value = enabled
        persist()
    }
    private fun persist() = store.write(json.encodeToString(SavedSettings(current = mutable.value.config,
        presets = presetFlow.value, bluetoothDelayMs = delayFlow.value, randomizeFactorySeed = randomizeSeedFlow.value, favoriteSounds = favoriteFlow.value)))
    private var pendingPackConfig: GenerationConfig? = null
    private var playAfterPacks = false
    private fun missing(config: GenerationConfig): Set<String> {
        SoundPacks.refresh()
        return config.requiredPacks()-SoundPacks.status.value.installed
    }
    private fun requestPacks(config: GenerationConfig, packs: Set<String>, playAfter: Boolean) {
        pendingPackConfig = config; playAfterPacks = playAfter
        mutable.update { it.copy(missingPacks = packs) }
    }
    fun dismissPacks() {
        pendingPackConfig = null; playAfterPacks = false
        mutable.update { it.copy(missingPacks = emptySet()) }
    }
    fun completePacks() {
        val next = pendingPackConfig ?: return
        if (mutable.value.missingPacks.any { it !in SoundPacks.status.value.installed } || missing(next).isNotEmpty()) return
        val start = playAfterPacks
        dismissPacks()
        if (next != mutable.value.config) { configure(next); presetRevision.value += 1 }
        if (start) play()
    }
    fun configure(config: GenerationConfig) {
        if (mutable.value.status == PlayStatus.Playing || mutable.value.status == PlayStatus.Paused) {
            val absent = missing(config)
            if (absent.isNotEmpty()) { requestPacks(config,absent,false); return }
        }
        val old = mutable.value.config
        var edited = config
        if (old.tracks != null && config.tracks == old.tracks) {
            val updated = old.tracks.map { t ->
                if (!t.legacy) t else {
                    val voice = t.role.voice()
                    val sound = if (t.role != TrackRole.Drums && config.instrument(voice) != old.instrument(voice))
                        config.instrument(voice) else t.instrument
                    val enabled = if (t.role == TrackRole.Drums) config.drumsEnabled else voice in config.enabledLayers
                    val wasEnabled = if (t.role == TrackRole.Drums) old.drumsEnabled else voice in old.enabledLayers
                    t.copy(instrument = sound, participation = if (enabled != wasEnabled)
                        if (enabled) TrackParticipation.Auto else TrackParticipation.Off else t.participation)
                }
            }
            edited = config.copy(tracks = updated)
        }
        val c = edited.validated()
        mutable.update { it.copy(config = c) }
        metadataSave?.cancel()
        if (old != c && old.audioSettings() == c.audioSettings() && old.volume == c.volume) {
            metadataSave = scope.launch { delay(350); persist() }
        } else persist()
    }
    fun preset(name: String) {
        val factory = FactoryPresets.all[name]
        val selected = if (factory != null && randomizeSeedFlow.value) {
            var seed: Int
            do { seed = kotlin.random.Random.nextInt() } while (seed == mutable.value.config.seed || seed == factory.seed)
            factory.copy(seed = seed)
        } else factory ?: presetFlow.value[name]
        selected?.let {
            configure(it)
            if (mutable.value.missingPacks.isEmpty()) presetRevision.value += 1
        }
    }
    fun importPreset(name: String, config: GenerationConfig): Boolean {
        val n = name.trim().take(60)
        if (n.isEmpty() || n in FactoryPresets.all || n in presetFlow.value) return false
        presetFlow.value = presetFlow.value + (n to config.validated())
        persist()
        configure(config.validated())
        return true
    }
    fun saveVariation(name: String) {
        val n = name.trim().take(60)
        if (n.isEmpty() || n in FactoryPresets.all) return
        val live = mutable.value.activeConfig.copy(evolution = mutable.value.config.evolution)
        presetFlow.value = presetFlow.value + (n to live.validated())
        persist()
    }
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
    fun preview(instrument: Instrument) = previewSound(SoundPreview(instrument))

    fun preview(sound: LibrarySound) {
        if (SoundUse.Bass !in sound.uses) return preview(sound.instrument)
        val transpose = if (sound.instrument.timbre == SynthTimbre.FoundationMid) 12 else 0
        previewTrack(MusicTrack(sound.id,sound.label,TrackRole.Bass,sound.instrument,transpose = transpose),
            GenerationConfig(tonic = 0,bpm = 110))
    }

    fun previewTrack(track: MusicTrack, config: GenerationConfig) = previewSound(trackSoundPreview(track,config))

    private fun previewSound(phrase: SoundPreview) {
        val instrument = phrase.instrument
        val pack = InstrumentCatalog.find(instrument.sample)?.pack
        SoundPacks.refresh()
        if (pack != null && pack !in SoundPacks.status.value.installed) {
            requestPacks(mutable.value.config,setOf(pack),false)
            return
        }
        when (mutable.value.status) {
            PlayStatus.Playing -> previews.trySend(phrase)
            PlayStatus.Stopped, PlayStatus.Paused, PlayStatus.Error -> {
                val old = audition
                old?.cancel()
                audition = scope.launch {
                    var sink: PlatformOutput? = null
                    try {
                        old?.join()
                        val bank = withContext(Dispatchers.Default) {
                            mutableMapOf<String,List<Sample>>().also {
                                loadRequiredSamples(it,preview = instrument,previewOnly = true)
                            }
                        }
                        ensureActive()
                        val out = PlatformOutput(44100)
                        sink = out
                        out.start()
                        withContext(Dispatchers.Default) {
                            val renderer = PcmRenderer(44100,bank)
                            val events = phrase.events(44100,0)
                            renderer.enqueue(events)
                            val end = events.maxOf { it.frame+it.length } +
                                (44100*(instrument.envelope.release+0.25).coerceIn(0.4,3.0)).toLong()
                            val buffer = FloatArray(1024)
                            while (renderer.frame < end) {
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
        val absent = missing(mutable.value.config)
        if (absent.isNotEmpty()) { requestPacks(mutable.value.config,absent,true); return }
        if (mutable.value.status == PlayStatus.Playing || mutable.value.status == PlayStatus.Loading) return
        if (mutable.value.status == PlayStatus.Paused) {
            scope.launch {
                audition?.cancelAndJoin()
                if (mutable.value.status == PlayStatus.Paused) {
                    output?.start(); status(PlayStatus.Playing)
                }
            }
            return
        }
        status(PlayStatus.Loading)
        job = scope.launch {
            var owned: PlatformOutput? = null
            try {
                audition?.cancelAndJoin()
                val bank = withContext(Dispatchers.Default) { loadSamples(mutable.value.config) }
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
                        val initial: CompositionState, val clock: ScoreClock, val scene: SceneVisual?,
                        val evolutionMemory: EvolutionMemory)
                    val renderer = SessionMixer(rate, bank)
                    val meterHistory = MeterHistory(rate)
                    val engine = CompositionEngine()
                    var config = mutable.value.config
                    var lastRequested = config
                    val evolution = EvolutionPlanner()
                    var evolutionMemory = EvolutionMemory()
                    var appliedEvolution = evolutionRevision.value
                    var tempo = config.bpm.toDouble()
                    var previousSceneConfig = config
                    var sceneBeforeChange = config
                    var composition = engine.initial(config.seed)
                    var appliedPresetRevision = presetRevision.value
                    var appliedNext = nextRevision.value
                    var manualMixStart: Long? = null
                    var mixStart = 0L
                    var mixEnd = 0L
                    var mixFromBar = 0L
                    var mixOld: GenerationConfig? = null
                    var transitionFrame: Long? = null
                    var transitionFade = 0
                    var nextFrame = 0L
                    var lastRebuild = -rate.toLong()
                    val timeline = mutableListOf<Timeline>()
                    val visualTimeline = mutableListOf<Timeline>()
                    val previewRetainUntil = mutableMapOf<String,Long>()
                    val buffer = FloatArray(1024)
                    val previewBuffer = FloatArray(buffer.size)
                    var livePreview: PcmRenderer? = null
                    var previewEnd = 0L
                    var previewDuck = 1.0
                    var lastVisualFrame = -rate.toLong()
                    var lastRouteCheck = -rate.toLong()
                    var bluetoothRoute = false
                    while (isActive) {
                        if (mutable.value.status == PlayStatus.Paused) { delay(20); continue }
                        val requested = mutable.value.config
                        if (requested != lastRequested) withContext(Dispatchers.Default) { loadRequiredSamples(bank,requested) }
                        renderer.volume = requested.volume
                        while (timeline.size > 1 && timeline[0].end <= renderer.frame) timeline.removeAt(0)
                        val current = timeline.firstOrNull()
                        // Apply musical edits on the next render block. Limit rebuilds while dragging
                        // sliders to keep audio rendering responsive. Volume is smoothed separately.
                        val musicalChange = requested.audioSettings() != lastRequested.audioSettings()
                        val presetChanged = presetRevision.value != appliedPresetRevision
                        val arrangementChanged = requested.arrangement != config.arrangement
                        val sectionBoundary = current != null && renderer.frame >= current.start &&
                            current.config.arrangement.position(current.bar,current.config.phraseBars).phrase == 0
                        val spatialOnly = musicalChange && !presetChanged &&
                            requested.withoutSpatialControls().audioSettings() == lastRequested.withoutSpatialControls().audioSettings()
                        if (current != null && spatialOnly) {
                            renderer.updateSpatial(requested)
                            config = requested
                            lastRequested = requested
                        } else if (current != null && presetChanged) {
                            renderer.updateSpatial(null)
                            // Quantize against the outgoing tempo, using its scheduled score clock.
                            val tick = current.clock.tickAt(renderer.frame.toDouble())
                            val beat = kotlin.math.floor(tick/QUARTER).toLong()+1
                            val boundary = kotlin.math.round(current.clock.frameAt(beat*QUARTER)).toLong()
                            if (boundary <= renderer.frame+1024) {
                                val fade = (rate*0.12).toInt()
                                renderer.replaceScheduleAt(boundary,fade)
                                timeline.clear()
                                config = requested
                                lastRequested = requested
                                evolutionMemory = EvolutionMemory()
                                tempo = config.bpm.toDouble()
                                previousSceneConfig = config
                                mixOld = null
                                appliedNext = nextRevision.value
                                composition = engine.initial(config.seed)
                                nextFrame = boundary
                                transitionFrame = boundary
                                transitionFade = fade
                                appliedPresetRevision = presetRevision.value
                                lastRebuild = renderer.frame
                            }
                        } else if (current != null && musicalChange && (!arrangementChanged || sectionBoundary) &&
                            renderer.frame-lastRebuild >= rate/20) {
                            renderer.updateSpatial(null)
                            val localBar = ((renderer.frame-current.start)/current.barFrames).toLong()
                                .coerceIn(0, (current.config.phraseBars-1).toLong())
                            val bar = current.bar+localBar
                            val seedChanged = requested.seed != config.seed
                            composition = if (seedChanged) engine.initial(requested.seed).copy(bar = bar)
                                else current.initial.copy(bar = bar, motif = emptyList(), lastPhrase = emptyList(), currentDegree = 0,
                                    melodyStates = retainedMelodyStates(config,requested,current.initial.melodyStates),
                                    theme = if (requested.tonic == config.tonic && requested.scale == config.scale &&
                                        requested.meter == config.meter && requested.phraseBars == config.phraseBars &&
                                        requested.lowOctave == config.lowOctave && requested.highOctave == config.highOctave)
                                        current.initial.theme else emptyList())
                            config = requested
                            lastRequested = requested
                            evolutionMemory = EvolutionMemory()
                            tempo = requested.bpm.toDouble()
                            previousSceneConfig = requested
                            transitionFrame = null
                            mixOld = null
                            renderer.replaceSchedule(rate/50)
                            timeline.clear()
                            // Previously queued audio can still be audible after a schedule replacement.
                            nextFrame = renderer.frame
                            lastRebuild = renderer.frame
                        } else if (!musicalChange) {
                            // Evolution permissions affect future scenes. Keep the current
                            // schedule and sounding voices while using the new rules next time.
                            config = requested
                            lastRequested = requested
                        }
                        if (current != null && !renderer.blending && evolutionRevision.value != appliedEvolution &&
                            config.evolution.enabled && config.evolution.amount > 0 && current.end > renderer.frame) {
                            // Replan the next phrase even if it was already queued.
                            val boundary = current.end
                            renderer.replaceScheduleAt(boundary,rate/20)
                            timeline.removeAll { it.start >= boundary }
                            visualTimeline.removeAll { it.start >= boundary }
                            composition = current.segment.next
                            evolutionMemory = current.evolutionMemory
                            previousSceneConfig = current.config
                            tempo = rate*60.0*current.config.meter.ticks/QUARTER/current.clock.endBarFrames
                            nextFrame = boundary
                        } else if (!config.evolution.enabled || config.evolution.amount <= 0) {
                            appliedEvolution = evolutionRevision.value
                        }
                        previews.tryReceive().getOrNull()?.let { phrase ->
                            val instrument = phrase.instrument
                            withContext(Dispatchers.Default) { loadRequiredSamples(bank,preview = instrument,previewOnly = true) }
                            val events = phrase.events(rate,0)
                            livePreview = PcmRenderer(rate,bank,voices = 8).also { it.enqueue(events) }
                            previewEnd = events.maxOf { it.frame+it.length } +
                                (rate*(instrument.envelope.release+0.25).coerceIn(0.4,3.0)).toLong()
                            instrument.sample?.let { previewRetainUntil[it] = renderer.frame+previewEnd+rate }
                        }
                        val lookahead = (rate*60.0/config.bpm * config.meter.ticks/QUARTER *
                            if (visualEnabled.value) 4 else 2).toLong()
                        while (nextFrame <= renderer.frame+lookahead || evolutionRevision.value != appliedEvolution) {
                            val totalBars = config.arrangement.timeline().sumOf { it.phrases } * config.phraseBars
                            val nextRequested = nextRevision.value != appliedNext
                            val cycleEnded = config.arrangement.enabled && composition.bar >= totalBars
                            if (config.mixing.enabled && !renderer.blending && (nextRequested || cycleEnded)) {
                                val oldConfig = config
                                val blendBars = config.mixing.bars
                                val boundary = nextFrame
                                val framesPerBar = rate*60.0/tempo * config.meter.ticks/QUARTER
                                val length = (blendBars*framesPerBar).toLong().coerceAtLeast(1)
                                renderer.begin(boundary,length,config.mixing.direction)
                                mixStart = boundary
                                manualMixStart = if (nextRequested) boundary else null
                                mixEnd = boundary+length
                                mixOld = oldConfig.copy(bpm = tempo.toInt())
                                mixFromBar = (composition.bar-blendBars).coerceAtLeast(0)
                                // Continue the outgoing material under the new composition.
                                var tail = composition.copy(bar = mixFromBar)
                                var tailFrame = boundary
                                val framesPerTick = rate*60.0/tempo/QUARTER
                                while (tailFrame < mixEnd) {
                                    val segment = engine.generate(config,tail)
                                    val tickStart = tail.bar*config.meter.ticks
                                    renderer.enqueueOutgoing(segment.events.filter { e ->
                                        if (e.trackId != null) true else if (e.drum != null) config.drumsEnabled else e.voice in config.enabledLayers
                                    }.mapNotNull { e ->
                                        val at = tailFrame+((e.start-tickStart)*framesPerTick).toLong()
                                        if (at >= mixEnd) null else RenderEvent(at,
                                            minOf((e.duration*framesPerTick).toLong(),mixEnd-at),e.pitch,e.velocity,
                                            if (e.drum != null && e.trackId == null) Instrument(Wave.Sine,gain = 0.95)
                                            else config.instrumentFor(e),e.drum,e.voice,trackId = e.trackId,bpm = tempo,
                                            breakSlice = e.breakSlice)
                                    })
                                    tailFrame += (config.phraseBars*framesPerBar).toLong().coerceAtLeast(1)
                                    tail = segment.next
                                }
                                val seed = config.seed*1664525+1013904223
                                val tonic = (config.tonic+if (seed and 1 == 0) 7 else 0)%12
                                config = config.copy(seed = seed,tonic = tonic)
                                evolutionMemory = EvolutionMemory()
                                previousSceneConfig = config
                                composition = engine.initial(seed)
                                // Begin at the first main section when available.
                                val mainIndex = config.arrangement.timeline().indexOfFirst {
                                    it.type == SectionType.Main || it.type == SectionType.Return
                                }
                                val skip = if (mainIndex > 0) config.arrangement.timeline().take(mainIndex)
                                    .sumOf { it.phrases }*config.phraseBars else 0
                                composition = composition.copy(bar = skip.toLong())
                                appliedNext = nextRevision.value
                            }
                            val initial = composition
                            val requestedEvolution = evolutionRevision.value != appliedEvolution
                            val (scene, memory) = evolution.plan(config,initial.bar,evolutionMemory,requestedEvolution)
                            appliedEvolution = evolutionRevision.value
                            evolutionMemory = memory
                            val effective = scene.config
                            withContext(Dispatchers.Default) { loadRequiredSamples(bank,effective) }
                            // Keep both decks on the same tempo throughout a blend.
                            val targetTempo = if (renderer.blending) tempo else
                                tempo+(effective.bpm-tempo).coerceIn(-2.0,2.0)
                            val tickStart = initial.bar*config.meter.ticks
                            val clock = ScoreClock(nextFrame,tickStart,
                                rate*60.0/tempo * config.meter.ticks/QUARTER,config.meter.ticks,
                                rate*60.0/targetTempo * config.meter.ticks/QUARTER,
                                config.phraseBars*config.meter.ticks)
                            val segment = engine.generate(effective, initial)
                            val end = kotlin.math.round(clock.frameAt(tickStart+config.phraseBars.toLong()*config.meter.ticks)).toLong()
                            val changes = EvolutionValues.numeric.filter {
                                EvolutionValues.get(effective,it) != EvolutionValues.get(config,it)
                            }.map { it.name }.toMutableList()
                            Voice.entries.forEach { v ->
                                if (effective.instrument(v) != previousSceneConfig.instrument(v)) changes += v.name
                            }
                            if (effective != previousSceneConfig) sceneBeforeChange = previousSceneConfig
                            val sceneVisual = SceneVisual(scene.name,changes.distinct(),sceneBeforeChange)
                            fun soundIdentity(i: Instrument) = listOf(i.sample,i.timbre,i.wave,i.envelope,i.octave,i.harmonicContent)
                            val changedSounds = Voice.entries.filter {
                                soundIdentity(effective.instrument(it)) != soundIdentity(previousSceneConfig.instrument(it))
                            }.toSet()
                            renderer.scheduleScene(nextFrame,effective,changedSounds,initial.bar)
                            val oldSection = previousSceneConfig.arrangement.timeline()[previousSceneConfig.arrangement.position(
                                (initial.bar-1).coerceAtLeast(0),previousSceneConfig.phraseBars).section]
                            val newSection = effective.arrangement.timeline()[effective.arrangement.position(initial.bar,effective.phraseBars).section]
                            val entering = effective.tracks.orEmpty().filter { t ->
                                initial.bar > 0 && t.participates(newSection,effective.arrangement.enabled) &&
                                    previousSceneConfig.tracks?.firstOrNull { it.id == t.id }?.participates(oldSection,previousSceneConfig.arrangement.enabled) == false
                            }.associate { it.id to roleFadeFrames(rate,it.role,effective.bpm) }
                            renderer.enqueue(segment.events.filter { e ->
                                if (e.trackId != null) true else if (e.drum != null) effective.drumsEnabled else e.voice in effective.enabledLayers
                            }.map { e ->
                                val at = kotlin.math.round(clock.frameAt(e.start)).toLong()
                                val stop = kotlin.math.round(clock.frameAt(e.start+e.duration)).toLong()
                                RenderEvent(at,(stop-at).coerceAtLeast(1),e.pitch,e.velocity,
                                    if (e.drum != null && e.trackId == null) Instrument(Wave.Sine, gain = 0.95)
                                    else if (e.response && e.trackId == null) effective.melody.copy(sample = "shakuhachi",
                                        envelope = InstrumentCatalog.find("shakuhachi")!!.envelope, gain = effective.melody.gain*0.7)
                                    else effective.instrumentFor(e).let { it.copy(cutoff = (it.cutoff*e.toneFactor).coerceAtLeast(40.0)) },
                                    e.drum,e.voice, if (e.trackId in entering) {
                                        val fade = entering[e.trackId] ?: 0
                                        (fade-(at-nextFrame)).coerceIn(0L,fade.toLong()).toInt()
                                    } else if (transitionFrame == nextFrame || (e.drum == null && e.voice in changedSounds)) {
                                        val fade = if (transitionFrame == nextFrame) transitionFade else rate*80/1000
                                        val offset = at-nextFrame
                                        (fade-offset).coerceIn(0L,fade.toLong()).toInt()
                                    } else if (e.trackId != null && effective.tracks?.firstOrNull { it.id == e.trackId }?.instrument?.let {
                                        val old = previousSceneConfig.tracks?.firstOrNull { t -> t.id == e.trackId }?.instrument
                                        old != null && soundIdentity(old) != soundIdentity(it)
                                    } == true) rate*80/1000 else 0, e.trackId, bpm = tempo, breakSlice = e.breakSlice)
                            })
                            val entry = Timeline(nextFrame,end,initial.bar,clock.barFrames, effective,segment,initial,clock,sceneVisual,memory)
                            timeline += entry
                            // Queued events resolve samples when triggered. Keep both decks and previews.
                            val retained = (timeline.map { it.config } + listOfNotNull(mixOld)).flatMap { c ->
                                listOf(c.melody,c.bass,c.harmony) + c.tracks.orEmpty().map { it.instrument }
                            }.mapNotNull { it.sample }.toSet()
                            previewRetainUntil.entries.removeAll { it.value < renderer.frame }
                            bank.keys.removeAll { id -> InstrumentCatalog.find(id) != null && id != "shakuhachi" &&
                                id !in retained && id !in previewRetainUntil }
                            visualTimeline.removeAll { it.start >= entry.start }
                            visualTimeline += entry
                            tempo = targetTempo
                            previousSceneConfig = effective
                            nextFrame = end
                            composition = segment.next
                        }
                        val playing = timeline.first()
                        val localBar = ((playing.clock.tickAt(renderer.frame.toDouble()) -
                            playing.bar*playing.config.meter.ticks)/playing.config.meter.ticks).toLong()
                            .coerceIn(0, (playing.config.phraseBars-1).toLong())
                        val bar = playing.bar+localBar
                        val degree = playing.segment.chords[localBar.toInt()].second
                        if (visualEnabled.value) {
                            // The device plays queued PCM behind the render cursor. Use its clock for
                            // both the note window and the playhead, including across schedule changes.
                            if (renderer.frame-lastRouteCheck >= rate/2) {
                                bluetoothRoute = sink.isBluetooth()
                                lastRouteCheck = renderer.frame
                            }
                            val extraDelay = if (bluetoothRoute) rate*delayFlow.value/1000L else 0L
                            val audibleFrame = (sink.playedFrames()-extraDelay-renderer.latencyFrames).coerceIn(0L, renderer.frame)
                            while (visualTimeline.size > 1 && visualTimeline[1].start <= audibleFrame-rate/2) {
                                visualTimeline.removeAt(0)
                            }
                            val visible = visualTimeline.lastOrNull { it.start <= audibleFrame }
                            if (visible != null && (audibleFrame-lastVisualFrame >= rate/30 || lastVisualFrame < 0)) {
                                val clock = visible.clock
                                val tick = clock.tickAt(audibleFrame.toDouble())
                                val events = visualTimeline.flatMapIndexed { index, t ->
                                    val cutoff = visualTimeline.getOrNull(index+1)?.start ?: t.end
                                    val sourceClock = t.clock
                                    t.segment.events.filter { e ->
                                        (if (e.trackId != null) true else if (e.drum != null) t.config.drumsEnabled else e.voice in t.config.enabledLayers) &&
                                            sourceClock.frameAt(e.start) < cutoff
                                    }.map { e ->
                                        val eventFrame = sourceClock.frameAt(e.start)
                                        val endFrame = minOf(cutoff.toDouble(), sourceClock.frameAt(e.start+e.duration))
                                        e.copy(start = clock.tickAt(eventFrame).toLong(),
                                            duration = (clock.tickAt(endFrame)-clock.tickAt(eventFrame)).toInt().coerceAtLeast(1))
                                    }
                                }
                                val sections = visualTimeline.mapIndexedNotNull { index, t ->
                                    if (!t.config.arrangement.enabled) return@mapIndexedNotNull null
                                    val a = t.config.arrangement
                                    val pos = a.position(t.bar,t.config.phraseBars)
                                    val cutoff = minOf(t.end,visualTimeline.getOrNull(index+1)?.start ?: t.end)
                                    if (cutoff <= t.start) return@mapIndexedNotNull null
                                    val from = clock.tickAt(t.start.toDouble()).toLong()
                                    val to = clock.tickAt(cutoff.toDouble()).toLong()
                                    VisibleSection(a.timeline()[pos.section].type,from,to,
                                        pos.phrase == 0 && t.start < cutoff)
                                }
                                val mix = mixOld?.takeIf { audibleFrame in mixStart until mixEnd }?.let { old ->
                                    val barOffset = (audibleFrame-mixStart) /
                                        (rate*60.0/old.bpm * old.meter.ticks/QUARTER)
                                    MixVisual(old,mixFromBar+barOffset,
                                        (audibleFrame-mixStart).toDouble()/(mixEnd-mixStart))
                                }
                                // Use the scheduled frame once a blend is queued. Before then, estimate
                                // from the current score clock until the end of the arrangement cycle.
                                val untilMix = if (!visible.config.mixing.enabled || mix != null) null else {
                                    val pendingManual = nextRevision.value != appliedNext
                                    val scheduled = if (pendingManual) nextFrame else mixOld?.let { mixStart }?.takeIf { it > audibleFrame }
                                    val a = visible.config.arrangement
                                    val target = scheduled ?: if (a.enabled) {
                                        val total = a.timeline().sumOf { it.phrases } * visible.config.phraseBars
                                        val phraseEndBar = visible.bar+visible.config.phraseBars
                                        val phraseEnd = clock.frameAt(phraseEndBar*visible.config.meter.ticks)
                                        val remainingBars = (total-phraseEndBar).coerceAtLeast(0)
                                        (phraseEnd+remainingBars*clock.endBarFrames).toLong()
                                    } else null
                                    target?.let { ((it-audibleFrame).coerceAtLeast(0L)+rate-1)/rate }
                                        ?.takeIf { it in 1..5 || ((pendingManual || manualMixStart == target) && it > 0) }?.toInt()
                                }
                                // Meter timestamps are already in output-frame space. The
                                // musical playhead additionally compensates for lookahead.
                                val meterFrame = (sink.playedFrames()-extraDelay).coerceIn(0L,renderer.frame)
                                mutable.update { it.copy(meter = meterHistory.at(meterFrame), playTick = tick, liveEvents = events, liveSections = sections,
                                    mixCountdownSeconds = untilMix,
                                    nextMixDelaySeconds = ((nextFrame-audibleFrame).coerceAtLeast(0L)+rate-1).div(rate).toInt().coerceAtLeast(1),
                                    activeConfig = visible.config, mixVisual = mix, scene = visible.scene,
                                    upcomingScene = visualTimeline.firstOrNull { it.start > audibleFrame }?.scene?.name) }
                                lastVisualFrame = audibleFrame
                            }
                        } else {
                            val audibleFrame = (sink.playedFrames()-renderer.latencyFrames).coerceIn(0L, renderer.frame)
                            while (visualTimeline.size > 1 && visualTimeline[1].start <= audibleFrame-rate/2) {
                                visualTimeline.removeAt(0)
                            }
                            lastVisualFrame = -rate.toLong()
                        }
                        if (mutable.value.bar != bar || mutable.value.degree != degree || mutable.value.activeConfig != playing.config ||
                            mutable.value.preview !== playing.segment.events) {
                            mutable.update { it.copy(bar = bar, degree = degree, activeConfig = if (visualEnabled.value) it.activeConfig else playing.config,
                                chords = playing.segment.chords.map { mark -> mark.second }, preview = playing.segment.events) }
                        }
                        renderer.render(buffer)
                        val preview = livePreview
                        if (preview != null || previewDuck < 0.9999) {
                            if (preview != null) preview.render(previewBuffer) else previewBuffer.fill(0f)
                            for (n in buffer.indices) {
                                if (n % 2 == 0) previewDuck += ((if (preview != null) 0.3 else 1.0)-previewDuck)*0.003
                                buffer[n] = (buffer[n]*previewDuck+previewBuffer[n]).coerceIn(-1.0,1.0).toFloat()
                            }
                            if (preview != null && preview.frame >= previewEnd) livePreview = null
                        }
                        meterHistory.record(renderer.frame,renderer.meter)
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
        mutable.update { it.copy(bar = 0, degree = 0, chords = emptyList(), preview = emptyList(),
            playTick = 0.0, liveEvents = emptyList(), liveSections = emptyList(), mixVisual = null, mixCountdownSeconds = null, scene = null, upcomingScene = null, activeConfig = it.config, error = null) }
    }
}
object Tunes {
    val controller by lazy { PlaybackController() }
}

/** A shared break supplies the independently mixed drum tracks. */
internal fun liquidTracks(config: GenerationConfig): GenerationConfig {
    val base = config.migrateTrackMix()
    val tracks = base.resolvedTracks().filterNot { it.role == TrackRole.Drums }.map {
        if (it.role == TrackRole.Bass) it.copy(name = "Sub bass",reverbSend = 0.0,delaySend = 0.0) else it
    }.toMutableList()
    tracks += MusicTrack("mid-bass","Mid bass",TrackRole.Bass,
        Instrument(timbre = SynthTimbre.WarmBass,gain = 0.24,cutoff = 1800.0,
            envelope = Envelope(0.012,0.12,0.65,0.09)),follows = "bass",transpose = 12,
        participation = TrackParticipation.Auto)
    tracks += MusicTrack("atmosphere","Atmosphere",TrackRole.Atmosphere,
        Instrument(timbre = SynthTimbre.CloudPad,gain = 0.17,pan = 0.15,cutoff = 3600.0,
            envelope = Envelope(0.45,0.5,0.7,0.9)),reverbSend = 0.25,delaySend = 0.08)
    val parts = listOf(
        Triple("kick","Kick",setOf(Drum.Kick)),
        Triple("snare","Snare",setOf(Drum.Snare,Drum.Clap)),
        Triple("hats","Hats",setOf(Drum.Hat,Drum.ClosedHat,Drum.OpenHat)),
        Triple("perc","Percussion",setOf(Drum.Rim)))
    for ((id,name,partsSet) in parts) tracks += MusicTrack(id,name,TrackRole.Drums,
        Instrument(Wave.Sine,gain = 0.95,pan = when(id) { "hats" -> 0.18; "perc" -> -0.22; else -> 0.0 }),
        drumGroove = DrumGroove.DrumAndBass,drumParts = partsSet,
        reverbSend = when(id) { "snare" -> 0.09; "perc" -> 0.12; else -> 0.0 })
    return base.copy(tracks = tracks).validated()
}
