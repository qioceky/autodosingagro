package id.autodosingagro

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File
import java.io.FileOutputStream
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.autodosingagro.data.*
import java.time.LocalDate

@Composable
fun KepalaLayar(judul: String, sub: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        FaIcon(Fa.CHEV_L, size = 20.sp, color = Biru,
            modifier = Modifier.size(48.dp)
                .clickable(onClickLabel = "Kembali") { onBack() }.padding(11.dp))
        Column(Modifier.weight(1f)) {
            Text(judul, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
            Text(sub, fontSize = 13.sp, color = TeksAbu)
        }
    }
}

fun formatRp(n: Long): String = "Rp " + String.format(LocaleID, "%,d", n)

/** Teks ringkasan usaha tani bersama layar dan laporan PDF. */
fun teksTotalBiaya(totalBiaya: Long): String = "Total biaya: ${formatRp(totalBiaya)}"
fun teksTotalPanen(totalPanen: Long, totalKg: Double): String =
    "Total hasil panen: ${formatRp(totalPanen)}" +
        if (totalKg > 0) " (${totalKg.fmtID(1)} kg)" else ""

/* ---------------- DIAGNOSA GEJALA ---------------- */

@Composable
fun DiagnosaScreen(onBack: () -> Unit) {
    var pilih by remember { mutableStateOf<Gejala?>(null) }
    var fotoScan by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) fotoScan = bmp
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { KepalaLayar("Diagnosis Tanaman", "Foto tanaman yang rusak, lalu cocokkan gejalanya di bawah — tampil kemungkinan penyebab dan tindakannya", onBack) }
        item {
            Column(Modifier.padding(horizontal = 18.dp)) {
                Button(onClick = { kamera.launch(null) }, shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Biru),
                    modifier = Modifier.fillMaxWidth()) {
                    FaIcon(Fa.CAMERA, size = 14.sp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Pindai atau foto tanaman rusak", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                val bmp = fotoScan
                if (bmp != null) {
                    Spacer(Modifier.height(10.dp))
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "foto tanaman rusak",
                        modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop)
                    Text("Bandingkan foto ini dengan gejala di bawah: warna dan bentuk bercak, daun layu atau keriting, buah busuk, atau ada hama yang terlihat. Ketuk gejala yang paling mirip.",
                        fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        items(GejalaDB.semua) { g ->
            val aktif = pilih?.nama == g.nama
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
                .semantics(mergeDescendants = true) { role = Role.Button; selected = aktif }
                .clickable(onClickLabel = if (aktif) "Tutup gejala ${g.nama}" else "Lihat gejala ${g.nama}") { pilih = if (aktif) null else g }) {
                Column(Modifier.padding(13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FaIcon(g.ikon, size = 17.sp, color = Biru)
                        Spacer(Modifier.width(10.dp))
                        Text(g.nama, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TeksGelap,
                            modifier = Modifier.weight(1f))
                        FaIcon(if (aktif) Fa.CHEV_L else Fa.CHEV_R, size = 12.sp, color = TeksAbu)
                    }
                    if (aktif) {
                        Spacer(Modifier.height(8.dp))
                        Text("Kemungkinan penyebab", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
                        Text(g.kemungkinan, fontSize = 13.sp, color = TeksGelap)
                        Spacer(Modifier.height(6.dp))
                        Text("Tindakan", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
                        Text(g.tindakan, fontSize = 13.sp, color = TeksGelap)
                    }
                }
            }
        }
        item {
            Text("Diagnosis ini berbasis gejala umum untuk bahan belajar ATPH — untuk kepastian di lapangan, cocokkan dengan pengamatan langsung dan konsultasikan ke guru atau penyuluh.",
                fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(18.dp))
        }
    }
}

/* ---------------- KALENDER TANAM ---------------- */

@Composable
fun KalenderScreen(onBack: () -> Unit) {
    val namaBulan = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    var bulan by remember { mutableStateOf(LocalDate.now().monthValue) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            KepalaLayar("Kalender Tanam", "Tanaman yang cocok mulai ditanam per bulan dan musimnya", onBack)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 18.dp)) {
                items((1..12).toList()) { b ->
                    ChipPilih(namaBulan[b - 1], bulan == b, if (KalenderDB.musimBulan(b) == "Musim Hujan") Fa.RAIN else Fa.SUN) { bulan = b }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("${namaBulan[bulan - 1]} — ${KalenderDB.musimBulan(bulan)}",
                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = BiruKartu,
                modifier = Modifier.padding(horizontal = 18.dp))
            Spacer(Modifier.height(8.dp))
        }
        items(TanamanDB.semua) { t ->
            val info = KalenderDB.data[t.id]
            val cocok = if (info == null) true else info.second.contains(bulan)
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TanamanIcon(t, size = 28.dp, color = if (cocok) Biru else TeksAbu)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.nama, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            color = if (cocok) TeksGelap else TeksAbu)
                        Text(info?.first ?: "Tanaman kustom — dianggap cocok sepanjang tahun", fontSize = 13.sp, color = TeksAbu)
                    }
                    Text(if (cocok) "Cocok tanam" else "Kurang cocok",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = if (cocok) HijauGelap else TeksAbu)
                }
            }
        }
        item {
            Text("Acuan umum iklim Indonesia (musim hujan ±Okt–Apr, kemarau ±Mei–Sep) — tiap daerah bisa bergeser, sesuaikan dengan pola hujan setempat dan ketersediaan air.",
                fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(18.dp))
        }
    }
}

/* ---------------- USAHA TANI (BIAYA & PANEN) ---------------- */

