package id.autodosingagro.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.autodosingagro.R
import java.util.Locale

/** Locale Indonesia untuk format angka & tanggal (koma desimal, nama bulan Indonesia). */
val LocaleID: Locale = Locale("in", "ID")

/** Format desimal ala Indonesia, mis. 2,5. */
/** Format adaptif: nol ekor dibuang, mis. 150,0 -> "150", 2,50 -> "2,5". */
fun Double.fmtID(desimal: Int): String {
    val s = String.format(LocaleID, "%.${desimal}f", this)
    return if (s.contains(',')) s.trimEnd('0').trimEnd(',') else s
}

/** Baca angka dari input pengguna; menerima koma desimal Indonesia, mis. "2,5".
 *  Titik ribuan ala Indonesia dibaca sebagai ribuan ("1.000" = 1000), sedangkan
 *  titik desimal tunggal tetap desimal ("25.5" = 25,5). NaN/Infinity ditolak. */
fun String.toDoubleID(): Double? {
    val t = trim()
    val ribuan = Regex("^-?\\d{1,3}(\\.\\d{3})+(,\\d+)?$")
    val nilai = when {
        ribuan.matches(t) -> t.replace(".", "").replace(',', '.').toDoubleOrNull()
        t.contains(',') -> t.replace(".", "").replace(',', '.').toDoubleOrNull()
        else -> t.toDoubleOrNull()
    }
    return nilai?.takeIf { it.isFinite() }
}

/** Label umur: HST negatif ditulis "X hari sebelum tanam", bukan "-X HST". */
fun labelHst(hst: Int): String =
    if (hst < 0) "${-hst} hari sebelum tanam" else "$hst HST"

/** Label umur dengan kata "umur" untuk HST non-negatif. */
fun labelUmurHst(hst: Int): String =
    if (hst < 0) labelHst(hst) else "umur $hst HST"

/** Berat adaptif: di bawah 0,1 gram tampil miligram agar tidak terbaca "0 gram". */
fun formatBeratGram(gram: Double): String = when {
    !gram.isFinite() -> "-"
    gram >= 1000.0 -> "${(gram / 1000.0).fmtID(2)} kg"
    gram >= 10.0 -> "${gram.fmtID(1)} gram"
    gram >= 1.0 -> "${gram.fmtID(1)} gram"
    gram >= 0.1 -> "${gram.fmtID(2)} gram"
    gram > 0.0 -> {
        val mg = gram * 1000.0
        when {
            mg >= 10.0 -> "${mg.fmtID(0)} mg"
            mg >= 1.0 -> "${mg.fmtID(1)} mg"
            else -> "${mg.fmtID(2)} mg"
        }
    }
    else -> "0 gram"
}

/** Satu jenis pupuk dalam satu kali aplikasi. Dosis dalam kg per hektar. */
data class Pupuk(val nama: String, val kgPerHa: Double)

/** Satu jadwal aplikasi pupuk pada umur tertentu (HST = Hari Setelah Tanam). */
data class AplikasiPupuk(
    val label: String,          // "Dasar", "Susulan 1", dst
    val hst: Int,               // umur tanaman saat aplikasi (hari)
    val pupuk: List<Pupuk>,
    val catatan: String = ""
)

/** Fase pertumbuhan tanaman. */
data class Fase(
    val nama: String,
    val hstMulai: Int,
    val hstSelesai: Int,
    val ciri: String,
    val perawatan: String
)

data class Tanaman(
    val id: String,
    val nama: String,
    val latin: String,
    val kategori: String,       // "Tanaman Pangan" / "Hortikultura"
    val ikon: Int,
    val foto: Int = 0,
    val fotoPath: String = "",           // emoji sbg ikon visual kartu
    val panenMin: Int,          // HST awal panen
    val panenMax: Int,          // HST akhir masa tanam
    val jarakTanam: String,
    val populasiPerHa: Int,     // perkiraan jumlah tanaman per hektar
    val deskripsi: String,
    val fase: List<Fase>,
    val jadwal: List<AplikasiPupuk>
) {
    fun fasePada(hst: Int): Fase? = fase.firstOrNull { hst in it.hstMulai..it.hstSelesai }
        ?: if (hst > panenMax) null
        else fase.filter { it.hstMulai <= hst }.maxByOrNull { it.hstMulai } ?: fase.firstOrNull()

    fun aplikasiBerikutnya(hst: Int): AplikasiPupuk? = jadwal.firstOrNull { it.hst >= hst }

    /** Aplikasi terakhir yang sudah lewat sebelum umur saat ini (bila ada). */
    fun aplikasiTerlewat(hst: Int): AplikasiPupuk? =
        jadwal.filter { it.hst < hst }.maxByOrNull { it.hst }

    fun aplikasiSaatIni(hst: Int): AplikasiPupuk? =
        jadwal.filter { it.hst <= hst }.maxByOrNull { it.hst } ?: jadwal.firstOrNull()

    fun totalPupuk(): List<Pupuk> {
        val map = linkedMapOf<String, Double>()
        jadwal.forEach { app -> app.pupuk.forEach { p -> map[p.nama] = (map[p.nama] ?: 0.0) + p.kgPerHa } }
        return map.map { Pupuk(it.key, it.value) }
    }

    fun progres(hst: Int): Float {
        if (panenMax <= 0) return 0f
        return (hst.toFloat() / panenMax.toFloat()).coerceIn(0f, 1f)
    }
}

object TanamanDB {
    /** Tanaman kustom buatan pengguna (diisi dari penyimpanan lokal saat aplikasi mulai). */
    var kustom: List<Tanaman> by mutableStateOf(emptyList())

    /** Semua tanaman: bawaan + kustom. */
    val semua: List<Tanaman> get() = bawaan + kustom

