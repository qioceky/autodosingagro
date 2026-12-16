package id.autodosingagro

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.autodosingagro.data.BahanBelajar
import id.autodosingagro.data.OptDB
import id.autodosingagro.data.PesanChat
import id.autodosingagro.data.Store
import id.autodosingagro.data.TanamanDB
import id.autodosingagro.data.TanamanSaya
import id.autodosingagro.data.labelUmurHst
import id.autodosingagro.data.fmtID
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/* ---------------- AgroTech-G: chatbot pertanian ----------------
   Online: Gemini + Google Search grounding (API key milik pengguna,
   tersimpan lokal). Offline / tanpa key: menjawab dari data aplikasi. */

private fun konteksPetak(tanamanSaya: List<TanamanSaya>): String {
    if (tanamanSaya.isEmpty()) return "Pengguna belum memantau petak apa pun di aplikasi."
    val sb = StringBuilder("Petak yang dipantau pengguna:\n")
    tanamanSaya.forEach { ts ->
        val t = TanamanDB.byId(ts.tanamanId)
        val hst = ts.hst()
        if (hst < 0) {
            sb.append("- ${ts.label}: ${t?.nama ?: ts.tanamanId}, RENCANA tanam pada ${ts.tanggalTanam} (mulai dalam ${-hst} hari, belum tanam)")
        } else {
            sb.append("- ${ts.label}: ${t?.nama ?: ts.tanamanId}, umur $hst HST")
            t?.fasePada(hst)?.let { sb.append(", fase ${it.nama}") }
        }
        t?.aplikasiBerikutnya(hst)?.let { app ->
            sb.append(", pemupukan berikutnya ${labelUmurHst(app.hst)} (${app.label}: " +
                app.pupuk.joinToString(", ") { p -> "${p.nama} ${p.kgPerHa} kg/ha" } + ")")
        }
        if (ts.jumlahTanaman > 0) sb.append(", ${ts.jumlahTanaman} tanaman")
        if (ts.luasM2 > 0) sb.append(", luas ${ts.luasM2.fmtID(2)} m²")
        sb.append("\n")
    }
    return sb.toString()
}

private fun instruksiSistem(
    tanamanSaya: List<TanamanSaya>, konteks: TanamanSaya? = null, bahanAcuan: String = ""
): String =
    "Kamu AgroTech-G, asisten pertanian di aplikasi Auto Dosing Agro Technology untuk siswa SMK ATPH dan petani Indonesia. " +
    "Jawab dalam bahasa Indonesia yang sederhana, runtut, dan praktis. Sapaan untuk pengguna selalu \"kamu\", jangan \"Anda\". " +
    "Pembuka jawaban ringkas, langsung ke isi, tanpa paragraf bertele-tele. Gunakan hasil pencarian internet bila tersedia dan sebutkan fakta pentingnya. " +
    "Bila tidak ada hasil pencarian dan pertanyaan menyangkut data terkini (harga, cuaca, berita), katakan terus terang data itu mungkin tidak terbaru dan sarankan menyalakan pencarian internet. " +
    "Bila pengguna melampirkan foto tanaman, jawab terstruktur dengan tiga bagian: Terlihat, Dugaan, Tindakan. Bila foto kurang jelas, katakan terus terang dan minta foto lebih dekat, jangan mengarang diagnosis pasti. " +
    "Untuk dosis pestisida, ingatkan selalu mengikuti label kemasan dan keselamatan. " +
    (if (konteks != null)
        "Percakapan ini khusus membahas petak \"${konteks.label}\". Utamakan petak itu dalam jawabanmu. "
     else "") +
    (if (bahanAcuan.isNotBlank())
        "Berikut potongan bahan belajar milik pengguna yang relevan. Bila jawabanmu memakai bahan ini, " +
        "sebutkan nama sumbernya (mis. \"Menurut bahan belajarmu, <nama berkas>, ...\"). " +
        "Bila bahan tidak menjawab, katakan terus terang dan jawab dari pengetahuanmu.\n" +
        bahanAcuan + "\n"
     else "") +
    "Konteks pengguna saat ini:\n" + konteksPetak(tanamanSaya)

/** Jawaban cadangan dari data aplikasi (tanpa internet / tanpa API key). */
private fun jawabanOffline(pertanyaan: String, tanamanSaya: List<TanamanSaya>, konteks: TanamanSaya? = null): String {
    val q = pertanyaan.lowercase()
    val sb = StringBuilder()
    // Petak pengguna yang disebut / jadwal pupuk terdekat
    val petakDisebut = tanamanSaya.filter { ts ->
        q.contains(ts.label.lowercase()) ||
            (TanamanDB.byId(ts.tanamanId)?.nama?.lowercase()?.let { q.contains(it) } == true)
    }
    val petak = when {
        konteks != null -> listOf(konteks)
        petakDisebut.isNotEmpty() -> petakDisebut
        else -> tanamanSaya
    }
    if (q.contains("pupuk") || q.contains("jadwal") || q.contains("kapan")) {
        petak.forEach { ts ->
            val t = TanamanDB.byId(ts.tanamanId) ?: return@forEach
            val hst = ts.hst()
            val berikut = t.aplikasiBerikutnya(hst)
            sb.append(if (hst < 0) "${ts.label} (${t.nama}, rencana tanam ${ts.tanggalTanam}, mulai dalam ${-hst} hari): "
                      else "${ts.label} (${t.nama}, umur $hst HST): ")
            if (berikut != null) {
                val sisa = berikut.hst - hst
                sb.append("pemupukan berikutnya ${berikut.label} pada ${labelUmurHst(berikut.hst)}" +
                    (if (sisa == 0) " — hari ini" else " ($sisa hari lagi)") +
                    ": " + berikut.pupuk.joinToString(", ") { p -> "${p.nama} ${p.kgPerHa} kg/ha" } + ".\n")
            } else sb.append("jadwal pemupukan sudah selesai, mendekati panen.\n")
        }
        if (sb.isNotEmpty()) sb.append("Hitung dosis per tanamannya di menu Kalkulator Dosis.")
    }
    // OPT yang disebut namanya
    if (sb.isEmpty()) {
        val opt = OptDB.semua.firstOrNull { q.contains(it.nama.lowercase()) }
        if (opt != null) {
            sb.append("${opt.nama} (${opt.ilmiah}).\nGejala: ${opt.gejala}\nPengendalian: ${opt.pengendalian}")
        }
    }
    // Tanaman bawaan yang disebut
    if (sb.isEmpty()) {
        val t = TanamanDB.semua.firstOrNull { q.contains(it.nama.lowercase()) }
        if (t != null) {
            sb.append("${t.nama} (${t.latin}), panen umur ${t.panenMin}–${t.panenMax} HST.\nJadwal pupuk:\n")
            t.jadwal.forEach { app ->
                sb.append("• ${app.label} (${app.hst} HST): " +
                    app.pupuk.joinToString(", ") { p -> "${p.nama} ${p.kgPerHa} kg/ha" } + "\n")
            }
            sb.append("Rinciannya ada di menu Jenis Tanaman.")
        }
    }
    if (sb.isEmpty()) {
        sb.append("Aku sedang mode offline (belum ada API key atau tidak ada internet), jadi aku hanya bisa menjawab dari data aplikasi: " +
            "jadwal pupuk petakmu, data ${TanamanDB.semua.size} tanaman, serta hama dan penyakit. Coba tanya misalnya \"kapan petakku dipupuk lagi?\" " +
            "Untuk jawaban dari internet, isi API key Gemini di Pengaturan.")
    } else {
        sb.append("\n\n(Catatan: jawaban dari data aplikasi — mode offline.)")
    }
    return sb.toString()
}

