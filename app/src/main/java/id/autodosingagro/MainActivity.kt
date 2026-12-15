package id.autodosingagro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.autodosingagro.data.*
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

val BiruGelap = Color(0xFF0E2A47)
val BiruKartu = Color(0xFF123A63)
val Biru = Color(0xFF1F6FB2)
val BiruTerang = Color(0xFF2E74B8)
val BiruMuda = Color(0xFFD9EAFB)
val BiruSangatMuda = Color(0xFFEFF6FE)
val Hijau = Color(0xFF3FBF6B)
val HijauMuda = Color(0xFFE4F3E8)
val HijauTua = Color(0xFF1B5E20)
val Latar = Color(0xFFE4F3E8)
val TeksGelap = Color(0xFF12263A)
val TeksAbu = Color(0xFF4E6478)
/** Biru khusus teks kecil: Biru (3,47:1 di putih) kurang kontras untuk teks 12-13sp. */
val BiruTeks = Color(0xFF1668B4)
/** Oranye khusus teks kecil agar terbaca (Oranye terang hanya untuk grafik/ikon). */
val OranyeTeks = Color(0xFF8A5A00)
val Oranye = Color(0xFFF5A623)
val Garis = Color(0xFFA9CBB6)
val Merah = Color(0xFFB3261E)
val HijauGelap = Color(0xFF14532D)
val HijauPastel = Color(0xFFE2F5E9)
val HijauIkon = Color(0xFF1E7A43)

val fmtTanggal: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", LocaleID)

enum class Tab { BERANDA, TANAMAN, DOSIS, PANTAU, INFO }

data class MenuItem(val ikon: String, val label: String, val pastel: Color, val warna: Color, val aksi: () -> Unit)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Biru, background = Latar, surface = Color.White,
                    onPrimary = Color.White, onBackground = TeksGelap, onSurface = TeksGelap
                )
            ) { App() }
        }
    }
}

/** Geser isi ke atas sekaligus mengembalikan ruang layout-nya, pengganti
 *  offset negatif bertumpuk yang menyisakan ruang kosong tak terlihat. */
fun Modifier.ringkasAtas(kurang: androidx.compose.ui.unit.Dp): Modifier =
    this.then(androidx.compose.ui.layout.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val geser = kurang.roundToPx()
        layout(placeable.width, (placeable.height - geser).coerceAtLeast(0)) {
            placeable.placeRelative(0, -geser)
        }
    })

/** Kartu Soft Clean: putih, sudut 24dp, bayangan lembut (timbul). */
@Composable
fun Kartu(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(3.dp),
        modifier = modifier
    ) { Column(content = content) }
}

