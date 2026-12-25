package com.aaftab.orion

import java.math.BigDecimal
import java.math.MathContext

// The input limit also bounds recursive nesting and the number of operations.
class Arithmetic(private val input: String) {
    private var index = 0
    private val precision = MathContext.DECIMAL64

    fun evaluate(): String {
        require(input.length in 1..96)
        val answer = sum()
        require(index == input.length)
        return answer.stripTrailingZeros().toPlainString()
    }

    private fun take(c: Char): Boolean {
        while (input.getOrNull(index) == ' ') index++
        if (input.getOrNull(index) != c) return false
        index++
        return true
    }

    private fun sum(): BigDecimal {
        var result = product()
        while (true) result = when {
            take('+') -> result.add(product(), precision)
            take('-') -> result.subtract(product(), precision)
            else -> return result
        }
    }

    private fun product(): BigDecimal {
        var result = atom()
        while (true) result = when {
            take('*') || take('×') -> result.multiply(atom(), precision)
            take('/') || take('÷') -> result.divide(atom(), precision)
            else -> return result
        }
    }

    private fun atom(): BigDecimal {
        if (take('-')) return atom().negate()
        if (take('+')) return atom()
        if (take('(')) {
            val value = sum()
            require(take(')'))
            return value
        }
        val start = index
        while (index < input.length && input[index] in "0123456789.") index++
        return input.substring(start, index).toBigDecimal()
    }
}
