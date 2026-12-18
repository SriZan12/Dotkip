package app.dotkip

internal enum class Mode { Text, Link, Wifi }
internal enum class Problem { Link, NetworkName, Password, TooLong, Encoding, NoCode, Binary, Read, Camera, Permission, Action }

internal data class Draft(
    val mode: Mode = Mode.Text,
    val text: String = "",
    val link: String = "",
    val ssid: String = "",
    val password: String = "",
    val secured: Boolean = true,
) {
    val activeValue get() = when (mode) {
        Mode.Text -> text
        Mode.Link -> link
        Mode.Wifi -> ssid
    }

    fun cleared() = when (mode) {
        Mode.Text -> copy(text = "")
        Mode.Link -> copy(link = "")
        Mode.Wifi -> copy(ssid = "", password = "")
    }

    fun validate(): Problem? = when {
        mode == Mode.Link && link.isNotEmpty() && !browserLink(link) -> Problem.Link
        mode == Mode.Wifi && ssid.isNotEmpty() &&
            (ssid.isBlank() || ssid.any { it.isISOControl() } || ssid.encodeToByteArray().size > 32) -> Problem.NetworkName
        mode == Mode.Wifi && secured && password.isNotEmpty() && !validWpaKey(password) -> Problem.Password
        else -> null
    }

    fun payload(): String? {
        if (activeValue.isEmpty() || validate() != null) return null
        return when (mode) {
            Mode.Text -> text
            Mode.Link -> link
            Mode.Wifi -> when {
                !secured -> "WIFI:T:nopass;S:${ssid.escaped()};;"
                password.isEmpty() -> null
                else -> "WIFI:T:WPA;S:${ssid.escaped()};P:${password.escaped()};;"
            }
        }
    }
}

private val rawPsk = Regex("[0-9A-Fa-f]{64}")

private fun validWpaKey(value: String): Boolean =
    (value.length in 8..63 && value.all { it in ' '..'~' }) || rawPsk.matches(value)

private fun String.escaped() = buildString {
    for (c in this@escaped) {
        if (c in "\\;,:\"") append('\\')
        append(c)
    }
}

// Parse a conservative HTTP(S) subset. Ambiguous destinations stay copyable as text.
private val http = Regex("""(?i)^https?://([^/?#]+)(?:[/?#].*)?$""")
private val label = Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?")
private val badEscape = Regex("%(?![a-fA-F0-9]{2})")
internal fun browserLink(raw: String): Boolean {
    if (raw.any { it.isWhitespace() || it.isISOControl() || it.category == CharCategory.FORMAT || it in "\\<>\"{}|^\u0060" }) return false
    val authority = http.matchEntire(raw)?.groupValues?.get(1) ?: return false
    if ('@' in authority || badEscape.containsMatchIn(raw)) return false
    val host = if (authority.startsWith('[')) authority.substringBefore(']') + "]" else authority.substringBefore(':')
    val suffix = authority.removePrefix(host)
    if (suffix.isNotEmpty()) {
        val port = suffix.drop(1)
        if (!suffix.startsWith(':') || port.any { it !in '0'..'9' } || (port.toIntOrNull() ?: 0) !in 1..65535) return false
    }
    if (host.startsWith('[')) {
        if (']' !in authority) return false
        val ip = host.drop(1).dropLast(1)
        val halves = ip.split("::")
        val fields = halves.flatMap { if (it.isEmpty()) emptyList() else it.split(':') }
        return ((halves.size == 2 && fields.size < 8) || (halves.size == 1 && fields.size == 8)) &&
            fields.all { it.matches(Regex("[0-9a-fA-F]{1,4}")) }
    }
    val parts = host.split('.')
    if (host.length > 253 || !parts.all(label::matches)) return false
    if (parts.last().all { it in '0'..'9' } || parts.last().startsWith("0x", true)) {
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 && it == it.toIntOrNull().toString() }
    }
    return true
}

internal fun unsupported(value: String?) = value.isNullOrEmpty() ||
    value.any { it == '\uFFFD' || (it.isISOControl() && it !in "\t\n\r") }
