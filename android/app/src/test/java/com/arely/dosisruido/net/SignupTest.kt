package com.arely.dosisruido.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** El nombre es un dato personal: solo debe viajar si la persona aceptó compartirlo con su organización. */
class SignupTest {

    private fun signup(share: Boolean, name: String? = "Ana Pérez", invite: String? = "CODIGO", shift: String? = "mañana") =
        Signup(alias = "ana-17", occupation = "chofer", shift = shift, inviteCode = invite, shareWithOrganization = share, name = name)

    @Test
    fun `sin consentimiento el nombre no viaja aunque se haya escrito`() {
        val json = signup(share = false).toJson()
        assertFalse(json.has("nombre"))
        assertFalse(json.getBoolean("comparte_con_organizacion"))
    }

    @Test
    fun `con consentimiento viaja el nombre limpio y el puesto y el turno`() {
        val json = signup(share = true, name = "  Ana Pérez ").toJson()
        assertEquals("Ana Pérez", json.getString("nombre"))
        assertTrue(json.getBoolean("comparte_con_organizacion"))
        assertEquals("chofer", json.getString("ocupacion"))
        assertEquals("mañana", json.getString("turno"))
        assertEquals("CODIGO", json.getString("codigo_invitacion"))
    }

    @Test
    fun `turno y codigo vacios no se envian`() {
        val json = signup(share = false, invite = " ", shift = null).toJson()
        assertFalse(json.has("turno"))
        assertFalse(json.has("codigo_invitacion"))
    }

    @Test
    fun `el alta solo lleva los campos esperados`() {
        val keys = signup(share = true).toJson().keys().asSequence().toSet()
        assertEquals(
            setOf("alias", "ocupacion", "turno", "codigo_invitacion", "comparte_con_organizacion", "nombre"),
            keys,
        )
    }
}
