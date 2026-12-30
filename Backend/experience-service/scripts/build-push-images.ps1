<#
.SYNOPSIS
  Construit les images Docker de experience-service et notification-service, et les pousse sur demande.

.DESCRIPTION
  Les noms d'image viennent du docker-compose.yml racine :
    <DOCKERHUB_USER>/hiddenpath-experience-service:<TAG>
    <DOCKERHUB_USER>/hiddenpath-notification-service:<TAG>
  DOCKERHUB_USER et TAG sont lus dans les parametres, sinon dans l'environnement, sinon dans le fichier .env racine.
  Rien n'est pousse sans le commutateur -Push (et un "docker login" fait au prealable).

.EXAMPLE
  .\Backend\experience-service\scripts\build-push-images.ps1
  .\Backend\experience-service\scripts\build-push-images.ps1 -Tag 1.1.0 -Push
#>
param(
  [string]$User,
  [string]$Tag,
  [switch]$Push
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
$services = @('experience-service', 'notification-service')

function Read-DotEnv([string]$name) {
  $file = Join-Path $root '.env'
  if (-not (Test-Path $file)) { return $null }
  $line = Get-Content $file | Where-Object { $_ -match "^\s*$name\s*=" } | Select-Object -Last 1
  if ($line) { return ($line -split '=', 2)[1].Trim() }
  return $null
}

if (-not $User) { $User = $env:DOCKERHUB_USER }
if (-not $User) { $User = Read-DotEnv 'DOCKERHUB_USER' }
if (-not $User) { throw 'DOCKERHUB_USER introuvable : passez -User ou renseignez-le dans .env.' }
if (-not $Tag) { $Tag = $env:TAG }
if (-not $Tag) { $Tag = Read-DotEnv 'TAG' }
if (-not $Tag) { $Tag = '1.0.0' }

$env:DOCKERHUB_USER = $User
$env:TAG = $Tag
Push-Location $root
try {
  Write-Host "Construction de $($services -join ', ') pour $User avec le tag $Tag"
  docker compose build @services
  if ($LASTEXITCODE -ne 0) { throw 'La construction a echoue.' }

  foreach ($service in $services) {
    $image = "$User/hiddenpath-${service}:$Tag"
    $id = docker image inspect $image --format '{{.Id}}'
    if ($LASTEXITCODE -ne 0) { throw "Image absente apres la construction : $image" }
    Write-Host "ok  $image  $id"
  }

  if ($Push) {
    docker compose push @services
    if ($LASTEXITCODE -ne 0) { throw 'Le push a echoue (docker login fait ?).' }
    Write-Host 'Images poussees.'
  } else {
    Write-Host 'Images construites, rien n''a ete pousse (ajoutez -Push pour publier).'
  }
} finally {
  Pop-Location
}
