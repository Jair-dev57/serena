package com.example.serena.data

import android.util.Patterns

/** Validaciones compartidas entre registro, edicion de perfil y cambio de contrasena. */
object UserValidation {
    fun normalizeEmail(email: String): String = email.trim().lowercase()

    /** Devuelve el mensaje de error o null si todo esta bien. */
    fun validateProfile(
        firstName: String,
        lastName: String,
        ageText: String,
        email: String,
        city: String,
        country: String,
        phone: String
    ): String? {
        if (firstName.isBlank()) return "Escribe tu nombre"
        if (lastName.isBlank()) return "Escribe tus apellidos"
        val age = ageText.trim().toIntOrNull()
        if (age == null || age !in 5..110) return "Escribe una edad valida"
        if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) return "El correo no es valido"
        if (city.isBlank()) return "Escribe tu ciudad"
        if (country.isBlank()) return "Escribe tu pais"
        val digits = phone.count { it.isDigit() }
        if (digits !in 7..15) return "El telefono no es valido"
        return null
    }

    fun validateNewPassword(password: String, confirm: String): String? {
        if (password.length < 8) return "La contrasena debe tener al menos 8 caracteres"
        if (password.none { it.isLetter() } || password.none { it.isDigit() }) {
            return "La contrasena debe tener letras y numeros"
        }
        if (password != confirm) return "Las contrasenas no coinciden"
        return null
    }
}
