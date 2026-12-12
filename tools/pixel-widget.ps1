# Builds the widget's frames, app/src/main/res/drawable-nodpi/anduril_idle_NN.png, from anduril-proxy's idle loop:
# a Flow video of Anduril dozing on flat magenta. Each frame is keyed, shrunk to a pixel grid FrameHeight tall, turned
# into four greys by the quartiles of her luminance over the whole loop, outlined in black inside and white outside,
# and saved at one pixel per cell: the widget scales it up without filtering. Rows below FreezeBelow keep the first
# frame's pixels, so the moss under her does not flicker.
#   powershell -ExecutionPolicy Bypass -File tools/pixel-widget.ps1 -Source E:\Proyectos\anduril-proxy\src\renderer\src\assets\anduril-src\flow\parada-claro.mp4
param(
  [Parameter(Mandatory)][string]$Source,
  [int]$FrameHeight = 64,
  [int]$Fps = 6,
  [double]$Seconds = 3,
  [double]$FreezeBelow = 0.84
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$FFMPEG = (Get-Command ffmpeg -ErrorAction SilentlyContinue).Source
if (-not $FFMPEG) { throw 'ffmpeg not found: winget install Gyan.FFmpeg' }
$root = Split-Path -Parent $PSScriptRoot
$outDir = Join-Path $root 'app\src\main\res\drawable-nodpi'
$work = Join-Path ([IO.Path]::GetTempPath()) "anduril-pixel-$PID"
New-Item -ItemType Directory -Force $work, $outDir | Out-Null

try {
  # The video's outer pixels are not magenta, so a thin frame around it goes before the key.
  $inset = 'crop=iw-8:ih-8:4:4'
  $key = 'colorkey=0xFF00FF:0.30:0.0'
  $purge = "geq=r='r(X\,Y)':g='g(X\,Y)':b='b(X\,Y)':a='if(gt(r(X\,Y)\,g(X\,Y)+24)*gt(b(X\,Y)\,g(X\,Y)+24)\,0\,alpha(X\,Y))'"

  $log = cmd /c "`"$FFMPEG`" -hide_banner -i `"$Source`" -an -vf $inset,format=rgba,$key,alphaextract,erosion,bbox=min_val=128 -f null - 2>&1"
  $x0 = 1e9; $y0 = 1e9; $x1 = -1; $y1 = -1
  foreach ($line in $log) {
    if ($line -match 'x1:(\d+) x2:(\d+) y1:(\d+) y2:(\d+)') {
      $x0 = [Math]::Min($x0, [int]$matches[1]); $x1 = [Math]::Max($x1, [int]$matches[2])
      $y0 = [Math]::Min($y0, [int]$matches[3]); $y1 = [Math]::Max($y1, [int]$matches[4])
    }
  }
  if ($x1 -lt 0) { throw "no character found in $Source (is the background flat magenta?)" }
  $crop = "crop=$($x1 - $x0 + 1):$($y1 - $y0 + 1):${x0}:${y0}"

  & $FFMPEG -v error -y -i $Source -an -vf "trim=0:$Seconds,setpts=PTS-STARTPTS,fps=$Fps,$inset,format=rgba,$key,$crop,premultiply=inplace=1,scale=-2:${FrameHeight}:flags=area,unpremultiply=inplace=1,$purge" (Join-Path $work 'sm_%02d.png')
  if ($LASTEXITCODE -ne 0) { throw 'ffmpeg failed' }
  $files = Get-ChildItem $work -Filter 'sm_*.png' | Sort-Object Name
  $count = [int]($Fps * $Seconds)
  if ($files.Count -ne $count) { throw "expected $count frames, got $($files.Count)" }

  $greys = @(24, 92, 168, 240)
  $all = New-Object System.Collections.Generic.List[double]
  foreach ($f in $files) {
    $b = [System.Drawing.Bitmap]::FromFile($f.FullName)
    for ($y = 0; $y -lt $b.Height; $y++) { for ($x = 0; $x -lt $b.Width; $x++) {
      $c = $b.GetPixel($x, $y)
      if ($c.A -gt 140) { $all.Add(0.299 * $c.R + 0.587 * $c.G + 0.114 * $c.B) }
    } }
    $b.Dispose()
  }
  $all.Sort()
  $q = @($all[[int]($all.Count * 0.30)], $all[[int]($all.Count * 0.55)], $all[[int]($all.Count * 0.80)])

  function Read-Grid([string]$path) {
    $b = [System.Drawing.Bitmap]::FromFile($path)
    $grid = New-Object 'int[,]' $b.Width, $b.Height
    for ($y = 0; $y -lt $b.Height; $y++) { for ($x = 0; $x -lt $b.Width; $x++) {
      $c = $b.GetPixel($x, $y)
      if ($c.A -le 140) { $grid[$x, $y] = -1; continue }
      $l = 0.299 * $c.R + 0.587 * $c.G + 0.114 * $c.B
      $grid[$x, $y] = $greys[$(if ($l -lt $q[0]) { 0 } elseif ($l -lt $q[1]) { 1 } elseif ($l -lt $q[2]) { 2 } else { 3 })]
    } }
    $b.Dispose()
    return , $grid
  }

  $first = Read-Grid $files[0].FullName
  $sw = $first.GetLength(0); $sh = $first.GetLength(1)
  $freeze = [int]($sh * $FreezeBelow)
  $w = $sw + 2; $h = $sh + 2
  $i = 0
  foreach ($f in $files) {
    $i++
    $src = Read-Grid $f.FullName
    $cell = New-Object 'int[,]' $w, $h
    for ($y = 0; $y -lt $h; $y++) { for ($x = 0; $x -lt $w; $x++) { $cell[$x, $y] = -1 } }
    for ($y = 0; $y -lt $sh; $y++) { for ($x = 0; $x -lt $sw; $x++) {
      $cell[($x + 1), ($y + 1)] = if ($y -ge $freeze) { $first[$x, $y] } else { $src[$x, $y] }
    } }
    $out = New-Object System.Drawing.Bitmap $w, $h, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    for ($y = 0; $y -lt $h; $y++) { for ($x = 0; $x -lt $w; $x++) {
      $solid = $cell[$x, $y] -ge 0
      $edge = $false; $near = $false
      foreach ($d in @(@(1, 0), @(-1, 0), @(0, 1), @(0, -1))) {
        $nx = $x + $d[0]; $ny = $y + $d[1]
        $inside = $nx -ge 0 -and $ny -ge 0 -and $nx -lt $w -and $ny -lt $h -and $cell[$nx, $ny] -ge 0
        if ($solid -and -not $inside) { $edge = $true }
        if (-not $solid -and $inside) { $near = $true }
      }
      $v = if ($solid) { if ($edge) { 0 } else { $cell[$x, $y] } } elseif ($near) { 255 } else { -1 }
      $color = if ($v -lt 0) { [System.Drawing.Color]::Transparent } else { [System.Drawing.Color]::FromArgb(255, $v, $v, $v) }
      $out.SetPixel($x, $y, $color)
    } }
    $path = Join-Path $outDir ('anduril_idle_{0:D2}.png' -f $i)
    $out.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $out.Dispose()
  }
  Write-Output "$i frames of ${w}x${h} in $outDir"

  # The microphone badge, drawn by hand in the same pixels: # black, o white, . clear.
  $mic = @(
    '....#####....',
    '..##ooooo##..',
    '.#ooo###ooo#.',
    '.#ooo###ooo#.',
    '#oo#o###o#oo#',
    '#oo#o###o#oo#',
    '#oo#o###o#oo#',
    '#ooo#ooo#ooo#',
    '#oooo###oooo#',
    '.#oooo#oooo#.',
    '.#ooo###ooo#.',
    '..##ooooo##..',
    '....#####....'
  )
  $badge = New-Object System.Drawing.Bitmap 13, 13, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
  for ($y = 0; $y -lt 13; $y++) { for ($x = 0; $x -lt 13; $x++) {
    $color = switch ($mic[$y][$x]) { '#' { [System.Drawing.Color]::Black } 'o' { [System.Drawing.Color]::White } default { [System.Drawing.Color]::Transparent } }
    $badge.SetPixel($x, $y, $color)
  } }
  $badge.Save((Join-Path $outDir 'anduril_mic.png'), [System.Drawing.Imaging.ImageFormat]::Png)
  $badge.Dispose()
}
finally {
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
