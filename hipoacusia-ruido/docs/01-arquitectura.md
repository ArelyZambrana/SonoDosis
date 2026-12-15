# Arquitectura y plan por incrementos

Base: el informe del Proyecto Integrador II (NTS-002/17, Kotlin + Room, Angular, perfiles por grupo de
micrófono, meta ±2 dB(A)). **Cambio respecto al informe:** la plataforma web para sindicatos y empresas
es parte del sistema desde el inicio, no "a futuro". El mapa de exposición sigue siendo futuro.

## 1. Idea central

Un teléfono no es un dosímetro certificado. El sistema entrega una **estimación con rango y estado
explícito** (`determined` / `insufficient_data`), marca lo "sin calibrar" y dice "datos insuficientes"
cuando corresponde. Esa honestidad es lo que lo vuelve defendible y no "otro medidor de dB".

## 2. Componentes

```
 App Android (Kotlin, Room)                    Servidor (FastAPI)                 Panel web (Angular)
 ───────────────────────────                   ───────────────────                ───────────────────
 Captura → ponderación A → dB(A)               API REST + HTTPS                   Trabajador: —
 → corrección por grupo de micrófono   ──────► Perfiles de calibración  ◄──────── Administrador: grupos,
 → bolsillo (proximidad + luz)         jornadas  Resúmenes de jornada               modelos, perfiles, auditoría
 → dosis y alertas 50 % / 100 %        (solo     Reporte agregado por     ──────► Organización (sindicato/empresa):
 → historial offline                    resumen)  organización                      reporte de grupo, anónimo
```

## 3. Decisiones de diseño

1. **El audio nunca sale del teléfono.** Solo viajan resúmenes de jornada (RNF02, RF07).
2. **Una referencia de cálculo.** `backend/app/domain/dose.py` es la referencia; la app Kotlin debe pasar
   los mismos `shared/test-vectors/dose_vectors.json` (criterio del informe: diferencia < 1 % vs. cálculo manual).
3. **Incertidumbre en los tipos.** Dosis = (bajo, central, alto) + estado + cobertura. Modelo sin
   perfil => "sin calibrar" y rango (informe 3.6).
4. **La organización ve grupos, no personas.** El reporte (`domain/aggregate.py`):
   - no publica un grupo con menos de `min_group_size` trabajadores (por defecto 5, mínimo permitido 3);
   - el desglose por ocupación junta los grupos chicos en "otras ocupaciones" (y absorbe el grupo publicable más
     pequeño si hace falta) para que *total menos lo publicado* no revele a un grupo oculto; si no se puede,
     no hay desglose (detectado al probar el panel: antes 8 − 6 = 2 mecánicos se deducía del total);
   - cuenta "supera el límite" solo si la **cota baja** ya lo supera; si solo la cota alta, es "posible";
   - las jornadas con datos insuficientes se informan aparte y no entran en las cifras;
   - nunca incluye alias, ids ni dosis individuales.
5. **Unirse a una organización es voluntario**: el trabajador ingresa un código de invitación. Sin
   código, sus datos no aparecen en ningún reporte.
   **Ver a una persona por separado es otro permiso, aparte (consentimiento individual).** Decisión del
   proyecto (elegida por la autora entre tres opciones): la app pide nombre, puesto y turno y una casilla
   explícita "Quiero que mi organización vea mi nombre y mis jornadas". Solo quien la marca aparece con
   nombre en la lista de trabajadores del panel; el nombre se guarda en el servidor **únicamente mientras
   dura el consentimiento** y se borra al retirarlo. Las estadísticas de grupo (k ≥ 5) siguen incluyendo a
   todos, con o sin consentimiento. El consentimiento se puede cambiar desde la app
   (`POST /api/v1/trabajadores/yo/consentimiento`). Requiere código de invitación y nombre (422 si faltan).
6. **Sincronización idempotente**: cada jornada lleva un `client_uuid`; reintentar no duplica (RF07).
7. **Calibración auditable** (RF08): todo cambio guarda fecha y autor; un perfil nuevo reemplaza al
   vigente y el anterior queda como historial.
8. **Autenticación**: web con JWT (usuarios `admin` y `organizacion`); app con token propio por
   trabajador (se guarda solo su hash). Contraseñas con PBKDF2-SHA256.

## 4. Estado actual

