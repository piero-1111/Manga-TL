package com.mangatl.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * FlaskClient se encarga de la comunicación con el microservidor Flask local.
 * Utiliza el cliente HTTP nativo de Java 11+ para enviar solicitudes y recibir respuestas.
 * Esta clase abstrae los detalles de la comunicación HTTP con el backend de OCR e inpainting.
 */
public class FlaskClient {

    // Logger para registrar eventos y errores de la clase FlaskClient.
    private static final Logger logger = LoggerFactory.getLogger(FlaskClient.class);
    // URL base del microservidor Flask.
    private static final String FLASK_BASE_URL = "http://127.0.0.1:5000";
    // Cliente HTTP nativo de Java 11+ para realizar las solicitudes.
    private final HttpClient httpClient;

    /**
     * Constructor de FlaskClient.
     * Inicializa el cliente HTTP con un timeout de conexión.
     */
    public FlaskClient() {
        // Creamos un HttpClient nativo de Java 11+ para evitar dependencias externas.
        // Configuramos un timeout de 10 segundos para las conexiones.
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * Verifica la salud del microservidor Flask.
     * Realiza una solicitud GET al endpoint /health.
     * @return true si el servidor responde con un estado 200 OK, false en caso contrario o si ocurre un error.
     */
    public boolean checkHealth() {
        // Registramos la intención de verificar la salud del servidor Flask.
        logger.info("Verificando la salud del microservidor Flask en {}", FLASK_BASE_URL + "/health");
        try {
            // Construimos la solicitud GET al endpoint /health.
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(FLASK_BASE_URL + "/health"))
                    .GET()
                    .build();

            // Enviamos la solicitud y obtenemos la respuesta.
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            // Verificamos si el código de estado de la respuesta es 200 (OK).
            if (response.statusCode() == 200) {
                // Registramos que la verificación de salud fue exitosa.
                logger.info("Microservidor Flask en línea. Estado: {}", response.statusCode());
                return true;
            } else {
                // Registramos que la verificación de salud falló con un código de estado inesperado.
                logger.warn("Microservidor Flask no responde correctamente. Estado: {}", response.statusCode());
                return false;
            }
        } catch (Exception e) {
            // Capturamos cualquier excepción que ocurra durante la comunicación y la registramos.
            logger.error("Error al verificar la salud del microservidor Flask: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * Realiza el reconocimiento óptico de caracteres (OCR) para texto japonés.
     * Envía una imagen en formato Base64 al endpoint /ocr/japanese.
     * @param imageBase64 la imagen codificada en Base64.
     * @return el String de la respuesta JSON cruda del servidor, o null si ocurre un error.
     */
    public String performJapaneseOcr(String imageBase64) {
        // Registramos la intención de realizar OCR japonés.
        logger.info("Realizando OCR japonés en el microservidor Flask.");
        // Construimos el cuerpo de la solicitud JSON con la imagen Base64, escapando las comillas.
        String requestBody = String.format("{\"image\": \"%s\"}", imageBase64);
        return sendPostRequest(FLASK_BASE_URL + "/ocr/japanese", requestBody);
    }

    /**
     * Realiza el reconocimiento óptico de caracteres (OCR) para texto coreano.
     * Envía una imagen en formato Base64 al endpoint /ocr/korean.
     * @param imageBase64 la imagen codificada en Base64.
     * @return el String de la respuesta JSON cruda del servidor, o null si ocurre un error.
     */
    public String performKoreanOcr(String imageBase64) {
        // Registramos la intención de realizar OCR coreano.
        logger.info("Realizando OCR coreano en el microservidor Flask.");
        // Construimos el cuerpo de la solicitud JSON con la imagen Base64, escapando las comillas.
        String requestBody = String.format("{\"image\": \"%s\"}", imageBase64);
        return sendPostRequest(FLASK_BASE_URL + "/ocr/korean", requestBody);
    }

    /**
     * Realiza el proceso de inpainting (borrado de texto) en una imagen.
     * Envía la imagen en Base64 y los datos de los globos de texto en JSON al endpoint /inpaint.
     * @param imageBase64 la imagen codificada en Base64.
     * @param bubblesJson el String JSON que contiene los datos de los globos de texto.
     * @return el String de la respuesta JSON cruda del servidor, o null si ocurre un error.
     */
    public String performInpaint(String imageBase64, String bubblesJson) {
        // Registramos la intención de realizar inpainting.
        logger.info("Realizando inpainting en el microservidor Flask.");
        // Construimos el cuerpo de la solicitud JSON con la imagen Base64 y los datos de los globos, escapando las comillas.
        String requestBody = String.format("{\"image\": \"%s\", \"bubbles\": %s}", imageBase64, bubblesJson);
        return sendPostRequest(FLASK_BASE_URL + "/inpaint", requestBody);
    }

    /**
     * Método auxiliar para enviar solicitudes POST con cuerpo JSON.
     * @param url la URL a la que se enviará la solicitud.
     * @param requestBody el cuerpo de la solicitud en formato JSON.
     * @return el String de la respuesta JSON cruda del servidor, o null si ocurre un error.
     */
    private String sendPostRequest(String url, String requestBody) {
        try {
            // Construimos la solicitud POST con el cuerpo JSON y el tipo de contenido.
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            // Enviamos la solicitud y obtenemos la respuesta.
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            // Verificamos si la solicitud fue exitosa (código de estado 200).
            if (response.statusCode() == 200) {
                // Registramos que la solicitud POST fue exitosa.
                logger.info("Solicitud POST a {} exitosa. Estado: {}", url, response.statusCode());
                return response.body();
            } else {
                // Registramos que la solicitud POST falló con un código de estado inesperado.
                logger.warn("Solicitud POST a {} falló. Estado: {}, Cuerpo: {}", url, response.statusCode(), response.body());
                return null;
            }
        } catch (Exception e) {
            // Capturamos cualquier excepción que ocurra durante la comunicación y la registramos.
            logger.error("Error al enviar solicitud POST a {}: {}", url, e.getMessage(), e);
            return null;
        }
    }
}
