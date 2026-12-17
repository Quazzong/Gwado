package io.github.quazzong.gwado.ui.komponen

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.github.quazzong.gwado.tugas.BarisTugas
import io.github.quazzong.gwado.ui.tema.GwadoTema
import io.github.quazzong.gwado.ui.tema.Jarak
import java.time.Instant

private fun tugasSintetis(
    id: String,
    judul: String,
    deadline: String?,
    sumber: String?,
    matkul: String?,
    status: String = "todo",
) = BarisTugas(
    id = id,
    jenis = if (sumber == null) "manual" else "assign",
    judul = judul,
    deadline = deadline,
    asal = if (sumber == null) "manual" else "sumber",
    statusSitus = "aktif",
    statusKumpulSitus = null,
    matkul = matkul,
    sumber = sumber,
    status = status,
)

@PreviewTest
@Preview(name = "Terang", showBackground = true, widthDp = 360)
@Preview(name = "Gelap", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun ChipTanpaDeadlineScreenshot() = GwadoTema {
    val w = GwadoTema.warna
    Column(
        Modifier.background(w.latar).padding(Jarak.tepiLayar),
        verticalArrangement = Arrangement.spacedBy(Jarak.s12),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Jarak.s8)) {
            Chip("lewat 2 hari", jenis = JenisChip.LEWAT)
            Chip("3 jam", jenis = JenisChip.MEPET)
            Chip("5 hari")
            Chip("tanpa deadline", jenis = JenisChip.PUTUS)
        }
        Chip("tanpa deadline", jenis = JenisChip.PUTUS)
    }
}

@PreviewTest
@Preview(name = "Terang", showBackground = true, widthDp = 360)
@Preview(name = "Gelap", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun KartuTugasScreenshot() = GwadoTema {
    val w = GwadoTema.warna
    val sekarang = Instant.parse("2026-11-03T05:00:00Z")
    val daftar = listOf(
        tugasSintetis("1", "Tugas Uji 1", "2026-11-01T16:59:00Z", "Brone", "IF101 Algoritma Dasar"),
        tugasSintetis("2", "Kuis Uji 2", "2026-11-03T05:40:00Z", "Eling", "IF102 Basis Data"),
        tugasSintetis("3", "Resume Uji 3", "2026-11-08T16:59:00Z", "Brone", "IF103 Jaringan Komputer"),
        tugasSintetis("4", "Catatan Uji Tanpa Deadline", null, null, null),
        tugasSintetis("5", "Tugas Uji Selesai", "2026-11-02T16:59:00Z", "Brone", "IF101 Algoritma Dasar", status = "done"),
    )
    Column(
        Modifier.background(w.latar).padding(Jarak.tepiLayar),
        verticalArrangement = Arrangement.spacedBy(Jarak.s8),
    ) {
        daftar.forEach { KartuTugas(it, sekarang, onClick = {}) }
    }
}
