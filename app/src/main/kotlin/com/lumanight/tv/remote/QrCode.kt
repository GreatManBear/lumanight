package com.lumanight.tv.remote

/**
 * Makes one size of QR code: version 3 (29 x 29), error correction L, up to 53 letters. That is enough for the
 * address of the phone page, and keeps a whole library out of the app.
 */
object QrCode {
    const val SIZE = 29
    const val MAX_BYTES = 53
    private const val DATA_CODEWORDS = 55
    private const val ERROR_CODEWORDS = 15

    /** Error correction L with mask 0, already protected and masked as the standard asks. */
    private const val FORMAT_BITS = 0b111011111000100

    /** Rows of dark (true) and light modules, without the quiet border. */
    fun encode(text: String): Array<BooleanArray> {
        val data = dataCodewords(text.toByteArray(Charsets.UTF_8))
        val codewords = data + errorCodewords(data)
        val dark = Array(SIZE) { BooleanArray(SIZE) }
        val taken = Array(SIZE) { BooleanArray(SIZE) }

        fun set(row: Int, column: Int, value: Boolean) {
            dark[row][column] = value
            taken[row][column] = true
        }

        fun finder(top: Int, left: Int) {
            for (r in -1..7) for (c in -1..7) {
                val row = top + r
                val column = left + c
                if (row !in 0 until SIZE || column !in 0 until SIZE) continue
                val ring = maxOf(kotlin.math.abs(r - 3), kotlin.math.abs(c - 3))
                set(row, column, ring == 3 || ring <= 1)
            }
        }
        finder(0, 0)
        finder(0, SIZE - 7)
        finder(SIZE - 7, 0)
        for (r in -2..2) for (c in -2..2) {
            set(22 + r, 22 + c, maxOf(kotlin.math.abs(r), kotlin.math.abs(c)) != 1)
        }
        for (i in 8 until SIZE - 8) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        for (i in 0..14) {
            val bit = (FORMAT_BITS shr i) and 1 == 1
            // First copy, around the top left square.
            when {
                i < 6 -> set(i, 8, bit)
                i < 8 -> set(i + 1, 8, bit)
                i == 8 -> set(8, 7, bit)
                else -> set(8, 14 - i, bit)
            }
            // Second copy, split over the other two squares.
            if (i < 8) set(8, SIZE - 1 - i, bit) else set(SIZE - 15 + i, 8, bit)
        }
        set(SIZE - 8, 8, true)

        var bit = 0
        var column = SIZE - 1
        var upwards = true
        while (column > 0) {
            if (column == 6) column--
            for (step in 0 until SIZE) {
                val row = if (upwards) SIZE - 1 - step else step
                for (c in intArrayOf(column, column - 1)) {
                    if (taken[row][c]) continue
                    val value = bit < codewords.size * 8 && (codewords[bit / 8] shr (7 - bit % 8)) and 1 == 1
                    dark[row][c] = value != ((row + c) % 2 == 0)
                    bit++
                }
            }
            column -= 2
            upwards = !upwards
        }
        return dark
    }

    private fun dataCodewords(bytes: ByteArray): IntArray {
        require(bytes.size <= MAX_BYTES) { "Too long for this QR code size" }
        val bits = StringBuilder("0100").append(binary(bytes.size))
        bytes.forEach { bits.append(binary(it.toInt() and 0xFF)) }
        bits.append("0000")
        while (bits.length % 8 != 0) bits.append('0')
        val used = bits.chunked(8).map { it.toInt(2) }
        return IntArray(DATA_CODEWORDS) { i ->
            used.getOrElse(i) { if ((i - used.size) % 2 == 0) 0xEC else 0x11 }
        }
    }

    private fun binary(value: Int): String = value.toString(2).padStart(8, '0')

    private fun errorCodewords(data: IntArray): IntArray {
        var generator = intArrayOf(1)
        var root = 1
        repeat(ERROR_CODEWORDS) {
            val next = IntArray(generator.size + 1)
            generator.forEachIndexed { i, factor ->
                next[i] = next[i] xor factor
                next[i + 1] = next[i + 1] xor multiply(factor, root)
            }
            generator = next
            root = multiply(root, 2)
        }
        val rest = data + IntArray(ERROR_CODEWORDS)
        for (i in data.indices) {
            val lead = rest[i]
            generator.forEachIndexed { j, factor -> rest[i + j] = rest[i + j] xor multiply(factor, lead) }
        }
        return rest.copyOfRange(data.size, rest.size)
    }

    /** Multiplies in the number field QR codes use (GF(256), 0x11D). */
    private fun multiply(a: Int, b: Int): Int {
        var result = 0
        var left = a
        var right = b
        while (right > 0) {
            if (right and 1 == 1) result = result xor left
            left = left shl 1
            if (left > 0xFF) left = left xor 0x11D
            right = right shr 1
        }
        return result
    }
}
