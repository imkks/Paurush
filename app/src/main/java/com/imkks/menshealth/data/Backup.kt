package com.imkks.menshealth.data

import com.imkks.menshealth.domain.Anchor
import com.imkks.menshealth.domain.CalculatorResultRecord
import com.imkks.menshealth.domain.CalculatorTone
import com.imkks.menshealth.domain.ChallengeRun
import com.imkks.menshealth.domain.ChallengeState
import com.imkks.menshealth.domain.CueMode
import com.imkks.menshealth.domain.Difficulty
import com.imkks.menshealth.domain.Goal
import com.imkks.menshealth.domain.GoalCheckin
import com.imkks.menshealth.domain.KnowledgeAttempt
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.PelvicTestRecord
import com.imkks.menshealth.domain.Profile
import com.imkks.menshealth.domain.SessionRecord
import com.imkks.menshealth.domain.SessionType
import com.imkks.menshealth.domain.ThemeMode

/**
 * Everything a backup carries. Downloads/media are NOT included (they
 * re-download from the manifest); there is no account, so this file is the
 * user's only copy — export/import is local file I/O only.
 */
data class BackupData(
    val profile: Profile,
    val sessions: List<SessionRecord>,
    val tests: List<PelvicTestRecord>,
    val restDays: Set<Long>,
    val libraryState: List<LibraryItemState>,
    val challenges: List<ChallengeState>,
    val knowledge: List<KnowledgeAttempt>,
    val goalCheckins: List<GoalCheckin>,
    /** Defaulted so older callers/backups without calculators still work. */
    val calculatorResults: List<CalculatorResultRecord> = emptyList(),
)

/**
 * Versioned JSON backup codec, pure Kotlin (org.json is stubbed in local
 * unit tests, so this carries its own small serializer/parser, same pattern
 * as the manifest parser in Content.kt — but strict on decode).
 *
 * Decode is validate-first: the whole file is parsed and checked before a
 * [BackupData] exists, so a malformed or unknown-version file can never
 * half-apply. Unknown fields are ignored (forward compatibility within a
 * version); unknown enum values and wrong types reject the file. Numeric
 * ranges are clamped to the same bounds the app enforces elsewhere.
 */
object BackupCodec {

    const val VERSION = 1
    const val APP_ID = "menshealth"

