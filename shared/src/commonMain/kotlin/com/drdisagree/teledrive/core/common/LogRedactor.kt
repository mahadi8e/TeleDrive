package com.drdisagree.teledrive.core.common

/**
 * Last line of defence for logs: call sites should never log secrets, but any
 * message or exception text that reaches SafeLog / the debug log file is
 * scrubbed of the shapes secrets and personal data take — login links, URLs
 * with query strings, absolute file paths, e-mail addresses, phone/chat ids
 * and long hex tokens.
 */
object LogRedactor {

    private val tgLink = Regex("""tg://\S+""")
    private val url = Regex("""https?://[^\s/?#]+(?:/[^\s?#]*)?(?:\?\S*)?""")
    private val unixPath = Regex("""(?:/[\w.\-]+){2,}""")
    private val windowsPath = Regex("""[A-Za-z]:\\(?:[\w.\- ]+\\)*[\w.\- ]*""")
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")
    private val longHex = Regex("""\b[0-9a-fA-F]{24,}\b""")
    private val longDigits = Regex("""\+?\d[\d\s\-]{6,}\d""")

    fun redact(text: String): String = text
        .replace(tgLink, "tg://[redacted]")
        .replace(url) { match ->
            val value = match.value
            val hostEnd = value.indexOf('/', value.indexOf("://") + 3)
            if (hostEnd < 0) value else value.substring(0, hostEnd) + "/[redacted]"
        }
        .replace(windowsPath, "[path]")
        .replace(unixPath, "[path]")
        .replace(email, "[email]")
        .replace(longHex, "[secret]")
        .replace(longDigits, "[id]")
}
