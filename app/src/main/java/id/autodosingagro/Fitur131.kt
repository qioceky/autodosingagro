package id.autodosingagro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Handler
import android.os.Looper
import id.autodosingagro.data.BahanBelajar
import id.autodosingagro.data.LocaleID
import id.autodosingagro.data.LogTumbuh
import id.autodosingagro.data.MAKS_FOTO_PER_PETAK
import id.autodosingagro.data.Store
import id.autodosingagro.data.fmtID
import id.autodosingagro.data.Tanaman
import id.autodosingagro.data.TanamanSaya
import id.autodosingagro.data.Transaksi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

/* ---------- Deteksi tanggal dari jawaban AgroTech-G (tombol Jadwalkan) ---------- */

private val BULAN_ID = mapOf(
    "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "jun" to 6,
    "jul" to 7, "agu" to 8, "sep" to 9, "okt" to 10, "nov" to 11, "des" to 12
)

/**
 * Cari tanggal dari teks jawaban: "27 Des 2026", "dalam 5 hari", "besok",
 * "hari ini", atau "umur 30 HST" (dihitung dari petak konteks / petak pertama).
 * Mengembalikan null bila tidak ada tanggal yang masuk akal (>= hari ini).
 */
fun deteksiTanggalJawaban(teks: String, petak: TanamanSaya?): LocalDate? {
    val t = teks.lowercase()
    val hariIni = LocalDate.now()
    // Tanggal eksplisit: ambil yang pertama yang belum lewat (bukan sekadar
    // kemunculan pertama, yang bisa jadi tanggal lampau yang disebut sekilas).
    for (m in Regex("""(\d{1,2})\s+(jan|feb|mar|apr|mei|jun|jul|agu|sep|okt|nov|des)[a-z]*\s+(\d{4})""")
        .findAll(t)) {
        val tgl = try {
            LocalDate.of(m.groupValues[3].toInt(), BULAN_ID[m.groupValues[2]]!!,
                m.groupValues[1].toInt())
        } catch (e: Exception) { null }
        if (tgl != null && !tgl.isBefore(hariIni)) return tgl
    }
    Regex("""dalam\s+(\d{1,3})\s+hari""").find(t)?.let {
        return hariIni.plusDays(it.groupValues[1].toLong())
    }
    if (petak != null) {
        // HST yang terkait pupuk/jadwal, bukan kemunculan pertama: jawaban
        // sering menyebut umur saat ini dulu ("umur 20 HST, pupuk susulan
        // pada 35 HST"). Skor dari kata kunci di sekitar tiap angka HST.
        val kataKait = listOf("pupuk", "pemupukan", "jadwal", "kocor", "tabur",
            "dosis", "aplikasi", "susulan", "dasar", "berikutnya", "lagi")
        data class Kandidat(val tanggal: LocalDate, val skor: Int, val posisi: Int)
        val kandidat = Regex("""(\d{1,3})\s*hst""").findAll(t).mapNotNull { m ->
            val tgl = petak.tanggalTanam.plusDays(m.groupValues[1].toLong())
            if (tgl.isBefore(hariIni)) null else {
                val sekitar = t.substring(maxOf(0, m.range.first - 70),
                    minOf(t.length, m.range.last + 70))
                Kandidat(tgl, kataKait.count { sekitar.contains(it) }, m.range.first)
            }
        }.toList()
        if (kandidat.isNotEmpty()) {
            val terbaik = kandidat.maxWithOrNull(
                compareBy<Kandidat> { it.skor }.thenBy { it.posisi })
            // Tanpa kaitan kata kunci sama sekali dan ada beberapa angka:
            // ambil penyebutan terakhir (biasanya target, bukan umur kini).
            return if (terbaik != null && terbaik.skor > 0) terbaik.tanggal
                   else kandidat.last().tanggal
        }
    }
    if (t.contains("besok")) return hariIni.plusDays(1)
    if (t.contains("hari ini")) return hariIni
    return null
}

/* ---------- Foto petak: simpan + baca berkas lokal ---------- */

