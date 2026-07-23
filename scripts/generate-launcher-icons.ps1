[CmdletBinding()]
param([Parameter(Mandatory)][string]$Source)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$root = Split-Path -Parent $PSScriptRoot
$resolvedSource = (Resolve-Path -LiteralPath $Source).Path
$image = [System.Drawing.Image]::FromFile($resolvedSource)
try {
    if ($image.Width -ne 1254 -or $image.Height -ne 1254) {
        throw "Expected the approved 1254 x 1254 launcher source, got $($image.Width) x $($image.Height)."
    }

    $sourceDestination = Join-Path $root 'app\src\main\res\drawable-nodpi\launcher_icon_source.png'
    [System.IO.Directory]::CreateDirectory((Split-Path -Parent $sourceDestination)) | Out-Null
    Copy-Item -LiteralPath $resolvedSource -Destination $sourceDestination -Force

    $sizes = [ordered]@{
        'mipmap-mdpi' = 48
        'mipmap-hdpi' = 72
        'mipmap-xhdpi' = 96
        'mipmap-xxhdpi' = 144
        'mipmap-xxxhdpi' = 192
    }
    foreach ($entry in $sizes.GetEnumerator()) {
        $directory = Join-Path $root "app\src\main\res\$($entry.Key)"
        [System.IO.Directory]::CreateDirectory($directory) | Out-Null
        $bitmap = [System.Drawing.Bitmap]::new($entry.Value, $entry.Value)
        try {
            $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
            try {
                $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
                $graphics.DrawImage($image, 0, 0, $entry.Value, $entry.Value)
            } finally {
                $graphics.Dispose()
            }
            $bitmap.Save(
                (Join-Path $directory 'ic_launcher.png'),
                [System.Drawing.Imaging.ImageFormat]::Png
            )
        } finally {
            $bitmap.Dispose()
        }
    }
} finally {
    $image.Dispose()
}
