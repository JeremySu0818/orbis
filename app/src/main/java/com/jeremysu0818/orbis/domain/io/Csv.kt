package com.jeremysu0818.orbis.domain.io

/**
 * Minimal RFC 4180 CSV reader/writer used for transaction interchange.
 * Pure Kotlin so it is unit-testable on the JVM.
 *
 * Canonical export columns: date,type,category,amount,note,ledger
 * Imports tolerate reordered/renamed headers (case-insensitive), missing
 * optional columns and header-less files (fixed column order).
 */
object Csv {

    const val HEADER = "date,type,category,amount,note,ledger"

    private val SLOT_NAMES = listOf("date", "type", "category", "amount", "note", "ledger")

    data class ParseError(val row: Int, val code: ErrorCode, val arg: String = "")

    enum class ErrorCode {
        MISSING_DATE,
        MISSING_TYPE,
        BAD_TYPE,
        MISSING_CATEGORY,
        BAD_AMOUNT,
        TOO_FEW_COLUMNS,
    }

    data class ParsedRow(
        val date: String,
        val type: String,
        val category: String,
        val amount: String,
        val note: String,
        val ledger: String?,
        /** 1-based line number in the source file (header = line 1). */
        val line: Int,
    )

    data class ParseResult(
        val rows: List<ParsedRow>,
        val errors: List<ParseError>,
    )

    fun quote(field: String): String {
        val needsQuote = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ||
            field.startsWith(" ") || field.endsWith(" ")
        return if (needsQuote) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }

    fun buildRow(vararg fields: String?): String =
        fields.joinToString(",") { quote(it ?: "") }

    /** Parses CSV text. Handles quoted fields, escaped quotes, LF/CRLF and BOM. */
    fun parse(text: String): ParseResult {
        val cleaned = if (text.startsWith("\uFEFF")) text.substring(1) else text
        val records = parseRecords(cleaned)
        if (records.isEmpty()) return ParseResult(emptyList(), emptyList())

        // Column position for each canonical slot within a data record.
        val positions = IntArray(SLOT_NAMES.size) { it }
        var startIndex = 0
        val firstHeader = records[0].map { it.trim().lowercase() }
        if (firstHeader.any { it == "date" } && firstHeader.any { it == "amount" }) {
            for (slot in SLOT_NAMES.indices) {
                positions[slot] = firstHeader.indexOf(SLOT_NAMES[slot])
            }
            startIndex = 1
        }

        val rows = mutableListOf<ParsedRow>()
        val errors = mutableListOf<ParseError>()
        for (r in startIndex until records.size) {
            val record = records[r]
            val rowNum = r + 1
            if (record.size == 1 && record[0].isBlank()) continue

            val date = cell(record, positions, 0)
            val type = cell(record, positions, 1)
            val category = cell(record, positions, 2)
            val amount = cell(record, positions, 3)
            val note = cell(record, positions, 4)
            val ledger = cell(record, positions, 5)

            if (record.size < 4) {
                errors += ParseError(rowNum, ErrorCode.TOO_FEW_COLUMNS)
                continue
            }
            if (date.isBlank()) {
                errors += ParseError(rowNum, ErrorCode.MISSING_DATE)
                continue
            }
            if (type.isBlank()) {
                errors += ParseError(rowNum, ErrorCode.MISSING_TYPE)
                continue
            }
            val normalizedType = type.trim().lowercase()
            if (normalizedType != "expense" && normalizedType != "income") {
                errors += ParseError(rowNum, ErrorCode.BAD_TYPE, type.trim())
                continue
            }
            if (category.isBlank()) {
                errors += ParseError(rowNum, ErrorCode.MISSING_CATEGORY)
                continue
            }
            if (amount.isBlank()) {
                errors += ParseError(rowNum, ErrorCode.BAD_AMOUNT, amount.trim())
                continue
            }
            rows += ParsedRow(
                date = date.trim(),
                type = normalizedType,
                category = category.trim(),
                amount = amount.trim(),
                note = note,
                ledger = ledger.trim().ifEmpty { null },
                line = r + 1,
            )
        }
        return ParseResult(rows, errors)
    }

    private fun cell(record: List<String>, positions: IntArray, slot: Int): String {
        val idx = positions[slot]
        if (idx < 0 || idx >= record.size) return ""
        return record[idx]
    }

    /** Splits CSV text into records of fields, honoring quotes and escapes. */
    private fun parseRecords(text: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val field = StringBuilder()
        val record = mutableListOf<String>()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes && c == '"' -> {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                }
                inQuotes -> field.append(c)
                c == '"' -> inQuotes = true
                c == ',' -> {
                    record += field.toString()
                    field.setLength(0)
                }
                c == '\n' || c == '\r' -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    record += field.toString()
                    field.setLength(0)
                    records += record.toList()
                    record.clear()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || record.isNotEmpty()) {
            record += field.toString()
            records += record.toList()
        }
        return records
    }
}