    private val bawaan: List<Tanaman> = listOf(
        Tanaman(
            id = "padi", nama = "Padi", latin = "Oryza sativa", kategori = "Tanaman Pangan",
            ikon = R.drawable.ic_padi, foto = R.drawable.foto_padi, panenMin = 105, panenMax = 120, jarakTanam = "25 × 25 cm",
            populasiPerHa = 160000,
            deskripsi = "Tanaman pangan utama. Dosis acuan: Urea 225 kg/ha, SP-36 100 kg/ha, KCl 100 kg/ha, dibagi 3 kali aplikasi.",
            fase = listOf(
                Fase("Persemaian dan Tanam", 0, 7, "Bibit pindah tanam, akar mulai pulih.", "Jaga air macak-macak, sulam bibit yang mati."),
                Fase("Vegetatif atau Anakan", 8, 45, "Jumlah anakan bertambah cepat, daun hijau memanjang.", "Penyiangan 1–2 kali, jaga air 2–5 cm, waspada keong dan wereng."),
                Fase("Generatif atau Bunting", 46, 65, "Malai mulai terbentuk di dalam batang.", "Jangan sampai kekeringan, waspada penggerek batang."),
                Fase("Berbunga dan Pengisian Gabah", 66, 95, "Malai keluar, gabah terisi susu sampai menguning.", "Air tetap cukup, waspada walang sangit dan burung."),
                Fase("Pematangan dan Panen", 96, 120, "Gabah menguning 85–90%.", "Keringkan lahan 7–10 hari sebelum panen.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", 7, listOf(Pupuk("Urea", 75.0), Pupuk("SP-36", 100.0), Pupuk("KCl", 50.0)), "Berikan 7–10 HST, tabur merata saat air macak-macak."),
                AplikasiPupuk("Susulan 1", 25, listOf(Pupuk("Urea", 75.0), Pupuk("KCl", 50.0)), "Saat anakan aktif (21–25 HST)."),
                AplikasiPupuk("Susulan 2", 40, listOf(Pupuk("Urea", 75.0)), "35–42 HST, sebelum fase bunting. Daun kuning = dosis bisa ditambah 25 kg/ha.")
            )
        ),
        Tanaman(
            id = "jagung", nama = "Jagung", latin = "Zea mays", kategori = "Tanaman Pangan",
            ikon = R.drawable.ic_jagung, foto = R.drawable.foto_jagung, panenMin = 95, panenMax = 110, jarakTanam = "75 × 20 cm",
            populasiPerHa = 66000,
            deskripsi = "Dosis acuan: Urea 350 kg/ha, SP-36 150 kg/ha, KCl 100 kg/ha + pupuk kandang 2.000 kg/ha sebagai dasar.",
            fase = listOf(
                Fase("Perkecambahan", 0, 10, "Kecambah muncul, daun pertama membuka.", "Jaga kelembapan, sulam tanaman yang tidak tumbuh."),
                Fase("Vegetatif", 11, 45, "Batang dan daun tumbuh cepat, kebutuhan N tinggi.", "Penyiangan + pembumbunan, waspada ulat grayak."),
                Fase("Berbunga", 46, 60, "Bunga jantan (tassel) dan tongkol muncul.", "Air jangan kurang, kekurangan air saat berbunga menurunkan hasil."),
                Fase("Pengisian Biji", 61, 85, "Biji terisi dari susu menjadi keras.", "Jaga daun tetap hijau, waspada tikus."),
                Fase("Panen", 86, 110, "Kelobot kering, biji keras dan mengkilap.", "Panen saat kadar air biji ±30%, lalu jemur.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", 0, listOf(Pupuk("Pupuk Kandang", 2000.0), Pupuk("Urea", 100.0), Pupuk("SP-36", 150.0), Pupuk("KCl", 100.0)), "Kandang saat olah tanah. Urea/SP-36/KCl ditugal di samping lubang tanam."),
                AplikasiPupuk("Susulan 1", 25, listOf(Pupuk("Urea", 125.0)), "21–28 HST, tugal 5 cm dari batang lalu tutup tanah."),
                AplikasiPupuk("Susulan 2", 40, listOf(Pupuk("Urea", 125.0)), "35–45 HST, sebelum berbunga, sekalian pembumbunan.")
            )
        ),
        Tanaman(
            id = "kedelai", nama = "Kedelai", latin = "Glycine max", kategori = "Tanaman Pangan",
            ikon = R.drawable.ic_kedelai, foto = R.drawable.foto_kedelai, panenMin = 75, panenMax = 90, jarakTanam = "40 × 15 cm",
            populasiPerHa = 166000,
            deskripsi = "Kedelai mengikat N dari udara (bintil akar), jadi Urea rendah. Dosis acuan: Urea 50, SP-36 100, KCl 100 kg/ha, semua sebagai pupuk dasar.",
            fase = listOf(
                Fase("Perkecambahan", 0, 7, "Kotiledon muncul ke permukaan.", "Tanah lembap, jangan tergenang."),
                Fase("Vegetatif", 8, 35, "Daun trifoliat bertambah, bintil akar aktif.", "Penyiangan hati-hati, drainase lancar."),
                Fase("Berbunga dan Polong", 36, 60, "Bunga ungu atau putih, polong mulai terisi.", "Air cukup saat pengisian polong."),
                Fase("Panen", 61, 90, "Daun menguning dan rontok, polong cokelat.", "Panen pagi hari agar polong tidak pecah.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", 0, listOf(Pupuk("Pupuk Kandang", 1000.0), Pupuk("Urea", 50.0), Pupuk("SP-36", 100.0), Pupuk("KCl", 100.0)), "Semua diberikan saat tanam, larik di samping barisan benih.")
            )
        ),
        Tanaman(
            id = "cabai-merah", nama = "Cabai Merah", latin = "Capsicum annuum", kategori = "Hortikultura",
            ikon = R.drawable.ic_cabai_merah, foto = R.drawable.foto_cabai_merah, panenMin = 75, panenMax = 120, jarakTanam = "60 × 50 cm",
            populasiPerHa = 33000,
            deskripsi = "Dosis acuan: pupuk kandang 10 ton/ha sebagai dasar, lalu NPK susulan bertahap. Panen bertahap berkali-kali mulai ±75 HST.",
            fase = listOf(
                Fase("Vegetatif Awal", 0, 20, "Tanaman beradaptasi, tunas dan daun baru tumbuh.", "Siram teratur, pasang ajir sejak dini."),
                Fase("Vegetatif atau Cabang", 21, 40, "Percabangan Y terbentuk, kuncup bunga muncul.", "Buang tunas air di bawah cabang Y (perempelan)."),
                Fase("Berbunga dan Berbuah", 41, 70, "Bunga mekar, buah hijau membesar.", "Kebutuhan K naik untuk kualitas buah, waspada thrips dan antraknosa."),
                Fase("Panen Bertahap", 71, 120, "Buah memerah, dipetik berkali-kali.", "Petik buah merah tiap 3–5 hari, lanjutkan NPK ringan tiap 2 minggu.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -7, listOf(Pupuk("Pupuk Kandang", 10000.0), Pupuk("SP-36", 300.0), Pupuk("ZA", 100.0)), "7 hari sebelum tanam, campur ke bedengan lalu tutup mulsa."),
                AplikasiPupuk("Susulan 1", 15, listOf(Pupuk("NPK 16-16-16", 150.0)), "Kocor atau tugal di sekeliling tanaman."),
                AplikasiPupuk("Susulan 2", 30, listOf(Pupuk("NPK 16-16-16", 150.0), Pupuk("KCl", 100.0)), "Mendukung bunga dan buah pertama."),
                AplikasiPupuk("Susulan 3", 45, listOf(Pupuk("NPK 16-16-16", 150.0)), "Saat buah mulai membesar."),
                AplikasiPupuk("Susulan 4", 60, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 100.0)), "Menjelang panen pertama, K untuk warna dan ketahanan buah.")
            )
        ),
        Tanaman(
            id = "cabai-rawit", nama = "Cabai Rawit", latin = "Capsicum frutescens", kategori = "Hortikultura",
            ikon = R.drawable.ic_cabai_rawit, foto = R.drawable.foto_cabai_rawit, panenMin = 70, panenMax = 150, jarakTanam = "60 × 50 cm",
            populasiPerHa = 33000,
            deskripsi = "Lebih bandel dan berumur panjang dari cabai merah. Dosis mirip, sedikit lebih ringan di awal.",
            fase = listOf(
                Fase("Vegetatif Awal", 0, 20, "Pertumbuhan daun dan akar.", "Siram teratur, ajir sejak dini."),
                Fase("Percabangan", 21, 45, "Cabang banyak, bunga mulai muncul.", "Perempelan tunas air seperlunya."),
                Fase("Berbuah", 46, 69, "Buah hijau bertambah banyak.", "K cukup, waspada lalat buah."),
                Fase("Panen Bertahap", 70, 150, "Panen berkali-kali selama tanaman sehat.", "NPK ringan tiap 2–3 minggu selama masa panen.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -7, listOf(Pupuk("Pupuk Kandang", 8000.0), Pupuk("SP-36", 250.0)), "Campur ke bedengan 7 hari sebelum tanam."),
                AplikasiPupuk("Susulan 1", 15, listOf(Pupuk("NPK 16-16-16", 125.0)), "Kocor atau tugal."),
                AplikasiPupuk("Susulan 2", 30, listOf(Pupuk("NPK 16-16-16", 125.0), Pupuk("KCl", 75.0)), ""),
                AplikasiPupuk("Susulan 3", 50, listOf(Pupuk("NPK 16-16-16", 125.0)), "Saat buah lebat."),
                AplikasiPupuk("Susulan 4", 70, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 75.0)), "Awal masa panen.")
            )
        ),
        Tanaman(
            id = "tomat", nama = "Tomat", latin = "Solanum lycopersicum", kategori = "Hortikultura",
            ikon = R.drawable.ic_tomat, foto = R.drawable.foto_tomat, panenMin = 60, panenMax = 100, jarakTanam = "60 × 50 cm",
            populasiPerHa = 33000,
            deskripsi = "Dosis acuan: kandang 10 ton/ha + SP-36 dasar, NPK susulan bertahap. Tomat peka genangan dan kekurangan kalsium (busuk ujung buah).",
            fase = listOf(
                Fase("Vegetatif Awal", 0, 15, "Tanaman tegak, daun bertambah.", "Pasang ajir dan ikat batang secara berkala."),
                Fase("Berbunga", 16, 35, "Tandan bunga pertama mekar.", "Buang tunas air, jaga air stabil agar bunga tidak rontok."),
                Fase("Berbuah", 36, 59, "Buah hijau membesar per tandan.", "K dan Ca penting, hindari siram membasahi daun."),
                Fase("Panen Bertahap", 60, 100, "Buah semburat merah dipetik bertahap.", "Petik saat breaker (semburat) untuk jual jauh, merah penuh untuk dekat.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -7, listOf(Pupuk("Pupuk Kandang", 10000.0), Pupuk("SP-36", 250.0), Pupuk("Kapur Dolomit", 500.0)), "Dolomit bila tanah masam (pH < 6), campur ke bedengan."),
                AplikasiPupuk("Susulan 1", 15, listOf(Pupuk("NPK 16-16-16", 150.0)), "Kocor 200 ml/tanaman atau tugal."),
                AplikasiPupuk("Susulan 2", 30, listOf(Pupuk("NPK 16-16-16", 150.0), Pupuk("KCl", 75.0)), "Saat bunga dan buah pertama."),
                AplikasiPupuk("Susulan 3", 45, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 75.0)), "Pengisian buah.")
            )
        ),
        Tanaman(
            id = "bawang-merah", nama = "Bawang Merah", latin = "Allium ascalonicum", kategori = "Hortikultura",
            ikon = R.drawable.ic_bawang_merah, foto = R.drawable.foto_bawang_merah, panenMin = 55, panenMax = 70, jarakTanam = "15 × 15 cm",
            populasiPerHa = 400000,
            deskripsi = "Dosis acuan per ha: kandang 5 ton, SP-36 200, KCl 200 (dibagi 2), ZA/Urea bertahap. Umbi peka genangan.",
            fase = listOf(
                Fase("Tumbuh Awal", 0, 14, "Tunas daun keluar dari umbi bibit.", "Siram pagi-sore, tanah selalu lembap tidak becek."),
                Fase("Vegetatif atau Anakan", 15, 35, "Jumlah daun dan anakan umbi bertambah.", "Penyiangan hati-hati, waspada ulat dan bercak ungu."),
                Fase("Pembentukan Umbi", 36, 54, "Umbi mulai membesar, daun mulai rebah sebagian.", "Kurangi air bertahap, K untuk pembesaran umbi."),
                Fase("Panen", 55, 70, "60–70% daun rebah dan menguning.", "Cabut, jemur umbi + daunnya 5–7 hari.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 5000.0), Pupuk("SP-36", 200.0), Pupuk("KCl", 100.0)), "3 hari sebelum tanam, tebar dan campur ke bedengan."),
                AplikasiPupuk("Susulan 1", 15, listOf(Pupuk("ZA", 150.0), Pupuk("Urea", 50.0)), "Tabur di larikan antar baris, lalu siram."),
                AplikasiPupuk("Susulan 2", 30, listOf(Pupuk("ZA", 150.0), Pupuk("KCl", 100.0)), "Mendukung pembentukan umbi.")
            )
        ),
        Tanaman(
            id = "mentimun", nama = "Mentimun", latin = "Cucumis sativus", kategori = "Hortikultura",
            ikon = R.drawable.ic_mentimun, foto = R.drawable.foto_mentimun, panenMin = 35, panenMax = 60, jarakTanam = "60 × 40 cm",
            populasiPerHa = 41000,
            deskripsi = "Umur pendek, panen cepat mulai ±35 HST. Dosis acuan: kandang 5 ton/ha + NPK bertahap tiap 10 hari.",
            fase = listOf(
                Fase("Perkecambahan", 0, 7, "Benih berkecambah, daun lembaga membuka.", "Tanah lembap terus."),
                Fase("Vegetatif atau Merambat", 8, 20, "Sulur mulai merambat ke ajir atau lanjaran.", "Arahkan sulur ke lanjaran, siram cukup."),
                Fase("Berbunga dan Berbuah", 21, 34, "Bunga betina jadi buah muda.", "Air jangan kurang, kekurangan air = buah pahit dan bengkok."),
                Fase("Panen Bertahap", 35, 60, "Buah dipetik muda tiap 2 hari.", "Sering petik merangsang buah baru.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 5000.0), Pupuk("SP-36", 150.0)), "Campur ke lubang atau bedengan sebelum tanam."),
                AplikasiPupuk("Susulan 1", 10, listOf(Pupuk("NPK 16-16-16", 100.0)), "Kocor atau tugal."),
                AplikasiPupuk("Susulan 2", 20, listOf(Pupuk("NPK 16-16-16", 100.0)), "Saat mulai berbunga."),
                AplikasiPupuk("Susulan 3", 30, listOf(Pupuk("NPK 16-16-16", 75.0), Pupuk("KCl", 50.0)), "Pengisian buah pertama.")
            )
        ),
        Tanaman(
            id = "paria", nama = "Paria atau Pare", latin = "Momordica charantia", kategori = "Hortikultura",
            ikon = R.drawable.ic_paria, foto = R.drawable.foto_paria, panenMin = 55, panenMax = 90, jarakTanam = "100 × 60 cm (lanjaran)",
            populasiPerHa = 16000,
            deskripsi = "Sayuran buah merambat, panen bertahap mulai ±55 HST. Dosis acuan: kandang 10 ton/ha + NPK bertahap, KCl saat berbuah.",
            fase = listOf(
                Fase("Perkecambahan", 0, 7, "Benih berkecambah, daun lembaga membuka.", "Tanah lembap terus, jangan tergenang."),
                Fase("Vegetatif atau Merambat", 8, 25, "Sulur memanjang, daun melebar.", "Pasang lanjaran atau paranet, arahkan sulur, pangkas tunas air berlebih."),
                Fase("Berbunga", 26, 40, "Bunga jantan dan betina muncul bergantian.", "Air cukup, waspada lalat buah mulai fase ini."),
                Fase("Berbuah", 41, 54, "Buah muda membesar dan bergerigi khas pare.", "Bungkus buah muda untuk cegah lalat buah."),
                Fase("Panen Bertahap", 55, 90, "Buah dipetik saat gerigi masih rapat, belum menguning.", "Petik tiap 2–3 hari agar tanaman terus berbuah.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 10000.0), Pupuk("SP-36", 150.0)), "Campur ke lubang tanam sebelum tanam."),
                AplikasiPupuk("Susulan 1", 14, listOf(Pupuk("NPK 16-16-16", 100.0)), "Kocor atau tugal saat sulur aktif."),
                AplikasiPupuk("Susulan 2", 28, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 50.0)), "Awal berbunga."),
                AplikasiPupuk("Susulan 3", 42, listOf(Pupuk("NPK 16-16-16", 75.0), Pupuk("KCl", 50.0)), "Pengisian buah pertama.")
            )
        ),
        Tanaman(
            id = "labu-madu", nama = "Labu Madu", latin = "Cucurbita moschata", kategori = "Hortikultura",
            ikon = R.drawable.ic_labu_madu, foto = R.drawable.foto_labu_madu, panenMin = 85, panenMax = 110, jarakTanam = "200 × 100 cm",
            populasiPerHa = 5000,
            deskripsi = "Labu manis berbentuk botol, dipanen tua umur ±85–110 HST. Dosis acuan: kandang 10 ton/ha + NPK dan KCl bertahap.",
            fase = listOf(
                Fase("Perkecambahan", 0, 7, "Benih berkecambah, daun lembaga besar membuka.", "Tanah lembap, jauhkan dari genangan."),
                Fase("Vegetatif", 8, 30, "Sulur menjalar cepat, daun lebar.", "Atur arah sulur, beri alas jerami agar buah tidak kontak tanah basah."),
                Fase("Berbunga", 31, 50, "Bunga besar kuning, bunga betina punya bakal buah di pangkalnya.", "Bantu penyerbukan pagi hari bila lebah sedikit."),
                Fase("Pembesaran Buah", 51, 84, "Buah membesar, kulit mengeras dan berubah krem.", "Batasi 2–3 buah per tanaman agar besar maksimal."),
                Fase("Pematangan dan Panen", 85, 110, "Tangkai mengering, kulit keras dan warna krem merata.", "Panen dengan tangkai, simpan di tempat kering — makin lama disimpan makin manis.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 10000.0), Pupuk("SP-36", 150.0)), "Campur ke lubang tanam sebelum tanam."),
                AplikasiPupuk("Susulan 1", 21, listOf(Pupuk("NPK 16-16-16", 100.0)), "Saat sulur aktif menjalar."),
                AplikasiPupuk("Susulan 2", 40, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 75.0)), "Awal berbuah."),
                AplikasiPupuk("Susulan 3", 60, listOf(Pupuk("KCl", 50.0)), "Pembesaran buah — K untuk kemanisan.")
            )
        ),
        Tanaman(
            id = "semangka", nama = "Semangka", latin = "Citrullus lanatus", kategori = "Hortikultura",
            ikon = R.drawable.ic_semangka, foto = R.drawable.foto_semangka, panenMin = 70, panenMax = 90, jarakTanam = "200 × 60 cm",
            populasiPerHa = 8000,
            deskripsi = "Buah besar berair, panen umur ±70–90 HST. Dosis acuan: kandang 15 ton/ha + NPK dan KCl bertahap, K tinggi saat pembesaran buah.",
            fase = listOf(
                Fase("Perkecambahan", 0, 7, "Benih berkecambah, daun lembaga membuka.", "Media lembap, semai di polibag lebih aman."),
                Fase("Vegetatif", 8, 25, "Sulur menjalar, daun menjari.", "Atur sulur searah bedengan, mulsa membantu menekan gulma."),
                Fase("Berbunga", 26, 40, "Bunga betina muncul di ketiak daun.", "Penyerbukan pagi hari. Batasi buah 2–3 per tanaman."),
                Fase("Pembesaran Buah", 41, 69, "Buah membesar cepat, butuh air dan K banyak.", "Air jangan putus. Beri alas agar buah tidak busuk."),
                Fase("Pematangan dan Panen", 70, 90, "Sulur di pangkal buah mengering, bunyi buah nyaring saat diketuk.", "Kurangi air 5–7 hari sebelum panen agar manis.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 15000.0), Pupuk("SP-36", 200.0)), "Campur ke lubang atau bedengan sebelum tanam."),
                AplikasiPupuk("Susulan 1", 15, listOf(Pupuk("NPK 16-16-16", 100.0)), "Kocor saat sulur aktif."),
                AplikasiPupuk("Susulan 2", 30, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 50.0)), "Awal berbuah."),
                AplikasiPupuk("Susulan 3", 45, listOf(Pupuk("KCl", 75.0), Pupuk("NPK 16-16-16", 50.0)), "Pembesaran buah — K untuk ukuran dan kemanisan.")
            )
        ),
        Tanaman(
            id = "melon", nama = "Melon", latin = "Cucumis melo", kategori = "Hortikultura",
            ikon = R.drawable.ic_melon, foto = R.drawable.foto_melon, panenMin = 60, panenMax = 80, jarakTanam = "120 × 60 cm (lanjaran)",
            populasiPerHa = 13000,
            deskripsi = "Buah manis berjaring (net), panen umur ±60–80 HST. Dosis acuan: kandang 10 ton/ha + NPK dan KCl bertahap.",
            fase = listOf(
                Fase("Perkecambahan", 0, 7, "Benih berkecambah cepat, daun lembaga membuka.", "Semai di polibag, pindah tanam umur 10–14 hari."),
                Fase("Vegetatif", 8, 22, "Batang memanjang, sulur keluar.", "Ikat ke lanjaran, pangkas cabang bawah."),
                Fase("Berbunga", 23, 35, "Bunga betina di cabang lateral.", "Bantu penyerbukan. Pilih 1–2 buah terbaik per tanaman."),
                Fase("Pembesaran Buah", 36, 59, "Buah membesar, jaring (net) mulai terbentuk.", "Gantung buah dengan jaring atau tali. Air stabil agar tidak pecah."),
                Fase("Pematangan dan Panen", 60, 80, "Aroma harum, tangkai mulai retak (slip).", "Kurangi air menjelang panen agar manis maksimal.")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 10000.0), Pupuk("SP-36", 200.0)), "Campur ke bedengan sebelum tanam."),
                AplikasiPupuk("Susulan 1", 14, listOf(Pupuk("NPK 16-16-16", 100.0)), "Kocor saat vegetatif aktif."),
                AplikasiPupuk("Susulan 2", 28, listOf(Pupuk("NPK 16-16-16", 100.0), Pupuk("KCl", 50.0)), "Awal berbuah."),
                AplikasiPupuk("Susulan 3", 42, listOf(Pupuk("KCl", 75.0)), "Pembesaran buah — K untuk kemanisan dan net.")
            )
        ),
        Tanaman(
            id = "sawi", nama = "Sawi Hijau", latin = "Brassica juncea", kategori = "Hortikultura",
            ikon = R.drawable.ic_sawi, foto = R.drawable.foto_sawi, panenMin = 30, panenMax = 45, jarakTanam = "25 × 25 cm",
            populasiPerHa = 160000,
            deskripsi = "Sayuran daun umur sangat pendek, panen ±30–45 HST. Dosis acuan: kandang 10 ton/ha + NPK dua kali susulan.",
            fase = listOf(
                Fase("Perkecambahan", 0, 5, "Benih kecil berkecambah serempak.", "Bedengan lembap, tutup tipis dengan jerami atau karung basah."),
                Fase("Vegetatif Awal", 6, 15, "Daun sejati 3–5 helai, tanaman mulai rimbun.", "Penjarangan bila terlalu rapat. Siram pagi dan sore."),
                Fase("Pembentukan Daun", 16, 29, "Daun melebar dan menebal, warna hijau segar.", "Jaga kelembapan tanah. Waspada ulat dan kutu daun."),
                Fase("Panen", 30, 45, "Daun besar dan segar, sebelum berbunga.", "Panen cabut atau potong pangkal. Jangan tunggu berbunga (daun pahit dan keras).")
            ),
            jadwal = listOf(
                AplikasiPupuk("Dasar", -3, listOf(Pupuk("Pupuk Kandang", 10000.0), Pupuk("SP-36", 100.0)), "Campur merata ke bedengan sebelum tanam."),
                AplikasiPupuk("Susulan 1", 10, listOf(Pupuk("NPK 16-16-16", 75.0)), "Kocor atau tabur antar baris."),
                AplikasiPupuk("Susulan 2", 20, listOf(Pupuk("NPK 16-16-16", 75.0)), "Pembentukan daun — berhenti pupuk ±7 hari sebelum panen.")
            )
        )
    )

    fun byId(id: String): Tanaman? = semua.firstOrNull { it.id == id }
}

