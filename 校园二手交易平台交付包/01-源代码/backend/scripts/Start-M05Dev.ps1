param([switch]$EnableDevItems)
$ErrorActionPreference = 'Stop'
# Only opt in with a private synthetic catalog; production never uses this adapter.
$env:M05_DEV_ITEMS_ENABLED = if ($EnableDevItems) { 'true' } else { 'false' }
& (Join-Path $PSScriptRoot 'Start-M01Dev.ps1') -MailMode Mock
