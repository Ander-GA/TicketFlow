param(
    [string]$BaseUrl = 'https://localhost',
    [switch]$SkipLogin
)
$ErrorActionPreference = 'Stop'
$base = $BaseUrl.TrimEnd('/')
if (([uri]$base).Scheme -ne 'https') { throw 'El smoke test requiere HTTPS.' }
# Windows PowerShell puede tener TLS 1.2 desactivado por defecto en la sesion.
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

foreach ($route in @('/', '/mis-entradas')) {
    $page = Invoke-WebRequest -UseBasicParsing -Uri "$base$route"
    if ($page.StatusCode -ne 200 -or $page.Content -notmatch '<app-root') { throw "Angular no se sirve correctamente en $route." }
    Write-Host "OK Angular $route"
}
$catalog = Invoke-WebRequest -UseBasicParsing -Uri "$base/api/v1/eventos"
if ($catalog.StatusCode -ne 200 -or $catalog.Headers['Content-Type'] -notmatch 'application/json') { throw 'La API de eventos no devuelve JSON.' }
$null = ConvertFrom-Json -InputObject $catalog.Content
Write-Host 'OK API publica a traves de Nginx'
try {
    $null = Invoke-WebRequest -UseBasicParsing -Uri "$base/api/v1/usuarios/perfil"
    throw 'El perfil sin token no ha sido rechazado.'
} catch {
    if (-not $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 401) { throw }
}
Write-Host 'OK perfil protegido sin JWT (401)'
if (-not $SkipLogin) {
    $envPath = Join-Path (Split-Path -Parent $PSScriptRoot) '.env'
    $line = Get-Content -LiteralPath $envPath | Where-Object { $_ -match '^TICKETFLOW_DEMO_PASSWORD=' } | Select-Object -First 1
    if (-not $line) { throw 'Falta TICKETFLOW_DEMO_PASSWORD en .env.' }
    $password = $line.Substring('TICKETFLOW_DEMO_PASSWORD='.Length)
    if (-not $password) { throw 'La contrasena de demostracion esta vacia.' }
    $body = @{email='admin@ticketflow.com'; password=$password} | ConvertTo-Json -Compress
    $login = Invoke-RestMethod -Uri "$base/api/v1/auth/login" -Method Post -ContentType 'application/json' -Body $body
    if (-not $login.accessToken -or $login.usuario.rol -ne 'ADMIN') { throw 'Login de demo incorrecto.' }
    $perfil = Invoke-RestMethod -Uri "$base/api/v1/usuarios/perfil" -Headers @{Authorization="Bearer $($login.accessToken)"}
    if ($perfil.email -ne 'admin@ticketflow.com' -or $perfil.rol -ne 'ADMIN') { throw 'Perfil autenticado incorrecto.' }
    Write-Host 'OK login y perfil con JWT (sin imprimir el token)'
}
Write-Host 'SMOKE TEST OK'