/** Keadaan kosong seragam: ikon + teks + tombol aksi opsional. */
@Composable
fun Kosong(ikon: String, teks: String, aksiLabel: String? = null, onAksi: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(HijauMuda), contentAlignment = Alignment.Center) {
            FaIcon(ikon, size = 19.sp, color = HijauTua)
        }
        Spacer(Modifier.height(8.dp))
        Text(teks, fontSize = 13.sp, color = TeksAbu, textAlign = TextAlign.Center)
        if (aksiLabel != null && onAksi != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onAksi) { Text(aksiLabel, color = BiruTeks, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Dialog konfirmasi hapus seragam. */
@Composable
fun DialogHapus(judul: String, pesan: String, onBatal: () -> Unit, onHapus: () -> Unit) {
    // Dialog gaya A: kartu membulat di tengah, ikon pastel, tombol sejajar, animasi masuk
    val skala = remember { androidx.compose.animation.core.Animatable(0.92f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, androidx.compose.animation.core.tween(200)) }
        launch { skala.animateTo(1f, androidx.compose.animation.core.tween(240,
            easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onBatal) {
        Surface(
            shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth().imePadding().heightIn(max = 600.dp)
                .graphicsLayer(scaleX = skala.value, scaleY = skala.value, alpha = alpha.value)
        ) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFFDE8E8)),
                    contentAlignment = Alignment.Center
                ) { FaIcon(Fa.TRASH, size = 26.sp, color = Merah) }
                Spacer(Modifier.height(16.dp))
                Text(judul, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Text(pesan, fontSize = 13.sp, color = TeksAbu,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f).height(48.dp).tekanSkala { onBatal() },
                        shape = RoundedCornerShape(50), color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Garis)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Batal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f).height(48.dp).tekanSkala { onHapus() },
                        shape = RoundedCornerShape(50), color = Merah
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Hapus", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun App() {
    var tampilSplash by remember { mutableStateOf(true) }
    if (tampilSplash) {
        SplashScreen { tampilSplash = false }
        return
    }
    val context = LocalContext.current
    val store = remember { Store(context) }
    remember { TanamanDB.kustom = store.loadKustom(); true }
    var tab by rememberSaveable { mutableStateOf(Tab.BERANDA) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var tanamanSaya by remember { mutableStateOf(store.loadTanamanSaya()) }
    var logs by remember { mutableStateOf(store.loadLog()) }
    var transaksi by remember { mutableStateOf(store.loadTransaksi()) }
    var pengingatAktif by remember { mutableStateOf(store.pengingatAktif()) }
    var pengingatJam by remember { mutableStateOf(store.pengingatJam()) }
    var pengingatH1 by remember { mutableStateOf(store.pengingatH1()) }
    var aktifitas by remember { mutableStateOf(store.aktifitasHarian() ?: listOf(
        AktivitasItem("Periksa kelembapan tanah dan kondisi daun pagi ini"),
        AktivitasItem("Catat tinggi tanaman dan jumlah daun di tab Pantau"),
        AktivitasItem("Buka Kalkulator Dosis untuk menghitung kebutuhan pupuk petakmu")
    )) }
    LaunchedEffect(tanamanSaya, pengingatAktif, pengingatJam, pengingatH1) { PengingatPupuk.jadwalkanUlang(context) }
    LaunchedEffect(Unit) { PeringatanCuaca.jadwalkanUlang(context) }
    var layar by rememberSaveable { mutableStateOf<String?>(null) }

    fun simpanTanaman(list: List<TanamanSaya>) { tanamanSaya = list; store.saveTanamanSaya(list) }
    fun simpanLog(list: List<LogTumbuh>) { logs = list; store.saveLog(list) }

    // Tombol kembali sistem: tutup layar turunan/detail dulu, lalu kembali ke Beranda.
    BackHandler(enabled = layar != null || detailId != null || tab != Tab.BERANDA) {
        when {
            layar != null -> layar = null
            detailId != null -> detailId = null
            else -> tab = Tab.BERANDA
        }
    }

    // Navbar melayang (overlay) hanya di 4 fitur utama (Beranda, Tanaman, Pantau,
    // Pengaturan). Layar turunan: navbar disembunyikan, konten fullscreen.
    // Kalkulator Dosis: navbar tampil diam, konten diberi ruang bawah.
    LaunchedEffect(detailId) { if (detailId != null && TanamanDB.byId(detailId!!) == null) detailId = null }
    val layarTurunan = layar != null || detailId != null
    val keyboardTampil = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Box(Modifier.fillMaxSize().background(Latar)) {
        Box(Modifier.fillMaxSize().imePadding().then(if (layarTurunan) Modifier.navigationBarsPadding() else Modifier).padding(bottom = if (!layarTurunan && tab == Tab.DOSIS && !keyboardTampil) 100.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp)) {
                when {
                    layar == "tambah-tanaman" -> TambahTanamanScreen(
                        onSimpan = { t ->
                            val l = TanamanDB.kustom + t; TanamanDB.kustom = l; store.saveKustom(l)
                            layar = null; tab = Tab.TANAMAN; detailId = t.id
                        },
                        onBack = { layar = null }
                    )
                    layar == "agrotech-g" -> AgroTechGScreen(
                        tanamanSaya = tanamanSaya,
                        onBack = { layar = null },
                        onKePengaturan = { layar = null; tab = Tab.INFO }
                    )
                    layar == "jadwal" -> JadwalScreen(tanamanSaya = tanamanSaya, pengingatAktif = pengingatAktif, onBack = { layar = null })
                    layar == "riwayat-notif" -> RiwayatNotifScreen(onBack = { layar = null })
                    layar == "opt" -> OptScreen(onBack = { layar = null })
                    layar == "alur" -> AlurScreen(onBack = { layar = null })
                    layar == "diagnosa" -> DiagnosaScreen(onBack = { layar = null })
                    layar == "kalender" -> KalenderScreen(onBack = { layar = null })
                    layar == "usaha" -> UsahaScreen(
                        tanamanSaya = tanamanSaya, logs = logs, transaksi = transaksi,
                        onTambah = { val l = transaksi + it; transaksi = l; store.saveTransaksi(l) },
                        onHapus = { id -> val l = transaksi.filterNot { t -> t.id == id }; transaksi = l; store.saveTransaksi(l) },
                        onBack = { layar = null }
                    )
                    detailId != null && TanamanDB.byId(detailId!!) != null -> DetailTanamanScreen(
                        tanaman = TanamanDB.byId(detailId!!)!!,
                        onBack = { detailId = null },
                        onHitung = { detailId = null; tab = Tab.DOSIS },
                        onHapusKustom = { id ->
                            TanamanDB.kustom.firstOrNull { it.id == id }?.let { t ->
                                if (t.fotoPath.isNotBlank()) try { java.io.File(t.fotoPath).delete() } catch (e: Exception) { }
                            }
                            // Petak yang memakai tanaman ini ikut dibersihkan beserta
                            // foto petak, catatan, transaksi, dan chat per petaknya.
                            val petakTerkait = tanamanSaya.filter { it.tanamanId == id }
                            if (petakTerkait.isNotEmpty()) {
                                val idPetak = petakTerkait.map { it.id }.toSet()
                                val fotoSisa = store.loadFotoPetak().filter { f ->
                                    if (f.tanamanSayaId in idPetak) {
                                        try { java.io.File(f.path).delete() } catch (e: Exception) { }
                                        false
                                    } else true
                                }
                                store.saveFotoPetak(fotoSisa)
                                idPetak.forEach { store.hapusChatPetak(it) }
                                simpanTanaman(tanamanSaya.filterNot { it.tanamanId == id })
                                simpanLog(logs.filterNot { it.tanamanSayaId in idPetak })
                                val trSisa = transaksi.filterNot { it.tanamanSayaId in idPetak }
                                transaksi = trSisa; store.saveTransaksi(trSisa)
                            }
                            val l = TanamanDB.kustom.filterNot { it.id == id }
                            TanamanDB.kustom = l; store.saveKustom(l); detailId = null
                        }
                    )
                    tab == Tab.BERANDA -> BerandaScreen(
                        tanamanSaya = tanamanSaya, logs = logs,
                        aktifitas = aktifitas,
                        onAktifitasChange = { aktifitas = it; store.simpanAktifitasHarian(it) },
                        onMenu = { t -> tab = t },
                        onLayar = { layar = it },
                        onDetail = { detailId = it },
                        onPantau = { tab = Tab.PANTAU }
                    )
                    tab == Tab.TANAMAN -> TanamanScreen(onDetail = { detailId = it }, onTambahBaru = { layar = "tambah-tanaman" })
                    tab == Tab.DOSIS -> DosisScreen(tanamanSaya = tanamanSaya)
                    tab == Tab.PANTAU -> PantauScreen(
                        tanamanSaya = tanamanSaya, logs = logs,
                        onTambah = { simpanTanaman(tanamanSaya + it) },
                        onHapus = { id ->
                            simpanTanaman(tanamanSaya.filterNot { t -> t.id == id })
                            simpanLog(logs.filterNot { l -> l.tanamanSayaId == id })
                            val tr = transaksi.filterNot { t -> t.tanamanSayaId == id }
                            transaksi = tr; store.saveTransaksi(tr)
                            val fotoSisa = store.loadFotoPetak().filter { f ->
                                if (f.tanamanSayaId == id) {
                                    try { java.io.File(f.path).delete() } catch (e: Exception) { }
                                    false
                                } else true
                            }
                            store.saveFotoPetak(fotoSisa)
                            store.hapusChatPetak(id)
                        },
                        onTambahLog = { simpanLog(logs + it) },
                        onHapusLog = { id -> simpanLog(logs.filterNot { l -> l.id == id }) },
                        transaksi = transaksi
                    )
                    tab == Tab.INFO -> InfoScreen(
                        pengingatAktif = pengingatAktif,
                        onPengingatChange = { aktif -> pengingatAktif = aktif; store.setPengingatAktif(aktif) },
                        pengingatJam = pengingatJam,
                        onPengingatJamChange = { pengingatJam = it; store.setPengingatJam(it) },
                        pengingatH1 = pengingatH1,
                        onPengingatH1Change = { pengingatH1 = it; store.setPengingatH1(it) }
                    )
                }
        }
        if (!layarTurunan && !keyboardTampil) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                BottomNav(tab = tab, onTab = { tab = it; detailId = null; layar = null })
            }
            // Tombol melayang AgroTech-G di 4 layar utama (bukan Kalkulator Dosis)
            if (tab != Tab.DOSIS) {
                Box(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                        .padding(end = 18.dp, bottom = 104.dp)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(HijauIkon)
                        .clickable(onClickLabel = "Buka AgroTech-G") { layar = "agrotech-g" },
                    contentAlignment = Alignment.Center
                ) { FaIcon(Fa.LEAF, size = 24.sp, color = Color.White) }
            }
        }
    }
}

