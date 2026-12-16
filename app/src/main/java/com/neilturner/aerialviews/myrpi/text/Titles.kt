package com.neilturner.aerialviews.myrpi.text

/** What to show for one item: a first line and an optional second line (empty when there is none). */
data class CleanedTitle(
    val title: String,
    val subtitle: String,
)

/**
 * Pure, UI-free title cleaning for the description view (videos and the Pi's photo feed).
 *
 * Rules:
 *  - File names (`something.mov`, `xyz_4k.mp4`, `IMG_1234.jpg`) are removed.
 *  - IDs are removed: NASA/ISS frame IDs (`iss065e083929`), camera names (`IMG_1234`, `DSCF2631`),
 *    codes like `PIA12345` or `asv2018-01`, snake_case tokens, UUIDs, long hex and long digit runs,
 *    trailing number stamps (`20240719 1514 2687`) and Commons counters (`-- 2022 -- 9891`).
 *  - Dates at the start (`2021-05-03:`, `May 3, 2021 —`, `(June 1, 2021) ---`) are removed.
 *  - Separators left behind are trimmed and whitespace is collapsed.
 *  - Text with nothing readable left (no letters) counts as missing.
 *  - With no title, the description becomes the title and the second line is empty; a description
 *    equal to the title is shown once.
 */
object Titles {
    fun clean(
        title: String?,
        description: String?,
    ): CleanedTitle {
        val cleanTitle = cleanText(title)
        val cleanDescription = cleanText(description)
        return when {
            cleanTitle.isEmpty() -> CleanedTitle(cleanDescription, "")
            cleanDescription.equals(cleanTitle, ignoreCase = true) -> CleanedTitle(cleanTitle, "")
            else -> CleanedTitle(cleanTitle, cleanDescription)
        }
    }

    /** Cleans one piece of text; returns an empty string when nothing readable is left. */
    fun cleanText(text: String?): String {
        var s = text.orEmpty()
        s = FILE_NAME.replace(s, " ")
        s = UUID.replace(s, " ")
        s = NASA_ID.replace(s, " ")
        s = CAMERA_NAME.replace(s, " ")
        s = CODE_WITH_DIGITS.replace(s, " ")
        s = UNDERSCORE_TOKEN.replace(s, " ")
        s = LONG_HEX.replace(s, " ")
        s = COMMONS_COUNTER.replace(s, " ")
        s = NUMBER_TAIL.replace(s, " ")
        s = LONG_DIGITS.replace(s, " ")
        s = EMPTY_BRACKETS.replace(s, " ")
        s = collapse(s)
        s = stripLeadingDates(s)
        s = collapse(s)
        return if (LETTER.containsMatchIn(s)) s else ""
    }

    private fun stripLeadingDates(input: String): String {
        var s = trimSeparators(input)
        while (true) {
            val next = trimSeparators(LEADING_DATE.replace(s, ""))
            if (next == s) return s
            s = next
        }
    }

    private fun collapse(input: String): String {
        var s = input.replace(WHITESPACE, " ")
        s = REPEATED_SEPARATORS.replace(s) { " " + it.groupValues[1] + " " }
        s = EMPTY_BRACKETS.replace(s, " ").replace(WHITESPACE, " ")
        s = s.replace(SPACE_BEFORE_PUNCT, "$1")
        return trimSeparators(s)
    }

    private fun trimSeparators(input: String): String {
        var s = input.trim()
        s = LEADING_JUNK.replace(s, "")
        s = TRAILING_JUNK.replace(s, "")
        // An opening bracket whose partner was removed.
        if (s.count { it == '(' } > s.count { it == ')' }) s = s.replaceFirst("(", "")
        if (s.count { it == ')' } > s.count { it == '(' }) s = s.replaceFirst(")", "")
        return s.trim()
    }

