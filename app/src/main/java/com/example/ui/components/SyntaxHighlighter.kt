package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.CodeDarkComment
import com.example.ui.theme.CodeDarkKeyword
import com.example.ui.theme.CodeDarkNumber
import com.example.ui.theme.CodeDarkString
import com.example.ui.theme.CodeDarkText
import com.example.ui.theme.CodeDarkType
import com.example.ui.theme.CodeLightComment
import com.example.ui.theme.CodeLightKeyword
import com.example.ui.theme.CodeLightNumber
import com.example.ui.theme.CodeLightString
import com.example.ui.theme.CodeLightText
import com.example.ui.theme.CodeLightType

private val GENERIC_KEYWORDS = setOf(
    "def", "class", "import", "from", "return", "if", "elif", "else", "for", "while",
    "try", "except", "finally", "with", "as", "pass", "break", "continue", "lambda",
    "yield", "async", "await", "True", "False", "None", "and", "or", "not", "in", "is",
    "public", "private", "protected", "static", "final", "void", "new", "this", "super",
    "extends", "implements", "interface", "package", "throws", "throw", "catch", "switch",
    "case", "default", "do", "true", "false", "null", "boolean", "int", "long", "double",
    "float", "char", "byte", "short", "var", "val", "fun", "object", "when", "override",
    "const", "let", "function", "export", "SELECT", "FROM", "WHERE", "JOIN", "INNER",
    "LEFT", "RIGHT", "ON", "GROUP", "BY", "ORDER", "HAVING", "INSERT", "INTO", "VALUES",
    "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "INDEX", "LIMIT", "DISTINCT", "UNION",
    "select", "from", "where", "join", "inner", "left", "right", "on", "group", "by",
    "order", "having", "insert", "into", "values", "update", "set", "delete", "create",
    "table", "limit", "distinct", "union", "struct", "enum", "fn", "mut", "impl",
)

private val TYPE_HINTS = setOf(
    "String", "Int", "Long", "Double", "Float", "Boolean", "List", "Map", "Set", "Array",
    "System", "Object", "Integer", "ArrayList", "HashMap", "Scanner", "Exception",
    "Promise", "Date", "Number", "JSON", "Console", "VARCHAR", "INT", "TEXT", "BIGINT",
)

fun highlightCodeLine(
    line: String,
    language: String,
    darkMode: Boolean,
): AnnotatedString {
    val textColor = if (darkMode) CodeDarkText else CodeLightText
    val keywordColor = if (darkMode) CodeDarkKeyword else CodeLightKeyword
    val stringColor = if (darkMode) CodeDarkString else CodeLightString
    val commentColor = if (darkMode) CodeDarkComment else CodeLightComment
    val numberColor = if (darkMode) CodeDarkNumber else CodeLightNumber
    val typeColor = if (darkMode) CodeDarkType else CodeLightType

    val isHashComment = language in setOf("py", "sh", "bash", "yaml", "yml", "r", "rb")
    val isSqlComment = language == "sql"

    return buildAnnotatedString {
        append(line)
        if (line.isEmpty()) return@buildAnnotatedString
        addStyle(SpanStyle(color = textColor), 0, line.length)

        var i = 0
        while (i < line.length) {
            val c = line[i]
            // Line comments
            if ((isHashComment && c == '#') ||
                (isSqlComment && line.startsWith("--", i)) ||
                (!isHashComment && !isSqlComment && line.startsWith("//", i))
            ) {
                addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), i, line.length)
                break
            }
            // Strings
            if (c == '"' || c == '\'' || c == '`') {
                val quote = c
                var j = i + 1
                while (j < line.length) {
                    if (line[j] == '\\' && j + 1 < line.length) {
                        j += 2
                        continue
                    }
                    if (line[j] == quote) {
                        j++
                        break
                    }
                    j++
                }
                addStyle(SpanStyle(color = stringColor), i, j.coerceAtMost(line.length))
                i = j
                continue
            }
            // Numbers
            if (c.isDigit()) {
                var j = i
                while (j < line.length && (line[j].isDigit() || line[j] == '.' || line[j] == '_')) {
                    j++
                }
                addStyle(SpanStyle(color = numberColor), i, j)
                i = j
                continue
            }
            // Identifiers / keywords
            if (c.isLetter() || c == '_') {
                var j = i
                while (j < line.length && (line[j].isLetterOrDigit() || line[j] == '_')) {
                    j++
                }
                val token = line.substring(i, j)
                when {
                    token in GENERIC_KEYWORDS -> addStyle(
                        SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold),
                        i,
                        j,
                    )
                    token in TYPE_HINTS || (token.first().isUpperCase() && token.length > 1) -> addStyle(
                        SpanStyle(color = typeColor),
                        i,
                        j,
                    )
                }
                i = j
                continue
            }
            i++
        }
    }
}

fun parseInlineMarkdown(text: String, codeBg: Color, codeFg: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val start = length
                        append(text.substring(i + 2, end))
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val start = length
                        append(" ${text.substring(i + 1, end)} ")
                        addStyle(SpanStyle(background = codeBg, color = codeFg), start, length)
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '*' -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        val start = length
                        append(text.substring(i + 1, end))
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
}
