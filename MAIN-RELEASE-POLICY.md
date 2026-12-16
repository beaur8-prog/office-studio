# 모든 플랫폼의 최종 배포 기준: main

2026-12-12부터 Office Studio의 Windows·Mac·Android 배포 소스, 플랫폼별 잠금 파일과 최종 검증 기록을 main에 반영한다. 새 배포를 별도 브랜치에만 남기지 않는다. 공개 배포와 다운로드 페이지 갱신은 사용자의 별도 **“배포해줘”** 요청이 있을 때만 수행한다.

## 이번 통합 기준

| 플랫폼 | 보존한 최종 배포 기록 | 포함 앱 |
| --- | --- | --- |
| Windows | 1.0.15, `a550188` / `v1.0.15` | Sheet 0.7.51, Slide 1.6.26, Word 1.4.20 |
| Mac Apple Silicon | 1.0.8, `d4a908b` / `mac-v1.0.8` | `mac/suite-lock.json`의 기존 버전·체크섬 유지 |
| Android | 1.0.16, `e5b035e` / `android-v1.0.16` | Sheet 1.0.7/code8, Slide 1.0.8/code9, Word 1.0.8/code9 |
| Sheet 네이티브 QA | `c5a2a04` | 핀치·Ctrl+휠·편집·뷰어·복구·인쇄 10개 검사 및 격리 빌드 옵션 |

Android 제품 호스트 파일은 최신 원격 main(021e44d)의 Slide 가져오기 개선까지 그대로 보존했다. 이전 QA 브랜치의 앱 버전·오래된 Word/Slide 호스트·자산 목록으로 되돌리지 않는다. QA의 `.qa` 앱 ID와 debug 서명은 `-PsheetQa`를 사용한 시험 빌드에만 적용한다. 정식 서명·앱 ID·실제 공개 파일·리토스 서버와 페이지는 이번 Git 통합으로 바뀌지 않는다.

## 이후 배포 절차

1. 앱 기능 변경을 해당 앱의 main에 먼저 반영하고 테스트한다. 이 Sheet 대화에서 관리하는 렌더러 기준은 `beaur8-prog/sheet-studio` main이다. Word/Slide의 소스 저장소는 이번 통합에서 수정하지 않고 기존 정확한 커밋을 유지했다.
2. 배포 저장소의 main에 호스트 변경, 플랫폼별 버전, 원본 커밋·체크섬을 반영한다. Windows의 `suite-lock.json`, Mac의 `mac/suite-lock.json`, Android의 `android/source-lock.json`은 각각의 플랫폼 버전을 관리한다. 하나의 플랫폼 업데이트로 다른 플랫폼 버전·APK·서명을 덮어쓰지 않는다.
3. 원격 main을 가져오고 main에서 `npm run release:check`를 실행한다. 과거 태그를 재사용할 때는 `npm run release:check -- <태그>`로 그 커밋이 main에 포함됐는지 확인한다. 임시 브랜치의 QA·개발 빌드는 허용하지만 공개 배포의 기준은 main이다. Windows·Mac 통합본은 `npm run release:check -- --target win` 또는 `--target mac`으로 앱별 고정 태그가 잠금 파일의 커밋을 가리키고 해당 커밋이 앱의 GitHub `main`에 포함됐는지도 확인한다. 이 검사에는 인증된 GitHub CLI가 필요하다.
4. 명시적인 배포 요청에 따라 main의 고정 커밋에서 빌드·검증하고 게시한다. 준비한 최종 버전·소스·검증 결과·게시 기록도 main에 커밋·푸시한다. 새 태그는 main에 포함된 커밋을 가리킨다. 기존 태그·공개 자산을 다른 바이트로 옮기거나 덮어쓰지 않는다.
5. Windows는 공개 릴리스 확인 후 `publication/downloads-ready.md`를 `main`에 반영하고 [고정 다운로드 페이지](https://beaur8-prog.github.io/office-studio/)를 확인한다. 이 커밋에는 `[skip ci]`를 넣지 않는다. 자동 배포를 건너뛰었다면 `windows-pages.yml`을 `main`에서 수동 실행한다. Mac과 Android는 리토스 페이지에서 제공하며, Android는 로컬 APK를 첨부한다.

Android 게시 스크립트는 실제 `--publish` 작업을 하기 전에 main 및 origin/main 일치를 검사한다. Sheet의 데스크톱 릴리스 워크플로도 main에서 실행하고 main에 포함된 태그만 빌드·업로드한다. 개발 브랜치에서의 읽기 전용 확인·QA는 게시 검사와 구분한다.
