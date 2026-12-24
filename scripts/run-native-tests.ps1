# Repeatable native regression tests for Windows + MSYS2 g++ + JDK JNI headers.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $env:TEMP "pcp-native-tests"
New-Item -ItemType Directory -Force -Path $out | Out-Null

function Invoke-Native([string]$label, [string[]]$arguments) {
    & g++ @arguments
    if ($LASTEXITCODE -ne 0) { throw "$label compile failed ($LASTEXITCODE)" }
    & (Join-Path $out "$label.exe")
    if ($LASTEXITCODE -ne 0) { throw "$label failed ($LASTEXITCODE)" }
}

$scriptSources = (Get-ChildItem (Join-Path $root "libs/script/src/*.cpp")).FullName
$daily = (Join-Path $root "libs/script/tests/data/daily.rgba").Replace('\', '/')
Invoke-Native "script_tests" (@(
    "-std=c++17", "-O2", "-pthread", "-I", (Join-Path $root "libs/script/include"),
    ('-DTEST_DAILY_RAW=\"' + $daily + '\"')
) + $scriptSources + @(
    (Join-Path $root "libs/script/tests/ScriptTests.cpp"),
    "-o", (Join-Path $out "script_tests.exe")
))

$converterSources = @(
    (Get-ChildItem (Join-Path $root "libs/common/src/*.cpp")).FullName
) + @(
    (Get-ChildItem (Join-Path $root "libs/rton/src/*.cpp")).FullName
) + @(
    (Get-ChildItem (Join-Path $root "libs/hotupdate/src/*.cpp")).FullName
)
Invoke-Native "converter_tests" (@(
    "-std=c++17", "-O2", "-Wall", "-Wextra",
    "-I", (Join-Path $root "libs/common/include"),
    "-I", (Join-Path $root "libs/rton/include"),
    "-I", (Join-Path $root "libs/hotupdate/include"),
    (Join-Path $root "libs/common/tests/ConverterTests.cpp")
) + $converterSources + @(
    "-lz", "-o", (Join-Path $out "converter_tests.exe")
))

$javaExe = (Get-Command java).Source
$javaHome = Split-Path -Parent (Split-Path -Parent $javaExe)
$cppRoot = Join-Path $root "apps/android/app/src/main/cpp"
Invoke-Native "jni_progress_tests" @(
    "-std=c++17", "-O2", "-Wall", "-Wextra",
    "-I", $cppRoot,
    "-I", (Join-Path $javaHome "include"),
    "-I", (Join-Path $javaHome "include/win32"),
    (Join-Path $cppRoot "JniUtils.cpp"),
    (Join-Path $cppRoot "tests/JniProgressTests.cpp"),
    "-o", (Join-Path $out "jni_progress_tests.exe")
)

Write-Host "all native tests passed"
