$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$pythonPath = Join-Path (Get-Location) '.venv/Scripts/python.exe'
if (-not (Test-Path -LiteralPath $pythonPath)) {
    throw 'Create the virtual environment and install requirements first. See README.md.'
}
$previousKey = $env:GEMINI_API_KEY
try {
    if (-not $env:GEMINI_API_KEY) {
        $secureKey = Read-Host 'Gemini API key (paste here; characters are masked)' -AsSecureString
        $env:GEMINI_API_KEY = [System.Net.NetworkCredential]::new('', $secureKey).Password
        if ([string]::IsNullOrWhiteSpace($env:GEMINI_API_KEY)) { throw 'The API key cannot be blank.' }
    }
    & $pythonPath -m evaluation.evaluate_gemini
    if ($LASTEXITCODE -ne 0) { throw 'Evaluation stopped with an error. Check the output above.' }
} finally {
    $env:GEMINI_API_KEY = $previousKey
}