@Composable
fun UsahaScreen(
    tanamanSaya: List<TanamanSaya>, logs: List<LogTumbuh>, transaksi: List<Transaksi>,
    onTambah: (Transaksi) -> Unit, onHapus: (Long) -> Unit, onBack: () -> Unit
) {
    val context = LocalContext.current
    var petakId by rememberSaveable { mutableStateOf(tanamanSaya.firstOrNull()?.id) }
    var jenis by rememberSaveable { mutableStateOf("Biaya") }
    var keterangan by rememberSaveable { mutableStateOf("") }
    var nominal by rememberSaveable { mutableStateOf("") }
    var hasilKg by rememberSaveable { mutableStateOf("") }
    var hapusTrx by remember { mutableStateOf<Transaksi?>(null) }
    var pesan by remember { mutableStateOf("") }

    val petak = tanamanSaya.firstOrNull { it.id == petakId } ?: tanamanSaya.firstOrNull()
    val trxPetak = transaksi.filter { it.tanamanSayaId == petak?.id }.sortedByDescending { it.tanggal }
    val totalBiaya = trxPetak.filter { it.jenis == "Biaya" }.sumOf { it.nominal }
    val totalPanenRp = trxPetak.filter { it.jenis == "Panen" }.sumOf { it.nominal }
    val totalKg = trxPetak.filter { it.jenis == "Panen" }.sumOf { it.hasilKg }
    val laba = totalPanenRp - totalBiaya

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { KepalaLayar("Usaha Tani", "Catat biaya dan hasil panen per petak — laba atau rugi dihitung otomatis", onBack) }
        if (tanamanSaya.isEmpty()) {
            item {
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    Kosong(Fa.WALLET, "Belum ada tanaman dipantau. Tambahkan tanaman di tab Pantau, lalu catat biaya dan panennya di sini.")
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp)) {
                    items(tanamanSaya, key = { it.id }) { ts ->
                        ChipPilih(ts.label, petak?.id == ts.id) { petakId = ts.id }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.WALLET, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Ringkasan ${petak?.label ?: ""}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(teksTotalBiaya(totalBiaya), fontSize = 13.sp)
                        Text(teksTotalPanen(totalPanenRp, totalKg), fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.TREND, size = 13.sp, color = if (laba >= 0) Hijau else Merah)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                (if (laba >= 0) "Laba: " else "Rugi: ") + formatRp(kotlin.math.abs(laba)),
                                fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = if (laba >= 0) HijauGelap else Merah
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = {
                            val t = petak?.let { TanamanDB.byId(it.tanamanId) }
                            val teks = buildString {
                                append("REKAP — Auto Dosing Agro Technology\n")
                                append("Petak: ${petak?.label} (${t?.nama})\n")
                                append(if ((petak?.hst() ?: 0) < 0) "Rencana tanam: mulai dalam ${-(petak?.hst() ?: 0)} hari\n" else "Umur: ${petak?.hst()} HST • Fase: ${t?.fasePada(petak?.hst() ?: 0)?.nama ?: "-"}\n")
                                append("Total biaya: ${formatRp(totalBiaya)}\n")
                                append("Hasil panen: ${totalKg.fmtID(1)} kg = ${formatRp(totalPanenRp)}\n")
                                append((if (laba >= 0) "Laba: " else "Rugi: ") + formatRp(kotlin.math.abs(laba)))
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, teks)
                            }
                            try { context.startActivity(Intent.createChooser(intent, "Bagikan Rekap")) } catch (e: Exception) { }
                        }, shape = RoundedCornerShape(14.dp)) {
                            FaIcon(Fa.SHARE, size = 13.sp, color = Biru)
                            Spacer(Modifier.width(7.dp))
                            Text("Bagikan Rekap", fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Tambah Catatan", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                    modifier = Modifier.padding(horizontal = 18.dp))
                Spacer(Modifier.height(8.dp))
                Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipPilih("Biaya", jenis == "Biaya", Fa.WALLET) { jenis = "Biaya" }
                        ChipPilih("Panen", jenis == "Panen", Fa.COINS) { jenis = "Panen" }
                    }
                    Field(if (jenis == "Biaya") "Keterangan biaya (misalnya Beli NPK 10 kg)" else "Keterangan panen (misalnya Panen ke-3 cabai)",
                        keterangan, { keterangan = it })
                    Field("Nominal (Rp)", nominal, { nominal = it }, angka = true, hint = "contoh: 150000")
                    if (jenis == "Panen") Field("Hasil panen (kg)", hasilKg, { hasilKg = it }, angka = true, hint = "contoh: 25")
                    if (pesan.isNotBlank()) Text(pesan, color = Merah, fontSize = 13.sp)
                    Button(onClick = {
                        val nom = nominal.replace(".", "").replace(",", "").toLongOrNull()
                        when {
                            petak == null -> pesan = "Pilih petak dulu."
                            keterangan.isBlank() -> pesan = "Isi keterangan dulu."
                            nom == null || nom <= 0 -> pesan = "Nominal tidak valid — isi angka rupiah, misalnya 150000."
                            else -> {
                                onTambah(Transaksi(System.currentTimeMillis(), petak.id, LocalDate.now(), jenis,
                                    keterangan.trim(), nom, if (jenis == "Panen") (hasilKg.toDoubleID() ?: 0.0).coerceAtLeast(0.0) else 0.0))
                                keterangan = ""; nominal = ""; hasilKg = ""; pesan = ""
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Biru),
                        shape = RoundedCornerShape(14.dp)) { Text("Simpan Catatan", fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(12.dp))
                Text("Riwayat ${petak?.label ?: ""}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                    modifier = Modifier.padding(horizontal = 18.dp))
                Spacer(Modifier.height(6.dp))
            }
            items(trxPetak) { tr ->
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        FaIcon(if (tr.jenis == "Panen") Fa.COINS else Fa.WALLET, size = 15.sp,
                            color = if (tr.jenis == "Panen") Hijau else Biru)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr.keterangan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${tr.tanggal.format(fmtTanggal)} • ${tr.jenis}" +
                                (if (tr.jenis == "Panen" && tr.hasilKg > 0) " • ${tr.hasilKg.fmtID(1)} kg" else ""),
                                fontSize = 13.sp, color = TeksAbu)
                        }
                        Text((if (tr.jenis == "Panen") "+ " else "− ") + formatRp(tr.nominal),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = if (tr.jenis == "Panen") HijauGelap else TeksGelap)
                        Spacer(Modifier.width(8.dp))
                        FaIcon(Fa.TRASH, size = 13.sp, color = TeksAbu,
                            modifier = Modifier.size(48.dp)
                                .clickable(onClickLabel = "Hapus catatan ${tr.keterangan}") { hapusTrx = tr }
                                .padding(14.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    hapusTrx?.let { tr ->
        DialogHapus("Hapus Catatan?",
            "\"${tr.keterangan}\" (${formatRp(tr.nominal)}) akan dihapus dari riwayat usaha tani.",
            onBatal = { hapusTrx = null },
            onHapus = { onHapus(tr.id); hapusTrx = null })
    }
}

/* ---------------- GRAFIK PERTUMBUHAN ---------------- */

@Composable
fun GrafikTinggi(logs: List<LogTumbuh>) {
    val urut = logs.sortedBy { it.tanggal }
    if (urut.size < 2) return
    val minT = urut.minOf { it.tinggiCm }
    val maxT = urut.maxOf { it.tinggiCm }
    val rentang = (maxT - minT).takeIf { it > 0 } ?: 1.0
    val naik = urut.last().tinggiCm - urut.first().tinggiCm
    val hari = (urut.last().tanggal.toEpochDay() - urut.first().tanggal.toEpochDay()).coerceAtLeast(1)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaIcon(Fa.TREND, size = 14.sp, color = Biru)
            Spacer(Modifier.width(7.dp))
            Text("Grafik Tinggi Tanaman", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
        }
        Spacer(Modifier.height(6.dp))
        val progresGrafik = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
        androidx.compose.runtime.LaunchedEffect(urut.size) {
            progresGrafik.snapTo(0f)
            progresGrafik.animateTo(1f, androidx.compose.animation.core.tween(700,
                easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val padKiri = 8f; val padAtas = 10f; val padBawah = 10f
            val w = size.width - padKiri * 2
            val h = size.height - padAtas - padBawah
            val titik = urut.mapIndexed { i, l ->
                val x = padKiri + if (urut.size == 1) w / 2 else w * i / (urut.size - 1)
                val y = padAtas + h * (1 - (l.tinggiCm - minT) / rentang).toFloat()
                androidx.compose.ui.geometry.Offset(x, y)
            }
            val batasX = padKiri + w * progresGrafik.value
            for (i in 0 until titik.size - 1) {
                if (titik[i].x <= batasX) {
                    val akhir = if (titik[i + 1].x <= batasX) titik[i + 1]
                        else androidx.compose.ui.geometry.Offset(batasX,
                            titik[i].y + (titik[i + 1].y - titik[i].y) *
                                ((batasX - titik[i].x) / (titik[i + 1].x - titik[i].x).coerceAtLeast(1f)))
                    drawLine(color = Biru, start = titik[i], end = akhir, strokeWidth = 4f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            titik.filter { it.x <= batasX }.forEach { drawCircle(color = Hijau, radius = 6f, center = it) }
        }
        Text("Tertinggi ${maxT.fmtID(1)} cm • Terendah ${minT.fmtID(1)} cm • Naik ${naik.fmtID(1)} cm dalam $hari hari (±${(naik / hari).fmtID(2)} cm/hari)",
            fontSize = 13.sp, color = TeksAbu)
    }
}

/** Baca foto dari galeri dengan downsample (hemat memori) + rotasi EXIF. */
fun bacaFotoKecil(context: Context, uri: Uri, maksSisi: Int = 1024): Bitmap? {
    return try {
        val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, batas) }
        var sampel = 1
        while (maxOf(batas.outWidth, batas.outHeight) / (sampel * 2) >= maksSisi) sampel *= 2
        val opsi = BitmapFactory.Options().apply { inSampleSize = sampel }
        var bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opsi) }
            ?: return null
        val exif = try {
            context.contentResolver.openInputStream(uri)?.use {
                android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) { android.media.ExifInterface.ORIENTATION_NORMAL }
        val derajat = when (exif) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (derajat != 0f) {
            val matriks = android.graphics.Matrix().apply { postRotate(derajat) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matriks, true)
        }
        bmp
    } catch (e: Exception) { null }
}

fun simpanFotoDariUri(context: Context, uri: Uri): String? {
    return try {
        val bmp = bacaFotoKecil(context, uri) ?: return null
        val s = minOf(bmp.width, bmp.height)
        val crop = Bitmap.createBitmap(bmp, (bmp.width - s) / 2, (bmp.height - s) / 2, s, s)
        val scaled = Bitmap.createScaledBitmap(crop, 512, 512, true)
        val dir = File(context.filesDir, "foto_kustom").apply { mkdirs() }
        val out = File(dir, "foto_" + System.currentTimeMillis() + ".jpg")
        FileOutputStream(out).use { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        out.absolutePath
    } catch (e: Exception) { null }
}

/* ---------------- TAMBAH TANAMAN KUSTOM ---------------- */

@Composable
fun TambahTanamanScreen(onSimpan: (Tanaman) -> Unit, onBack: () -> Unit) {
    var nama by rememberSaveable { mutableStateOf("") }
    var latin by rememberSaveable { mutableStateOf("") }
    var kategori by rememberSaveable { mutableStateOf("Sayuran") }
    var panenMin by rememberSaveable { mutableStateOf("") }
    var panenMax by rememberSaveable { mutableStateOf("") }
    var jarak by rememberSaveable { mutableStateOf("") }
    var populasi by rememberSaveable { mutableStateOf("") }
    var deskripsi by rememberSaveable { mutableStateOf("") }
    var fotoRes by remember { mutableStateOf(0) }
    var fotoUri by remember { mutableStateOf<Uri?>(null) }
    var pesan by remember { mutableStateOf("") }
    val context = LocalContext.current
    val pemilihFoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) fotoUri = uri
    }

    // Ikon mengikuti foto bawaan yang dipilih; tanpa foto, ikon bawaan menurut kategori
    // (bukan selalu kedelai). Pilihan ikon terpisah memang tidak ditampilkan.
    val pasanganFotoIkon = listOf(
        R.drawable.foto_padi to R.drawable.ic_padi,
        R.drawable.foto_jagung to R.drawable.ic_jagung,
        R.drawable.foto_kedelai to R.drawable.ic_kedelai,
        R.drawable.foto_cabai_merah to R.drawable.ic_cabai_merah,
        R.drawable.foto_cabai_rawit to R.drawable.ic_cabai_rawit,
        R.drawable.foto_tomat to R.drawable.ic_tomat,
        R.drawable.foto_bawang_merah to R.drawable.ic_bawang_merah,
        R.drawable.foto_mentimun to R.drawable.ic_mentimun
    )
    val pilihanKategori = listOf("Tanaman Pangan", "Hortikultura", "Sayuran", "Buah", "Umbi", "Rempah", "Lainnya")

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            KepalaLayar("Tambah Tanaman Baru", "Tanaman buatanmu sendiri — muncul di Jenis Tanaman, Pantau, Kalkulator dan Kalender", onBack)
            Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Nama tanaman *", nama, { nama = it }, hint = "contoh: Bayam")
                Field("Nama latin (opsional)", latin, { latin = it }, hint = "contoh: Amaranthus spp.")
                LabelInput("Kategori")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pilihanKategori) { k -> ChipPilih(k, kategori == k) { kategori = k } }
                }
                LabelInput("Foto tanaman")
                Text("Pakai foto bawaan atau foto tanamanmu sendiri dari galeri.",
                    fontSize = 13.sp, color = TeksAbu)
                val pilihanFoto = pasanganFotoIkon.map { it.first }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pilihanFoto) { res ->
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (fotoRes == res && fotoUri == null) Biru else Color.White)
                                .semantics { role = Role.Button; selected = fotoRes == res && fotoUri == null; contentDescription = "Foto bawaan tanaman" }
                                .clickable(onClickLabel = "Pakai foto bawaan ini") { fotoRes = res; fotoUri = null },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(painter = androidx.compose.ui.res.painterResource(res),
                                contentDescription = "foto bawaan",
                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop)
                        }
                    }
                }
                OutlinedButton(onClick = { pemilihFoto.launch("image/*") },
                    shape = RoundedCornerShape(14.dp)) {
                    FaIcon(Fa.IMAGE, size = 14.sp, color = Biru)
                    Spacer(Modifier.width(8.dp))
                    Text("Pilih Foto dari Galeri", fontSize = 13.sp)
                }
                val uriTerpilih = fotoUri
                if (uriTerpilih != null) {
                    val bmpPreview = remember(uriTerpilih) { bacaFotoKecil(context, uriTerpilih, 512) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (bmpPreview != null) {
                            Image(bitmap = bmpPreview.asImageBitmap(), contentDescription = "foto pilihan",
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text("Foto dari galerimu akan dipakai untuk tanaman ini.",
                            fontSize = 13.sp, color = TeksGelap, modifier = Modifier.weight(1f))
                        FaIcon(Fa.TRASH, size = 15.sp, color = TeksAbu,
                            modifier = Modifier.size(48.dp)
                                .clickable(onClickLabel = "Hapus foto pilihan") { fotoUri = null }
                                .padding(13.dp))
                    }
                }
                Field("Panen mulai (HST) *", panenMin, { panenMin = it }, angka = true, hint = "contoh: 25")
                Field("Panen selesai (HST) *", panenMax, { panenMax = it }, angka = true, hint = "contoh: 35")
                Field("Jarak tanam", jarak, { jarak = it }, hint = "contoh: 20 × 20 cm")
                Field("Populasi per hektar (tanaman)", populasi, { populasi = it }, angka = true, hint = "kosongkan bila tidak tahu")
                Field("Deskripsi singkat", deskripsi, { deskripsi = it }, hint = "catatan tentang tanaman ini")
                Text("Fase pertumbuhan dan jadwal pupuknya dibuat otomatis memakai pola umum (4 fase + pupuk dasar dan 2 susulan) mengikuti umur panen yang kamu isi — dosisnya bisa kamu sesuaikan lagi lewat Kalkulator Dosis.",
                    fontSize = 13.sp, color = TeksAbu)
                if (pesan.isNotBlank()) Text(pesan, color = Merah, fontSize = 13.sp)
                Button(onClick = {
                    val pMin = panenMin.toIntOrNull(); val pMax = panenMax.toIntOrNull()
                    val pop = populasi.toIntOrNull()
                    when {
                        nama.isBlank() -> pesan = "Nama tanaman wajib diisi."
                        pMin == null || pMax == null || pMin <= 0 || pMax <= pMin ->
                            pesan = "Umur panen tidak valid — panen selesai harus lebih besar dari panen mulai (HST)."
                        populasi.isNotBlank() && (pop == null || pop <= 0) ->
                            pesan = "Populasi per hektar harus angka lebih dari 0, atau kosongkan bila tidak tahu."
                        else -> {
                            val m = pMax
                            val tanaman = Tanaman(
                                id = "kustom-" + System.currentTimeMillis(),
                                nama = nama.trim(),
                                latin = latin.trim().ifBlank { "—" },
                                kategori = kategori,
                                ikon = pasanganFotoIkon.firstOrNull { fotoUri == null && it.first == fotoRes }?.second
                                    ?: when (kategori) {
                                        "Tanaman Pangan" -> R.drawable.ic_padi
                                        "Buah" -> R.drawable.ic_melon
                                        "Umbi" -> R.drawable.ic_bawang_merah
                                        "Rempah" -> R.drawable.ic_cabai_rawit
                                        "Hortikultura" -> R.drawable.ic_tomat
                                        else -> R.drawable.ic_sawi
                                    },
                                foto = if (fotoUri == null) fotoRes else 0,
                                fotoPath = fotoUri?.let { simpanFotoDariUri(context, it) } ?: "", 
                                panenMin = pMin, panenMax = pMax,
                                jarakTanam = jarak.trim().ifBlank { "-" },
                                populasiPerHa = pop ?: 20000,
                                deskripsi = deskripsi.trim().ifBlank { "Tanaman kustom buatan pengguna." },
                                fase = listOf(
                                    Fase("Persemaian dan Awal Tanam", 0, (m * 0.15).toInt().coerceAtLeast(1),
                                        "Benih berkecambah atau bibit baru pindah tanam, daun pertama muncul.",
                                        "Jaga kelembapan media, lindungi dari hujan deras dan hama awal."),
                                    Fase("Pertumbuhan Vegetatif", (m * 0.15).toInt().coerceAtLeast(1), (m * 0.45).toInt(),
                                        "Daun dan batang tumbuh cepat, tanaman meninggi dan merimbun.",
                                        "Pupuk susulan sumber N, penyiangan, penyiraman teratur."),
                                    Fase("Generatif", (m * 0.45).toInt(), (m * 0.8).toInt(),
                                        "Muncul bunga, bakal buah, atau umbi mulai terbentuk dan membesar.",
                                        "Tekankan pupuk K, jaga air stabil, pantau hama buah dan penyakit."),
                                    Fase("Pematangan dan Panen", (m * 0.8).toInt(), m,
                                        "Hasil mulai matang dan siap dipanen bertahap atau serentak.",
                                        "Kurangi pupuk N, panen tepat waktu agar kualitas terbaik.")
                                ),
                                jadwal = listOf(
                                    AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 5000.0), Pupuk("NPK 15-15-15", 150.0)),
                                        "Jadwal umum tanaman kustom — sesuaikan dengan rekomendasi setempat."),
                                    AplikasiPupuk("Susulan 1", (m * 0.3).toInt().coerceAtLeast(1), listOf(Pupuk("NPK 15-15-15", 100.0)),
                                        "Berikan di fase vegetatif."),
                                    AplikasiPupuk("Susulan 2", (m * 0.55).toInt(), listOf(Pupuk("NPK 15-15-15", 75.0), Pupuk("KCl", 50.0)),
                                        "Berikan saat masuk fase generatif.")
                                )
                            )
                            onSimpan(tanaman)
                        }
                    }
                }, modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Biru),
                    shape = RoundedCornerShape(14.dp)) { Text("Simpan Tanaman Baru", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/* ---------------- JADWAL PUPUK ---------------- */

@Composable
fun BarisGrafik(label: String, nilai: Int, maks: Int, warna: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, color = TeksGelap, modifier = Modifier.width(118.dp))
        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE8EEF2))) {
            if (nilai > 0 && maks > 0) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(nilai.toFloat() / maks)
                    .clip(RoundedCornerShape(8.dp)).background(warna))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("$nilai", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
            modifier = Modifier.width(24.dp))
    }
}