    fun encode(data: BackupData): String {
        val p = data.profile
        val root = linkedMapOf<String, Any?>(
            "app" to APP_ID,
            "version" to VERSION,
            "profile" to linkedMapOf<String, Any?>(
                "goal" to p.goal.name,
                "anchor" to p.anchor.name,
                "anchorMinuteOfDay" to p.anchorMinuteOfDay,
                "sessionsPerDay" to p.sessionsPerDay,
                "ageBand" to p.ageBand,
                "selfRating" to p.selfRating,
                "canIsolate" to p.canIsolate,
                "onboardingDone" to p.onboardingDone,
                "level" to p.level,
                "cueMode" to p.cueMode.name,
                "discreetNotifications" to p.discreetNotifications,
                "remindersEnabled" to p.remindersEnabled,
                "themeMode" to p.themeMode.name,
                "wifiOnlyDownloads" to p.wifiOnlyDownloads,
                "quietStartMinute" to p.quietStartMinute,
                "quietEndMinute" to p.quietEndMinute,
                "reminderDaysMask" to p.reminderDaysMask,
                "secondNudgeEnabled" to p.secondNudgeEnabled,
                "comebackDismissedForEpochDay" to p.comebackDismissedForEpochDay,
            ),
            "sessions" to data.sessions.map { s ->
                linkedMapOf<String, Any?>(
                    "id" to s.id, "epochDay" to s.epochDay, "type" to s.type.name,
                    "level" to s.level, "squeezes" to s.squeezes,
                    "longestHoldSec" to s.longestHoldSec, "durationSec" to s.durationSec,
                    "completed" to s.completed, "difficulty" to s.difficulty?.name,
                    "endReason" to s.endReason,
                )
            },
            "tests" to data.tests.map { t ->
                linkedMapOf<String, Any?>(
                    "id" to t.id, "epochDay" to t.epochDay,
                    "longestHoldSec" to t.longestHoldSec, "reps" to t.reps,
                )
            },
            "restDays" to data.restDays.sorted(),
            "libraryState" to data.libraryState.map { l ->
                linkedMapOf<String, Any?>(
                    "itemId" to l.itemId, "itemType" to l.itemType, "saved" to l.saved,
                    "progress" to l.progress.toDouble(), "positionSec" to l.positionSec,
                    "completed" to l.completed, "updatedEpochDay" to l.updatedEpochDay,
                )
            },
            "challenges" to data.challenges.map { c ->
                linkedMapOf<String, Any?>(
                    "challengeId" to c.challengeId,
                    "joinedEpochDay" to c.joinedEpochDay,
                    "checkinDays" to c.checkinDays.sorted(),
                    "archivedRuns" to c.archivedRuns.map { run ->
                        linkedMapOf<String, Any?>(
                            "joinedEpochDay" to run.joinedEpochDay,
                            "checkinDays" to run.checkinDays.sorted(),
                            "archivedEpochDay" to run.archivedEpochDay,
                        )
                    },
                )
            },
            "knowledge" to data.knowledge.map { k ->
                linkedMapOf<String, Any?>(
                    "id" to k.id, "epochDay" to k.epochDay,
                    "score" to k.score, "total" to k.total,
                    "groupId" to k.groupId, "level" to k.level,
                )
            },
            "goalCheckins" to data.goalCheckins.map { g ->
                linkedMapOf<String, Any?>(
                    "id" to g.id, "epochDay" to g.epochDay, "control" to g.control,
                    "confidence" to g.confidence, "urinary" to g.urinary,
                )
            },
            "calculatorResults" to data.calculatorResults.map { r ->
                linkedMapOf<String, Any?>(
                    "slug" to r.slug, "epochDay" to r.epochDay,
                    "score" to r.score, "maxScore" to r.maxScore,
                    "bracketLabel" to r.bracketLabel, "tierKey" to r.tierKey,
                    "tierName" to r.tierName, "tone" to r.tone.name,
                    "answers" to r.answers.entries.sortedBy { it.key }
                        .associate { it.key to it.value },
                )
            },
        )
        return JsonWriter.write(root)
    }

