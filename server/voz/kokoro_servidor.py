"""
Voz de Seri con Kokoro (gratis, corre en tu PC, sin internet).

El servidor de Serena (./gradlew run) lo enciende solo si ya corriste instalar.sh.
Escucha solo en tu PC (127.0.0.1:8090); el teléfono le pide la voz al servidor de Serena.

POST /hablar  {"texto": "...", "voz": "ef_dora", "velocidad": 0.9}  ->  audio WAV
GET  /        ->  "ok" (para saber si está encendido)
"""
import io
import json
import os
import sys
import threading
import wave
from collections import OrderedDict
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import numpy as np
from kokoro_onnx import Kokoro

AQUI = os.path.dirname(os.path.abspath(__file__))
MODELOS = os.path.join(AQUI, "modelos")
PUERTO = int(os.environ.get("VOZ_PUERTO", "8090"))
VOCES = {"ef_dora", "em_alex", "em_santa"}

print("Voz de Seri: cargando Kokoro...", flush=True)
kokoro = Kokoro(os.path.join(MODELOS, "kokoro-v1.0.int8.onnx"), os.path.join(MODELOS, "voices-v1.0.bin"))
candado = threading.Lock()          # Kokoro hace una frase a la vez (menos RAM)
guardadas = OrderedDict()           # las frases que se repiten salen al instante
MAX_GUARDADAS = 300


def a_wav(muestras, sr):
    pcm = (np.clip(muestras, -1.0, 1.0) * 32767).astype("<i2").tobytes()
    b = io.BytesIO()
    with wave.open(b, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(pcm)
    return b.getvalue()


def hablar(texto, voz, velocidad):
    clave = (texto, voz, velocidad)
    if clave in guardadas:
        guardadas.move_to_end(clave)
        return guardadas[clave]
    with candado:
        # es-419 = español latino (seseo: "empiesa", no "empieza" con z española)
        muestras, sr = kokoro.create(texto, voice=voz, speed=velocidad, lang="es-419")
    wav = a_wav(muestras, sr)
    guardadas[clave] = wav
    if len(guardadas) > MAX_GUARDADAS:
        guardadas.popitem(last=False)
    return wav


class Manejador(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def _responder(self, codigo, cuerpo, tipo):
        self.send_response(codigo)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(cuerpo)))
        self.end_headers()
        self.wfile.write(cuerpo)

    def do_GET(self):
        self._responder(200, b"ok", "text/plain")

    def do_POST(self):
        if self.path != "/hablar":
            return self._responder(404, b"no existe", "text/plain")
        try:
            largo = int(self.headers.get("Content-Length", "0"))
            pedido = json.loads(self.rfile.read(min(largo, 20000)) or b"{}")
            texto = str(pedido.get("texto", "")).strip()[:1000]
            voz = pedido.get("voz", "ef_dora")
            voz = voz if voz in VOCES else "ef_dora"
            velocidad = round(min(max(float(pedido.get("velocidad", 0.9)), 0.5), 1.5), 2)
            if not texto:
                return self._responder(400, b"falta el texto", "text/plain")
            self._responder(200, hablar(texto, voz, velocidad), "audio/wav")
        except Exception as e:  # nunca tumbar el servidor por una frase rara
            print("Voz de Seri: error con una frase:", e, file=sys.stderr, flush=True)
            self._responder(500, b"error", "text/plain")


if __name__ == "__main__":
    hablar("Hola.", "ef_dora", 0.9)  # calienta el modelo para que la primera frase no tarde
    print(f"Voz de Seri lista en http://127.0.0.1:{PUERTO}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PUERTO), Manejador).serve_forever()
