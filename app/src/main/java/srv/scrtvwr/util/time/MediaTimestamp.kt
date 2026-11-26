package srv.scrtvwr.util.time

/**
 * The viewer's timestamp rule: epoch seconds third from the end of an underscore-separated
 * filename with at least four parts, otherwise the file's modification time in seconds.
 * Keep the filename value even when it is nonpositive; the viewer treats that as unknown.
 */
fun mediaTimestampSeconds(name: String, lastModifiedMillis: Long): Long {
    val parts = name.split("_")
    val fromName = if (parts.size >= 4) parts[parts.size - 3].toLongOrNull() else null
    return fromName ?: lastModifiedMillis / 1_000L
}
