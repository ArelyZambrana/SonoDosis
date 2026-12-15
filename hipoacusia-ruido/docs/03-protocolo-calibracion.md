# Protocolo de calibración de micrófonos (propuesta)

Cómo pasar de "sin calibrar" (±6 dB supuestos) a un perfil medido por grupo de teléfonos (informe, RF02,
RF08 e incremento 2). **Es una propuesta mía**: los criterios numéricos están marcados abajo para
confirmarlos con la docente. Hoy no existe ningún perfil real: todo lo que ve el panel y la app sigue
siendo "sin calibrar" hasta que se haga este trabajo con un sonómetro.

## Qué hace cada pieza (ya implementado)

| Pieza | Qué hace |
|---|---|
| Panel (admin) | Crea grupos de micrófono, registra modelos (marca + modelo) en un grupo y carga el perfil del grupo. Todo con auditoría (RF08); un perfil nuevo reemplaza al vigente. |
| `GET /api/v1/calibracion/perfil?marca=&modelo=` | Público, sin cuenta. Devuelve `calibrado: false` o el perfil vigente del grupo del modelo. |
| `app/domain/calibration_fit.py` | Calcula el perfil propuesto a partir de las mediciones (este documento). |
| App | Descarga el perfil de **su** modelo, lo valida y lo aplica desde la jornada siguiente. |

## Material

- Sonómetro clase 1 o 2 con calibrador acústico (94 dB a 1 kHz) y certificado vigente. Se calibra el sonómetro
  al empezar cada sesión y se anota la desviación.
- Fuente de ruido estable de banda ancha (ruido rosa) con volumen ajustable, en una sala lo más silenciosa posible.
- De 3 a 10 teléfonos **del mismo grupo** (mismo modelo, o modelos que se sospechan de micrófono parecido).
  Con menos de 3 la dispersión entre equipos no se puede estimar y el cálculo avisa que es optimista.
- La app en su compilación normal.

## Procedimiento

1. **Sin perfil aplicado.** El teléfono no debe tener ya un perfil guardado: borrar los datos de la app
   (Ajustes → Apps → SonoDosis → Almacenamiento) o no registrar aún su modelo en el servidor. Si no, el
   `app_dba` que se lea ya llevaría corrección y el ajuste saldría doble.
2. Teléfono y micrófono del sonómetro juntos, a unos 30 cm de la fuente y sin tapar el micrófono del teléfono
   (sin funda gruesa, sin mano encima).
3. Niveles de referencia: **55, 65, 75, 85, 95 y 105 dB(A)** (con protección auditiva y por poco tiempo en los
   dos últimos). Se necesitan al menos 4 niveles por teléfono por encima de 50 dB(A).
4. En cada nivel: iniciar una jornada en la app y dejarla **60 s** sin tocar nada; terminarla. Anotar el LAeq
   del sonómetro en esos mismos 60 s (referencia). En **Historial**, la jornada muestra su LAeq con un decimal
   (`app_dba`).
5. Repetir con cada teléfono. Anotar el modelo exacto como lo informa Android: la pantalla
   "Enviar al servidor → Calibración del micrófono" muestra "Este teléfono: marca modelo". Ese texto es el que
   debe registrarse en el panel (la búsqueda ignora mayúsculas pero no cambia nada más).
6. Escribir un CSV con columnas `telefono,referencia_dba,app_dba` (se admite coma decimal):

   ```
   telefono,referencia_dba,app_dba
   a1,55.2,50.9
   a1,64.8,60.5
   ```

7. Calcular (desde `backend/`):

   ```bash
   python -m app.domain.calibration_fit mediciones.csv --grupo 3
   ```

   Imprime el offset, la incertidumbre, la saturación, los avisos y el cuerpo JSON del perfil.
8. **Revisar y decidir una persona.** Mirar los avisos. Si es razonable, cargar el perfil desde el panel
   ("Cargar perfil de calibración"; el cuerpo impreso trae los mismos campos). Queda con fecha y autor.
9. Registrar los modelos en el grupo (panel → "Modelos de teléfono"). Desde ese momento, las apps que busquen
   su calibración reciben el perfil.

## Cómo se calcula (criterios PROPUESTOS, a confirmar)

Constantes con nombre al inicio de `calibration_fit.py`:

| Criterio | Valor | Por qué |
|---|---|---|
| Nivel mínimo usable | 50 dB(A) | Por debajo domina el ruido propio del micrófono. |
| Offset | media de los offsets por teléfono; cada uno es la mediana de `referencia − app` | La mediana resiste un punto mal medido. |
| Saturación | primer nivel donde el error, tras corregir, supera 3 dB | Se descartan esos puntos del ajuste del offset. Si ningún teléfono saturó, se usa el nivel más alto probado (y se avisa). |
| Incertidumbre ± | 2 · √(s_entre teléfonos² + s_dentro² + u_sonómetro²) | Factor 2 ≈ 95 %. Se suma la incertidumbre del sonómetro (1,0 dB por defecto). |
| `error_medido_db` | mayor error que queda tras aplicar el offset del grupo, solo en el rango lineal | Es el dato de validación que pide el informe. |

El servidor rechaza offsets fuera de ±30 dB, incertidumbre fuera de 0–20 dB y saturación fuera de 60–140 dB(A);
la app descarta además cualquier perfil que traiga valores fuera de esos límites.

## Límites conocidos (decirlos en el informe)

- **Un solo offset por grupo.** La corrección por banda (`bandas`) se guarda en el servidor pero la app todavía
  no la usa: un micrófono que atenúa graves o agudos se corrige solo en promedio.
- **El perfil depende de la fuente de audio.** La app usa UNPROCESSED si el teléfono la ofrece y si no, MIC (con
  control automático de ganancia posible). Medir y usar con la misma fuente; la pantalla muestra cuál se usó,
  pero el perfil aún no registra la fuente con la que se midió.
- **La jornada no guarda qué perfil se aplicó.** Si el perfil cambia después, las jornadas viejas no se pueden
  recalcular (el servidor solo recibe el resumen y "sin calibrar" sí/no).
- **Ruido estable, una sala.** No cubre ruido impulsivo, el micrófono en un bolsillo ni teléfonos con
  actualizaciones de sistema que cambien el procesamiento de audio.
- **Los nombres de modelo de Android no son los comerciales** (por ejemplo `SM-A546E`): hay que registrar el que
  informa el teléfono.
