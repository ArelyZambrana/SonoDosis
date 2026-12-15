# SonoDosis: estimación de dosis de ruido ocupacional (Proyecto Integrador II)

App Android + servidor + panel web para sindicatos y empresas. Explicación simple de todo el proyecto:
[EXPLICACION.md](EXPLICACION.md). Para el detalle técnico ver
[docs/01-arquitectura.md](docs/01-arquitectura.md) y
[docs/02-cambios-al-informe.md](docs/02-cambios-al-informe.md). Cómo calibrar los micrófonos con un
sonómetro: [docs/03-protocolo-calibracion.md](docs/03-protocolo-calibracion.md). **Cómo mostrarlo a la docente,
paso a paso:** [docs/04-guia-demostracion.md](docs/04-guia-demostracion.md). **Guion para grabar el video con un
celular real:** [docs/05-guion-video.md](docs/05-guion-video.md). **Cuentas de prueba, instalar la app en
celulares y conectarlos por WiFi, prueba de precisión con sonómetro:** [CUENTAS_Y_CELULARES.md](CUENTAS_Y_CELULARES.md).

Logo: `web/public/logo.svg` (oreja con ondas, verde grisáceo `#7A8B74`). Accesos directos para la exposición:
`scripts/` (ver CUENTAS_Y_CELULARES.md, sección 2).

```
backend/   FastAPI: dosis (referencia), agregación anónima, lista de trabajadores con consentimiento, riesgo, CSV, API
web/       Angular: login, reporte del grupo, lista y detalle de trabajadores, administración de calibración
shared/    vectores de prueba compartidos entre backend y app Android
scripts/   iniciar servidor, restaurar la demo y crear los accesos directos del escritorio
../android/  app Android (Kotlin); cómo compilarla: docs/01-arquitectura.md, sección 4
```

## Backend

```bash
cd backend
python -m pip install fastapi "uvicorn[standard]" sqlalchemy pyjwt httpx pytest
python -m pytest -q
# primer administrador (la contraseña se lee del entorno, mínimo 10 caracteres)
ADMIN_EMAIL=tu@correo.com ADMIN_PASSWORD='...' python -m app.seed
python -m uvicorn app.main:app --reload --port 8000
```

Para recorrer el panel sin mediciones reales: `python -m app.seed_demo` carga una organización de prueba
marcada como DEMO, 15 trabajadores simulados (3 puestos, 3 turnos; 12 comparten su nombre y 3 no) y usuarios de
ejemplo (todo inventado; solo con SQLite local). Si cambia el modelo de datos, borra la base de pruebas.
`python -m app.seed_demo --restaurar` vuelve a dejar la organización de ejemplo sin borrar a los trabajadores reales.
Detalle en [EXPLICACION.md](EXPLICACION.md), secciones 6.3 y 6.6, y en la guía de demostración.

Variables: `DATABASE_URL` (por defecto SQLite local), `JWT_SECRET` (obligatorio en producción),
`CORS_ORIGINS`.

## Web

```bash
cd web
npm install
npm start      # http://localhost:4200, con proxy a http://localhost:8000
npm test
```

> En Windows, si la carpeta del proyecto tiene una ruta muy larga (más de ~200 caracteres), la
> compilación de estilos puede fallar con `spawn ... dart.exe ENOENT`. Usa una ruta corta.
