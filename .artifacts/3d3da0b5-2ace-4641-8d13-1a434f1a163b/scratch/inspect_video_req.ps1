$harPath = "C:/Users/nico.maulana/AndroidStudioProjects/lk21/app/src/main/java/com/az/lk21/ui/vdqv2f3va0.sssrr.org_2026_10_25_10_54_32.har"
$content = Get-Content -Raw -Path $harPath
$json = $content | ConvertFrom-Json

foreach ($entry in $json.log.entries) {
    if ($entry.request.url -match "sssrr\.org") {
        Write-Host "URL: $($entry.request.url)"
        Write-Host "Status: $($entry.response.status)"
        Write-Host "MimeType: $($entry.response.content.mimeType)"
        Write-Host "Headers:"
        foreach ($h in $entry.request.headers) {
            Write-Host "  $($h.name): $($h.value)"
        }
        Write-Host "--------------------------------------------------"
    }
}
