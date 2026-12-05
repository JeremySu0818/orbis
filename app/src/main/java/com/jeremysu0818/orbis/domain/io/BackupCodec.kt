package com.jeremysu0818.orbis.domain.io

import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.IntervalType
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType

/**
 * Encodes/decodes the full local backup document (JSON). The backup contains
 * every ledger, category, transaction, budget and recurring rule plus the
 * currency preference, so a restore reproduces the app state exactly.
 */
object BackupCodec {

    const val CURRENT_FORMAT_VERSION = 1

    class BackupException(message: String) : Exception(message)

    data class BackupDocument(
        val formatVersion: Int,
        val appVersion: String,
        val exportedAtMillis: Long,
        val currencyCode: String?,
        val ledgers: List<Ledger>,
        val categories: List<Category>,
        val transactions: List<TransactionEntry>,
        val budgets: List<Budget>,
        val recurringRules: List<RecurringRule>,
    )

    fun encode(doc: BackupDocument): String {
        val map = LinkedHashMap<String, Any?>()
        map["formatVersion"] = doc.formatVersion.toLong()
        map["appVersion"] = doc.appVersion
        map["exportedAtMillis"] = doc.exportedAtMillis
        map["currencyCode"] = doc.currencyCode
        map["ledgers"] = doc.ledgers.map { ledger ->
            linkedMapOf(
                "id" to ledger.id,
                "name" to ledger.name,
                "sortOrder" to ledger.sortOrder.toLong(),
                "createdAt" to ledger.createdAt,
            )
        }
        map["categories"] = doc.categories.map { c ->
            linkedMapOf(
                "id" to c.id,
                "ledgerId" to c.ledgerId,
                "name" to c.name,
                "iconKey" to c.iconKey,
                "colorKey" to c.colorKey,
                "type" to TxnType.toDb(c.type),
                "isSystem" to c.isSystem,
                "sortOrder" to c.sortOrder.toLong(),
            )
        }
        map["transactions"] = doc.transactions.map { t ->
            linkedMapOf(
                "id" to t.id,
                "ledgerId" to t.ledgerId,
                "categoryId" to t.categoryId,
                "type" to TxnType.toDb(t.type),
                "amountMinor" to t.amountMinor,
                "note" to t.note,
                "occurredOn" to t.occurredOn,
                "recurringRuleId" to (t.recurringRuleId ?: JsonNull),
                "createdAt" to t.createdAt,
                "updatedAt" to t.updatedAt,
            )
        }
        map["budgets"] = doc.budgets.map { b ->
            linkedMapOf(
                "id" to b.id,
                "ledgerId" to b.ledgerId,
                "categoryId" to (b.categoryId ?: JsonNull),
                "periodType" to PeriodType.toDb(b.periodType),
                "amountMinor" to b.amountMinor,
            )
        }
        map["recurringRules"] = doc.recurringRules.map { r ->
            linkedMapOf(
                "id" to r.id,
                "ledgerId" to r.ledgerId,
                "categoryId" to r.categoryId,
                "type" to TxnType.toDb(r.type),
                "amountMinor" to r.amountMinor,
                "note" to r.note,
                "interval" to IntervalType.toDb(r.interval),
                "startOn" to r.startOn,
                "endOn" to (r.endOn ?: JsonNull),
                "nextOn" to r.nextOn,
                "status" to RuleStatus.toDb(r.status),
                "createdAt" to r.createdAt,
                "updatedAt" to r.updatedAt,
            )
        }
        return Json.write(map)
    }

    /** Marker object meaning explicit JSON null (Json.write(null) also emits null). */
    private val JsonNull = null

