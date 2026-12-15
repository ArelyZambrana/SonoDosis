# Guion del video: el proyecto hace lo que dice el informe (con celular real)

Duración sugerida: **10 a 12 minutos**. Se muestra cada caso de uso (CU01–CU10) y se nombra el requerimiento (RF) que cubre.
Regla de todo el video: **muestra lo que sí es real, y di con claridad lo que todavía no lo es.** Eso te da credibilidad;
nada de lo "no real" necesita esconderse.

---

## 0. Lo que sí es real y lo que no (léelo antes de grabar)

| Cosa | Estado en el video | Cómo decirlo |
|---|---|---|
| Micrófono, dB(A), dosis, tiempo restante, bolsillo | **Real**, con tu celular | *"Esto lo mide mi celular ahora mismo."* |
| Valor en dB(A) | **Aproximado**: sin calibrar (±6 dB supuestos) | *"Todavía no tengo el sonómetro, así que la app dice 'sin calibrar' y da un rango. No afirmo exactitud."* |
| Alertas al 50 % y 100 % | Mecanismo **real**; el disparo usa un **tono simulado** (solo en la versión de pruebas) | *"Llegar al 50 % con ruido real lleva horas. Para ver la alerta uso una fuente simulada de 112 dB, que existe solo en la versión de pruebas."* |
| Historial por día, semana y mes | **Real**, pero con pocos días de datos (los de hoy) | *"Como solo tengo datos de hoy, semana y mes muestran el mismo día. El cálculo está probado con pruebas automáticas."* |
| Panel de empresas: personas "Prueba …" | **Inventadas**, marcadas "DATOS DE PRUEBA" | *"Todas las personas 'Prueba' son inventadas. La única persona real es la que acabo de registrar con mi celular."* |
| Perfiles de calibración | **No hay ninguno real** | *"El mecanismo está; los perfiles reales dependen de las mediciones con sonómetro, que hago cuando lo tenga."* |
| Error de ±2 dB(A) (RNF01) | **No verificado** | *"Es la meta principal del proyecto y todavía no la puedo afirmar."* |
| HTTPS | **No hecho** | *"Hoy pruebo en una red local con HTTP; en producción se exige HTTPS."* |
| Batería de 8 h, prueba con trabajadores | **No hecho** | *"Están planificadas; no las he hecho."* |

**Frases que NO debes decir:** "la app mide con ±2 dB de error", "está calibrada", "ya se probó con choferes",
"el sistema usa HTTPS", "estos son datos reales del sindicato".

---

## 0.1 Versión de UN solo video, todo desde la laptop (con emulador)

Úsala si no puedes unir ni grabar varios videos. Se graba **una sola pantalla**: el emulador de Android Studio a un lado
y el navegador (panel) al otro. **No se demuestra ruido real**, y eso se dice con claridad (ver abajo). Todo lo demás del guion sirve igual.

**Qué cambia respecto al celular real**

| Tema | Con celular real | Con emulador (esta versión) |
|---|---|---|
| Conexión al servidor | USB + `adb reverse` + `http://localhost:8000` | **Sin cable ni `adb reverse`**: en la app se escribe `http://10.0.2.2:8000` (así ve el emulador a la laptop) |
| Ruido | Real, por el micrófono | **Ninguno**: el micrófono virtual no capta ruido útil. Una jornada normal marca "Menos de 30 dB(A)" y dosis ≈ 0 % |
| Ver dosis y rango subir | Con ruido real | Con la **fuente simulada** (mantener pulsado "Iniciar jornada" = tono de 112 dB(A)); esa jornada **no se guarda ni se envía** |
| Historial y envío | Jornadas con ruido real | Jornadas normales de 35 s en silencio: se guardan, se envían y salen con dosis ≈ 0 % |
| Bolsillo | Se prueba con el bolsillo | **Omítelo en el video** y di la frase de abajo (los sensores virtuales existen, pero complican la grabación) |
| Modelo del teléfono en el panel | El de tu celular | El que muestre la app en "Este teléfono" dentro del emulador |

