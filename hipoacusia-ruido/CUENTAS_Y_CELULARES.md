# SonoDosis: cuentas de prueba y uso con celulares reales

Todo esto es para **pruebas en tu laptop** (base SQLite local). La organización de estas cuentas es inventada y el
panel la marca como "DATOS DE PRUEBA". No uses estas contraseñas en un servidor real.

---

## 1. Cuentas de prueba

| Rol | Dónde se usa | Usuario | Contraseña |
|---|---|---|---|
| **Administrador** | Panel web (`http://localhost:4200`) → Administración: organizaciones, modelos de teléfono, calibración, validación | `admin@demo.local` | `demo-admin-1234` |
| **Responsable de organización** (sindicato) | Panel web → Reporte del grupo, Trabajadores, descargas | `sindicato@demo.local` | `demo-sindicato-1234` |
| **Trabajador** | App del celular | *No tiene usuario ni contraseña* | — |

**El trabajador no inicia sesión con contraseña.** Así está diseñado: se registra una sola vez desde la app
(*Enviar al servidor*) con un alias, su puesto, su turno y el **código de invitación `DEMO-CHOFERES`**. Cada celular
que se registra es un trabajador. Si marca "compartir mi nombre", aparece con su nombre en el panel del sindicato.

Las cuentas se crean al cargar los datos de demostración (paso 2). En la misma organización hay 15 trabajadores
inventados ("Prueba Chofer 01", etc.); tus 3 celulares aparecerán junto a ellos.

---

## 2. Encender el servidor

**Lo más fácil: los accesos directos del escritorio** (tienen el logo de SonoDosis):

| Acceso directo | Qué hace |
|---|---|
| **Iniciar servidor** | Enciende el servidor y el panel web. **No borra nada.** Abre una ventana que muestra la dirección para los celulares; **no la cierres** durante la exposición. La primera vez el panel tarda unos segundos. |
| **Panel de organización** | Abre el panel en el navegador con `sindicato@demo.local` ya escrito. Solo falta la contraseña. |
| **Panel de administración** | Igual, con `admin@demo.local`. |
| **Restaurar datos de demostración** | Úsalo **una vez ahora** para que los trabajadores inventados tengan alertas en el panel. También si algo se desordenó: vuelve a dejar la organización de ejemplo (nombre, código, contraseñas y los 15 trabajadores inventados con fechas nuevas). **No borra tus celulares registrados ni sus mediciones.** Pide confirmar con S. |

Para apagar: cierra las ventanas "SonoDosis - servidor" y "SonoDosis - panel web". Si borras los accesos, se vuelven
a crear con clic derecho en `hipoacusia-ruido\scripts\crear-accesos-directos.ps1` → **Ejecutar con PowerShell**.

**A mano, en PowerShell** (lo mismo que hacen los accesos), desde la carpeta del servidor:

```powershell
cd C:\Users\USSER\OneDrive\Documentos\IntegradorHipoacusia\hipoacusia-ruido\backend
```

**Solo la primera vez** (o si quieres empezar de cero). Ojo: **borra todo lo que había**, incluidos los celulares
registrados:

```powershell
Remove-Item C:\Temp\demo.db -ErrorAction SilentlyContinue; $env:DATABASE_URL = "sqlite:///C:/Temp/demo.db"; python -m app.seed_demo
```

**Todas las veces** (no borra nada):

```powershell
$env:DATABASE_URL = "sqlite:///C:/Temp/demo.db"; python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Panel web, en otra ventana: `cd ...\hipoacusia-ruido\web` y `npm start` → `http://localhost:4200`.

---

## 3. Instalar la app en los 3 celulares

1. El archivo es `IntegradorHipoacusia\apk\SonoDosis-pruebas.apk`. Pásalo a cada celular (WhatsApp, cable USB,
   Drive o la app de OneDrive).
2. En el celular, ábrelo. Android pedirá permitir **"instalar apps de origen desconocido"** para la app con la que lo
   abriste (WhatsApp, Archivos…): actívalo.
3. Si Google Play Protect dice "app no reconocida", elige **Instalar de todas formas**. Pasa porque es una versión de
   pruebas, no publicada en la tienda.
4. Abre la app (se llama **SonoDosis** y tiene el logo de la oreja) y acepta los permisos de **micrófono** y **notificaciones**.

Si un celular ya tenía la versión anterior ("Dosis de ruido"), instala encima: se actualiza sola y **conserva el
historial**.

Es la **versión de pruebas**: incluye la fuente simulada (mantener pulsado "Iniciar jornada") y permite conectarse
sin HTTPS a la laptop.

---

## 4. Conectar los celulares a la laptop por WiFi

1. **La laptop y los 3 celulares en la misma red WiFi.**
2. **Averigua la dirección de la laptop.** En PowerShell escribe `ipconfig` y busca el bloque
   **"Adaptador de LAN inalámbrica Wi-Fi"** → **"Dirección IPv4"**. Hoy era **`192.168.1.2`**, pero puede cambiar
   si cambias de red o reinicias el router. No uses las direcciones de ZeroTier ni de Radmin VPN.
3. **Enciende el servidor** (paso 2: el acceso directo **Iniciar servidor**). Esa ventana muestra la dirección.
4. **Prueba desde el navegador de un celular:** abre `http://192.168.1.2:8000/docs` (con tu dirección). Si se abre
   una página con una lista de opciones, la conexión funciona.
