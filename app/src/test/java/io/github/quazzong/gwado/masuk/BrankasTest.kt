package io.github.quazzong.gwado.masuk

import java.io.IOException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrankasTest {
    private fun buatKunci(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private fun buatBrankas(
        store: MutableMap<String, String>,
        ambilKunci: () -> SecretKey,
    ) = BrankasAes(
        bacaSandi = { store[it] },
        tulisSandi = { k, v -> store[k] = v },
        hapusSandi = { store.remove(it) },
        ambilKunci = ambilKunci,
    )

    @Test
    fun simpanLaluBaca() {
        val store = mutableMapOf<String, String>()
        val kunci = buatKunci()
        val brankas = buatBrankas(store) { kunci }
        val token = "token-uji-sintetis-12345"

        brankas.simpan("brone", token)

        val sandi = store["brone"]
        assertNotNull(sandi)
        assertFalse(sandi!!.contains(token))
        assertEquals(token, brankas.baca("brone"))
    }

    @Test
    fun errorTransienTidakMenghapusToken() {
        val store = mutableMapOf<String, String>()
        val kunci = buatKunci()
        val token = "token-uji-transien"
        var galat: Throwable? = null
        val brankas = buatBrankas(store) {
            galat?.let { throw it }
            kunci
        }
        brankas.simpan("brone", token)

        for (e in listOf(ProviderException("sibuk"), KeyStoreException("sementara"), IOException("io"))) {
            galat = e
            assertNull(brankas.baca("brone"))
            assertTrue("sandi tidak boleh dihapus untuk ${e.javaClass.simpleName}", "brone" in store)
        }

        galat = null
        assertEquals(token, brankas.baca("brone"))
    }

    @Test
    fun kunciBerbedaMenghapusToken() {
        val store = mutableMapOf<String, String>()
        var kunci = buatKunci()
        val brankas = buatBrankas(store) { kunci }

        brankas.simpan("brone", "token-uji-kunci")
        kunci = buatKunci()

        assertNull(brankas.baca("brone"))
        assertFalse("brone" in store)
    }

    @Test
    fun aadSumberLainMenghapusToken() {
        val store = mutableMapOf<String, String>()
        val kunci = buatKunci()
        val brankas = buatBrankas(store) { kunci }

        brankas.simpan("brone", "token-uji-aad")
        store["eling"] = store.getValue("brone")

        assertNull(brankas.baca("eling"))
        assertFalse("eling" in store)
        assertTrue("brone" in store)
    }

    @Test
    fun formatRusakDanUnrecoverableKeyMenghapusToken() {
        val kunci = buatKunci()

        val tanpaPemisah = mutableMapOf("brone" to "tidak-ada-titik-dua")
        assertNull(buatBrankas(tanpaPemisah) { kunci }.baca("brone"))
        assertFalse("brone" in tanpaPemisah)

        val base64Rusak = mutableMapOf("brone" to "%%%:%%%")
        assertNull(buatBrankas(base64Rusak) { kunci }.baca("brone"))
        assertFalse("brone" in base64Rusak)

        val storeUnrec = mutableMapOf<String, String>()
        buatBrankas(storeUnrec) { kunci }.simpan("brone", "token-uji-unrec")
        assertNull(buatBrankas(storeUnrec) { throw UnrecoverableKeyException("hilang") }.baca("brone"))
        assertFalse("brone" in storeUnrec)
    }
}