### 4.0 Panel de empresas y sindicatos (RF08 ampliado) — resumen de esta entrega

**Servidor** (`backend/app/routers/organizaciones.py`, `domain/risk.py`):

| Endpoint | Qué devuelve | Quién |
|---|---|---|
| `GET /api/v1/organizaciones/{id}/reporte` | Estadísticas de grupo (k ≥ 5) **por puesto y por turno**, cuántos trabajadores hay y cuántos comparten, aviso de datos de prueba | usuario de esa organización o admin |
| `GET /api/v1/organizaciones/{id}/trabajadores` | Lista **solo de quienes consintieron**: nombre, puesto, turno, riesgo, nº de jornadas, dosis mediana (con rango), jornadas sobre el límite, última jornada; más `no_comparten` (cuántos no) y `criterio_riesgo` | ídem |
| `GET /api/v1/organizaciones/{id}/trabajadores/{tid}` | Detalle y jornadas de una persona. Mismo 404 si no consintió, no existe o es de otra organización (no se puede "adivinar" quién existe) | ídem |
| `GET /api/v1/organizaciones/{id}/reporte.csv?tipo=trabajadores\|grupos&desde&hasta` | Reporte descargable (CSV UTF-8 con BOM, abre en Excel). Las celdas que empiezan con `=`, `+`, `-` o `@` se prefijan con `'` (inyección de fórmulas) | ídem |

- **Riesgo individual (CRITERIO PROPUESTO, provisional, a confirmar con la docente):** se toma la **mediana**
  de las jornadas con datos suficientes. *Alto* si la mediana de la cota baja ya es ≥ 100 %; *medio* si la
  mediana central es ≥ 50 % o la mediana de la cota alta es ≥ 100 %; *bajo* en otro caso; *sin datos* si no hay
  jornadas determinadas. Se muestra siempre con palabra y color (no solo color) y con el rango.
- **Datos de demostración:** `Organizacion.es_demo`. Si es verdadero, el panel muestra una franja "DATOS DE
  PRUEBA", la API devuelve `aviso_demo` y el CSV lleva una línea de aviso y el sufijo `_DATOS-DE-PRUEBA` en el
  nombre del archivo. `python -m app.seed_demo` (solo SQLite local) crea 15 trabajadores inventados
  ("Prueba Chofer 01"…) en 3 puestos y 3 turnos, 12 que comparten y 3 que no.
- **Panel Angular:** páginas *Reporte del grupo*, *Trabajadores* (filtros por puesto, turno y riesgo; CSV;
  imprimir/PDF con el navegador) y *Detalle de trabajador*. Descarga con autenticación (blob).
- **Pruebas:** backend 95 (6 de alertas: solo de quien comparte, conteo por trabajador, borrado al retirar el consentimiento; 3 de los datos de demostración: cargar sin duplicar y restaurar sin borrar a los reales; 23 de panel: riesgo, consentimiento, privacidad de la lista, lista oculta bajo el
  mínimo, 404 equivalentes, acceso cruzado entre organizaciones, CSV, demo; 5 de validación por modelo); app 118 (3 de la tabla de alertas, 2 del envío de alertas, 1 de mensajes de conexión, 6 de la elección de red WiFi, 18 de la alarma;
  4 del alta con consentimiento, 8 de resúmenes día/semana/mes, 9 de prueba de precisión, 5 de dirección del
  servidor); panel 4. Última corrida completa: 5 de diciembre de 2026, todas pasan.
- **Prueba de precisión (validación con sonómetro):** pantalla `ui/PrecisionActivity.kt`, lógica en
  `precision/Precision.kt`. Mide por su cuenta (no es jornada, no se envía), muestra el promedio LAeq del tramo, lo
  congela al tocar el campo del sonómetro, guarda cada comparación en `files/prueba_precision.csv` y la exporta a CSV
  (con BOM). Las tres primeras columnas (`telefono, referencia_dba, app_dba` sin perfil) son las que lee
  `calibration_fit.py`; probado con un archivo exportado del emulador. Muestra cuántas comparaciones quedan dentro
  de ±2 dB.
- **Conexión por WiFi en la versión de pruebas:** el `network_security_config` de debug permite HTTP en general (no
  admite rangos de IP) y la app limita `http://` a direcciones de red local o del propio equipo (`net/ServerUrl.kt`);
  `https://` sirve siempre. La versión final sigue sin HTTP. Probado desde el emulador contra `192.168.1.2:8000`
  (llega) y `8.8.8.8:8000` (rechazada). No probado con celulares reales. Cuentas y pasos: `CUENTAS_Y_CELULARES.md`.
