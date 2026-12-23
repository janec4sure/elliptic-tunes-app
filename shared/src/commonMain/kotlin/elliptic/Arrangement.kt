package elliptic

import kotlinx.serialization.Serializable
import kotlin.math.sin
import kotlin.math.PI

@Serializable enum class ArrangementStyle { Ambient, Groove, Dance }
@Serializable enum class Direction { Steady, Uplifting, Descending, Waves }
@Serializable enum class SectionType { Intro, Main, Build, Drop, Breakdown, Return }
@Serializable enum class MusicalForm { StyleDefault, Ternary, Rondo, Variations, AABA, Blues, Progressive }
@Serializable enum class MixDirection { Maintain, Rise, Fall }
@Serializable data class MixingSettings(val enabled: Boolean = true, val bars: Int = 8,
    val direction: MixDirection = MixDirection.Maintain) {
    fun validated() = copy(bars = if (bars in listOf(4,8,16)) bars else 8)
}
@Serializable enum class ThemeUse { Hook, Answer, Variation, Fragment }
@Serializable data class ArrangementSection(
    val type: SectionType = SectionType.Main,
    val phrases: Int = 2,
    val energy: Double = 0.7,
    val layers: Set<Voice> = Voice.entries.toSet(),
    val drums: Boolean = true
)
@Serializable data class ArrangementSettings(
    val enabled: Boolean = true, val style: ArrangementStyle = ArrangementStyle.Groove,
    val energy: Double = 0.65, val direction: Direction = Direction.Waves,
    val automatic: Boolean = true, val form: MusicalForm = MusicalForm.StyleDefault, val sections: List<ArrangementSection> = emptyList()
) {
    fun validated() = copy(energy = energy.coerceIn(0.0,1.0),
        sections = sections.take(32).map { it.copy(phrases = it.phrases.coerceIn(1,8), energy = it.energy.coerceIn(0.0,1.0)) })
    fun timeline(): List<ArrangementSection> {
        if (!automatic && sections.isNotEmpty()) return sections
        if (form != MusicalForm.StyleDefault) {
            // Form templates use four-bar units.
            fun part(type: SectionType, phrases: Int, energy: Double) =
                ArrangementSection(type,phrases,energy,Voice.entries.toSet(),style != ArrangementStyle.Ambient)
            val a = part(SectionType.Main,4,0.7)
            val b = part(SectionType.Breakdown,2,0.5)
            return when(form) {
                MusicalForm.Ternary -> listOf(a,b,a.copy(type = SectionType.Return))
                MusicalForm.Rondo -> listOf(a,b,a,b.copy(energy = 0.6),a.copy(type = SectionType.Return))
                MusicalForm.Variations -> listOf(a,a.copy(energy = 0.75),a.copy(energy = 0.85),a.copy(type = SectionType.Return))
                MusicalForm.AABA -> listOf(a,a,b.copy(phrases = 4),a.copy(type = SectionType.Return))
                MusicalForm.Blues -> listOf(a.copy(phrases = 3))
                MusicalForm.Progressive -> listOf(a.copy(type = SectionType.Intro,energy = 0.35),
                    a,a.copy(type = SectionType.Build),a.copy(type = SectionType.Return,energy = 0.9))
                else -> listOf(a)
            }
        }
        fun section(t: SectionType, e: Double): ArrangementSection {
            val layers = when(t) {
                SectionType.Breakdown -> if (style == ArrangementStyle.Ambient)
                    setOf(Voice.Melody, Voice.Harmony) else Voice.entries.toSet()
                SectionType.Intro -> setOf(Voice.Melody, Voice.Harmony)
                SectionType.Build -> setOf(Voice.Melody, Voice.Harmony)
                else -> Voice.entries.toSet()
            }
            return ArrangementSection(t,2,e,layers,style != ArrangementStyle.Ambient)
        }
        if (style == ArrangementStyle.Ambient) {
            return listOf(section(SectionType.Intro,0.35), section(SectionType.Main,0.65),
                section(SectionType.Breakdown,0.3), section(SectionType.Main,0.7),
                section(SectionType.Return,0.85), section(SectionType.Breakdown,0.4),
                section(SectionType.Main,0.6), section(SectionType.Return,0.35)).map {
                it.copy(layers = if (it.type == SectionType.Main || it.type == SectionType.Return)
                    Voice.entries.toSet() else it.layers, drums = false)
            }
        }
        return listOf(section(SectionType.Intro,0.25), section(SectionType.Main,0.65),
            section(SectionType.Breakdown,0.2), section(SectionType.Build,0.7),
            section(if (style == ArrangementStyle.Dance) SectionType.Drop else SectionType.Main,0.95),
            section(SectionType.Main,0.75), section(SectionType.Breakdown,0.25),
            section(SectionType.Return,0.85))
    }
    fun level(section: ArrangementSection, progress: Double): Double {
        val shape = when(direction) {
            Direction.Steady -> 0.65
            Direction.Uplifting -> 0.25+0.75*progress
            Direction.Descending -> 1.0-0.75*progress
            Direction.Waves -> 0.65+0.35*sin(progress*PI*4)
        }
        return ((0.3+0.7*energy)*section.energy*(0.5+0.5*shape)).coerceIn(0.0,1.0)
    }
}

data class ThemeTone(val pitch: Int, val offset: Long, val duration: Int, val velocity: Double)
data class ArrangementPosition(val section: Int, val phrase: Int, val cycle: Long, val progress: Double)
fun ArrangementSettings.position(bar: Long, phraseBars: Int): ArrangementPosition {
    val sections = timeline()
    val total = sections.sumOf { it.phrases }.toLong().coerceAtLeast(1)
    val phrase = bar / phraseBars
    var local = phrase % total
    for ((index,s) in sections.withIndex()) {
        if (local < s.phrases) return ArrangementPosition(index,local.toInt(),phrase/total,
            phrase.toDouble().rem(total.toDouble())/total)
        local -= s.phrases
    }
    return ArrangementPosition(0,0,0,0.0)
}
