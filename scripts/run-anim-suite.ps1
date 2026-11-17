<#
  动画/详情转场测试分批 runner（Phase 0 安全网）

  为什么必须分批：MatrixTest 37 例在同一个 instrumentation 进程里跑会崩溃
  （Process crashed，原因见 docs/architecture/baseline-2026-11-13.md §崩溃分析）。
  本脚本让**每个测试方法各自一个 instrumentation 进程**，带超时控制，
  汇总成一张表并写 markdown 报告，同时执行 expected-red 棘轮检查。

  用法：
    pwsh scripts/run-anim-suite.ps1                     # 装包 + 全量分批跑
    pwsh scripts/run-anim-suite.ps1 -Build              # 先 gradle 构建再跑
    pwsh scripts/run-anim-suite.ps1 -Only 'MatrixTest#e1_homeAlbum','E3LibraryAlbumTest'
    pwsh scripts/run-anim-suite.ps1 -TimeoutSec 240 -Device emulator-5554
    pwsh scripts/run-anim-suite.ps1 -Resume -OutDir <旧目录>   # 跳过已出结论的用例，接着跑

  续跑（-Resume）：
    每例结论**即时**写入 <OutDir>/res_<用例>.json；中断后带同一 -OutDir 再跑
    -Resume 即从断点继续。旧一轮只有 raw_/log_ 没有 res_ 的（Phase 0 早期），
    只要 raw 里有最终结论行也迁移成 res_。

  宿主内存：gradle daemon（~2GB commit）在跑套件期间闲置白占内存，是上一轮
  终局全量跑被宿主内存保护终止的主要挤压源。构建完先 `gradlew --stop` 再跑套件。

  结果判定：
    绿 = instrumentation OK 且 输出/日志里没有 "红" 判定行
    红 = 断言失败 / 进程崩溃 / 超时 / 日志出现 "=红" 或 "红:" / "…=红 "
  棘轮：红集合必须与 app/src/androidTest/expected-red.txt 完全一致，
        未登记的红 → 退出码 1；登记的红变绿 → 提示删除条目（不判失败）。
#>
param(
    [string]$Device = "emulator-5554",
    [int]$TimeoutSec = 180,
    [string]$OutDir = "",
    [string[]]$Only = @(),
    [switch]$Build,
    [switch]$SkipInstall,
    [switch]$Resume,
    [switch]$Force
)

$ErrorActionPreference = "Stop"
# adb/logcat 输出是 UTF-8；从不同宿主（git-bash / PowerShell 工具窗）启动 pwsh 时
# 控制台代码页可能不是 UTF-8，原生命令输出会被按 GBK 解码 ⇒ 日志里的「红」变成乱码，
# 红判定正则**静默失效**、所有用例都判绿（2026-11-13 实测：7 个真红被判绿）。
# 入口处强制一次，后面所有原生命令输出都按 UTF-8 解码。
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
if (-not $OutDir) { $OutDir = Join-Path $root "tmp-animshots\suite" }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# 内存闸门：本套件（模拟器 + 逐例 instrument）在 16GB 机器上只要可用物理内存
# 低于 ~3GB，就很容易被宿主的低内存守护终止（2026-11-13 两次实测）。
$osInfo = Get-CimInstance Win32_OperatingSystem
$freeMB = [int]($osInfo.FreePhysicalMemory / 1KB)
$totalMB = [int]($osInfo.TotalVisibleMemorySize / 1KB)
Write-Host ("== 可用物理内存 {0:N0} MB / 共 {1:N0} MB ==" -f $freeMB, $totalMB)
if ($freeMB -lt 3072 -and -not $Force) {
    Write-Host "可用内存不足 3GB：先关闭浏览器/IDE 等占用大户再跑；确需现在跑加 -Force。"
    exit 2
}

$pkgName = "com.shiyin.music"
$runner = "com.shiyin.music.test/androidx.test.runner.AndroidJUnitRunner"
$apk = Join-Path $root "app\build\outputs\apk\debug\app-debug.apk"
$apkTest = Join-Path $root "app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk"
$testSrc = Join-Path $root "app\src\androidTest\java\com\shiyin\music\anim"
$expectedFile = Join-Path $root "app\src\androidTest\expected-red.txt"

function Invoke-Adb { param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Args2) & adb -s $Device @Args2 }

