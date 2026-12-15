# Guía para mostrarle todo a la docente (≈ 15–20 minutos)

Sigue este orden. Cada pantalla tiene **qué abrir**, **qué hacer** y **qué decir**. Lo que dices en cursiva es una
sugerencia; usa tus palabras. Regla de oro: **di tú primero qué es de prueba y qué no está medido**; eso te da
credibilidad.

> **Mensaje clave de toda la demo:** *"Todo lo que van a ver en el panel con datos son personas y jornadas
> inventadas, marcadas como DATOS DE PRUEBA. No hay mediciones reales todavía: falta calibrar con sonómetro y
> probar en celulares reales."*

---

## 0. Preparación (hazlo 15 min antes, no delante de ella)

Necesitas **3 cosas encendidas**. Rutas desde `IntegradorHipoacusia\hipoacusia-ruido`.

**Terminal 1 — servidor con datos de demostración** (PowerShell, carpeta `backend`):

```powershell
cd backend
New-Item -ItemType Directory -Force C:\Temp | Out-Null
Remove-Item C:\Temp\demo.db -ErrorAction SilentlyContinue      # empezar limpio
$env:DATABASE_URL = "sqlite:///C:/Temp/demo.db"
python -m app.seed_demo
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

**Terminal 2 — panel web** (carpeta `web`; la primera vez `npm install`):

```powershell
cd web
npm start
```

**App:** Android Studio, carpeta `android` → emulador (¡sin modo sin audio!) o tu celular → ▶ Run. Concede
micrófono y notificaciones. Si usas el emulador, el micrófono da silencio: la jornada saldrá "Menos de 30 dB(A)".
Con un **celular real** y algo de ruido (música, hablar cerca) se ve mejor.

Comprobaciones rápidas: `http://localhost:8000/docs` abre; `http://localhost:4200` muestra el login.
Tras la demo, **no la repitas sin borrar `C:\Temp\demo.db`** (para que el tour numérico coincida).

Cuentas (todas de prueba): sindicato `sindicato@demo.local` / `demo-sindicato-1234`; administrador
`admin@demo.local` / `demo-admin-1234`; código para la app: `DEMO-CHOFERES`.

---

## 1. La idea en 1 minuto (sin abrir nada)

*"Un chofer lleva el celular en el bolsillo. La app mide el ruido, calcula cuánta dosis acumula según la norma
NTS-002/17 (85 dB(A) durante 8 horas es el 100 %, y cada 3 dB el tiempo se reduce a la mitad) y le avisa al 50 %
y al 100 %. Si quiere, envía un resumen al sindicato o a la empresa, que lo ve en una plataforma web. El audio
nunca sale del teléfono."*

---

## 2. La app, lo que ve el trabajador (≈ 5 min)

| # | Qué abrir / hacer | Qué decir |
|---|---|---|
| 1 | **Pantalla principal** | *"Es simple a propósito (RNF05): un número grande, la dosis y el tiempo restante. Debajo dice 'Sin calibrar': la cifra es aproximada. Abajo, el aviso de que no es una medición certificada."* |
| 2 | **Mantén pulsado "Iniciar jornada"** (versión de depuración) y espera ~30 s y ~60 s | *"Esto mide un tono simulado de 112 dB(A) para probar las alertas sin ruido real. A los ~28 s llega el aviso del 50 % y a los ~56 s el del 100 %, con vibración y notificación, incluso con la pantalla apagada. Esta prueba no se guarda ni se envía."* Pulsa **Terminar jornada**. |
|  | *Alternativa más rápida (cualquier versión):* toca **Probar alerta** en la pantalla principal | *"Da el aviso real del 50 % (alarma de unos 5 s) y después el del 100 %, que suena y vibra fuerte hasta que toco Entendido (máximo 30 s), aunque el celular esté en silencio. Enciende la pantalla y muestra la notificación con la recomendación. No suma dosis, no se guarda en el historial ni se envía al servidor."* |
| 3 | **Historial** → toca una jornada → **Detalle** (si no tienes una real, haz antes una jornada normal >30 s) | *"Aquí está lo que no se ve a primera vista: dosis con rango (bajo/central/alto), LAeq, máximo, TWA, y dos gráficos por minuto con las líneas de 85 dB(A), 50 % y 100 %. El rango existe porque un celular no es un sonómetro certificado."* |
| 4 | **Enviar al servidor** (la pantalla de cuenta) | *"Es opcional: sin registrarse no sale nada del teléfono. Pido un alias, no el nombre. Puesto y turno sirven para los reportes de grupo. Hay una casilla aparte para que la organización vea mi nombre y mis jornadas; viene desmarcada y se puede retirar cuando se quiera."* |
| 5 | Baja a **Calibración del micrófono** | *"Cada modelo de teléfono mide distinto. Si el servidor tiene un perfil para este modelo, la app corrige el nivel. Hoy no hay perfiles reales: faltan las mediciones con sonómetro."* |

