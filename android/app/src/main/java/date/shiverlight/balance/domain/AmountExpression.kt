package date.shiverlight.balance.domain

sealed interface AmountExpressionStatus {
    data class Valid(val cents: Long) : AmountExpressionStatus
    data object Zero : AmountExpressionStatus
    data object Negative : AmountExpressionStatus
    data object IncompleteExpression : AmountExpressionStatus
    data object Overflow : AmountExpressionStatus

    val validCents: Long?
        get() = (this as? Valid)?.cents

    val errorMessage: String?
        get() = when (this) {
            is Valid -> null
            is Zero -> "请输入大于 0 的金额"
            is Negative -> "计算结果不能为负数"
            is IncompleteExpression -> "请先完成算式输入"
            is Overflow -> "金额超出支持范围"
        }
}

class AmountExpressionEngine(initialCents: Long? = null) {
    companion object {
        const val MAX_AMOUNT_CENTS = 999_999_999_99L
    }

    sealed interface Token {
        data class Operand(val value: String) : Token
        data class Op(val symbol: Char) : Token
    }

    private val _tokens = mutableListOf<Token>()
    val tokens: List<Token> get() = _tokens

    init {
        if (initialCents != null && initialCents > 0L) {
            val raw = AmountParser.formatCompact(initialCents).replace(",", "")
            _tokens.add(Token.Operand(raw))
        }
    }

    val isEmpty: Boolean get() = _tokens.isEmpty()

    val hasOperator: Boolean get() = _tokens.any { it is Token.Op }

    val expressionDisplayText: String
        get() = if (_tokens.isEmpty()) {
            "0.00"
        } else {
            _tokens.joinToString("") { token ->
                when (token) {
                    is Token.Operand -> token.value
                    is Token.Op -> " ${token.symbol} "
                }
            }
        }

    fun appendDigit(digit: Char) {
        if (!digit.isDigit()) return
        val last = _tokens.lastOrNull()
        if (last is Token.Operand) {
            val current = last.value
            val dotIdx = current.indexOf('.')
            if (dotIdx >= 0) {
                val fracCount = current.length - dotIdx - 1
                if (fracCount >= 2) return
                val updated = current + digit
                val parsed = runCatching { AmountParser.parseCents(updated) }.getOrNull() ?: return
                if (parsed > MAX_AMOUNT_CENTS) return
                _tokens[_tokens.lastIndex] = Token.Operand(updated)
            } else {
                val updated = if (current == "0") digit.toString() else current + digit
                val parsed = runCatching { AmountParser.parseCents(updated) }.getOrNull() ?: return
                if (parsed > MAX_AMOUNT_CENTS) return
                _tokens[_tokens.lastIndex] = Token.Operand(updated)
            }
        } else {
            _tokens.add(Token.Operand(digit.toString()))
        }
    }

    fun appendDoubleZero() {
        val last = _tokens.lastOrNull()
        if (last is Token.Operand) {
            val current = last.value
            if (current == "0") return
            val dotIdx = current.indexOf('.')
            if (dotIdx >= 0) {
                val fracCount = current.length - dotIdx - 1
                if (fracCount >= 2) return
                val toAdd = if (fracCount == 1) "0" else "00"
                val updated = current + toAdd
                val parsed = runCatching { AmountParser.parseCents(updated) }.getOrNull() ?: return
                if (parsed > MAX_AMOUNT_CENTS) return
                _tokens[_tokens.lastIndex] = Token.Operand(updated)
            } else {
                val updated = current + "00"
                val parsed = runCatching { AmountParser.parseCents(updated) }.getOrNull() ?: return
                if (parsed > MAX_AMOUNT_CENTS) return
                _tokens[_tokens.lastIndex] = Token.Operand(updated)
            }
        } else {
            _tokens.add(Token.Operand("0"))
        }
    }

    fun appendDecimalPoint() {
        val last = _tokens.lastOrNull()
        if (last is Token.Operand) {
            if ('.' in last.value) return
            _tokens[_tokens.lastIndex] = Token.Operand(last.value + ".")
        } else {
            _tokens.add(Token.Operand("0."))
        }
    }

