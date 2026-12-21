package elliptic

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI

/** Two independent effect and voice states sharing the output frame clock. */
class SessionMixer(private val rate: Int, private val bank: SampleBank) {
    private val master = MasterProcessor(rate)
    val meter get() = master.meter
    val latencyFrames get() = master.latencyFrames
    private var masterScenes = emptyList<Pair<Long,MasterSettings>>()
    private var active = PcmRenderer(rate,bank,rawOutput = true)
    private var outgoing: PcmRenderer? = null
    private var start = 0L
    private var end = 0L
    private var direction = MixDirection.Maintain
    private var old = FloatArray(0)
    private var fresh = FloatArray(0)
    val frame get() = active.frame
    val blending get() = outgoing != null
    val blendProgress get() = if (!blending) 1.0 else
        ((frame-start).toDouble()/(end-start).coerceAtLeast(1)).coerceIn(0.0,1.0)
    var volume = 1.0
        set(value) { field = value; active.volume = value; outgoing?.volume = value }

    fun begin(boundary: Long, length: Long, direction: MixDirection = MixDirection.Maintain) {
        require(boundary >= frame && length > 0)
        outgoing = active
        active = PcmRenderer(rate,bank,initialFrame = frame,rawOutput = true).also { it.volume = volume }
        this.direction = direction
        start = boundary
        end = boundary+length
    }
    fun scheduleScene(at: Long, config: GenerationConfig, fade: Set<Voice>, bar: Long = 0) {
        active.scheduleScene(at,config,fade,bar)
        masterScenes = (masterScenes.filter { it.first < at } + (at to config.trackMix.dynamics.master))
    }
    fun updateSpatial(config: GenerationConfig?) {
        active.updateSpatial(config)
        if (config != null) master.configure(config.trackMix.dynamics.master)
        else masterScenes = emptyList()
    }
    fun enqueue(events: List<RenderEvent>) = active.enqueue(events)
    fun enqueueOutgoing(events: List<RenderEvent>) { outgoing?.enqueue(events) }
    fun setEffects(layer: Voice, effects: Effects) = active.setEffects(layer,effects)
    fun setDrumEffects(effects: Effects) = active.setDrumEffects(effects)
    fun setDrumParts(levels: Map<Drum,Double>, solo: Drum?, tone: Double, effects: Map<Drum,Effects>) =
        active.setDrumParts(levels,solo,tone,effects)
    fun setLoFi(effects: LoFiEffects) = active.setLoFi(effects)
    fun replaceScheduleAt(boundary: Long, fade: Int) {
        outgoing = null
        active.replaceScheduleAt(boundary,fade)
    }
    fun replaceSchedule(fade: Int) {
        outgoing = null
        active.replaceSchedule(fade)
    }
    fun render(out: FloatArray) {
        while (masterScenes.isNotEmpty() && masterScenes.first().first <= frame) {
            master.configure(masterScenes.first().second); masterScenes = masterScenes.drop(1)
        }
        renderCompositions(out)
        master.process(out)
    }
    private fun renderCompositions(out: FloatArray) {
        val previous = outgoing
        if (previous == null) { active.render(out); return }
        if (old.size != out.size) { old = FloatArray(out.size); fresh = FloatArray(out.size) }
        var offset = 0
        while (offset < out.size/2) {
            val tailEnd = end+rate/2
            if (frame >= tailEnd) {
                outgoing = null
                active.bassGain = 1.0
                active.melodyGain = 1.0
                val count = out.size/2-offset
                val rest = FloatArray(count*2)
                active.render(rest)
                rest.copyInto(out,offset*2)
                return
            }
            val count = minOf(128,out.size/2-offset, ((if (frame < end) end else tailEnd)-frame).toInt())
            val p = ((frame-start).toDouble()/(end-start)).coerceIn(0.0,1.0)
            previous.bassGain = ((0.5-p)*20).coerceIn(0.0,1.0)
            active.bassGain = ((p-0.5)*20).coerceIn(0.0,1.0)
            previous.melodyGain = (1.0-p*2).coerceIn(0.0,1.0)
            active.melodyGain = ((p-0.5)*2).coerceIn(0.0,1.0)
            previous.render(old,count)
            active.render(fresh,count)
            for (i in 0 until count) {
                val t = ((frame-count+i-start).toDouble()/(end-start)).coerceIn(0.0,1.0)
                val tail = if (frame-count+i >= end)
                    (1.0-(frame-count+i-end).toDouble()/(tailEnd-end)).coerceIn(0.0,1.0) else 1.0
                val a = cos(t*PI/2)+0.08*t*t*t*t*tail
                val b = sin(t*PI/2)
                val energy = when(direction) {
                    MixDirection.Maintain -> 1.0
                    MixDirection.Rise -> 0.75+0.25*t
                    MixDirection.Fall -> 1.0-0.25*t
                }
                for (ch in 0..1) out[(offset+i)*2+ch] =
                    ((old[i*2+ch]*a+fresh[i*2+ch]*b)*(1.0-0.15*sin(t*PI))*energy).toFloat()
            }
            offset += count
        }
    }
}
