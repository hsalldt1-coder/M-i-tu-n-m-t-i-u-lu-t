# Mỗi Tuần Một Điều Luật — Trợ Lý Tự Động Hóa Văn Bản Đơn Vị

Ứng dụng Android hỗ trợ cán bộ chính trị (Tiểu đoàn/Đại đội thuộc Trung đoàn 2 - Sư đoàn 3 Sao Vàng) tự động hóa quy trình lập 4 biên bản **"Mỗi tuần một điều luật"** hàng tháng: nhận đầu vào là ảnh chụp hoặc tệp hướng dẫn của Trung đoàn, dùng AI trích xuất và tra cứu bổ sung điều luật còn thiếu, cho phép xem trước/chỉnh sửa từng tuần, lưu trữ cục bộ an toàn trên thiết bị và xuất ra 4 tệp Word (`.docx`) riêng lẻ hoặc gói `.zip` chuẩn thể thức văn bản quân đội.

---

### User Review & Critical Decisions

> [!IMPORTANT] Các lựa chọn cốt lõi đã được thống nhất và làm rõ trước khi triển khai:

- **Cơ chế AI & Bảo mật dữ liệu (Đã chốt)**: Sử dụng **Firebase AI Logic (Gemini multimodal + tra cứu bổ sung)** để đọc không giới hạn số lượng ảnh chụp hoặc tệp hướng dẫn và tra cứu nội dung điều luật bị thiếu; toàn bộ thông tin đơn vị, danh sách người ký và lịch sử các bộ biên bản được **lưu trữ cục bộ hoàn toàn trên thiết bị (Room SQLite)**, không đồng bộ dữ liệu nội bộ lên cơ sở dữ liệu đám mây và không yêu cầu đăng nhập.
- **Quy trình Xem trước & Xuất Word (Đã chốt)**: Sinh đồng thời 4 biên bản tuần (Tuần 1 đến Tuần 4) với màn hình xem trước trực quan chuẩn bố cục văn bản hành chính quân sự; hỗ trợ chỉnh sửa trực tiếp nội dung/quân số từng tuần rồi xuất **4 tệp `.docx` riêng lẻ** hoặc **1 tệp `.zip` tổng hợp**.
- **Phong cách giao diện (Đã chốt)**: **Nền sáng văn phòng chỉ huy** (trắng ngà / giấy văn thư sạch sẽ), nhấn **xanh quân đội** (Rêu/Lục quân) và **vàng sao** (Sao Vàng), kết hợp dấu ấn đỏ công vụ cho các trạng thái xác thực và niêm phong văn bản.

---

### 1. Overview & Core Concept

- **Mục tiêu cốt lõi**: Thay thế hoàn toàn thao tác gõ tay, căn chỉnh ngày tháng và ghép điều luật thủ công khi triển khai mô hình *"Mỗi tuần một điều luật"* hàng tháng ở cấp Đại đội/Tiểu đoàn.
- **Đối tượng sử dụng**: Chính trị viên, Chính trị viên phó và cán bộ tổng hợp văn bản tại các đơn vị thuộc Trung đoàn 2 - Sư đoàn 3 Sao Vàng.
- **Giá trị mang lại**:
  - Tự động đọc nhiều ảnh chụp bảng kế hoạch/văn bản hướng dẫn (kể cả ảnh chụp nghiêng, nhiều trang) hoặc tệp văn bản (`.docx`, `.pdf`, `.txt`).
  - Tự động tính chính xác tuyệt đối hai mốc thời gian quy ước cho cả 4 tuần: **Ngày tiêu đề văn bản** (Chủ nhật tuần trước ngày bắt đầu tuần) và **Ngày quán triệt tập trung** (tiến thêm 2 ngày — Thứ Ba của tuần đó, lúc `20 giờ 00`).
  - Tự động phát hiện điều luật nào bị thiếu nội dung chi tiết trong tài liệu đầu vào để tra cứu bổ sung chính xác và đối chiếu với tên điều luật trong bảng hướng dẫn.
  - Xuất `.docx` chuẩn thể thức Quốc hiệu – Tiêu ngữ, bảng đầu trang 2 cột, font Times New Roman, căn lề, thụt đầu dòng và khối chữ ký đúng mẫu đơn vị.

---

### 2. User Experience & Visual Design

