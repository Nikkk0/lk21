$harPath = "C:/Users/nico.maulana/AndroidStudioProjects/lk21/app/src/main/java/com/az/lk21/ui/vdqv2f3va0.sssrr.org_2026_10_25_10_54_32.har"
$content = Get-Content -Raw -Path $harPath
$json = $content | ConvertFrom-Json

$i = 1
foreach ($entry in $json.log.entries) {
    $respText = $entry.response.content.text
    $reqUrl = $entry.request.url
    if ($respText -and $respText -match "sssrr\.org") {
        Write-Host "Found sssrr.org in response of entry $i ($reqUrl)"
    }
    $i++
}
