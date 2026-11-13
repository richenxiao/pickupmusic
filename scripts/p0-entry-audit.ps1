<#
  Phase 0 §0.4 入口审计驱动（一次性工具）

  在临时日志（Diag.Enabled=true + P0RENDER / openDetailInternal from=）打开的情况下，
  逐个入口跑对应测试，抓 FlyDebug / P0RENDER 日志，按入口存盘并汇总唯一行。

  用法：pwsh scripts/p0-entry-audit.ps1
  产物：tmp-animshots/audit/<入口>.log、audit-summary.txt
  注意：审计结束后必须把 Diag.Enabled 改回 false 并删除临时日志（见 Phase 0 验收）。
#>
param(
    [string]$Device = "emulator-5554",
    [string]$OutDir = ""
)
$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
if (-not $OutDir) { $OutDir = Join-Path $root "tmp-animshots\audit" }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$pkg = "com.shiyin.music"
$runner = "com.shiyin.music.test/androidx.test.runner.AndroidJUnitRunner"
$P = "com.shiyin.music.anim"

# 11 个详情入口（测试覆盖的等价驱动）
$entries = @(
    @{ n = "E1_首页专辑";       id = "$P.MatrixTest#e1_homeAlbum" }
    @{ n = "E2_首页歌单";       id = "$P.MatrixTest#e2_homePlaylist" }
    @{ n = "E3_音乐库专辑";     id = "$P.E3LibraryAlbumTest#enterAndExit" }
    @{ n = "E4_音乐库歌单";     id = "$P.MatrixTest#e4_libraryPlaylist" }
    @{ n = "E5_音乐库歌手";     id = "$P.E5LibraryArtistTest#enterAndExit" }
    @{ n = "E6a_搜索歌手";      id = "$P.MatrixTest#e6_searchArtist" }
    @{ n = "E6b_搜索专辑";      id = "$P.MatrixTest#e6_searchAlbum" }
    @{ n = "E8_播放页封面";     id = "$P.MatrixTest#e8_playerCover" }
    @{ n = "E9_播放页标题";     id = "$P.MatrixTest#e9_playerTitle" }
    @{ n = "E10_播放页歌手";    id = "$P.MatrixTest#e10_playerArtist" }
    @{ n = "E11_歌手页专辑卡";  id = "$P.MatrixTest#e11_artistAlbumRail" }
    @{ n = "E12_专辑页歌手名";  id = "$P.MatrixTest#e12_albumArtistName" }
)

function Run-Adb([int]$TimeoutSec, [string[]]$A) {
    $tmp = Join-Path $OutDir (".adb_" + [guid]::NewGuid().ToString("N") + ".txt")
    $pp = Start-Process -FilePath "adb" -ArgumentList (@("-s", $Device) + $A) `
        -RedirectStandardOutput $tmp -RedirectStandardError ($tmp + ".err") -NoNewWindow -PassThru
    if (-not $pp.WaitForExit($TimeoutSec * 1000)) { try { $pp.Kill($true) } catch { } }
    $s = if (Test-Path $tmp) { Get-Content $tmp -Raw } else { "" }
    Remove-Item $tmp, ($tmp + ".err") -ErrorAction SilentlyContinue
    return $s
}

$summary = New-Object System.Text.StringBuilder
foreach ($e in $entries) {
    Write-Host "== $($e.n)  $($e.id)"
    Run-Adb 20 @("shell", "am", "force-stop", $pkg) | Out-Null
    Run-Adb 20 @("logcat", "-c") | Out-Null
    $rawFile = Join-Path $OutDir ("instrument_" + $e.n + ".txt")
    $p = Start-Process -FilePath "adb" -ArgumentList @(
        "-s", $Device, "shell", "am", "instrument", "-w", "-e", "class", $e.id, $runner
    ) -RedirectStandardOutput $rawFile -NoNewWindow -PassThru
    $deadline = (Get-Date).AddSeconds(240)
    $lastLen = -1; $stable = 0
    while (-not $p.HasExited -and (Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 1000
        $len = if (Test-Path $rawFile) { (Get-Item $rawFile).Length } else { 0 }
        if ($len -gt 0 -and $len -eq $lastLen) { $stable++ } else { $stable = 0 }
        $lastLen = $len
        if ($stable -ge 3 -and (Test-Path $rawFile)) {
            $txt = Get-Content $rawFile -Raw
            if ($txt -match 'OK \(\d+ tests?\)|FAILURES!!!|Process crashed') { break }
        }
    }
    if (-not $p.HasExited) {
        Run-Adb 20 @("shell", "am", "force-stop", $pkg) | Out-Null
        try { $p.Kill($true) } catch { }
    }
    $raw = if (Test-Path $rawFile) { Get-Content $rawFile -Raw } else { "" }
    $verdict = if ($raw -match 'OK \(\d+ tests?\)') { "OK" }
        elseif ($raw -match 'Process crashed') { "崩溃" }
        elseif ($raw -match 'FAILURES!!!') { "断言失败" } else { "无结论" }
    $log = Run-Adb 60 @("logcat", "-d", "-s", "FlyDebug", "P0RENDER")
    $lines = ($log -split "`r?`n") |
        Where-Object { $_ -match 'FlyDebug|P0RENDER' } |
        ForEach-Object { ($_ -replace '^.*?(?:FlyDebug|P0RENDER)\s*:?\s*', '').Trim() } |
        Where-Object { $_ } | Select-Object -Unique
    ($lines -join "`n") | Out-File -Encoding utf8 (Join-Path $OutDir ("$($e.n).log"))
    [void]$summary.AppendLine("### $($e.n)  [$verdict]  $($e.id)")
    foreach ($l in ($lines | Select-Object -First 40)) { [void]$summary.AppendLine("  $l") }
    [void]$summary.AppendLine("")
    Write-Host "   $verdict  唯一行=$($lines.Count)"
}
$summary.ToString() | Out-File -Encoding utf8 (Join-Path $OutDir "audit-summary.txt")
Write-Host "汇总：$(Join-Path $OutDir 'audit-summary.txt')"