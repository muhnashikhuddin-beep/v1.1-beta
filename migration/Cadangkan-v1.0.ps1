# Read-only backup of the original debuggable APK's known WebView storage.
# No root, uninstall, data clearing, or writes to app storage are performed.
$ErrorActionPreference = 'Stop'
$adb = $null
$cmd = Get-Command adb.exe -ErrorAction SilentlyContinue
if ($cmd) { $adb = $cmd.Source }
if (-not $adb) {
  foreach ($p in @((Join-Path $PSScriptRoot 'platform-tools\adb.exe'),(Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'))) {
    if (Test-Path -LiteralPath $p -PathType Leaf) { $adb = $p; break }
  }
}
if (-not $adb) {
  $p = Read-Host 'Path adb.exe dari Android Platform Tools (atau Enter untuk berhenti)'
  if ($p) { $p = $p.Trim('"'); if (Test-Path -LiteralPath $p -PathType Leaf) { $adb = $p } }
}
if (-not $adb) { throw 'adb tidak tersedia. Unduh Platform Tools resmi dari https://developer.android.com/tools/releases/platform-tools' }
Write-Host 'Hubungkan satu HP melalui USB, aktifkan USB debugging, izinkan komputer ini, dan buka Kalender Falak v1.0.'
Read-Host 'Tekan Enter setelah aplikasi lama terbuka' | Out-Null
$state = (& $adb -d get-state 2>$null | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $state -ne 'device') { throw 'HP belum terhubung/diizinkan. Periksa USB debugging dan driver.' }
$ids = (& $adb -d shell pidof com.kalender.falak | Out-String).Trim() -split '\s+'
if ($LASTEXITCODE -ne 0 -or -not ($ids -match '^\d+$')) { throw 'Kalender Falak belum berjalan. Buka aplikasi dan coba lagi.' }
$expression = @'
(()=>{const keys=["kalender_falak_kalender_data_v2","falak_al_anwar_kalender_data_v1","kalender_falak_last_state_v3","kalender_falak_saved_places_v1","kalender_falak_prayer_notif_v1","kalender_falak_widget_style_v1","kalender_falak_top_drawer_pinned_v1","kalender_falak_top_drawer_height_v1","kalender_falak_dt_panels_v1"];const storage={};for(const k of keys){const v=localStorage.getItem(k);if(v!==null)storage[k]=v;}return JSON.stringify({format:"kalender-falak-backup",schema:1,appId:"com.kalender.falak",createdAt:new Date().toISOString(),storage});})()
'@
$port = $null; $target = $null; $socket = $null; $cts = $null
try {
  foreach ($procId in $ids) {
    if ($procId -notmatch '^\d+$') { continue }
    $tryPort = (& $adb -d forward tcp:0 "localabstract:webview_devtools_remote_$procId" | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or $tryPort -notmatch '^\d+$') { continue }
    try {
      $targets = @(Invoke-RestMethod -Uri "http://127.0.0.1:$tryPort/json/list" -TimeoutSec 4)
      $found = $targets | Where-Object { $_.type -eq 'page' -and $_.url -eq 'file:///android_asset/index.html' -and $_.webSocketDebuggerUrl } | Select-Object -First 1
      if ($found) { $target = $found; $port = $tryPort; break }
    } catch { }
    & $adb -d forward --remove "tcp:$tryPort" | Out-Null
  }
  if (-not $target) { throw 'WebView lama tidak dapat diakses. Coba perbarui Android System WebView, buka ulang aplikasi lama, atau gunakan cara Chrome Inspect dalam panduan. Jangan uninstall.' }
  $wsUrl = [Uri]$target.webSocketDebuggerUrl
  if ($wsUrl.Scheme -ne 'ws' -or -not $wsUrl.AbsolutePath.StartsWith('/devtools/page/')) { throw 'Target debug tidak valid.' }
  $wsUri = [Uri]("ws://127.0.0.1:$port"+$wsUrl.PathAndQuery)
  $socket = [Net.WebSockets.ClientWebSocket]::new()
  $cts = [Threading.CancellationTokenSource]::new(30000)
  $socket.ConnectAsync($wsUri,$cts.Token).GetAwaiter().GetResult()
  $msg = @{id=1;method='Runtime.evaluate';params=@{expression=$expression;returnByValue=$true}} | ConvertTo-Json -Depth 5 -Compress
  $bytes = [Text.Encoding]::UTF8.GetBytes($msg)
  $socket.SendAsync([ArraySegment[byte]]::new($bytes),[Net.WebSockets.WebSocketMessageType]::Text,$true,$cts.Token).GetAwaiter().GetResult()
  $result = $null
  while (-not $result) {
    $ms = [IO.MemoryStream]::new()
    try {
      $buf = New-Object byte[] 16384
      do {
        $r = $socket.ReceiveAsync([ArraySegment[byte]]::new($buf),$cts.Token).GetAwaiter().GetResult()
        if ($r.MessageType -eq [Net.WebSockets.WebSocketMessageType]::Close) { throw 'WebView menutup koneksi.' }
        $ms.Write($buf,0,$r.Count)
        if ($ms.Length -gt 16777216) { throw 'Respons terlalu besar.' }
      } until ($r.EndOfMessage)
      $packet = [Text.Encoding]::UTF8.GetString($ms.ToArray()) | ConvertFrom-Json
      if ($packet.id -eq 1) { $result = $packet }
    } finally { $ms.Dispose() }
  }
  if ($result.error -or $result.result.exceptionDetails -or $result.result.result.type -ne 'string') { throw 'Gagal membaca penyimpanan aplikasi.' }
  $raw = [string]$result.result.result.value
  $doc = $raw | ConvertFrom-Json
  if ($doc.format -ne 'kalender-falak-backup' -or $doc.appId -ne 'com.kalender.falak' -or $doc.schema -ne 1) { throw 'Format cadangan tidak valid.' }
  $keys = @($doc.storage.PSObject.Properties.Name)
  if ($keys.Count -lt 1) { throw 'Cadangan kosong. Jangan uninstall aplikasi lama.' }
  $cal = $doc.storage.kalender_falak_kalender_data_v2
  if (-not $cal) { $cal = $doc.storage.falak_al_anwar_kalender_data_v1 }
  if (-not $cal) { throw 'Data kalender tidak ditemukan. Ekspor .ics sebagai cadangan tambahan; jangan uninstall.' }
  $calendar = $cal | ConvertFrom-Json
  $dir = Join-Path $env:USERPROFILE 'KalenderFalakBackup'
  New-Item -ItemType Directory -Force -Path $dir | Out-Null
  $name = 'Kalender_Falak_v1.0_Cadangan_'+(Get-Date -Format 'yyyyMMdd_HHmmss')+'.json'
  $file = Join-Path $dir $name
  [IO.File]::WriteAllText($file,$raw,[Text.UTF8Encoding]::new($false))
  Write-Host "Cadangan PC: $file"
  Write-Host ('Kelompok data: '+$keys.Count+'; agenda: '+@($calendar.agendas | Where-Object {$_ -ne $null}).Count)
  $push = Read-Host 'Salin juga cadangan ke folder Download HP? (Y/N)'
  if ($push -match '^[Yy]') {
    & $adb -d push $file "/sdcard/Download/$name"
    if ($LASTEXITCODE -ne 0) { Write-Warning 'Salin ke HP gagal; file PC tetap tersedia. Salin manual melalui USB.' }
    else { Write-Host "Cadangan HP: Download/$name" }
  }
  Write-Host 'Periksa jumlah agenda, simpan salinan cadangan, dan matikan USB debugging setelah selesai. Jangan uninstall sampai calon APK baru siap.'
} finally {
  if ($socket) { $socket.Dispose() }
  if ($cts) { $cts.Dispose() }
  if ($port) { & $adb -d forward --remove "tcp:$port" | Out-Null }
}
