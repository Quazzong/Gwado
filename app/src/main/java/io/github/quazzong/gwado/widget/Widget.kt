package io.github.quazzong.gwado.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.Image
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColor
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.quazzong.gwado.MainActivity
import io.github.quazzong.gwado.R
import io.github.quazzong.gwado.beranda.progresMinggu
import io.github.quazzong.gwado.db.Gudang
import io.github.quazzong.gwado.layanan.prefsGwado
import io.github.quazzong.gwado.tampilan.PERMEN_GELAP
import io.github.quazzong.gwado.tampilan.PERMEN_TERANG
import io.github.quazzong.gwado.tampilan.Tema
import io.github.quazzong.gwado.tampilan.Token
import io.github.quazzong.gwado.tampilan.pilihanWarna
import io.github.quazzong.gwado.tampilan.tema
import io.github.quazzong.gwado.tugas.daftarTugas
import io.github.quazzong.gwado.ui.layar.suksesTerakhir
import io.github.quazzong.gwado.waktu.Chip
import io.github.quazzong.gwado.waktu.Makna
import io.github.quazzong.gwado.waktu.WIB
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Extra intent dari widget: ID tugas yang detailnya dibuka. */
const val EKSTRA_TUGAS = "io.github.quazzong.gwado.TUGAS"

/** Naik setiap kali data berubah, supaya widget yang sedang hidup membaca ulang database. */
private val VERSI = intPreferencesKey("versi")

private val DI_ATAS_LEWAT = ColorProvider(Color(0xFF3A0F18))
private val DI_ATAS_MEPET = ColorProvider(Color(0xFF3A2A00))

/**
 * Warna dan gaya teks widget untuk satu pilihan tema dan palet (terang, gelap) pilihan pengguna.
 * Kartu dan chip adalah bentuk putih yang diwarnai dari kode, jadi semua warna datang dari sini.
 * [Tema.SISTEM] memakai warna siang/malam (di Android 11 ke bawah dipilih saat widget digambar);
 * Terang dan Gelap memakai warna tetap.
 */
private class GayaWidget(tema: Tema, private val palet: Pair<Token, Token> = PERMEN_TERANG to PERMEN_GELAP) {
    private val gelap: Boolean? = when (tema) {
        Tema.SISTEM -> null
        Tema.TERANG -> false
        Tema.GELAP -> true
    }

    private fun warna(k: String): GlanceColor = when (gelap) {
        null -> ColorProvider(day = Color(palet.first.getValue(k)), night = Color(palet.second.getValue(k)))
        false -> ColorProvider(Color(palet.first.getValue(k)))
        true -> ColorProvider(Color(palet.second.getValue(k)))
    }

    val tinta = warna("tinta")
    val redup = warna("tintaRedup")
    val garisHalus = warna("garisHalus")
    val ubin = warna("ubin")
    val merah = warna("galat")
    val kartuWarna = warna("kartu")
    val garis = warna("garis")
    val bayangan = warna("bayangan")
    val aksen = warna("aksen")

