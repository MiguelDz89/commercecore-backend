param(
    [Parameter(Mandatory)]
    [ValidateSet('provision', 'start')]
    [string] $Mode,

    [string] $PackageDir = (Join-Path $PSScriptRoot '../target/quarkus-app')
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path -LiteralPath $PackageDir).Path
$jar = (Resolve-Path -LiteralPath (Join-Path $root 'quarkus-run.jar')).Path
$classPath = @('app/*', 'lib/main/*', 'lib/boot/*') |
    ForEach-Object { Join-Path $root $_ }
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java' } else { 'java' }

& $java -cp ($classPath -join [IO.Path]::PathSeparator) com.commercecore.diaz.platform.database.DatabaseStartup $Mode $jar
exit $LASTEXITCODE
