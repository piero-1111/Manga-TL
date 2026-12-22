package com.mangatl.services;

// Importamos LocalDateTime para asignar fechas de reset de páginas en el usuario.

import com.mangatl.config.AppConfig;
import com.mangatl.models.User;
import com.mangatl.security.PasswordHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * AuthService maneja la autenticacion local del MVP (registro, verificacion,
 * login y logout) manteniendo el usuario actual en memoria durante la sesion.
 * Las credenciales de demostracion y el codigo de verificacion se leen de
 * AppConfig para no hardcodear secretos en el codigo.
 */
public class AuthService {

    // Logger para registrar eventos de autenticacion y ayudar con debugging.
    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);
    // Configuracion de la que se leen credenciales demo y codigo de verificacion.
    private final AppConfig config;
    // Usuario actualmente autenticado en la aplicacion (null si no hay sesion activa).
    private User currentUser;

    /**
     * Constructor que inicializa el servicio sin usuario autenticado usando la configuracion global.
     */
    public AuthService() {
        // Delegamos en el constructor con AppConfig para compartir la misma configuracion
        this(AppConfig.get());
    }

    /**
     * Constructor con configuracion explicita (util para pruebas).
     * @param config configuracion con auth.demo.password y auth.verification.code
     */
    public AuthService(AppConfig config) {
        // Guardamos la configuracion recibida
        this.config = config;
        // Inicializamos el usuario actual como null ya que la app inicia sin sesion.
        this.currentUser = null;
        // Registramos la creacion del servicio de autenticacion.
        logger.info("AuthService inicializado sin usuario autenticado");
    }

    /**
     * Registra un nuevo usuario en el sistema local del MVP.
     * Acepta cualquier email no vacio y crea la sesion en el siguiente paso.
     * @param email direccion de correo del nuevo usuario
     * @param password contraseña en texto plano
     * @return true si el registro fue exitoso, false si el email es invalido
     */
    public boolean register(String email, String password) {
        // Validamos que el email no sea vacio ni nulo.
        if (email == null || email.trim().isEmpty()) {
            // Registramos el intento fallido por email invalido.
            logger.warn("Intento de registro con email vacio o nulo");
            // Devolvemos false para indicar que no se puede registrar.
            return false;
        }
        // Registramos el registro exitoso en los logs.
        logger.info("Usuario registrado exitosamente: " + email);
        // En el MVP local el registro se completa tras verificar el email.
        return true;
    }

    /**
     * Verifica el email del usuario usando el codigo configurado en AppConfig.
     * @param email direccion de correo a verificar
     * @param code codigo de confirmacion enviado al email
     * @return true si el codigo es correcto, false en caso contrario
     */
    public boolean verifyEmail(String email, String code) {
        // Leemos el codigo correcto desde la configuracion (sin hardcodearlo)
        String correctCode = this.config.getVerificationCode();
        // Comparamos en tiempo constante para no filtrar el codigo por temporizacion
        String candidate = code == null ? null : code.trim();
        if (PasswordHasher.constantTimeEquals(correctCode, candidate)) {
            // Registramos la verificacion exitosa.
            logger.info("Email verificado exitosamente: " + email);
            // Devolvemos true para indicar que la verificacion fue correcta.
            return true;
        }
        // Registramos un intento de verificacion fallido.
        logger.warn("Intento fallido de verificacion de email con codigo incorrecto: " + email);
        // Devolvemos false si el codigo no coincide.
        return false;
    }

    /**
     * Comprueba si una contrasena coincide con la contrasena local activa.
     * Si el usuario definio una contrasena personalizada se valida contra su hash PBKDF2;
     * en caso contrario se usa la contrasena demo de la configuracion.
     * @param password contrasena en texto plano
     * @return true si la contrasena es correcta
     */
    public boolean verifyCurrentPassword(String password) {
        if (password == null) {
            return false;
        }
        if (this.config.hasCustomPassword()) {
            // Validamos contra el hash almacenado (nunca contra texto plano)
            return PasswordHasher.verify(password, this.config.getPasswordHash());
        }
        // Sin contrasena personalizada usamos la clave demo local
        return PasswordHasher.constantTimeEquals(this.config.getDemoPassword(), password);
    }

    /**
     * Actualiza la contrasena local guardando solo su hash PBKDF2 y persistiendo la configuracion.
     * @param newPassword nueva contrasena en texto plano que cumple la politica
     * @return true si se guardo correctamente
     */
    public boolean updatePassword(String newPassword) {
        // Validamos la politica minima antes de tocar la configuracion
        if (!PasswordHasher.meetsPolicy(newPassword)) {
            logger.warn("Intento de establecer una contrasena local demasiado corta");
            return false;
        }
        // Guardamos el hash anterior para poder revertir si falla el guardado
        String previousHash = this.config.getPasswordHash();
        this.config.set("auth.password.hash", PasswordHasher.hash(newPassword));
        try {
            this.config.save();
            logger.info("Contrasena local actualizada correctamente");
            return true;
        } catch (IOException e) {
            // Restauramos el valor anterior para no dejar la configuracion inconsistente
            this.config.set("auth.password.hash", previousHash);
            logger.error("No se pudo guardar la nueva contrasena local: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * Autentica un usuario con email y la contrasena demo configurada.
     * @param email direccion de correo del usuario
     * @param password contraseña en texto plano
     * @return objeto User si la autenticacion es exitosa, null en caso contrario
     */
    public User login(String email, String password) {
        // Validamos que email y contrasena sean validos (hash personalizado o clave demo)
        if (email != null && !email.trim().isEmpty() && verifyCurrentPassword(password)) {
            // Creamos un nuevo usuario con datos por defecto.
            User user = new User();
            // Asignamos un ID unico basado en el email (simplificado para el MVP local).
            user.setId("user_" + email.trim().toLowerCase().hashCode());
            // Asignamos el email autenticado.
            user.setEmail(email.trim());
            // Asignamos el plan por defecto (FREE).
            user.setPlan("FREE");
            // Inicializamos el contador de paginas a 0.
            user.setPagesUsedToday(0);
            // Asignamos la fecha de reset a manana.
            user.setPagesResetAt(LocalDateTime.now().plusDays(1));
            // Guardamos el usuario en el atributo de sesion actual.
            this.currentUser = user;
            // Registramos el login exitoso en los logs.
            logger.info("Usuario autenticado exitosamente: " + email);
            // Devolvemos el usuario autenticado.
            return user;
        }
        // Registramos un intento fallido de autenticacion.
        logger.warn("Intento fallido de autenticacion para: " + email);
        // Devolvemos null si las credenciales no coinciden.
        return null;
    }

    /**
     * Cierra la sesion del usuario actual.
     * Limpia el usuario autenticado de la memoria.
     */
    public void logout() {
        // Registramos el logout del usuario actual.
        if (this.currentUser != null) {
            logger.info("Usuario desconectado: " + this.currentUser.getEmail());
        }
        // Limpiamos la referencia del usuario actual para finalizar la sesion.
        this.currentUser = null;
        // Registramos que la sesion ha sido finalizada.
        logger.info("Sesion finalizada");
    }

    /**
     * Obtiene el usuario actualmente autenticado.
     * @return objeto User si hay sesion activa, null en caso contrario
     */
    public User getCurrentUser() {
        // Devolvemos el usuario autenticado actual o null si no hay sesion.
        return this.currentUser;
    }
}