**Frases para decir (y no aparentar lo que no es)**
- Al empezar: *"Voy a grabar todo en la laptop con un emulador de Android. El emulador no tiene un micrófono que capte ruido real, así que no voy a demostrar la medición de ruido real: eso se prueba con un celular físico y un sonómetro, y está pendiente."*
- Al iniciar una jornada normal: *"Marca 'menos de 30 dB' porque el emulador está en silencio. En un celular real este número sube con el ruido."*
- Antes del tono simulado: *"Para ver cómo reaccionan la dosis, el rango y las alertas uso una fuente simulada de 112 dB(A). Es una función solo de la versión de pruebas; no es una medición."*
- Bolsillo: *"El detector de bolsillo usa el sensor de proximidad y el de luz. Lo probé con sensores virtuales; falta probarlo en bolsillos reales, por eso no lo muestro."*
- En el panel, sobre tu fila: *"Esta fila es la del emulador: dosis casi cero porque no hubo ruido. No es un dato de exposición real."*
- Cierre: añade *"Lo que no pude demostrar aquí: la medición con ruido real, la exactitud de ±2 dB(A) y la batería, que requieren celular físico y sonómetro."*

**Preparación específica del emulador** (en lugar de 1.2 y 1.4)
1. Android Studio → abrir la carpeta `android` → **Device Manager** → arrancar un emulador (por ejemplo "Medium Phone", API 36).
2. Elegirlo en la lista de dispositivos de arriba y pulsar ▶ Run para instalar la app en el emulador.
3. En la app: **Enviar al servidor** → dirección `http://10.0.2.2:8000`. Anota el texto de "Este teléfono" y regístralo como en 1.3.
4. Acomoda las ventanas: emulador a la derecha, navegador a la izquierda, y graba **toda la pantalla** con un solo programa (por ejemplo OBS Studio con "Captura de pantalla"; la barra de juegos de Windows graba una sola ventana y no sirve para esto).
5. Opcional, 1 minuto antes de grabar: en el emulador, **⋯ → Microphone**, y mira si existe la opción de usar el micrófono de la laptop. No la probé; si funciona, podrías hacer ruido real frente a la laptop, pero **no cuentes con ello**.

---

## 1. Preparación (hazla antes, sin grabar)

### 1.1 En la laptop (3 terminales)

Servidor con datos de demostración (PowerShell):

```powershell
cd C:\Users\USSER\OneDrive\Documentos\IntegradorHipoacusia\hipoacusia-ruido\backend
```

```powershell
New-Item -ItemType Directory -Force C:\Temp | Out-Null; Remove-Item C:\Temp\demo.db -ErrorAction SilentlyContinue; $env:DATABASE_URL = "sqlite:///C:/Temp/demo.db"; python -m app.seed_demo; python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Panel web (otra terminal):

```powershell
cd C:\Users\USSER\OneDrive\Documentos\IntegradorHipoacusia\hipoacusia-ruido\web
```

```powershell
npm start
```

### 1.2 En el celular real

1. **Depuración USB:** *Ajustes → Acerca del teléfono →* toca 7 veces "Número de compilación" → *Opciones de desarrollador →* activa "Depuración USB".
2. Conecta el celular por USB a la laptop y acepta la huella de la laptop en el teléfono.
3. **Instala la app:** en Android Studio (carpeta `android`) elige tu celular arriba y pulsa ▶ Run.
   (Sin Android Studio: `adb install -r C:\Temp\gb\DosisRuido-build\app\outputs\apk\debug\app-debug.apk`.)
   Es la versión de **depuración**: tiene la fuente simulada para las alertas y permite HTTP hacia `localhost`.
4. Abre la app y concede **micrófono** y **notificaciones**.
5. **Conecta el celular al servidor de la laptop por el cable** (el celular verá el servidor como `localhost`):

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8000 tcp:8000
   ```

   Debe responder `8000`. Si desconectas el cable o reinicias adb, hay que repetirlo.