---

## 3. El panel web, lo que ve el sindicato (≈ 6 min) — `http://localhost:4200`

Entra como **`sindicato@demo.local`**. En todas las pantallas verás la franja roja **"DATOS DE PRUEBA"**.

| # | Pantalla | Qué hacer | Qué decir |
|---|---|---|---|
| 1 | **Reporte del grupo** | Mira los números y baja a **Por puesto** y **Por turno** | *"Estadísticas del grupo. Aquí no hay nombres. 'Supera el límite' solo cuenta si incluso el extremo bajo del rango ya lo supera; si solo el alto lo supera, es 'posible'. Un grupo de menos de 5 personas no se publica, para que nadie pueda ser identificado. Los datos insuficientes se cuentan aparte."* |
| 2 | **Trabajadores** | Mira la lista: nombre, puesto, turno, riesgo (palabra + color), dosis mediana, jornadas sobre el límite | *"Esta es la lista de personas, pero **solo aparecen las que aceptaron compartir su nombre**: 12 de 15. El panel dice cuántas no comparten, sin decir quiénes. Los nombres son 'Prueba …': personas inventadas."* |
| 3 | Filtros: **puesto**, **turno**, **riesgo** | Filtra por "alto" o por "noche" | *"El sindicato puede ver dónde está el problema: por puesto o por turno."* |
| 4 | Abre **"¿Cómo se calcula el riesgo?"** | Léelo | *"Es mi criterio propuesto, no sale de la norma: uso la mediana de las jornadas con datos suficientes. Es alto solo si incluso el extremo bajo del rango supera el 100 %. Lo quiero validar con usted."* |
| 5 | Haz clic en una persona | Mira el detalle y la tabla de jornadas | *"Cada jornada con su dosis y su rango. Si una jornada no tiene datos suficientes, lo dice en vez de inventar un número."* |
| 6 | **Descargar CSV** (trabajadores y grupos) y **Imprimir** | Abre el CSV en Excel; en Imprimir elige "Guardar como PDF" | *"El reporte es descargable. El archivo lleva en el nombre y en la primera línea 'DATOS DE PRUEBA'. El PDF se obtiene con imprimir; no genero PDF en el servidor."* |

(Opcional) Cierra sesión e ingresa como **`admin@demo.local`**: *"Administración"* → organizaciones y su código de
invitación, usuarios de la organización, grupos de micrófono, modelos, **cargar perfil de calibración** y
**Registro de cambios** (quién y cuándo tocó la calibración).

---

## 4. Unir todo: la app aparece en el panel (≈ 3 min) — el momento "wow"

1. En la app: **Enviar al servidor** → servidor (emulador: ya viene `http://10.0.2.2:8000`), alias inventado
   (p. ej. `docente-prueba`), puesto `chofer`, turno **Mañana**, código **`DEMO-CHOFERES`**, marca la casilla de
   compartir y escribe un nombre de prueba → **Registrarme y enviar**.
2. Mide una jornada de más de 30 s y termínala (se envía sola; o **Sincronizar ahora**). El historial dice
   "Enviada al servidor".
