param(
    [string]$BaseUrl = 'http://localhost:8080',
    [switch]$SkipRuntime
)
$ErrorActionPreference = 'Stop'
$backendDirectory = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $backendDirectory '.env'
if (-not (Test-Path -LiteralPath $envFile)) {
    Write-Output 'Missing backend/.env. Copy backend/.env.example first.'
    exit 1
}
$settings = @{}
foreach ($line in [IO.File]::ReadAllLines($envFile, [Text.Encoding]::UTF8)) {
    if ($line -match '^\s*([^#=\s]+)\s*=(.*)$') {
        $settings[$Matches[1]] = $Matches[2].Trim().Trim('"').Trim("'")
    }
}
$valid = $true
foreach ($name in @('VNPAY_TMN_CODE', 'VNPAY_HASH_SECRET')) {
    $value = [string]$settings[$name]
    if ([string]::IsNullOrWhiteSpace($value) -or $value -match '^(DIEN_|YOUR_|CHANGE_ME)') {
        Write-Output "$name : MISSING / PLACEHOLDER"
        $valid = $false
    } else { Write-Output "$name : FILLED (value hidden)" }
}
foreach ($name in @('VNPAY_PAY_URL', 'VNPAY_RETURN_URL', 'VNPAY_IPN_URL')) {
    $parsed = $null
    if (-not [Uri]::TryCreate([string]$settings[$name], [UriKind]::Absolute, [ref]$parsed) -or $parsed.Scheme -notin @('http', 'https')) {
        Write-Output "$name : INVALID / MISSING URL"
        $valid = $false
    } else {
        Write-Output "$name : $($parsed.Scheme)://$($parsed.Authority)$($parsed.AbsolutePath)"
        if ($name -eq 'VNPAY_IPN_URL' -and $parsed.IsLoopback) {
            Write-Output '  Local IPN cannot be reached by VNPay servers. Use public HTTPS and register the IPN URL for a full server-callback test.'
        }
    }
}
if ([string]$settings['VNPAY_PAY_URL'] -notlike 'https://sandbox.vnpayment.vn/*') {
    Write-Output 'Payment URL is not the Sandbox endpoint. Use Sandbox for the published NCB test card.'
    $valid = $false
}
Write-Output 'Guide: backend/HUONG_DAN_VNPAY.md'
if (-not $valid) { exit 1 }
if ($SkipRuntime) { exit 0 }
try {
    $checkout = Invoke-WebRequest -UseBasicParsing -Uri ($BaseUrl.TrimEnd('/') + '/checkout') -TimeoutSec 15
    if ($checkout.Content -notmatch 'data-vnpay-enabled="true"') {
        Write-Output 'Runtime VNPay: DISABLED. Restart from backend after editing .env; also check process environment overrides.'
        exit 2
    }
    Write-Output 'Runtime VNPay: ENABLED in checkout.'
    $callback = Invoke-RestMethod -Uri ($BaseUrl.TrimEnd('/') + '/api/v1/payments/vnpay/ipn?vnp_TxnRef=CONFIG_CHECK_NO_SIGNATURE') -TimeoutSec 15
    if ($callback.RspCode -ne '97') { throw 'Unsigned callback was not rejected as expected.' }
    Write-Output 'Unsigned callback: correctly rejected (97). No payment was created or updated.'
    Write-Output 'This checks local configuration only; it does not prove VNPay accepted your merchant credentials or delivered a public IPN.'
} catch {
    Write-Output 'Runtime check failed. Confirm the application is running at BaseUrl and inspect its local logs.'
    exit 2
}
