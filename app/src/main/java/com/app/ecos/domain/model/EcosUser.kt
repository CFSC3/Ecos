package com.app.ecos.domain.model

data class EcosUser(
    val uid: String,
    val displayName: String,
    val email: String,
    val isAnonymous: Boolean = false
) {
    val firstName: String
        get() = displayName
            .trim()
            .substringBefore(" ")
            .ifBlank { email.substringBefore("@").ifBlank { "Usuário" } }
}