    private val IC = RegexOption.IGNORE_CASE
    private const val EXT = "(?:mov|mp4|m4v|mkv|avi|webm|jpe?g|png|gif|webp|heic|tiff?|bmp|dng|cr2|nef|arw)"
    private const val B_START = "(?<![\\p{L}\\p{N}_])"
    private const val B_END = "(?![\\p{L}\\p{N}_])"
    private const val MONTH =
        "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|" +
            "sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"

    private val FILE_NAME = Regex("[\\p{L}\\p{N}_\\-.%+~]+\\.$EXT$B_END", IC)
    private val UUID = Regex("$B_START[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$B_END", IC)
    private val NASA_ID = Regex("$B_START[a-z]{2,6}\\d{2,4}-?[a-z]-?\\d{4,}$B_END", IC)
    private val CAMERA_NAME = Regex("$B_START(?:IMG|DSC[FN]?|PXL|MVI|VID|GOPR|DJI)[ _-]?\\d{2,}(?:[_-]\\d+)*$B_END", IC)
    private val CODE_WITH_DIGITS = Regex("$B_START[a-z]{1,6}\\d{4,}(?:[-_][a-z0-9]+)*$B_END", IC)
    private val UNDERSCORE_TOKEN = Regex("$B_START[\\p{L}\\p{N}\\-]*_[\\p{L}\\p{N}_\\-]*")
    private val LONG_HEX = Regex("$B_START(?=[0-9a-f]*\\d)[0-9a-f]{12,}$B_END", IC)
    private val NUMBER_TAIL = TailRule(Regex("(?:[\\s\\-–—_,:/]+\\d+(?:-\\d+)*)+\\s*$"))

    // Wikimedia Commons series names: "Place -- 2022 -- 9891", "Place -- 2016 -- 5167 (bw) - 2".
    private val COMMONS_COUNTER = Regex("\\s+--+\\s*\\d{4}\\s*--+\\s*\\d[\\d-]*(?:\\s*\\([^)]*\\))?(?:\\s+-\\s*\\d+)?\\s*$")
    private val LONG_DIGITS = Regex("$B_START\\d{6,}$B_END")
    private val EMPTY_BRACKETS = Regex("[(\\[]\\s*[)\\]]")
    private val WHITESPACE = Regex("\\s+")
    private val REPEATED_SEPARATORS = Regex("\\s*([-–—|·:;,/])(?:\\s*[-–—|·:;,/])+\\s*")
    private val SPACE_BEFORE_PUNCT = Regex("\\s+([,;:.!?)])")
    private val LEADING_JUNK = Regex("^[\\s\\-–—:;,.|/·•*]+")
    private val TRAILING_JUNK = Regex("[\\s\\-–—:;,|/·•*]+$")
    private val LETTER = Regex("\\p{L}")

    private val LEADING_DATE =
        run {
            val iso = "\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}(?:[T ]\\d{1,2}:\\d{2}(?::\\d{2})?Z?)?"
            val numeric = "\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}"
            val monthDayYear = "$MONTH\\.?\\s+\\d{1,2}(?:st|nd|rd|th)?,?\\s+\\d{4}"
            val dayMonthYear = "\\d{1,2}(?:st|nd|rd|th)?\\s+$MONTH\\.?,?\\s+\\d{4}"
            val monthYear = "$MONTH\\.?,?\\s+\\d{4}(?=\\s*[:\\-–—|)])"
            Regex("^[(\\[]?\\s*(?:$iso|$numeric|$monthDayYear|$dayMonthYear|$monthYear)\\s*[)\\]]?", IC)
        }
}

/** Removes a trailing run of numbers only when it looks like a stamp (3+ groups, or a group of 6+ digits). */
private class TailRule(
    private val tail: Regex,
) {
    fun replace(
        input: String,
        replacement: String,
    ): String {
        val match = tail.find(input) ?: return input
        val groups = Regex("\\d+").findAll(match.value).map { it.value }.toList()
        val looksLikeStamp = groups.size >= 3 || groups.any { it.length >= 6 }
        return if (looksLikeStamp) input.removeRange(match.range) + replacement.trim() else input
    }
}
