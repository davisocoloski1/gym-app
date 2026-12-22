$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$env:JAVA_HOME = Join-Path $projectRoot '.tools/android-studio/jbr'
$env:ANDROID_HOME = Join-Path $projectRoot '.tools/android-sdk'
$env:GRADLE_USER_HOME = Join-Path $projectRoot '.tools/gradle-home'
$signingDirectory = Join-Path $projectRoot '.tools/release-signing'
$keyStore = Join-Path $signingDirectory 'gym-app-release.p12'
$passwordFile = Join-Path $signingDirectory 'password.dpapi'
$keyAlias = 'gym-app-release'
$buildTools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
$apksigner = Join-Path $buildTools 'apksigner.bat'
$zipalign = Join-Path $buildTools 'zipalign.exe'

Push-Location $PSScriptRoot
try {
    & .\gradlew.bat :app:assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Android release build failed.' }

    New-Item -ItemType Directory -Force -Path $signingDirectory | Out-Null
    if ((Test-Path -LiteralPath $keyStore) -xor (Test-Path -LiteralPath $passwordFile)) {
        throw 'The release key and its original protected password must both be available.'
    }
    if (-not (Test-Path -LiteralPath $passwordFile)) {
        $randomBytes = New-Object byte[] 32
        $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $generator.GetBytes($randomBytes) } finally { $generator.Dispose() }
        $securePassword = ConvertTo-SecureString ([Convert]::ToBase64String($randomBytes)) -AsPlainText -Force
        $securePassword | ConvertFrom-SecureString | Set-Content -LiteralPath $passwordFile -Encoding ASCII
        [Array]::Clear($randomBytes, 0, $randomBytes.Length)
    }
    $securePassword = (Get-Content -LiteralPath $passwordFile -Raw).Trim() | ConvertTo-SecureString
    $env:GYM_RELEASE_SIGNING_PASSWORD = [System.Net.NetworkCredential]::new('', $securePassword).Password

    if (-not (Test-Path -LiteralPath $keyStore)) {
        & $keytool -genkeypair -storetype PKCS12 -keystore $keyStore -alias $keyAlias `
            -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Gym App, O=Gym App' `
            -storepass:env GYM_RELEASE_SIGNING_PASSWORD -keypass:env GYM_RELEASE_SIGNING_PASSWORD
        if ($LASTEXITCODE -ne 0) { throw 'Release key creation failed.' }
    }

    $apkDirectory = Join-Path $PSScriptRoot 'app/build/outputs/apk/release'
    $metadata = Get-Content -LiteralPath (Join-Path $apkDirectory 'output-metadata.json') -Raw | ConvertFrom-Json
    $application = $metadata.elements[0]
    $unsignedApk = Join-Path $apkDirectory $application.outputFile
    $alignedApk = Join-Path $apkDirectory 'app-release-aligned.apk'
    $signedApk = Join-Path $apkDirectory "Gym-App-$($application.versionName).apk"

    & $zipalign -P 16 -f 4 $unsignedApk $alignedApk
    if ($LASTEXITCODE -ne 0) { throw 'APK alignment failed.' }
    & $apksigner sign --ks $keyStore --ks-key-alias $keyAlias `
        --ks-pass env:GYM_RELEASE_SIGNING_PASSWORD --key-pass env:GYM_RELEASE_SIGNING_PASSWORD `
        --v4-signing-enabled false --out $signedApk $alignedApk
    if ($LASTEXITCODE -ne 0) { throw 'APK signing failed.' }
    & $apksigner verify --verbose --print-certs $signedApk
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    & $zipalign -c -P 16 4 $signedApk
    if ($LASTEXITCODE -ne 0) { throw 'Signed APK alignment verification failed.' }
    Get-FileHash -Algorithm SHA256 -LiteralPath $signedApk
} finally {
    if (Test-Path Env:GYM_RELEASE_SIGNING_PASSWORD) {
        Remove-Item Env:GYM_RELEASE_SIGNING_PASSWORD
    }
    Pop-Location
}
