package elliptic

import kotlin.test.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PhraseMelodyTest {
    private val engine = CompositionEngine()
    private fun melody(segment: Segment, id: String) = segment.events.filter { it.trackId == id }
    private fun assertMonophonic(notes: List<ScoreEvent>) {
        assertTrue(notes.all { it.duration > 0 && it.pitch in 0..127 })
        assertTrue(notes.zipWithNext().all { (a,b) -> a.start+a.duration <= b.start },
            "Melody notes must not overlap")
    }

    @Test fun factoryPresetsUsePhrase() {
        val presets = FactoryPresets.all
        assertEquals(MelodyEngine.Phrase,presets.getValue("Deep House").melodyEngine)
        assertEquals(MelodyEngine.Phrase,presets.getValue("Liquid DnB (Legacy)").melodyEngine)
        assertEquals(MelodyEngine.Phrase,presets.getValue("Japanese Chill Hop").melodyEngine)
        assertTrue(presets.filterKeys { it !in (setOf("Deep House","Liquid DnB (Legacy)","Atmospheric Liquid DnB","Japanese Chill Hop") + modernDnbNames + breakStyleNames + keyboardPresetNames) }
            .values.all { it.validated().melodyEngine == MelodyEngine.Phrase })
        val house = presets.getValue("Deep House")
        assertEquals(MelodyPart.Answer,house.tracks!!.first { it.id == "vocal" }.melodyPart)
        assertTrue(presets.getValue("Liquid DnB (Legacy)").tracks!!.filter { it.role == TrackRole.Melody }
            .all { it.melodyPart == MelodyPart.Flow })
    }

    @Test fun deterministicAcrossSectionsAndMeters() {
        for (name in listOf("Deep House","Liquid DnB (Legacy)")) {
            for (meter in listOf(Meter(),Meter(7,8,listOf(2,2,3)))) {
                val c = FactoryPresets.all.getValue(name).copy(meter = meter)
                var a = engine.initial(c.seed)
                var b = engine.initial(c.seed)
                repeat(32) {
                    val first = engine.generate(c,a)
                    val second = engine.generate(c,b)
                    assertEquals(first,second)
                    for (track in c.tracks!!.filter { it.role == TrackRole.Melody }) {
                        val notes = melody(first,track.id)
                        assertMonophonic(notes)
                        val start = a.bar*meter.ticks
                        val end = start+c.phraseBars.toLong()*meter.ticks
                        assertTrue(notes.all { it.start >= start && it.start+it.duration <= end })
                    }
                    a = first.next
                    b = second.next
                }
            }
        }
    }

    @Test fun hookAndAnswerAreIndependentAndCoordinate() {
        val c = FactoryPresets.all.getValue("Deep House")
        val tracks = c.tracks!!
        val reordered = c.copy(tracks = tracks.reversed())
        val muted = c.copy(tracks = tracks.map {
            if (it.id == "kick") it.copy(participation = TrackParticipation.Off) else it
        })
        var a = engine.initial(c.seed)
        var b = engine.initial(c.seed)
        var d = engine.initial(c.seed)
        var heardHook = false
        var heardAnswer = false
        repeat(32) {
            val x = engine.generate(c,a)
            val y = engine.generate(reordered,b)
            val z = engine.generate(muted,d)
            for (id in listOf("hook","vocal")) {
                assertEquals(melody(x,id),melody(y,id))
                assertEquals(melody(x,id),melody(z,id))
            }
            val hook = melody(x,"hook")
            val answer = melody(x,"vocal")
            heardHook = heardHook || hook.isNotEmpty()
            heardAnswer = heardAnswer || answer.isNotEmpty()
            assertTrue(answer.none { n -> hook.any { it.start < n.start+n.duration && it.start+it.duration > n.start } })
            a = x.next; b = y.next; d = z.next
        }
        assertTrue(heardHook)
        assertTrue(heardAnswer)
    }

    @Test fun motifReturnsAndStandaloneWorks() {
        val c = GenerationConfig(melodyEngine = MelodyEngine.Phrase,arrangement = ArrangementSettings(enabled = false),
            variation = 0.0,motifBars = 2,phraseBars = 4,restChance = 0.15)
        val first = engine.generate(c,engine.initial(c.seed))
        val second = engine.generate(c,first.next)
        val a = first.next.melodyStates.getValue("melody").motif
        val b = second.next.melodyStates.getValue("melody").motif
        assertTrue(a.isNotEmpty())
        assertEquals(a,b)
        assertMonophonic(first.events.filter { it.voice == Voice.Melody })
        assertEquals(2L,second.next.melodyStates.getValue("melody").phrase)
    }

    @Test fun savedSettingsMigrateAndRoundTrip() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = json.decodeFromString<GenerationConfig>("""{"tonic":2}""")
        assertEquals(MelodyEngine.Phrase,old.validated().melodyEngine)
        val c = FactoryPresets.all.getValue("Deep House")
        assertEquals(c,json.decodeFromString<GenerationConfig>(json.encodeToString(c)))
        val legacy = c.copy(melodyEngine = MelodyEngine.Legacy)
        assertEquals(engine.generate(legacy,engine.initial(legacy.seed)),
            engine.generate(legacy.validated(),engine.initial(legacy.seed)))
    }

    @Test fun editsResetOnlyRelevantMelodyMemory() {
        val c = FactoryPresets.all.getValue("Deep House")
        val states = engine.generate(c,engine.initial(c.seed)).next.melodyStates
        val renamed = c.copy(tracks = c.tracks!!.reversed().map { it.copy(name = it.name+" renamed") })
        assertEquals(states,retainedMelodyStates(c,renamed,states))
        val changed = c.copy(tracks = c.tracks!!.map {
            if (it.id == "vocal") it.copy(melodyPart = MelodyPart.Flow) else it
        })
        assertEquals(states.keys - "vocal",retainedMelodyStates(c,changed,states).keys)
        assertTrue(retainedMelodyStates(c,c.copy(contour = Contour.Valley),states).isEmpty())
    }

    @Test fun followersStillCopyMutedSource() {
        val base = FactoryPresets.all.getValue("Deep House")
        val hook = base.tracks!!.first { it.id == "hook" }
        val c = base.copy(arrangement = base.arrangement.copy(enabled = false),tracks = listOf(
            hook.copy(participation = TrackParticipation.Off),
            hook.copy(id = "double",follows = "hook",transpose = 12,participation = TrackParticipation.On)))
        val result = engine.generate(c,engine.initial(c.seed))
        assertTrue(melody(result,"hook").isEmpty())
        val source = c.copy(tracks = listOf(hook.copy(participation = TrackParticipation.On)))
        val original = melody(engine.generate(source,engine.initial(c.seed)),"hook")
        assertTrue(original.isNotEmpty())
        assertEquals(original.map { it.start to (it.pitch+12).coerceIn(0,127) },
            melody(result,"double").map { it.start to it.pitch })
    }
}
