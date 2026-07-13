package com.govorun.lite.util

import android.content.Context
import com.govorun.lite.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * File-based journal, capped at MAX_LINES, trimmed from the top on overflow.
 *
 * Disabled entirely in release builds — release users can't read this file
 * (no run-as on non-debuggable APKs, no in-app viewer), and the log
 * occasionally captures 40-char snippets of recognised text when the
 * user's dictionary fires. Keeping it off in release is a privacy win
 * for zero practical loss: only a rooted attacker could ever read it,
 * and even then only the last ~30-50 dictation events. In debug builds
 * we keep writing — we (the developer) actually use the file via
 * `run-as` to diagnose flow during development.
 *
 * If you ever need diagnostic data from a release user, the right move
 * is an opt-in toggle in Settings + a "share log" button — not always-on
 * file logging.
 */
object AppLog {

    private const val FILE_NAME = "app_log.txt"
    // Raised from 500 while diagnosing the foldable cover-screen bubble bug:
    // the service is very chatty (windows-changed events on notificationTimeout
    // 100ms, per-show "Service: bubbleShow=..." lines), so a fold/unfold's
    // ~15 diagnostic lines would be trimmed out of a 500-line window within
    // seconds of normal use — lost exactly when we go to read them. 5000 gives
    // a comfortable margin to capture a fold cycle. Restore to 500 once the
    // cover-screen investigation is closed.
    private const val MAX_LINES = 5000
    // Trim is O(file) — it reads every line. We must NOT pay that on every
    // append: at MAX_LINES=5000 that would be a ~400 KB read per log line on
    // the main thread, and the service logs on each 100 ms window-change event
    // (a burst precisely when the device folds — the diagnostic would distort
    // what it measures). Instead we trim only once the file grows past this
    // byte budget, gated by a cheap length() stat. The line cap is therefore
    // approximate — the file may briefly exceed MAX_LINES between trims — which
    // is fine for a diagnostic journal. Sized above MAX_LINES's nominal
    // footprint (~5000 lines × ~80 B ≈ 400 KB) so trims stay infrequent.
    private const val TRIM_TRIGGER_BYTES = 1_000_000L

    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    fun log(ctx: Context, message: String) {
        if (!BuildConfig.DEBUG) return
        try {
            val file = File(ctx.filesDir, FILE_NAME)
            val line = "${timeFormat.format(Date())}  $message\n"
            file.appendText(line)
            // length() is a stat, not a read — keeps the per-line cost O(1).
            // The expensive full-file trim runs only when the budget is passed.
            if (file.length() > TRIM_TRIGGER_BYTES) trimIfNeeded(file)
        } catch (_: Exception) {
        }
    }

    fun read(ctx: Context): String {
        val file = File(ctx.filesDir, FILE_NAME)
        return if (file.exists()) file.readText() else ""
    }

    fun clear(ctx: Context) {
        File(ctx.filesDir, FILE_NAME).delete()
    }

    private fun trimIfNeeded(file: File) {
        if (!file.exists()) return
        val lines = file.readLines()
        if (lines.size > MAX_LINES) {
            file.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
        }
    }
}
