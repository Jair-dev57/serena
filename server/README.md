# Servidor de Serena

El "cerebro" de Serena: arma la sesión de cada día. Es un proyecto aparte de la app
Android, escrito en Kotlin con Ktor.

- Guarda tus autoevaluaciones y sube o baja tu nivel (1 a 10) con reglas fijas (`Niveles.kt`).
- Claude escribe las frases del día según tu nivel, una sola vez al día (`Escritor.kt`).
- Si Claude no está configurado o falla, usa las frases de respaldo (`SesionFija.kt`).

## Conectar Claude (una sola vez)

Claude se cobra aparte de tu plan de claude.ai, en la consola de Anthropic
(platform.claude.com, con saldo prepago). Opción recomendada, sin clave que copiar:

```bash
ant auth login
```

Abre el navegador, entras o creas tu cuenta de la consola y apruebas. Alternativa: crea una
clave en https://platform.claude.com/settings/keys y antes de `./gradlew run` escribe
`export ANTHROPIC_API_KEY=tu-clave` (nunca la subas a GitHub ni la pegues en un chat).

Modelo: por defecto `claude-haiku-5-5` (el más barato). Para mejor calidad: `export SERENA_MODELO=claude-opus-5-5`.

Tus niveles y resultados se guardan en `server/datos/serena.json` (no se sube a GitHub).

## Encenderlo

Desde la terminal de Android Studio (abajo, pestaña Terminal):

```bash
cd server
./gradlew run
```

La primera vez tarda unos minutos porque descarga librerías. Cuando veas
`Responding at http://0.0.0.0:8080` ya está encendido. Para apagarlo: Ctrl+C.

## Voz de Seri con Kokoro (opcional, una sola vez)

Seri puede hablar con una voz natural (Kokoro, gratis, corre en tu PC sin internet):

```bash
cd server/voz
bash instalar.sh      # crea .venv y baja la voz (~120 MB); si pide python3-venv: sudo apt install python3-venv
```

Después, `./gradlew run` la enciende solo (verás "Voz de Seri lista"). Usa ~400 MB de RAM.
En la app: Configuración > Voz de Seri (Dora, Alex, Santa o Teléfono). Sin servidor, Seri usa la voz del teléfono.

## Voz de Seri con ElevenLabs (opcional)

Una voz más natural, hecha en internet por ElevenLabs. El plan gratis da 10.000 créditos al mes
(con el modelo Flash, 1 letra = medio crédito, o sea ~20.000 letras). Para gastar poco:

- Con la clave puesta, Seri habla con ElevenLabs en todo (también en Conversar y la llamada).
- Cada frase se pide una sola vez y se guarda en `server/datos/voz-elevenlabs/` y en el teléfono.
- Serena para al 90 % de la cuota y sigue con Kokoro (solo se enciende en ese momento, si está instalado)
  o con la voz del teléfono hasta que la cuota se reinicie.
- Con clave, Kokoro NO se enciende al arrancar (ahorra RAM).
- `export ELEVENLABS_VOZ=id` fija la voz por defecto; si no, se usa la primera de tu cuenta.

1. En elevenlabs.io > Developers > API Keys crea una clave (permisos: Text to Speech, Voices: read, User: read).
   Nunca la pegues en un chat ni la subas a GitHub.
2. En elevenlabs.io > Voices agrega voces de la biblioteca ("Add to my voices", solo con plan pago)
   o diseña una con Voice Design (el plan gratis tiene 3 espacios).
3. Antes de `./gradlew run`:

```bash
export ELEVENLABS_API_KEY=tu-clave
# opcionales:
# export ELEVENLABS_MODELO=eleven_multilingual_v2   # más natural, gasta el doble
# export ELEVENLABS_TOPE=5000                       # créditos al mes que puede gastar Serena
```

En la app: Configuración > Voz de Seri > ElevenLabs: toca tu voz. Ahí ves cuánto va de la cuota.
Ojo: el plan gratis es solo para uso personal y pide mencionar a ElevenLabs; para publicar la app hace falta un plan pago.

## Probarlo

En el navegador del computador:

- http://localhost:8080 debe decir "Serena: servidor encendido".
- http://localhost:8080/api/sesion-de-hoy muestra la sesión del día en JSON
  (`"escritaPor": "claude"` si la escribió Claude).
- http://localhost:8080/api/niveles muestra tu nivel en cada tipo de ejercicio.

## Pruebas automáticas

```bash
cd server
./gradlew test
```

## Qué hay dentro

| Archivo | Para qué sirve |
| --- | --- |
| `Application.kt` | Enciende el servidor y define las direcciones (`/api/sesion-de-hoy`, `/api/resultados`, `/api/niveles`) |
| `Armador.kt` | Arma la sesión del día con tus niveles y lo que escribe Claude |
| `Niveles.kt` | Las reglas que suben o bajan el nivel |
| `Escritor.kt` | La llamada a Claude |
| `Almacen.kt` | Guarda niveles y resultados en `datos/serena.json` |
| `Modelos.kt` | Cómo es una sesión: pasos, tipo de ejercicio, minutos, nivel, contenido |
| `SesionFija.kt` | La sesión de respaldo, siempre igual |
| `ApplicationTest.kt` | Pruebas que comprueban que todo responde bien |
