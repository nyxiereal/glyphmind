// Unicode 16.0.0 algorithms; lookup data comes from the verified core pack. See NOTICE.md.
package meow.nyx.glyphmind

internal object UnicodeData {
    fun isLetter(point: Int): Boolean = inBounds(point, letterBounds)

    fun isMark(point: Int): Boolean = inBounds(point, markBounds)

    fun lowercase(point: Int): String {
        if (point == 0x130) return "i\u0307"
        var low = 0
        var high = lowercaseRanges.size / 3 - 1
        while (low <= high) {
            val middle = (low + high) / 2
            when {
                point < lowercaseRanges[middle * 3] -> high = middle - 1
                point > lowercaseRanges[middle * 3 + 1] -> low = middle + 1
                else -> return text(point + lowercaseRanges[middle * 3 + 2])
            }
        }
        return text(point)
    }

    private fun text(point: Int): String =
        if (point <= 0xffff) {
            point.toChar().toString()
        } else {
            charArrayOf((0xd800 + ((point - 0x10000) shr 10)).toChar(), (0xdc00 + ((point - 0x10000) and 0x3ff)).toChar()).concatToString()
        }

    private fun inBounds(
        point: Int,
        bounds: IntArray,
    ): Boolean {
        var low = 0
        var high = bounds.size
        while (low < high) {
            val middle = (low + high) / 2
            if (bounds[middle] <= point) low = middle + 1 else high = middle
        }
        return low % 2 == 1
    }

    private val letterBounds: IntArray get() = DataTables.ints("Unicode.letterBounds")

    private val markBounds: IntArray get() = DataTables.ints("Unicode.markBounds")

    private val lowercaseRanges: IntArray get() = DataTables.ints("Unicode.lowercaseRanges")
}
