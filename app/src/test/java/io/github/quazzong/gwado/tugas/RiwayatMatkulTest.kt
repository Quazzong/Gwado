package io.github.quazzong.gwado.tugas

import io.github.quazzong.gwado.db.Db
import io.github.quazzong.gwado.db.migrasi
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class RiwayatMatkulTest {

    @Test
    fun riwayatUbahMatkulManualMenampilkanNamaMatkul() {
        Db.buka(":memory:").use { db ->
            db.migrasi()
            db.exec(
                "INSERT INTO courses (source_id, external_id, nama, kode_mk, diikuti) VALUES " +
                    "('brone', 'c1', 'Algoritma Dasar', 'IF101', 1), " +
                    "('brone', 'c2', 'Basis Data', 'IF102', 1)",
            )

            val id = db.tambahManual(
                judul = "Tugas Uji Riwayat",
                deadline = Instant.parse("2026-11-10T16:59:00Z"),
                deskripsi = "",
                sekarang = Instant.parse("2026-11-08T05:00:00Z"),
                kodeMk = "IF101",
            )
            db.ubahManual(
                id = id,
                perubahan = mapOf("kode_mk" to "IF102"),
                sekarang = Instant.parse("2026-11-08T06:00:00Z"),
            )

            val namaMk = db.pilihanMatkul().toMap()
            val riwayat = db.riwayatTampil(id, namaMk)
            assertNotNull(riwayat)
            val ubahMatkul = riwayat!!.single { it.label == "matkul diubah" }
            assertEquals("Algoritma Dasar", ubahMatkul.dari)
            assertEquals("Basis Data", ubahMatkul.ke)

            val riwayatTanpaPeta = db.riwayatTampil(id, null)!!
            val fallback = riwayatTanpaPeta.single { it.label == "matkul diubah" }
            assertEquals("IF101", fallback.dari)
            assertEquals("IF102", fallback.ke)

            assertEquals("IF999", nilaiUbah("kode_mk_manual", "IF999", namaMk))
            assertEquals("—", nilaiUbah("kode_mk_manual", null, namaMk))
        }
    }

    @Test
    fun pilihanMatkulHanyaSertakanDiikutiDanPrioritasJadwal() {
        Db.buka(":memory:").use { db ->
            db.migrasi()
            db.exec(
                "INSERT INTO courses (source_id, external_id, nama, kode_mk, diikuti) VALUES " +
                    "('brone', 'c1', 'Algoritma Dasar', 'IF101', 1), " +
                    "('brone', 'c3', 'Matkul Dilewati', 'IF103', 0)",
            )
            db.exec(
                "INSERT INTO class_schedule (hari, mulai, selesai, kode_mk, matkul) VALUES " +
                    "(1, '08:00', '09:40', 'IF101', 'Algoritma Jadwal')",
            )

            val peta = db.pilihanMatkul().toMap()
            assertEquals("Algoritma Jadwal", peta["IF101"])
            assertFalse("IF103 tidak boleh masuk pilihan matkul", "IF103" in peta)
        }
    }
}
