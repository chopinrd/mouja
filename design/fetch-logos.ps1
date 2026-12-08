# Downloads a logo for every Moroccan station listed on Radio Browser into app/src/main/assets/logos/.
# Order of preference: official logos in design/covers (picked by hand), the directory's favicon,
# then the station homepage's og:image or first "logo" image. ICO files are skipped (Android can't decode them).
param([switch]$Force)
$ErrorActionPreference = 'Continue'
$root = Split-Path $PSScriptRoot
$out = Join-Path $root 'app\src\main\assets\logos'
New-Item -ItemType Directory -Force $out | Out-Null

function Get-Key([string]$name) {
    $n = $name -replace '^(MA|MRC):-\s*', '' -replace '\(\d+\s*kbps\)', '' -replace '[©®™]', ''
    $k = ($n.ToLower() -replace '[^a-z0-9]', '')
    if ($k.StartsWith('radio')) { $k = $k.Substring(5) }
    return $k
}

function Save-Logo([string]$url, [string]$key) {
    if (-not $url) { return $false }
    if ($url.StartsWith('//')) { $url = 'https:' + $url }
    $tmp = Join-Path $env:TEMP "mouja-logo.bin"
    $info = curl.exe -s -L --max-time 20 -A "Mozilla/5.0 Mouja/1.0" -o $tmp -w "%{http_code}|%{content_type}|%{size_download}" $url
    $parts = $info -split '\|'
    if ($parts[0] -ne '200' -or [int]$parts[2] -lt 600) { return $false }
    $ext = switch -regex ($parts[1]) { 'png' { '.png' } 'jpe?g' { '.jpg' } 'webp' { '.webp' } 'gif' { '.gif' } default { $null } }
    if (-not $ext) { return $false }
    Get-ChildItem $out -Filter "$key.*" | Remove-Item -Force
    Copy-Item $tmp (Join-Path $out "$key$ext") -Force
    return $true
}

# Hand-picked official logos (see design/covers).
$official = @{
    'mars' = 'logo-radiomars.png'; 'aswat' = 'logo-aswat.png'; 'aswatfm' = 'logo-aswat.png'; 'medradio' = 'logo-medradio.png'
    'capradio' = 'logo-capradio.png'; 'chadafm' = 'logo-chada.png'
}
$covers = Join-Path $root 'design\covers'
$res = Join-Path $root 'app\src\main\res\drawable-nodpi'
$bundled = @{ 'medi1' = 'logo_medi1.png'; 'hit' = 'logo_hitradio.png'; 'hitmaroc' = 'logo_hitradio.png' }

$list = curl.exe -s --max-time 40 -A "Mouja/1.0" "https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/MA?hidebroken=true&order=votes&reverse=true" | ConvertFrom-Json
$seen = @{}
$report = foreach ($s in $list) {
    $key = Get-Key $s.name
    if (-not $key -or $seen.ContainsKey($key)) { continue }
    $seen[$key] = 1
    $existing = Get-ChildItem $out -Filter "$key.*" -ErrorAction SilentlyContinue
    if ($existing -and -not $Force) { "$key : kept"; continue }
    $ok = $false; $src = ''
    if ($official.ContainsKey($key)) { Copy-Item (Join-Path $covers $official[$key]) (Join-Path $out "$key.png") -Force; $ok = $true; $src = 'official' }
    elseif ($bundled.ContainsKey($key)) { Copy-Item (Join-Path $res $bundled[$key]) (Join-Path $out "$key.png") -Force; $ok = $true; $src = 'bundled' }
    if (-not $ok -and $s.favicon -and $s.favicon -notmatch '\.ico(\?|$)') { $ok = Save-Logo $s.favicon $key; $src = 'favicon' }
    if (-not $ok -and $s.homepage) {
        $h = curl.exe -s -L --max-time 20 -A "Mozilla/5.0" $s.homepage | Out-String
        $og = [regex]::Match($h, '(?i)<meta[^>]+property="og:image"[^>]+content="([^"]+)"').Groups[1].Value
        if ($og) { $ok = Save-Logo $og $key; $src = 'og:image' }
        if (-not $ok) {
            $logo = [regex]::Match($h, '(?i)(https?:)?//[^"''\s>]+?logo[^"''\s>]*?\.(png|jpe?g|webp)').Value
            if ($logo) { $ok = Save-Logo $logo $key; $src = 'site logo' }
        }
    }
    "{0} : {1}" -f $key, $(if ($ok) { $src } else { 'MISSING' })
}
$report
"--- missing: " + (($report | Where-Object { $_ -like '*MISSING' }) -join ', ')