/** Pilihan jenis pupuk untuk Kalkulator Dosis. dosisUmum = acuan umum per aplikasi (kg/ha)
 *  bila pupuk tidak ada di jadwal tanaman yang dipilih. */
data class PupukPilihan(
    val nama: String, val dosisUmumKgPerHa: Double, val bisaKocor: Boolean, val catatan: String = "",
    /** Faktor dosis bila diberikan dgn cara KOCOR dibanding TABUR (tiap pupuk beda, sesuai kolomnya). */
    val faktorKocor: Double = 1.0
)

object PupukDB {
    // Jenis pupuk di Kalkulator Dosis — 6 jenis sesuai dokumen sistem (keputusan user 2026-11-26):
    // NPK, KCl, UREA, SP36, KNO3, MKP.
    val semua: List<PupukPilihan> = listOf(
        PupukPilihan("NPK", 150.0, true, "Pupuk majemuk N-P-K seimbang, praktis untuk susulan — di jadwal tertulis sebagai NPK 16-16-16.", faktorKocor = 0.67),
        PupukPilihan("KCl", 50.0, true, "Sumber K — untuk bunga, buah, umbi dan ketahanan tanaman.", faktorKocor = 0.7),
        PupukPilihan("Urea", 100.0, true, "Sumber N utama untuk daun dan pertumbuhan vegetatif. Kocor jangan sampai kena daun — bisa gosong.", faktorKocor = 0.8),
        PupukPilihan("SP-36", 100.0, false, "Sumber P untuk akar dan awal pertumbuhan — sukar larut, berikan TABUR sebagai pupuk dasar, bukan kocor.", faktorKocor = 1.0),
        PupukPilihan("KNO3", 50.0, true, "Sumber K + N nitrat, cocok fase generatif (bunga dan buah) dan dikocor.", faktorKocor = 0.8),
        PupukPilihan("MKP", 25.0, true, "Sumber P + K, merangsang bunga — dosis kecil, biasanya dikocor.", faktorKocor = 1.0)
    )
    fun byNama(nama: String): PupukPilihan? = semua.firstOrNull { it.nama.equals(nama, ignoreCase = true) }
}

