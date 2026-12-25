package best.spaghetcodes.kira.utils

import java.util.concurrent.ThreadLocalRandom

object RandomUtils {

    /** Entier tiré entre [min] et [max] compris, dans n'importe quel ordre. */
    fun randomIntInRange(min: Int, max: Int): Int {
        if (min == max) return min
        val low = minOf(min, max)
        val high = maxOf(min, max).toLong() + 1
        return ThreadLocalRandom.current().nextLong(low.toLong(), high).toInt()
    }

    fun randomIntInRange(range: IntRange): Int = randomIntInRange(range.first, range.last)

    fun randomDoubleInRange(min: Double, max: Double): Double =
        min + (max - min) * ThreadLocalRandom.current().nextDouble()

    fun randomBool(): Boolean = ThreadLocalRandom.current().nextBoolean()
}