6. En la app: **Enviar al servidor →** en "Dirección del servidor" escribe `http://localhost:8000`.
   (Funciona porque la versión de pruebas permite HTTP solo hacia `localhost`; con el Wi-Fi y la IP de la laptop **no** funciona.)
7. En esa misma pantalla, abajo, anota **"Este teléfono: Marca Modelo"**: lo necesitas en el paso 1.3.

### 1.3 Registrar el modelo de tu celular en el panel (antes de grabar)

Entra a `http://localhost:4200` como administrador (`admin@demo.local` / `demo-admin-1234`) → **Administración → Modelos de teléfono** →
escribe la marca y el modelo **tal como aparecen en la app**, deja **"Sin grupo (sin calibrar)"** → Registrar.
Así tu celular aparece en la tabla de validación como "Sin calibrar", que es la verdad.

### 1.4 Ruido real para la prueba

- Usa un **parlante con ruido continuo** (busca "ruido rosa" o "pink noise" en el celular de otra persona o en la laptop) a 30–50 cm del teléfono.
  También sirven una licuadora o un taladro cerca (con cuidado).
- **No tienes sonómetro**, así que no sabes cuántos dB hay de verdad. Mira lo que marca la app: si ves 85–95 dB(A) la dosis sube visiblemente
  (a 94 dB(A) cada minuto suma ≈1,7 %). Si marca menos de 85, la dosis casi no se mueve: **es correcto, no es un fallo.**
- **Cuida tus oídos:** tapones o auriculares encima, y no más de 1–2 minutos a volumen muy alto.

### 1.5 Lista de comprobación

- [ ] Servidor responde en `http://localhost:8000/docs`.
- [ ] Panel abre en `http://localhost:4200` y el login del sindicato funciona.
- [ ] `adb reverse` ejecutado y la app tiene `http://localhost:8000`.
- [ ] La app aún **no** está registrada (si lo está, *Enviar al servidor → Dejar de enviar*).
- [ ] Historial de la app vacío (*Historial → Borrar historial*) para que todo lo que se vea sea de la grabación.
- [ ] Grabación de pantalla del celular activada (panel de ajustes rápidos) y de la laptop.
- [ ] Modo "No molestar" desactivado para que se vea y se oiga la alerta.

---

## 2. Guion, caso por caso

### Introducción (≈ 40 s) — pantalla de la laptop con el informe abierto

> *"Soy Arely Zambrana. Mi proyecto estima la dosis de ruido que recibe un trabajador durante su jornada, con el celular, según la
> norma boliviana NTS-002/17: 85 dB(A) durante 8 horas es el 100 %, y cada 3 dB el tiempo permitido se reduce a la mitad.
> Voy a mostrar los diez casos de uso del informe. Lo que es real lo digo como real, y lo que todavía falta también."*

---

### PARTE A — La app en el celular real (≈ 6 min)

**CU01 · Iniciar y terminar jornada (RF01)**
- Muestra la pantalla principal: *"Listo para medir"* y el aviso legal de abajo.
- Pulsa **Iniciar jornada** (si pide permisos, concédelos). Se ve la notificación fija.
- Decir: *"La app escucha el micrófono en bloques de un segundo. No guarda audio: solo calcula el número y descarta el sonido."*

**CU02 · Ver nivel, dosis y tiempo restante (RF01, RF03)**
- Pon el ruido cerca del celular. Señala **Nivel ahora**, **Dosis de la jornada**, **Rango estimado** y **Tiempo restante a este nivel**.
- Decir: *"El nivel sale con la ponderación A, como pide la norma. La dosis suma cada segundo según la fórmula del informe. Fíjense que dice
  'Sin calibrar: la cifra es aproximada' y da un rango: no puedo prometer exactitud sin el sonómetro."*
