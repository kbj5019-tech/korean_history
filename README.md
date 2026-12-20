# 어르신 키오스크 도우미 APK (kiosk-helper-apk)

`어르신 키오스크 주문도우미 (심플 버전)` HTML을 네이티브 Android WebView 앱으로 감싼 프로젝트입니다.

## 구성

- `app/src/main/assets/index.html` — 앱에 내장된 심플 버전 HTML (`downloads/어르신_키오스크_주문도우미_심플.html`과 동일)
- `app/src/main/java/com/zenith/kioskhelper/MainActivity.java` — WebView + WebViewAssetLoader + 카메라 권한 + 한국어 TTS 브리지 + 사진 선택기
- `.github/workflows/build-apk.yml` — GitHub Actions에서 서명된 `app-release.apk` 자동 빌드·업로드

## 주요 동작

- `assets/index.html`을 `https://appassets.androidplatform.net/assets/index.html`(WebViewAssetLoader)로 제공해
  Chromium WebView가 보안 컨텍스트로 인식 → `getUserMedia` 카메라 동작
- `CAMERA` / `INTERNET` 권한, `WebChromeClient.onPermissionRequest`에서 `RESOURCE_VIDEO_CAPTURE` 허용
- `window.AndroidTTS.speak(text, rate)` / `stop()` — Android `TextToSpeech`(한국어) 브리지
- `<input type="file" accept="image/*" capture="environment">` — 카메라 촬영 + 갤러리 선택기 제공
- 빌드 워크플로가 `keytool`로 릴리스 키스토어를 만들어 서명하므로 어떤 안드로이드 폰에도 바로 설치 가능

## APK 받기

GitHub Actions의 `Build APK` 워크플로 실행 → 아티팩트 `kiosk-helper-apk` 다운로드 (`app-release.apk`).
