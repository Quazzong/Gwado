package io.github.quazzong.gwado.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.quazzong.gwado.MainActivity
import io.github.quazzong.gwado.db.Gudang
import io.github.quazzong.gwado.tugas.tambahManual
import io.github.quazzong.gwado.widget.EKSTRA_TUGAS
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeepLinkNavigasiTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun deepLinkEkstraTugasValidMembukaDetail() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val id = runBlocking {
            resetDataAplikasi(ctx)
            seedSiapDanSemester(ctx)
            seedMatkulSintetis(ctx)
            Gudang.pakai(ctx) { db ->
                db.tambahManual(
                    judul = "Tugas Uji DeepLink",
                    deadline = Instant.parse("2026-11-15T16:59:00Z"),
                    deskripsi = "",
                    sekarang = Instant.parse("2026-11-08T05:00:00Z"),
                    kodeMk = "IF101",
                )
            }
        }
        val intent = Intent(ctx, MainActivity::class.java).putExtra(EKSTRA_TUGAS, id)
        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("DETAIL TUGAS").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithText("Tugas Uji DeepLink").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("DETAIL TUGAS").assertIsDisplayed()
            composeRule.onNodeWithText("Tugas Uji DeepLink").assertIsDisplayed()
        }
    }

    @Test
    fun deepLinkEkstraTugasTidakValidMenampilkanPesanTidakDitemukan() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking {
            resetDataAplikasi(ctx)
            seedSiapDanSemester(ctx)
        }
        val intent = Intent(ctx, MainActivity::class.java).putExtra(EKSTRA_TUGAS, "m-tidak-ada-999")
        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Tugas tidak ditemukan").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Tugas tidak ditemukan").assertIsDisplayed()
        }
    }

    @Test
    fun deepLinkMoodleMalformedTidakCrash() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking {
            resetDataAplikasi(ctx)
            seedSiapDanSemester(ctx)
        }
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("moodlemobile://token=%%%rusak%%%"),
            ctx,
            MainActivity::class.java,
        )
        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithText("Tugas").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithText("Layanan").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Tugas").assertIsDisplayed()
            composeRule.onNodeWithText("Layanan").assertIsDisplayed()
        }
    }
}