/**
 * Simpan foto petak sebagai JPEG. Null bila gagal (termasuk compress
 * mengembalikan false, berkas parsial dihapus) atau foto petak ini sudah
 * mencapai MAKS_FOTO_PER_PETAK — UI sebaiknya menampilkan pesan batas itu.
 */
fun simpanBitmapPetak(context: Context, petakId: Long, bmp: Bitmap): String? {
    var out: File? = null
    return try {
        if (Store(context).loadFotoPetak().count { it.tanamanSayaId == petakId } >=
            MAKS_FOTO_PER_PETAK) return null
        val dir = File(context.filesDir, "foto_petak").apply { mkdirs() }
        out = File(dir, "petak_${petakId}_${System.currentTimeMillis()}_" +
            "${(System.nanoTime() % 100000).toInt()}.jpg")
        val ok = FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (!ok || out.length() == 0L) { out.delete(); null } else out.absolutePath
    } catch (e: Exception) {
        runCatching { out?.delete() }; null
    } catch (e: OutOfMemoryError) {
        runCatching { out?.delete() }; null
    }
}

fun bacaBitmapFile(path: String, maksSisi: Int = 512): Bitmap? = try {
    val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, batas)
    var sampel = 1
    while (maxOf(batas.outWidth, batas.outHeight) / (sampel * 2) >= maksSisi) sampel *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sampel })
} catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }

/* ---------- Ekspor laporan petak PDF ---------- */

