package com.app.ecos.domain.model

data class GuestPass(
    val passId: String,
    val hostId: String,
    val initialAlbumId: String,
    val shareCode: String,
    val active: Boolean,
    val createdAtMillis: Long,
    val expiresAtMillis: Long
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return expiresAtMillis <= nowMillis
    }

    fun isUsable(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return active && !isExpired(nowMillis)
    }
}

data class GuestSession(
    val anonymousUid: String,
    val passId: String,
    val hostId: String,
    val activeAlbumId: String,
    val activeAlbumName: String,
    val expiresAtMillis: Long
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return expiresAtMillis <= nowMillis
    }
}