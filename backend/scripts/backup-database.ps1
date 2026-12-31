<#
.SYNOPSIS
    Saves a full copy of a NAJDA PostgreSQL database and checks that the copy can be read back.

.DESCRIPTION
    Asks for the connection string, so that it never ends up in a file or in the command history. Reads only: nothing in
    the database is changed. The copy holds personal data, so keep the folder private and outside the repository.

.EXAMPLE
    .\backup-database.ps1 -Name live

.EXAMPLE
    # Put a copy back, into a new and empty database. One message that the schema "public" already exists is normal.
    pg_restore --no-owner --dbname "postgresql://user:password@host:5432/new_database" najda-live-20270101-120000.dump
#>
param(
    [Parameter(Mandatory)] [ValidatePattern('^[A-Za-z0-9_-]+$')] [string] $Name,
    [string] $Folder = 'E:\Dev\najda-backups',
    [string] $PostgresBin = 'D:\Programs\PostgreSQL\18\bin'
)

$ErrorActionPreference = 'Stop'
$pgDump = Join-Path $PostgresBin 'pg_dump.exe'
$pgRestore = Join-Path $PostgresBin 'pg_restore.exe'
foreach ($tool in $pgDump, $pgRestore) {
    if (-not (Test-Path $tool)) { throw "Not found: $tool. Pass the right folder with -PostgresBin." }
}

$url = $env:NAJDA_BACKUP_URL
if (-not $url) {
    $secret = Read-Host 'Connection string (postgresql://user:password@host:5432/database)' -AsSecureString
    $url = [System.Net.NetworkCredential]::new('', $secret).Password
}
$url = $url.Trim() -replace '^jdbc:', ''
$parsed = $null
if (-not [Uri]::TryCreate($url, [UriKind]::Absolute, [ref] $parsed) -or $parsed.Scheme -notin 'postgres', 'postgresql' -or $parsed.UserInfo -notmatch ':') {
    throw 'That is not a complete connection string. Expected: postgresql://user:password@host:5432/database'
}
if ($parsed.Port -eq 6543) {
    throw 'Port 6543 is a transaction pooler, which cannot be backed up from. Use the direct or session connection (port 5432).'
}

$user, $password = $parsed.UserInfo -split ':', 2 | ForEach-Object { [Uri]::UnescapeDataString($_) }
New-Item -ItemType Directory -Force $Folder | Out-Null
$file = Join-Path $Folder ("najda-$Name-{0:yyyyMMdd-HHmmss}.dump" -f (Get-Date))

try {
    # Through the environment, so that the password is not visible in the list of running programs.
    $env:PGPASSWORD = $password
    if ($parsed.Host -notin 'localhost', '127.0.0.1') { $env:PGSSLMODE = 'require' }
    $port = if ($parsed.Port -gt 0) { $parsed.Port } else { 5432 }
    & $pgDump --host $parsed.Host --port $port --username $user --dbname $parsed.AbsolutePath.TrimStart('/') `
        --schema public --format custom --no-owner --no-privileges --file $file
    if ($LASTEXITCODE -ne 0) { throw 'The backup failed. The message above says why.' }
}
finally {
    Remove-Item Env:PGPASSWORD, Env:PGSSLMODE -ErrorAction SilentlyContinue
}

$tables = @(& $pgRestore --list $file | Where-Object { $_ -match ' TABLE DATA public ' })
if ($LASTEXITCODE -ne 0 -or $tables.Count -eq 0) { throw "The copy cannot be read back: $file" }
if (-not ($tables -match ' incidents ')) { throw "This is not a NAJDA database: it has no incidents table. Copy kept at $file" }

"Saved {0} tables, {1:N1} MB: {2}" -f $tables.Count, ((Get-Item $file).Length / 1MB), $file
