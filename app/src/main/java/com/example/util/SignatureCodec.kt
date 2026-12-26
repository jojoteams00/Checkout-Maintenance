package com.example.util

import java.util.Locale

data class NormPoint(val x: Float, val y: Float)

object SignatureCodec {
    private const val MAX_ENCODED_LEN = 58_000

    /**
     * Encodes normalized signature strokes (0..1 coordinates) into a compact string:
     * strokes separated by ';', points separated by ' ', coordinates separated by ','.
     */
    fun encode(strokes: List<List<NormPoint>>): String {
        val sb = StringBuilder()
        var firstStroke = true
        for (stroke in strokes) {
            if (stroke.size < 2) continue
            // Light decimation to keep vector crisp and compact
            val sampled = stroke.filterIndexed { index, _ ->
                index == 0 || index == stroke.lastIndex || index % 2 == 0
            }
            val chunk = sampled.joinToString(" ") { p ->
                val x = p.x.coerceIn(0f, 1f)
                val y = p.y.coerceIn(0f, 1f)
                String.format(Locale.US, "%.3f,%.3f", x, y)
            }
            val needed = chunk.length + if (firstStroke) 0 else 1
            if (sb.length + needed > MAX_ENCODED_LEN) break
            if (!firstStroke) sb.append(';')
            sb.append(chunk)
            firstStroke = false
        }
        return sb.toString()
    }

    fun decode(encoded: String): List<List<NormPoint>> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(';').mapNotNull { strokeStr ->
            val pts = strokeStr.split(' ').mapNotNull { ptStr ->
                val parts = ptStr.split(',')
                if (parts.size != 2) return@mapNotNull null
                val x = parts[0].toFloatOrNull() ?: return@mapNotNull null
                val y = parts[1].toFloatOrNull() ?: return@mapNotNull null
                NormPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
            }
            if (pts.size >= 2) pts else null
        }
    }
}
