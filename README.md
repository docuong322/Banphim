# VietKey 1.1 · Bàn phím Telex cho Android

VietKey dùng được từ Android 7.0 (API 24). Bàn phím xử lý chữ và ảnh ngay trên thiết bị, không yêu cầu quyền Internet.

## Tải APK từ GitHub

1. Mở [Actions → Build APK](https://github.com/docuong322/Banphim/actions/workflows/build.yml) và chọn lần chạy thành công của nhánh `main`. GitHub tự build khi đẩy lên `main` hoặc `master`. Bạn cũng có thể bấm **Run workflow**.
2. Đăng nhập GitHub, tải **VietKey-apk** ở mục **Artifacts**, giải nén và mở `app-release.apk` trên điện thoại.
3. Mở VietKey, nhấn **Bật VietKey** rồi bật công tắc trong cài đặt Android. Quay lại ứng dụng, nhấn **Chọn VietKey** và chọn bàn phím.
4. Chạm ô **Thử gõ tiếng Việt…** để kiểm tra. Phím **VI/EN** đổi ngôn ngữ và ghi nhớ lựa chọn.

Bản build dùng khóa debug của máy chạy GitHub Actions. Các lần build có thể khác chữ ký. Nếu Android báo xung đột chữ ký, hãy ghi lại cài đặt trước khi gỡ bản cũ. Gỡ ứng dụng sẽ xóa tùy chỉnh và bản sao ảnh riêng trong VietKey.

## Giao diện

| Hạ Long | Chiều hồng | Cực quang | Mùa lúa |
| --- | --- | --- | --- |
| ![Hạ Long](app/src/main/res/drawable-nodpi/wall_mist.jpg) | ![Chiều hồng](app/src/main/res/drawable-nodpi/wall_peach.jpg) | ![Cực quang](app/src/main/res/drawable-nodpi/wall_aurora.jpg) | ![Mùa lúa](app/src/main/res/drawable-nodpi/wall_tea.jpg) |

- Chọn một ảnh mẫu, **Ảnh của tôi** hoặc **Dùng nền trơn**. Chạm các phím trong bản xem trước để thử vệt sáng. Bạn có thể tắt **Vệt sáng khi chạm** ở mục **Phím & hiệu ứng** khi dùng ảnh nền.
- Chọn trong 9 bảng màu hoặc chỉnh riêng màu nền, phím, phím chức năng và chữ. Tăng độ phủ trên ảnh để chữ dễ đọc hơn. Độ đậm phím được lưu riêng cho nền trơn và nền ảnh.
- Trong **Bố cục**, điều chỉnh chiều cao, hàng số, chế độ tách đôi khi xoay ngang, rung và phóng to chữ.
- Giữ phím chữ rồi trượt để chọn chữ hoa, số hoặc ký hiệu. Giữ phím cách và vuốt để di chuyển con trỏ.

## Thử gõ trên Shopee

Chọn **VI**, chạm ô tìm kiếm trong Shopee và thử từng cụm. Đợi gợi ý hiện lên giữa một từ rồi gõ tiếp, thử xóa dấu, gõ lại và nhấn kính lúp.

| Phím Telex | Kết quả |
| --- | --- |
| `ddieenj thoaij` | điện thoại |
| `aos thun` | áo thun |
| `giafy nuwx` | giày nữ |
| `ddoof chowi` | đồ chơi |

VietKey dùng chế độ gõ trực tiếp trong Shopee Việt Nam và các ô có hành động tìm kiếm. Khi đặt dấu, bàn phím giữ phần đầu từ và chỉ thay đoạn cuối cần sửa. Nếu vẫn bị lặp chữ hoặc mất dấu, vào **Bộ gõ → Phím xóa trong Shopee**, bật công tắc rồi mở lại ô tìm kiếm. Tùy chọn này dùng sự kiện phím xóa riêng cho Shopee.

Ô mật khẩu ẩn, email đăng nhập, số và số điện thoại vẫn nhập trực tiếp từng ký tự. Ô nhập đặc biệt không hỗ trợ văn bản Unicode có thể hạn chế gõ dấu.

## Gõ tiếng Việt và tiếng Anh

- `uow` hoặc `uwow` thành **ươ**, `dduwocj` thành **được**. Chọn đặt dấu kiểu cũ (hòa, thúy) hoặc kiểu mới (hoà, thuý).
- Chạm cuối chữ **hoc** rồi gõ `j` để sửa thành **học** nếu ứng dụng cho đọc chữ trước con trỏ.
- Khi nhấn cách, bộ gõ có thể khôi phục phím gốc của từ tiếng Anh, chẳng hạn `farther`. Từ nhập nhằng được xét theo ngữ cảnh như **ca sĩ** và **for five six**. Gõ `iss` để ra **is**.
- Tùy chọn sửa lỗi xử lý một số trường hợp đảo hai phím liền nhau hoặc đặt nhầm phím d, ví dụ `dandg` thành **đang**.

## Phát triển

Mã Java ở `app/src/main/java/com/vietkey/keyboard/`. `KeyboardPanel` và `KeyLayout` dùng chung cho cài đặt và bàn phím thật. `EditorPolicy` chọn chế độ nhập, `DirectEdit` gửi thay đổi qua InputConnection. `TelexEngine`, `LangContext` và từ điển ở `app/src/main/assets/en_words.txt` xử lý ngôn ngữ.

Dùng JDK 17, Android SDK 34 và Gradle 8.7. Chạy `gradle assembleRelease` để build tại máy. Chạy bộ kiểm thử mô phỏng từ thư mục gốc bằng Bash với biến `ANDROID_HOME` trỏ tới Android SDK.

```bash
sdk="$ANDROID_HOME/platforms/android-34/android.jar"
src=app/src/main/java/com/vietkey/keyboard
javac -encoding UTF-8 -cp "$sdk" -d build/check tests/KeyboardRegression.java \
  "$src"/{DirectEdit,EditorPolicy,EnglishCollisions,LangContext,TelexEngine}.java
java -cp "build/check:$sdk" com.vietkey.keyboard.KeyboardRegression
```

Kiểm thử mô phỏng bao gồm các kiểu ô nhập, Telex, gõ lẫn Anh–Việt, xóa lùi, sửa từ cũ và ô tìm kiếm hạn chế đọc văn bản. Cần kiểm tra thêm trên thiết bị thật để xác nhận hành vi của từng phiên bản Shopee.
