$harPath = "C:/Users/nico.maulana/AndroidStudioProjects/lk21/app/src/main/java/com/az/lk21/ui/vdqv2f3va0.sssrr.org_2026_10_25_10_54_32.har"
$content = Get-Content -Raw -Path $harPath
$json = $content | ConvertFrom-Json

foreach ($entry in $json.log.entries) {
    $url = $entry.request.url
    $mime = $entry.response.content.mimeType
    $status = $entry.response.status
    Write-Host "[$status] [$mime] $url"
}
