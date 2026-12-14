package io.github.quazzong.gwado.fetch

import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Perilaku minta (ulang, klasifikasi galat) dengan HTTP palsu, tanpa jaringan. */
class MintaTest {
    private fun json(s: String) = Json.parseToJsonElement(s)
    private val diam: (String) -> Unit = {}

    @Test
    fun ulangSaatJaringanPutus() = runBlocking {
        val jeda = mutableListOf<Int>()
        val catatan = mutableListOf<String>()
        var coba = 0
        val hasil = minta(
            "https://x",
            buka = { _, _, _ ->
                coba++
                if (coba < 3) throw IOException("putus")
                JawabanHttp(200, """{"ok": 1}""")
            },
            tidur = { jeda.add(it) },
            catat = { catatan.add(it) },
        )
        assertEquals(json("""{"ok": 1}"""), hasil)
        assertEquals(listOf(10, 20), jeda)
        assertEquals(
            listOf(
                "percobaan 1 gagal (IOException), ulang dalam 10 s",
                "percobaan 2 gagal (IOException), ulang dalam 20 s",
            ),
            catatan,
        )
    }

    @Test
    fun menyerahSetelahTigaKali() {
        var coba = 0
        val e = assertThrows(FetchError::class.java) {
            runBlocking {
                minta("https://x", buka = { _, _, _ -> coba++; throw SocketTimeoutException() }, tidur = {}, catat = diam)
            }
        }
        assertEquals("jaringan", e.jenis)
        assertTrue(e.pesan, "3 percobaan" in e.pesan)
        assertEquals(3, coba)
    }

    @Test
    fun http4xxTidakDiulang() {
        var coba = 0
        val e = assertThrows(HttpGagal::class.java) {
            runBlocking {
                minta(
                    "https://x",
                    buka = { _, _, _ -> coba++; JawabanHttp(403, """{"error": "forbidden"}""") },
                    tidur = {},
                    catat = diam,
                )
            }
        }
        assertEquals(403, e.kode)
        assertEquals(json("""{"error": "forbidden"}"""), e.isi)
        assertEquals(1, coba)
    }

    @Test
    fun http5xxDiulangLaluSukses() = runBlocking {
        val kode = ArrayDeque(listOf(503, 200))
        val jeda = mutableListOf<Int>()
        val hasil = minta(
            "https://x",
            buka = { _, _, _ -> JawabanHttp(kode.removeFirst(), "[1]") },
            tidur = { jeda.add(it) },
            catat = diam,
        )
        assertEquals(json("[1]"), hasil)
        assertEquals(listOf(10), jeda)
    }

    @Test
    fun http5xxTerusJadiHttpGagalJaringan() {
        var coba = 0
        val jeda = mutableListOf<Int>()
        val e = assertThrows(HttpGagal::class.java) {
            runBlocking {
                minta(
                    "https://x",
                    buka = { _, _, _ -> coba++; JawabanHttp(503, "bukan json") },
                    tidur = { jeda.add(it) },
                    catat = diam,
                )
            }
        }
        assertEquals(503, e.kode)
        assertNull(e.isi)
        assertEquals(3, coba)
        assertEquals(listOf(10, 20), jeda)
        assertEquals("jaringan", umum(e).jenis)
    }

    @Test
    fun jawabanBukanJson() {
        for (badan in listOf("<html>", "<html><body>Maintenance</body></html>", "", "abc")) {
            val e = assertThrows(FetchError::class.java) {
                runBlocking {
                    minta("https://x", buka = { _, _, _ -> JawabanHttp(200, badan) }, tidur = {}, catat = diam)
                }
            }
            assertEquals(badan, "lain", e.jenis)
            assertEquals(badan, "jawaban bukan JSON", e.pesan)
        }
    }

    @Test
    fun dibatalkanSaatJedaRetry() = runBlocking {
        var coba = 0
        var dibatalkan = false
        val kerja = launch {
            try {
                minta(
                    "https://x",
                    buka = { _, _, _ -> coba++; throw IOException("putus") },
                    tidur = { cancel("batal uji"); throw CancellationException("batal uji") },
                    catat = diam,
                )
            } catch (e: CancellationException) {
                dibatalkan = true
                throw e
            }
        }
        kerja.join()
        assertTrue(dibatalkan)
        assertEquals(1, coba)
    }

    @Test
    fun jawabanDibacaSampaiBatas() {
        val teks = "ä".repeat(70_000)                    // > penampung 64 KB, UTF-8 dua byte
        assertEquals(teks, bacaTerbatas(teks.toByteArray().inputStream(), maks = 140_000))
    }

    @Test
    fun jawabanMelebihiBatasDitolakTanpaUlang() {
        val e = assertThrows(FetchError::class.java) {
            bacaTerbatas(ByteArray(3 * 1024 * 1024).inputStream(), maks = 2 * 1024 * 1024)
        }
        assertEquals("lain", e.jenis)
        assertEquals("jawaban lebih dari 2 MB", e.pesan)
    }
}
