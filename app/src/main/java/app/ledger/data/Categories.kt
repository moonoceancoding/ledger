package app.ledger.data

object Categories {
    val expense = listOf(
        "Food", "Groceries", "Transport", "Fuel", "Shopping", "Bills", "Rent",
        "Health", "Entertainment", "Education", "Travel", "Business", "Other",
    )
    val income = listOf("Salary", "Business", "Rental", "Interest", "Refund", "Gift", "Other")

    fun forType(type: String) = if (type == TxType.INCOME) income else expense

    private val keywords: Map<String, List<String>> = mapOf(
        "Food" to listOf("zomato", "swiggy", "restaurant", "cafe", "pizza", "domino", "mcdonald", "kfc", "burger",
            "hotel", "dhaba", "lunch", "dinner", "breakfast", "tea", "chai", "snack", "juice", "food"),
        "Groceries" to listOf("bigbasket", "blinkit", "zepto", "dmart", "grocer", "kirana", "mart", "milk", "dairy", "vegetable", "fruit"),
        "Transport" to listOf("uber", "ola", "rapido", "metro", "irctc", "redbus", "fastag", "parking", "auto", "bus", "taxi", "cab"),
        "Fuel" to listOf("petrol", "diesel", "fuel", "hpcl", "bpcl", "iocl", "indianoil", "shell"),
        "Shopping" to listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "shopping", "clothes"),
        "Rent" to listOf("rent", "landlord"),
        "Bills" to listOf("airtel", "jio", "vodafone", "bsnl", "electricity", "mahavitaran", "msedcl", "recharge", "broadband", "insurance", "lic", "bill"),
        "Health" to listOf("pharmacy", "medical", "hospital", "clinic", "apollo", "medplus", "1mg", "medicine", "doctor"),
        "Entertainment" to listOf("netflix", "hotstar", "spotify", "bookmyshow", "prime", "youtube", "movie"),
        "Education" to listOf("udemy", "coursera", "school", "college", "exam", "tuition", "course", "book"),
    )

    /** Short keywords must match a whole word; longer ones may match inside a word. */
    private fun hit(text: String, tokens: Set<String>, w: String) =
        if (w.length <= 4) w in tokens else w in text

    fun guess(text: String, type: String): String {
        val m = text.lowercase()
        val tokens = m.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        if (type == TxType.INCOME) {
            return when {
                "salary" in m -> "Salary"
                "interest" in m -> "Interest"
                "refund" in m -> "Refund"
                "rent" in tokens -> "Rental"
                else -> "Other"
            }
        }
        for ((cat, words) in keywords) if (words.any { hit(m, tokens, it) }) return cat
        return "Other"
    }
}
