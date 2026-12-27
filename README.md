# Offline Scanner Android Studio Project

Dự án Android hoàn chỉnh nhúng sẵn `index.html` vào `app/src/main/assets/www/index.html` cùng quyền camera và bộ chọn ảnh (`OpenMultipleDocuments`).

## Cách xuất APK / AAB để cài lên điện thoại Android
1. Mở thư mục này bằng **Android Studio** (chờ Gradle sync).
2. Vào **Build -> Build Bundle(s) / APK(s) -> Build APK(s)** để lấy file `.apk` cài trực tiếp.
3. Hoặc chạy terminal trong thư mục dự án: `./gradlew assembleDebug` (file APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`).

Lưu ý: Sandbox này không có Android SDK/Gradle nên không thể ký xuất sẵn file `.apk`/`.ipa` nhị phân trực tiếp; với iPhone (iOS) cần máy Mac + Xcode để đóng gói `.ipa`.
