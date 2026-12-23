package com.mangatl.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import java.util.Locale;

/**
 * PasswordHasher agrupa las utilidades de seguridad de la aplicacion:
 * derivacion PBKDF2 de contrasenas locales y comparacion en tiempo constante.
 * Nunca almacena contrasenas en claro; los hashes incluyen sal aleatoria,
 * numero de iteraciones y algoritmo para poder verificar sin ambiguedad.
 */
public final class PasswordHasher {

    // Algoritmo de derivacion de claves soportado por la JVM
    private static final String PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256";
    // Identificador del formato almacenado
    private static final String FORMAT_PREFIX = "pbkdf2_sha256";
    // Numero de iteraciones recomendado para uso local
    private static final int ITERATIONS = 120_000;
    // Longitud en bits de la clave derivada
    private static final int KEY_LENGTH_BITS = 256;
    // Tamano en bytes de la sal aleatoria
    private static final int SALT_LENGTH_BYTES = 16;
    // Longitud minima exigida para la contrasena local
    public static final int MIN_PASSWORD_LENGTH = 8;
    // Generador seguro de numeros aleatorios para las sales
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Constructor privado: clase utilitaria con metodos estaticos.
     */
    private PasswordHasher() {
        // No se instancia
    }

    /**
     * Comprueba que una contrasena cumpla la politica minima de seguridad.
     * @param password contrasena en texto plano a validar
     * @return true si es valida
     */
    public static boolean meetsPolicy(String password) {
        // Debe tener longitud suficiente y no estar vacia
        return password != null && password.length() >= MIN_PASSWORD_LENGTH;
    }

    /**
     * Genera un hash PBKDF2 con sal aleatoria para almacenar la contrasena.
     * @param password contrasena en texto plano
     * @return cadena con formato pbkdf2_sha256$iteraciones$sal$hash
     */
    public static String hash(String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("La contrasena no puede estar vacia");
        }
        // Generamos una sal unica por contrasena
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        RANDOM.nextBytes(salt);
        // Derivamos la clave con PBKDF2
        byte[] derived = derive(password, salt, ITERATIONS, KEY_LENGTH_BITS);
        // Empaquetamos algoritmo, iteraciones, sal y hash en base64
        return FORMAT_PREFIX + "$" + ITERATIONS + "$"
                + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(derived);
    }

    /**
     * Verifica una contrasena contra un hash almacenado en tiempo constante.
     * @param password contrasena en texto plano
     * @param storedHash hash generado por {@link #hash(String)}
     * @return true si coincide
     */
    public static boolean verify(String password, String storedHash) {
        if (password == null || storedHash == null) {
            return false;
        }
        // Dividimos el formato almacenado en sus cuatro componentes
        String[] parts = storedHash.split("\\$");
        if (parts.length != 4 || !FORMAT_PREFIX.equals(parts[0])) {
            return false;
        }
        try {
            int iterations = Integer.parseInt(parts[1]);
            if (iterations <= 0) {
                return false;
            }
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            // Recalculamos la clave con la misma sal e iteraciones
            byte[] actual = derive(password, salt, iterations, expected.length * 8);
            // Comparacion en tiempo constante para evitar ataques de temporizacion
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException e) {
            // Formato corrupto o base64 invalido: no coincide
            return false;
        }
    }

    /**
     * Compara dos cadenas en tiempo constante cuando ambas pueden ser nulas.
     * @param first primera cadena
     * @param second segunda cadena
     * @return true si son exactamente iguales
     */
    public static boolean constantTimeEquals(String first, String second) {
        if (first == null || second == null) {
            return false;
        }
        // Convertimos a UTF-8 para comparar bytes sin exponer diferencias de longitud
        byte[] firstBytes = first.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] secondBytes = second.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return MessageDigest.isEqual(firstBytes, secondBytes);
    }

    /**
     * Deriva una clave a partir de la contrasena y la sal con PBKDF2.
     * @param password contrasena en texto plano
     * @param salt sal aleatoria
     * @param iterations numero de iteraciones
     * @param keyLengthBits longitud de la clave en bits
     * @return bytes de la clave derivada
     */
    private static byte[] derive(String password, byte[] salt, int iterations, int keyLengthBits) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            // La JVM debe soportar PBKDF2WithHmacSHA256; si no, es un entorno invalido
            throw new IllegalStateException("No se pudo derivar la contrasena de forma segura", e);
        } finally {
            // Limpiamos la copia de la contrasena en memoria del spec
            spec.clearPassword();
        }
    }

    /**
     * Normaliza un texto de codigo para comparaciones sin espacios ni mayusculas.
     * @param value texto a normalizar
     * @return texto normalizado o cadena vacia si es nulo
     */
    public static String normalizeCode(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
