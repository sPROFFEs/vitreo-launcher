package dev.vitreo.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchInsetsTest {
    @Test fun neverCollapsesSpotlightOnFullWindowImeInsets() {
        // Android 15 reported an IME covering [0,63]..[1080,2400].
        assertEquals(0, searchImePadding(2211, 2337, 126, 294))
        assertEquals(0, searchImePadding(2211, 0, 126, 294))
        assertEquals(710, searchImePadding(2211, 836, 126, 294))
        assertEquals(710, searchImePadding(2211, 710, 0, 294))
    }
}
