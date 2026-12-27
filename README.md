# FoldReader (Galaxy Z Fold 7) — v0.9.0

Ứng dụng đọc sách Android cá nhân (**không dùng WebView**, đọc sách cục bộ 100% offline — chỉ dùng mạng khi người dùng bật **Dịch sang tiếng Việt**, **Gemini 3.8 TTS** hoặc **Tra cứu AI Gemini 4 Hydrogen**), viết bằng **Kotlin + Jetpack Compose + Material 3 + Jetpack WindowManager + Room v4 + DataStore**, tối ưu riêng cho **Samsung Galaxy Z Fold 7** để biến máy gập thành một **cuốn sách giấy thực thụ với bản lề vật lý làm gáy sách**, hỗ trợ **EPUB, PDF, AZW3 (không DRM, cả PalmDOC lẫn HUFF/CDIC)**.

## Mới ở v0.9.0 — Dịch sang tiếng Việt song ngữ qua bản lề (2 Google API)
1. **Hỗ trợ cả 2 Google API để người dùng tự chọn & khai báo key trực tiếp trên máy**:
   - **Google Cloud Translation API v2** (`translation.googleapis.com/language/translate/v2`): khai báo **Google Cloud API Key** ngay trong bảng cài đặt Dịch, hỗ trợ ẩn/hiện key và nút **Kiểm tra Key** trực tiếp. Tốc độ cao, chính xác, miễn phí 500.000 ký tự/tháng theo gói Google Cloud.
   - **Google Gemini AI** (`gemini-4-hydrogen` qua `/v1beta/interactions`): dịch văn học mượt mà theo ngữ cảnh tên sách & chương, dùng chung danh sách **Gemini API Key xoay vòng** (`GeminiApiKeyPool`) từ cài đặt Gemini TTS.
2. **4 chế độ hiển thị tối ưu cho Galaxy Z Fold 7**:
   - **Song ngữ qua bản lề (`BILINGUAL_SPREAD`)**: Khi mở màn 8.0", trang trái giữ nguyên bản gốc và trang phải bên kia gáy bản lề (`PaperBookSpineOverlay`) tự động hiển thị bản dịch tiếng Việt tương ứng từng đoạn (tự cuộn an toàn nếu bản dịch dài hơn). Khi gập về màn ngoài 6.5", tự động chuyển mượt sang kiểu song ngữ ngay dưới đoạn gốc.
   - **Dịch ngay dưới đoạn (`INLINE_BELOW`)**: Chèn bản dịch tiếng Việt ngay bên dưới từng đoạn gốc.
   - **Chỉ hiển thị tiếng Việt (`VIETNAMESE_ONLY`)**: Thay thế văn bản hiển thị bằng bản dịch tiếng Việt (hỗ trợ cả đọc to TTS theo bản tiếng Việt).
   - **Tắt (`OFF`)**: Đọc nguyên bản.
3. **Dịch nhanh khi chạm giữ + Cache offline Room v4 (`translation_cache`)**:
   - Chạm giữ đoạn văn bất kỳ → bấm chip **Dịch Việt** để mở hộp thoại dịch tức thì (có nút **Sao chép** và **Lưu Sổ tay**, hoạt động trên cả màn ngoài 6.5" lẫn màn trong 8.0").
   - Mọi đoạn/chương đã dịch tự động lưu vào cơ sở dữ liệu Room (`translation_cache`, migration `3 → 4`), mở lại đọc 100% offline không tốn thêm lượt gọi API; kèm nút **Dịch cả chương** và **Xóa cache bản dịch**.

## Tính năng đinh từ v0.8.0 — Bản lề vật lý làm gáy sách & Đọc - Ghi song song
1. **Tự động chia 2 trang đối xứng theo đúng gáy bản lề (`BookSpineGeometry` & `PaperBookSpineOverlay`)**:
   - Khi mở màn trong 8.0" (`FLAT_DUAL` / `BOOK_MODE`), tự động căn hai trang trái/phải đối xứng quanh tâm nếp gấp vật lý (`FoldingFeature` `hingeCenterXPx`) kèm bóng đổ gáy giấy tinh tế (tăng chiều sâu khi uốn nhẹ dạng sách).
   - Khi gập về màn ngoài 6.5" (`FOLDED_SINGLE`), tự động thu về **1 trang liền mạch** theo đúng vị trí ký tự (`anchorChar`).