- **Luồng thao tác chính (End-to-End Flow)**:
  1. **Khởi tạo & Nhập thông số đơn vị (Tab Soạn thảo)**: Người dùng nhập hoặc chọn nhanh từ cấu hình mặc định đã lưu cục bộ: *Tiểu đoàn* (số), *Đại đội* (số), *Tỉnh* (chữ, VD: Bắc Ninh), *Người tổng hợp* (scroll/dropdown chọn `CHÍNH TRỊ VIÊN` hoặc `CHÍNH TRỊ VIÊN PHÓ`), và *Tên người ký* (chữ).
  2. **Nạp tài liệu hướng dẫn đầu vào**:
     - Chọn **nhiều ảnh chụp cùng lúc** (không giới hạn số trang) thông qua Android Photo Picker (không cần xin quyền đọc toàn bộ bộ nhớ).
     - Hoặc chọn **tệp văn bản** (`.docx`, `.pdf`, `.txt`) qua Storage Access Framework.
     - Có nút tải nhanh **Bộ mẫu hướng dẫn chuẩn** để kiểm thử ngay nếu cần, và cho phép thêm/xóa trang ảnh trước khi phân tích.
  3. **Phân tích AI & Tra cứu bổ sung (Streaming Progress)**:
     - Hệ thống gửi ảnh/tài liệu tới Gemini (qua Firebase AI Logic) để bóc tách: *Số công văn gốc*, *Số & ngày Kế hoạch Sư đoàn* (nằm ngay trên mục `I. MỤC ĐÍCH, YÊU CẦU`), *Số & ngày Hướng dẫn Trung đoàn*, *Tháng/Năm thực hiện*, và bảng `II. NỘI DUNG, CHƯƠNG TRÌNH, THỜI GIAN` cho cả 4 tuần.
     - Đối với những tuần mà ảnh đầu vào không đính kèm đủ nội dung các khoản/điểm của `Điều ...`, ứng dụng hiển thị trạng thái thiếu và tự động/theo yêu cầu chạy bước **Tra cứu & đối chiếu điều luật** để điền đầy đủ nội dung văn bản quy phạm (Thông tư BQP, Nghị định, Luật...) khớp với tiêu đề điều luật.
     - Bộ tính toán ngày tháng nội bộ tự động tính *Ngày văn bản* (`ngày bắt đầu tuần - 1 ngày`, Chủ nhật) và *Ngày quán triệt* (`ngày văn bản + 2 ngày`, Thứ Ba) cho cả 4 tuần.
  4. **Xem trước, Tinh chỉnh 4 tuần & Xuất Word (Tab Xem trước / Màn hình Biên tập)**:
     - Thanh chuyển nhanh **Tuần 1 | Tuần 2 | Tuần 3 | Tuần 4** (phản hồi tức thì < 1 giây).
     - Giao diện xem trước mô phỏng trang giấy A4 với Quốc hiệu, Tiêu ngữ, ngày tháng, nội dung điều luật và khối chữ ký; cho phép chạm để chỉnh sửa nhanh từng trường (nhất là *Quân số tham gia*, *Nội dung điều luật*, hoặc *Căn cứ*) nếu cần.
     - Nút **Xuất 4 file Word (.docx)** (lưu từng tuần hoặc chia sẻ) và **Xuất gói .ZIP (4 tuần)** vào thư mục người dùng chọn trên máy.
  5. **Kho lưu trữ cục bộ (Tab Lưu trữ)**:
     - Quản lý lịch sử các tháng đã lập (tìm kiếm nhanh theo tháng/năm hoặc tên điều luật < 1 giây), mở lại để xem trước/chỉnh sửa/xuất lại hoặc lưu hồ sơ đơn vị mặc định.

- **Bản sắc thị giác & Chủ đề (Visual Identity & Theme)**:
  - *Định hướng thẩm mỹ*: **Văn phòng Chỉ huy Sáng & Trang nghiêm (Command Desk Light)** — lấy cảm hứng từ bàn làm việc chính trị viên: nền giấy văn thư sạch sẽ, thẻ nội dung sắc nét với đường viền tinh tế, nhấn bằng sắc xanh quân đội và vàng sao truyền thống của Sư đoàn 3 Sao Vàng.
  - *Bảng màu chủ đạo (Material 3 Tokens)*:
    - `background` / `surface`: Trắng ngà văn thư (`#F7F6F0`) và Trắng tinh (`#FFFFFF`) giúp đọc văn bản pháp luật lâu không mỏi mắt.
    - `primary`: Xanh Lục quân đậm (`#23472B`) cho thanh công cụ, nút hành động chính và tiêu đề mục.
    - `secondary` / `tertiary`: Vàng Sao Vàng (`#C99700` / `#EAB308`) làm điểm nhấn huy hiệu, tab đang chọn, chỉ báo tuần; Đỏ công vụ (`#B71C1C`) cho tem xác thực, cảnh báo thiếu điều luật và điểm nhấn Quốc hiệu.
  - *Kiểu chữ (Typography)*:
    - Giao diện điều khiển dùng **Be Vietnam Pro** (hỗ trợ dấu tiếng Việt chuẩn xác, hiện đại, rõ ràng ở cỡ chữ nhỏ).
    - Khung xem trước văn bản A4 dùng **Noto Serif** (gần gũi với Times New Roman chuẩn hành chính) giúp cán bộ hình dung chính xác bố cục trước khi xuất `.docx`.
  - *Bố cục thích ứng (Adaptive & Responsive)*: Trên điện thoại dùng `NavigationBar` 3 mục gọn gàng; trên máy tính bảng/màn hình rộng tự động chuyển sang `NavigationRail` và hiển thị song song danh sách tuần bên trái – bản xem trước A4 bên phải.

