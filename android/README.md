# Office Studio Android · 로컬 첨부 배포

현재 앱: Sheet 1.0.7 · Slide 1.0.8 · Word 1.0.8. 기존 Android 공유 주소를 유지합니다.

Android는 **로컬에서 빌드·서명 → 파일·버전·서명·체크섬 확인 → 리토스 첨부 게시**로 배포합니다. GitHub 릴리스 생성, APK 업로드, APK 재다운로드는 하지 않습니다. 소스의 Git pull·commit·push와 버전 태그 관리는 그대로 사용합니다. `distribution-policy.json`으로 이 방식을 고정합니다.

## Android 1.0.16 · 2026년 11월 29일 최신 소스

Word 1.0.8/code9에 최신 HWP·DOCX 가져오기·저장과 표·페이지 배치 개선을 반영합니다. Sheet 1.0.7과 Slide 1.0.8은 검증된 기존 APK를 유지합니다. 개별 APK를 기존 리토스 페이지에 첨부하고 통합 ZIP은 제공하지 않습니다.

## Android 1.0.15 · Word 최신 레이아웃 소스

Word만 1.0.7/code8로 빌드합니다. 개발 작업본의 완료 커밋 c117be6을 포함하며 줄 높이·표 쪽 나눔·DOCX 반사 효과·문단 보존을 개선합니다. Sheet 1.0.7과 Slide 1.0.8은 현재 검증된 APK의 주소·바이트·해시를 유지합니다. Mac 페이지와 자산은 보존합니다.

## Android 1.0.14 · 2026년 11월 15일 최신 소스 배포

Sheet 1.0.7/code8, Slide 1.0.8/code9, Word 1.0.6/code7을 새로 빌드합니다. Sheet의 공통 확대·축소와 Android 네이티브 트랙패드 핀치·Ctrl-wheel 전달, Word의 최신 DOCX 가져오기·서식 수정을 포함합니다. 기존 Slide 파일 열기·저장 어댑터와 세 앱의 인쇄·키보드 처리를 유지합니다. 기본 검증 후 기존 페이지에 개별 APK를 직접 첨부하며 통합 ZIP을 만들지 않습니다.

## Android 1.0.13 · 세 앱 기본 검증 배포

Sheet 1.0.6/code7, Slide 1.0.7/code8, Word 1.0.5/code6을 함께 빌드합니다. 세 앱의 문서 전용 인쇄 렌더러와 PDF 저장 연결, Slide 개체 메뉴·접이식 발표 도구, Word 포인터 중심 확대·축소·Ctrl+P·Esc 연결을 포함합니다. 최신 앱·호스트 커밋은 source-lock에 고정합니다.

기본 검증은 Sheet 관련 단위45개, Word Node172개, Slide 브라우저5개, Word 브라우저6개와 Sheet 인쇄 시나리오를 포함합니다. APK마다 정식 서명·매니페스트·오프라인 자산 전체·컴파일된 아이콘·해당 인쇄 클래스를 확인하고 BASIC-VERIFICATION.json으로 보관합니다. 실제 Android 기기 설치·OS 인쇄는 수행하지 않았습니다. 통합 ZIP·GitHub APK 릴리스는 생성하지 않습니다.

## Sheet 1.0.5 · 로컬 첨부 갱신

최신 main `4c661c1`의 안정적인 셀 숫자 표시·숫자 너비·마우스 크기 조절·평균 수식의 범위 제안/선택을 포함합니다. 호스트 `902b585`의 Sheet 뷰어 상태, Esc가 Back으로 전달될 때 누름·반복·뗌 소비, 확인된 `sheetClose`만 종료하는 계약을 반영합니다. 기존 Word·Slide 호스트 코드는 유지합니다.

Sheet만 versionName 1.0.5/versionCode 6으로 조립·서명하고 로컬 첨부로 게시합니다. 설치·실행·기능·에뮬레이터 검사는 이번 요청에서 생략합니다. Word 1.0.4·Slide 1.0.6의 APK·주소·체크섬을 유지합니다. Office Android 문서 버전은 1.0.12입니다.

## Word 1.0.4 · 로컬 첨부 갱신

실제 개발 원본과 일치하는 Android 브랜치 `95eb1aa`의 느린 드래그 페이지 넘김·읽기 쉬운 태블릿 확대 배율 표시 수정을 포함합니다. 네이티브 기준 `f06f81d`는 기존 `9bae920` 대비 제품 코드가 같으며 하드웨어 키보드 검사 기록만 추가됐음을 확인했습니다. 다른 앱의 호스트와 기존 Word Esc 처리를 유지합니다.

Word만 versionName 1.0.4/versionCode 5로 조립·서명하고 로컬 첨부로 게시합니다. 설치·실행·기능·에뮬레이터 검사는 이번 요청에서 생략합니다. Sheet 1.0.4·Slide 1.0.6의 APK·주소·체크섬을 유지합니다. Office Android 문서 버전은 1.0.11이며 GitHub APK 릴리스·업로드와 ZIP을 생성하지 않습니다.

## Slide 1.0.6 · 로컬 첨부 갱신

