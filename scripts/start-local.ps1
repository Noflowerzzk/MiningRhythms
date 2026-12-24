$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not (Test-Path -LiteralPath 'node_modules')) {
  npm ci
  if ($LASTEXITCODE -ne 0) { throw 'Dependency installation failed.' }
}
if (-not (Test-Path -LiteralPath 'data/miningrhythms.sqlite')) {
  npm run seed
  if ($LASTEXITCODE -ne 0) { throw 'Sample generation failed. Ensure ffmpeg is installed.' }
}
npm run build
if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
Write-Host 'MiningRhythms: http://127.0.0.1:18340 (Ctrl+C to stop)'
npm start