@Composable
fun BottomNav(tab: Tab, onTab: (Tab) -> Unit) {
    // Navbar melayang ala iOS: kapsul putih dengan jarak dari tepi layar + bayangan lembut
    Box(Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 14.dp),
            shape = RoundedCornerShape(32.dp),
            color = Color.White, shadowElevation = 8.dp
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem(Fa.HOUSE, "Beranda", tab == Tab.BERANDA) { onTab(Tab.BERANDA) }
                NavItem(Fa.LEAF, "Tanaman", tab == Tab.TANAMAN) { onTab(Tab.TANAMAN) }
                Spacer(Modifier.width(52.dp))
                NavItem(Fa.CHART, "Pantau", tab == Tab.PANTAU) { onTab(Tab.PANTAU) }
                NavItem(Fa.GEAR, "Pengaturan", tab == Tab.INFO) { onTab(Tab.INFO) }
            }
        }
        Box(
            Modifier.align(Alignment.TopCenter).size(56.dp).clip(CircleShape)
                .background(Biru)
                .clickable(onClickLabel = "Kalkulator Dosis") { onTab(Tab.DOSIS) },
            contentAlignment = Alignment.Center
        ) {
            FaIcon(Fa.SCALE, size = 24.sp, color = Color.White)
        }
    }
}

