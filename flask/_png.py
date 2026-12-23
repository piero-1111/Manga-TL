"""
Utilidades PNG en Python puro (solo libreria estandar).

Este modulo permite decodificar y codificar imagenes PNG sin depender de
Pillow ni de OpenCV. Se usa como respaldo en el microservidor Flask para
poder aplicar el inpainting basico cuando no hay librerias nativas
instaladas. Soporta PNG de 8 bits por canal sin entrelazado en los tipos
de color 0 (gris), 2 (RGB), 3 (paleta), 4 (gris+alfa) y 6 (RGBA).
"""

import math  # Funciones matematicas para relleno de poligonos y trazos
import struct  # Empaquetado/desempaquetado de enteros big-endian para los chunks PNG
import zlib  # Descompresion/compresion del flujo IDAT

# Firma obligatoria de todo archivo PNG (8 bytes)
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"

# Canales por pixel segun el tipo de color PNG
_CHANNELS_BY_COLOR_TYPE = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}


class PngError(ValueError):
    """Error lanzado cuando un PNG es invalido o usa un formato no soportado."""


def _paeth(a, b, c):
    """Implementa el predictor Paeth del filtrado PNG."""
    # Calculo estandar del predictor: elige el vecino mas cercano al valor estimado
    p = a + b - c
    pa = abs(p - a)
    pb = abs(p - b)
    pc = abs(p - c)
    if pa <= pb and pa <= pc:
        return a
    if pb <= pc:
        return b
    return c


def _unfilter_scanlines(raw, width, height, bpp):
    """Reconstruye los pixeles a partir del flujo IDAT descomprimido."""
    stride = width * bpp  # Bytes de una fila sin el byte de filtro
    expected = height * (stride + 1)  # Tamano minimo esperado del flujo
    if len(raw) < expected:
        raise PngError("flujo IDAT truncado")

    out = bytearray(height * stride)
    prev = bytearray(stride)  # Fila anterior ya reconstruida (inicialmente ceros)
    pos = 0
    for row in range(height):
        filter_type = raw[pos]
        pos += 1
        line = bytearray(raw[pos:pos + stride])
        pos += stride

        if filter_type == 0:
            pass  # Sin filtro: los bytes ya son correctos
        elif filter_type == 1:  # Sub
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + left) & 0xFF
        elif filter_type == 2:  # Up
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filter_type == 3:  # Average
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif filter_type == 4:  # Paeth
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                up_left = prev[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + _paeth(left, prev[i], up_left)) & 0xFF
        else:
            raise PngError("tipo de filtro PNG desconocido: %d" % filter_type)

        out[row * stride:(row + 1) * stride] = line
        prev = line
    return out


def decode_png(data):
    """
    Decodifica un PNG de 8 bits sin entrelazado.

    @param data bytes completos del archivo PNG
    @return tupla (width, height, channels, pixels) donde pixels es bytearray
    @throws PngError si la firma, los chunks o el formato no son soportados
    """
    # Verificamos la firma del archivo
    if not isinstance(data, (bytes, bytearray)) or data[:8] != PNG_SIGNATURE:
        raise PngError("firma PNG invalida")

    offset = 8
    width = height = bit_depth = color_type = interlace = None
    idat = bytearray()
    palette = None
    transparency = None

    # Recorremos los chunks hasta IEND
    while offset + 8 <= len(data):
        length, chunk_type = struct.unpack(">I4s", data[offset:offset + 8])
        offset += 8
        chunk_data = data[offset:offset + length]
        offset += length + 4  # Saltamos tambien el CRC

        if chunk_type == b"IHDR":
            if len(chunk_data) != 13:
                raise PngError("IHDR invalido")
            width, height, bit_depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk_data)
        elif chunk_type == b"PLTE":
            palette = chunk_data
        elif chunk_type == b"tRNS":
            transparency = chunk_data
        elif chunk_type == b"IDAT":
            idat.extend(chunk_data)
        elif chunk_type == b"IEND":
            break

    if width is None:
        raise PngError("falta el chunk IHDR")
    if bit_depth != 8 or interlace != 0:
        raise PngError("solo se soportan PNG de 8 bits sin entrelazado")
    if color_type not in _CHANNELS_BY_COLOR_TYPE:
        raise PngError("tipo de color PNG no soportado: %s" % color_type)

    bpp = _CHANNELS_BY_COLOR_TYPE[color_type]
    try:
        raw = zlib.decompress(bytes(idat))
    except zlib.error as exc:
        raise PngError("flujo IDAT corrupto: %s" % exc)

    pixels = _unfilter_scanlines(raw, width, height, bpp)

    # Expandimos imagenes con paleta a canales reales (RGB o RGBA)
    if color_type == 3:
        if not palette:
            raise PngError("imagen con paleta sin chunk PLTE")
        has_alpha = transparency is not None
        expanded = bytearray(width * height * (4 if has_alpha else 3))
        for i, index in enumerate(pixels):
            base = index * 3
            if base + 2 >= len(palette):
                raise PngError("indice de paleta fuera de rango")
            out_base = i * (4 if has_alpha else 3)
            expanded[out_base:out_base + 3] = palette[base:base + 3]
            if has_alpha:
                expanded[out_base + 3] = transparency[index] if index < len(transparency) else 255
        pixels = expanded
        bpp = 4 if has_alpha else 3

    return width, height, bpp, pixels


