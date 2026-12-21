package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.NewsReaderPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NewsReaderPreferencesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        NewsReaderPreferences.setFontScale(context, NewsReaderPreferences.DEFAULT_FONT_SCALE)
        NewsReaderPreferences.setBoldTextEnabled(context, false)
    }

    @Test
    fun fontScale_persistsAndClampsToSupportedRange() {
        assertEquals(NewsReaderPreferences.DEFAULT_FONT_SCALE, NewsReaderPreferences.getFontScale(context), 0.001f)

        NewsReaderPreferences.setFontScale(context, 1.24f)
        assertEquals(1.24f, NewsReaderPreferences.getFontScale(context), 0.001f)

        NewsReaderPreferences.setFontScale(context, 0.2f)
        assertEquals(NewsReaderPreferences.MIN_FONT_SCALE, NewsReaderPreferences.getFontScale(context), 0.001f)

        NewsReaderPreferences.setFontScale(context, 3.0f)
        assertEquals(NewsReaderPreferences.MAX_FONT_SCALE, NewsReaderPreferences.getFontScale(context), 0.001f)
    }

    @Test
    fun boldText_persistsToggleState() {
        assertFalse(NewsReaderPreferences.isBoldTextEnabled(context))

        NewsReaderPreferences.setBoldTextEnabled(context, true)
        assertTrue(NewsReaderPreferences.isBoldTextEnabled(context))

        NewsReaderPreferences.setBoldTextEnabled(context, false)
        assertFalse(NewsReaderPreferences.isBoldTextEnabled(context))
    }
}