private const val MODEL_FLASH = "gemini-3.5-flash-lite"

/** Placeholder lama unggah bahan: tidak boleh ikut terkirim ke Gemini. */
private const val TEKS_MEMBACA_BAHAN = "Membaca berkas Bahan Belajar…"

/**
 * Normalisasi riwayat sebelum dikirim ke Gemini: buang pesan kosong dan
 * placeholder "Membaca berkas…", lalu gabung pesan peran sama yang
 * berurutan agar alternasi user/model selalu valid.
 */
private fun normalisasiRiwayat(riwayat: List<PesanChat>): List<Pair<Boolean, String>> {
    val bersih = riwayat.filter { p ->
        val teks = p.teks.trim()
        teks.isNotEmpty() && (p.dariSaya || teks != TEKS_MEMBACA_BAHAN)
    }.takeLast(10)
    val hasil = mutableListOf<Pair<Boolean, String>>()
    bersih.forEach { p ->
        val terakhir = hasil.lastOrNull()
        if (terakhir != null && terakhir.first == p.dariSaya) {
            hasil[hasil.lastIndex] = terakhir.first to (terakhir.second + "\n\n" + p.teks.trim())
        } else {
            hasil.add(p.dariSaya to p.teks.trim())
        }
    }
    return hasil
}

/** Potong teks panjang jadi potongan <= maks karakter di batas kata (untuk TTS). */
private fun potongKalimatPanjang(teks: String, maks: Int = 900): List<String> {
    var sisa = teks.trim()
    val hasil = mutableListOf<String>()
    while (sisa.length > maks) {
        var batas = sisa.lastIndexOf(' ', maks)
        if (batas < maks / 2) batas = maks
        hasil.add(sisa.substring(0, batas).trim())
        sisa = sisa.substring(batas).trim()
    }
    if (sisa.isNotEmpty()) hasil.add(sisa)
    return hasil
}

/** Baca aliran teks dengan batas karakter agar respons raksasa tidak memenuhi memori. */
private fun bacaTerbatas(input: java.io.InputStream, maksKarakter: Int): String {
    val pembaca = input.bufferedReader()
    val sb = StringBuilder()
    val buf = CharArray(8192)
    while (sb.length < maksKarakter) {
        val n = pembaca.read(buf, 0, minOf(buf.size, maksKarakter - sb.length))
        if (n < 0) break
        sb.append(buf, 0, n)
    }
    return sb.toString()
}

private data class HasilGemini(val teks: String, val sumber: List<Pair<String, String>>)

private class GalatGemini(val kode: Int, pesan: String) : Exception(pesan)

/** Satu hasil pencarian internet: judul, cuplikan, url. */
private data class HasilCari(val judul: String, val cuplikan: String, val url: String)

private fun bersihkanHtml(teks: String): String = teks
    .replace(Regex("<[^>]+>"), "")
    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
    .trim()

/** Pencarian internet gratis lewat DuckDuckGo (tanpa API key, tanpa kuota grounding). */
private fun cariInternetGratis(kueri: String): List<HasilCari> {
    val url = "https://html.duckduckgo.com/html/?q=" +
        java.net.URLEncoder.encode(kueri, "UTF-8") + "&kl=id-id"
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 20000
    conn.setRequestProperty("User-Agent",
        "Mozilla/5.0 (Linux. Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
    conn.setRequestProperty("Accept-Language", "id-ID,id;q=0.9")
    if (conn.responseCode !in 200..299) { conn.disconnect(); return emptyList() }
    // Batas baca HTML pencarian: cukup untuk daftar hasil, tidak memenuhi memori.
    val html = try { bacaTerbatas(conn.inputStream, 600_000) } finally { conn.disconnect() }
    val polaTautan = Regex("""class="result__a" href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    val polaCuplikan = Regex("""class="result__snippet"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    val tautan = polaTautan.findAll(html).toList()
    val cuplikan = polaCuplikan.findAll(html).toList()
    val hasil = mutableListOf<HasilCari>()
    tautan.forEachIndexed { i, m ->
        var href = m.groupValues[1].replace("&amp;", "&")
        val uddg = Regex("""[?&]uddg=([^&]+)""").find(href)?.groupValues?.get(1)
        if (uddg != null) href = try {
            java.net.URLDecoder.decode(uddg, "UTF-8")
        } catch (e: Exception) { href }
        if (href.startsWith("//")) href = "https:$href"
        val judul = bersihkanHtml(m.groupValues[2])
        val isi = cuplikan.getOrNull(i)?.let { bersihkanHtml(it.groupValues[1]) } ?: ""
        if (judul.isNotBlank() && href.startsWith("http") && hasil.none { it.url == href }) {
            hasil.add(HasilCari(judul, isi, href))
        }
    }
    return hasil.take(6)
}

/** Pencarian hanya untuk pertanyaan yang butuh data terkini. */
private fun perluCariInternet(pertanyaan: String): Boolean {
    val q = pertanyaan.lowercase()
    val kataKunci = listOf("harga", "cuaca", "berita", "hari ini", "terbaru", "terkini",
        "sekarang", "besok", "minggu ini", "bulan ini", "tahun ini", "pasar", "stok",
        "jadwal", "pengumuman", "peraturan", "bantuan", "subsidi", "musim hujan", "kemarau")
    return kataKunci.any { q.contains(it) }
}

private fun tanyaGemini(
    apiKey: String, model: String, cariInternet: Boolean,
    sistem: String, riwayat: List<PesanChat>, pertanyaan: String,
    gambar: Bitmap?, onHasil: (Result<HasilGemini>) -> Unit
) {
    fun cobaSekali(modelDipakai: String): Result<HasilGemini> = try {
            val contents = JSONArray()
            val riwayatNormal = normalisasiRiwayat(riwayat)
            riwayatNormal.forEach { (dariSaya, teksRiwayat) ->
                contents.put(JSONObject().apply {
                    put("role", if (dariSaya) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", teksRiwayat)))
                })
            }
            val parts = JSONArray()
            if (gambar != null) {
                val baos = ByteArrayOutputStream()
                gambar.compress(Bitmap.CompressFormat.JPEG, 80, baos)
                parts.put(JSONObject().put("inlineData", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
                }))
            }
            // Pencarian internet jalur gratis: hasil DuckDuckGo dirangkum Gemini.
            var sumberCari: List<Pair<String, String>> = emptyList()
            var catatanCari = ""
            var teksPertanyaan = pertanyaan.ifBlank { "Analisa gambar ini dan beri saran tindakannya." }
            if (cariInternet && pertanyaan.isNotBlank()) {
                val hasilCari = try { cariInternetGratis(pertanyaan) } catch (e: Exception) { emptyList() }
                if (hasilCari.isNotEmpty()) {
                    sumberCari = hasilCari.map { it.judul to it.url }
                    teksPertanyaan = "Hasil pencarian internet untuk pertanyaan pengguna:\n" +
                        hasilCari.mapIndexed { i, h ->
                            "[${i + 1}] ${h.judul}\n${h.cuplikan}\nSumber: ${h.url}"
                        }.joinToString("\n\n") +
                        "\n\nPertanyaan pengguna: $pertanyaan" +
                        "\n\nRangkum jawaban berdasarkan hasil pencarian di atas. " +
                        "Bila hasil pencarian tidak menjawab, katakan terus terang."
                } else {
                    catatanCari = "\n\n(Catatan: pencarian internet sedang tidak tersedia, jawaban ini tanpa pencarian.)"
                }
            } else if (cariInternet && pertanyaan.isBlank()) {
                // Foto tanpa pertanyaan tertulis: tidak ada kueri untuk dicari,
                // katakan terus terang alih-alih pencarian mati diam-diam.
                catatanCari = "\n\n(Catatan: pencarian internet tidak dijalankan karena tidak ada " +
                    "pertanyaan tertulis. Jawaban berdasarkan foto saja. Tulis pertanyaanmu " +
                    "bila ingin sekalian dicarikan di internet.)"
            }
            parts.put(JSONObject().put("text", teksPertanyaan))
            if (riwayatNormal.lastOrNull()?.first == true && contents.length() > 0) {
                // Pesan terakhir riwayat juga dari pengguna: gabung ke entri yang
                // sama agar alternasi user/model tetap valid.
                val partsTerakhir = contents.getJSONObject(contents.length() - 1)
                    .getJSONArray("parts")
                for (i in 0 until parts.length()) partsTerakhir.put(parts.getJSONObject(i))
            } else {
                contents.put(JSONObject().apply { put("role", "user"); put("parts", parts) })
            }

            val body = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts",
                    JSONArray().put(JSONObject().put("text", sistem))))
                put("contents", contents)
            }
            val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelDipakai:generateContent")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val kode = conn.responseCode
            val teksRespons = (if (kode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText() ?: ""
            if (kode !in 200..299) {
                val pesan = try {
                    JSONObject(teksRespons).getJSONObject("error").optString("message")
                } catch (e: Exception) { "" }
                throw GalatGemini(kode,
                    when {
                        kode == 400 && pesan.contains("API key", true) ->
                            "API key tidak valid. Periksa lagi API key Gemini di Pengaturan."
                        kode == 403 -> "API key ditolak. Pastikan API key Gemini aktif dan benar."
                        kode == 404 -> "Model Gemini yang dipilih tidak tersedia lagi."
                        kode == 429 -> "Kuota API key Gemini habis atau terlalu sering bertanya. Tunggu sebentar (kuota gratis reset harian) lalu coba lagi."
                        else -> "Server Gemini menjawab $kode. Coba lagi nanti."
                    }
                )
            }
            val root = JSONObject(teksRespons)
            val kandidat = root.optJSONArray("candidates")?.optJSONObject(0)
                ?: throw Exception("Gemini tidak memberi jawaban. Coba ulangi pertanyaannya.")
            val partsJawaban = kandidat.optJSONObject("content")?.optJSONArray("parts")
            val teks = StringBuilder()
            if (partsJawaban != null) for (i in 0 until partsJawaban.length()) {
                teks.append(partsJawaban.optJSONObject(i)?.optString("text") ?: "")
            }
            if (teks.isBlank()) throw Exception("Jawaban Gemini kosong. Coba ulangi pertanyaannya.")
            Result.success(HasilGemini(teks.toString().trim() + catatanCari, sumberCari))
        } catch (e: Exception) {
            Result.failure(e)
        }
    Thread {
        var hasil = cobaSekali(model)
        // Model pilihan ditolak server (404): coba ulang sekali dengan model Flash terbaru.
        val galat = hasil.exceptionOrNull()
        if (galat is GalatGemini && galat.kode == 404 && model != MODEL_FLASH) {
            hasil = cobaSekali(MODEL_FLASH)
        }
        Handler(Looper.getMainLooper()).post { onHasil(hasil) }
    }.start()
}

/** Render teks jawaban: **tebal** dan baris daftar sederhana. */
@Composable
private fun TeksJawaban(teks: String) {
    Column {
        teks.lines().forEach { barisMentah ->
            val baris = barisMentah.trim()
            if (baris.isEmpty()) { Spacer(Modifier.height(4.dp)); return@forEach }
            val isi = baris.removePrefix("- ").removePrefix("* ").removePrefix("• ")
            val berpoin = isi != baris
            Row {
                if (berpoin) Text("•  ", fontSize = 15.sp, color = TeksGelap)
                Text(buildAnnotatedString {
                    var sisa = isi
                    while (true) {
                        val awal = sisa.indexOf("**")
                        if (awal < 0) { append(sisa.replace("*", "")); break }
                        val akhir = sisa.indexOf("**", awal + 2)
                        if (akhir < 0) { append(sisa.replace("*", "")); break }
                        append(sisa.substring(0, awal).replace("*", ""))
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(sisa.substring(awal + 2, akhir))
                        }
                        sisa = sisa.substring(akhir + 2)
                    }
                }, fontSize = 15.sp, color = TeksGelap, lineHeight = 20.sp)
            }
        }
    }
}

/**
 * Tombol ikon chat: target sentuh 48dp, peran tombol, dan nama aksesibel
 * yang menyebut tindakannya (bukan glifnya) untuk pembaca layar.
 */
@Composable
private fun TombolIkonChat(
    icon: String,
    label: String,
    color: Color,
    size: androidx.compose.ui.unit.TextUnit = 15.sp,
    latar: Color = Color.Transparent,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(latar)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label) { onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.clearAndSetSemantics { }) {
            FaIcon(icon, size = size, color = color)
        }
    }
}

@Composable
fun AgroTechGScreen(tanamanSaya: List<TanamanSaya>, onBack: () -> Unit, onKePengaturan: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var konteksId by rememberSaveable { mutableStateOf(0L) } // 0 = Umum
    val konteksPetakTerpilih = tanamanSaya.firstOrNull { it.id == konteksId }
    var pesan by remember { mutableStateOf(store.loadChatAgroKonteks(konteksId)) }
    var chipAI by remember { mutableStateOf<List<String>>(emptyList()) }
    val tampilChip = remember { store.agroChipSaran() }
    var modeSuara by remember { mutableStateOf(false) }
    var keadaanSuara by remember { mutableStateOf("") }
    var masukan by remember { mutableStateOf("") }
    var gambarLampiran by remember { mutableStateOf<Bitmap?>(null) }
    val gambarPesan = remember { mutableStateMapOf<Long, Bitmap>() }
    var menunggu by remember { mutableStateOf(false) }
    var memprosesBahan by remember { mutableStateOf(false) }
    // Generasi hapus per konteks: callback latar yang mulai sebelum riwayat
    // dihapus tidak boleh menghidupkan lagi riwayat itu.
    val generasiHapus = remember { mutableStateMapOf<Long, Int>() }
    // Token kirim: hasil chip saran hanya dipakai bila belum ada kirim/pindah
    // konteks/hapus sesudahnya. Token suara: stop membatalkan bacaan jawaban
    // yang masih menunggu.
    var generasiKirim by remember { mutableStateOf(0) }
    var tokenSuara by remember { mutableStateOf(0) }
    var pertanyaanGagal by remember { mutableStateOf<String?>(null) }
    var gagalWaktuJawaban by remember { mutableStateOf(0L) }
    var cariInternet by remember { mutableStateOf(store.agroCariDefault()) }
    var hapusRiwayat by remember { mutableStateOf(false) }
    val apiKey = remember { store.agroApiKey() }
    val model = remember { store.agroModel() }
    val listState = rememberLazyListState()

    var cariDipakai by remember { mutableStateOf(false) }
    var jawabanBaruWaktu by remember { mutableStateOf(0L) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsPesanWaktu by remember { mutableStateOf<Long?>(null) }
    var ttsKalimat by remember { mutableStateOf<List<String>>(emptyList()) }
    var ttsIndeks by remember { mutableStateOf(0) }
    var ttsJeda by remember { mutableStateOf(false) }
    var ttsSiap by remember { mutableStateOf(false) }
    var ttsMesinGagal by remember { mutableStateOf(false) }
    var ttsBahasaIdTersedia by remember { mutableStateOf(true) }
    var ttsSesi by remember { mutableStateOf(0) }
    var ttsGalatDilaporkan by remember { mutableStateOf(false) }
    var bacaUntukModeSuara by remember { mutableStateOf(false) }
    fun selesaiBaca() {
        ttsPesanWaktu = null; ttsJeda = false; ttsIndeks = 0
        if (bacaUntukModeSuara) {
            bacaUntukModeSuara = false
            modeSuara = false; keadaanSuara = ""
        }
    }
    fun berhentiBaca() {
        ttsSesi++ // callback bacaan lama tidak lagi berlaku
        try { tts?.stop() } catch (e: Exception) { }
        selesaiBaca()
    }
    fun laporkanGalatBaca() {
        if (!ttsGalatDilaporkan) {
            ttsGalatDilaporkan = true
            Toast.makeText(context,
                "Bacaan suara terganggu di HP ini. Jawabannya tetap bisa dibaca di layar.",
                Toast.LENGTH_LONG).show()
        }
    }
    fun ucapKalimat(mesin: TextToSpeech?, indeks: Int) {
        val kalimat = ttsKalimat.getOrNull(indeks) ?: run { selesaiBaca(); return }
        ttsIndeks = indeks
        val hasil = try {
            mesin?.speak(kalimat, TextToSpeech.QUEUE_FLUSH, null, "agro-$ttsSesi-$indeks")
                ?: TextToSpeech.ERROR
        } catch (e: Exception) { TextToSpeech.ERROR }
        if (hasil == TextToSpeech.ERROR) {
            // Mesin menolak kalimat ini: jangan macet di "Sedang dibacakan".
            laporkanGalatBaca()
            ucapKalimat(mesin, indeks + 1)
        }
    }
    DisposableEffect(Unit) {
        var mesinRef: TextToSpeech? = null
        val mesin = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsSiap = true
                val hasilBahasa = try {
                    mesinRef?.setLanguage(Locale("id", "ID"))
                } catch (e: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
                if (hasilBahasa == TextToSpeech.LANG_MISSING_DATA ||
                    hasilBahasa == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsBahasaIdTersedia = false
                }
            } else {
                ttsMesinGagal = true
            }
        }
        mesinRef = mesin
        mesin.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            // Hanya callback sesi bacaan yang sedang berjalan yang berlaku;
            // callback bacaan lama (sudah distop/diganti) diabaikan.
            fun sesiBerlaku(utteranceId: String?): Boolean =
                utteranceId?.startsWith("agro-$ttsSesi-") == true &&
                    ttsPesanWaktu != null && !ttsJeda
            override fun onStart(utteranceId: String?) { }
            override fun onDone(utteranceId: String?) {
                Handler(Looper.getMainLooper()).post {
                    if (sesiBerlaku(utteranceId)) ucapKalimat(mesin, ttsIndeks + 1)
                }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                Handler(Looper.getMainLooper()).post {
                    if (sesiBerlaku(utteranceId)) {
                        laporkanGalatBaca()
                        ucapKalimat(mesin, ttsIndeks + 1)
                    }
                }
            }
            @Deprecated("deprecated") override fun onError(utteranceId: String?) {
                onError(utteranceId, TextToSpeech.ERROR)
            }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { }
        })
        tts = mesin
        onDispose { try { mesin.stop(); mesin.shutdown() } catch (e: Exception) { } }
    }

    LaunchedEffect(pesan.size, menunggu, memprosesBahan) {
        val tambahan = (if (menunggu) 1 else 0) + (if (memprosesBahan) 1 else 0)
        val totalItem = pesan.size + (if (pesan.isEmpty()) 1 else 0) + tambahan
        if (totalItem > 0) listState.animateScrollToItem(totalItem - 1)
    }

    fun simpan(list: List<PesanChat>) { pesan = list; store.simpanChatAgroKonteks(konteksId, list) }

    /**
     * Tambah pesan ke konteks asal pekerjaan dimulai, bukan konteks yang
     * sedang aktif saat pekerjaan latar selesai.
     */
    fun tambahPesan(konteksAsal: Long, baru: PesanChat) {
        if (konteksAsal == konteksId) simpan(pesan + baru)
        else store.simpanChatAgroKonteks(konteksAsal,
            store.loadChatAgroKonteks(konteksAsal) + baru)
    }

    /** Baca jawaban dengan suara. Mengembalikan false bila suara tidak bisa dipakai. */
    fun bacaPesan(p: PesanChat, dariModeSuara: Boolean = false): Boolean {
        val bahasaId = try {
            tts?.isLanguageAvailable(Locale("id", "ID"))
        } catch (e: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
        val pesanGalat = when {
            ttsMesinGagal -> "Mesin suara tidak tersedia di HP ini."
            !ttsSiap -> "Mesin suara sedang disiapkan. Coba lagi sebentar."
            !ttsBahasaIdTersedia || bahasaId == TextToSpeech.LANG_MISSING_DATA ||
                bahasaId == TextToSpeech.LANG_NOT_SUPPORTED ->
                "Suara bahasa Indonesia tidak tersedia di HP ini. Aktifkan data suara " +
                    "bahasa Indonesia di pengaturan Text-to-Speech, lalu coba lagi."
            else -> null
        }
        if (pesanGalat != null) {
            Toast.makeText(context, pesanGalat, Toast.LENGTH_LONG).show()
            return false
        }
        ttsSesi++
        ttsPesanWaktu = p.waktu
        ttsJeda = false
        ttsGalatDilaporkan = false
        bacaUntukModeSuara = dariModeSuara
        ttsKalimat = p.teks.replace("*", "").replace("#", "")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }.filter { it.isNotEmpty() }
            .flatMap { potongKalimatPanjang(it) }
        if (ttsKalimat.isEmpty()) { selesaiBaca(); return false }
        ucapKalimat(tts, 0)
        return true
    }

    /**
     * Chip saran otomatis: satu permintaan kecil sesudah jawaban (hormati
     * saklar). Selalu model Flash walau pengguna memilih Pro, dan hasilnya
     * hanya dipakai bila pertanyaan+konteks pemicunya masih yang terkini.
     */
    fun mintaChipAI(pertanyaan: String, jawaban: String, konteksAsal: Long, tokenKirim: Int) {
        if (!tampilChip || apiKey.isBlank()) return
        tanyaGemini(apiKey, MODEL_FLASH, false,
            "Buat tepat 3 pertanyaan lanjutan singkat (maksimal 8 kata) dalam bahasa Indonesia " +
                "yang mungkin ditanyakan pengguna berikutnya. Tulis satu pertanyaan per baris, " +
                "tanpa nomor, tanpa tanda kutip, tanpa penjelasan lain.",
            emptyList(),
            "Pertanyaan pengguna: $pertanyaan\nJawaban asisten: ${jawaban.take(1200)}",
            null) { hasil ->
            // Hasil basi (sudah kirim baru / pindah petak / hapus riwayat) diabaikan.
            if (tokenKirim != generasiKirim || konteksAsal != konteksId) return@tanyaGemini
            hasil.onSuccess { h ->
                val daftar = h.teks.lines()
                    .map { it.trim().trimStart('-', '•', ' ', '1', '2', '3', '.', ')').trim() }
                    .filter { it.length in 4..80 }
                    .take(3)
                if (daftar.isNotEmpty()) chipAI = daftar
            }
            // gagal: chip konteks petak tetap dipakai (chipAI tidak diubah)
        }
    }

    fun kirim(pertanyaanMentah: String, bacaJawaban: Boolean = false, ulangi: Boolean = false) {
        val pertanyaan = pertanyaanMentah.trim()
        if ((pertanyaan.isEmpty() && gambarLampiran == null) || menunggu) return
        // Coba lagi hanya mengirim ulang teksnya; lampiran/draf baru tidak ikut.
        val gambar = if (ulangi) null else gambarLampiran
        // Ikat pekerjaan ini ke konteks & keadaan saat kirim dimulai.
        val konteksAsal = konteksId
        val konteksTerpilihAsal = konteksPetakTerpilih
        val generasiHapusAsal = generasiHapus[konteksAsal] ?: 0
        val tokenSuaraAsal = tokenSuara
        generasiKirim++
        val tokenKirim = generasiKirim
        if (!ulangi) pertanyaanGagal = null
        val waktu = System.currentTimeMillis()
        if (gambar != null) gambarPesan[waktu] = gambar
        val riwayatSebelum = if (ulangi && pesan.lastOrNull()?.dariSaya == true &&
            pesan.last().teks == pertanyaan) pesan.dropLast(1) else pesan
        if (!ulangi) {
            simpan(pesan + PesanChat(true, pertanyaan.ifBlank { "(gambar terlampir)" },
                emptyList(), gambar != null, waktu, false))
        }
        if (!ulangi) { masukan = ""; gambarLampiran = null }
        chipAI = emptyList()
        val bahanAcuan = potonganBahanRelevan(store.loadBahanBelajar(), pertanyaan)
        fun bacakan(jawaban: PesanChat) {
            // Stop mode suara saat menunggu membatalkan bacaan jawaban ini.
            if (!bacaJawaban || tokenSuara != tokenSuaraAsal || !modeSuara) return
            keadaanSuara = "Membaca jawaban…"
            if (!bacaPesan(jawaban, dariModeSuara = true)) {
                modeSuara = false; keadaanSuara = ""
            }
        }
        if (apiKey.isBlank()) {
            var teksOffline = jawabanOffline(pertanyaan, tanamanSaya, konteksTerpilihAsal)
            if (gambar != null) {
                teksOffline += "\n\nFoto terlampir belum bisa dianalisis dalam mode offline. " +
                    "Isi API key Gemini di Pengaturan untuk analisis foto."
            }
            if (bahanAcuan.isNotBlank()) {
                teksOffline += "\n\nDari bahan belajarmu:\n" + bahanAcuan.take(900)
            }
            val jawaban = PesanChat(false, teksOffline,
                emptyList(), false, System.currentTimeMillis(), false)
            jawabanBaruWaktu = jawaban.waktu
            tambahPesan(konteksAsal, jawaban)
            bacakan(jawaban)
            return
        }
        menunggu = true
        if (bacaJawaban) keadaanSuara = "Berpikir…"
        // Foto + pertanyaan tertulis tetap bisa sekalian dicarikan di internet;
        // foto tanpa pertanyaan diberi catatan jujur di jawaban (lihat tanyaGemini).
        cariDipakai = cariInternet && pertanyaan.isNotBlank() && perluCariInternet(pertanyaan)
        val mintaCari = cariDipakai || (cariInternet && gambar != null && pertanyaan.isBlank())
        tanyaGemini(apiKey, model, mintaCari,
            instruksiSistem(tanamanSaya, konteksTerpilihAsal, bahanAcuan),
            riwayatSebelum, pertanyaan, gambar) { hasil ->
            menunggu = false
            if ((generasiHapus[konteksAsal] ?: 0) != generasiHapusAsal) {
                // Riwayat konteks asal dihapus selagi menunggu: jawaban tidak
                // boleh menghidupkannya lagi.
                if (bacaJawaban) { modeSuara = false; keadaanSuara = "" }
            } else {
                val jawaban = hasil.fold(
                    onSuccess = { PesanChat(false, it.teks, it.sumber, false, System.currentTimeMillis(), false) },
                    onFailure = { e ->
                        val sebab = if (e is GalatGemini) e.message else null
                        PesanChat(false,
                            "Maaf, gagal menghubungi Gemini. " +
                                (sebab ?: "Periksa koneksi internet dan API key, lalu coba lagi.") +
                                "\n\n" + jawabanOffline(pertanyaan, tanamanSaya, konteksTerpilihAsal),
                            emptyList(), false, System.currentTimeMillis(), false)
                    }
                )
                if (hasil.isSuccess) {
                    pertanyaanGagal = null
                } else if (pertanyaan.isNotBlank() && konteksAsal == konteksId) {
                    // Jalan coba lagi sederhana untuk pertanyaan tertulis.
                    pertanyaanGagal = pertanyaan
                    gagalWaktuJawaban = jawaban.waktu
                }
                if (konteksAsal == konteksId) jawabanBaruWaktu = jawaban.waktu
                tambahPesan(konteksAsal, jawaban)
                if (hasil.isSuccess && konteksAsal == konteksId) {
                    mintaChipAI(pertanyaan, jawaban.teks, konteksAsal, tokenKirim)
                }
                bacakan(jawaban)
            }
        }
    }

    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) gambarLampiran = bacaFotoKecil(context, uri, 1024)
    }
    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) gambarLampiran = bmp
    }
    // Unggah Bahan Belajar langsung dari chat: logika sama dengan Pengaturan.
    // Hasilnya masuk konteks saat unggah dimulai, bukan konteks aktif saat
    // selesai; placeholder "Membaca berkas…" hanya tampilan sementara dan
    // tidak masuk riwayat (jadi tidak terkirim ke Gemini).
    val unggahBahanChat = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val konteksAsal = konteksId
            val generasiHapusAsal = generasiHapus[konteksAsal] ?: 0
            when {
                memprosesBahan -> Toast.makeText(context,
                    "Berkas sebelumnya masih dibaca. Tunggu sampai selesai, lalu coba lagi.",
                    Toast.LENGTH_LONG).show()
                store.loadBahanBelajar().size >= 10 -> tambahPesan(konteksAsal, PesanChat(false,
                    "Bahan belajar sudah mencapai batas 10 berkas. Hapus bahan lama di Pengaturan, lalu coba lagi.",
                    emptyList(), false, System.currentTimeMillis(), false))
                else -> {
                    memprosesBahan = true
                    Thread {
                        val nama = namaBerkas(context, uri)
                        val hasil = try {
                            Result.success(ekstrakTeksBahan(context, uri, nama))
                        } catch (e: Exception) { Result.failure<String>(e) }
                        Handler(Looper.getMainLooper()).post {
                            memprosesBahan = false
                            val teksHasil = hasil.fold(
                                onSuccess = { teks ->
                                    // Batas 10 dicek ulang dengan daftar terbaru,
                                    // bukan daftar saat unggah dimulai.
                                    val daftarTerbaru = store.loadBahanBelajar()
                                    if (daftarTerbaru.size >= 10) {
                                        "Bahan \"$nama\" tidak disimpan karena bahan belajar " +
                                            "sudah mencapai batas 10 berkas. Hapus bahan lama " +
                                            "di Pengaturan, lalu unggah lagi."
                                    } else {
                                        store.saveBahanBelajar(daftarTerbaru + BahanBelajar(
                                            System.currentTimeMillis(), nama, teks,
                                            System.currentTimeMillis()))
                                        "Bahan \"$nama\" tersimpan (${teks.length} karakter terbaca) " +
                                            "dan siap jadi acuan. Tanya saja soal isinya, aku akan " +
                                            "mengambil potongan yang relevan dan menyebutkan sumbernya."
                                    }
                                },
                                onFailure = { e -> e.message ?: "Berkas tidak terbaca." })
                            // Riwayat konteks asal dihapus selagi membaca berkas:
                            // bahan tetap tersimpan, pesan hasil tidak menghidupkan riwayat.
                            if ((generasiHapus[konteksAsal] ?: 0) == generasiHapusAsal) {
                                tambahPesan(konteksAsal, PesanChat(false, teksHasil,
                                    emptyList(), false, System.currentTimeMillis(), false))
                            }
                        }
                    }.start()
                }
            }
        }
    }
    val suara = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { hasil ->
        if (hasil.resultCode == Activity.RESULT_OK) {
            val teks = hasil.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!teks.isNullOrBlank()) masukan = teks
        }
    }
    val suaraPenuh = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { hasil ->
        val teks = if (hasil.resultCode == Activity.RESULT_OK)
            hasil.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
        if (!teks.isNullOrBlank()) {
            keadaanSuara = "Berpikir…"
            kirim(teks, bacaJawaban = true)
        } else {
            modeSuara = false; keadaanSuara = ""
        }
    }
    fun mulaiModeSuara() {
        berhentiBaca() // jangan bicara menimpa pengenalan suara
        modeSuara = true; keadaanSuara = "Mendengar… ucapkan pertanyaanmu"
        try {
            suaraPenuh.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan pertanyaanmu")
            })
        } catch (e: Exception) {
            modeSuara = false; keadaanSuara = ""
            Toast.makeText(context, "Pengenalan suara tidak tersedia di HP ini.", Toast.LENGTH_SHORT).show()
        }
    }

    // Chip saran hidup dari data petak + pertanyaan umum
    val chipKonteks = remember(tanamanSaya, konteksId) {
        val daftar = mutableListOf<String>()
        val sumberPetak = konteksPetakTerpilih?.let { listOf(it) } ?: tanamanSaya
        sumberPetak.forEach { ts ->
            val t = TanamanDB.byId(ts.tanamanId)
            val berikut = t?.aplikasiBerikutnya(ts.hst())
            if (berikut != null && berikut.hst - ts.hst() in 0..7) {
                val hst = ts.hst()
                daftar.add(if (hst < 0)
                    "${ts.label} mulai dalam ${-hst} hari, persiapan pupuk pertamanya apa?"
                else "${ts.label} umur $hst HST, pupuk berikutnya apa?")
            }
        }
        daftar.addAll(listOf(
            "Harga cabai hari ini berapa?",
            "Cara mengatasi ulat grayak",
            "Kapan petakku dipupuk lagi?",
            "Tanda tanaman kekurangan nitrogen"
        ))
        daftar.take(6)
    }
    val chipSaran = if (chipAI.isNotEmpty()) chipAI else chipKonteks

    Column(Modifier.fillMaxSize().background(Latar).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TombolIkonChat(Fa.CHEV_L, "Kembali", Biru, size = 20.sp) { onBack() }
            Box(Modifier.size(48.dp).clip(CircleShape).background(HijauIkon)
                .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                FaIcon(Fa.LEAF, size = 20.sp, color = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("AgroTech-G", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                Text(if (apiKey.isBlank()) "Mode offline — isi API key di Pengaturan untuk cari internet"
                     else "Online · ${if (model.contains("pro")) "Gemini Pro" else "Gemini Flash"}" +
                          if (cariInternet) " · pencarian siaga" else "",
                    fontSize = 13.sp, color = TeksAbu)
            }
            if (pesan.isNotEmpty()) {
                TombolIkonChat(Fa.TRASH, "Hapus riwayat percakapan", TeksAbu, size = 17.sp) {
                    hapusRiwayat = true
                }
            }
        }

        // Pemilih konteks riwayat: Umum + tiap petak
        LazyRow(Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val pilihan = listOf(0L to "Umum") + tanamanSaya.map { it.id to it.label }
            items(pilihan.size) { ke ->
                val (idKonteks, labelKonteks) = pilihan[ke]
                val aktif = konteksId == idKonteks
                Box(Modifier.shadow(4.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                    .background(if (aktif) HijauIkon else Color.White)
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Konteks percakapan: $labelKonteks"
                        selected = aktif
                    }
                    .clickable(role = Role.Button,
                        onClickLabel = "Buka konteks $labelKonteks") {
                        if (!aktif && !menunggu) {
                            konteksId = idKonteks
                            pesan = store.loadChatAgroKonteks(idKonteks)
                            gambarPesan.clear(); chipAI = emptyList()
                            jawabanBaruWaktu = 0L
                            generasiKirim++ // hasil chip konteks lama jadi basi
                            pertanyaanGagal = null
                            berhentiBaca()
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center) {
                    Text(labelKonteks, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (aktif) Color.White else HijauGelap, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (apiKey.isBlank()) {
            Kartu(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("AgroTech-G belum terhubung ke internet", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Isi API key Gemini di Pengaturan supaya AgroTech-G bisa mencari di internet, merangkum jawaban, dan menganalisis foto tanaman. Sementara itu, pertanyaan dijawab dari data aplikasi.",
                        fontSize = 13.sp, color = TeksAbu)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onKePengaturan, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HijauIkon)) {
                        Text("Buka Pengaturan", fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
        // Padding bawah mengikuti tinggi overlay terukur, bukan angka tetap,
        // agar pesan terakhir selalu bisa digeser melewati chip/kolom ketik.
        var tinggiOverlay by remember { mutableStateOf(216.dp) }
        val densitas = LocalDensity.current
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp,
                bottom = tinggiOverlay + 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (pesan.isEmpty()) {
                item {
                    Kartu(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp)) {
                            Text("Halo! Aku AgroTech-G 🌿", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            Text("Tanya apa saja soal pertanian dan petakmu. Untuk data terkini aku cari di internet lalu kurangkum dengan sumbernya. Kamu juga bisa melampirkan foto tanaman bermasalah untuk kuanalisis.",
                                fontSize = 13.sp, color = TeksAbu, lineHeight = 19.sp)
                        }
                    }
                }
            }
            items(pesan.size) { i ->
                val p = pesan[i]
                val alphaMasuk = remember(p.waktu) { androidx.compose.animation.core.Animatable(0f) }
                val geserMasuk = remember(p.waktu) { androidx.compose.animation.core.Animatable(24f) }
                LaunchedEffect(p.waktu) {
                    launch { alphaMasuk.animateTo(1f, androidx.compose.animation.core.tween(200)) }
                    launch { geserMasuk.animateTo(0f, androidx.compose.animation.core.tween(200,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                }
                Row(Modifier.fillMaxWidth().graphicsLayer(
                    alpha = alphaMasuk.value, translationY = geserMasuk.value),
                    horizontalArrangement = if (p.dariSaya) Arrangement.End else Arrangement.Start) {
                    Column(
                        Modifier.fillMaxWidth(if (p.dariSaya) 0.88f else 0.97f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (p.dariSaya) HijauIkon else Color.White)
                            .padding(16.dp)
                    ) {
                        val bmp = gambarPesan[p.waktu]
                        if (bmp != null) {
                            Image(bmp.asImageBitmap(), contentDescription = "Gambar terlampir",
                                modifier = Modifier.fillMaxWidth().height(180.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.height(8.dp))
                        } else if (p.adaGambar) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FaIcon(Fa.IMAGE, size = 13.sp, color = if (p.dariSaya) Color.White else TeksAbu,
                                    modifier = Modifier.clearAndSetSemantics { })
                                Spacer(Modifier.width(6.dp))
                                Text("Gambar terlampir", fontSize = 13.sp,
                                    color = if (p.dariSaya) Color.White else TeksAbu)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        if (p.dariSaya) {
                            Text(p.teks, fontSize = 15.sp, color = Color.White, lineHeight = 20.sp)
                        } else {
                            if (p.waktu == jawabanBaruWaktu) {
                                var tampil by remember(p.waktu) { mutableStateOf(0) }
                                LaunchedEffect(p.waktu) {
                                    while (tampil < p.teks.length) {
                                        delay(10)
                                        tampil = minOf(p.teks.length, tampil + 4)
                                    }
                                }
                                TeksJawaban(p.teks.take(tampil))
                            } else TeksJawaban(p.teks)
                            if (p.sumber.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text("Sumber:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TeksAbu)
                                p.sumber.forEach { (judul, url) ->
                                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Buka sumber: $judul"
                                        }
                                        .clickable(role = Role.Button,
                                            onClickLabel = "Buka sumber: $judul") {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(url)))
                                            } catch (e: Exception) { }
                                        }
                                        .padding(vertical = 2.dp),
                                        contentAlignment = Alignment.CenterStart) {
                                        Text("• $judul", fontSize = 13.sp, color = Biru)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            if (ttsPesanWaktu == p.waktu) {
                                Text(if (ttsJeda) "Dijeda" else "Sedang dibacakan",
                                    fontSize = 12.sp, color = HijauIkon, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TombolIkonChat(
                                    icon = if (ttsPesanWaktu == p.waktu && !ttsJeda) Fa.PAUSE
                                        else if (ttsPesanWaktu == p.waktu) Fa.PLAY else Fa.VOLUME,
                                    label = if (ttsPesanWaktu == p.waktu && !ttsJeda) "Jeda bacaan"
                                        else if (ttsPesanWaktu == p.waktu) "Lanjutkan bacaan"
                                        else "Bacakan jawaban",
                                    color = if (ttsPesanWaktu == p.waktu) HijauIkon else TeksAbu
                                ) {
                                    when {
                                        ttsPesanWaktu == p.waktu && !ttsJeda -> {
                                            ttsJeda = true
                                            try { tts?.stop() } catch (e: Exception) { }
                                        }
                                        ttsPesanWaktu == p.waktu -> {
                                            ttsJeda = false
                                            ucapKalimat(tts, ttsIndeks)
                                        }
                                        else -> bacaPesan(p)
                                    }
                                }
                                if (ttsPesanWaktu == p.waktu) {
                                    TombolIkonChat(Fa.STOP, "Berhenti membaca", Merah) {
                                        berhentiBaca()
                                    }
                                }
                                TombolIkonChat(Fa.BOOKMARK,
                                    if (p.tersimpan) "Hapus jawaban dari tersimpan"
                                    else "Simpan jawaban",
                                    if (p.tersimpan) HijauIkon else TeksAbu) {
                                    simpan(pesan.mapIndexed { j, m ->
                                        if (j == i) m.copy(tersimpan = !m.tersimpan) else m
                                    })
                                }
                                TombolIkonChat(Fa.SHARE, "Bagikan jawaban", TeksAbu) {
                                    val isi = p.teks + if (p.sumber.isNotEmpty())
                                        "\n\nSumber:\n" + p.sumber.joinToString("\n") { "- ${it.first}: ${it.second}" }
                                        else ""
                                    try {
                                        context.startActivity(Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, isi)
                                            }, "Bagikan jawaban AgroTech-G"))
                                    } catch (e: Exception) { }
                                }
                                val sebutJadwal = listOf("pupuk", "jadwal", "pemupukan", "kocor", "tabur")
                                    .any { p.teks.lowercase().contains(it) }
                                if (sebutJadwal) {
                                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(50))
                                        .background(HijauPastel)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Jadwalkan pengingat dari jawaban ini"
                                        }
                                        .clickable(role = Role.Button,
                                            onClickLabel = "Jadwalkan pengingat") {
                                            val judul = "Pengingat dari AgroTech-G"
                                            val isi = p.teks.replace("*", "").replace("#", "")
                                                .replace(Regex("\\s+"), " ").trim().take(180)
                                            fun pasang(tanggal: java.time.LocalDate) {
                                                val hasil = PengingatPupuk.jadwalkanSekaliHasil(
                                                    context, tanggal, judul, isi)
                                                val pesanToast = when (hasil) {
                                                    PengingatPupuk.HasilJadwalSekali.TERPASANG ->
                                                        "Pengingat dijadwalkan untuk " +
                                                            tanggal.format(fmtTanggal) + "."
                                                    PengingatPupuk.HasilJadwalSekali.SUDAH_ADA ->
                                                        "Pengingat yang sama sudah dijadwalkan."
                                                    PengingatPupuk.HasilJadwalSekali.IZIN_DITOLAK ->
                                                        "Izin notifikasi belum diberikan. Aktifkan izin notifikasi lalu coba lagi."
                                                    PengingatPupuk.HasilJadwalSekali.GAGAL ->
                                                        "Gagal memasang pengingat. Coba lagi."
                                                }
                                                Toast.makeText(context, pesanToast,
                                                    Toast.LENGTH_LONG).show()
                                            }
                                            // Selalu konfirmasi tanggal (terdeteksi jadi nilai awal).
                                            val awal = deteksiTanggalJawaban(
                                                p.teks, konteksPetakTerpilih ?: tanamanSaya.firstOrNull())
                                                ?: java.time.LocalDate.now()
                                            android.app.DatePickerDialog(context,
                                                { _, th, bl, tg ->
                                                    pasang(java.time.LocalDate.of(th, bl + 1, tg))
                                                }, awal.year, awal.monthValue - 1, awal.dayOfMonth
                                            ).apply {
                                                setTitle("Konfirmasi tanggal pengingat")
                                                datePicker.minDate = System.currentTimeMillis() - 1000
                                            }.show()
                                        }
                                        .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            FaIcon(Fa.CALENDAR, size = 13.sp, color = HijauIkon)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Jadwalkan", fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold, color = HijauGelap)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (menunggu) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val transisi = androidx.compose.animation.core.rememberInfiniteTransition(label = "titik")
                        repeat(3) { ke ->
                            val naik by transisi.animateFloat(
                                initialValue = 0f, targetValue = -6f,
                                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                                    animation = androidx.compose.animation.core.tween(360,
                                        delayMillis = ke * 120,
                                        easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
                                label = "titik$ke")
                            Box(Modifier.size(8.dp).graphicsLayer(translationY = naik)
                                .clip(CircleShape).background(HijauIkon))
                            Spacer(Modifier.width(4.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (cariDipakai) "AgroTech-G sedang mencari dan merangkum…"
                             else "AgroTech-G sedang berpikir…",
                            fontSize = 13.sp, color = TeksAbu,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            }
            if (memprosesBahan) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp),
                            color = HijauIkon, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(TEKS_MEMBACA_BAHAN, fontSize = 13.sp, color = TeksAbu,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .onSizeChanged { val baru = with(densitas) { it.height.toDp() }; if (kotlin.math.abs((baru - tinggiOverlay).value) > 1f) tinggiOverlay = baru }) {
        if (modeSuara) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(HijauIkon)
                        .clearAndSetSemantics { },
                        contentAlignment = Alignment.Center) {
                        FaIcon(Fa.MIC, size = 22.sp, color = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Mode suara", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                        Text(keadaanSuara.ifBlank { "Siap mendengar" }, fontSize = 13.sp, color = TeksAbu,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    TombolIkonChat(Fa.STOP, "Berhenti mode suara", Merah,
                        size = 16.sp, latar = Color(0xFFFDE8E8)) {
                        // Stop saat menunggu juga membatalkan bacaan jawaban
                        // yang belum mulai (token suara diganti).
                        tokenSuara++
                        modeSuara = false; keadaanSuara = ""
                        berhentiBaca()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (pertanyaanGagal != null && !menunggu) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                shape = RoundedCornerShape(20.dp), color = Color.White, shadowElevation = 10.dp) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Pertanyaan terakhir gagal terkirim.", fontSize = 13.sp,
                        color = TeksGelap, modifier = Modifier.weight(1f)
                            .semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = {
                        val q = pertanyaanGagal
                        if (q != null) {
                            pertanyaanGagal = null
                            // Buang pesan kegagalan lama agar tidak menumpuk.
                            simpan(pesan.filter { it.waktu != gagalWaktuJawaban })
                            kirim(q, ulangi = true)
                        }
                    }, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HijauIkon)) {
                        Text("Coba lagi", fontSize = 13.sp)
                    }
                    TombolIkonChat(Fa.XMARK, "Abaikan pertanyaan yang gagal", TeksAbu,
                        size = 15.sp) { pertanyaanGagal = null }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (tampilChip) {
        Box {
        LazyRow(Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 18.dp, end = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chipSaran.size) { ke ->
                val saran = chipSaran[ke]
                AnimasiMasuk(ke * 40) {
                    Box(Modifier.shadow(6.dp, RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50)).background(Color.White)
                        .heightIn(min = 48.dp)
                        .tekanSkala { if (!menunggu) kirim(saran) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center) {
                        Text(saran, fontSize = 13.sp, color = HijauGelap, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.CenterEnd).width(48.dp).height(40.dp)
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(Color.Transparent, Latar))))
        }
        Spacer(Modifier.height(8.dp))
        }

        if (gambarLampiran != null) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                shape = RoundedCornerShape(20.dp), color = Color.White, shadowElevation = 10.dp) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(gambarLampiran!!.asImageBitmap(), contentDescription = "Pratinjau lampiran",
                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Gambar siap dikirim", fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, color = TeksGelap)
                        Text(when {
                            cariInternet && masukan.isBlank() ->
                                "Ketuk tombol kirim untuk menganalisis foto ini. Pencarian " +
                                    "internet butuh pertanyaan tertulis, jadi tanpa pertanyaan " +
                                    "foto dianalisis tanpa pencarian."
                            cariInternet ->
                                "Ketuk tombol kirim untuk menganalisis foto ini. Bila pertanyaanmu " +
                                    "butuh data terkini, sekalian dicarikan di internet."
                            else -> "Ketuk tombol kirim untuk menganalisis foto ini."
                        }, fontSize = 13.sp, color = TeksAbu)
                    }
                    TombolIkonChat(Fa.XMARK, "Hapus gambar terlampir", Merah,
                        size = 17.sp, latar = Color(0xFFFDE8E8)) { gambarLampiran = null }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.shadow(6.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                .background(if (cariInternet) HijauIkon else Color.White)
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Cari di internet"
                    stateDescription = if (cariInternet) "Aktif" else "Nonaktif"
                }
                .clickable(role = Role.Switch,
                    onClickLabel = if (cariInternet) "Matikan pencarian internet"
                        else "Nyalakan pencarian internet") { cariInternet = !cariInternet }
                .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clearAndSetSemantics { }) {
                    FaIcon(Fa.GLOBE, size = 12.sp, color = if (cariInternet) Color.White else TeksAbu)
                }
                Spacer(Modifier.width(6.dp))
                Text("Cari di internet", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (cariInternet) Color.White else TeksAbu)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.shadow(6.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                .background(if (modeSuara) HijauIkon else Color.White)
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Mulai mode suara"
                    stateDescription = if (modeSuara) "Aktif" else "Nonaktif"
                }
                .clickable(role = Role.Button, onClickLabel = "Mulai mode suara") {
                    if (!menunggu) mulaiModeSuara()
                }
                .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clearAndSetSemantics { }) {
                    FaIcon(Fa.MIC, size = 14.sp, color = if (modeSuara) Color.White else HijauIkon)
                }
                Spacer(Modifier.width(6.dp))
                Text("Mode suara", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (modeSuara) Color.White else HijauGelap)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            var menuLampiran by remember { mutableStateOf(false) }
            Box {
                TombolIkonChat(Fa.PAPERCLIP, "Lampirkan foto atau Bahan Belajar",
                    HijauIkon, size = 19.sp) { menuLampiran = true }
                DropdownMenu(expanded = menuLampiran, onDismissRequest = { menuLampiran = false }) {
                    DropdownMenuItem(
                        text = { Text("Pilih dari galeri") },
                        leadingIcon = { FaIcon(Fa.IMAGE, size = 16.sp, color = HijauIkon) },
                        onClick = { menuLampiran = false; galeri.launch("image/*") })
                    DropdownMenuItem(
                        text = { Text("Foto dengan kamera") },
                        leadingIcon = { FaIcon(Fa.CAMERA, size = 16.sp, color = HijauIkon) },
                        onClick = { menuLampiran = false; kamera.launch(null) })
                    DropdownMenuItem(
                        text = { Text(if (memprosesBahan) "Membaca berkas bahan…"
                            else "Unggah Bahan Belajar") },
                        leadingIcon = { FaIcon(Fa.NOTE, size = 16.sp, color = HijauIkon) },
                        enabled = !memprosesBahan,
                        onClick = { menuLampiran = false; unggahBahanChat.launch(arrayOf(
                            "application/pdf", "text/plain",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document")) })
                }
            }
            TombolIkonChat(Fa.MIC, "Ucapkan pertanyaan", HijauIkon, size = 19.sp) {
                try {
                    suara.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan pertanyaanmu")
                    })
                } catch (e: Exception) {
                    Toast.makeText(context, "Pengenalan suara tidak tersedia di HP ini.",
                        Toast.LENGTH_SHORT).show()
                }
            }
            OutlinedTextField(
                value = masukan, onValueChange = { masukan = it },
                placeholder = { Text("Tanya AgroTech-G…", fontSize = 15.sp) },
                modifier = Modifier.weight(1f).shadow(8.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    focusedBorderColor = HijauIkon, unfocusedBorderColor = Garis),
                maxLines = 4
            )
            Spacer(Modifier.width(8.dp))
            val skalaKirim by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (masukan.isNotBlank() || gambarLampiran != null) 1.1f else 1f,
                animationSpec = androidx.compose.animation.core.tween(180), label = "kirim")
            Box(Modifier.size(48.dp).graphicsLayer(scaleX = skalaKirim, scaleY = skalaKirim)
                .shadow(8.dp, CircleShape).clip(CircleShape)
                .background(if (menunggu) TeksAbu else HijauIkon)
                .clickable(enabled = !menunggu, role = Role.Button,
                    onClickLabel = "Kirim pertanyaan") { kirim(masukan) }
                .semantics {
                    contentDescription = if (menunggu) "Mengirim, tunggu sebentar"
                        else "Kirim pertanyaan"
                },
                contentAlignment = Alignment.Center) {
                Box(Modifier.clearAndSetSemantics { }) {
                    FaIcon(Fa.PAPER_PLANE, size = 18.sp, color = Color.White)
                }
            }
        }
        } // overlay bawah transparan
        }
    }

    if (hapusRiwayat) {
        DialogHapus("Hapus Riwayat Percakapan?",
            if (konteksId == 0L) "Percakapan konteks Umum akan dihapus dari HP ini. Riwayat petak lain tetap tersimpan."
            else "Percakapan petak ini akan dihapus dari HP ini. Riwayat konteks lain tetap tersimpan.",
            onBatal = { hapusRiwayat = false },
            onHapus = {
                generasiHapus[konteksId] = (generasiHapus[konteksId] ?: 0) + 1
                generasiKirim++
                simpan(emptyList()); gambarPesan.clear(); chipAI = emptyList()
                pertanyaanGagal = null; jawabanBaruWaktu = 0L
                berhentiBaca()
                hapusRiwayat = false
            })
    }
}
