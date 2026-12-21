@echo off
setlocal
cd /d "%~dp0"

if not exist "mvnw.cmd" (
    echo ERRO: Maven Wrapper nao foi encontrado.
    exit /b 1
)

if not exist "assets\NexoPDV.ico" (
    echo ERRO: Icone assets\NexoPDV.ico nao encontrado.
    exit /b 1
)

where jpackage >nul 2>nul
if errorlevel 1 (
    echo ERRO: jpackage nao foi encontrado. Configure o JDK 25 no PATH.
    exit /b 1
)

for %%I in (jpackage.exe) do set "JPACKAGE_PATH=%%~$PATH:I"
for %%I in ("%JPACKAGE_PATH%") do set "JAVA_HOME=%%~dpI.."
set "PATH=%JAVA_HOME%\bin;%PATH%"

for /f "tokens=1 delims=." %%V in ('jpackage --version') do set JPACKAGE_VERSION=%%V
if not "%JPACKAGE_VERSION%"=="25" (
    echo ERRO: O jpackage deve ser do JDK 25.
    exit /b 1
)

echo Empacotando sem testes. Execute os testes antes de distribuir.
call "%~dp0mvnw.cmd" -B clean package -DskipTests
if errorlevel 1 (
    echo ERRO: Falha ao empacotar o projeto Maven.
    exit /b 1
)

if exist "target\dist-input" rmdir /s /q "target\dist-input"
mkdir "target\dist-input"
if errorlevel 1 (
    echo ERRO: Nao foi possivel criar target\dist-input.
    exit /b 1
)

copy /y "target\system-0.0.1-SNAPSHOT.jar" "target\dist-input\system-0.0.1-SNAPSHOT.jar" >nul
if errorlevel 1 (
    echo ERRO: Fat JAR nao encontrado em target\system-0.0.1-SNAPSHOT.jar.
    exit /b 1
)

if not exist "dist" mkdir "dist"
if exist "dist\NexoPDV" rmdir /s /q "dist\NexoPDV"

jpackage --type app-image ^
  --name "NexoPDV" ^
  --app-version "1.0.0" ^
  --vendor "Nexo System" ^
  --icon "%~dp0assets\NexoPDV.ico" ^
  --input target\dist-input ^
  --main-jar system-0.0.1-SNAPSHOT.jar ^
  --main-class org.springframework.boot.loader.launch.JarLauncher ^
  --java-options "--enable-native-access=ALL-UNNAMED" ^
  --java-options "-Dprism.lcdtext=true" ^
  --java-options "-Dprism.subpixeltext=true" ^
  --dest dist
if errorlevel 1 (
    echo ERRO: jpackage falhou.
    exit /b 1
)

echo Executavel criado em dist\NexoPDV\NexoPDV.exe
exit /b 0
