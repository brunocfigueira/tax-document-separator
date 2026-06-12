@echo off
cd /d C:\sk-java\AS\xml-testes\SCRIPTS_POC\xml-separator\separator
mvn -q test
exit /b %ERRORLEVEL%
