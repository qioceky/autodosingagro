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
            sb.append(", pemupukan berikutnya umur ${app.hst} HST (${app.label}: " +
                app.pupuk.joinToString(", ") { p -> "${p.nama} ${p.kgPerHa} kg/ha" } + ")")
        }
        if (ts.jumlahTanaman > 0) sb.append(", ${ts.jumlahTanaman} tanaman")
        if (ts.luasM2 > 0) sb.append(", luas ${ts.luasM2} m2")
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
        "Percakapan ini khusus membahas petak \"${konteks.label}\"; utamakan petak itu dalam jawabanmu. "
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
                sb.append("pemupukan berikutnya ${berikut.label} pada umur ${berikut.hst} HST" +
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
        sb.append("Saya sedang mode offline (belum ada API key / tidak ada internet), jadi saya hanya bisa menjawab dari data aplikasi: " +
            "jadwal pupuk petakmu, data 13 tanaman, serta hama dan penyakit. Coba tanya misalnya \"kapan petak saya dipupuk lagi?\" " +
            "Untuk jawaban dari internet, isi API key Gemini di Pengaturan.")
    } else {
        sb.append("\n\n(Catatan: jawaban dari data aplikasi — mode offline.)")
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
    if (conn.responseCode !in 200..299) return emptyList()
    val html = conn.inputStream.bufferedReader().readText()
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
            riwayat.takeLast(10).forEach { p ->
                contents.put(JSONObject().apply {
                    put("role", if (p.dariSaya) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", p.teks)))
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
            }
            parts.put(JSONObject().put("text", teksPertanyaan))
            contents.put(JSONObject().apply { put("role", "user"); put("parts", parts) })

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
                        kode == 429 -> "Kuota API key Gemini habis / terlalu sering bertanya. Tunggu sebentar (kuota gratis reset harian) lalu coba lagi."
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
        if (galat is GalatGemini && galat.kode == 404 && model != "gemini-3.5-flash-lite") {
            hasil = cobaSekali("gemini-3.5-flash-lite")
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
    fun ucapKalimat(mesin: TextToSpeech?, indeks: Int) {
        val kalimat = ttsKalimat.getOrNull(indeks) ?: run {
            ttsPesanWaktu = null; ttsJeda = false; return
        }
        ttsIndeks = indeks
        try {
            mesin?.speak(kalimat, TextToSpeech.QUEUE_FLUSH, null, "agro-kalimat-$indeks")
        } catch (e: Exception) { }
    }
    DisposableEffect(Unit) {
        var mesinRef: TextToSpeech? = null
        val mesin = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                try { mesinRef?.language = Locale("id", "ID") } catch (e: Exception) { }
            }
        }
        mesinRef = mesin
        mesin.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { }
            override fun onDone(utteranceId: String?) {
                Handler(Looper.getMainLooper()).post {
                    if (ttsPesanWaktu != null && !ttsJeda) ucapKalimat(mesin, ttsIndeks + 1)
                }
            }
            @Deprecated("deprecated") override fun onError(utteranceId: String?) { }
        })
        tts = mesin
        onDispose { try { mesin.stop(); mesin.shutdown() } catch (e: Exception) { } }
    }

    LaunchedEffect(pesan.size, menunggu) {
        if (pesan.isNotEmpty()) listState.animateScrollToItem(pesan.size - 1 + if (menunggu) 1 else 0)
    }

    fun simpan(list: List<PesanChat>) { pesan = list; store.simpanChatAgroKonteks(konteksId, list) }

    fun bacaPesan(p: PesanChat) {
        ttsPesanWaktu = p.waktu
        ttsJeda = false
        ttsKalimat = p.teks.replace("*", "").replace("#", "")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }.filter { it.isNotEmpty() }
        ucapKalimat(tts, 0)
    }

    /** Chip saran otomatis: satu permintaan kecil sesudah jawaban (hormati saklar). */
    fun mintaChipAI(pertanyaan: String, jawaban: String) {
        if (!tampilChip || apiKey.isBlank()) return
        tanyaGemini(apiKey, model, false,
            "Buat tepat 3 pertanyaan lanjutan singkat (maksimal 8 kata) dalam bahasa Indonesia " +
                "yang mungkin ditanyakan pengguna berikutnya. Tulis satu pertanyaan per baris, " +
                "tanpa nomor, tanpa tanda kutip, tanpa penjelasan lain.",
            emptyList(),
            "Pertanyaan pengguna: $pertanyaan\nJawaban asisten: ${jawaban.take(1200)}",
            null) { hasil ->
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

    fun kirim(pertanyaanMentah: String, bacaJawaban: Boolean = false) {
        val pertanyaan = pertanyaanMentah.trim()
        if ((pertanyaan.isEmpty() && gambarLampiran == null) || menunggu) return
        val gambar = gambarLampiran
        val waktu = System.currentTimeMillis()
        if (gambar != null) gambarPesan[waktu] = gambar
        val riwayatSebelum = pesan
        simpan(pesan + PesanChat(true, pertanyaan.ifBlank { "(gambar terlampir)" },
            emptyList(), gambar != null, waktu, false))
        masukan = ""; gambarLampiran = null; chipAI = emptyList()
        val bahanAcuan = potonganBahanRelevan(store.loadBahanBelajar(), pertanyaan)
        if (apiKey.isBlank()) {
            var teksOffline = jawabanOffline(pertanyaan, tanamanSaya, konteksPetakTerpilih)
            if (bahanAcuan.isNotBlank()) {
                teksOffline += "\n\nDari bahan belajarmu:\n" + bahanAcuan.take(900)
            }
            val jawaban = PesanChat(false, teksOffline,
                emptyList(), false, System.currentTimeMillis(), false)
            jawabanBaruWaktu = jawaban.waktu
            simpan(pesan + jawaban)
            if (bacaJawaban) { keadaanSuara = "Membaca jawaban…"; bacaPesan(jawaban) }
            return
        }
        menunggu = true
        if (bacaJawaban) keadaanSuara = "Berpikir…"
        cariDipakai = cariInternet && gambar == null && perluCariInternet(pertanyaan)
        tanyaGemini(apiKey, model, cariDipakai,
            instruksiSistem(tanamanSaya, konteksPetakTerpilih, bahanAcuan),
            riwayatSebelum, pertanyaan, gambar) { hasil ->
            menunggu = false
            val jawaban = hasil.fold(
                onSuccess = { PesanChat(false, it.teks, it.sumber, false, System.currentTimeMillis(), false) },
                onFailure = { e ->
                    PesanChat(false,
                        "Maaf, gagal menghubungi Gemini. Periksa koneksi internet dan API key, lalu coba lagi.\n\n" +
                            jawabanOffline(pertanyaan, tanamanSaya, konteksPetakTerpilih),
                        emptyList(), false, System.currentTimeMillis(), false)
                }
            )
            jawabanBaruWaktu = jawaban.waktu
            simpan(pesan + jawaban)
            if (hasil.isSuccess) mintaChipAI(pertanyaan, jawaban.teks)
            if (bacaJawaban) { keadaanSuara = "Membaca jawaban…"; bacaPesan(jawaban) }
        }
    }

    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) gambarLampiran = bacaFotoKecil(context, uri, 1024)
    }
    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) gambarLampiran = bmp
    }
    // Unggah bahan pelajaran langsung dari chat: logika sama dengan Pengaturan.
    val unggahBahanChat = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val daftar = store.loadBahanBelajar()
            if (daftar.size >= 10) {
                simpan(pesan + PesanChat(false,
                    "Bahan belajar sudah mencapai batas 10 berkas. Hapus bahan lama di Pengaturan, lalu coba lagi.",
                    emptyList(), false, System.currentTimeMillis(), false))
            } else {
                simpan(pesan + PesanChat(false, "Membaca berkas bahan pelajaran…",
                    emptyList(), false, System.currentTimeMillis(), false))
                Thread {
                    val nama = namaBerkas(context, uri)
                    val hasil = try {
                        Result.success(ekstrakTeksBahan(context, uri, nama))
                    } catch (e: Exception) { Result.failure<String>(e) }
                    Handler(Looper.getMainLooper()).post {
                        val teksHasil = hasil.fold(
                            onSuccess = { teks ->
                                store.saveBahanBelajar(daftar + BahanBelajar(
                                    System.currentTimeMillis(), nama, teks,
                                    System.currentTimeMillis()))
                                "Bahan \"$nama\" tersimpan (${teks.length} karakter terbaca) " +
                                    "dan siap jadi acuan. Tanya saja soal isinya, aku akan " +
                                    "mengambil potongan yang relevan dan menyebutkan sumbernya."
                            },
                            onFailure = { e -> e.message ?: "Berkas tidak terbaca." })
                        simpan(pesan + PesanChat(false, teksHasil,
                            emptyList(), false, System.currentTimeMillis(), false))
                    }
                }.start()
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
                daftar.add("${ts.label} umur ${ts.hst()} HST, pupuk berikutnya apa?")
            }
        }
        daftar.addAll(listOf(
            "Harga cabai hari ini berapa?",
            "Cara mengatasi ulat grayak",
            "Kapan petak saya dipupuk lagi?",
            "Tanda tanaman kekurangan nitrogen"
        ))
        daftar.take(6)
    }
    val chipSaran = if (chipAI.isNotEmpty()) chipAI else chipKonteks

    Column(Modifier.fillMaxSize().background(Latar).navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FaIcon(Fa.CHEV_L, size = 20.sp, color = Biru,
                modifier = Modifier.clickable { onBack() }.padding(end = 12.dp))
            Box(Modifier.size(48.dp).clip(CircleShape).background(HijauIkon), contentAlignment = Alignment.Center) {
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
                FaIcon(Fa.TRASH, size = 17.sp, color = TeksAbu,
                    modifier = Modifier.clickable { hapusRiwayat = true }.padding(6.dp))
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
                    .clickable {
                        if (!aktif && !menunggu) {
                            konteksId = idKonteks
                            pesan = store.loadChatAgroKonteks(idKonteks)
                            gambarPesan.clear(); chipAI = emptyList()
                            jawabanBaruWaktu = 0L
                            try { tts?.stop() } catch (e: Exception) { }
                            ttsPesanWaktu = null; ttsJeda = false
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp)) {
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
                    Text("Isi API key Gemini di Pengaturan supaya AgroTech-G bisa mencari di internet, merangkum jawaban, dan menganalisa foto tanaman. Sementara itu, pertanyaan dijawab dari data aplikasi.",
                        fontSize = 13.sp, color = TeksAbu)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onKePengaturan, shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HijauIkon)) {
                        Text("Buka Pengaturan", fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp,
                bottom = if (modeSuara) 320.dp else if (gambarLampiran != null) 310.dp else 216.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (pesan.isEmpty()) {
                item {
                    Kartu(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp)) {
                            Text("Halo! Aku AgroTech-G 🌿", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            Text("Tanya apa saja soal pertanian dan petakmu. Untuk data terkini aku cari di internet lalu kurangkum dengan sumbernya. Kamu juga bisa melampirkan foto tanaman bermasalah untuk kuanalisa.",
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
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.height(8.dp))
                        } else if (p.adaGambar) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FaIcon(Fa.IMAGE, size = 13.sp, color = if (p.dariSaya) Color.White else TeksAbu)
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
                                    Text("• $judul", fontSize = 13.sp, color = Biru,
                                        modifier = Modifier.clickable {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(url)))
                                            } catch (e: Exception) { }
                                        }.padding(vertical = 2.dp))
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
                                FaIcon(
                                    if (ttsPesanWaktu == p.waktu && !ttsJeda) Fa.PAUSE
                                    else if (ttsPesanWaktu == p.waktu) Fa.PLAY else Fa.VOLUME,
                                    size = 15.sp,
                                    color = if (ttsPesanWaktu == p.waktu) HijauIkon else TeksAbu,
                                    modifier = Modifier.clickable {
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
                                    }.size(48.dp).padding(13.dp))
                                if (ttsPesanWaktu == p.waktu) {
                                    FaIcon(Fa.STOP, size = 15.sp, color = Merah,
                                        modifier = Modifier.clickable {
                                            try { tts?.stop() } catch (e: Exception) { }
                                            ttsPesanWaktu = null; ttsJeda = false; ttsIndeks = 0
                                        }.size(48.dp).padding(13.dp))
                                }
                                FaIcon(Fa.BOOKMARK, size = 15.sp,
                                    color = if (p.tersimpan) HijauIkon else TeksAbu,
                                    modifier = Modifier.clickable {
                                        simpan(pesan.mapIndexed { j, m ->
                                            if (j == i) m.copy(tersimpan = !m.tersimpan) else m
                                        })
                                    }.size(48.dp).padding(13.dp))
                                FaIcon(Fa.SHARE, size = 15.sp, color = TeksAbu,
                                    modifier = Modifier.clickable {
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
                                    }.size(48.dp).padding(13.dp))
                                val sebutJadwal = listOf("pupuk", "jadwal", "pemupukan", "kocor", "tabur")
                                    .any { p.teks.lowercase().contains(it) }
                                if (sebutJadwal) {
                                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(50))
                                        .background(HijauPastel)
                                        .clickable {
                                            val judul = "Pengingat dari AgroTech-G"
                                            val isi = p.teks.replace("*", "").replace("#", "")
                                                .replace(Regex("\\s+"), " ").trim().take(180)
                                            fun pasang(tanggal: java.time.LocalDate) {
                                                val ok = PengingatPupuk.jadwalkanSekali(
                                                    context, tanggal, judul, isi)
                                                Toast.makeText(context,
                                                    if (ok) "Pengingat dijadwalkan untuk " +
                                                        tanggal.format(fmtTanggal) + "."
                                                    else "Gagal memasang pengingat. Coba lagi.",
                                                    Toast.LENGTH_LONG).show()
                                            }
                                            val terdeteksi = deteksiTanggalJawaban(
                                                p.teks, konteksPetakTerpilih ?: tanamanSaya.firstOrNull())
                                            if (terdeteksi != null) pasang(terdeteksi)
                                            else {
                                                val kini = java.time.LocalDate.now()
                                                android.app.DatePickerDialog(context,
                                                    { _, th, bl, tg ->
                                                        pasang(java.time.LocalDate.of(th, bl + 1, tg))
                                                    }, kini.year, kini.monthValue - 1, kini.dayOfMonth
                                                ).apply {
                                                    setTitle("Pilih tanggal pengingat")
                                                    datePicker.minDate = System.currentTimeMillis() - 1000
                                                }.show()
                                            }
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
                            fontSize = 13.sp, color = TeksAbu)
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
        if (modeSuara) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 10.dp) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(HijauIkon),
                        contentAlignment = Alignment.Center) {
                        FaIcon(Fa.MIC, size = 22.sp, color = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Mode suara", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TeksGelap)
                        Text(keadaanSuara.ifBlank { "Siap mendengar" }, fontSize = 13.sp, color = TeksAbu)
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFDE8E8))
                        .clickable {
                            modeSuara = false; keadaanSuara = ""
                            try { tts?.stop() } catch (e: Exception) { }
                            ttsPesanWaktu = null; ttsJeda = false
                        }, contentAlignment = Alignment.Center) {
                        FaIcon(Fa.STOP, size = 16.sp, color = Merah)
                    }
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
                        .tekanSkala { if (!menunggu) kirim(saran) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)) {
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
                        Text("Ketuk tombol kirim untuk menganalisa foto ini.",
                            fontSize = 13.sp, color = TeksAbu)
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFDE8E8))
                        .clickable { gambarLampiran = null },
                        contentAlignment = Alignment.Center) {
                        FaIcon(Fa.XMARK, size = 17.sp, color = Merah)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.shadow(6.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                .background(if (cariInternet) HijauIkon else Color.White)
                .clickable { cariInternet = !cariInternet }
                .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FaIcon(Fa.GLOBE, size = 12.sp, color = if (cariInternet) Color.White else TeksAbu)
                Spacer(Modifier.width(6.dp))
                Text("Cari di internet", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (cariInternet) Color.White else TeksAbu)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.shadow(6.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                .background(if (modeSuara) HijauIkon else Color.White)
                .clickable { if (!menunggu) mulaiModeSuara() }
                .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FaIcon(Fa.MIC, size = 14.sp, color = if (modeSuara) Color.White else HijauIkon)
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
                FaIcon(Fa.PAPERCLIP, size = 19.sp, color = HijauIkon,
                    modifier = Modifier.size(48.dp).clickable { menuLampiran = true }.padding(12.dp))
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
                        text = { Text("Unggah bahan pelajaran") },
                        leadingIcon = { FaIcon(Fa.NOTE, size = 16.sp, color = HijauIkon) },
                        onClick = { menuLampiran = false; unggahBahanChat.launch(arrayOf(
                            "application/pdf", "text/plain",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document")) })
                }
            }
            FaIcon(Fa.MIC, size = 19.sp, color = HijauIkon,
                modifier = Modifier.clickable {
                    try {
                        suara.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan pertanyaanmu")
                        })
                    } catch (e: Exception) { }
                }.padding(8.dp))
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
                .clickable(enabled = !menunggu) { kirim(masukan) },
                contentAlignment = Alignment.Center) {
                FaIcon(Fa.PAPER_PLANE, size = 18.sp, color = Color.White)
            }
        }
        } // overlay bawah transparan
        }
    }

    if (hapusRiwayat) {
        DialogHapus("Hapus Riwayat Chat?",
            if (konteksId == 0L) "Percakapan konteks Umum akan dihapus dari HP ini. Riwayat petak lain tetap tersimpan."
            else "Percakapan petak ini akan dihapus dari HP ini. Riwayat konteks lain tetap tersimpan.",
            onBatal = { hapusRiwayat = false },
            onHapus = { simpan(emptyList()); gambarPesan.clear(); hapusRiwayat = false })
    }
}
