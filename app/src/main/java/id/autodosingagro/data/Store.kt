package id.autodosingagro.data

import android.content.Context
import id.autodosingagro.R
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class TanamanSaya(
    val id: Long,
    val label: String,          // nama petak, mis. "Cabai Petak 1"
    val tanamanId: String,
    val tanggalTanam: LocalDate,
    val luasM2: Double,
    val jumlahTanaman: Int
) {
    fun hst(pada: LocalDate = LocalDate.now()): Int =
        (pada.toEpochDay() - tanggalTanam.toEpochDay()).toInt()
}

data class LogTumbuh(
    val id: Long,
    val tanamanSayaId: Long,
    val tanggal: LocalDate,
    val tinggiCm: Double,
    val jumlahDaun: Int,
    val kondisi: String,        // Sehat / Daun Menguning / Layu / Terserang Hama / Lainnya
    val catatan: String
)

data class Transaksi(
    val id: Long,
    val tanamanSayaId: Long,
    val tanggal: LocalDate,
    val jenis: String,          // "Biaya" / "Panen"
    val keterangan: String,
    val nominal: Long,          // Rupiah
    val hasilKg: Double         // khusus Panen, 0 bila Biaya
)

data class AktivitasItem(val teks: String, val centang: Boolean = false)

/** Foto berkala satu petak; berkasnya di filesDir, metadata di sini. */
data class FotoPetak(val id: Long, val tanamanSayaId: Long, val path: String, val waktu: Long)

/** Batas foto berkala per petak; yang tertua dibuang (berkasnya ikut dihapus). */
const val MAKS_FOTO_PER_PETAK = 100

/** Pengingat sekali-jalan dari tombol Jadwalkan AgroTech-G (persisten, dipasang ulang sesudah boot). */
data class PengingatSekali(
    val code: Int,
    val tanggal: LocalDate,
    val judul: String,
    val isi: String
)

/** Bahan belajar unggahan pengguna (teks hasil ekstrak, dibatasi ukurannya). */
data class BahanBelajar(val id: Long, val nama: String, val teks: String, val waktu: Long)

/** Satu pesan chat AgroTech-G. sumber = daftar (judul, url) hasil pencarian. */
data class PesanChat(
    val dariSaya: Boolean,
    val teks: String,
    val sumber: List<Pair<String, String>>,
    val adaGambar: Boolean,
    val waktu: Long,
    val tersimpan: Boolean
)