- Si la dosis casi no se mueve: *"El ruido de este cuarto está por debajo de 85 dB(A), por eso la dosis es casi cero."*

**RF04 · Bolsillo** (se ve dentro del CU02)
- Con la medición en curso, **guarda el celular en el bolsillo unos 5–6 segundos** y sácalo. Muestra el texto *"En el bolsillo: el nivel real puede ser mayor"*.
- Decir: *"Detecta el bolsillo con el sensor de proximidad y el de luz. En vez de inventar un número de corrección, marca la medición y
  ensancha el rango hacia arriba. Los umbrales son provisionales hasta probarlos con bolsillos reales."*

**Terminar la jornada (CU01)**
- Deja medir **al menos 30 s** y pulsa **Terminar jornada**. *(Las de menos de 30 s no se guardan.)*
- Haz 2 o 3 jornadas cortas así, para que el historial tenga algo que sumar.

**CU03 · Recibir alertas (RF05)**
- **Mantén pulsado "Iniciar jornada"** (fuente simulada de 112 dB(A)). Decir: *"Esto es una fuente simulada, solo de la versión de pruebas, para no esperar horas."*
- A los ~28 s llega el aviso del **50 %**; a los ~56 s el del **100 %**. Muestra la notificación con su recomendación y deja que se oiga la vibración (acerca el celular al micrófono de la grabación).
- Apaga la pantalla un momento y enciéndela: *"Las alertas las da el servicio de medición, así que funcionan con la pantalla apagada."*
- Termina la prueba: *"Esta prueba simulada no se guarda ni se envía."*

**CU04 · Consultar historial (RF06)**
- **Historial → Lista**: muestra las jornadas reales de la grabación. Toca una: **Detalle** con los dos gráficos por minuto (nivel, con la línea de 85 dB(A), y dosis acumulada, con 50 % y 100 %).
- Vuelve y toca **Día**, **Semana**, **Mes**.
- Decir: *"El informe pide resúmenes por día, semana y mes. Cada día suma todas sus jornadas; la semana y el mes resumen esos días.
  Como solo tengo datos de hoy, semana y mes muestran lo mismo. Todo se calcula en el teléfono y funciona sin internet."*

**CU05 · Aceptar compartir datos (RF07)**
- **Enviar al servidor.** Muestra el texto de privacidad y completa: alias (inventa uno), **Puesto** `chofer`, **Turno** *Mañana*, código `DEMO-CHOFERES`.
- Marca la casilla **"Quiero que mi organización vea mi nombre y mis jornadas"** y escribe un nombre (usa tu nombre o uno de prueba).
- Decir: *"El consentimiento es voluntario y viene desmarcado. Si no lo acepto, mis datos solo cuentan en totales anónimos del grupo, sin nombre."*
- Pulsa **Registrarme y enviar**. Debe decir *"… · unido a una organización"* y *"Tu organización ve tu nombre (…)"*.

**CU06 · Enviar jornadas al servidor (RF08)**
- Si quedaron jornadas pendientes, se envían solas; si no, pulsa **Sincronizar ahora**. Vuelve a **Historial**: debe decir *"Enviada al servidor"*.
- Pulsa **Buscar calibración de este teléfono**: dirá que el servidor no tiene un perfil para este modelo.
- Decir: *"Solo viajan 11 datos de resumen por jornada y nunca audio. Si no hay internet, queda pendiente y se reintenta. La app también descarga las
  correcciones de calibración cuando existen; para mi modelo no hay ninguna todavía, y por eso sigue 'sin calibrar'."*
- Decir (HTTPS): *"Ahora uso HTTP porque el servidor está en mi laptop, conectado por cable. En producción el informe exige HTTPS y eso falta."*

---

### PARTE B — El panel web en la laptop (≈ 4 min) — `http://localhost:4200`

