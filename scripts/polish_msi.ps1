# Polish the native Windows Installer progress page.
# WiX's ProgressDlg is compiled into WixUIExtension; after linking we make a
# supported post-build Control-table adjustment so the bar is continuous and
# visually lighter instead of the legacy segmented blocks.
param(
    [Parameter(Mandatory = $true)]
    [string]$MsiPath
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $MsiPath)) {
    throw "MSI not found: $MsiPath"
}

$installer = $null
$database = $null
$view = $null

try {
    $installer = New-Object -ComObject WindowsInstaller.Installer
    # 1 = msiOpenDatabaseModeTransact
    $database = $installer.OpenDatabase((Resolve-Path -LiteralPath $MsiPath).Path, 1)

    $view = $database.OpenView(
        "SELECT Attributes FROM Control WHERE Dialog_='ProgressDlg' AND Control='ProgressBar'"
    )
    $view.Execute()
    $record = $view.Fetch()
    if ($null -eq $record) {
        throw 'ProgressDlg/ProgressBar control was not found in the MSI.'
    }

    # msidbControlAttributesProgress95 = 0x10000. When set, Windows draws
    # separate blocks; clearing it asks for one continuous progress fill.
    $attributes = [int]$record.IntegerData(1) -band (-bnot 0x00010000)
    $view.Close()

    $updates = @(
        "UPDATE Control SET Y=114, Height=8, Attributes=$attributes WHERE Dialog_='ProgressDlg' AND Control='ProgressBar'",
        "UPDATE Control SET Y=98, Height=14 WHERE Dialog_='ProgressDlg' AND Control='ActionText'",
        "UPDATE Control SET Y=98, Height=14 WHERE Dialog_='ProgressDlg' AND Control='StatusLabel'"
    )

    foreach ($sql in $updates) {
        $view = $database.OpenView($sql)
        $view.Execute()
        $view.Close()
    }

    $database.Commit()
    Write-Host "Polished MSI progress controls: $MsiPath"
}
finally {
    if ($null -ne $view) {
        try { $view.Close() } catch { }
        [void][System.Runtime.InteropServices.Marshal]::ReleaseComObject($view)
    }
    if ($null -ne $database) {
        [void][System.Runtime.InteropServices.Marshal]::ReleaseComObject($database)
    }
    if ($null -ne $installer) {
        [void][System.Runtime.InteropServices.Marshal]::ReleaseComObject($installer)
    }
}
