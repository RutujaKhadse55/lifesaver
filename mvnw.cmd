@ECHO OFF
SETLOCAL

SET "MAVEN_HOME=%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.6\apache-maven-3.9.6"
SET "MVN_CMD=%MAVEN_HOME%\bin\mvn.cmd"

IF NOT EXIST "%MVN_CMD%" (
    ECHO [ERROR] Maven not found at %MAVEN_HOME%
    ECHO [INFO]  Run the setup script first or open a new terminal if Maven was just installed.
    EXIT /B 1
)

"%MVN_CMD%" %*