/** Laporan petak sederhana multi-halaman (PdfDocument bawaan Android). */
fun buatPdfPetak(
    ts: TanamanSaya, t: Tanaman, logs: List<LogTumbuh>, transaksi: List<Transaksi>
): ByteArray {
    val doc = PdfDocument()
    val lebar = 595; val tinggi = 842; val margin = 48f
    val catJudul = Paint().apply { textSize = 20f; isFakeBoldText = true; color = 0xFF14532D.toInt() }
    val catSub = Paint().apply { textSize = 12f; color = 0xFF5B7186.toInt() }
    val catBab = Paint().apply { textSize = 14f; isFakeBoldText = true; color = 0xFF12263A.toInt() }
    val catIsi = Paint().apply { textSize = 12f; color = 0xFF12263A.toInt() }
    var nomorHalaman = 1
    var halaman = doc.startPage(PdfDocument.PageInfo.Builder(lebar, tinggi, nomorHalaman).create())
    var canvas = halaman.canvas
    var y = margin + 20f

    fun halamanBaru() {
        doc.finishPage(halaman); nomorHalaman++
        halaman = doc.startPage(PdfDocument.PageInfo.Builder(lebar, tinggi, nomorHalaman).create())
        canvas = halaman.canvas; y = margin + 12f
    }
    fun tulis(teks: String, cat: Paint, jarakSesudah: Float = 6f) {
        val maksLebar = lebar - margin * 2
        teks.split("\n").forEach { barisMentah ->
            var sisa = barisMentah
            if (sisa.isBlank()) { y += cat.textSize * 0.7f; return@forEach }
            while (sisa.isNotEmpty()) {
                var potong = sisa.length
                while (potong > 1 && cat.measureText(sisa.substring(0, potong)) > maksLebar) {
                    val spasi = sisa.lastIndexOf(' ', potong - 1)
                    potong = if (spasi > 0) spasi else potong - 1
                }
                if (y > tinggi - margin) halamanBaru()
                canvas.drawText(sisa.substring(0, potong).trim(), margin, y, cat)
                y += cat.textSize + 5f
                sisa = sisa.substring(potong).trim()
            }
        }
        y += jarakSesudah
    }

    val hst = ts.hst()
    tulis("Laporan Petak: ${ts.label}", catJudul, 2f)
    tulis("Auto Dosing Agro Technology — dibuat ${LocalDate.now().format(fmtTanggal)}", catSub, 14f)

    tulis("Identitas Petak", catBab, 4f)
    tulis("Tanaman: ${t.nama}" + if (t.latin.isNotBlank()) " (${t.latin})" else "", catIsi, 2f)
    tulis("Tanggal tanam: ${ts.tanggalTanam.format(fmtTanggal)}" +
        if (hst < 0) " (rencana, mulai dalam ${-hst} hari)" else " (umur $hst HST)", catIsi, 2f)
    tulis("Fase saat ini: " + if (hst < 0) "Belum tanam"
        else (t.fasePada(hst)?.nama ?: "Menjelang / lewat panen"), catIsi, 2f)
    if (ts.luasM2 > 0) tulis("Luas petak: ${ts.luasM2.fmtID(2)} m2", catIsi, 2f)
    if (ts.jumlahTanaman > 0) tulis("Jumlah tanaman: ${String.format(LocaleID, "%,d", ts.jumlahTanaman)}", catIsi, 2f)
    tulis("Perkiraan panen: umur ${t.panenMin}-${t.panenMax} HST", catIsi, 12f)

    tulis("Jadwal Pemupukan", catBab, 4f)
    t.jadwal.forEach { app ->
        val tanggal = ts.tanggalTanam.plusDays(app.hst.toLong())
        tulis("- ${app.label} (${app.hst} HST, ${tanggal.format(fmtTanggal)}): " +
            app.pupuk.joinToString(", ") { p -> "${p.nama} ${p.kgPerHa.fmtID(0)} kg/ha" } +
            if (app.catatan.isNotBlank()) ". ${app.catatan}" else "", catIsi, 2f)
    }
    tulis("", catIsi, 8f)

    tulis("Catatan Pertumbuhan", catBab, 4f)
    val logPetak = logs.filter { it.tanamanSayaId == ts.id }.sortedBy { it.tanggal }
    if (logPetak.isEmpty()) tulis("Belum ada catatan pertumbuhan.", catIsi, 2f)
    else logPetak.forEach { l ->
        tulis("- ${l.tanggal.format(fmtTanggal)}: tinggi ${l.tinggiCm.fmtID(1)} cm, ${l.jumlahDaun} daun, " +
            "kondisi ${l.kondisi}" + if (l.catatan.isNotBlank()) ". ${l.catatan}" else "", catIsi, 2f)
    }
    tulis("", catIsi, 8f)

    tulis("Ringkasan Usaha Tani", catBab, 4f)
    val trPetak = transaksi.filter { it.tanamanSayaId == ts.id }.sortedBy { it.tanggal }
    val totalBiaya = trPetak.filter { it.jenis == "Biaya" }.sumOf { it.nominal }
    val totalPanen = trPetak.filter { it.jenis == "Panen" }.sumOf { it.nominal }
    val totalKg = trPetak.filter { it.jenis == "Panen" }.sumOf { it.hasilKg }
    tulis("Total biaya: ${formatRp(totalBiaya)}", catIsi, 2f)
    tulis("Total hasil panen: ${formatRp(totalPanen)}" +
        if (totalKg > 0) " (${totalKg.fmtID(1)} kg)" else "", catIsi, 2f)
    tulis("Selisih (panen - biaya): ${formatRp(totalPanen - totalBiaya)}", catIsi, 6f)
    if (trPetak.isEmpty()) tulis("Belum ada transaksi usaha tani untuk petak ini.", catIsi, 2f)
    else trPetak.forEach { tr ->
        tulis("- ${tr.tanggal.format(fmtTanggal)} [${tr.jenis}] ${tr.keterangan}: ${formatRp(tr.nominal)}" +
            if (tr.hasilKg > 0) " (${tr.hasilKg.fmtID(1)} kg)" else "", catIsi, 2f)
    }

    doc.finishPage(halaman)
    val baos = ByteArrayOutputStream()
    doc.writeTo(baos); doc.close()
    return baos.toByteArray()
}

/** Nama berkas PDF laporan yang aman + terbatas panjangnya (untuk EXTRA_TITLE). */
fun namaBerkasPdfPetak(ts: TanamanSaya): String {
    val bersih = ts.label.replace(Regex("[^A-Za-z0-9 _-]"), " ")
        .replace(Regex("\\s+"), " ").trim().take(50).trim()
    return "Laporan Petak " + (bersih.ifBlank { "Tanaman" }) + ".pdf"
}