3. En el panel pulsa **Actualizar** en *Trabajadores*: aparece **una persona más** (la 13.ª que comparte). Si el
   micrófono fue el del emulador, su dosis será ≈ 0 y el riesgo "bajo": **es correcto**, el emulador no oye ruido.
4. Vuelve a la app → **Dejar de compartir mi nombre** → confirma. Actualiza el panel: **desaparece de la lista**,
   pero su jornada sigue contando en las estadísticas de grupo, sin nombre.
   *"La persona manda sobre su dato: puede retirar su consentimiento y su nombre se borra del servidor."*
5. (Opcional) **Borrar mis datos del servidor** borra la cuenta y todas sus jornadas.

Probado de punta a punta en el emulador antes de esta guía (ver `docs/01-arquitectura.md`, sección 4.0).

---

## 5. Lo que no se ve en pantalla (≈ 2 min)

- **Pruebas automáticas:** 118 en la app, 95 en el servidor, 4 en el panel. *"El cálculo de dosis de la app y del
  servidor se prueba con los mismos vectores y da lo mismo."*
- **Documentos:** `docs/01-arquitectura.md`, `docs/03-protocolo-calibracion.md`, `EXPLICACION.md`.

---

## 6. Lo que debes decir tú primero (honestidad)

| Tema | Qué decir |
|---|---|
| Datos | *"Todo lo del panel es inventado y está marcado. No hay mediciones reales en el sistema."* |
| Exactitud | *"No puedo afirmar el error de ±2 dB(A) todavía: depende de medir con sonómetro 7–10 modelos (objetivos 2, 3 y 7). Mientras tanto la app muestra un rango ancho y 'sin calibrar'."* |
| Valores provisionales | *"120 dB para 0 dBFS, ±6 dB sin calibrar, +10 dB de bolsillo y 100 dB de saturación son hipótesis declaradas, no resultados."* |
| Celular real | *"Solo probé en emulador. Faltan celular real, batería de 8 horas y bolsillos reales."* |
| Riesgo individual | *"El criterio de riesgo y el mínimo de 5 personas son mis propuestas; quiero validarlos con usted y con un dirigente sindical."* |
| Privacidad | *"La organización ve nombres solo de quien lo acepta. La lista se oculta mientras comparten menos de 5 personas, para que una o dos no queden expuestas. Límite conocido que sigue abierto: si comparten muchas y solo una o dos de un grupo no, restando las cifras individuales de las del grupo se podría deducir a esas pocas."* Tampoco hay registro de quién consultó una ficha. |
| Seguridad | *"Falta HTTPS (hoy HTTP solo en pruebas locales) y recuperación de contraseña."* |
| Falta | Reportes semanales/mensuales del trabajador, piloto con choferes, PostgreSQL y migraciones. |
| Ayuda de IA | *"Lo desarrollé con ayuda de Claude bajo mi dirección; sé explicar cada decisión (EXPLICACION.md)."* |

---

## 7. Si algo falla durante la demo

| Síntoma | Qué hacer |
|---|---|
| El panel no deja ingresar | Revisa que el servidor (terminal 1) siga corriendo: `http://localhost:8000/docs`. |
| El panel dice "Datos…" vacío o error de columna | La base es de una versión vieja: detén el servidor, borra `C:\Temp\demo.db` y repite el paso 0. |
| La app dice "sin conexión" | En emulador usa `http://10.0.2.2:8000`; el servidor debe haberse iniciado con `--host 0.0.0.0`. |
| El primer toque en "Enviar al servidor"/"Registrarme" no hace nada | Espera 2 s y vuelve a tocar. |
| El emulador no mide ruido | Es normal (micrófono virtual en silencio): usa la pulsación larga para el tono simulado, o un celular real. |
| Pasos en el emulador tras reiniciarlo | Se pierde la app: reinstala (▶ Run) y concede permisos. |

**Al terminar:** `Ctrl + C` en cada terminal.
