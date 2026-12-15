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
import id.autodosingagro.data.Store
import id.autodosingagro.data.TanamanDB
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
        if (!store.pengingatAktif()) { store.simpanCodes(emptyList()); return }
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
                val isi = "${t.nama} — ${app.label} (umur ${app.hst} HST): " +
                    app.pupuk.joinToString { p -> "${p.nama} ${"%.0f".format(p.kgPerHa)} kg/ha" }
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
    }

    /**
     * Pengingat sekali jalan dari jawaban AgroTech-G (tombol Jadwalkan).
     * Jalur terpisah dari pengingat pupuk berkala: kode alarm negatif unik,
     * tidak masuk daftar codes berkala sehingga tidak ikut terhapus saat
     * jadwalkanUlang(). Bila jamnya sudah lewat hari ini, digeser 1 menit.
     */
    fun jadwalkanSekali(context: Context, tanggal: LocalDate, judul: String, isi: String): Boolean {
        return try {
            buatChannel(context)
            val store = Store(context)
            val jamMenit = store.pengingatJam()
            var waktu = LocalDateTime.of(tanggal, LocalTime.of(jamMenit / 60, jamMenit % 60))
            if (waktu.isBefore(LocalDateTime.now())) waktu = LocalDateTime.now().plusMinutes(1)
            val trigger = waktu.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val code = -(1000 + (System.currentTimeMillis() % 1_000_000L).toInt())
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = pendingIntent(context, code, judul, isi)
            val bolehExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (bolehExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            true
        } catch (e: Exception) { false }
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

    fun jadwalkanUlang(context: Context) {
        try {
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = pendingIntent(context)
            am.cancel(pi)
            if (!Store(context).cuacaEkstremAktif()) return
            buatChannel(context)
            var waktu = LocalDateTime.of(LocalDate.now(), LocalTime.of(6, 0))
            if (waktu.isBefore(LocalDateTime.now())) waktu = waktu.plusDays(1)
            val trigger = waktu.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, trigger,
                AlarmManager.INTERVAL_DAY, pi)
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
                val lokasi = store.cuacaLokasi()
                val url = "https://api.open-meteo.com/v1/forecast?latitude=${lokasi.lat}" +
                    "&longitude=${lokasi.lon}" +
                    "&daily=weather_code,temperature_2m_max,precipitation_sum," +
                    "precipitation_probability_max&forecast_days=1&timezone=auto"
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 10000; conn.readTimeout = 10000
                conn.setRequestProperty("User-Agent", "AutoDosingAgro")
                if (conn.responseCode !in 200..299) return@Thread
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
                    isi = "Prakiraan di ${lokasi.nama}: hujan lebat (perkiraan ${"%.0f".format(hujanMm)} mm, " +
                        "peluang $peluang%). Tunda pemupukan dan cek drainase petakmu."
                } else {
                    judul = "Peringatan panas ekstrem hari ini"
                    isi = "Prakiraan di ${lokasi.nama}: suhu tertinggi ${"%.0f".format(suhuMax)}°C. " +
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
        if (!PengingatPupuk.izinNotifAda(context)) return
        PengingatPupuk.buatChannel(context)
        val judul = intent.getStringExtra("judul") ?: "Pengingat Pupuk"
        val isi = intent.getStringExtra("isi") ?: ""
        val code = intent.getIntExtra("code", 1)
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
            PengingatPupuk.jadwalkanUlang(context)
            PeringatanCuaca.jadwalkanUlang(context)
        }
    }
}