**CU07 · Iniciar sesión en el panel (RF09, RNF07)**
- Muestra el login. Escribe una contraseña **incorrecta** y enseña el error; luego entra como `sindicato@demo.local` / `demo-sindicato-1234`.
- Decir: *"El panel exige usuario y contraseña. Cada organización ve solo lo suyo; un usuario del sindicato no puede abrir los datos de otra organización."*

**CU08 · Ver riesgo del grupo (RF09)**
- **Reporte del grupo**: señala la franja roja **DATOS DE PRUEBA**, las tablas **Por puesto** y **Por turno**.
- Decir: *"Aquí hay solo estadísticas del grupo. Un grupo de menos de 5 personas no se publica para que nadie quede identificado. 'Supera el límite' solo
  cuenta si incluso el extremo bajo del rango ya lo supera."*
- **Trabajadores**: muestra la lista con riesgo (palabra y color), puesto y turno; usa los filtros.
- Decir: *"Las personas 'Prueba …' son inventadas, para que el panel no se vea vacío. **La persona real es la que registré con mi celular**: aparece con el nombre
  que puse, con riesgo 'bajo' o el que haya salido de la medición real, y sin calibrar."* (Búscala por el nombre que escribiste.)
- Decir: *"La lista solo muestra a quien aceptó compartir su nombre, y solo si comparten al menos 5 personas; si no, se oculta. El riesgo individual es un criterio
  propuesto por mí y lo quiero validar."*
- Abre tu fila: detalle de tus jornadas reales.
- **Prueba del consentimiento:** en el celular, **Enviar al servidor → Dejar de compartir mi nombre**; en el panel pulsa **Actualizar**: tu fila **desaparece**
  y tu jornada sigue contando en el grupo, sin nombre. *"La persona manda sobre su dato."*

**CU09 · Descargar reportes (RF09)**
- En **Reporte del grupo** o **Trabajadores**: elige el rango de fechas **Desde/Hasta**, **Descargar CSV** y ábrelo (Excel).
  Muestra que el archivo y su primera línea dicen **DATOS DE PRUEBA**.
- Pulsa **Imprimir / guardar como PDF** y guarda el PDF.
- Decir: *"El reporte sale en CSV y en PDF. El PDF sale con la función de imprimir del navegador; no lo genera el servidor."*

**CU10 · Gestionar perfiles de calibración (RF10)**
- Cierra sesión y entra como `admin@demo.local` / `demo-admin-1234` → **Administración**.
- Muestra **Grupos de micrófono**, **Modelos de teléfono** (tu celular, sin grupo) y la tabla **Resultados de validación por modelo**.
- Decir: *"Aquí se registran modelos, se arman grupos y se cargan las correcciones que salen de medir con el sonómetro. La tabla muestra, por modelo, la
  corrección vigente y el error medido frente a la meta de ±2 dB. Está vacía de resultados porque todavía no hay mediciones: **no se estima nada**."*
  La fila "Samsung SM-A135F / Grupo A (DEMO)" es un perfil de ejemplo inventado (dice DEMO) y **no tiene error medido**; tu celular dice "Sin calibrar".
- Muestra el **Registro de cambios**: *"Todo cambio de calibración queda con fecha y autor."*
- *(Opcional, para enseñar que la carga funciona)* **Cargar perfil de calibración** al grupo **"Grupo A (DEMO)"** con valores cualquiera y aclara en voz alta:
  *"valores inventados, solo para mostrar el mecanismo; no es una calibración real"*. Aparece una fila nueva en el registro y en la tabla.
  **No cargues un perfil al modelo de tu celular**: haría que la app corrija tus mediciones reales con un número inventado.

---

### Cierre (≈ 1 min) — pantalla con el informe o con esta tabla

> *"Lo que funciona: medir, calcular la dosis, bolsillo, alertas, historial por día, semana y mes, consentimiento, envío al servidor y el panel para organizaciones.
> Lo que falta: las mediciones con sonómetro, que son la meta de ±2 dB(A); la validación con celulares nuevos; la prueba de batería de 8 horas;
> HTTPS; y la prueba con trabajadores. Esos pasos están en mi plan de pruebas."*

