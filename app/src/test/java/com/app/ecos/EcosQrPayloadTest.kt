package com.app.ecos.core.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EcosQrPayloadTest {

    @Test
    fun `normalizeShareCode limpa caracteres e insere hifen em codigos de 8 digitos`() {
        assertEquals("U6D5-3N8T", EcosQrPayload.normalizeShareCode(" u6d5-3n8t "))
        assertEquals("7K9M-2P4X", EcosQrPayload.normalizeShareCode("7k9m 2p4x"))
        assertEquals("ABC123", EcosQrPayload.normalizeShareCode("abc-123"))
    }

    @Test
    fun `encode e parse preservam passId normalizado e albumId`() {
        val encoded = EcosQrPayload.encode(
            passId = "u6d53n8t",
            albumId = "Td2s5PjfXK3mBJfRXcmS"
        )

        assertEquals("ecos://guest?p=U6D5-3N8T&a=Td2s5PjfXK3mBJfRXcmS", encoded)

        val parsed = EcosQrPayload.parse(encoded)
        assertNotNull(parsed)
        assertEquals("U6D5-3N8T", parsed?.passId)
        assertEquals("Td2s5PjfXK3mBJfRXcmS", parsed?.albumId)
    }

    @Test
    fun `parse aceita URI ecos sem albumId`() {
        val parsed = EcosQrPayload.parse("ecos://guest?p=7k9m2p4x")

        assertNotNull(parsed)
        assertEquals("7K9M-2P4X", parsed?.passId)
        assertNull(parsed?.albumId)
    }

    @Test
    fun `parse aceita codigo curto puro como fallback`() {
        val parsed = EcosQrPayload.parse("7k9m-2p4x")

        assertNotNull(parsed)
        assertEquals("7K9M-2P4X", parsed?.passId)
        assertNull(parsed?.albumId)
    }

    @Test
    fun `parse rejeita URLs externas, strings vazias e codigos muito curtos`() {
        assertNull(EcosQrPayload.parse(""))
        assertNull(EcosQrPayload.parse("   "))
        assertNull(EcosQrPayload.parse("ABC"))
        assertNull(EcosQrPayload.parse("https://google.com"))
        assertNull(EcosQrPayload.parse("https://a.co"))
        assertNull(EcosQrPayload.parse("ecos://guest?a=semPass"))
    }
}