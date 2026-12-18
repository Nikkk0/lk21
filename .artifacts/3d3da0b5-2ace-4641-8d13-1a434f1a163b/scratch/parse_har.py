import json
import re

har_path = r"C:/Users/nico.maulana/AndroidStudioProjects/lk21/app/src/main/java/com/az/lk21/ui/vdqv2f3va0.sssrr.org_2026_10_25_10_54_32.har"

print("Reading HAR file...")
with open(har_path, 'r', encoding='utf-8', errors='ignore') as f:
    data = json.load(f)

entries = data.get("log", {}).get("entries", [])
print(f"Total entries: {len(entries)}")

urls = []
for entry in entries:
    req = entry.get("request", {})
    url = req.get("url", "")
    urls.append(url)

    # Check response text
    resp = entry.get("response", {})
    content = resp.get("content", {})
    text = content.get("text", "")

    if text:
        if "m3u8" in text or "mp4" in text or "playback" in text or "embed" in text:
            print(f"\n[MATCH FOUND IN RESPONSE] URL: {url}")
            print(f"Response snippet: {text[:500]}...")

print("\n--- Summary of unique domains/paths ---")
for u in sorted(set(urls)):
    if any(k in u for k in ["api", "video", "embed", "stream", "m3u8", "mp4", "playback", "player"]):
        print(f"URL: {u}")
