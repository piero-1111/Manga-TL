package com.mangatl.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de PasswordHasher: formato PBKDF2, verificacion y politica minima.
 */
class PasswordHasherTest {

    @Test
    void hashUsesPbkdf2FormatWithRandomSalt() {
        // El hash debe incluir algoritmo, iteraciones, sal y clave derivada
        String first = PasswordHasher.hash("clave-segura-123");
        String second = PasswordHasher.hash("clave-segura-123");
        String[] parts = first.split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2_sha256", parts[0]);
        assertTrue(Integer.parseInt(parts[1]) >= 100_000);
        // Dos hashes de la misma clave deben tener sales distintas
        assertNotEquals(first, second);
        // Ambos deben verificar correctamente
        assertTrue(PasswordHasher.verify("clave-segura-123", first));
        assertTrue(PasswordHasher.verify("clave-segura-123", second));
    }

    @Test
    void verifyRejectsWrongPasswordAndCorruptHash() {
        // Una clave incorrecta no debe verificar
        String hash = PasswordHasher.hash("correcta-1234");
        assertFalse(PasswordHasher.verify("incorrecta", hash));
        assertFalse(PasswordHasher.verify("", hash));
        // Hashes corruptos o nulos se rechazan sin lanzar excepciones
        assertFalse(PasswordHasher.verify("correcta-1234", null));
        assertFalse(PasswordHasher.verify("correcta-1234", "formato-invalido"));
        assertFalse(PasswordHasher.verify("correcta-1234", "pbkdf2_sha256$abc$sal$hash"));
        assertFalse(PasswordHasher.verify(null, hash));
    }

    @Test
    void emptyPasswordCannotBeHashed() {
        // Hashear una cadena vacia es un error de uso
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(""));
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(null));
    }

    @Test
    void policyRequiresMinimumLength() {
        // La politica exige al menos 8 caracteres
        assertFalse(PasswordHasher.meetsPolicy(null));
        assertFalse(PasswordHasher.meetsPolicy("corta"));
        assertTrue(PasswordHasher.meetsPolicy("12345678"));
        assertTrue(PasswordHasher.meetsPolicy("password123"));
    }

    @Test
    void constantTimeEqualsHandlesEqualAndNullValues() {
        // Comparacion de codigos y cadenas nulas
        assertTrue(PasswordHasher.constantTimeEquals("123456", "123456"));
        assertFalse(PasswordHasher.constantTimeEquals("123456", "654321"));
        assertFalse(PasswordHasher.constantTimeEquals(null, "123456"));
        assertFalse(PasswordHasher.constantTimeEquals("123456", null));
    }
}
