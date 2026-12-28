package com.cdr.analyzer

import android.app.Application
import android.content.Context
import android.util.Log
import com.cdr.analyzer.data.local.CdrDatabase
import com.cdr.analyzer.data.repository.CdrRepository
import java.io.PrintWriter
import java.io.StringWriter

class CdrAnalyzerApp : Application() {

    val database: CdrDatabase by lazy { CdrDatabase.getInstance(this) }
    val repository: CdrRepository by lazy { CdrRepository(database) }

    override fun onCreate() {
        super.onCreate()
        installCrashGuard()
    }

    private fun installCrashGuard() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = sw.toString().take(4000)
                getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CRASH, trace)
                    .putLong(KEY_LAST_CRASH_TIME, System.currentTimeMillis())
                    .commit()
                Log.e("CDR_CRASH_GUARD", "Fatal error captured", throwable)
            } catch (_: Throwable) {
                // ignore logging failures
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val CRASH_PREFS = "cdr_crash_guard"
        private const val KEY_LAST_CRASH = "last_crash_trace"
        private const val KEY_LAST_CRASH_TIME = "last_crash_time"

        fun getLastCrash(context: Context): String? =
            context.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST_CRASH, null)

        fun clearLastCrash(context: Context) {
            context.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_CRASH)
                .remove(KEY_LAST_CRASH_TIME)
                .apply()
        }
    }
}
