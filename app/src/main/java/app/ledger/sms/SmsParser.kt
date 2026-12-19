package app.ledger.sms

import app.ledger.Money
import app.ledger.data.TxType

data class ParsedSms(
    val type: String,
    val amountMinor: Long,
    val merchant: String,
    /** Bank reference number, used only to build a duplicate-detection hash. Never stored. */
    val refId: String?,
)

/**
 * Best-effort parser for Indian bank debit/credit alerts. Returns null for anything that is not
 * clearly a completed transaction (OTPs, due reminders, promotions, failed payments, ...).
 * Every parsed entry goes to the review inbox, so mistakes are caught by the user.
 */
object SmsParser {
    private val ci = RegexOption.IGNORE_CASE

    private val blockRx = Regex(
        """\b(otp|one[\s-]?time|verification code|cvv|password|passcode|request(ed)?|due (on|by|date)|""" +
            """will be (debited|credited)|mandate|declined|failed|unsuccessful|offer|apply now|pre-?approved|click)\b""",
        ci,
    )
    private val cardRx = Regex("""\b(credit|debit)\s+card\b""", ci)
    private val debitRx = Regex("""\b(debited|spent|withdrawn|paid|sent|purchased?|dr|used for)\b""", ci)
    private val creditRx = Regex("""\b(credited|received|deposited|refund(ed)?|cr)\b""", ci)
    private val amountRx = Regex("""(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", ci)
    private val refRx = Regex("""(?:ref(?:erence)?(?:\s*no)?|rrn|txn\s*id|upi)[\s:.#-]*([0-9]{9,14})""", ci)

    private const val TAIL =
        """(?=\s+(?:ref|on|upi|from|avl|bal|via|using|a/c|ac|txn|if|not|call|dated)\b|[.,;(]|$)"""
    private val toRx = Regex(
        """\b(?:trf to|transfer(?:red)? to|paid to|sent to|towards|to)\s+(?:vpa\s+)?([A-Za-z][A-Za-z0-9&'._@ -]{1,35}?)$TAIL""", ci,
    )
    private val atRx = Regex("""\b(?:at|@)\s+([A-Za-z][A-Za-z0-9&'._ -]{1,35}?)$TAIL""", ci)
    private val fromRx = Regex(
        """\b(?:from|by)\s+(?:vpa\s+)?([A-Za-z][A-Za-z0-9&'._@ -]{1,35}?)$TAIL""", ci,
    )

    private val badMerchants = setOf(
        "your", "you", "me", "the", "account", "a", "ac", "bank",
        "upi", "neft", "imps", "rtgs", "atm", "vpa", "card", "cash",
    )

    private val senderRx1 = Regex("""^[A-Za-z]{2}-[A-Za-z0-9]{3,10}(-[A-Za-z])?$""")
    private val senderRx2 = Regex("""^[A-Za-z]{4,11}$""")

    /** Bank/service senders look like "AX-HDFCBK" or "SBIINB". Personal numbers are ignored. */
    fun looksLikeBankSender(sender: String): Boolean =
        senderRx1.matches(sender) || senderRx2.matches(sender)

    fun senderLabel(sender: String): String = sender.substringAfter('-', sender).uppercase()

    fun parse(body: String): ParsedSms? {
        if (blockRx.containsMatchIn(body)) return null
        val text = cardRx.replace(body, " card ")

        val amountMatch = amountRx.findAll(text).firstOrNull { m ->
            val before = text.substring(maxOf(0, m.range.first - 18), m.range.first).lowercase()
            !("bal" in before || "limit" in before || "avl" in before)
        } ?: return null
        val amountMinor = Money.parse(amountMatch.groupValues[1]) ?: return null

        val d = debitRx.find(text)?.range?.first
        val c = creditRx.find(text)?.range?.first
        val type = when {
            d == null && c == null -> return null
            d == null -> TxType.INCOME
            c == null -> TxType.EXPENSE
            d < c -> TxType.EXPENSE
            else -> TxType.INCOME
        }

        val order = if (type == TxType.INCOME) listOf(fromRx, toRx, atRx) else listOf(toRx, atRx, fromRx)
        var merchant: String? = null
        loop@ for (rx in order) {
            for (m in rx.findAll(text)) {
                val v = m.groupValues[1].trim().trimEnd('.', '-')
                val low = v.lowercase()
                if (low in badMerchants || low.startsWith("your ") || low.startsWith("a/c")) continue
                merchant = v
                break@loop
            }
        }

        return ParsedSms(
            type = type,
            amountMinor = amountMinor,
            merchant = merchant ?: "Unknown",
            refId = refRx.find(text)?.groupValues?.get(1),
        )
    }
}
