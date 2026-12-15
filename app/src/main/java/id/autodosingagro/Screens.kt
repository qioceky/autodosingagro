package id.autodosingagro

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.autodosingagro.data.*
import java.time.LocalDate

@Composable
fun JudulHalaman(judul: String, sub: String) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(18.dp)) {
        Text(judul, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
        Spacer(Modifier.height(2.dp))
        Text(sub, fontSize = 13.sp, color = TeksAbu)
    }
}

@Composable
fun PilihanTanaman(terpilih: String, onPilih: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 18.dp)) {
        items(TanamanDB.semua) { t ->
            val aktif = t.id == terpilih
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (aktif) Biru else Color.White)
                    .border(1.dp, if (aktif) Biru else Garis, RoundedCornerShape(50))
                    .semantics { role = Role.Button; selected = aktif; contentDescription = t.nama }
                    .clickable(onClickLabel = "Pilih ${t.nama}") { onPilih(t.id) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TanamanIcon(t, size = 18.dp, color = if (aktif) Color.White else Biru)
                Spacer(Modifier.width(7.dp))
                Text(t.nama, color = if (aktif) Color.White else TeksGelap,
                    fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, angka: Boolean = false, hint: String = "") {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        placeholder = if (hint.isNotBlank()) ({ Text(hint) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (angka) KeyboardType.Decimal else KeyboardType.Text),
        singleLine = true, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    )
}

/* ---------------- DAFTAR & DETAIL JENIS TANAMAN ---------------- */

@Composable
fun TanamanScreen(onDetail: (String) -> Unit, onTambahBaru: () -> Unit = {}) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 104.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        item {
            JudulHalaman("Jenis Tanaman", "Tanaman pangan dan hortikultura untuk praktik ATPH — ketuk untuk fase dan jadwal pupuknya")
            Button(onClick = onTambahBaru, modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Biru),
                shape = RoundedCornerShape(14.dp)) {
                FaIcon(Fa.PLUS, size = 14.sp, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Tambah Tanaman Baru")
            }
            Spacer(Modifier.height(8.dp))
        }
        items(TanamanDB.semua) { t ->
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clickable(onClickLabel = "Detail ${t.nama}") { onDetail(t.id) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(BiruSangatMuda),
                        contentAlignment = Alignment.Center) { TanamanIcon(t, size = 50.dp, color = Biru) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.nama, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                        Text(t.latin, fontSize = 13.sp, fontStyle = FontStyle.Italic, color = TeksAbu)
                        Text("${t.kategori} • Panen ${t.panenMin}–${t.panenMax} HST • Jadwal pupuk ${t.jadwal.size} tahap",
                            fontSize = 13.sp, color = BiruTeks)
                    }
                    FaIcon(Fa.CHEV_R, size = 14.sp, color = TeksAbu)
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
fun DetailTanamanScreen(tanaman: Tanaman, onBack: () -> Unit, onHitung: () -> Unit, onHapusKustom: ((String) -> Unit)? = null) {
    var konfirmasiHapus by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.statusBarsPadding().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                FaIcon(Fa.CHEV_L, size = 20.sp, color = Biru,
                    modifier = Modifier.size(48.dp)
                        .clickable(onClickLabel = "Kembali") { onBack() }.padding(11.dp))
                Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(BiruSangatMuda),
                    contentAlignment = Alignment.Center) { TanamanIcon(tanaman, size = 50.dp, color = Biru) }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(tanaman.nama, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                    Text("${tanaman.latin} • ${tanaman.kategori}", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = TeksAbu)
                }
            }
        }
        item {
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text(tanaman.deskripsi, color = TeksGelap, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Jarak tanam: ${tanaman.jarakTanam} • Populasi ±${String.format(LocaleID, "%,d", tanaman.populasiPerHa)} tanaman/ha",
                        color = TeksAbu, fontSize = 13.sp)
                    Text("Umur panen: ${tanaman.panenMin}–${tanaman.panenMax} HST", color = TeksAbu, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Fase Pertumbuhan (Umur Tanaman)", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = TeksGelap, modifier = Modifier.padding(horizontal = 18.dp))
            Spacer(Modifier.height(8.dp))
        }
        items(tanaman.fase) { f ->
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("${f.nama}  •  ${f.hstMulai}–${f.hstSelesai} HST", fontWeight = FontWeight.Bold, color = BiruKartu, fontSize = 15.sp)
                    Text(f.ciri, fontSize = 13.sp, color = TeksGelap)
                    Text("Perawatan: ${f.perawatan}", fontSize = 13.sp, color = TeksAbu)
                }
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            Text("Jadwal dan Dosis Pemupukan", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = TeksGelap, modifier = Modifier.padding(horizontal = 18.dp))
            Spacer(Modifier.height(8.dp))
        }
        items(tanaman.jadwal) { app ->
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("${app.label} — ${labelUmurHst(app.hst)}", fontWeight = FontWeight.Bold, color = BiruKartu, fontSize = 15.sp)
                    app.pupuk.forEach { p -> Text("• ${p.nama}: ${p.kgPerHa.fmtID(0)} kg/ha", fontSize = 13.sp, color = TeksGelap) }
                    if (app.catatan.isNotBlank()) Text(app.catatan, fontSize = 13.sp, color = TeksAbu)
                }
            }
        }
        item {
            Kartu(Modifier.fillMaxWidth().padding(18.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Total Satu Musim Tanam", fontWeight = FontWeight.Bold, color = TeksGelap)
                    tanaman.totalPupuk().forEach { p -> Text("• ${p.nama}: ${p.kgPerHa.fmtID(0)} kg/ha", fontSize = 13.sp) }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onHitung, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Biru),
                        shape = RoundedCornerShape(14.dp)) {
                        FaIcon(Fa.SCALE, size = 15.sp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("Hitung Dosis untuk Petak Saya")
                    }
                    if (tanaman.jadwal.any { app -> app.pupuk.any { PupukDB.byNama(it.nama) == null && !it.nama.startsWith("NPK") } }) {
                        Spacer(Modifier.height(8.dp))
                        Text("Catatan: pupuk seperti ZA, Kapur Dolomit dan Pupuk Kandang mengikuti dosis jadwal di atas dan tidak dihitung di Kalkulator Dosis.",
                            fontSize = 13.sp, color = TeksAbu)
                    }
                    if (tanaman.id.startsWith("kustom-") && onHapusKustom != null) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { konfirmasiHapus = true },
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            FaIcon(Fa.TRASH, size = 14.sp, color = Merah)
                            Spacer(Modifier.width(8.dp))
                            Text("Hapus Tanaman Kustom Ini", color = Merah)
                        }
                        if (konfirmasiHapus) {
                            DialogHapus("Hapus Tanaman Kustom?",
                                "\"${tanaman.nama}\" akan dihapus dari daftar tanaman. Petak yang memakai tanaman ini ikut terhapus beserta catatan pertumbuhan, transaksi usaha, foto petak, dan riwayat chat petaknya.",
                                onBatal = { konfirmasiHapus = false },
                                onHapus = { konfirmasiHapus = false; onHapusKustom(tanaman.id) })
                        }
                        Text("Tanaman kustom buatanmu sendiri — fase dan jadwalnya memakai pola umum.",
                            fontSize = 13.sp, color = TeksAbu)
                    }
                }
            }
        }
    }
}