- **Resúmenes día/semana/mes en la app (RF06/CU04):** `data/Resumen.kt` (Kotlin puro, sin Android). Solo jornadas
  cerradas. Un día = suma de la dosis de sus jornadas determinadas; semana (lunes a domingo) y mes resumen esos
  días (dosis media diaria, día máximo, días ≥ 50 % y ≥ 100 %, con rango bajo/alto). Las de datos insuficientes y las
  abiertas no suman dosis y se cuentan aparte; el día lo decide la zona horaria del teléfono. Verificado en el
  emulador con una base de jornadas **inventadas** (solo para ver la pantalla); con datos reales hoy solo hay un día.
- **Validación por modelo en el panel (RF10/CU10):** `GET /api/v1/admin/validacion` (solo administrador) lista cada
  modelo con su grupo, el perfil vigente (corrección, incertidumbre, saturación), el **error medido** frente a la
  meta `META_ERROR_DB = 2.0` y cuántos perfiles anteriores tuvo. Si el perfil no tiene error medido, devuelve `null`
  y el panel dice "Sin medición todavía": **nunca se estima**. El perfil de demostración del seed ya no trae un
  error inventado. Es una **vista**: los errores reales solo existirán cuando haya mediciones con sonómetro.
- **Probado a mano:** panel contra el servidor con datos de demostración (lista de 11 que consienten, banner,
  reporte por puesto y turno, CSV) y **de punta a punta con el emulador**: registro con código `DEMO-CHOFERES`,
  puesto chofer, turno mañana y consentimiento → jornada de 53 s medida en el emulador → llegó sola al
  servidor → apareció como 13.º trabajador que comparte (riesgo "bajo", dosis ≈ 0 porque el micrófono virtual
  no capta ruido: **es honesto, no inventado**) → "Dejar de compartir mi nombre" borró el nombre del servidor,
  la persona salió de la lista (12) y su jornada siguió contando en el grupo.
- **Lista oculta si comparten pocas personas (regla implementada):** la lista, la ficha individual y el CSV de
  trabajadores solo se muestran si **comparten al menos `min_group_size` personas** de la organización (5 por
  defecto). Mientras no se alcance, la API devuelve `lista_oculta: true` con el motivo y lista vacía, la ficha da el
  mismo 404 de siempre, el CSV trae solo la nota, y ni el reporte ni la lista dicen cuántas personas comparten.
  Si alguien retira su consentimiento y se baja del mínimo, la lista vuelve a ocultarse. 2 pruebas nuevas.
- **Límites conocidos, a declarar:**
  1. *Inferencia por resta (reducida, no eliminada):* la regla anterior evita que una o dos personas queden
     expuestas cuando casi nadie comparte, pero **no** impide el caso inverso: si comparten muchas y solo una o
     dos personas de un grupo no, restando la lista de las cifras del grupo se pueden deducir los datos de esas
     pocas personas. Cerrarlo del todo exigiría exigir también que **no compartan** al menos k personas (o ninguna)
     por grupo, o publicar solo cifras de grupo. No está hecho: decisión pendiente.
  2. Las consultas de la lista individual **no se registran en una auditoría** (solo la calibración tiene).
  3. El criterio de riesgo individual es una propuesta mía, no sale del informe ni de la norma.
  4. Sin HTTPS, sin recuperación de contraseña, sin migraciones (si cambia el modelo, borrar la base de
     pruebas: `C:\Temp\demo.db`). La alerta de 50 %/100 % se guarda en la tabla local `alerta` del
     celular (entidad Alerta del informe; base Room v3, migración automática 2 → 3, esquema 3.json exportado) y se
     muestra en el detalle de la jornada. Se envía al servidor como campo opcional `alertas` de cada jornada
     (`[{umbral: 50|100, hora}]`) solo si la persona comparte sus datos con la organización; sin compartir, el
     envío sigue siendo exactamente los 11 campos. El servidor (tabla `alerta`, una por umbral y jornada) también
     descarta las alertas de quien no comparte y las borra al retirar el consentimiento o la cuenta. El panel
     muestra `alertas_50` y `alertas_100` por trabajador (lista, ficha y CSV). Las jornadas enviadas antes de
     aceptar compartir no reenvían sus alertas.
  5. El PDF se obtiene con "Imprimir → Guardar como PDF" del navegador; no hay generación de PDF en el servidor.
  6. No probado en un celular real ni con mediciones reales: todo dato de la demostración es inventado.