---

### 3. Key Product Decisions & Trade-Offs

- **Quyết định 1: Trình tạo file Word (`.docx`) viết thuần Kotlin OOXML thay vì thư viện Apache POI**
  - *Phương án chọn*: Tự đóng gói chuẩn OOXML (`word/document.xml`, `word/styles.xml`, `[Content_Types].xml`, `_rels/.rels`) bằng `ZipOutputStream` tích hợp sẵn của Java/Android, đồng thời đọc tệp `.docx` đầu vào bằng `ZipInputStream` + `XmlPullParser`.
  - *Lý do*: Apache POI kéo theo hàng chục MB thư viện phụ thuộc, dễ gây xung đột method/XML parser trên Android và làm APK rất nặng. Đóng gói OOXML thuần Kotlin nhẹ dưới 15KB code, chạy dưới 50ms cho cả 4 file, và cho phép kiểm soát từng chi tiết nhỏ nhất như font *Times New Roman*, cỡ chữ 14pt, bảng không viền 2 cột cho Quốc hiệu, gạch chân tiêu ngữ và khoảng trống ký tên.
  - *Phương án khác đã cân nhắc*: Dùng Apache POI hoặc xuất HTML giả `.doc` (không phải `.docx` chuẩn và hay lỗi bố cục khi mở trên Word/WPS).

- **Quyết định 2: Kết hợp AI trích xuất có cấu trúc + Bộ tính ngày xác định bằng Kotlin**
  - *Phương án chọn*: Giao cho `gemini-4-hydrogen` (dự phòng tự động `gemini-3.5-flash-lite`) nhiệm vụ OCR đa phương thức nhiều ảnh + bóc tách cấu trúc JSON (`Schema.obj`), và dùng một hàm thuần Kotlin để tính chính xác *Ngày tiêu đề* (`weekStart - 1 ngày`) và *Ngày quán triệt* (`headerDate + 2 ngày`), cùng một quy trình AI riêng để tra cứu & đối chiếu các điều luật bị thiếu nội dung.
  - *Lý do*: LLM không nên tự cộng trừ ngày dương lịch qua ranh giới tháng (như `30/11` lùi về `29/11`, hay `29/11` tiến 2 ngày sang `01/12`); logic ngày tháng bằng thuật toán lịch bảo đảm chính xác 100% mọi năm nhuận và chuyển tháng.

- **Quyết định 3: Lưu trữ 100% cục bộ bằng Room & Photo Picker / SAF không cần quyền bộ nhớ rộng**
  - *Phương án chọn*: Lưu toàn bộ cấu hình đơn vị, lịch sử biên bản các tháng và các điều luật đã trích xuất trong Room SQLite nội bộ; chọn ảnh qua `PickMultipleVisualMedia` và đọc/lưu file qua `OpenMultipleDocuments` / `CreateDocument`.
  - *Lý do*: Đáp ứng nghiêm ngặt yêu cầu bảo mật thông tin nội bộ đơn vị (dữ liệu tạo ra nằm hoàn toàn trên máy, truy xuất dưới 1 giây) và tuân thủ chính sách Google Play về quyền riêng tư.

---

### 4. Technical Architecture & Data Strategy

- **Sơ đồ kiến trúc tổng quan**:

