package io.github.diegocarlesso.andmtr

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.diegocarlesso.andmtr.ui.MtrActions
import io.github.diegocarlesso.andmtr.ui.MtrScreen
import io.github.diegocarlesso.andmtr.ui.MtrViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Renders the whole WinMTR window off-device: catches composition failures and keeps the
 * control captions honest, since the probe engine itself cannot run on the JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class MtrScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(): MtrViewModel {
        val viewModel = MtrViewModel(ApplicationProvider.getApplicationContext())
        compose.setContent {
            MtrScreen(
                viewModel = viewModel,
                actions = MtrActions({}, {}, {}, {}, { _, _ -> }, {}, {}),
            )
        }
        return viewModel
    }

    @Test
    fun `the WinMTR controls are all on screen`() {
        show()
        listOf(
            "Host", "Start", "Copy Text", "Copy HTML", "Export TEXT", "Export HTML",
            "Options", "Exit",
        ).forEach { caption ->
            compose.onNodeWithText(caption, useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun `the report keeps the nine WinMTR columns`() {
        show()
        // The table scrolls sideways on a phone, so the far columns exist without being visible.
        listOf("Hostname", "Nr", "Loss %", "Sent", "Recv", "Best", "Avrg", "Worst", "Last")
            .forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }
    }

    @Test
    fun `starting without a host asks for one instead of crashing`() {
        show()
        compose.onNodeWithText("Start").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Enter a host name or IP address.", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun `the options window opens with the WinMTR settings`() {
        show()
        compose.onNodeWithText("Options").performClick()
        compose.waitForIdle()
        listOf("Interval (sec)", "Ping size (bytes)", "Max hops (TTL)", "Resolve names")
            .forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed() }
    }
}
