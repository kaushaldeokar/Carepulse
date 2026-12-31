# Creates .env from .env.example with fresh random JWT_SECRET and PII_ENCRYPTION_KEY.
# Usage: ./scripts/gen-env.ps1 [-Force]   (refuses to overwrite an existing .env unless -Force)
# Warning: changing PII_ENCRYPTION_KEY makes already-stored patient data undecryptable.
param([switch]$Force)

$root = Split-Path -Parent $PSScriptRoot
$target = Join-Path $root '.env'
if ((Test-Path $target) -and -not $Force) {
    Write-Host ".env already exists. Use -Force to regenerate (this breaks decryption of existing PII)."
    exit 1
}

function New-Secret([int]$bytes) {
    $buf = New-Object byte[] $bytes
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($buf)
    [Convert]::ToBase64String($buf)
}

$content = Get-Content (Join-Path $root '.env.example') | ForEach-Object {
    if ($_ -match '^JWT_SECRET=')            { "JWT_SECRET=$(New-Secret 48)" }
    elseif ($_ -match '^PII_ENCRYPTION_KEY=') { "PII_ENCRYPTION_KEY=$(New-Secret 32)" }
    else { $_ }
}
Set-Content -Path $target -Value $content
Write-Host "Wrote $target with new random JWT_SECRET and PII_ENCRYPTION_KEY."