/* ---------------- KALKULATOR DOSIS ---------------- */

@Composable
fun LabelInput(teks: String) {
    Text(teks, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = BiruKartu,
        modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun ChipPilih(teks: String, aktif: Boolean, ikon: String? = null, onClick: () -> Unit) {
    val warnaChip by androidx.compose.animation.animateColorAsState(
        if (aktif) Biru else Color.White, androidx.compose.animation.core.tween(180), label = "chip")
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(warnaChip)
            .border(1.dp, if (aktif) Biru else Garis, RoundedCornerShape(50))
            .semantics { role = Role.Button; selected = aktif; contentDescription = teks }
            .clickable(onClickLabel = teks) { onClick() }
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ikon != null) {
            FaIcon(ikon, size = 13.sp, color = if (aktif) Color.White else Biru)
            Spacer(Modifier.width(7.dp))
        }
        Text(teks, color = if (aktif) Color.White else TeksGelap, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
fun DosisScreen(tanamanSaya: List<TanamanSaya>) {
    var tanamanId by rememberSaveable { mutableStateOf(TanamanDB.semua.first().id) }
    var jumlahText by rememberSaveable { mutableStateOf("") }
    var tanggalText by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(25).toString()) }
    var cara by rememberSaveable { mutableStateOf("Tabur") }
    var pupukPilih by rememberSaveable { mutableStateOf(setOf("NPK", "KCl")) }
    var musim by rememberSaveable { mutableStateOf("Kemarau") }
    var hasil by remember { mutableStateOf<Pair<Tanaman, Int>?>(null) }
    var pesan by remember { mutableStateOf("") }
    val tanaman = TanamanDB.byId(tanamanId) ?: TanamanDB.semua.first()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            JudulHalaman("Kalkulator Dosis", "Pilih jenis tanaman, lalu isi 5 isian di bawah — umur tanaman dihitung otomatis dari tanggal tanam")
            PilihanTanaman(tanamanId) { tanamanId = it; hasil = null }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {

                LabelInput("1. Jumlah Tanaman")
                Field("Jumlah tanaman yang dipupuk", jumlahText, { jumlahText = it; hasil = null }, angka = true, hint = "contoh: 320 atau 1.000")

                LabelInput("2. Tanggal Tanam")
                Field("Tanggal tanam (TTTT-BB-HH)", tanggalText, { tanggalText = it; hasil = null }, hint = "2026-11-01")
                val hstOtomatis = try {
                    (LocalDate.now().toEpochDay() - LocalDate.parse(tanggalText.trim()).toEpochDay()).toInt()
                } catch (e: Exception) { null }
                Text(
                    if (hstOtomatis != null) "Umur tanaman: $hstOtomatis HST (otomatis dari tanggal tanam)"
                    else "Tanggal tanam tidak valid — pakai format TTTT-BB-HH, misalnya 2026-11-01",
                    fontSize = 13.sp, color = if (hstOtomatis != null) HijauTua else Color(0xFFB3261E)
                )

                LabelInput("3. Cara Pemupukan")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPilih("Tabur", cara == "Tabur", Fa.HAND) { cara = "Tabur"; hasil = null }
                    ChipPilih("Kocor", cara == "Kocor", Fa.DROPLET) { cara = "Kocor"; hasil = null }
                }
                Text(
                    if (cara == "Tabur") "Pupuk ditaburkan atau ditugal di sekeliling tanaman lalu ditutup tanah tipis."
                    else "Pupuk dilarutkan dalam air lalu disiramkan ke pangkal tanaman.",
                    fontSize = 13.sp, color = TeksAbu
                )

                LabelInput("4. Jenis Pupuk (bisa pilih banyak)")
                PupukDB.semua.chunked(2).forEach { baris ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        baris.forEach { p ->
                            ChipPilih(p.nama, p.nama in pupukPilih, Fa.FLASK) {
                                pupukPilih = if (p.nama in pupukPilih) pupukPilih - p.nama else pupukPilih + p.nama; hasil = null
                            }
                        }
                    }
                }
                Text("Sudah dipilih: ${if (pupukPilih.isEmpty()) "belum ada" else pupukPilih.joinToString(", ")}",
                    fontSize = 13.sp, color = TeksAbu)

                LabelInput("5. Musim")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipPilih("Kemarau", musim == "Kemarau", Fa.SUN) { musim = "Kemarau"; hasil = null }
                    ChipPilih("Hujan", musim == "Hujan", Fa.RAIN) { musim = "Hujan"; hasil = null }
                }

                if (pesan.isNotBlank()) Text(pesan, color = Merah, fontSize = 13.sp)
                Button(
                    onClick = {
                        val hst = try {
                            (LocalDate.now().toEpochDay() - LocalDate.parse(tanggalText.trim()).toEpochDay()).toInt()
                        } catch (e: Exception) { -999 }
                        val jumlahMentah = jumlahText.trim().toDoubleID()
                        val jumlahInput = jumlahMentah?.takeIf { it == kotlin.math.floor(it) }?.toInt()
                        when {
                            pupukPilih.isEmpty() -> pesan = "Pilih minimal satu jenis pupuk dulu (nomor 4)."
                            jumlahText.isBlank() ->
                                pesan = "Isi jumlah tanaman (nomor 1) dulu."
                            jumlahMentah == null || jumlahInput == null ->
                                pesan = "Jumlah tanaman harus bilangan bulat, misalnya 320 atau 1.000 (titik untuk ribuan, tanpa desimal)."
                            jumlahInput <= 0 ->
                                pesan = "Jumlah tanaman harus lebih dari 0."
                            jumlahInput > 10_000_000 ->
                                pesan = "Jumlah tanaman terlalu besar — maksimal 10.000.000 tanaman."
                            hst == -999 -> pesan = "Tanggal tanam tidak valid — pakai format TTTT-BB-HH, misalnya 2026-11-01."
                            hst < 0 -> pesan = "Tanggal tanam tidak boleh di masa depan — periksa lagi tanggalnya."
                            else -> { pesan = ""; hasil = tanaman to hst }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Biru),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Hitung Dosis Pupuk", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
        }
        val h = hasil
        if (h != null) {
            val (t, hst) = h
            val jumlah = jumlahText.trim().toDoubleID()?.takeIf { it == kotlin.math.floor(it) && it in 1.0..10_000_000.0 }?.toInt()
            val fase = t.fasePada(hst)
            val berikut = t.aplikasiBerikutnya(hst)
            val volumeKocorMl = if (musim == "Kemarau") 250 else 150
            item {
              AnimasiMasuk(0) {
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TanamanIcon(t, size = 24.dp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("${t.nama} • Umur $hst HST", color = TeksGelap, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Fase: ${fase?.nama ?: if (hst > t.panenMax) "Sudah lewat masa tanam" else "Persiapan sebelum tanam"}",
                            color = TeksGelap, fontSize = 13.sp)
                        if (fase != null) Text(fase.perawatan, color = TeksAbu, fontSize = 13.sp)
                        Text("Cara: $cara • Musim: $musim • Progres ke panen ${(t.progres(hst) * 100).toInt()}%",
                            color = TeksAbu, fontSize = 13.sp)
                    }
                }
              }
            }
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE4F3E8)),
                    elevation = CardDefaults.cardElevation(3.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.FLASK, size = 15.sp, color = HijauGelap)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (berikut != null) "Dosis aplikasi: ${berikut.label} (${labelUmurHst(berikut.hst)}" +
                                    (if (berikut.hst > hst) ", ${berikut.hst - hst} hari lagi" else ", sekarang") + ")"
                                else "Dosis aplikasi (jadwal tanaman ini sudah selesai — pakai dosis umum)",
                                fontWeight = FontWeight.Bold, color = HijauGelap, fontSize = 15.sp
                            )
                        }
                        if (hst > t.panenMax) {
                            Text("Catatan: umur tanaman sudah melewati masa panen (${t.panenMin}–${t.panenMax} HST). Dosis di bawah hanya acuan umum — utamakan panen atau evaluasi tanaman, dan jangan menambah pupuk berlebihan.",
                                fontSize = 13.sp, color = Merah, modifier = Modifier.padding(start = 14.dp))
                        }
                        val terlewat = t.aplikasiTerlewat(hst)
                        if (terlewat != null && berikut != null && terlewat.hst < hst) {
                            Text("Aplikasi sebelumnya (${terlewat.label}, ${labelUmurHst(terlewat.hst)}) sudah lewat ${hst - terlewat.hst} hari — dosis di bawah untuk aplikasi berikutnya.",
                                fontSize = 13.sp, color = Merah)
                        }
                        Spacer(Modifier.height(6.dp))
                        pupukPilih.forEach { namaPupuk ->
                            val dariJadwal = berikut?.pupuk?.firstOrNull { it.nama.equals(namaPupuk, true) || (namaPupuk == "NPK" && it.nama.startsWith("NPK")) }
                            val pilihan = PupukDB.byNama(namaPupuk)
                            val kgHaDasar = dariJadwal?.kgPerHa ?: pilihan?.dosisUmumKgPerHa ?: 0.0
                            val faktor = if (cara == "Kocor") (pilihan?.faktorKocor ?: 1.0) else 1.0
                            val kgHa = kgHaDasar * faktor
                            val sumber = (if (dariJadwal != null) "dari jadwal ${t.nama}" else "dosis umum") +
                                (if (cara == "Kocor" && faktor != 1.0) " • disesuaikan untuk kocor (×${faktor.fmtID(2)} dari dosis tabur, diberikan lebih sering ±tiap 7 hari)" else "")
                            val tidakLarut = cara == "Kocor" && pilihan?.bisaKocor == false
                            Text("• $namaPupuk ($sumber): ${formatDosis(kgHa, null, jumlah, t.populasiPerHa)}",
                                fontSize = 15.sp, color = TeksGelap, fontWeight = FontWeight.SemiBold)
                            if (cara == "Kocor" && !tidakLarut && t.populasiPerHa > 0) {
                                val gramPerTanaman = kgHa * 1000.0 / t.populasiPerHa
                                val gramPerLiter = gramPerTanaman / (volumeKocorMl / 1000.0)
                                val totalLiter = if (jumlah != null) " • total larutan ±${(volumeKocorMl.toDouble() * jumlah / 1000.0).fmtID(1)} liter untuk $jumlah tanaman" else ""
                                Text("Larutkan ${formatBeratGram(gramPerTanaman)}/tanaman dalam $volumeKocorMl ml air (±${formatBeratGram(gramPerLiter)}/liter)$totalLiter",
                                    fontSize = 13.sp, color = TeksGelap, modifier = Modifier.padding(start = 14.dp))
                            }
                            if (tidakLarut) {
                                Text("Perhatian: $namaPupuk tidak larut air — jangan dikocor, berikan dengan cara tabur atau tugal.",
                                    fontSize = 13.sp, color = Merah)
                            }
                            if (pilihan != null && pilihan.catatan.isNotBlank()) {
                                Text(pilihan.catatan, fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(start = 14.dp))
                            }
                        }
                    }
                }
            }
            item {
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.INFO, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Cara aplikasi — $cara, Musim $musim", fontWeight = FontWeight.Bold, color = BiruKartu, fontSize = 15.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        val panduan = when {
                            cara == "Tabur" && musim == "Kemarau" -> listOf(
                                "Taburkan merata atau tugal 5–10 cm di samping tanaman, jangan kena batang dan daun.",
                                "Tutup pupuk dengan tanah tipis, lalu siram — musim kemarau pupuk mudah menguap (terutama Urea) bila dibiarkan kering.",
                                "Waktu terbaik: pagi sebelum jam 9 atau sore setelah jam 15."
                            )
                            cara == "Tabur" && musim == "Hujan" -> listOf(
                                "Jangan memupuk saat hujan deras atau lahan tergenang — pupuk mudah tercuci (leaching).",
                                "Taburkan saat tanah lembap tapi tidak becek, tutup tanah tipis agar tidak hanyut.",
                                "Untuk pupuk mudah larut (NPK, KNO3, MKP, KCl): bagi dosis jadi 2 tahap selang ±7 hari agar tidak banyak yang hilang tercuci."
                            )
                            cara == "Kocor" && musim == "Kemarau" -> listOf(
                                "Larutkan dosis per tanaman dalam $volumeKocorMl ml air (volume lebih banyak karena kemarau), aduk sampai larut.",
                                "Siramkan ke pangkal tanaman atau daerah akar, jangan ke daun. Lakukan pagi atau sore hari.",
                                "Setelah kocor, tanah dijaga tetap lembap — jangan biarkan kekeringan."
                            )
                            else -> listOf(
                                "Larutkan dosis per tanaman dalam $volumeKocorMl ml air saja (musim hujan — jangan menambah genangan).",
                                "Kocor ke pangkal tanaman saat tidak hujan dan tanah tidak tergenang.",
                                "Tunda kocor bila hujan deras turun — larutan akan langsung tercuci."
                            )
                        }
                        panduan.forEach { Text("• $it", fontSize = 13.sp, color = TeksGelap) }
                    }
                }
            }
            item {
                Text("Semua Jadwal ${t.nama} (dosis per tanaman)", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = TeksGelap, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
            }
            items(t.jadwal) { app ->
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${app.label} — ${labelHst(app.hst)} ${if (app.hst <= hst) "(sudah waktunya atau lewat)" else ""}",
                            fontWeight = FontWeight.SemiBold, color = BiruKartu, fontSize = 13.sp)
                        app.pupuk.forEach { p ->
                            Text("• ${p.nama}: ${formatDosis(p.kgPerHa, null, jumlah, t.populasiPerHa)}", fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                Text("Catatan: dosis jadwal mengikuti rekomendasi tanaman. Pupuk di luar jadwal memakai dosis umum per aplikasi. Hasil terbaik tetap menyesuaikan uji tanah, varietas dan kondisi lahan setempat.",
                    fontSize = 13.sp, color = TeksAbu, modifier = Modifier.padding(18.dp))
            }
        }
    }
}