/**
 * Buat + tulis PDF laporan petak di thread latar (mode "wt" agar berkas
 * tujuan yang sudah ada terpotong bersih, bukan sisa isi lama).
 * [selesai] dipanggil di main thread dengan true bila berhasil.
 */
fun simpanPdfPetakLatar(
    context: Context, uri: Uri, ts: TanamanSaya, t: Tanaman,
    logs: List<LogTumbuh>, transaksi: List<Transaksi>, selesai: (Boolean) -> Unit
) {
    val appContext = context.applicationContext
    Thread {
        val ok = try {
            val bytes = buatPdfPetak(ts, t, logs, transaksi)
            appContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
        } catch (e: Exception) { false } catch (e: OutOfMemoryError) { false }
        Handler(Looper.getMainLooper()).post { selesai(ok) }
    }.start()
}

/* ---------- Bahan belajar: ekstrak teks PDF / TXT / DOCX ---------- */

fun namaBerkas(context: Context, uri: Uri): String {
    var nama: String? = null
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) nama = c.getString(idx)
        }
    } catch (e: Exception) { }
    if (nama.isNullOrBlank())
        nama = uri.lastPathSegment?.substringAfterLast('/')
    // Batasi panjang + buang pemisah path / karakter kontrol dari nama tampil.
    val bersih = (nama ?: "Bahan belajar")
        .replace(Regex("[\\u0000-\\u001F/\\\\]"), " ").trim()
    return bersih.take(120).ifBlank { "Bahan belajar" }
}

/** Batas ukuran berkas bahan belajar: 15 MB, dicek sebelum + selama membaca. */
const val MAKS_BAHAN_BYTES = 15 * 1024 * 1024
private const val MAKS_INFLATE_DOCX = 32 * 1024 * 1024
private const val MAKS_INFLATE_PDF_TOTAL = 16 * 1024 * 1024

/** Baca stream berbatas: berhenti + lempar pesan jujur begitu melewati [maks]. */
private fun bacaBerbatas(input: InputStream, maks: Int, pesanLewat: String): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        if (out.size() + n > maks) throw Exception(pesanLewat)
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/**
 * Ekstrak teks bahan belajar tanpa library tambahan.
 * Mengembalikan teks, atau melempar Exception dengan pesan jujur untuk pengguna.
 * Ukuran dicek dari metadata sebelum membaca, lalu dibaca streaming berbatas
 * 15 MB; hasil dekompresi DOCX/PDF juga dibatasi (anti zip bomb).
 */
fun ekstrakTeksBahan(context: Context, uri: Uri, nama: String): String {
    try {
        // Cek ukuran dari metadata dulu, sebelum satu byte pun dibaca.
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && c.moveToFirst() && !c.isNull(idx) &&
                        c.getLong(idx) > MAKS_BAHAN_BYTES)
                        throw Exception("Berkas terlalu besar (maksimal 15 MB).")
                }
        } catch (e: Exception) {
            if (e.message?.contains("terlalu besar") == true) throw e
            // metadata tidak tersedia: batas streaming di bawah tetap menjaga
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use {
            bacaBerbatas(it, MAKS_BAHAN_BYTES, "Berkas terlalu besar (maksimal 15 MB).")
        } ?: throw Exception("Berkas tidak bisa dibaca.")
        val ext = nama.substringAfterLast('.', "").lowercase()
        val teks = when {
            ext == "txt" || ext == "md" -> decodeTeks(bytes)
            ext == "docx" -> ekstrakDocx(bytes)
            ext == "pdf" -> ekstrakPdf(bytes)
            else -> throw Exception("Format tidak didukung. Pakai berkas PDF, TXT, atau DOCX.")
        }.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
        if (teks.length < 20) {
            throw Exception(
                if (ext == "pdf") "PDF ini tampaknya pindaian gambar, teks tidak terbaca."
                else "Teks di berkas ini tidak terbaca atau kosong.")
        }
        return teks.take(200_000)
    } catch (e: OutOfMemoryError) {
        throw Exception("Berkas terlalu besar untuk dibaca di HP ini. " +
            "Coba berkas yang lebih kecil (maksimal 15 MB).")
    }
}

