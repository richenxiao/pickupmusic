package com.shiyin.music.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistScrollGeometryTest {
    @Test
    fun `top padding does not count as content collapse`() {
        assertEquals(0f, artistScrolledPx(320, 320))
        assertEquals(0f, artistScrolledPx(0, 320))
    }

    @Test
    fun `short page collapse follows continuous scroll distance`() {
        assertEquals(16f, artistScrolledPx(-16, 0))
        assertEquals(160f, artistScrolledPx(-160, 0))
    }
}
