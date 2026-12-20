# 어르신 키오스크 도우미 APK (kiosk-helper-apk)

`어르신 키오스크 주문도우미 (심플 버전)` HTML을 네이티브 Android WebView 앱으로 감싼 프로젝트입니다.

## 구성

- `app/src/main/assets/index.html` — 앱에 내장된 심플 버전 HTML (`downloads/어르신_키오스크_주문도우미_심플.html`과 동일)
- `app/src/main/java/com/zenith/kioskhelper/MainActivity.java` — WebView + WebViewAssetLoader + 카메라 권한 + 한국어 TTS 브리지 + 사진 선택기
- `scripts/build-apk.workflow.yml` — GitHub Actions에서 쓸 워크플로 YAML 사본 (GitHub App 토큰에 workflows 권한이 없어 `.github/workflows/build-apk.yml`로는 push하지 못함)

## 주요 동작

- `assets/index.html`을 `https://appassets.androidplatform.net/assets/index.html`(WebViewAssetLoader)로 제공해
  Chromium WebView가 보안 컨텍스트로 인식 → `getUserMedia` 카메라 동작
- `CAMERA` / `INTERNET` 권한, `WebChromeClient.onPermissionRequest`에서 `RESOURCE_VIDEO_CAPTURE` 허용
- `window.AndroidTTS.speak(text, rate)` / `stop()` — Android `TextToSpeech`(한국어) 브리지
- `<input type="file" accept="image/*" capture="environment">` — 카메라 촬영 + 갤러리 선택기 제공
- 릴리스 키스토어(`keystore/release.jks`, gitignore 대상)로 v2+v3 서명

## 로컬 빌드 (JDK 17 + Android SDK platform 34 + build-tools 34.0.0 + Gradle 8.7)

```bash
keytool -genkeypair -keystore keystore/release.jks -alias kiosk -keyalg RSA -keysize 2048 \
  -validity 10000 -storepass kioskhelper2026 -keypass kioskhelper2026 \
  -dname "CN=Kiosk Helper, OU=App, O=Zenith, L=Seoul, C=KR"
KEYSTORE_PATH="$PWD/keystore/release.jks" KEYSTORE_PASSWORD=kioskhelper2026 \
  KEY_PASSWORD=kioskhelper2026 KEY_ALIAS=kiosk gradle assembleRelease
# 결과: app/build/outputs/apk/release/app-release.apk
```
