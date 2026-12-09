package com.example.intelligence.inventory

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.intelligence.CodeLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class EditorSettings(
    val tabSize: Int = 4,
    val useSpaces: Boolean = true,
    val autoCloseBracketsAndQuotes: Boolean = true,
    val autoCloseTags: Boolean = true,
    val smartEnterIndentation: Boolean = true,
    val showNextLineSuggestions: Boolean = true,
    val showAutocomplete: Boolean = true,
    val showLineNumbers: Boolean = true,
    val showIndentGuides: Boolean = true,
    val showMinimap: Boolean = true,
    val wordWrap: Boolean = false,
    val fontSizeSp: Int = 13
)

enum class DiagnosticSeverity { ERROR, WARNING, INFO }

data class EditorDiagnostic(
    val line: Int,
    val column: Int = 1,
    val severity: DiagnosticSeverity,
    val message: String
)

data class CodeSymbolEntry(
    val name: String,
    val kind: String, // Function, Class, Selector, Table, TagId, Heading
    val line: Int
)

data class CodeFoldBlock(
    val startLine: Int,
    val endLine: Int,
    val headerPreview: String
)

data class LanguageProfile(
    val language: CodeLanguage,
    val keywords: Set<String>,
    val typesOrBuiltins: Set<String>,
    val lineComment: String,
    val usesCurlyBlocks: Boolean,
    val usesTagClosing: Boolean,
    val usesColonIndent: Boolean,
    val completions: List<String>
)

