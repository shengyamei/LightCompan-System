param([Parameter(Mandatory = $true)][string]$Path)
$text = [System.IO.File]::ReadAllText($Path, [System.Text.Encoding]::UTF8)
Invoke-Expression $text