### 4.1 Detalle por pieza

| Pieza | Estado |
|---|---|
| Motor de dosis NTS-002/17 + vectores compartidos | Hecho, 16 pruebas |
| Reporte agregado con anonimato mínimo | Hecho, 7 pruebas |
| API: login, calibración, registro, sincronización, reporte, auditoría | Hecho, 18 pruebas de API |
| Panel Angular: login, reporte de organización, administración | 4 pruebas unitarias. Probado a mano en navegador contra el servidor real como administrador: login, error de credenciales, token vencido, alta de grupo/modelo/perfil con auditoría, reporte con datos, alta de usuario de organización con contraseña temporal, cambio obligatorio de contraseña, vista de organización (sin selector ni enlace de administración, `/admin` redirige) y ancho de móvil 375 px sin desborde. **No probado:** lector de pantalla, navegadores distintos al integrado, ni la pantalla de administración en móvil |
| App Android (carpeta `android/`, hermana de esta) | **Incrementos 1, 3 y 4.** Captura 48 kHz (UNPROCESSED si existe, si no MIC) en servicio en primer plano, ponderación A (3 biquads), dB(A) por segundo, dosis NTS-002/17 con rango, tiempo restante, alertas 50/100 % (ver "Alertas" más abajo). **Historial local (Room):** cada jornada guarda solo un resumen (inicio, fin, LAeq, máximo, dosis con rango, TWA, estado, cobertura, segundos en bolsillo, "sin calibrar", fuente, sincronizada) con los mismos campos que acepta `POST /sync/jornadas`; se guarda cada 30 s (si la app muere se conserva lo medido y queda marcada "en curso o interrumpida") y al terminar; las de menos de 30 s no se guardan; la pantalla Historial permite borrarlo todo. **Bolsillo:** `PocketDetector` (proximidad cerca + oscuridad, histéresis en la luz, confirmación de 3 s al entrar y 2 s al salir; sin sensor de proximidad nunca afirma bolsillo y la pantalla lo dice); un tramo en bolsillo ensancha el límite superior del rango (+10 dB, PROVISIONAL) y no cambia el valor central. **Sincronización (RF07):** pantalla "Enviar al servidor", opcional: sin registro no sale nada del teléfono (el permiso de internet existe solo para esto). Registro con alias, ocupación y código de invitación opcional (`POST /trabajadores/registro`); el token queda en el almacenamiento privado de la app. Al terminar una jornada, y con "Sincronizar ahora", se envían las jornadas cerradas pendientes en lotes de 50 (`POST /sync/jornadas`, idempotente por `client_uuid`). Solo viajan los 11 campos del resumen (una prueba comprueba la lista exacta); el alias y la ocupación van una vez, en el registro. Si el servidor rechaza un lote por 422 se reintenta jornada por jornada para que una inválida no bloquee a las demás; sin red, todo queda pendiente y se reintenta. El LAeq por debajo del piso del micrófono se envía como `null` (el servidor exige ≥ 0). HTTP sin cifrar solo en la compilación de depuración y solo hacia 10.0.2.2/localhost; en producción hace falta HTTPS. 59 pruebas JVM (13 de sincronización, 10 de calibración, 6 de la serie por minuto, 9 del detector, 10 de sesión/historial/alertas, 2 del tono simulado, 8 del filtro, vectores de dosis idénticos a los del backend; error del filtro contra la curva A ≤ 0,01 dB hasta 3 kHz y 0,55 dB en 8 kHz). **Probada en emulador Android 36:** instala, pide permisos, inicia/termina la jornada, el servicio se cierra y la pantalla muestra "Menos de 30 dB(A)" con el micrófono virtual en silencio. **No probada:** nivel real con ruido (el emulador no entrega audio útil), teléfono físico, batería, segundo plano prolongado. **Borrado de los datos propios (baja voluntaria):** `DELETE /api/v1/trabajadores/yo` con el token del trabajador borra su cuenta y todas sus jornadas del servidor, sin poder deshacerse; solo se puede borrar la cuenta dueña del token (el token de un usuario web no sirve) y después ese token deja de funcionar (la persona puede volver a registrarse y empieza de cero). No deja registro de auditoría con datos de la persona (la auditoría RF08 es de calibración). En la app, "Borrar mis datos del servidor" pide confirmación y no permite hacerlo en plena jornada; si falla (sin red, servidor caído) no cambia nada y se puede reintentar; si el servidor ya no conocía la cuenta (token inválido) lo trata como hecho. El historial del teléfono se conserva y esas jornadas quedan marcadas "Solo en este teléfono" y no se reenvían nunca solas. "Dejar de enviar" sigue existiendo y solo olvida la cuenta en el teléfono (el diálogo lo advierte). Una baja puede dejar a un grupo por debajo de k: el reporte pasa a suprimido (hay prueba). **Límites:** las copias de seguridad de la base, cuando existan, no las alcanza este endpoint; en un teléfono sin la app no hay cómo pedir el borrado todavía. Pruebas: 5 nuevas en backend y 3 en la app al momento de implementarlo (ahora 56 en backend y 53 en la app). Probado en el emulador contra el servidor local (datos simulados): con el servidor caído el borrado falló sin cambiar nada y la cuenta siguió activa; con el servidor arriba borró la cuenta y su jornada, dejó intactas a las otras 4 personas, el reporte de la organización pasó de publicado (5 personas) a suprimido (4 < 5), la app volvió al formulario de registro y el historial quedó con "Solo en este teléfono". No probado: borrar con una cuenta con cientos de jornadas ni contra un servidor remoto. **Probado de punta a punta:** emulador → servidor local (FastAPI, SQLite temporal): registro con el código de invitación de una organización de prueba, jornada de 42 s que llegó sola al terminar (fila en el servidor con rango, bolsillo y `sin_calibrar`) y el historial pasó a "Enviada al servidor". **No probado:** reintento tras un corte real de red (solo con pruebas unitarias), HTTPS, un servidor remoto, ni el envío con la app cerrada por el sistema justo al terminar. **Probado en el panel web (datos simulados, no son mediciones):** con una organización de prueba, 9 personas simuladas (4 choferes y 5 mecánicos, con jornadas de dosis variadas, algunas con datos insuficientes) más la app del emulador como 5.ª chofer, el reporte mostró 10 trabajadores y 19 jornadas, y el desglose por ocupación solo con grupos de 5 ("chofer" 5 personas / 10 jornadas; "mecánico" 5 / 9); sin alias en ningún lado. Con solo 2 mecánicos el panel **no** publicó el desglose (restarlo del total habría identificado a esas dos personas): es la regla de anonimato funcionando. Pendiente: con la app en un teléfono real y calibrada, las cifras serían mediciones; hoy todas son "sin calibrar". **Alertas (RF05):** al cruzar el 50 % y el 100 % de la dosis diaria (valor central, una vez cada una por jornada) el servicio en primer plano, no la pantalla, dispara una vibración (patrón corto para el 50 %, largo para el 100 %, con uso ALARM) y una notificación de alta importancia (canales propios "mitad" y "límite", visibles con la pantalla bloqueada) con sonido corto de notificación; así funciona con la pantalla apagada y el teléfono en el bolsillo. Si la persona niega el permiso de notificaciones, la medición sigue y la app reproduce el tono y vibra por su cuenta (sin texto en la barra). Si un bloque cruza ambos umbrales a la vez, se avisa solo del 100 %. La pantalla principal muestra el aviso como estado ("Llegaste al X %") y sigue visible si se abre después. No se salta "No molestar": eso lo decide la persona. El texto dice que es una estimación. Para probarlo sin ruido real, la compilación de depuración tiene una fuente SIMULADA (pulsación larga en "Iniciar jornada" = tono de 112 dB(A), 50 % a los ~28 s y 100 % a los ~56 s); esa jornada no se guarda ni se envía y la opción no existe en la versión final. **Probado en emulador Android 36 (pantalla apagada):** ambas notificaciones aparecen con importancia alta, con una vibración por umbral (patrón correcto y a los ~28 s de distancia), y la pantalla muestra el aviso al encenderse; con las notificaciones denegadas no se publica nada y suena y vibra igual. Eso reveló dos fallos que se corrigieron: el tono de alarma del sistema se repetía sin fin (ahora se usa el tono corto de notificación) y negar el permiso de notificaciones impedía iniciar la medición. **No probado:** volumen y vibración reales en un teléfono físico (intensidad, ruido de fábrica que tape el aviso, ahorro de batería de cada fabricante), "No molestar", ni que se escuche con el teléfono en un bolsillo. Las alertas usan la dosis central sin calibrar: con un teléfono sin calibrar el 50 % puede llegar antes o después del real. **Calibración (RF02):** pantalla "Enviar al servidor", sección "Calibración del micrófono": muestra marca y modelo tal como los informa Android, el perfil aplicado (o "sin perfil, ±6 dB supuestos") y un botón "Buscar calibración de este teléfono" (`GET /api/v1/calibracion/perfil`, solo viajan marca y modelo; sin cuenta ni token). Con cuenta, además se actualiza sola como mucho una vez al día al abrir la app. El perfil se guarda en almacenamiento privado, se valida (la app descarta valores fuera de los límites del servidor) y se aplica al empezar la jornada siguiente: corrige el nivel con `offset_db`, usa la `uncertainty_db` del perfil para el rango y su `saturation_db`; la pantalla dice "Calibrado para este modelo (±X dB)" en vez de "Sin calibrar". Si el servidor retira el perfil (modelo sin grupo), se deja de aplicar; si no hay conexión, se conserva el guardado. El Historial muestra el LAeq con un decimal para poder compararlo con un sonómetro. **Cálculo del perfil a partir de mediciones:** `backend/app/domain/calibration_fit.py` (10 pruebas) y `docs/03-protocolo-calibracion.md`: procedimiento con sonómetro, criterios propuestos y límites. **Probado en emulador contra el servidor local (datos SINTÉTICOS, no son mediciones):** sin perfil, la búsqueda dice "El servidor no tiene un perfil" y envía solo marca y modelo; tras cargar un perfil (offset +4,5, ±2,04, satura a 105) calculado con la herramienta, la búsqueda lo descarga, la pantalla lo muestra, y una jornada simulada de 112 dB(A) mide 116 dB(A) con "Calibrado para este modelo (±2.0 dB)"; un perfil nuevo reemplazó al anterior. **No probado:** ningún perfil real (no hay mediciones con sonómetro todavía), el refresco diario automático, un modelo real de teléfono, ni que `Build.MODEL` coincida con lo registrado en el panel en equipos reales. **Detalle de jornada (RF06):** al tocar una jornada del Historial se abre su detalle: dosis con rango, duración, LAeq, máximo, TWA, tiempo en bolsillo, calibrada o no, estado de envío, un gráfico de barras del nivel por minuto con la línea del criterio (85 dB(A)) y otro de la dosis acumulada con las líneas del 50 % y 100 %, el minuto más ruidoso y cuánto tiempo hubo con nivel por minuto de 85 dB(A) o más. Los minutos con más de la mitad en bolsillo se dibujan más claros y se explica por qué. Los gráficos están dibujados a mano (sin librería). **Datos:** el servicio guarda una fila por minuto (LAeq de energía, máximo, segundos en bolsillo, dosis acumulada) en la tabla local `punto` (base v2, migración automática desde v1; el esquema 2.json está exportado); en cada guardado de 30 s solo reescribe desde el último minuto, así que una jornada de 8 h son ~480 filas. Esa serie **se queda en el teléfono**: la sincronización sigue enviando solo los 11 campos del resumen, y "Borrar historial" la borra. Las jornadas guardadas antes de esta versión (o interrumpidas en el primer minuto) muestran el resumen con un aviso de que no tienen detalle. **Probado en emulador Android 36:** una jornada real de 99 s dejó 2 puntos (60 s y 39 s) con dosis acumulada y el detalle los dibujó; con una jornada SINTÉTICA de 4 h (240 minutos, tramos fuertes, un tramo en bolsillo) los dos gráficos se ven bien, con las líneas, los colores por cercanía al criterio y las etiquetas de tiempo; "Borrar historial" dejó las dos tablas vacías. **No probado:** la migración con datos reales de la versión anterior (Room la genera y comprueba contra los esquemas 1 y 2 al compilar, pero no se probó una actualización real), jornadas de 8 horas reales, pantallas pequeñas o con letra grande, modo oscuro, ni lectores de pantalla (cada gráfico lleva una descripción de texto, sin revisar con TalkBack). El último minuto, si es parcial, se dibuja del mismo ancho que los completos. **Probado en el emulador con sensores virtuales:** el bolsillo entra y sale, el historial muestra las jornadas y los segundos en bolsillo, y una jornada interrumpida se conserva. **No probado:** los umbrales de luz/proximidad en teléfonos reales (ropa, tipos de bolsillo, sensores no binarios), cuánta atenuación produce la tela (el +10 dB es una hipótesis), ni el historial con cientos de jornadas. **Falta:** hacer las mediciones reales de calibración (el mecanismo está, los perfiles no), corrección por banda, registrar en cada jornada qué perfil se aplicó, y el borrado de los datos del servidor desde un panel de organización o por pedido de la persona sin la app (solo existe el borrado por la propia persona desde su teléfono). `NOMINAL_FULL_SCALE_SPL_DB = 120` es PROVISIONAL: sin calibrar, el nivel absoluto no es válido |