def encode_png(width, height, channels, pixels):
    """
    Codifica pixeles crudos como PNG (8 bits, sin entrelazado, filtro 0).

    @param width ancho en pixeles
    @param height alto en pixeles
    @param channels canales por pixel (1, 2, 3 o 4)
    @param pixels bytearray/bytes con los pixeles en orden de filas
    @return bytes del archivo PNG generado
    @throws PngError si los parametros son invalidos
    """
    color_type_by_channels = {1: 0, 2: 4, 3: 2, 4: 6}
    if channels not in color_type_by_channels:
        raise PngError("numero de canales no soportado: %s" % channels)
    stride = width * channels
    if len(pixels) < stride * height:
        raise PngError("buffer de pixeles demasiado pequeno")

    # Cada fila se prefija con el byte de filtro 0 (None)
    raw = bytearray()
    for row in range(height):
        raw.append(0)
        raw.extend(pixels[row * stride:(row + 1) * stride])

    def _chunk(chunk_type, payload):
        # Construye un chunk PNG con su CRC correspondiente
        crc = zlib.crc32(chunk_type + payload) & 0xFFFFFFFF
        return struct.pack(">I", len(payload)) + chunk_type + payload + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, color_type_by_channels[channels], 0, 0, 0)
    return (
        PNG_SIGNATURE
        + _chunk(b"IHDR", ihdr)
        + _chunk(b"IDAT", zlib.compress(bytes(raw), 6))
        + _chunk(b"IEND", b"")
    )


def fill_rects_white(width, height, channels, pixels, rects):
    """
    Pinta de blanco (conservando alfa) las regiones rectangulares indicadas.

    @param width ancho de la imagen
    @param height alto de la imagen
    @param channels canales por pixel
    @param pixels bytearray de pixeles que se modifica in-place
    @param rects iterable de tuplas (x, y, w, h) en pixeles
    """
    for rect in rects:
        x, y, w, h = rect
        x0 = max(0, min(width, int(x)))
        y0 = max(0, min(height, int(y)))
        x1 = max(0, min(width, int(x + w)))
        y1 = max(0, min(height, int(y + h)))
        if x1 <= x0 or y1 <= y0:
            continue  # Rectangulo fuera de la imagen o vacio
        # Rellenamos cada fila de la region con blanco
        white = bytes([255]) * (x1 - x0) if channels in (1, 2) else (b"\xff\xff\xff" if channels == 3 else b"\xff\xff\xff\xff") * (x1 - x0)
        for py in range(y0, y1):
            # Conservamos el canal alfa original en imagenes con alfa
            if channels in (2, 4):
                alpha_index = channels - 1
                start = (py * width + x0) * channels
                for px in range(x1 - x0):
                    base = start + px * channels
                    for c in range(alpha_index):
                        pixels[base + c] = 255
            else:
                start = (py * width + x0) * channels
                pixels[start:start + len(white)] = white


def _set_white_pixel(pixels, width, channels, x, y):
    """Pinta un pixel de blanco conservando el canal alfa si existe."""
    if x < 0 or y < 0:
        return
    base = (y * width + x) * channels
    if base < 0 or base + channels > len(pixels):
        return
    colors = channels - 1 if channels in (2, 4) else channels
    for c in range(colors):
        pixels[base + c] = 255


