package com.example.rizoustanofkaai.presentation.ui

import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.presentation.ProductDraft
import com.example.rizoustanofkaai.presentation.ui.theme.RizoUstanofkaAITheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceResultTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun savesTheEditedNameFromTheFloatingResult() {
        var saved: String? = null
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            RizoUstanofkaAITheme {
                VoiceResult(
                    draft = ProductDraft("Nasos 200-2", fromVoice = true),
                    busy = false,
                    notice = null,
                    onSave = { saved = it },
                    onDismiss = {},
                    backdrop = rememberGraphicsLayer(),
                    backdropPosition = { null },
                )
            }
        }
        compose.onNodeWithContentDescription(context.getString(R.string.product_name))
            .performTextReplacement("Nasos 200-3")
        compose.onNodeWithText(context.getString(R.string.save)).performClick()
        compose.runOnIdle { assertEquals("Nasos 200-3", saved) }
    }
}