/** Format dosis: dari kg/ha menjadi kebutuhan nyata berdasarkan luas atau jumlah tanaman. */
data class RiwayatNotif(val waktu: Long, val judul: String, val isi: String) {
    fun waktuTeks(): String {
        val dt = java.time.Instant.ofEpochMilli(waktu).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
        return dt.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, HH.mm"))
    }
}

fun formatDosis(kgPerHa: Double, luasM2: Double?, jumlahTanaman: Int?, populasiPerHa: Int): String {
    val hasil = mutableListOf<String>()
    if (luasM2 != null && luasM2 > 0) {
        val kg = kgPerHa * luasM2 / 10000.0
        hasil.add(if (kg >= 1.0) "${kg.fmtID(2)} kg" else formatBeratGram(kg * 1000.0))
    }
    if (jumlahTanaman != null && jumlahTanaman > 0 && populasiPerHa > 0) {
        val gramPerTanaman = kgPerHa * 1000.0 / populasiPerHa
        hasil.add("${formatBeratGram(gramPerTanaman)}/tanaman")
    }
    if (hasil.isEmpty()) return "${kgPerHa.fmtID(0)} kg/ha"
    return hasil.joinToString(" • ")
}

/** Kalender tanam: bulan-bulan (1-12) yang umumnya cocok untuk mulai tanam + catatan musim. */
object KalenderDB {
    val data: Map<String, Pair<String, List<Int>>> = mapOf(
        "padi" to ("Musim hujan dan awal kemarau — butuh air banyak" to listOf(10, 11, 12, 1, 3, 4, 5)),
        "jagung" to ("Awal musim hujan atau akhir kemarau" to listOf(2, 3, 4, 8, 9, 10)),
        "kedelai" to ("Kemarau awal, tanah lembap tidak tergenang (sering setelah panen padi)" to listOf(3, 4, 5, 6)),
        "cabai-merah" to ("Akhir musim hujan atau awal kemarau — hindari puncak hujan (rawan penyakit)" to listOf(3, 4, 5, 8, 9)),
        "cabai-rawit" to ("Akhir musim hujan atau awal kemarau, lebih bandel dari cabai merah" to listOf(3, 4, 5, 8, 9, 10)),
        "tomat" to ("Musim kemarau — buah tidak mudah busuk dan penyakit daun lebih ringan" to listOf(4, 5, 6, 7, 8)),
        "bawang-merah" to ("Musim kemarau — umbi peka genangan dan hujan" to listOf(4, 5, 6, 7, 8, 9)),
        "mentimun" to ("Sepanjang tahun, terbaik awal hujan dan awal kemarau" to listOf(2, 3, 4, 5, 8, 9, 10, 11)),
        "paria" to ("Awal kemarau dan awal hujan — butuh sinar penuh dan lanjaran" to listOf(3, 4, 5, 9, 10, 11)),
        "labu-madu" to ("Musim kemarau — buah tidak mudah busuk" to listOf(4, 5, 6, 7, 8)),
        "semangka" to ("Musim kemarau — manis maksimal, penyakit lebih ringan" to listOf(4, 5, 6, 7, 8)),
        "melon" to ("Musim kemarau — hindari hujan saat pembesaran buah" to listOf(4, 5, 6, 7, 8)),
        "sawi" to ("Sepanjang tahun, terbaik musim kemarau dengan penyiraman cukup" to listOf(3, 4, 5, 6, 7, 8, 9))
    )
    fun musimBulan(bulan: Int): String = if (bulan in listOf(10, 11, 12, 1, 2, 3, 4)) "Musim Hujan" else "Musim Kemarau"
}

