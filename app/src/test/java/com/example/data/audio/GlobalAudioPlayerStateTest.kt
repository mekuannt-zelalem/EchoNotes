package com.example.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GlobalAudioPlayerStateTest {

    @Test
    fun testInitialPlayerStateIsNotPlaying() {
        val state = GlobalAudioPlayer.playerState.value
        assertFalse("Player state should not be playing by default", state.isPlaying)
        assertEquals(0L, state.currentPositionMs)
    }

    @Test
    fun testStopAndReleaseResetsState() {
        GlobalAudioPlayer.stopAndRelease()
        val state = GlobalAudioPlayer.playerState.value
        assertFalse("Player state should not be playing after stopAndRelease", state.isPlaying)
        assertEquals(0L, state.currentPositionMs)
    }
}