앱 main `e2644de`와 네이티브 호스트 `e06f20c`의 발표 창·IME·입력기 이전 Esc·Android 13 이상 Back 단일 전달 수정을 포함합니다. 기존 파일 입출력 어댑터와 Sheet·Word 호스트 처리를 유지합니다. Slide만 versionName 1.0.6/versionCode 7로 빌드합니다. 설치·실행·기능·에뮬레이터 검사는 이번 요청에서 생략하며, 개발 브랜치의 과거 검사 결과와 구분합니다. Sheet 1.0.4·Word 1.0.3의 기존 APK·주소·체크섬을 유지합니다. Office Android 문서 버전은 1.0.10입니다.

## 배포 순서

1. Office Studio와 변경 앱의 소스를 각각 `main`에 병합하고 GitHub에 푸시합니다. 변경 앱의 `ref`를 `main`으로 지정하고, `sourceCommit`과 `upstreamCommit`을 해당 앱의 현재 `main` 커밋으로 고정합니다. 새 versionName/versionCode와 호스트 설정을 커밋해 Office Studio `main`에 올립니다.
2. `node android/prepare-web.cjs --release slide`처럼 변경 앱을 지정해 프런트엔드와 APK 자산을 준비합니다. 인접 `slide-studio`, `sheet-studio`, `word-studio` 체크아웃을 사용하며, 다른 위치는 `OFFICE_ANDROID_SOURCES`로 지정할 수 있습니다. 앱의 의존성은 미리 설치합니다. 배포용 빌드는 `main`에 커밋된 런처 아이콘을 사용합니다. 아이콘을 갱신할 때는 일반 `prepare-web.cjs` 실행으로 생성한 리소스를 먼저 검토하고 커밋합니다. JDK 17·SDK 36·Build Tools 36.0.0과 기존 정식 서명 키를 사용해 해당 앱의 `:app:assemble<Id>Release`만 실행합니다. 앱 ID와 서명 키를 유지합니다.
3. `python3 android/package-changed-apks.py`로 APK·BUILD·SHA256SUMS와 게시 초안을 `release/android/<배포버전>/`에 준비합니다. 인접 `records`의 이전 빌드·페이지·캐시 기록을 사용합니다. 공개 APK URL은 같은 리토스 페이지의 첨부 주소로 기록합니다.
4. 같은 `main` 커밋에서 `npm run publish:android -- --basic-checks`로 기본 검증 기록을 확인한 뒤 기존 페이지에 첨부합니다. 기본 검증은 관련 단위·브라우저 검사, 빌드, 서명·앱 ID·버전, APK 웹 자산·아이콘·인쇄 클래스와 다운로드 무결성을 포함합니다. 실제 기기 설치·OS 인쇄 시험과 구분합니다. 명시적으로 검사를 생략하는 별도 요청에만 `--skip-tests`와 해당 BUILD 기록을 사용합니다.
5. 실제 공개 다운로드의 파일명·전체 바이트·SHA-256을 확인하고, 게시가 끝나면 갱신된 `publication/android/` 기록을 `main`에 커밋하고 임시 빌드·복제본을 정리합니다.

## 로컬 파일 선택과 보존

`direct-downloads.cjs`는 먼저 `release/android/<배포버전>/<APK명>`을 사용하고, 변경 없는 앱은 Lithos Vault의 기존 첨부를 사용합니다. 필요하면 `ANDROID_APK_INPUT_DIR`로 로컬 입력 폴더를 지정합니다. BUILD의 크기·SHA-256과 일치하는 파일만 허용하며 파일이 없으면 중단합니다. 네트워크에서 APK를 받는 대체 경로는 없습니다.

아이콘과 과거 1.0.0 검증 기록은 `distribution-assets/`의 로컬 파일을 사용합니다. BUILD·SHA256SUMS도 로컬 빌드 결과를 그대로 첨부합니다. `DOWNLOADS.json`에는 공개 첨부 주소와 체크섬을 기록합니다.

현재 배포 파일은 Lithos Vault의 `앱/attachments/office-studio-android/`에 보관하고 공유 서버의 독립된 다운로드 스냅샷에서도 보존합니다. 이 파일들은 임시 파일이 아닙니다. 페이지는 파일 첨부 다운로드 헤더와 Range 이어받기를 제공합니다. 페이지 주소·링크 복사 버튼·비공개 방문 통계·서버·터널을 유지합니다.

Android는 현재 새 APK를 기존 앱 위에 직접 설치해 업데이트합니다. 자동 업데이트와 통합 ZIP은 제공하지 않습니다. Windows latest·Mac 릴리스와 자동 업데이트 피드는 별개로 유지합니다.

구 GitHub 기반 스크립트와 [과거 배포 기록](HISTORICAL-RELEASES.md)은 이력이며 현재 Android 배포에서 실행하지 않습니다. 기존 GitHub 공개 자산은 이번 정책 변경으로 삭제하거나 바꾸지 않습니다.

## Sheet 네이티브 회귀 검사

main의 Sheet 전용 CI는 격리된 `.qa` 패키지에서 고정 소스와 현재 호스트의 핀치·Ctrl+휠·뷰어·편집·복구·인쇄 10개를 검사합니다. `-PsheetQa`는 debug 검사에만 적용하며 기존 `studioTestBuildType` 선택과 정식 버전·앱 ID·서명 설정을 유지합니다. 공개 배포는 수행하지 않습니다. [기존 검증 기록](qa/results/sheet-gesture-zoom-20261110.md), [main 통합 기준](../MAIN-RELEASE-POLICY.md).
