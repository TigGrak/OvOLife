package com.ovolife.app.ui.util

import java.util.Locale
import kotlin.math.max

/** Semantic-ish version comparison that keeps and orders pre-release suffixes. */
object VersionComparator {

    fun normalize(version: String): String =
        version.trim().removePrefix("v").removePrefix("V").substringBefore("+").trim()

    fun compare(a: String, b: String): Int {
        val left = parse(a)
        val right = parse(b)
        val size = max(left.first.size, right.first.size)
        for (i in 0 until size) {
            val l = left.first.getOrElse(i) { 0 }
            val r = right.first.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }
        val leftPre = left.second
        val rightPre = right.second
        if (leftPre.isEmpty() && rightPre.isEmpty()) return 0
        if (leftPre.isEmpty()) return 1
        if (rightPre.isEmpty()) return -1
        return comparePreRelease(leftPre, rightPre)
    }

    private fun parse(version: String): Pair<List<Int>, String> {
        val normalized = normalize(version)
        val separatorIndex = normalized.indexOfAny(charArrayOf('-', '_'))
        val base = if (separatorIndex >= 0) normalized.substring(0, separatorIndex) else normalized
        val pre = if (separatorIndex >= 0) normalized.substring(separatorIndex + 1) else ""
        val numbers = base.split('.').map { part ->
            part.takeWhile(Char::isDigit).toIntOrNull() ?: 0
        }
        return numbers to pre
    }

    private fun comparePreRelease(left: String, right: String): Int {
        val l = identifiers(left)
        val r = identifiers(right)
        val size = max(l.size, r.size)
        for (i in 0 until size) {
            val lPart = l.getOrNull(i) ?: return -1
            val rPart = r.getOrNull(i) ?: return 1
            val leftNumeric = lPart.all(Char::isDigit)
            val rightNumeric = rPart.all(Char::isDigit)
            val result = when {
                leftNumeric && rightNumeric -> lPart.toLong().compareTo(rPart.toLong())
                leftNumeric -> -1
                rightNumeric -> 1
                else -> lPart.lowercase(Locale.ROOT).compareTo(rPart.lowercase(Locale.ROOT))
            }
            if (result != 0) return result
        }
        return 0
    }

    private fun identifiers(value: String): List<String> =
        Regex("[0-9]+|[^0-9]+").findAll(value).map { it.value }.toList()
}
