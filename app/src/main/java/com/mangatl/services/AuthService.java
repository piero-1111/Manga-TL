package com.mangatl.services;

// Importamos LocalDateTime para asignar fechas de reset de páginas en el usuario.

import com.mangatl.models.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;

// Importamos la clase User que representa un usuario autenticado en el sistema.
// Importamos SLF4J Logger para registrar eventos de autenticacion y operaciones.

/**
 * AuthService maneja la autenticacion de usuarios simulando comunicacion con FastAPI.
 * Por ahora devuelve respuestas hardcodeadas — después se reemplazará con llamados HTTP.
 * Almacena el usuario actualmente autenticado en memoria durante la sesion.
 */
public class AuthService {

    // Logger para registrar eventos de autenticacion y ayudar con debugging.
    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);
    // Usuario actualmente autenticado en la aplicacion (null si no hay sesion activa).
    private User currentUser;

    /**
     * Constructor que inicializa el servicio sin usuario autenticado.
     */
    public AuthService() {
        // Inicializamos el usuario actual como null ya que la app inicia sin sesion.
        this.currentUser = null;
        // Registramos la creacion del servicio de autenticacion.
        logger.info("AuthService inicializado sin usuario autenticado");
    }

    /**
     * Registra un nuevo usuario en el sistema.
     * Por ahora acepta cualquier email y siempre devuelve true.
     * @param email direccion de correo del nuevo usuario
     * @param password contraseña en texto plano (despues sera hasheada)
     * @return true si el registro fue exitoso, false si el email ya existe
     */
    public boolean register(String email, String password) {
        // Validamos que el email no sea vacio ni nulo.
        if (email == null || email.isEmpty()) {
            // Registramos el intento fallido por email invalido.
            logger.warn("Intento de registro con email vacio o nulo");
            // Devolvemos false para indicar que no se puede registrar.
            return false;
        }
        // Registramos el registro exitoso en los logs.
        logger.info("Usuario registrado exitosamente: " + email);
        // Por ahora aceptamos cualquier registro, devolvemos true siempre.
        return true;
    }

    /**
     * Verifica el email del usuario usando un codigo de confirmacion.
     * Por ahora acepta unicamente el codigo "123456".
     * @param email direccion de correo a verificar
     * @param code codigo de confirmacion enviado al email
     * @return true si el codigo es correcto, false en caso contrario
     */
    public boolean verifyEmail(String email, String code) {
        // Definimos el codigo correcto para verificacion (hardcodeado por ahora).
        String correctCode = "123456";
        // Validamos que el codigo ingresado sea el esperado.
        if (correctCode.equals(code)) {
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
     * Autentica un usuario con email y contraseña.
     * Por ahora acepta cualquier email y contraseña "password123".
     * @param email direccion de correo del usuario
     * @param password contraseña en texto plano
     * @return objeto User si la autenticacion es exitosa, null en caso contrario
     */
    public User login(String email, String password) {
        // Definimos la contraseña correcta (hardcodeada por ahora).
        String correctPassword = "password123";
        // Validamos que la contraseña sea la esperada.
        if (correctPassword.equals(password)) {
            // Creamos un nuevo usuario con datos por defecto.
            User user = new User();
            // Asignamos un ID unico basado en el email (simplificado).
            user.setId("user_" + email.hashCode());
            // Asignamos el email autenticado.
            user.setEmail(email);
            // Asignamos el plan por defecto (FREE).
            user.setPlan("FREE");
            // Inicializamos el contador de paginas a 0.
            user.setPagesUsedToday(0);
            // Asignamos la fecha de reset a ahora (después el servidor lo actualizará).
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
        // Devolvemos null si la contraseña no coincide.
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

