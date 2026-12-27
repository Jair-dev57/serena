package com.example.serena.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VocesSeriTest {
    @Test
    fun `una voz retirada usa su reemplazo y las demas quedan igual`() {
        val ids = VozElevenLabs.VOCES_SERI.map { it.id }
        assertEquals(ids[0], VozElevenLabs.vozVigente("iP95p4xoKVk53GoZ742B"))
        assertTrue(VozElevenLabs.VOCES_RETIRADAS.values.all { it in ids })
        assertTrue(ids.none { it in VozElevenLabs.VOCES_RETIRADAS })
        assertEquals("voz-propia", VozElevenLabs.vozVigente("voz-propia"))
    }
}