/* ---------------- PANTAU PERTUMBUHAN ---------------- */

@Composable
fun PantauScreen(
    tanamanSaya: List<TanamanSaya>, logs: List<LogTumbuh>,
    onTambah: (TanamanSaya) -> Unit, onHapus: (Long) -> Unit,
    onTambahLog: (LogTumbuh) -> Unit, onHapusLog: (Long) -> Unit,
    transaksi: List<Transaksi> = emptyList()
) {
    val contextPantau = LocalContext.current
    val storePantau = remember { Store(contextPantau) }
    var fotoPetak by remember { mutableStateOf(storePantau.loadFotoPetak()) }
    var fotoUntuk by remember { mutableStateOf<Long?>(null) }
    var targetFotoId by remember { mutableStateOf<Long?>(null) }
    var hapusFoto by remember { mutableStateOf<FotoPetak?>(null) }
    var pdfUntuk by remember { mutableStateOf<TanamanSaya?>(null) }
    fun simpanFoto(list: List<FotoPetak>) { fotoPetak = list; storePantau.saveFotoPetak(list) }
    fun tambahFoto(petakId: Long, bmp: android.graphics.Bitmap?) {
        if (bmp == null) {
            Toast.makeText(contextPantau, "Foto tidak terbaca. Coba foto lain.", Toast.LENGTH_SHORT).show()
            return
        }
        val path = simpanBitmapPetak(contextPantau, petakId, bmp)
        if (path == null) {
            Toast.makeText(contextPantau, "Gagal menyimpan foto.", Toast.LENGTH_SHORT).show()
        } else {
            simpanFoto(fotoPetak + FotoPetak(System.currentTimeMillis(), petakId, path,
                System.currentTimeMillis()))
            Toast.makeText(contextPantau, "Foto petak tersimpan.", Toast.LENGTH_SHORT).show()
        }
    }
    val galeriPetak = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = targetFotoId
        if (uri != null && id != null) tambahFoto(id, bacaFotoKecil(contextPantau, uri, 1280))
    }
    val kameraPetak = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        val id = targetFotoId
        if (bmp != null && id != null) tambahFoto(id, bmp)
    }
    val simpanPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val ts = pdfUntuk; pdfUntuk = null
        if (uri != null && ts != null) {
            val t = TanamanDB.byId(ts.tanamanId)
            if (t == null) {
                Toast.makeText(contextPantau, "Gagal menyimpan laporan PDF.",
                    Toast.LENGTH_SHORT).show()
            } else {
                simpanPdfPetakLatar(contextPantau, uri, ts, t, logs, transaksi) { ok ->
                    Toast.makeText(contextPantau,
                        if (ok) "Laporan PDF tersimpan." else "Gagal menyimpan laporan PDF.",
                        Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    var label by rememberSaveable { mutableStateOf("") }
    var tanamanId by rememberSaveable { mutableStateOf(TanamanDB.semua.first().id) }
    var tanggal by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var luas by rememberSaveable { mutableStateOf("") }
    var jumlah by rememberSaveable { mutableStateOf("") }
    var pesan by remember { mutableStateOf("") }
    var logUntuk by remember { mutableStateOf<Long?>(null) }
    var tinggi by rememberSaveable { mutableStateOf("") }
    var daun by rememberSaveable { mutableStateOf("") }
    var kondisi by rememberSaveable { mutableStateOf("Sehat") }
    var catatan by rememberSaveable { mutableStateOf("") }
    var hapusPetak by remember { mutableStateOf<TanamanSaya?>(null) }
    var hapusLog by remember { mutableStateOf<LogTumbuh?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 104.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        item { JudulHalaman("Pantau", "Tanaman yang kamu tanam, umurnya (HST), fasenya dan jadwal pupuk berikutnya") }
        if (tanamanSaya.isEmpty()) {
            item {
                Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    Kosong(Fa.SEEDLING, "Belum ada tanaman dipantau. Tambahkan tanaman lewat formulir Tanam Baru di bawah.")
                }
            }
        }
        items(tanamanSaya.filter { TanamanDB.byId(it.tanamanId) != null }) { ts ->
            val t = TanamanDB.byId(ts.tanamanId)!!
            val hst = ts.hst()
            val fase = t.fasePada(hst)
            val berikut = t.aplikasiBerikutnya(hst)
            val logSaya = logs.filter { it.tanamanSayaId == ts.id }.sortedByDescending { it.tanggal }
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TanamanIcon(t, size = 24.dp, color = Biru)
                        Spacer(Modifier.width(8.dp))
                        Text(ts.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                            modifier = Modifier.weight(1f))
                        FaIcon(Fa.TRASH, size = 15.sp, color = TeksAbu,
                            modifier = Modifier.size(48.dp)
                                .clickable(onClickLabel = "Hapus petak ${ts.label}") { hapusPetak = ts }
                                .padding(13.dp))
                    }
                    Text(if (hst < 0) "${t.nama} • Rencana tanam ${ts.tanggalTanam.format(fmtTanggal)} • Mulai dalam ${-hst} hari"
                         else "${t.nama} • Tanam ${ts.tanggalTanam.format(fmtTanggal)} • Umur $hst HST",
                        fontSize = 13.sp, color = TeksAbu)
                    Text(if (hst < 0) "Fase: Belum tanam • Progres 0%"
                         else "Fase: ${fase?.nama ?: "Menjelang atau lewat panen"} • Progres ${(t.progres(hst) * 100).toInt()}%",
                        fontSize = 13.sp, color = BiruTeks, fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(progress = { t.progres(hst) }, color = Hijau,
                        trackColor = Garis, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            .height(7.dp).clip(RoundedCornerShape(50)))
                    if (berikut != null) {
                        Text("Pupuk berikutnya: ${berikut.label} di ${labelHst(berikut.hst)}" +
                            (if (berikut.hst > hst) " (${berikut.hst - hst} hari lagi)" else " — sekarang") +
                            ": ${berikut.pupuk.joinToString { p -> "${p.nama} ${formatDosis(p.kgPerHa, ts.luasM2.takeIf { it > 0 }, ts.jumlahTanaman.takeIf { it > 0 }, t.populasiPerHa)}" }}",
                            fontSize = 13.sp, color = HijauGelap)
                    } else {
                        Text("Semua jadwal pupuk sudah lewat — fokus perawatan dan panen.", fontSize = 13.sp, color = HijauGelap)
                    }
                    if (logSaya.isNotEmpty()) {
                        val terakhir = logSaya.first()
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.RULER, size = 13.sp, color = TeksAbu)
                            Spacer(Modifier.width(6.dp))
                            Text("Terakhir dicatat ${terakhir.tanggal.format(fmtTanggal)}: tinggi ${terakhir.tinggiCm} cm, ${terakhir.jumlahDaun} daun, kondisi ${terakhir.kondisi}",
                                fontSize = 13.sp, color = TeksGelap)
                        }
                    }
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { logUntuk = if (logUntuk == ts.id) null else ts.id },
                            colors = ButtonDefaults.buttonColors(containerColor = Biru),
                            shape = RoundedCornerShape(14.dp)) { Text("Catat Pertumbuhan", fontSize = 13.sp) }
                        OutlinedButton(onClick = { logUntuk = if (logUntuk == ts.id) null else ts.id },
                            shape = RoundedCornerShape(14.dp)) { Text("Lihat Catatan (${logSaya.size})", fontSize = 13.sp) }
                    }
                    val fotoSaya = fotoPetak.filter { it.tanamanSayaId == ts.id }
                        .sortedByDescending { it.waktu }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { fotoUntuk = if (fotoUntuk == ts.id) null else ts.id },
                            shape = RoundedCornerShape(14.dp)) {
                            FaIcon(Fa.IMAGE, size = 13.sp, color = Biru)
                            Spacer(Modifier.width(6.dp))
                            Text("Foto Petak (${fotoSaya.size})", fontSize = 13.sp)
                        }
                        OutlinedButton(onClick = {
                            pdfUntuk = ts
                            simpanPdf.launch(namaBerkasPdfPetak(ts))
                        }, shape = RoundedCornerShape(14.dp)) {
                            FaIcon(Fa.DOWNLOAD, size = 13.sp, color = Biru)
                            Spacer(Modifier.width(6.dp))
                            Text("Laporan PDF", fontSize = 13.sp)
                        }
                    }
                    if (fotoUntuk == ts.id) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (logSaya.isNotEmpty()) {
                                val terakhir = logSaya.first()
                                "Catatan terakhir ${terakhir.tanggal.format(fmtTanggal)}: tinggi ${terakhir.tinggiCm} cm, ${terakhir.jumlahDaun} daun, kondisi ${terakhir.kondisi}."
                            } else "Belum ada catatan pertumbuhan untuk petak ini.",
                            fontSize = 13.sp, color = TeksAbu)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { targetFotoId = ts.id; galeriPetak.launch("image/*") },
                                colors = ButtonDefaults.buttonColors(containerColor = Biru),
                                shape = RoundedCornerShape(14.dp)) { Text("Pilih dari galeri", fontSize = 13.sp) }
                            OutlinedButton(onClick = { targetFotoId = ts.id; kameraPetak.launch(null) },
                                shape = RoundedCornerShape(14.dp)) { Text("Foto dengan kamera", fontSize = 13.sp) }
                        }
                        if (fotoSaya.isEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("Belum ada foto berkala. Tambahkan foto untuk melihat perkembangan petak dari waktu ke waktu.",
                                fontSize = 13.sp, color = TeksAbu)
                        } else {
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(fotoSaya) { f ->
                                    val bmp = remember(f.path) { bacaBitmapFile(f.path, 512) }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        if (bmp != null) {
                                            Box(Modifier.size(112.dp).clip(RoundedCornerShape(16.dp))
                                                .background(HijauPastel), contentAlignment = Alignment.Center) {
                                                Image(bmp.asImageBitmap(), contentDescription = "Foto petak",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Fit)
                                            }
                                        } else {
                                            Box(Modifier.size(112.dp).clip(RoundedCornerShape(16.dp))
                                                .background(HijauPastel), contentAlignment = Alignment.Center) {
                                                FaIcon(Fa.IMAGE, size = 20.sp, color = TeksAbu)
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(java.time.Instant.ofEpochMilli(f.waktu)
                                            .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                            .format(fmtTanggal),
                                            fontSize = 12.sp, color = TeksAbu)
                                        FaIcon(Fa.TRASH, size = 14.sp, color = Merah,
                                            modifier = Modifier.size(48.dp)
                                                .clickable(onClickLabel = "Hapus foto petak") { hapusFoto = f }.padding(12.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (logUntuk == ts.id) {
                        Spacer(Modifier.height(10.dp))
                        Field("Tinggi tanaman (cm)", tinggi, { tinggi = it }, angka = true)
                        Spacer(Modifier.height(8.dp))
                        Field("Jumlah daun", daun, { daun = it }, angka = true)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("Sehat", "Daun Menguning", "Layu", "Terserang Hama", "Lainnya")) { k ->
                                ChipPilih(k, kondisi == k) { kondisi = k }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Field("Catatan (opsional)", catatan, { catatan = it })
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            val tg = tinggi.toDoubleID()
                            if (tg == null || tg <= 0) { pesan = "Isi tinggi tanaman dulu (angka cm, mis. 25,5)." }
                            else {
                                onTambahLog(LogTumbuh(System.currentTimeMillis(), ts.id, LocalDate.now(),
                                    tg, (daun.toIntOrNull() ?: 0).coerceAtLeast(0), kondisi, catatan))
                                tinggi = ""; daun = ""; catatan = ""; pesan = ""
                            }
                        }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Biru),
                            shape = RoundedCornerShape(14.dp)) { Text("Simpan Catatan Pertumbuhan", fontSize = 13.sp) }
                        if (logSaya.size >= 2) {
                            Spacer(Modifier.height(12.dp))
                            GrafikTinggi(logSaya)
                        }
                        logSaya.forEach { l ->
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${l.tanggal.format(fmtTanggal)} • ${l.tinggiCm} cm • ${l.jumlahDaun} daun • ${l.kondisi}",
                                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    if (l.catatan.isNotBlank()) Text(l.catatan, fontSize = 13.sp, color = TeksAbu)
                                }
                                FaIcon(Fa.TRASH, size = 13.sp, color = TeksAbu,
                                    modifier = Modifier.size(48.dp)
                                        .clickable(onClickLabel = "Hapus catatan pertumbuhan") { hapusLog = l }
                                        .padding(14.dp))
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                FaIcon(Fa.PLUS, size = 15.sp, color = Biru)
                Spacer(Modifier.width(8.dp))
                Text("Tanam Baru", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
            }
            Spacer(Modifier.height(8.dp))
            PilihanTanaman(tanamanId) { tanamanId = it }
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Nama petak atau label", label, { label = it }, hint = "contoh: Cabai Petak 1")
                Field("Tanggal tanam (TTTT-BB-HH)", tanggal, { tanggal = it }, hint = "2026-11-10 — boleh masa depan untuk rencana")
                Field("Luas petak (m²)", luas, { luas = it }, angka = true)
                Field("Jumlah tanaman", jumlah, { jumlah = it }, angka = true)
                if (pesan.isNotBlank()) Text(pesan, color = Merah, fontSize = 13.sp)
                Button(onClick = {
                    val tgl = try { LocalDate.parse(tanggal.trim()) } catch (e: Exception) { null }
                    if (label.isBlank()) pesan = "Isi nama petak dulu."
                    else if (tgl == null) pesan = "Tanggal tanam tidak valid — pakai format TTTT-BB-HH, misalnya 2026-11-10."
                    else {
                        onTambah(TanamanSaya(System.currentTimeMillis(), label.trim(), tanamanId, tgl,
                            (luas.toDoubleID() ?: 0.0).coerceAtLeast(0.0),
                            (jumlah.toIntOrNull() ?: 0).coerceAtLeast(0)))
                        label = ""; luas = ""; jumlah = ""; pesan = ""
                    }
                }, modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Biru),
                    shape = RoundedCornerShape(14.dp)) { Text("Simpan Tanaman Saya", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
    hapusPetak?.let { ts ->
        DialogHapus("Hapus Petak?",
            "\"${ts.label}\" beserta catatan pertumbuhan, transaksi usaha, foto petak, dan riwayat chat petaknya akan dihapus.",
            onBatal = { hapusPetak = null },
            onHapus = {
                fotoPetak.filter { it.tanamanSayaId == ts.id }.forEach { f ->
                    try { java.io.File(f.path).delete() } catch (e: Exception) { }
                }
                simpanFoto(fotoPetak.filterNot { it.tanamanSayaId == ts.id })
                onHapus(ts.id); hapusPetak = null
            })
    }
    hapusFoto?.let { f ->
        DialogHapus("Hapus Foto Petak?",
            "Foto tanggal " + java.time.Instant.ofEpochMilli(f.waktu)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(fmtTanggal) +
                " akan dihapus dari HP ini.",
            onBatal = { hapusFoto = null },
            onHapus = {
                try { java.io.File(f.path).delete() } catch (e: Exception) { }
                simpanFoto(fotoPetak.filterNot { it.id == f.id })
                hapusFoto = null
            })
    }
    hapusLog?.let { l ->
        DialogHapus("Hapus Catatan?",
            "Catatan pertumbuhan tanggal ${l.tanggal.format(fmtTanggal)} akan dihapus.",
            onBatal = { hapusLog = null },
            onHapus = { onHapusLog(l.id); hapusLog = null })
    }
}

/* ---------------- PENGATURAN (pengingat, pembaruan, tentang) ---------------- */

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun InfoScreen(pengingatAktif: Boolean = true, onPengingatChange: (Boolean) -> Unit = {}, pengingatJam: Int = 420, onPengingatJamChange: (Int) -> Unit = {}, pengingatH1: Boolean = false, onPengingatH1Change: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    var statusUpdate by remember { mutableStateOf("belum") } // belum | memeriksa | terbaru | ada | gagal
    var infoUpdate by remember { mutableStateOf<InfoUpdate?>(null) }
    var pesanUpdate by remember { mutableStateOf("") }
    var sudahMintaIzinAwal by rememberSaveable { mutableStateOf(false) }

    fun bukaUrl(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 104.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        item {
            JudulHalaman("Pengaturan", "Pengingat pupuk, AgroTech-G, pembaruan dan tentang dosis")
            Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {


                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        var izinNotif by remember { mutableStateOf(PengingatPupuk.izinNotifAda(context)) }
                        val mintaIzin = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                        ) { hasil -> izinNotif = hasil }
                        // Fitur bawaan menyala (pengingat pupuk / cuaca ekstrem): minta izin
                        // saat layar ini pertama relevan, bukan hanya saat saklar disentuh.
                        LaunchedEffect(Unit) {
                            val fiturMenyala = pengingatAktif || Store(context).cuacaEkstremAktif()
                            if (!sudahMintaIzinAwal && fiturMenyala &&
                                !PengingatPupuk.izinNotifAda(context) &&
                                android.os.Build.VERSION.SDK_INT >= 33) {
                                sudahMintaIzinAwal = true
                                mintaIzin.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.BELL, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Pengingat Pupuk", fontWeight = FontWeight.Bold, fontSize = 17.sp,
                                modifier = Modifier.weight(1f))
                            Switch(
                                checked = pengingatAktif,
                                onCheckedChange = { v ->
                                    onPengingatChange(v)
                                    if (v && !izinNotif && android.os.Build.VERSION.SDK_INT >= 33) {
                                        mintaIzin.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = Biru)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Notifikasi di hari jadwal pemupukan tanamanmu (sesuai Jadwal Pupuk), pada jam pilihanmu di bawah. Jadwal diperbarui otomatis setiap aplikasi dibuka dan setelah HP menyala ulang.",
                            fontSize = 13.sp, color = TeksAbu)
                        if (pengingatAktif) {
                            Spacer(Modifier.height(8.dp))
                            Text("Jam pengingat (hari pemupukan)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TeksGelap)
                            Spacer(Modifier.height(6.dp))
                            val pilihanJam = listOf(300, 330, 360, 390, 420, 480, 960, 1020)
                            pilihanJam.chunked(4).forEach { baris ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    baris.forEach { menit ->
                                        val teksJam = "%02d.%02d".format(menit / 60, menit % 60)
                                        Box(
                                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                                .background(if (pengingatJam == menit) Biru else BiruSangatMuda)
                                                .semantics { role = Role.Button; selected = pengingatJam == menit; contentDescription = "Jam pengingat $teksJam" }
                                                .clickable(onClickLabel = "Pilih jam $teksJam") { onPengingatJamChange(menit) }
                                                .heightIn(min = 48.dp)
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(teksJam, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                                color = if (pengingatJam == menit) Color.White else BiruTeks)
                                        }
                                    }
                                    repeat(4 - baris.size) { Spacer(Modifier.weight(1f)) }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            var tampilPemilihJam by remember { mutableStateOf(false) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Jam saat ini: " + "%02d.%02d".format(pengingatJam / 60, pengingatJam % 60),
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BiruTeks, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { tampilPemilihJam = true }, shape = RoundedCornerShape(14.dp)) {
                                    FaIcon(Fa.CLOCK, size = 13.sp, color = Biru)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Atur jam sendiri", fontSize = 13.sp)
                                }
                            }
                            if (tampilPemilihJam) {
                                val stateJam = androidx.compose.material3.rememberTimePickerState(
                                    initialHour = pengingatJam / 60, initialMinute = pengingatJam % 60, is24Hour = true
                                )
                                DialogA(
                                    judul = "Pilih Jam Pengingat", ikon = Fa.CLOCK,
                                    warnaIkon = Biru, pastelIkon = BiruSangatMuda,
                                    teksBatal = "Batal", teksAksi = "Simpan", warnaAksi = Biru,
                                    onBatal = { tampilPemilihJam = false },
                                    onAksi = {
                                        onPengingatJamChange(stateJam.hour * 60 + stateJam.minute)
                                        tampilPemilihJam = false
                                    }
                                ) {
                                    androidx.compose.material3.TimePicker(state = stateJam)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Ingatkan juga sehari sebelumnya (H-1)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TeksGelap)
                                    Text("Notifikasi sehari sebelumnya di jam yang sama, supaya pupuk bisa disiapkan.",
                                        fontSize = 13.sp, color = TeksAbu)
                                }
                                Switch(
                                    checked = pengingatH1,
                                    onCheckedChange = { v ->
                                        onPengingatH1Change(v)
                                        if (v && !izinNotif && android.os.Build.VERSION.SDK_INT >= 33) {
                                            mintaIzin.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Biru)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val storeCuaca = remember { Store(context) }
                        var cuacaEkstrem by remember { mutableStateOf(storeCuaca.cuacaEkstremAktif()) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Peringatan cuaca ekstrem pagi", fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, color = TeksGelap)
                                Text("Sekitar pukul 06.00 aplikasi memeriksa prakiraan lokasi cuaca tersimpan dan hanya memberi notifikasi bila hujan lebat atau panas ekstrem. Pemeriksaan memakai alarm tidak persis, jadi sebagian HP dapat menundanya.",
                                    fontSize = 13.sp, color = TeksAbu)
                            }
                            Switch(checked = cuacaEkstrem,
                                onCheckedChange = { v ->
                                    cuacaEkstrem = v
                                    storeCuaca.setCuacaEkstremAktif(v)
                                    PeringatanCuaca.jadwalkanUlang(context)
                                    if (v && !izinNotif && android.os.Build.VERSION.SDK_INT >= 33) {
                                        mintaIzin.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = Biru))
                        }
                        if ((pengingatAktif || cuacaEkstrem) && !izinNotif) {
                            Spacer(Modifier.height(8.dp))
                            Text("Izin notifikasi belum diberikan — pengingat pupuk dan peringatan cuaca tidak akan muncul sampai izin diberikan.",
                                fontSize = 13.sp, color = Merah)
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = {
                                if (android.os.Build.VERSION.SDK_INT >= 33)
                                    mintaIzin.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }, shape = RoundedCornerShape(14.dp)) { Text("Minta Izin Notifikasi", fontSize = 13.sp) }
                        }
                    }
                }

                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        val storeAgro = remember { Store(context) }
                        var apiKeyAgro by remember { mutableStateOf(storeAgro.agroApiKey()) }
                        var modelAgro by remember { mutableStateOf(storeAgro.agroModel()) }
                        var cariAgro by remember { mutableStateOf(storeAgro.agroCariDefault()) }
                        var chipAgro by remember { mutableStateOf(storeAgro.agroChipSaran()) }
                        var tampilKey by remember { mutableStateOf(false) }
                        var hapusChat by remember { mutableStateOf(false) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.LEAF, size = 15.sp, color = HijauIkon)
                            Spacer(Modifier.width(8.dp))
                            Text("AgroTech-G", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Chatbot pertanian: mencari di internet lalu merangkum jawabannya, bisa menganalisis foto tanaman. Memakai API key Gemini milikmu sendiri, tersimpan hanya di HP ini. Pertanyaan, gambar lampiran, dan konteks petak terkirim ke Google saat kamu bertanya.",
                            fontSize = 13.sp, color = TeksAbu)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = apiKeyAgro,
                            onValueChange = { apiKeyAgro = it; storeAgro.setAgroApiKey(it) },
                            label = { Text("API key Gemini") },
                            placeholder = { Text("Tempel API key di sini") },
                            singleLine = true,
                            visualTransformation = if (tampilKey)
                                androidx.compose.ui.text.input.VisualTransformation.None
                            else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            trailingIcon = {
                                FaIcon(Fa.EYE, size = 15.sp, color = TeksAbu,
                                    modifier = Modifier.size(48.dp)
                                        .clickable(onClickLabel = if (tampilKey) "Sembunyikan API key" else "Tampilkan API key") { tampilKey = !tampilKey }
                                        .padding(13.dp))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(if (apiKeyAgro.isBlank()) "Belum ada API key — AgroTech-G berjalan mode offline dari data aplikasi."
                             else "API key tersimpan. AgroTech-G siap online.",
                            fontSize = 13.sp, color = if (apiKeyAgro.isBlank()) TeksAbu else HijauGelap)
                        Spacer(Modifier.height(10.dp))
                        Text("Model", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TeksGelap)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChipPilih("Flash — cepat dan hemat", modelAgro == "gemini-3.5-flash-lite") {
                                modelAgro = "gemini-3.5-flash-lite"; storeAgro.setAgroModel(modelAgro)
                            }
                            ChipPilih("Pro — lebih dalam", modelAgro == "gemini-3.5-pro") {
                                modelAgro = "gemini-3.5-pro"; storeAgro.setAgroModel(modelAgro)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Cari di internet (bawaan)", fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, color = TeksGelap)
                                Text("Jawaban dirangkum dari hasil pencarian internet lengkap dengan sumbernya, tanpa kuota tambahan. Matikan untuk jawaban yang lebih cepat.",
                                    fontSize = 13.sp, color = TeksAbu)
                            }
                            Switch(checked = cariAgro,
                                onCheckedChange = { cariAgro = it; storeAgro.setAgroCariDefault(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = HijauIkon))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Tampilkan chip saran", fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, color = TeksGelap)
                                Text("Pertanyaan saran di atas kolom ketik percakapan. Sesudah jawaban, saran lanjutan dibuat otomatis. Matikan untuk tampilan percakapan yang bersih.",
                                    fontSize = 13.sp, color = TeksAbu)
                            }
                            Switch(checked = chipAgro,
                                onCheckedChange = { chipAgro = it; storeAgro.setAgroChipSaran(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = HijauIkon))
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { hapusChat = true }, shape = RoundedCornerShape(14.dp)) {
                            FaIcon(Fa.TRASH, size = 12.sp, color = Merah)
                            Spacer(Modifier.width(6.dp))
                            Text("Hapus Riwayat Percakapan", fontSize = 13.sp, color = Merah)
                        }
                        if (hapusChat) {
                            DialogHapus("Hapus Riwayat Percakapan?",
                                "Seluruh percakapan dengan AgroTech-G akan dihapus dari HP ini.",
                                onBatal = { hapusChat = false },
                                onHapus = { storeAgro.hapusChatAgro(); hapusChat = false })
                        }
                    }
                }

                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        val storeBahan = remember { Store(context) }
                        var daftarBahan by remember { mutableStateOf(storeBahan.loadBahanBelajar()) }
                        var statusBahan by remember { mutableStateOf("") }
                        var memprosesBahan by remember { mutableStateOf(false) }
                        var hapusBahan by remember { mutableStateOf<BahanBelajar?>(null) }
                        val unggahBahan = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenDocument()) { uri ->
                            if (uri != null) {
                                if (daftarBahan.size >= 10) {
                                    statusBahan = "Maksimal 10 bahan belajar. Hapus bahan lama dulu."
                                } else {
                                    memprosesBahan = true; statusBahan = ""
                                    Thread {
                                        val nama = namaBerkas(context, uri)
                                        val hasil = try {
                                            Result.success(ekstrakTeksBahan(context, uri, nama))
                                        } catch (e: Exception) {
                                            Result.failure<String>(e)
                                        }
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            memprosesBahan = false
                                            hasil.fold(
                                                onSuccess = { teks ->
                                                    val baru = daftarBahan + BahanBelajar(
                                                        System.currentTimeMillis(), nama, teks,
                                                        System.currentTimeMillis())
                                                    daftarBahan = baru
                                                    storeBahan.saveBahanBelajar(baru)
                                                    statusBahan = "Bahan \"$nama\" tersimpan (${teks.length} karakter terbaca)."
                                                },
                                                onFailure = { e ->
                                                    statusBahan = e.message ?: "Berkas tidak terbaca."
                                                })
                                        }
                                    }.start()
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.BOOK_OPEN, size = 15.sp, color = HijauIkon)
                            Spacer(Modifier.width(8.dp))
                            Text("Bahan Belajar", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Unggah Bahan Belajar (PDF, TXT, atau DOCX, maksimal 15 MB dan 10 bahan). Saat kamu bertanya, AgroTech-G mengambil potongan yang relevan dan menyebutkan nama sumbernya. PDF hasil pindaian gambar tidak terbaca. Bahan tersimpan hanya di HP ini. Potongan relevannya terkirim ke Google saat kamu bertanya online.",
                            fontSize = 13.sp, color = TeksAbu)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = {
                            unggahBahan.launch(arrayOf("application/pdf", "text/plain",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                        }, enabled = !memprosesBahan,
                            colors = ButtonDefaults.buttonColors(containerColor = HijauIkon),
                            shape = RoundedCornerShape(14.dp)) {
                            FaIcon(Fa.PLUS, size = 13.sp, color = Color.White)
                            Spacer(Modifier.width(7.dp))
                            Text(if (memprosesBahan) "Membaca berkas…" else "Unggah Bahan Belajar", fontSize = 13.sp)
                        }
                        if (statusBahan.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(statusBahan, fontSize = 13.sp, color = TeksGelap)
                        }
                        daftarBahan.forEach { b ->
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FaIcon(Fa.NOTE, size = 14.sp, color = HijauIkon)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(b.nama, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        color = TeksGelap, maxLines = 1)
                                    Text("${b.teks.length} karakter terbaca", fontSize = 12.sp, color = TeksAbu)
                                }
                                FaIcon(Fa.TRASH, size = 14.sp, color = Merah,
                                    modifier = Modifier.size(48.dp)
                                        .clickable(onClickLabel = "Hapus Bahan Belajar ${b.nama}") { hapusBahan = b }.padding(12.dp))
                            }
                        }
                        hapusBahan?.let { b ->
                            DialogHapus("Hapus Bahan Belajar?",
                                "\"${b.nama}\" akan dihapus dari HP ini.",
                                onBatal = { hapusBahan = null },
                                onHapus = {
                                    val baru = daftarBahan.filterNot { it.id == b.id }
                                    daftarBahan = baru; storeBahan.saveBahanBelajar(baru)
                                    hapusBahan = null
                                })
                        }
                    }
                }

                // Log crash lokal: tampilkan terakhir, salin/bagikan, hapus.
                var logCrash by remember { mutableStateOf(LogCrash.terakhir(context)) }
                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.WARN, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Log Crash", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        val log = logCrash
                        if (log == null) {
                            Text("Belum ada crash tercatat di perangkat ini.", fontSize = 13.sp, color = TeksAbu)
                        } else {
                            Text(log.lineSequence().take(3).joinToString("\n"), fontSize = 13.sp, color = TeksAbu)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                                ChipPilih("Salin log", false) {
                                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(log))
                                }
                                ChipPilih("Bagikan log", false) {
                                    val kirim = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_SUBJECT, "Log crash Auto Dosing Agro")
                                        putExtra(android.content.Intent.EXTRA_TEXT, log)
                                    }
                                    context.startActivity(android.content.Intent.createChooser(kirim, "Bagikan log crash"))
                                }
                                ChipPilih("Hapus log", false) {
                                    LogCrash.hapusSemua(context); logCrash = null
                                }
                            }
                        }
                    }
                }

                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.UPDATE, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Pembaruan Aplikasi", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Versi terpasang: v${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = TeksAbu)
                        Spacer(Modifier.height(10.dp))
                        when (statusUpdate) {
                            "memeriksa" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = Biru, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Memeriksa pembaruan…", fontSize = 13.sp)
                            }
                            "terbaru" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                FaIcon(Fa.CHECK, size = 14.sp, color = Hijau)
                                Spacer(Modifier.width(8.dp))
                                Text("Sudah versi terbaru.", fontSize = 13.sp, color = HijauGelap)
                            }
                            "gagal" -> Row(verticalAlignment = Alignment.Top) {
                                FaIcon(Fa.WARN, size = 14.sp, color = Merah)
                                Spacer(Modifier.width(8.dp))
                                Text(pesanUpdate, fontSize = 13.sp, color = Merah)
                            }
                            "ada" -> {
                                val u = infoUpdate
                                if (u != null) {
                                    Text("Ada versi baru: v${u.versiBaru}", fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold, color = HijauGelap)
                                    if (u.catatan.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(u.catatan, fontSize = 13.sp, color = TeksGelap, maxLines = 8)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (u.urlApk != null) {
                                            Button(onClick = { bukaUrl(u.urlApk) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Biru),
                                                shape = RoundedCornerShape(14.dp)) {
                                                FaIcon(Fa.DOWNLOAD, size = 13.sp, color = Color.White)
                                                Spacer(Modifier.width(7.dp))
                                                Text("Unduh APK", fontSize = 13.sp)
                                            }
                                        }
                                        OutlinedButton(onClick = { bukaUrl(u.urlRilis) },
                                            shape = RoundedCornerShape(14.dp)) { Text("Halaman Rilis", fontSize = 13.sp) }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                statusUpdate = "memeriksa"
                                UpdateChecker.cek(BuildConfig.VERSION_NAME) { update, error ->
                                    when {
                                        error != null -> { statusUpdate = "gagal"; pesanUpdate = error }
                                        update != null -> { statusUpdate = "ada"; infoUpdate = update }
                                        else -> statusUpdate = "terbaru"
                                    }
                                }
                            },
                            enabled = statusUpdate != "memeriksa",
                            colors = ButtonDefaults.buttonColors(containerColor = Biru),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            FaIcon(Fa.UPDATE, size = 13.sp, color = Color.White)
                            Spacer(Modifier.width(7.dp))
                            Text("Periksa Pembaruan", fontSize = 13.sp)
                        }
                        Text("Pemeriksaan mengambil rilis terbaru dari GitHub (butuh internet). Unduhan APK tetap dari halaman rilis resmi repo aplikasi ini.",
                            fontSize = 13.sp, color = TeksAbu)
                    }
                }

                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.BOOK_OPEN, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Cara Pakai", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("1. Buka menu Jenis Tanaman untuk mempelajari fase dan jadwal pupuk tiap tanaman.\n" +
                            "2. Tambahkan tanamanmu di tab Pantau (nama petak + tanggal tanam) — umur (HST), fase dan progresnya dihitung otomatis.\n" +
                            "3. Ketuk tombol timbangan di tengah untuk Kalkulator Dosis: isi jumlah tanaman, tanggal tanam, cara pemupukan, jenis pupuk dan musim.\n" +
                            "4. Catat tinggi dan jumlah daun secara berkala lewat Catat Pertumbuhan untuk memantau pertumbuhan.\n" +
                            "HST = Hari Setelah Tanam (umur tanaman sejak tanggal tanam).", fontSize = 13.sp)
                    }
                }

                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.INFO, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Tentang Dosis", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Dosis di aplikasi ini adalah acuan umum praktik ATPH per hektar (kg/ha) dari rekomendasi budidaya yang lazim dipakai. " +
                            "Kebutuhan nyata bisa berbeda menurut kesuburan tanah, varietas, musim dan hasil uji tanah — konsultasikan dengan guru atau penyuluh setempat. " +
                            "HST = Hari Setelah Tanam. Pupuk dasar hortikultura sebagian diberikan sebelum tanam (HST negatif = hari sebelum tanam).", fontSize = 13.sp)
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
