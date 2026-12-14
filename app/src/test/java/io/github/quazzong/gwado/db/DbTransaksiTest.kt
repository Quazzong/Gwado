package io.github.quazzong.gwado.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DbTransaksiTest {
    @Test
    fun transaksiMenjagaExceptionAsliSaatRollbackJugaGagal() {
        Db.buka(":memory:").use { db ->
            val e = assertThrows(IllegalStateException::class.java) {
                db.transaksi {
                    // Akhiri transaksi lebih awal agar ROLLBACK di blok catch ikut gagal.
                    db.exec("ROLLBACK")
                    throw IllegalStateException("galat asli")
                }
            }
            assertEquals("galat asli", e.message)
            assertTrue("galat rollback harus tercatat di suppressed", e.suppressed.isNotEmpty())
        }
    }
}