---

## 3. Cobertura: qué se muestra para cada requerimiento y caso de uso

| Caso de uso | Minuto aprox. | Requerimientos | Qué es real | Qué aclarar |
|---|---|---|---|---|
| CU01 Iniciar y terminar jornada | 1 | RF01 | Todo | — |
| CU02 Ver nivel, dosis y tiempo | 2 | RF01, RF03, RF04 | Medición con celular real | Sin calibrar, rango ±6 dB supuestos |
| CU03 Recibir alertas | 4 | RF05 | Mecanismo y notificación | Disparo con fuente simulada |
| CU04 Consultar historial | 5 | RF06 | Historial y detalle | Pocos días de datos |
| CU05 Aceptar compartir datos | 6 | RF07 | Todo | — |
| CU06 Enviar jornadas | 7 | RF08, RF02 | Envío y búsqueda de perfil | HTTP local; sin perfil real |
| CU07 Iniciar sesión en el panel | 8 | RF09, RNF07 | Login, roles | Falta HTTPS |
| CU08 Ver riesgo del grupo | 9 | RF09, RNF02 | La fila real y la lógica | Resto de personas inventadas |
| CU09 Descargar reportes | 10 | RF09 | CSV y PDF | PDF desde el navegador |
| CU10 Gestionar perfiles | 11 | RF10, RF02 | Grupos, modelos, carga, auditoría | Sin mediciones ni error real |

---

## 4. Preguntas que pueden surgir en el video o después

| Pregunta | Respuesta honesta |
|---|---|
| ¿Qué tan exacta es la app? | "Todavía no lo puedo afirmar. La meta es ±2 dB(A) en modelos calibrados; se verifica con el sonómetro, que es el siguiente paso." |
| ¿Por qué la alerta fue con un tono simulado? | "Porque con ruido real el 50 % tarda horas. El mecanismo de alerta es el mismo; solo cambia la fuente del sonido." |
| ¿Por qué la corrección de bolsillo no es un número? | "Cada tela atenúa distinto y no tengo mediciones. Prefiero marcar la medición y ensanchar el rango antes que inventar una corrección." |
| ¿De quién son los datos del panel? | "Los de 'Prueba …' son inventados y están marcados. Solo la persona que registré con mi celular es real." |
| ¿Dónde se guarda el audio? | "No se guarda ni se envía; el sonido se convierte en un número y se descarta." |
| ¿Y si no hay internet? | "Todo funciona en el teléfono; las jornadas se envían después." |
| ¿Cómo se agrupan los modelos de celular? | "El panel permite armar grupos; el método y los criterios están propuestos en el protocolo de calibración y falta probarlos." |

---

## 5. Si algo falla mientras grabas

| Síntoma | Qué hacer |
|---|---|
| La app dice que no hay conexión | Repite `adb reverse tcp:8000 tcp:8000` y revisa que la dirección sea `http://localhost:8000`. |
| El primer toque en un botón no hace nada | Espera 2 s y vuelve a tocar. |
| El nivel marca "Menos de 30 dB(A)" | El micrófono casi no recibe sonido: acerca la fuente de ruido o sube el volumen. |
| La alerta no suena | Revisa el permiso de notificaciones, el volumen y que "No molestar" esté apagado. |
| No sale mi fila en el panel | La lista se oculta si comparten menos de 5 personas (con los datos de demostración sí salen); pulsa **Actualizar** y revisa que marcaste la casilla de compartir. |
| El panel da error de columna | La base de pruebas es de una versión vieja: detén el servidor, borra `C:\Temp\demo.db` y repite el paso 1.1. |

**Al terminar:** `Ctrl + C` en cada terminal y desconecta el celular. Para limpiar la conexión: `adb reverse --remove-all`.
