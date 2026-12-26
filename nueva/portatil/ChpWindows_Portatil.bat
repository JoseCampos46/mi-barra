@echo off
title ChpWindows - Portatil como pantalla (v1.0)
color 1F
powershell -NoProfile -ExecutionPolicy Bypass -Command "$t=[IO.File]::ReadAllText('%~f0'); iex $t.Substring($t.LastIndexOf('#PS_CHPW#')+9)"
echo.
echo ChpWindows se detuvo. Puede cerrar esta ventana.
pause
exit /b
#PS_CHPW#
# ChpWindows v1.0 para el portatil: recibe el touchpad y el teclado del celular por Wi-Fi.
# No instala nada. Solo funciona mientras esta ventana este abierta (no gasta nada cuando la cierra).
Add-Type -AssemblyName System.Windows.Forms
Add-Type @'
using System; using System.Runtime.InteropServices;
public static class ChpRaton {
  [StructLayout(LayoutKind.Sequential)] public struct P { public int X; public int Y; }
  [DllImport("user32.dll")] public static extern bool GetCursorPos(out P p);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, int dx, int dy, int d, UIntPtr e);
  [DllImport("user32.dll")] public static extern void keybd_event(byte k, byte s, uint f, UIntPtr e);
}
'@
$cultura = [Globalization.CultureInfo]::InvariantCulture
$nombre = $env:COMPUTERNAME
$pant = [System.Windows.Forms.SystemInformation]::VirtualScreen
$script:sobra = 0

function Bajar($vk) { [ChpRaton]::keybd_event([byte]$vk, 0, 0, [UIntPtr]::Zero) }
function Subir($vk) { [ChpRaton]::keybd_event([byte]$vk, 0, 2, [UIntPtr]::Zero) }
function Tecla($vk) { Bajar $vk; Subir $vk }
function Raton($f, $d) { [ChpRaton]::mouse_event([uint32]$f, 0, 0, [int]$d, [UIntPtr]::Zero) }
function Avisar($l) {
  if ($script:st) { $b = [Text.Encoding]::UTF8.GetBytes($l + "`n"); try { $script:st.Write($b, 0, $b.Length) } catch {} }
}
function Escribir($s) {
  $e = ''
  foreach ($ch in $s.ToCharArray()) {
    if ('+^%~(){}[]'.Contains([string]$ch)) { $e += '{' + $ch + '}' }
    elseif ($ch -eq "`n") { $e += '{ENTER}' }
    elseif ($ch -ne "`r") { $e += $ch }
  }
  if ($e) { [System.Windows.Forms.SendKeys]::SendWait($e) }
}
$teclas = @{ enter='{ENTER}'; esc='{ESC}'; tab='{TAB}'; back='{BACKSPACE}'; del='{DEL}'; up='{UP}'; down='{DOWN}';
  left='{LEFT}'; right='{RIGHT}'; inicio='{HOME}'; fin='{END}'; copiar='^c'; pegar='^v'; cortar='^x'; deshacer='^z';
  rehacer='^y'; todo='^a'; guardar='^s' }

function Orden($l) {
  $p = $l.Split(' ')
  switch -CaseSensitive ($p[0]) {
    'M' {
      $dx = [double]::Parse($p[1], $cultura); $dy = [double]::Parse($p[2], $cultura)
      $c = New-Object ChpRaton+P; [void][ChpRaton]::GetCursorPos([ref]$c)
      $nx = $c.X + $dx; $ny = $c.Y + $dy
      if (($nx -ge $pant.Right - 1 -and $dx -gt 0) -or ($nx -le $pant.Left -and $dx -lt 0)) {
        $script:sobra += [math]::Abs($dx)
        if ($script:sobra -gt 40) {
          $script:sobra = 0
          $lado = if ($dx -gt 0) { 'der' } else { 'izq' }
          Avisar ('E ' + $lado + ' ' + (($c.Y - $pant.Top) / $pant.Height).ToString('0.000', $cultura))
        }
      } else { $script:sobra = 0 }
      $nx = [math]::Max($pant.Left, [math]::Min($pant.Right - 1, $nx))
      $ny = [math]::Max($pant.Top, [math]::Min($pant.Bottom - 1, $ny))
      [void][ChpRaton]::SetCursorPos([int]$nx, [int]$ny)
    }
    'C'  { Raton 2 0; Raton 4 0 }
    'CC' { Raton 2 0; Raton 4 0; Start-Sleep -Milliseconds 60; Raton 2 0; Raton 4 0 }
    'R'  { Raton 8 0; Raton 16 0 }
    'D'  { Raton 2 0 }
    'U'  { Raton 4 0 }
    'S'  { Raton 0x800 ([int]([double]::Parse($p[1], $cultura) * 10)) }
    'T'  { Escribir ([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($p[1]))) }
    'K'  {
      $k = $p[1]
      if ($teclas.ContainsKey($k)) { [System.Windows.Forms.SendKeys]::SendWait($teclas[$k]) }
      elseif ($k -match '^f(\d+)$') { [System.Windows.Forms.SendKeys]::SendWait('{F' + $Matches[1] + '}') }
      elseif ($k -eq 'win') { Tecla 0x5B }
      elseif ($k -eq 'alttab') { Bajar 0x12; Tecla 0x09; Subir 0x12 }
      elseif ($k -eq 'pantallazo') { Tecla 0x2C }
    }
    'P'  {
      $alto = if ($p.Length -gt 2) { [double]::Parse($p[2], $cultura) } else { 0.5 }
      $x = if ($p[1] -eq 'izq') { $pant.Left + 2 } elseif ($p[1] -eq 'der') { $pant.Right - 6 } else { $pant.Left + $pant.Width / 2 }
      [void][ChpRaton]::SetCursorPos([int]$x, [int]($pant.Top + $alto * $pant.Height))
      $script:sobra = 0
    }
  }
}

