package elliptic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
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
private fun number(v: Double): String {
    val rounded = (v*100).roundToInt()/100.0
    return if (rounded == rounded.toInt().toDouble()) rounded.toInt().toString() else rounded.toString()
}
@Composable private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer))
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Choices(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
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
@Composable private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
}
@Composable private fun AdvancedControls(label: String = "advanced controls", content: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    HorizontalDivider()
    TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "Hide $label ▴" else "Show $label ▾")
    }
    if (expanded) content()
}
@Composable private fun Heading(text: String) { Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }

@Composable private fun DurationChoices(label: String, values: List<WeightedDuration>, change: (List<WeightedDuration>)->Unit) {
    FieldLabel(label)
    val lengths = listOf("Whole" to 3840,"Dotted half" to 2880,"Half" to 1920,"Dotted quarter" to 1440,
        "Quarter" to 960,"Dotted eighth" to 720,"Quarter triplet" to 640,"Eighth" to 480,
        "Eighth triplet" to 320,"16th" to 240)
    Choices {
        lengths.forEach { (name,ticks) ->
            Choice(name,values.any { it.ticks == ticks }) {
                val next = if (values.any { it.ticks == ticks }) values.filter { it.ticks != ticks } else values + WeightedDuration(ticks)
                if (next.isNotEmpty()) change(next)
            }
        }
    }
}
@Composable private fun LayerRhythmEditor(r: LayerRhythm, change: (LayerRhythm)->Unit) {
    DurationChoices("Note lengths",r.durations) { change(r.copy(durations = it)) }
    DurationChoices("Rest lengths",r.restDurations) { change(r.copy(restDurations = it)) }
    SliderSetting("Rest probability",r.restChance,0f..1f) { change(r.copy(restChance = it)) }
    SliderSetting("Density",r.density,0f..1f) { change(r.copy(density = it)) }
    SliderSetting("Metric accent",r.accent,0f..1f) { change(r.copy(accent = it)) }
    SliderSetting("Syncopation",r.syncopation,0f..1f) { change(r.copy(syncopation = it)) }
}

private data class EditorSection(val title: String, val description: String, val symbol: String)
private val editors = listOf(
    EditorSection("Harmony", "Key, scale, chords and progressions", "♬"),
    EditorSection("Rhythm", "Tempo, meter, note lengths and swing", "◷"),
    EditorSection("Melody", "Contour, range, leaps and resolution", "♫"),
    EditorSection("Structure", "Cells, motifs, phrases and seed", "▤"),
    EditorSection("Instruments", "Sounds, drums, layers and effects", "≋")
)

private fun scaleLabelForSynth(t: SynthTimbre) = t.name.replace(Regex("([a-z])([A-Z])"), "$1 $2")

private fun scaleLabel(scale: Scale) = scale.name.replace(Regex("([a-z])([A-Z])"), "$1 $2")

