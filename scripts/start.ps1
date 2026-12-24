# Windows: clic derecho > "Ejecutar con PowerShell", o:  powershell -ExecutionPolicy Bypass -File scripts\start.ps1
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
docker info *> $null
if ($LASTEXITCODE -ne 0) { Write-Host "Instala Docker Desktop, abrelo y repite."; exit 1 }
if (-not (Test-Path .env)) {
  $pass = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")
  $text = (Get-Content .env.example -Encoding UTF8) -replace "^POSTGRES_PASSWORD=.*", "POSTGRES_PASSWORD=$pass"
  [IO.File]::WriteAllLines((Join-Path (Get-Location) ".env"), $text)
}
$file = "models\gemma-4-E4B_q4_0-it.gguf"
if (-not (Test-Path $file)) {
  New-Item -ItemType Directory -Force models | Out-Null
  curl.exe -fL --retry 5 -C - -o "$file.part" "https://huggingface.co/google/gemma-4-E4B-it-qat-q4_0-gguf/resolve/4b4a2c1d584be7264f87aac328a1bc739ce81b6c/gemma-4-E4B_q4_0-it.gguf"
  if ($LASTEXITCODE -ne 0) { Write-Host "Fallo la descarga: repite y continua donde se quedo."; exit 1 }
  Move-Item "$file.part" $file
}
if ((Get-FileHash $file -Algorithm SHA256).Hash -ne "676c35070db6dbe52f93e9c864ee0fba4eddea94b9c875d9cb10daff453fbaee") { Write-Host "El modelo esta danado: borralo y repite."; exit 1 }
docker compose up -d --build
if ($LASTEXITCODE -ne 0) { exit 1 }
Write-Host "Esperando a que el modelo este listo..."
for ($i = 0; $i -lt 180; $i++) {
  try { Invoke-WebRequest -UseBasicParsing http://localhost:8000/health/ready | Out-Null; Start-Process http://localhost:8000/studio/; Write-Host "Listo: http://localhost:8000/studio/"; exit 0 } catch { Start-Sleep 5 }
}
Write-Host "No quedo listo. Mira: docker compose logs --tail 50"; exit 1