# 带超时的 adb 调用：Windows 上 adb 客户端偶发"命令已完成但进程不退出"，
# 直接 `& adb` 会把整个 runner 卡死（实测：instrument 已 OK、脚本停在 wait）。
function Invoke-AdbTimed {
    param([int]$TimeoutSec2 = 30, [Parameter(ValueFromRemainingArguments = $true)][string[]]$Args2)
    $tmp = Join-Path $OutDir (".adb_" + [guid]::NewGuid().ToString("N") + ".txt")
    $pp = Start-Process -FilePath "adb" -ArgumentList (@("-s", $Device) + $Args2) `
        -RedirectStandardOutput $tmp -RedirectStandardError ($tmp + ".err") -NoNewWindow -PassThru
    if (-not $pp.WaitForExit($TimeoutSec2 * 1000)) { try { $pp.Kill($true) } catch { } }
    $s = if (Test-Path $tmp) { Get-Content $tmp -Raw } else { "" }
    Remove-Item $tmp, ($tmp + ".err") -ErrorAction SilentlyContinue
    return $s
}

if ($Build) {
    Write-Host "== gradle assembleDebug assembleDebugAndroidTest =="
    & (Join-Path $root "gradlew.bat") assembleDebug assembleDebugAndroidTest 2>&1 | Select-Object -Last 3
    if ($LASTEXITCODE -ne 0) { throw "gradle 构建失败" }
}

if (-not $SkipInstall) {
    Write-Host "== install apks =="
    foreach ($a in @($apk, $apkTest)) {
        (Invoke-AdbTimed -TimeoutSec2 120 install -r $a) | Select-Object -Last 1
    }
}

# ── 发现用例：解析 androidTest 源码里 class X { ... @Test fun y } ──
$tests = New-Object System.Collections.Generic.List[object]
foreach ($f in Get-ChildItem $testSrc -Filter *.kt) {
    $text = Get-Content $f.FullName -Raw
    $pkg = [regex]::Match($text, '(?m)^package\s+([\w.]+)').Groups[1].Value
    $cls = [regex]::Match($text, 'class\s+(\w+)').Groups[1].Value
    if (-not $cls) { continue }
    foreach ($m in [regex]::Matches($text, '@Test[^@]{0,300}?fun\s+(\w+)\s*\(')) {
        $name = $m.Groups[1].Value
        if ($tests | Where-Object { $_.Class -eq $cls -and $_.Method -eq $name }) { continue }
        $fq = if ($pkg) { "$pkg.$cls" } else { $cls }
        $tests.Add([pscustomobject]@{
            Class  = $cls
            Method = $name
            Id     = "$fq#$name"
            File   = $f.Name
        })
    }
}

if ($Only.Count -gt 0) {
    # `-File` 传多值时 PowerShell 会绑成一个 "a,b" 字符串：先拆开。
    $pat = @($Only | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    $tests = $tests | Where-Object {
        $id = $_.Id
        $pat | Where-Object { $id -like "*$_*" }
    }
}

# ── expected-red 棘轮 ──
$expected = @{}
if (Test-Path $expectedFile) {
    foreach ($line in Get-Content $expectedFile) {
        $l = $line.Trim()
        if (-not $l -or $l.StartsWith("#")) { continue }
        $parts = $l -split '\|'
        if ($parts.Count -ge 1) { $expected[$parts[0].Trim()] = ($parts[1..($parts.Count - 1)] -join "|").Trim() }
    }
}

# ── 单例判定：从 raw_/log_ 归档算结论（跑完与 -Resume 迁移共用同一条口径） ──
function Get-Verdict {
    param([string]$Id, [bool]$TimedOut, [double]$Sec)
    $safe = $Id -replace '[#:]', '_'
    $rawFile = Join-Path $OutDir ("raw_" + $safe + ".txt")
    $logFile = Join-Path $OutDir ("log_" + $safe + ".txt")
    if (-not (Test-Path $rawFile)) { return $null }
    $raw = Get-Content $rawFile -Raw -Encoding utf8
    # 迁移旧轮次时只认有最终结论行的 raw；跑到一半被杀的不算完成。
    if ($raw -notmatch 'OK \(\d+ tests?\)|FAILURES!!!|Process crashed') { return $null }
    $log = if (Test-Path $logFile) { Get-Content $logFile -Raw -Encoding utf8 } else { $null }
    if ($null -eq $log) { return $null }

    $crash = $raw -match "Process crashed"
    $ok = $raw -match "OK \(1 test\)"
    # 日志里的判定行：`…=红`、`红：`（全角冒号，MATRIX 早期用例都是这个写法）、`红 `（正文里的"红: …"）
    $redLines = ([regex]::Matches($log, '(?m)^.*System\.out: .*(=红\b|红[:：]|红 )') |
        ForEach-Object { ($_.Value -replace '.*System\.out: ', '').Trim() } |
        Where-Object { $_ -match '(=红\b|红[:：]|红 )' }) | Select-Object -Unique -First 3
    $keyLines = [regex]::Matches($log, '(?m)^.*System\.out: ((?:MATRIX|SPIKE|P0A|P0B|P0C|WB |LNHOME|PAT |A11 |PROBE|NAV)[^\r\n]*)') |
        ForEach-Object { $_.Groups[1].Value.Trim() } | Select-Object -Unique -First 3

    $status = "绿"
    if ($TimedOut) { $status = "超时" }
    elseif ($crash) { $status = "崩溃" }
    elseif (-not $ok) { $status = "红" }
    elseif ($redLines.Count -gt 0) { $status = "红" }
    $key = if ($redLines.Count -gt 0) { $redLines -join " ; " } else { ($keyLines -join " ; ") }
    if ($key.Length -gt 220) { $key = $key.Substring(0, 220) }
    return [pscustomobject]@{
        Id     = $Id
        Status = $status
        Sec    = [math]::Round($Sec, 1)
        Key    = $key
        Note   = if ($TimedOut) { "timeout>${TimeoutSec}s" } elseif ($crash) { "process crashed" } else { "" }
    }
}

function Save-Res { param($R)
    ($R | ConvertTo-Json -Compress) | Out-File -Encoding utf8 (Join-Path $OutDir ("res_" + ($R.Id -replace '[#:]', '_') + ".json")) }
function Load-Res { param([string]$Id)
    $f = Join-Path $OutDir ("res_" + ($Id -replace '[#:]', '_') + ".json")
    if (-not (Test-Path $f)) { return $null }
    try { return Get-Content $f -Raw -Encoding utf8 | ConvertFrom-Json } catch { return $null }
}

Write-Host "== 共 $($tests.Count) 个用例，每个独立 instrumentation 进程$(if ($Resume) { "（续跑：跳过已有结论的用例）" }) =="

$results = New-Object System.Collections.Generic.List[object]
$idx = 0
foreach ($t in $tests) {
    $idx++
    $id = $t.Id

    if ($Resume) {
        $old = Load-Res $id
        if ($null -eq $old) {
            $old = Get-Verdict -Id $id -TimedOut $false -Sec 0
            if ($null -ne $old) { Save-Res $old }
        }
        if ($null -ne $old) {
            $results.Add($old)
            Write-Host ("[{0,3}/{1}] {2}  {3}（沿用已有结论）" -f $idx, $tests.Count, $id, $old.Status)
            continue
        }
    }

    Write-Host ("[{0,3}/{1}] {2}" -f $idx, $tests.Count, $id) -NoNewline
    # 进程隔离的关键：instrumentation 结束后目标 app 进程可能还活着，带着上一轮的
    # Bitmap 内存与详情栈状态。每个用例前先 force-stop，保证"每个方法一个全新进程"。
    & adb -s $Device shell am force-stop $pkgName 2>&1 | Out-Null
    & adb -s $Device logcat -c 2>&1 | Out-Null
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $timedOut = $false
    $rawFile = Join-Path $OutDir ("raw_" + ($id -replace '[#:]', '_') + ".txt")
    $p = Start-Process -FilePath "adb" -ArgumentList @(
        "-s", $Device, "shell", "am", "instrument", "-w", "-e", "class", $id, $runner
    ) -RedirectStandardOutput $rawFile -NoNewWindow -PassThru
    # 看门狗：raw 已含最终结论且连续 3 秒不再增长 → 认为测试结束，主动杀掉卡住的 adb 客户端。
    # 长循环用例结构上就超过默认 180s（实测 19s/轮×20、29s/轮×40），这里固化更大的时限，
    # 让全量能完整跑完，而不是把"本来就慢"当成红。
    $limit = if ($id -match 'AlbumArtistLoopResidualTest#(albumArtistRealtimeLoop|albumArtistTortureLoop)') { 1800 } else { $TimeoutSec }
    $deadline = (Get-Date).AddSeconds($limit)
    $lastLen = -1; $stable = 0; $completed = $false
    while (-not $p.HasExited -and (Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 1000
        $len = if (Test-Path $rawFile) { (Get-Item $rawFile).Length } else { 0 }
        if ($len -gt 0 -and $len -eq $lastLen) { $stable++ } else { $stable = 0 }
        $lastLen = $len
        if ($stable -ge 3 -and (Test-Path $rawFile)) {
            $txt = Get-Content $rawFile -Raw -Encoding utf8
            if ($txt -match 'OK \(\d+ tests?\)|FAILURES!!!|Process crashed') { $completed = $true; break }
        }
    }
    if (-not $p.HasExited) {
        if (-not $completed) {
            $timedOut = $true
            & adb -s $Device shell am force-stop $pkgName 2>&1 | Out-Null
        }
        try { $p.Kill($true) } catch { }
    }
    $sw.Stop()
    # logcat 用直连：实测 Start-Process + 重定向时 adb 客户端会"输出已完整但不退出"，
    # 每次白等 60s 超时（整轮 70 例 = 多花 70 分钟）。直连实测 0.1s。
    $log = (& adb -s $Device logcat -d -s System.out 2>&1) -join "`n"
    # 每个用例的 System.out 原样留档（判定行、探针数值的证据链）
    $logFile = Join-Path $OutDir ("log_" + ($id -replace '[#:]', '_') + ".txt")
    $log | Out-File -Encoding utf8 $logFile
    Remove-Variable log -ErrorAction SilentlyContinue

    $r = Get-Verdict -Id $id -TimedOut $timedOut -Sec $sw.Elapsed.TotalSeconds
    if ($null -ne $r -and $timedOut) { $r.Note = "timeout>${limit}s" }
    if ($null -eq $r) {
        # raw 没有结论行（被杀/半途断）：按超时口径记录，保证 -Resume 也能覆盖。
        $r = [pscustomobject]@{ Id = $id; Status = "超时"; Sec = [math]::Round($sw.Elapsed.TotalSeconds, 1); Key = ""; Note = "no verdict in raw" }
    }
    Save-Res $r
    $results.Add($r)
    Write-Host ("  {0}  {1}s" -f $r.Status, $r.Sec)
}

