@rem Glass Player's Gradle launcher for Windows.
@rem Downloads the Gradle distribution named in gradle\wrapper\gradle-wrapper.properties
@rem once (into %GRADLE_USER_HOME% or %USERPROFILE%\.gradle), then runs it.
@echo off
setlocal

set "APP_HOME=%~dp0"
set "PROPS=%APP_HOME%gradle\wrapper\gradle-wrapper.properties"
set "DIST_URL="
for /f "usebackq tokens=1,* delims==" %%A in ("%PROPS%") do (
  if "%%A"=="distributionUrl" set "DIST_URL=%%B"
)
if "%DIST_URL%"=="" (
  echo gradlew: cannot read distributionUrl from %PROPS%
  exit /b 1
)
set "DIST_URL=%DIST_URL:\:=:%"
for %%F in ("%DIST_URL%") do set "DIST_NAME=%%~nxF"
set "DIST_VERSION=%DIST_NAME:gradle-=%"
set "DIST_VERSION=%DIST_VERSION:-bin.zip=%"
set "DIST_VERSION=%DIST_VERSION:-all.zip=%"

if "%GRADLE_USER_HOME%"=="" (
  set "CACHE=%USERPROFILE%\.gradle\wrapper\dists"
) else (
  set "CACHE=%GRADLE_USER_HOME%\wrapper\dists"
)
set "DIST_DIR=%CACHE%\gradle-%DIST_VERSION%-bin"
set "GRADLE_BIN=%DIST_DIR%\gradle-%DIST_VERSION%\bin\gradle.bat"

if not exist "%GRADLE_BIN%" (
  if not exist "%CACHE%" mkdir "%CACHE%"
  echo Downloading %DIST_URL%
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -UseBasicParsing -Uri '%DIST_URL%' -OutFile '%CACHE%\%DIST_NAME%.part'; Expand-Archive -Force '%CACHE%\%DIST_NAME%.part' '%DIST_DIR%'; Remove-Item '%CACHE%\%DIST_NAME%.part'"
  if errorlevel 1 exit /b 1
)

call "%GRADLE_BIN%" %*
exit /b %ERRORLEVEL%