@Composable
fun NavItem(ikon: String, label: String, aktif: Boolean, onClick: () -> Unit) {
    val skalaNav by androidx.compose.animation.core.animateFloatAsState(
        if (aktif) 1.14f else 1f, androidx.compose.animation.core.tween(180), label = "nav")
    Column(
        Modifier.clip(RoundedCornerShape(14.dp))
            .semantics { role = Role.Tab; selected = aktif; contentDescription = label }
            .clickable(onClickLabel = label) { onClick() }
            .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.graphicsLayer(scaleX = skalaNav, scaleY = skalaNav)) {
            FaIcon(ikon, size = 20.sp, color = if (aktif) Biru else TeksAbu)
        }
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 12.sp, fontWeight = if (aktif) FontWeight.Bold else FontWeight.Normal,
            color = if (aktif) BiruTeks else TeksAbu, maxLines = 1, softWrap = false)
    }
}

@Composable
fun LingkaranProgres(persen: Float, ukuran: Int, tebal: Float, warna: Color = Hijau) {
    Box(Modifier.size(ukuran.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(ukuran.dp)) {
            drawArc(color = Garis, startAngle = -90f, sweepAngle = 360f,
                useCenter = false, style = Stroke(width = tebal, cap = StrokeCap.Round))
            drawArc(color = warna, startAngle = -90f, sweepAngle = 360f * persen.coerceIn(0f, 1f),
                useCenter = false, style = Stroke(width = tebal, cap = StrokeCap.Round))
        }
        Text("${(persen * 100).toInt()}%", color = TeksGelap, fontWeight = FontWeight.ExtraBold,
            fontSize = (ukuran / 4.2).sp)
    }
}

/* ---------------- BERANDA (minimalis, ikon Font Awesome) ---------------- */

