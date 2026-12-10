#!/usr/bin/env bash
set -e
rm -rf out
mkdir -p out
find src -name "*.java" > out/sources.txt
javac -encoding UTF-8 --release 17 -d out @out/sources.txt
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp
