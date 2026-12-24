package com.lumanight.tv.edition

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerListTest {
    @Test
    fun findsOnlyFilmsOfOtherAppsThatPlayNow() {
        fun line(uid: Int, state: String, usage: String, session: Int) =
            "  AudioPlaybackConfiguration piid:71 deviceIds:[2] type:android.media.AudioTrack u/pid:$uid/2209 state:$state " +
                "attr:AudioAttributes: usage=$usage content=CONTENT_TYPE_MUSIC flags=0xA00 tags= bundle=null sessionId:$session mutedState:none"
        val dump = listOf(
            line(10122, "started", "USAGE_MEDIA", 65),
            line(10123, "paused", "USAGE_MEDIA", 73),
            line(1000, "started", "USAGE_ASSISTANCE_SONIFICATION", 81),
            line(10200, "started", "USAGE_MEDIA", 89),
            line(10124, "started", "USAGE_MEDIA", 0),
        ).joinToString("\n")
        assertEquals(setOf(65), PlayerList.sessions(dump, ownUid = 10200))
        assertEquals(emptySet<Int>(), PlayerList.sessions("", ownUid = 1))
    }
}
