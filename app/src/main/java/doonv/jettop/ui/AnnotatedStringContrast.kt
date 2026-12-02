package doonv.jettop.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.util.lerp
import androidx.core.graphics.ColorUtils

private const val MIN_TEXT_CONTRAST = 4.5
private const val ADJUSTED_HIGHLIGHT_CONTRAST = 6.0
private const val MAX_HIGHLIGHT_CHROMA = 64f
private const val MAX_HIGHLIGHT_ALPHA_PERCENT = 50
private const val MAX_NEUTRAL_CHROMA = 8f

fun AnnotatedString.fixContrast(
    contentColor: Color,
    containerColor: Color,
): AnnotatedString {
    val spans = spanStyles.filter { it.start < it.end }
    if (spans.isEmpty()) return this

    val byStart = spans.indices.sortedBy { spans[it].start }
    val byEnd = spans.indices.sortedBy { spans[it].end }
    val boundaries = spans
        .flatMap { listOf(it.start, it.end) }
        .distinct()
        .sorted()
    val open = sortedSetOf<Int>()
    val fixes = mutableMapOf<Pair<Color, Color>, Pair<Color, Color>>()

    val withoutBackgrounds = mapAnnotations { range ->
        val style = range.item
        if (style is SpanStyle && style.background.isSpecified) {
            AnnotatedString.Range(
                style.copy(background = Color.Unspecified),
                range.start,
                range.end,
            )
        } else {
            range
        }
    }

    return buildAnnotatedString {
        append(withoutBackgrounds)

        var nextStart = 0
        var nextEnd = 0
        for ((start, end) in boundaries.zipWithNext()) {
            while (nextEnd < byEnd.size && spans[byEnd[nextEnd]].end <= start) {
                open -= byEnd[nextEnd++]
            }
            while (nextStart < byStart.size && spans[byStart[nextStart]].start <= start) {
                open += byStart[nextStart++]
            }
            if (open.isEmpty()) continue

            var color = contentColor
            var backdrop = containerColor
            for (i in open) {
                val style = spans[i].item
                if (style.color.isSpecified) color = style.color
                if (style.background.isSpecified) backdrop = style.background.compositeOver(backdrop)
            }

            val (highlight, textColor) = fixes.getOrPut(color to backdrop) {
                val highlight =
                    if (backdrop == containerColor || isReadable(color.compositeOver(backdrop), backdrop)) {
                        backdrop
                    } else {
                        readableHighlight(backdrop, contentColor, containerColor)
                    }
                highlight to readableText(color.compositeOver(highlight), highlight, contentColor)
            }

            if (backdrop != containerColor) {
                addStyle(SpanStyle(background = highlight), start, end)
            }
            if (textColor != color) {
                addStyle(SpanStyle(color = textColor), start, end)
            }
        }
    }
}

private fun readableHighlight(
    highlight: Color,
    contentColor: Color,
    containerColor: Color,
): Color {
    if (isReadable(contentColor, highlight)) return highlight

    val (hue, chroma, tone) = highlight.toHct()
    val capped = Color(
        ColorUtils.M3HCTToColor(hue, chroma.coerceAtMost(MAX_HIGHLIGHT_CHROMA), tone)
    )
    return (MAX_HIGHLIGHT_ALPHA_PERCENT downTo 1).asSequence()
        .map { percent -> capped.copy(alpha = percent / 100f).compositeOver(containerColor) }
        .firstOrNull { isReadable(contentColor, it, ADJUSTED_HIGHLIGHT_CONTRAST) }
        ?: containerColor
}

private fun readableText(
    color: Color,
    background: Color,
    contentColor: Color,
): Color {
    if (isReadable(color, background)) return color

    val (hue, chroma, tone) = color.toHct()
    if (chroma < MAX_NEUTRAL_CHROMA) return contentColor

    val targetTone = if (contentColor.luminance() > background.luminance()) 100f else 0f
    return (0..100).asSequence()
        .map { percent ->
            Color(ColorUtils.M3HCTToColor(hue, chroma, lerp(tone, targetTone, percent / 100f)))
        }
        .firstOrNull { isReadable(it, background) }
        ?: contentColor
}

private fun isReadable(
    foreground: Color,
    background: Color,
    minContrast: Double = MIN_TEXT_CONTRAST,
): Boolean =
    ColorUtils.calculateContrast(foreground.toArgb(), background.toArgb()) >= minContrast

private fun Color.toHct(): FloatArray =
    FloatArray(3).also { ColorUtils.colorToM3HCT(toArgb(), it) }
