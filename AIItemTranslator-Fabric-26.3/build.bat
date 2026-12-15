@echo off
setlocal
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle nao foi encontrado. Instale Gradle 9.6 ou abra o projeto pelo IntelliJ IDEA.
  exit /b 1
)
where javac >nul 2>nul
if errorlevel 1 (
  echo JDK nao foi encontrado. Instale o JDK 25 e configure JAVA_HOME.
  exit /b 1
)
javac -version
gradle --version
gradle build
if errorlevel 1 exit /b 1
echo.
echo Mod compilado em build\libs\ai-item-translator-1.0.0.jar
endlocal
