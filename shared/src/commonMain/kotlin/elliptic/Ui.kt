package elliptic

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(0.43f).padding(end = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(number(value), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value.toFloat().coerceIn(range), onValueChange = { onChange(it.toDouble()) },
            valueRange = range, modifier = Modifier.weight(0.57f).semantics { contentDescription = label })
    }
}

/** A lightweight guide connects dependent controls to the setting immediately above. */
@Composable private fun SubControls(content: @Composable ColumnScope.() -> Unit) {
    val guide = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth().drawBehind {
        drawLine(guide, Offset(1.dp.toPx(), 3.dp.toPx()), Offset(1.dp.toPx(), size.height-3.dp.toPx()), 1.dp.toPx())
    }.padding(start = 10.dp), content = content)
}
@Composable private fun Toggle(label: String, value: Boolean, enabled: Boolean = true, onChange: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label); Switch(value, onChange, enabled = enabled)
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
    EditorSection("Evolution", "Long-term sound changes and permissions", "↗"),
    EditorSection("Tracks", "Add and arrange independent musical parts", "≡"),
    EditorSection("Mix", "Shape stereo space, delay and room depth", "◈"),
    EditorSection("Sound library", "Download and manage optional sounds", "♫")
)

private fun scaleLabelForSynth(t: SynthTimbre) = t.name.replace(Regex("([a-z])([A-Z])"), "$1 $2")

private fun scaleLabel(scale: Scale) = scale.name.replace(Regex("([a-z])([A-Z])"), "$1 $2")

private fun musicBrief(config: GenerationConfig) =
    "${NOTE_NAMES[config.tonic]} · ${scaleLabel(config.scale)} · ${config.bpm} BPM"

private enum class Glyph { Play, Pause, Stop, Dice, Next, More, Music, Shuffle, Volume, Plus, Import, Export, Edit, Delete, Active }

@Composable private fun BrandMark() {
    Canvas(Modifier.size(40.dp).clip(MaterialTheme.shapes.medium)
        .background(AppColors.iconBackground)
        .semantics { contentDescription = "Elliptic Tunes" }) {
        val scale = size.minDimension / 76f
        fun position(p: Offset) = Offset(
            size.width / 2 + (p.x - 54f) * scale,
            size.height / 2 + (p.y - 54f) * scale)
        LogoArtwork.strokes.forEach { stroke ->
            drawLine(stroke.color, position(stroke.start), position(stroke.end),
                LogoArtwork.strokeWidth * scale, cap = StrokeCap.Round)
        }
    }
}

@Composable private fun Symbol(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp).semantics { contentDescription = glyph.name }) {
        val u = size.minDimension/24f
        fun point(x: Float, y: Float) = Offset(x*u,y*u)
        fun line(x: Float,y: Float,a: Float,b: Float) = drawLine(tint,point(x,y),point(a,b),2*u,
            cap = androidx.compose.ui.graphics.StrokeCap.Round)
        fun polygon(vararg coords: Float) {
            val path = Path().apply {
                moveTo(coords[0]*u,coords[1]*u)
                for (n in 2 until coords.size step 2) lineTo(coords[n]*u,coords[n+1]*u)
                close()
            }
            drawPath(path,tint)
        }
        when (glyph) {
            Glyph.Play -> polygon(7f,4f,20f,12f,7f,20f)
            Glyph.Pause -> { line(8f,5f,8f,19f); line(16f,5f,16f,19f) }
            Glyph.Stop -> polygon(5f,5f,19f,5f,19f,19f,5f,19f)
            Glyph.Dice -> {
                drawRoundRect(tint,point(4f,4f),Size(16*u,16*u),CornerRadius(3*u),style = Stroke(2*u))
                for ((x,y) in listOf(8f to 8f,16f to 8f,12f to 12f,8f to 16f,16f to 16f))
                    drawCircle(tint,1.5f*u,point(x,y))
            }
            Glyph.Next -> { polygon(4f,5f,16f,12f,4f,19f); line(19f,5f,19f,19f) }
            Glyph.More -> for (x in listOf(5f,12f,19f)) drawCircle(tint,1.7f*u,point(x,12f))
            Glyph.Music -> { line(9f,17f,9f,5f); line(9f,5f,19f,3f); line(19f,3f,19f,15f)
                drawCircle(tint,3f*u,point(6f,18f)); drawCircle(tint,3f*u,point(16f,16f)) }
            Glyph.Shuffle -> { line(3f,6f,8f,6f); line(8f,6f,16f,18f); line(16f,18f,21f,18f)
                line(3f,18f,8f,18f); line(8f,18f,11f,13f); line(14f,9f,16f,6f); line(16f,6f,21f,6f)
                line(18f,3f,21f,6f); line(18f,15f,21f,18f) }
            Glyph.Volume -> { polygon(3f,9f,7f,9f,12f,5f,12f,19f,7f,15f,3f,15f)
                line(16f,8f,19f,12f); line(19f,12f,16f,16f) }
            Glyph.Plus -> { line(12f,4f,12f,20f); line(4f,12f,20f,12f) }
            Glyph.Import, Glyph.Export -> {
                val a = if (glyph == Glyph.Import) 16f else 4f
                line(12f,4f,12f,16f); line(7f,a + if (glyph == Glyph.Import) -5f else 5f,12f,a)
                line(17f,a + if (glyph == Glyph.Import) -5f else 5f,12f,a)
                line(4f,18f,4f,21f); line(4f,21f,20f,21f); line(20f,21f,20f,18f)
            }
            Glyph.Edit -> { line(5f,19f,7f,13f); line(7f,13f,17f,3f); line(17f,3f,21f,7f)
                line(21f,7f,11f,17f); line(11f,17f,5f,19f) }
            Glyph.Delete -> { line(4f,6f,20f,6f); line(7f,9f,8f,20f); line(8f,20f,16f,20f)
                line(16f,20f,17f,9f); line(9f,3f,15f,3f) }
            Glyph.Active -> for ((x,h) in listOf(5f to 7f,10f to 14f,15f to 10f,20f to 5f))
                line(x,12f-h/2,x,12f+h/2)
        }
    }
}

