# Explicación del proyecto (en palabras simples)

Este archivo explica todo el proyecto para que puedas entenderlo y defenderlo ante la docente. No hace falta
saber programar para leerlo. Donde digo **"decisión mía"**, es algo que yo (Claude) elegí mientras armaba el
proyecto y que tú debes conocer y poder justificar. Donde digo **"provisional"**, es un número que es una
hipótesis y todavía no se comprobó con mediciones.

Si algo de aquí no coincide con lo que ves en el código, confía en el código y avísame.

---

## 0. La idea en un minuto

Un trabajador con ruido (por ejemplo un chofer) pone el celular en el bolsillo o en el tablero. La app escucha
el micrófono, calcula **cuánto ruido acumula durante la jornada** y le avisa cuando llega a la **mitad (50 %)**
y al **límite (100 %)** de lo permitido por la norma boliviana NTS-002/17.

Ese "cuánto ruido acumula" se llama **dosis**:

- 100 % de dosis = ya recibiste todo el ruido que la norma permite en un día.
- La norma dice: 85 dB(A) durante 8 horas es el 100 %. Si el ruido sube **3 dB**, el tiempo permitido se
  **reduce a la mitad**. Entonces: 88 dB(A) → 4 horas; 91 dB(A) → 2 horas; 82 dB(A) → 16 horas.

Un celular **no es un sonómetro certificado**. Por eso la app nunca dice "tu dosis es exactamente 63 %": dice
"aprox. 63 %, **rango** entre 40 % y 95 %", y avisa cuando algo es dudoso. Esa honestidad es parte del
aporte del proyecto.

El sistema tiene **tres partes**:

| Parte | Qué es | Para quién |
|---|---|---|
| **App Android** | Mide, calcula la dosis, avisa y guarda el historial | El trabajador |
| **Servidor** | Guarda resúmenes, los perfiles de calibración y calcula reportes de grupo | Nadie lo ve directamente; lo usan la app y la web |
| **Panel web** | Páginas para el administrador (calibración) y para sindicatos/empresas (reporte de grupo anónimo, lista de trabajadores que aceptaron compartir, riesgo por persona, puesto y turno, reporte descargable) | Administrador y organizaciones |

> **Guía para presentar:** el paso a paso para mostrárselo a la docente está en
> `docs/04-guia-demostracion.md`. Las secciones 6.6 y 7 de este archivo resumen lo mismo.
> **Guion del video** (con celular real, qué es real y qué no): `docs/05-guion-video.md`.

---

## 1. Qué existe hoy y qué falta (comparado con el informe)

### 1.1 Las tres partes

| Parte | Carpeta | Estado |
|---|---|---|
| App Android (Kotlin) | `android/` | Funciona y está probada en **emulador**. **No** probada en un celular real. |
| Servidor (Python, FastAPI) | `hipoacusia-ruido/backend/` | Funciona; 95 pruebas automáticas pasan. |
| Panel web (Angular) | `hipoacusia-ruido/web/` | Funciona; probado a mano en un navegador contra el servidor real y de punta a punta con el emulador. |
| Vectores de prueba compartidos | `hipoacusia-ruido/shared/` | Los usan el servidor y la app para comprobar que calculan lo mismo. |
| Documentos | `hipoacusia-ruido/docs/` | Arquitectura, cambios al informe, protocolo de calibración. |

### 1.2 Requerimientos del informe, uno por uno

(RF = qué debe hacer; RNF = qué calidad debe tener. Son los de las Tablas 6 y 7 de tu informe.)

| Código | Dice el informe | Estado hoy |
|---|---|---|
| RF01 | Medir el nivel con ponderación A, cada segundo, sin guardar audio | **Hecho.** Probado con el micrófono virtual del emulador y con un tono simulado. Falta probar con ruido real en un celular. |
| RF02 | Corregir según el modelo del teléfono (perfil por grupo de micrófono) | **El mecanismo está hecho** (la app descarga el perfil y lo aplica). **Faltan los perfiles reales**: nadie ha medido con sonómetro todavía. Hoy todo sale "sin calibrar". |
| RF03 | Calcular LAeq, dosis y tiempo restante | **Hecho.** Coincide con los vectores de prueba compartidos con el servidor. |
| RF04 | Detectar bolsillo y marcar/corregir | **Hecho, con valores provisionales.** Funciona en emulador con sensores virtuales. No se probó en bolsillos reales. |
| RF05 | Alertas al 50 % y 100 % con vibración, sonido y notificación | **Hecho.** Probado en emulador. Falta probar volumen y vibración en un celular real. |
| RF06 | Historial y reportes diarios, semanales y mensuales | **Hecho.** Historial y detalle de cada jornada con gráficos por minuto, y resúmenes por **día, semana y mes** (la app los calcula en el teléfono). Falta probarlo con semanas de datos reales: hoy solo hay jornadas de un día. |
| RF07 | Sincronizar con el servidor (HTTPS, reintentos) | **Parcial.** Funciona de punta a punta (emulador → servidor local) con reintentos. **Falta HTTPS** (hoy solo HTTP, y solo en la versión de depuración hacia la propia PC). |
| RF08 | Panel de calibración con registro de cambios | **Hecho.** Grupos, modelos, perfiles y registro de auditoría (fecha y autor). Además, el **panel de organizaciones**: inicio de sesión, lista de trabajadores que aceptaron compartir, riesgo por trabajador, puesto y turno, y reporte descargable (CSV) o imprimible (PDF desde el navegador). Con **datos de demostración**, no reales. |
| RNF01 | Error de ±2 dB(A) en modelos calibrados | **NO verificado.** Es la meta principal del informe y depende de las mediciones con sonómetro, que faltan. |
| RNF02 | No grabar ni enviar audio | **Cumplido por diseño** (el audio se procesa y se descarta; solo viajan números). |
| RNF03 | Batería para 8 horas | **No probado.** |
| RNF04 | Funcionar sin internet | **Cumplido** (todo se guarda local; se envía después). |
| RNF05 | Interfaz simple en español | Está en español y es simple; **no** se probó con trabajadores reales, ni letra grande, ni lector de pantalla. |
| RNF06 | Android 8 o superior | **Cumplido** en la configuración (minSdk 26 = Android 8). |
| RNF07 | HTTPS y panel con autenticación | Autenticación **hecha**; HTTPS **pendiente**. |

### 1.3 Los objetivos específicos del informe

| Objetivo | Estado |
|---|---|
| 1. Recolectar información (choferes, soluciones existentes) | Es trabajo del informe; no depende del código. |
| 2. Medir 7–10 modelos de teléfono contra un sonómetro | **Falta.** Dejé la herramienta y el protocolo listos (`docs/03-protocolo-calibracion.md`), pero las mediciones las tienes que hacer tú. |
| 3. Agrupar modelos y crear un perfil por grupo | **Falta lo experimental.** El panel ya permite crear grupos y cargar perfiles; hay una herramienta que calcula el perfil desde un archivo de mediciones. |
| 4. Calcular LAeq y dosis según NTS-002/17 | **Hecho.** |
| 5. Detección de bolsillo | **Hecho** (valores provisionales). |
| 6. Alertas, historial y reportes del trabajador | **Hechos** (alertas, historial, resúmenes día/semana/mes). Falta probarlos en celular real y con datos de varias semanas. |
| 7. Validar con modelos no usados en la calibración (±2 dB(A)) | **Falta** (depende del 2 y 3). |
| 8. Piloto con choferes (secundario) | **Falta.** |

### 1.4 Lo que se agregó respecto al informe

- **La plataforma web para sindicatos y empresas ya es parte del sistema** (en tu informe decía "a futuro").
  El mapa de exposición sí sigue siendo futuro.
- Una copia del informe con **control de cambios de Word** (autor "Claude") para que aceptes o rechaces cada
  cambio: `Informe_Proyecto_Integrador_II_-_Arely_Zambrana_Hipoacusia_con_cambios.docx` (el original no se tocó).
  Todavía falta que **actualices el índice a mano**.
