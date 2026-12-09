package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.StarkGold

sealed class FormattedBlock {
    data class Heading(val level: Int, val text: String) : FormattedBlock()
    data class Bullet(val text: String) : FormattedBlock()
    data class Numbered(val number: String, val text: String) : FormattedBlock()
    data class CodeBlock(val code: String) : FormattedBlock()
    data class Paragraph(val text: String) : FormattedBlock()
}

/**
 * Pure Kotlin Markdown + LaTeX math normalizer & block parser shared across
 * Main Chat and Study with J bubbles so raw ###, __, ---, $, and x^2 render cleanly.
 */
object JarvisTextFormatter {

    private val superscriptMap = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ'
    )

    private val subscriptMap = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'o' to 'ₒ', 'x' to 'ₓ',
        'i' to 'ᵢ', 'r' to 'ᵣ', 'u' to 'ᵤ', 'v' to 'ᵥ', 'n' to 'ₙ'
    )

    private val latexSymbolReplacements = listOf(
        "\\varepsilon" to "ε",
        "\\epsilon" to "ε",
        "\\partial" to "∂",
        "\\approx" to "≈",
        "\\rightarrow" to "→",
        "\\leftarrow" to "←",
        "\\Rightarrow" to "⇒",
        "\\infty" to "∞",
        "\\times" to "×",
        "\\alpha" to "α",
        "\\theta" to "θ",
        "\\Delta" to "Δ",
        "\\delta" to "δ",
        "\\sigma" to "σ",
        "\\Sigma" to "Σ",
        "\\omega" to "ω",
        "\\Omega" to "Ω",
        "\\lambda" to "λ",
        "\\equiv" to "≡",
        "\\propto" to "∝",
        "\\cdot" to "·",
        "\\beta" to "β",
        "\\gamma" to "γ",
        "\\kappa" to "κ",
        "\\circ" to "°",
        "\\degree" to "°",
        "\\Phi" to "Φ",
        "\\phi" to "φ",
        "\\Psi" to "Ψ",
        "\\psi" to "ψ",
        "\\tau" to "τ",
        "\\rho" to "ρ",
        "\\eta" to "η",
        "\\geq" to "≥",
        "\\leq" to "≤",
        "\\neq" to "≠",
        "\\div" to "÷",
        "\\int" to "∫",
        "\\sum" to "∑",
        "\\pi" to "π",
        "\\mu" to "μ",
        "\\nu" to "ν",
        "\\pm" to "±",
        "\\le" to "≤",
        "\\ge" to "≥",
        "\\ne" to "≠",
        "\\to" to "→"
    )

    private val horizontalRuleRegex = Regex("^\\s*(?:[-*_]\\s*){3,}$")
    private val headingRegex = Regex("^\\s*(#{1,6})\\s+(.+)$")
    private val bulletRegex = Regex("^\\s*[-*•]\\s+(.+)$")
    private val numberedRegex = Regex("^\\s*(\\d+[.)])\\s+(.+)$")
    private val fracRegex = Regex("\\\\(?:d|t)?frac\\{([^{}]+)\\}\\{([^{}]+)\\}")
    private val sqrtRegex = Regex("\\\\sqrt\\{([^{}]+)\\}")
    private val textWrapperRegex = Regex("\\\\(?:text|mathrm|mathbf|mathit|operatorname)\\{([^{}]+)\\}")
    private val bracedSupRegex = Regex("\\^\\{([^{}]+)\\}")
    private val simpleSupRegex = Regex("([A-Za-z0-9)\\]π°εΔσηθαβγρμλφτ])\\^([+-]?[0-9ni]+)")
    private val bracedSubRegex = Regex("_\\{([^{}]+)\\}")
    private val simpleSubRegex = Regex("([A-Za-z0-9)\\]εΔσηθαβγρμλφτΦΣ])_([0-9]+|[ni])(?![A-Za-z0-9_])")
    private val blockDollarRegex = Regex("\\$\\$([\\s\\S]+?)\\$\\$")
    private val bracketMathRegex = Regex("\\\\\\[([\\s\\S]+?)\\\\\\]")
    private val parenMathRegex = Regex("\\\\\\((.+?)\\\\\\)")
    private val inlineDollarRegex = Regex("\\$(?!\\d+(?:\\.\\d+)?\\b)([^$\\n]{1,140}?)\\$")

    fun normalizeMathAndDelimiters(input: String): String {
        if (input.isBlank()) return ""
        var out = input.replace("\r\n", "\n")

        // Unwrap math delimiters without eating currency like $50
        out = blockDollarRegex.replace(out) { it.groupValues[1].trim() }
        out = bracketMathRegex.replace(out) { it.groupValues[1].trim() }
        out = parenMathRegex.replace(out) { it.groupValues[1].trim() }
        out = inlineDollarRegex.replace(out) { it.groupValues[1].trim() }
        out = out.replace("\\left(", "(")
            .replace("\\right)", ")")
            .replace("\\left[", "[")
            .replace("\\right]", "]")
            .replace("\\left|", "|")
            .replace("\\right|", "|")

        // Unwrap \text{...}, \frac{a}{b}, \sqrt{...}
        repeat(3) {
            out = textWrapperRegex.replace(out) { it.groupValues[1] }
            out = fracRegex.replace(out) { m ->
                val num = m.groupValues[1].trim()
                val den = m.groupValues[2].trim()
                val numWrapped = if (num.any { it == ' ' || it == '+' || it == '-' }) "($num)" else num
                val denWrapped = if (den.any { it == ' ' || it == '+' || it == '-' }) "($den)" else den
                "$numWrapped/$denWrapped"
            }
            out = sqrtRegex.replace(out) { m ->
                val inner = m.groupValues[1].trim()
                if (inner.length <= 2 && inner.none { it == ' ' }) "√$inner" else "√($inner)"
            }
        }

        for ((cmd, sym) in latexSymbolReplacements) {
            out = out.replace(cmd, sym)
        }

        // Convert superscripts (e.g. x^2 -> x², x^{2} -> x², 10^{-3} -> 10⁻³)
        out = bracedSupRegex.replace(out) { m ->
            val rawExp = m.groupValues[1].trim()
            if (rawExp == "\\circ" || rawExp == "°") {
                "°"
            } else {
                toSuperscript(rawExp) ?: "^($rawExp)"
            }
        }
        out = simpleSupRegex.replace(out) { m ->
            val base = m.groupValues[1]
            val exp = m.groupValues[2]
            base + (toSuperscript(exp) ?: "^$exp")
        }

        // Convert subscripts (e.g. T_1 -> T₁, \varepsilon_0 -> ε₀, T_{cold} -> T_cold)
        out = bracedSubRegex.replace(out) { m ->
            val rawSub = m.groupValues[1].trim()
            toSubscript(rawSub) ?: "_$rawSub"
        }
        out = simpleSubRegex.replace(out) { m ->
            val base = m.groupValues[1]
            val sub = m.groupValues[2]
            base + (toSubscript(sub) ?: "_$sub")
        }

        return out
    }

    private fun toSuperscript(raw: String): String? {
        if (raw.isEmpty()) return null
        val mapped = StringBuilder()
        for (ch in raw) {
            val sup = superscriptMap[ch] ?: return null
            mapped.append(sup)
        }
        return mapped.toString()
    }

    private fun toSubscript(raw: String): String? {
        if (raw.isEmpty()) return null
        val mapped = StringBuilder()
        for (ch in raw) {
            val sub = subscriptMap[ch] ?: return null
            mapped.append(sub)
        }
        return mapped.toString()
    }

    fun parseBlocks(raw: String): List<FormattedBlock> {
        val normalized = normalizeMathAndDelimiters(raw)
        if (normalized.isBlank()) return emptyList()

        val lines = normalized.split('\n')
        val blocks = mutableListOf<FormattedBlock>()
        val paraBuffer = mutableListOf<String>()
        var inCodeBlock = false
        val codeBuffer = mutableListOf<String>()

        fun flushParagraph() {
            if (paraBuffer.isNotEmpty()) {
                val joined = paraBuffer.joinToString("\n").trim()
                if (joined.isNotBlank()) {
                    blocks.add(FormattedBlock.Paragraph(joined))
                }
                paraBuffer.clear()
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                if (inCodeBlock) {
                    val codeText = codeBuffer.joinToString("\n").trimEnd()
                    if (codeText.isNotBlank()) {
                        blocks.add(FormattedBlock.CodeBlock(codeText))
                    }
                    codeBuffer.clear()
                    inCodeBlock = false
                } else {
                    flushParagraph()
                    inCodeBlock = true
                }
                continue
            }
            if (inCodeBlock) {
                codeBuffer.add(rawLine)
                continue
            }

            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }
            if (horizontalRuleRegex.matches(trimmed)) {
                flushParagraph()
                continue
            }

            val headingMatch = headingRegex.find(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length
                val title = headingMatch.groupValues[2]
                    .replace(Regex("[*`_]+$"), "")
                    .trim()
                if (title.isNotBlank()) {
                    blocks.add(FormattedBlock.Heading(level, stripInlineMarkers(title)))
                }
                continue
            }

            val bulletMatch = bulletRegex.find(trimmed)
            if (bulletMatch != null) {
                flushParagraph()
                blocks.add(FormattedBlock.Bullet(bulletMatch.groupValues[1].trim()))
                continue
            }

            val numMatch = numberedRegex.find(trimmed)
            if (numMatch != null) {
                flushParagraph()
                blocks.add(FormattedBlock.Numbered(numMatch.groupValues[1], numMatch.groupValues[2].trim()))
                continue
            }

            paraBuffer.add(trimmed)
        }

        if (inCodeBlock && codeBuffer.isNotEmpty()) {
            blocks.add(FormattedBlock.CodeBlock(codeBuffer.joinToString("\n").trimEnd()))
        }
        flushParagraph()

        return blocks
    }

    fun stripInlineMarkers(text: String): String =
        text.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("__(.+?)__"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .trim()

    fun buildInlineAnnotatedString(
        rawText: String,
        linkColor: Color,
        codeBackground: Color,
        onOpenUrl: (String) -> Unit
    ): AnnotatedString {
        val tokenRegex = Regex(
            "(\\[[^\\]\\n]+]\\(https?://[^)\\s]+\\))" +
                "|(https?://[^\\s)\\]>]+)" +
                "|(\\*\\*[^*\\n]+\\*\\*)" +
                "|(__[^_\\n]+__)" +
                "|(`[^`\\n]+`)" +
                "|(\\*[^*\\n]+\\*)" +
                "|((?<![A-Za-z0-9])_[^_\\n]+_(?![A-Za-z0-9]))"
        )
        return buildAnnotatedString {
            var cursor = 0
            for (match in tokenRegex.findAll(rawText)) {
                if (match.range.first > cursor) {
                    append(rawText.substring(cursor, match.range.first))
                }
                val token = match.value
                when {
                    token.startsWith("[") && token.contains("](") -> {
                        val closeBracket = token.indexOf("](")
                        val label = token.substring(1, closeBracket)
                        val url = token.substring(closeBracket + 2, token.length - 1).trimEnd('.', ',', ';')
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                ),
                                linkInteractionListener = { onOpenUrl(url) }
                            )
                        ) {
                            append(label)
                        }
                    }
                    token.startsWith("http://") || token.startsWith("https://") -> {
                        val url = token.trimEnd('.', ',', ';')
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                ),
                                linkInteractionListener = { onOpenUrl(url) }
                            )
                        ) {
                            append(url)
                        }
                        val trailingCount = token.length - url.length
                        if (trailingCount > 0) {
                            append(token.takeLast(trailingCount))
                        }
                    }
                    (token.startsWith("**") && token.endsWith("**")) ||
                        (token.startsWith("__") && token.endsWith("__")) -> {
                        val inner = token.substring(2, token.length - 2)
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(inner)
                        }
                    }
                    token.startsWith("`") && token.endsWith("`") -> {
                        val inner = token.substring(1, token.length - 1)
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBackground,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(" $inner ")
                        }
                    }
                    (token.startsWith("*") && token.endsWith("*")) ||
                        (token.startsWith("_") && token.endsWith("_")) -> {
                        val inner = token.substring(1, token.length - 1)
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(inner)
                        }
                    }
                    else -> append(token)
                }
                cursor = match.range.last + 1
            }
            if (cursor < rawText.length) {
                append(rawText.substring(cursor))
            }
        }
    }
}

