package app.aaps.ui.compose.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SakharokLayoutTest {
    @Test fun splitUsesWindow() {
        assertFalse(SakharokLayout.split(340f, 740f, 1f, 640f))
        assertTrue(SakharokLayout.split(740f, 340f, 1f, 640f))
        assertFalse(SakharokLayout.split(740f, 340f, 1.3f, 640f))
        assertTrue(SakharokLayout.split(1280f, 800f, 1.5f, 640f))
    }

    @Test fun narrowSheetKeepsLongLabelsTogether() {
        for (glass in listOf(false, true)) {
            assertEquals(1, SakharokLayout.columns(288f, 1f, glass))
            assertEquals(2, SakharokLayout.columns(600f, 1f, glass))
            assertEquals(1, SakharokLayout.columns(600f, 1.6f, glass))
        }
    }

    @Test fun styleButtonsStackForLargeFonts() {
        assertFalse(SakharokLayout.stackedStyle(282f, 1f))
        assertTrue(SakharokLayout.stackedStyle(282f, 1.5f))
        assertTrue(SakharokLayout.stackedStyle(220f, 1f))
    }

    @Test fun fixedHeaderNeedsSpaceForGraph() {
        assertTrue(SakharokLayout.pinHeader(760f, 152f, 1f, false, false))
        assertFalse(SakharokLayout.pinHeader(640f, 152f, 1f, false, false))
        assertFalse(SakharokLayout.pinHeader(760f, 152f, 1.5f, false, false))
        assertFalse(SakharokLayout.pinHeader(760f, 152f, 1f, true, false))
        assertFalse(SakharokLayout.pinHeader(760f, 152f, 1f, false, true))
    }
}
