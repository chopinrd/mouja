# Renders the Android TV launcher banner (320x180dp -> 640x360px xhdpi) with the bundled fonts.
Add-Type -AssemblyName System.Drawing
$root = Split-Path $PSScriptRoot
$fontDir = Join-Path $root 'app\src\main\res\font'
$out = Join-Path $root 'app\src\main\res\drawable-xhdpi\banner.png'
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null

$pfc = New-Object System.Drawing.Text.PrivateFontCollection
$pfc.AddFontFile((Join-Path $fontDir 'fraunces_semibold.ttf'))
$pfc.AddFontFile((Join-Path $fontDir 'amiri_bold.ttf'))
$fraunces = $pfc.Families | Where-Object Name -like 'Fraunces*' | Select-Object -First 1
$amiri = $pfc.Families | Where-Object Name -like 'Amiri*' | Select-Object -First 1

$W = 640; $H = 360
$bmp = New-Object System.Drawing.Bitmap $W, $H
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAliasGridFit'
$g.Clear([System.Drawing.ColorTranslator]::FromHtml('#0A1A1C'))

function New-StarPoints($cx, $cy, $outer) {
    # PowerShell variable names are case-insensitive, so keep inner/outer names distinct.
    $inner = $outer * [Math]::Cos([Math]::PI / 4) / [Math]::Cos([Math]::PI / 8)
    $pts = for ($i = 0; $i -lt 16; $i++) {
        $a = ($i * 22.5 - 90) * [Math]::PI / 180
        $rr = if ($i % 2) { $inner } else { $outer }
        New-Object System.Drawing.PointF ([float]($cx + $rr * [Math]::Cos($a))), ([float]($cy + $rr * [Math]::Sin($a)))
    }
    return [System.Drawing.PointF[]]$pts
}

# Faint zellige pattern
$pat = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(16, 237, 230, 214)), 2
for ($y = 0; $y -le $H + 60; $y += 60) { for ($x = (($y / 60) % 2) * 30; $x -le $W + 60; $x += 60) { $g.DrawPolygon($pat, (New-StarPoints $x $y 22)) } }

# Logo (scaled from the 100-unit design)
$s = 1.9; $ox = 48; $oy = 85
$brass = [System.Drawing.ColorTranslator]::FromHtml('#C9A14A')
$g.FillPolygon((New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml('#0A1A1C'))), (New-StarPoints ($ox + 50 * $s) ($oy + 50 * $s) (46 * $s)))
$pen = New-Object System.Drawing.Pen $brass, (3.2 * $s); $pen.LineJoin = 'Round'
$g.DrawPolygon($pen, (New-StarPoints ($ox + 50 * $s) ($oy + 50 * $s) (46 * $s)))
$pen2 = New-Object System.Drawing.Pen ([System.Drawing.Color]::FromArgb(90, $brass)), (1.2 * $s); $pen2.LineJoin = 'Round'
$g.DrawPolygon($pen2, (New-StarPoints ($ox + 50 * $s) ($oy + 50 * $s) (37 * $s)))
# Wave: 4 quadratic humps (as cubic beziers), alternating up/down
$wp = New-Object System.Drawing.Drawing2D.GraphicsPath
$x0 = 26; $amp = -16
for ($k = 0; $k -lt 4; $k++) {
    $sx = $x0 + 12 * $k; $cy = 50 + $amp * $(if ($k % 2) { -1 } else { 1 })
    $p0 = New-Object System.Drawing.PointF ([float]($ox + $sx * $s)), ([float]($oy + 50 * $s))
    $p3 = New-Object System.Drawing.PointF ([float]($ox + ($sx + 12) * $s)), ([float]($oy + 50 * $s))
    $c1 = New-Object System.Drawing.PointF ([float]($ox + ($sx + 4) * $s)), ([float]($oy + (50 + ($cy - 50) * 2 / 3) * $s))
    $c2 = New-Object System.Drawing.PointF ([float]($ox + ($sx + 8) * $s)), ([float]($oy + (50 + ($cy - 50) * 2 / 3) * $s))
    $wp.AddBezier($p0, $c1, $c2, $p3)
}
$wpen = New-Object System.Drawing.Pen ([System.Drawing.ColorTranslator]::FromHtml('#2BB08F')), (5.5 * $s)
$wpen.StartCap = 'Round'; $wpen.EndCap = 'Round'; $wpen.LineJoin = 'Round'
$g.DrawPath($wpen, $wp)

# Wordmark + tagline
$cream = New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml('#EDE6D6'))
$g.DrawString('Mouja', (New-Object System.Drawing.Font $fraunces, 92, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)), $cream, 262, 92)
$fmt = New-Object System.Drawing.StringFormat ([System.Drawing.StringFormatFlags]::DirectionRightToLeft)
$tag = New-Object System.Drawing.RectangleF 262, 208, 330, 70
$fmt.Alignment = 'Far'
# Tagline built from code points so the script's file encoding doesn't matter.
$tagline = -join ([char[]](0x0645,0x0627,0x20,0x064A,0x0641,0x0648,0x062A,0x0643,0x20,0x0648,0x0627,0x0644,0x0648))
$g.DrawString($tagline,(New-Object System.Drawing.Font $amiri, 40, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)), (New-Object System.Drawing.SolidBrush $brass), $tag, $fmt)

$bmp.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
Write-Host "Wrote $out"