    fun appendOperator(op: Char) {
        if (op != '+' && op != '-') return
        if (_tokens.isEmpty()) {
            _tokens.add(Token.Operand("0"))
            _tokens.add(Token.Op(op))
            return
        }
        when (val last = _tokens.last()) {
            is Token.Op -> _tokens[_tokens.lastIndex] = Token.Op(op)
            is Token.Operand -> {
                val normalized = if (last.value.endsWith(".")) last.value.dropLast(1) else last.value
                _tokens[_tokens.lastIndex] = Token.Operand(normalized)
                _tokens.add(Token.Op(op))
            }
        }
    }

    fun backspace() {
        if (_tokens.isEmpty()) return
        when (val last = _tokens.last()) {
            is Token.Op -> _tokens.removeAt(_tokens.lastIndex)
            is Token.Operand -> {
                if (last.value.length <= 1) {
                    _tokens.removeAt(_tokens.lastIndex)
                } else {
                    _tokens[_tokens.lastIndex] = Token.Operand(last.value.dropLast(1))
                }
            }
        }
    }

    fun clear() {
        _tokens.clear()
    }

    fun evaluate(): AmountExpressionStatus {
        if (_tokens.isEmpty()) return AmountExpressionStatus.Zero
        if (_tokens.last() is Token.Op) return AmountExpressionStatus.IncompleteExpression
        return evaluateTokens(_tokens)
    }

    private fun evaluateTokens(list: List<Token>): AmountExpressionStatus {
        var total = 0L
        var pendingOp = '+'
        for (token in list) {
            when (token) {
                is Token.Op -> pendingOp = token.symbol
                is Token.Operand -> {
                    val clean = if (token.value.endsWith(".")) token.value.dropLast(1) else token.value
                    val value = try {
                        AmountParser.parseCents(clean.ifEmpty { "0" })
                    } catch (_: Exception) {
                        return AmountExpressionStatus.Overflow
                    }
                    try {
                        total = if (pendingOp == '+') {
                            Math.addExact(total, value)
                        } else {
                            Math.subtractExact(total, value)
                        }
                        if (total > MAX_AMOUNT_CENTS) return AmountExpressionStatus.Overflow
                    } catch (_: ArithmeticException) {
                        return AmountExpressionStatus.Overflow
                    }
                }
            }
        }
        return when {
            total < 0L -> AmountExpressionStatus.Negative
            total == 0L -> AmountExpressionStatus.Zero
            else -> AmountExpressionStatus.Valid(total)
        }
    }

    val previewCents: Long
        get() {
            val working = if (_tokens.lastOrNull() is Token.Op) _tokens.dropLast(1) else _tokens
            if (working.isEmpty()) return 0L
            return when (val res = evaluateTokens(working)) {
                is AmountExpressionStatus.Valid -> res.cents
                is AmountExpressionStatus.Negative -> {
                    var total = 0L
                    var op = '+'
                    for (t in working) {
                        when (t) {
                            is Token.Op -> op = t.symbol
                            is Token.Operand -> {
                                val clean = if (t.value.endsWith(".")) t.value.dropLast(1) else t.value
                                val v = runCatching { AmountParser.parseCents(clean.ifEmpty { "0" }) }.getOrDefault(0L)
                                total = if (op == '+') total + v else total - v
                            }
                        }
                    }
                    total
                }
                else -> 0L
            }
        }

    val formattedDisplayAmount: String
        get() {
            if (_tokens.isEmpty()) return "0.00"
            if (!hasOperator) {
                val first = _tokens.firstOrNull() as? Token.Operand
                if (first != null) return formatTypingOperand(first.value)
            }
            return AmountParser.formatFixedTwoDecimals(previewCents, includeSign = false, includeCurrencySymbol = false)
        }

    private fun formatTypingOperand(raw: String): String {
        val parts = raw.split(".")
        val intVal = parts[0].toLongOrNull() ?: 0L
        val grouped = AmountParser.formatCompact(intVal * 100L)
        return if (parts.size == 2) "$grouped.${parts[1]}" else grouped
    }
}
