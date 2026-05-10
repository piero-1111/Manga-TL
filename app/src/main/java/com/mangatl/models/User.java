package com.mangatl.models;

// Importamos LocalDateTime para manejar fechas y horas en la expiración del plan y el reset de páginas.
import java.time.LocalDateTime;

/**
 * User representa un usuario de la aplicacion con su informacion de cuenta y plan.
 * Almacena datos de autenticacion, plan de suscripcion y conteo de paginas procesadas.
 * Esta clase es utilizada por AuthService y LicenseService para gestionar usuarios.
 */
public class User {

    // Identificador unico del usuario en el sistema.
    private String id;
    // Email del usuario utilizado para autenticacion y recuperacion de cuenta.
    private String email;
    // Plan del usuario: FREE, PRO_MONTHLY o PRO_LIFETIME.
    private String plan;
    // Fecha y hora en que expira el plan actual (null si es FREE o LIFETIME).
    private LocalDateTime planExpiresAt;
    // Cantidad de paginas procesadas hoy para controlar limites del plan.
    private int pagesUsedToday;
    // Fecha y hora en que se reinicia el contador de paginas diarias.
    private LocalDateTime pagesResetAt;

    /**
     * Constructor vacio que inicializa un usuario sin parametros.
     * Utilizado para creacion dinamica o deserializacion de datos.
     */
    public User() {
        // Inicializamos los atributos con valores por defecto (null o 0).
    }

    /**
     * Constructor que inicializa un usuario con todos los parametros.
     * @param id identificador unico del usuario
     * @param email direccion de correo del usuario
     * @param plan tipo de plan: FREE, PRO_MONTHLY o PRO_LIFETIME
     * @param planExpiresAt fecha de expiracion del plan (puede ser null)
     * @param pagesUsedToday cantidad de paginas procesadas hoy
     * @param pagesResetAt fecha en que se reinicia el contador de paginas
     */
    public User(String id, String email, String plan, LocalDateTime planExpiresAt,
                int pagesUsedToday, LocalDateTime pagesResetAt) {
        // Asignamos el id del usuario para identificarlo de forma unica.
        this.id = id;
        // Asignamos el email para contacto y autenticacion.
        this.email = email;
        // Asignamos el plan para controlar los limites de uso.
        this.plan = plan;
        // Asignamos la fecha de expiracion del plan (puede ser null para planes ilimitados).
        this.planExpiresAt = planExpiresAt;
        // Asignamos el contador de paginas usadas hoy para verificar limites.
        this.pagesUsedToday = pagesUsedToday;
        // Asignamos la fecha de reset del contador diario.
        this.pagesResetAt = pagesResetAt;
    }

    /**
     * Obtiene el identificador unico del usuario.
     * @return id del usuario
     */
    public String getId() {
        // Devolvemos el identificador unico del usuario.
        return this.id;
    }

    /**
     * Establece el identificador unico del usuario.
     * @param id nuevo identificador del usuario
     */
    public void setId(String id) {
        // Actualizamos el identificador del usuario.
        this.id = id;
    }

    /**
     * Obtiene el email del usuario.
     * @return email del usuario
     */
    public String getEmail() {
        // Devolvemos la direccion de correo del usuario.
        return this.email;
    }

    /**
     * Establece el email del usuario.
     * @param email nuevo email del usuario
     */
    public void setEmail(String email) {
        // Actualizamos la direccion de correo del usuario.
        this.email = email;
    }

    /**
     * Obtiene el plan actual del usuario.
     * @return plan del usuario (FREE, PRO_MONTHLY o PRO_LIFETIME)
     */
    public String getPlan() {
        // Devolvemos el tipo de plan actual del usuario.
        return this.plan;
    }

    /**
     * Establece el plan del usuario.
     * @param plan nuevo plan del usuario
     */
    public void setPlan(String plan) {
        // Actualizamos el tipo de plan del usuario.
        this.plan = plan;
    }

    /**
     * Obtiene la fecha de expiracion del plan del usuario.
     * @return fecha de expiracion (null si el plan no expira)
     */
    public LocalDateTime getPlanExpiresAt() {
        // Devolvemos la fecha en que expira el plan (null para planes ilimitados).
        return this.planExpiresAt;
    }

    /**
     * Establece la fecha de expiracion del plan del usuario.
     * @param planExpiresAt nueva fecha de expiracion
     */
    public void setPlanExpiresAt(LocalDateTime planExpiresAt) {
        // Actualizamos la fecha de expiracion del plan.
        this.planExpiresAt = planExpiresAt;
    }

    /**
     * Obtiene la cantidad de paginas procesadas hoy.
     * @return cantidad de paginas usadas hoy
     */
    public int getPagesUsedToday() {
        // Devolvemos el contador de paginas procesadas en el dia actual.
        return this.pagesUsedToday;
    }

    /**
     * Establece la cantidad de paginas procesadas hoy.
     * @param pagesUsedToday nueva cantidad de paginas usadas
     */
    public void setPagesUsedToday(int pagesUsedToday) {
        // Actualizamos el contador de paginas procesadas hoy.
        this.pagesUsedToday = pagesUsedToday;
    }

    /**
     * Obtiene la fecha en que se reinicia el contador de paginas.
     * @return fecha de reset del contador
     */
    public LocalDateTime getPagesResetAt() {
        // Devolvemos la fecha en que se reinicia el contador diario de paginas.
        return this.pagesResetAt;
    }

    /**
     * Establece la fecha en que se reinicia el contador de paginas.
     * @param pagesResetAt nueva fecha de reset
     */
    public void setPagesResetAt(LocalDateTime pagesResetAt) {
        // Actualizamos la fecha de reset del contador diario.
        this.pagesResetAt = pagesResetAt;
    }

    /**
     * Devuelve una representacion en texto del usuario para facilitar debug en logs.
     * @return string con informacion del usuario
     */
    @Override
    public String toString() {
        // Construimos una representacion legible del usuario para los logs.
        return "User{" +
                "id='" + this.id + '\'' +
                ", email='" + this.email + '\'' +
                ", plan='" + this.plan + '\'' +
                ", planExpiresAt=" + this.planExpiresAt +
                ", pagesUsedToday=" + this.pagesUsedToday +
                ", pagesResetAt=" + this.pagesResetAt +
                '}';
    }
}

