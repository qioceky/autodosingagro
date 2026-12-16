package id.autodosingagro

import android.app.Application
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log crash lokal: stack trace + waktu + versi, tanpa data sensitif. */
object LogCrash {
    private const val MAKS_BERKAS = 5
    private const val MAKS_KARAKTER = 20000

    private fun folder(context: Context) = File(context.filesDir, "log-crash").apply { mkdirs() }

    fun pasang(context: Context) {
        val bawaan = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try { simpan(context.applicationContext, thread, error) } catch (_: Throwable) { }
            bawaan?.uncaughtException(thread, error)
        }
    }

    private fun simpan(context: Context, thread: Thread, error: Throwable) {
        val waktu = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val sw = StringWriter(); error.printStackTrace(PrintWriter(sw))
        val isi = "Waktu: $waktu\nVersi: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
            "Thread: ${thread.name}\nMapping: mapping-v${BuildConfig.VERSION_NAME}.txt (aset rilis GitHub)\n\n${sw.toString().take(MAKS_KARAKTER)}"
        val berkas = File(folder(context), "crash-${System.currentTimeMillis()}.txt")
        berkas.writeText(isi)
        folder(context).listFiles()?.sortedByDescending { it.lastModified() }
            ?.drop(MAKS_BERKAS)?.forEach { it.delete() }
    }

    fun terakhir(context: Context): String? =
        folder(context).listFiles()?.maxByOrNull { it.lastModified() }
            ?.let { runCatching { it.readText().take(MAKS_KARAKTER) }.getOrNull() }

    fun hapusSemua(context: Context) {
        folder(context).listFiles()?.forEach { it.delete() }
    }
}

class AgroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LogCrash.pasang(this)
    }
}
