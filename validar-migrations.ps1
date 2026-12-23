[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$DatabaseName = 'nexo_db_teste'
$ProductionDatabaseName = 'nexo_db'
$DatabaseUser = if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME_TEST)) { 'postgres' } else { $env:DB_USERNAME_TEST }
$DatabasePort = if ([string]::IsNullOrWhiteSpace($env:NEXO_POSTGRES_PORT)) { '5432' } else { $env:NEXO_POSTGRES_PORT }

if ($DatabaseName -eq $ProductionDatabaseName) {
    throw 'Proteção acionada: o script não pode usar o banco operacional.'
}
if ($DatabasePort -notmatch '^\d+$' -or [int]$DatabasePort -lt 1 -or [int]$DatabasePort -gt 65535) {
    throw "Porta PostgreSQL inválida: $DatabasePort. Use um número entre 1 e 65535."
}

$postgresBin = Join-Path $env:ProgramFiles 'PostgreSQL\18\bin'
$psql = Get-Command psql -ErrorAction SilentlyContinue
$dropdb = Get-Command dropdb -ErrorAction SilentlyContinue
$createdb = Get-Command createdb -ErrorAction SilentlyContinue
if (-not $psql -and (Test-Path (Join-Path $postgresBin 'psql.exe'))) {
    $psql = Get-Item (Join-Path $postgresBin 'psql.exe')
}
if (-not $dropdb -and (Test-Path (Join-Path $postgresBin 'dropdb.exe'))) {
    $dropdb = Get-Item (Join-Path $postgresBin 'dropdb.exe')
}
if (-not $createdb -and (Test-Path (Join-Path $postgresBin 'createdb.exe'))) {
    $createdb = Get-Item (Join-Path $postgresBin 'createdb.exe')
}
$maven = Get-Item (Join-Path $PSScriptRoot 'mvnw.cmd') -ErrorAction SilentlyContinue
if (-not $psql -or -not $dropdb -or -not $createdb -or -not $maven) {
    throw 'Pré-requisitos ausentes: instale PostgreSQL client tools (psql, dropdb, createdb) e Maven Wrapper.'
}
$psqlPath = if ($psql.Source) { $psql.Source } else { $psql.FullName }
$dropdbPath = if ($dropdb.Source) { $dropdb.Source } else { $dropdb.FullName }
$createdbPath = if ($createdb.Source) { $createdb.Source } else { $createdb.FullName }
$mavenPath = if ($maven.Source) { $maven.Source } else { $maven.FullName }

if (-not [string]::IsNullOrWhiteSpace($env:DB_PASSWORD_TEST)) {
    $env:PGPASSWORD = $env:DB_PASSWORD_TEST
}
$env:PGHOST = 'localhost'
$env:PGPORT = $DatabasePort
$env:NEXO_MIGRATION_VALIDATION_PORT = $DatabasePort

& $psqlPath -X -w -A -t -v ON_ERROR_STOP=1 --username $DatabaseUser --dbname postgres -c 'SELECT 1'
if ($LASTEXITCODE -ne 0) {
    throw "Falha ao conectar ao PostgreSQL local para preparar somente $DatabaseName (código $LASTEXITCODE)."
}

$javaHome = $env:JAVA_HOME
$javaVersion = if (-not [string]::IsNullOrWhiteSpace($javaHome) -and (Test-Path (Join-Path $javaHome 'bin/java.exe'))) {
    (& (Join-Path $javaHome 'bin/java.exe') --version | Out-String)
} else { '' }
if ($javaVersion -notmatch 'version "25\.') {
    $jdkRoot = Join-Path $env:ProgramFiles 'Java'
    $jdk = Get-ChildItem -Path $jdkRoot -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $jdk) {
        throw 'JDK 25 não encontrado. Configure JAVA_HOME para um JDK 25 antes de executar.'
    }
    $env:JAVA_HOME = $jdk.FullName
    $env:Path = "$($jdk.FullName)\bin;$env:Path"
}

Write-Host "Recriando somente o banco temporário $DatabaseName..."
& $dropdbPath --if-exists --force --no-password --username $DatabaseUser $DatabaseName
if ($LASTEXITCODE -ne 0) {
    throw "dropdb falhou ao limpar $DatabaseName (código $LASTEXITCODE)."
}
& $createdbPath --no-password --username $DatabaseUser --owner $DatabaseUser $DatabaseName
if ($LASTEXITCODE -ne 0) {
    throw "createdb falhou ao criar $DatabaseName (código $LASTEXITCODE)."
}

$env:NEXO_MIGRATION_VALIDATION_DB = $DatabaseName
$logFile = Join-Path $env:TEMP 'nexo-validar-migrations.log'
$localRepository = Join-Path $PSScriptRoot 'target\maven-repository'
Write-Host 'Executando Flyway e verificações de schema pelo teste integrado...'
Push-Location $PSScriptRoot
try {
    & $mavenPath "-Dmaven.repo.local=$localRepository" '-Dtest=FlywayCleanMigrationIntegrationTest' `
        '-Dspring.profiles.active=test' 'test' 2>&1 |
        Tee-Object -FilePath $logFile
    $mavenExitCode = $LASTEXITCODE
} finally {
    Pop-Location
}

if ($mavenExitCode -ne 0) {
    $diagnostico = Get-Content $logFile |
        Select-String -Pattern '(?i)migration .* failed|failed to execute|sql state|caused by:|\[error\]' |
        Select-Object -Last 20
    Write-Host "ERRO: validação falhou (código Maven $mavenExitCode)." -ForegroundColor Red
    if ($diagnostico) {
        $diagnostico | ForEach-Object { Write-Host $_.Line -ForegroundColor Red }
    } else {
        Get-Content $logFile -Tail 30 | ForEach-Object { Write-Host $_ -ForegroundColor Red }
    }
    exit $mavenExitCode
}

Write-Host "OK: migrations V1 até V10 aplicadas em $DatabaseName; FK e admin verificados." -ForegroundColor Green
