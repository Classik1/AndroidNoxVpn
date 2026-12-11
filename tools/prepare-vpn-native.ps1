$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root = Split-Path $PSScriptRoot -Parent
$cache = Join-Path $root '.native-cache'
New-Item -ItemType Directory -Force $cache | Out-Null
$items = @(
    @{ Abi='arm64-v8a'; Name='libxray.so'; File='Xray-android-arm64-v8a.zip'; Entry='xray'
       Url='https://github.com/XTLS/Xray-core/releases/download/v26.11.9/Xray-android-arm64-v8a.zip'
       ArchiveHash='edcefc25b9b3195b11e18624c8269a969d6aabc39c6298a9a5ab29de15d46f3b'
       Hash='dbfe83c136ebb58635f5ad4e21d1df077473aa6fc4bfa1b7ee193516d0af8255' },
    @{ Abi='x86_64'; Name='libxray.so'; File='Xray-android-amd64.zip'; Entry='xray'
       Url='https://github.com/XTLS/Xray-core/releases/download/v26.11.9/Xray-android-amd64.zip'
       ArchiveHash='48c266cdb9660dade968814e2f91d84e6aff534b7c3762ca3e385fb8aa475bd8'
       Hash='63ba44d391e1bfd4061fad9584ed171671b5928b91128001bf4921e8cb9b46aa' },
    @{ Abi='arm64-v8a'; Name='libtun2socks.so'; File='v2rayNG_1.9.46_arm64-v8a.apk'; Entry='lib/arm64-v8a/libtun2socks.so'
       Url='https://github.com/2dust/v2rayNG/releases/download/1.9.46/v2rayNG_1.9.46_arm64-v8a.apk'
       ArchiveHash='249c6d95d1377992520b07c640c35d2844404645238a2ba6e1206e3b65fcfe9d'
       Hash='0a4f55221fce660527afbcc07ff93a34f4df61b903967595a92a48ada13e21a4' },
    @{ Abi='x86_64'; Name='libtun2socks.so'; File='v2rayNG_1.9.46_x86_64.apk'; Entry='lib/x86_64/libtun2socks.so'
       Url='https://github.com/2dust/v2rayNG/releases/download/1.9.46/v2rayNG_1.9.46_x86_64.apk'
       ArchiveHash='92b001f10ffc993ac5232fe24ad2eee93e3188a5ceb561ff48372a24e5a7e1fd'
       Hash='2a11c3e5599a4c84ede48adf483ae0aa6219448f893e5198de39c9460d0177f2' }
)
foreach ($item in $items) {
    $directory = Join-Path $root "vpn/src/main/jniLibs/$($item.Abi)"
    New-Item -ItemType Directory -Force $directory | Out-Null
    $target = Join-Path $directory $item.Name
    if ((Test-Path $target) -and (Get-FileHash $target -Algorithm SHA256).Hash.ToLowerInvariant() -eq $item.Hash) {
        Write-Output "Verified $($item.Abi)/$($item.Name)"
        continue
    }
    $archive = Join-Path $cache $item.File
    if (!(Test-Path $archive) -or (Get-FileHash $archive -Algorithm SHA256).Hash.ToLowerInvariant() -ne $item.ArchiveHash) {
        # Keep normal TLS certificate validation; tolerate an offline Windows revocation server.
        & curl.exe --ssl-revoke-best-effort --fail --location --retry 2 --silent --show-error --output "$archive.download" $item.Url
        if ($LASTEXITCODE -ne 0) { throw "Download failed: $($item.File)" }
        if ((Get-FileHash "$archive.download" -Algorithm SHA256).Hash.ToLowerInvariant() -ne $item.ArchiveHash) {
            throw "Downloaded archive hash mismatch: $($item.File)"
        }
        Move-Item -Force "$archive.download" $archive
    }
    if ((Get-FileHash $archive -Algorithm SHA256).Hash.ToLowerInvariant() -ne $item.ArchiveHash) {
        throw "Archive hash mismatch: $archive. Remove the incomplete cache file and retry."
    }
    $zip = [IO.Compression.ZipFile]::OpenRead($archive)
    try {
        $entry = $zip.GetEntry($item.Entry)
        if ($null -eq $entry) { throw "Missing $($item.Entry)" }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
    } finally { $zip.Dispose() }
    if ((Get-FileHash $target -Algorithm SHA256).Hash.ToLowerInvariant() -ne $item.Hash) {
        throw "Binary hash mismatch: $target"
    }
    Write-Output "Prepared $($item.Abi)/$($item.Name)"
}
