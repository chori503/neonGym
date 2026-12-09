<#
.SYNOPSIS
  Neon Gym - Obtiene las métricas de validación ejecutando las pruebas reales.
.DESCRIPTION
  1. mvnw clean verify: todas las pruebas + cobertura JaCoCo. Lee los reportes de
     Surefire (XML) y JaCoCo (CSV) y calcula el porcentaje de pruebas superadas.
  2. mvnw test -Pmetrics: tiempos de respuesta de las operaciones principales.
  3. Arranca el .jar N veces contra el PostgreSQL de docker-compose y lee el
     tiempo de inicio que informa Spring Boot ("Started ... in X seconds").
  Resultado: target\metricas\resumen.md (y archivos .csv de detalle).
  Ningún valor se escribe a mano: todo se obtiene de la ejecución.
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\medir-metricas.ps1 -Inicios 5
#>
param(
    [int]$Inicios = 5,
    [switch]$OmitirRendimiento,
    [switch]$OmitirInicio
)

# 'Continue': en PowerShell 5.1, con 'Stop', la salida de error de programas externos
# (p. ej. java -version escribe en stderr) se trataría como error fatal. Los fallos se
# detectan explícitamente con $LASTEXITCODE y throw.
$ErrorActionPreference = 'Continue'
$inv = [System.Globalization.CultureInfo]::InvariantCulture
$raiz = Split-Path $PSScriptRoot -Parent
Set-Location $raiz
$salida = Join-Path $raiz 'target\metricas'

function Write-Paso($texto) { Write-Host ''; Write-Host "== $texto ==" -ForegroundColor Cyan }
function Format-Num($valor, $decimales = 1) { return $valor.ToString("F$decimales", $inv) }

if (-not $env:JAVA_HOME) { throw 'JAVA_HOME no está definido. Configure el JDK 21.' }
docker info *> $null
if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop no está en ejecución (lo requieren Testcontainers y la base de datos).' }

$md = New-Object System.Collections.Generic.List[string]
$md.Add('# Resumen de métricas de validación')
$md.Add('')
$md.Add("- Fecha: $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss'))")
$javaVersion = (& "$env:JAVA_HOME\bin\java.exe" -version 2>&1 | Select-Object -First 1).ToString()
$md.Add("- Java: $javaVersion")
$md.Add("- Sistema: $((Get-CimInstance Win32_OperatingSystem).Caption)")
$cpu = (Get-CimInstance Win32_Processor | Select-Object -First 1)
$md.Add("- CPU: $($cpu.Name.Trim()) ($($cpu.NumberOfLogicalProcessors) hilos)")
$md.Add("- Memoria: $([math]::Round((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB, 1)) GB")
$md.Add("- Docker: $((docker version --format '{{.Server.Version}}') 2>$null)")
# Condiciones de energía: influyen en los tiempos medidos (un plan de ahorro limita el CPU)
$plan = ((powercfg /getactivescheme) -replace '^.*\((.*)\)\s*$', '$1')
$bateria = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
$energia = if (-not $bateria) { 'sin batería (equipo de escritorio)' } elseif ($bateria.BatteryStatus -eq 1) { 'funcionando con BATERÍA' } else { 'conectado a la corriente' }
$md.Add("- Energía: plan '$plan', $energia")
$md.Add('')

# ---------------------------------------------------------------- 1. Pruebas y cobertura
Write-Paso '1/3 Pruebas unitarias y de integración + cobertura (mvnw clean verify)'
$reloj = [Diagnostics.Stopwatch]::StartNew()
& .\mvnw.cmd -B -q clean verify
$codigoVerify = $LASTEXITCODE
$reloj.Stop()
New-Item -ItemType Directory -Force $salida | Out-Null

$suites = Get-ChildItem 'target\surefire-reports\TEST-*.xml' | ForEach-Object { ([xml](Get-Content $_.FullName -Raw)).testsuite }
$total = ($suites | Measure-Object -Property tests -Sum).Sum
$fallos = ($suites | ForEach-Object { [int]$_.failures } | Measure-Object -Sum).Sum
$errores = ($suites | ForEach-Object { [int]$_.errors } | Measure-Object -Sum).Sum
$omitidas = ($suites | ForEach-Object { [int]$_.skipped } | Measure-Object -Sum).Sum
$ejecutadas = $total - $omitidas
$exitosas = $ejecutadas - $fallos - $errores
$porcentaje = if ($ejecutadas -gt 0) { 100.0 * $exitosas / $ejecutadas } else { 0 }
$tiempoPruebas = ($suites | ForEach-Object { [double]::Parse($_.time, $inv) } | Measure-Object -Sum).Sum

