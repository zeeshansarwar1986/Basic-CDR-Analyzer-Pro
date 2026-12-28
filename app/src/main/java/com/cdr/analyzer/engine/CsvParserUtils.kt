package com.cdr.analyzer.engine

import java.nio.charset.Charset
import java.security.MessageDigest

/**
 * Low-level offline CSV utilities: encoding detection, delimiter detection,
 * RFC-4180 line parsing, and normalized structural header signature.
 */
object CsvParserUtils {

    val SUPPORTED_DELIMITERS = listOf(",", ";", "\t", "|")

    /** Detects encoding from BOM bytes or falls back to UTF-8 / ISO-8859-1 heuristic. */
    fun detectEncoding(sampleBytes: ByteArray): String {
        if (sampleBytes.size >= 3 &&
            sampleBytes[0] == 0xEF.toByte() &&
            sampleBytes[1] == 0xBB.toByte() &&
            sampleBytes[2] == 0xBF.toByte()
        ) {
            return "UTF-8"
        }
        if (sampleBytes.size >= 2) {
            val b0 = sampleBytes[0]
            val b1 = sampleBytes[1]
            if (b0 == 0xFF.toByte() && b1 == 0xFE.toByte()) return "UTF-16LE"
            if (b0 == 0xFE.toByte() && b1 == 0xFF.toByte()) return "UTF-16BE"
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
            decoder.decode(java.nio.ByteBuffer.wrap(sampleBytes))
            "UTF-8"
        } catch (_: Exception) {
            "ISO-8859-1"
        }
    }

    fun resolveCharset(encoding: String): Charset = runCatching {
        Charset.forName(encoding)
    }.getOrDefault(Charsets.UTF_8)

    fun stripBom(line: String): String = line.removePrefix("\uFEFF")

    /** Detects the most consistent delimiter across sample lines. */
    fun detectDelimiter(sampleLines: List<String>): String {
        val nonBlank = sampleLines.filter { it.isNotBlank() }.take(15)
        if (nonBlank.isEmpty()) return ","

        var bestDelimiter = ","
        var bestScore = -1.0

        for (delimiter in SUPPORTED_DELIMITERS) {
            val counts = nonBlank.map { parseLine(it, delimiter).size }
            val avg = counts.average()
            if (avg <= 1.0) continue
            val variance = counts.map { (it - avg) * (it - avg) }.average()
            val consistencyBonus = if (variance == 0.0) 10.0 else 1.0 / (1.0 + variance)
            val score = avg * consistencyBonus
            if (score > bestScore) {
                bestScore = score
                bestDelimiter = delimiter
            }
        }
        return bestDelimiter
    }

    /** RFC-4180 compliant single-line CSV parser handling quoted fields and escaped quotes. */
    fun parseLine(line: String, delimiter: String): List<String> {
        val delimChar = delimiter.firstOrNull() ?: ','
        val result = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimChar && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.setLength(0)
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    /** Canonical normalized header token (lowercased, punctuation removed). */
    fun normalizeHeader(header: String): String =
        header.lowercase()
            .replace("\uFEFF", "")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')

    /**
     * Produces a deterministic structural header signature independent of whitespace/casing,
     * preserving column order.
     */
    fun buildHeaderSignature(headers: List<String>, delimiter: String): String {
        val canonical = "${normalizeDelimiterToken(delimiter)}|${headers.size}|" +
            headers.joinToString("|") { normalizeHeader(it) }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun normalizeDelimiterToken(delimiter: String): String = when (delimiter) {
        "\t" -> "TAB"
        ";" -> "SEMI"
        "|" -> "PIPE"
        else -> "COMMA"
    }

    fun displayDelimiter(delimiter: String): String = when (delimiter) {
        "\t" -> "Tab (\\t)"
        ";" -> "Semicolon (;)"
        "|" -> "Pipe (|)"
        else -> "Comma (,)"
    }
}
