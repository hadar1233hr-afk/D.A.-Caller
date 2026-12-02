# OWNER-LOCAL INSTRUCTION ARTIFACT: NOT EXECUTED BY CODEX.
# Use the EXISTING JKS only. Never run init or generate a replacement.
# Run in Windows PowerShell 5.1 or PowerShell 7 with existing keytool and gh.
# Prerequisites: gh is already authenticated as the authorized repository owner;
# source JKS/password files are private and OUTSIDE every Git repository;
# backup destination is a PRIVATE, independently recoverable medium/account under
# owner control (for example an independently mounted encrypted owner drive).
# A second folder on the same disk/computer is not an independent backup.
# Never enable Start-Transcript, command tracing, or echo secret variables.
$ErrorActionPreference = 'Stop'
$repository = 'hadar1233hr-afk/D.A.-Caller'
$expectedCertificate = 'c48c08f768c34eb9f6a07934d9cdab2a973b1c44a829497e5169f5dd87efd4fe'
$keytool = (Get-Command keytool -ErrorAction Stop).Source
$gh = (Get-Command gh -ErrorAction Stop).Source
$jks = (Resolve-Path -LiteralPath (Read-Host 'Full private path to the EXISTING JKS')).Path
$passwordFile = (Resolve-Path -LiteralPath (Read-Host 'Full private path to its EXISTING one-line password file')).Path
$backupRoot = (Resolve-Path -LiteralPath (Read-Host 'Existing independent PRIVATE backup root, under your control')).Path

function Assert-OutsideGit([string] $FileOrDirectory) {
    $directory = if ([IO.Directory]::Exists($FileOrDirectory)) { $FileOrDirectory } else { [IO.Path]::GetDirectoryName($FileOrDirectory) }
    while ($directory) {
        if (Test-Path -LiteralPath (Join-Path $directory '.git')) {
            throw 'Private signing/backup paths must be outside every Git repository.'
        }
        $parent = [IO.Directory]::GetParent($directory)
        $directory = if ($null -eq $parent) { $null } else { $parent.FullName }
    }
}
Assert-OutsideGit $jks
Assert-OutsideGit $passwordFile
Assert-OutsideGit $backupRoot
if (-not [IO.File]::Exists($jks) -or -not [IO.File]::Exists($passwordFile)) { throw 'Existing JKS or password file is missing.' }

# Actual existing keytool arguments; password is read from file, never argv/chat.
# Temporarily capture native stderr as text, including harmless JKS warnings.
$previousPreference = $ErrorActionPreference
try {
    $ErrorActionPreference = 'Continue'
    $certificateText = (& $keytool '-J-Duser.language=en' '-J-Duser.country=US' '-list' '-v' '-keystore' $jks '-storepass:file' $passwordFile '-alias' 'da-caller' 2>&1 | Out-String)
    $keytoolExit = $LASTEXITCODE
} finally { $ErrorActionPreference = $previousPreference }
if ($keytoolExit -ne 0) { throw 'Local certificate inspection failed; output withheld. Keep the existing key and investigate locally.' }
$certificateMatches = [regex]::Matches($certificateText, 'SHA256:\s*([A-Fa-f0-9:]+)')
if ($certificateMatches.Count -ne 1 -or $certificateText -notmatch 'Entry type:\s*PrivateKeyEntry') { throw 'Expected exactly one certificate at alias da-caller with a private-key entry.' }
$actualCertificate = $certificateMatches[0].Groups[1].Value.Replace(':','').ToLowerInvariant()
if ($actualCertificate -cne $expectedCertificate) { throw 'Certificate differs from the owner-approved public pin. Stop; do not generate another key.' }

# CI accepts one UTF-8 password line (optional final CRLF/LF), not a multiline secret.
# The CURRENT Gradle signing config requires the key password == store password.
# keytool -list verifies the store/certificate, not private-key password decryption;
# only the genuine signed build will confirm that condition.
$passwordText = [IO.File]::ReadAllText($passwordFile)
$passwordMatch = [regex]::Match($passwordText, '\A([^\r\n\x00]{6,4096})(?:\r?\n)?\z')
if (-not $passwordMatch.Success) { throw 'Password file must contain one supported line (6..4096 characters); do not paste it in chat.' }
$password = $passwordMatch.Groups[1].Value

