$ErrorActionPreference = 'Stop'

Push-Location $PSScriptRoot
try {
    $composeJson = & docker compose config --format json
    if ($LASTEXITCODE -ne 0) {
        throw 'No se pudo leer la configuración de Docker Compose.'
    }
    $compose = ($composeJson -join "`n") | ConvertFrom-Json
    $projectName = $compose.name
    if ([string]::IsNullOrWhiteSpace($projectName)) {
        throw 'Docker Compose no informó el nombre del proyecto; se cancela para proteger otros volúmenes.'
    }

    $sqlVolumeKeys = @(
        'myf_auth_sql_data',
        'myf_product_sql_data',
        'myf_inventory_sql_data',
        'myf_sales_sql_data',
        'myf_alert_sql_data',
        'myf_report_sql_data'
    )

    $volumesToRemove = foreach ($key in $sqlVolumeKeys) {
        $volumeProperty = $compose.volumes.PSObject.Properties[$key]
        if ($null -eq $volumeProperty) {
            throw "No se encontró el volumen esperado '$key' en docker-compose.yml. No se borró ningún volumen."
        }
        $resolvedName = $volumeProperty.Value.name
        if ([string]::IsNullOrWhiteSpace($resolvedName)) {
            $resolvedName = "${projectName}_$key"
        }
        $resolvedName
    }

    Write-Host 'Deteniendo el proyecto MYF...'
    & docker compose down
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo detener Docker Compose.' }

    foreach ($volumeName in $volumesToRemove) {
        & docker volume inspect $volumeName *> $null
        if ($LASTEXITCODE -eq 0) {
            Write-Host "Eliminando datos SQL: $volumeName"
            & docker volume rm $volumeName
            if ($LASTEXITCODE -ne 0) { throw "No se pudo eliminar el volumen SQL '$volumeName'." }
        }
    }

    Write-Host 'Reconstruyendo e inicializando las seis bases desde cero...'
    & docker compose up -d --build
    if ($LASTEXITCODE -ne 0) {
        Write-Host 'Docker Compose detuvo el arranque. Logs de los inicializadores:'
        & docker compose logs --no-color db-init-auth db-init-product db-init-inventory db-init-sales db-init-alert db-init-report
        & docker compose ps -a
        throw 'Falló uno de los inicializadores. Corrige el error mostrado y vuelve a ejecutar docker compose up -d --build; no es necesario borrar los volúmenes otra vez.'
    }

    Write-Host 'Reinicio solicitado. Estado de servicios:'
    & docker compose ps -a
    Write-Host 'Si algún db-init aparece con salida distinta de 0, revisa: docker compose logs db-init-auth db-init-product db-init-inventory db-init-sales db-init-alert db-init-report'
}
finally {
    Pop-Location
}