/** TXT: UTF-8 (BOM dibuang) atau UTF-16LE/BE (BOM / pola byte NUL). */
private fun decodeTeks(bytes: ByteArray): String {
    if (bytes.size >= 2) {
        val b0 = bytes[0].toInt() and 0xFF; val b1 = bytes[1].toInt() and 0xFF
        if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        if (bytes.size >= 3 && b0 == 0xEF && b1 == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF)
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    // Tanpa BOM: UTF-16 teks Latin punya NUL di hampir semua byte ganjil (LE)
    // atau genap (BE).
    val contoh = minOf(bytes.size, 1024)
    if (contoh >= 100) {
        var nulGanjil = 0; var nulGenap = 0; var pasangan = 0
        var i = 0
        while (i + 1 < contoh) {
            if (bytes[i] == 0.toByte()) nulGenap++
            if (bytes[i + 1] == 0.toByte()) nulGanjil++
            pasangan++; i += 2
        }
        if (pasangan > 0 && nulGanjil > pasangan * 8 / 10 && nulGenap < pasangan / 10)
            return String(bytes, Charsets.UTF_16LE)
        if (pasangan > 0 && nulGenap > pasangan * 8 / 10 && nulGanjil < pasangan / 10)
            return String(bytes, Charsets.UTF_16BE)
    }
    return String(bytes, Charsets.UTF_8)
}

private fun ekstrakDocx(bytes: ByteArray): String {
  try {
    ZipInputStream(bytes.inputStream()).use { zip ->
        var totalInflate = 0
        var jumlahEntri = 0
        var entri = zip.nextEntry
        while (entri != null) {
            if (++jumlahEntri > 2000)
                throw Exception("Berkas DOCX tidak terbaca (isi dokumen tidak wajar).")
            // Semua entri dibaca berbatas agar total hasil dekompresi
            // (termasuk yang dilewati) tidak bisa meledak (zip bomb).
            val sisa = MAKS_INFLATE_DOCX - totalInflate
            val isi = try {
                bacaBerbatas(zip, sisa,
                    "Berkas DOCX terlalu besar sesudah dibuka. Coba berkas yang lebih kecil.")
            } catch (e: Exception) {
                if (e.message?.contains("terlalu besar") == true) throw e
                ByteArray(0)
            }
            totalInflate += isi.size
            if (entri.name == "word/document.xml") {
                var xml = String(isi, Charsets.UTF_8)
                xml = xml.replace("</w:p>", "\n").replace("<w:tab/>", " ")
                    .replace(Regex("<[^>]+>"), "")
                return unescapeXml(xml)
            }
            entri = zip.nextEntry
        }
    }
    throw Exception("Berkas DOCX tidak terbaca (isi dokumen tidak ditemukan).")
  } catch (e: Exception) {
    // Pesan kita sendiri diteruskan; error zip teknis diganti pesan jujur.
    if (e.message?.startsWith("Berkas DOCX") == true) throw e
    throw Exception("Berkas DOCX tidak terbaca atau rusak.")
  }
}

private fun unescapeXml(s: String): String = s
    .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
    .replace("&apos;", "'").replace("&amp;", "&")

/**
 * Parser PDF sederhana: ambil stream konten (termasuk FlateDecode via
 * Inflater), lalu kumpulkan string pada operator Tj / TJ / ' / ".
 * PDF pindaian gambar tidak menghasilkan teks — ditangani pemanggil.
 */
private fun ekstrakPdf(bytes: ByteArray): String {
    val mentah = String(bytes, Charsets.ISO_8859_1)
    // PDF terenkripsi / dilindungi kata sandi: jujur, jangan pura-pura pindaian.
    if (Regex("""/Encrypt\\s+(\\d+\\s+\\d+\\s+R|<<)""").containsMatchIn(mentah))
        throw Exception("PDF ini terenkripsi atau dilindungi kata sandi, " +
            "teksnya tidak bisa dibaca. Simpan ulang tanpa kata sandi, lalu coba lagi.")
    val hasil = StringBuilder()
    var totalInflate = 0
    var cari = 0
    while (true) {
        val awal = mentah.indexOf("stream", cari)
        if (awal < 0) break
        var mulai = awal + 6
        if (mulai < mentah.length && mentah[mulai] == '\r') mulai++
        if (mulai < mentah.length && mentah[mulai] == '\n') mulai++
        val akhir = mentah.indexOf("endstream", mulai)
        if (akhir < 0) break
        cari = akhir + 9
        val kamus = mentah.substring(maxOf(0, awal - 400), awal)
        val dataStream = bytes.copyOfRange(mulai, akhir)
        val konten: String = if (kamus.contains("FlateDecode")) {
            val sisa = MAKS_INFLATE_PDF_TOTAL - totalInflate
            if (sisa <= 0) break
            val terbuka = cobaInflate(dataStream, minOf(4_000_000, sisa)) ?: continue
            totalInflate += terbuka.length
            terbuka
        } else String(dataStream, Charsets.ISO_8859_1)
        if (!konten.contains("Tj") && !konten.contains("TJ")) continue
        hasil.append(ambilStringPdf(konten)).append("\n")
        if (hasil.length > 220_000) break
    }
    return hasil.toString()
}

private fun cobaInflate(data: ByteArray, maks: Int): String? {
    for (nowrap in listOf(false, true)) {
        try {
            val inflater = Inflater(nowrap)
            inflater.setInput(data)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var membengkak = false
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0) break
                if (out.size() + n > maks) { membengkak = true; break }
                out.write(buf, 0, n)
            }
            inflater.end()
            if (membengkak) return null // stream membengkak: lewati
            if (out.size() > 0) return String(out.toByteArray(), Charsets.ISO_8859_1)
        } catch (e: Exception) { }
    }
    return null
}

