@echo off
chcp 65001 >nul
title SonoDosis - servidor
rem Enciende el servidor (puerto 8000) y el panel web (puerto 4200). NO borra la base de datos:
rem solo agrega los datos de demostración que falten. Para apagar: cerrar las dos ventanas.
cd /d "%~dp0..\backend"
if not exist C:\Temp mkdir C:\Temp
set DATABASE_URL=sqlite:///C:/Temp/demo.db

netstat -ano | findstr /r /c:":8000 .*LISTENING" >nul
if not errorlevel 1 (
  echo El servidor ya estaba encendido. Si quieres reiniciarlo, cierra su ventana y vuelve a abrir este acceso.
  pause
  exit /b
)

python -m app.seed_demo >nul
if errorlevel 1 (
  echo.
  echo No se pudo preparar la base de datos. Revisa el mensaje de arriba.
  pause
  exit /b 1
)

netstat -ano | findstr /r /c:":4200 .*LISTENING" >nul
if errorlevel 1 start "SonoDosis - panel web (no cerrar)" /min /D "%~dp0..\web" cmd /k npm start

cls
echo SonoDosis - servidor
echo Panel web: http://localhost:4200
for /f %%i in ('powershell -NoProfile -Command "(Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias 'Wi-Fi' -ErrorAction SilentlyContinue).IPAddress"') do echo Dirección para los celulares: http://%%i:8000
echo.
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
pause
