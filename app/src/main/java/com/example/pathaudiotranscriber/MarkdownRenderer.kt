package com.example.pathaudiotranscriber

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

fun renderMarkdown(text: String, primaryColor: Color, textColor: Color = Color.Unspecified): AnnotatedString {
    return buildAnnotatedString {
        val lines = text.split("\n")
        lines.forEachIndexed { index, line ->
            when {
                line.startsWith("# ") -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Black, fontSize = 22.sp, color = primaryColor)) {
                        append(line.substring(2))
                    }
                }
                line.startsWith("## ") -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = primaryColor)) {
                        append(line.substring(3))
                    }
                }
                line.startsWith("### ") -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp, color = primaryColor)) {
                        append(line.substring(4))
                    }
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor)) {
                        append(" • ")
                    }
                    appendLineWithFormatting(line.substring(2), primaryColor, textColor)
                }
                else -> {
                    appendLineWithFormatting(line, primaryColor, textColor)
                }
            }
            if (index < lines.size - 1) append("\n")
        }
    }
}

private fun AnnotatedString.Builder.appendLineWithFormatting(line: String, primaryColor: Color, textColor: Color) {
    // **kalın**  ==fosforlu vurgu==  {#rrggbb|renkli metin}
    val regex = Regex("\\*\\*(.+?)\\*\\*|==(.+?)==|\\{#([0-9A-Fa-f]{6})\\|(.+?)\\}")
    var lastMatchEnd = 0
    regex.findAll(line).forEach { match ->
        val plainText = line.substring(lastMatchEnd, match.range.first)
        if (plainText.isNotEmpty()) {
            withStyle(SpanStyle(color = textColor)) {
                append(plainText)
            }
        }
        
        val bold = match.groupValues[1]
        val highlight = match.groupValues[2]
        val hex = match.groupValues[3]
        val colored = match.groupValues[4]
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor)) {
                append(bold)
            }
            highlight.isNotEmpty() -> withStyle(SpanStyle(background = Color(0xFFFFF176), color = Color(0xFF212121), fontWeight = FontWeight.Medium)) {
                append(highlight)
            }
            colored.isNotEmpty() -> {
                val c = try { Color(("ff" + hex.lowercase()).toLong(16)) } catch (e: Exception) { primaryColor }
                withStyle(SpanStyle(color = c, fontWeight = FontWeight.SemiBold)) {
                    append(colored)
                }
            }
            else -> append(match.value)
        }
        lastMatchEnd = match.range.last + 1
    }
    val remaining = line.substring(lastMatchEnd)
    if (remaining.isNotEmpty()) {
        withStyle(SpanStyle(color = textColor)) {
            append(remaining)
        }
    }
}