$md.Add('## 1. Pruebas automatizadas')
$md.Add('')
$md.Add('| Indicador | Valor |')
$md.Add('|---|---:|')
$md.Add("| Pruebas ejecutadas | $ejecutadas |")
$md.Add("| Exitosas | $exitosas |")
$md.Add("| Fallidas | $fallos |")
$md.Add("| Con error | $errores |")
$md.Add("| Omitidas | $omitidas |")
$md.Add("| **Porcentaje de éxito** | **$(Format-Num $porcentaje 2) %** |")
$md.Add("| Tiempo de las pruebas (suma de suites) | $(Format-Num $tiempoPruebas 1) s |")
$md.Add("| Tiempo total de ``mvnw clean verify`` (compilación + pruebas + empaquetado) | $(Format-Num $reloj.Elapsed.TotalSeconds 1) s |")
$md.Add("| Resultado del build | $(if ($codigoVerify -eq 0) { 'BUILD SUCCESS' } else { "FALLÓ (código $codigoVerify)" }) |")
$md.Add('')
$md.Add('| Clase de prueba | Pruebas | Fallidas | Errores | Tiempo (s) |')
$md.Add('|---|---:|---:|---:|---:|')
$csvPruebas = New-Object System.Collections.Generic.List[string]
$csvPruebas.Add('clase,pruebas,fallidas,errores,omitidas,tiempo_s')
foreach ($s in ($suites | Sort-Object name)) {
    $corto = $s.name -replace '^com\.neongym\.', ''
    $md.Add("| $corto | $($s.tests) | $($s.failures) | $($s.errors) | $($s.time) |")
    $csvPruebas.Add("$($s.name),$($s.tests),$($s.failures),$($s.errors),$($s.skipped),$($s.time)")
}
$csvPruebas | Out-File (Join-Path $salida 'pruebas.csv') -Encoding utf8
$md.Add('')

$jacocoCsv = 'target\site\jacoco\jacoco.csv'
if (Test-Path $jacocoCsv) {
    $filas = Import-Csv $jacocoCsv
    function Get-Cobertura($cubiertas, $perdidas) {
        $t = $cubiertas + $perdidas; if ($t -eq 0) { return 0 } return 100.0 * $cubiertas / $t
    }
    $lc = ($filas | ForEach-Object { [int]$_.LINE_COVERED } | Measure-Object -Sum).Sum
    $lm = ($filas | ForEach-Object { [int]$_.LINE_MISSED } | Measure-Object -Sum).Sum
    $bc = ($filas | ForEach-Object { [int]$_.BRANCH_COVERED } | Measure-Object -Sum).Sum
    $bm = ($filas | ForEach-Object { [int]$_.BRANCH_MISSED } | Measure-Object -Sum).Sum
    $ic = ($filas | ForEach-Object { [int]$_.INSTRUCTION_COVERED } | Measure-Object -Sum).Sum
    $im = ($filas | ForEach-Object { [int]$_.INSTRUCTION_MISSED } | Measure-Object -Sum).Sum
    $md.Add('## 2. Cobertura de código (JaCoCo)')
    $md.Add('')
    $md.Add('| Métrica | Cubiertas / total | Cobertura |')
    $md.Add('|---|---:|---:|')
    $md.Add("| Líneas | $lc / $($lc + $lm) | $(Format-Num (Get-Cobertura $lc $lm)) % |")
    $md.Add("| Ramas (if/switch) | $bc / $($bc + $bm) | $(Format-Num (Get-Cobertura $bc $bm)) % |")
    $md.Add("| Instrucciones | $ic / $($ic + $im) | $(Format-Num (Get-Cobertura $ic $im)) % |")
    $md.Add('')
    $md.Add('| Paquete | Líneas | Ramas |')
    $md.Add('|---|---:|---:|')
    foreach ($g in ($filas | Group-Object PACKAGE | Sort-Object Name)) {
        $plc = ($g.Group | ForEach-Object { [int]$_.LINE_COVERED } | Measure-Object -Sum).Sum
        $plm = ($g.Group | ForEach-Object { [int]$_.LINE_MISSED } | Measure-Object -Sum).Sum
        $pbc = ($g.Group | ForEach-Object { [int]$_.BRANCH_COVERED } | Measure-Object -Sum).Sum
        $pbm = ($g.Group | ForEach-Object { [int]$_.BRANCH_MISSED } | Measure-Object -Sum).Sum
        $ramas = if (($pbc + $pbm) -eq 0) { 'n/a' } else { "$(Format-Num (Get-Cobertura $pbc $pbm)) %" }
        $md.Add("| $($g.Name) | $(Format-Num (Get-Cobertura $plc $plm)) % | $ramas |")
    }
    $md.Add('')
}

