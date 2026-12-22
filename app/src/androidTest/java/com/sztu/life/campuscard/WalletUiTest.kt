package com.sztu.life.campuscard

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.ovolife.app.R
import com.ovolife.app.ui.LocalUiMode
import com.ovolife.app.ui.UiMode
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.theme.MiuixTheme

class WalletUiTest {
    @get:Rule val ui = createComposeRule()
    @Test fun material() = verify(UiMode.Material)
    @Test fun miuix() = verify(UiMode.Miuix)
    private fun verify(mode: UiMode) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val row = WalletEntry("fixture", "2026-12-09 12:27:10", "-1.80", "Test shop", "Purchase",
            "Success", "0.00", "PRO01", "00001", "103", "Test shop", "", "")
        val state = WalletState(WalletMonth(listOf(row), "0.00", "1.80", 1, 1), loading = false)
        val pulls = java.util.concurrent.atomic.AtomicInteger()
        var failed by mutableStateOf(true)
        var attempts = 0
        val page = @Composable {
            var open by remember { mutableStateOf(false) }
            WalletList(walletToday(), state.copy(failed = failed), PaddingValues(0.dp), null, {}, {
                failed = false
                pulls.incrementAndGet()
            }, { open = true }, {})
            WalletDetail(row, open, { open = false }, {}) {
                if (attempts++ == 0) emptyList() else listOf("Order" to "PRO01", "Method" to "Wallet", "Transaction" to "00001")
            }
        }
        ui.setContent {
            CompositionLocalProvider(LocalUiMode provides mode) {
                when (mode) {
                    UiMode.Material -> MaterialTheme { page() }
                    UiMode.Miuix -> MiuixTheme { top.yukonga.miuix.kmp.basic.Scaffold { page() } }
                }
            }
        }
        val retry = ui.onNodeWithText(context.getString(R.string.login_form_retry))
        ui.onNodeWithText(context.getString(R.string.wallet_failed)).assertIsDisplayed()
        retry.assertDoesNotExist()
        val selector = ui.onNodeWithContentDescription(context.getString(R.string.wallet_month))
        selector.assertHasClickAction()
        val selectorWidth = selector.fetchSemanticsNode().boundsInRoot.width
        val pageWidth = ui.onRoot().fetchSemanticsNode().boundsInRoot.width
        org.junit.Assert.assertTrue("Month selector should wrap its label", selectorWidth < pageWidth * .75f)
        ui.onNode(hasScrollAction()).performTouchInput { swipeDown() }
        ui.waitUntil(3000) { pulls.get() == 1 }
        ui.waitForIdle()
        ui.onNodeWithText(context.getString(R.string.wallet_failed)).assertDoesNotExist()
        ui.onNodeWithText("Test shop").performClick()
        ui.onNodeWithText(context.getString(R.string.wallet_missing)).assertExists()
        ui.onNodeWithText(context.getString(R.string.dialog_close)).assertDoesNotExist()
        retry.assertIsDisplayed().performClick()
        ui.onNodeWithText(context.getString(R.string.wallet_missing)).assertDoesNotExist()
        ui.onNodeWithText("PRO01").assertIsDisplayed()
        ui.onNodeWithText("Wallet").assertIsDisplayed()
        ui.onNodeWithText(context.getString(R.string.dialog_close)).performClick()
        ui.onNodeWithText("PRO01").assertDoesNotExist()
    }
}
