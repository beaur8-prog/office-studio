#!/usr/bin/env bash
set -euo pipefail

source_file=publication/downloads-ready.md
output_dir="${1:?Provide the Pages output directory}"
mkdir -p "$output_dir"

{
  cat <<'HTML'
<!doctype html>
<html lang="ko">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>오피스 스튜디오 Windows 다운로드</title>
  <meta name="description" content="오피스 스튜디오 Windows 통합 설치 파일과 앱별 업데이트 안내">
  <style>
    :root { color-scheme: light dark; }
    body { margin: 0; font: 1rem/1.65 system-ui, sans-serif; }
    main { box-sizing: border-box; margin: auto; max-width: 54rem; padding: 2rem clamp(1rem, 5vw, 3rem); }
    h1, h2, h3 { line-height: 1.3; }
    a { text-underline-offset: .16em; }
    blockquote { margin: 0 0 1.4rem; padding: .15rem 1rem; border-inline-start: .25rem solid #557fc7; background: color-mix(in srgb, Canvas 92%, #557fc7); }
    table { display: block; max-width: 100%; overflow-x: auto; border-collapse: collapse; }
    th, td { border: 1px solid color-mix(in srgb, CanvasText 30%, Canvas); padding: .45rem .7rem; text-align: start; }
    pre { overflow-x: auto; padding: .75rem 1rem; background: color-mix(in srgb, Canvas 92%, CanvasText); }
    .anchor { display: none; }
  </style>
</head>
<body>
<main>
HTML
  gh api --method POST markdown --header 'Accept: text/html' -f mode=gfm -F "text=@$source_file"
  printf '\n</main>\n</body>\n</html>\n'
} > "$output_dir/index.html"

cp "$source_file" "$output_dir/downloads-ready.md"