### Cómo compilar y probar la app

```bash
cd android
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"   # o el JBR de tu Android Studio
DOSE_VECTORS_PATH=<ruta a shared/test-vectors/dose_vectors.json> ./gradlew testDebugUnitTest assembleDebug
```

- La prueba de vectores busca `shared/test-vectors/` hacia arriba desde `android/`; la variable
  `DOSE_VECTORS_PATH` sirve si la carpeta del proyecto está en otro sitio.
- El proyecto está en OneDrive, que bloquea archivos de `build/` y rompe Gradle: `android/build.gradle.kts`
  manda la salida a `%LOCALAPPDATA%\DosisRuido-build`. El APK queda en `...\app\outputs\apk\debug\`.
- Room usa KSP (`ksp` 2.3.13, Room 2.8.5); el esquema se exporta a `android/app/schemas/`. Si cambia la
  tabla hay que subir `version` y escribir la migración: los datos del trabajador no se borran solos.
- **Migración probada de verdad (v1 → v2, tabla `punto`).** No basta con que compile: se reprodujo el caso de
  una persona que actualiza la app con jornadas ya guardadas. Procedimiento, repetible para futuras versiones:
  1. `python tools/make_schema_db.py app/schemas/com.arely.dosisruido.data.AppDatabase/1.json v1.db --con-datos`
     crea una base SQLite como la dejaría la versión 1 (a partir del esquema exportado por Room), con una
     jornada cerrada y enviada y otra abierta.
  2. En el emulador: instalar el APK nuevo, conceder permisos, crear `databases/` con
     `adb shell run-as com.arely.dosisruido mkdir -p databases`, copiar `v1.db` a `/data/local/tmp` y de ahí a
     `databases/dosis-ruido.db` con `run-as ... sh -c 'cat ... > ...'`, y abrir la app.
  3. Resultado (emulador API 36): la app abrió sin errores; el historial mostró las dos jornadas antiguas con
     sus cifras; el detalle de la antigua muestra el aviso «no tiene detalle por minuto» (no falla); al terminar
     una jornada nueva se guardó su punto por minuto. Al extraer la base: `user_version` = 2, identity hash
     igual al de `2.json`, existen `punto` e `index_punto_clientUuid`, las filas de la v1 intactas, y la
     jornada que quedó abierta en la v1 pasó a cerrada (`cerrarAbiertas`) sin perder sus datos.
  *Límite:* es una base sintética de 2 filas, no una con meses de uso real; y solo se probó 1 → 2.
- Servidor local para la app: desde `backend/`, con `DATABASE_URL` apuntando a un SQLite fuera de OneDrive
  (ruta estilo Windows, p. ej. `sqlite:///C:/Temp/dev.db`), crear el administrador con `python -m app.seed` y
  arrancar `python -m uvicorn app.main:app --host 0.0.0.0 --port 8000`. El emulador lo ve en
  `http://10.0.2.2:8000` (ya es el valor por defecto de la compilación de depuración). El código de
  invitación sale de `POST /admin/organizaciones`.
