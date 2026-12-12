#!/usr/bin/env bash
# Instala la voz de Seri (Kokoro) en tu PC. Se corre UNA sola vez:
#   cd server/voz && bash instalar.sh
# Ocupa unos 500 MB en disco y ~400 MB de RAM cuando está encendida.
set -e
cd "$(dirname "$0")"

if ! python3 -m venv --help >/dev/null 2>&1; then
  echo "Falta python3-venv. Instálalo con:  sudo apt install python3-venv   y vuelve a correr este script."
  exit 1
fi

echo "1/3 Creando el entorno de Python (.venv)..."
python3 -m venv .venv
.venv/bin/pip install --upgrade pip -q
echo "2/3 Instalando Kokoro (puede tardar unos minutos)..."
.venv/bin/pip install -q kokoro-onnx

echo "3/3 Descargando la voz (unos 120 MB)..."
mkdir -p modelos
BASE=https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0
[ -s modelos/kokoro-v1.0.int8.onnx ] || curl -L --fail -o modelos/kokoro-v1.0.int8.onnx "$BASE/kokoro-v1.0.int8.onnx"
[ -s modelos/voices-v1.0.bin ] || curl -L --fail -o modelos/voices-v1.0.bin "$BASE/voices-v1.0.bin"

echo ""
echo "Listo. Ahora enciende el servidor como siempre (cd .. && ./gradlew run)."
echo "Verás 'Voz de Seri lista' en la terminal."
