package com.picwords.app.ui.common

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.picwords.app.R
import com.picwords.app.data.db.CardEntity
import com.picwords.app.sched.CardState
import com.picwords.app.sched.Schedule
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

private val BoldTag = Regex("<b>(.*?)</b>", RegexOption.IGNORE_CASE)
private val AnyTag = Regex("<[^>]+>")

/**
 * The example sentence with the target word emphasised. Bundled decks mark the word with <b> tags; for
 * sentences without them the word itself is highlighted where it occurs.
 */
fun buildExample(example: String, word: String, highlight: Color): AnnotatedString {
    val text = example.trim()
    if (BoldTag.containsMatchIn(text)) {
        return buildAnnotatedString {
            var cursor = 0
            for (match in BoldTag.findAll(text)) {
                append(text.substring(cursor, match.range.first).replace(AnyTag, ""))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = highlight)) { append(match.groupValues[1]) }
                cursor = match.range.last + 1
            }
            append(text.substring(cursor).replace(AnyTag, ""))
        }
    }
    val emphasis = SpanStyle(fontWeight = FontWeight.Bold, color = highlight)
    // Phrases such as "dust off" may appear without their punctuation, so fall back to the first word.
    for (candidate in listOf(word.trim(), word.trim().split(Regex("[^A-Za-z'-]+")).first())) {
        if (candidate.isBlank()) continue
        val occurrences = Regex("\\b${Regex.escape(candidate)}\\b", RegexOption.IGNORE_CASE)
        if (occurrences.containsMatchIn(text)) {
            return buildAnnotatedString {
                var cursor = 0
                for (match in occurrences.findAll(text)) {
                    append(text.substring(cursor, match.range.first))
                    withStyle(emphasis) { append(match.value) }
                    cursor = match.range.last + 1
                }
                append(text.substring(cursor))
            }
        }
    }
    return AnnotatedString(text)
}

/** The example sentence as plain text, for speech. */
fun plainExample(example: String): String = example.replace(AnyTag, "").trim()

@Composable
fun daysLabel(days: Int): String = when {
    days < 30 -> stringResource(R.string.n_days, days)
    days < 365 -> stringResource(R.string.n_months, days / 30.0)
    else -> stringResource(R.string.n_years, days / 365.0)
}

/** What an answer button promises: "under 1 minute", "10 minutes", "4 days", "1.5 months"… */
@Composable
fun intervalLabel(schedule: Schedule): String {
    if (schedule.stepMinutes > 0.0) {
        return if (schedule.stepMinutes < 1.0) stringResource(R.string.less_than_minute)
        else stringResource(R.string.n_minutes, schedule.stepMinutes.roundToInt())
    }
    return daysLabel(schedule.days)
}

@StringRes
fun stateLabelRes(state: Int): Int = when (state) {
    CardState.NEW -> R.string.state_new
    CardState.LEARNING -> R.string.state_learning
    CardState.REVIEW -> R.string.state_review
    else -> R.string.state_relearning
}

/** How the detail page describes a card's next review. */
sealed interface DueDescription {
    data object NeverStudied : DueDescription
    data object DueNow : DueDescription
    data class Countdown(val ms: Long) : DueDescription
    data class OnDate(val epochMs: Long) : DueDescription
}

fun dueDescription(card: CardEntity, now: Long): DueDescription = when {
    card.state == CardState.NEW -> DueDescription.NeverStudied
    card.dueAt <= now -> DueDescription.DueNow
    CardState.isIntraday(card.state) -> DueDescription.Countdown(card.dueAt - now)
    else -> DueDescription.OnDate(card.dueAt)
}

fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

/** A due date in the device's locale and time zone, e.g. "2026年11月29日 16:00". */
fun formatDateTime(epochMs: Long): String {
    val locale = Locale.getDefault()
    val zoned = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    val date = zoned.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    val time = zoned.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    return "$date $time"
}

/** Colour of a deck row's count, following AnkiDroid: new is blue, learning is red, due is dark. */
@Composable
fun countColor(kind: CountKind): Color = when (kind) {
    CountKind.NEW -> MaterialTheme.colorScheme.primary
    CountKind.LEARN -> MaterialTheme.colorScheme.error
    CountKind.DUE -> MaterialTheme.colorScheme.onSurface
}

enum class CountKind { NEW, LEARN, DUE }
