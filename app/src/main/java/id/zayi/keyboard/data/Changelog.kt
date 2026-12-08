package id.zayi.keyboard.data

/** One release from the bundled CHANGELOG.md. */
data class ReleaseNotes(
    val version: String,
    val date: String,
    /** Plain-language blocks: summary first, then bullets. */
    val blocks: List<String>,
)

/**
 * Parse the bundled changelog. The file is copied into the
 * app at build time from the project CHANGELOG.md, so the
 * popup always matches the release notes. Newest first.
 */
fun parseChangelog(markdown: String, limit: Int = 8): List<ReleaseNotes> {
    val releases = mutableListOf<ReleaseNotes>()
    var version: String? = null
    var date = ""
    var blocks = mutableListOf<String>()
    var current: StringBuilder? = null

    fun flushBlock() {
        current?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { blocks.add(it) }
        current = null
    }
    fun flushRelease() {
        flushBlock()
        val v = version ?: return
        if (blocks.isNotEmpty()) releases.add(ReleaseNotes(v, date, blocks))
        blocks = mutableListOf()
    }

    for (raw in markdown.lineSequence()) {
        val line = raw.trimEnd()
        when {
            line.startsWith("## ") -> {
                flushRelease()
                val heading = line.removePrefix("## ").trim()
                val parts = heading.split("—", "-", limit = 2)
                version = parts[0].trim()
                date = parts.getOrNull(1)?.trim().orEmpty()
            }
            version == null -> Unit // title and intro
            line.isBlank() -> flushBlock()
            line.trimStart().startsWith("- ") -> {
                flushBlock()
                current = StringBuilder("• ")
                    .append(cleanChangelogText(line.trimStart().removePrefix("- ")))
            }
            else -> {
                val text = cleanChangelogText(line.trim())
                if (text.isEmpty()) continue
                val sb = current
                if (sb == null) current = StringBuilder(text)
                else sb.append(' ').append(text)
            }
        }
        if (releases.size >= limit) return releases
    }
    flushRelease()
    return releases.take(limit)
}

private fun cleanChangelogText(text: String): String =
    text.replace("**", "").replace("`", "").trim()
