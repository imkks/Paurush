package com.imkks.menshealth.domain

import kotlin.math.floor
import kotlin.math.min

/**
 * Health calculators: specs, scoring engine, result records.
 *
 * Extracted from the original app's embedded English bundle (module 4141 in
 * the decompiled Hermes pseudo-JS; see tools/extract_calculators.py, which
 * regenerates assets/calculators.json). Scoring mirrors the original engine
 * (evaluateSum / evaluateMatrix / scoreInput) exactly:
 *
 *  - Answers are a map of input id -> number. For a select input the number
 *    is the chosen option INDEX (its points are that option's value); for a
 *    slider it is the raw value; for scale5 it is 1..5.
 *  - Sum model: points per input (select = option value; slider =
 *    min(maxPoints, value / valueAtMax * maxPoints); scale5 =
 *    (value - 1) / 4 * scaleMaxPoints), total = round(clamp(sum, 0,
 *    clampMax)) with JS Math.round semantics (half up), tier = first tier
 *    whose [min, max] brackets the total. No matching tier -> no result.
 *  - Matrix model: bracket = first bracket whose [matchMin, matchMax]
 *    contains the bracket-input value; band = first band whose [min, max]
 *    contains the value-input value; band.tierKey keys into the tier map.
 *    Score/maxScore are null; the bracket label is reported instead.
 *
 * These are self-assessments, not diagnoses. The bundle disclaimer is
 * carried in [CalculatorBundle.disclaimer] and must stay visible in the UI.
 */

enum class CalculatorTone { GOOD, NEUTRAL, WARN, ALERT }

data class CalculatorOption(val label: String, val value: Double)

sealed interface CalculatorInput {
    val id: String
    val label: String
    val hint: String?

    data class Select(
        override val id: String,
        override val label: String,
        override val hint: String? = null,
        val options: List<CalculatorOption>,
    ) : CalculatorInput

    data class Slider(
        override val id: String,
        override val label: String,
        override val hint: String? = null,
        val min: Double,
        val max: Double,
        val step: Double = 1.0,
        val unit: String? = null,
        /** Sum-model scoring; null for matrix inputs (raw value is used). */
        val maxPoints: Double? = null,
        val valueAtMax: Double? = null,
    ) : CalculatorInput

    data class Scale5(
        override val id: String,
        override val label: String,
        override val hint: String? = null,
        val scaleMaxPoints: Double,
    ) : CalculatorInput
}

data class CalculatorTier(
    val name: String,
    val tone: CalculatorTone,
    val summary: String,
    val recommendations: List<String>,
    /** Sum model only: inclusive score range. Null for matrix tiers. */
    val min: Int? = null,
    val max: Int? = null,
)

data class CalculatorBand(val min: Double, val max: Double, val tierKey: String)

data class CalculatorBracket(
    val label: String,
    val matchMin: Double,
    val matchMax: Double,
    val bands: List<CalculatorBand>,
)

sealed interface CalculatorSpec {
    val resultHeading: String?
    val inputs: List<CalculatorInput>

    data class Sum(
        override val resultHeading: String?,
        override val inputs: List<CalculatorInput>,
        val clampMax: Int,
        val tiers: List<CalculatorTier>,
    ) : CalculatorSpec

    data class Matrix(
        override val resultHeading: String?,
        val bracketInput: CalculatorInput.Slider,
        val valueInput: CalculatorInput.Slider,
        val brackets: List<CalculatorBracket>,
        /** Keyed by [CalculatorBand.tierKey], bundle order preserved. */
        val tiers: Map<String, CalculatorTier>,
    ) : CalculatorSpec {
        override val inputs: List<CalculatorInput> get() = listOf(bracketInput, valueInput)
    }
}

data class CalculatorSource(val title: String, val author: String)

data class Calculator(
    val slug: String,
    val name: String,
    val badge: String,
    val oneLineDescription: String,
    val longDescription: String,
    val sources: List<CalculatorSource>,
    val spec: CalculatorSpec,
    /** Rollout stage: 1 launch, 2/3 later, 0 disabled (kept, hidden). */
    val stage: Int = 1,
) {
    /** Display max for sum calculators (e.g. "/32"); null for matrix. */
    val maxScore: Int? get() = (spec as? CalculatorSpec.Sum)?.clampMax
}

data class CalculatorBundle(
    val schemaVersion: Int,
    val disclaimer: String,
    val calculators: List<Calculator>,
) {
    fun bySlug(slug: String): Calculator? = calculators.firstOrNull { it.slug == slug }

    /** Stage-visible calculators, launch set first. Detail/history
     *  lookups keep using the full list so saved results never break. */
    val visibleCalculators: List<Calculator>
        get() = calculators
            .filter { com.imkks.menshealth.content.ContentStage.isVisible(it.stage) }
}

