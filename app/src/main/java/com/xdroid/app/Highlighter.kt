package com.xdroid.app

import android.text.Editable
import android.text.Spanned
import android.text.style.ForegroundColorSpan

class HlSpan(color: Int) : ForegroundColorSpan(color)

/** Python সিনট্যাক্স হাইলাইটার */
class Highlighter(private val accent: Int) {
    private val cString = 0xFF98C379.toInt()
    private val cComment = 0xFF7F848E.toInt()
    private val cNumber = 0xFFD19A66.toInt()
    private val cBuiltin = 0xFFE5C07B.toInt()
    private val cDef = 0xFF61AFEF.toInt()

    private val kw = setOf(
        "False", "None", "True", "and", "as", "assert", "async", "await", "break", "class",
        "continue", "def", "del", "elif", "else", "except", "finally", "for", "from", "global",
        "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise", "return",
        "try", "while", "with", "yield", "match", "case"
    )
    private val builtins = setOf(
        "print", "len", "range", "int", "str", "float", "list", "dict", "set", "tuple", "bool",
        "input", "open", "sum", "min", "max", "abs", "sorted", "enumerate", "zip", "map", "filter",
        "type", "isinstance", "super", "self", "object", "Exception", "ValueError", "TypeError",
        "KeyError", "IndexError", "round", "any", "all", "reversed", "format", "repr", "id",
        "iter", "next", "vars", "dir", "getattr", "setattr", "hasattr"
    )

    private val tokRe = Regex(
        """("{3}[\s\S]*?"{3}|'{3}[\s\S]*?'{3})|("(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*')|(#[^\n]*)"""
    )
    private val wordRe = Regex("""\b[A-Za-z_]\w*|\b\d[\w.]*""")
    private val defRe = Regex("""\b(?:def|class)\s+([A-Za-z_]\w*)""")

    private fun mark(e: Editable, s: Int, t: Int, color: Int) {
        e.setSpan(HlSpan(color), s, t, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    fun apply(e: Editable) {
        for (s in e.getSpans(0, e.length, HlSpan::class.java)) e.removeSpan(s)
        if (e.length > 150000) return
        val text = e.toString()
        val covered = BooleanArray(text.length)

        for (m in tokRe.findAll(text)) {
            val color = if (m.value.startsWith("#")) cComment else cString
            mark(e, m.range.first, m.range.last + 1, color)
            for (i in m.range) covered[i] = true
        }
        for (m in wordRe.findAll(text)) {
            val s = m.range.first
            if (covered[s]) continue
            val w = m.value
            val c = when {
                w[0].isDigit() -> cNumber
                w in kw -> accent
                w in builtins -> cBuiltin
                else -> 0
            }
            if (c != 0) mark(e, s, m.range.last + 1, c)
        }
        for (m in defRe.findAll(text)) {
            val g = m.groups[1] ?: continue
            if (!covered[g.range.first]) mark(e, g.range.first, g.range.last + 1, cDef)
        }
    }
}
