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

    /** Kirim notifikasi contoh sekarang juga (untuk tombol Tes Notifikasi). */
    fun tesNotifikasi(context: Context) {
        buatChannel(context)
        val bukaApp = PendingIntent.getActivity(
            context, 999001,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Waktunya pupuk: Contoh — Petak 1")
            .setContentText("Ini notifikasi tes. Contoh aslinya: Padi — Pemupukan Dasar (umur 0 HST): NPK 150 kg/ha")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Ini notifikasi tes. Nanti di hari pemupukan, isinya seperti ini: Padi — Pemupukan Dasar (umur 0 HST): NPK 150 kg/ha"))
            .setContentIntent(bukaApp)
            .setAutoCancel(true)
            .build()
        if (!izinNotifAda(context)) return
        try { NotificationManagerCompat.from(context).notify(999001, notif) } catch (e: Exception) { return }
        id.autodosingagro.data.Store(context).catatRiwayatNotif(
            "Waktunya pupuk: Contoh — Petak 1 (tes)",
            "Ini notifikasi tes. Contoh aslinya: Padi — Pemupukan Dasar (umur 0 HST): NPK 150 kg/ha")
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
        }
    }
}
