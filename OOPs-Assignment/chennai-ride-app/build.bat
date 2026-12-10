@echo off
setlocal
chcp 65001 >nul
if exist out rmdir /s /q out
mkdir out
dir /s /B src\*.java > out\sources.txt
javac -encoding UTF-8 --release 17 -d out @out\sources.txt
if errorlevel 1 exit /b %errorlevel%
java -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp
