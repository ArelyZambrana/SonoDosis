# Cambios que el informe necesita por incluir la web desde ahora

Lista de lo que decía "a futuro" o no cubría a la organización.

**Aplicado el 2026-11-09** en una COPIA del informe, con control de cambios de Word (autor "Claude"), para aceptar o
rechazar cada cambio: `Informe_Proyecto_Integrador_II_-_Arely_Zambrana_Hipoacusia_con_cambios.docx`. El original de
Descargas no se tocó. Además de la tabla de abajo se agregaron, por coherencia: una frase en la introducción, el
objetivo específico 9, un límite en 3.6, RNF08 con sus referencias en la Tabla 3, el modelo de datos real (alias en vez
de nombre, campos de la jornada, `Organizacion`, `UsuarioWeb`) y las filas de la Tabla 10 alineadas con
`01-arquitectura.md`. Sigue pendiente a mano: **actualizar el índice** (es texto, no un campo: los números de página
cambiaron), revisar con la docente los criterios propuestos (k = 5, incrementos) y la entidad `Alerta` de la Tabla 9,
que la app guarda como tabla local (`alerta`, base v3) y envía al servidor solo de quien comparte sus datos.

| Sección | Hoy dice | Debería decir |
|---|---|---|
| 3.5 Alcance | Panel web solo para "perfiles de calibración y resultados de validación" | Panel web con dos usos: administración de calibración **y** reportes agregados para sindicatos y empresas |
| 5.1.3 Actores | "Organización (a futuro)" | Organización como actor actual: ve reportes de grupo anónimos |
| 5.1.4 Requerimientos | RF08 solo para administrador | Nuevo RF09 "Reporte de organización" y RF10 "Alta de organizaciones y códigos de invitación" |
| 5.1.5 RNF | RNF07 autenticación del panel | Agregar RNF de privacidad: grupo mínimo para publicar un reporte; el trabajador decide unirse |
| 5.2.3 Modelo de datos | Sin organización | Entidades `Organizacion`, `UsuarioWeb` y relación `Usuario.organizacion` (opcional) |
| 5.3 Plan de incrementos | Panel web en el incremento 5 | Panel base desde el 0; reportes de organización se completan en el 4–5 |
| 5.4 Pruebas | No cubre el panel | Pruebas de: anonimato mínimo, acceso entre organizaciones, auditoría de calibración |
| 6 Costos | Servidor en plan gratuito | Confirmar que el plan gratuito alcanza para el panel; dominio y HTTPS si se publica |
| 7 Escalabilidad | "Reportes para organizaciones" a futuro | Moverlo al alcance; dejar solo el mapa de exposición como futuro |
| 4.2 Herramientas | Angular, API REST | Agregar el framework del servidor (FastAPI, propuesto) |