- El emulador vuelve a su estado original cada vez que arranca (se pierde la app y sus datos): hay que
  reinstalar y volver a conceder permisos.
- Sensores en el emulador: `adb emu sensor set proximity 0` (cerca) y `adb emu sensor set light 0`
  (oscuro); la sintaxis es con espacio, no con dos puntos (con `proximity:0` no pasa nada).
- Emulador: no usar `-no-audio` (desactiva el micrófono). Si el primer inicio falla con
  `validateUidPackagePair: uid not found`, es la caché de uid tras instalar: reiniciar el emulador.
  Conceder permisos con `adb shell pm grant com.arely.dosisruido android.permission.RECORD_AUDIO`.
- Probar alertas sin ruido: en la compilación de depuración, pulsación larga en "Iniciar jornada" mide un
  tono simulado de 112 dB(A). El servicio no está exportado, así que no se puede iniciar con `adb`; hay
  que pulsar en la pantalla. Para ver los avisos: `adb shell dumpsys notification --noredact` (canales
  `alerta_mitad` / `alerta_limite`) y `adb shell dumpsys vibrator_manager` (vibraciones recientes). En
  Git Bash anteponer `MSYS_NO_PATHCONV=1` a los comandos con rutas como `/sdcard`.

## 5. Plan de incrementos (el 5 del informe se adelanta y se parte)

