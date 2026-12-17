package io.github.quazzong.gwado.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.quazzong.gwado.MainActivity
import io.github.quazzong.gwado.db.Gudang
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayarLayananDanSiapkanTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun layarSiapkanValidasiKosongMenolakMulai() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { resetDataAplikasi(ctx) }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Mulai pakai Gwado").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Mulai pakai Gwado").performScrollTo().performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("Tambah minimal satu layanan dulu.").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Tambah minimal satu layanan dulu.").assertIsDisplayed()
        }
    }

    @Test
    fun layarLayananTombolLoginMoodleMembukaLayarMasuk() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking {
            resetDataAplikasi(ctx)
            seedSiapDanSemester(ctx)
            Gudang.pakai(ctx) { db ->
                db.exec(
                    "INSERT INTO source_runs (source_id, fetch_id, mulai, selesai, status, jumlah_tugas, error_singkat) " +
                        "VALUES ('brone', 'f-uji-1', '2026-11-08T05:00:00Z', '2026-11-08T05:00:02Z', 'failed', NULL, 'token_ditolak')",
                )
            }
            ctx.getSharedPreferences("MainActivity", Context.MODE_PRIVATE)
                .edit()
                .putString("sukses_brone", Instant.now().toString())
                .commit()
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Layanan").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Layanan").performClick()

            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Login").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Login").performClick()

            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Masuk Brone").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithText("Buka halaman login").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Masuk Brone").assertIsDisplayed()
            composeRule.onNodeWithText("Buka halaman login").assertIsDisplayed()
        }
    }
}
