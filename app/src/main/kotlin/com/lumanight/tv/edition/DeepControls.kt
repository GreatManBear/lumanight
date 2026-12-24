package com.lumanight.tv.edition

import com.lumanight.tv.engine.ResolvedNightState

/** Reaches into the device's own settings. Only the edition on GitHub has it; Google Play apps can't be given access. */
interface DeepControls {
    /**
     * Lets the device itself do as much of the night as it can, or puts everything back when [state] is off or
     * [paused]. Returns the dim and warmth that are left for LumaNight's own layer.
     */
    fun apply(state: ResolvedNightState, paused: Boolean): Pair<Int, Int>

    /** Sound sessions of the players that are running now. Slow, so not for the main thread. */
    fun findSoundSessions(): Set<Int>

    fun release()

    /** Whether this is a TV that [startTurnOff] can put in standby. */
    val canTurnOff: Boolean

    /** Asks the TV to go to standby soon. Always followed by [endTurnOff]. False if it can't. */
    fun startTurnOff(): Boolean

    /** Puts the TV's own setting back, whether or not it went to standby. */
    fun endTurnOff()
}