    val label = TextStyle(color = redup, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val judul = TextStyle(color = tinta, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val kecil = TextStyle(color = redup, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

private val LocalGaya = staticCompositionLocalOf { GayaWidget(Tema.SISTEM) }

/** Tugas terbanyak yang dibaca untuk widget Terdekat. */
private const val MAKS_BARIS = 12

/** Ambang ukuran laporan launcher untuk tata letak widget Tugas. */
private val TINGGI_ANGKA_BESAR = 150.dp
private val LEBAR_SATU_KOTAK = 120.dp
private val LEBAR_DUA_KOTAK = 220.dp

/** Baca isi widget dari database; null kalau database tidak bisa dibuka. */
private suspend fun muatIsi(context: Context): IsiWidget? = try {
    val sekarang = Instant.now()
    Gudang.pakai(context) { db ->
        val semua = db.daftarTugas(semua = true)
        val progres = progresMinggu(semua, sekarang.atOffset(WIB).toLocalDate())
        val aktif = semua.filter { it.status != "done" && it.statusSitus == "aktif" }
        isiWidget(aktif, sekarang, db.suksesTerakhir(), maks = MAKS_BARIS, progres = progres)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

/** Gambar ulang semua widget Gwado yang terpasang. Gagal = diam, widget tetap menampilkan isi lama. */
suspend fun perbaruiWidget(context: Context) {
    try {
        val manajer = GlanceAppWidgetManager(context)
        for (widget in listOf(WidgetTugas(), WidgetTerdekat())) {
            for (id in manajer.getGlanceIds(widget.javaClass)) {
                updateAppWidgetState(context, id) { it[VERSI] = (it[VERSI] ?: 0) + 1 }
                widget.update(context, id)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // widget tidak wajib; isi lama tetap tampil
    }
}

/** Buka Gwado; dengan [id], langsung ke detail tugas itu. */
private fun bukaGwado(context: Context, id: String? = null): Action =
    actionStartActivity(Intent(context, MainActivity::class.java).apply { if (id != null) putExtra(EKSTRA_TUGAS, id) })

/** Widget membaca database sekali saat mulai, lalu lagi setiap kali [perbaruiWidget] menaikkan versinya. */
abstract class WidgetGwado : GlanceAppWidget() {
    /** Ukuran sebenarnya dikirim ke komposisi ([LocalSize]), supaya isi mengikuti ukuran widget. */
    override val sizeMode: SizeMode = SizeMode.Exact

    @Composable
    internal abstract fun Isi(context: Context, isi: IsiWidget?)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext
        val awal = muatIsi(app)
        val prefs = prefsGwado(app)
        val isiState = mutableStateOf(awal)
        val kunciMuat = Mutex()
        var versiDimuat = -1
        var pertama = true
        provideContent {
            val versi = currentState(VERSI) ?: 0
            LaunchedEffect(versi) {
                kunciMuat.withLock {
                    if (pertama) {
                        pertama = false
                        versiDimuat = versi
                    } else if (versi != versiDimuat) {
                        versiDimuat = versi
                        isiState.value = muatIsi(app)
                    }
                }
            }
            // Tema dan warna dibaca ulang setiap versi naik: menggantinya di Gwado ikut memperbarui widget.
            val gaya = remember(versi) { GayaWidget(prefs.tema(), prefs.pilihanWarna().palet()) }
            CompositionLocalProvider(LocalGaya provides gaya) { Isi(app, isiState.value) }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        val buka = PendingIntent.getActivity(
            context,
            appWidgetId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val fallback = RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Widget Gwado belum bisa dimuat. Ketuk untuk membuka.")
            setOnClickPendingIntent(android.R.id.text1, buka)
        }
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }
}

/** Jumlah tugas yang masih harus dikerjakan + tugas terdekat. */
class WidgetTugas : WidgetGwado() {
    @Composable
    override fun Isi(context: Context, isi: IsiWidget?) = IsiTugas(context, isi)
}

/** Tugas terdekat + jam pengambilan terakhir (+ progres minggu ini kalau ada ruang). */
class WidgetTerdekat : WidgetGwado() {
    @Composable
    override fun Isi(context: Context, isi: IsiWidget?) = IsiTerdekat(context, isi)
}

class PenerimaTugas : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetTugas()
}

class PenerimaTerdekat : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetTerdekat()
}

/** Lapis bentuk putih yang diwarnai dari kode, mengisi seluruh induknya. */
@Composable
private fun Lapis(bentuk: Int, warna: GlanceColor) {
    Image(
        ImageProvider(bentuk), contentDescription = null, modifier = GlanceModifier.fillMaxSize(),
        contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(warna),
    )
}

/** Kartu widget: bayangan keras, garis, dan isi dari tiga lapis bentuk yang diwarnai dari kode. */
@Composable
private fun Kartu(isi: @Composable ColumnScope.() -> Unit) {
    val g = LocalGaya.current
    Box(GlanceModifier.fillMaxSize()) {
        Lapis(R.drawable.widget_bentuk_bayangan, g.bayangan)
        Lapis(R.drawable.widget_bentuk_garis, g.garis)
        Lapis(R.drawable.widget_bentuk_isi, g.kartuWarna)
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(start = 12.dp, top = 10.dp, end = 15.dp, bottom = 13.dp),
            content = isi,
        )
    }
}

@Composable
private fun ChipWidget(chip: Chip?) {
    val g = LocalGaya.current
    val warnaTeks = when (chip?.makna) {
        null -> g.redup
        Makna.LEWAT -> DI_ATAS_LEWAT
        Makna.MEPET -> DI_ATAS_MEPET
        Makna.NORMAL -> g.tinta
    }
    // Chip berlapis: latar luar = garis (diwarnai dari kode; putus-putus untuk tanpa deadline),
    // latar dalam = isi status tetap (lewat/mepet) atau warna kartu. Ukuran mengikuti teks.
    val isiChip = when (chip?.makna) {
        null -> GlanceModifier
        Makna.LEWAT -> GlanceModifier.background(ImageProvider(R.drawable.widget_chip_isi_lewat))
        Makna.MEPET -> GlanceModifier.background(ImageProvider(R.drawable.widget_chip_isi_mepet))
        Makna.NORMAL -> GlanceModifier.background(ImageProvider(R.drawable.widget_chip_bentuk_isi), colorFilter = ColorFilter.tint(g.kartuWarna))
    }
    val garisChip = if (chip == null) R.drawable.widget_chip_bentuk_putus else R.drawable.widget_chip_bentuk_garis
    Box(GlanceModifier.background(ImageProvider(garisChip), colorFilter = ColorFilter.tint(if (chip == null) g.redup else g.garis))) {
        Box(isiChip.padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text(
                (chip?.label ?: "tanpa deadline").uppercase(),
                style = TextStyle(color = warnaTeks, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TeksKosong(teks: String) {
    Text(teks, style = TextStyle(color = LocalGaya.current.redup, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 2)
}

/**
 * Label widget Tugas: "TUGAS", ditambah jumlah yang mendesak (merah) kalau ada.
 * [duaBaris] untuk widget sempit: keterangan mendesak di baris kedua.
 */
@Composable
private fun LabelTugas(isi: IsiWidget?, duaBaris: Boolean, modifier: GlanceModifier = GlanceModifier) {
    val g = LocalGaya.current
    val mendesak = isi?.mendesak ?: 0
    val gayaMerah = g.label.copy(color = g.merah)
    if (duaBaris) {
        Column(modifier) {
            Text("TUGAS", style = g.label)
            if (mendesak > 0) Text("$mendesak MENDESAK", style = gayaMerah, maxLines = 1)
        }
    } else {
        Row(modifier) {
            Text("TUGAS", style = g.label)
            if (mendesak > 0) Text(" · $mendesak MENDESAK", style = gayaMerah, maxLines = 1)
        }
    }
}

/** Judul + chip tugas pertama; ketuk = buka detailnya. */
@Composable
private fun TugasPertama(context: Context, isi: IsiWidget?, barisJudul: Int) {
    val pertama = isi?.terdekat?.firstOrNull()
    val g = LocalGaya.current
    when {
        isi == null -> TeksKosong("Buka Gwado")
        pertama == null -> TeksKosong(pesanKosong(isi, singkat = true))
        else -> Column(GlanceModifier.fillMaxWidth().clickable(bukaGwado(context, pertama.id))) {
            Text(pertama.judul, style = g.judul.copy(fontSize = 12.sp), maxLines = barisJudul)
            Spacer(GlanceModifier.height(4.dp))
            ChipWidget(pertama.chip)
        }
    }
}

/**
 * Angka = tugas yang masih harus dikerjakan (sama dengan ubin Aktif di beranda); seberapa
 * mendesak terlihat dari label dan chip tugas terdekat. Tata letak menurut ukuran: 1×1 = angka
 * di atas chip; tinggi = angka sebesar ruangnya di atas; 2×1 = label dan angka satu baris, tugas di bawahnya;
 * lebih lebar = angka besar di kiri, chip di kanan, judul + keterangan selebar widget.
 */
@Composable
private fun IsiTugas(context: Context, isi: IsiWidget?) {
    val g = LocalGaya.current
    val beranda = bukaGwado(context)
    val angka = isi?.jumlah?.toString() ?: "–"
    val gayaAngka = TextStyle(color = g.tinta, fontSize = 40.sp, fontWeight = FontWeight.Bold)
    val ukuran = LocalSize.current
    Kartu {
        when {
            ukuran.width < LEBAR_SATU_KOTAK -> Column(
                GlanceModifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val pertama = isi?.terdekat?.firstOrNull()
                val besar = ukuranAngkaSempit(
                    ukuran.width.value, ukuran.height.value, angka.length, adaChip = pertama != null,
                    skalaHuruf = context.resources.configuration.fontScale,
                )
                Text(angka, style = gayaAngka.copy(fontSize = besar.sp), maxLines = 1, modifier = GlanceModifier.clickable(beranda))
                if (pertama != null) {
                    Spacer(GlanceModifier.height(4.dp))
                    Box(GlanceModifier.clickable(bukaGwado(context, pertama.id))) { ChipWidget(pertama.chip) }
                }
            }
            ukuran.height >= TINGGI_ANGKA_BESAR -> {
                Column(GlanceModifier.fillMaxWidth().defaultWeight().clickable(beranda)) {
                    LabelTugas(isi, duaBaris = false)
                    val besar = ukuranAngkaTinggi(
                        ukuran.width.value, ukuran.height.value, angka.length,
                        skalaHuruf = context.resources.configuration.fontScale,
                    )
                    Text(angka, style = gayaAngka.copy(fontSize = besar.sp), maxLines = 1)
                }
                TugasPertama(context, isi, barisJudul = 2)
            }
            ukuran.width < LEBAR_DUA_KOTAK -> {
                Row(
                    GlanceModifier.fillMaxWidth().defaultWeight().clickable(beranda),
                    verticalAlignment = Alignment.Top,
                ) {
                    LabelTugas(isi, duaBaris = true, modifier = GlanceModifier.defaultWeight())
                    Text(angka, style = gayaAngka.copy(fontSize = 46.sp))
                }
                TugasPertama(context, isi, barisJudul = 1)
            }
            else -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Text(angka, style = gayaAngka.copy(fontSize = 52.sp), modifier = GlanceModifier.clickable(beranda))
                Spacer(GlanceModifier.width(12.dp))
                // Lebar: chip di ujung kanan baris label, lalu judul + keterangan selebar widget.
                val pertama = isi?.terdekat?.firstOrNull()
                Column(GlanceModifier.defaultWeight()) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        LabelTugas(isi, duaBaris = false, modifier = GlanceModifier.defaultWeight().clickable(beranda))
                        if (pertama != null) {
                            Box(GlanceModifier.clickable(bukaGwado(context, pertama.id))) { ChipWidget(pertama.chip) }
                        }
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    when {
                        isi == null -> TeksKosong("Buka Gwado")
                        pertama == null -> TeksKosong(pesanKosong(isi, singkat = false))
                        else -> Column(GlanceModifier.fillMaxWidth().clickable(bukaGwado(context, pertama.id))) {
                            Text(pertama.judul, style = g.judul, maxLines = 2)
                            Text(pertama.keterangan, style = g.kecil, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Baris tugas sebanyak yang muat (tanpa baris terpotong), sisanya disebut "+N lagi" di kepala.
 * Kalau semua tugas muat dan masih ada ruang: baris rinci (mata kuliah + tanggal), lalu progres
 * minggu ini di bawah.
 */
@Composable
private fun IsiTerdekat(context: Context, isi: IsiWidget?) {
    val g = LocalGaya.current
    val beranda = bukaGwado(context)
    val tata = tataTerdekat(LocalSize.current.height.value, isi?.terdekat?.size ?: 0, isi?.progres != null)
    val tampil = isi?.terdekat.orEmpty().take(tata.baris)
    val lagi = (isi?.jumlah ?: 0) - tampil.size
    Kartu {
        Row(
            GlanceModifier.fillMaxWidth().padding(bottom = 4.dp).clickable(beranda),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("TERDEKAT", style = g.label)
            if (lagi > 0) Text("  · +$lagi LAGI", style = g.label, maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            isi?.diambil?.let { Text("diambil $it", style = g.label, maxLines = 1) }
        }
        when {
            isi == null -> TeksKosong("Buka Gwado")
            tampil.isEmpty() -> TeksKosong(pesanKosong(isi, singkat = false))
            else -> tampil.forEachIndexed { i, b ->
                if (i > 0) Spacer(GlanceModifier.fillMaxWidth().height(2.dp).background(g.garisHalus))
                Row(
                    GlanceModifier.fillMaxWidth().padding(vertical = if (tata.rinci) 5.dp else 3.dp)
                        .clickable(bukaGwado(context, b.id)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChipWidget(b.chip)
                    Spacer(GlanceModifier.width(8.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        Text(b.judul, style = g.judul, maxLines = 1)
                        if (tata.rinci) Text(b.keterangan, style = g.kecil, maxLines = 1)
                    }
                }
            }
        }
        val progres = isi?.progres
        if (tata.progres && progres != null) {
            Spacer(GlanceModifier.defaultWeight())
            Column(GlanceModifier.fillMaxWidth().clickable(beranda)) {
                Text("MINGGU INI · ${progres.selesai} DARI ${progres.total} SELESAI", style = g.label, maxLines = 1)
                Spacer(GlanceModifier.height(5.dp))
                LinearProgressIndicator(
                    progress = progres.selesai.toFloat() / progres.total,
                    modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                    color = g.aksen,
                    backgroundColor = g.ubin,
                )
            }
        }
    }
}