/** Diagnosa gejala sederhana berbasis aturan — bahan belajar, bukan pengganti penyuluh. */
data class Gejala(
    val nama: String, val ikon: String,
    val kemungkinan: String, val tindakan: String
)

object GejalaDB {
    val semua: List<Gejala> = listOf(
        Gejala("Daun menguning merata", "\uF06C",
            "Kekurangan nitrogen (N), atau akar tergenang sehingga penyerapan hara terganggu.",
            "Beri pupuk sumber N (sesuai jadwal: NPK/KNO3) sebagai susulan. Perbaiki drainase, jangan biarkan lahan becek."),
        Gejala("Daun kuning di antara tulang daun", "\uF06C",
            "Kekurangan magnesium (Mg) atau besi (Fe) — sering di tanah masam atau terlalu sering dipupuk K tinggi.",
            "Tabur kapur dolomit bila tanah masam. Beri NPK seimbang, hindari KCl berlebihan sementara."),
        Gejala("Bercak cokelat atau hitam pada daun", "\uF06E",
            "Penyakit bercak daun atau antraknosa (jamur) — menyebar cepat di musim hujan dan daun basah lama.",
            "Buang dan musnahkan daun atau buah sakit (jangan dikompos di lahan), atur jarak dan sirkulasi, fungisida sesuai label bila serangan meluas."),
        Gejala("Daun berlubang atau bekas gigitan", "\uF188",
            "Hama pengunyah: ulat grayak, ulat buah, atau belalang.",
            "Cek bagian bawah daun pagi atau sore, ambil manual bila sedikit. Bila ambang terlampaui pakai pestisida selektif sesuai label dan bergilir bahan aktif."),
        Gejala("Tanaman layu", "\uF2C9",
            "Bila hanya siang dan pulih sore: kekurangan air. Bila layu terus dan pangkal batang berlendir atau berbau: layu bakteri. Bila batang cokelat kering: layu fusarium (jamur tanah).",
            "Siram cukup dan cek kelembapan. Tanaman layu bakteri atau fusarium: cabut + musnahkan jauh dari lahan, jangan tanam sefamili di petak itu dulu, perbaiki drainase."),
        Gejala("Daun keriting dan mengecil", "\uF188",
            "Sering virus yang dibawa kutu daun, thrips, atau kutu kebul, atau kelebihan herbisida.",
            "Tanaman terinfeksi parah dicabut. Kendalikan serangga vektor (perangkap kuning, pestisida selektif), cabut gulma inang di sekitar lahan."),
        Gejala("Bunga banyak rontok", "\uF043",
            "Air tidak stabil (kering lalu basah berlebihan), kekurangan K atau boron, atau suhu ekstrem.",
            "Jaga penyiraman teratur, beri KNO3 atau MKP lewat kocor sesuai kalkulator, pasang mulsa agar kelembapan stabil."),
        Gejala("Ujung buah busuk (tomat atau cabai)", "\uF5D1",
            "Busuk ujung buah (blossom end rot) — kekurangan kalsium di buah, biasanya karena air tidak stabil, bukan selalu karena tanah miskin Ca.",
            "Stabilkan penyiraman, beri dolomit atau sumber kalsium saat olah tanah, hindari pupuk N berlebihan yang memacu daun."),
        Gejala("Pertumbuhan kerdil", "\uF4D8",
            "Tanah padat atau masam, pupuk dasar kurang, atau akar terganggu (genangan, nematoda).",
            "Gemburkan tanah, cek pH (target 5,5–7), tambah pupuk kandang atau kompos matang, lalu susulan NPK sesuai jadwal umur tanaman.")
    )
}

/** Organisme Pengganggu Tanaman (OPT): hama & penyakit utama + pencegahan/pengendalian. */
data class Opt(
    val nama: String,
    val jenis: String,          // "Hama" / "Penyakit"
    val foto: Int = 0,
    val sasaran: String,
    val gejala: String,
    val pencegahan: String,
    val pengendalian: String,
    val ilmiah: String = "",    // nama ilmiah (Latin)
    val catatan: String = ""    // catatan lapangan
)