| # | Contenido | Hecho cuando |
|---|---|---|
| 0 | Dosis, agregación, API y panel base (esta entrega) | pruebas en verde |
| 1 | App: captura, ponderación A, dB(A) en pantalla | Tono de prueba medido por la app coincide con el esperado |
| 2 | Medición con sonómetro y 7–10 teléfonos; primeros perfiles; **cargar resultados en el panel** | Error por modelo en el panel. *Estado: herramienta, protocolo y descarga en la app hechos (`docs/03-protocolo-calibracion.md`); faltan las mediciones con sonómetro* |
| 3 | App: dosis, alertas 50/100 %, historial local | Dosis app = vectores compartidos. *Estado: hecho; las alertas con vibración y sonido están probadas solo en emulador con tono simulado, falta el teléfono real y la calibración* |
| 4 | App: bolsillo; **sincronización con el servidor** | Jornada de la app aparece en el reporte de una organización de prueba. *Estado: hecho y verificado — una jornada enviada por la app desde el emulador aparece en el reporte web de una organización de prueba, dentro del grupo "chofer" (5 personas: 4 simuladas + la app)* |
| 5 | Panel: lista de trabajadores con riesgo, puesto y turno, reporte CSV/impresión, gestión de usuarios de organización | Sindicato piloto ve su reporte. *Estado: hecho con datos de demostración (sección 4.0); faltan tendencias por semana/mes del panel y piloto real* |
| 6 | Historial, reportes del trabajador y piloto con choferes | Informe del piloto. *Estado: historial y resúmenes día/semana/mes hechos; falta probarlos en celular real y el piloto* |