@Composable private fun ActionIcon(glyph: Glyph, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Symbol(glyph, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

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
    var selectedTrack by remember { mutableStateOf<String?>(null) }
    val playgroundScroll = key(page,section) { rememberScrollState() }
    val trackDetailScroll = key(selectedTrack) { rememberScrollState() }
    var presetName by remember {
        val customName = custom.entries.firstOrNull { it.value == state.config }?.key
        val factoryName = FactoryPresets.all.entries.firstOrNull {
            it.value.copy(seed = state.config.seed) == state.config
        }?.key
        mutableStateOf(customName ?: factoryName ?: "Custom mix")
    }
    var renameTarget by remember { mutableStateOf("") }
    var saveDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var creditsDialog by remember { mutableStateOf(false) }
    var updatesDialog by remember { mutableStateOf(false) }
    val updateStatus by Updates.status.collectAsState()
    var dismissedUpdate by remember { mutableStateOf<String?>(null) }
    val incoming by PresetFiles.pending.collectAsState()
    val fileError by PresetFiles.error.collectAsState()
    var importName by remember(incoming) { mutableStateOf(incoming?.name ?: "") }
    LaunchedEffect(page, section) { controller.showVisualization(page == 0 || (page == 2 && section == 7)) }
    DisposableEffect(Unit) { onDispose { controller.showVisualization(false) } }
    var name by remember { mutableStateOf("") }
    val packs by SoundPacks.status.collectAsState()
    LaunchedEffect(Unit) { SoundPacks.refresh() }
    val c = state.config
    val displayConfig = if (state.status == PlayStatus.Stopped || state.status == PlayStatus.Error) c else state.activeConfig
    PlatformBackHandler(page != 0) {
        if (page == 2 && section == 5 && selectedTrack != null) selectedTrack = null
        else if (section != null) { section = null; selectedTrack = null } else page = 0
    }
    MaterialTheme(colorScheme = AppColors.materialScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeContentPadding()) {
                val availableUpdate = updateStatus.available
                if (availableUpdate != null && availableUpdate != dismissedUpdate) {
                    UpdateNotice(availableUpdate, { updatesDialog = true }, { dismissedUpdate = availableUpdate })
                }
                TabRow(selectedTabIndex = page) {
                    listOf("Player", "Playlist", "Playground").forEachIndexed { i, title ->
                        Tab(selected = page == i, onClick = { page = i; section = null; selectedTrack = null }, text = { Text(title) })
                    }
                }
                val selected = section
                if (page == 2 && selected != null) {
                    TextButton(onClick = {
                        if (selected == 5 && selectedTrack != null) selectedTrack = null
                        else { section = null; selectedTrack = null }
                    }, modifier = Modifier.padding(start = 8.dp)) {
                        Text(if (selected == 5 && selectedTrack != null) "‹  All tracks" else "‹  All playground controls")
                    }
                }
                key(page, selected) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(
                        if (page == 2 && selected == 5 && selectedTrack != null) trackDetailScroll else playgroundScroll
                    ).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (page == 1) 4.dp else 12.dp)) {
                        if (page == 0) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(presetName,Modifier.weight(1f),style = MaterialTheme.typography.headlineMedium,
                                    maxLines = 1,overflow = TextOverflow.Ellipsis)
                                Column(Modifier.widthIn(max = 140.dp), horizontalAlignment = Alignment.End) {
                                    Text("${NOTE_NAMES[displayConfig.tonic]} · ${scaleLabel(displayConfig.scale)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${displayConfig.bpm} BPM", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            PlayerArrangement(state, displayConfig,controller)
                            EvolutionIndicator(state,displayConfig, { page = 2; section = 4 }, { controller.requestEvolution() })
                            TrackView(state, displayConfig) { page = 2; section = 5 }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Symbol(Glyph.Volume, MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        StereoMeter(state.meter, Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(10.dp))
                                        Slider(value = c.volume.toFloat(), onValueChange = { controller.configure(c.copy(volume = it.toDouble())) },
                                            colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
                                    }
                                    MeterScale(Modifier.padding(horizontal = 12.dp))
                                }
                                Text("${(c.volume*100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ActionIcon(Glyph.Shuffle, "Generate new seed") { controller.regenerate() }
                                Text("New seed", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.weight(1f))
                                Text("#${c.seed}", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else if (page == 1) {
                            var libraryMenu by remember { mutableStateOf(false) }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Playlist", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                                ActionIcon(Glyph.Plus, "Save current preset") { name = ""; saveDialog = true }
                                Box {
                                    ActionIcon(Glyph.More, "Playlist actions") { libraryMenu = true }
                                    DropdownMenu(libraryMenu, { libraryMenu = false }) {
                                        DropdownMenuItem(text = { Text("Import preset") }, onClick = {
                                            libraryMenu = false; PresetFiles.driver?.importFile()
                                        })
                                        DropdownMenuItem(text = { Text("Check for updates") }, onClick = {
                                            libraryMenu = false; updatesDialog = true; Updates.check()
                                        })
                                        DropdownMenuItem(text = { Text("Sound credits") }, onClick = {
                                            libraryMenu = false; creditsDialog = true
                                        })
                                    }
                                }
                            }
                            (FactoryPresets.all.keys + custom.keys).forEach { p ->
                                if (p == FactoryPresets.all.keys.firstOrNull { FactoryPresets.isLegacy(it) }) {
                                    Text("LEGACY FACTORY PRESETS",style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (p == custom.keys.firstOrNull()) {
                                    Text("YOUR PRESETS", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                var actions by remember(p) { mutableStateOf(false) }
                                val active = presetName == p
                                Surface(modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
                                    color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                                        else MaterialTheme.colorScheme.surface) {
                                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Row(Modifier.weight(1f).fillMaxHeight().clickable {
                                            presetName = p; controller.preset(p)
                                        }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Symbol(if (active) Glyph.Active else Glyph.Music,
                                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(if (FactoryPresets.isLegacy(p)) p.removeSuffix(" (Legacy)") + " · Legacy" else p,
                                                style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                        }
                                        Box {
                                            ActionIcon(Glyph.More, "Actions for $p") { actions = true }
                                            DropdownMenu(actions, { actions = false }) {
                                                DropdownMenuItem(text = { Text("Export") }, leadingIcon = {
                                                    Symbol(Glyph.Export, MaterialTheme.colorScheme.onSurfaceVariant)
                                                }, onClick = {
                                                    actions = false
                                                    val config = FactoryPresets.all[p] ?: custom[p]
                                                    if (config != null) PresetFiles.driver?.exportFile(p, PresetFiles.encode(p,config))
                                                })
                                                if (p in custom) {
                                                    DropdownMenuItem(text = { Text("Rename") }, onClick = {
                                                        actions = false; renameTarget = p; name = p; renameDialog = true
                                                    })
                                                    DropdownMenuItem(text = { Text("Delete") }, onClick = {
                                                        actions = false; controller.deletePreset(p)
                                                        if (active) { presetName = "Ambient"; controller.preset("Ambient") }
                                                    })
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (selected == null) {
                            Heading("Theory Playground")
                            Text("Configure each layer and the musical rules.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(5,6,7,0,1,2,3,4).forEach { index -> SectionCard(editors[index]) { section = index } }
                        } else {
                            if (selected != 5 || selectedTrack == null) {
                                Heading(editors[selected].title)
                                Text(editors[selected].description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            PlaygroundEditor(selected, c, state, controller, selectedTrack) { selectedTrack = it }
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
                Row(Modifier.fillMaxWidth().clickable(
                    onClickLabel = "Open player", onClick = { page = 0; section = null; selectedTrack = null }
                ).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrandMark()
                    Column(Modifier.weight(1f)) {
                        Text(presetName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(musicBrief(displayConfig), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (state.status == PlayStatus.Playing || state.status == PlayStatus.Paused) {
                        ActionIcon(Glyph.Stop, "Stop") { controller.stop() }
                    }
                    FilledIconButton(onClick = {
                        if (state.status == PlayStatus.Playing) controller.pause() else controller.play()
                    }, enabled = state.status != PlayStatus.Loading) {
                        if (state.status == PlayStatus.Loading) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary)
                        } else Symbol(if (state.status == PlayStatus.Playing) Glyph.Pause else Glyph.Play,
                            MaterialTheme.colorScheme.onPrimary)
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
        if (state.missingPacks.isNotEmpty()) AlertDialog(
            onDismissRequest = { controller.dismissPacks() },
            title = { Text("Sound pack required") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Download the required sounds before continuing.")
                    state.missingPacks.forEach { id ->
                        PackCatalog.find(id)?.let { spec ->
                            Text("${spec.title} · ${spec.bytes/1024} KB")
                            if (id in packs.installed) Text("Installed",color = MaterialTheme.colorScheme.secondary)
                            else if (packs.busy == id) LinearProgressIndicator(progress = {
                                (packs.receivedBytes.toFloat()/spec.bytes).coerceIn(0f,1f)
                            },modifier = Modifier.fillMaxWidth())
                            else Button(onClick = { SoundPacks.download(id) }, enabled = packs.busy == null) {
                                Text(if (packs.busy == id) "Downloading…" else "Download")
                            }
                        }
                    }
                    packs.message?.let { Text(it,style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { controller.completePacks() },
                enabled = state.missingPacks.all { it in packs.installed }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { controller.dismissPacks() }) { Text("Cancel") } })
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
        if (updatesDialog) {
            val update by Updates.status.collectAsState()
            AlertDialog(onDismissRequest = { updatesDialog = false }, title = { Text("App updates") },
                text = { Text(update.message) },
                confirmButton = {
                    if (update.available != null) TextButton(onClick = { Updates.install() },enabled = !update.busy) {
                        Text("Get update")
                    } else TextButton(onClick = { Updates.check() },enabled = !update.busy) { Text("Check again") }
                }, dismissButton = { TextButton(onClick = { updatesDialog = false }) { Text("Close") } })
        }
        if (creditsDialog) {
            val links = LocalUriHandler.current
            AlertDialog(onDismissRequest = { creditsDialog = false }, title = { Text("Sound credits") },
                text = {
                    Column {
                        Text("Acoustic break · EatMe, 108 bpm breakbeat. Trimmed, resampled and sliced during playback.")
                        TextButton(onClick = { links.openUri("https://archive.org/details/108_bpm_breakbeat_to_use") }) { Text("Break recording source") }
                        TextButton(onClick = { links.openUri("https://creativecommons.org/publicdomain/zero/1.0/") }) { Text("CC0 1.0 license") }
                        Text("Atmospheric Voices · Wilkins, Seetharaman, Wahl and Pardo, VocalSet (ISMIR 2018). Selected vowels were trimmed, tuned and converted to mono PCM.")
                        TextButton(onClick = { links.openUri("https://zenodo.org/records/1442513") }) { Text("VocalSet source") }
                        TextButton(onClick = { links.openUri("https://creativecommons.org/licenses/by/4.0/") }) { Text("CC BY 4.0 license") }
                        Text("Wordless vocal samples · Karoryfer Samples, Legato Vocal Tutorial, CC0.")
                        TextButton(onClick = { links.openUri("https://github.com/sfzinstruments/legato_vocal_tutorial") }) { Text("Vocal sample source") }
                        Text("Piano, marimba, bowed psaltery, digital keys, bells and drum recordings · Versilian Community Sample Library, CC0.")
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

@Composable private fun PlaygroundEditor(section: Int, c: GenerationConfig, state: PlayerState, controller: PlaybackController,
    selectedTrack: String?, selectTrack: (String?) -> Unit) {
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
                        SubControls {
                            Text("Higher values favor non-tonic chords in generated progressions.",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
                        SubControls {
                            Text("Beat grouping", style = MaterialTheme.typography.labelMedium)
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
                    }
                    DurationChoices("Melody note lengths",c.durations) { controller.configure(c.copy(durations = it)) }
                    DurationChoices("Melody rest lengths",c.restDurations) { controller.configure(c.copy(restDurations = it)) }
                    Text("Shorter values may be used to close a bar when selected lengths cannot fit exactly.",
                        style = MaterialTheme.typography.bodySmall)
                    AdvancedControls("rhythm shaping") {
                        if (c.durations.size > 1) SubControls {
                            c.durations.forEachIndexed { index, d ->
                                SliderSetting("Length ${d.ticks} ticks weight",d.weight,0.1f..5f) { weight ->
                                    controller.configure(c.copy(durations = c.durations.mapIndexed { n, x -> if (n == index) x.copy(weight = weight) else x }))
                                }
                            }
                        }
                    }
                    SliderSetting("Rest probability",c.restChance,0f..1f) { controller.configure(c.copy(restChance = it)) }
                    SliderSetting("Density",c.density,0f..1f) { controller.configure(c.copy(density = it)) }
                    SliderSetting("Metric accent",c.metricAccent,0f..1f) { controller.configure(c.copy(metricAccent = it)) }
                    Toggle("Tie melody across bars within phrases",c.crossBarTies) { controller.configure(c.copy(crossBarTies = it)) }
                    if (c.crossBarTies) SubControls {
                        SliderSetting("Tie probability",c.tieChance,0f..1f) { controller.configure(c.copy(tieChance = it)) }
                    }
                    SliderSetting("Syncopation",c.syncopation,0f..1f) { controller.configure(c.copy(syncopation = it)) }
                    SliderSetting("Swing",c.swing,0f..0.45f) { controller.configure(c.copy(swing = it)) }
                    SliderSetting("Articulation",c.gate,0.1f..1f) { controller.configure(c.copy(gate = it)) }
                }
                2 -> {
                    FieldLabel("Melody engine")
                    Choices { MelodyEngine.entries.forEach { Choice(it.name,c.melodyEngine == it) {
                        controller.configure(c.copy(melodyEngine = it))
                    } } }
                    SubControls {
                        Text(when (c.melodyEngine) {
                            MelodyEngine.Legacy -> "Uses the original note and theme selection."
                            MelodyEngine.Phrase -> "Develops recurring motifs across phrases."
                        },style = MaterialTheme.typography.bodySmall)
                        if (c.melodyEngine == MelodyEngine.Phrase) {
                            SliderSetting("Leap recovery",c.leapRecovery,0f..1f) { controller.configure(c.copy(leapRecovery = it)) }
                            SliderSetting("Melody temperature",c.melodyTemperature,0.25f..2f) { controller.configure(c.copy(melodyTemperature = it)) }
                            Text("Higher temperature broadens pitch choices.",style = MaterialTheme.typography.bodySmall)
                        }
                    }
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
                        if (c.melodyEngine == MelodyEngine.Legacy)
                            Toggle("Shakuhachi responses",c.fluteResponses) { controller.configure(c.copy(fluteResponses = it)) }
                    }
                }
                3 -> {
                    Toggle("DnB phrase planner",c.dnbPhrasePlanner) {
                        controller.configure(c.copy(dnbPhrasePlanner = it))
                    }
                    if (c.dnbPhrasePlanner) SubControls {
                        Text("Coordinates DnB drum and bass patterns in a 16 bar arc. Requires 4/4.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    ArrangementEditor(c.arrangement,state.bar,c.phraseBars) {
                        controller.configure(c.copy(arrangement = it,
                            phraseBars = if (it.form != MusicalForm.StyleDefault && it.automatic) 4 else c.phraseBars))
                    }
                    Heading("Continuous mixing")
                    Toggle("Continuous mixing",c.mixing.enabled) { controller.configure(c.copy(mixing = c.mixing.copy(enabled = it))) }
                    if (c.mixing.enabled) {
                        FieldLabel("Blend length")
                        Choices { listOf(4,8,16).forEach { Choice("$it bars",c.mixing.bars == it) {
                            controller.configure(c.copy(mixing = c.mixing.copy(bars = it)))
                        } } }
                        FieldLabel("Energy during mix")
                        Choices { MixDirection.entries.forEach { Choice(it.name,c.mixing.direction == it) {
                            controller.configure(c.copy(mixing = c.mixing.copy(direction = it)))
                        } } }
                    }
                    AdvancedControls("phrase structure") {
                    SliderSetting("Motif bars",c.motifBars.toDouble(),1f..8f) { controller.configure(c.copy(motifBars = it.roundToInt())) }
                    SliderSetting("Phrase bars",c.phraseBars.toDouble(),1f..8f) { controller.configure(c.copy(phraseBars = it.roundToInt())) }
                    if (c.melodyEngine == MelodyEngine.Legacy) {
                        SliderSetting("Phrases per period",c.periodPhrases.toDouble(),1f..4f) { controller.configure(c.copy(periodPhrases = it.roundToInt())) }
                        SliderSetting("Cell length (quarter notes)",c.cellBeats.toDouble(),1f..4f) { controller.configure(c.copy(cellBeats = it.roundToInt())) }
                        FieldLabel("Phrase relationship")
                        Choices { PhraseRelation.entries.forEach { Choice(it.name,c.relation == it) { controller.configure(c.copy(relation = it)) } } }
                    }
                    FieldLabel("Motif development")
                    Choices { Development.entries.forEach { Choice(it.name,c.development == it) { controller.configure(c.copy(development = it)) } } }
                    }
                    val randomizeFactorySeed by controller.randomizeFactorySeed.collectAsState()
                    Toggle("Randomize seed when loading built-in presets",randomizeFactorySeed) {
                        controller.setRandomizeFactorySeed(it)
                    }
                    Text("Built-in presets use a new seed on each load when enabled. Saved custom presets keep their seed.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Seed ${c.seed}")
                    OutlinedButton(onClick = { controller.regenerate() }) { Text("New seed") }
                    AdvancedControls("Bluetooth sync") {
                        val delayMs by controller.bluetoothDelayMs.collectAsState()
                        Text("Output latency is estimated automatically. Add a delay if the display leads your Bluetooth audio.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SliderSetting("Extra visual delay (ms)", delayMs.toDouble(), 0f..500f) {
                            controller.setBluetoothDelay(it.roundToInt())
                        }
                    }
                }
                5 -> TrackEditor(c,selectedTrack,selectTrack) { controller.configure(it) }
                7 -> SoundLibraryEditor()
                6 -> SpatialMixEditor(c, state) { controller.configure(it) }
                4 -> {
                    EvolutionEditor(c) { controller.configure(it) }
                    Text("Grid · brighter teal means a larger change from the preset. Pixels flip when their color changes. Blue means evolving, gray fixed, dark off.",
                        style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SceneControls(state,controller)
                }
            }
}

@Composable private fun SpatialSoundControls(i: Instrument, change: (Instrument)->Unit) {
    if (i.timbre == SynthTimbre.FoundationSub && i.sample == null) {
        Text("Centered sine sub",style = MaterialTheme.typography.bodySmall)
        return
    }
    SliderSetting("Pan",i.pan,-1f..1f) { change(i.copy(pan = it)) }
    if (i.timbre == SynthTimbre.FoundationMid && i.sample == null) {
        SliderSetting("Width",i.stereoWidth,0f..1f) { change(i.copy(stereoWidth = it)) }
    } else if (InstrumentCatalog.find(i.sample)?.stereo == true) {
        SliderSetting("Width",i.stereoWidth,0f..1f) { change(i.copy(stereoWidth = it)) }
        SubControls { Text("0% folds to mono. 100% preserves the recording.",style = MaterialTheme.typography.bodySmall) }
    } else if (i.sample == null) {
        SliderSetting("Synth spread",i.synthSpread,0f..1f) { change(i.copy(synthSpread = it)) }
        SubControls { Text("Detuned voices widen the synth above the low bass range.",style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable private fun BassDesignControls(i: Instrument, change: (Instrument)->Unit) {
    val b = i.bassDesign
    fun set(value: BassDesign) = change(i.copy(bassDesign = value))
    var patchMenu by remember { mutableStateOf(false) }
    FieldLabel("Bass articulation")
    Box {
        OutlinedButton(onClick = { patchMenu = true }) { Text(b.patch?.label ?: "Custom") }
        DropdownMenu(expanded = patchMenu,onDismissRequest = { patchMenu = false }) {
            DropdownMenuItem(text = { Text("Custom") },onClick = {
                set(b.copy(patch = null)); patchMenu = false
            })
            BassPatch.entries.forEach { patch ->
                DropdownMenuItem(text = { Text(patch.label) },onClick = {
                    change(patch.applyTo(i)); patchMenu = false
                })
            }
        }
    }
    if (b.patch != null) SubControls {
        Text("Evolution can change articulations within ${b.patch.family.name} when enabled.",
            style = MaterialTheme.typography.bodySmall)
        AdvancedControls("additional articulation families") {
            SubControls {
                BassFamily.entries.filter { it != b.patch.family }.forEach { family ->
                    Toggle(family.name, family in b.extraFamilies) {
                        set(b.copy(extraFamilies = if (it) b.extraFamilies+family else b.extraFamilies-family))
                    }
                }
            }
        }
    }
    FieldLabel("Bass character")
    Choices { BassCharacter.entries.forEach { Choice(it.name,b.character == it) { set(b.copy(character = it)) } } }
    SliderSetting("Movement",b.movement,0f..1f) { set(b.copy(movement = it)) }
    AdvancedControls("bass movement") {
        SubControls {
            SliderSetting("FM depth",b.fm,0f..1f) { set(b.copy(fm = it)) }
            SliderSetting("Drive",b.drive,0f..1f) { set(b.copy(drive = it)) }
            SliderSetting("Detune (cents)",b.detuneCents,0f..24f) { set(b.copy(detuneCents = it)) }
            SliderSetting("High-pass (Hz)",b.highPassHz,60f..250f) { set(b.copy(highPassHz = it)) }
            Toggle("Tempo sync",b.sync) { set(b.copy(sync = it)) }
            SubControls {
                if (b.sync) {
                    FieldLabel("Movement period")
                    Choices { BassDivision.entries.forEach { Choice("${it.beats} beats",b.division == it) {
                        set(b.copy(division = it))
                    } } }
                } else SliderSetting("Rate (Hz)",b.rateHz,0.1f..8f) { set(b.copy(rateHz = it)) }
            }
        }
    }
}

@Composable private fun SoundLibraryEditor() {
    val status by SoundPacks.status.collectAsState()
    var mirror by remember(status.mirror) { mutableStateOf(status.mirror) }
    Text("Bundled instruments are available offline. Optional packs can be downloaded and removed here.")
    FieldLabel("Bundled sounds")
    Text(InstrumentCatalog.patches.filter { it.pack == null }.joinToString { it.label },
        style = MaterialTheme.typography.bodySmall)
    FieldLabel("Optional packs")
    PackCatalog.packs.forEach { pack ->
        Text("${pack.title} · ${pack.bytes/1024} KB",style = MaterialTheme.typography.titleSmall)
        Text(InstrumentCatalog.patches.filter { it.pack == pack.id }.joinToString { it.label },
            style = MaterialTheme.typography.bodySmall)
        if (status.busy == pack.id) LinearProgressIndicator(progress = {
            (status.receivedBytes.toFloat()/pack.bytes).coerceIn(0f,1f)
        },modifier = Modifier.fillMaxWidth())
        if (pack.id in status.installed) {
            TextButton(onClick = { SoundPacks.remove(pack.id) },enabled = status.busy == null) { Text("Remove pack") }
        } else {
            Choices {
                Choice(if (status.busy == pack.id) "Downloading…" else "Download from GitHub",false) {
                    if (status.busy == null) SoundPacks.download(pack.id)
                }
                if (status.mirror.isNotEmpty()) Choice("Download from mirror",false) {
                    if (status.busy == null) SoundPacks.download(pack.id,true)
                }
            }
        }
        HorizontalDivider()
    }
    status.message?.let { Text(it,style = MaterialTheme.typography.bodySmall) }
    AdvancedControls("HTTPS mirror") {
        SubControls {
            OutlinedTextField(value = mirror,onValueChange = { mirror = it },label = { Text("Mirror base URL") },
                singleLine = true,modifier = Modifier.fillMaxWidth())
            Text("The mirror must serve the same pack files. Downloads are checked against the bundled hashes.",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { SoundPacks.setMirror(mirror) }) { Text("Save mirror") }
        }
    }
}

@Composable private fun StereoMeter(meter: MixMeter, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        fun level(peak: Double): Float = ((20*kotlin.math.log10(peak.coerceAtLeast(0.000001))+60)/60).toFloat().coerceIn(0f,1f)
        val h = size.height/2
        val gap = minOf(1.dp.toPx(),h/2)
        val bar = (h-gap).coerceAtLeast(0f)
        drawRect(AppColors.bass.copy(alpha = 0.18f), size = size)
        drawRect(AppColors.bass, size = Size(size.width*level(meter.leftPeak),bar))
        drawRect(AppColors.bass, topLeft = Offset(0f,h+gap), size = Size(size.width*level(meter.rightPeak),bar))
        for (tick in listOf(-40,-20,0)) {
            val x = size.width*((tick+60)/60f)
            drawLine(AppColors.outline.copy(alpha = 0.6f),Offset(x,0f),Offset(x,size.height),1.dp.toPx())
        }
        fun hold(peak: Double, y: Float) {
            if (peak <= 0.001) return
            val x = (size.width*level(peak)).coerceIn(0f,(size.width-2.dp.toPx()).coerceAtLeast(0f))
            drawRect(AppColors.tertiary,topLeft = Offset(x,y),size = Size(2.dp.toPx(),bar))
        }
        hold(meter.leftHold,0f)
        hold(meter.rightHold,h+gap)
    }
}

@Composable private fun MeterScale(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("−60","−40","−20","0 dBFS").forEach {
            Text(it,style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun EqEditor(eq: TrackEq, change: (TrackEq) -> Unit) {
    listOf("Low","Mid","High").forEachIndexed { index, label ->
        val band = listOf(eq.low,eq.mid,eq.high)[index]
        fun update(next: EqBand) = change(when (index) {
            0 -> eq.copy(low = next)
            1 -> eq.copy(mid = next)
            else -> eq.copy(high = next)
        })
        SliderSetting("$label gain (dB)",band.gainDb,-12f..12f) { update(band.copy(gainDb = it)) }
        if (band.gainDb != 0.0) SubControls {
            SliderSetting("Frequency (Hz)",band.frequency,30f..20000f) { update(band.copy(frequency = it)) }
            SliderSetting("Q",band.q,0.3f..4f) { update(band.copy(q = it)) }
        }
    }
}

@Composable private fun MixingEditor(c: GenerationConfig, state: PlayerState, change: (GenerationConfig) -> Unit) {
    val mix = c.trackMix
    val d = mix.dynamics
    fun update(next: DynamicsMix) = change(c.copy(trackMix = mix.copy(dynamics = next)))
    FieldLabel("Mix and mastering")
    StereoMeter(state.meter, Modifier.fillMaxWidth().height(16.dp))
    MeterScale()
    Text("Peak markers hold for 1 second, then fall at 12 dB/s.",style = MaterialTheme.typography.bodySmall)
    fun db(peak: Double) = if (peak <= 0.000001) "−∞" else number(20*kotlin.math.log10(peak))
    Text("L ${db(state.meter.leftPeak)} · R ${db(state.meter.rightPeak)} dBFS · " +
        "${state.meter.loudness?.let { number(it) } ?: "—"} LUFS · correlation ${number(state.meter.correlation)}",
        style = MaterialTheme.typography.bodySmall)
    SliderSetting("Punch",d.punch,0f..1f) {
        update(d.copy(punch = it,duck = d.duck.copy(depthDb = it*9),
            drums = d.drums.copy(ratio = 1+it*2,thresholdDb = -12-it*10)))
    }
    FieldLabel("Loudness normalization")
    Choices { LoudnessMode.entries.forEach { mode ->
        Choice(mode.name + (mode.target?.let { " · ${it.toInt()} LUFS" } ?: ""),d.master.loudnessMode == mode) {
            update(d.copy(master = d.master.copy(loudnessMode = mode)))
        }
    } }
    SubControls {
        Text("Normalization adjusts gradually. Player volume remains independent.",style = MaterialTheme.typography.bodySmall)
        Text("Rolling loudness ${state.meter.integratedLufs?.let { number(it) } ?: "—"} LUFS · " +
            "Auto gain ${number(state.meter.normalizationDb)} dB · limiter ${number(state.meter.reductionDb)} dB",
            style = MaterialTheme.typography.bodySmall)
    }
    SliderSetting("Master trim (dB)",d.master.gainDb,-12f..12f) { update(d.copy(master = d.master.copy(gainDb = it))) }
    Toggle("Peak protection",d.master.enabled) { update(d.copy(master = d.master.copy(enabled = it))) }
    if (d.master.enabled) SubControls {
        SliderSetting("Peak ceiling (dBTP)",d.master.ceilingDb,-12f..0f) { update(d.copy(master = d.master.copy(ceilingDb = it))) }
        SliderSetting("Release (ms)",d.master.releaseMs,20f..500f) { update(d.copy(master = d.master.copy(releaseMs = it))) }
    }
    AdvancedControls("Ducking, compression and EQ") {
        SubControls {
            Toggle("Kick ducking",d.duck.enabled) { update(d.copy(duck = d.duck.copy(enabled = it))) }
            if (d.duck.enabled) SubControls {
                SliderSetting("Depth (dB)",d.duck.depthDb,0f..18f) { update(d.copy(duck = d.duck.copy(depthDb = it))) }
                SliderSetting("Attack (ms)",d.duck.attackMs,1f..50f) { update(d.copy(duck = d.duck.copy(attackMs = it))) }
                SliderSetting("Release (ms)",d.duck.releaseMs,20f..600f) { update(d.copy(duck = d.duck.copy(releaseMs = it))) }
            }
            Toggle("Drum compression",d.drums.enabled) { update(d.copy(drums = d.drums.copy(enabled = it))) }
            if (d.drums.enabled) SubControls {
                SliderSetting("Threshold (dB)",d.drums.thresholdDb,-40f..0f) { update(d.copy(drums = d.drums.copy(thresholdDb = it))) }
                SliderSetting("Ratio",d.drums.ratio,1f..8f) { update(d.copy(drums = d.drums.copy(ratio = it))) }
                SliderSetting("Attack (ms)",d.drums.attackMs,1f..100f) { update(d.copy(drums = d.drums.copy(attackMs = it))) }
                SliderSetting("Release (ms)",d.drums.releaseMs,20f..600f) { update(d.copy(drums = d.drums.copy(releaseMs = it))) }
                SliderSetting("Makeup (dB)",d.drums.makeupDb,-12f..12f) { update(d.copy(drums = d.drums.copy(makeupDb = it))) }
            }
            var role by remember { mutableStateOf(TrackRole.Bass) }
            FieldLabel("Role EQ")
            Choices { TrackRole.entries.forEach { r -> Choice(r.name,role == r) { role = r } } }
            SubControls { EqEditor(d.roleEq[role] ?: TrackEq()) { update(d.copy(roleEq = d.roleEq+(role to it))) } }
        }
    }
}

@Composable private fun SpatialMixEditor(c: GenerationConfig, state: PlayerState, change: (GenerationConfig) -> Unit) {
    val mix = c.trackMix
    MixingEditor(c, state, change)
    AdvancedControls("drum processing") {
        SubControls {
            Text("Drum bus and percussion effects are shared by all drum tracks.")
            EffectsEditor(c.drumEffects,{ change(c.copy(drumEffects = it)) },prefix = "Drum ")
            var part by remember { mutableStateOf(Drum.Clap) }
            FieldLabel("Percussion effects")
            Choices { Drum.entries.forEach { d -> Choice(d.name,part == d) { part = d } } }
            SubControls {
                EffectsEditor(c.drumPartEffects[part] ?: Effects(), {
                    change(c.copy(drumPartEffects = c.drumPartEffects + (part to it)))
                })
            }
        }
    }
    AdvancedControls("master lo-fi") {
        SubControls {
            SliderSetting("Warmth",c.loFi.warmth,0f..1f) { change(c.copy(loFi = c.loFi.copy(warmth = it))) }
            SliderSetting("Noise",c.loFi.noise,0f..1f) { change(c.copy(loFi = c.loFi.copy(noise = it))) }
            SliderSetting("Flutter",c.loFi.flutter,0f..1f) { change(c.copy(loFi = c.loFi.copy(flutter = it))) }
        }
    }
    Text("Moving a simple control applies a combination of settings. You can fine tune the effects below.",
        style = MaterialTheme.typography.bodySmall)
    SliderSetting("Space",mix.spatialMacros.space,0f..1f) { change(c.withSpatialMacro("Space",it)) }
    SliderSetting("Width",mix.spatialMacros.width,0f..1f) { change(c.withSpatialMacro("Width",it)) }
    SliderSetting("Depth",mix.spatialMacros.depth,0f..1f) { change(c.withSpatialMacro("Depth",it)) }
    AdvancedControls("shared room and delay") {
        SubControls {
            val room = mix.roomSettings
            val delay = mix.delaySettings
            fun room(next: Effects) = change(c.copy(trackMix = mix.copy(roomSettings = next)))
            fun delay(next: Effects) = change(c.copy(trackMix = mix.copy(delaySettings = next)))
            FieldLabel("Room")
            SliderSetting("Room size",room.room,0f..1f) { room(room.copy(room = it)) }
            SliderSetting("Early reflections",room.early,0f..1f) { room(room.copy(early = it)) }
            SliderSetting("Pre delay (ms)",room.preDelayMs,0f..150f) { room(room.copy(preDelayMs = it)) }
            SliderSetting("Damping",room.damping,0f..1f) { room(room.copy(damping = it)) }
            SliderSetting("Wet width",room.wetWidth,0f..1f) { room(room.copy(wetWidth = it)) }
            FieldLabel("Delay routing")
            Choices { DelayMode.entries.forEach { mode -> Choice(mode.name,delay.delayMode == mode) {
                delay(delay.copy(delayMode = mode))
            } } }
            Toggle("Tempo sync",delay.syncBeats > 0) { delay(delay.copy(syncBeats = if (it) 0.75 else 0.0)) }
            if (delay.syncBeats > 0) SubControls {
                Choices { listOf(0.25,0.5,0.75,1.0,1.5,2.0).forEach { beats ->
                    Choice("$beats beats",delay.syncBeats == beats) { delay(delay.copy(syncBeats = beats)) }
                } }
            } else SubControls {
                SliderSetting("Time (ms)",delay.delayMs,40f..1500f) { delay(delay.copy(delayMs = it)) }
            }
            SliderSetting("Feedback",delay.feedback,0f..0.85f) { delay(delay.copy(feedback = it)) }
            SliderSetting("Room return",mix.reverbReturn,0f..1f) { change(c.copy(trackMix = mix.copy(reverbReturn = it))) }
            SliderSetting("Delay return",mix.delayReturn,0f..1f) { change(c.copy(trackMix = mix.copy(delayReturn = it))) }
        }
    }
}

@Composable private fun EffectsEditor(fx: Effects, change: (Effects) -> Unit) =
    EffectsEditor(fx, change, "")

@Composable private fun EffectsEditor(fx: Effects, change: (Effects) -> Unit, prefix: String) {
    fun label(text: String) = if (prefix.isEmpty()) text else prefix + text.replaceFirstChar { it.lowercase() }
    SliderSetting(label("Echo mix"),fx.echo,0f..1f) { change(fx.copy(echo = it)) }
    if (fx.echo > 0) SubControls {
        SliderSetting("Time (ms)",fx.delayMs,40f..1500f) { change(fx.copy(delayMs = it)) }
        SliderSetting("Feedback",fx.feedback,0f..0.85f) { change(fx.copy(feedback = it)) }
    }
    SliderSetting(label("Reverb mix"),fx.reverb,0f..1f) { change(fx.copy(reverb = it)) }
    if (fx.reverb > 0) SubControls {
        SliderSetting("Room size",fx.room,0f..1f) { change(fx.copy(room = it)) }
    }
}

@Composable private fun TrackView(state: PlayerState, config: GenerationConfig, open: () -> Unit) {
    DynamicTrackView(state,config.copy(tracks = config.tracks ?: state.config.tracks),open)
}

@Composable private fun PianoRoll(events: List<ScoreEvent>) {
    val notes = events.filter { it.voice == Voice.Melody }
    if (notes.isEmpty()) return
    val start = events.minOf { it.start }
    val end = events.maxOf { it.start+it.duration }.coerceAtLeast(start+1)
    val lo = notes.minOf { it.pitch }
    val hi = notes.maxOf { it.pitch }
    Canvas(Modifier.fillMaxWidth().height(140.dp).background(AppColors.plotBackground)) {
        val row = size.height/(hi-lo+1)
        notes.forEach {
            val x = (it.start-start).toFloat()/(end-start)*size.width
            val width = it.duration.toFloat()/(end-start)*size.width
            drawRect(AppColors.primary, Offset(x,(hi-it.pitch)*row), Size(width.coerceAtLeast(1f),(row-1).coerceAtLeast(1f)))
        }
    }
}

@Composable private fun ArrangementEditor(a: ArrangementSettings, bar: Long, phraseBars: Int,
    change: (ArrangementSettings) -> Unit) {
    Heading("Arrangement")
    Toggle("Arrange sections",a.enabled) { change(a.copy(enabled = it)) }
    if (!a.enabled) return
    FieldLabel("Form")
    Choices { MusicalForm.entries.forEach { Choice(it.name,a.form == it) {
        change(a.copy(form = it,automatic = true))
    } } }
    FieldLabel("Style")
    Choices { ArrangementStyle.entries.forEach { Choice(it.name,a.style == it) { change(a.copy(style = it,automatic = true)) } } }
    SliderSetting("Energy",a.energy,0f..1f) { change(a.copy(energy = it)) }
    FieldLabel("Direction")
    Choices { Direction.entries.forEach { Choice(it.name,a.direction == it) { change(a.copy(direction = it)) } } }
    Toggle("Automatic arrangement",a.automatic) {
        change(a.copy(automatic = it, sections = a.timeline()))
    }
    val sections = a.timeline()
    val position = a.position(bar,phraseBars)
    var selected by remember { mutableStateOf(0) }
    val selectedIndex = selected.coerceIn(0,sections.lastIndex)
    FieldLabel("Section timeline")
    Row(Modifier.fillMaxWidth().height(42.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        sections.forEachIndexed { index, section ->
            val color = when(section.type) {
                SectionType.Intro -> AppColors.intro
                SectionType.Main -> AppColors.main
                SectionType.Build -> AppColors.build
                SectionType.Drop -> AppColors.drop
                SectionType.Breakdown -> AppColors.breakdown
                SectionType.Return -> AppColors.returnSection
            }
            Box(Modifier.weight(section.phrases.toFloat()).fillMaxHeight().background(color)
                .clickable { selected = index }.semantics { contentDescription = section.type.name },
                contentAlignment = Alignment.Center) {
                Text(if (position.section == index) "▶" else "${index+1}",color = AppColors.cursorLight,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        val total = sections.sumOf { it.phrases }.toFloat()
        var x = 0f
        val path = Path()
        sections.forEachIndexed { index, section ->
            val width = size.width*section.phrases/total
            val y = size.height*(1-a.level(section,((x+width/2)/size.width.coerceAtLeast(1f)).toDouble())).toFloat()
            if (index == 0) path.moveTo(x,y) else path.lineTo(x,y)
            path.lineTo(x+width,y)
            x += width
        }
        drawPath(path,AppColors.curve,style = Stroke(2.dp.toPx()))
    }
    Text("Playing ${sections[position.section].type.name} · bar ${position.phrase*phraseBars+bar%phraseBars+1}",
        style = MaterialTheme.typography.bodySmall)
    Choices { sections.forEachIndexed { index, section ->
        Choice("${index+1} ${section.type.name}",selected == index) { selected = index }
    } }
    val section = sections[selectedIndex]
    fun update(next: List<ArrangementSection>) = change(a.copy(automatic = false,sections = next))
    fun replace(value: ArrangementSection) = update(sections.mapIndexed { i,s -> if (i == selectedIndex) value else s })
    FieldLabel("Section type")
    Choices { SectionType.entries.forEach { Choice(it.name,section.type == it) { replace(section.copy(type = it)) } } }
    SliderSetting("Length in phrases",section.phrases.toDouble(),1f..8f) { replace(section.copy(phrases = it.roundToInt())) }
    SliderSetting("Section energy",section.energy,0f..1f) { replace(section.copy(energy = it)) }
    Choices {
        Voice.entries.forEach { voice -> Choice(voice.name,voice in section.layers) {
            replace(section.copy(layers = if (voice in section.layers) section.layers-voice else section.layers+voice))
        } }
        Choice("Drums",section.drums) { replace(section.copy(drums = !section.drums)) }
    }
    Choices {
        Choice("Move left",false) { if (selectedIndex > 0) {
            val next = sections.toMutableList()
            val target = selectedIndex-1
            next.add(target,next.removeAt(selectedIndex)); update(next); selected = target
        } }
        Choice("Move right",false) { if (selectedIndex < sections.lastIndex) {
            val next = sections.toMutableList()
            val target = selectedIndex+1
            next.add(target,next.removeAt(selectedIndex)); update(next); selected = target
        } }
        Choice("Add",false) { if (sections.size < 32) { update(sections+section); selected = sections.size } }
        Choice("Remove",false) { if (sections.size > 1) { update(sections.filterIndexed { i,_ -> i != selectedIndex }); selected = maxOf(0,selected-1) } }
    }
}

private fun sectionColor(type: SectionType): Color = when(type) {
    SectionType.Intro -> AppColors.intro
    SectionType.Main -> AppColors.main
    SectionType.Build -> AppColors.build
    SectionType.Drop -> AppColors.drop
    SectionType.Breakdown -> AppColors.breakdown
    SectionType.Return -> AppColors.returnSection
}

private fun sectionAbbreviation(type: SectionType) = when(type) {
    SectionType.Intro -> "In"
    SectionType.Main -> "Ma"
    SectionType.Build -> "Bu"
    SectionType.Drop -> "Dr"
    SectionType.Breakdown -> "Br"
    SectionType.Return -> "Rt"
}

@Composable private fun PlayerArrangement(state: PlayerState, config: GenerationConfig, controller: PlaybackController) {
    val mix = state.mixVisual
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (state.status == PlayStatus.Playing) state.mixCountdownSeconds?.let { seconds ->
            Text("Mixing in ${seconds}s",style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
        }
        if (mix != null) {
            Text("Mixing · ${(mix.progress*100).toInt()}%",style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            CompositionTimeline("Outgoing",mix.outgoing,mix.outgoingBar,true,
                reserveButton = config.mixing.enabled)
        }
        CompositionTimeline(if (mix == null) "Composition" else "Current",config,
            if (state.status == PlayStatus.Playing || state.status == PlayStatus.Paused)
                state.playTick/config.meter.ticks else 0.0,
            state.status == PlayStatus.Playing || state.status == PlayStatus.Paused,
            reserveButton = config.mixing.enabled,
            next = if (config.mixing.enabled) { { controller.nextComposition() } } else null,
            nextEnabled = state.status == PlayStatus.Playing)
    }
}

@Composable private fun CompositionTimeline(label: String, config: GenerationConfig, bar: Double, playing: Boolean,
    reserveButton: Boolean = false, next: (() -> Unit)? = null, nextEnabled: Boolean = false) {
    val a = config.arrangement
    val sections = a.timeline()
    val totalBars = (sections.sumOf { it.phrases } * config.phraseBars).coerceAtLeast(1)
    val cycleBar = ((bar % totalBars)+totalBars)%totalBars
    val current = a.position(cycleBar.toLong(),config.phraseBars).section
    var expanded by remember(label,a) { mutableStateOf(false) }
    var selected by remember(label,a) { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (!a.enabled && !reserveButton) return@Column
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (a.enabled) Box(Modifier.weight(1f).height(34.dp).semantics { contentDescription = "$label timeline" }) {
                Row(Modifier.fillMaxSize(),horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    sections.forEachIndexed { index, part ->
                        BoxWithConstraints(Modifier.weight(part.phrases.toFloat()).fillMaxHeight()
                            .clip(MaterialTheme.shapes.small).background(sectionColor(part.type))
                            .clickable {
                                if (expanded && selected == index) { expanded = false; selected = null }
                                else { expanded = true; selected = index }
                            }.semantics {
                                contentDescription = "$label, section ${index+1}, ${part.type.name}, ${part.phrases*config.phraseBars} bars. Show legend"
                            },contentAlignment = Alignment.Center) {
                            if (maxWidth >= 26.dp) Text(sectionAbbreviation(part.type),color = AppColors.cursorLight,
                                style = MaterialTheme.typography.labelSmall,maxLines = 1,softWrap = false)
                        }
                    }
                }
                if (playing) Canvas(Modifier.fillMaxSize()) {
                    val x = (cycleBar/totalBars*size.width).toFloat()
                    drawLine(AppColors.cursorDark,Offset(x,0f),Offset(x,size.height),5f)
                    drawLine(AppColors.cursorLight,Offset(x,0f),Offset(x,size.height),2f)
                }
            } else Spacer(Modifier.weight(1f))
            if (reserveButton) {
                if (next != null) IconButton(onClick = next,enabled = nextEnabled) {
                    Symbol(Glyph.Next,MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.semantics { contentDescription = "Next composition" })
                } else Spacer(Modifier.size(48.dp))
            }
        }
        if (expanded && a.enabled) {
            sections.forEachIndexed { index, part ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (selected == index) { expanded = false; selected = null } else selected = index
                }.padding(vertical = 2.dp),verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.size(9.dp)) { drawCircle(sectionColor(part.type)) }
                    Text("${index+1} · ${part.type.name} · ${part.phrases*config.phraseBars} bars",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected == index || (selected == null && current == index))
                            MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { expanded = false; selected = null }) { Text("Hide legend") }
        }
    }
}

private fun evolutionChanged(key: EvolutionKey, base: GenerationConfig, live: GenerationConfig): Boolean {
    if (key in EvolutionValues.numeric) return EvolutionValues.get(base,key) != EvolutionValues.get(live,key)
    return when(key) {
        EvolutionKey.MelodyLayer -> (Voice.Melody in base.enabledLayers) != (Voice.Melody in live.enabledLayers)
        EvolutionKey.BassLayer -> (Voice.Bass in base.enabledLayers) != (Voice.Bass in live.enabledLayers)
        EvolutionKey.HarmonyLayer -> (Voice.Harmony in base.enabledLayers) != (Voice.Harmony in live.enabledLayers)
        EvolutionKey.DrumsLayer -> base.drumsEnabled != live.drumsEnabled
        EvolutionKey.TextureChoice -> base.texture != live.texture
        EvolutionKey.BassPatternChoice -> base.bassPattern != live.bassPattern
        EvolutionKey.DrumGrooveChoice -> base.drumGroove != live.drumGroove
        EvolutionKey.HarmonyChange -> base.progression != live.progression
        EvolutionKey.BassArticulation -> base.tracks.orEmpty().any { t ->
            t.role == TrackRole.Bass && t.instrument.bassDesign.patch !=
                live.tracks?.firstOrNull { it.id == t.id }?.instrument?.bassDesign?.patch
        }
        EvolutionKey.MelodySound, EvolutionKey.BassSound, EvolutionKey.HarmonySound -> {
            val voice = when(key) {
                EvolutionKey.MelodySound -> Voice.Melody
                EvolutionKey.BassSound -> Voice.Bass
                else -> Voice.Harmony
            }
            val a = base.instrument(voice); val b = live.instrument(voice)
            a.sample != b.sample || a.timbre != b.timbre || a.wave != b.wave ||
                a.envelope != b.envelope || a.harmonicContent != b.harmonicContent
        }
        else -> false
    }
}

private fun evolutionDistance(key: EvolutionKey, base: GenerationConfig, live: GenerationConfig): Double {
    if (!evolutionChanged(key,base,live)) return 0.0
    if (key !in EvolutionValues.numeric) return 1.0
    val a = EvolutionValues.get(base,key)
    val b = EvolutionValues.get(live,key)
    val scale = when (key) {
        EvolutionKey.MelodyCutoff, EvolutionKey.BassCutoff, EvolutionKey.HarmonyCutoff -> maxOf(200.0,a*0.5)
        else -> key.maximum-key.minimum
    }
    return (kotlin.math.abs(b-a)/scale).coerceIn(0.0,1.0)
}

@Composable private fun PixelFlipGrid(pixels: List<List<Color>>, modifier: Modifier = Modifier,
    animateOnAppear: Boolean = false) {
    val initial = remember {
        if (animateOnAppear) pixels.map { column -> column.map { AppColors.evolutionOff } } else pixels
    }
    var oldPixels by remember { mutableStateOf(initial) }
    var targetPixels by remember { mutableStateOf(initial) }
    val flip = remember { Animatable(if (animateOnAppear) 0f else 1f) }
    LaunchedEffect(pixels, animateOnAppear) {
        if (animateOnAppear) {
            targetPixels = pixels
            flip.snapTo(0f)
            flip.animateTo(5000f, tween(5000, easing = LinearEasing))
        } else if (pixels != targetPixels) {
            oldPixels = targetPixels
            targetPixels = pixels
            flip.snapTo(0f)
            flip.animateTo(1f,tween(420))
        }
    }
    Canvas(modifier) {
        val columns = targetPixels.size
        val rows = targetPixels.firstOrNull()?.size ?: 0
        if (columns == 0 || rows == 0) return@Canvas
        val gap = 2.dp.toPx()
        val w = ((size.width-gap*(columns-1))/columns).coerceAtLeast(0f)
        val h = ((size.height-gap*(rows-1))/rows).coerceAtLeast(0f)
        targetPixels.forEachIndexed { x, column -> column.forEachIndexed { y, color ->
            val old: Color
            val next: Color
            val progress: Float
            if (animateOnAppear) {
                // Stagger individual flips across the five-second update notice.
                val delay = 600f * (x*rows+y) / (columns*rows-1).coerceAtLeast(1)
                val elapsed = (flip.value-delay).coerceAtLeast(0f)
                val step = (elapsed/400f).toInt()
                val alternate = targetPixels[(x+1)%columns][(y+1)%rows]
                if (step >= 11) {
                    old = color
                    next = color
                    progress = 1f
                } else {
                    old = if (step == 0) AppColors.evolutionOff else if (step%2 == 1) color else alternate
                    next = if (step%2 == 0) color else alternate
                    progress = (elapsed%400f)/400f
                }
            } else {
                old = oldPixels.getOrNull(x)?.getOrNull(y) ?: color
                next = color
                progress = flip.value
            }
            val scale = if (old == next) 1f else kotlin.math.abs(2f*progress-1f)
            val shown = if (progress < 0.5f) old else next
            val left = x*(w+gap)
            drawRect(shown,Offset(left+w*(1f-scale)/2,y*(h+gap)),Size(w*scale,h))
        } }
    }
}

@Composable private fun UpdateNotice(version: String, details: () -> Unit, dismiss: () -> Unit) {
    val pixels = remember {
        listOf(
            listOf(AppColors.primary, AppColors.evolutionSmall, AppColors.evolutionMedium),
            listOf(AppColors.harmony, AppColors.primary, AppColors.evolutionLarge),
            listOf(AppColors.secondary, AppColors.harmony, AppColors.primary),
            listOf(AppColors.evolutionLarge, AppColors.secondary, AppColors.harmony)
        )
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
        .clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer)
        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PixelFlipGrid(pixels, Modifier.size(32.dp, 24.dp), animateOnAppear = true)
        Text("Update $version available",Modifier.weight(1f),style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
        TextButton(onClick = details) { Text("Details") }
        TextButton(onClick = dismiss) { Text("Dismiss") }
    }
}

@Composable private fun EvolutionIndicator(state: PlayerState, live: GenerationConfig, open: ()->Unit, roll: ()->Unit) {
    val settings = state.config.evolution
    val base = state.config
    val pixels = EvolutionGroup.entries.map { group ->
        val keys = EvolutionKey.entries.filter { it.group == group }
        (0..2).map { row ->
            val subset = keys.filterIndexed { i,_ -> i%3 == row }
            val distance = subset.maxOfOrNull { evolutionDistance(it,base,live) } ?: 0.0
            val color = when {
                !settings.enabled -> AppColors.evolutionOff
                settings.amount <= 0 || group in settings.fixedGroups -> AppColors.evolutionFixed
                distance > 0.0 -> when {
                    distance < 0.05 -> AppColors.evolutionSmall
                    distance < 0.15 -> AppColors.evolutionMedium
                    distance < 0.35 -> AppColors.evolutionLarge
                    else -> AppColors.evolutionStrong
                }
                subset.any { settings.rule(it).mode == EvolutionMode.Evolving } -> AppColors.evolutionReady
                subset.any { settings.rule(it).mode == EvolutionMode.Fixed } -> AppColors.evolutionFixed
                else -> AppColors.evolutionOff
            }
            color
        }
    }
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = open)
        .semantics { contentDescription = "Evolution status. Open Evolution controls" }
        .padding(vertical = 6.dp),verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PixelFlipGrid(pixels, Modifier.width(76.dp).height(32.dp))
        Column(Modifier.weight(1f)) {
            Text("Evolution ›",style = MaterialTheme.typography.labelLarge)
            Text(if (!settings.enabled || settings.amount <= 0) "Off" else state.scene?.name ?: "Ready",
                style = MaterialTheme.typography.labelSmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val rotation = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val enabled = state.status == PlayStatus.Playing && settings.enabled && settings.amount > 0
        IconButton(onClick = {
            roll()
            scope.launch {
                rotation.snapTo(0f)
                rotation.animateTo(360f,tween(400))
            }
        },enabled = enabled,modifier = Modifier.semantics { contentDescription = "Roll next Evolution scene" }) {
            Symbol(Glyph.Dice,if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                Modifier.graphicsLayer { rotationZ = rotation.value })
        }
    }
}

private fun evolutionLabel(key: EvolutionKey) =
    key.name.replace(Regex("([a-z])([A-Z])"), "$1 $2")

@Composable private fun EvolutionEditor(c: GenerationConfig, change: (GenerationConfig)->Unit) {
    val e = c.evolution
    fun update(next: EvolutionSettings) = change(c.copy(evolution = next))
    Toggle("Automatic evolution",e.enabled) { update(e.copy(enabled = it)) }
    if (e.enabled) {
        SliderSetting("Intensity",e.amount,0f..1f) { update(e.copy(amount = it)) }
        Text("Controls the size of changes. Arrangement continues on its own schedule.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FieldLabel("Maximum groups per change")
        Choices { listOf(1,2,3,7).forEach { count ->
            Choice(if (count == 7) "All" else count.toString(),e.maxGroupsPerChange == count) {
                update(e.copy(maxGroupsPerChange = count))
            }
        } }
        FieldLabel("Change every")
        Choices { listOf(4,8,16,32).forEach { phrases ->
            Choice("$phrases phrases",e.phrasesPerChange == phrases) { update(e.copy(phrasesPerChange = phrases)) }
        } }
        Text("About ${e.phrasesPerChange*c.phraseBars} bars between evolution changes.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        var group by remember { mutableStateOf(EvolutionGroup.Melody) }
        FieldLabel("Capability group")
        Choices { EvolutionGroup.entries.forEach { g -> Choice(g.name,group == g) { group = g } } }
        Toggle("Evolve ${group.name}",group !in e.fixedGroups) {
            update(e.copy(fixedGroups = if (it) e.fixedGroups-group else e.fixedGroups+group))
        }
        if (group !in e.fixedGroups) SubControls {
            EvolutionKey.entries.filter { it.group == group && it !in setOf(EvolutionKey.EqLow, EvolutionKey.EqMid, EvolutionKey.EqHigh, EvolutionKey.ChorusMix,
                EvolutionKey.ReverbSend,EvolutionKey.DelaySend) }.forEach { key ->
                val rule = e.rule(key)
                fun setRule(next: EvolutionRule) = update(e.copy(rules = e.rules + (key to next)))
                FieldLabel(evolutionLabel(key))
                val modes = if (key in EvolutionValues.numeric && key !in EvolutionValues.switchable ||
                    key in setOf(EvolutionKey.MelodySound,EvolutionKey.BassSound,EvolutionKey.HarmonySound,
                        EvolutionKey.BassPatternChoice,EvolutionKey.HarmonyChange)) listOf(EvolutionMode.Evolving,EvolutionMode.Fixed)
                    else EvolutionMode.entries
                Choices { modes.forEach { mode ->
                    Choice(mode.name,rule.mode == mode) { setRule(rule.copy(mode = mode)) }
                } }
                if (rule.mode == EvolutionMode.Evolving) SubControls {
                    Toggle("Allow activation from zero or off",rule.allowInactive) {
                        setRule(rule.copy(allowInactive = it))
                    }
                    if (key in EvolutionValues.numeric) {
                        val custom = rule.low != null || rule.high != null
                        Toggle("Custom range",custom) {
                            setRule(if (it) rule.copy(low = key.minimum,high = key.maximum)
                                else rule.copy(low = null,high = null))
                        }
                        if (custom) SubControls {
                            val range = key.minimum.toFloat()..key.maximum.toFloat()
                            SliderSetting("Minimum",rule.low ?: key.minimum,range) {
                                setRule(rule.copy(low = it,high = maxOf(it,rule.high ?: key.maximum)))
                            }
                            SliderSetting("Maximum",rule.high ?: key.maximum,range) {
                                setRule(rule.copy(high = it,low = minOf(it,rule.low ?: key.minimum)))
                            }
                        }
                    }
                }
            }
            if (group == EvolutionGroup.Instruments) AdvancedControls("instrument variation sets") {
                InstrumentSetsEditor(c,::update)
            }
        }
    }
}

@Composable private fun InstrumentSetsEditor(c: GenerationConfig, update: (EvolutionSettings)->Unit) {
    val e = c.evolution
    Column {
        Voice.entries.forEach { voice ->
            val sets = EvolutionSounds.sets(e,voice)
            val selected = when(voice) { Voice.Melody -> e.melodySet; Voice.Bass -> e.bassSet; Voice.Harmony -> e.harmonySet }
            fun select(name: String) = update(when(voice) {
                Voice.Melody -> e.copy(melodySet = name)
                Voice.Bass -> e.copy(bassSet = name)
                Voice.Harmony -> e.copy(harmonySet = name)
            })
            val savedSets = sets.filter { it.name !in EvolutionSounds.builtInNames }
            fun save(list: List<InstrumentSet>, name: String) = update(when(voice) {
                Voice.Melody -> e.copy(melodySets = list,melodySet = name)
                Voice.Bass -> e.copy(bassSets = list,bassSet = name)
                Voice.Harmony -> e.copy(harmonySets = list,harmonySet = name)
            })
            FieldLabel("${voice.name} sounds")
            Choices { sets.forEach { Choice(it.name,it.name == selected) { select(it.name) } } }
            var name by remember(voice) { mutableStateOf("") }
            TextField(name,{ name = it.take(40) },label = { Text("New set name") })
            OutlinedButton(onClick = {
                val n = name.trim()
                if (n.isNotEmpty() && sets.none { it.name == n } && sets.size < 17) {
                    save(savedSets+InstrumentSet(n,EvolutionSounds.selected(e,voice)),n)
                    name = ""
                }
            }) { Text("Create set") }
            val custom = savedSets.firstOrNull { it.name == selected }
            if (custom != null) {
                var browser by remember(voice,selected) { mutableStateOf(false) }
                Text(custom.sounds.joinToString { sound ->
                    InstrumentLibrary.sounds.firstOrNull { it.id == InstrumentLibrary.id(sound) }?.label ?: InstrumentLibrary.id(sound)
                },style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { browser = true }) { Text("Edit sounds") }
                if (browser) InstrumentBrowser(onDismiss = { browser = false }, selectedIds = custom.sounds.map { InstrumentLibrary.id(it) }.toSet(),
                    onSelect = { sound ->
                        val exists = custom.sounds.any { InstrumentLibrary.id(it) == sound.id }
                        val sounds = if (exists) custom.sounds.filterNot { InstrumentLibrary.id(it) == sound.id }
                            else custom.sounds + sound.instrument
                        if (sounds.isNotEmpty()) save(savedSets.map { if (it.name == selected) it.copy(sounds = sounds) else it },selected)
                    })
                TextButton(onClick = { save(savedSets.filter { it.name != selected },"All instruments") }) { Text("Delete set") }
            }
        }
    }
}

@Composable private fun SceneControls(state: PlayerState, controller: PlaybackController) {
    val scene = state.scene ?: return
    Text("Scene · ${scene.name}",style = MaterialTheme.typography.titleSmall)
    if (scene.changes.isNotEmpty()) Text("Changes · " + scene.changes.joinToString(", "),
        style = MaterialTheme.typography.bodySmall)
    state.upcomingScene?.let { Text("Up next · $it",style = MaterialTheme.typography.bodySmall) }
    AdvancedControls("live variation values") {
        EvolutionValues.numeric.filter { EvolutionValues.get(state.activeConfig,it) != EvolutionValues.get(state.config,it) }
            .forEach { key ->
                Text("${evolutionLabel(key)} · ${(EvolutionValues.get(state.activeConfig,key)*100).toLong()/100.0} (base ${(EvolutionValues.get(state.config,key)*100).toLong()/100.0})",
                    style = MaterialTheme.typography.bodySmall)
            }
        Voice.entries.forEach { voice ->
            val i = state.activeConfig.instrument(voice)
            Text("${voice.name} · ${InstrumentCatalog.find(i.sample)?.label ?: i.timbre.name}",style = MaterialTheme.typography.bodySmall)
        }
    }
    var dialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    TextButton(onClick = { name = ""; dialog = true }) { Text("Save current variation as preset") }
    if (dialog) AlertDialog(onDismissRequest = { dialog = false },title = { Text("Save variation") },
        text = { TextField(name,{ name = it.take(60) },label = { Text("Preset name") }) },
        confirmButton = { TextButton(onClick = { controller.saveVariation(name); dialog = false },
            enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = { dialog = false }) { Text("Cancel") } })
}

private val trackRoleOrder = listOf(TrackRole.Melody,TrackRole.Bass,TrackRole.Harmony,TrackRole.Drums,
    TrackRole.Atmosphere,TrackRole.FX)

private fun trackColor(role: TrackRole): Color = when (role) {
    TrackRole.Melody -> AppColors.primary
    TrackRole.Bass -> AppColors.bass
    TrackRole.Harmony -> AppColors.harmony
    TrackRole.Drums -> AppColors.drums
    TrackRole.Atmosphere -> AppColors.secondary
    TrackRole.FX -> AppColors.curve
}

@Composable private fun DynamicTrackView(state: PlayerState, config: GenerationConfig, open: () -> Unit) {
    var expanded by remember { mutableStateOf(setOf<TrackRole>()) }
    val names = state.config.tracks.orEmpty().associate { it.id to it.name }
    val tracks = config.resolvedTracks().map { it.copy(name = names[it.id] ?: it.name) }
    val bar = config.meter.ticks.toDouble()
    val span = bar*3
    val start = state.playTick-span*0.25
    val playing = state.status == PlayStatus.Playing
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(10.dp)) {
        trackRoleOrder.forEach { role ->
            val group = tracks.filter { it.role == role }
            if (group.isEmpty()) return@forEach
            val color = trackColor(role)
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text(if (role in expanded) "▾" else "▸",
                    Modifier.clickable { expanded = if (role in expanded) expanded-role else expanded+role }
                        .padding(horizontal = 8.dp,vertical = 3.dp),
                    color = color,style = MaterialTheme.typography.labelLarge)
                Row(Modifier.weight(1f).clickable(onClick = open),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Canvas(Modifier.size(8.dp)) { drawCircle(color) }
                    Text("${role.name} · ${group.size}",style = MaterialTheme.typography.labelLarge,
                        color = AppColors.onSurface)
                }
            }
            val rows = if (role in expanded) group.map { it.id to it.name } else listOf(null to role.name)
            rows.forEach { (id,label) ->
                if (id != null) Text(label,Modifier.clickable(onClick = open),
                    style = MaterialTheme.typography.labelSmall,color = color)
                val notes = state.liveEvents.filter { e ->
                    group.any { t ->
                        (id == null || t.id == id) && (e.trackId == t.id || (e.trackId == null && t.legacy &&
                            if (t.role == TrackRole.Drums) e.drum != null
                            else e.drum == null && e.voice == t.role.voice()))
                    } && e.start+e.duration > start && e.start < start+span
                }
                Canvas(Modifier.fillMaxWidth().height(if (id == null) 60.dp else 48.dp)
                    .background(AppColors.plotBackground)
                    .clickable(onClick = open)
                    .semantics { contentDescription = "${role.name} track visualization. Open Tracks" }) {
                    val w = size.width
                    val h = size.height
                    if (playing) {
                        val currentBar = kotlin.math.floor(state.playTick/bar)*bar
                        val left = ((currentBar-start)/span).toFloat().coerceIn(0f,1f)*w
                        val right = ((currentBar+bar-start)/span).toFloat().coerceIn(0f,1f)*w
                        if (right > left) drawRect(color.copy(alpha = 0.09f),Offset(left,0f),Size(right-left,h))
                    }
                    // Beat lines and bar lines share the same score clock as the notes.
                    val firstBeat = kotlin.math.floor(start/QUARTER).toLong()
                    val lastBeat = kotlin.math.ceil((start+span)/QUARTER).toLong()
                    for (beat in firstBeat..lastBeat) {
                        val x = ((beat*QUARTER-start)/span).toFloat()*w
                        if (x < 0f || x > w) continue
                        val isBar = (beat*QUARTER) % config.meter.ticks == 0L
                        drawLine(if (isBar) AppColors.plotBarGrid else AppColors.plotGrid,
                            Offset(x,0f),Offset(x,h),if (isBar) 1.5.dp.toPx() else 0.7.dp.toPx())
                    }
                    for (e in notes) {
                        val (left,right) = noteWindowBounds(e.start,e.duration,start,span) ?: continue
                        val fraction = if (role == TrackRole.Drums) {
                            (e.drum?.ordinal ?: 0).toFloat()/Drum.entries.size
                        } else {
                            val range = if (role == TrackRole.Bass) 24..60 else 48..88
                            (range.last-e.pitch).toFloat()/(range.last-range.first)
                        }.coerceIn(0f,1f)
                        val height = (if (role == TrackRole.Drums) 5.dp else 7.dp).toPx().coerceAtMost(h)
                        val y = (fraction*(h-height)).coerceIn(0f,h-height)
                        val x = left*w
                        val width = ((right-left)*w).coerceAtLeast(0f)
                        if (width <= 0f) continue
                        val sounding = playing && e.start <= state.playTick && state.playTick < e.start+e.duration
                        val noteColor = if (sounding) lerp(color,AppColors.cursorLight,0.35f) else color
                        drawRect(noteColor,Offset(x,y),Size(width,height))
                    }
                    if (playing) {
                        val x = w*0.25f
                        drawLine(AppColors.cursorLight,Offset(x,0f),Offset(x,h),1.5.dp.toPx())
                    }
                }
            }
        }
    }
}

private fun TrackParticipation.label() = when(this) {
    TrackParticipation.Auto -> "Follow arrangement"
    TrackParticipation.On -> "Play"
    TrackParticipation.Off -> "Mute"
}

@Composable private fun ParticipationMark(mode: TrackParticipation, tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val u = size.minDimension/24f
        fun p(x: Float,y: Float) = Offset(x*u,y*u)
        fun line(x: Float,y: Float,a: Float,b: Float) =
            drawLine(tint,p(x,y),p(a,b),1.8f*u,cap = StrokeCap.Round)
        if (mode == TrackParticipation.Auto) {
            val path = Path().apply {
                moveTo(3*u,17*u); cubicTo(8*u,17*u,7*u,7*u,13*u,7*u); lineTo(20*u,7*u)
            }
            drawPath(path,tint,style = Stroke(1.8f*u))
            drawCircle(tint,2*u,p(3f,17f)); drawCircle(tint,2*u,p(20f,7f))
        } else {
            val speaker = Path().apply {
                moveTo(3*u,9*u); lineTo(7*u,9*u); lineTo(12*u,5*u)
                lineTo(12*u,19*u); lineTo(7*u,15*u); lineTo(3*u,15*u); close()
            }
            drawPath(speaker,tint)
            if (mode == TrackParticipation.On) {
                drawArc(tint,-55f,110f,false,p(9f,7f),Size(10*u,10*u),style = Stroke(1.7f*u))
                drawArc(tint,-55f,110f,false,p(7f,3f),Size(16*u,18*u),style = Stroke(1.7f*u))
            } else {
                line(15f,9f,21f,15f); line(21f,9f,15f,15f)
            }
        }
    }
}

@Composable private fun SectionParticipationGrid(track: MusicTrack, change: (MusicTrack)->Unit) {
    val modes = listOf(TrackParticipation.Auto,TrackParticipation.On,TrackParticipation.Off)
    val shortNames = mapOf(SectionType.Intro to "In",SectionType.Main to "Main",SectionType.Build to "Build",
        SectionType.Drop to "Drop",SectionType.Breakdown to "Break",SectionType.Return to "Ret")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            SectionType.entries.forEach { section ->
                Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(shortNames.getValue(section),style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,modifier = Modifier.semantics { contentDescription = section.name })
                    modes.forEach { mode ->
                        val active = track.sectionParticipation(section) == mode
                        val background = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        val tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        Box(Modifier.fillMaxWidth().height(42.dp).clip(MaterialTheme.shapes.small)
                            .background(background).selectable(selected = active,role = Role.RadioButton,
                                onClick = { change(track.withSectionParticipation(section,mode)) })
                            .semantics { contentDescription = "${section.name} · ${mode.label()}" },
                            contentAlignment = Alignment.Center) { ParticipationMark(mode,tint) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            modes.forEach { mode ->
                Row(Modifier.weight(if (mode == TrackParticipation.Auto) 1.8f else 0.8f),
                    verticalAlignment = Alignment.CenterVertically) {
                    ParticipationMark(mode,MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(mode.label(),style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable private fun TrackEditor(c: GenerationConfig, selected: String?, select: (String?)->Unit,
    change: (GenerationConfig)->Unit) {
    val tracks = c.resolvedTracks()
    var expandedRoles by remember { mutableStateOf(trackRoleOrder.toSet()) }
    fun save(list: List<MusicTrack>) {
        fun legacySound(id: String, fallback: Instrument) =
            list.firstOrNull { it.id == id && it.legacy }?.instrument ?: fallback
        change(c.copy(tracks = list, melody = legacySound("melody",c.melody),
            bass = legacySound("bass",c.bass), harmony = legacySound("harmony",c.harmony)))
    }
    fun update(t: MusicTrack) = save(tracks.map { if (it.id == t.id) t else it })
    val t = tracks.firstOrNull { it.id == selected }
    if (t == null) {
        Text("Tracks can share a role and play independently.")
        val breaks = c.breakSettings
        fun updateBreaks(next: BreakSettings) {
            val updated = c.copy(breakSettings = next)
            change(if (next.enabled || next.allowEvolution) updated.withBreakTrack() else updated)
        }
        val canAddBreak = tracks.any { it.id == BREAK_TRACK } || tracks.size < MAX_TRACKS
        Toggle("Break playback",breaks.enabled,enabled = canAddBreak) { updateBreaks(breaks.copy(enabled = it)) }
        Toggle("Allow breaks in Evolution",breaks.allowEvolution,enabled = canAddBreak) {
            updateBreaks(breaks.copy(allowEvolution = it))
        }
        if (!canAddBreak) Text("Free a track to add break playback.",style = MaterialTheme.typography.bodySmall)
        if (breaks.enabled || breaks.allowEvolution) SubControls {
            FieldLabel("Break source")
            Choices { BreakSource.entries.forEach { source ->
                Choice(source.label,breaks.source == source) { updateBreaks(breaks.copy(source = source)) }
            } }
            if (breaks.source == BreakSource.EatMe) Text("Requires the Acoustic break recordings pack.",
                style = MaterialTheme.typography.bodySmall)
            SliderSetting("Break intensity",breaks.intensity,0f..1f) { updateBreaks(breaks.copy(intensity = it)) }
            SliderSetting("Slice variation",breaks.variation,0f..1f) { updateBreaks(breaks.copy(variation = it)) }
            AdvancedControls("break slices") {
                SubControls {
                    SliderSetting("Slice length",breaks.sliceLength,0.2f..1f) { updateBreaks(breaks.copy(sliceLength = it)) }
                    SliderSetting("Pitch (semitones)",breaks.pitch,-5f..5f) { updateBreaks(breaks.copy(pitch = it)) }
                    SliderSetting("Fade (ms)",breaks.fadeMs,1f..30f) { updateBreaks(breaks.copy(fadeMs = it)) }
                }
            }
        }
        val detail = c.dnbDrumDetail
        Toggle("DnB drum detail",detail.enabled) { change(c.copy(dnbDrumDetail = detail.copy(enabled = it))) }
        if (detail.enabled) SubControls {
            Text("Applies to DnB grooves. Main kicks and snares stay on the grid.",
                style = MaterialTheme.typography.bodySmall)
            SliderSetting("Groove intensity",detail.intensity,0f..1f) {
                change(c.copy(dnbDrumDetail = detail.copy(intensity = it)))
            }
            SliderSetting("Fill frequency",detail.fills,0f..1f) {
                change(c.copy(dnbDrumDetail = detail.copy(fills = it)))
            }
            AdvancedControls("drum timing") {
                SubControls {
                    SliderSetting("Swing",detail.swing,0f..0.45f) {
                        change(c.copy(dnbDrumDetail = detail.copy(swing = it)))
                    }
                    SliderSetting("Timing variation",detail.timing,0f..1f) {
                        change(c.copy(dnbDrumDetail = detail.copy(timing = it)))
                    }
                    SliderSetting("Ghost notes",detail.ghosts,0f..1f) {
                        change(c.copy(dnbDrumDetail = detail.copy(ghosts = it)))
                    }
                }
            }
        }
        AdvancedControls("shared drum sound") {
            SubControls {
                Text("These settings apply to all drum tracks.")
                FieldLabel("Drum kit")
                Choices { DrumKit.entries.forEach { kit ->
                    Choice(kit.name,c.drumKit == kit) { change(c.copy(drumKit = kit)) }
                } }
                SliderSetting("Percussion brightness",c.drumTone,0f..1f) { change(c.copy(drumTone = it)) }
                SliderSetting("Drum variation",c.drumVariation,0f..1f) { change(c.copy(drumVariation = it)) }
                if (c.soloDrum != null) {
                    Text("This preset has a legacy percussion solo enabled.")
                    TextButton(onClick = { change(c.copy(soloDrum = null)) }) { Text("Clear solo") }
                }
                AdvancedControls("legacy drum levels") {
                    SubControls {
                        Drum.entries.forEach { part ->
                            SliderSetting(part.name,c.drumLevels[part] ?: 1.0,0f..1f) {
                                change(c.copy(drumLevels = c.drumLevels + (part to it)))
                            }
                        }
                    }
                }
            }
        }
        AdvancedControls("role buses and shared returns") {
            SubControls {
                TrackRole.entries.forEach { role ->
                    SliderSetting("${role.name} bus",c.trackMix.roleGains[role] ?: 1.0,0f..1.5f) {
                        change(c.copy(trackMix = c.trackMix.copy(roleGains = c.trackMix.roleGains+(role to it))))
                    }
                }
                SliderSetting("Reverb return",c.trackMix.reverbReturn,0f..1f) {
                    change(c.copy(trackMix = c.trackMix.copy(reverbReturn = it)))
                }
                SliderSetting("Delay return",c.trackMix.delayReturn,0f..1f) {
                    change(c.copy(trackMix = c.trackMix.copy(delayReturn = it)))
                }
            }
        }
        trackRoleOrder.forEach { role ->
            val group = tracks.filter { it.role == role }
            if (group.isNotEmpty()) {
                val color = trackColor(role)
                Row(Modifier.fillMaxWidth().clickable {
                    expandedRoles = if (role in expandedRoles) expandedRoles-role else expandedRoles+role
                }.padding(vertical = 6.dp),verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (role in expandedRoles) "▾" else "▸",color = color)
                    Canvas(Modifier.size(8.dp)) { drawCircle(color) }
                    Text("${role.name} · ${group.size}",style = MaterialTheme.typography.labelLarge)
                }
                if (role in expandedRoles) group.forEach { track ->
                    OutlinedButton(onClick = { select(track.id) },modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Canvas(Modifier.size(8.dp)) { drawCircle(color) }
                            Text(track.name,Modifier.weight(1f))
                            Text(track.participation.name,style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (tracks.size < MAX_TRACKS) {
            FieldLabel("Add track")
            Choices { TrackRole.entries.forEach { role ->
                Choice(role.name,false) {
                    val added = newTrack(role,tracks)
                    save(tracks+added); select(added.id)
                }
            } }
        } else Text("Track limit reached.")
        return
    }
    var trackName by remember(t.id) { mutableStateOf(t.name) }
    OutlinedTextField(value = trackName,onValueChange = {
        trackName = it.take(48)
        if (trackName.isNotBlank()) update(t.copy(name = trackName))
    },label = { Text("Track name") })
    if (t.id == BREAK_TRACK) {
        Text("The break source and slices are configured in the track list.")
        FieldLabel("Participation")
        Choices { TrackParticipation.entries.forEach { Choice(it.name,t.participation == it) { update(t.copy(participation = it)) } } }
        if (t.participation == TrackParticipation.Auto) SubControls { SectionParticipationGrid(t) { update(it) } }
        SliderSetting("Level",t.instrument.gain,0f..1f) { update(t.copy(instrument = t.instrument.copy(gain = it))) }
        SliderSetting("Pan",t.instrument.pan,-1f..1f) { update(t.copy(instrument = t.instrument.copy(pan = it))) }
        return
    }
    if (t.role != TrackRole.Drums) {
        FieldLabel("Sound")
        var soundMenu by remember(t.id) { mutableStateOf(false) }
        val selected = InstrumentLibrary.sounds.firstOrNull { it.id == InstrumentLibrary.id(t.instrument) }
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { soundMenu = true },modifier = Modifier.weight(1f)) {
                Text(t.instrument.bassDesign.patch?.label?.takeIf {
                    t.instrument.sample == null && t.instrument.timbre == SynthTimbre.FoundationMid
                } ?: selected?.label ?: InstrumentLibrary.id(t.instrument))
            }
            ActionIcon(Glyph.Volume,"Preview selected sound") { Tunes.controller.previewTrack(t,c) }
        }
        if (soundMenu) InstrumentBrowser(onDismiss = { soundMenu = false }, onSelect = { sound ->
            update(t.copy(instrument = t.instrument.withSoundFrom(sound.instrument)))
            soundMenu = false
        })
    } else Text("Synthesized drum kit")
    FieldLabel("Role")
    Choices { TrackRole.entries.forEach { Choice(it.name,t.role == it) { update(t.copy(role = it,legacy = false)) } } }
    FieldLabel("Participation")
    Choices { TrackParticipation.entries.forEach { Choice(it.name,t.participation == it) { update(t.copy(participation = it)) } } }
    SubControls {
        Text(when (t.participation) {
            TrackParticipation.Auto -> "The arrangement decides when this track plays. Set exceptions below."
            TrackParticipation.On -> "This track plays in every section."
            TrackParticipation.Off -> "This track is muted in every section."
        },style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (t.participation == TrackParticipation.Auto) {
            FieldLabel("Section participation")
            Text("Choose a state for each section.",style = MaterialTheme.typography.bodySmall)
            SectionParticipationGrid(t) { update(it) }
        }
    }
    if (t.role == TrackRole.Drums) SubControls {
        FieldLabel("Drum parts")
        Text("All parts uses the full groove. Select individual parts to share its timing.")
        Toggle("All parts",t.drumParts.isEmpty()) { update(t.copy(drumParts = if (it) emptySet() else setOf(Drum.Kick))) }
        if (t.drumParts.isNotEmpty()) SubControls {
            Drum.entries.forEach { part ->
                Toggle(part.name,part in t.drumParts) { on ->
                    val parts = if (on) t.drumParts+part else t.drumParts-part
                    if (parts.isNotEmpty()) update(t.copy(drumParts = parts))
                }
            }
        }
    }
    FieldLabel("Generate notes")
    var sourceMenu by remember(t.id) { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { sourceMenu = true },modifier = Modifier.fillMaxWidth()) {
            Text(t.follows?.let { id -> tracks.firstOrNull { it.id == id }?.let { "Follow ${it.name}" } }
                ?: "Independent",Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = sourceMenu,onDismissRequest = { sourceMenu = false }) {
            DropdownMenuItem(text = { Text("Independent") },onClick = {
                update(t.copy(follows = null)); sourceMenu = false
            })
            tracks.filter { it.id != t.id && it.follows == null }.forEach { source ->
                DropdownMenuItem(text = { Text("Follow ${source.name}") },onClick = {
                    update(t.copy(follows = source.id)); sourceMenu = false
                })
            }
        }
    }
    SubControls {
        if (t.follows == null) {
            Text("Generate a separate part using the settings below.",style = MaterialTheme.typography.bodySmall)
            if (t.role == TrackRole.Melody && c.melodyEngine == MelodyEngine.Phrase) {
                FieldLabel("Melody part")
                Choices { MelodyPart.entries.forEach { Choice(it.name,t.melodyPart == it) { update(t.copy(melodyPart = it)) } } }
                SubControls {
                    Text(when (t.melodyPart) {
                        MelodyPart.Hook -> "Repeats and develops a main idea."
                        MelodyPart.Answer -> "Uses gaps in the other melody parts."
                        MelodyPart.Flow -> "Favors longer notes for a flowing line."
                    },style = MaterialTheme.typography.bodySmall)
                }
            }
            if (t.role == TrackRole.Drums) {
                FieldLabel("Groove")
                Choices { DrumGroove.entries.forEach { Choice(it.name,(t.drumGroove ?: c.drumGroove) == it) { update(t.copy(drumGroove = it)) } } }
            } else {
                if (t.role == TrackRole.Bass) {
                    FieldLabel("Bass pattern")
                    Choices { BassPattern.entries.forEach { Choice(it.name,(t.bassPattern ?: c.bassPattern) == it) { update(t.copy(bassPattern = it)) } } }
                }
                if (t.role == TrackRole.Harmony) {
                    FieldLabel("Texture")
                    Choices { Texture.entries.forEach { Choice(it.name,(t.texture ?: c.texture) == it) { update(t.copy(texture = it)) } } }
                }
                Toggle("Custom density",t.density != null) { update(t.copy(density = if (it) c.density else null)) }
                if (t.density != null) SubControls {
                    SliderSetting("Density",t.density,0f..1f) { update(t.copy(density = it)) }
                }
            }
        } else {
            Text("Uses the selected track's notes. Transpose below to change the pitch.",style = MaterialTheme.typography.bodySmall)
        }
    }
    SliderSetting("Transpose (semitones)",t.transpose.toDouble(),-24f..24f) { update(t.copy(transpose = it.roundToInt())) }
    SliderSetting("Gain",t.instrument.gain,0f..1f) { update(t.copy(instrument = t.instrument.copy(gain = it))) }
    if (t.role == TrackRole.Drums)
        SliderSetting("Pan",t.instrument.pan,-1f..1f) { update(t.copy(instrument = t.instrument.copy(pan = it))) }
    if (t.instrument.sample != null || t.instrument.timbre != SynthTimbre.FoundationSub)
        SliderSetting("Low-pass cutoff",t.instrument.cutoff,40f..20000f) { update(t.copy(instrument = t.instrument.copy(cutoff = it))) }
    if (t.instrument.sample == null && t.instrument.timbre == SynthTimbre.FoundationMid)
        BassDesignControls(t.instrument) { update(t.copy(instrument = it)) }
    if (t.role != TrackRole.Drums) {
        AdvancedControls("sound shaping") {
          SubControls {
            SpatialSoundControls(t.instrument,{ update(t.copy(instrument = it)) })
            if (t.instrument.sample == null && t.instrument.timbre == SynthTimbre.Basic) {
                FieldLabel("Waveform")
                Choices { Wave.entries.forEach { wave ->
                    Choice(wave.name,t.instrument.wave == wave) {
                        update(t.copy(instrument = t.instrument.copy(wave = wave)))
                    }
                } }
            }
            SliderSetting("Octave",t.instrument.octave.toDouble(),-2f..2f) { update(t.copy(instrument = t.instrument.copy(octave = it.roundToInt()))) }
            if (t.instrument.sample != null || t.instrument.timbre !in setOf(SynthTimbre.FoundationSub,SynthTimbre.FoundationMid))
                SliderSetting("Harmonic content",t.instrument.harmonicContent,0f..1f) { update(t.copy(instrument = t.instrument.copy(harmonicContent = it))) }
            SliderSetting("Attack",t.instrument.envelope.attack,0.001f..2f) { update(t.copy(instrument = t.instrument.copy(envelope = t.instrument.envelope.copy(attack = it)))) }
            SliderSetting("Decay",t.instrument.envelope.decay,0.001f..2f) { update(t.copy(instrument = t.instrument.copy(envelope = t.instrument.envelope.copy(decay = it)))) }
            SliderSetting("Sustain",t.instrument.envelope.sustain,0f..1f) { update(t.copy(instrument = t.instrument.copy(envelope = t.instrument.envelope.copy(sustain = it)))) }
            SliderSetting("Release",t.instrument.envelope.release,0.005f..3f) { update(t.copy(instrument = t.instrument.copy(envelope = t.instrument.envelope.copy(release = it)))) }
          }
        }
    }
    if (t.instrument.effects.echo > 0 || t.instrument.effects.reverb > 0) {
        AdvancedControls("existing track effects") {
            SubControls {
                Text("These effects are saved with this track. Shared sends are available below.",
                    style = MaterialTheme.typography.bodySmall)
                EffectsEditor(t.instrument.effects,{ update(t.copy(instrument = t.instrument.copy(effects = it))) })
            }
        }
    }
    if (t.role != TrackRole.Drums) {
        SliderSetting("Chorus mix",t.instrument.chorus.mix,0f..1f) {
            update(t.copy(instrument = t.instrument.copy(chorus = t.instrument.chorus.copy(mix = it))))
        }
        if (t.instrument.chorus.mix > 0) SubControls {
            SliderSetting("Rate (Hz)",t.instrument.chorus.rateHz,0.1f..5f) {
                update(t.copy(instrument = t.instrument.copy(chorus = t.instrument.chorus.copy(rateHz = it))))
            }
            SliderSetting("Depth (ms)",t.instrument.chorus.depthMs,0.1f..8f) {
                update(t.copy(instrument = t.instrument.copy(chorus = t.instrument.chorus.copy(depthMs = it))))
            }
        }
    }
    FieldLabel("Shared effects sends")
    SubControls {
        SliderSetting("Reverb send",t.reverbSend,0f..1f) { update(t.copy(reverbSend = it)) }
        SliderSetting("Delay send",t.delaySend,0f..1f) { update(t.copy(delaySend = it)) }
    }
    Toggle("Track EQ override",t.eq != null) { update(t.copy(eq = if (it) TrackEq() else null)) }
    if (t.eq != null) SubControls { EqEditor(t.eq) { update(t.copy(eq = it)) } }
    if (t.role == TrackRole.Bass) {
        Toggle("Ducking depth override",t.duckDepthDb != null) { update(t.copy(duckDepthDb = if (it) c.trackMix.dynamics.duck.depthDb else null)) }
        if (t.duckDepthDb != null) SubControls {
            SliderSetting("Depth (dB)",t.duckDepthDb,0f..18f) { update(t.copy(duckDepthDb = it)) }
        }
    }
    FieldLabel("Track evolution")
    Choices { TrackEvolution.entries.forEach { Choice(it.name,t.evolution == it) { update(t.copy(evolution = it)) } } }
    if (t.evolution == TrackEvolution.Evolving) SubControls {
        Text("Role defaults apply unless a track override is set.")
        var roleDefaults by remember(t.id) { mutableStateOf(false) }
        Choices {
            Choice("Track overrides",!roleDefaults) { roleDefaults = false }
            Choice("Role defaults",roleDefaults) { roleDefaults = true }
        }
        val roleRules = c.evolution.roleRules[t.role].orEmpty()
        val keys = when (t.role) {
            TrackRole.Drums -> listOf(EvolutionKey.DrumLevel,EvolutionKey.DrumPan)
            TrackRole.Bass -> listOf(EvolutionKey.BassGain,EvolutionKey.BassPan,EvolutionKey.BassCutoff,EvolutionKey.BassSound) +
                listOfNotNull(EvolutionKey.BassArticulation.takeIf { t.instrument.bassDesign.patch != null })
            TrackRole.Harmony,TrackRole.Atmosphere -> listOf(EvolutionKey.HarmonyGain,EvolutionKey.HarmonyPan,EvolutionKey.HarmonyCutoff,EvolutionKey.HarmonySound)
            else -> listOf(EvolutionKey.MelodyGain,EvolutionKey.MelodyPan,EvolutionKey.MelodyCutoff,EvolutionKey.MelodySound)
        }
        (keys + trackEffectKeys(t.role) + listOf(EvolutionKey.EqLow,EvolutionKey.EqMid,EvolutionKey.EqHigh,EvolutionKey.ReverbSend,EvolutionKey.DelaySend) +
            listOfNotNull(EvolutionKey.ChorusMix.takeIf { t.role != TrackRole.Drums })).forEach { key ->
            val rules = if (roleDefaults) roleRules else t.evolutionRules
            val rule = rules[key]
            fun setRule(value: EvolutionRule?) {
                val next = if (value == null) rules-key else rules+(key to value)
                if (roleDefaults) change(c.copy(evolution = c.evolution.copy(
                    roleRules = c.evolution.roleRules+(t.role to next))))
                else update(t.copy(evolutionRules = next))
            }
            Text(key.name,style = MaterialTheme.typography.labelMedium)
            Choices {
                Choice("Inherit",rule == null) { setRule(null) }
                val modes = if (key in EvolutionValues.switchable || key in setOf(EvolutionKey.ChorusMix,
                    EvolutionKey.ReverbSend,EvolutionKey.DelaySend)) EvolutionMode.entries
                    else listOf(EvolutionMode.Evolving,EvolutionMode.Fixed)
                modes.forEach { mode ->
                    Choice(mode.name,rule?.mode == mode) { setRule((rule ?: EvolutionRule()).copy(mode = mode)) }
                }
            }
            if (rule?.mode == EvolutionMode.Evolving) SubControls {
                Toggle("Allow inactive values",rule.allowInactive) { setRule(rule.copy(allowInactive = it)) }
                if (key.maximum > key.minimum && key !in setOf(EvolutionKey.BassSound,EvolutionKey.HarmonySound,EvolutionKey.MelodySound,EvolutionKey.BassArticulation)) {
                    val low = rule.low ?: key.minimum
                    val high = rule.high ?: key.maximum
                    val range = key.minimum.toFloat()..key.maximum.toFloat()
                    SliderSetting("Minimum",low,range) { setRule(rule.copy(low = it.coerceAtMost(high))) }
                    SliderSetting("Maximum",high,range) { setRule(rule.copy(high = it.coerceAtLeast(low))) }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val index = tracks.indexOfFirst { it.id == t.id }
        OutlinedButton(enabled = index > 0,onClick = {
            val reordered = tracks.toMutableList()
            reordered.removeAt(index); reordered.add(index-1,t); save(reordered)
        }) { Text("Move up") }
        OutlinedButton(enabled = index < tracks.lastIndex,onClick = {
            val reordered = tracks.toMutableList()
            reordered.removeAt(index); reordered.add(index+1,t); save(reordered)
        }) { Text("Move down") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tracks.size < MAX_TRACKS) OutlinedButton(onClick = {
            val copy = t.copy(id = newTrack(t.role,tracks).id,name = "${t.name} copy",legacy = false)
            save(tracks+copy); select(copy.id)
        }) { Text("Duplicate") }
        OutlinedButton(onClick = {
            save(tracks.filterNot { it.id == t.id }.map { if (it.follows == t.id) it.copy(follows = null) else it })
            select(null)
        }) { Text("Remove") }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTimeDividers(
    start: Double, bar: Double, span: Double, sections: List<VisibleSection>
) {
    barDividers(start,bar,span).forEach { position ->
        val x = position*size.width
        drawLine(AppColors.plotBarGrid,Offset(x,0f),Offset(x,size.height),2.dp.toPx())
    }
    sections.filter { it.begins && it.start.toDouble() in start..(start+span) }.forEach { section ->
        val x = ((section.start-start)/span*size.width).toFloat()
        drawLine(lerp(sectionColor(section.type),AppColors.onSurface,0.4f),
            Offset(x,0f),Offset(x,size.height),3.dp.toPx())
    }
}

/** Shared browser for track sounds and custom Evolution sets. */
@Composable private fun InstrumentBrowser(onDismiss: () -> Unit, onSelect: (LibrarySound) -> Unit,
    selectedIds: Set<String>? = null) {
    val status by SoundPacks.status.collectAsState()
    val favorites by Tunes.controller.favoriteSounds.collectAsState()
    var query by remember { mutableStateOf("") }
    var family by remember { mutableStateOf<SoundFamily?>(null) }
    var onlyFavorites by remember { mutableStateOf(false) }
    var audition by remember { mutableStateOf<LibrarySound?>(null) }
    val selection = selectedIds.orEmpty()
    val sounds = InstrumentLibrary.sounds.filter {
        (family == null || it.family == family) && (!onlyFavorites || it.id in favorites) &&
            (query.isBlank() || it.label.contains(query.trim(),ignoreCase = true) ||
                it.family.name.contains(query.trim(),ignoreCase = true))
    }
    Dialog(onDismissRequest = onDismiss,properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(12.dp).heightIn(max = 650.dp),shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text("Instrument library",Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
                OutlinedTextField(query,{ query = it },label = { Text("Search sounds") },singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Choices {
                    Choice("All",family == null) { family = null }
                    SoundFamily.entries.forEach { f -> Choice(f.name,family == f) { family = f } }
                    Choice("Favorites",onlyFavorites) { onlyFavorites = !onlyFavorites }
                }
                if (sounds.isEmpty()) Text("No matching sounds")
                LazyColumn(Modifier.fillMaxWidth().weight(1f,fill = false)) {
                    items(sounds,key = { it.id }) { sound ->
                        val available = InstrumentLibrary.available(sound,status.installed)
                        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(sound.label,style = MaterialTheme.typography.titleSmall)
                                    Text(sound.family.name + if (available) "" else " · Download required",
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { Tunes.controller.toggleFavorite(sound.id) }) {
                                    Text(if (sound.id in favorites) "★" else "☆")
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (available) {
                                    TextButton(onClick = { Tunes.controller.preview(sound) }) { Text("Preview") }
                                    TextButton(onClick = { onSelect(sound) }) {
                                        Text(if (selectedIds == null) "Select" else if (sound.id in selection) "Remove" else "Add")
                                    }
                                } else TextButton(enabled = status.busy == null,onClick = {
                                    sound.pack?.let { SoundPacks.download(it) }
                                }) { Text(if (status.busy == sound.pack) "Downloading…" else "Download pack") }
                            }
                        }
                        HorizontalDivider()
                    }
                }
                status.message?.let { Text(it,style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