object OptDB {
    val semua: List<Opt> = listOf(
        Opt("Wereng Batang Cokelat", "Hama", R.drawable.opt_wereng, "Padi",
            "Rumpun menguning lalu mengering seperti terbakar (hopperburn), sering mulai dari petak atau bagian rumpun tertentu. Embun madu dapat memicu jelaga. Nimfa dan dewasa mengisap cairan di pangkal rumpun — dewasa berwarna cokelat (ada bentuk bersayap panjang dan pendek), nimfa lebih kecil belum bersayap sempurna. Juga dapat menularkan virus kerdil hampa atau kerdil rumput.",
            "Varietas yang sesuai anjuran wilayah setempat, tanam serempak, hindari pemupukan nitrogen berlebihan.",
            "Pantau pangkal rumpun berkala (ketuk rumpun di atas air atau alas untuk melihat nimfa dan dewasa). Jaga musuh alami (laba-laba, kumbang dan kepik predator), hindari penyemprotan rutin. Bila populasi melewati ambang kendali lokal, gunakan insektisida terdaftar yang selektif sesuai rekomendasi POPT dan label. Rotasikan kelompok cara kerja.",
            ilmiah = "Nilaparvata lugens",
            catatan = "Jangan menyemprot hanya karena melihat satu-dua individu. Pertimbangkan kepadatan, umur tanaman, varietas, musuh alami dan ambang kendali lokal."),
        Opt("Penggerek Batang Padi", "Hama", R.drawable.opt_penggerek, "Padi",
            "Fase vegetatif muncul sundep: daun tengah atau pucuk mengering dan mudah dicabut. Fase generatif muncul beluk: malai putih atau hampa, gabah tidak terisi. Batang berlubang dan ada kotoran gerekan. Ngengat dewasa kuning pucat. Larva krem-kekuningan hidup di dalam batang. Telur berkelompok pada daun ditutupi sisik atau bulu.",
            "Tanam serempak, sanitasi sisa tanaman dan ratun sesuai rekomendasi setempat, amati kelompok telur sejak awal.",
            "Kumpulkan dan musnahkan kelompok telur atau bagian terserang bila masih memungkinkan. Pelihara parasitoid telur dan musuh alami. Hindari insektisida spektrum luas tanpa kebutuhan. Bila perlu, tindakan terdaftar dan tepat waktu berdasarkan stadia hama serta rekomendasi POPT.",
            ilmiah = "Scirpophaga incertulas (penggerek batang kuning)",
            catatan = "Larva di dalam batang — penyemprotan setelah larva masuk sering kurang efektif. Pencegahan dan deteksi dini sangat penting."),
        Opt("Walang Sangit", "Hama", R.drawable.opt_walang_sangit, "Padi",
            "Mengisap cairan bulir terutama fase berbunga hingga pengisian gabah: gabah hampa atau keriput, mutu beras turun, titik tusukan bercak kehitaman. Dewasa bertubuh ramping hijau kecokelatan, kaki dan antena panjang. Nimfa mirip dewasa tapi lebih kecil dan belum bersayap sempurna. Mengeluarkan bau khas saat terganggu.",
            "Tanam serempak dan panen tepat waktu. Kendalikan gulma rumput di pematang atau sekitar lahan (tempat singgah) tanpa merusak habitat musuh alami.",
            "Pantau sejak malai keluar sampai pengisian gabah. Tangkap mekanis pagi atau sore saat kurang aktif (jaring membantu di petak kecil). Pestisida hanya bila populasi atau kerusakan mencapai ambang kendali setempat dan sesuai label.",
            ilmiah = "Leptocorisa oratorius",
            catatan = "Kerusakan terpenting saat bulir terbentuk dan terisi — pengamatan diarahkan ke malai, bukan hanya daun."),
        Opt("Ulat Grayak Jagung (Fall Armyworm)", "Hama", R.drawable.opt_ulat_grayak, "Jagung",
            "Daun muda berlubang tidak beraturan, tepi terkoyak, ada kotoran larva seperti serbuk kasar di pucuk atau whorl. Serangan berat merusak titik tumbuh dan tongkol. Larva hijau-cokelat gelap bergaris memanjang. Kepala berpola huruf Y terbalik dan ruas abdomen ke-8 punya 4 titik gelap tersusun persegi (perlu kaca pembesar). Ngengat aktif malam hari.",
            "Rotasi tanaman, sanitasi sisa tanaman, pengelolaan gulma inang sesuai rekomendasi lokal.",
            "Periksa pucuk atau whorl rutin sejak muda. Ambil dan musnahkan kelompok telur dan larva pada serangan awal skala kecil. Manfaatkan musuh alami dan agens hayati terdaftar (parasitoid, Bacillus thuringiensis). Bila ambang tercapai: insektisida terdaftar efektif pada larva muda, arahkan ke pucuk, patuhi label dan rotasi cara kerja.",
            ilmiah = "Spodoptera frugiperda",
            catatan = "Larva instar awal jauh lebih mudah dikendalikan daripada larva besar yang bersembunyi di pucuk. Jangan mengandalkan kalender penyemprotan."),
        Opt("Thrips pada Cabai", "Hama", R.drawable.opt_thrips, "Cabai dan sayuran lain",
            "Daun muda mengeriting, menebal, berubah bentuk atau berwarna perunggu atau perak. Pucuk dan bunga rusak, buah muda berjaringan parut atau bercak (dapat mirip tungau atau gangguan fisiologis). Serangga sangat kecil dan ramping (±1 mm), betina cokelat tua-kehitaman bersayap sempit berumbai. Nimfa pucat kekuningan tak bersayap. Bersembunyi di bunga, pucuk dan bawah daun.",
            "Bibit sehat, sanitasi gulma inang, singkirkan bagian terserang berat. Perangkap perekat membantu pemantauan.",
            "Periksa pucuk, bunga dan bawah daun — ketuk di atas kertas putih untuk melihat yang jatuh. Konservasi predator dan agens hayati legal. Bila perlu: insektisida terdaftar sesuai label, rotasikan cara kerja, arahkan ke tempat hama bersembunyi.",
            ilmiah = "Thrips parvispinus (salah satu thrips penting pada cabai)",
            catatan = "Thrips sangat kecil — gejala saja tidak cukup memastikan spesies. Periksa dengan lup dan minta konfirmasi petugas bila ragu."),
        Opt("Kutu Daun", "Hama", R.drawable.opt_kutu_daun, "Cabai, mentimun, dan sayuran",
            "Daun muda menggulung dan keriting, tanaman kerdil, pucuk melemah. Embun madu membuat daun lengket dan ditumbuhi cendawan jelaga. Beberapa spesies menularkan virus. Serangga kecil lunak berbentuk buah pir (hijau, kuning, atau kehitaman), berkoloni di pucuk dan bawah daun, punya sepasang sifunkuli (tabung kecil) di belakang abdomen.",
            "Kendalikan gulma inang, hindari nitrogen berlebihan (pucuk terlalu lunak), lestarikan kumbang koksi, larva lalat bunga, lacewing dan parasitoid.",
            "Pantau pucuk dan bawah daun (catat koloni, semut dan musuh alami). Serangan ringan: pangkas bagian padat koloni atau semprot air terarah. Serangan berat: produk terdaftar sesuai komoditas dan target, ikuti label serta masa prapanen.",
            ilmiah = "Aphis gossypii (kutu daun kapas atau melon)",
            catatan = "Semut sering melindungi kutu daun karena embun madunya — keberadaan semut petunjuk untuk memeriksa koloni."),
        Opt("Kutu Kebul", "Hama", R.drawable.opt_kutu_kebul, "Cabai, tomat, kedelai dan hortikultura",
            "Daun menguning, tanaman melemah, embun madu menimbulkan jelaga. Populasi tinggi menurunkan vigor. Vektor penting berbagai virus tanaman (termasuk kelompok virus keriting kuning). Dewasa sangat kecil putih seperti ngengat mini, sayap berserbuk lilin. Nimfa pipih oval menempel di bawah daun seperti sisik kecil.",
            "Bibit sehat, cabut tanaman sumber virus sesuai arahan setempat, kendalikan gulma inang. Mulsa reflektif atau penghalang fisik bila sesuai.",
            "Periksa bawah daun (daun muda-tengah). Perangkap kuning untuk pemantauan, bukan satu-satunya dasar keputusan. Konservasi parasitoid nimfa (Encarsia atau Eretmocerus) dan predator. Bila perlu: insektisida terdaftar efektif terhadap stadia sasaran, rotasikan cara kerja, patuhi label.",
            ilmiah = "Bemisia tabaci",
            catatan = "Penularan virus dapat terjadi sebelum gejala terlihat — pencegahan masuknya vektor dan bibit sehat sangat penting."),
        Opt("Lalat Buah", "Hama", R.drawable.opt_lalat_buah, "Jambu, mangga, cabai dan buah-buahan",
            "Titik tusukan atau bercak pada kulit buah, jaringan sekitar tusukan melunak, buah membusuk dan gugur. Dibelah: daging buah berisi larva dan lorong makan. Dewasa kekuningan-cokelat berpola gelap pada toraks dan abdomen, sayap bening berpola. Larva belatung putih-krem tanpa kaki di dalam buah.",
            "Bungkus buah pada fase tepat, panen tepat waktu, pangkas tajuk agar sirkulasi baik, koordinasikan pengendalian satu hamparan.",
            "Kumpulkan buah terserang dan gugur setiap hari, musnahkan sesuai anjuran petugas (penguburan cukup dalam atau pemusnahan tertutup) — jangan dibiarkan di kebun. Perangkap atraktan sesuai spesies (mis. metil eugenol untuk beberapa Bactrocera jantan) untuk pemantauan atau penekanan populasi — bukan pengganti sanitasi. Umpan beracun atau insektisida hanya bila terdaftar dan sesuai petunjuk teknis.",
            ilmiah = "Bactrocera dorsalis (kompleks lalat buah)",
            catatan = "Atraktan bersifat khusus spesies dan jenis kelamin — satu jenis perangkap belum tentu efektif untuk semua lalat buah."),
        Opt("Antraknosa (Patek)", "Penyakit", R.drawable.opt_antraknosa, "Cabai, tomat dan tanaman buah",
            "Bercak cokelat kehitaman pada buah, kemudian membesar, mengering, dan membusuk.",
            "Gunakan benih sehat. Atur jarak tanam agar sirkulasi udara baik. Hindari penyiraman yang membasahi daun dan buah secara berlebihan.",
            "Buang buah yang terinfeksi. Gunakan fungisida yang terdaftar sesuai petunjuk apabila diperlukan.",
            ilmiah = "Penyebab: Jamur Colletotrichum spp."),
        Opt("Layu Fusarium", "Penyakit", R.drawable.opt_layu_fusarium, "Tomat, cabai, melon dan tanaman lain",
            "Daun menguning, tanaman layu meskipun tanah cukup air, kemudian dapat mati. Pada beberapa kasus pembuluh batang berubah kecokelatan.",
            "Gunakan varietas tahan. Rotasi tanaman dengan tanaman bukan inang. Perbaiki drainase lahan. Gunakan benih dan media tanam sehat.",
            "Cabut dan musnahkan tanaman yang terinfeksi berat.",
            ilmiah = "Penyebab: Jamur Fusarium oxysporum"),
        Opt("Busuk Daun", "Penyakit", R.drawable.opt_busuk_daun, "Tomat dan kentang",
            "Bercak basah berwarna hijau tua hingga cokelat pada daun, kemudian jaringan daun mengering dan membusuk.",
            "Jaga kebersihan lahan. Hindari kelembapan berlebihan. Gunakan varietas tahan jika tersedia.",
            "Buang bagian tanaman yang terinfeksi. Gunakan fungisida yang sesuai dan terdaftar.",
            ilmiah = "Penyebab: Phytophthora infestans (organisme mirip jamur)"),
        Opt("Embun Tepung", "Penyakit", R.drawable.opt_embun_tepung, "Melon, labu, pare dan labu-labuan",
            "Lapisan putih seperti tepung pada permukaan daun. Daun menguning, mengering, dan pertumbuhan tanaman terganggu.",
            "Jaga jarak tanam. Gunakan varietas tahan.",
            "Pangkas daun yang terinfeksi berat. Lakukan pengendalian dengan fungisida yang sesuai jika diperlukan.",
            ilmiah = "Penyebab: Jamur kelompok Erysiphales"),
        Opt("Blas pada Padi", "Penyakit", R.drawable.opt_blast, "Padi",
            "Bercak belah ketupat pada daun dengan bagian tengah keabu-abuan dan tepi kecokelatan. Serangan pada leher malai menyebabkan bulir hampa.",
            "Gunakan varietas padi tahan blas. Pupuk nitrogen secara berimbang. Kelola air sawah dengan baik. Lakukan pengamatan rutin.",
            "Gunakan fungisida sesuai rekomendasi jika diperlukan.",
            ilmiah = "Penyebab: Jamur Magnaporthe oryzae"),
        Opt("Rebah Semai (Damping-off)", "Penyakit", R.drawable.opt_rebah_semai, "Bibit Sayuran dan Hortikultura",
            "Menyerang sebelum atau sesudah kecambah muncul: batang pangkal bibit membusuk dan akhirnya rebah. Batang pangkal menyempit berwarna coklat atau hitam. Bibit tiba-tiba roboh meski sebelumnya tampak sehat. Permukaan tanah berjamur atau berbau lembap busuk. Kecambah gagal muncul karena busuk sebelum menembus permukaan tanah. Jamur penyebabnya hidup di tanah, sisa tanaman, atau air yang tergenang.",
            "Media semai steril (cocopeat, sekam bakar, tanah dikukus). Drainase baik dan hindari genangan. Penyiraman secukupnya. Beri jarak antar bibit. Benih berkualitas dan tidak kadaluarsa. Jaga kebersihan tray, alat dan lingkungan persemaian.",
            "Semprotkan fungisida hayati seperti Trichoderma harzianum untuk menekan jamur patogen.",
            ilmiah = "Penyebab: Jamur tanah Pythium spp., Rhizoctonia solani, Fusarium spp.",
            catatan = "Pencegahan paling efektif — bibit yang sudah terinfeksi sulit diselamatkan."),
        Opt("Virus Kuning (Gemini)", "Penyakit", R.drawable.opt_virus_kuning, "Cabai dan tomat",
            "Vein clearing atau klorosis pada tulang daun. Daun muda mengecil, menguning cerah dan menggulung ke atas (cupping). Daun menebal, mosaik klorosis, pucuk cekung dan mengkerut. Tanaman kerdil, tidak berbunga atau berbuah bila infeksi sejak vegetatif. Infeksi berat menguning total.",
            "Sanitasi dan tindakan awal. Penggunaan benih dan kultur teknis (benih tahan virus).",
            "Pengendalian vektor kutu kebul. Pengendalian hayati dan nabati.",
            ilmiah = "Penyebab: Geminivirus (Begomovirus), ditularkan kutu kebul Bemisia tabaci",
            catatan = "Penularan hanya melalui kutu kebul — kendalikan vektornya sejak bibit."),
        Opt("Hawar Daun Bakteri (Kresek)", "Penyakit", R.drawable.opt_hawar, "Padi",
            "Tepi daun mengering bergelombang kuning keabu-abuan dari ujung, daun seperti terbakar. Tanaman muda bisa mati (kresek).",
            "Benih sehat, sanitasi jerami sakit, hindari luka saat pindah tanam, varietas tahan.",
            "Kurangi genangan dan pupuk N, semprot bakterisida berbahan tembaga. Tanaman parah dicabut.",
            ilmiah = "Penyebab: Bakteri Xanthomonas oryzae pv. oryzae")
    )
}

