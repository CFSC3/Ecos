package com.app.ecos.domain.repository

import com.app.ecos.domain.model.GuestPass
import com.app.ecos.domain.model.GuestSession
import kotlinx.coroutines.flow.StateFlow

interface GuestAccessRepository {
    val activeGuestSession: StateFlow<GuestSession?>

    suspend fun createGuestPass(
        hostId: String,
        albumId: String,
        shareCode: String,
        durationHours: Long = DEFAULT_PASS_DURATION_HOURS
    ): Result<GuestPass>

    suspend fun getActivePassForAlbum(
        hostId: String,
        albumId: String,
        shareCode: String
    ): Result<GuestPass?>

    suspend fun revokeGuestPass(passId: String): Result<Unit>

    suspend fun joinWithQrPayload(rawQrValue: String): Result<GuestSession>

    suspend fun joinWithShareCode(rawCode: String): Result<GuestSession>

    suspend fun endGuestSession(): Result<Unit>

    fun clearInMemorySession()

    companion object {
        const val DEFAULT_PASS_DURATION_HOURS = 3L
    }
}