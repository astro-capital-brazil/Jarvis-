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
            keywords = setOf("DOCTYPE", "html", "head", "body", "header", "main", "section", "article", "aside", "footer", "nav", "div", "span", "h1", "h2", "h3", "h4", "p", "a", "button", "input", "label", "textarea", "select", "option", "form", "ul", "ol", "li", "table", "thead", "tbody", "tr", "th", "td", "img", "video", "audio", "canvas", "svg", "script", "style", "link", "meta", "title"),
            typesOrBuiltins = setOf("class", "id", "href", "src", "alt", "type", "value", "placeholder", "style", "lang", "charset", "name", "content", "onclick", "onchange", "onsubmit", "disabled", "required", "aria-label", "data-id"),
            lineComment = "<!--",
            usesCurlyBlocks = false,
            usesTagClosing = true,
            usesColonIndent = false,
            completions = listOf(
                "<!DOCTYPE html>",
                "<html lang=\"en\"></html>",
                "<head></head>",
                "<body></body>",
                "<meta charset=\"UTF-8\" />",
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />",
                "<div class=\"\"></div>",
                "<header></header>",
                "<main></main>",
                "<section></section>",
                "<nav></nav>",
                "<footer></footer>",
                "<h1></h1>",
                "<h2></h2>",
                "<p></p>",
                "<a href=\"\"></a>",
                "<button type=\"button\" onclick=\"\"></button>",
                "<input type=\"text\" placeholder=\"\" />",
                "<form onsubmit=\"return false;\"></form>",
                "<img src=\"\" alt=\"\" />",
                "<ul>\n    <li></li>\n</ul>",
                "<script></script>",
                "<style></style>",
                "class=\"\"",
                "id=\"\""
            )
        ),
        CodeLanguage.CSS to LanguageProfile(
            language = CodeLanguage.CSS,
            keywords = setOf("@media", "@keyframes", "@import", "@supports", ":root", ":hover", ":focus", ":active", "::before", "::after", "!important", "from", "to"),
            typesOrBuiltins = setOf("display", "flex", "grid", "flex-direction", "flex-wrap", "justify-content", "align-items", "grid-template-columns", "background", "background-color", "color", "padding", "margin", "border", "border-radius", "box-shadow", "font-family", "font-size", "font-weight", "line-height", "width", "max-width", "height", "min-height", "position", "top", "left", "right", "bottom", "z-index", "gap", "transition", "transform", "opacity", "cursor"),
            lineComment = "/*",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "display: flex;",
                "display: grid;",
                "flex-direction: column;",
                "justify-content: center;",
                "align-items: center;",
                "grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));",
                "background: #141519;",
                "color: #f3f4f6;",
                "border-radius: 12px;",
                "border: 1px solid #2b2e38;",
                "padding: 16px;",
                "margin: 0 auto;",
                "gap: 12px;",
                "box-shadow: 0 8px 24px rgba(0, 0, 0, 0.25);",
                "transition: all 0.2s ease;",
                "@media (max-width: 768px) {\n    \n}"
            )
        ),
        CodeLanguage.JAVASCRIPT to LanguageProfile(
            language = CodeLanguage.JAVASCRIPT,
            keywords = setOf("const", "let", "var", "function", "return", "if", "else", "switch", "case", "default", "break", "continue", "for", "of", "in", "while", "do", "async", "await", "try", "catch", "finally", "throw", "import", "export", "from", "class", "extends", "constructor", "new", "this", "typeof", "true", "false", "null", "undefined"),
            typesOrBuiltins = setOf("console", "document", "window", "Math", "JSON", "Promise", "Array", "Object", "String", "Number", "Boolean", "Map", "Set", "Date", "fetch", "setTimeout", "setInterval", "clearTimeout", "querySelector", "querySelectorAll", "getElementById", "addEventListener", "createElement", "localStorage"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "const name = ",
                "let value = ",
                "function handleAction(arg) {\n    return arg;\n}",
                "const handleClick = () => {\n    \n};",
                "async function fetchData(url) {\n    const res = await fetch(url);\n    return await res.json();\n}",
                "console.log()",
                "console.error()",
                "document.querySelector(\"\")",
                "document.getElementById(\"\")",
                "document.createElement(\"div\")",
                "addEventListener(\"click\", () => {\n    \n});",
                "JSON.stringify(data, null, 2)",
                "JSON.parse(raw)",
                "for (const item of items) {\n    \n}",
                "try {\n    \n} catch (error) {\n    console.error(error);\n}",
                "if (condition) {\n    \n} else {\n    \n}",
                "items.map((item) => item)",
                "items.filter((item) => Boolean(item))"
            )
        ),
        CodeLanguage.TYPESCRIPT to LanguageProfile(
            language = CodeLanguage.TYPESCRIPT,
            keywords = setOf("interface", "type", "enum", "const", "let", "function", "return", "if", "else", "switch", "case", "for", "of", "while", "async", "await", "export", "import", "from", "implements", "extends", "readonly", "public", "private", "protected", "as", "keyof", "typeof", "true", "false", "null"),
            typesOrBuiltins = setOf("string", "number", "boolean", "void", "unknown", "never", "any", "Record", "Promise", "Partial", "Required", "Readonly", "Array", "Map", "Set", "console", "fetch", "JSON", "Math"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "interface ItemModel {\n    id: string;\n    title: string;\n}",
                "type StatusKind = \"idle\" | \"loading\" | \"ready\";",
                "const value: string = \"\";",
                "function runTask(input: string): string {\n    return input;\n}",
                "async function fetchJson<T>(url: string): Promise<T> {\n    const res = await fetch(url);\n    return (await res.json()) as T;\n}",
                "console.log()",
                "Record<string, unknown>",
                "try {\n    \n} catch (err: unknown) {\n    console.error(err);\n}"
            )
        ),
        CodeLanguage.PYTHON to LanguageProfile(
            language = CodeLanguage.PYTHON,
            keywords = setOf("def", "class", "return", "yield", "if", "elif", "else", "for", "while", "break", "continue", "in", "is", "import", "from", "as", "try", "except", "finally", "raise", "with", "async", "await", "True", "False", "None", "and", "or", "not", "pass", "lambda", "global", "nonlocal", "match", "case"),
            typesOrBuiltins = setOf("print", "input", "len", "range", "int", "float", "str", "bool", "list", "dict", "set", "tuple", "enumerate", "zip", "sorted", "reversed", "any", "all", "sum", "min", "max", "abs", "round", "isinstance", "open", "json", "math", "datetime"),
            lineComment = "#",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = true,
            completions = listOf(
                "def function_name(param):",
                "async def fetch_async(target):",
                "class ServiceModule:",
                "if __name__ == \"__main__\":",
                "for idx, item in enumerate(items):",
                "for i in range(10):",
                "while condition:",
                "with open(path, \"r\", encoding=\"utf-8\") as f:",
                "try:\n    pass\nexcept Exception as err:\n    print(err)",
                "print(f\"{value}\")",
                "return ",
                "import json",
                "from dataclasses import dataclass"
            )
        ),
        CodeLanguage.C to LanguageProfile(
            language = CodeLanguage.C,
            keywords = setOf("#include", "#define", "#ifdef", "#endif", "int", "long", "float", "double", "char", "void", "bool", "return", "if", "else", "switch", "case", "break", "continue", "for", "while", "do", "struct", "enum", "typedef", "const", "sizeof", "static", "extern", "unsigned"),
            typesOrBuiltins = setOf("printf", "fprintf", "snprintf", "scanf", "fgets", "malloc", "calloc", "realloc", "free", "strlen", "strcmp", "strcpy", "memcpy", "memset", "size_t", "FILE", "NULL", "true", "false"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "#include <stdio.h>",
                "#include <stdlib.h>",
                "#include <string.h>",
                "int main(void) {\n    printf(\"Ready\\n\");\n    return 0;\n}",
                "printf(\"%s\\n\", value);",
                "typedef struct {\n    int id;\n    char name[64];\n} Item;",
                "for (int i = 0; i < count; i++) {\n    \n}",
                "if (ptr == NULL) {\n    return -1;\n}"
            )
        ),
        CodeLanguage.CPP to LanguageProfile(
            language = CodeLanguage.CPP,
            keywords = setOf("#include", "#pragma", "using", "namespace", "int", "long", "double", "float", "bool", "char", "void", "auto", "const", "constexpr", "class", "struct", "public", "private", "protected", "return", "if", "else", "switch", "case", "for", "while", "try", "catch", "template", "typename", "virtual", "override", "nullptr", "true", "false"),
            typesOrBuiltins = setOf("std", "cout", "cerr", "cin", "endl", "string", "string_view", "vector", "map", "unordered_map", "set", "optional", "pair", "unique_ptr", "shared_ptr", "make_unique", "make_shared", "sort", "size_t"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "#include <iostream>",
                "#include <vector>",
                "#include <string>",
                "int main() {\n    std::cout << \"Ready\" << std::endl;\n    return 0;\n}",
                "std::cout << value << std::endl;",
                "std::vector<int> items;",
                "std::string label = \"\";",
                "std::unique_ptr<Type> ptr;",
                "class Module {\npublic:\n    void run() {}\n};",
                "for (const auto& item : items) {\n    \n}"
            )
        ),
        CodeLanguage.JAVA to LanguageProfile(
            language = CodeLanguage.JAVA,
            keywords = setOf("public", "private", "protected", "class", "interface", "record", "enum", "extends", "implements", "static", "final", "abstract", "void", "int", "long", "double", "boolean", "return", "if", "else", "switch", "case", "for", "while", "try", "catch", "finally", "throw", "new", "import", "package", "this", "super", "null", "true", "false"),
            typesOrBuiltins = setOf("String", "Integer", "Double", "Boolean", "System", "out", "List", "Map", "Set", "ArrayList", "HashMap", "Optional", "Stream", "Collectors", "Override", "StringBuilder"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Ready\");\n    }\n}",
                "public static void main(String[] args) {\n    \n}",
                "System.out.println();",
                "private final ",
                "List<String> items = new ArrayList<>();",
                "Map<String, String> cache = new HashMap<>();",
                "for (String item : items) {\n    \n}",
                "try {\n    \n} catch (Exception e) {\n    e.printStackTrace();\n}"
            )
        ),
        CodeLanguage.KOTLIN to LanguageProfile(
            language = CodeLanguage.KOTLIN,
            keywords = setOf("package", "import", "fun", "val", "var", "class", "data", "sealed", "enum", "object", "companion", "interface", "override", "open", "private", "internal", "protected", "suspend", "inline", "return", "if", "else", "when", "is", "in", "for", "while", "try", "catch", "finally", "null", "true", "false", "this", "super", "it"),
            typesOrBuiltins = setOf("String", "Int", "Long", "Float", "Double", "Boolean", "Unit", "Any", "List", "MutableList", "Map", "MutableMap", "Set", "Pair", "Result", "StateFlow", "MutableStateFlow", "Flow", "println", "print", "runCatching", "let", "also", "apply", "buildString", "listOf", "mutableListOf", "mapOf", "emptyList", "require", "check"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "fun runTask(input: String): String {\n    return input\n}",
                "fun main() {\n    println(\"Ready\")\n}",
                "data class ItemModel(val id: String, val label: String)",
                "sealed interface UiState {\n    data object Loading : UiState\n    data class Ready(val text: String) : UiState\n}",
                "val items = mutableListOf<String>()",
                "when (value) {\n    else -> Unit\n}",
                "println()",
                "suspend fun loadAsync() = runCatching {\n    \n}",
                "buildString {\n    appendLine()\n}",
                "for (item in items) {\n    \n}"
            )
        ),
        CodeLanguage.SQL to LanguageProfile(
            language = CodeLanguage.SQL,
            keywords = setOf("SELECT", "DISTINCT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "IF", "NOT", "EXISTS", "ALTER", "ADD", "JOIN", "LEFT", "INNER", "RIGHT", "ON", "GROUP", "HAVING", "BY", "ORDER", "DESC", "ASC", "LIMIT", "OFFSET", "AS", "AND", "OR", "IN", "LIKE", "IS", "NULL", "AUTOINCREMENT", "DEFAULT"),
            typesOrBuiltins = setOf("INTEGER", "TEXT", "REAL", "BLOB", "NUMERIC", "BOOLEAN", "PRIMARY", "KEY", "UNIQUE", "FOREIGN", "REFERENCES", "COUNT", "AVG", "SUM", "MIN", "MAX", "COALESCE", "ROUND", "LOWER", "UPPER"),
            lineComment = "--",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "SELECT * FROM table_name WHERE ;",
                "SELECT id, label FROM table_name ORDER BY id DESC LIMIT 20;",
                "CREATE TABLE IF NOT EXISTS items (\n    id INTEGER PRIMARY KEY AUTOINCREMENT,\n    title TEXT NOT NULL,\n    created_at INTEGER NOT NULL\n);",
                "INSERT INTO items (title, created_at) VALUES ('', 0);",
                "UPDATE items SET title = '' WHERE id = 1;",
                "DELETE FROM items WHERE id = 1;",
                "INNER JOIN other_table ON items.id = other_table.item_id",
                "GROUP BY column_name",
                "ORDER BY column_name DESC;"
            )
        ),
        CodeLanguage.XML to LanguageProfile(
            language = CodeLanguage.XML,
            keywords = setOf("manifest", "application", "service", "activity", "provider", "receiver", "intent-filter", "action", "category", "uses-permission", "queries", "package", "resources", "string", "color", "style"),
            typesOrBuiltins = setOf("android:name", "android:exported", "android:enabled", "android:label", "android:icon", "android:theme", "xmlns:android", "version", "encoding"),
            lineComment = "<!--",
            usesCurlyBlocks = false,
            usesTagClosing = true,
            usesColonIndent = false,
            completions = listOf(
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
                "<uses-permission android:name=\"\" />",
                "<service android:name=\"\" android:exported=\"false\" />",
                "<activity android:name=\"\" android:exported=\"false\" />",
                "<string name=\"\"></string>",
                "<resources>\n    \n</resources>"
            )
        ),
        CodeLanguage.JSON to LanguageProfile(
            language = CodeLanguage.JSON,
            keywords = setOf("true", "false", "null"),
            typesOrBuiltins = setOf("name", "version", "status", "items", "enabled", "config", "id", "title"),
            lineComment = "",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "\"key\": \"value\"",
                "\"items\": []",
                "\"enabled\": true",
                "\"config\": {\n    \"timeoutMs\": 3000\n}",
                "{\n    \"id\": \"1\",\n    \"name\": \"sample\"\n}"
            )
        ),
        CodeLanguage.PHP to LanguageProfile(
            language = CodeLanguage.PHP,
            keywords = setOf("<?php", "function", "class", "public", "private", "protected", "return", "if", "elseif", "else", "foreach", "for", "while", "as", "echo", "print", "require_once", "include", "namespace", "use", "try", "catch", "throw", "new", "true", "false", "null"),
            typesOrBuiltins = setOf("string", "int", "float", "array", "bool", "void", "htmlspecialchars", "json_encode", "json_decode", "strlen", "trim", "explode", "implode", "PDO"),
            lineComment = "//",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "<?php\ndeclare(strict_types=1);\n",
                "function formatLabel(string \$input): string {\n    return htmlspecialchars(trim(\$input), ENT_QUOTES, 'UTF-8');\n}",
                "foreach (\$items as \$item) {\n    \n}",
                "echo json_encode([\"ok\" => true], JSON_PRETTY_PRINT);",
                "try {\n    \n} catch (Throwable \$e) {\n    error_log(\$e->getMessage());\n}"
            )
        ),
        CodeLanguage.MARKDOWN to LanguageProfile(
            language = CodeLanguage.MARKDOWN,
            keywords = setOf("#", "##", "###", "```", "- [ ]", "- [x]", ">", "---"),
            typesOrBuiltins = setOf("kotlin", "python", "html", "javascript", "sql", "bash"),
            lineComment = "",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "# Title",
                "## Section Overview",
                "### Key Points",
                "- [ ] Action item",
                "- [x] Completed item",
                "```kotlin\n\n```",
                "| Column A | Column B |\n| :--- | :--- |\n| Value 1 | Value 2 |"
            )
        ),
        CodeLanguage.YAML to LanguageProfile(
            language = CodeLanguage.YAML,
            keywords = setOf("true", "false", "null", "version", "services", "env", "enabled", "allowlist", "name", "steps", "runs-on"),
            typesOrBuiltins = setOf("timeout_ms", "retries", "host", "port"),
            lineComment = "#",
            usesCurlyBlocks = false,
            usesTagClosing = false,
            usesColonIndent = true,
            completions = listOf(
                "version: 1",
                "enabled: true",
                "timeout_ms: 3500",
                "items:\n  - name: default\n    enabled: true",
                "env:\n  APP_MODE: production"
            )
        ),
        CodeLanguage.BASH to LanguageProfile(
            language = CodeLanguage.BASH,
            keywords = setOf("if", "then", "elif", "else", "fi", "for", "in", "do", "done", "while", "case", "esac", "function", "echo", "printf", "export", "set", "local", "return", "exit"),
            typesOrBuiltins = setOf("grep", "awk", "sed", "curl", "jq", "chmod", "mkdir", "cat", "find", "sort", "uniq", "head", "tail"),
            lineComment = "#",
            usesCurlyBlocks = true,
            usesTagClosing = false,
            usesColonIndent = false,
            completions = listOf(
                "#!/usr/bin/env bash",
                "set -euo pipefail",
                "echo \"Status: OK\"",
                "if [ -f \"\$file\" ]; then\n    echo \"Found\"\nfi",
                "for f in *.txt; do\n    echo \"\$f\"\ndone"
            )
        )
    )

    private val dotMembersByReceiver: Map<String, List<String>> = mapOf(
        "console" to listOf("log()", "error()", "warn()", "table()"),
        "document" to listOf("querySelector(\"\")", "querySelectorAll(\"\")", "getElementById(\"\")", "createElement(\"div\")", "addEventListener(\"DOMContentLoaded\", () => {})"),
        "window" to listOf("addEventListener(\"resize\", () => {})", "localStorage.getItem(\"\")", "fetch(\"\")", "setTimeout(() => {}, 300)"),
        "json" to listOf("stringify(obj, null, 2)", "parse(raw)", "dumps(obj, indent=2)", "loads(raw)"),
        "math" to listOf("max()", "min()", "round()", "floor()", "ceil()", "sqrt()", "random()"),
        "std" to listOf("cout <<  << std::endl;", "vector<int>", "string", "map<std::string, int>", "unique_ptr<>"),
        "system" to listOf("out.println()", "currentTimeMillis()"),
        "items" to listOf("map { }", "filter { }", "forEach { }", "size", "isEmpty()", "sorted()"),
        "list" to listOf("map { }", "filter { }", "forEach { }", "append()", "size", "joinToString(\", \")")
    )

    fun dotMembersFor(receiver: String, language: CodeLanguage): List<String> {
        val key = receiver.lowercase(Locale.ROOT)
        dotMembersByReceiver[key]?.let { return it }
        return when (language) {
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> listOf("length", "map((x) => x)", "filter((x) => Boolean(x))", "forEach((x) => {})", "trim()", "toString()")
            CodeLanguage.KOTLIN -> listOf("let { }", "also { }", "apply { }", "map { }", "filter { }", "isNotBlank()", "trim()")
            CodeLanguage.PYTHON -> listOf("append()", "strip()", "split()", "lower()", "items()", "get()")
            CodeLanguage.JAVA -> listOf("length()", "trim()", "isEmpty()", "stream()", "equals()")
            else -> emptyList()
        }
    }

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
                lower.contains("<h1>") -> listOf("<h2></h2>", "<p></p>", "<section></section>", "<button type=\"button\"></button>")
                lower.contains("<h2>") || lower.contains("<p>") -> listOf("<p></p>", "<button type=\"button\"></button>", "<div class=\"\"></div>", "<a href=\"\"></a>")
                lower.contains("<ul>") || lower.contains("<ol>") || lower.contains("<li>") -> listOf("<li></li>", "</ul>", "<ol></ol>")
                lower.contains("<form") -> listOf("<input type=\"text\" placeholder=\"\" />", "<button type=\"submit\">Submit</button>", "</form>")
                lower.contains("<head>") -> listOf("<meta charset=\"UTF-8\" />", "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />", "<title>App</title>", "<style></style>")
                else -> listOf("<div class=\"\"></div>", "<p></p>", "<button type=\"button\"></button>", "<section></section>")
            }
            CodeLanguage.CSS -> listOf("display: flex;", "justify-content: center;", "align-items: center;", "padding: 16px;", "border-radius: 12px;")
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> when {
                lower.startsWith("const ") || lower.startsWith("let ") -> listOf("console.log();", "return ;", "if () {}", "items.map((x) => x)")
                lower.startsWith("function ") || lower.startsWith("async ") -> listOf("try { } catch (err) { }", "const res = await fetch(\"\");", "return ;")
                else -> listOf("const result = ", "console.log();", "document.querySelector(\"\")")
            }
            CodeLanguage.PYTHON -> when {
                lower.startsWith("def ") -> listOf("return ", "print()", "if :", "for item in items:")
                lower.startsWith("for ") || lower.startsWith("while ") -> listOf("print()", "continue", "break")
                lower.startsWith("class ") -> listOf("def __init__(self):", "def run(self):")
                else -> listOf("def solve():", "print()", "if __name__ == \"__main__\":")
            }
            CodeLanguage.KOTLIN -> when {
                lower.startsWith("fun ") -> listOf("val result = ", "println()", "when (value) {}", "return ")
                lower.startsWith("data class") || lower.startsWith("class ") -> listOf("fun process() {}", "companion object {}")
                else -> listOf("val state = ", "fun helper() {}", "println()", "buildString {}")
            }
            CodeLanguage.JAVA -> listOf("System.out.println();", "private final ", "if () {}", "return ;")
            CodeLanguage.C -> listOf("printf(\"\\n\");", "for (int i = 0; i < n; i++) {}", "return 0;")
            CodeLanguage.CPP -> listOf("std::cout <<  << std::endl;", "std::vector<int> items;", "return 0;")
            CodeLanguage.SQL -> when {
                lower.startsWith("create table") -> listOf("INSERT INTO table_name VALUES ();", "SELECT * FROM table_name;")
                lower.startsWith("select ") -> listOf("FROM table_name", "WHERE ", "ORDER BY id DESC;", "LIMIT 20;")
                else -> listOf("SELECT * FROM ", "WHERE ", "ORDER BY ", "INSERT INTO ")
            }
            CodeLanguage.PHP -> listOf("echo json_encode([]);", "function handle(): void {}", "foreach (\$items as \$item) {}")
            CodeLanguage.BASH -> listOf("echo \"\"", "if [ -f \"\$file\" ]; then", "set -euo pipefail")
            else -> LanguageIntelligenceRegistry.profileFor(language).completions.take(4)
        }
    }

    /**
     * Context-aware prefix & dot-member autocomplete suggestions ranked with prefix matches first.
     */
    fun getAutocompleteSuggestions(
        text: String,
        cursorPos: Int,
        language: CodeLanguage
    ): List<String> {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        val token = before.takeLastWhile { it.isLetterOrDigit() || it in setOf('_', '-', '<', '@', '.', '#') }
        val profile = LanguageIntelligenceRegistry.profileFor(language)

        // Dot-member suggestions when typing e.g. `console.l` or `document.`
        val dotIdx = token.lastIndexOf('.')
        if (dotIdx > 0) {
            val receiver = token.substring(0, dotIdx)
            val memberPrefix = token.substring(dotIdx + 1)
            val members = LanguageIntelligenceRegistry.dotMembersFor(receiver, language)
            val matchedMembers = if (memberPrefix.isBlank()) {
                members.map { "$receiver.$it" }
            } else {
                members.filter { it.startsWith(memberPrefix, ignoreCase = true) || it.contains(memberPrefix, ignoreCase = true) }
                    .sortedByDescending { it.startsWith(memberPrefix, ignoreCase = true) }
                    .map { "$receiver.$it" }
            }
            if (matchedMembers.isNotEmpty()) return matchedMembers.take(10)
        }

        val dynamicSymbols = mutableListOf<String>()
        if (language == CodeLanguage.SQL) {
            Regex("\\bCREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([A-Za-z_][A-Za-z0-9_]*)", RegexOption.IGNORE_CASE)
                .findAll(text).forEach { dynamicSymbols.add(it.groupValues[1]) }
            Regex("\\b([a-zA-Z_][a-zA-Z0-9_]*)\\s+(?:INTEGER|TEXT|REAL|BLOB)\\b", RegexOption.IGNORE_CASE)
                .findAll(text).forEach { dynamicSymbols.add(it.groupValues[1]) }
        } else {
            Regex("\\b(?:fun|def|function|class|interface|struct|type|const|val|let|var)\\s+([A-Za-z_][A-Za-z0-9_]*)")
                .findAll(text).forEach { dynamicSymbols.add(it.groupValues[1]) }
        }
        val pool = (dynamicSymbols + profile.completions + profile.keywords + profile.typesOrBuiltins).distinct()
        if (token.isBlank()) return profile.completions.take(10)

        val cleanedToken = token.trimStart('.')
        val prefixMatches = pool.filter {
            it.startsWith(cleanedToken, ignoreCase = true) && !it.equals(cleanedToken, ignoreCase = false)
        }
        val containsMatches = pool.filter {
            !it.startsWith(cleanedToken, ignoreCase = true) &&
                it.contains(cleanedToken, ignoreCase = true) &&
                !it.equals(cleanedToken, ignoreCase = false)
        }
        return (prefixMatches + containsMatches).distinct().take(12)
    }

    /**
     * Replaces the active partial identifier/prefix right before the cursor with the chosen completion,
     * placing the cursor inside empty pairs like `()`, `""`, `{}`, or `><` when helpful.
     */
    fun applyAutocompleteSuggestion(
        current: TextFieldValue,
        completion: String
    ): TextFieldValue {
        val text = current.text
        val selStart = current.selection.min.coerceIn(0, text.length)
        val selEnd = current.selection.max.coerceIn(0, text.length)
        val replaceStart = if (selStart == selEnd) {
            val before = text.substring(0, selStart)
            val activeToken = before.takeLastWhile { it.isLetterOrDigit() || it in setOf('_', '-', '<', '@', '.', '#') }
            (selStart - activeToken.length).coerceAtLeast(0)
        } else {
            selStart
        }
        val updated = StringBuilder(text).replace(replaceStart, selEnd, completion).toString()
        val smartOffset = when {
            completion.contains("\"\"") -> completion.indexOf("\"\"") + 1
            completion.contains("()") -> completion.indexOf("()") + 1
            completion.contains("><") -> completion.indexOf("><") + 1
            completion.contains("{\n    \n}") -> completion.indexOf("{\n    \n}") + 6
            completion.contains("{ }") -> completion.indexOf("{ }") + 2
            else -> completion.length
        }
        return TextFieldValue(
            text = updated,
            selection = TextRange((replaceStart + smartOffset).coerceIn(0, updated.length))
        )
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
