$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot

try {
    # Il database deve essere pronto prima di avviare Spring Boot.
    docker compose up -d --wait

    if ($LASTEXITCODE -ne 0) {
        throw 'PostgreSQL non è pronto. Apri Docker Desktop e riprova.'
    }

    & .\maven.ps1 spring-boot:run
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
