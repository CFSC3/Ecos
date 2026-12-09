package com.app.ecos.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestAccessModelsTest {

    @Test
    fun `GuestPass ativo dentro do prazo e utilizavel`() {
        val pass = GuestPass(
            passId = "U6D5-3N8T",
            hostId = "host_1",
            initialAlbumId = "album_1",
            shareCode = "U6D5-3N8T",
            active = true,
            createdAtMillis = 1_000L,
            expiresAtMillis = 10_000L
        )

        assertFalse(pass.isExpired(nowMillis = 5_000L))
        assertTrue(pass.isUsable(nowMillis = 5_000L))
    }

    @Test
    fun `GuestPass expirado ou revogado nao e utilizavel`() {
        val expiredPass = GuestPass(
            passId = "U6D5-3N8T",
            hostId = "host_1",
            initialAlbumId = "album_1",
            shareCode = "U6D5-3N8T",
            active = true,
            createdAtMillis = 1_000L,
            expiresAtMillis = 10_000L
        )
        val revokedPass = expiredPass.copy(active = false)

        assertTrue(expiredPass.isExpired(nowMillis = 10_000L))
        assertFalse(expiredPass.isUsable(nowMillis = 10_000L))
        assertFalse(revokedPass.isUsable(nowMillis = 5_000L))
    }

    @Test
    fun `GuestSession respeita limite exato de expiresAtMillis`() {
        val session = GuestSession(
            anonymousUid = "anon_1",
            passId = "U6D5-3N8T",
            hostId = "host_1",
            activeAlbumId = "album_1",
            activeAlbumName = "Quarto",
            expiresAtMillis = 20_000L
        )

        assertFalse(session.isExpired(nowMillis = 19_999L))
        assertTrue(session.isExpired(nowMillis = 20_000L))
    }
}