private fun ambilStringPdf(konten: String): String {
    val sb = StringBuilder()
    var i = 0
    while (i < konten.length) {
        when (konten[i]) {
            '(' -> {
                val (isi, lanjut) = bacaStringLiteralPdf(konten, i)
                // hanya ambil bila diikuti operator tampil teks / dalam array TJ
                val sesudah = konten.substring(lanjut, minOf(konten.length, lanjut + 12))
                if (sesudah.contains("Tj") || sesudah.contains("TJ") ||
                    sesudah.trimStart().startsWith("'") || sesudah.trimStart().startsWith("\"") ||
                    sesudah.trimStart().startsWith("-") || sesudah.trimStart().startsWith("]")) {
                    sb.append(isi)
                    if (sesudah.contains("Tj")) sb.append(" ")
                }
                i = lanjut
            }
            '<' -> {
                if (i + 1 < konten.length && konten[i + 1] != '<') {
                    val tutup = konten.indexOf('>', i)
                    if (tutup > i) {
                        val hex = konten.substring(i + 1, tutup).replace(Regex("\\s"), "")
                        val sesudah = konten.substring(tutup + 1, minOf(konten.length, tutup + 13))
                        if (hex.length >= 2 && hex.all { it in "0123456789abcdefABCDEF" } &&
                            (sesudah.contains("Tj") || sesudah.contains("TJ"))) {
                            sb.append(decodeHexPdf(hex)).append(" ")
                        }
                        i = tutup + 1
                    } else i++
                } else i++
            }
            else -> i++
        }
    }
    return sb.toString()
}

private fun bacaStringLiteralPdf(s: String, mulai: Int): Pair<String, Int> {
    val sb = StringBuilder()
    var i = mulai + 1; var dalam = 1
    while (i < s.length && dalam > 0) {
        val c = s[i]
        when {
            c == '\\' && i + 1 < s.length -> {
                val n = s[i + 1]
                when {
                    n == 'n' -> { sb.append('\n'); i += 2 }
                    n == 'r' || n == 't' -> { sb.append(' '); i += 2 }
                    n == '(' || n == ')' || n == '\\' -> { sb.append(n); i += 2 }
                    n in '0'..'7' -> {
                        var oktal = ""; var j = i + 1
                        while (j < s.length && j < i + 4 && s[j] in '0'..'7') { oktal += s[j]; j++ }
                        sb.append( oktal.toIntOrNull(8)?.toChar() ?: ' '); i = j
                    }
                    else -> { sb.append(n); i += 2 }
                }
            }
            c == '(' -> { dalam++; sb.append(c); i++ }
            c == ')' -> { dalam--; if (dalam > 0) sb.append(c); i++ }
            else -> { sb.append(c); i++ }
        }
    }
    return sb.toString() to i
}

