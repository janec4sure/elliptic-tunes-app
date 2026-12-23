package elliptic

/** One score clock and one effects chain for continuous playback. */
class SessionMixer(rate: Int, bank: SampleBank) {
    private val master = MasterProcessor(rate)
    private val active = PcmRenderer(rate,bank,rawOutput = true)
    private var masterScenes = emptyList<Pair<Long,MasterSettings>>()
    val meter get() = master.meter
    val latencyFrames get() = master.latencyFrames
    val frame get() = active.frame
    var volume = 1.0

    fun scheduleScene(at: Long, config: GenerationConfig, fade: Set<Voice>, bar: Long = 0) {
        active.scheduleScene(at,config,fade,bar)
        masterScenes = masterScenes.filter { it.first < at } + (at to config.trackMix.dynamics.master)
    }
    fun updateSpatial(config: GenerationConfig?) {
        active.updateSpatial(config)
        if (config != null) master.configure(config.trackMix.dynamics.master)
        else masterScenes = emptyList()
    }
    fun enqueue(events: List<RenderEvent>) = active.enqueue(events)
    fun setEffects(layer: Voice, effects: Effects) = active.setEffects(layer,effects)
    fun setDrumEffects(effects: Effects) = active.setDrumEffects(effects)
    fun setDrumParts(levels: Map<Drum,Double>, solo: Drum?, tone: Double, effects: Map<Drum,Effects>) =
        active.setDrumParts(levels,solo,tone,effects)
    fun setLoFi(effects: LoFiEffects) = active.setLoFi(effects)
    fun replaceScheduleAt(boundary: Long, fade: Int) = active.replaceScheduleAt(boundary,fade)
    fun replaceSchedule(fade: Int) = active.replaceSchedule(fade)
    fun render(out: FloatArray) {
        while (masterScenes.isNotEmpty() && masterScenes.first().first <= frame) {
            master.configure(masterScenes.first().second)
            masterScenes = masterScenes.drop(1)
        }
        active.render(out)
        master.process(out,volume = volume)
    }
}
