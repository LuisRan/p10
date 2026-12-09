package mx.p10

object ContentContract {
    private const val prefix = "p10:v1:"
    private val identifier = Regex("[a-z][a-z0-9-]{0,31}")

    fun validId(value: String): Boolean = value.length in 1..32 && identifier.matches(value)

    fun parseQr(payload: String): String? {
        if (payload.length !in 8..39 || !payload.startsWith(prefix)) return null
        return payload.removePrefix(prefix).takeIf(::validId)
    }

    fun encodeQr(id: String): String {
        require(validId(id)) { "Invalid exhibit ID" }
        return prefix + id
    }
}

data class Exhibit(
    val id: String,
    val title: String,
    val description: String,
    val color: String,
)

object OfflineCatalog {
    val starter = Exhibit(
        "solar",
        "Órbita solar",
        "Gira un satélite sobre una superficie y comparte la ficha con la TV.",
        "#F5AF63",
    )
}
