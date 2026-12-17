package io.github.quazzong.gwado.ui

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import io.github.quazzong.gwado.db.Gudang
import io.github.quazzong.gwado.semester.simpanSemester
import io.github.quazzong.gwado.siapkan.tandaiSiap

internal suspend fun resetDataAplikasi(ctx: Context) {
    val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation
        .executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS")
    ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }

    ctx.getSharedPreferences("MainActivity", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .putBoolean("pernah_minta_notif", true)
        .commit()
    ctx.getSharedPreferences("brankas", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()

    Gudang.pakai(ctx) { db ->
        db.transaksi {
            db.exec("DELETE FROM task_changes")
            db.exec("DELETE FROM task_user_state")
            db.exec("DELETE FROM tasks")
            db.exec("DELETE FROM courses")
            db.exec("DELETE FROM source_runs")
            db.exec("DELETE FROM class_schedule")
            db.exec("DELETE FROM preferences")
            db.exec("UPDATE sources SET aktif = 1")
        }
    }
}

internal suspend fun seedSiapDanSemester(ctx: Context) {
    Gudang.pakai(ctx) { db ->
        db.tandaiSiap()
        db.simpanSemester(
            mapOf(
                "semester_label" to "Ganjil 2026/2027",
                "semester_kode" to "20261",
                "semester_mulai" to "2026-08-01",
            ),
        )
    }
}

internal suspend fun seedMatkulSintetis(ctx: Context) {
    Gudang.pakai(ctx) { db ->
        db.exec(
            "INSERT INTO courses (source_id, external_id, nama, kode_mk, diikuti) VALUES " +
                "('brone', 'c1', 'Algoritma Dasar', 'IF101', 1), " +
                "('brone', 'c2', 'Basis Data', 'IF102', 1)",
        )
    }
}
