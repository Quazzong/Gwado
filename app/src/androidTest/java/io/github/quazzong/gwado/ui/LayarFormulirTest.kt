package io.github.quazzong.gwado.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.quazzong.gwado.db.Gudang
import io.github.quazzong.gwado.tugas.ambilTugas
import io.github.quazzong.gwado.tugas.daftarTugas
import io.github.quazzong.gwado.tugas.tambahManual
import io.github.quazzong.gwado.ui.layar.LayarFormulir
import io.github.quazzong.gwado.ui.tema.GwadoTema
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayarFormulirTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun siapkanData() = runBlocking {
        val ctx = composeRule.activity.applicationContext
        resetDataAplikasi(ctx)
        seedSiapDanSemester(ctx)
        seedMatkulSintetis(ctx)
    }

    @Test
    fun judulKosongMenampilkanPesanGalat() {
        var tersimpan = false
        composeRule.setContent {
            GwadoTema {
                LayarFormulir(id = null, onKembali = {}, onTersimpan = { tersimpan = true })
            }
        }

        composeRule.onNodeWithText("Simpan tugas").performClick()

        composeRule.onNodeWithText("Judul belum diisi. Tulis nama tugasnya dulu.").assertIsDisplayed()
        assertFalse(tersimpan)
    }

    @Test
    fun tambahTugasManualTersimpanKeDatabase() {
        val ctx = composeRule.activity.applicationContext
        var tersimpan = false
        composeRule.setContent {
            GwadoTema {
                LayarFormulir(id = null, onKembali = {}, onTersimpan = { tersimpan = true })
            }
        }

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Tugas Uji Compose")
        composeRule.onNodeWithText("Simpan tugas").performClick()

        composeRule.waitUntil(5_000) { tersimpan }
        val daftar = runBlocking { Gudang.pakai(ctx) { it.daftarTugas() } }
        assertTrue(daftar.any { it.judul == "Tugas Uji Compose" })
    }

    @Test
    fun ubahTugasManualMemperbaruiJudulDiDatabase() {
        val ctx = composeRule.activity.applicationContext
        val id = runBlocking {
            Gudang.pakai(ctx) { db ->
                db.tambahManual(
                    judul = "Tugas Awal Edit",
                    deadline = Instant.parse("2026-11-15T16:59:00Z"),
                    deskripsi = "",
                    sekarang = Instant.parse("2026-11-08T05:00:00Z"),
                    kodeMk = "IF101",
                )
            }
        }
        var tersimpan = false
        composeRule.setContent {
            GwadoTema {
                LayarFormulir(id = id, onKembali = {}, onTersimpan = { tersimpan = true })
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() &&
                runCatching {
                    composeRule.onNodeWithText("Tugas Awal Edit").assertIsDisplayed()
                }.isSuccess
        }
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Tugas Sesudah Edit")
        composeRule.onNodeWithText("Simpan tugas").performClick()

        composeRule.waitUntil(5_000) { tersimpan }
        val judulBaru = runBlocking { Gudang.pakai(ctx) { it.ambilTugas(id)?.judul } }
        assertEquals("Tugas Sesudah Edit", judulBaru)
    }
}