/** Alur budidaya: tahapan umum dari benih sampai pascapanen. */
data class TahapBudidaya(
    val nama: String,
    val foto: Int = 0,
    val ringkasan: String,
    val langkah: List<String>
)

object AlurDB {
    val semua: List<TahapBudidaya> = listOf(
        TahapBudidaya("1. Pemilihan Benih Berkualitas", R.drawable.alur_benih,
            "Tahap awal yang sangat menentukan keberhasilan budidaya: mendapatkan tanaman sehat, seragam, dan berpotensi hasil baik.",
            listOf(
                "Varietas sesuai kondisi lingkungan. Daya kecambah dan vigor baik.",
                "Bebas hama dan penyakit. Kemurnian varietas baik.",
                "Identitas atau informasi benih jelas — gunakan benih bersertifikat bila tersedia."
            )),
        TahapBudidaya("2. Penyemaian Benih", R.drawable.alur_persemaian,
            "Menumbuhkan benih hingga menjadi bibit siap pindah ke lahan. Siapkan tray semai, media tanam, air bersih, alat penyiram dan naungan.",
            listOf(
                "Peralatan dan bahan: benih, tray semai atau wadah persemaian, media tanam, air bersih, alat penyiram, naungan persemaian.",
                "Siapkan tempat persemaian bersih. Media gembur dan drainase baik. Isi tray atau wadah dengan media semai.",
                "Tanam benih sesuai kedalaman anjuran jenis tanaman. Siram secukupnya. Tempatkan di lingkungan sesuai. Amati pertumbuhan setiap hari. Pisahkan bibit tidak normal atau terserang penyakit.",
                "Kriteria bibit siap tanam: pertumbuhan sehat dan seragam, batang kokoh, daun berwarna normal, akar berkembang baik, tidak bergejala hama atau penyakit, jumlah daun dan umur sesuai jenis tanaman (tomat dan cabai dipindah setelah beberapa daun sejati)."
            )),
        TahapBudidaya("3. Pengolahan Tanah atau Lahan", R.drawable.alur_olah_lahan,
            "Mempersiapkan lahan agar sesuai untuk pertumbuhan: struktur tanah baik, aerasi dan drainase lancar, gulma berkurang.",
            listOf(
                "Bersihkan lahan dari gulma, sampah dan sisa tanaman sakit. Olah dengan cangkul atau traktor. Gemburkan tanah.",
                "Perbaiki saluran drainase. Buat bedengan (contoh hortikultura: lebar 100–120 cm, tinggi 20–40 cm, jarak antarbedengan 30–50 cm).",
                "Tambahkan bahan organik atau pupuk dasar sesuai kebutuhan. Periksa pH tanah."
            )),
        TahapBudidaya("4. Pemupukan Dasar", R.drawable.alur_pupuk_dasar,
            "Menyediakan unsur hara untuk awal pertumbuhan. Dosis sebaiknya berdasarkan analisis tanah atau rekomendasi setempat — hindari berlebihan.",
            listOf(
                "Kompos dan pupuk kandang matang: menambah bahan organik, memperbaiki struktur dan kesuburan tanah.",
                "NPK: menyediakan nitrogen, fosfor dan kalium. Dolomit: mengoreksi tanah masam + memasok Ca dan Mg.",
                "Pilih pupuk sesuai kebutuhan tanaman dan kondisi tanah. Sebarkan merata sesuai dosis. Campurkan ke tanah bila sesuai jenisnya."
            )),
        TahapBudidaya("5. Penanaman atau Pindah Tanam", R.drawable.alur_tanam,
            "Memasukkan benih atau memindahkan bibit ke lahan budidaya dengan hati-hati agar akar tidak rusak.",
            listOf(
                "Lahan siap. Buat lubang tanam sesuai ukuran perakaran. Letakkan bibit, tutup akar dengan tanah, padatkan ringan di pangkal. Siram setelah tanam.",
                "Jarak tanam sesuai varietas dan sistem budidaya. Waktu tanam pagi atau sore hari.",
                "Gunakan bibit sehat. Sesuaikan penanaman dengan kondisi cuaca."
            )),
        TahapBudidaya("6. Pemeliharaan Tanaman", R.drawable.alur_pemeliharaan,
            "Menjaga pertumbuhan tetap optimal sejak penanaman hingga menjelang panen.",
            listOf(
                "Penyiraman: air sesuai kebutuhan tanaman, jaga kelembapan tanah, hindari kekeringan dan genangan, sesuaikan frekuensi dengan cuaca dan jenis tanah.",
                "Penyiangan gulma: bersihkan rumput liar untuk mengurangi persaingan unsur hara, air dan cahaya.",
                "Penyulaman: ganti tanaman mati atau tumbuh tidak normal dengan bibit berumur dan ukuran relatif seragam, sedini mungkin agar pertumbuhan seragam.",
                "Pemupukan susulan: sesuai fase pertumbuhan dan kebutuhan hara, hindari berlebihan (hitung dosisnya di Kalkulator Dosis).",
                "Pemangkasan: buang bagian yang tidak diperlukan atau sakit/rusak, atur pertumbuhan tanaman tertentu.",
                "Pemasangan ajir atau lanjaran: penyangga agar batang tidak mudah roboh dan membantu mengatur pertumbuhan."
            )),
        TahapBudidaya("7. Pengendalian OPT", R.drawable.alur_kendali_opt,
            "Mengendalikan hama (ulat, kutu daun, thrips, lalat buah), penyakit (antraknosa, layu fusarium, embun tepung) dan gulma dengan prinsip Pengendalian Hama Terpadu (PHT).",
            listOf(
                "Mekanis: ambil atau buang hama dan bagian tanaman sakit. Kultur teknis: rotasi, sanitasi, atur jarak tanam.",
                "Biologis: musuh alami atau agens hayati. Fisik: perangkap atau penghalang.",
                "Kimiawi: pestisida terdaftar sesuai sasaran dan label — jangan rutin tanpa pengamatan dan alasan jelas (lihat menu Organisme Perusak Tanaman)."
            )),
        TahapBudidaya("8. Panen", R.drawable.alur_panen,
            "Mengambil hasil saat mencapai kematangan sesuai tujuan: umur varietas, ukuran standar, warna dan kematangan sesuai, kualitas baik, tanpa kerusakan berat.",
            listOf(
                "Kriteria siap panen: umur sesuai karakteristik varietas. Ukuran hasil memenuhi standar. Warna dan tingkat kematangan sesuai. Kualitas baik. Tidak menunjukkan kerusakan berat.",
                "Langkah: tentukan waktu panen tepat. Siapkan alat bersih. Panen hati-hati agar hasil tidak rusak. Pisahkan hasil sehat dan rusak. Gunakan wadah bersih. Hindari penumpukan berlebihan. Pindahkan ke tempat penanganan pascapanen.",
                "Contoh indikator: tomat dan cabai dari warna buah sesuai tujuan. Melon dari aroma, warna kulit, jaring dan indikator varietas. Semangka dari ciri kematangan varietas. Pare dari ukuran optimal dan warna varietas. Labu madu saat kulit mengeras dan matang fisiologis. Sawi saat daun dan tajuk mencapai ukuran panen. Padi saat bulir mencapai kematangan panen."
            )),
        TahapBudidaya("9. Penanganan Pascapanen", R.drawable.alur_pascapanen,
            "Seluruh kegiatan setelah panen hingga siap disimpan atau dipasarkan — kesalahan penanganan menurunkan kualitas hasil.",
            listOf(
                "Pengumpulan: di tempat bersih, hindari sinar matahari langsung terlalu lama, wadah yang sesuai.",
                "Sortasi: pisahkan berdasarkan kondisi fisik (sehat, rusak, terserang penyakit, cacat). Grading: kelompokkan berdasarkan ukuran, berat, warna, bentuk dan tingkat kematangan.",
                "Pembersihan: bersihkan kotoran. Air sesuai persyaratan keamanan pangan bila dicuci. Keringkan hasil yang tidak boleh disimpan basah.",
                "Pengemasan: kemasan bersih, sesuai komoditas, melindungi dari benturan, beri informasi atau identitas produk bila diperlukan.",
                "Penyimpanan: suhu dan kelembapan sesuai komoditas, tempat bersih, hindari kontaminasi, prinsip FIFO (masuk dulu keluar dulu).",
                "Distribusi dan pemasaran: transportasi bersih, hindari benturan selama pengangkutan, jaga kualitas selama perjalanan."
            ))
    )
}
