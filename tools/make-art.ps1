# Draws res/drawable-nodpi/banner.png (Fire TV app row, 320x180) and icon.png in the Cam's TV palette.
Add-Type -AssemblyName System.Drawing
$out = Join-Path $PSScriptRoot '..\res\drawable-nodpi'
New-Item -ItemType Directory -Force $out | Out-Null
$espresso = [System.Drawing.Color]::FromArgb(0x17, 0x11, 0x0E)
$walnut = [System.Drawing.Color]::FromArgb(0x38, 0x27, 0x1F)
$champagne = [System.Drawing.Color]::FromArgb(0xC5, 0xA4, 0x77)
$cream = [System.Drawing.Color]::FromArgb(0xF1, 0xE7, 0xD8)

function New-Canvas($w, $h) {
    $bmp = New-Object System.Drawing.Bitmap $w, $h
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAliasGridFit'
    $rect = New-Object System.Drawing.Rectangle 0, 0, $w, $h
    $brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush $rect, $espresso, $walnut, 30
    $g.FillRectangle($brush, $rect)
    return @($bmp, $g)
}

function Draw-Mark($g, $cx, $cy, $r) {
    $pen = New-Object System.Drawing.Pen $champagne, ([Math]::Max(2, $r / 14))
    $g.DrawEllipse($pen, $cx - $r, $cy - $r, 2 * $r, 2 * $r)
    $font = New-Object System.Drawing.Font 'Georgia', ($r * 1.05), ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
    $fmt = New-Object System.Drawing.StringFormat; $fmt.Alignment = 'Center'; $fmt.LineAlignment = 'Center'
    $g.DrawString('C', $font, (New-Object System.Drawing.SolidBrush $champagne), (New-Object System.Drawing.RectangleF ($cx - $r), ($cy - $r + $r * 0.06), (2 * $r), (2 * $r)), $fmt)
}

$c = New-Canvas 320 180; $bmp = $c[0]; $g = $c[1]
Draw-Mark $g 78 90 30
$font = New-Object System.Drawing.Font 'Segoe UI Semibold', 26, ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString("CAM'S", $font, (New-Object System.Drawing.SolidBrush $cream), 122, 72)
$g.DrawString('TV', $font, (New-Object System.Drawing.SolidBrush $champagne), 216, 72)
$bmp.Save((Join-Path $out 'banner.png'), [System.Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $bmp.Dispose()

$c = New-Canvas 192 192; $bmp = $c[0]; $g = $c[1]
Draw-Mark $g 96 96 62
$bmp.Save((Join-Path $out 'icon.png'), [System.Drawing.Imaging.ImageFormat]::Png); $g.Dispose(); $bmp.Dispose()
'art written'
