package com.orqen.harness.voice

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONObject
import java.io.StringReader
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.BreakIterator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Deterministic, bounded, offline utilities. No filesystem, network, evaluator or device permissions. */
internal object AssistantUtilityTools {
    private fun field(name: String, description: String, max: Int, optional: Boolean = false) =
        AssistantField(name, description, max, optional)

    val tools = listOf(
        AssistantTool("math_calculate", "Calculate an exact decimal expression locally. Use + - * / ^ and parentheses; ^ is bounded integer exponentiation. Write percentages as fractions (20/100). No code or variables.", AssistantRisk.READ,
            listOf(field("expression", "Arithmetic expression", 240))),
        AssistantTool("units_convert", "Convert a numeric value using fixed physical units. Length: mm cm m km in ft yd mi; area: m2 km2 ft2 ha acre rai ngan square_wah; mass: mg g kg oz lb; volume: ml l us_gal; time: s min h day week; speed: m/s km/h mph; temperature: C F K; data: B KB MB GB TB KiB MiB GiB TiB. No currency or live rates.", AssistantRisk.READ,
            listOf(field("value", "Decimal value", 64), field("from", "Source unit", 24), field("to", "Target unit", 24))),
        AssistantTool("date_calculate", "Calendar calculation using ISO dates: add_days with amount, days_between with end (signed date difference), or day_of_week. No calendar account access.", AssistantRisk.READ,
            listOf(field("operation", "add_days, days_between or day_of_week", 16),
                field("start", "YYYY-MM-DD", 10), field("end", "YYYY-MM-DD for days_between", 10, true),
                field("amount", "Signed integer day count for add_days", 8, true))),
        AssistantTool("text_analyze", "Count Unicode code points, approximate locale-aware words and lines of supplied text locally. No document access.", AssistantRisk.READ,
            listOf(field("text", "Text to analyze", 8000), field("locale", "BCP-47 locale such as th-TH or en-US", 24, true))),
        AssistantTool("json_inspect", "Check JSON syntax locally; report valid/invalid and root type, without returning data values. Does not run code.", AssistantRisk.READ,
            listOf(field("json", "JSON text", 8000))),
    )
    val names = tools.map { it.name }.toSet()

    private val mc = MathContext(34, RoundingMode.HALF_EVEN)
    private fun bounded(n: BigDecimal): BigDecimal {
        require(n.precision().toLong() - n.scale().toLong() in -256L..256L || n.signum() == 0)
        return n.round(mc)
    }
    private fun decimal(n: BigDecimal) = bounded(n).stripTrailingZeros().toPlainString()
    private fun number(text: String): BigDecimal {
        require(text.length in 1..64 && text.matches(Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]{1,3})?")))
        return bounded(BigDecimal(text, mc))
    }

    fun execute(name: String, args: JSONObject): AssistantResult? {
        val tool = tools.firstOrNull { it.name == name } ?: return null
        if (!tool.validate(args)) return AssistantResult("rejected", "Invalid utility arguments.")
        return try {
            val payload = when (name) {
                "math_calculate" -> JSONObject().put("result", decimal(Expression(args.getString("expression")).evaluate()))
                    .put("precision", "34 significant decimal digits")
                "units_convert" -> {
                    val from = args.getString("from")
                    val to = args.getString("to")
                    val result = convert(number(args.getString("value")), from, to)
                    JSONObject().put("result", decimal(result)).put("unit", to)
                }
                "date_calculate" -> date(args)
                "text_analyze" -> analyze(args)
                "json_inspect" -> inspectJson(args.getString("json"))
                else -> return null
            }
            AssistantResult("succeeded", payload)
        } catch (_: Exception) {
            AssistantResult("rejected", "Invalid, incompatible or out-of-range utility input.")
        }
    }