data class CalculatorResult(
    /** Null for the matrix model (band result, no numeric score). */
    val score: Int?,
    val maxScore: Int?,
    /** Matrix only: matched age-bracket label, e.g. "30 – 44". */
    val bracketLabel: String?,
    /** Matrix only: matched band's tier key, e.g. "over_active". */
    val tierKey: String?,
    val tierName: String,
    val tone: CalculatorTone,
    val summary: String,
    val recommendations: List<String>,
)

/**
 * One completed calculator run, handed to the persistence layer via the
 * onSave callback (see CalculatorScreens). Integration stores these (e.g.
 * DataStore/Room keyed by slug) and passes history back in for the trend.
 * [answers] uses the engine encoding: select = option index, slider/scale5
 * = raw value, so a run can be re-scored or audited later.
 */
data class CalculatorResultRecord(
    val slug: String,
    val epochDay: Long,
    val score: Int?,
    val maxScore: Int?,
    val bracketLabel: String?,
    val tierKey: String?,
    val tierName: String,
    val tone: CalculatorTone,
    val answers: Map<String, Double>,
) {
    companion object {
        fun from(slug: String, epochDay: Long, result: CalculatorResult, answers: Map<String, Double>) =
            CalculatorResultRecord(
                slug = slug,
                epochDay = epochDay,
                score = result.score,
                maxScore = result.maxScore,
                bracketLabel = result.bracketLabel,
                tierKey = result.tierKey,
                tierName = result.tierName,
                tone = result.tone,
                answers = answers,
            )
    }
}

/** Score change vs the previous run of the same calculator, if comparable. */
data class CalculatorTrend(
    val previousScore: Int,
    val delta: Int,
    val previousEpochDay: Long,
    val previousTierName: String,
)

object CalculatorEngine {

    /** Every input answered with a finite number (original isComplete). */
    fun isComplete(spec: CalculatorSpec, answers: Map<String, Double>): Boolean =
        spec.inputs.isNotEmpty() && spec.inputs.all { input ->
            answers[input.id]?.isFinite() == true
        }

    /** Points one answered input contributes under the sum model. */
    fun scoreInput(input: CalculatorInput, answer: Double?): Double {
        if (answer == null || !answer.isFinite()) return 0.0
        return when (input) {
            is CalculatorInput.Select ->
                input.options.getOrNull(answer.toInt())?.value ?: 0.0
            is CalculatorInput.Slider -> {
                val maxPoints = input.maxPoints ?: return answer
                val valueAtMax = input.valueAtMax
                if (valueAtMax == null || valueAtMax == 0.0) 0.0
                else min(maxPoints, answer / valueAtMax * maxPoints)
            }
            is CalculatorInput.Scale5 -> (answer - 1.0) / 4.0 * input.scaleMaxPoints
        }
    }

    /**
     * Evaluate a complete answer set. Returns null when no tier/band matches
     * (original behaviour); callers should gate on [isComplete] first and
     * treat null as "not available", never invent a band.
     */
    fun evaluate(spec: CalculatorSpec, answers: Map<String, Double>): CalculatorResult? =
        when (spec) {
            is CalculatorSpec.Sum -> evaluateSum(spec, answers)
            is CalculatorSpec.Matrix -> evaluateMatrix(spec, answers)
        }

    private fun evaluateSum(spec: CalculatorSpec.Sum, answers: Map<String, Double>): CalculatorResult? {
        val sum = spec.inputs.sumOf { scoreInput(it, answers[it.id]) }
        // JS Math.round is half-up; Kotlin roundToInt is ties-to-even.
        val total = floor(sum.coerceIn(0.0, spec.clampMax.toDouble()) + 0.5).toInt()
        val tier = spec.tiers.firstOrNull { t ->
            t.min != null && t.max != null && total >= t.min && total <= t.max
        } ?: return null
        return CalculatorResult(
            score = total,
            maxScore = spec.clampMax,
            bracketLabel = null,
            tierKey = null,
            tierName = tier.name,
            tone = tier.tone,
            summary = tier.summary,
            recommendations = tier.recommendations,
        )
    }

