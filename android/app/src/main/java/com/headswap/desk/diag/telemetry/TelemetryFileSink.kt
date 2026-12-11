package com.headswap.desk.diag.telemetry

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * Opt-in local export of telemetry summaries as JSON lines (DB-P02 contract step 2).
 *
 * - Disabled unless the caller passes enabled = true; when disabled nothing is created or written.
 * - Writes only lines produced by [TelemetryCodec], re-checked against [LINE] before writing.
 * - Bounded: the current file rotates at [maxBytes]; at most [maxFiles] files are kept.
 * - Stays on the device: [directory] places files under noBackupFilesDir, which Android excludes
 *   from cloud backup and device transfer. There is no network, upload or automatic share here;
 *   sharing a file is a separate user action.
 */
class TelemetryFileSink(
    private val dir: File,
    private val enabled: Boolean,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val maxFiles: Int = DEFAULT_MAX_FILES,
) {
    init {
        require(maxBytes in 1_024L..16L * 1024 * 1024) { "maxBytes" }
        require(maxFiles in 1..8) { "maxFiles" }
    }

    /** Appends the summaries. Returns how many lines were written (0 when disabled). */
    fun append(summaries: List<MetricSummary>): Int {
        if (!enabled || summaries.isEmpty()) return 0
        val lines = summaries.map { TelemetryCodec.encode(it) }
        for (line in lines) check(LINE.matches(line)) { "Encoded line outside the telemetry format" }
        if (!dir.isDirectory && !dir.mkdirs()) return 0
        var written = 0
        for (line in lines) {
            val bytes = (line + "\n").toByteArray(Charsets.US_ASCII)
            val current = file(0)
            if (current.length() > 0 && current.length() + bytes.size > maxBytes) rotate()
            FileOutputStream(file(0), true).use { it.write(bytes) }
            written++
        }
        return written
    }

    /**
     * Copies every stored line, oldest file first, into [target] for a user-started share.
     * Re-checks each line against [LINE]; anything else is skipped. Returns the lines copied.
     */
    fun exportTo(target: File): Int {
        var copied = 0
        target.parentFile?.mkdirs()
        FileOutputStream(target, false).use { out ->
            for (f in files().reversed()) {
                f.forEachLine(Charsets.US_ASCII) { line ->
                    if (LINE.matches(line)) {
                        out.write((line + "\n").toByteArray(Charsets.US_ASCII))
                        copied++
                    }
                }
            }
        }
        if (copied == 0) target.delete()
        return copied
    }

    /** Existing export files, newest first. */
    fun files(): List<File> = (0 until maxFiles).map(::file).filter { it.isFile }

    /** Removes every export file; used when the user turns the export off or clears it. */
    fun clear() {
        for (i in 0 until MAX_FILES_LIMIT) file(i).delete()
    }

    private fun rotate() {
        file(maxFiles - 1).delete()
        for (i in maxFiles - 2 downTo 0) {
            val from = file(i)
            if (from.isFile) from.renameTo(file(i + 1))
        }
    }

    private fun file(index: Int) = File(dir, if (index == 0) "$BASE.jsonl" else "$BASE.$index.jsonl")

    companion object {
        const val DEFAULT_MAX_BYTES = 256L * 1024
        const val DEFAULT_MAX_FILES = 2
        private const val MAX_FILES_LIMIT = 8
        private const val BASE = "telemetry-v${TelemetrySchema.VERSION}"

        /** Fixed keys from the codec; values are enum names, integers or null. */
        val LINE = Regex("""\{("[A-Za-z0-9]+":("[A-Z0-9_]+"|-?\d+|null),)*("[A-Za-z0-9]+":("[A-Z0-9_]+"|-?\d+|null))\}""")

        /** App-private directory excluded from backup and device transfer. */
        fun directory(ctx: Context): File = File(ctx.noBackupFilesDir, "telemetry")
    }
}
