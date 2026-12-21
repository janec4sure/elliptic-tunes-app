package elliptic

import kotlin.test.*

class ArrangementTest {
    @Test fun timelineAndThemeSurviveCycles() {
        val config = GenerationConfig()
        val engine = CompositionEngine()
        val first = engine.generate(config,engine.initial(config.seed))
        assertEquals(first,engine.generate(config,engine.initial(config.seed)))
        assertTrue(first.next.theme.isNotEmpty())
        val theme = first.next.theme
        var state = first.next
        repeat(config.arrangement.timeline().sumOf { it.phrases }) {
            val segment = engine.generate(config,state)
            assertEquals(theme,segment.next.theme)
            assertTrue(segment.events.all { it.duration > 0 && it.pitch in 0..127 && it.velocity in 0.0..1.0 })
            state = segment.next
        }
        assertEquals(1L,config.arrangement.position(state.bar,config.phraseBars).cycle)
        assertEquals(0,config.arrangement.position(state.bar,config.phraseBars).section)
    }
    @Test fun manualLayersAndDirection() {
        val section = ArrangementSection(SectionType.Breakdown,1,0.5,setOf(Voice.Harmony),false)
        val arrangement = ArrangementSettings(automatic = false,sections = listOf(section),direction = Direction.Uplifting)
        assertTrue(arrangement.level(section,0.9) > arrangement.level(section,0.1))
        val config = GenerationConfig(arrangement = arrangement)
        val events = CompositionEngine().generate(config,CompositionEngine().initial(42)).events
        assertTrue(events.all { it.voice == Voice.Harmony && it.drum == null })
    }
}
