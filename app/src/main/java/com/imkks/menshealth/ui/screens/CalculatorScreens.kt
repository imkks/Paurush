package com.imkks.menshealth.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.domain.Calculator
import com.imkks.menshealth.domain.CalculatorBundle
import com.imkks.menshealth.domain.CalculatorEngine
import com.imkks.menshealth.domain.CalculatorInput
import com.imkks.menshealth.domain.CalculatorResult
import com.imkks.menshealth.domain.CalculatorResultRecord
import com.imkks.menshealth.domain.CalculatorTone
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.AuroraProgressBar
import com.imkks.menshealth.ui.components.EmptyState
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SecondaryCta
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraRadius
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Calculator list + detail/question flow + result (Lane B).
 *
 * Wiring (integration lane): routes "calculators" and
 * "calculator/{slug}". Load the bundle once from assets
 * (CalculatorSeed.parse(context.assets.open(CalculatorSeed.ASSET_NAME)...)),
 * pass stored [CalculatorResultRecord]s as history, and persist each record
 * handed to onSave. History must NOT include the run being shown; the trend
 * compares against the most recent earlier run of the same calculator.
 *
 * Framing: self-assessment, not diagnosis — the bundle disclaimer is shown
 * on the list, the detail intro, and every result. No score is presented as
 * a clinical finding; tier wording comes from the seed verbatim.
 */

// Semantic tones from the shared tokens (no local colour duplicates):
// good = aurora mint, warn = amber, alert = danger.
private fun toneColor(tone: CalculatorTone): Color = when (tone) {
    CalculatorTone.GOOD -> Aurora.Mint
    CalculatorTone.NEUTRAL -> Aurora.TextMuted
    CalculatorTone.WARN -> Aurora.Amber
    CalculatorTone.ALERT -> Aurora.Danger
}

/** One quiet glyph per check, so rows differ by meaning, not by gradient. */
private fun calculatorIcon(slug: String): ImageVector = when (slug) {
    "sperm-quality-estimator" -> Icons.Filled.Science
    "testosterone-level-estimator" -> Icons.Filled.Bolt
    "erectile-function-score" -> Icons.Filled.Favorite
    "pelvic-floor-symptom-severity" -> Icons.Filled.MonitorHeart
    "pelvic-floor-training-readiness" -> Icons.Filled.TrendingUp
    "premature-ejaculation-screen" -> Icons.Filled.Timer
    "bph-symptom-score" -> Icons.Filled.WaterDrop
    "kegel-hold-time" -> Icons.Filled.Schedule
    "pelvic-floor-strength-test" -> Icons.Filled.FitnessCenter
    else -> Icons.Filled.MonitorHeart
}

@Composable
private fun CalculatorScaffold(content: @Composable () -> Unit) {
    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 24.dp, bottom = 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { content() }
        }
    }
}

@Composable
private fun CalculatorStack(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
}

@Composable
private fun DisclaimerText(disclaimer: String) {
    Text(
        text = disclaimer,
        style = MaterialTheme.typography.bodySmall,
        color = Aurora.TextMuted,
    )
}

@Composable
private fun ToneChip(text: String, tone: CalculatorTone, filled: Boolean = false) {
    val color = toneColor(tone)
    if (!filled) {
        // List rows: quiet dot + text, no pill competing with the row.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
        return
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(AuroraRadius.Pill))
            .background(color.copy(alpha = 0.16f))
            .border(
                width = 1.dp,
                color = color.copy(alpha = 0.55f),
                shape = RoundedCornerShape(AuroraRadius.Pill),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

/** Sentence-case quiet label (shared eyebrow replacement for this lane). */
@Composable
private fun QuietLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Aurora.TextMuted,
    )
}

// -- List --------------------------------------------------------------------