    private fun evaluateMatrix(spec: CalculatorSpec.Matrix, answers: Map<String, Double>): CalculatorResult? {
        val bracketValue = answers[spec.bracketInput.id]?.takeIf { it.isFinite() } ?: return null
        val value = answers[spec.valueInput.id]?.takeIf { it.isFinite() } ?: return null
        val bracket = spec.brackets.firstOrNull { bracketValue >= it.matchMin && bracketValue <= it.matchMax }
            ?: return null
        val band = bracket.bands.firstOrNull { value >= it.min && value <= it.max } ?: return null
        val tier = spec.tiers[band.tierKey] ?: return null
        return CalculatorResult(
            score = null,
            maxScore = null,
            bracketLabel = bracket.label,
            tierKey = band.tierKey,
            tierName = tier.name,
            tone = tier.tone,
            summary = tier.summary,
            recommendations = tier.recommendations,
        )
    }

    /**
     * Trend for [record] against the most recent earlier record of the same
     * calculator in [history] (any order). Null when there is no earlier
     * scored run — matrix results have no numeric score to trend.
     */
    fun trend(record: CalculatorResultRecord, history: List<CalculatorResultRecord>): CalculatorTrend? {
        val score = record.score ?: return null
        val previous = history
            .filter { it.slug == record.slug && it.score != null && it.epochDay <= record.epochDay }
            .maxByOrNull { it.epochDay } ?: return null
        return CalculatorTrend(
            previousScore = previous.score!!,
            delta = score - previous.score,
            previousEpochDay = previous.epochDay,
            previousTierName = previous.tierName,
        )
    }

    /** Slider start position: range midpoint snapped to step (original getSliderAnchor). */
    fun sliderAnchor(input: CalculatorInput.Slider): Double {
        val step = if (input.step > 0) input.step else 1.0
        val mid = (input.min + input.max) / 2.0
        return input.min + floor((mid - input.min) / step + 0.5) * step
    }
}

/**
 * Parses assets/calculators.json (generated by tools/extract_calculators.py).
 * Pure Kotlin so JVM tests can exercise it; the caller reads the asset text.
 */
object CalculatorSeed {
    const val ASSET_NAME = "calculators.json"
    const val SCHEMA_VERSION = 1

    fun parse(json: String): CalculatorBundle {
        val root = MiniJson(json).parseValue() as? Map<*, *>
            ?: error("calculators.json: root is not an object")
        val schemaVersion = root.int("schemaVersion")
        require(schemaVersion == SCHEMA_VERSION) {
            "calculators.json schemaVersion $schemaVersion != $SCHEMA_VERSION"
        }
        return CalculatorBundle(
            schemaVersion = schemaVersion,
            disclaimer = root.str("disclaimer"),
            calculators = root.list("calculators").map { parseCalculator(it.obj()) },
        )
    }

    private fun parseCalculator(o: Map<*, *>): Calculator = Calculator(
        slug = o.str("slug"),
        name = o.str("name"),
        badge = o.str("badge"),
        oneLineDescription = o.str("oneLineDescription"),
        longDescription = o.str("longDescription"),
        sources = o.list("sources").map {
            val s = it.obj()
            CalculatorSource(title = s.str("title"), author = s.str("author"))
        },
        spec = parseSpec(o["spec"].obj()),
        stage = if (o.containsKey("stage")) o.int("stage") else 1,
    )

    private fun parseSpec(o: Map<*, *>): CalculatorSpec = when (val model = o.str("model")) {
        "sum" -> CalculatorSpec.Sum(
            resultHeading = o.strOrNull("result_heading"),
            inputs = o.list("inputs").map { parseInput(it.obj()) },
            clampMax = o.int("clampMax"),
            tiers = o.list("tiers").map { parseTier(it.obj(), ranged = true) },
        )
        "matrix" -> CalculatorSpec.Matrix(
            resultHeading = o.strOrNull("result_heading"),
            bracketInput = parseInput(o["bracketInput"].obj()) as CalculatorInput.Slider,
            valueInput = parseInput(o["valueInput"].obj()) as CalculatorInput.Slider,
            brackets = o.list("brackets").map { b ->
                val bracket = b.obj()
                CalculatorBracket(
                    label = bracket.str("label"),
                    matchMin = bracket.double("matchMin"),
                    matchMax = bracket.double("matchMax"),
                    bands = bracket.list("bands").map { band ->
                        val bandObj = band.obj()
                        CalculatorBand(
                            min = bandObj.double("min"),
                            max = bandObj.double("max"),
                            tierKey = bandObj.str("tier"),
                        )
                    },
                )
            },
            tiers = o["tiers"].obj().entries.associate { (key, value) ->
                key.toString() to parseTier(value.obj(), ranged = false)
            },
        )
        else -> error("calculators.json: unknown spec model '$model'")
    }

