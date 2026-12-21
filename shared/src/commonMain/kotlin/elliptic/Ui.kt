package elliptic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val meters = listOf(Meter(2,4,listOf(2)), Meter(3,4,listOf(3)), Meter(),
    Meter(5,4,listOf(3,2)), Meter(6,8,listOf(3,3)), Meter(7,8,listOf(2,2,3)))
private val roman = listOf("I","II","III","IV","V","VI","VII","VIII","IX","X","XI","XII")
private fun degreeName(c: GenerationConfig, d: Int): String {
    val root = c.pitch(d, 4)
    val chord = c.copy(chordSize = 3).chord(d, 4)
    val third = chord[1]-root
    val fifth = chord[2]-root
    val name = roman[d % roman.size]
    return when { third == 3 && fifth == 6 -> name.lowercase()+"°"
        third == 3 -> name.lowercase()
        else -> name }
}
private fun number(v: Double) = ((v*100).roundToInt()/100.0).toString()
@Composable private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}
@Composable private fun Choices(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
@Composable private fun SliderSetting(label: String, value: Double, range: ClosedFloatingPointRange<Float>,
                                      onChange: (Double)->Unit) {
    Column {
        Text("$label  ${number(value)}", style = MaterialTheme.typography.bodyMedium)
        Slider(value = value.toFloat().coerceIn(range), onValueChange = { onChange(it.toDouble()) }, valueRange = range)
    }
}
@Composable private fun Toggle(label: String, value: Boolean, onChange: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label); Switch(value, onChange)
    }
}
@Composable private fun Heading(text: String) { Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun TunesApp() {
    val controller = remember { Tunes.controller }
    val state by controller.state.collectAsState()
    val custom by controller.presets.collectAsState()
    var page by remember { mutableStateOf(0) }
    var presetName by remember { mutableStateOf("Ambient") }
    var section by remember { mutableStateOf(0) }
    var saveDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var advanced by remember { mutableStateOf(false) }
    val c = state.config
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9CCBFF), secondary = Color(0xFFB5C9D9))) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeContentPadding()) {
                Text("Elliptic Tunes", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineMedium)
                TabRow(selectedTabIndex = page) {
                    listOf("Ambient Player","Theory Playground").forEachIndexed { i, title ->
                        Tab(selected = page == i, onClick = { page = i }, text = { Text(title) })
                    }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Heading(if (page == 0) "Now playing" else "Live controls")
                    Text("${NOTE_NAMES[state.activeConfig.tonic]} · ${state.activeConfig.scale.name} · " +
                        "${degreeName(state.activeConfig,state.degree)} · bar ${state.bar+1}",
                        style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (state.status == PlayStatus.Playing) controller.pause() else controller.play() },
                            enabled = state.status != PlayStatus.Loading) {
                            Text(when(state.status) { PlayStatus.Playing -> "Pause"; PlayStatus.Paused -> "Resume"; PlayStatus.Loading -> "Loading…"; else -> "Play" })
                        }
                        OutlinedButton(onClick = { controller.stop() }) { Text("Stop") }
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    SliderSetting("Master volume", c.volume, 0f..1f) { controller.configure(c.copy(volume = it)) }
                    Heading("Presets")
                    Choices {
                        (FactoryPresets.all.keys + custom.keys).forEach { p ->
                            Choice(p, presetName == p) { presetName = p; controller.preset(p) }
                        }
                    }
                    if (state.status != PlayStatus.Stopped && c.copy(volume = state.activeConfig.volume) != state.activeConfig)
                        Text("Changes are queued for the next generated phrase.", color = MaterialTheme.colorScheme.secondary)
                    if (page == 0) {
                        Text("Continuous instrumental playback. Open the playground to shape the music live.")
                        Button(onClick = { page = 1 }) { Text("Open playground") }
                    } else {
                        Choices {
                            listOf("Harmony","Rhythm","Melody","Structure","Instruments").forEachIndexed { i, s ->
                                Choice(s,section == i) { section = i }
                            }
                        }
                        when(section) {
                            0 -> {
                                Heading("Tonality")
                                Choices { NOTE_NAMES.forEachIndexed { i, s -> Choice(s,c.tonic == i) { controller.configure(c.copy(tonic = i)) } } }
                                Choices { Scale.entries.forEach { Choice(it.name,c.scale == it) { controller.configure(c.copy(scale = it, progression = listOf(0))) } } }
                                Heading("Progression")
                                Text(c.progression.joinToString(" – ") { degreeName(c,it) })
                                Choices {
                                    c.scale.intervals.indices.forEach { d ->
                                        Choice("+${degreeName(c,d)}",false) { controller.configure(c.copy(progression = c.progression + d)) }
                                    }
                                }
                                OutlinedButton(onClick = { controller.configure(c.copy(progression = c.progression.dropLast(1))) }) { Text("Remove last chord") }
                                Toggle("Fixed chord",c.fixedChord) { controller.configure(c.copy(fixedChord = it)) }
                                Toggle("Generate progression",c.randomHarmony) { controller.configure(c.copy(randomHarmony = it)) }
                                Toggle("Smooth voice leading",c.smoothVoicing) { controller.configure(c.copy(smoothVoicing = it)) }
                                Choices {
                                    listOf(3,4).forEach { Choice("$it notes",c.chordSize == it) { controller.configure(c.copy(chordSize = it)) } }
                                }
                                Choices { ChordQuality.entries.forEach { Choice(it.name,c.chordQuality == it) { controller.configure(c.copy(chordQuality = it)) } } }
                                SliderSetting("Harmonic tension",c.harmonicTension,0f..1f) { controller.configure(c.copy(harmonicTension = it)) }
                                SliderSetting("Bars per chord",c.chordBars.toDouble(),1f..8f) { controller.configure(c.copy(chordBars = it.roundToInt())) }
                                Choices { BassPattern.entries.forEach { Choice("Bass: ${it.name}",c.bassPattern == it) { controller.configure(c.copy(bassPattern = it)) } } }
                                Choices { ArpPattern.entries.forEach { Choice("Arp: ${it.name}",c.arpPattern == it) { controller.configure(c.copy(arpPattern = it)) } } }
                                Choices { Texture.entries.forEach { Choice(it.name,c.texture == it) { controller.configure(c.copy(texture = it)) } } }
                                SliderSetting("Arpeggio step (ticks)",c.arpUnit.toDouble(),240f..1920f) {
                                    val ticks = listOf(240,320,480,640,960,1920).minBy { n -> kotlin.math.abs(n-it) }
                                    controller.configure(c.copy(arpUnit = ticks))
                                }
                                SliderSetting("Bass step (ticks)",c.bassUnit.toDouble(),480f..3840f) {
                                    val ticks = listOf(480,960,1920,3840).minBy { n -> kotlin.math.abs(n-it) }
                                    controller.configure(c.copy(bassUnit = ticks))
                                }
                                if (state.chords.isNotEmpty()) Text("Current phrase  " + state.chords.joinToString(" – ") { degreeName(state.activeConfig,it) })
                            }
                            1 -> {
                                Heading("Meter and rhythm")
                                SliderSetting("BPM",c.bpm.toDouble(),40f..240f) { controller.configure(c.copy(bpm = it.roundToInt())) }
                                Choices { meters.forEach { m -> Choice("${m.numerator}/${m.denominator}",c.meter == m) { controller.configure(c.copy(meter = m)) } } }
                                if (c.meter.numerator == 7 || c.meter.numerator == 5) {
                                    Text("Beat grouping")
                                    val n = c.meter.numerator
                                    Choices {
                                        for (first in 2 until n) {
                                            val groups = listOf(first,n-first)
                                            Choice(groups.joinToString("+"),c.meter.groups == groups) {
                                                controller.configure(c.copy(meter = c.meter.copy(groups = groups)))
                                            }
                                        }
                                        if (n == 7) Choice("2+2+3",c.meter.groups == listOf(2,2,3)) {
                                            controller.configure(c.copy(meter = c.meter.copy(groups = listOf(2,2,3))))
                                        }
                                    }
                                }
                                Text("Note lengths")
                                val lengths = listOf("Whole" to 3840,"Half" to 1920,"Quarter" to 960,"Eighth" to 480,"16th" to 240,
                                    "Dotted quarter" to 1440,"Dotted eighth" to 720,"Quarter triplet" to 640,"Eighth triplet" to 320)
                                Choices { lengths.forEach { (label,t) ->
                                    Choice(label,c.durations.any { it.ticks == t }) {
                                        val next = if (c.durations.any { it.ticks == t }) c.durations.filter { it.ticks != t } else c.durations + WeightedDuration(t)
                                        if (next.isNotEmpty()) controller.configure(c.copy(durations = next))
                                    }
                                } }
                                if (c.durations.size > 1) c.durations.forEachIndexed { index, d ->
                                    SliderSetting("Length ${d.ticks} ticks weight",d.weight,0.1f..5f) { weight ->
                                        controller.configure(c.copy(durations = c.durations.mapIndexed { n, x -> if (n == index) x.copy(weight = weight) else x }))
                                    }
                                }
                                SliderSetting("Rest probability",c.restChance,0f..1f) { controller.configure(c.copy(restChance = it)) }
                                SliderSetting("Syncopation",c.syncopation,0f..1f) { controller.configure(c.copy(syncopation = it)) }
                                SliderSetting("Swing",c.swing,0f..0.45f) { controller.configure(c.copy(swing = it)) }
                                SliderSetting("Gate",c.gate,0.1f..1f) { controller.configure(c.copy(gate = it)) }
                            }
                            2 -> {
                                Heading("Melody")
                                Choices { Contour.entries.forEach { Choice(it.name,c.contour == it) { controller.configure(c.copy(contour = it)) } } }
                                SliderSetting("Lowest octave",c.lowOctave.toDouble(),1f..6f) { controller.configure(c.copy(lowOctave = it.roundToInt())) }
                                SliderSetting("Highest octave",c.highOctave.toDouble(),1f..7f) { controller.configure(c.copy(highOctave = it.roundToInt())) }
                                SliderSetting("Maximum leap (semitones)",c.maxLeap.toDouble(),1f..12f) { controller.configure(c.copy(maxLeap = it.roundToInt())) }
                                SliderSetting("Step preference",c.stepWeight,0f..1f) { controller.configure(c.copy(stepWeight = it)) }
                                SliderSetting("Chord tone preference",c.chordWeight,0f..1f) { controller.configure(c.copy(chordWeight = it)) }
                                SliderSetting("Variation",c.variation,0f..1f) { controller.configure(c.copy(variation = it)) }
                                SliderSetting("Resolution",c.resolution,0f..1f) { controller.configure(c.copy(resolution = it)) }
                                Toggle("Chromatic passing tones",c.chromatic) { controller.configure(c.copy(chromatic = it)) }
                            }
                            3 -> {
                                Heading("Structure")
                                SliderSetting("Motif bars",c.motifBars.toDouble(),1f..8f) { controller.configure(c.copy(motifBars = it.roundToInt())) }
                                SliderSetting("Phrase bars",c.phraseBars.toDouble(),1f..8f) { controller.configure(c.copy(phraseBars = it.roundToInt())) }
                                SliderSetting("Phrases per period",c.periodPhrases.toDouble(),1f..4f) { controller.configure(c.copy(periodPhrases = it.roundToInt())) }
                                SliderSetting("Cell length (quarter notes)",c.cellBeats.toDouble(),1f..4f) { controller.configure(c.copy(cellBeats = it.roundToInt())) }
                                Choices { PhraseRelation.entries.forEach { Choice(it.name,c.relation == it) { controller.configure(c.copy(relation = it)) } } }
                                Choices { Development.entries.forEach { Choice(it.name,c.development == it) { controller.configure(c.copy(development = it)) } } }
                                Text("Seed ${c.seed}")
                                OutlinedButton(onClick = { controller.regenerate() }) { Text("New seed") }
                            }
                            4 -> InstrumentEditor(c) { controller.configure(it) }
                        }
                        if (state.preview.isNotEmpty()) {
                            Heading("Melody preview")
                            PianoRoll(state.preview)
                        }
                        Toggle("Show preset tools",advanced) { advanced = it }
                        if (advanced) {
                            Button(onClick = { name = ""; saveDialog = true }) { Text("Save custom preset") }
                            OutlinedButton(onClick = { controller.preset(presetName) }) { Text("Reset to selected preset") }
                            if (presetName in custom) {
                                OutlinedButton(onClick = { name = presetName; renameDialog = true }) { Text("Rename selected preset") }
                                OutlinedButton(onClick = { controller.deletePreset(presetName); presetName = "Ambient" }) { Text("Delete selected preset") }
                            }
                        }
                    }
                }
            }
        }
        if (renameDialog) AlertDialog(onDismissRequest = { renameDialog = false }, title = { Text("Rename preset") },
            text = { TextField(name,{ name = it },label = { Text("New name") }) },
            confirmButton = { TextButton(onClick = {
                val n = name.trim()
                if (n == presetName || (n.isNotEmpty() && n !in custom && n !in FactoryPresets.all)) {
                    controller.renamePreset(presetName,n); presetName = n; renameDialog = false
                }
            }) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renameDialog = false }) { Text("Cancel") } })
        if (saveDialog) AlertDialog(onDismissRequest = { saveDialog = false }, title = { Text("Save preset") },
            text = { TextField(name,{ name = it },label = { Text("Preset name") }) },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) { controller.savePreset(name); presetName = name.trim(); saveDialog = false } }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Cancel") } })
    }
}