- Cosas que el informe no tenía: gráficos por minuto de cada jornada, borrado de datos del servidor, alertas
  también con la pantalla apagada, herramienta para calcular perfiles de calibración.

### 1.5 Lo que falta hacer (en orden de importancia para el informe)

1. **Mediciones reales con sonómetro** en 7–10 teléfonos (sin esto no hay RNF01 ni objetivos 2, 3 y 7).
2. **Probar la app en un celular real** (nivel con ruido de verdad, batería de 8 horas, vibración).
3. (Hecho) Resúmenes por día, semana y mes en el historial de la app; la tabla de validación por modelo del panel
   existe pero está vacía de resultados hasta que haya mediciones con sonómetro.
4. HTTPS para el servidor (RF07 / RNF07 completos).
5. Panel: tendencias por semana/mes, PDF generado por el servidor (hoy se imprime desde el navegador), desactivar usuarios, recuperar contraseña, registro de quién consulta fichas individuales.
6. Piloto con choferes.
7. Pasar de SQLite a PostgreSQL y usar migraciones reales (Alembic) en el servidor.

---

## 2. Cómo funciona por dentro (paso a paso)

Este es el camino del sonido, desde el micrófono hasta el número en pantalla. Coincide con el "flujo de
procesamiento" de tu informe (sección 5.2.2).

```
Micrófono ─► bloques de 1 s ─► filtro A ─► nivel del bloque ─► + ajuste del teléfono ─► ¿bolsillo?
   ─► suma a la dosis ─► ¿llegó a 50 % / 100 %? ─► pantalla / alerta ─► guardar ─► enviar (opcional)
```

### Paso 1. Captura (`capture/AudioCapture.kt`)
- Se pide al sistema el micrófono a **48 000 muestras por segundo**, un canal, 16 bits.
- Se prefiere la fuente **UNPROCESSED** (sin "mejoras" del teléfono como el control automático de volumen),
  porque esas mejoras falsean la medición. Si el teléfono no la ofrece, se usa la fuente normal (MIC).
- Se lee en trozos de 100 ms. **El audio no se guarda ni se envía**: cada trozo pasa a la cuenta y se descarta.
- Corre dentro de un **servicio en primer plano** (`MeasurementService`): Android solo deja usar el
  micrófono en segundo plano si hay una notificación visible. Por eso al medir aparece una notificación fija.

### Paso 2. Ponderación A (`dsp/AWeightingFilter.kt`)
- El oído humano no oye igual todas las frecuencias (oye poco los graves). La **ponderación A** es la curva
  estándar que imita eso. Se aplica con un filtro digital hecho de **3 piezas** (biquads) que reproducen la
  curva de la norma IEC 61672-1.
- Se comprobó contra la curva teórica: error de 0,01 dB hasta 3 kHz y 0,55 dB a 8 kHz.

### Paso 3. Nivel de cada bloque de 1 segundo (`dsp/LevelMeter.kt`)
- Por cada segundo se calcula la **energía promedio** de la señal ya filtrada y se pasa a decibeles
  respecto al máximo que puede registrar el micrófono (**dBFS**, "full scale").
- También se guarda el pico y si alguna muestra tocó el tope (audio **saturado**).

### Paso 4. De dBFS a dB(A) reales (`domain/MeasurementSession.kt`)
- dBFS no es ruido real. Para convertir hay que saber a qué nivel real corresponde "el máximo del micrófono".
  Cada teléfono es distinto. **Decisión mía, provisional:** se supone que 0 dBFS = **120 dB** en todos los
  teléfonos (`NOMINAL_FULL_SCALE_SPL_DB = 120`). Eso es falso en la práctica, y por eso hay calibración.
- Ejemplo: un bloque de −35 dBFS → −35 + 120 = **85 dB(A)**.

### Paso 5. Corrección por perfil (calibración)
- Si el servidor tiene un **perfil** para tu modelo, la app suma su **corrección** (por ejemplo +4,5 dB) y usa
  su **incertidumbre** (por ejemplo ±2 dB) y su **nivel de saturación**.
- Si no hay perfil: corrección 0, incertidumbre **±6 dB (provisional)**, y la pantalla dice "Sin calibrar".
- El perfil se fija al empezar la jornada; no cambia a la mitad.

### Paso 6. Bolsillo (`domain/PocketDetector.kt`, `sensors/PocketSensors.kt`)
- Dentro de un bolsillo la tela **atenúa** el sonido: el nivel real es **mayor o igual** que el medido.
- Se considera "en bolsillo" si el sensor de **proximidad** dice "cerca" **y** el sensor de **luz** dice
  "oscuro". Cada señal sola engaña (una mano tapando; el celular boca abajo en una mesa).
- Para no parpadear: hay que cumplirlo **3 segundos** para entrar y dejar de cumplirlo **2 segundos** para salir.
- Si el teléfono **no tiene sensor de proximidad**, la app nunca afirma "bolsillo" y lo dice en pantalla.
- Un bloque en bolsillo **no sube el valor central**; solo **ensancha hacia arriba el rango** (hasta +10 dB,
  provisional), porque no sabemos cuánto atenuó la tela.

### Paso 7. Dosis (`domain/Dose.kt`)
- Para cada segundo, se calcula cuánto tiempo permite la norma a ese nivel:
  **T = 8 horas ÷ 2^((nivel − 85) ÷ 3)**.
- La dosis de ese segundo es `(1 segundo) ÷ T`, y se **suman** todos los segundos de la jornada.
- Se hace **tres veces**: con el nivel **bajo** (nivel − incertidumbre), el **central** y el **alto**
  (nivel + incertidumbre, más lo extra de bolsillo o saturación). Así sale el **rango**: bajo / central / alto.
- **Ejemplo con números:** 4 horas seguidas a 88 dB(A). T(88) = 8 ÷ 2^1 = 4 h → dosis = 4 ÷ 4 = **100 %**.
- **Tiempo restante a este nivel** = lo que falta para el 100 % si el nivel se mantuviera como ahora.
- **TWA** (nivel equivalente a 8 horas) se obtiene de la dosis: 85 + 10 × log(dosis ÷ 100) (aprox., con el
  factor de 3 dB).
- **Estado:** si se midió menos del **80 %** del tiempo esperado, el resultado es "**datos insuficientes**" en
  lugar de un número engañoso.

### Paso 8. Avisos (`domain/Dose.kt` → `AlertTracker`, `service/AlertNotifier.kt`)
- Se mira la **dosis central**. La primera vez que llega a **50 %** y la primera vez que llega a **100 %**
  en la jornada, se dispara un aviso (**uno por umbral y por jornada**).
- El aviso lo da el **servicio**, no la pantalla, así que funciona con la pantalla apagada y el celular en el
  bolsillo y aunque esté en silencio o en vibración: **alarma** (sonido por el canal de alarma de Android + vibración
  fuerte y repetida) + **notificación** de alta importancia arriba de la pantalla, con su recomendación y el botón
  **Entendido**. La pantalla se enciende. Al **50 %** la alarma dura unos 5 s y se calla sola; al **100 %** sigue
  hasta que la persona toca **Entendido** (en la notificación o en la app), con un máximo de 30 s.
- El volumen de **alarma** se sube al máximo solo mientras suena y se devuelve al valor que tenía (si la app muriera
  con la alarma sonando, se devuelve al abrirla otra vez).
- **La medición no cuenta la alarma:** mientras suena, y 1,5 s después por el eco, esos segundos se **descartan**
  (no suman a la dosis, ni al nivel, ni al detalle por minuto; la pantalla dice "medición en pausa"). El micrófono sigue
  abierto, pero el bloque de 1 s que se cruza con la alarma no entra a la cuenta (`alarm/AlarmGate.kt`).
- Si la persona niega el permiso de notificaciones, la medición sigue y la alarma suena igual; se silencia con el
  botón **Entendido** de la pantalla principal.
- Si un solo bloque cruza 50 % y 100 % a la vez, se avisa solo del 100 %.

### Paso 9. Guardado (`data/`, Room)
- **Cada 30 segundos** (y al terminar) se guarda un **resumen de la jornada** en la base del teléfono
  (inicio, fin, LAeq, máximo, dosis con rango, TWA, estado, cobertura, segundos en bolsillo, si está sin
  calibrar, fuente del micrófono, si ya se envió). Si la app se cierra de golpe, lo medido no se pierde.