    fun explicitCalculation(request: String, thai: Boolean): String? {
        val match = Regex("^(?:คำนวณ|calculate)\\s+([0-9eE.+*/^()\\s-]{1,240})$", RegexOption.IGNORE_CASE)
            .matchEntire(request.trim()) ?: return null
        val expression = match.groupValues[1]
        if (!expression.any(Char::isDigit)) return null
        val result = execute("math_calculate", JSONObject().put("expression", expression))
        if (result?.status != "succeeded") return if (thai) "คำนวณนิพจน์นี้ไม่ได้ค่ะ กรุณาตรวจตัวเลขและเครื่องหมายอีกครั้ง" else "I couldn't calculate that expression. Check the numbers and operators."
        val value = (result.payload as JSONObject).getString("result")
        return if (thai) "ผลลัพธ์คือ $value ค่ะ" else "The result is $value."
    }

    private class Expression(private val text: String) {
        private var pos = 0
        private var depth = 0
        fun evaluate(): BigDecimal {
            val n = sum()
            space()
            require(pos == text.length)
            return n
        }
        private fun space() { while (pos < text.length && text[pos].isWhitespace()) pos++ }
        private fun take(ch: Char): Boolean {
            space()
            if (text.getOrNull(pos) != ch) return false
            pos++
            return true
        }
        private inline fun nested(body: () -> BigDecimal): BigDecimal {
            require(++depth <= 24)
            return try { body() } finally { depth-- }
        }
        private fun sum(): BigDecimal {
            var n = product()
            while (true) n = when {
                take('+') -> bounded(n.add(product(), mc))
                take('-') -> bounded(n.subtract(product(), mc))
                else -> return n
            }
        }
        private fun product(): BigDecimal {
            var n = unary()
            while (true) n = when {
                take('*') -> bounded(n.multiply(unary(), mc))
                take('/') -> bounded(n.divide(unary(), mc))
                else -> return n
            }
        }
        private fun unary(): BigDecimal = nested {
            when {
                take('+') -> unary()
                take('-') -> unary().negate(mc)
                else -> power()
            }
        }
        private fun power(): BigDecimal {
            val n = atom()
            if (!take('^')) return n
            val exp = unary().intValueExact()
            require(exp in -64..64)
            return bounded(n.pow(exp, mc))
        }
        private fun atom(): BigDecimal {
            if (take('(')) {
                val n = nested { sum() }
                require(take(')'))
                return n
            }
            space()
            val start = pos
            while (pos < text.length && (text[pos] in '0'..'9' || text[pos] == '.')) pos++
            if (text.getOrNull(pos) in listOf('e', 'E')) {
                pos++
                if (text.getOrNull(pos) in listOf('+', '-')) pos++
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            require(pos > start)
            return number(text.substring(start, pos))
        }
    }

