@echo off
setlocal
set "ROOT=%~dp0"
set "PNP=%ROOT%OpenPnP"
if not exist "%PNP%\jre\bin\java.exe" set "PNP=%ProgramFiles%\openpnp"
if exist "%ROOT%openpnp-path.txt" set /p "PNP="<"%ROOT%openpnp-path.txt"
if not exist "%PNP%\jre\bin\java.exe" (
 echo OpenPnP 2.7 was not found. Set its folder in openpnp-path.txt.
 pause
 exit /b 1
)
if not exist "%ROOT%profile\machine.xml" exit /b 2
pushd "%PNP%"
"%PNP%\jre\bin\java.exe" --add-opens=java.base/java.lang=ALL-UNNAMED --add-opens=java.desktop/java.awt=ALL-UNNAMED --add-opens=java.desktop/java.awt.color=ALL-UNNAMED "-DconfigDir=%ROOT%profile" "-Deco.home=%ROOT%app" -cp "%ROOT%app\EcoFeed.jar;%PNP%\*;%PNP%\lib\*" eco.Start
set "RESULT=%ERRORLEVEL%"
popd
if not "%RESULT%"=="0" pause
exit /b %RESULT%