- Jornadas de **menos de 30 segundos** no se guardan (para que tocar "iniciar" y "terminar" de prueba no
  ensucie el historial).
- Además, **una fila por minuto** (tabla `punto`): nivel, máximo, segundos en bolsillo y dosis acumulada.
  Sirve para los gráficos del detalle. **Esa serie nunca sale del teléfono.**

### Paso 10. Envío al servidor (opcional) (`net/`)
- Solo si la persona se **registró**. Al terminar la jornada (o con "Sincronizar ahora") se envían las
  jornadas pendientes en lotes de 50.
- Viajan **solo 11 campos de resumen** (no el audio, no la serie por minuto). Una prueba automática comprueba
  la lista exacta.
- Cada jornada lleva un **identificador único** (`client_uuid`): si el envío se repite, el servidor no duplica.
- Si no hay red, queda pendiente y se reintenta.

### Paso 11. Reportes de grupo en el servidor (`backend/app/domain/aggregate.py`)
- La organización ve **estadísticas de grupo, nunca de personas**: cuántas personas, cuántas jornadas, dosis
  mediana, cuántas jornadas superan el límite, cuántas **posiblemente** lo superan, cuántas no, y cuántas
  pasan del 50 %.
- Reglas de anonimato:
  - Un grupo con **menos de 5 personas no se publica** (el mínimo es configurable, entre 3 y 50).
  - Una jornada cuenta como "supera el límite" solo si **incluso su cota baja** lo supera; si solo la cota
    alta lo supera, es "posible".
  - Las jornadas con datos insuficientes se informan aparte y no entran en las cifras.
  - El desglose por ocupación junta los grupos chicos en "otras ocupaciones" para que **restando** al total no
    se pueda descubrir a un grupo oculto (esto se detectó probando el panel).
  - Nunca se muestra alias, id ni la dosis de una persona.

### Paso 12. Calibración (descarga)
- La app pregunta al servidor: "¿tienes un perfil para **marca + modelo**?". **Solo viajan esos dos datos**
  (ni cuenta, ni token).
- Si hay, lo guarda en el almacenamiento privado, **lo valida** (descarta valores absurdos) y lo usa desde la
  próxima jornada. Si el servidor lo retira, la app deja de aplicarlo.

---

## 3. Qué hace cada pantalla y cada botón

### 3.1 App Android

**Pantalla principal** (`MainActivity`)

| Elemento | Qué hace |
|---|---|
| **Nivel ahora** | Nivel de sonido del último segundo, en dB(A), ya corregido por el perfil si lo hay. Si es menor a 30 dB(A) dice "Menos de 30 dB(A)" porque debajo de eso el micrófono solo capta su propio ruido. |
| **Dosis de la jornada** | Porcentaje acumulado (valor central). |
| **Rango estimado** | "Rango estimado: X % a Y %" (bajo a alto). |
| **Tiempo restante a este nivel** | Horas y minutos hasta el 100 % si el nivel no cambia; "Más de 24 h" o "Límite diario alcanzado" según el caso. |
| **Aviso en rojo** | "Llegaste al 50 % / 100 % de tu dosis diaria". Se ve aunque abras la app a mitad de jornada. |
| **Línea de estado** | Muestra: "Listo para medir", la fuente del micrófono, "Sin calibrar: la cifra es aproximada" o "Calibrado para este modelo (±X dB)", "En el bolsillo: el nivel real puede ser mayor", "Este teléfono no detecta el bolsillo", "Audio saturado", "Datos insuficientes". |
| **Iniciar jornada / Terminar jornada** | Es un solo botón que cambia. Al iniciar pide permiso de micrófono (y de notificaciones) y arranca el servicio. Al terminar guarda la jornada y la envía si hay cuenta. |
| **Pulsación larga en "Iniciar jornada"** | **Solo en la versión de depuración:** mide un tono simulado de 112 dB(A) para probar alertas sin ruido real. Esa jornada no se guarda ni se envía. No existe en la versión final. |
| **Historial** | Abre la lista de jornadas. |
| **Enviar al servidor** | Abre la pantalla de cuenta y calibración. |
| **Texto legal (abajo)** | "Herramienta de prevención: es una estimación…, no una medición certificada ni una prueba de cumplimiento legal." |

**Historial** (`HistoryActivity`)

| Elemento | Qué hace |
|---|---|
| **Lista / Día / Semana / Mes** | Interruptor de cuatro botones arriba. *Día*: suma de todas las jornadas cerradas de ese día. *Semana* (lunes a domingo) y *Mes*: resumen de esos días (dosis media diaria, día más alto, días ≥ 50 % y ≥ 100 %). Las jornadas con datos insuficientes y las abiertas no suman dosis; se cuentan aparte. Solo usa lo que está en el teléfono, sin internet. |
| Lista de jornadas | Cada una muestra fecha, dosis con rango, duración, LAeq (con un decimal), máximo, TWA, tiempo en bolsillo y si fue enviada ("Enviada al servidor", "Sin enviar al servidor" o "Solo en este teléfono"). Una jornada interrumpida aparece como "en curso o interrumpida". |
| Tocar una jornada | Abre el **detalle**. |
| **Borrar historial** | Pide confirmación y borra todas las jornadas **y** su detalle por minuto del teléfono. No se puede deshacer. No borra lo que ya está en el servidor. |

**Detalle de jornada** (`DetailActivity`)

- Dosis final y rango, duración, LAeq, máximo, TWA (solo si es creíble), tiempo en bolsillo, si estaba calibrada,
  estado de envío.
- **Gráfico 1: nivel por minuto**, con la línea del criterio (85 dB(A)). Las barras claras son minutos con más
  de la mitad del tiempo en bolsillo (el nivel real pudo ser mayor).
- **Gráfico 2: dosis acumulada**, con las líneas del 50 % y 100 %.
- "Minuto más ruidoso" y "tiempo con nivel de 85 dB(A) o más".
- Los gráficos están **dibujados a mano** (sin librería) y tienen descripción de texto para lectores de pantalla.
- Las jornadas antiguas (anteriores a esta función) muestran el resumen y un aviso de que no tienen detalle por minuto.

**Enviar al servidor / Cuenta** (`AccountActivity`)

| Elemento | Qué hace |
|---|---|
| Texto de privacidad | Explica qué se envía y qué no. |
| *Antes de registrarte:* **Dirección del servidor**, **Alias**, **Puesto** (p. ej. chofer), **Turno** (selector: mañana, tarde, noche, rotativo), **Código de invitación (opcional)** | Datos del registro. El alias debe ser un apodo, no el nombre completo. Con código de invitación la persona se une a una organización; sin código, sus datos no aparecen en ningún reporte. |
| **Casilla "Quiero que mi organización vea mi nombre y mis jornadas"** y campo **Tu nombre** (aparece al marcarla) | Es el **consentimiento**. Viene desmarcada. Necesita código de invitación y nombre; si faltan, la app avisa antes de enviar. Sin marcarla, tu nombre ni se envía. |
| **Registrarme y enviar** | Crea la cuenta en el servidor y envía las jornadas pendientes. |
| *Después de registrarte:* resumen de cuenta y "N jornadas pendientes" | Estado actual. |
| Texto "Tu organización ve tu nombre (…)" y botón **Dejar de compartir mi nombre** / **Compartir mi nombre** | Muestra si hay consentimiento y permite retirarlo (con confirmación: se borra tu nombre del servidor y la organización deja de ver tus jornadas una por una) o darlo después (pide el nombre). Solo aparece si estás en una organización. |
| **Sincronizar ahora** | Envía lo pendiente. |
| **Dejar de enviar** | La app olvida la cuenta. **Lo ya enviado sigue en el servidor.** |
| **Borrar mis datos del servidor** | Borra del servidor tu cuenta y todas tus jornadas (con confirmación; no se puede deshacer; no se permite en plena jornada). El historial del teléfono se conserva. |
| **Sección Calibración del micrófono** | Muestra marca y modelo del teléfono, el perfil aplicado (o "Sin perfil… ±6 dB supuestos"). |
| **Buscar calibración de este teléfono** | Pregunta al servidor por el perfil de este modelo (envía solo marca y modelo). |

