# Servidor de Serena

El "cerebro" de Serena: arma la sesión de cada día. Es un proyecto aparte de la app
Android, escrito en Kotlin con Ktor. Por ahora devuelve siempre la misma sesión de
15 minutos; más adelante Claude escribirá el contenido según tu nivel.

## Encenderlo

Desde la terminal de Android Studio (abajo, pestaña Terminal):

```bash
cd server
./gradlew run
```

La primera vez tarda unos minutos porque descarga librerías. Cuando veas
`Responding at http://0.0.0.0:8080` ya está encendido. Para apagarlo: Ctrl+C.

## Probarlo

En el navegador del computador:

- http://localhost:8080 debe decir "Serena: servidor encendido".
- http://localhost:8080/api/sesion-de-hoy muestra la sesión del día en JSON.

## Pruebas automáticas

```bash
cd server
./gradlew test
```

## Qué hay dentro

| Archivo | Para qué sirve |
| --- | --- |
| `Application.kt` | Enciende el servidor y define las direcciones (`/` y `/api/sesion-de-hoy`) |
| `Modelos.kt` | Cómo es una sesión: pasos, tipo de ejercicio, minutos, nivel, contenido |
| `SesionFija.kt` | La sesión de respaldo, siempre igual |
| `ApplicationTest.kt` | Pruebas que comprueban que todo responde bien |