@Composable
fun JarvisFormattedContent(
    text: String,
    textColor: Color,
    linkColor: Color,
    modifier: Modifier = Modifier,
    isUserBubble: Boolean = false,
    bodyStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    onOpenUrl: ((String) -> Unit)? = null
) {
    val uriHandler = LocalUriHandler.current
    val openUrlCallback: (String) -> Unit = remember(onOpenUrl, uriHandler) {
        { url ->
            if (onOpenUrl != null) {
                onOpenUrl(url)
            } else {
                runCatching { uriHandler.openUri(url) }
            }
        }
    }
    val blocks = remember(text) { JarvisTextFormatter.parseBlocks(text) }
    val headingColor = when {
        isUserBubble -> textColor
        else -> StarkGold
    }
    val markerColor = if (isUserBubble) textColor else ArcCyan
    val inlineCodeBg = if (isUserBubble) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.10f)

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
        blocks.forEach { block ->
            when (block) {
                is FormattedBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    val annotated = remember(block.text, linkColor, inlineCodeBg) {
                        JarvisTextFormatter.buildInlineAnnotatedString(block.text, linkColor, inlineCodeBg, openUrlCallback)
                    }
                    Text(
                        text = annotated,
                        style = style,
                        color = headingColor,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                is FormattedBlock.Bullet -> {
                    val annotated = remember(block.text, linkColor, inlineCodeBg) {
                        JarvisTextFormatter.buildInlineAnnotatedString(block.text, linkColor, inlineCodeBg, openUrlCallback)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = bodyStyle.copy(fontWeight = FontWeight.Bold),
                            color = markerColor,
                            modifier = Modifier.padding(start = 2.dp, end = 8.dp)
                        )
                        Text(
                            text = annotated,
                            style = bodyStyle,
                            color = textColor,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is FormattedBlock.Numbered -> {
                    val annotated = remember(block.text, linkColor, inlineCodeBg) {
                        JarvisTextFormatter.buildInlineAnnotatedString(block.text, linkColor, inlineCodeBg, openUrlCallback)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.number,
                            style = bodyStyle.copy(fontWeight = FontWeight.Bold),
                            color = markerColor,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = annotated,
                            style = bodyStyle,
                            color = textColor,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is FormattedBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(HudSurface.copy(alpha = 0.9f))
                            .border(1.dp, HudSurfaceBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 18.sp
                            ),
                            color = ArcCyan
                        )
                    }
                }

                is FormattedBlock.Paragraph -> {
                    val annotated = remember(block.text, linkColor, inlineCodeBg) {
                        JarvisTextFormatter.buildInlineAnnotatedString(block.text, linkColor, inlineCodeBg, openUrlCallback)
                    }
                    Text(
                        text = annotated,
                        style = bodyStyle,
                        color = textColor,
                        lineHeight = 21.sp
                    )
                }
            }
        }
    }
}
}
