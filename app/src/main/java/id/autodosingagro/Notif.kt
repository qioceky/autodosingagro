package id.autodosingagro

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.autodosingagro.data.PengingatSekali
import id.autodosingagro.data.Store
import id.autodosingagro.data.TanamanDB
import id.autodosingagro.data.fmtID
import id.autodosingagro.data.labelUmurHst
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Pengingat jadwal pupuk lewat notifikasi lokal (alarm jam 07.00 di hari aplikasi). */
object PengingatPupuk {
    const val CHANNEL_ID = "pengingat_pupuk"
    private const val PREF_CODES = "pengingat_codes"

    fun buatChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Pengingat Pupuk", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Notifikasi saat jadwal pemupukan tanamanmu tiba"
                    }
                )
            }
        }
    }

    fun izinNotifAda(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun pendingIntent(context: Context, code: Int, judul: String, isi: String): PendingIntent {
        val intent = Intent(context, PupukReceiver::class.java).apply {
            putExtra("judul", judul); putExtra("isi", isi); putExtra("code", code)
        }
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Batalkan semua alarm lama, lalu jadwalkan ulang dari data Tanaman Saya saat ini. */
    fun jadwalkanUlang(context: Context) {
        val store = Store(context)
        TanamanDB.kustom = store.loadKustom()
        val am = context.getSystemService(AlarmManager::class.java)
        // batalkan alarm sebelumnya
        val lama = store.prefsCodes()
        lama.forEach { code ->
            val pi = PendingIntent.getBroadcast(
                context, code, Intent(context, PupukReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) { am.cancel(pi); pi.cancel() }
        }
        if (!store.pengingatAktif()) { store.simpanCodes(emptyList()); pasangUlangPengingatSekali(context); return }
        buatChannel(context)
        val codes = mutableListOf<Int>()
        val hariIni = LocalDate.now()
        val jamMenit = store.pengingatJam()
        val jam = LocalTime.of(jamMenit / 60, jamMenit % 60)
        val h1Aktif = store.pengingatH1()

        fun pasang(tanggal: LocalDate, code: Int, judul: String, isi: String) {
            var waktu = LocalDateTime.of(tanggal, jam)
            if (waktu.isBefore(LocalDateTime.now())) {
                if (tanggal != hariIni) return
                // Hari ini tapi jamnya sudah lewat: kirim sekali saja, jangan berulang
                // setiap aplikasi dibuka.
                if (store.sudahNotif("$code:$tanggal")) return
                waktu = LocalDateTime.now().plusMinutes(1)
            }
            val trigger = waktu.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            try {
                val pi = pendingIntent(context, code, judul, isi)
                val bolehExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
                if (bolehExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                codes.add(code)
            } catch (e: Exception) { /* abaikan bila alarm gagal dipasang */ }
        }

        store.loadTanamanSaya().forEach { ts ->
            val t = TanamanDB.byId(ts.tanamanId) ?: return@forEach
            t.jadwal.forEach { app ->
                val tanggal = ts.tanggalTanam.plusDays(app.hst.toLong())
                if (tanggal.isBefore(hariIni)) return@forEach
                // Kode alarm unik per petak + aplikasi (hash, bukan potongan ID waktu)
                val code = ((ts.id * 31 + app.hst) % 900_000_000L).toInt().let { if (it < 0) -it else it } + 1
                val isi = "${t.nama} — ${app.label} (${labelUmurHst(app.hst)}): " +
                    app.pupuk.joinToString { p -> "${p.nama} ${p.kgPerHa.fmtID(0)} kg/ha" }
                pasang(tanggal, code, "Waktunya pupuk: ${ts.label}", isi)
                if (h1Aktif) {
                    val tglH1 = tanggal.minusDays(1)
                    if (!tglH1.isBefore(hariIni)) {
                        pasang(tglH1, code + 900_000_001, "Besok waktunya pupuk: ${ts.label}",
                            "Siapkan dari sekarang. Besok: $isi")
                    }
                }
            }
        }
        store.simpanCodes(codes)
        // Pengingat sekali-jalan ikut dipasang ulang (idempoten, code sama).
        pasangUlangPengingatSekali(context)
    }

    /** Hasil memasang pengingat sekali-jalan, untuk pesan jujur di UI. */
    enum class HasilJadwalSekali { TERPASANG, SUDAH_ADA, IZIN_DITOLAK, GAGAL }

    private fun waktuSekali(store: Store, tanggal: LocalDate): LocalDateTime {
        val jamMenit = store.pengingatJam()
        var waktu = LocalDateTime.of(tanggal, LocalTime.of(jamMenit / 60, jamMenit % 60))
        if (waktu.isBefore(LocalDateTime.now())) waktu = LocalDateTime.now().plusMinutes(1)
        return waktu
    }

    private fun pasangAlarmSekali(context: Context, p: PengingatSekali): Boolean {
        return try {
            buatChannel(context)
            val store = Store(context)
            val trigger = waktuSekali(store, p.tanggal)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = pendingIntent(context, p.code, p.judul, p.isi)
            val bolehExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (bolehExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            true
        } catch (e: Exception) { false }
    }

    /**
     * Pengingat sekali jalan dari jawaban AgroTech-G (tombol Jadwalkan).
     * Persisten di Store (kunci pengingat_sekali) sehingga dipasang ulang
     * sesudah boot; identik (tanggal+judul+isi) tidak didobelkan; izin
     * notifikasi ditolak dilaporkan apa adanya dan tidak disimpan, agar
     * bisa dicoba lagi sesudah izin diberikan. Bila jamnya sudah lewat
     * hari ini, digeser 1 menit.
     */
    fun jadwalkanSekaliHasil(
        context: Context, tanggal: LocalDate, judul: String, isi: String
    ): HasilJadwalSekali {
        if (!izinNotifAda(context)) return HasilJadwalSekali.IZIN_DITOLAK
        return try {
            val store = Store(context)
            val daftar = store.loadPengingatSekali()
            daftar.firstOrNull {
                it.tanggal == tanggal && it.judul == judul && it.isi == isi
            }?.let { lama ->
                // Sudah ada: pastikan alarmnya tetap terpasang, jangan dobel.
                return if (pasangAlarmSekali(context, lama)) HasilJadwalSekali.SUDAH_ADA
                       else HasilJadwalSekali.GAGAL
            }
            // Code negatif deterministik dari isi; hindari code cuaca -777001/-777002/-777003.
            var code = -1001 - ((tanggal.toString() + "|" + judul + "|" + isi)
                .hashCode().let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) } % 1_900_000)
            while (daftar.any { it.code == code } || code in listOf(-777001, -777002, -777003)) code--
            val baru = PengingatSekali(code, tanggal, judul, isi)
            store.tambahPengingatSekali(baru)
            if (pasangAlarmSekali(context, baru)) HasilJadwalSekali.TERPASANG
            else { store.hapusPengingatSekali(code); HasilJadwalSekali.GAGAL }
        } catch (e: Exception) { HasilJadwalSekali.GAGAL }
    }

    /** Kompatibilitas pemanggil lama: true bila terpasang / sudah ada. */
    fun jadwalkanSekali(context: Context, tanggal: LocalDate, judul: String, isi: String): Boolean =
        jadwalkanSekaliHasil(context, tanggal, judul, isi).let {
            it == HasilJadwalSekali.TERPASANG || it == HasilJadwalSekali.SUDAH_ADA
        }

    /**
     * Pasang ulang semua pengingat sekali-jalan yang belum lewat.
     * Dipanggil BootReceiver dan jadwalkanUlang(). Yang tanggalnya sudah
     * lewat dibuang; yang hari ini tapi jamnya lewat hanya dipasang
     * susulan (+1 menit) bila belum pernah terkirim hari ini.
     */
    fun pasangUlangPengingatSekali(context: Context) {
        try {
            val store = Store(context)
            val hariIni = LocalDate.now()
            val daftar = store.loadPengingatSekali()
            val masih = daftar.filter { !it.tanggal.isBefore(hariIni) }
            if (masih.size != daftar.size) store.simpanPengingatSekali(masih)
            masih.forEach { p ->
                val jamMenit = store.pengingatJam()
                val waktu = LocalDateTime.of(p.tanggal, LocalTime.of(jamMenit / 60, jamMenit % 60))
                if (waktu.isBefore(LocalDateTime.now()) &&
                    store.sudahNotif("${p.code}:${p.tanggal}")) return@forEach
                pasangAlarmSekali(context, p)
            }
        } catch (e: Exception) { }
    }
}

/**
 * Peringatan cuaca ekstrem pagi (~06.00, alarm tidak persis agar tidak
 * butuh izin exact alarm tambahan; sebagian HP bisa menundanya).
 * Receiver memeriksa prakiraan Open-Meteo lokasi tersimpan dan hanya
 * memberi notifikasi bila hujan lebat / panas ekstrem.
 */
object PeringatanCuaca {
    const val CHANNEL_ID = "cuaca_ekstrem"
    private const val CODE = -777001
    private const val CODE_SUSULAN = -777003

    fun buatChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Peringatan Cuaca Ekstrem",
                        NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Peringatan pagi bila prakiraan hujan lebat atau panas ekstrem"
                    }
                )
            }
        }
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, CODE, Intent(context, CuacaReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun pendingIntentSusulan(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, CODE_SUSULAN, Intent(context, CuacaReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /**
     * Jadwal harian 06.00. Bila aplikasi dibuka / HP baru boot sesudah
     * 06.00 dan cek hari ini belum dilakukan, cek hari ini TIDAK dibatalkan:
     * dipasang alarm susulan sekali-jalan sebentar lagi, sedangkan jadwal
     * berulang berikutnya tetap besok 06.00.
     */
    fun jadwalkanUlang(context: Context) {
        try {
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = pendingIntent(context)
            am.cancel(pi)
            val store = Store(context)
            if (!store.cuacaEkstremAktif()) { am.cancel(pendingIntentSusulan(context)); return }
            buatChannel(context)
            val sekarang = LocalDateTime.now()
            val jamHariIni = LocalDateTime.of(LocalDate.now(), LocalTime.of(6, 0))
            val mulaiBerulang = if (jamHariIni.isAfter(sekarang)) jamHariIni
                                else jamHariIni.plusDays(1)
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP,
                mulaiBerulang.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                AlarmManager.INTERVAL_DAY, pi)
            if (!jamHariIni.isAfter(sekarang) &&
                store.cuacaTerakhirDicek() != LocalDate.now()) {
                val susulan = sekarang.plusMinutes(2)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, susulan,
                    pendingIntentSusulan(context))
            }
        } catch (e: Exception) { }
    }
}

class CuacaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!PengingatPupuk.izinNotifAda(context)) return
        val pending = goAsync()
        Thread {
            try {
                val store = Store(context)
                if (!store.cuacaEkstremAktif()) return@Thread
                if (store.cuacaTerakhirDicek() == LocalDate.now()) return@Thread
                val lokasi = store.cuacaLokasi()
                val url = "https://api.open-meteo.com/v1/forecast?latitude=${lokasi.lat}" +
                    "&longitude=${lokasi.lon}" +
                    "&daily=weather_code,temperature_2m_max,precipitation_sum," +
                    "precipitation_probability_max&forecast_days=1&timezone=auto"
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 10000; conn.readTimeout = 10000
                conn.setRequestProperty("User-Agent", "AutoDosingAgro")
                if (conn.responseCode !in 200..299) return@Thread
                // Prakiraan berhasil diambil: hari ini dianggap sudah dicek
                // (walau tidak ekstrem) agar susulan tidak berulang.
                store.tandaiCuacaDicek()
                val d = org.json.JSONObject(conn.inputStream.bufferedReader().readText())
                    .getJSONObject("daily")
                val kode = d.getJSONArray("weather_code").optInt(0, 0)
                val suhuMax = d.getJSONArray("temperature_2m_max").optDouble(0, 0.0)
                val hujanMm = d.getJSONArray("precipitation_sum").optDouble(0, 0.0)
                val peluang = d.getJSONArray("precipitation_probability_max").optInt(0, 0)
                val hujanLebat = kode in listOf(65, 82, 95, 96, 99) || hujanMm >= 50.0 ||
                    (peluang >= 80 && hujanMm >= 20.0)
                val panasEkstrem = suhuMax >= 36.0
                if (!hujanLebat && !panasEkstrem) return@Thread
                val judul: String; val isi: String
                if (hujanLebat) {
                    judul = "Peringatan hujan lebat hari ini"
                    isi = "Prakiraan di ${lokasi.nama}: hujan lebat (perkiraan ${hujanMm.fmtID(0)} mm, " +
                        "peluang $peluang%). Tunda pemupukan dan cek drainase petakmu."
                } else {
                    judul = "Peringatan panas ekstrem hari ini"
                    isi = "Prakiraan di ${lokasi.nama}: suhu tertinggi ${suhuMax.fmtID(0)}°C. " +
                        "Siram pagi atau sore, hindari pemupukan di siang hari."
                }
                PeringatanCuaca.buatChannel(context)
                val bukaApp = PendingIntent.getActivity(context, -777002,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val notif = NotificationCompat.Builder(context, PeringatanCuaca.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle(judul).setContentText(isi)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(isi))
                    .setContentIntent(bukaApp).setAutoCancel(true).build()
                NotificationManagerCompat.from(context).notify(-777002, notif)
                store.catatRiwayatNotif(judul, isi)
            } catch (e: Exception) {
            } finally { pending.finish() }
        }.start()
    }
}

class PupukReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val judul = intent.getStringExtra("judul") ?: "Pengingat Pupuk"
        val isi = intent.getStringExtra("isi") ?: ""
        val code = intent.getIntExtra("code", 1)
        // Pengingat sekali-jalan selesai begitu alarmnya berbunyi, walau
        // izin notifikasi ditolak — agar tidak dipasang ulang tiap boot.
        if (code < 0) runCatching { Store(context).hapusPengingatSekali(code) }
        if (!PengingatPupuk.izinNotifAda(context)) return
        PengingatPupuk.buatChannel(context)
        val bukaApp = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, PengingatPupuk.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(judul)
            .setContentText(isi)
            .setStyle(NotificationCompat.BigTextStyle().bigText(isi))
            .setContentIntent(bukaApp)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(code, notif) } catch (e: Exception) { return }
        val store = id.autodosingagro.data.Store(context)
        store.tandaiNotif("$code:${LocalDate.now()}")
        store.catatRiwayatNotif(judul, isi)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Masing-masing dijaga sendiri: satu gagal (mis. data rusak)
            // tidak boleh menggagalkan pemasangan ulang yang lain.
            runCatching { PengingatPupuk.jadwalkanUlang(context) }
            runCatching { PengingatPupuk.pasangUlangPengingatSekali(context) }
            runCatching { PeringatanCuaca.jadwalkanUlang(context) }
        }
    }
}
