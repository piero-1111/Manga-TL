package com.mangatl.controllers;

// Importamos AuthService para manejar las operaciones de autenticacion.

import com.mangatl.models.User;
import com.mangatl.services.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Importamos User para verificar si el login fue exitoso.
// Importamos SLF4J Logger para registrar eventos de autenticacion y operaciones.

/**
 * AuthController conecta la UI con AuthService y ScreenController.
 * Maneja los eventos de registro, verificacion, login y logout.
 * Navega entre pantallas segun el resultado de cada operacion de autenticacion.
 */
public class AuthController {

    // Logger para registrar eventos de autenticacion y ayudar con debugging.
    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);
    // Referencia al servicio de autenticacion que maneja la logica de usuarios.
    private final AuthService authService;
    // Referencia al controlador de navegacion para cambiar entre pantallas.
    private final ScreenController screenController;

    /**
     * Constructor que inicializa el controlador con referencias a los servicios.
     * @param authService servicio de autenticacion
     * @param screenController controlador de navegacion entre pantallas
     */
    public AuthController(AuthService authService, ScreenController screenController) {
        // Asignamos el servicio de autenticacion para usarlo en los metodos.
        this.authService = authService;
        // Asignamos el controlador de navegacion para cambiar de pantalla.
        this.screenController = screenController;
        // Registramos la creacion del controlador.
        logger.info("AuthController inicializado");
    }

    /**
     * Maneja el evento de registro de un nuevo usuario.
     * @param email direccion de correo del nuevo usuario
     * @param password contraseña del nuevo usuario
     */
    public boolean handleRegister(String email, String password) {
        // Llamamos al servicio de registro con los datos del usuario.
        boolean success = this.authService.register(email, password);
        // Verificamos si el registro fue exitoso.
        if (success) {
            // Registramos el registro exitoso en los logs.
            logger.info("Registro exitoso para: " + email);
            // Navegamos a la pantalla de verificacion de email, pasando el email para mostrarlo al usuario.
            this.screenController.showVerificationScreen(email);
        } else {
            // Registramos el error de registro en los logs.
            logger.error("Error en el registro para: " + email);
            // Mostramos un mensaje de error en consola para debugging.
            System.err.println("Error: No se pudo registrar el usuario. El email puede ya estar en uso.");
        }
        return success;
    }

    /**
     * Maneja el evento de verificacion de email del usuario.
     * @param email direccion de correo a verificar
     * @param code codigo de confirmacion enviado al email
     */
    public boolean handleVerification(String email, String code) {
        // Llamamos al servicio de verificacion con el email y codigo.
        boolean success = this.authService.verifyEmail(email, code);
        // Verificamos si la verificacion fue exitosa.
        if (success) {
            // Registramos la verificacion exitosa en los logs.
            logger.info("Verificacion exitosa para: " + email);
            // Navegamos a la pantalla de login para que el usuario pueda iniciar sesion.
            this.screenController.showLoginScreen();
        } else {
            // Registramos el error de verificacion en los logs.
            logger.error("Error en la verificacion para: " + email);
            // Mostramos un mensaje de error en consola para debugging.
            System.err.println("Error: Codigo de verificacion incorrecto.");
        }
        return success;
    }

    /**
     * Maneja el evento de login (autenticacion) de un usuario existente.
     * @param email direccion de correo del usuario
     * @param password contraseña del usuario
     */
    public boolean handleLogin(String email, String password) {
        // Llamamos al servicio de login con las credenciales del usuario.
        User user = this.authService.login(email, password);
        // Verificamos si el login fue exitoso (no devolvio null).
        if (user != null) {
            // Registramos el login exitoso en los logs.
            logger.info("Login exitoso para: " + email);
            // Navegamos a la pantalla principal de la aplicacion.
            this.screenController.showMainScreen();
            return true;
        }
        // Registramos el error de login en los logs.
        logger.error("Error en el login para: " + email);
        // Mostramos un mensaje de error en consola para debugging.
        System.err.println("Error: Email o contraseña incorrectos.");
        return false;
    }

    /**
     * Maneja el evento de logout (cierre de sesion) del usuario actual.
     */
    public void handleLogout() {
        // Llamamos al servicio de logout para limpiar la sesion actual.
        this.authService.logout();
        // Registramos el logout en los logs.
        logger.info("Usuario desconectado exitosamente");
        // Navegamos a la pantalla de bienvenida después del logout.
        this.screenController.showWelcomeScreen();
    }
}
