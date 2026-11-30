package com.shiyin.music.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerShortcutActionsTest {
    @Test fun `empty or invalid settings fall back to info`() {
        assertEquals(listOf(PlayerShortcutAction.INFO), PlayerShortcutAction.decode(""))
        assertEquals(listOf(PlayerShortcutAction.INFO), PlayerShortcutAction.decode("unknown"))
    }

    @Test fun `order and duplicates are normalized`() {
        assertEquals(
            listOf(PlayerShortcutAction.ARTIST, PlayerShortcutAction.INFO, PlayerShortcutAction.SLEEP),
            PlayerShortcutAction.decode("artist,info,artist,sleep"),
        )
    }

    @Test fun `at most four actions survive`() {
        val list = PlayerShortcutAction.decode("info,save_playlist,album,artist,sleep,key")
        assertEquals(4, list.size)
        assertTrue(PlayerShortcutAction.INFO in list)
    }
}