```
┌──────────────────────────────────────────────────────────────────────────┐
│                        UI Layer (Jetpack Compose M3)                     │
│  ┌─────────────────────┐  ┌─────────────────────┐  ┌──────────────────┐  │
│  │  Màn hình Soạn thảo │  │  Màn hình Xem trước │  │ Kho lưu trữ máy  │  │
│  │  (Đơn vị + Ảnh/File)│  │ (4 Tuần + Chỉnh sửa)│  │ (Tìm kiếm < 1s)  │  │
│  └──────────┬──────────┘  └──────────┬──────────┘  └────────┬─────────┘  │
└─────────────┼────────────────────────┼──────────────────────┼────────────┘
              │                        │                      │
              ▼                        ▼                      ▼
┌──────────────────────────────────────────────────────────────────────────┐
│                    ViewModel & State Layer (MVVM)                        │
│  • StateFlow quản lý tiến độ phân tích, lỗi minh bạch, trạng thái 4 tuần │
│  • Logic tính ngày quy ước (Chủ nhật trước tuần & Thứ Ba +2 ngày)        │
└──────┬───────────────────────────────┬──────────────────────┬────────────┘
       │                               │                      │
       ▼                               ▼                      ▼
┌─────────────────────┐  ┌──────────────────────────┐  ┌───────────────────┐
│   AI Logic Repo     │  │   Document Engine        │  │  Local Storage    │
│ • Firebase.ai +     │  │ • Đọc .docx/.pdf/.txt    │  │ • Room Database   │
│   App Check         │  │ • Sinh OOXML .docx chuẩn │  │ • UnitPreset      │
│ • Trích xuất đa ảnh │  │ • Đóng gói .zip 4 tuần   │  │ • MonthlyBatch    │
│ • Tra cứu điều luật │  │   & xuất qua SAF         │  │ • WeeklyReport    │
└─────────────────────┘  └──────────────────────────┘  └───────────────────┘
```

- **Mô hình dữ liệu cốt lõi**:
  - `UnitConfig` (Cấu hình đơn vị): `battalionNumber` (Tiểu đoàn), `companyNumber` (Đại đội), `province` (Tỉnh), `compilerRole` (`CHÍNH TRỊ VIÊN` / `CHÍNH TRỊ VIÊN PHÓ`), `signerName` (Tên người ký).
  - `MonthlyGuidanceBatch` (Một đợt hướng dẫn tháng): `id`, `month`, `year`, `baseCircularRef` (Công văn 599...), `divisionPlanRef` (Kế hoạch Sư đoàn), `regimentGuideRef` (Hướng dẫn Trung đoàn), `createdAt`.
  - `WeeklyReport` (Biên bản từng tuần 1–4 gắn với Batch): `weekNumber` (1..4), `startDateStr`, `endDateStr`, `headerDateStr` (Chủ nhật trước), `sessionDateStr` (Thứ Ba 20h00), `lawDocumentTitle` (Thông tư/Nghị định...), `articleTitle` (Điều...), `articleBody` (Nội dung chi tiết các khoản/điểm), `attendanceCount` (Quân số tham gia), `isLawSupplementedByAi` (cờ đánh dấu điều luật đã được tra cứu bổ sung), `verificationNote` (ghi chú đối chiếu).

- **Ánh xạ tương tác & xử lý trạng thái**:
  - Người dùng bấm **Phân tích hướng dẫn**: kiểm tra ít nhất 1 ảnh hoặc tệp; chuyển ảnh sang bitmap nén tối ưu (dưới ngưỡng 20MB của payload), đọc text từ `.docx`/`.txt` hoặc gửi `.pdf` trực tiếp qua `inlineData`; gọi `gemini-4-hydrogen` (`ThinkingLevel.LOW`, `responseSchema`) với `withTimeout(25_000L)` và failover sang `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, `35_000L`).
  - Nếu có tuần bị thiếu `articleBody` hoặc người dùng bấm **Tra cứu & đối chiếu lại điều luật**: gọi tác vụ bổ sung điều luật riêng cho tuần đó, cập nhật trực tiếp vào `WeeklyReport` và gắn nhãn xác minh để người dùng rà soát.
  - Người dùng chỉnh sửa bất kỳ trường nào ở tab **Xem trước** -> tự động lưu xuống Room ngay lập tức để không mất dữ liệu; bấm **Xuất .docx / .zip** -> khởi chạy bộ chọn lưu tệp hệ thống (`CreateDocument`) và ghi luồng byte OOXML hoàn chỉnh.

- **Khởi tạo Firebase AI Logic & App Check**:
  - Chỉ kích hoạt `ai_logic` qua quy trình `firebase-integration-android-rpc` (không bật Firestore/Auth vì ứng dụng lưu trữ dữ liệu đơn vị cục bộ).
  - Cài đặt `configureAppCheck(this, intent)` tại dòng đầu tiên của `MainActivity.onCreate()` trước `setContent` và ViewModel.