    fun decode(json: String): Result<BackupData> = runCatching {
        val root = StrictJson(json).parseDocument() as? Map<*, *>
            ?: fail("Backup root is not an object")
        val version = (root["version"] as? Number)?.toInt()
            ?: fail("Backup has no version")
        if (version != VERSION) fail("Unsupported backup version: $version")
        val app = root["app"]
        if (app != null && app != APP_ID) fail("Not a Men's Health backup")

        BackupData(
            profile = decodeProfile(root.obj("profile") ?: fail("Backup has no profile")),
            sessions = root.objList("sessions").map { o ->
                SessionRecord(
                    id = o.long("id", 0),
                    epochDay = o.long("epochDay") ?: fail("Session missing epochDay"),
                    type = enumOrFail<SessionType>(o.str("type")),
                    level = o.int("level", 1).coerceIn(1, 5),
                    squeezes = o.int("squeezes", 0).coerceAtLeast(0),
                    longestHoldSec = o.int("longestHoldSec", 0).coerceAtLeast(0),
                    durationSec = o.int("durationSec", 0).coerceAtLeast(0),
                    completed = o.bool("completed", false),
                    difficulty = o.str("difficulty")?.let { enumOrFail<Difficulty>(it) },
                    endReason = o.str("endReason"),
                )
            },
            tests = root.objList("tests").map { o ->
                PelvicTestRecord(
                    id = o.long("id", 0),
                    epochDay = o.long("epochDay") ?: fail("Test missing epochDay"),
                    longestHoldSec = o.int("longestHoldSec", 0).coerceAtLeast(0),
                    reps = o.int("reps", 0).coerceAtLeast(0),
                )
            },
            restDays = root.longList("restDays").toSet(),
            libraryState = root.objList("libraryState").map { o ->
                LibraryItemState(
                    itemId = o.str("itemId")?.takeIf { it.isNotBlank() }
                        ?: fail("Library item missing itemId"),
                    itemType = o.str("itemType") ?: "article",
                    saved = o.bool("saved", false),
                    progress = (o.num("progress")?.toFloat() ?: 0f).coerceIn(0f, 1f),
                    positionSec = o.int("positionSec", 0).coerceAtLeast(0),
                    completed = o.bool("completed", false),
                    updatedEpochDay = o.long("updatedEpochDay", 0),
                )
            },
            challenges = root.objList("challenges").map { o ->
                ChallengeState(
                    challengeId = o.str("challengeId")?.takeIf { it.isNotBlank() }
                        ?: fail("Challenge missing challengeId"),
                    joinedEpochDay = o.long("joinedEpochDay"),
                    checkinDays = o.longList("checkinDays").toSet(),
                    // Absent in older backups -> no archived history.
                    archivedRuns = o.objList("archivedRuns").map { run ->
                        ChallengeRun(
                            joinedEpochDay = run.long("joinedEpochDay")
                                ?: fail("Archived run missing joinedEpochDay"),
                            checkinDays = run.longList("checkinDays").toSet(),
                            archivedEpochDay = run.long("archivedEpochDay"),
                        )
                    },
                )
            },
            knowledge = root.objList("knowledge").map { o ->
                val total = o.int("total", 0).coerceAtLeast(0)
                KnowledgeAttempt(
                    id = o.long("id", 0),
                    epochDay = o.long("epochDay") ?: fail("Knowledge attempt missing epochDay"),
                    score = o.int("score", 0).coerceIn(0, total),
                    total = total,
                    groupId = o.str("groupId")?.takeIf { it.isNotBlank() } ?: "F1",
                    level = o.int("level", 1).coerceAtLeast(1),
                )
            },
            goalCheckins = root.objList("goalCheckins").map { o ->
                GoalCheckin(
                    id = o.long("id", 0),
                    epochDay = o.long("epochDay") ?: fail("Goal check-in missing epochDay"),
                    control = o.int("control", 3).coerceIn(1, 5),
                    confidence = o.int("confidence", 3).coerceIn(1, 5),
                    urinary = o.int("urinary", 3).coerceIn(1, 5),
                )
            },
            // Absent in older backups -> empty; malformed entries reject
            // the whole file (validate-first, like everything else).
            calculatorResults = root.objList("calculatorResults").map { o ->
                CalculatorResultRecord(
                    slug = o.str("slug")?.takeIf { it.isNotBlank() }
                        ?: fail("Calculator result missing slug"),
                    epochDay = o.long("epochDay")
                        ?: fail("Calculator result missing epochDay"),
                    score = o.num("score")?.toInt()?.coerceAtLeast(0),
                    maxScore = o.num("maxScore")?.toInt()?.coerceAtLeast(0),
                    bracketLabel = o.str("bracketLabel"),
                    tierKey = o.str("tierKey"),
                    tierName = o.str("tierName") ?: "",
                    tone = o.str("tone")?.let { enumOrFail<CalculatorTone>(it) }
                        ?: CalculatorTone.NEUTRAL,
                    answers = (o.obj("answers") ?: emptyMap<Any?, Any?>()).entries.associate {
                        val value = (it.value as? Number)?.toDouble()
                            ?: fail("Calculator answer must be a number")
                        if (!value.isFinite()) fail("Calculator answer must be finite")
                        it.key.toString() to value
                    },
                )
            },
        )
    }