def _fill_polygon_white(width, height, channels, pixels, points):
    """Rellena un poligono mediante scanline con intersecciones por fila."""
    if not points or len(points) < 3:
        return
    ys = [float(p[1]) for p in points]
    y0 = max(0, int(math.floor(min(ys))))
    y1 = min(height - 1, int(math.ceil(max(ys))))
    count = len(points)
    for y in range(y0, y1 + 1):
        scan_y = y + 0.5
        intersections = []
        for index in range(count):
            ax, ay = float(points[index][0]), float(points[index][1])
            bx, by = float(points[(index + 1) % count][0]), float(points[(index + 1) % count][1])
            if (ay <= scan_y < by) or (by <= scan_y < ay):
                ratio = (scan_y - ay) / (by - ay)
                intersections.append(ax + ratio * (bx - ax))
        intersections.sort()
        for i in range(0, len(intersections) - 1, 2):
            start = max(0, int(math.floor(intersections[i])))
            end = min(width, int(math.ceil(intersections[i + 1])))
            for x in range(start, end):
                _set_white_pixel(pixels, width, channels, x, y)


def _fill_stroke_white(width, height, channels, pixels, points, radius):
    """Pinta un trazo grueso como sucesion de discos a lo largo de la polilinea."""
    if not points:
        return
    r = max(1, int(round(radius)))
    samples = []
    if len(points) == 1:
        samples.append((float(points[0][0]), float(points[0][1])))
    for index in range(len(points) - 1):
        ax, ay = float(points[index][0]), float(points[index][1])
        bx, by = float(points[index + 1][0]), float(points[index + 1][1])
        distance = math.hypot(bx - ax, by - ay)
        steps = max(1, int(distance / max(1.0, r / 2.0)))
        for step in range(steps + 1):
            t = step / float(steps)
            samples.append((ax + (bx - ax) * t, ay + (by - ay) * t))
    for cx, cy in samples:
        x0 = max(0, int(math.floor(cx - r)))
        x1 = min(width - 1, int(math.ceil(cx + r)))
        y0 = max(0, int(math.floor(cy - r)))
        y1 = min(height - 1, int(math.ceil(cy + r)))
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                    _set_white_pixel(pixels, width, channels, x, y)


def fill_masks_white(width, height, channels, pixels, masks):
    """
    Aplica mascaras normalizadas (rect, polygon, brush) pintando de blanco.

    @param width ancho de la imagen
    @param height alto de la imagen
    @param channels canales por pixel
    @param pixels bytearray de pixeles que se modifica in-place
    @param masks lista de diccionarios normalizados de mascara
    """
    for mask in masks or []:
        kind = mask.get("kind")
        if kind == "rect":
            fill_rects_white(width, height, channels, pixels,
                             [(mask["x"], mask["y"], mask["w"], mask["h"])])
        elif kind == "polygon":
            _fill_polygon_white(width, height, channels, pixels, mask["points"])
        elif kind == "brush":
            _fill_stroke_white(width, height, channels, pixels, mask["points"], mask.get("radius", 6))


def inpaint_png_white(image_bytes, rects, padding=2, masks=None):
    """
    Borra las regiones indicadas de un PNG pintandolas de blanco.

    @param image_bytes bytes del PNG original
    @param rects lista de tuplas (x, y, w, h) a cubrir con blanco
    @param padding margen extra en pixeles alrededor de cada rectangulo
    @param masks lista opcional de mascaras normalizadas (rect/polygon/brush)
    @return bytes de un nuevo PNG con las regiones cubiertas
    @throws PngError si el PNG no es soportado por el decodificador puro
    """
    width, height, channels, pixels = decode_png(image_bytes)
    page_area = float(width * height)
    padded = []
    for (x, y, w, h) in rects:
        rect = (x - padding, y - padding, w + padding * 2, h + padding * 2)
        # Ignoramos cajas que cubririan casi toda la imagen (coordenadas erroneas)
        if page_area > 0 and rect[2] * rect[3] > page_area * 0.60:
            continue
        padded.append(rect)
    fill_rects_white(width, height, channels, pixels, padded)
    fill_masks_white(width, height, channels, pixels, masks)
    return encode_png(width, height, channels, pixels)