@Composable private fun SectionCard(section: EditorSection, onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Text(section.symbol, Modifier.padding(10.dp), style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(section.title, style = MaterialTheme.typography.titleMedium)
                Text(section.description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun TunesApp() {
    val controller = remember { Tunes.controller }
    val state by controller.state.collectAsState()
    val custom by controller.presets.collectAsState()
    var page by remember { mutableStateOf(0) }
    var section by remember { mutableStateOf<Int?>(null) }
    var presetName by remember {
        mutableStateOf((FactoryPresets.all + custom).entries.firstOrNull { it.value == state.config }?.key ?: "Custom mix")
    }
    var renameTarget by remember { mutableStateOf("") }
    var saveDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var creditsDialog by remember { mutableStateOf(false) }
    val incoming by PresetFiles.pending.collectAsState()
    val fileError by PresetFiles.error.collectAsState()
    var importName by remember(incoming) { mutableStateOf(incoming?.name ?: "") }
    LaunchedEffect(page) { controller.showVisualization(page == 0) }
    DisposableEffect(Unit) { onDispose { controller.showVisualization(false) } }
    var name by remember { mutableStateOf("") }
    val c = state.config
    val displayConfig = if (state.status == PlayStatus.Stopped || state.status == PlayStatus.Error) c else state.activeConfig
    PlatformBackHandler(page != 0) {
        if (section != null) section = null else page = 0
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9CCBFF), secondary = Color(0xFFB5C9D9))) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeContentPadding()) {
                Text("Elliptic Tunes", Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleLarge)
                TabRow(selectedTabIndex = page) {
                    listOf("Player", "Playlist", "Playground").forEachIndexed { i, title ->
                        Tab(selected = page == i, onClick = { page = i; section = null }, text = { Text(title) })
                    }
                }
                val selected = section
                if (page == 2 && selected != null) {
                    TextButton(onClick = { section = null }, modifier = Modifier.padding(start = 8.dp)) {
                        Text("‹  All playground controls")
                    }
                }
                key(page, selected) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (page == 0) {
                            Heading(presetName)
                            Text("Live arrangement · ${NOTE_NAMES[displayConfig.tonic]} · ${scaleLabel(displayConfig.scale)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TrackView(state, displayConfig)
                            SliderSetting("Master volume", c.volume, 0f..1f) { controller.configure(c.copy(volume = it)) }
                            OutlinedButton(onClick = { controller.regenerate() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Generate new seed")
                            }
                            Text("Seed ${c.seed}", style = MaterialTheme.typography.bodySmall)
                        } else if (page == 1) {
                            Heading("Playlist")
                            Text("Tap a track to load its preset.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { name = ""; saveDialog = true }) { Text("Save current as preset") }
                            OutlinedButton(onClick = { PresetFiles.driver?.importFile() }) { Text("Import preset") }
                            TextButton(onClick = { creditsDialog = true }) { Text("Sound credits") }
                            (FactoryPresets.all.keys + custom.keys).forEach { p ->
                                if (p == custom.keys.firstOrNull()) Heading("Your presets")
                                Card(modifier = Modifier.fillMaxWidth(), onClick = {
                                    presetName = p; controller.preset(p)
                                }, colors = CardDefaults.cardColors(containerColor =
                                    if (presetName == p) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                        Text((if (presetName == p) "▶  " else "") + p, style = MaterialTheme.typography.titleMedium)
                                        Row {
                                            TextButton(onClick = {
                                                val config = FactoryPresets.all[p] ?: custom[p]
                                                if (config != null) PresetFiles.driver?.exportFile(p, PresetFiles.encode(p,config))
                                            }) { Text("Export") }
                                            if (p in custom) {
                                                TextButton(onClick = { renameTarget = p; name = p; renameDialog = true }) { Text("Rename") }
                                                TextButton(onClick = {
                                                    controller.deletePreset(p)
                                                    if (presetName == p) { presetName = "Ambient"; controller.preset("Ambient") }
                                                }) { Text("Delete") }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (selected == null) {
                            Heading("Theory Playground")
                            Text("Configure each layer and the musical rules.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(4,0,1,2,3).forEach { index -> SectionCard(editors[index]) { section = index } }
                        } else {
                            Heading(editors[selected].title)
                            Text(editors[selected].description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PlaygroundEditor(selected, c, state, controller)
                            if (selected == 2 && state.preview.isNotEmpty()) {
                                Heading("Melody preview")
                                PianoRoll(state.preview)
                            }
                        }
                        if (state.status == PlayStatus.Paused && c.copy(volume = state.activeConfig.volume) != state.activeConfig) {
                            Text("Changes will apply when playback resumes.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(when(state.status) {
                            PlayStatus.Playing -> "Playing"
                            PlayStatus.Paused -> "Paused"
                            PlayStatus.Loading -> "Loading"
                            else -> "Ready to play"
                        }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text("${NOTE_NAMES[displayConfig.tonic]} · ${scaleLabel(displayConfig.scale)} · bar ${state.bar+1}",
                            style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Button(onClick = { if (state.status == PlayStatus.Playing) controller.pause() else controller.play() },
                        enabled = state.status != PlayStatus.Loading) {
                        Text(when(state.status) { PlayStatus.Playing -> "Pause"; PlayStatus.Paused -> "Resume"; PlayStatus.Loading -> "Loading"; else -> "Play" })
                    }
                    if (state.status == PlayStatus.Playing || state.status == PlayStatus.Paused) {
                        TextButton(onClick = { controller.stop() }) { Text("Stop") }
                    }
                }
                state.error?.let { Text(it, Modifier.padding(8.dp), color = MaterialTheme.colorScheme.error) }
            }
        }
        incoming?.let { item ->
            val valid = importName.trim().isNotEmpty() && importName.trim() !in custom && importName.trim() !in FactoryPresets.all
            AlertDialog(onDismissRequest = { PresetFiles.clear() }, title = { Text("Import preset") },
                text = {
                    Column {
                        TextField(importName,{ importName = it.take(60) },label = { Text("Preset name") })
                        if (!valid) Text("Choose a unique name.")
                    }
                },
                confirmButton = { TextButton(enabled = valid, onClick = {
                    if (controller.importPreset(importName,item.config)) {
                        presetName = importName.trim(); PresetFiles.clear()
                    }
                }) { Text("Import") } },
                dismissButton = { TextButton(onClick = { PresetFiles.clear() }) { Text("Cancel") } })
        }
        if (fileError != null) AlertDialog(onDismissRequest = { PresetFiles.dismissError() },
            title = { Text("Preset file") }, text = { Text("Could not read or write this preset file.") },
            confirmButton = { TextButton(onClick = { PresetFiles.dismissError() }) { Text("Close") } })
                if (renameDialog) AlertDialog(onDismissRequest = { renameDialog = false }, title = { Text("Rename preset") },
            text = { TextField(name,{ name = it },label = { Text("New name") }) },
            confirmButton = { TextButton(onClick = {
                val n = name.trim()
                if (n == renameTarget || (n.isNotEmpty() && n !in custom && n !in FactoryPresets.all)) {
                    controller.renamePreset(renameTarget,n); if (presetName == renameTarget) presetName = n; renameDialog = false
                }
            }) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renameDialog = false }) { Text("Cancel") } })
        if (creditsDialog) {
            val links = LocalUriHandler.current
            AlertDialog(onDismissRequest = { creditsDialog = false }, title = { Text("Sound credits") },
                text = {
                    Column {
                        Text("Piano, marimba and bowed psaltery · Versilian Community Sample Library, CC0.")
                        TextButton(onClick = { links.openUri("https://versilian-studios.com/vcsl/") }) { Text("Versilian Studios") }
                        Text("Additional GM sounds · FluidR3 GM by Frank Wen and contributors, via MIDI.js Soundfonts. Samples were trimmed and converted to mono.")
                        TextButton(onClick = { links.openUri("https://github.com/gleitz/midi-js-soundfonts") }) { Text("MIDI.js Soundfonts") }
                        TextButton(onClick = { links.openUri("https://creativecommons.org/licenses/by/3.0/") }) { Text("CC BY 3.0 license") }
                    }
                }, confirmButton = { TextButton(onClick = { creditsDialog = false }) { Text("Close") } })
        }
        if (saveDialog) AlertDialog(onDismissRequest = { saveDialog = false }, title = { Text("Save preset") },
            text = { TextField(name,{ name = it },label = { Text("Preset name") }) },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) { controller.savePreset(name); presetName = name.trim(); saveDialog = false } }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Cancel") } })

    }
}

@Composable private fun PlaygroundEditor(section: Int, c: GenerationConfig, state: PlayerState, controller: PlaybackController) {
            when(section) {
                0 -> {
                    FieldLabel("Tonic")
                    Choices { NOTE_NAMES.forEachIndexed { i, s -> Choice(s,c.tonic == i) { controller.configure(c.copy(tonic = i)) } } }
                    FieldLabel("Scale")
                    Choices { Scale.entries.forEach { Choice(scaleLabel(it),c.scale == it) { controller.configure(c.copy(scale = it, progression = c.progression.filter { d -> d in it.intervals.indices }.ifEmpty { listOf(0) })) } } }
                    Heading("Progression")
                    Text(c.progression.joinToString(" – ") { degreeName(c,it) })
                    Choices {
                        c.scale.intervals.indices.forEach { d ->
                            Choice("+${degreeName(c,d)}",false) { controller.configure(c.copy(progression = c.progression + d)) }
                        }
                    }
                    OutlinedButton(onClick = { controller.configure(c.copy(progression = c.progression.dropLast(1))) }) { Text("Remove last chord") }
                    FieldLabel("Progression mode")
                    Choices {
                        Choice("Custom", !c.fixedChord && !c.randomHarmony) { controller.configure(c.copy(fixedChord = false,randomHarmony = false)) }
                        Choice("Fixed chord", c.fixedChord) { controller.configure(c.copy(fixedChord = true,randomHarmony = false)) }
                        Choice("Generated", c.randomHarmony && !c.fixedChord) { controller.configure(c.copy(fixedChord = false,randomHarmony = true)) }
                    }
                    FieldLabel("Accompaniment")
                    Choices { Texture.entries.forEach { Choice(it.name,c.texture == it) { controller.configure(c.copy(texture = it)) } } }
                    if (c.texture == Texture.Metered) {
                        Heading("Accompaniment rhythm")
                        LayerRhythmEditor(c.harmonyRhythm) { controller.configure(c.copy(harmonyRhythm = it)) }
                    }
                    if (c.bassPattern == BassPattern.Metered) {
                        Heading("Bass rhythm")
                        LayerRhythmEditor(c.bassRhythm) { controller.configure(c.copy(bassRhythm = it)) }
                    }
                    if (c.randomHarmony && !c.fixedChord) {
                        SliderSetting("Harmonic tension",c.harmonicTension,0f..1f) { controller.configure(c.copy(harmonicTension = it)) }
                        Text("Higher values favor non-tonic chords in generated progressions.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    FieldLabel("Chord size")
                        Choices {
                            listOf(3,4,5).forEach { Choice("$it notes",c.chordSize == it) { controller.configure(c.copy(chordSize = it)) } }
                    }
                    FieldLabel("Chord quality")
                    Choices { ChordQuality.entries.forEach { Choice(it.name,c.chordQuality == it) { controller.configure(c.copy(chordQuality = it)) } } }
                    SliderSetting("Harmonic tension",c.harmonicTension,0f..1f) { controller.configure(c.copy(harmonicTension = it)) }
                    AdvancedControls("voicing and accompaniment controls") {
                        Toggle("Smooth voice leading",c.smoothVoicing) { controller.configure(c.copy(smoothVoicing = it)) }
                    SliderSetting("Bars per chord",c.chordBars.toDouble(),1f..8f) { controller.configure(c.copy(chordBars = it.roundToInt())) }
                    Choices { BassPattern.entries.forEach { Choice("Bass: ${it.name}",c.bassPattern == it) { controller.configure(c.copy(bassPattern = it)) } } }
                    Choices { ArpPattern.entries.forEach { Choice("Arp: ${it.name}",c.arpPattern == it) { controller.configure(c.copy(arpPattern = it)) } } }
                    SliderSetting("Arpeggio step (ticks)",c.arpUnit.toDouble(),240f..1920f) {
                        val ticks = listOf(240,320,480,640,960,1920).minBy { n -> kotlin.math.abs(n-it) }
                        controller.configure(c.copy(arpUnit = ticks))
                    }
                    SliderSetting("Bass step (ticks)",c.bassUnit.toDouble(),480f..3840f) {
                        val ticks = listOf(480,960,1920,3840).minBy { n -> kotlin.math.abs(n-it) }
                        controller.configure(c.copy(bassUnit = ticks))
                    }
                    }
                    if (state.chords.isNotEmpty()) Text("Current phrase  " + state.chords.joinToString(" – ") { degreeName(state.activeConfig,it) })
                }
                1 -> {
                    SliderSetting("Tempo (BPM)",c.bpm.toDouble(),40f..240f) { controller.configure(c.copy(bpm = it.roundToInt())) }
                    FieldLabel("Time signature")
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
                    DurationChoices("Melody note lengths",c.durations) { controller.configure(c.copy(durations = it)) }
                    DurationChoices("Melody rest lengths",c.restDurations) { controller.configure(c.copy(restDurations = it)) }
                    Text("Shorter values may be used to close a bar when selected lengths cannot fit exactly.",
                        style = MaterialTheme.typography.bodySmall)
                    AdvancedControls("rhythm shaping") {
                        if (c.durations.size > 1) c.durations.forEachIndexed { index, d ->
                            SliderSetting("Length ${d.ticks} ticks weight",d.weight,0.1f..5f) { weight ->
                                controller.configure(c.copy(durations = c.durations.mapIndexed { n, x -> if (n == index) x.copy(weight = weight) else x }))
                            }
                    }
                    SliderSetting("Rest probability",c.restChance,0f..1f) { controller.configure(c.copy(restChance = it)) }
                    SliderSetting("Density",c.density,0f..1f) { controller.configure(c.copy(density = it)) }
                    SliderSetting("Metric accent",c.metricAccent,0f..1f) { controller.configure(c.copy(metricAccent = it)) }
                    Toggle("Tie melody across bars within phrases",c.crossBarTies) { controller.configure(c.copy(crossBarTies = it)) }
                    if (c.crossBarTies) SliderSetting("Tie probability",c.tieChance,0f..1f) { controller.configure(c.copy(tieChance = it)) }
                    SliderSetting("Syncopation",c.syncopation,0f..1f) { controller.configure(c.copy(syncopation = it)) }
                    SliderSetting("Swing",c.swing,0f..0.45f) { controller.configure(c.copy(swing = it)) }
                    SliderSetting("Articulation",c.gate,0.1f..1f) { controller.configure(c.copy(gate = it)) }
                    }
                }
                2 -> {
                    FieldLabel("Melodic contour")
                    Choices { Contour.entries.forEach { Choice(it.name,c.contour == it) { controller.configure(c.copy(contour = it)) } } }
                    SliderSetting("Lowest octave",c.lowOctave.toDouble(),1f..6f) { controller.configure(c.copy(lowOctave = it.roundToInt())) }
                    SliderSetting("Highest octave",c.highOctave.toDouble(),1f..7f) { controller.configure(c.copy(highOctave = it.roundToInt())) }
                    SliderSetting("Phrase resolution",c.resolution,0f..1f) { controller.configure(c.copy(resolution = it)) }
                    Text("Higher values favor the tonic near phrase endings.", style = MaterialTheme.typography.bodySmall)
                    AdvancedControls("melody shaping") {
                        SliderSetting("Maximum leap (semitones)",c.maxLeap.toDouble(),1f..12f) { controller.configure(c.copy(maxLeap = it.roundToInt())) }
                        SliderSetting("Step preference",c.stepWeight,0f..1f) { controller.configure(c.copy(stepWeight = it)) }
                        SliderSetting("Chord tone preference",c.chordWeight,0f..1f) { controller.configure(c.copy(chordWeight = it)) }
                        SliderSetting("Variation",c.variation,0f..1f) { controller.configure(c.copy(variation = it)) }
                        Toggle("Chromatic passing tones",c.chromatic) { controller.configure(c.copy(chromatic = it)) }
                        Toggle("Pentatonic melody",c.pentatonicMelody) { controller.configure(c.copy(pentatonicMelody = it)) }
                        SliderSetting("Ornament probability",c.ornamentChance,0f..1f) { controller.configure(c.copy(ornamentChance = it)) }
                        Toggle("Shakuhachi responses",c.fluteResponses) { controller.configure(c.copy(fluteResponses = it)) }
                    }
                }
                3 -> {
                    SliderSetting("Motif bars",c.motifBars.toDouble(),1f..8f) { controller.configure(c.copy(motifBars = it.roundToInt())) }
                    SliderSetting("Phrase bars",c.phraseBars.toDouble(),1f..8f) { controller.configure(c.copy(phraseBars = it.roundToInt())) }
                    SliderSetting("Phrases per period",c.periodPhrases.toDouble(),1f..4f) { controller.configure(c.copy(periodPhrases = it.roundToInt())) }
                    SliderSetting("Cell length (quarter notes)",c.cellBeats.toDouble(),1f..4f) { controller.configure(c.copy(cellBeats = it.roundToInt())) }
                    FieldLabel("Phrase relationship")
                    Choices { PhraseRelation.entries.forEach { Choice(it.name,c.relation == it) { controller.configure(c.copy(relation = it)) } } }
                    FieldLabel("Motif development")
                    Choices { Development.entries.forEach { Choice(it.name,c.development == it) { controller.configure(c.copy(development = it)) } } }
                    Text("Seed ${c.seed}")
                    OutlinedButton(onClick = { controller.regenerate() }) { Text("New seed") }
                }
                4 -> InstrumentEditor(c) { controller.configure(it) }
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
    val controller = Tunes.controller
    val player by controller.state.collectAsState()
    var drumsSelected by remember { mutableStateOf(false) }
    var drumPart by remember { mutableStateOf(Drum.Clap) }
    Heading("Layer mixer")
    Choices {
        Voice.entries.forEach { Choice(it.name,!drumsSelected && voice == it) { voice = it; drumsSelected = false } }
        Choice("Drums",drumsSelected) { drumsSelected = true }
    }
    if (drumsSelected) {
        Toggle("Drums enabled", c.drumsEnabled) { change(c.copy(drumsEnabled = it)) }
        FieldLabel("Drum groove")
        Choices { DrumGroove.entries.forEach {
            Choice(it.name,c.drumGroove == it) { controller.configure(c.copy(drumGroove = it)) }
        } }
        if (c.drumGroove != DrumGroove.Off) {
            SliderSetting("Drum level",c.drumLevel,0f..1f) { controller.configure(c.copy(drumLevel = it)) }
            SliderSetting("Percussion brightness",c.drumTone,0f..1f) { controller.configure(c.copy(drumTone = it)) }
            FieldLabel("Solo percussion")
            Choices {
                Choice("All",c.soloDrum == null) { controller.configure(c.copy(soloDrum = null)) }
                Drum.entries.forEach { d ->
                    Choice(d.name,c.soloDrum == d) { controller.configure(c.copy(soloDrum = d)) }
                }
            }
            AdvancedControls("individual drum levels") {
                Drum.entries.forEach { d ->
                    SliderSetting(d.name,c.drumLevels[d] ?: 1.0,0f..1f) {
                        controller.configure(c.copy(drumLevels = c.drumLevels + (d to it)))
                    }
                }
            }
            if (c.drumGroove == DrumGroove.ChillHop) {
                SliderSetting("Drum variation",c.drumVariation,0f..1f) { controller.configure(c.copy(drumVariation = it)) }
            }
            SliderSetting("Drum reverb",c.drumEffects.reverb,0f..1f) {
                controller.configure(c.copy(drumEffects = c.drumEffects.copy(reverb = it)))
            }
            SliderSetting("Drum echo",c.drumEffects.echo,0f..1f) {
                controller.configure(c.copy(drumEffects = c.drumEffects.copy(echo = it)))
            }
            if (c.drumEffects.echo > 0) {
                SliderSetting("Drum echo time (ms)",c.drumEffects.delayMs,40f..1500f) {
                    controller.configure(c.copy(drumEffects = c.drumEffects.copy(delayMs = it)))
                }
                SliderSetting("Drum echo feedback",c.drumEffects.feedback,0f..0.85f) {
                    controller.configure(c.copy(drumEffects = c.drumEffects.copy(feedback = it)))
                }
            }
            if (c.drumEffects.reverb > 0) SliderSetting("Drum room size",c.drumEffects.room,0f..1f) {
                controller.configure(c.copy(drumEffects = c.drumEffects.copy(room = it)))
            }
        }
        Heading("Percussion effects")
        Text("Choose a sound to edit its effects before the drum mix bus.")
        Choices { Drum.entries.forEach { d -> Choice(d.name,drumPart == d) { drumPart = d } } }
        val fx = c.drumPartEffects[drumPart] ?: Effects()
        fun updatePart(value: Effects) = change(c.copy(drumPartEffects = c.drumPartEffects + (drumPart to value)))
        EffectsEditor(fx, ::updatePart)
        return
    }
    Toggle("${voice.name} enabled", voice in c.enabledLayers) { enabled ->
        change(c.copy(enabledLayers = if (enabled) c.enabledLayers + voice else c.enabledLayers - voice))
    }
    FieldLabel("Sound source")
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }) {
            Text((InstrumentCatalog.find(i.sample)?.label ?: "Synth · ${scaleLabelForSynth(i.timbre)}") + "  ▾")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            Text("Synth engines", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            SynthTimbre.entries.forEach { timbre ->
                DropdownMenuItem(text = { Text(scaleLabelForSynth(timbre)) }, onClick = {
                    update(i.copy(sample = null, timbre = timbre)); menu = false
                })
            }
            Text("Sampled instruments", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            InstrumentCatalog.patches.forEach { patch ->
                DropdownMenuItem(text = { Text(patch.label + (patch.program?.let { " · GM " + (it+1) } ?: "")) },
                    onClick = { update(InstrumentCatalog.instrument(patch,i)); menu = false })
            }
        }
    }
    if (i.sample == null && i.timbre == SynthTimbre.ElectricPiano) {
        Text("Electric Piano uses a synthesized tone. Sampled pianos are available in the same menu.",
            style = MaterialTheme.typography.bodySmall)
    }
    if (i.sample == null && i.timbre == SynthTimbre.Basic) {
        FieldLabel("Waveform")
        Choices { Wave.entries.forEach { Choice(it.name,i.wave == it) { update(i.copy(wave = it)) } } }
    }
    if (i.sample == null && i.timbre in listOf(SynthTimbre.Supersaw,SynthTimbre.Pluck,SynthTimbre.CloudPad)) {
        SliderSetting("Brightness",i.harmonicContent,0f..1f) { update(i.copy(harmonicContent = it)) }
    }
    if (i.sample == null && i.timbre == SynthTimbre.WarmBass) {
        SliderSetting("Bass harmonics",i.harmonicContent,0f..1f) { update(i.copy(harmonicContent = it)) }
    }
    OutlinedButton(onClick = { controller.preview(i) }, enabled = player.status in listOf(PlayStatus.Stopped,PlayStatus.Playing,PlayStatus.Error)) {
        Text("Preview sound · C4")
    }
    SliderSetting("Gain",i.gain,0f..1f) { update(i.copy(gain = it)) }
    Heading("Layer effects")
    Text("Effects apply to the selected musical layer.", style = MaterialTheme.typography.bodySmall)
    SliderSetting("Echo mix",i.effects.echo,0f..1f) { update(i.copy(effects = i.effects.copy(echo = it))) }
    if (i.effects.echo > 0) {
        SliderSetting("Echo time (ms)",i.effects.delayMs,40f..1500f) { update(i.copy(effects = i.effects.copy(delayMs = it))) }
        SliderSetting("Echo feedback",i.effects.feedback,0f..0.85f) { update(i.copy(effects = i.effects.copy(feedback = it))) }
    }
    SliderSetting("Reverb mix",i.effects.reverb,0f..1f) { update(i.copy(effects = i.effects.copy(reverb = it))) }
    if (i.effects.reverb > 0) {
        SliderSetting("Room size",i.effects.room,0f..1f) { update(i.copy(effects = i.effects.copy(room = it))) }
    }
    Heading("Master lo-fi effects")
    SliderSetting("Warmth",c.loFi.warmth,0f..1f) { change(c.copy(loFi = c.loFi.copy(warmth = it))) }
    SliderSetting("Noise",c.loFi.noise,0f..1f) { change(c.copy(loFi = c.loFi.copy(noise = it))) }
    SliderSetting("Flutter",c.loFi.flutter,0f..1f) { change(c.copy(loFi = c.loFi.copy(flutter = it))) }
    AdvancedControls("sound shaping") {
        SliderSetting("Pan",i.pan,-1f..1f) { update(i.copy(pan = it)) }
        SliderSetting("Octave shift",i.octave.toDouble(),-2f..2f) { update(i.copy(octave = it.roundToInt())) }
        SliderSetting("Low-pass Hz",i.cutoff,40f..20000f) { update(i.copy(cutoff = it)) }
        SliderSetting("Filter resonance",i.resonance,0.5f..8f) { update(i.copy(resonance = it)) }
        SliderSetting("Attack seconds",i.envelope.attack,0.001f..5f) { update(i.copy(envelope = i.envelope.copy(attack = it))) }
        SliderSetting("Decay seconds",i.envelope.decay,0.001f..5f) { update(i.copy(envelope = i.envelope.copy(decay = it))) }
        SliderSetting("Sustain",i.envelope.sustain,0f..1f) { update(i.copy(envelope = i.envelope.copy(sustain = it))) }
        SliderSetting("Release seconds",i.envelope.release,0.005f..5f) { update(i.copy(envelope = i.envelope.copy(release = it))) }
    }
}
@Composable private fun EffectsEditor(fx: Effects, change: (Effects) -> Unit) {
    SliderSetting("Echo mix",fx.echo,0f..1f) { change(fx.copy(echo = it)) }
    if (fx.echo > 0) {
        SliderSetting("Echo time (ms)",fx.delayMs,40f..1500f) { change(fx.copy(delayMs = it)) }
        SliderSetting("Echo feedback",fx.feedback,0f..0.85f) { change(fx.copy(feedback = it)) }
    }
    SliderSetting("Reverb mix",fx.reverb,0f..1f) { change(fx.copy(reverb = it)) }
    if (fx.reverb > 0) SliderSetting("Room size",fx.room,0f..1f) { change(fx.copy(room = it)) }
}

@Composable private fun TrackView(state: PlayerState, config: GenerationConfig) {
    val lanes = listOf("Melody", "Bass", "Harmony", "Drums")
    val colors = listOf(Color(0xFF9CCBFF), Color(0xFF72D6B0), Color(0xFFC6A5F5), Color(0xFFFFB86C))
    val bar = config.meter.ticks.toDouble()
    val span = bar*3
    val start = state.playTick-span*0.25
    Column(Modifier.fillMaxWidth().fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lanes.forEachIndexed { lane, label ->
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors[lane])
            Canvas(Modifier.fillMaxWidth().height(76.dp).background(Color(0xFF17232E))) {
                val width = size.width
                val firstBar = kotlin.math.floor(start/bar).toLong()
                for (n in firstBar..firstBar+4) {
                    val x = ((n*bar-start)/span*width).toFloat()
                    drawLine(Color(0xFF364452), Offset(x,0f), Offset(x,size.height), 1f)
                }
                state.liveEvents.forEach { e ->
                    val belongs = if (lane == 3) e.drum != null else e.drum == null && e.voice.ordinal == lane
                    if (belongs && e.start+e.duration > start && e.start < start+span) {
                        val x = ((e.start-start)/span*width).toFloat().coerceAtLeast(0f)
                        val endX = ((e.start+e.duration-start)/span*width).toFloat().coerceAtMost(width)
                        val rows = if (lane == 3) Drum.entries.size else 36
                        val row = size.height/rows
                        val pitch = when (lane) {
                            0 -> e.pitch-48
                            1 -> e.pitch-24
                            2 -> e.pitch-42
                            else -> e.drum!!.ordinal
                        }.coerceIn(0,rows-1)
                        val y = if (lane == 3) pitch*row else (rows-1-pitch)*row
                        drawRect(colors[lane].copy(alpha = (0.45+0.55*e.velocity).toFloat().coerceIn(0f,1f)),
                            Offset(x,y), Size((endX-x).coerceAtLeast(1f),row.coerceAtLeast(1f)))
                    }
                }
                drawLine(Color.White, Offset(width*0.25f,0f), Offset(width*0.25f,size.height), 2f)
            }
        }
    }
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