if ($codigoVerify -ne 0) {
    $md | Out-File (Join-Path $salida 'resumen.md') -Encoding utf8
    throw "mvnw clean verify falló (código $codigoVerify). Revise target\surefire-reports. Resumen parcial en $salida\resumen.md"
}
$jar = Get-ChildItem 'target\neongym-*.jar' | Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1

# ---------------------------------------------------------------- 2. Tiempos de respuesta
if (-not $OmitirRendimiento) {
    Write-Paso '2/3 Tiempos de respuesta (mvnw test -Pmetrics)'
    & .\mvnw.cmd -B -q test -Pmetrics
    if ($LASTEXITCODE -ne 0) { throw 'La medición de tiempos de respuesta falló.' }
    $md.Add('## 3. ' + ((Get-Content 'target\metricas\tiempos-respuesta.md' -Encoding UTF8 | Select-Object -First 1) -replace '^# ', ''))
    $md.AddRange([string[]](Get-Content 'target\metricas\tiempos-respuesta.md' -Encoding UTF8 | Select-Object -Skip 1))
    $md.Add('')
}

# ---------------------------------------------------------------- 3. Tiempo de inicio
if (-not $OmitirInicio) {
    Write-Paso "3/3 Tiempo de inicio de la aplicación ($Inicios arranques)"
    $estado = (docker inspect --format '{{.State.Health.Status}}' neongym-postgres 2>$null)
    if ($estado -ne 'healthy') { throw 'PostgreSQL de docker-compose no está en ejecución. Ejecute iniciar-db.cmd primero.' }

    $patron = 'Started NeonGymApplication in ([\d.]+) seconds \(process running for ([\d.]+)\)'
    $muestras = @()
    for ($i = 1; $i -le $Inicios; $i++) {
        $log = Join-Path $salida "inicio-$i.log"
        $proc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList '-jar', "`"$($jar.FullName)`"", '--server.port=0' `
            -RedirectStandardOutput $log -RedirectStandardError "$log.err" -PassThru -WindowStyle Hidden
        $limite = (Get-Date).AddSeconds(120); $m = $null
        while ((Get-Date) -lt $limite -and -not $m) {
            Start-Sleep -Milliseconds 300
            $contenido = if (Test-Path $log) { Get-Content $log -Raw -ErrorAction SilentlyContinue } else { $null }
            if ($contenido) { $m = [regex]::Match($contenido, $patron); if (-not $m.Success) { $m = $null } }
            if ($proc.HasExited) { break }
        }
        if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force; $proc.WaitForExit() }
        if (-not $m) { throw "El arranque $i no terminó correctamente. Revise $log" }
        $spring = [double]::Parse($m.Groups[1].Value, $inv); $jvm = [double]::Parse($m.Groups[2].Value, $inv)
        Write-Host ("  Arranque {0}: Spring {1} s, proceso {2} s" -f $i, $spring, $jvm)
        $muestras += [pscustomobject]@{ n = $i; spring = $spring; proceso = $jvm }
    }
    $muestras | Export-Csv (Join-Path $salida 'inicio.csv') -NoTypeInformation -Encoding UTF8
    $s = $muestras | Measure-Object -Property spring -Average -Minimum -Maximum
    $p = $muestras | Measure-Object -Property proceso -Average -Minimum -Maximum
    $md.Add('## 4. Tiempo de inicio de la aplicación')
    $md.Add('')
    $md.Add("Arranque del ``.jar`` empaquetado contra el PostgreSQL de docker-compose (esquema ya migrado), $Inicios veces.")
    $md.Add('"Spring" = tiempo informado por Spring Boot hasta la aplicación lista; "Proceso" = desde que arranca la JVM.')
    $md.Add('')
    $md.Add('| Arranque | Spring (s) | Proceso JVM (s) |')
    $md.Add('|---:|---:|---:|')
    foreach ($x in $muestras) { $md.Add("| $($x.n) | $(Format-Num $x.spring 3) | $(Format-Num $x.proceso 3) |") }
    $md.Add("| **Promedio** | **$(Format-Num $s.Average 3)** | **$(Format-Num $p.Average 3)** |")
    $md.Add("| Mínimo | $(Format-Num $s.Minimum 3) | $(Format-Num $p.Minimum 3) |")
    $md.Add("| Máximo | $(Format-Num $s.Maximum 3) | $(Format-Num $p.Maximum 3) |")
    $md.Add('')
}

$archivo = Join-Path $salida 'resumen.md'
$md | Out-File $archivo -Encoding utf8
Write-Paso "Listo: $archivo"
Get-Content $archivo -Encoding UTF8 | Select-Object -First 25 | ForEach-Object { Write-Host $_ }
