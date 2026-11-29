#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p build
javac -encoding UTF-8 -d build original/AutenticacaoLegada.java revisado/AutenticacaoRevisada.java testes/Testes.java
java -cp build Testes
