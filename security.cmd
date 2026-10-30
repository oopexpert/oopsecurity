@echo off
setlocal

set "SECURITY_ROOT=%~dp0"
pushd "%SECURITY_ROOT%"
set "SECURITY_DRIVER=%SECURITY_POSTGRES_DRIVER%"
if not defined SECURITY_DRIVER if exist "%SECURITY_ROOT%lib\postgresql.jar" set "SECURITY_DRIVER=%SECURITY_ROOT%lib\postgresql.jar"

if defined SECURITY_DRIVER (
    set "SECURITY_CLASSPATH=%SECURITY_ROOT%target\classes;%SECURITY_DRIVER%"
) else (
    set "SECURITY_CLASSPATH=%SECURITY_ROOT%target\classes"
)

java -cp "%SECURITY_CLASSPATH%" de.oopexpert.security.bootstrap.SecurityBootstrap %*
set "SECURITY_EXIT=%ERRORLEVEL%"
popd
exit /b %SECURITY_EXIT%
