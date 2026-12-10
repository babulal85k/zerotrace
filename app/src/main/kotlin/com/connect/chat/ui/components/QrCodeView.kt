package com.connect.chat.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.connect.chat.ui.theme.LocalZeroTraceTokens

@Composable
fun QrCodeView(
    payload: String,
    modifier: Modifier = Modifier,
    size: Dp = 188.dp,
    foregroundColor: Color = if (LocalZeroTraceTokens.current.isDark) {
        LocalZeroTraceTokens.current.mainBg
    } else {
        LocalZeroTraceTokens.current.primaryText
    },
    backgroundColor: Color = Color.White
) {
    val matrix = remember(payload) { QrEncoder.encode(payload) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(18.dp))
            .background(backgroundColor)
            .padding(14.dp)
            .semantics { contentDescription = "Profile QR Code for sharing ZeroTrace invite" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val count = matrix.size
            if (count <= 0) return@Canvas
            val cellSize = this.size.minDimension / count.toFloat()
            val offsetX = (this.size.width - cellSize * count) / 2f
            val offsetY = (this.size.height - cellSize * count) / 2f

            for (y in 0 until count) {
                for (x in 0 until count) {
                    if (matrix[y][x]) {
                        drawRect(
                            color = foregroundColor,
                            topLeft = Offset(offsetX + x * cellSize, offsetY + y * cellSize),
                            size = Size(cellSize + 0.5f, cellSize + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pure Kotlin QR Code encoder (ISO/IEC 18004, Byte mode, ECC Level M, Versions 1..6).
 */
internal object QrEncoder {
    // Version capacity (Byte mode, ECC Level M): total codewords, ecc codewords, data bytes max
    private class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val eccCodewords: Int,
        val alignPos: IntArray
    )

    private val SPECS = listOf(
        VersionSpec(1, 21, 16, 10, intArrayOf()),
        VersionSpec(2, 25, 28, 16, intArrayOf(6, 18)),
        VersionSpec(3, 29, 44, 26, intArrayOf(6, 22)),
        VersionSpec(4, 33, 64, 36, intArrayOf(6, 26)), // 2 blocks of 32 data + 18 ecc
        VersionSpec(5, 37, 86, 48, intArrayOf(6, 30)), // 2 blocks of 43 data + 24 ecc
        VersionSpec(6, 41, 108, 64, intArrayOf(6, 34)) // 4 blocks of 27 data + 16 ecc
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) GF_EXP[i] = GF_EXP[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else GF_EXP[GF_LOG[a] + GF_LOG[b]]

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsCompute(data: IntArray, eccCount: Int): IntArray {
        val gen = rsGeneratorPoly(eccCount)
        val res = IntArray(data.size + eccCount)
        System.arraycopy(data, 0, res, 0, data.size)
        for (i in data.indices) {
            val coef = res[i]
            if (coef != 0) {
                for (j in 1 until gen.size) {
                    res[i + j] = res[i + j] xor gfMul(gen[j], coef)
                }
            }
        }
        return res.copyOfRange(data.size, res.size)
    }

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        // Pick smallest version (up to 6 -> max 106 bytes)
        val spec = SPECS.firstOrNull { bytes.size + 2 <= it.dataCodewords } ?: SPECS.last()
        val payloadBytes = if (bytes.size + 2 > spec.dataCodewords) {
            bytes.copyOf(spec.dataCodewords - 2)
        } else {
            bytes
        }

        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun appendBits(value: Int, len: Int) {
            for (i in (len - 1) downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }

        // Mode indicator: Byte (0100)
        appendBits(0b0100, 4)
        // Character count indicator (8 bits for versions 1..9)
        appendBits(payloadBytes.size, 8)
        for (b in payloadBytes) appendBits(b.toInt() and 0xFF, 8)

        val totalDataBits = spec.dataCodewords * 8
        val terminatorLen = minOf(4, totalDataBits - bits.size)
        repeat(terminatorLen) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        var padToggle = true
        while (bits.size < totalDataBits) {
            appendBits(if (padToggle) 0xEC else 0x11, 8)
            padToggle = !padToggle
        }

        val dataCodewords = IntArray(spec.dataCodewords) { idx ->
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[idx * 8 + b]
            }
            v
        }

        val finalCodewords = interleaveBlocks(spec, dataCodewords)
        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFunctionPatterns(spec, modules, isFunction)
        drawCodewords(size, modules, isFunction, finalCodewords)

        // Apply best mask (0..7)
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0 until 8) {
            val candidate = Array(size) { y -> modules[y].clone() }
            applyMask(size, candidate, isFunction, mask)
            drawFormatBits(size, candidate, isFunction, mask)
            val penalty = computePenalty(size, candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
            }
        }

        applyMask(size, modules, isFunction, bestMask)
        drawFormatBits(size, modules, isFunction, bestMask)
        return modules
    }

    private fun interleaveBlocks(spec: VersionSpec, data: IntArray): IntArray {
        val blockCount = when (spec.version) {
            4, 5 -> 2
            6 -> 4
            else -> 1
        }
        val dataPerBlock = spec.dataCodewords / blockCount
        val eccPerBlock = spec.eccCodewords / blockCount

        val dataBlocks = Array(blockCount) { b ->
            data.copyOfRange(b * dataPerBlock, (b + 1) * dataPerBlock)
        }
        val eccBlocks = Array(blockCount) { b ->
            rsCompute(dataBlocks[b], eccPerBlock)
        }

        val out = IntArray(spec.dataCodewords + spec.eccCodewords)
        var k = 0
        for (i in 0 until dataPerBlock) {
            for (b in 0 until blockCount) out[k++] = dataBlocks[b][i]
        }
        for (i in 0 until eccPerBlock) {
            for (b in 0 until blockCount) out[k++] = eccBlocks[b][i]
        }
        return out
    }

    private fun setFunc(modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, x: Int, y: Int, dark: Boolean) {
        modules[y][x] = dark
        isFunc[y][x] = true
    }

    private fun drawFinder(modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, cx: Int, cy: Int) {
        val size = modules.size
        for (dy in -4..4) {
            for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until size && y in 0 until size) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val dark = dist != 2 && dist != 4
                    setFunc(modules, isFunc, x, y, dark)
                }
            }
        }
    }

    private fun drawAlign(modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, cx: Int, cy: Int) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setFunc(modules, isFunc, cx + dx, cy + dy, dist != 1)
            }
        }
    }

    private fun drawFunctionPatterns(spec: VersionSpec, modules: Array<BooleanArray>, isFunc: Array<BooleanArray>) {
        val size = spec.size
        // Timing patterns
        for (i in 0 until size) {
            setFunc(modules, isFunc, 6, i, i % 2 == 0)
            setFunc(modules, isFunc, i, 6, i % 2 == 0)
        }
        // Finder patterns
        drawFinder(modules, isFunc, 3, 3)
        drawFinder(modules, isFunc, size - 4, 3)
        drawFinder(modules, isFunc, 3, size - 4)

        // Alignment patterns
        val pos = spec.alignPos
        for (y in pos) {
            for (x in pos) {
                if (!isFunc[y][x]) {
                    drawAlign(modules, isFunc, x, y)
                }
            }
        }

        // Format info placeholders + dark module
        drawFormatBits(size, modules, isFunc, 0)
    }

    private fun drawFormatBits(size: Int, modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, mask: Int) {
        // ECC Level M = 00
        val data = (0b00 shl 3) or mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) setFunc(modules, isFunc, 8, i, ((bits ushr i) and 1) != 0)
        setFunc(modules, isFunc, 8, 7, ((bits ushr 6) and 1) != 0)
        setFunc(modules, isFunc, 8, 8, ((bits ushr 7) and 1) != 0)
        setFunc(modules, isFunc, 7, 8, ((bits ushr 8) and 1) != 0)
        for (i in 9..14) setFunc(modules, isFunc, 14 - i, 8, ((bits ushr i) and 1) != 0)

        for (i in 0..7) setFunc(modules, isFunc, size - 1 - i, 8, ((bits ushr i) and 1) != 0)
        for (i in 8..14) setFunc(modules, isFunc, 8, size - 15 + i, ((bits ushr i) and 1) != 0)
        setFunc(modules, isFunc, 8, size - 8, true)
    }

    private fun drawCodewords(size: Int, modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, codewords: IntArray) {
        var bitIndex = 0
        val totalBits = codewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunc[y][x] && bitIndex < totalBits) {
                        val cw = codewords[bitIndex ushr 3]
                        val bit = (cw ushr (7 - (bitIndex and 7))) and 1
                        modules[y][x] = bit != 0
                        bitIndex++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(size: Int, modules: Array<BooleanArray>, isFunc: Array<BooleanArray>, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (isFunc[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                    else -> false
                }
                if (invert) modules[y][x] = !modules[y][x]
            }
        }
    }

    private fun computePenalty(size: Int, m: Array<BooleanArray>): Int {
        var penalty = 0
        for (y in 0 until size) {
            var runColor = m[y][0]
            var runLen = 1
            for (x in 1 until size) {
                if (m[y][x] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = m[y][x]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = m[0][x]
            var runLen = 1
            for (y in 1 until size) {
                if (m[y][x] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = m[y][x]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y][x]
                if (m[y][x + 1] == c && m[y + 1][x] == c && m[y + 1][x + 1] == c) {
                    penalty += 3
                }
            }
        }
        return penalty
    }
}
