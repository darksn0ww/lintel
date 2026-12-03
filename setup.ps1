# Lintel setup for Windows: connect to a Google TV (or, experimentally, a Fire TV) over
# Wi-Fi, create settings, install the app and switch it on. Needs nothing but Windows PowerShell; it offers to fetch adb.
#
#   irm <address of this script> | iex
#
# Optional, set before running: $env:TVD_APK = 'my-build.apk'; $env:TVD_CONFIG = 'config.json'

& {
    $ErrorActionPreference = 'Stop'
    $ProgressPreference = 'SilentlyContinue' # the progress bar makes downloads very slow
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

    $Release = 'https://github.com/darksn0ww/lintel/releases/latest/download'
    # SHA-256 of the certificate that signs published releases (also in the README).
    $Signer = '968e4cb1a2a7f0c2831ac7c7f014c34a99d87559e0bc61ff30a6a5aad8943a39'
    $Pkg = 'io.github.darksn0ww.lintel'
    $Service = "$Pkg/$Pkg.HomeOverrideService"
    $Listener = "$Pkg/$Pkg.MediaListener"
    $OldPkg = 'com.home.dashboard' # TV Dashboard, which Lintel replaces
    $base = if ($env:LOCALAPPDATA) { $env:LOCALAPPDATA } else { $HOME }
    $Cache = Join-Path $base 'lintel'
    $here = (Get-Location).ProviderPath

    # ---------- Looks (ASCII only: "irm | iex" can garble anything else) ----------
    $script:StepNumber = 0
    $Steps = 7
    $Rule = '-' * 48
    function Step($title) {
        $script:StepNumber++
        Write-Host "`n$Rule" -ForegroundColor DarkGray
        Write-Host " Step $script:StepNumber of $Steps  " -ForegroundColor Cyan -NoNewline
        Write-Host $title -ForegroundColor White
    }
    function Ok($text) { Write-Host "  [OK] $text" -ForegroundColor Green }
    function Warn($text) { Write-Host "  ! $text" -ForegroundColor Yellow }
    function Show-Banner {
        Write-Host "`n  Lintel  setup" -ForegroundColor Cyan
        Write-Host $Rule -ForegroundColor DarkGray
        Write-Host "  A home screen for your TV, in about five minutes. You need this`n  computer once: afterwards, settings and updates are handled on the TV.`n  Everything is backed up before it changes."
    }

    # ---------- Questions ----------

    function Ask($question, $default = '') {
        $prompt = if ($default) { "$question [$default]" } else { $question }
        $answer = Read-Host $prompt
        if ($null -eq $answer) { throw 'Stopped.' }
        if ($answer.Trim()) { $answer.Trim() } else { "$default" }
    }
    function Secret($question) {
        if ([Console]::IsInputRedirected) { return Ask $question }
        $secure = Read-Host "$question (hidden)" -AsSecureString
        (New-Object System.Net.NetworkCredential('', $secure)).Password.Trim()
    }
    function YesNo($question, $default = 'y') {
        $hint = if ($default -eq 'n') { '(y/N)' } else { '(Y/n)' }
        $answer = Ask "$question $hint"
        if (-not $answer) { $answer = $default }
        $answer -like 'y*'
    }

    # ---------- adb ----------

    function Find-Adb {
        $name = if ($env:OS -eq 'Windows_NT') { 'adb.exe' } else { 'adb' }
        $candidates = @($env:ADB, (Get-Command adb -ErrorAction SilentlyContinue).Source)
        if ($env:ANDROID_HOME) { $candidates += Join-Path $env:ANDROID_HOME "platform-tools/$name" }
        $candidates += Join-Path $Cache "platform-tools/$name"
        foreach ($c in $candidates) { if ($c -and (Test-Path $c -PathType Leaf)) { return $c } }
        if ($env:OS -ne 'Windows_NT') { throw 'adb was not found. On macOS or Linux use setup.sh.' }
        Write-Host "adb (Google's Android tool) isn't installed."
        Write-Host "It can be downloaded from Google into $Cache (licence: https://developer.android.com/studio/terms)."
        if (-not (YesNo 'Download it?')) { throw 'Install adb, then run this again.' }
        New-Item -ItemType Directory -Force $Cache | Out-Null
        $zip = Join-Path $Cache 'platform-tools.zip'
        Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip
        Expand-Archive $zip $Cache -Force
        Remove-Item $zip
        Join-Path $Cache "platform-tools/$name"
    }

    # adb writes ordinary messages to stderr, which must not count as a PowerShell error.
    function Adb {
        $ErrorActionPreference = 'Continue'
        (& $script:AdbPath @args 2>&1 | ForEach-Object { "$_" }) -join "`n"
        $script:AdbExit = $LASTEXITCODE
    }
    function Tv { Adb -s $script:Serial shell @args }

    function Ask-Port($question, $default = '') {
        while ($true) {
            $p = Ask $question $default
            if ($p -match '^\d{1,5}$') { return $p }
            Write-Host '  A port is a number, e.g. 37123.'
        }
    }

    function Show-FireWarning {
        Write-Host ''
        Warn @'
Fire TV support is experimental: nobody has tried it on a Fire TV yet.
    Works only on Fire OS 7, 8 or 14. It does NOT work on:
      - Vega OS: Fire TV Stick 4K Select, Stick HD (2026) and Stick 4K (3rd gen)
      - Fire OS 5 or 6: older sticks, Cube (1st gen) and older TVs
    Expect: Amazon's home screen may flash up before Lintel; selecting the clock
    does nothing; on Fire OS 7 and 8 updates can't install by themselves. A Fire TV update
    could stop the Home button working.
'@
    }

    # Sets $script:Fire for Amazon Fire TV, which is experimental.
    function Select-Device {
        Write-Host "`n  Which device is it?`n  1. Google TV or Android TV`n  2. Amazon Fire TV running Fire OS 7, 8 or 14 (experimental, untested)"
        $script:Fire = $false
        if ((Ask 'Which?' '1') -eq '2') {
            Show-FireWarning
            if (-not (YesNo 'Carry on?' 'n')) { throw 'Nothing was changed.' }
            $script:Fire = $true
        }
    }

    # The TV itself has the last word on what it is. Nothing has been changed yet.
    function Test-Device {
        $maker = (Tv getprop ro.product.manufacturer).Trim()
        $sdk = (Tv getprop ro.build.version.sdk).Trim() -as [int]
        if ($sdk -and $sdk -lt 28) { throw "This TV's system is too old (Fire OS 5 or 6, or Android 8 or earlier). Nothing was changed." }
        if ($maker -eq 'Amazon' -and -not $script:Fire) {
            Show-FireWarning
            if (-not (YesNo 'This is a Fire TV. Carry on?' 'n')) { throw 'Nothing was changed.' }
            $script:Fire = $true
        } elseif ($maker -ne 'Amazon' -and $script:Fire) {
            Warn "This doesn't look like a Fire TV; carrying on as Google TV or Android TV."
            $script:Fire = $false
        }
    }

    function Connect-FireTv {
        Write-Host @'
  1. Settings > My Fire TV > About: select the device's name seven times.
  2. Back in My Fire TV, open Developer options and turn on "ADB debugging".
  3. Find the IP address under My Fire TV > About > Network.
  4. The Fire TV and this computer must be on the same network.
'@
        while ($true) {
            $ip = Ask "`nFire TV IP address"
            if ($ip -notmatch '^[A-Za-z0-9.-]+$') { Write-Host "  That doesn't look like an IP address."; continue }
            $script:Serial = "${ip}:5555" # Fire TV has no pairing code, and always this port
            $result = Adb connect $script:Serial
            foreach ($i in 1..15) {
                $state = (Adb -s $script:Serial get-state).Trim()
                if ($state -eq 'device') { Ok "Connected to $(Tv getprop ro.product.model)."; return }
                if ($state -match 'unauthorized') { Write-Host '  On the TV, tick "Always allow from this computer" and choose OK...' }
                Start-Sleep 2
            }
            Write-Host "  Couldn't connect: $result"
            Adb disconnect $script:Serial | Out-Null # or the TV isn't asked to Allow again
            if (-not (YesNo '  Try again?')) { throw 'Not connected.' }
        }
    }

    function Connect-Tv {
        Write-Host @'
  1. Settings > System > About: select "Android TV OS build" seven times.
     (On some TVs it's Settings > Device Preferences > About > Build.)
  2. Back in System, open Developer options and turn on "Wireless debugging"
     (some TVs call it "USB debugging" or "Network debugging").
  3. The TV and this computer must be on the same network.
  4. Wake the TV first, off its screensaver. If the "Allow" box has already appeared
     behind the screensaver, don't wake the TV with Home: that closes the box.
'@
        while ($true) {
            $ip = Ask "`nTV IP address"
            if ($ip -match '^[A-Za-z0-9.-]+$') { break }
            Write-Host "  That doesn't look like an IP address."
        }
        Write-Host "`n  How should this computer connect?`n  1. With a pairing code: the first time, on Google TV or Android TV 13 or newer`n  2. Without one: already paired, or an older TV that just asks you to Allow"
        $defaultPort = '5555'
        if ((Ask 'Which?' '1') -ne '2') {
            $defaultPort = '' # Wireless debugging picks its own port
            Write-Host '  On the TV, choose "Pair device with pairing code". Keep that box open.'
            while ($true) {
                $port = Ask-Port '  Port shown in the pairing box'
                $code = Ask '  Six-digit pairing code'
                $result = Adb pair "${ip}:$port" $code
                if ($result -match 'Successfully paired') { Ok 'Paired.'; break }
                Write-Host "  Pairing failed: $result"
                if (-not (YesNo '  Try again?')) { throw 'Not paired.' }
            }
            Write-Host "`n  Close the box. The Wireless debugging screen shows a DIFFERENT port for connecting."
        }
        while ($true) {
            $port = Ask-Port 'Connection port' $defaultPort
            $script:Serial = "${ip}:$port"
            $result = Adb connect $script:Serial
            foreach ($i in 1..10) {
                $state = (Adb -s $script:Serial get-state).Trim()
                if ($state -eq 'device') { Ok "Connected to $(Tv getprop ro.product.model)."; return }
                if ($state -match 'unauthorized') { Write-Host '  Choose "Allow" on the TV...' }
                Start-Sleep 2
            }
            Write-Host "  Couldn't connect: $result"
            Adb disconnect $script:Serial | Out-Null # or the TV isn't asked to Allow again
            if (-not (YesNo '  Try again?')) { throw 'Not connected.' }
        }
    }

    # ---------- Backup ----------

    # Saves how the TV (and this folder) were before anything changes, with commands to put it back.
    function Backup-Tv($settingsFile) {
        $dir = Join-Path $here ('lintel-backup-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
        New-Item -ItemType Directory $dir | Out-Null
        $script:BackupDir = $dir
        $restore = New-Object System.Collections.Generic.List[string]
        $restore.Add("# To put the TV back, connect with: adb connect $script:Serial")
        $restore.Add('# then run the lines below. The first removes Lintel, its settings and sign-ins.')
        $restore.Add("adb uninstall $Pkg")
        foreach ($item in 'secure:enabled_accessibility_services', 'secure:accessibility_enabled',
            'secure:enabled_notification_listeners', 'secure:screensaver_enabled', 'system:screen_off_timeout') {
            $ns, $name = $item.Split(':')
            $value = (Tv settings get $ns $name).Trim()
            if ($value -eq 'null') { $restore.Add("adb shell settings delete $ns $name") }
            elseif ($value) { $restore.Add("adb shell `"settings put $ns $name '$value'`"") }
        }
        [IO.File]::WriteAllText((Join-Path $dir 'packages.txt'), (Tv pm list packages))
        $path = @((Tv pm path $Pkg) -split "`n" | Where-Object { $_ -match '^package:' })
        $script:Installed = $path.Count -gt 0
        if ($path.Count) {
            $old = Join-Path $dir 'previous-app.apk'
            Adb -s $script:Serial pull ($path[0] -replace '^package:', '').Trim() $old | Out-Null
            if (-not (Test-Path $old)) { throw "Couldn't back up the installed app; nothing was changed." }
            $restore.Add('# The version you had is previous-app.apk: after uninstalling, adb install previous-app.apk')
        }
        [IO.File]::WriteAllLines((Join-Path $dir 'restore.txt'), $restore)
        foreach ($f in (Join-Path $here 'config.json'), (Join-Path $here 'wallpaper.img'), $settingsFile) {
            if (-not $f -or -not (Test-Path -LiteralPath $f)) { continue }
            $name = Split-Path -Leaf $f
            # A second file of the same name, from somewhere else, gets its own.
            $to = Join-Path $dir $name
            if ((Test-Path $to) -and (Get-FileHash $to).Hash -ne (Get-FileHash -LiteralPath $f).Hash) { $to = Join-Path $dir "settings-used-$name" }
            Copy-Item -LiteralPath $f -Destination $to -Force
        }
        Ok "Saved to $dir"
        Warn "It can hold your tokens and private links, and Windows doesn't restrict who on this PC`n    can read it. Don't keep it in a synced folder such as OneDrive."
    }

    # ---------- App ----------

    # Fails unless the APK has a v2 signature (which every supported Android checks) with the published
    # certificate, and any v3 or v3.1 entry names the same one. It reads the APK Signing Block; Android
    # itself checks, at install, that the signature matches that certificate.
    function Test-Signer($path) {
        try {
            $b = [IO.File]::ReadAllBytes($path)
            function U32($at) { [long][BitConverter]::ToUInt32($b, [int]$at) }
            function U64($at) { [long][BitConverter]::ToUInt64($b, [int]$at) }
            $eocd = $b.Length - 22
            if ((U32 $eocd) -ne 101010256 -or $b[$eocd + 20] -ne 0 -or $b[$eocd + 21] -ne 0) { return $false }
            $cd = U32 ($eocd + 16)
            if ([Text.Encoding]::ASCII.GetString($b, [int]($cd - 16), 16) -cne 'APK Sig Block 42') { return $false }
            $size = U64 ($cd - 24)
            $block = $cd - $size - 8
            if ($block -lt 0 -or (U64 $block) -ne $size) { return $false }
            $pos = $block + 8
            $end = $cd - 24
            $v2 = 0
            $sha = [Security.Cryptography.SHA256]::Create()
            while ($pos -lt $end) {
                $len = U64 $pos
                if ($len -lt 4 -or $len -gt $end - $pos) { return $false }
                # signature schemes v2, v3 and v3.1
                if (@(1896449818, 4031998144, 462663009) -contains (U32 ($pos + 8))) {
                    $at = $pos + 16
                    $stop = $at + (U32 ($pos + 12))
                    if ($stop -gt $pos + 8 + $len) { return $false }
                    while ($at -lt $stop) {
                        $cert = $at + 12 + (U32 ($at + 8)) + 4 # past the digests and the certificate list's length
                        $hash = $sha.ComputeHash($b, [int]($cert + 4), [int](U32 $cert))
                        if ((($hash | ForEach-Object { $_.ToString('x2') }) -join '') -ne $Signer) { return $false }
                        if ((U32 ($pos + 8)) -eq 1896449818) { $v2++ }
                        $at += 4 + (U32 $at)
                    }
                }
                $pos += 8 + $len
            }
            return $v2 -gt 0
        } catch { return $false }
    }

    function Get-Apk($folder) {
        Write-Host '  Downloading the latest release...'
        $apk = Join-Path $folder 'lintel.apk'
        $sums = Join-Path $folder 'SHA256SUMS.txt'
        Invoke-WebRequest -UseBasicParsing "$Release/lintel.apk" -OutFile $apk
        Invoke-WebRequest -UseBasicParsing "$Release/SHA256SUMS.txt" -OutFile $sums
        $hash = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
        if (-not (Select-String -Path $sums -Pattern "^$hash .*lintel\.apk" -Quiet)) {
            throw "The download doesn't match its published checksum; nothing was installed."
        }
        if (-not (Test-Signer $apk)) { throw "The download isn't signed with this project's key; nothing was installed." }
        Ok 'Checksum and signature are right.'
        $apk
    }

    # ---------- Settings ----------

    function Set-Location-Settings($config) {
        Write-Host "`nWeather location`n  1. A town you choose`n  2. Automatic, from your internet connection (the TV's public IP address goes to geojs.io)"
        $mode = Ask 'Which?' '1'
        while ($true) {
            $town = if ($mode -ne '2') { Ask '  Town (blank for automatic)' } else { '' }
            if (-not $town) { $config.location = 'auto'; return }
            $reply = Invoke-RestMethod "https://geocoding-api.open-meteo.com/v1/search?count=5&name=$([uri]::EscapeDataString($town))"
            $found = @($reply.results | Where-Object { $_ })
            if (-not $found.Count) { Write-Host '  Nothing found; try a nearby town.'; continue }
            for ($i = 0; $i -lt $found.Count; $i++) { Write-Host "  $($i + 1). $($found[$i].name), $($found[$i].admin1), $($found[$i].country)" }
            $choice = (Ask '  Which one?' '1') -as [int]
            if ($choice -ge 1 -and $choice -le $found.Count) {
                $p = $found[$choice - 1]
                $config.place = $p.name; $config.latitude = $p.latitude; $config.longitude = $p.longitude
                return
            }
        }
    }

    function Set-Wallpaper($config, $folder) {
        Write-Host "`nWallpaper`n  1. Random photos from Unsplash (needs a free access key)`n  2. Your own picture: a file on this computer, or a web link`n  3. Plain background"
        switch (Ask 'Which?' '1') {
            '1' { $v = Secret '  Unsplash access key (blank for a plain background)'; if ($v) { $config.unsplashKey = $v } }
            '2' {
                while ($true) {
                    $v = (Ask '  File path or https:// link (blank to skip)').Trim([char[]]"`"' ")
                    if (-not $v) { return }
                    if ($v -match '^https?://') { $config.wallpaper = $v; return }
                    if ($v -notmatch '\.(jpe?g|png|webp)$') { Write-Host '  Use a .jpg, .png or .webp picture.'; continue }
                    if (Test-Path -LiteralPath $v -PathType Leaf) {
                        Copy-Item -LiteralPath $v -Destination (Join-Path $folder 'wallpaper.img') -Force
                        $config.wallpaper = 'file'; return
                    }
                    Write-Host "  Can't find that file."
                }
            }
        }
    }

    # Numbered menu of entity IDs; returns the chosen ones.
    function Pick($title, $ids, [switch]$Several) {
        $ids = @($ids | Where-Object { $_ })
        if (-not $ids.Count) { return }
        Write-Host "`n  $title"
        for ($i = 0; $i -lt $ids.Count; $i++) { Write-Host ('   {0,2}. {1}' -f ($i + 1), $ids[$i]) }
        $question = if ($Several) { '  Numbers separated by commas, or blank for none' } else { '  Number, or blank for none' }
        $numbers = [regex]::Matches((Ask $question), '\d+') | ForEach-Object { [int]$_.Value }
        $chosen = @($numbers | Where-Object { $_ -ge 1 -and $_ -le $ids.Count } | ForEach-Object { $ids[$_ - 1] })
        if ($Several) { $chosen } else { $chosen | Select-Object -First 1 }
    }

    function Set-HomeAssistant($config) {
        Write-Host "`n  In Home Assistant, make a user for the TV with Administrator off, sign in as it,`n  and create a token under Security > Long-lived access tokens."
        while ($true) {
            $url = (Ask '  Home Assistant address, e.g. http://192.168.1.10:8123').TrimEnd('/')
            $token = Secret '  Long-lived access token'
            try { $states = Invoke-RestMethod "$url/api/states" -Headers @{ Authorization = "Bearer $token" } -TimeoutSec 10; break }
            catch { Write-Host "  Couldn't read Home Assistant. Check the address and token." }
            if (-not (YesNo '  Try again?')) { return }
        }
        $all = @($states | ForEach-Object { $_.entity_id } | Sort-Object)
        function Of($domains, $like = '.') { $all | Where-Object { $_ -match "^($domains)\." -and $_ -match $like } }

        $h = [ordered]@{ url = $url; token = $token }
        $v = Pick 'Thermostat for the heating card' (Of 'climate')
        if ($v) {
            $h.climate = $v
            $v = Pick 'Room temperature sensor (optional)' (Of 'sensor' 'temperature'); if ($v) { $h.temperature = $v }
            $v = Pick 'Humidity sensor (optional)' (Of 'sensor' 'humidity'); if ($v) { $h.humidity = $v }
        }
        $v = Pick 'Robot vacuum for the smart home panel' (Of 'vacuum')
        if ($v) {
            $h.vacuum = $v
            $v = Pick 'Its battery sensor (optional)' (Of 'sensor' 'battery'); if ($v) { $h.battery = $v }
            $maps = @(Pick 'Vacuum maps to show, one per floor (optional)' (Of 'image') -Several)
            if ($maps.Count) {
                $h.maps = $maps
                $v = Pick 'Which one names the floor in use? (optional)' (Of 'select' 'selected_map'); if ($v) { $h.mapSelect = $v }
                if ($maps.Count -gt 1) {
                    $v = Pick 'Only one dock? Pick its floor, shown while docked (blank if each floor has a dock)' $maps; if ($v) { $h.dockMap = $v }
                }
            }
        }
        $script:HaCameras = @(foreach ($d in @(Pick 'Cameras to show from Home Assistant (you can add RTSP links after)' (Of 'camera') -Several)) {
            [ordered]@{ name = (Ask "  Name for $d" (($d.Split('.')[1] -replace '_[a-z]*_resolution_channel.*', '') -replace '_', ' ')); entity = $d }
        })
        $devices = @(foreach ($d in @(Pick 'Plugs and lights the TV may switch' (Of 'light|switch|fan|input_boolean') -Several)) {
            [ordered]@{ name = (Ask "  Name for $d" ($d.Split('.')[1] -replace '_', ' ')); entity = $d }
        })
        if ($devices.Count) { $h.devices = $devices }
        $config.homeAssistant = $h
    }

    function Set-Nest($config) {
        Write-Host "`n  Nest is experimental. You need your own Google Device Access project (see the README)."
        $project = Ask '  Device Access project ID'
        $client = Ask '  OAuth client ID'
        $key = Secret '  OAuth client secret'
        $query = "redirect_uri=https%3A%2F%2Fwww.google.com&access_type=offline&prompt=consent&client_id=$([uri]::EscapeDataString($client))&response_type=code&scope=https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fsdm.service"
        Write-Host "`n  Open this, choose your home and thermostat, and allow access:`n`n  https://nestservices.google.com/partnerconnections/$project/auth?$query`n"
        $pasted = Ask "  Paste the address of the google.com page you end up on"
        if ($pasted -notmatch '[?&]code=([^&]+)') { Write-Host '  No code in that address; Nest not added.'; return }
        $form = @{ client_id = $client; client_secret = $key; code = [uri]::UnescapeDataString($Matches[1]); grant_type = 'authorization_code'; redirect_uri = 'https://www.google.com' }
        try { $tokens = Invoke-RestMethod 'https://www.googleapis.com/oauth2/v4/token' -Method Post -Body $form }
        catch { Write-Host '  Google refused the code; Nest not added.'; return }
        if (-not $tokens.refresh_token) { Write-Host '  Google sent no refresh token; Nest not added.'; return }
        # Google only finishes linking after the device list has been requested once.
        try { Invoke-RestMethod "https://smartdevicemanagement.googleapis.com/v1/enterprises/$project/devices" -Headers @{ Authorization = "Bearer $($tokens.access_token)" } | Out-Null } catch { }
        $config.nest = [ordered]@{ projectId = $project; clientId = $client; clientSecret = $key; refreshToken = $tokens.refresh_token }
    }

    function New-Config($path) {
        Write-Host '  Leave anything blank to skip it.'
        $config = [ordered]@{}
        Set-Location-Settings $config
        Set-Wallpaper $config (Split-Path -Parent $path)
        Write-Host "`nCalendar widget`n  1. A plain calendar showing this month`n  2. Upcoming events from your web calendars"
        $calendars = @()
        if ((Ask 'Which?' '1') -eq '2') {
            $calendars = @(while ($v = Ask '  Calendar link, webcal:// or https:// .ics (blank when done)') { $v })
        }
        $config.calendars = $calendars
        $script:HaCameras = @()
        if ($script:HomeAssistant) {
            Set-HomeAssistant $config
        } else {
            Write-Host "`nHeating (read-only without Home Assistant)`n  1. None`n  2. Straight from tado`n  3. Straight from Google Nest (experimental)"
            switch (Ask 'Which?' '1') {
                '2' {
                    $config.tado = $true
                    $config.tadoZone = Ask '  Room name (blank for the first)'
                    Write-Host '  After installing, select the heating card on the TV to sign in.'
                }
                '3' { Set-Nest $config }
            }
        }
        Write-Host "`nCameras by RTSP link"
        $cameras = @(while ($name = Ask 'Camera name (blank when done)') {
            $camera = [ordered]@{ name = $name; url = (Ask '  Low quality RTSP link (for the tile)') }
            $hd = Ask '  High quality link for full screen (optional)'
            if ($hd) { $camera.hd = $hd }
            if ($camera.url) { $camera }
        })
        $config.cameras = @($script:HaCameras) + @($cameras)
        Save-Text $path (ConvertTo-Json -InputObject $config -Depth 6)
        Ok "Saved to $path. It holds private links and keys: don't share it."
    }

    # No byte order mark: Android's JSON reader rejects it.
    function Save-Text($path, $text) { [IO.File]::WriteAllText($path, $text, (New-Object System.Text.UTF8Encoding($false))) }

    # Sets $script:HomeAssistant, after saying what each choice gives and costs.
    function Select-HomeAssistant {
        Write-Host @'

  Home Assistant is a free smart home server. Lintel works with or without it:

                                        With         Without
  Weather, calendar, apps, now playing  yes          yes
  Camera pictures and full screen       yes          yes
  Heating on the home screen            yes          tado or Nest only
  Changing the temperature              yes          no
  Next scheduled temperature (tado)     yes          no
  Vacuum, lights and plugs              yes          no
  Doorbell and motion pop-ups           yes          no
  Quicker, lighter camera thumbnails    yes          no
  Cameras picked from a list, no links  yes          no

  With it: you need a Home Assistant server that the TV can reach, and a token for it.
  Without it: tado allows about 100 requests a day, so readings are less frequent;
  Google Nest is experimental and needs your own Google developer project.

  1. Set up with Home Assistant
  2. Set up without it
'@
        $script:HomeAssistant = (Ask 'Which?' '2') -eq '1'
    }

    # Where the settings come from: a file to send, or nothing to keep what's on the TV.
    function Select-Settings {
        Step 'Settings'
        $script:Generated = $false
        if ($script:Config) { Ok "Using $script:Config"; return }
        $local = Join-Path $here 'config.json'
        if ((Test-Path $local) -and (YesNo 'Use the config.json in this folder?')) { $script:Config = $local; return }
        if ($script:Installed) {
            Write-Host "`n  1. Keep the settings on the TV, and change them from your phone (recommended)`n  2. Answer the questions again here, which replaces them"
        } else {
            Write-Host "`n  1. Set up from your phone once it's installed: a short guide asks there (recommended)`n  2. Answer the questions here instead (needed for Google Nest, or tado without Home Assistant)"
        }
        $choice = Ask 'Which?' '1'
        # Keeping what's on the TV: nothing to decide.
        if ($choice -ne '2' -and $script:Installed) { return }
        if ($choice -eq '2') {
            Select-HomeAssistant
            if ((Test-Path $local) -and -not (YesNo 'Overwrite the existing config.json?' 'n')) { throw 'Nothing changed.' }
            New-Config $local
            $script:Config = $local
            $script:Generated = $true
        } else {
            Write-Host "`n  Nothing else to answer about settings here: on the TV, choose Settings from phone and a short`n  guide asks for the rest."
            $script:Scratch = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid())
            New-Item -ItemType Directory $script:Scratch | Out-Null
            $script:Config = Join-Path $script:Scratch 'config.json'
            $script:Generated = $true
            Save-Text $script:Config '{}'
        }
    }

    # How new releases arrive: auto, manual or off.
    function Select-Updates {
        Step 'Updates'
        if ($script:Config -and -not $script:Generated) { # your own file decides
            $auto = (Get-Content -Raw -LiteralPath $script:Config) -match '"autoUpdate"\s*:\s*true'
            $script:Updates = if ($auto) { 'auto' } else { 'manual' }
            Ok "Your settings file says: $(if ($auto) { 'install automatically' } else { 'just tell me' })."
            return
        }
        Write-Host "`n  1. Install them automatically while the screensaver is on`n  2. Tell me, and I'll choose Update on the TV`n  3. Don't check"
        $choice = Ask 'Which?' '2'
        $script:Updates = if ($choice -eq '1') { 'auto' } elseif ($choice -eq '3') { 'off' } else { 'manual' }
        if (-not $script:Config) {
            Write-Host '  Your settings on the TV are being kept: change this from Settings from phone.'
            return
        }
        $flag = if ($script:Updates -eq 'auto') { '"autoUpdate":true' } elseif ($script:Updates -eq 'off') { '"updateCheck":false' } else { '' }
        if (-not $flag) { return }
        # Our own freshly written file: add the answer to it.
        $rest = ((Get-Content -Raw -LiteralPath $script:Config).Trim()).Substring(1)
        if ($rest.Trim() -ne '}') { $flag = "$flag," }
        Save-Text $script:Config "{$flag$rest"
    }

    # ---------- Screensaver ----------

    function Set-Screensaver {
        $on = (Tv settings get secure screensaver_enabled).Trim()
        $ms = (Tv settings get system screen_off_timeout).Trim() -as [long]
        $now = if ($on -eq '0') { "never (it's off)" } elseif ($ms) { "after $([math]::Floor($ms / 60000)) minutes" } else { 'after an unknown time' }
        Write-Host "  The TV's ambient screensaver currently starts $now.`n  1. Leave it as it is`n  2. Change how long it waits`n  3. Turn it off (the TV may switch its screen off instead)"
        switch (Ask 'Which?' '1') {
            '2' {
                while ($true) {
                    $minutes = Ask '  Minutes before it starts' '10'
                    if ($minutes -match '^[1-9]\d{0,3}$') { break }
                    Write-Host '  A whole number of minutes, from 1.'
                }
                Tv settings put system screen_off_timeout ([long]$minutes * 60000) | Out-Null
                Tv settings put secure screensaver_enabled 1 | Out-Null
                Ok "Set to $minutes minutes."
            }
            '3' {
                Tv settings put secure screensaver_enabled 0 | Out-Null
                Write-Host '  Off. Run this again and choose 2 to turn it back on.'
            }
        }
    }

    # ---------- Updates ----------

    function Test-MayInstall { (Tv cmd appops get $Pkg REQUEST_INSTALL_PACKAGES) -match 'REQUEST_INSTALL_PACKAGES: allow' }

    # Only ever with a typed yes: it lets the app install software on the TV.
    function Set-AutoUpdate($path) {
        $auto = $path -and (Get-Content -Raw -LiteralPath $path) -match '"autoUpdate"\s*:\s*true'
        if (-not $auto -and $script:Updates -eq 'off') { return }
        if ($auto -and ((Tv getprop ro.build.version.sdk).Trim() -as [int]) -in 1..30) {
            Warn "This TV's Android is too old to update by itself. Choose Update on the TV instead."
            $script:Updates = 'manual'
        }
        if (Test-MayInstall) { return }
        Write-Host "`n  Install its own updates" -ForegroundColor White
        Write-Host "  Android's permission to install apps. Android only accepts an update signed with the same`n  key as the installed app."
        if ((Tv getprop ro.product.manufacturer).Trim() -eq 'TCL') {
            Warn "TCL TVs don't restart the Home button after an update. Run the watchdog container`n    (see the watchdog folder) if you allow updates."
        }
        if (YesNo 'Allow it on this TV?' 'n') {
            Tv cmd appops set $Pkg REQUEST_INSTALL_PACKAGES allow | Out-Null
            if (Test-MayInstall) { Ok 'Allowed.' }
            else { Warn "That didn't work. The TV will ask when you update." }
        } else { Write-Host '  Not allowed. The TV will ask when you first choose Update.' }
    }

    # TV Dashboard is a separate app, so it stays until you say. Its settings aren't carried over.
    function Remove-Old {
        if (-not "$(Tv pm path $OldPkg)".Trim()) { return }
        Write-Host "`n  TV Dashboard, which Lintel replaces, is still installed. Lintel has taken over the Home button.`n  Removing it also removes its settings, so check Lintel is set up how you want first."
        if (YesNo 'Remove TV Dashboard now?' 'n') {
            $path = @((Tv pm path $OldPkg) -split "`n" | Where-Object { $_ -match '^package:' })
            $copy = Join-Path $script:BackupDir 'tv-dashboard.apk'
            if ($path.Count) { Adb -s $script:Serial pull ($path[0] -replace '^package:', '').Trim() $copy | Out-Null }
            if (-not (Test-Path $copy)) { Warn "Couldn't save a copy of it, so it stays."; return }
            Adb -s $script:Serial uninstall $OldPkg | Out-Null
            Ok 'Removed.'
        } else { Write-Host '  Kept. Run this again later to remove it.' }
    }

    function Test-MayListen { "$(Tv settings get secure enabled_notification_listeners)".Contains($Listener) }

    # Allows notification access. The TV can take a moment to say so, so wait before judging.
    function Enable-Listener {
        Tv cmd notification allow_listener $Listener | Out-Null
        foreach ($i in 1..5) {
            if (Test-MayListen) { return $true }
            Start-Sleep 1
        }
        return $false
    }

    # Everything Lintel needs permission for, asked one at a time, then checked on the TV itself.
    function Grant-Access($path) {
        Step 'Access'
        Write-Host "  Lintel can ask for three things. Each is optional, and you can run this again to change`n  your mind. Nothing else on the TV is touched."
        Write-Host "`n  Home button  (an accessibility service)" -ForegroundColor White
        Write-Host "  Makes Home open Lintel, and lets it show camera pop-ups. Android sends it every remote`n  key press; it acts on Home, and on Back only to close a pop-up."
        if (YesNo 'Allow it?') {
            if (Enable-HomeButton) { Ok 'On.' }
            elseif ($script:Fire) { Warn "It didn't start. This Fire TV may not allow it; restore.txt puts things back." }
            else { Warn "It didn't start. Turn it on in Settings > System > Accessibility." }
        }

        Write-Host "`n  Notification access" -ForegroundColor White
        Write-Host "  For Continue watching, Now playing and the music screen: it shows what's playing.`n  Lintel doesn't read your notifications."
        if (Test-MayListen) {
            Tv cmd notification disallow_listener $Listener | Out-Null
            Start-Sleep 1
            if (Enable-Listener) { Ok 'Already allowed.' } else { Warn "It didn't come back on. Run this again." }
        } elseif (YesNo 'Allow it?') {
            if (Enable-Listener) { Ok 'Allowed.' } else { Warn "That didn't work. Run this again, or do without those features." }
        }

        Set-AutoUpdate $path

        if ((Tv getprop ro.product.manufacturer).Trim() -eq 'TCL') {
            Write-Host "`n  Auto-start  (TCL only)" -ForegroundColor White
            Write-Host "  Lets Lintel come back by itself after an update. The TV switches it off again at every`n  restart, which is what the watchdog is for."
            if (YesNo 'Allow it?') { Tv cmd appops set $Pkg AUTO_START allow | Out-Null }
        }

        Write-Host "`n  What Lintel is allowed to do on this TV now:"
        if (Test-Bound) { Ok 'Home button' } else { Write-Host "  - Home button: off, so Home opens the TV's own screen" }
        if (Test-MayListen) { Ok 'Notification access' } else { Write-Host '  - Notification access: off' }
        if (Test-MayInstall) { Ok 'Install its own updates' } else { Write-Host '  - Install its own updates: not yet. The TV asks when you first choose Update' }
        if ((Tv getprop ro.product.manufacturer).Trim() -eq 'TCL') {
            if ("$(Tv cmd appops get $Pkg AUTO_START)" -match 'AUTO_START: allow') { Ok 'Auto-start, until the TV restarts' } else { Write-Host '  - Auto-start: off' }
        }
    }

    # What happens from now on, so this computer can be put away.
    function Show-Finished {
        $how = if ($script:Updates -eq 'auto') { 'install themselves during the screensaver' }
               elseif ($script:Updates -eq 'off') { 'not checked' }
               else { 'a notice appears; choose Update in the Apps row' }
        Write-Host "`n$Rule" -ForegroundColor DarkGray
        Write-Host "  [OK] Done. You shouldn't need this computer again.`n" -ForegroundColor Green
        Write-Host "  - Settings    Apps row > Settings from phone (the first time, it guides you)`n  - Favourites  hold OK on any app`n  - Updates     $how"
        if ((Tv getprop ro.product.manufacturer).Trim() -eq 'TCL') {
            Write-Host ''
            Warn "TCL TVs switch the Home button off after a restart. Run the watchdog container to`n    switch it back on; it needs debugging left on. Without it, run this script again."
        } elseif ($script:Fire) {
            Write-Host "`n  Now turn ADB debugging off: Settings > My Fire TV > Developer options.`n  If the Home button stops working after a Fire TV update, run this script again."
        } else {
            Write-Host "`n  Now turn debugging off on the TV: Settings > System > Developer options."
            Write-Host '  (Leave it on only if you run the watchdog.)' -ForegroundColor DarkGray
        }
    }

    # ---------- Install ----------

    function Start-App { Tv am start -n "$Pkg/.MainActivity" | Out-Null }
    function Test-Bound { (Tv dumpsys accessibility) -match 'label=Lintel Home button' }

    # Writes favourites rearranged on the TV back into a settings file, unless the file's own list
    # has been changed since: then the file wins, as it does on the TV.
    function Get-Favourites($path) {
        $saved = (Tv cat "/sdcard/Android/data/$Pkg/files/favourites.json") -replace '[\r\n]', '' # written without spaces
        if ($saved -notmatch '"list":\[([^\]]*)\]') { return }
        $list = $Matches[1]
        if ($saved -notmatch '"config":\[([^\]]*)\]') { return }
        $base = $Matches[1]
        $full = (Resolve-Path -LiteralPath $path).ProviderPath
        $text = [IO.File]::ReadAllText($full)
        $mine = if (($text -replace '\s', '') -match '"favourites":\[([^\]]*)\]') { $Matches[1] } else { '' }
        if ($mine -cne $base -or $list -ceq $base) { return }
        # It comes from the TV, so accept package names and nothing else.
        if ($list -notmatch '^("[A-Za-z0-9_.]+"(,"[A-Za-z0-9_.]+")*)?$') { return }
        $new = '"favourites": [' + $list + ']'
        $pattern = [regex]'"favourites"\s*:\s*\[[^\]]*\]'
        $text = if ($pattern.IsMatch($text)) { $pattern.Replace($text, $new, 1) }
                else { ([regex]'\{').Replace($text, "{`n  $new,", 1) }
        [IO.File]::WriteAllText($full, $text, (New-Object System.Text.UTF8Encoding($false)))
        Write-Host "  Copied your favourites from the TV into $path"
    }

    function Send-Config($path) {
        Get-Favourites $path
        $dest = "/sdcard/Android/data/$Pkg/files"
        Tv mkdir -p $dest | Out-Null
        if ((Get-Content -Raw -LiteralPath $path | ConvertFrom-Json).wallpaper -eq 'file') {
            $picture = Join-Path (Split-Path -Parent $path) 'wallpaper.img'
            if (Test-Path $picture) { Adb -s $script:Serial push $picture "$dest/wallpaper" | Out-Null }
            else { Write-Host "  No wallpaper.img next to the settings; keeping what's on the TV." }
        }
        Adb -s $script:Serial push $path "$dest/config.json" | Out-Null
        if ($script:AdbExit -ne 0) { throw "Couldn't copy the settings to the TV." }
        Tv am force-stop $Pkg | Out-Null # the app moves the file into private storage when it starts
        Start-Sleep 1
        Start-App
        Start-Sleep 4
        if ((Tv ls $dest) -match 'config\.json') { Write-Host '  Settings NOT imported: check config.json for mistakes. The TV keeps its old ones.' }
        else { Write-Host '  Settings imported.' }
    }

    function Enable-HomeButton { # keeps any other accessibility services you use
        $current = (Tv settings get secure enabled_accessibility_services).Trim()
        # "null" or a list of services; anything else means the read failed, so change nothing.
        if ($current -notmatch '^[A-Za-z0-9_.$/:]+$') { return $false }
        # The old app's Home button goes too: two apps answering Home would fight over it.
        $others = @($current.Split(':') | Where-Object { $_ -and $_ -ne 'null' -and $_ -ne $Service -and -not $_.StartsWith("$OldPkg/") })
        foreach ($attempt in 1..5) {
            Start-Sleep 4
            if ($others.Count) { Tv settings put secure enabled_accessibility_services ($others -join ':') | Out-Null }
            else { Tv settings delete secure enabled_accessibility_services | Out-Null }
            Tv settings put secure accessibility_enabled 0 | Out-Null
            Start-Sleep 2
            Tv settings put secure enabled_accessibility_services (($others + $Service) -join ':') | Out-Null
            Tv settings put secure accessibility_enabled 1 | Out-Null
            Start-Sleep 3
            if (Test-Bound) { return $true }
        }
        $false
    }

    # ---------- Run ----------
    # Errors are thrown, never "exit": under "irm | iex" that would close your window.

    $apk = $env:TVD_APK
    $script:Config = $env:TVD_CONFIG
    if ($apk) { $apk = (Resolve-Path $apk).ProviderPath }
    if ($script:Config) { $script:Config = (Resolve-Path $script:Config).ProviderPath }
    $work = $null
    $script:Scratch = $null
    $script:Updates = 'manual'
    $script:Installed = $false
    $script:HomeAssistant = $false
    try {
        Show-Banner
        Select-Device
        $script:AdbPath = Find-Adb
        # adb leaves a background server running, and Windows locks the folder it was started
        # from: start it elsewhere, so the folder with your backups can be deleted afterwards.
        Push-Location -LiteralPath $base
        try { Adb start-server | Out-Null } finally { Pop-Location }
        if ($script:Fire) {
            Step 'Turn on ADB debugging on the Fire TV'
            Connect-FireTv
        } else {
            Step 'Turn on Wireless debugging on the TV'
            Connect-Tv
        }
        Test-Device
        Step 'Back up'
        Backup-Tv $script:Config

        if (-not $apk) {
            $work = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid())
            New-Item -ItemType Directory $work | Out-Null
            $apk = Get-Apk $work
        }
        Select-Settings
        Select-Updates

        Step 'Install'
        $result = Adb -s $script:Serial install -r $apk
        if ($result -notmatch 'Success') {
            if ($result -match 'UPDATE_INCOMPATIBLE') {
                $result += "`nThe installed copy was signed with a different key. Uninstall it first (this removes its`nsettings and sign-ins): adb uninstall $Pkg"
            }
            throw "Install failed: $result"
        }
        Tv cmd package compile -m speed -f $Pkg | Out-Null
        Start-App # a freshly installed app's services won't bind until it has run once
        Start-Sleep 3
        Ok 'Installed.'
        if ($script:Config) { Send-Config $script:Config }
        Grant-Access $script:Config

        Step 'Screensaver'
        if ($script:Fire) { Write-Host '  Left as it is. Change it in Settings > Display & Sounds > Screen Saver.' }
        else { Set-Screensaver }

        Start-App
        Remove-Old
        Show-Finished
    } finally {
        if ($work) { Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue }
        if ($script:Scratch) { Remove-Item $script:Scratch -Recurse -Force -ErrorAction SilentlyContinue }
    }
}