@Composable private fun InstrumentEditor(c: GenerationConfig, change: (GenerationConfig)->Unit) {
    var voice by remember { mutableStateOf(Voice.Melody) }
    val i = c.instrument(voice)
    fun update(v: Instrument) = change(when(voice) {
        Voice.Melody -> c.copy(melody = v)
        Voice.Bass -> c.copy(bass = v)
        Voice.Harmony -> c.copy(harmony = v)
    })
    Heading("Instruments")
    val controller = Tunes.controller
    val player by controller.state.collectAsState()
    OutlinedButton(onClick = { controller.preview(i) }, enabled = player.status in listOf(PlayStatus.Stopped,PlayStatus.Playing,PlayStatus.Error)) { Text("Preview C4") }
    Choices { Voice.entries.forEach { Choice(it.name,voice == it) { voice = it } } }
    Choices {
        Wave.entries.forEach { Choice(it.name,i.sample == null && i.wave == it) { update(i.copy(wave = it,sample = null)) } }
        listOf("piano","marimba","psaltery").forEach { Choice(it,i.sample == it) { update(i.copy(sample = it)) } }
    }
    SliderSetting("Gain",i.gain,0f..1f) { update(i.copy(gain = it)) }
    SliderSetting("Pan",i.pan,-1f..1f) { update(i.copy(pan = it)) }
    SliderSetting("Octave shift",i.octave.toDouble(),-2f..2f) { update(i.copy(octave = it.roundToInt())) }
    SliderSetting("Low-pass Hz",i.cutoff,40f..20000f) { update(i.copy(cutoff = it)) }
    SliderSetting("Filter resonance",i.resonance,0.5f..8f) { update(i.copy(resonance = it)) }
    SliderSetting("Attack seconds",i.envelope.attack,0.001f..5f) { update(i.copy(envelope = i.envelope.copy(attack = it))) }
    SliderSetting("Decay seconds",i.envelope.decay,0.001f..5f) { update(i.copy(envelope = i.envelope.copy(decay = it))) }
    SliderSetting("Sustain",i.envelope.sustain,0f..1f) { update(i.copy(envelope = i.envelope.copy(sustain = it))) }
    SliderSetting("Release seconds",i.envelope.release,0.005f..5f) { update(i.copy(envelope = i.envelope.copy(release = it))) }
}
@Composable private fun PianoRoll(events: List<ScoreEvent>) {
    val notes = events.filter { it.voice == Voice.Melody }
    if (notes.isEmpty()) return
    val start = events.minOf { it.start }
    val end = events.maxOf { it.start+it.duration }.coerceAtLeast(start+1)
    val lo = notes.minOf { it.pitch }
    val hi = notes.maxOf { it.pitch }
    Canvas(Modifier.fillMaxWidth().height(140.dp).background(Color(0xFF17232E))) {
        val row = size.height/(hi-lo+1)
        notes.forEach {
            val x = (it.start-start).toFloat()/(end-start)*size.width
            val width = it.duration.toFloat()/(end-start)*size.width
            drawRect(Color(0xFF9CCBFF), Offset(x,(hi-it.pitch)*row), Size(width.coerceAtLeast(1f),(row-1).coerceAtLeast(1f)))
        }
    }
}
