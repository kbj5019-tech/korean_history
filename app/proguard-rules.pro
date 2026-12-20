# JavaScript 인터페이스로 노출한 메서드가 제거되지 않도록 보존
-keepclassmembers class com.zenith.kioskhelper.MainActivity$TtsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