@Composable
fun CalculatorListScreen(
    bundle: CalculatorBundle,
    history: List<CalculatorResultRecord> = emptyList(),
    onOpen: (Calculator) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    CalculatorScaffold {
        CalculatorStack {
            ScreenHeader(
                title = "Calculators",
                subtitle = "Self-assessments for your pelvic floor health. " +
                    "Each takes about 2 minutes and runs entirely on your device.",
                onBack = onBack,
            )
            Entrance(index = 0) {
                GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GradientArtTile(
                            icon = Icons.Filled.MonitorHeart,
                            seed = 11,
                            modifier = Modifier.size(56.dp),
                            iconSize = 28.dp,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val doneCount = history.map { it.slug }.toSet().size
                            Text(
                                text = if (doneCount == 0) {
                                    "Start with one honest baseline"
                                } else {
                                    "$doneCount of ${bundle.calculators.size} checks done"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (doneCount == 0) {
                                    "Pick any check below. Repeating it monthly " +
                                        "turns a feeling into a trend."
                                } else {
                                    "Repeat a check monthly — the change since " +
                                        "last time is the useful part."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    ProofLine("Results are stored only on this phone")
                }
            }
            DisclaimerText(bundle.disclaimer)
            if (bundle.calculators.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.MonitorHeart,
                    title = "No checks available",
                    body = "The check catalogue is not included in this build",
                )
            }
            bundle.calculators.forEach { calculator ->
                val last = history
                    .filter { it.slug == calculator.slug }
                    .maxByOrNull { it.epochDay }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpen(calculator) },
                    contentPadding = 16.dp,
                    cornerRadius = AuroraRadius.Lg,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = calculatorIcon(calculator.slug),
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = calculator.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = calculator.badge,
                                style = MaterialTheme.typography.labelMedium,
                                color = Aurora.TextMuted,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = calculator.oneLineDescription,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                            if (last != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                ToneChip(
                                    text = lastResultLabel(last),
                                    tone = last.tone,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun lastResultLabel(record: CalculatorResultRecord): String {
    val score = if (record.score != null && record.maxScore != null) {
        "${record.score}/${record.maxScore} · "
    } else {
        ""
    }
    return "Last: $score${record.tierName}"
}

// -- Detail / question flow / result ------------------------------------------

@Composable
fun CalculatorDetailScreen(
    calculator: Calculator,
    disclaimer: String,
    history: List<CalculatorResultRecord> = emptyList(),
    todayEpochDay: Long = LocalDate.now().toEpochDay(),
    onSave: (CalculatorResultRecord) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    // Answers use the engine encoding: select = option index, slider/scale5
    // = raw value. remember (not saveable): rotation restarts the form.
    val answers = remember(calculator.slug) { mutableStateMapOf<String, Double>() }
    var result by remember(calculator.slug) { mutableStateOf<CalculatorResult?>(null) }
    var saved by remember(calculator.slug) { mutableStateOf(false) }
    val spec = calculator.spec
    val complete = CalculatorEngine.isComplete(spec, answers)

    LaunchedEffect(result) {
        val shown = result
        if (shown != null && !saved) {
            saved = true
            onSave(
                CalculatorResultRecord.from(
                    slug = calculator.slug,
                    epochDay = todayEpochDay,
                    result = shown,
                    answers = answers.toMap(),
                ),
            )
        }
    }

    CalculatorScaffold {
        CalculatorStack {
            ScreenHeader(
                title = calculator.name,
                subtitle = calculator.badge,
                onBack = onBack,
            )

            val shown = result
            if (shown != null) {
                CalculatorResultCard(
                    calculator = calculator,
                    result = shown,
                    disclaimer = disclaimer,
                    history = history,
                    todayEpochDay = todayEpochDay,
                    onRetake = {
                        answers.clear()
                        result = null
                        saved = false
                    },
                    onDone = onBack,
                )
            } else {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = calculator.longDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    DisclaimerText(disclaimer)
                }

                val answered = spec.inputs.count { answers[it.id]?.isFinite() == true }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "$answered of ${spec.inputs.size} answered",
                            style = MaterialTheme.typography.labelLarge,
                            color = Aurora.TextMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    AuroraProgressBar(
                        progress = if (spec.inputs.isEmpty()) {
                            0f
                        } else {
                            answered.toFloat() / spec.inputs.size
                        },
                        contentDescription =
                            "$answered of ${spec.inputs.size} answered",
                    )
                }

                spec.inputs.forEachIndexed { index, input ->
                    QuestionCard(
                        index = index,
                        input = input,
                        answer = answers[input.id],
                        onAnswer = { value -> answers[input.id] = value },
                    )
                }

                PrimaryCta(
                    text = "See my result",
                    enabled = complete,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { result = CalculatorEngine.evaluate(spec, answers.toMap()) },
                )
                if (!complete) {
                    Text(
                        text = "Answer every question to see your result",
                        style = MaterialTheme.typography.bodySmall,
                        color = Aurora.TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (calculator.sources.isNotEmpty()) {
                    SourcesCard(calculator)
                }
            }
        }
    }
}

@Composable
private fun SourcesCard(calculator: Calculator) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle("Sources")
        Spacer(modifier = Modifier.height(8.dp))
        calculator.sources.forEach { source ->
            Text(
                text = "${source.title} — ${source.author}",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun QuestionCard(
    index: Int,
    input: CalculatorInput,
    answer: Double?,
    onAnswer: (Double) -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Question ${index + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = input.label,
            style = MaterialTheme.typography.titleMedium,
            color = Aurora.TextPrimary,
        )
        input.hint?.let { hint ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        when (input) {
            is CalculatorInput.Select -> Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                input.options.forEachIndexed { optionIndex, option ->
                    OptionRow(
                        label = option.label,
                        selected = answer?.toInt() == optionIndex,
                        onClick = { onAnswer(optionIndex.toDouble()) },
                    )
                }
            }
            is CalculatorInput.Slider -> SliderInput(input, answer, onAnswer)
            is CalculatorInput.Scale5 -> Scale5Input(answer, onAnswer)
        }
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(AuroraRadius.Md)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(if (selected) Aurora.Teal.copy(alpha = 0.22f) else Aurora.GlassFill)
            .border(
                width = 1.dp,
                color = if (selected) Aurora.Mint else Aurora.GlassBorder,
                shape = shape,
            )
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = Aurora.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Aurora.Mint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SliderInput(
    input: CalculatorInput.Slider,
    answer: Double?,
    onAnswer: (Double) -> Unit,
) {
    // Unanswered sliders sit at the original's midpoint anchor, muted, until
    // the user actually moves/taps — an untouched slider is not an answer.
    val anchor = remember(input.id) { CalculatorEngine.sliderAnchor(input) }
    val value = answer ?: anchor
    val step = if (input.step > 0) input.step else 1.0
    val steps = (((input.max - input.min) / step).roundToInt() - 1).coerceAtLeast(0)

    Row(verticalAlignment = Alignment.CenterVertically) {
        StepperButton("−", "Decrease") {
            onAnswer((value - step).coerceIn(input.min, input.max))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = formatSliderValue(value, input.unit),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (answer != null) Aurora.TextPrimary else Aurora.TextMuted,
            )
            if (answer == null) {
                Text(
                    text = "Move the slider to answer",
                    style = MaterialTheme.typography.labelMedium,
                    color = Aurora.TextMuted,
                )
            }
        }
        StepperButton("+", "Increase") {
            onAnswer((value + step).coerceIn(input.min, input.max))
        }
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { raw ->
            val snapped = input.min + ((raw - input.min) / step).roundToInt() * step
            onAnswer(snapped.coerceIn(input.min, input.max))
        },
        valueRange = input.min.toFloat()..input.max.toFloat(),
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = Aurora.Mint,
            activeTrackColor = Aurora.Teal,
            inactiveTrackColor = Aurora.GlassFill,
        ),
        modifier = Modifier.semantics { contentDescription = input.label },
    )
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = formatSliderValue(input.min, input.unit),
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = formatSliderValue(input.max, input.unit),
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
        )
    }
}

@Composable
private fun StepperButton(glyph: String, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Aurora.GlassFill)
            .border(width = 1.dp, color = Aurora.GlassBorder, shape = CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(onClick = onClick),
    ) {
        Text(
            text = glyph,
            style = MaterialTheme.typography.titleLarge,
            color = Aurora.TextPrimary,
        )
    }
}

private fun formatSliderValue(value: Double, unit: String?): String {
    val number = if (value == value.roundToInt().toDouble()) {
        value.roundToInt().toString()
    } else {
        value.toString()
    }
    return if (unit.isNullOrBlank()) number else "$number $unit"
}

@Composable
private fun Scale5Input(answer: Double?, onAnswer: (Double) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (value in 1..5) {
            val selected = answer?.toInt() == value
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(AuroraRadius.Md))
                    .background(if (selected) Aurora.Teal else Aurora.GlassFill)
                    .border(
                        width = 1.dp,
                        color = if (selected) Aurora.Mint else Aurora.GlassBorder,
                        shape = RoundedCornerShape(AuroraRadius.Md),
                    )
                    .semantics {
                        role = Role.RadioButton
                        this.selected = selected
                        contentDescription = "$value of 5"
                    }
                    .clickable { onAnswer(value.toDouble()) },
            ) {
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) Aurora.Ink else Aurora.TextPrimary,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Low",
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "High",
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
        )
    }
}

// -- Result --------------------------------------------------------------------

@Composable
private fun CalculatorResultCard(
    calculator: Calculator,
    result: CalculatorResult,
    disclaimer: String,
    history: List<CalculatorResultRecord>,
    todayEpochDay: Long,
    onRetake: () -> Unit,
    onDone: (() -> Unit)? = null,
) {
    val record = CalculatorResultRecord.from(
        slug = calculator.slug,
        epochDay = todayEpochDay,
        result = result,
        answers = emptyMap(),
    )
    val trend = CalculatorEngine.trend(record, history)

    CalculatorStack {
        Entrance(index = 0) {
        GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
            QuietLabel(calculator.spec.resultHeading ?: "Your result")
            Spacer(modifier = Modifier.height(12.dp))
            if (result.score != null && result.maxScore != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCount(
                        value = result.score,
                        style = MaterialTheme.typography.displaySmall,
                        color = toneColor(result.tone),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "/ ${result.maxScore}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Aurora.TextMuted,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            ToneChip(text = result.tierName, tone = result.tone, filled = true)
            result.bracketLabel?.let { bracket ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Age bracket: $bracket",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = result.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = Aurora.TextPrimary,
            )
            if (trend != null) {
                Spacer(modifier = Modifier.height(12.dp))
                val daysAgo = todayEpochDay - trend.previousEpochDay
                val deltaText = when {
                    trend.delta > 0 -> "+${trend.delta}"
                    trend.delta < 0 -> trend.delta.toString()
                    else -> "no change"
                }
                // Neutral wording: higher is better on some calculators,
                // lower on others (e.g. IPSS), so no good/bad colouring.
                Text(
                    text = "Previous: ${trend.previousScore} (${trend.previousTierName}), " +
                        "${daysAgoLabel(daysAgo)} · $deltaText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
            }
        }
        }

        if (result.recommendations.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle("What to do next")
                Spacer(modifier = Modifier.height(12.dp))
                result.recommendations.forEach { recommendation ->
                    Row {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Aurora.TextMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = recommendation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        DisclaimerText(disclaimer)
        if (onDone != null) {
            PrimaryCta(
                text = "Done",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDone,
            )
            SecondaryCta(
                text = "Retake the test",
                modifier = Modifier.fillMaxWidth(),
                onClick = onRetake,
            )
        } else {
            PrimaryCta(
                text = "Retake the test",
                modifier = Modifier.fillMaxWidth(),
                onClick = onRetake,
            )
        }
        if (calculator.sources.isNotEmpty()) {
            SourcesCard(calculator)
        }
    }
}

private fun daysAgoLabel(days: Long): String = when {
    days <= 0L -> "earlier today"
    days == 1L -> "1 day ago"
    else -> "$days days ago"
}