@Composable
fun BerandaScreen(
    tanamanSaya: List<TanamanSaya>, logs: List<LogTumbuh>,
    aktifitas: List<AktivitasItem>, onAktifitasChange: (List<AktivitasItem>) -> Unit,
    onMenu: (Tab) -> Unit, onLayar: (String) -> Unit,
    onDetail: (String) -> Unit, onPantau: () -> Unit
) {

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 104.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        item {
            // Header biru rata (flat) — sudut bawah membulat agar clean
            Box(
                Modifier.fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(BiruTerang, Biru)),
                        RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                    )
                    .statusBarsPadding()
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 58.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.logo_header_3d),
                        contentDescription = "Logo Auto Dosing Agro Technology",
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Auto Dosing Agro Technology", color = Color.White,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("Pemantau pertumbuhan tanaman",
                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    FaIcon(Fa.BELL, size = 19.sp, color = Color.White,
                        modifier = Modifier.size(48.dp)
                            .clickable(onClickLabel = "Riwayat notifikasi") { onLayar("riwayat-notif") }
                            .padding(11.dp))
                }
            }
        }
        item {
            AnimasiMasuk(0) {
                Box(Modifier.padding(horizontal = 18.dp).ringkasAtas(42.dp)) {
                    KartuCuaca()
                }
            }
        }
        item {
            // Kegiatan Hari Ini — kotak notifikasi: kegiatan yang harus dilakukan
            data class Kegiatan(val ikon: String, val teks: String)
            val kegiatan = mutableListOf<Kegiatan>()
            val hariIniL = LocalDate.now()
            tanamanSaya.forEach { ts ->
                val t = TanamanDB.byId(ts.tanamanId) ?: return@forEach
                val hst = ts.hst()
                t.jadwal.forEach { app ->
                    val tanggal = ts.tanggalTanam.plusDays(app.hst.toLong())
                    val selisih = tanggal.toEpochDay() - hariIniL.toEpochDay()
                    if (selisih == 0L) kegiatan.add(Kegiatan(Fa.FLASK,
                        "Pupuk ${ts.label} hari ini — ${app.label}: ${app.pupuk.joinToString { p -> "${p.nama} ${p.kgPerHa.fmtID(0)} kg/ha" }}"))
                    else if (selisih == 1L) kegiatan.add(Kegiatan(Fa.CLOCK,
                        "Besok pupuk ${ts.label} (${app.label}) — siapkan pupuknya dari sekarang"))
                }
                val kePanen = t.panenMin - hst
                if (kePanen == 0) kegiatan.add(Kegiatan(Fa.WHEAT, "Panen ${ts.label} (${t.nama}) hari ini — selamat panen!"))
                else if (kePanen in 1..3) kegiatan.add(Kegiatan(Fa.WHEAT, "Siap-siap panen ${ts.label} (${t.nama}) — $kePanen hari lagi"))
                if (hst > t.panenMax) kegiatan.add(Kegiatan(Fa.WARN, "${ts.label}: sudah lewat masa panen ${t.nama} ($hst HST) — segera panen atau evaluasi"))
                val logTerakhir = logs.filter { it.tanamanSayaId == ts.id }.maxByOrNull { it.tanggal }
                val acuan = logTerakhir?.tanggal ?: ts.tanggalTanam
                val selisihLog = hariIniL.toEpochDay() - acuan.toEpochDay()
                if (selisihLog >= 7) kegiatan.add(Kegiatan(Fa.NOTE, "Catat pertumbuhan ${ts.label} — sudah $selisihLog hari belum dicatat (tinggi dan jumlah daun)"))
            }
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 12.dp)) {
                Kartu(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(Fa.BELL, size = 15.sp, color = Biru)
                            Spacer(Modifier.width(8.dp))
                            Text("Kegiatan Hari Ini", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TeksGelap,
                                modifier = Modifier.weight(1f))
                            Text("Jadwal Pupuk", fontSize = 13.sp, color = BiruTeks, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .clickable(onClickLabel = "Buka Jadwal Pupuk") { onLayar("jadwal") }
                                    .padding(horizontal = 8.dp, vertical = 14.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        if (kegiatan.isEmpty()) {
                            if (tanamanSaya.isEmpty())
                                Kosong(Fa.SEEDLING, "Belum ada tanaman dipantau. Tambahkan tanaman di tab Pantau, kegiatan pupuk dan panenmu tampil di sini.", "Ke Tab Pantau") { onPantau() }
                            else
                                Kosong(Fa.SQ_CHECK, "Tidak ada kegiatan wajib hari ini — tanamanmu aman. Periksa lagi besok, atau lihat jadwal lengkap di Jadwal Pupuk.")
                        } else {
                            kegiatan.take(6).forEach { k ->
                                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                    Box(Modifier.size(26.dp).clip(CircleShape).background(HijauMuda),
                                        contentAlignment = Alignment.Center) {
                                        FaIcon(k.ikon, size = 12.sp, color = HijauTua)
                                    }
                                    Spacer(Modifier.width(9.dp))
                                    Text(k.teks, fontSize = 13.sp, color = TeksGelap)
                                }
                            }
                            if (kegiatan.size > 6) Text("+${kegiatan.size - 6} kegiatan lain — lihat di Jadwal Pupuk",
                                fontSize = 13.sp, color = BiruTeks, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 12.dp)) {
                Text("Menu Utama", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                Spacer(Modifier.height(12.dp))
                // ikon, label, warna pastel wadah, warna ikon, aksi (selaras hijau)
                val menu = listOf(
                    MenuItem(Fa.BOOK_OPEN, "Jenis\nTanaman", HijauPastel, HijauIkon) { onMenu(Tab.TANAMAN) },
                    MenuItem(Fa.BUG, "Organisme\nPerusak", HijauPastel, HijauIkon) { onLayar("opt") },
                    MenuItem(Fa.LIST_CHECK, "Alur\nBudidaya", HijauPastel, HijauIkon) { onLayar("alur") },
                    MenuItem(Fa.CALC, "Kalkulator\nDosis", HijauPastel, HijauIkon) { onMenu(Tab.DOSIS) },
                    MenuItem(Fa.STETHO, "Diagnosis\nTanaman", HijauPastel, HijauIkon) { onLayar("diagnosa") },
                    MenuItem(Fa.GEAR, "Pengaturan", HijauPastel, HijauIkon) { onMenu(Tab.INFO) }
                )
                menu.chunked(3).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowItems.forEach { m ->
                            Surface(
                                modifier = Modifier.weight(1f).height(120.dp).tekanSkala { m.aksi() },
                                shape = RoundedCornerShape(24.dp),
                                color = Color.White, shadowElevation = 6.dp
                            ) {
                                Column(
                                    Modifier.fillMaxSize().padding(vertical = 12.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Surface(
                                        modifier = Modifier.size(52.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = m.pastel, shadowElevation = 3.dp
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            FaIcon(m.ikon, size = 22.sp, color = m.warna)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(m.label, fontSize = 13.sp, textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold, color = TeksGelap, lineHeight = 17.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        if (tanamanSaya.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 12.dp)) {
                    Text("Tanaman yang Sedang Dipantau", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                    Spacer(Modifier.height(8.dp))
                    tanamanSaya.take(4).forEach { ts ->
                        val t = TanamanDB.byId(ts.tanamanId) ?: return@forEach
                        val hst = ts.hst()
                        Kartu(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                TanamanIcon(t, size = 40.dp, color = Hijau)
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ts.label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TeksGelap,
                                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Text(if (hst < 0) "Rencana tanam • Mulai dalam ${-hst} hari (${ts.tanggalTanam.format(fmtTanggal)})"
                                         else "Umur $hst HST • ${t.fasePada(hst)?.nama ?: "Menjelang Panen"} • Panen ±${t.panenMin}–${t.panenMax} HST",
                                        fontSize = 13.sp, color = TeksAbu)
                                    Spacer(Modifier.height(5.dp))
                                    LinearProgressIndicator(
                                        progress = { t.progres(hst) }, color = Hijau, trackColor = Garis,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("${(t.progres(hst) * 100).toInt()}%", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = HijauTua)
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(start = 18.dp).padding(top = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Kategori Tanaman", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                        modifier = Modifier.weight(1f))
                    Text("Lihat Semua", color = BiruTeks, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.heightIn(min = 48.dp)
                            .clickable(onClickLabel = "Lihat semua jenis tanaman") { onMenu(Tab.TANAMAN) }
                            .padding(horizontal = 8.dp, vertical = 14.dp))
                }
                Spacer(Modifier.height(12.dp))
                val stateKategori = androidx.compose.foundation.lazy.rememberLazyListState()
                // Auto-geser berhenti lama sesudah pengguna menggeser sendiri.
                var sentuhTerakhir by remember { mutableStateOf(0L) }
                LaunchedEffect(stateKategori.isScrollInProgress) {
                    if (stateKategori.isScrollInProgress)
                        sentuhTerakhir = System.currentTimeMillis()
                }
                LaunchedEffect(Unit) {
                    var idx = 0
                    while (true) {
                        kotlinx.coroutines.delay(2600)
                        val jedaManual = System.currentTimeMillis() - sentuhTerakhir < 15000
                        if (!stateKategori.isScrollInProgress && !jedaManual) {
                            idx = (idx + 1) % TanamanDB.semua.size
                            try { stateKategori.animateScrollToItem(idx) } catch (e: Exception) { }
                        }
                    }
                }
                LazyRow(state = stateKategori, horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 18.dp)) {
                    items(TanamanDB.semua, key = { it.id }) { t ->
                        Kartu(Modifier.width(180.dp).semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable(onClickLabel = "Detail ${t.nama}") { onDetail(t.id) }) {
                            Column(Modifier.padding(20.dp)) {
                                TanamanIcon(t, size = 46.dp, color = Biru)
                                Spacer(Modifier.height(8.dp))
                                Text(t.nama, color = TeksGelap, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Jadwal pupuk ${t.jadwal.size} tahap • Panen ${t.panenMin}–${t.panenMax} HST",
                                    color = TeksAbu, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 12.dp)) {
                var teksBaru by remember { mutableStateOf("") }
                var dialogAktifitas by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Aktivitas Harian", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                        modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(Biru)
                            .clickable(onClickLabel = "Tambah catatan kegiatan") { dialogAktifitas = true },
                        contentAlignment = Alignment.Center
                    ) { FaIcon(Fa.PLUS, size = 15.sp, color = Color.White) }
                }
                Spacer(Modifier.height(4.dp))
                Text("Catatan kegiatanmu sendiri — ketuk untuk centang, tambah dan hapus sesukamu.", fontSize = 13.sp, color = TeksAbu)
                Spacer(Modifier.height(10.dp))
                if (aktifitas.isEmpty()) {
                    Kosong(Fa.NOTE, "Belum ada catatan — ketuk tombol + untuk menambah kegiatan pertamamu.")
                }
                aktifitas.forEachIndexed { i, t ->
                    Kartu(Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        .semantics { role = Role.Checkbox; selected = t.centang; contentDescription = t.teks }
                        .clickable(onClickLabel = if (t.centang) "Batalkan centang kegiatan" else "Centang kegiatan") {
                            onAktifitasChange(aktifitas.mapIndexed { idx, a ->
                                if (idx == i) a.copy(centang = !a.centang) else a
                            })
                        }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            FaIcon(if (t.centang) Fa.SQ_CHECK else Fa.SQUARE, size = 19.sp,
                                color = if (t.centang) Hijau else TeksAbu)
                            Spacer(Modifier.width(10.dp))
                            Text(t.teks, fontSize = 13.sp, color = if (t.centang) TeksAbu else TeksGelap,
                                modifier = Modifier.weight(1f))
                            FaIcon(Fa.TRASH, size = 15.sp, color = TeksAbu,
                                modifier = Modifier.size(48.dp)
                                    .clickable(onClickLabel = "Hapus kegiatan") {
                                        onAktifitasChange(aktifitas.filterIndexed { idx, _ -> idx != i })
                                    }.padding(16.dp))
                        }
                    }
                }
                if (dialogAktifitas) {
                    DialogA(
                        judul = "Tambah Catatan Kegiatan", ikon = Fa.PEN,
                        warnaIkon = HijauIkon, pastelIkon = HijauPastel,
                        teksBatal = "Batal", teksAksi = "Tambah", warnaAksi = Biru,
                        onBatal = { dialogAktifitas = false },
                        onAksi = {
                            val t = teksBaru.trim()
                            if (t.isNotEmpty()) { onAktifitasChange(aktifitas + AktivitasItem(t)); teksBaru = "" }
                            dialogAktifitas = false
                        }
                    ) {
                        OutlinedTextField(
                            value = teksBaru, onValueChange = { teksBaru = it },
                            label = { Text("Kegiatanmu") },
                            placeholder = { Text("contoh: Siram cabai sore ini") },
                            singleLine = true, shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** Splash pembuka gaya A: latar hijau lembut, logo 3D membesar + berputar pelan,
    nama naik, tagline memudar, lalu masuk Beranda. */
@Composable
fun SplashScreen(onSelesai: () -> Unit) {
    val skala = remember { androidx.compose.animation.core.Animatable(0.6f) }
    val putar = remember { androidx.compose.animation.core.Animatable(-24f) }
    val alphaLogo = remember { androidx.compose.animation.core.Animatable(0f) }
    val alphaNama = remember { androidx.compose.animation.core.Animatable(0f) }
    val geserNama = remember { androidx.compose.animation.core.Animatable(24f) }
    val alphaTagline = remember { androidx.compose.animation.core.Animatable(0f) }
    val alphaSemua = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { alphaLogo.animateTo(1f, androidx.compose.animation.core.tween(450)) }
        launch { skala.animateTo(1f, androidx.compose.animation.core.tween(750,
            easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        launch { putar.animateTo(0f, androidx.compose.animation.core.tween(900,
            easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        kotlinx.coroutines.delay(420)
        launch { alphaNama.animateTo(1f, androidx.compose.animation.core.tween(450)) }
        launch { geserNama.animateTo(0f, androidx.compose.animation.core.tween(450,
            easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        kotlinx.coroutines.delay(300)
        alphaTagline.animateTo(1f, androidx.compose.animation.core.tween(400))
        kotlinx.coroutines.delay(520)
        alphaSemua.animateTo(0f, androidx.compose.animation.core.tween(280))
        onSelesai()
    }
    Column(
        Modifier.fillMaxSize().background(Latar)
            .graphicsLayer(alpha = alphaSemua.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.logo_agro),
            contentDescription = "Logo Auto Dosing Agro Technology",
            modifier = Modifier.size(210.dp)
                .graphicsLayer(
                    scaleX = skala.value, scaleY = skala.value,
                    rotationZ = putar.value, alpha = alphaLogo.value)
        )
        Spacer(Modifier.height(26.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer(
                alpha = alphaNama.value, translationY = geserNama.value)
        ) {
            Text("Auto Dosing", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
            Text("Agro Technology", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
        }
        Spacer(Modifier.height(10.dp))
        Text("Pemantau pertumbuhan tanaman", fontSize = 15.sp, color = TeksAbu,
            modifier = Modifier.graphicsLayer(alpha = alphaTagline.value))
    }
}

/** Animasi masuk: naik + memudar, dengan jeda berurutan (stagger). */
@Composable
fun AnimasiMasuk(jedaMs: Int, content: @Composable () -> Unit) {
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val geser = remember { androidx.compose.animation.core.Animatable(28f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(jedaMs.toLong())
        launch { alpha.animateTo(1f, androidx.compose.animation.core.tween(380)) }
        launch { geser.animateTo(0f, androidx.compose.animation.core.tween(380,
            easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    }
    Box(Modifier.graphicsLayer(alpha = alpha.value, translationY = geser.value)) { content() }
}

/** Modifier tekan: mengecil ke skala 0,96 saat ditekan (better-motion). */
@Composable
fun Modifier.tekanSkala(onClick: () -> Unit): Modifier {
    val sumber = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val ditekan by sumber.collectIsPressedAsState()
    val skala by androidx.compose.animation.core.animateFloatAsState(
        if (ditekan) 0.96f else 1f,
        androidx.compose.animation.core.tween(140), label = "tekan")
    return this.graphicsLayer(scaleX = skala, scaleY = skala)
        .semantics(mergeDescendants = true) { role = Role.Button }
        .clickable(interactionSource = sumber, indication = null) { onClick() }
}

/** Dialog gaya A generik: kartu membulat, ikon pastel, tombol sejajar, animasi masuk. */
@Composable
fun DialogA(
    judul: String, ikon: String, warnaIkon: Color, pastelIkon: Color,
    teksBatal: String, teksAksi: String, warnaAksi: Color,
    onBatal: () -> Unit, onAksi: () -> Unit,
    content: @Composable () -> Unit = {}
) {
    val skala = remember { androidx.compose.animation.core.Animatable(0.92f) }
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, androidx.compose.animation.core.tween(200)) }
        launch { skala.animateTo(1f, androidx.compose.animation.core.tween(240,
            easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onBatal) {
        Surface(
            shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth().imePadding().heightIn(max = 640.dp)
                .graphicsLayer(scaleX = skala.value, scaleY = skala.value, alpha = alpha.value)
        ) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(pastelIkon),
                    contentAlignment = Alignment.Center) {
                    FaIcon(ikon, size = 26.sp, color = warnaIkon)
                }
                Spacer(Modifier.height(16.dp))
                Text(judul, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TeksGelap,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    content()
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f).height(48.dp).tekanSkala { onBatal() },
                        shape = RoundedCornerShape(50), color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Garis)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(teksBatal, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f).height(48.dp).tekanSkala { onAksi() },
                        shape = RoundedCornerShape(50), color = warnaAksi
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(teksAksi, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
