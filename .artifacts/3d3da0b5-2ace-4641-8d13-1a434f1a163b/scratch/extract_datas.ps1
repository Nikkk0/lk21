$harPath = "C:/Users/nico.maulana/AndroidStudioProjects/lk21/app/src/main/java/com/az/lk21/ui/vdqv2f3va0.sssrr.org_2026_10_25_10_54_32.har"
$content = Get-Content -Raw -Path $harPath
$json = $content | ConvertFrom-Json

foreach ($entry in $json.log.entries) {
    $respText = $entry.response.content.text
    if ($respText -and $respText -match 'const datas = "([^"]+)"') {
        $b64 = $Matches[1]
        Write-Host "Found datas base64 string of length: $($b64.Length)"
        # Note: some characters might be escaped like \u001d or similar if JSON escaped
        # Let's replace escape sequences if needed or convert
        try {
            $bytes = [System.Convert]::FromBase64String($b64)
            $decoded = [System.Text.Encoding]::UTF8.GetString($bytes)
            Write-Host "Decoded JSON:"
            Write-Host $decoded
        } catch {
            Write-Host "Base64 decode error: $_"
        }
    }
}
