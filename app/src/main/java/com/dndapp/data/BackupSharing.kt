package com.dndapp.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sends a backup file through the share sheet (Drive, email, a chat app, Nearby Share). */
object BackupSharing {
    /** A file name like "party-sheet-backup-2026-12-12.json". */
    fun fullBackupName(now: Long = System.currentTimeMillis()): String =
        "party-sheet-backup-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))}.json"

    /** A file name like "ayla-party-sheet.json" for one character. */
    fun characterFileName(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "character" } + "-party-sheet.json"

    fun share(context: Context, text: String, fileName: String, title: String) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(text)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title))
    }
}
