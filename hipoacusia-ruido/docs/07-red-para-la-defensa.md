# Red para la defensa (otra red WiFi, hotspot del celular)

## Cómo está la dirección del servidor en la app

- **No está fija en el código** (solo el valor de arranque de la versión de pruebas, `http://10.0.2.2:8000`, que es la
  dirección que usa el emulador para llegar a la laptop). Se escribe en la propia app y queda guardada en el celular
  (`net/SyncSettings.kt`, campo `serverUrl`).
- Hasta la v2, **después de registrarte no se podía cambiar** sin "Dejar de enviar" y volver a registrarte (quedabas
  como un trabajador nuevo). Desde la **v3** hay un botón **Cambiar dirección del servidor** en *Enviar al servidor*:
  prueba la dirección nueva, la guarda y envía lo pendiente. La cuenta y las jornadas se conservan.
- La app acepta `http://` solo hacia redes locales (192.168.x.x, 10.x.x.x, 172.16–31.x.x). Eso cubre el hotspot de
  Android (192.168.43.x u otra 192.168.x.x), el de iPhone (172.20.10.x) y un WiFi de universidad con IP 10.x.

## Antes del lunes (ensayo, 10 minutos)

1. Instala `apk\SonoDosis-pruebas-v3.apk` en el celular (encima del anterior; conserva tus datos).
2. Ensaya **todo** lo de abajo en tu casa con el hotspot, para llegar al lunes con los pasos ya probados.
3. Lleva la laptop con el cargador y el celular con batería.

## Pasos exactos para el lunes

**A. Encender el hotspot**
1. En el celular que da internet/hotspot: *Ajustes → Punto de acceso WiFi (hotspot) → activar*.
   Anota el nombre y la contraseña de esa red.
   *Si el celular con la app es el mismo que da el hotspot, ensáyalo antes (ver "Si algo falla").
   Lo más seguro es que la app esté en un celular y el hotspot lo dé otro, o que uses el WiFi de la universidad
   si deja que los equipos se vean entre sí.*

**B. Conectar la laptop**
2. En Windows: ícono de WiFi → elige la red del hotspot → escribe la contraseña.
3. Si Windows pregunta *"¿Quieres permitir que tu PC sea detectable en esta red?"* contesta **No**.
   (Así la red queda como "Pública" y el permiso del firewall que ya existe para Python sigue valiendo.)

**C. Encender el servidor y ver la IP**
4. Haz doble clic en **Iniciar servidor** (escritorio). Espera hasta ver el recuadro "SonoDosis encendido".
5. En ese recuadro, debajo de *"Dirección para los celulares"*, aparece algo como
   `http://192.168.43.2:8000`. **Esa es la dirección.** Anótala o tómale foto.
   - Si no aparece, abre PowerShell y escribe: `ipconfig` → busca *Adaptador de LAN inalámbrica Wi-Fi* →
     *Dirección IPv4*. La dirección es `http://ESA-IP:8000`.
   - **No cierres** esa ventana durante la defensa.
6. Abre el **Panel de organización** (escritorio) y entra con la cuenta de organización
   (las cuentas están en `CUENTAS_Y_CELULARES.md`). El panel corre en la propia laptop, no necesita internet.

**D. Conectar el celular con la app**
7. El celular con la app: conéctalo al **mismo WiFi** (el del hotspot).
8. Abre SonoDosis → **Enviar al servidor**.
   - **Si el celular ya estaba registrado:** toca **Cambiar dirección del servidor**, escribe la dirección del paso 5
     (con `http://` y `:8000`) y toca **Probar y guardar**.
     Debe decir *"Conecta. Dirección guardada: …"*.
   - **Si no estaba registrado:** escribe la dirección en el primer campo, llena alias y puesto, código
     `DEMO-CHOFERES` y toca **Registrarme y enviar**.
   - Si dice *"No se guardó la dirección: no se pudo conectar"*, revisa los pasos 7 y 5 (mismo WiFi y dirección bien escrita).

**E. Comprobar que el panel recibe los datos**
9. En el celular: pantalla principal → **Iniciar jornada**, deja que mida **más de 30 segundos** (haz ruido: aplaude,
   habla fuerte, pon música) → **Terminar jornada**. Se envía sola al terminar. (Las jornadas de menos de 30 s no se
   guardan, y la prueba simulada con pulsación larga y **Probar alerta** nunca se guardan ni se envían.)
10. Mira la ventana del servidor: debe aparecer una línea
    `POST /api/v1/sync/jornadas HTTP/1.1" 200 OK` desde la IP del celular. **Esa es la prueba de que llegó.**
11. En el panel: **Trabajadores** → debe aparecer la persona del celular (si aceptó compartir sus datos) con su
    jornada nueva y su dosis. Si no aparece, actualiza la página (F5).
12. Para mostrar alertas sin ruido: **Probar alerta** (no suma dosis ni se guarda).

## Si algo falla

| Síntoma | Qué hacer |
|---|---|
| El navegador del celular no abre `http://IP:8000/docs` | No están en la misma red, la IP está mal, o el servidor está apagado. Revisa pasos 5 y 7. |
| El navegador abre pero la app dice "no hubo respuesta a tiempo" | Instala la v3 (va por el WiFi aunque tengas datos móviles). Apaga los datos móviles y prueba. |
| La laptop no se ve desde el celular en el WiFi de la universidad | Algunas redes bloquean que los equipos se vean ("aislamiento de clientes"). Usa el hotspot. |
| Windows bloquea la conexión (si cambiaste la red a "Privada") | Abre PowerShell **como administrador** y pega: `New-NetFirewallRule -DisplayName "SonoDosis 8000" -Direction Inbound -Protocol TCP -LocalPort 8000 -Action Allow -Profile Any` |
| La IP de la laptop cambió (otra red, o se reconectó) | Mira la nueva IP (paso 5) y vuelve a **Cambiar dirección del servidor**. |
| Es el mismo celular el que da el hotspot y corre la app | No lo pude probar sin el celular. Ensáyalo antes; si falla, usa otro celular para el hotspot. |