$ips = [System.Net.Dns]::GetHostAddresses($env:COMPUTERNAME) | Where-Object { $_.AddressFamily -eq 'InterNetwork' } | ForEach-Object { $_.ToString() }
Clear-Host
Write-Host ''
Write-Host '  ChpWindows v1.0 - el portatil es una pantalla mas' -ForegroundColor Yellow
Write-Host ''
Write-Host "  Nombre: $nombre"
Write-Host ('  IP: ' + ($ips -join '  o  '))
Write-Host ''
Write-Host '  1. Si Windows pregunta, toque "Permitir acceso".'
Write-Host '  2. En el celular abra ChpWindows -> Touchpad -> Buscar.'
Write-Host '  3. Si no lo encuentra, escriba en el celular la IP de arriba.'
Write-Host '  4. Para terminar, cierre esta ventana.'
Write-Host ''

$udp = New-Object System.Net.Sockets.UdpClient
$udp.Client.SetSocketOption([System.Net.Sockets.SocketOptionLevel]::Socket, [System.Net.Sockets.SocketOptionName]::ReuseAddress, $true)
$udp.Client.Bind((New-Object System.Net.IPEndPoint([System.Net.IPAddress]::Any, 47800)))
$tcp = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Any, 47801)
$tcp.Start()
$cli = $null; $script:st = $null; $buf = New-Object byte[] 16384; $resto = ''; $ultimo = Get-Date
Write-Host '  Esperando el celular...' -ForegroundColor Cyan

while ($true) {
  $hizo = $false
  if ($udp.Available -gt 0) {
    $ep = New-Object System.Net.IPEndPoint([System.Net.IPAddress]::Any, 0)
    $d = $udp.Receive([ref]$ep)
    if ([Text.Encoding]::UTF8.GetString($d).StartsWith('CHPW?')) {
      $r = [Text.Encoding]::UTF8.GetBytes("CHPW|$nombre|pc|9")
      [void]$udp.Send($r, $r.Length, $ep)
    }
    $hizo = $true
  }
  if ($tcp.Pending()) {
    if ($cli) { $cli.Close() }
    $cli = $tcp.AcceptTcpClient(); $cli.NoDelay = $true; $script:st = $cli.GetStream(); $resto = ''; $ultimo = Get-Date
    Write-Host ('  Conectado: ' + $cli.Client.RemoteEndPoint.ToString()) -ForegroundColor Green
  }
  if ($script:st) {
    try {
      if ($script:st.DataAvailable) {
        $n = $script:st.Read($buf, 0, $buf.Length)
        $resto += [Text.Encoding]::UTF8.GetString($buf, 0, $n)
        while (($i = $resto.IndexOf("`n")) -ge 0) {
          $l = $resto.Substring(0, $i).Trim(); $resto = $resto.Substring($i + 1)
          if ($l) { try { Orden $l } catch {} }
        }
        $ultimo = Get-Date; $hizo = $true
      } elseif (((Get-Date) - $ultimo).TotalSeconds -gt 15) { throw 'se fue' }
    } catch {
      try { $cli.Close() } catch {}
      $cli = $null; $script:st = $null
      Write-Host '  El celular se desconecto. Esperando otra vez...' -ForegroundColor Cyan
    }
  }
  if (-not $hizo) { Start-Sleep -Milliseconds 4 }
}
