package ca.amandeep.bcbpscanner

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val originalFormat = DateTimeFormatter.ofPattern("uuuu:MM:dd").withResolverStyle(ResolverStyle.STRICT)
private val screenshot = Regex("""^Screenshot[ _-]*(\d{4})[-_]?(\d{2})[-_]?(\d{2})(?!\d)""", RegexOption.IGNORE_CASE)

internal fun screenshotDate(name: String): LocalDate? {
    val (year, month, day) = screenshot.find(name)?.destructured ?: return null
    return runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
}

// Selected content may come from a cloud provider with no EXIF or MediaStore columns.
// Never substitute the file modification time, which often records a download or edit.
internal fun ContentResolver.captureDate(uri: Uri): LocalDate? {
    val today = LocalDate.now()

    fun plausible(date: LocalDate) = date.year >= 1980 && date <= today.plusDays(1)
    val original = runCatching {
        openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let {
                LocalDate.parse(it.take(10), originalFormat)
            }
        }
    }.getOrNull()
    if (original != null && plausible(original)) return original

    fun column(name: String) = runCatching {
        query(uri, arrayOf(name), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndexOrThrow(name)) else null
        }
    }.getOrNull()

    // Reject unset dates and providers returning seconds instead of milliseconds.
    val taken = column(MediaStore.MediaColumns.DATE_TAKEN)?.toLongOrNull()?.takeIf { it > 0 }
        ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        ?.takeIf(::plausible)
    val named = column(OpenableColumns.DISPLAY_NAME)?.let(::screenshotDate)?.takeIf(::plausible)
    // A restored screenshot may have been indexed with its new download date.
    return if (named != null && (taken == null || named < taken)) named else taken
}