@Composable
fun JadwalScreen(tanamanSaya: List<TanamanSaya>, pengingatAktif: Boolean, onBack: () -> Unit) {
    val hariIni = LocalDate.now()
    val ctxJadwal = LocalContext.current
    val storeJadwal = remember { Store(ctxJadwal) }
    val jamTeks = "%02d.%02d".format(storeJadwal.pengingatJam() / 60, storeJadwal.pengingatJam() % 60)
    val h1Teks = if (storeJadwal.pengingatH1()) " + pengingat H-1" else "" 
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            KepalaLayar("Jadwal Pupuk", "Semua jadwal pemupukan tanamanmu lengkap dengan tanggalnya", onBack)
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    FaIcon(Fa.BELL, size = 18.sp, color = if (pengingatAktif) Hijau else TeksAbu)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            if (pengingatAktif) "Pengingat pupuk aktif" else "Pengingat pupuk mati",
                            fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeksGelap
                        )
                        Text(
                            if (pengingatAktif) "Kamu akan diingatkan jam $jamTeks di hari pemupukan$h1Teks. Atur di tab Pengaturan."
                            else "Aktifkan pengingat pupuk di tab Pengaturan agar diingatkan di hari pemupukan.",
                            fontSize = 13.sp, color = TeksAbu
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (tanamanSaya.isNotEmpty()) {
            item {
                val total = tanamanSaya.size
                var hidup = 0; var selesai = 0
                val tahap = intArrayOf(0, 0, 0, 0, 0)
                var jLewat = 0; var jHariIni = 0; var jDatang = 0
                tanamanSaya.forEach { ts ->
                    val t = TanamanDB.byId(ts.tanamanId) ?: return@forEach
                    val h = ts.hst()
                    if (h > t.panenMax) selesai++ else hidup++
                    val pr = t.progres(h)
                    when {
                        h > t.panenMax -> tahap[4]++
                        pr < 0.25f -> tahap[0]++
                        pr < 0.5f -> tahap[1]++
                        pr < 0.75f -> tahap[2]++
                        else -> tahap[3]++
                    }
                    t.jadwal.forEach { app ->
                        val selisih = ts.tanggalTanam.plusDays(app.hst.toLong()).toEpochDay() - hariIni.toEpochDay()
                        when { selisih < 0 -> jLewat++; selisih == 0L -> jHariIni++; else -> jDatang++ }
                    }
                }
                val maksTahap = tahap.max().coerceAtLeast(1)
                val maksJadwal = maxOf(jLewat, jHariIni, jDatang).coerceAtLeast(1)
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.CHART, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Ringkasan dan Grafik Tanamanmu", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth()) {
                            listOf("Dipantau" to total, "Masih tumbuh" to hidup, "Selesai atau lewat" to selesai).forEach { (label, n) ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$n", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Biru)
                                    Text(label, fontSize = 13.sp, color = TeksAbu)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Tanaman per tahap pertumbuhan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BiruKartu)
                        Spacer(Modifier.height(4.dp))
                        BarisGrafik("Awal tumbuh", tahap[0], maksTahap, Hijau)
                        BarisGrafik("Sedang tumbuh", tahap[1], maksTahap, Hijau)
                        BarisGrafik("Sudah besar", tahap[2], maksTahap, Biru)
                        BarisGrafik("Siap panen", tahap[3], maksTahap, Oranye)
                        BarisGrafik("Lewat masa tanam", tahap[4], maksTahap, TeksAbu)
                        Spacer(Modifier.height(12.dp))
                        Text("Status jadwal pemupukan", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BiruKartu)
                        Spacer(Modifier.height(4.dp))
                        BarisGrafik("Sudah lewat", jLewat, maksJadwal, TeksAbu)
                        BarisGrafik("Hari ini", jHariIni, maksJadwal, Hijau)
                        BarisGrafik("Akan datang", jDatang, maksJadwal, Biru)
                    }
                }
            }
        }
        if (tanamanSaya.isEmpty()) {
            item {
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    Kosong(Fa.CALENDAR, "Belum ada tanaman dipantau. Tambahkan tanaman di tab Pantau, jadwal pupuknya otomatis tampil di sini.")
                }
            }
        }
        items(tanamanSaya.filter { TanamanDB.byId(it.tanamanId) != null }, key = { it.id }) { ts ->
            val t = TanamanDB.byId(ts.tanamanId)!!
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TanamanIcon(t, size = 30.dp, color = Biru)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(ts.label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeksGelap)
                            Text(if (ts.hst() < 0) "${t.nama} • Rencana tanam ${ts.tanggalTanam.format(fmtTanggal)} • Mulai dalam ${-ts.hst()} hari"
                                 else "${t.nama} • Tanam ${ts.tanggalTanam.format(fmtTanggal)} • Umur ${ts.hst()} HST",
                                fontSize = 13.sp, color = TeksAbu)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    t.jadwal.sortedBy { it.hst }.forEach { app ->
                        val tanggal = ts.tanggalTanam.plusDays(app.hst.toLong())
                        val selisih = tanggal.toEpochDay() - hariIni.toEpochDay()
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text("${app.label} — ${labelUmurHst(app.hst)}", fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, color = BiruKartu)
                                Text(app.pupuk.joinToString { p -> "${p.nama} ${p.kgPerHa.fmtID(0)} kg/ha" },
                                    fontSize = 13.sp, color = TeksGelap)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(tanggal.format(fmtTanggal), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    when {
                                        selisih < 0 -> "sudah lewat"
                                        selisih == 0L -> "Hari ini"
                                        else -> "$selisih hari lagi"
                                    },
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    color = when {
                                        selisih < 0 -> TeksAbu
                                        selisih == 0L -> HijauGelap
                                        selisih <= 3 -> OranyeTeks
                                        else -> TeksAbu
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/* ---------------- KARTU CUACA (BERANDA) ---------------- */

private fun cuacaDariCache(json: String?): CuacaInfo? {
    if (json == null) return null
    return try {
        val j = org.json.JSONObject(json)
        CuacaInfo(j.getDouble("suhu"), j.getInt("kode"), j.getInt("lembap"), j.getDouble("angin"),
            j.getInt("hujan"), j.getDouble("max"), j.getDouble("min"))
    } catch (e: Exception) { null }
}

private fun cuacaKeCache(info: CuacaInfo): String =
    org.json.JSONObject().apply {
        put("suhu", info.suhu); put("kode", info.kode); put("lembap", info.kelembapan)
        put("angin", info.angin); put("hujan", info.peluangHujan); put("max", info.suhuMax); put("min", info.suhuMin)
    }.toString()

@Composable
fun KartuCuaca() {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var kota by remember { mutableStateOf(store.cuacaLokasi()) }
    var info by remember { mutableStateOf(cuacaDariCache(store.cuacaCache())) }
    var memuat by remember { mutableStateOf(false) }
    var dialogKota by remember { mutableStateOf(false) }

    fun segarkan() {
        memuat = true
        CuacaApi.ambil(kota.lat, kota.lon) { hasil ->
            memuat = false
            if (hasil != null) { info = hasil; store.simpanCuacaCache(cuacaKeCache(hasil)) }
        }
    }
    LaunchedEffect(kota) { segarkan() }

    val c = info
    Kartu(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FaIcon(Fa.PIN, size = 13.sp, color = Biru)
                Spacer(Modifier.width(6.dp))
                Text(kota.nama, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                    modifier = Modifier.weight(1f), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("Ganti kota", fontSize = 13.sp, color = BiruTeks, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.heightIn(min = 48.dp)
                        .clickable(onClickLabel = "Ganti kota cuaca") { dialogKota = true }
                        .padding(horizontal = 8.dp, vertical = 14.dp))
                FaIcon(Fa.UPDATE, size = 13.sp, color = Biru,
                    modifier = Modifier.size(48.dp)
                        .clickable(onClickLabel = "Segarkan cuaca") { segarkan() }.padding(14.dp))
            }
            if (c == null) {
                Spacer(Modifier.height(8.dp))
                Text(if (memuat) "Memuat cuaca…" else "Cuaca belum bisa dimuat — periksa internet lalu ketuk ikon segarkan.",
                    fontSize = 13.sp, color = TeksAbu)
            } else {
                val (label, kategori) = labelCuaca(c.kode)
                val glyph = when (kategori) {
                    "cerah" -> Fa.SUN
                    "cerahberawan" -> Fa.CLOUD_SUN
                    "hujan" -> Fa.RAIN
                    "petir" -> Fa.BOLT
                    "salju" -> Fa.SNOW
                    "kabut" -> Fa.SMOG
                    else -> Fa.CLOUD
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(58.dp).clip(CircleShape).background(HijauMuda),
                        contentAlignment = Alignment.Center) {
                        FaIcon(glyph, size = 26.sp, color = Hijau)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${c.suhu.fmtID(0)}°C", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                        Text("$label • ${c.suhuMin.fmtID(0)}°–${c.suhuMax.fmtID(0)}°C hari ini",
                            fontSize = 13.sp, color = TeksAbu)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FaIcon(Fa.DROPLET, size = 12.sp, color = Biru); Spacer(Modifier.width(5.dp))
                        Text("Lembap ${c.kelembapan}%", fontSize = 13.sp, color = TeksGelap)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FaIcon(Fa.WIND, size = 12.sp, color = Biru); Spacer(Modifier.width(5.dp))
                        Text("Angin ${c.angin.fmtID(0)} km/jam", fontSize = 13.sp, color = TeksGelap)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FaIcon(Fa.RAIN, size = 12.sp, color = Biru); Spacer(Modifier.width(5.dp))
                        Text("Hujan ${c.peluangHujan}%", fontSize = 13.sp, color = TeksGelap)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(HijauMuda).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        FaIcon(Fa.SEEDLING, size = 13.sp, color = HijauTua)
                        Spacer(Modifier.width(8.dp))
                        Text(saranCuaca(c), fontSize = 13.sp, color = HijauTua)
                    }
                }
                Text("Cuaca: Open-Meteo • diperbarui tiap aplikasi dibuka", fontSize = 13.sp, color = TeksAbu,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
    }

    if (dialogKota) {
        var kata by remember { mutableStateOf("") }
        var hasil by remember { mutableStateOf<List<KotaCuaca>>(emptyList()) }
        var dicari by remember { mutableStateOf(false) }
        var sudahCari by remember { mutableStateOf(false) }
        var pesanKota by remember { mutableStateOf("") }
        DialogA(
            judul = "Pilih kota atau daerah", ikon = Fa.PIN,
            warnaIkon = Biru, pastelIkon = BiruSangatMuda,
            teksBatal = "Tutup", teksAksi = "Cari", warnaAksi = Biru,
            onBatal = { dialogKota = false },
            onAksi = {
                if (kata.isBlank()) {
                    pesanKota = "Isi nama kota atau kabupaten dulu, misalnya Bogor."
                } else {
                    pesanKota = ""; dicari = true
                    CuacaApi.cariKota(kata.trim()) { r -> hasil = r; dicari = false; sudahCari = true }
                }
            }
        ) {
                Column {
                    OutlinedTextField(value = kata, onValueChange = { kata = it; pesanKota = "" },
                        label = { Text("Nama kota atau kabupaten") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    if (pesanKota.isNotBlank()) Text(pesanKota, fontSize = 13.sp, color = Merah,
                        modifier = Modifier.padding(top = 8.dp))
                    if (dicari) Text("Mencari…", fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(top = 8.dp))
                    else if (sudahCari && hasil.isEmpty()) Text(
                        "Kota tidak ditemukan. Periksa ejaannya, atau coba nama kabupaten/kota terdekat.",
                        fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(top = 8.dp))
                    hasil.take(6).forEach { k ->
                        Text(k.nama, fontSize = 13.sp, color = TeksGelap,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .semantics { role = Role.Button; contentDescription = k.nama }
                                .clickable(onClickLabel = "Pilih ${k.nama}") {
                                    kota = k; store.simpanCuacaLokasi(k); dialogKota = false
                                }.padding(vertical = 14.dp))
                    }
                    if (hasil.size > 6) Text(
                        "Menampilkan 6 dari ${hasil.size} hasil — persempit kata pencarian bila kota belum tampil.",
                        fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(top = 4.dp))
                }
        }
    }
}

/* ---------------- ORGANISME PERUSAK TANAMAN (OPT) ---------------- */

@Composable
fun OptScreen(onBack: () -> Unit) {
    var filter by remember { mutableStateOf("Hama") }
    val daftar = OptDB.semua.filter { it.jenis == filter }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            KepalaLayar("Organisme Perusak Tanaman", "Hama dan penyakit utama — gejala, pencegahan, dan pengendaliannya", onBack)
            Row(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipPilih("Hama", filter == "Hama", Fa.BUG) { filter = "Hama" }
                ChipPilih("Penyakit", filter == "Penyakit", Fa.SEEDLING) { filter = "Penyakit" }
            }
            Spacer(Modifier.height(10.dp))
        }
        items(daftar, key = { it.nama }) { o ->
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        if (o.foto != 0) {
                            Image(painter = androidx.compose.ui.res.painterResource(o.foto),
                                contentDescription = o.nama,
                                modifier = Modifier.size(74.dp).clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(12.dp))
                        } else {
                            Box(Modifier.size(74.dp).clip(RoundedCornerShape(14.dp)).background(HijauMuda),
                                contentAlignment = Alignment.Center) {
                                FaIcon(if (o.jenis == "Hama") Fa.BUG else Fa.SEEDLING, size = 28.sp, color = HijauTua)
                            }
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(o.nama, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeksGelap)
                            if (o.ilmiah.isNotEmpty()) {
                                Text(o.ilmiah, fontSize = 13.sp, color = TeksAbu,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                            }
                            Text("${o.jenis} • Sasaran: ${o.sasaran}", fontSize = 13.sp, color = BiruKartu)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Gejala", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
                    Text(o.gejala, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Pencegahan", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
                    Text(o.pencegahan, fontSize = 13.sp, color = TeksGelap)
                    Spacer(Modifier.height(6.dp))
                    Text("Pengendalian", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
                    Text(o.pengendalian, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                    if (o.catatan.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Catatan lapangan", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BiruKartu)
                        Text(o.catatan, fontSize = 13.sp, color = TeksGelap)
                    }
                }
            }
        }
        item {
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Cara Melakukan Pengamatan Lapangan", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Tentukan petak pengamatan yang mewakili kondisi lahan — jangan hanya memilih tanaman yang tampak rusak.",
                        "Amati beberapa titik menyebar (pola diagonal atau zig-zag). Jumlah contoh dan interval mengikuti pedoman komoditas setempat.",
                        "Periksa organ sesuai hama: pangkal rumpun (wereng), batang atau pucuk (penggerek dan ulat grayak), malai (walang sangit), pucuk atau bawah daun atau bunga (thrips dan kutu), buah (lalat buah).",
                        "Catat tanggal, lokasi, umur tanaman, jumlah contoh, tanaman terserang, tingkat kerusakan, stadia hama dan musuh alami.",
                        "Bandingkan dengan ambang kendali resmi atau lokal. Bila identifikasi tak pasti atau serangan naik cepat, konsultasikan ke POPT."
                    ).forEachIndexed { i, l ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Text("${i + 1}.", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Biru)
                            Spacer(Modifier.width(7.dp))
                            Text(l, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                        }
                    }
                }
            }
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Keselamatan dalam Penggunaan Pestisida", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Gunakan hanya pestisida terdaftar dan diizinkan untuk komoditas serta sasaran hama dimaksud.",
                        "Baca dan ikuti label: dosis, volume semprot, interval, jumlah aplikasi maksimum, kompatibilitas dan masa prapanen.",
                        "Pakai alat pelindung diri sesuai label. Jangan makan, minum, atau merokok saat mencampur dan menyemprot.",
                        "Hindari menyemprot saat angin kencang, hujan, sangat panas, atau saat lebah atau penyerbuk aktif di bunga.",
                        "Jangan mencampur produk tanpa dasar rekomendasi. Jangan buang sisa larutan atau kemasan ke sungai, irigasi, atau sumber air.",
                        "Simpan pestisida terkunci dalam kemasan asli, jauh dari anak-anak, pakan dan bahan pangan."
                    ).forEach { l ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            FaIcon(Fa.CHECK, size = 11.sp, color = Hijau, modifier = Modifier.padding(top = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(l, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                        }
                    }
                }
            }
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Cara Mencegah Penyakit Tanaman", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Benih sehat: pilih benih berkualitas dan bebas patogen.",
                        "Kebersihan lahan: bersihkan gulma, sisa tanaman sakit dan sumber inokulum.",
                        "Rotasi tanaman: ganti jenis tanaman untuk memutus siklus hidup patogen.",
                        "Jarak tanam: jangan terlalu rapat agar sirkulasi udara baik.",
                        "Pemupukan berimbang: unsur hara sesuai kebutuhan tanaman.",
                        "Pengairan teratur: hindari genangan air dan kelembapan berlebihan.",
                        "Pengamatan rutin: kenali gejala penyakit sejak awal.",
                        "Pestisida tepat: fungisida atau bakterisida sesuai penyebab dan label penggunaannya."
                    ).forEach { l ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            FaIcon(Fa.CHECK, size = 11.sp, color = Hijau, modifier = Modifier.padding(top = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(l, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Pengendalian sebaiknya melalui Pengendalian Hama Terpadu (PHT): gabungan metode yang efektif, ekonomis dan ramah lingkungan.", fontSize = 13.sp, color = TeksAbu)
                }
            }
            Text("Materi hama dan penyakit: dokumen ringkasan hama dan penyakit tanaman. Foto penyakit dan alur budidaya: dari dokumen materi. Foto hama: Wikimedia Commons (lisensi CC — rincian di Pengaturan). Untuk serangan berat di lapangan, konsultasikan ke guru, penyuluh, atau POPT sebelum memakai pestisida kimia.",
                fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(18.dp))
        }
    }
}

/* ---------------- ALUR BUDIDAYA ---------------- */

@Composable
fun AlurScreen(onBack: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { KepalaLayar("Alur Budidaya", "Tahapan budidaya tanaman semusim: dari benih sampai pascapanen", onBack) }
        items(AlurDB.semua, key = { it.nama }) { t ->
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    if (t.foto != 0) {
                        Image(painter = androidx.compose.ui.res.painterResource(t.foto),
                            contentDescription = t.nama,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop)
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(t.nama, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeksGelap)
                    Spacer(Modifier.height(4.dp))
                    Text(t.ringkasan, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                    Spacer(Modifier.height(6.dp))
                    t.langkah.forEach { l ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            FaIcon(Fa.CHECK, size = 11.sp, color = Hijau, modifier = Modifier.padding(top = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(l, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                        }
                    }
                }
            }
        }
        item {
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Standar GAP (Good Agricultural Practices)", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap)
                    Spacer(Modifier.height(4.dp))
                    Text("Pedoman praktik pertanian yang baik untuk produk yang aman, bermutu dan berkelanjutan.", fontSize = 13.sp, color = TeksAbu)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Lokasi lahan sesuai komoditas dan tidak tercemar. Benih berkualitas dan sehat.",
                        "Pengolahan tanah memperhatikan kesuburan dan konservasi. Pemupukan sesuai kebutuhan tanaman.",
                        "Pengairan dari sumber air yang memenuhi syarat. Pestisida terdaftar dan sesuai label.",
                        "Keselamatan kerja: APD sesuai risiko. Kebersihan lahan dan peralatan terjaga.",
                        "Panen dengan teknik benar. Pascapanen menjaga mutu dan keamanan. Semua kegiatan dicatat."
                    ).forEach { l ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            FaIcon(Fa.CHECK, size = 11.sp, color = Hijau, modifier = Modifier.padding(top = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(l, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                        }
                    }
                }
            }
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Peralatan Budidaya", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Cangkul — mengolah tanah", "Sekop — memindahkan tanah dan pupuk", "Garu — meratakan tanah",
                        "Tray semai — tempat penyemaian", "Gembor — penyiraman", "Sprayer — aplikasi pestisida atau pupuk sesuai label",
                        "Gunting pangkas — pemangkasan", "Ajir — menyangga tanaman", "Timbangan — menimbang hasil panen",
                        "Keranjang panen — mengumpulkan hasil", "APD — melindungi pekerja"
                    ).forEach { l ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            FaIcon(Fa.CHECK, size = 11.sp, color = Hijau, modifier = Modifier.padding(top = 3.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(l, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/* ---------------- RIWAYAT NOTIFIKASI ---------------- */

@Composable
fun RiwayatNotifScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var daftar by remember { mutableStateOf(store.riwayatNotif()) }
    var konfirmasiHapus by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            KepalaLayar("Riwayat Notifikasi", "Notifikasi pengingat pupuk yang pernah terkirim ke HP ini", onBack)
            if (daftar.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End) {
                    Text("Hapus Riwayat", fontSize = 13.sp, color = Merah, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.heightIn(min = 48.dp)
                            .clickable(onClickLabel = "Hapus riwayat notifikasi") { konfirmasiHapus = true }
                            .padding(horizontal = 8.dp, vertical = 14.dp))
                }
            }
        }
        if (daftar.isEmpty()) {
            item {
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    Kosong(Fa.BELL, "Belum ada notifikasi terkirim — notifikasi pengingat pupuk yang masuk akan tercatat otomatis di sini.")
                }
            }
        }
        items(daftar, key = { it.waktu }) { r ->
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FaIcon(Fa.BELL, size = 14.sp, color = Biru)
                        Spacer(Modifier.width(8.dp))
                        Text(r.judul, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeksGelap,
                            modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(r.isi, fontSize = 13.sp, color = TeksGelap, lineHeight = 19.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(r.waktuTeks(), fontSize = 13.sp, color = TeksAbu)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
    if (konfirmasiHapus) {
        DialogHapus("Hapus Riwayat?",
            "Seluruh riwayat notifikasi akan dihapus.",
            onBatal = { konfirmasiHapus = false },
            onHapus = { store.hapusRiwayatNotif(); daftar = emptyList(); konfirmasiHapus = false })
    }
}
