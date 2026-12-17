param(
    [Parameter(Mandatory = $true)]
    [string]$CertDirectory,
    [string]$FrontendUrl = 'https://localhost'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $PSScriptRoot 'certs'
$envPath = Join-Path $root '.env'
$url = [uri]$FrontendUrl
if (-not $url.IsAbsoluteUri -or $url.Scheme -ne 'https' -or $url.UserInfo -or $url.Query -or $url.Fragment -or $url.AbsolutePath -ne '/') {
    throw 'FrontendUrl debe ser un origen HTTPS, por ejemplo https://192.168.1.135.'
}
$certNames = @('ticketflow.pem', 'ticketflow-key.pem')
foreach ($name in $certNames) {
    if (-not (Test-Path -LiteralPath (Join-Path $CertDirectory $name) -PathType Leaf)) {
        throw "No existe el archivo $name en el directorio indicado."
    }
}
New-Item -ItemType Directory -Force -Path $dest | Out-Null
foreach ($name in $certNames) {
    $source = (Resolve-Path -LiteralPath (Join-Path $CertDirectory $name)).Path
    $target = Join-Path $dest $name
    if ($source -ne $target) { Copy-Item -LiteralPath $source -Destination $target -Force }
}
Write-Host 'Certificado y clave de servidor copiados a docker/certs (ignorados por Git).'

function New-Secret([int]$Size) {
    $bytes = New-Object byte[] $Size
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes)
}
if (Test-Path -LiteralPath $envPath) {
    Write-Host '.env ya existe: no se cambia ninguna credencial ni perfil.'
    Write-Host 'Si cambio la IP, actualiza manualmente TICKETFLOW_FRONTEND_URL en .env.'
} else {
    $lines = @(
        'TICKETFLOW_DB_PASSWORD=' + (New-Secret 24)
        'TICKETFLOW_DB_ROOT_PASSWORD=' + (New-Secret 24)
        'TICKETFLOW_JWT_SECRET=' + (New-Secret 32)
        'TICKETFLOW_DOCKER_PROFILES=docker,docker-demo'
        'TICKETFLOW_DEMO_PASSWORD=' + (New-Secret 18)
        'TICKETFLOW_FRONTEND_URL=' + $url.GetLeftPart([System.UriPartial]::Authority)
        'TICKETFLOW_EMAIL_MODO=consola'
        'TICKETFLOW_EMAIL_FROM=no-reply@ticketflow.local'
        'TICKETFLOW_SMTP_HOST='
        'TICKETFLOW_SMTP_PORT=587'
        'TICKETFLOW_SMTP_USER='
        'TICKETFLOW_SMTP_PASSWORD='
    )
    # ASCII sin BOM, compatible con Compose y Windows PowerShell 5.1/7.
    [System.IO.File]::WriteAllLines($envPath, [string[]]$lines, [System.Text.Encoding]::ASCII)
    Write-Host '.env creado con credenciales aleatorias. Consulta TICKETFLOW_DEMO_PASSWORD en ese archivo para iniciar sesion.'
}
Write-Host 'Desde la raiz de TicketFlow, ejecuta docker compose config --quiet y docker compose up -d --build.'