    private fun decodeProfile(o: Map<*, *>): Profile {
        val defaults = Profile()
        return Profile(
            goal = o.str("goal")?.let { enumOrFail<Goal>(it) } ?: defaults.goal,
            anchor = o.str("anchor")?.let { enumOrFail<Anchor>(it) } ?: defaults.anchor,
            anchorMinuteOfDay = o.int("anchorMinuteOfDay", defaults.anchorMinuteOfDay)
                .coerceIn(0, 1439),
            sessionsPerDay = o.int("sessionsPerDay", defaults.sessionsPerDay).coerceIn(1, 4),
            ageBand = o.str("ageBand") ?: defaults.ageBand,
            selfRating = o.int("selfRating", defaults.selfRating).coerceIn(0, 5),
            canIsolate = when (val v = o["canIsolate"]) {
                null -> null
                is Boolean -> v
                else -> fail("canIsolate must be true, false or null")
            },
            onboardingDone = o.bool("onboardingDone", defaults.onboardingDone),
            level = o.int("level", defaults.level).coerceIn(1, 5),
            cueMode = o.str("cueMode")?.let { enumOrFail<CueMode>(it) } ?: defaults.cueMode,
            discreetNotifications = o.bool(
                "discreetNotifications", defaults.discreetNotifications,
            ),
            remindersEnabled = o.bool("remindersEnabled", defaults.remindersEnabled),
            themeMode = o.str("themeMode")?.let { enumOrFail<ThemeMode>(it) }
                ?: defaults.themeMode,
            wifiOnlyDownloads = o.bool("wifiOnlyDownloads", defaults.wifiOnlyDownloads),
            quietStartMinute = o.int("quietStartMinute", defaults.quietStartMinute)
                .coerceIn(0, 1439),
            quietEndMinute = o.int("quietEndMinute", defaults.quietEndMinute)
                .coerceIn(0, 1439),
            reminderDaysMask = o.int("reminderDaysMask", defaults.reminderDaysMask)
                .coerceIn(0, 0b1111111),
            secondNudgeEnabled = o.bool("secondNudgeEnabled", defaults.secondNudgeEnabled),
            comebackDismissedForEpochDay = o.long("comebackDismissedForEpochDay"),
        )
    }

    private inline fun <reified T : Enum<T>> enumOrFail(name: String?): T =
        enumValues<T>().firstOrNull { it.name == name }
            ?: fail("Unknown ${T::class.simpleName} value: $name")

    private fun fail(message: String): Nothing = throw IllegalArgumentException(message)

    // Typed accessors: absent key -> default/null; present-but-wrong-type -> reject.
    private fun Map<*, *>.obj(key: String): Map<*, *>? = when (val v = this[key]) {
        null -> null
        is Map<*, *> -> v
        else -> fail("\"$key\" must be an object")
    }

    private fun Map<*, *>.objList(key: String): List<Map<*, *>> = when (val v = this[key]) {
        null -> emptyList()
        is List<*> -> v.map { it as? Map<*, *> ?: fail("\"$key\" entries must be objects") }
        else -> fail("\"$key\" must be an array")
    }

    private fun Map<*, *>.longList(key: String): List<Long> = when (val v = this[key]) {
        null -> emptyList()
        is List<*> -> v.map {
            (it as? Number)?.toLong() ?: fail("\"$key\" entries must be numbers")
        }
        else -> fail("\"$key\" must be an array")
    }

    private fun Map<*, *>.str(key: String): String? = when (val v = this[key]) {
        null -> null
        is String -> v
        else -> fail("\"$key\" must be a string")
    }

    private fun Map<*, *>.bool(key: String, default: Boolean): Boolean =
        when (val v = this[key]) {
            null -> default
            is Boolean -> v
            else -> fail("\"$key\" must be true or false")
        }

    private fun Map<*, *>.num(key: String): Number? = when (val v = this[key]) {
        null -> null
        is Number -> v
        else -> fail("\"$key\" must be a number")
    }

    private fun Map<*, *>.int(key: String, default: Int): Int =
        num(key)?.toInt() ?: default

    private fun Map<*, *>.long(key: String): Long? = num(key)?.toLong()

    private fun Map<*, *>.long(key: String, default: Long): Long =
        num(key)?.toLong() ?: default
}

/** Minimal JSON writer for the map/list/string/number/boolean/null tree above. */
private object JsonWriter {
    fun write(value: Any?): String = buildString { appendValue(value) }