class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("autodosing", Context.MODE_PRIVATE)

    /* Getter aman: tipe prefs yang rusak (mis. String tersimpan sebagai Int)
       tidak boleh membuat aplikasi crash; kembalikan nilai bawaan. */
    private fun rawString(kunci: String): String? =
        runCatching { prefs.getString(kunci, null) }.getOrNull()
    private fun rawBoolean(kunci: String, bawaan: Boolean): Boolean =
        runCatching { prefs.getBoolean(kunci, bawaan) }.getOrDefault(bawaan)
    private fun rawInt(kunci: String, bawaan: Int): Int =
        runCatching { prefs.getInt(kunci, bawaan) }.getOrDefault(bawaan)
    private fun rawStringSet(kunci: String): Set<String> =
        runCatching { prefs.getStringSet(kunci, emptySet()) }.getOrNull() ?: emptySet()

    /**
     * JSON level atas gagal di-parse: simpan raw apa adanya ke
     * "<kunci>_cadangan_rusak" sebelum kunci aslinya tertimpa data baru,
     * agar data lama masih bisa diselamatkan manual. Cadangan lama yang
     * sama tidak ditimpa berulang.
     */
    private fun cadangkanRusak(kunci: String, raw: String?) {
        if (raw.isNullOrBlank()) return
        runCatching {
            val kunciCadangan = kunci + "_cadangan_rusak"
            if (rawString(kunciCadangan) != raw)
                prefs.edit().putString(kunciCadangan, raw).apply()
        }
    }

    fun loadTanamanSaya(): List<TanamanSaya> {
        val raw = rawString("tanaman_saya") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                TanamanSaya(
                    id = o.getLong("id"),
                    label = o.getString("label"),
                    tanamanId = o.getString("tanamanId"),
                    tanggalTanam = LocalDate.parse(o.getString("tanggalTanam")),
                    luasM2 = o.optDouble("luasM2", 0.0),
                    jumlahTanaman = o.optInt("jumlahTanaman", 0)
                )
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("tanaman_saya", raw); emptyList() }
    }

    fun saveTanamanSaya(list: List<TanamanSaya>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id); put("label", t.label); put("tanamanId", t.tanamanId)
                put("tanggalTanam", t.tanggalTanam.toString())
                put("luasM2", t.luasM2); put("jumlahTanaman", t.jumlahTanaman)
            })
        }
        prefs.edit().putString("tanaman_saya", arr.toString()).apply()
    }

    fun loadLog(): List<LogTumbuh> {
        val raw = rawString("log_tumbuh") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                LogTumbuh(
                    id = o.getLong("id"),
                    tanamanSayaId = o.getLong("tanamanSayaId"),
                    tanggal = LocalDate.parse(o.getString("tanggal")),
                    tinggiCm = o.optDouble("tinggiCm", 0.0),
                    jumlahDaun = o.optInt("jumlahDaun", 0),
                    kondisi = o.optString("kondisi", "Sehat"),
                    catatan = o.optString("catatan", "")
                )
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("log_tumbuh", raw); emptyList() }
    }

    fun saveLog(list: List<LogTumbuh>) {
        val arr = JSONArray()
        list.forEach { l ->
            arr.put(JSONObject().apply {
                put("id", l.id); put("tanamanSayaId", l.tanamanSayaId)
                put("tanggal", l.tanggal.toString()); put("tinggiCm", l.tinggiCm)
                put("jumlahDaun", l.jumlahDaun); put("kondisi", l.kondisi); put("catatan", l.catatan)
            })
        }
        prefs.edit().putString("log_tumbuh", arr.toString()).apply()
    }

    fun loadTransaksi(): List<Transaksi> {
        val raw = rawString("transaksi") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                Transaksi(
                    id = o.getLong("id"),
                    tanamanSayaId = o.getLong("tanamanSayaId"),
                    tanggal = LocalDate.parse(o.getString("tanggal")),
                    jenis = o.optString("jenis", "Biaya"),
                    keterangan = o.optString("keterangan", ""),
                    nominal = o.optLong("nominal", 0),
                    hasilKg = o.optDouble("hasilKg", 0.0)
                )
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("transaksi", raw); emptyList() }
    }

    fun saveTransaksi(list: List<Transaksi>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id); put("tanamanSayaId", t.tanamanSayaId)
                put("tanggal", t.tanggal.toString()); put("jenis", t.jenis)
                put("keterangan", t.keterangan); put("nominal", t.nominal); put("hasilKg", t.hasilKg)
            })
        }
        prefs.edit().putString("transaksi", arr.toString()).apply()
    }

    fun loadKustom(): List<Tanaman> {
        val raw = rawString("tanaman_kustom") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                val faseArr = o.getJSONArray("fase")
                val fase = (0 until faseArr.length()).map { j ->
                    val f = faseArr.getJSONObject(j)
                    Fase(f.getString("nama"), f.getInt("mulai"), f.getInt("selesai"),
                        f.optString("ciri", ""), f.optString("perawatan", ""))
                }
                val jadArr = o.getJSONArray("jadwal")
                val jadwal = (0 until jadArr.length()).map { j ->
                    val a = jadArr.getJSONObject(j)
                    val pArr = a.getJSONArray("pupuk")
                    val pupuk = (0 until pArr.length()).map { k ->
                        val pp = pArr.getJSONObject(k)
                        Pupuk(pp.getString("nama"), pp.getDouble("kg"))
                    }
                    AplikasiPupuk(a.getString("label"), a.getInt("hst"), pupuk, a.optString("catatan", ""))
                }
                Tanaman(
                    id = o.getString("id"), nama = o.getString("nama"),
                    latin = o.optString("latin", ""), kategori = o.optString("kategori", "Tanaman Kustom"),
                    ikon = idDariNama(o.optString("ikonNama"), o.optInt("ikon", 0), R.drawable.ic_kedelai),
                    foto = idDariNama(o.optString("fotoNama"), o.optInt("foto", 0), 0),
                    fotoPath = o.optString("fotoPath", ""),
                    panenMin = o.optInt("panenMin", 60), panenMax = o.optInt("panenMax", 90),
                    jarakTanam = o.optString("jarak", "-"), populasiPerHa = o.optInt("populasi", 20000),
                    deskripsi = o.optString("deskripsi", ""), fase = fase, jadwal = jadwal
                )
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("tanaman_kustom", raw); emptyList() }
    }

    fun saveKustom(list: List<Tanaman>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id); put("nama", t.nama); put("latin", t.latin); put("kategori", t.kategori)
                put("ikonNama", namaDariId(t.ikon)); put("fotoNama", namaDariId(t.foto))
                put("fotoPath", t.fotoPath); put("panenMin", t.panenMin); put("panenMax", t.panenMax)
                put("jarak", t.jarakTanam); put("populasi", t.populasiPerHa); put("deskripsi", t.deskripsi)
                val fa = JSONArray(); t.fase.forEach { f -> fa.put(JSONObject().apply {
                    put("nama", f.nama); put("mulai", f.hstMulai); put("selesai", f.hstSelesai)
                    put("ciri", f.ciri); put("perawatan", f.perawatan) }) }
                put("fase", fa)
                val ja = JSONArray(); t.jadwal.forEach { a -> ja.put(JSONObject().apply {
                    put("label", a.label); put("hst", a.hst); put("catatan", a.catatan)
                    val pa = JSONArray(); a.pupuk.forEach { pp -> pa.put(JSONObject().apply {
                        put("nama", pp.nama); put("kg", pp.kgPerHa) }) }
                    put("pupuk", pa) }) }
                put("jadwal", ja)
            })
        }
        prefs.edit().putString("tanaman_kustom", arr.toString()).apply()
    }

    fun cuacaLokasi(): KotaCuaca {
        val mentah = rawString("cuaca_lokasi")
        if (mentah != null) {
            val b = mentah.split("|")
            if (b.size == 3) return KotaCuaca(b[0], b[1].toDoubleOrNull() ?: -6.2, b[2].toDoubleOrNull() ?: 106.816666)
        }
        return KotaCuaca("Jakarta", -6.2, 106.816666)
    }
    fun simpanCuacaLokasi(k: KotaCuaca) =
        prefs.edit().putString("cuaca_lokasi", "${k.nama}|${k.lat}|${k.lon}").apply()
    fun cuacaCache(): String? = rawString("cuaca_cache")
    fun simpanCuacaCache(json: String) {
        // Label tanggal + kota disimpan terpisah agar cache lama / kota lain
        // tidak ditampilkan seolah data hari ini (format JSON cache tidak diubah).
        prefs.edit().putString("cuaca_cache", json)
            .putString("cuaca_cache_tanggal", LocalDate.now().toString())
            .putString("cuaca_cache_kota", cuacaLokasi().nama)
            .apply()
    }
    /** (tanggal ISO, nama kota) cache cuaca terakhir; null bila belum pernah berlabel. */
    fun cuacaCacheLabel(): Pair<String, String>? {
        val tgl = rawString("cuaca_cache_tanggal") ?: return null
        val kota = rawString("cuaca_cache_kota") ?: return null
        return tgl to kota
    }
    /** Cache hanya segar bila dari hari ini dan kota yang sedang dipilih. */
    fun cuacaCacheSegar(): Boolean {
        val label = cuacaCacheLabel() ?: return false
        return label.first == LocalDate.now().toString() && label.second == cuacaLokasi().nama
    }
    /** Tanggal terakhir cek cuaca ekstrem pagi berhasil dilakukan (anti dobel + susulan). */
    fun cuacaTerakhirDicek(): LocalDate? =
        rawString("cuaca_cek_terakhir")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun tandaiCuacaDicek(tanggal: LocalDate = LocalDate.now()) =
        prefs.edit().putString("cuaca_cek_terakhir", tanggal.toString()).apply()

    fun pengingatAktif(): Boolean = rawBoolean("pengingat_aktif", true)
    /** Menit sejak 00.00, default 420 (07.00). Nilai rusak di luar 0..1439
        dikembalikan ke default agar tidak crash saat boot / pasang alarm. */
    fun pengingatJam(): Int = rawInt("pengingat_jam", 420).let { if (it in 0..1439) it else 420 }
    fun setPengingatJam(menit: Int) =
        prefs.edit().putInt("pengingat_jam", menit.coerceIn(0, 1439)).apply()
    fun pengingatH1(): Boolean = rawBoolean("pengingat_h1", true)
    fun setPengingatH1(aktif: Boolean) = prefs.edit().putBoolean("pengingat_h1", aktif).apply()
    fun setPengingatAktif(aktif: Boolean) = prefs.edit().putBoolean("pengingat_aktif", aktif).apply()
    fun prefsCodes(): List<Int> =
        rawString("pengingat_codes")?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
    fun simpanCodes(codes: List<Int>) =
        prefs.edit().putString("pengingat_codes", codes.joinToString(",")).apply()

    /** Riwayat notifikasi pengingat yang pernah terkirim. */
    fun riwayatNotif(): List<RiwayatNotif> {
        val raw = rawString("riwayat_notifikasi") ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                RiwayatNotif(o.getLong("waktu"), o.optString("judul"), o.optString("isi"))
            } catch (e: Exception) { null } }.sortedByDescending { it.waktu }
        } catch (e: Exception) { cadangkanRusak("riwayat_notifikasi", raw); emptyList() }
    }
    fun catatRiwayatNotif(judul: String, isi: String) {
        try {
            val raw = rawString("riwayat_notifikasi")
            val arr = if (raw == null) org.json.JSONArray() else try {
                org.json.JSONArray(raw)
            } catch (e: Exception) {
                // Jangan timpa diam-diam: cadangkan raw rusak, mulai daftar baru.
                cadangkanRusak("riwayat_notifikasi", raw); org.json.JSONArray()
            }
            arr.put(org.json.JSONObject().apply {
                put("waktu", System.currentTimeMillis()); put("judul", judul); put("isi", isi)
            })
            // simpan maksimal 100 riwayat terakhir
            val mulai = maxOf(0, arr.length() - 100)
            val potong = org.json.JSONArray()
            for (i in mulai until arr.length()) potong.put(arr.get(i))
            prefs.edit().putString("riwayat_notifikasi", potong.toString()).apply()
        } catch (e: Exception) { }
    }
    fun hapusRiwayatNotif() { prefs.edit().remove("riwayat_notifikasi").apply() }


    /** Aktivitas harian custom (catatan pengguna + centang). null = belum pernah diatur. */
    fun aktifitasHarian(): List<AktivitasItem>? {
        val raw = rawString("aktifitas_harian") ?: return null
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.optJSONObject(i)
                if (o != null) AktivitasItem(o.getString("teks"), o.optBoolean("centang", false))
                else AktivitasItem(arr.getString(i), false) // format lama: string polos
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("aktifitas_harian", raw); null }
    }
    fun simpanAktifitasHarian(list: List<AktivitasItem>) {
        val arr = org.json.JSONArray()
        list.forEach { arr.put(org.json.JSONObject().apply { put("teks", it.teks); put("centang", it.centang) }) }
        prefs.edit().putString("aktifitas_harian", arr.toString()).apply()
    }

    // Nama resource drawable (stabil antar versi, tidak seperti ID mentah)
    private fun namaDariId(id: Int): String = try {
        if (id == 0) "" else context.resources.getResourceEntryName(id)
    } catch (e: Exception) { "" }
    private fun idDariNama(nama: String, idLama: Int, bawaan: Int): Int {
        if (nama.isNotBlank()) {
            val id = context.resources.getIdentifier(nama, "drawable", context.packageName)
            if (id != 0) return id
        }
        // data lama menyimpan ID mentah: pakai hanya bila masih valid
        if (idLama != 0) {
            val valid = try { context.resources.getResourceTypeName(idLama) == "drawable" } catch (e: Exception) { false }
            if (valid) return idLama
        }
        return bawaan
    }

    /** Penanda notifikasi pengingat yang sudah terkirim (anti berulang di hari yang sama). */
    fun sudahNotif(kunci: String): Boolean = kunci in rawStringSet("notif_terkirim")
    /* ---- AgroTech-G (chatbot) ---- */
    fun agroApiKey(): String = rawString("agro_api_key") ?: ""
    fun setAgroApiKey(v: String) { prefs.edit().putString("agro_api_key", v.trim()).apply() }
    fun agroModel(): String = when (val m = rawString("agro_model") ?: "gemini-3.5-flash-lite") {
        // model seri 2.5 sudah tidak tersedia untuk pengguna baru (404 dari server)
        "gemini-2.5-flash" -> "gemini-3.5-flash-lite"
        "gemini-2.5-pro" -> "gemini-3.5-pro"
        else -> m
    }
    fun setAgroModel(v: String) { prefs.edit().putString("agro_model", v).apply() }
    fun agroCariDefault(): Boolean = rawBoolean("agro_cari_default", true)
    fun setAgroCariDefault(v: Boolean) { prefs.edit().putBoolean("agro_cari_default", v).apply() }

    fun agroChipSaran(): Boolean = rawBoolean("agro_chip_saran", true)
    fun setAgroChipSaran(v: Boolean) { prefs.edit().putBoolean("agro_chip_saran", v).apply() }
    fun cuacaEkstremAktif(): Boolean = rawBoolean("cuaca_ekstrem_aktif", true)
    fun setCuacaEkstremAktif(v: Boolean) { prefs.edit().putBoolean("cuaca_ekstrem_aktif", v).apply() }

    private fun parseChat(raw: String?, kunci: String): List<PesanChat> {
        if (raw == null) return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                val sumberArr = o.optJSONArray("sumber")
                val sumber = mutableListOf<Pair<String, String>>()
                if (sumberArr != null) for (j in 0 until sumberArr.length()) {
                    val so = sumberArr.getJSONObject(j)
                    sumber.add(so.optString("judul") to so.optString("url"))
                }
                PesanChat(o.optBoolean("dariSaya"), o.optString("teks"), sumber,
                    o.optBoolean("adaGambar"), o.optLong("waktu"), o.optBoolean("tersimpan"))
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak(kunci, raw); emptyList() }
    }
    private fun tulisChat(kunci: String, list: List<PesanChat>) {
        val arr = org.json.JSONArray()
        list.takeLast(100).forEach { p ->
            val sumberArr = org.json.JSONArray()
            p.sumber.forEach { (judul, url) ->
                sumberArr.put(org.json.JSONObject().apply { put("judul", judul); put("url", url) })
            }
            arr.put(org.json.JSONObject().apply {
                put("dariSaya", p.dariSaya); put("teks", p.teks); put("sumber", sumberArr)
                put("adaGambar", p.adaGambar); put("waktu", p.waktu); put("tersimpan", p.tersimpan)
            })
        }
        prefs.edit().putString(kunci, arr.toString()).apply()
    }
    /** Riwayat lama = konteks Umum (kunci lama dipertahankan apa adanya). */
    fun loadChatAgro(): List<PesanChat> = parseChat(rawString("chat_agrotech_g"), "chat_agrotech_g")
    fun simpanChatAgro(list: List<PesanChat>) = tulisChat("chat_agrotech_g", list)
    /** konteksId 0 = Umum; selain itu id petak (TanamanSaya.id). */
    fun loadChatAgroKonteks(konteksId: Long): List<PesanChat> =
        if (konteksId == 0L) loadChatAgro()
        else parseChat(rawString("chat_agrotech_g_petak_$konteksId"), "chat_agrotech_g_petak_$konteksId")
    fun simpanChatAgroKonteks(konteksId: Long, list: List<PesanChat>) {
        if (konteksId == 0L) simpanChatAgro(list)
        else tulisChat("chat_agrotech_g_petak_$konteksId", list)
    }
    fun hapusChatAgro() {
        val e = prefs.edit().remove("chat_agrotech_g")
        runCatching { prefs.all.keys }
            .getOrDefault(emptySet())
            .filter { it.startsWith("chat_agrotech_g_petak_") }.forEach { e.remove(it) }
        e.apply()
    }

    /** Hapus riwayat percakapan konteks satu petak saja. Panggil dari UI saat petak dihapus. */
    fun hapusChatPetak(petakId: Long) {
        if (petakId == 0L) return
        prefs.edit().remove("chat_agrotech_g_petak_$petakId").apply()
    }

    /* ---- Pengingat sekali-jalan (Jadwalkan) ---- */
    fun loadPengingatSekali(): List<PengingatSekali> {
        val raw = rawString("pengingat_sekali") ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                PengingatSekali(o.getInt("code"), LocalDate.parse(o.getString("tanggal")),
                    o.optString("judul"), o.optString("isi"))
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("pengingat_sekali", raw); emptyList() }
    }
    fun simpanPengingatSekali(list: List<PengingatSekali>) {
        val arr = org.json.JSONArray()
        list.forEach { p -> arr.put(org.json.JSONObject().apply {
            put("code", p.code); put("tanggal", p.tanggal.toString())
            put("judul", p.judul); put("isi", p.isi) }) }
        prefs.edit().putString("pengingat_sekali", arr.toString()).apply()
    }
    /**
     * Tambah pengingat sekali-jalan. Mengembalikan pengingat yang tersimpan,
     * atau yang sudah ada bila identik (tanggal+judul+isi sama) — pemanggil
     * membedakan dobel dari code yang sama dengan usulan barunya.
     */
    fun tambahPengingatSekali(baru: PengingatSekali): PengingatSekali {
        val daftar = loadPengingatSekali()
        daftar.firstOrNull {
            it.tanggal == baru.tanggal && it.judul == baru.judul && it.isi == baru.isi
        }?.let { return it }
        simpanPengingatSekali(daftar + baru)
        return baru
    }
    fun hapusPengingatSekali(code: Int) {
        val daftar = loadPengingatSekali()
        if (daftar.any { it.code == code })
            simpanPengingatSekali(daftar.filterNot { it.code == code })
    }

    /* ---- Foto berkala per petak ---- */
    fun loadFotoPetak(): List<FotoPetak> {
        val raw = rawString("foto_petak") ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                FotoPetak(o.getLong("id"), o.getLong("tanamanSayaId"),
                    o.optString("path"), o.optLong("waktu"))
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("foto_petak", raw); emptyList() }
    }
    fun saveFotoPetak(list: List<FotoPetak>) {
        // Batas MAKS_FOTO_PER_PETAK per petak: tertua dibuang + berkasnya dihapus.
        val dibatasi = list.groupBy { it.tanamanSayaId }.values.flatMap { perPetak ->
            val urut = perPetak.sortedBy { it.waktu }
            val buang = urut.dropLast(MAKS_FOTO_PER_PETAK)
            buang.forEach { f -> runCatching { java.io.File(f.path).delete() } }
            urut.takeLast(MAKS_FOTO_PER_PETAK)
        }.sortedBy { it.waktu }
        val arr = org.json.JSONArray()
        dibatasi.forEach { f -> arr.put(org.json.JSONObject().apply {
            put("id", f.id); put("tanamanSayaId", f.tanamanSayaId)
            put("path", f.path); put("waktu", f.waktu) }) }
        prefs.edit().putString("foto_petak", arr.toString()).apply()
    }

    /**
     * Sapu berkas foto yatim: berkas di filesDir/foto_petak yang tidak lagi
     * dirujuk metadata foto_petak dihapus. Mengembalikan jumlah berkas terhapus.
     * Aman dipanggil berkala (mis. saat aplikasi dibuka / sesudah petak dihapus).
     */
    fun sapuFotoYatim(): Int {
        return try {
            val dir = java.io.File(context.filesDir, "foto_petak")
            val berkas = dir.listFiles() ?: return 0
            val dirujuk = loadFotoPetak().map { it.path }.toSet()
            var terhapus = 0
            berkas.forEach { f ->
                if (f.isFile && f.absolutePath !in dirujuk && f.delete()) terhapus++
            }
            terhapus
        } catch (e: Exception) { 0 }
    }

    /* ---- Bahan belajar ---- */
    fun loadBahanBelajar(): List<BahanBelajar> {
        val raw = rawString("bahan_belajar") ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> try {
                val o = arr.getJSONObject(i)
                BahanBelajar(o.getLong("id"), o.optString("nama"),
                    o.optString("teks"), o.optLong("waktu"))
            } catch (e: Exception) { null } }
        } catch (e: Exception) { cadangkanRusak("bahan_belajar", raw); emptyList() }
    }
    fun saveBahanBelajar(list: List<BahanBelajar>) {
        val arr = org.json.JSONArray()
        list.take(10).forEach { b -> arr.put(org.json.JSONObject().apply {
            put("id", b.id); put("nama", b.nama)
            put("teks", b.teks.take(200_000)); put("waktu", b.waktu) }) }
        prefs.edit().putString("bahan_belajar", arr.toString()).apply()
    }

    fun tandaiNotif(kunci: String) {
        val set = rawStringSet("notif_terkirim").toMutableSet()
        set.add(kunci)
        // buang penanda lama (bukan hari ini / kemarin) agar tidak menumpuk
        val hariIni = LocalDate.now().toString()
        val kemarin = LocalDate.now().minusDays(1).toString()
        set.retainAll { it.endsWith(hariIni) || it.endsWith(kemarin) }
        prefs.edit().putStringSet("notif_terkirim", set).apply()
    }
}
