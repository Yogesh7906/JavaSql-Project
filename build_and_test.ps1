param(
    [switch]$RunDemo,
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

function Resolve-JdkTool([string]$toolName) {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\$toolName.exe"))) {
        return (Join-Path $env:JAVA_HOME "bin\$toolName.exe")
    }
    $jdkDir = Get-ChildItem "C:\Program Files\Java" -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue |
              Sort-Object Name |
              Select-Object -First 1
    if ($jdkDir -and (Test-Path (Join-Path $jdkDir.FullName "bin\$toolName.exe"))) {
        return (Join-Path $jdkDir.FullName "bin\$toolName.exe")
    }
    return $toolName
}

$javac = Resolve-JdkTool "javac"
$java = Resolve-JdkTool "java"
$h2Jar = "lib\h2-2.3.232.jar"

if (-not (Test-Path $h2Jar)) {
    throw "Missing $h2Jar"
}

if (Test-Path "out") {
    Remove-Item "out" -Recurse -Force
}
New-Item -ItemType Directory -Path "out\main" -Force | Out-Null
New-Item -ItemType Directory -Path "out\test" -Force | Out-Null

$mainSources = Get-ChildItem -Path "src\main\java" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
& $javac --release 17 -encoding UTF-8 -d "out\main" $mainSources
if ($LASTEXITCODE -ne 0) { throw "Main compilation failed" }

Copy-Item "src\main\resources\db.properties" "out\main\db.properties" -Force

if (-not $SkipTests) {
    $testSources = Get-ChildItem -Path "src\test\java" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
    & $javac --release 17 -encoding UTF-8 -cp "out\main;$h2Jar" -d "out\test" $testSources
    if ($LASTEXITCODE -ne 0) { throw "Test compilation failed" }

    & $java -cp "out\test;out\main;$h2Jar" com.orderflow.OrderFlowTestSuite
    if ($LASTEXITCODE -ne 0) { throw "Test suite failed" }
}

if ($RunDemo) {
    & $java -cp "out\main;$h2Jar" com.orderflow.Main --demo
    if ($LASTEXITCODE -ne 0) { throw "Demo execution failed" }
}