## 6. Pendientes y supuestos a confirmar

- **Código de invitación y anonimato (k = 5)** son propuestas mías, no vienen del informe: confirmarlas
  con la docente y, idealmente, con el dirigente sindical (Anexo B).
- **Corrección por banda de frecuencia** (tabla 9 del informe): hoy el perfil tiene un desfase en dB(A) más
  `bandas` opcional guardado, pero el motor de dosis solo usa el desfase. Definir en el incremento 2 si
  la corrección por banda se aplica antes de la ponderación A en la app.
- **Valores provisionales** del motor (incertidumbre ±6 dB, saturación 100 dB, atenuación de bolsillo
  hasta 10 dB) no son resultados: deben salir de las mediciones del protocolo (Anexo D).
- **Base de datos en la nube**: en desarrollo se usa SQLite; para producción PostgreSQL y migraciones.
- **Login del trabajador en la app**: el informe no lo define; se usó alias + token.
- **Alcance legal**: herramienta de prevención; no certifica cumplimiento ni diagnostica.
- **Límites conocidos del anonimato:** (1) comparar dos reportes con rangos de fechas casi iguales puede aislar
  las jornadas de pocas personas; hace falta fijar períodos mínimos (p. ej. semanal). (2) Los usuarios de organización
  se crean desde el panel con contraseña temporal (se muestra una vez y debe cambiarse al ingresar); falta
  recuperación de contraseña y poder desactivar/eliminar usuarios.
- **Sin migraciones**: las tablas se crean con `create_all`; si cambia el modelo (p. ej. la columna
  `debe_cambiar_password`), borra `dev.db`. Para producción hay que pasar a Alembic y PostgreSQL.
