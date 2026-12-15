# SonoDosis

Sistema que estima la **dosis de ruido ocupacional** de una persona usando el micrófono de su celular, con el criterio
de la norma boliviana NTS-002/17 (85 dB(A) durante 8 horas = 100 % de la dosis diaria). Proyecto Integrador II,
Unifranz.

> Es una estimación hecha con teléfonos: no es una medición certificada ni una prueba de cumplimiento legal.

## Las tres partes

| Parte | Carpeta | Hecha con | Qué hace |
|---|---|---|---|
| App Android | `android/` | Kotlin, Room (SQLite local) | Mide el nivel de ruido, calcula la dosis con su rango de incertidumbre, avisa al 50 % y al 100 % y guarda el historial en el celular. |
| Servidor | `hipoacusia-ruido/backend/` | Python, FastAPI, SQLAlchemy, SQLite | Recibe los resúmenes de jornada de quienes aceptan compartirlos, calcula reportes de grupo anónimos y riesgo por trabajador. |
| Panel web | `hipoacusia-ruido/web/` | Angular | Reporte del grupo, lista de trabajadores y administración, para sindicatos y empresas. |

La privacidad es por consentimiento: cada persona decide si comparte su nombre. Los reportes de grupo solo se publican
con 5 personas o más.

## Cómo ejecutarlo

**Servidor** (Python 3.11 o superior):

```bash
cd hipoacusia-ruido/backend
python -m pip install fastapi "uvicorn[standard]" sqlalchemy pyjwt httpx pytest
python -m pytest -q
python -m app.seed_demo        # datos de demostración inventados (solo SQLite local)
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

**Panel web** (Node.js y npm):

```bash
cd hipoacusia-ruido/web
npm install
npm start                      # http://localhost:4200, con proxy al servidor en el puerto 8000
npm test
```

**App Android** (Android Studio, o JDK 17 o superior con Gradle):

```bash
cd android
./gradlew testDebugUnitTest    # pruebas
./gradlew assembleDebug        # genera el APK de depuración
```

En la app, la opción "Enviar al servidor" pide la dirección del servidor, por ejemplo `http://192.168.1.10:8000`
(el celular y la laptop en la misma red WiFi).

## Cuentas de demostración

`python -m app.seed_demo` crea, solo en una base local, estas cuentas de ejemplo para recorrer el panel. No sirven
para ningún servidor real:

- Administración: `admin@demo.local` / `demo-admin-1234`
- Organización: `sindicato@demo.local` / `demo-sindicato-1234`
- Código de invitación para registrar un celular en la organización de ejemplo: `DEMO-CHOFERES`

## Descargar la app

APK de prueba: [SonoDosis-pruebas-v3.apk](https://github.com/ArelyZambrana/SonoDosis/releases/latest)
(en la página, sección *Assets*).

## Informe del proyecto

El informe final (PDF) está en [hipoacusia-ruido/docs/Proyecto integrador II - Arely Zambrana.pdf](hipoacusia-ruido/docs/Proyecto%20integrador%20II%20-%20Arely%20Zambrana.pdf).

## Documentación

Explicación sencilla del proyecto: [EXPLICACION.md](hipoacusia-ruido/EXPLICACION.md). Detalle técnico:
[arquitectura](hipoacusia-ruido/docs/01-arquitectura.md) y
[guía de demostración](hipoacusia-ruido/docs/04-guia-demostracion.md).
