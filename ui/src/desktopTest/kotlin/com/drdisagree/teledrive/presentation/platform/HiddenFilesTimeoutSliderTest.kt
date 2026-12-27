package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.drdisagree.teledrive.presentation.settings.sections.HiddenFilesTimeoutSlider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HiddenFilesTimeoutSliderTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun sliderSelectsEveryWholeMinuteIncludingElevenAndTwelve() {
        val minutes = mutableIntStateOf(10)
        rule.setContent {
            HiddenFilesTimeoutSlider(minutes.intValue) { minutes.intValue = it }
        }
        val slider = rule.onNodeWithContentDescription("Hidden Files auto-lock after")
        for (picked in listOf(11, 12, 37, 60, 10)) {
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(picked.toFloat()) }
            rule.runOnIdle { assertEquals(picked, minutes.intValue) }
            if (picked != 10 && picked != 60) rule.onNodeWithText("$picked minutes").assertExists()
        }
    }
}