    fun decode(text: String): BackupDocument {
        val root = try {
            Json.parseObject(text)
        } catch (e: Json.ParseException) {
            throw BackupException("Invalid JSON: ${e.message}")
        }
        val version = (root["formatVersion"] as? Number)?.toInt()
            ?: throw BackupException("Missing formatVersion")
        if (version > CURRENT_FORMAT_VERSION) {
            throw BackupException("Unsupported backup format version $version")
        }
        val appVersion = root["appVersion"] as? String ?: ""
        val exportedAt = (root["exportedAtMillis"] as? Number)?.toLong() ?: 0L
        val currency = root["currencyCode"] as? String

        val ledgers = list(root["ledgers"]).map { obj ->
            Ledger(
                id = long(obj["id"]),
                name = str(obj["name"]),
                sortOrder = int(obj["sortOrder"]),
                createdAt = long(obj["createdAt"]),
            )
        }
        val categories = list(root["categories"]).map { obj ->
            Category(
                id = long(obj["id"]),
                ledgerId = long(obj["ledgerId"]),
                name = str(obj["name"]),
                iconKey = str(obj["iconKey"]),
                colorKey = str(obj["colorKey"]),
                type = TxnType.fromDb(int(obj["type"])),
                isSystem = bool(obj["isSystem"]),
                sortOrder = int(obj["sortOrder"]),
            )
        }
        val transactions = list(root["transactions"]).map { obj ->
            TransactionEntry(
                id = long(obj["id"]),
                ledgerId = long(obj["ledgerId"]),
                categoryId = long(obj["categoryId"]),
                type = TxnType.fromDb(int(obj["type"])),
                amountMinor = long(obj["amountMinor"]),
                note = str(obj["note"]),
                occurredOn = long(obj["occurredOn"]),
                recurringRuleId = nullableLong(obj["recurringRuleId"]),
                createdAt = long(obj["createdAt"]),
                updatedAt = long(obj["updatedAt"]),
            )
        }
        val budgets = list(root["budgets"]).map { obj ->
            Budget(
                id = long(obj["id"]),
                ledgerId = long(obj["ledgerId"]),
                categoryId = nullableLong(obj["categoryId"]),
                periodType = PeriodType.fromDb(str(obj["periodType"])),
                amountMinor = long(obj["amountMinor"]),
            )
        }
        val rules = list(root["recurringRules"]).map { obj ->
            RecurringRule(
                id = long(obj["id"]),
                ledgerId = long(obj["ledgerId"]),
                categoryId = long(obj["categoryId"]),
                type = TxnType.fromDb(int(obj["type"])),
                amountMinor = long(obj["amountMinor"]),
                note = str(obj["note"]),
                interval = IntervalType.fromDb(str(obj["interval"])),
                startOn = long(obj["startOn"]),
                endOn = nullableLong(obj["endOn"]),
                nextOn = long(obj["nextOn"]),
                status = RuleStatus.fromDb(str(obj["status"])),
                createdAt = long(obj["createdAt"]),
                updatedAt = long(obj["updatedAt"]),
            )
        }
        if (ledgers.isEmpty()) throw BackupException("Backup contains no ledgers")
        val ledgerIds = ledgers.map { it.id }.toSet()
        for (c in categories) {
            if (c.ledgerId !in ledgerIds) throw BackupException("Category ${c.id} references unknown ledger")
        }
        for (t in transactions) {
            if (t.ledgerId !in ledgerIds) throw BackupException("Transaction ${t.id} references unknown ledger")
            if (t.amountMinor <= 0) throw BackupException("Transaction ${t.id} has non-positive amount")
        }
        return BackupDocument(version, appVersion, exportedAt, currency, ledgers, categories, transactions, budgets, rules)
    }

    @Suppress("UNCHECKED_CAST")
    private fun list(value: Any?): List<Map<String, Any?>> =
        (value as? List<*>)?.map {
            it as? Map<String, Any?> ?: throw BackupException("Expected object in list")
        } ?: emptyList()

    private fun long(v: Any?): Long = (v as? Number)?.toLong() ?: 0L
    private fun int(v: Any?): Int = (v as? Number)?.toInt() ?: 0
    private fun str(v: Any?): String = v as? String ?: ""
    private fun bool(v: Any?): Boolean = v as? Boolean ?: false
    private fun nullableLong(v: Any?): Long? = (v as? Number)?.toLong()
}
