package com.mangatl.testsupport;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * StubHttpServer es un servidor HTTP local minimo para pruebas.
 * Captura la ultima peticion recibida y devuelve una respuesta configurable.
 */
public class StubHttpServer implements AutoCloseable {

    // Servidor HTTP embebido del JDK en un puerto efimero de loopback
    private final HttpServer server;
    // Ultima ruta solicitada (incluye query string)
    public volatile String lastPath = "";
    // Ultimo metodo HTTP usado
    public volatile String lastMethod = "";
    // Ultimo cuerpo de peticion recibido
    public volatile String lastBody = "";
    // Cabeceras de la ultima peticion (nombres en minusculas)
    public final Map<String, String> lastHeaders = new ConcurrentHashMap<>();
    // Codigo de estado que devolvera el stub
    public volatile int responseStatus = 200;
    // Cuerpo de respuesta que devolvera el stub
    public volatile String responseBody = "{}";

    /**
     * Inicia el servidor en un puerto libre de 127.0.0.1.
     * @throws IOException si no se puede abrir el puerto
     */
    public StubHttpServer() throws IOException {
        // Creamos el servidor en el puerto 0 para que el SO elija uno libre
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        // Registramos un handler comodin para todas las rutas
        this.server.createContext("/", exchange -> {
            // Guardamos los datos de la peticion para las aserciones
            this.lastMethod = exchange.getRequestMethod();
            this.lastPath = exchange.getRequestURI().toString();
            this.lastHeaders.clear();
            exchange.getRequestHeaders().forEach((key, values) -> this.lastHeaders.put(key.toLowerCase(), String.join(",", values)));
            this.lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            // Preparamos la respuesta configurada
            byte[] bytes = this.responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(this.responseStatus, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        // Arrancamos el servidor
        this.server.start();
    }

    /**
     * Devuelve la URL base del stub (http://127.0.0.1:puerto).
     * @return URL base sin barra final
     */
    public String baseUrl() {
        // El puerto real se conoce despues de iniciar el servidor
        return "http://127.0.0.1:" + this.server.getAddress().getPort();
    }

    /**
     * Detiene el servidor inmediatamente.
     */
    @Override
    public void close() {
        // Detenemos el servidor sin esperar conexiones pendientes
        this.server.stop(0);
    }
}
