# Extends the existing System.Drawing texture source used by create-tv-assets.ps1.
# No models, UVs, recipes, old-TV sprites or user book artwork are changed.
Add-Type -AssemblyName System.Drawing
$target = Join-Path $PSScriptRoot '../src/main/resources/assets/custommusic/textures/block'
$materials = @(
 @('small_tv',91,94,99), @('medium_tv',67,75,82),
 @('large_tv',43,49,57), @('large_monitor',62,73,85),
 @('projector_body',98,106,111), @('projector_bracket',47,55,62)
)
foreach ($m in $materials) {
 $bmp = [Drawing.Bitmap]::new(16,16)
 for ($y=0; $y -lt 16; $y++) { for ($x=0; $x -lt 16; $x++) {
  $shade = if ($x -eq 0 -or $y -eq 0) {12} elseif ($x -eq 15 -or $y -eq 15) {-12} elseif ($y -eq 2) {3} else {0}
  $c = [Drawing.Color]::FromArgb(255, [Math]::Clamp([int]$m[1]+$shade,0,255), [Math]::Clamp([int]$m[2]+$shade,0,255), [Math]::Clamp([int]$m[3]+$shade,0,255))
  if (($x -eq 2 -or $x -eq 13) -and ($y -eq 2 -or $y -eq 13)) {$c=[Drawing.Color]::FromArgb(255,147,119,90)}
  if ($y -ge 10 -and $y -le 12 -and $x -ge 4 -and $x -le 10 -and $x%2 -eq 0) {$c=[Drawing.Color]::FromArgb(255,29,37,44)}
  if ($x -eq 12 -and $y -eq 12) {$c=[Drawing.Color]::FromArgb(255,89,174,174)}
  $bmp.SetPixel($x,$y,$c)
 }}
 $bmp.Save((Join-Path $target ($m[0]+'.png')));$bmp.Dispose()
}
