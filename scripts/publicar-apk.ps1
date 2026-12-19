<#
.SYNOPSIS
  Gera o APK de release do LR-FIT, envia para o Supabase e avisa os testadores pelo proprio app.

.DESCRIPTION
  1. Le a versao de gradle.properties (lrfit.versao) e calcula o versionCode igual ao Gradle.
  2. Roda :androidApp:assembleRelease (assinado com a chave de keystore.properties).
  3. Envia o APK para o bucket "apk" com dois nomes:
       lrfit-<versao>-<codigo>.apk  (o que o app baixa; nunca e sobrescrito)
       lrfit.apk                    (link fixo para a primeira instalacao, mande no WhatsApp)
  4. Grava a linha em versao_app com SHA-256, tamanho e notas.
  Na proxima abertura, o app de cada testador oferece a versao nova.

.EXAMPLE
  $env:LRFIT_SUPABASE_SECRET = 'sb_secret_...'   # Supabase > Project Settings > API Keys
  .\scripts\publicar-apk.ps1 -Notas "Cronometro corrigido"

.EXAMPLE
  .\scripts\publicar-apk.ps1 -Notas "Mudanca no banco" -Obrigatoria
#>
param(
  [string]$Notas = "",
  [switch]$Obrigatoria,
  # Usa o APK ja gerado em androidApp\build\outputs\apk\release (nao roda o Gradle).
  [switch]$SemBuild
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot

function Ler-Propriedade([string]$nome) {
  $linha = Get-Content (Join-Path $raiz 'gradle.properties') |
    Where-Object { $_ -match "^\s*$([regex]::Escape($nome))\s*=" } | Select-Object -First 1
  if (-not $linha) { throw "Nao achei $nome em gradle.properties" }
  return ($linha -split '=', 2)[1].Trim()
}

$versao = Ler-Propriedade 'lrfit.versao'
$supabaseUrl = (Ler-Propriedade 'lrfit.supabaseUrl').TrimEnd('/')
$p = $versao.Split('.') | ForEach-Object { [int]$_ }
$codigo = $p[0] * 10000 + $p[1] * 100 + $p[2]

$segredo = $env:LRFIT_SUPABASE_SECRET
if (-not $segredo) {
  throw "Defina `$env:LRFIT_SUPABASE_SECRET com a chave secreta do Supabase. Nunca grave essa chave no repositorio."
}
if (-not (Test-Path (Join-Path $raiz 'keystore.properties'))) {
  throw "Falta keystore.properties na raiz do projeto (veja o LEIA-ME). Sem ela o APK nao sai assinado e nao atualiza."
}

# As chaves novas (sb_secret_...) nao sao JWT: vao so no apikey, e o Supabase monta o Authorization.
$cab = @{ apikey = $segredo }
# O PowerShell se identifica como "Mozilla/5.0", e o Supabase recusa a chave secreta vinda de navegador.
$PSDefaultParameterValues['Invoke-RestMethod:UserAgent'] = 'lrfit-publicar-apk'

# Nao publica duas vezes o mesmo versionCode (o Android so instala por cima se o codigo subir).
$existe = Invoke-RestMethod -Method Get -Headers $cab `
  -Uri "$supabaseUrl/rest/v1/versao_app?select=codigo&plataforma=eq.android&codigo=gte.$codigo"
if ($existe.Count -gt 0) {
  throw "Ja existe versao com versionCode >= $codigo. Suba lrfit.versao em gradle.properties antes de publicar."
}

if (-not $SemBuild) {
  if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
  Push-Location $raiz
  try {
    & .\gradlew.bat :androidApp:assembleRelease
    if ($LASTEXITCODE -ne 0) { throw "O build de release falhou." }
  } finally { Pop-Location }
}

$apk = Join-Path $raiz 'androidApp\build\outputs\apk\release\androidApp-release.apk'
if (-not (Test-Path $apk)) { throw "APK nao encontrado: $apk" }

$tamanho = (Get-Item $apk).Length
if ($tamanho -gt 50MB) {
  throw ("APK com {0:N1} MB passa do limite de 50 MB por arquivo do plano gratuito." -f ($tamanho / 1MB))
}
$sha256 = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
$arquivo = "lrfit-$versao-$codigo.apk"

function Enviar([string]$nome, [bool]$sobrescrever) {
  $h = $cab.Clone()
  $h['x-upsert'] = if ($sobrescrever) { 'true' } else { 'false' }
  $h['cache-control'] = if ($sobrescrever) { 'max-age=60' } else { 'max-age=31536000' }
  Invoke-RestMethod -Method Post -Headers $h -ContentType 'application/vnd.android.package-archive' `
    -InFile $apk -Uri "$supabaseUrl/storage/v1/object/apk/$nome" | Out-Null
}

Write-Host "Enviando $arquivo ($([math]::Round($tamanho / 1MB, 1)) MB)..."
Enviar $arquivo $false
Enviar 'lrfit.apk' $true

$linha = @{
  plataforma  = 'android'
  codigo      = $codigo
  nome        = $versao
  arquivo     = $arquivo
  sha256      = $sha256
  tamanho     = $tamanho
  notas       = if ($Notas) { $Notas } else { $null }
  obrigatoria = [bool]$Obrigatoria
} | ConvertTo-Json

$hIns = $cab.Clone(); $hIns['Prefer'] = 'return=minimal'
Invoke-RestMethod -Method Post -Headers $hIns -ContentType 'application/json; charset=utf-8' `
  -Body ([System.Text.Encoding]::UTF8.GetBytes($linha)) -Uri "$supabaseUrl/rest/v1/versao_app" | Out-Null

Write-Host ""
Write-Host "Publicado: $versao (codigo $codigo)$(if ($Obrigatoria) { ', obrigatoria' })"
Write-Host "SHA-256:   $sha256"
Write-Host "Link fixo para a primeira instalacao:"
Write-Host "  $supabaseUrl/storage/v1/object/public/apk/lrfit.apk"