    private data class UnitFactor(val dimension: String, val factor: BigDecimal)
    private val units = buildMap {
        fun group(type: String, vararg values: Pair<String, String>) {
            values.forEach { (unit, factor) -> put(unit, UnitFactor(type, BigDecimal(factor))) }
        }
        group("length", "mm" to "0.001", "cm" to "0.01", "m" to "1", "km" to "1000", "in" to "0.0254",
            "ft" to "0.3048", "yd" to "0.9144", "mi" to "1609.344")
        group("area", "m2" to "1", "km2" to "1000000", "ft2" to "0.09290304", "ha" to "10000",
            "acre" to "4046.8564224", "rai" to "1600", "ngan" to "400", "square_wah" to "4")
        group("mass", "mg" to "0.000001", "g" to "0.001", "kg" to "1", "oz" to "0.028349523125", "lb" to "0.45359237")
        group("volume", "ml" to "0.001", "l" to "1", "us_gal" to "3.785411784")
        group("time", "s" to "1", "min" to "60", "h" to "3600", "day" to "86400", "week" to "604800")
        group("speed", "m/s" to "3.6", "km/h" to "1", "mph" to "1.609344")
        group("data", "B" to "1", "KB" to "1000", "MB" to "1000000", "GB" to "1000000000", "TB" to "1000000000000",
            "KiB" to "1024", "MiB" to "1048576", "GiB" to "1073741824", "TiB" to "1099511627776")
    }
    private fun convert(value: BigDecimal, from: String, to: String): BigDecimal {
        val temps = setOf("C", "F", "K")
        if (from in temps && to in temps) {
            val zero = BigDecimal("273.15")
            val five = BigDecimal(5); val nine = BigDecimal(9); val thirtyTwo = BigDecimal(32)
            val kelvin = when (from) {
                "C" -> value.add(zero, mc)
                "F" -> value.subtract(thirtyTwo, mc).multiply(five, mc).divide(nine, mc).add(zero, mc)
                else -> value
            }
            require(kelvin.signum() >= 0)
            return when (to) {
                "C" -> kelvin.subtract(zero, mc)
                "F" -> kelvin.subtract(zero, mc).multiply(nine, mc).divide(five, mc).add(thirtyTwo, mc)
                else -> kelvin
            }
        }
        val a = requireNotNull(units[from])
        val b = requireNotNull(units[to])
        require(a.dimension == b.dimension)
        return value.multiply(a.factor, mc).divide(b.factor, mc)
    }
    private fun date(args: JSONObject): JSONObject {
        fun checked(value: String) = LocalDate.parse(value).also { require(it.year in 1..9999) }
        val start = checked(args.getString("start"))
        return when (args.getString("operation")) {
            "add_days" -> {
                require(!args.has("end"))
                val amount = args.getString("amount").toLong().also { require(it in -365_000L..365_000L) }
                val result = start.plusDays(amount).also { require(it.year in 1..9999) }
                JSONObject().put("date", result.toString()).put("day_of_week", result.dayOfWeek.name)
            }
            "days_between" -> {
                require(!args.has("amount"))
                JSONObject().put("days", ChronoUnit.DAYS.between(start, checked(args.getString("end"))))
            }
            "day_of_week" -> {
                require(!args.has("amount") && !args.has("end"))
                JSONObject().put("day_of_week", start.dayOfWeek.name)
            }
            else -> error("Unknown date operation")
        }
    }
    private fun analyze(args: JSONObject): JSONObject {
        val text = args.getString("text")
        val locale = Locale.forLanguageTag(args.optString("locale", "th-TH"))
        val words = BreakIterator.getWordInstance(locale).apply { setText(text) }
        var count = 0
        var start = words.first()
        var end = words.next()
        while (end != BreakIterator.DONE) {
            if (text.substring(start, end).any { it.isLetterOrDigit() }) count++
            start = end; end = words.next()
        }
        return JSONObject().put("code_points", text.codePointCount(0, text.length))
            .put("utf16_units", text.length).put("approximate_words", count)
            .put("lines", text.lineSequence().count()).put("locale", locale.toLanguageTag())
    }
    private fun inspectJson(text: String): JSONObject {
        // Android JsonReader has explicit strict mode and rejects trailing documents.
        return try {
            // Wrap a single root so strict Android readers also accept RFC JSON scalars.
            JsonReader(StringReader("[" + text + "]")).use { reader ->
                reader.isLenient = false
                reader.beginArray()
                val root = reader.peek()
                require(root in setOf(JsonToken.BEGIN_ARRAY, JsonToken.BEGIN_OBJECT, JsonToken.STRING,
                    JsonToken.NUMBER, JsonToken.BOOLEAN, JsonToken.NULL))
                reader.skipValue()
                require(reader.peek() == JsonToken.END_ARRAY)
                reader.endArray()
                require(reader.peek() == JsonToken.END_DOCUMENT)
                JSONObject().put("valid", true).put("root_type", root.name.lowercase(Locale.ROOT))
            }
        } catch (_: Exception) {
            JSONObject().put("valid", false)
        }
    }
}