### 3.2 Panel web (Angular)

| Página | Quién la ve | Qué hace |
|---|---|---|
| **Ingresar** (`/login`) | Todos | Correo y contraseña. |
| **Cambiar contraseña** | Usuarios de organización la primera vez | Las contraseñas temporales deben cambiarse al ingresar. |
| **Reporte del grupo** (`/reporte`) | Organización y administrador | Franja roja **DATOS DE PRUEBA** si la organización es de demostración. Rango de fechas ("Desde", "Hasta"), **Actualizar**, estadísticas del grupo, cuántos trabajadores hay y cuántos comparten, tablas **Por puesto** y **Por turno** (grupos de menos de 5 se juntan o no se publican), botones **Descargar CSV (grupos / trabajadores)** e **Imprimir / guardar como PDF**. El administrador elige la organización; el usuario de organización solo ve la suya. |
| **Trabajadores** (`/trabajadores`) | Organización y administrador | Lista **solo de quienes aceptaron compartir**: nombre, puesto, turno, **riesgo** (alto/medio/bajo/sin datos, con palabra y color), nº de jornadas, dosis mediana con rango, jornadas sobre el límite, última jornada. Filtros por puesto, turno y riesgo; **Descargar CSV**; **Imprimir**; despliegable **¿Cómo se calcula el riesgo?**; aviso de cuántas personas no comparten (sin decir quiénes). |
| **Detalle de trabajador** (`/trabajadores/:org/:id`) | Organización y administrador | Resumen de la persona y tabla de sus jornadas (fecha, duración, nivel, dosis con rango, estado). |
| **Administración** (`/admin`) | Solo administrador | **Organizaciones** (crear con tamaño mínimo de grupo → genera el código de invitación), **Usuarios del panel** de una organización (se crea con contraseña temporal que se muestra una sola vez), **Grupos de micrófono**, **Modelos de teléfono** (asignarlos a un grupo), **Cargar perfil de calibración** (corrección, incertidumbre, saturación, error medido) **Resultados de validación por modelo** (por modelo: grupo, corrección, incertidumbre, error medido y si está dentro de la meta de ±2 dB; si no hay error medido dice "Sin medición todavía" y **no se estima nada**) y **Registro de cambios** (auditoría con fecha y autor). |

### 3.3 Herramienta de calibración (línea de comandos)

`python -m app.domain.calibration_fit mediciones.csv --grupo N` lee un archivo con las mediciones hechas con
sonómetro y calcula el perfil (corrección e incertidumbre) de un grupo. El procedimiento completo está en
`docs/03-protocolo-calibracion.md`.

---

## 4. Decisiones que tomé por ti (y por qué)

Para cada una: qué elegí, por qué, y si lo debes confirmar con la docente.

### 4.1 Herramientas y estructura

| Decisión | Por qué |
|---|---|
| **App en Kotlin con pantallas clásicas (Views) y Material 3**, no Jetpack Compose | El informe pide Kotlin. Views es más simple de explicar y tiene menos piezas que pueden fallar. Es una elección técnica mía, no del informe. |
| **Room** para la base local | Lo dice el informe (Tabla 8). Es la forma estándar de guardar datos en Android. Se usa con KSP (herramienta de generación de código). |
| **Servidor en FastAPI (Python)** | El informe solo decía "API REST". Elegí FastAPI porque es corto, valida los datos solo y genera documentación. **Propuesto por mí;** el informe nuevo lo menciona como "propuesto". |
| **SQLAlchemy + SQLite en desarrollo** | Simple para probar. Para producción habría que pasar a PostgreSQL. |
| **Panel web en Angular** | Lo dice el informe. |
| **Sin librería de gráficos** | Los dos gráficos del detalle son simples; dibujarlos a mano evita una dependencia y permite controlar los colores y la accesibilidad. |
| **Un solo cálculo de referencia** (`backend/app/domain/dose.py`) y una copia en Kotlin, ambos probados con los **mismos vectores** (`shared/test-vectors/dose_vectors.json`) | Así se cumple el criterio del informe "diferencia menor al 1 % frente al cálculo manual": si alguien cambia una fórmula, las pruebas fallan. |
| **Versiones:** Android Gradle Plugin 9.1.1, Gradle 9.3.1, compileSdk 37, targetSdk 36, minSdk 26 | minSdk 26 = Android 8 (RNF06). Las demás son las versiones actuales con las que compiló. |
| **La carpeta de compilación se manda fuera de OneDrive** (`%LOCALAPPDATA%\DosisRuido-build`) | OneDrive bloquea archivos y rompe Gradle. |
| **Servicio en primer plano de tipo micrófono** | Android lo exige para medir con la pantalla apagada. Por eso hay una notificación fija. |
| **`allowBackup=false`** | Los datos de exposición de un trabajador no deben salir del teléfono sin su decisión (ni siquiera por la copia de seguridad de Google). |
| **No se reinicia el servicio solo** (`START_NOT_STICKY`) | Un reinicio sin aviso abriría el micrófono sin que la persona lo sepa. |

### 4.2 Fórmulas y criterio

| Decisión | Valor | Origen |
|---|---|---|
| Criterio de la norma | 85 dB(A), 8 h | **Del informe** (NTS-002/17). |
| Tasa de intercambio | 3 dB | **Del informe.** |
| Fórmula del tiempo permitido | T = 8 / 2^((L − 85)/3) | **Del informe** (sección 5.3). |
| Rango bajo / central / alto | Cada nivel ± incertidumbre | **Decisión mía.** Es como se cumple "mostrar un rango en vez de un valor exacto" (límite 3.6 del informe). |
| "Supera el límite" en reportes | Solo si la **cota baja** ≥ 100 % | **Decisión mía**, para no acusar a nadie con una estimación dudosa. |
| Alertas | 50 % y 100 %, una por umbral y jornada, sobre el valor **central** | **Del informe** (los umbrales). Que sea sobre el valor central es decisión mía. |

### 4.3 Valores provisionales (hipótesis, **no resultados**)

Estos números son los que más te van a preguntar. Hay que decir claramente: **son supuestos iniciales y salen
de las mediciones del protocolo de calibración.**

| Valor | Qué es | Por qué lo puse así |
|---|---|---|
| **0 dBFS = 120 dB** | Conversión de la señal digital a dB reales sin calibrar | Un valor **supuesto** para poder mostrar una cifra; no lo medí. Es falso para cada modelo y por eso existe la calibración. |
| **±6 dB** | Incertidumbre sin calibrar | Un margen **prudente supuesto**: los micrófonos de celular sin calibrar pueden diferir varios dB. No sale de una medición. |
| **100 dB(A)** | Nivel desde el cual se supone que el micrófono satura | Valor **supuesto**. Al saturar, el nivel real es ≥ lo medido, así que el rango se amplía +10 dB hacia arriba. |
| **+10 dB** (solo hacia arriba) | Atenuación máxima supuesta por el bolsillo | Hipótesis: la tela atenúa entre 0 y 10 dB. No se sabe cuánto; por eso no cambia el valor central, solo ensancha el rango. |
| **30 dB(A)** | Piso del micrófono | Debajo de eso solo hay ruido propio del micrófono; la app muestra "Menos de 30". |
| **80 %** | Cobertura mínima | Si se midió menos del 80 % del tiempo, "datos insuficientes". |
| **Bolsillo: < 5 cm, luz ≤ 5 lux para entrar, ≥ 20 lux para salir, 3 s / 2 s** | Detector de bolsillo | Valores razonables para evitar parpadeos; hay que ajustarlos en celulares reales. |
| **Límites de un perfil válido:** corrección ±30 dB, incertidumbre 0–20 dB, saturación 60–140 dB | La app descarta perfiles fuera de estos límites | Protección contra un perfil mal cargado. |
| **Criterios de ajuste del perfil** (nivel mínimo 50 dB, tolerancia de saturación 3 dB, k = 2, incertidumbre del sonómetro 1 dB) | Cómo la herramienta calcula el perfil | **Propuestas mías** en `docs/03-protocolo-calibracion.md`: confírmalas con la docente. |

