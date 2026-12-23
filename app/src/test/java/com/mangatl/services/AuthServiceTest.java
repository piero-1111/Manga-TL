package com.mangatl.services;

import com.mangatl.models.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas del AuthService simulado (registro, verificacion, login y logout).
 */
class AuthServiceTest {

    @Test
    void registerRejectsEmptyEmail() {
        // Un email vacio no debe registrarse
        AuthService service = new AuthService();
        assertFalse(service.register("", "clave"));
        assertFalse(service.register(null, "clave"));
        assertTrue(service.register("user@example.com", "clave"));
    }

    @Test
    void verifyEmailAcceptsOnlyExpectedCode() {
        // Solo el codigo 123456 es valido en el stub actual
        AuthService service = new AuthService();
        assertFalse(service.verifyEmail("user@example.com", "000000"));
        assertTrue(service.verifyEmail("user@example.com", "123456"));
    }

    @Test
    void loginCreatesFreeUserAndLogoutClearsIt() {
        // Credenciales validas crean un usuario FREE activo
        AuthService service = new AuthService();
        assertNull(service.getCurrentUser());
        assertNull(service.login("user@example.com", "mala"));
        User user = service.login("user@example.com", "password123");
        assertNotNull(user);
        assertEquals("user@example.com", user.getEmail());
        assertEquals("FREE", user.getPlan());
        assertEquals(0, user.getPagesUsedToday());
        assertNotNull(user.getPagesResetAt());
        assertEquals(user, service.getCurrentUser());
        // Un email vacio no inicia sesion
        assertNull(service.login("", "password123"));
        // El logout limpia la sesion
        service.logout();
        assertNull(service.getCurrentUser());
    }

    @Test
    void customPasswordIsHashedPersistedAndUsedForLogin() throws Exception {
        // Usamos un archivo temporal para no tocar la configuracion real del usuario
        java.nio.file.Path temp = java.nio.file.Files.createTempFile("mangatl-auth", ".properties");
        java.nio.file.Files.deleteIfExists(temp);
        String previous = System.getProperty("mangatl.config");
        try {
            System.setProperty("mangatl.config", temp.toString());
            com.mangatl.config.AppConfig config = new com.mangatl.config.AppConfig(new java.util.Properties());
            AuthService service = new AuthService(config);
            assertFalse(config.hasCustomPassword());
            // La politica minima rechaza contrasenas cortas
            assertFalse(service.updatePassword("corta"));
            assertFalse(config.hasCustomPassword());
            // Una contrasena valida se guarda solo como hash PBKDF2
            assertTrue(service.updatePassword("nueva-clave-123"));
            assertTrue(config.hasCustomPassword());
            String stored = java.nio.file.Files.readString(temp);
            assertFalse(stored.contains("nueva-clave-123"));
            assertTrue(stored.contains("auth.password.hash"));
            // La clave demo deja de valer y la nueva permite iniciar sesion
            assertNull(service.login("user@example.com", "password123"));
            assertNotNull(service.login("user@example.com", "nueva-clave-123"));
            assertTrue(service.verifyCurrentPassword("nueva-clave-123"));
            assertFalse(service.verifyCurrentPassword("otra-clave"));
        } finally {
            if (previous == null) {
                System.clearProperty("mangatl.config");
            } else {
                System.setProperty("mangatl.config", previous);
            }
            java.nio.file.Files.deleteIfExists(temp);
        }
    }

    @Test
    void demoCredentialsAndVerificationCodeComeFromConfig() {
        // Las credenciales del MVP se leen de AppConfig y pueden personalizarse
        java.util.Properties props = new java.util.Properties();
        props.setProperty("auth.demo.password", "clave-mvp");
        props.setProperty("auth.verification.code", "654321");
        AuthService service = new AuthService(new com.mangatl.config.AppConfig(props));
        assertTrue(service.verifyEmail("user@example.com", "654321"));
        assertFalse(service.verifyEmail("user@example.com", "123456"));
        assertNull(service.login("user@example.com", "password123"));
        assertNotNull(service.login("user@example.com", "clave-mvp"));
    }
}