5. **En la app:** *Enviar al servidor* → "Dirección del servidor": `http://192.168.1.2:8000` → alias, puesto,
   turno, código `DEMO-CHOFERES` → **Registrarme y enviar**.
6. **(Opcional, para la validación)** En el panel, como administrador: *Administración → Modelos de teléfono* →
   registra la marca y el modelo de cada celular **tal como aparece en la app** ("Este teléfono: …"), sin grupo.

**Si el celular no conecta** (y para la defensa en otra red, ver `docs/07-red-para-la-defensa.md`):

- La app solo acepta `http://` hacia direcciones de red local (`192.168.…`, `10.…`, `172.16…`–`172.31…`). Revisa que
  escribiste bien la dirección y el `:8000`.
- **Si el navegador del celular sí abre la dirección pero la app dice "no hubo respuesta a tiempo":** lo más probable
  es que el celular mande la app por datos móviles en vez de por el WiFi. Desde el APK del 5 de diciembre la app va sola por
  el WiFi cuando la dirección es de red local. Si aún falla con ese APK, apaga los datos móviles un momento y prueba.
- **Firewall de Windows:** hoy ya permite a Python recibir conexiones. Si Windows vuelve a preguntar al encender el
  servidor, elige **Permitir**.
- **Algunas redes (de invitados, de universidad, de hoteles) no dejan que los equipos se vean entre sí.** En ese
  caso usa el WiFi de tu casa o el punto de acceso (hotspot) de un celular.
- **Si la dirección de la laptop cambió** después de registrarte, la app sigue usando la vieja. Para cambiarla:
  *Enviar al servidor* → **Dejar de enviar** → registrarte otra vez con la nueva dirección (en el servidor queda como
  un trabajador nuevo).

---

## 5. Prueba de precisión (con el sonómetro)

En la pantalla principal de la app: **Prueba de precisión**.

1. Sonómetro junto al celular, en ponderación **A**. Una fuente de ruido estable (ruido rosa en un parlante).
   **Protege tus oídos** en los niveles altos.
2. Pulsa **Reiniciar promedio** a la vez que reinicias el sonómetro. Espera **unos 60 segundos sin tocar nada**.
3. **Toca el campo del sonómetro:** el promedio de la app se congela. En ese momento anota lo que marca el sonómetro.
4. Escribe una nota si quieres (distancia, tipo de ruido) y pulsa **Guardar comparación**. El promedio vuelve a cero.
5. Repite con varios niveles (por ejemplo 55, 65, 75, 85, 95 dB(A)).
6. **Exportar a CSV** guarda el archivo donde elijas (por ejemplo *Descargas*). Pásalo a la laptop.

Lo que guarda cada fila: el modelo, el valor del sonómetro, el valor de la app **sin** corrección (`app_dba`), el
valor que muestra la app (`app_mostrado_dba`), la diferencia, los segundos medidos, si el micrófono saturó y la nota.
Abajo de la pantalla ves el resumen: cuántas comparaciones quedan **dentro de ±2 dB** (la meta del informe).

**Para calcular el perfil de calibración** con esas mediciones (desde la carpeta `backend`), junta las filas de
los celulares de **un mismo modelo** en un solo archivo (una sola fila de títulos) y ejecuta:

```powershell
python -m app.domain.calibration_fit mediciones.csv --grupo 1
```

Importante: mientras mides para calibrar, el celular **no debe tener un perfil aplicado** (la pantalla dice
"sin perfil de calibración"). Si lo tuviera, el cálculo saldría doble. Detalle en `docs/03-protocolo-calibracion.md`.

> La prueba de precisión no es una jornada: no suma dosis, no aparece en el historial y no se envía al servidor.

---

## 6. Qué funciona y qué no (para la exposición)

**Funciona y está probado (pruebas automáticas y emulador):**

- Medir el nivel con ponderación A, calcular la dosis según la norma, rango y tiempo restante.
- Alertas al 50 % y al 100 % (con la fuente simulada). Cada alerta se guarda en la tabla `alerta` del celular
  (jornada, hora, umbral) y se ve en el detalle de la jornada. Si la persona comparte sus datos, también se envían
  al servidor y el panel muestra cuántas alertas del 50 % y del 100 % tuvo cada trabajador.
- Historial, detalle por minuto y resúmenes por día, semana y mes.
- Registro con consentimiento, envío al servidor, dejar de compartir y borrar los datos del servidor.
- Panel: inicio de sesión, reporte del grupo, lista de trabajadores, CSV, PDF desde el navegador, administración,
  tabla de validación por modelo (vacía hasta tener mediciones).
- Prueba de precisión: medir, congelar, guardar, resumen ±2 dB y exportar CSV (probado en el emulador).
- Conexión por la IP de red local de la laptop (probado desde el emulador con `192.168.1.2`).
- Accesos directos del escritorio y "Restaurar datos de demostración" (probado con una copia de la base: el
  trabajador real siguió con sus 7 jornadas).

**No está probado todavía — no lo prometas:**

- La app en **celulares reales** (nivel con ruido real, vibración, sonido, bolsillo real).
- La conexión de **celulares reales por WiFi** (depende del firewall y del router).
- **Exactitud** frente a un sonómetro: sin mediciones, no se puede decir que mide con ±2 dB(A).
- **Batería** en una jornada de 8 horas.
- Uso con **trabajadores reales**.

**No está hecho:**

- **HTTPS** (hoy todo va sin cifrar, solo dentro de la red local).
- Perfiles de calibración reales (dependen de tus mediciones).
