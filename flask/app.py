# Importa los módulos necesarios de Flask
from flask import Flask, request, jsonify # Importa Flask para la aplicación, request para manejar las peticiones y jsonify para devolver respuestas JSON

# Inicializa la aplicación Flask
app = Flask(__name__) # Crea una instancia de la aplicación Flask

# Endpoint de salud para verificar que el servidor está corriendo
@app.route("/health", methods=["GET"]) # Define la ruta /health que solo acepta peticiones GET
def health(): # Define la función para el endpoint /health
    # Devuelve un estado "ok" si el servidor está funcionando
    return jsonify({"status": "ok"}) # Retorna una respuesta JSON indicando que el servidor está OK

# Bloque de comentario para el endpoint /ocr/japanese
# POST /ocr/japanese
# Recibe:
#   JSON con "image" (string base64)
# Devuelve:
#   JSON con "bubbles" (lista de objetos), cada objeto bubble contiene:
#     - id (string)
#     - text (string)
#     - x, y, width, height (int)
@app.route("/ocr/japanese", methods=["POST"]) # Define la ruta /ocr/japanese que solo acepta peticiones POST
def ocr_japanese(): # Define la función para el endpoint /ocr/japanese
    data = request.get_json() # Obtiene los datos JSON de la petición
    image_base64 = data.get("image") # Extrae la cadena base64 de la imagen del JSON

    # Coordenadas y texto hardcodeados para el OCR japonés
    bubbles = [ # Crea una lista de burbujas con datos hardcodeados
        {"id": "1", "text": "日本語のテキスト", "x": 10, "y": 20, "width": 100, "height": 50}, # Primera burbuja
        {"id": "2", "text": "日本語のテキスト", "x": 120, "y": 70, "width": 80, "height": 40}, # Segunda burbuja
    ]

    # Devuelve la lista de burbujas en formato JSON
    return jsonify({"bubbles": bubbles}) # Retorna las burbujas hardcodeadas en formato JSON

# Bloque de comentario para el endpoint /ocr/korean
# POST /ocr/korean
# Recibe:
#   JSON con "image" (string base64)
# Devuelve:
#   JSON con "bubbles" (lista de objetos), cada objeto bubble contiene:
#     - id (string)
#     - text (string)
#     - x, y, width, height (int)
@app.route("/ocr/korean", methods=["POST"]) # Define la ruta /ocr/korean que solo acepta peticiones POST
def ocr_korean(): # Define la función para el endpoint /ocr/korean
    data = request.get_json() # Obtiene los datos JSON de la petición
    image_base64 = data.get("image") # Extrae la cadena base64 de la imagen del JSON

    # Coordenadas y texto hardcodeados para el OCR coreano
    bubbles = [ # Crea una lista de burbujas con datos hardcodeados
        {"id": "1", "text": "한국어 텍스트", "x": 15, "y": 25, "width": 110, "height": 55}, # Primera burbuja
        {"id": "2", "text": "한국어 텍스트", "x": 130, "y": 80, "width": 90, "height": 45}, # Segunda burbuja
    ]

    # Devuelve la lista de burbujas en formato JSON
    return jsonify({"bubbles": bubbles}) # Retorna las burbujas hardcodeadas en formato JSON

# Bloque de comentario para el endpoint /inpaint
# POST /inpaint
# Recibe:
#   JSON con "image" (string base64)
#   JSON con "bubbles" (lista de objetos, cada objeto bubble contiene x, y, width, height)
# Devuelve:
#   JSON con "image" (string base64 de la imagen, sin modificar por ahora)
@app.route("/inpaint", methods=["POST"]) # Define la ruta /inpaint que solo acepta peticiones POST
def inpaint(): # Define la función para el endpoint /inpaint
    data = request.get_json() # Obtiene los datos JSON de la petición
    image_base64 = data.get("image") # Extrae la cadena base64 de la imagen del JSON
    bubbles = data.get("bubbles", []) # Extrae la lista de burbujas del JSON (por ahora no se usa)

    # Por ahora, simplemente devuelve la misma imagen base64 sin modificar
    return jsonify({"image": image_base64}) # Retorna la misma imagen base64 sin modificar

# Inicia el servidor Flask en localhost puerto 5000
if __name__ == "__main__": # Verifica si el script se está ejecutando directamente
    app.run(host="127.0.0.1", port=5000) # Inicia la aplicación Flask en localhost en el puerto 5000