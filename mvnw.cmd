@REM Apache Maven Wrapper startup script
@echo off
setlocal

set "BASE_DIR=%~dp0"
set "BASE_DIR=%BASE_DIR:~0,-1%"
if defined JAVA_HOME (
  set "JAVA_EXECUTABLE=%JAVA_HOME%\bin\java.exe"
) else (
  set "JAVA_EXECUTABLE=java.exe"
)

"%JAVA_EXECUTABLE%" -classpath "%BASE_DIR%\.mvn\wrapper\maven-wrapper.jar" "-Dmaven.multiModuleProjectDirectory=%BASE_DIR%" org.apache.maven.wrapper.MavenWrapperMain %*
endlocal
