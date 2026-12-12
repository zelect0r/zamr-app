package dev.zelect0r.zamr.data

/** Helpers for HTTP range/resume downloads. */
object DownloadRanges {

    private val CONTENT_RANGE_TOTAL = Regex("bytes \\d+-\\d+/(\\d+)")

    /**
     * Parses the total payload size from a `Content-Range: bytes start-end/total`
     * response header. Returns null when the header is absent or malformed.
     */
    fun totalFromContentRange(header: String?): Long? {
        if (header == null) return null
        return CONTENT_RANGE_TOTAL.find(header)?.groupValues?.get(1)?.toLongOrNull()
    }
}