# ── 汇总报告 ──
$green = @($results | Where-Object Status -eq "绿")
$red = @($results | Where-Object { $_.Status -ne "绿" })
$redIds = $red | ForEach-Object { $_.Id }

$unregistered = @($redIds | Where-Object { -not $expected.ContainsKey($_) })
$nowGreen = @($expected.Keys | Where-Object {
    $key = $_
    $pass = @($results | Where-Object { $_.Id -eq $key -and $_.Status -eq "绿" })
    $pass.Count -gt 0
})
$missingExpected = @($expected.Keys | Where-Object {
    $key = $_
    @($results | Where-Object { $_.Id -eq $key }).Count -eq 0
})

$md = New-Object System.Text.StringBuilder
[void]$md.AppendLine("# 动画/转场全量分批测试报告")
[void]$md.AppendLine("")
[void]$md.AppendLine("- 时间：$(Get-Date -Format 'yyyy-MM-dd HH:mm')")
[void]$md.AppendLine("- 设备：$Device")
[void]$md.AppendLine("- 用例：$($results.Count)（绿 $($green.Count) / 红 $($red.Count)）")
[void]$md.AppendLine("- 判定：绿=instrumentation OK 且日志无红判定；红=断言失败/崩溃/超时/日志红判定")
[void]$md.AppendLine("")
[void]$md.AppendLine("| 用例 | 结果 | 耗时(s) | 关键数值 | 备注 |")
[void]$md.AppendLine("|---|---|---|---|---|")
foreach ($r in $results) {
    [void]$md.AppendLine(("| {0} | {1} | {2} | {3} | {4} |" -f $r.Id, $r.Status, $r.Sec,
        ($r.Key -replace '\|', '/'), $r.Note))
}
[void]$md.AppendLine("")
[void]$md.AppendLine("## expected-red 棘轮")
if ($unregistered.Count -gt 0) {
    [void]$md.AppendLine("**未登记的红（必须处理）**：")
    foreach ($u in $unregistered) { [void]$md.AppendLine("- $u") }
} else {
    [void]$md.AppendLine("- 未登记的红：0")
}
if ($nowGreen.Count -gt 0) {
    [void]$md.AppendLine("- 登记的红已变绿（请从 expected-red.txt 删除）：")
    foreach ($g in $nowGreen) { [void]$md.AppendLine("  - $g") }
}
if ($missingExpected.Count -gt 0) {
    [void]$md.AppendLine("- expected-red 中列出但本次未跑到的用例：")
    foreach ($m in $missingExpected) { [void]$md.AppendLine("  - $m") }
}

$report = Join-Path $OutDir "suite-report.md"
$md.ToString() | Out-File -Encoding utf8 $report
Write-Host ""
Write-Host "== 绿 $($green.Count) / 红 $($red.Count) =="
foreach ($r in $red) { Write-Host ("  红: {0}  {1} {2}" -f $r.Id, $r.Key, $r.Note) }
Write-Host "报告：$report"

if ($unregistered.Count -gt 0) {
    Write-Host "棘轮：存在未登记的红 → 失败"
    exit 1
}
exit 0
