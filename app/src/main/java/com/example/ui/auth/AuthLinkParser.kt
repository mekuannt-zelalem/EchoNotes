package com.example.ui.auth

import java.net.URLDecoder

/**
 * Parses Firebase Auth action links such as:
 * https://PROJECT.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode=...&continueUrl=...
 *
 * Only password-reset links are handled; other action modes return null.
 */
object AuthLinkParser {

    fun parseResetCode(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val query = url.substringAfter('?', "")
        if (query.isBlank()) return null

        val params = query
            .substringBefore('#')
            .split('&')
            .mapNotNull { part ->
                val index = part.indexOf('=')
                if (index <= 0) {
                    null
                } else {
                    val key = URLDecoder.decode(part.substring(0, index), "UTF-8")
                    val value = URLDecoder.decode(part.substring(index + 1), "UTF-8")
                    key to value
                }
            }
            .toMap()

        if (!params["mode"].equals("resetPassword", ignoreCase = true)) return null
        return params["oobCode"]?.takeIf { it.isNotBlank() }
    }
}