    private fun StringBuilder.appendValue(value: Any?) {
        when (value) {
            null -> append("null")
            is String -> appendString(value)
            is Boolean -> append(value.toString())
            is Int, is Long -> append(value.toString())
            is Double -> append(if (value.isFinite()) value.toString() else "0.0")
            is Map<*, *> -> {
                append('{')
                value.entries.forEachIndexed { i, (k, v) ->
                    if (i > 0) append(',')
                    appendString(k.toString())
                    append(':')
                    appendValue(v)
                }
                append('}')
            }
            is List<*> -> {
                append('[')
                value.forEachIndexed { i, v ->
                    if (i > 0) append(',')
                    appendValue(v)
                }
                append(']')
            }
            else -> appendString(value.toString())
        }
    }

    private fun StringBuilder.appendString(s: String) {
        append('"')
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}

/**
 * Strict JSON reader for backup import: unlike the tolerant manifest
 * parser, malformed input (unterminated strings, missing separators,
 * trailing garbage, bad literals/numbers) throws instead of guessing.
 */
private class StrictJson(private val text: String) {
    private var pos = 0

    fun parseDocument(): Any? {
        val value = parseValue()
        skipWhitespace()
        if (pos != text.length) error("Trailing content after backup JSON")
        return value
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        if (pos >= text.length) error("Unexpected end of backup file")
        return when (text[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> literal("true", true)
            'f' -> literal("false", false)
            'n' -> literal("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        pos++ // {
        skipWhitespace()
        if (peek('}')) { pos++; return map }
        while (true) {
            skipWhitespace()
            if (!peek('"')) error("Expected object key at $pos")
            val key = parseString()
            skipWhitespace()
            if (!peek(':')) error("Expected ':' at $pos")
            pos++
            map[key] = parseValue()
            skipWhitespace()
            when {
                peek(',') -> pos++
                peek('}') -> { pos++; return map }
                else -> error("Expected ',' or '}' at $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        val list = mutableListOf<Any?>()
        pos++ // [
        skipWhitespace()
        if (peek(']')) { pos++; return list }
        while (true) {
            list.add(parseValue())
            skipWhitespace()
            when {
                peek(',') -> pos++
                peek(']') -> { pos++; return list }
                else -> error("Expected ',' or ']' at $pos")
            }
        }
    }

    private fun parseString(): String {
        pos++ // opening quote (caller checked)
        val sb = StringBuilder()
        while (pos < text.length) {
            val c = text[pos++]
            when {
                c == '"' -> return sb.toString()
                c == '\\' -> {
                    if (pos >= text.length) error("Unterminated escape in string")
                    when (val e = text[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (pos + 4 > text.length) error("Bad unicode escape")
                            val hex = text.substring(pos, pos + 4)
                            val code = hex.toIntOrNull(16) ?: error("Bad unicode escape")
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> error("Bad escape: \\$e")
                    }
                }
                c < ' ' -> error("Control character in string")
                else -> sb.append(c)
            }
        }
        error("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (peek('-')) pos++
        var digits = 0
        while (pos < text.length && text[pos].isDigit()) { pos++; digits++ }
        var isDouble = false
        if (peek('.')) {
            isDouble = true
            pos++
            var frac = 0
            while (pos < text.length && text[pos].isDigit()) { pos++; frac++ }
            if (frac == 0) error("Bad number at $start")
        }
        if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
            isDouble = true
            pos++
            if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
            var exp = 0
            while (pos < text.length && text[pos].isDigit()) { pos++; exp++ }
            if (exp == 0) error("Bad number at $start")
        }
        if (digits == 0) error("Bad number at $start")
        val raw = text.substring(start, pos)
        return if (isDouble) {
            raw.toDoubleOrNull() ?: error("Bad number: $raw")
        } else {
            raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: error("Bad number: $raw")
        }
    }

    private fun literal(word: String, value: Any?): Any? {
        if (!text.startsWith(word, pos)) error("Bad literal at $pos")
        pos += word.length
        return value
    }

    private fun peek(c: Char): Boolean = pos < text.length && text[pos] == c

    private fun skipWhitespace() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }

    private fun error(message: String): Nothing =
        throw IllegalArgumentException(message)
}
