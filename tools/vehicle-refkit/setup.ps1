$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if (-not (Test-Path '.venv\Scripts\python.exe')) { python -m venv .venv; if ($LASTEXITCODE) { throw 'venv creation failed' } }
$python = Join-Path $PSScriptRoot '.venv\Scripts\python.exe'
& $python -m pip install -r requirements.txt
if ($LASTEXITCODE) { throw 'Dependency installation failed' }
$env:PLAYWRIGHT_BROWSERS_PATH = Join-Path $PSScriptRoot '.refkit-browsers'
& $python -m playwright install chromium
if ($LASTEXITCODE) { throw 'Chromium installation failed' }
& $python vehicle_refkit.py self-test
if ($LASTEXITCODE) { throw 'Smoke test failed' }