object LanguageIntelligenceRegistry {
    private val HTML_VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr", "!doctype"
    )

    private val profiles: Map<CodeLanguage, LanguageProfile> = mapOf(
        CodeLanguage.HTML to LanguageProfile(
            language = CodeLanguage.HTML,
            keywords = setOf("DOCTYPE", "html", "head", "body", "header", "main", "section", "footer", "nav", "div", "span", "h1", "h2", "h3", "p", "a", "button", "input", "form", "ul", "li", "table", "script", "style"),
            typesOrBuiltins = setOf("class", "id", "href", "src", "type", "placeholder", "style", "lang", "charset", "name", "content", "onclick"),
            lineComment = "<!--",
            usesCurlyBlocks = false,
            usesTagClosing = true,
            usesColonIndent = false,
            completions = listOf("<!DOCTYPE html>", "<div></div>", "<h1></h1>", "<h2></h2>", "<p></p>", "<button></button>", "<input type=\"text\" />", "<section></section>", "class=\"\"", "id=\"\"", "href=\"\"", "<script></script>", "<style></style>")
        ),
        CodeLanguage.CSS to LanguageProfile(
            language = CodeLanguage.CSS,
            keywords = setOf("@media", "@keyframes", "@import", ":root", ":hover", ":focus", "!important"),
            typesOrBuiltins = setOf("display", "flex-direction", "justify-content", "align-items", "grid-template-columns", "background", "color", "padding", "margin", "border", "border-radius", "font-size", "width", "height", "gap"),
            lineComment = "/*",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("display: flex;", "display: grid;", "justify-content: center;", "align-items: center;", "background: #141519;", "color: #f3f4f6;", "border-radius: 12px;", "padding: 16px;", "margin: 0 auto;", "gap: 12px;")
        ),
        CodeLanguage.JAVASCRIPT to LanguageProfile(
            language = CodeLanguage.JAVASCRIPT,
            keywords = setOf("const", "let", "var", "function", "return", "if", "else", "for", "while", "async", "await", "try", "catch", "import", "export", "class", "new", "true", "false", "null", "undefined"),
            typesOrBuiltins = setOf("console", "document", "window", "Math", "JSON", "Promise", "Array", "Object", "fetch", "setTimeout", "querySelector"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("const ", "let ", "function name() {}", "async function fetchData() {}", "console.log()", "document.querySelector(\"\")", "JSON.stringify()", "try { } catch (e) { }", "if () { } else { }")
        ),
        CodeLanguage.TYPESCRIPT to LanguageProfile(
            language = CodeLanguage.TYPESCRIPT,
            keywords = setOf("interface", "type", "const", "let", "function", "return", "if", "else", "for", "async", "await", "export", "import", "implements", "extends", "readonly", "public", "private"),
            typesOrBuiltins = setOf("string", "number", "boolean", "void", "unknown", "never", "Record", "Promise", "Partial", "console"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("interface Name {}", "type Alias = ", "const value: string = \"\"", "function run(): void {}", "async function load(): Promise<void> {}", "console.log()")
        ),
        CodeLanguage.PYTHON to LanguageProfile(
            language = CodeLanguage.PYTHON,
            keywords = setOf("def", "class", "return", "if", "elif", "else", "for", "while", "in", "import", "from", "as", "try", "except", "finally", "with", "async", "await", "True", "False", "None", "and", "or", "not", "pass", "lambda"),
            typesOrBuiltins = setOf("print", "len", "range", "int", "float", "str", "list", "dict", "set", "tuple", "enumerate", "zip", "sum", "min", "max", "open"),
            lineComment = "#",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = true,
            completions = listOf("def function_name(param):", "class ClassName:", "if __name__ == \"__main__\":", "for item in items:", "try:\n    pass\nexcept Exception as e:", "print()", "return ")
        ),
        CodeLanguage.C to LanguageProfile(
            language = CodeLanguage.C,
            keywords = setOf("#include", "#define", "int", "float", "double", "char", "void", "return", "if", "else", "for", "while", "struct", "typedef", "const", "sizeof", "static"),
            typesOrBuiltins = setOf("printf", "scanf", "malloc", "free", "strlen", "memcpy", "size_t", "FILE", "NULL"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("#include <stdio.h>", "int main(void) {\n    return 0;\n}", "printf(\"\\n\");", "struct Item {};", "for (int i = 0; i < n; i++) {}")
        ),
        CodeLanguage.CPP to LanguageProfile(
            language = CodeLanguage.CPP,
            keywords = setOf("#include", "using", "namespace", "int", "double", "bool", "auto", "const", "class", "struct", "public", "private", "return", "if", "else", "for", "while", "template", "typename", "virtual", "override"),
            typesOrBuiltins = setOf("std", "cout", "cin", "endl", "string", "vector", "map", "unique_ptr", "shared_ptr"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("#include <iostream>", "std::cout <<  << std::endl;", "std::vector<int> items;", "class Module {\npublic:\n};", "for (const auto& item : list) {}")
        ),
        CodeLanguage.JAVA to LanguageProfile(
            language = CodeLanguage.JAVA,
            keywords = setOf("public", "private", "protected", "class", "interface", "extends", "implements", "static", "final", "void", "int", "double", "boolean", "return", "if", "else", "for", "while", "try", "catch", "new", "import", "package"),
            typesOrBuiltins = setOf("String", "System", "out", "List", "Map", "ArrayList", "HashMap", "Optional", "Override"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("public class Name {}", "public static void main(String[] args) {}", "System.out.println();", "private final ", "List<String> items = new ArrayList<>();")
        ),
        CodeLanguage.KOTLIN to LanguageProfile(
            language = CodeLanguage.KOTLIN,
            keywords = setOf("package", "import", "fun", "val", "var", "class", "data", "sealed", "enum", "object", "interface", "override", "private", "internal", "suspend", "return", "if", "else", "when", "for", "while", "try", "catch", "null", "true", "false"),
            typesOrBuiltins = setOf("String", "Int", "Double", "Boolean", "List", "Map", "StateFlow", "MutableStateFlow", "println", "runCatching"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("fun name() {}", "data class Model(val id: String)", "val items = listOf<String>()", "when (value) {\n    else -> Unit\n}", "println()", "suspend fun load() {}")
        ),
        CodeLanguage.SQL to LanguageProfile(
            language = CodeLanguage.SQL,
            keywords = setOf("SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "IF", "NOT", "EXISTS", "ALTER", "JOIN", "LEFT", "INNER", "ON", "GROUP", "BY", "ORDER", "DESC", "ASC", "LIMIT", "AS", "AND", "OR", "NULL"),
            typesOrBuiltins = setOf("INTEGER", "TEXT", "REAL", "BLOB", "PRIMARY", "KEY", "COUNT", "AVG", "SUM", "MIN", "MAX", "ROUND"),
            lineComment = "--",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("SELECT * FROM table_name WHERE ;", "CREATE TABLE IF NOT EXISTS name (id INTEGER PRIMARY KEY, label TEXT);", "INSERT INTO name VALUES ();", "ORDER BY col DESC;", "GROUP BY col;")
        ),
        CodeLanguage.XML to LanguageProfile(
            language = CodeLanguage.XML,
            keywords = setOf("manifest", "application", "service", "activity", "provider", "receiver", "intent-filter", "uses-permission", "resources", "string"),
            typesOrBuiltins = setOf("android:name", "android:exported", "android:enabled", "android:label", "xmlns:android", "version", "encoding"),
            lineComment = "<!--",
            usesCurlyBlocks = false,
            usesTagClosing = true,
            usesColonIndent = false,
            completions = listOf("<uses-permission android:name=\"\" />", "<service android:name=\"\" android:exported=\"false\" />", "<string name=\"\"></string>")
        ),
        CodeLanguage.JSON to LanguageProfile(
            language = CodeLanguage.JSON,
            keywords = setOf("true", "false", "null"),
            typesOrBuiltins = emptySet(),
            lineComment = "",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("\"key\": \"value\"", "\"items\": []", "\"enabled\": true")
        ),
        CodeLanguage.PHP to LanguageProfile(
            language = CodeLanguage.PHP,
            keywords = setOf("<?php", "function", "class", "public", "private", "return", "if", "else", "foreach", "as", "echo", "require_once", "try", "catch", "true", "false", "null"),
            typesOrBuiltins = setOf("string", "int", "array", "bool", "htmlspecialchars", "json_encode", "strlen"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("<?php\n", "function name(): string {\n    return \"\";\n}", "htmlspecialchars(\$val, ENT_QUOTES, 'UTF-8')", "echo json_encode([]);")
        ),
        CodeLanguage.MARKDOWN to LanguageProfile(
            language = CodeLanguage.MARKDOWN,
            keywords = setOf("#", "##", "###", "```", "- [ ]", "- [x]", ">"),
            typesOrBuiltins = emptySet(),
            lineComment = "",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("# Heading", "## Section", "```kotlin\n```", "- [ ] Task item")
        ),
        CodeLanguage.YAML to LanguageProfile(
            language = CodeLanguage.YAML,
            keywords = setOf("true", "false", "null", "version", "services", "env", "enabled", "allowlist"),
            typesOrBuiltins = emptySet(),
            lineComment = "#",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = true,
            completions = listOf("enabled: false", "timeout_ms: 3500", "items:\n  - entry")
        ),
        CodeLanguage.BASH to LanguageProfile(
            language = CodeLanguage.BASH,
            keywords = setOf("if", "then", "else", "fi", "for", "do", "done", "case", "esac", "function", "echo", "export", "set", "local", "return", "exit"),
            typesOrBuiltins = setOf("grep", "awk", "sed", "curl", "jq", "chmod", "mkdir"),
            lineComment = "#",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf("#!/usr/bin/env bash", "set -euo pipefail", "echo \"\"", "if [ -f \"\$file\" ]; then\nfi")
        )
    )

    fun profileFor(language: CodeLanguage): LanguageProfile =
        profiles[language] ?: profiles.getValue(CodeLanguage.HTML)

    fun isVoidHtmlTag(tagName: String): Boolean =
        HTML_VOID_TAGS.contains(tagName.lowercase(Locale.ROOT))

    fun detectLanguageFromFileName(fileName: String): CodeLanguage {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return CodeLanguage.entries.firstOrNull { it.extension.equals(ext, ignoreCase = true) }
            ?: CodeLanguage.HTML
    }
}

/**
 * Smart typing controller compatible with Android IME and Jetpack Compose BasicTextField.
 * Handles auto-closing brackets/quotes, duplicate-close skip-over, HTML/XML tag auto-closing,
 * Smart Enter block expansion & indentation, smart backspace, and contextual next-line chips.
 */
object SmartCodeEditorController {

    private val PAIR_OPEN_TO_CLOSE = mapOf(
        '(' to ')',
        '{' to '}',
        '[' to ']',
        '"' to '"',
        '\'' to '\'',
        '`' to '`'
    )
    private val CLOSERS = setOf(')', '}', ']', '"', '\'', '`')

    fun processTextChange(
        previous: TextFieldValue,
        incoming: TextFieldValue,
        language: CodeLanguage,
        settings: EditorSettings
    ): TextFieldValue {
        val oldText = previous.text
        val newText = incoming.text
        if (oldText == newText) return incoming

        val profile = LanguageIntelligenceRegistry.profileFor(language)
        val delta = newText.length - oldText.length
        val cursor = incoming.selection.start

        // Single character deletion -> Smart backspace on empty pair e.g. `(|)` -> `|`
        if (delta == -1 && settings.autoCloseBracketsAndQuotes && previous.selection.collapsed) {
            val delPos = previous.selection.start - 1
            if (delPos in oldText.indices && delPos + 1 < oldText.length) {
                val deleted = oldText[delPos]
                val expectedClose = PAIR_OPEN_TO_CLOSE[deleted]
                if (expectedClose != null && oldText[delPos + 1] == expectedClose && newText.getOrNull(delPos) == expectedClose) {
                    val cleaned = newText.removeRange(delPos, delPos + 1)
                    return incoming.copy(
                        text = cleaned,
                        selection = TextRange(delPos.coerceIn(0, cleaned.length))
                    )
                }
            }
            return incoming
        }

        // Single character insertion
        if (delta == 1 && cursor > 0 && incoming.selection.collapsed) {
            val insertedIdx = cursor - 1
            val ch = newText[insertedIdx]

            // 1. Smart Enter
            if (ch == '\n' && settings.smartEnterIndentation) {
                return handleSmartEnter(newText, insertedIdx, profile, settings)
            }

            // 2. HTML/XML auto-close tag when typing '>'
            if (ch == '>' && profile.usesTagClosing && settings.autoCloseTags) {
                val tagResult = tryAutoCloseMarkupTag(newText, insertedIdx)
                if (tagResult != null) return tagResult
            }

            // 3. Skip duplicate closing char when cursor is already right before it
            if (ch in CLOSERS && settings.autoCloseBracketsAndQuotes) {
                val charAfterCursor = oldText.getOrNull(insertedIdx)
                if (charAfterCursor == ch) {
                    return TextFieldValue(
                        text = oldText,
                        selection = TextRange((insertedIdx + 1).coerceAtMost(oldText.length))
                    )
                }
            }

            // 4. Auto-pair bracket or quote
            val closing = PAIR_OPEN_TO_CLOSE[ch]
            if (closing != null && settings.autoCloseBracketsAndQuotes) {
                // Avoid double-quoting when typing apostrophe inside word or closing existing quote
                val prevChar = newText.getOrNull(insertedIdx - 1)
                val isWordApostrophe = ch == '\'' && prevChar != null && prevChar.isLetterOrDigit()
                val nextChar = newText.getOrNull(cursor)
                val safeContext = nextChar == null || nextChar.isWhitespace() || nextChar in setOf(')', '}', ']', ',', ';', '<')
                if (!isWordApostrophe && safeContext) {
                    val updated = StringBuilder(newText).insert(cursor, closing).toString()
                    return incoming.copy(
                        text = updated,
                        selection = TextRange(cursor)
                    )
                }
            }
        }

        return incoming
    }

    private fun tryAutoCloseMarkupTag(newText: String, gtIndex: Int): TextFieldValue? {
        val beforeGt = newText.substring(0, gtIndex)
        val ltIndex = beforeGt.lastIndexOf('<')
        if (ltIndex < 0) return null
        val inside = beforeGt.substring(ltIndex + 1)
        if (inside.isBlank() || inside.startsWith("/") || inside.startsWith("!") || inside.startsWith("?") || inside.endsWith("/")) {
            return null
        }
        val tagName = inside.trim().takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' || it == ':' }
        if (tagName.isBlank() || LanguageIntelligenceRegistry.isVoidHtmlTag(tagName)) {
            return null
        }
        val closingTag = "</$tagName>"
        // Prevent duplicate if already immediately followed by same closing tag
        val afterGt = newText.substring(gtIndex + 1)
        if (afterGt.startsWith(closingTag, ignoreCase = true)) {
            return null
        }
        val insertPos = gtIndex + 1
        val updated = StringBuilder(newText).insert(insertPos, closingTag).toString()
        return TextFieldValue(
            text = updated,
            selection = TextRange(insertPos)
        )
    }

    private fun handleSmartEnter(
        textWithNewline: String,
        newlineIndex: Int,
        profile: LanguageProfile,
        settings: EditorSettings
    ): TextFieldValue {
        val indentUnit = if (settings.useSpaces) " ".repeat(settings.tabSize.coerceIn(2, 8)) else "\t"
        val lineStart = textWithNewline.lastIndexOf('\n', newlineIndex - 1).let { if (it < 0) 0 else it + 1 }
        val prevLine = textWithNewline.substring(lineStart, newlineIndex)
        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val trimmedPrev = prevLine.trimEnd()
        val afterCursor = textWithNewline.substring(newlineIndex + 1)
        val trimmedAfter = afterCursor.trimStart()

        // Case A: Cursor is between { | }
        if (trimmedPrev.endsWith("{") && trimmedAfter.startsWith("}")) {
            val midIndent = baseIndent + indentUnit
            val insertion = "$midIndent\n$baseIndent"
            val updated = StringBuilder(textWithNewline).insert(newlineIndex + 1, insertion).toString()
            return TextFieldValue(
                text = updated,
                selection = TextRange(newlineIndex + 1 + midIndent.length)
            )
        }

        // Case B: Cursor is between <tag>|</tag>
        if (profile.usesTagClosing && trimmedPrev.endsWith(">") && trimmedAfter.startsWith("</")) {
            val midIndent = baseIndent + indentUnit
            val insertion = "$midIndent\n$baseIndent"
            val updated = StringBuilder(textWithNewline).insert(newlineIndex + 1, insertion).toString()
            return TextFieldValue(
                text = updated,
                selection = TextRange(newlineIndex + 1 + midIndent.length)
            )
        }

        // Case C: Opening block line ({ or Python/YAML :)
        val shouldIndentExtra =
            (profile.usesCurlyBlocks && trimmedPrev.endsWith("{")) ||
                (profile.usesColonIndent && trimmedPrev.endsWith(":")) ||
                (profile.usesTagClosing && Regex("^<[A-Za-z][^/>]*>$").matches(trimmedPrev))

        val nextIndent = if (shouldIndentExtra) baseIndent + indentUnit else baseIndent
        val updated = StringBuilder(textWithNewline).insert(newlineIndex + 1, nextIndent).toString()
        return TextFieldValue(
            text = updated,
            selection = TextRange(newlineIndex + 1 + nextIndent.length)
        )
    }

    /**
     * Suggests optional contextual next-line completions based on the current/previous line.
     */
    fun getNextLineSuggestions(
        text: String,
        cursorPos: Int,
        language: CodeLanguage
    ): List<String> {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        val currentLine = before.substringAfterLast('\n').trim()
        val prevLine = before.substringBeforeLast('\n', "").substringAfterLast('\n').trim()
        val referenceLine = currentLine.ifBlank { prevLine }
        val lower = referenceLine.lowercase(Locale.ROOT)

        return when (language) {
            CodeLanguage.HTML -> when {
                lower.contains("<h1>") -> listOf("<h2></h2>", "<p></p>", "<section></section>")
                lower.contains("<h2>") || lower.contains("<p>") -> listOf("<p></p>", "<button></button>", "<div></div>")
                lower.contains("<ul>") || lower.contains("<li>") -> listOf("<li></li>", "</ul>")
                lower.contains("<head>") -> listOf("<meta charset=\"utf-8\" />", "<title>App</title>", "<style></style>")
                else -> listOf("<div></div>", "<p></p>", "<button></button>")
            }
            CodeLanguage.CSS -> listOf("display: flex;", "padding: 16px;", "border-radius: 12px;")
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> when {
                lower.startsWith("const ") || lower.startsWith("let ") -> listOf("console.log();", "return ;", "if () {}")
                lower.startsWith("function ") || lower.startsWith("async ") -> listOf("try { } catch (e) { }", "return ;")
                else -> listOf("const result = ", "console.log();")
            }
            CodeLanguage.PYTHON -> when {
                lower.startsWith("def ") -> listOf("return ", "print()", "if :")
                lower.startsWith("for ") -> listOf("print()", "continue", "break")
                else -> listOf("def solve():", "print()")
            }
            CodeLanguage.KOTLIN -> when {
                lower.startsWith("fun ") -> listOf("val result = ", "println()", "return ")
                else -> listOf("val state = ", "fun helper() {}", "println()")
            }
            CodeLanguage.SQL -> when {
                lower.startsWith("create table") -> listOf("INSERT INTO table VALUES ();", "SELECT * FROM table;")
                lower.startsWith("select ") -> listOf("FROM table_name", "WHERE condition", "ORDER BY col DESC;")
                else -> listOf("SELECT * FROM ", "WHERE ", "ORDER BY ")
            }
            else -> LanguageIntelligenceRegistry.profileFor(language).completions.take(3)
        }
    }

    /**
     * Context-aware prefix autocomplete suggestions (plus SQL schema columns if SQL file).
     */
    fun getAutocompleteSuggestions(
        text: String,
        cursorPos: Int,
        language: CodeLanguage
    ): List<String> {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        val token = before.takeLastWhile { it.isLetterOrDigit() || it in setOf('_', '-', '<', '@', '.') }
        val profile = LanguageIntelligenceRegistry.profileFor(language)
        val dynamicSymbols = mutableListOf<String>()
        if (language == CodeLanguage.SQL) {
            Regex("\\bCREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([A-Za-z_][A-Za-z0-9_]*)", RegexOption.IGNORE_CASE)
                .findAll(text).forEach { dynamicSymbols.add(it.groupValues[1]) }
        } else {
            Regex("\\b(?:fun|def|function|class|interface|const|val|let)\\s+([A-Za-z_][A-Za-z0-9_]*)")
                .findAll(text).forEach { dynamicSymbols.add(it.groupValues[1]) }
        }
        val pool = (dynamicSymbols + profile.completions + profile.keywords + profile.typesOrBuiltins).distinct()
        if (token.isBlank()) return profile.completions.take(6)
        return pool.filter { it.contains(token, ignoreCase = true) && !it.equals(token, ignoreCase = false) }.take(8)
    }
}

/**
 * Real Syntax Highlighter for Jetpack Compose BasicTextField preserving 1:1 character offsets.
 */
class CodeSyntaxVisualTransformation(
    private val language: CodeLanguage
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        return TransformedText(highlightSyntax(text.text, language), OffsetMapping.Identity)
    }

    companion object {
        private val KEYWORD_COLOR = Color(0xFF38BDF8)
        private val BUILTIN_COLOR = Color(0xFFA78BFA)
        private val STRING_COLOR = Color(0xFF34D399)
        private val NUMBER_COLOR = Color(0xFFFBBF24)
        private val COMMENT_COLOR = Color(0xFF6B7280)
        private val TAG_COLOR = Color(0xFFF472B6)

        fun highlightSyntax(source: String, language: CodeLanguage): AnnotatedString {
            val builder = AnnotatedString.Builder(source)
            val profile = LanguageIntelligenceRegistry.profileFor(language)

            // 1. Highlight keywords & builtins
            if (profile.keywords.isNotEmpty()) {
                val kwRegex = Regex("\\b(${profile.keywords.filter { it.all { c -> c.isLetterOrDigit() || c == '_' } }.joinToString("|")})\\b",
                    if (language == CodeLanguage.SQL) setOf(RegexOption.IGNORE_CASE) else emptySet()
                )
                if (kwRegex.pattern != "\\b()\\b") {
                    kwRegex.findAll(source).forEach { m ->
                        builder.addStyle(SpanStyle(color = KEYWORD_COLOR, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
                    }
                }
            }
            if (profile.typesOrBuiltins.isNotEmpty()) {
                val btPattern = profile.typesOrBuiltins.filter { it.all { c -> c.isLetterOrDigit() || c == '_' } }.joinToString("|")
                if (btPattern.isNotBlank()) {
                    Regex("\\b($btPattern)\\b").findAll(source).forEach { m ->
                        builder.addStyle(SpanStyle(color = BUILTIN_COLOR), m.range.first, m.range.last + 1)
                    }
                }
            }

            // 2. HTML/XML Tags
            if (profile.usesTagClosing) {
                Regex("</?[A-Za-z!][A-Za-z0-9\\-_:]*").findAll(source).forEach { m ->
                    builder.addStyle(SpanStyle(color = TAG_COLOR, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
                }
            }

            // 3. Numbers
            Regex("\\b\\d+(?:\\.\\d+)?\\b").findAll(source).forEach { m ->
                builder.addStyle(SpanStyle(color = NUMBER_COLOR), m.range.first, m.range.last + 1)
            }

            // 4. Strings (double, single, backtick)
            Regex("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`").findAll(source).forEach { m ->
                builder.addStyle(SpanStyle(color = STRING_COLOR), m.range.first, m.range.last + 1)
            }

            // 5. Comments
            Regex("//[^\\n]*|#[^\\n]*|--[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->").findAll(source).forEach { m ->
                builder.addStyle(SpanStyle(color = COMMENT_COLOR), m.range.first, m.range.last + 1)
            }

            return builder.toAnnotatedString()
        }
    }
}

/**
 * Line diagnostics, code formatter, symbol navigator, code folding, and bracket matcher.
 */
object CodeAnalysisAndFormattingTools {

    fun inspectDiagnostics(language: CodeLanguage, code: String): List<EditorDiagnostic> {
        val out = mutableListOf<EditorDiagnostic>()
        if (code.isBlank()) {
            out.add(EditorDiagnostic(1, 1, DiagnosticSeverity.WARNING, "File is empty."))
            return out
        }

        if (language == CodeLanguage.JSON) {
            val t = code.trim()
            val err = runCatching {
                if (t.startsWith("[")) JSONArray(t) else JSONObject(t)
                null
            }.getOrElse { it.localizedMessage ?: "Invalid JSON syntax" }
            if (err != null) {
                out.add(EditorDiagnostic(1, 1, DiagnosticSeverity.ERROR, "JSON Parse Error: $err"))
            }
            return out
        }

        // Balance brackets across lines ignoring strings/line comments
        data class BracketEntry(val ch: Char, val line: Int, val col: Int)
        val stack = ArrayDeque<BracketEntry>()
        val pairs = mapOf(')' to '(', '}' to '{', ']' to '[')
        val lines = code.lines()

        lines.forEachIndexed { idx, lineText ->
            val lineNum = idx + 1
            var inSingle = false
            var inDouble = false
            var i = 0
            while (i < lineText.length) {
                val c = lineText[i]
                if (!inSingle && c == '"' && (i == 0 || lineText[i - 1] != '\\')) inDouble = !inDouble
                else if (!inDouble && c == '\'' && (i == 0 || lineText[i - 1] != '\\')) inSingle = !inSingle
                else if (!inSingle && !inDouble) {
                    if (c == '/' && i + 1 < lineText.length && lineText[i + 1] == '/') break
                    if (c == '#' && (language == CodeLanguage.PYTHON || language == CodeLanguage.BASH || language == CodeLanguage.YAML)) break
                    when (c) {
                        '(', '{', '[' -> stack.addLast(BracketEntry(c, lineNum, i + 1))
                        ')', '}', ']' -> {
                            val expectedOpen = pairs[c]
                            if (stack.isEmpty() || stack.last().ch != expectedOpen) {
                                out.add(EditorDiagnostic(lineNum, i + 1, DiagnosticSeverity.ERROR, "Unexpected closing '$c'"))
                            } else {
                                stack.removeLast()
                            }
                        }
                    }
                }
                i++
            }
            if ((inSingle || inDouble) && language != CodeLanguage.MARKDOWN) {
                out.add(EditorDiagnostic(lineNum, 1, DiagnosticSeverity.ERROR, "Unclosed string literal on line $lineNum"))
            }
        }
        while (stack.isNotEmpty()) {
            val unclosed = stack.removeFirst()
            out.add(EditorDiagnostic(unclosed.line, unclosed.col, DiagnosticSeverity.ERROR, "Unclosed '${unclosed.ch}' opened at line ${unclosed.line}"))
        }

        if (language == CodeLanguage.HTML || language == CodeLanguage.XML) {
            val tagStack = ArrayDeque<Pair<String, Int>>()
            lines.forEachIndexed { idx, ln ->
                val lineNum = idx + 1
                Regex("<(/?)([A-Za-z][A-Za-z0-9\\-_:]*)([^>]*)>").findAll(ln).forEach { m ->
                    val isClose = m.groupValues[1] == "/"
                    val tag = m.groupValues[2]
                    val tail = m.groupValues[3]
                    val selfClosed = tail.trimEnd().endsWith("/") ||
                        (language == CodeLanguage.HTML && LanguageIntelligenceRegistry.isVoidHtmlTag(tag))
                    if (!selfClosed) {
                        if (!isClose) {
                            tagStack.addLast(tag to lineNum)
                        } else {
                            if (tagStack.isEmpty() || !tagStack.last().first.equals(tag, ignoreCase = true)) {
                                out.add(EditorDiagnostic(lineNum, 1, DiagnosticSeverity.WARNING, "Mismatched closing </$tag>"))
                            } else {
                                tagStack.removeLast()
                            }
                        }
                    }
                }
            }
            tagStack.forEach { (tag, lineNum) ->
                out.add(EditorDiagnostic(lineNum, 1, DiagnosticSeverity.WARNING, "Unclosed <$tag> opened at line $lineNum"))
            }
        }

        if (language == CodeLanguage.SQL && !code.trim().endsWith(";")) {
            out.add(EditorDiagnostic(lines.size, 1, DiagnosticSeverity.WARNING, "SQL statement missing trailing ';'"))
        }

        if (language == CodeLanguage.PYTHON) {
            lines.forEachIndexed { idx, ln ->
                val trimmed = ln.trim()
                if ((trimmed.startsWith("def ") || trimmed.startsWith("class ") || trimmed.startsWith("if ") || trimmed.startsWith("for ")) && !trimmed.endsWith(":")) {
                    out.add(EditorDiagnostic(idx + 1, ln.length.coerceAtLeast(1), DiagnosticSeverity.ERROR, "Missing ':' at end of Python block header"))
                }
            }
        }

        return out.distinctBy { "${it.line}:${it.message}" }
    }

    fun formatCode(language: CodeLanguage, code: String, tabSize: Int = 4): String {
        val trimmed = code.trim()
        if (trimmed.isBlank()) return code

        if (language == CodeLanguage.JSON) {
            return runCatching {
                if (trimmed.startsWith("[")) JSONArray(trimmed).toString(tabSize)
                else JSONObject(trimmed).toString(tabSize)
            }.getOrDefault(code)
        }

        val profile = LanguageIntelligenceRegistry.profileFor(language)
        val indentUnit = " ".repeat(tabSize.coerceIn(2, 8))

        if (profile.usesCurlyBlocks) {
            var level = 0
            val formatted = mutableListOf<String>()
            trimmed.lines().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty()) {
                    formatted.add("")
                } else {
                    if (line.startsWith("}")) level = (level - 1).coerceAtLeast(0)
                    formatted.add(indentUnit.repeat(level) + line)
                    val opens = line.count { it == '{' }
                    val closes = line.count { it == '}' } - (if (line.startsWith("}")) 1 else 0)
                    level = (level + opens - closes).coerceAtLeast(0)
                }
            }
            return formatted.joinToString("\n")
        }

        if (profile.usesTagClosing) {
            var level = 0
            val formatted = mutableListOf<String>()
            trimmed.lines().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty()) {
                    formatted.add("")
                } else {
                    val startsWithClose = line.startsWith("</")
                    if (startsWithClose) level = (level - 1).coerceAtLeast(0)
                    formatted.add(indentUnit.repeat(level) + line)
                    val isSingleOpen = line.startsWith("<") && !line.startsWith("</") && !line.startsWith("<!") &&
                        !line.startsWith("<?") && !line.endsWith("/>") && !line.contains("</")
                    val tagName = if (isSingleOpen) line.drop(1).takeWhile { it.isLetterOrDigit() } else ""
                    if (isSingleOpen && !LanguageIntelligenceRegistry.isVoidHtmlTag(tagName)) {
                        level++
                    }
                }
            }
            return formatted.joinToString("\n")
        }

        if (language == CodeLanguage.SQL) {
            val kw = listOf("SELECT ", "FROM ", "WHERE ", "GROUP BY ", "ORDER BY ", "INSERT INTO ", "VALUES ", "CREATE TABLE ", "UPDATE ", "SET ")
            var s = trimmed.replace(Regex("\\s+"), " ")
            kw.forEach { k ->
                s = s.replace(Regex("\\b${Regex.escape(k.trim())}\\b", RegexOption.IGNORE_CASE), "\n${k.trim()}")
            }
            return s.trim()
        }

        return trimmed.lines().joinToString("\n") { it.trimEnd() }
    }

    fun extractSymbols(language: CodeLanguage, code: String): List<CodeSymbolEntry> {
        val out = mutableListOf<CodeSymbolEntry>()
        code.lines().forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val line = raw.trim()
            when (language) {
                CodeLanguage.HTML, CodeLanguage.XML -> {
                    Regex("id\\s*=\\s*\"([^\"]+)\"").find(line)?.let {
                        out.add(CodeSymbolEntry("#${it.groupValues[1]}", "ID", lineNum))
                    }
                    Regex("<h[1-3][^>]*>([^<]+)</h[1-3]>").find(line)?.let {
                        out.add(CodeSymbolEntry(it.groupValues[1].take(30), "Heading", lineNum))
                    }
                }
                CodeLanguage.CSS -> {
                    Regex("^([.#@]?[A-Za-z0-9_\\-:\\s]+)\\{").find(line)?.let {
                        out.add(CodeSymbolEntry(it.groupValues[1].trim(), "Selector", lineNum))
                    }
                }
                CodeLanguage.SQL -> {
                    Regex("CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([A-Za-z0-9_]+)", RegexOption.IGNORE_CASE).find(line)?.let {
                        out.add(CodeSymbolEntry(it.groupValues[1], "Table", lineNum))
                    }
                }
                else -> {
                    Regex("\\b(?:fun|def|function|class|interface|struct|type)\\s+([A-Za-z0-9_]+)").find(line)?.let {
                        out.add(CodeSymbolEntry(it.groupValues[1], "Symbol", lineNum))
                    }
                }
            }
        }
        return out
    }

    fun findFoldableBlocks(code: String): List<CodeFoldBlock> {
        val blocks = mutableListOf<CodeFoldBlock>()
        val openLines = ArrayDeque<Pair<Int, String>>()
        code.lines().forEachIndexed { idx, line ->
            val lineNum = idx + 1
            val trimmed = line.trim()
            if (trimmed.endsWith("{") && !trimmed.contains("}")) {
                openLines.addLast(lineNum to trimmed.take(40))
            } else if (trimmed.startsWith("}") && openLines.isNotEmpty()) {
                val (start, preview) = openLines.removeLast()
                if (lineNum - start >= 2) {
                    blocks.add(CodeFoldBlock(start, lineNum, preview))
                }
            }
        }
        return blocks.sortedBy { it.startLine }
    }

    fun findMatchingBracketOffset(text: String, cursorPos: Int): Int? {
        if (text.isEmpty()) return null
        val checkIdx = when {
            cursorPos > 0 && text.getOrNull(cursorPos - 1) in setOf('(', ')', '{', '}', '[', ']') -> cursorPos - 1
            cursorPos < text.length && text.getOrNull(cursorPos) in setOf('(', ')', '{', '}', '[', ']') -> cursorPos
            else -> return null
        }
        val ch = text[checkIdx]
        val pair = when (ch) {
            '(' -> ')' to 1
            '{' -> '}' to 1
            '[' -> ']' to 1
            ')' -> '(' to -1
            '}' -> '{' to -1
            ']' -> '[' to -1
            else -> return null
        }
        var depth = 0
        var i = checkIdx
        while (i in text.indices) {
            if (text[i] == ch) depth++
            else if (text[i] == pair.first) {
                depth--
                if (depth == 0) return i
            }
            i += pair.second
        }
        return null
    }
}