# Back up BOTH existing files, never overwrite a different backup.
$backupDirectory = Join-Path $backupRoot 'DA-CALLER-permanent-0.15'
if (-not (Test-Path -LiteralPath $backupDirectory)) { $null = New-Item -ItemType Directory -Path $backupDirectory }
$backupJks = Join-Path $backupDirectory 'da-caller.jks'
$backupPassword = Join-Path $backupDirectory 'store-password.txt'
foreach ($pair in @(@($jks, $backupJks), @($passwordFile, $backupPassword))) {
    $sourcePath = $pair[0]
    $destinationPath = $pair[1]
    if (-not (Test-Path -LiteralPath $destinationPath)) { Copy-Item -LiteralPath $sourcePath -Destination $destinationPath }
    if ((Get-FileHash -LiteralPath $sourcePath -Algorithm SHA256).Hash -cne (Get-FileHash -LiteralPath $destinationPath -Algorithm SHA256).Hash) { throw 'Backup byte comparison failed; keep the original key and stop.' }
}
# SHA comparisons prove copies equal; the OWNER must separately confirm this
# medium/account is independent, private, accessible, and recoverable later.
Write-Host 'Existing certificate matches the approved public pin; both backup files compare equal.'
Write-Host 'Confirm the backup medium is independent/private and recovery is under your control before proceeding.'
$backupConfirmed = Read-Host 'Type BACKUP VERIFIED only after checking that independent backup'
if ($backupConfirmed -cne 'BACKUP VERIFIED') { throw 'Independent owner backup is not confirmed; no secrets were uploaded.' }

function Set-RepositorySecretWithoutNewline([string] $Name, [string] $Value) {
    if ($Name -notin @('DA_CALLER_KEYSTORE_BASE64','DA_CALLER_KEYSTORE_PASSWORD','DA_CALLER_CERT_SHA256')) { throw 'Unexpected secret name.' }
    $process = [Diagnostics.Process]::new()
    $process.StartInfo.FileName = $gh
    # All argv here are PUBLIC fixed names. Values use stdin only.
    $process.StartInfo.Arguments = "secret set $Name --repo $repository"
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardInput = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true
    $bytes = [Text.Encoding]::UTF8.GetBytes($Value)
    try {
        if (-not $process.Start()) { throw 'gh did not start.' }
        $outputTask = $process.StandardOutput.ReadToEndAsync()
        $errorTask = $process.StandardError.ReadToEndAsync()
        # Write raw UTF-8 bytes without BOM/newline. A normal PowerShell pipe
        # appends a newline; strict CI base64 validation would reject that value.
        $process.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
        $process.StandardInput.BaseStream.Flush()
        $process.StandardInput.BaseStream.Close()
        if (-not $process.WaitForExit(120000)) { $process.Kill(); throw 'gh timed out; no auth/account/permission fallback was attempted.' }
        $null = $outputTask.GetAwaiter().GetResult()
        $null = $errorTask.GetAwaiter().GetResult()
        if ($process.ExitCode -ne 0) { throw "Secret upload for $Name failed; output withheld. Do not publish; retry only with the SAME existing key after resolving authorization locally." }
    } finally {
        [Array]::Clear($bytes, 0, $bytes.Length)
        $process.Dispose()
    }
}

try {
    $encodedJks = [Convert]::ToBase64String([IO.File]::ReadAllBytes($jks))
    Set-RepositorySecretWithoutNewline 'DA_CALLER_KEYSTORE_BASE64' $encodedJks
    Set-RepositorySecretWithoutNewline 'DA_CALLER_KEYSTORE_PASSWORD' $password
    Set-RepositorySecretWithoutNewline 'DA_CALLER_CERT_SHA256' $expectedCertificate
} finally {
    # Managed strings cannot be guaranteed erased from process memory; do not
    # claim otherwise. Drop references and close this owner-local shell afterward.
    $encodedJks = $null
    $password = $null
    $passwordText = $null
    $passwordMatch = $null
    $certificateText = $null
}

# Names/timestamps are public metadata, NOT proof of uploaded secret contents.
& $gh secret list --repo $repository --json name,updatedAt
if ($LASTEXITCODE -ne 0) { throw 'Could not list repository secret metadata. No automatic login or account switch was attempted.' }
Write-Host 'Upload commands completed for the three REPOSITORY Actions secrets.'
Write-Host 'Do not share secret values. Report only independent backup confirmation and upload success.'
Write-Host 'Wait for coordinated CI on the pinned 0.15 branch. It must verify the real signed APK and upgrade fixture preservation before final signing/update claims.'
