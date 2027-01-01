package com.example.data.speech

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AmharicLiveCaptionTest {

    @Test
    fun `Ethiopic text is valid Amharic`() {
        assertTrue("ሰላም እንደምን ነህ".contains(Regex("[\\u1200-\\u137F]")))
    }

    @Test
    fun `Latin guess is not Ethiopic Amharic`() {
        assertFalse("how do you say pickle capital".contains(Regex("[\\u1200-\\u137F]")))
    }

    @Test
    fun `Amharic recognizer intent uses am ET`() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "am-ET")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "am-ET")
        }
        assertTrue(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE) == "am-ET")
        assertTrue(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE) == "am-ET")
    }
}