    private fun parseInput(o: Map<*, *>): CalculatorInput = when (val type = o.str("type")) {
        "select" -> CalculatorInput.Select(
            id = o.str("id"),
            label = o.str("label"),
            hint = o.strOrNull("hint"),
            options = o.list("options").map {
                val option = it.obj()
                CalculatorOption(label = option.str("label"), value = option.double("value"))
            },
        )
        "slider" -> {
            val score = (o["score"] as? Map<*, *>)
            CalculatorInput.Slider(
                id = o.str("id"),
                label = o.str("label"),
                hint = o.strOrNull("hint"),
                min = o.double("min"),
                max = o.double("max"),
                step = o.doubleOrNull("step") ?: 1.0,
                unit = o.strOrNull("unit"),
                maxPoints = score?.doubleOrNull("maxPoints"),
                valueAtMax = score?.doubleOrNull("valueAtMax"),
            )
        }
        "scale5" -> CalculatorInput.Scale5(
            id = o.str("id"),
            label = o.str("label"),
            hint = o.strOrNull("hint"),
            scaleMaxPoints = o.double("scaleMaxPoints"),
        )
        else -> error("calculators.json: unknown input type '$type'")
    }

    private fun parseTier(o: Map<*, *>, ranged: Boolean): CalculatorTier = CalculatorTier(
        name = o.str("name"),
        tone = when (o.str("tone")) {
            "good" -> CalculatorTone.GOOD
            "warn" -> CalculatorTone.WARN
            "alert" -> CalculatorTone.ALERT
            else -> CalculatorTone.NEUTRAL
        },
        summary = o.str("summary"),
        recommendations = o.list("recommendations").map { it.toString() },
        min = if (ranged) o.int("min") else null,
        max = if (ranged) o.int("max") else null,
    )

    private fun Any?.obj(): Map<*, *> = this as? Map<*, *> ?: error("calculators.json: expected object, got $this")
    private fun Map<*, *>.str(key: String): String = this[key]?.toString() ?: ""
    private fun Map<*, *>.strOrNull(key: String): String? = (this[key] as? String)?.takeIf { it.isNotBlank() }
    private fun Map<*, *>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0
    private fun Map<*, *>.double(key: String): Double = (this[key] as? Number)?.toDouble() ?: 0.0
    private fun Map<*, *>.doubleOrNull(key: String): Double? = (this[key] as? Number)?.toDouble()
    private fun Map<*, *>.list(key: String): List<*> = this[key] as? List<*> ?: emptyList<Any>()
}

/**
 * Minimal tolerant JSON reader: objects, arrays, strings, numbers, literals.
 * Duplicated from content/Content.kt's private MiniJson (that file is owned
 * by another lane); integration may dedupe into one shared reader.
 */
private class MiniJson(private val text: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= text.length) return null
        return when (text[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> { expect("true"); true }
            'f' -> { expect("false"); false }
            'n' -> { expect("null"); null }
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        pos++ // {
        skipWs()
        if (peek('}')) { pos++; return out }
        while (true) {
            skipWs()
            val key = parseString()
            skipWs()
            if (peek(':')) pos++
            out[key] = parseValue()
            skipWs()
            if (peek(',')) { pos++; continue }
            if (peek('}')) { pos++; break }
            break
        }
        return out
    }

    private fun parseArray(): List<Any?> {
        val out = mutableListOf<Any?>()
        pos++ // [
        skipWs()
        if (peek(']')) { pos++; return out }
        while (true) {
            out.add(parseValue())
            skipWs()
            if (peek(',')) { pos++; continue }
            if (peek(']')) { pos++; break }
            break
        }
        return out
    }

    private fun parseString(): String {
        val sb = StringBuilder()
        pos++ // opening quote
        while (pos < text.length) {
            val c = text[pos++]
            when {
                c == '"' -> break
                c == '\\' && pos < text.length -> when (val e = text[pos++]) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'u' -> {
                        if (pos + 4 <= text.length) {
                            sb.append(text.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: '?')
                            pos += 4
                        }
                    }
                    else -> sb.append(e)
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun parseNumber(): Number {
        val start = pos
        while (pos < text.length && text[pos] in "-+0123456789.eE") pos++
        val raw = text.substring(start, pos)
        return raw.toDoubleOrNull() ?: 0.0
    }

    private fun expect(literal: String) {
        if (text.startsWith(literal, pos)) pos += literal.length
    }

    private fun peek(c: Char): Boolean = pos < text.length && text[pos] == c

    private fun skipWs() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }
}