### 4.4 Privacidad y datos

| Decisión | Por qué |
|---|---|
| **El audio nunca sale del teléfono** | RNF02 del informe. |
| **Enviar al servidor es opcional** | El trabajador decide. Sin registro, la app no envía nada (el permiso de internet existe solo para esto). |
| **Solo 11 campos de resumen viajan** | Mínimo necesario para el reporte de grupo. La serie por minuto se queda local. |
| **Alias en vez de nombre** | Tu informe decía "nombre"; para proteger al trabajador usé un alias ("no pongas tu nombre completo"). **Cambio respecto al informe;** ya está reflejado en la copia con cambios. |
| **Token propio por trabajador** (en el servidor solo se guarda su *hash*) y **código de invitación** | El informe no define cómo inicia sesión el trabajador. Elegí alias + token porque es lo más simple y no pide contraseña. **Decisión mía.** |
| **Contraseñas del panel con PBKDF2-SHA256 (600 000 vueltas)**, sesión web con JWT que vence a las 24 horas (configurable con JWT_EXPIRE_MINUTES) | Estándar seguro y simple. |
| **Anonimato mínimo k = 5** (configurable entre 3 y 50 por organización) | **Propuesta mía**, no viene del informe: confírmala con la docente y, si se puede, con un dirigente sindical (Anexo B). |
| **Unirse a una organización con código** | Voluntario: sin código, tus datos no aparecen en ningún reporte. |
| **Ver personas por separado solo con consentimiento** (opción "Individual con consentimiento", que **tú elegiste**) | La app pide nombre, puesto, turno y una casilla **desmarcada por defecto**: "Quiero que mi organización vea mi nombre y mis jornadas". Solo quien la marca aparece con nombre en la lista del panel. El nombre se guarda **solo mientras consientes** y se borra al retirarlo. Las estadísticas de grupo (mínimo 5) incluyen a todos, con o sin consentimiento. |
| **Criterio de riesgo individual** (alto / medio / bajo / sin datos) | **Propuesta mía, provisional:** mediana de las jornadas con datos suficientes. *Alto* si la mediana del extremo **bajo** del rango ya llega a 100 %; *medio* si la mediana central llega a 50 % o la del extremo alto llega a 100 %; *bajo* en otro caso. Hay que validarlo con la docente. |
| **Reporte descargable = CSV + imprimir a PDF desde el navegador** | Es lo más simple y no añade librerías; el CSV abre en Excel y neutraliza fórmulas peligrosas. No hay generación de PDF en el servidor. |
| **Turnos fijos: mañana, tarde, noche, rotativo; "puesto" = la ocupación** | Lista cerrada para poder agrupar. Decisión mía. |
| **Datos de prueba marcados** | La organización de demostración tiene la marca `es_demo`: el panel, la API y el CSV lo dicen en todas partes. |
| **Borrado de los datos del servidor por la propia persona** | Derecho a salir del sistema. Solo la dueña del token puede borrar su cuenta. |
| **HTTP sin cifrar solo en depuración y solo hacia la propia PC** | Para probar con el emulador. **En producción hace falta HTTPS.** |
| **Calibración auditable** | Todo cambio de perfil guarda fecha y autor; un perfil nuevo reemplaza al vigente y el anterior queda como historial (RF08). |

### 4.5 Cosas que el informe tenía y no hice igual

- La entidad **Alerta** (Tabla 9) **sí es una tabla**, pero **solo en el celular** (tabla `alerta`: id, jornada,
  hora y umbral 50 % o 100 %). Se ve en el detalle de cada jornada ("Avisos: 50 % a las 10:32 · 100 % a las
  14:05"). **También se envía al servidor**, junto con el resumen de la jornada, pero **solo si la persona
  aceptó compartir sus datos con su organización** (la app lo decide y el servidor lo vuelve a comprobar). Si
  retira el consentimiento, sus alertas se borran del servidor. En el panel de la organización se ve cuántas
  alertas del 50 % y del 100 % tuvo cada trabajador en el período, y en su ficha, a qué hora llegó cada una.
  Si un mismo segundo cruza los dos umbrales, se guardan las dos aunque el aviso en pantalla sea solo el del
  100 %. Límite: las jornadas que se enviaron antes de que la persona aceptara compartir no mandan sus
  alertas después.
- La **corrección por banda de frecuencia** del perfil existe como campo en el servidor, pero la app hoy usa
  **un solo desfase en dB(A) por grupo**. Hay que decidir (y justificar) si se aplica por banda antes de la
  ponderación A. Es una limitación honesta que conviene declarar.
- El perfil aplicado **no se registra en cada jornada** (no se sabe después con qué perfil se calculó).

---

## 5. Qué funciona de verdad y qué es simulado o provisional

### 5.1 Funciona de verdad (verificado)

- El **cálculo de la dosis**: servidor y app dan el mismo resultado con los mismos vectores de prueba.
- El **filtro de ponderación A**, comprobado contra la curva teórica.
- La app **instala, pide permisos, mide, guarda y termina** en el emulador Android 36.
- El historial, el detalle con gráficos, el borrado del historial.
- La **migración de la base de datos** de la versión 1 a la 2 (se probó con una base v1 real y las filas
  quedaron intactas).
- La **sincronización de punta a punta**: emulador → servidor local → aparece en el reporte web de una
  organización de prueba.
- El **anonimato**: con solo 2 mecánicos, el panel **no** publicó el desglose.
- Los **avisos** al 50 % y 100 % con vibración y notificación, en emulador con la pantalla apagada.
- El **borrado de datos del servidor**, con el servidor caído (no cambia nada) y arriba (borra).
- El panel web de punta a punta (login, errores, token vencido, altas, reporte, cambio obligatorio de
  contraseña, ancho de móvil 375 px).
- **El flujo completo con consentimiento**, en el emulador: registro con código `DEMO-CHOFERES`, puesto
  chofer, turno mañana y consentimiento → jornada real de 53 s → llegó al servidor → apareció en la lista del
  panel (riesgo "bajo", dosis ≈ 0 porque el micrófono del emulador no capta ruido) → "Dejar de compartir mi
  nombre" borró el nombre y la persona salió de la lista; su jornada siguió contando en el grupo.
- **Pruebas automáticas:** 118 en la app, 95 en el servidor, 4 en el panel.
- **Prueba de precisión** (pantalla de la app para comparar con un sonómetro y exportar a CSV) y conexión de
  celulares por WiFi en la versión de pruebas: ver `CUENTAS_Y_CELULARES.md`.

### 5.2 Es simulado o de prueba (**no son mediciones**)

- El **ruido del emulador**: el micrófono virtual no entrega sonido útil. Los niveles altos se probaron con un
  **tono generado** (pulsación larga en "Iniciar jornada", solo en depuración).
- Los **15 trabajadores y todas sus jornadas** de la organización de demostración (`python -m app.seed_demo`):
  datos **inventados** ("Prueba Chofer 01"…) para que el panel no se vea vacío. Están marcados como DATOS DE
  PRUEBA en pantalla y en los CSV. Nunca son mediciones.
- Los **perfiles de calibración cargados en pruebas** (por ejemplo corrección +4,5 dB): son sintéticos, para
  probar que se descargan y se aplican.
- La **jornada de 4 horas** del detalle: es sintética.
- El **servidor de prueba** usa SQLite local con datos descartables.

### 5.3 Es provisional (hipótesis sin comprobar)

Todo lo de la sección 4.3: 120 dB, ±6 dB, 100 dB, +10 dB de bolsillo, umbrales del detector, k = 5, criterios
de ajuste del perfil.

### 5.4 NO se ha probado

- **Ningún celular real**: nivel con ruido de verdad, consumo de batería en 8 horas, vibración y volumen reales,
  ahorro de batería de cada marca, modo "No molestar".
- **Ningún perfil de calibración real** y por lo tanto **tampoco el error de ±2 dB(A)**.
- Que `Build.MODEL` de teléfonos reales coincida con lo que se registre en el panel.
- Bolsillos reales (ropa, tipos de tela, sensores).
- Jornadas de 8 horas reales ni un historial con cientos de jornadas.
- HTTPS, un servidor remoto, un corte real de red durante el envío.
- Pantallas pequeñas, letra grande, modo oscuro, TalkBack.
- La actualización automática diaria del perfil de calibración.
- La plataforma web en lectores de pantalla y en otros navegadores.

### 5.5 Limitaciones que debes conocer (y declarar)

1. Sin calibrar, **el nivel absoluto no es válido**: la cifra es aproximada y el rango es ancho a propósito.
2. El teléfono no es un instrumento certificado: es una herramienta de **prevención**, no prueba legal.
3. En bolsillo, el nivel real puede ser **mayor**; la app lo marca, no lo corrige con exactitud.
4. Las alertas usan el valor central: con un teléfono sin calibrar el aviso del 50 % puede llegar antes o
   después del real.
5. La base de datos del servidor no tiene migraciones: si cambia el modelo, hay que borrar `dev.db` o
   `C:\Temp\demo.db` (en desarrollo).
6. Comparar dos reportes con fechas casi iguales podría aislar las jornadas de pocas personas: conviene
   fijar períodos mínimos (por ejemplo semanales).
7. **Inferencia por resta (privacidad), reducida pero no eliminada:** la lista de trabajadores **se oculta si
   comparten menos de 5 personas** (así una o dos personas no quedan expuestas). Pero si comparten muchas y solo
   una o dos de un grupo no, restando la lista de las cifras del grupo se podrían deducir los datos de esas
   pocas. Cerrarlo del todo requiere otra regla (por ejemplo, exigir que también haya al menos 5 que no
   comparten): es una decisión pendiente.
8. Las consultas de fichas individuales **no quedan registradas** (no hay auditoría de quién miró a quién).
9. El criterio de riesgo individual es una **propuesta mía** (sección 4.4), no sale de la norma.

---

## 6. Cómo ejecutarlo y cómo probarlo

### 6.1 La app Android (lo más importante)

1. Abre **Android Studio**.
2. *File → Open* y elige la carpeta **`IntegradorHipoacusia\android`** (la que tiene `settings.gradle.kts`).
   **No** la carpeta de arriba.
3. Espera la sincronización de Gradle (la primera vez tarda). Abajo debe decir "BUILD SUCCESSFUL".
4. Arriba elige un dispositivo:
   - **Emulador** (Device Manager). Importante: **no** actives el modo sin audio.
   - **Tu celular** por USB con la depuración USB activada.
5. Pulsa el botón verde **▶ Run 'app'**.
6. En el teléfono, concede el permiso de micrófono y el de notificaciones.

**Para probar las alertas sin ruido real** (en la compilación de depuración, que es la que Android Studio
instala): **mantén pulsado** el botón "Iniciar jornada". Mide un tono de 112 dB(A): el aviso del 50 % llega a
los ~28 segundos y el del 100 % a los ~56 segundos. Esa prueba no se guarda en el historial.

**Para probar el bolsillo en el emulador:** en la terminal, con `adb` (viene con Android Studio, en
`%LOCALAPPDATA%\Android\Sdk\platform-tools`):

```bash
adb emu sensor set proximity 0     # "cerca"
adb emu sensor set light 0         # "oscuro"
```

(la sintaxis es con **espacio**, no con dos puntos.) Después de unos 3 segundos la app debe decir "En el bolsillo".

**Notas del emulador:** vuelve a su estado original cada vez que arranca (pierde la app y los permisos: hay
que reinstalar y conceder permisos). Si falla el primer inicio con `validateUidPackagePair: uid not found`,
reinicia el emulador.

### 6.2 Las pruebas automáticas de la app

En Android Studio: panel *Gradle* → `app` → `Tasks` → `verification` → `testDebugUnitTest`. O por terminal
(desde la carpeta `android`; ajusta las rutas a las tuyas):

```bash
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
DOSE_VECTORS_PATH=<ruta>/hipoacusia-ruido/shared/test-vectors/dose_vectors.json ./gradlew testDebugUnitTest
```

Deben pasar **63** pruebas.

### 6.3 El servidor

Hace falta Python. Desde `hipoacusia-ruido/backend`:

```bash
python -m pip install fastapi "uvicorn[standard]" sqlalchemy pyjwt httpx pytest
python -m pytest -q                        # deben pasar 84
```

**Opción A (la recomendada para mostrarle el proyecto a la docente): con datos de demostración.** Crea una
organización de prueba marcada como DEMO, 15 trabajadores simulados (6 choferes, 6 mecánicos, 3 soldadores, en 3
turnos; 12 aceptan compartir su nombre y 3 no) con jornadas inventadas de las últimas 2 semanas, un perfil de
calibración de ejemplo y los usuarios para entrar. **Todo inventado, no son mediciones.** En PowerShell, desde
`hipoacusia-ruido\backend`:

```powershell
New-Item -ItemType Directory -Force C:\Temp | Out-Null
$env:DATABASE_URL = "sqlite:///C:/Temp/demo.db"
python -m app.seed_demo
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

El script imprime los usuarios y el código de invitación:

| Quién | Correo | Contraseña |
|---|---|---|
| Administrador | `admin@demo.local` | `demo-admin-1234` |
| Sindicato (organización) | `sindicato@demo.local` | `demo-sindicato-1234` |
| Código de invitación para la app | `DEMO-CHOFERES` | |

Solo funciona con una base SQLite local (se niega a correr contra otra) y se puede repetir sin duplicar datos.
Para empezar de cero, borra `C:\Temp\demo.db`.

**Opción B: servidor vacío, con tu propio administrador.** La contraseña sale del entorno (mínimo 10 caracteres):

```powershell
$env:DATABASE_URL = "sqlite:///C:/Temp/dev.db"
$env:ADMIN_EMAIL = "tu@correo.com"; $env:ADMIN_PASSWORD = "una-clave-larga"
python -m app.seed
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

(En Git Bash en vez de `$env:X = "..."` se escribe `export X="..."`.) Deja esta terminal abierta: es el servidor.
Para comprobar que está vivo, abre `http://localhost:8000/docs` en el navegador (documentación de la API).

- El emulador ve el servidor en `http://10.0.2.2:8000` (ya es el valor por defecto en la versión de depuración).
- Variables: `DATABASE_URL`, `JWT_SECRET` (obligatorio en producción), `CORS_ORIGINS`.
- Con un **celular real** el servidor local en HTTP **no** funciona tal cual (la app solo permite HTTP hacia la
  propia PC en depuración). Una idea sin probar: `adb reverse tcp:8000 tcp:8000` y usar
  `http://localhost:8000` como dirección en la app.

### 6.4 El panel web

Hace falta Node.js. Desde `hipoacusia-ruido/web`:

```bash
npm install
npm start          # http://localhost:4200, con el servidor en el puerto 8000
npm test           # 4 pruebas
```

Si la ruta del proyecto es muy larga (más de ~200 caracteres), la compilación de estilos puede fallar con
`spawn ... dart.exe ENOENT`: usa una ruta más corta.

### 6.5 Las tres terminales y el orden para correr "todo"

Se necesitan **tres cosas encendidas a la vez**, cada una en su terminal (o la app en Android Studio):

| # | Qué | Dónde | Comando | Se ve en |
|---|---|---|---|---|
| 1 | Servidor | `hipoacusia-ruido\backend` | (sección 6.3, opción A) | `http://localhost:8000/docs` |
| 2 | Panel web | `hipoacusia-ruido\web` | `npm install` (solo la primera vez) y `npm start` | `http://localhost:4200` |
| 3 | App | Android Studio, carpeta `android` | ▶ Run | el emulador o el celular |

El panel (2) necesita al servidor (1) encendido: si no, el login da error. La app (3) solo necesita al
servidor (1) si quieres probar el envío.

### 6.6 Tour completo para mostrarle a la docente (≈ 15 minutos)

**Antes:** enciende el servidor con la **opción A** (datos de demostración) y el panel web, y deja la app lista
en el emulador o en tu celular.

**A. Panel web: lo que ve el sindicato** (`http://localhost:4200`)

1. Ingresa con `sindicato@demo.local` / `demo-sindicato-1234`. Verás una franja roja **DATOS DE PRUEBA** y el
   **Reporte del grupo** de la organización de demostración: cuántos trabajadores hay (15), cuántos comparten
   (12), las jornadas con datos suficientes y cuántas "superan el límite", "posiblemente" lo superan o están dentro.
   - Punto para decir: *"supera el límite"* solo cuenta si **incluso el extremo bajo del rango** ya lo supera.
   - Punto para decir: aparece el aviso *"no es una medición certificada"* y las jornadas con datos
     insuficientes se informan aparte.
2. Baja a **Por puesto** y **Por turno**: los grupos de menos de 5 personas se juntan ("otras ocupaciones",
   "otros turnos") o no se publican, para que nadie sea identificable. **Es la regla de anonimato**, no un error.
3. Entra a **Trabajadores**: la lista de las 12 personas que aceptaron compartir (nombres "Prueba …", inventados),
   con riesgo, puesto y turno. Prueba los filtros, abre una persona, descarga el **CSV** y usa **Imprimir /
   guardar como PDF**. El panel dice cuántas no comparten, sin decir quiénes.
4. Cierra sesión (o abre una ventana privada) e ingresa como `admin@demo.local` / `demo-admin-1234`. Verás
   **Administración**: organizaciones y su código de invitación, usuarios de la organización, grupos de
   micrófono, modelos de teléfono, **Cargar perfil de calibración** y el **Registro de cambios** (quién y cuándo
   tocó la calibración). Prueba crear un usuario de organización (la contraseña temporal se muestra una sola
   vez) y cargar un perfil nuevo: el anterior queda en el historial.
5. Como administrador, en **Reporte** elige la organización en la lista y pulsa **Actualizar**. Prueba cambiar
   las fechas "Desde" y "Hasta".

**B. App: lo que ve el trabajador** (emulador o celular)

La **pantalla principal es simple a propósito** (el informe pide una interfaz usable por personas con poca
experiencia con apps, RNF05): un número grande, la dosis, el tiempo restante y tres botones. Lo demás está
**detrás de esos botones** y **corriendo en segundo plano**. Recorrido:

1. **Pantalla principal.** Fíjate en el texto "Sin calibrar: la cifra es aproximada" y el aviso legal al pie.
2. **Alertas sin ruido.** Mantén pulsado **Iniciar jornada** (solo en la versión de depuración): mide un tono
   simulado de 112 dB(A). Mira cómo sube la dosis; a los ~28 s sale el aviso del **50 %** y a los ~56 s el del
   **100 %** (vibración + notificación; apaga la pantalla para ver que funciona igual). Pulsa **Terminar
   jornada**. Esa prueba no se guarda ni se envía.
3. **Una jornada real para el historial.** Pulsa **Iniciar jornada** normal, haz ruido (música, hablar cerca
   del celular, una licuadora) **más de 30 segundos** y pulsa **Terminar jornada**. En el emulador el
   micrófono suele dar silencio, así que ahí la jornada sale con nivel "menos de 30 dB(A)": para algo vistoso
   conviene un **celular real**.
4. **Historial** → toca la jornada → **Detalle**: dosis con rango, LAeq, máximo, TWA, y los **dos gráficos por
   minuto** (nivel y dosis acumulada, con las líneas del 85 dB(A), 50 % y 100 %). Esto es lo "no tan simple".
5. **Enviar al servidor** → la pantalla de cuenta y **Calibración del micrófono**. Muestra marca y modelo del
   teléfono; el botón **Buscar calibración** consulta al servidor (con los datos de demostración no habrá perfil
   para tu modelo: dirá que no hay, y eso es lo esperado).

**C. Unir todo: la app aparece en el panel**

1. En la app: **Enviar al servidor** → dirección del servidor (en el emulador ya viene `http://10.0.2.2:8000`),
   alias (inventa uno), puesto **chofer**, turno **Mañana**, código **`DEMO-CHOFERES`**, marca la casilla de
   compartir y escribe un nombre de prueba → **Registrarme y enviar**.
2. Mide una jornada real de más de 30 s y termínala: se envía sola (o usa **Sincronizar ahora**). En
   **Historial** debe decir "Enviada al servidor".
3. En el panel (como sindicato) abre **Trabajadores** y pulsa **Actualizar**: aparece **una persona más** (13 que
   comparten). Con el micrófono del emulador su dosis será ≈ 0 y el riesgo "bajo": **es lo correcto**, el emulador
   no capta ruido; no se inventa ninguna cifra. **Ese es el momento del tour para explicar la privacidad.**
4. Vuelve a la app → **Dejar de compartir mi nombre**: confirma, y en el panel actualiza: la persona **ya no
   aparece** en la lista (vuelven a ser 12) y su jornada sigue contando en el grupo, sin nombre. Después puedes
   usar **Borrar mis datos del servidor** para quitarla del todo. Muestra que la persona manda sobre su dato.

**D. Lo que no se ve en pantalla (y vale la pena contar)**

- Las **pruebas automáticas**: 118 de la app, 95 del servidor, 4 del panel (secciones 6.2, 6.3 y 6.4). Que pasen
  es la evidencia de que el cálculo de dosis coincide entre app y servidor.
- La **documentación**: `docs/01-arquitectura.md` (estado y pruebas hechas), `docs/03-protocolo-calibracion.md`.
- Lo que **falta** (sección 1.5): mediciones con sonómetro, celular real, HTTPS.
  Decirlo tú primero te da credibilidad.

**Cuando termines:** cierra el servidor y el panel con `Ctrl + C` en cada terminal.

---

## 7. Preguntas que podría hacerte la docente (y cómo responderlas)

**1. ¿Qué tan exacta es la app?**
Hoy **no se puede afirmar un error**: falta calibrar. Sin perfil, la cifra es aproximada y la app lo dice
(rango de ±6 dB supuestos). La meta del informe es ±2 dB(A) en modelos calibrados; eso se verificará con las
mediciones contra el sonómetro (objetivos 2, 3 y 7), que son el siguiente paso.

**2. ¿De dónde salen los 120 dB, los ±6 dB, los +10 dB del bolsillo y los demás números?**
Son **hipótesis iniciales declaradas como provisionales** en el código y en los documentos. Existen para que
la app muestre un rango honesto mientras no haya mediciones; deben reemplazarse con los resultados del
protocolo de calibración. No se presentan como resultados.

**3. ¿Cómo sabe que el teléfono está en el bolsillo?**
Con dos sensores: proximidad ("cerca") y luz ("oscuro"). Cada uno solo engaña, juntos y confirmados por unos
segundos es más fiable. Si no hay sensor de proximidad, la app no afirma nada y lo dice. Los umbrales hay que
ajustarlos con celulares reales. En bolsillo no cambia el valor central; amplía el rango hacia arriba.

**4. ¿Por qué no corrige el bolsillo con un número fijo, como dice el informe (RF04)?**
Porque cada tela atenúa distinto y no tenemos medidas. Corregir con un número inventado sería falsear la
precisión; preferí marcar "medición aproximada" y ensanchar el rango. Cuando se midan bolsillos reales
(prueba "Bolsillo" del informe) se puede introducir una corrección con su margen de error documentado.

**5. ¿Cómo se comprueba que la dosis está bien calculada?**
Hay vectores de prueba (`shared/test-vectors/dose_vectors.json`) que usan el servidor y la app. Ambos dan el
mismo resultado, y los valores se comparan con el cálculo manual (criterio del informe: diferencia < 1 %).
Ejemplo: 4 horas a 88 dB(A) = 100 %.

**6. ¿Por qué un rango y no un solo número?**
Porque el teléfono no es un instrumento certificado. El rango refleja la incertidumbre (calibración, bolsillo,
saturación). Además, si faltan datos, dice "datos insuficientes" en vez de inventar.

**7. ¿Qué pasa con la privacidad? ¿Se graba la voz?**
**No se graba ni se envía audio.** Cada trozo de sonido se convierte en un número y se descarta. Al servidor
solo van 11 datos de resumen por jornada, y solo si la persona se registró. El detalle por minuto se queda en
el teléfono. La persona puede borrar su historial local y sus datos del servidor.

**8. ¿Qué ve el sindicato o la empresa? ¿Pueden saber quién es quién?**
Siempre ven estadísticas de grupo (sin nombres; un grupo de menos de 5 personas no se publica, y el desglose por
puesto y por turno está diseñado para que no se pueda descubrir a alguien restando). **Además**, ven la ficha
individual (nombre, puesto, turno, riesgo y jornadas) **solo de quien lo aceptó expresamente** en la app, con una
casilla que viene desmarcada y que se puede retirar cuando se quiera (el nombre se borra del servidor). Del resto
solo ven *cuántos* no comparten. Límite que debo declarar: si casi todo un grupo comparte, restando se podría
deducir a una persona que no compartió; se puede mitigar ocultando la lista cuando comparten pocas personas.
El 5 y el criterio de riesgo son propuestas mías que hay que confirmar con la docente y con un dirigente.

**9. ¿Por qué incluiste la plataforma web ahora si en el informe era "a futuro"?**
Fue una decisión de alcance: el sindicato o la empresa son actores con valor para el proyecto (reportes
agregados anónimos). Quedó reflejado en una copia del informe con control de cambios para que apruebes cada
modificación. El mapa de exposición sigue siendo futuro.

**10. ¿Por qué la app pide un alias y un código de invitación?**
El alias protege la identidad (no pide el nombre). El código permite que la persona decida unirse a su
sindicato o empresa; sin código, sus datos no entran en ningún reporte. El nombre real solo se pide si la
persona marca la casilla de consentimiento.

**10 bis. ¿Cómo se calcula el riesgo de cada trabajador? ¿De dónde sale?**
Es un criterio **propuesto por mí, provisional** (no sale de la norma): se toma la **mediana** de las jornadas con
datos suficientes. *Alto* si incluso el extremo bajo del rango (mediana) ya llega al 100 %; *medio* si la dosis
central llega al 50 % o el extremo alto llega al 100 %; *bajo* si no; *sin datos* si no hay jornadas válidas. Se
usa el extremo bajo para "alto" a propósito: no acusar a nadie con una estimación dudosa. Hay que validarlo.

**10 ter. ¿Los trabajadores del panel son reales?**
No. Los 15 de la demostración son inventados ("Prueba Chofer 01"…) y el panel, la API y el CSV lo dicen en
letras visibles ("DATOS DE PRUEBA"). No hay mediciones reales en el sistema.

**11. ¿Funciona sin internet?**
Sí. Todo se mide, calcula y guarda en el teléfono. El envío es posterior y se reintenta. (Lo que no se puede
sin internet es descargar un perfil de calibración nuevo.)

**12. ¿Aguanta una jornada de 8 horas? ¿Y la batería?**
Está diseñado para eso (servicio en primer plano, guardado cada 30 s, una fila por minuto: unas 480 filas en
8 horas), pero **no se ha probado**. Es la prueba "Batería" del plan.

**13. ¿Por qué hay que mantener una notificación mientras mide?**
Android solo permite usar el micrófono en segundo plano con un servicio en primer plano visible.

**14. ¿Se probó en celulares reales?**
No todavía; solo en emulador. Faltan nivel real con ruido, batería, vibración real y bolsillos reales.

**15. ¿Cuántos modelos están calibrados?**
Ninguno todavía. El mecanismo (panel, base, descarga, aplicación y herramienta de cálculo) está completo; los
perfiles reales dependen de las mediciones con sonómetro.

**16. ¿Cómo se agrupan los modelos de teléfono (objetivo 3)?**
El panel permite crear grupos y asignar modelos. El método de agrupación (por comportamiento del micrófono)
y los criterios de ajuste son **propuestas** descritas en `docs/03-protocolo-calibracion.md`, pendientes de
confirmar con ella y de probar con datos reales.

**17. ¿Qué pasa si el servidor se cae o no hay red?**
La app sigue midiendo y guardando. Las jornadas quedan "pendientes" y se envían cuando haya conexión. El
envío no duplica gracias al identificador único de cada jornada.

**18. ¿Qué garantías de seguridad tiene?**
Contraseñas con PBKDF2-SHA256, sesiones web que vencen a las 24 horas, tokens de trabajador guardados solo
como *hash*, acceso por rol (un usuario de organización no ve otra organización), y registro de auditoría de
la calibración. **Pendiente:** HTTPS en producción y recuperación de contraseña.

**19. ¿Qué pruebas automáticas hay?**
118 en la app (filtro, dosis, vectores, sesión, bolsillo, sincronización, calibración, serie por minuto, alta con
consentimiento, resúmenes día/semana/mes, prueba de precisión, dirección del servidor, tabla de alertas, envío de alertas solo
si se comparte, mensajes de conexión en español, salida por el WiFi hacia el servidor local, alarma: duración, volumen y pausa de la medición, cambio de dirección del servidor), 95 en el servidor (dosis, agregación, riesgo, consentimiento, privacidad
del panel, CSV, API, ajuste de calibración, validación por modelo, cargar y restaurar los datos de demostración, alertas por trabajador) y 4 en el panel.

**20. ¿Qué harías primero con más tiempo?**
1) Mediciones con sonómetro en 7–10 teléfonos y primeros perfiles; 2) pruebas en celulares reales (batería de
8 h); 3) HTTPS; 4) reportes de alertas por puesto y turno; 5) piloto con choferes.

