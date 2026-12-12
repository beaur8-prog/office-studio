# Sheet · main 통합 검증 (2026-12-12)

Windows 1.0.15, Mac 1.0.8, Android 1.0.16의 최종 배포 기록과 Sheet QA 브랜치 `c5a2a04`를 main에 병합했다. 동시 갱신된 main의 `f3e00dc`까지 보존했으며 Android 제품 호스트(`android/app/src/main`)는 그 커밋과 바이트 단위로 같다. 과거 QA 브랜치의 버전·Word/Slide 호스트로 되돌리지 않았다. `sheetQa` debug 옵션은 기존 `studioTestBuildType` 선택과 함께 유지하고 정식 앱 ID·버전·서명은 보존했다.

[main CI](https://github.com/beaur8-prog/office-studio/actions/runs/48949171856)는 호스트 `7ed0b5b2ae4cb735d7da68fbd77c571f0cdce3b8`과 고정 Sheet 소스 `206c5bc6206677e0beec264fb6a4b33e6999aa14`를 조합했다. 빌드 통과, **10개 네이티브 검사 통과**(188.251초, Android API 35 에뮬레이터). 격리 `.qa` 패키지에서 창/IME·실시간 입력, 뷰어 Esc/Back, 명시적인 종료/복구, 스크롤 표시, 숫자 폭/마우스 크기 조절, 평균 범위, 네이티브 인쇄/PDF, Ctrl+휠·터치패드 핀치와 배치 이력 누적을 확인했다.

공통 배포 단위 검사는 **34개 중 33 통과**, 인접 앱 원본 체크아웃이 필요한 기존 검사 1개 제외. main 실제 저장소에서 `v1.0.15`·`mac-v1.0.8`·`android-v1.0.16` 포함 검사를 통과했다. 검사 도구는 기존 `scripts/check-release-main.cjs`를 사용하며 main·원격 최신 커밋·미커밋 변경 검사에 선택적인 태그 포함 검사를 추가했다.

Sheet 원본은 main에서 Windows 0.7.51과 Android 1.0.7의 이력을 보존했다. 제품 코드는 0.7.50과 같고, 단위 **561개 중 560 통과**(Windows 전용 1개 제외), 웹 빌드·함수 문서 검사 통과. 앱별 정확한 플랫폼 버전과 과거 공개 파일의 해시는 기존 잠금 파일·게시 기록으로 관리한다.

공개 배포·리토스·현재 설치 파일은 갱신하지 않았다. 기존 사용자 작업본·문서·복구 자료·클립보드를 보존했다. Windows/Mac 실물 재설치, 실제 Android/DeX와 물리 터치패드는 이번 Git 통합에서 다시 검증하지 않았다. [main 배포 기준](../../../MAIN-RELEASE-POLICY.md).