2. **Chế độ "Đọc - Ghi song song" (Read - Note - AI Split Workspace)**:
   - Bấm biểu tượng chia đôi trên thanh công cụ khi mở rộng (hoặc chạm **Sổ tay** / **Hỏi AI** trên thanh bôi đen đoạn văn): nửa trái bên gáy hiển thị 1 trang sách sạch sẽ (không bao giờ bị sheet/popup che chữ), nửa phải là khu vực làm việc gồm 2 tab:
     - **Tab Sổ tay**: trích dẫn ngay đoạn đang đọc, chọn màu, ghi chú tức thì và lọc theo chương/cả sách.
     - **Tab Tra cứu AI (Gemini 4 Hydrogen — `gemini-4-hydrogen`)**: giải nghĩa từ, tóm tắt đoạn đang đọc, liệt kê nhân vật, dịch tiếng Việt hoặc chat nối tiếp theo ngữ cảnh trang/chương, kèm nút **Lưu vào Sổ tay**. Dùng chung danh sách Gemini API Key xoay vòng từ cài đặt TTS.
   - Khi gập máy lại về màn ngoài, màn đọc thu về 1 trang liền mạch nhưng toàn bộ ghi chú và lịch sử tra cứu AI vẫn được giữ nguyên.
3. **Hiệu ứng lật trang vật lý & Bàn đọc Tabletop Flex Mode**:
   - **Hiệu ứng lật giấy 3D (`PhysicalPageTurnContainer`)**: độ nghiêng phối cảnh 3D + bóng đổ theo góc kéo tay hoặc bấm/nút âm lượng, kèm tùy chọn bật/tắt trong `Hiển thị`.
   - **Gập nhẹ bản lề để lật trang (`Sensor.TYPE_HINGE_ANGLE` + `HingeGestureStateMachine`)**: gập nhẹ bản lề (< 148°) rồi mở phẳng lại (< 1,3 giây) để lật sang trang kế tiếp không cần chạm màn hình; không tự kích hoạt nhầm khi giữ máy đọc dạng Book Mode hay khi gập đóng máy.
   - **Bàn đọc Tabletop Flex Mode (5 tab)**: tách chính xác theo nếp gấp ngang `hingeCenterYPx` khi đặt gập L lên bàn — nửa trên cố định hiển thị trang sách, nửa dưới là bàn điều khiển với tab **`Đọc & Lật`** (nút `← Trang trước` / `Trang sau →` cỡ lớn, `Đọc to Gemini` Play/Pause, ô ghi chú nhanh), **`AI`** (tra cứu Gemini ngay trên nửa dưới), **`Mục lục`**, **`Sổ tay`**, và **`Hiển thị`**.

## Các tính năng nền tảng từ v0.7.0 trở về trước
- **Đọc truyện Gemini 3.8 TTS** (`gemini-3.8-flash-tts`, `gemini-3.8-flash-lite-tts` & `Giọng máy Offline`), quản lý nhiều Gemini API Key xoay vòng HTTP 429/401/403, 15 giọng studio dựng sẵn + tải trực tiếp từ `/v1beta/voices`, tốc độ `0.75x – 2.0x`, hẹn giờ ngủ, chuyển chương tự động.
- **7 giao diện màu nền**, khóa xoay màn hình, cuộn dọc / lật trang, âm thanh lật giấy, thước dẫn dòng, tự nối dòng PRC/AZW3, căn lề/giãn dòng/cỡ chữ/phông chữ, nút âm lượng lật trang, Dimmer tối tới 60%, sao lưu Google Drive JSON v3 (hỗ trợ tùy chọn kèm API Key khi sao lưu).
- **Thư viện đầy đủ**: tìm kiếm, lọc/sắp xếp, kệ sách, thùng rác có hoàn tác, tự quét thư mục SAF, từ điển thay thế câu chữ, thống kê thời gian đọc.

## Cài đặt nhanh lên Galaxy Z Fold 7
```bash
adb install -r FoldReader-0.9.0-debug.apk
```
Hoặc giải nén `FoldReader-0.9.0-source.zip` và mở trong Android Studio (`./gradlew testDebugUnitTest assembleDebug`).

## Ghi chú quyền mạng
- App khai báo `android.permission.INTERNET` **chỉ dùng khi bạn bật Dịch sang tiếng Việt (Google Cloud Translation / Gemini AI), đọc truyện Gemini 3.8 TTS hoặc gửi câu hỏi Tra cứu AI (Gemini 4 Hydrogen)**. Toàn bộ việc nhập sách, lưu trữ, đọc EPUB/PDF/AZW3, tìm kiếm, ghi chú, bản dịch đã cache offline, thước dẫn dòng và giọng đọc máy vẫn chạy hoàn toàn cục bộ trên thiết bị.

