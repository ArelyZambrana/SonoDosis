@echo off
chcp 65001 >nul
title SonoDosis - restaurar datos de demostración
cd /d "%~dp0..\backend"
if not exist C:\Temp mkdir C:\Temp
set DATABASE_URL=sqlite:///C:/Temp/demo.db
echo Esto vuelve a dejar la organización de ejemplo como al principio:
echo   - su nombre, su código DEMO-CHOFERES y las contraseñas de las cuentas de prueba;
echo   - los 15 trabajadores inventados, con fechas nuevas.
echo Tus celulares registrados y sus mediciones NO se borran.
echo.
choice /c SN /m "¿Continuar? (S = sí, N = no)"
if errorlevel 2 exit /b
python -m app.seed_demo --restaurar
echo.
echo Listo. Si el panel estaba abierto, pulsa "Actualizar" o recarga la página.
pause