**21. ¿Quién escribió el código?**
Se desarrolló con la ayuda de Claude (asistente de inteligencia artificial) bajo tu dirección. Lo importante es
que entiendas lo que hace, por qué se tomó cada decisión, y qué falta: para eso sirve este documento. Si la
docente lo pregunta, responde con honestidad.

---

## 8. Dónde mirar cada cosa

| Quiero ver… | Archivo |
|---|---|
| El cálculo de la dosis (app) | `android/app/src/main/java/com/arely/dosisruido/domain/Dose.kt` |
| El cálculo de la dosis (referencia) | `hipoacusia-ruido/backend/app/domain/dose.py` |
| El filtro de ponderación A | `android/.../dsp/AWeightingFilter.kt` |
| De dBFS a dB(A) y valores provisionales | `android/.../domain/MeasurementSession.kt` |
| El detector de bolsillo | `android/.../domain/PocketDetector.kt` |
| Los avisos | `android/.../service/AlertNotifier.kt` |
| El servicio de medición | `android/.../service/MeasurementService.kt` |
| Las pantallas | `android/.../ui/` |
| El reporte anónimo | `hipoacusia-ruido/backend/app/domain/aggregate.py` |
| El cálculo del perfil de calibración | `hipoacusia-ruido/backend/app/domain/calibration_fit.py` |
| Arquitectura, estado y pruebas realizadas | `hipoacusia-ruido/docs/01-arquitectura.md` |
| Cambios que necesita el informe | `hipoacusia-ruido/docs/02-cambios-al-informe.md` |
| Cómo calibrar con sonómetro | `hipoacusia-ruido/docs/03-protocolo-calibracion.md` |
| **Guía para presentar a la docente** | `hipoacusia-ruido/docs/04-guia-demostracion.md` |
| **Guion del video (celular real)** | `hipoacusia-ruido/docs/05-guion-video.md` |
| Resúmenes día/semana/mes de la app | `android/.../data/Resumen.kt` |
| Validación por modelo (servidor) | `hipoacusia-ruido/backend/app/routers/calibracion.py` (`/admin/validacion`) |
| El riesgo por trabajador | `hipoacusia-ruido/backend/app/domain/risk.py` |
| El panel de organizaciones (lista, detalle, CSV) | `hipoacusia-ruido/backend/app/routers/organizaciones.py` y `web/src/app/pages/` |
| Los datos de demostración | `hipoacusia-ruido/backend/app/seed_demo.py` |
