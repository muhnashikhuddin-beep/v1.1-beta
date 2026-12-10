# Run locally on your Windows PC. Never upload the .p12 or password to a repository.
$ErrorActionPreference = 'Stop'
$dir = Join-Path $env:USERPROFILE 'FalakSigningPrivate'
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$keyfile = Join-Path $dir 'kalender-falak.p12'
$certfile = Join-Path $dir 'kalender-falak-public.der'
$keytool = $null
$cmd = Get-Command keytool.exe -ErrorAction SilentlyContinue
if ($cmd) { $keytool = $cmd.Source }
if (-not $keytool -and $env:JAVA_HOME) {
  $p = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
  if (Test-Path $p) { $keytool = $p }
}
if (-not $keytool) {
  $p = 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
  if (Test-Path $p) { $keytool = $p }
}
if (-not $keytool) {
  $p = Read-Host 'Masukkan path keytool.exe dari JDK (atau Enter untuk berhenti)'
  if ($p) { $p = $p.Trim('"'); if (Test-Path -LiteralPath $p -PathType Leaf) { $keytool = $p } }
}
if (-not $keytool) { throw 'JDK tidak ditemukan. Pasang JDK 17 dari https://adoptium.net/ lalu ulangi.' }
Write-Host "Folder kunci pribadi: $dir"
if (Test-Path $keyfile) { Write-Host 'Kunci lama permanen ditemukan. Akan digunakan kembali, tidak dibuat ulang.' }
else { Write-Host 'Pembuatan kunci permanen BARU untuk migrasi satu kali. Simpan password di tempat aman.' }
$secret = Read-Host 'Masukkan password keystore (min. 12 karakter; ingat dan simpan)' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
try { $pass = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
if ($pass.Length -lt 12) { throw 'Password minimal 12 karakter.' }
try {
  $env:FALAK_LOCAL_PASS = $pass
  if (-not (Test-Path $keyfile)) {
    & $keytool -genkeypair -alias falak -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 36500 -dname 'CN=Kalender Falak, O=Kalender Falak, C=ID' -storetype PKCS12 -keystore $keyfile -storepass:env FALAK_LOCAL_PASS -keypass:env FALAK_LOCAL_PASS -noprompt
    if ($LASTEXITCODE -ne 0) { throw 'Gagal membuat kunci. Jangan menghapus kunci yang sudah dipakai.' }
  }
  & $keytool -exportcert -alias falak -keystore $keyfile -storetype PKCS12 -storepass:env FALAK_LOCAL_PASS -file $certfile
  if ($LASTEXITCODE -ne 0) { throw 'Password salah atau alias falak tidak ditemukan. Kunci tidak diubah.' }
  $fingerprint = (Get-FileHash -Algorithm SHA256 -LiteralPath $certfile).Hash.ToLowerInvariant()
  [IO.File]::WriteAllText((Join-Path $dir 'SHA256-Publik.txt'),$fingerprint+[Environment]::NewLine)
  Write-Host ''
  Write-Host 'GitHub repository > Settings > Secrets and variables > Actions'
  Write-Host 'Buat 2 repository secrets dan 1 repository variable (bukan file repository).'
  Write-Host '1. Secret FALAK_KEYSTORE_BASE64'
  Write-Host '2. Secret FALAK_KEYSTORE_PASSWORD'
  Write-Host '3. Variable FALAK_CERT_SHA256'
  Write-Host 'Pilih angka untuk menyalin nilainya ke clipboard; paste hanya di kolom value GitHub yang sesuai.'
  do {
    $choice = Read-Host '1=keystore, 2=password, 3=SHA256 publik, 0=selesai'
    switch ($choice) {
      '1' { Set-Clipboard -Value ([Convert]::ToBase64String([IO.File]::ReadAllBytes($keyfile))); Write-Host 'Keystore disalin. Paste ke secret FALAK_KEYSTORE_BASE64.' }
      '2' { Set-Clipboard -Value $pass; Write-Host 'Password disalin. Paste ke secret FALAK_KEYSTORE_PASSWORD.' }
      '3' { Set-Clipboard -Value $fingerprint; Write-Host 'Fingerprint disalin. Paste ke variable FALAK_CERT_SHA256.' }
      '0' { Set-Clipboard -Value ''; Write-Host 'Clipboard dibersihkan.' }
      default { Write-Host 'Pilih 0, 1, 2, atau 3.' }
    }
  } while ($choice -ne '0')
  Write-Host "Simpan salinan aman file $keyfile secara offline dan password secara terpisah. Jangan unggah atau bagikan keduanya."
  Write-Host "SHA-256 sertifikat publik: $fingerprint"
} finally {
  Remove-Item Env:FALAK_LOCAL_PASS -ErrorAction SilentlyContinue
  $pass = $null
}