private fun decodeHexPdf(hex: String): String {
    val genap = if (hex.length % 2 == 1) hex + "0" else hex
    val byteArr = ByteArray(genap.length / 2) {
        genap.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }
    // UTF-16BE bila diawali BOM FE FF, selain itu Latin-1
    return if (byteArr.size >= 2 && byteArr[0] == 0xFE.toByte() && byteArr[1] == 0xFF.toByte())
        String(byteArr, 2, byteArr.size - 2, Charsets.UTF_16BE)
    else String(byteArr, Charsets.ISO_8859_1)
}

/**
 * Ambil potongan bahan belajar yang relevan dengan pertanyaan (skor kata
 * kunci per potongan ±600 karakter). Hasil menyertakan nama sumbernya.
 * Kata kunci pendek pertanian (NPK, KCl, pH, EC, HST) ikut cocok dengan
 * batas kata; penghitungan memakai indexOf atas satu salinan huruf kecil
 * per bahan dan total pindaian dibatasi agar tidak memblokir UI lama.
 */
fun potonganBahanRelevan(bahan: List<BahanBelajar>, pertanyaan: String): String {
    if (bahan.isEmpty() || pertanyaan.isBlank()) return ""
    val berhenti = setOf("yang", "dan", "atau", "untuk", "dengan", "dari", "pada",
        "adalah", "bagaimana", "berapa", "kapan", "apakah", "saya", "aku", "kamu",
        "ini", "itu", "tidak", "bisa", "cara", "tolong", "jelaskan", "apa", "ada",
        "juga", "akan", "sudah", "belum", "agar", "saat", "bila", "jika", "maka")
    val kataPendek = setOf("npk", "kcl", "ph", "ec", "hst", "urea", "sp36", "kno3", "mkp", "za")
    val kata = pertanyaan.lowercase().split(Regex("[^a-z0-9]+"))
        .filter { (it.length >= 4 || it in kataPendek) && it !in berhenti }
        .distinct().take(12)
    if (kata.isEmpty()) return ""

    fun hitung(teksRendah: String, awal: Int, akhir: Int, kunci: String): Int {
        var jumlah = 0
        var i = teksRendah.indexOf(kunci, awal)
        while (i >= 0 && i + kunci.length <= akhir) {
            // Kata pendek wajib berdiri sendiri agar "ph" tidak cocok di tengah kata.
            if (kunci.length > 3 ||
                ((i == 0 || !teksRendah[i - 1].isLetterOrDigit()) &&
                 (i + kunci.length >= teksRendah.length ||
                  !teksRendah[i + kunci.length].isLetterOrDigit()))) jumlah++
            i = teksRendah.indexOf(kunci, i + kunci.length)
        }
        return jumlah
    }

    data class Potongan(val sumber: String, val teks: String, val skor: Int)
    val semua = mutableListOf<Potongan>()
    var totalPindai = 0
    for (b in bahan) {
        if (totalPindai >= 1_000_000) break
        val rendah = b.teks.lowercase()
        totalPindai += rendah.length
        var i = 0
        while (i < rendah.length) {
            val akhir = minOf(rendah.length, i + 600)
            var skor = 0
            for (k in kata) skor += hitung(rendah, i, akhir, k)
            if (skor > 0)
                semua.add(Potongan(b.nama, b.teks.substring(i, akhir).trim(), skor))
            i += 500
        }
    }
    val terpilih = semua.sortedByDescending { it.skor }.take(3)
    if (terpilih.isEmpty()) return ""
    return terpilih.joinToString("\n\n") { "[Sumber: ${it.sumber}]\n${it.teks}" }
        .take(4000)
}
