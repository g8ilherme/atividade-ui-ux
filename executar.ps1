$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
New-Item -ItemType Directory -Force build | Out-Null
javac -encoding UTF-8 -d build original/AutenticacaoLegada.java revisado/AutenticacaoRevisada.java testes/Testes.java
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
java -cp build Testes
exit $LASTEXITCODE
