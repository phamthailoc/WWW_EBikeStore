# TIẾN ĐỘ SỬA LỖI QA — EBikeStore (Kinetic)

Cập nhật: 29/11/2026 — **hoàn thành B1–B11**. Kế hoạch gốc: `QA/KE_HOACH_SUA_LOI.md`. Danh sách lỗi: `QA/BAO_CAO_KIEM_THU.md` (mục 8: lỗi nào sửa ở PR nào), `QA/findings.md`.

## 1. Tóm tắt

| Batch | Nội dung | Trạng thái | PR / nhánh |
|---|---|---|---|
| B1 | OTP dò được (U-01), cooldown gửi lại (U-02), lộ tài khoản khi đăng nhập (U-07), IP VNPay giả được (C-01) | **Đã merge** | #42 → `9d82b81` |
| B1b | Gia cố OTP: cooldown + giới hạn theo người gửi, OTP lưu HMAC, giới hạn mỗi ngày, tài khoản bị khoá không lộ khi sai mật khẩu | **Đã merge** | #43 → `b8d59de` |
| B2 | `@import` CSS (M-02: font + icon toàn site), banner trang chủ (M-01) | **Đã merge** | #44 → `81009c0` |
| B3 | Lỗi liên quan tiền: U-06, U-10, M-24, M-21, U-03, U-04, M-25/U-11, M-22 | **Đã merge** | #46 → `d3879f8` |
| B4 | Validate đầu vào: U-08, M-12, M-13, U-09, M-23, U-15, M-10, M-17, M-11 | **Đã merge** | #47 → `755b4e0` (nhánh `fix/qa-input-validation`) |
| B5 | Giao nhận: M-18, U-12, M-19, M-20 (D2), D3, U-05 | **Đã merge** | #49 → `85c0c21` (nhánh `fix/qa-shipment-rules`; #48 đóng vì lỡ chứa thư QA) |
| B6 | Phân quyền/quyền riêng tư: U-14, U-13, M-15 | **Đã merge** | #51 → `eb1db48` (nhánh `fix/qa-access-control`) |
| B7 | Tìm kiếm/lọc/ảnh: U-16, U-17, M-06, U-20, U-18 | **Đã merge** (cần chạy `update_products_search_text.sql` khi triển khai) | #52 → `3cf7470` |
| B9 | Chatbot: U-19, M-26 | **Đã merge** | #53 → `8278b85` |
| B10 | NPE, M-05 (D8: danh mục "Xe máy điện"), tài liệu | **Đã merge** (cần chạy `update_products_motorbike_category.sql` khi triển khai) | #55 → `fb0b2f5` (nhánh `fix/qa-low-docs-data`) |
| B8 | Giao diện: M-03, M-04, M-07, M-08, M-09, M-14, UI-01..03, S-01..03; M-16 dialog dùng chung (D7, commit riêng) | **Đã merge** | #54 → `d259033` (nhánh `fix/qa-ui-dialog`) |
| B11 | Hồi quy toàn bộ: test Selenium theo quyết định mới, chờ an toàn với StaleElement, chọn màu còn hàng | **Đã merge** | #56 → `9d54bff` |

Test `bug_*` unit: 64 tên đỏ sau B2 → 55 sau B3 → 37 sau B4 → 34 sau B5 → **0 sau B10**. Hồi quy cuối trên `develop` `9d54bff`: unit 3818 test 0 đỏ; Selenium QA 180 test xanh (2 lần liên tiếp); bộ Selenium cũ 128 test xanh.

## 2. Cách làm việc (đã áp dụng cho mọi batch)

1. **Opus (phiên chính) viết brief** cho từng batch: mã lỗi, file:dòng, test phải xanh, quyết định đã chốt.
2. **Sonnet viết code** trong worktree riêng, nhánh tách từ `origin/develop` mới nhất (worktree của agent khởi tạo từ commit cũ nên brief luôn bắt đầu bằng `git fetch && git switch -c <nhánh> origin/develop`).
   - Test `bug_*` có sẵn là test đỏ của TDD: sửa tới khi xanh, **không đổi assertion**, rồi đổi tên `bug_` → `regression_` và bỏ `@Tag("bug")` ở phương thức.
   - Lỗi chưa có test → viết test đỏ trước.
   - Chạy toàn bộ `mvn -o test`; tập test đỏ phải đúng bằng tập `bug_*` của các batch khác (so tên với danh sách chuẩn).
3. **Opus review chi tiết** (agent riêng, chỉ đọc): đọc từng hunk, đối chiếu lỗi gốc, tìm ca biên, tự chạy lại toàn bộ test (trong worktree tạm nếu worktree tác giả đang bận). Trả lỗi xếp theo mức độ (important / nit).
4. **Sonnet sửa theo review → Opus kiểm lại** tới khi không còn lỗi "important".
5. **Selenium + kiểm tay trên app thật** (mọi batch, do người dùng yêu cầu 27/11): build jar từ nhánh, app cổng 8088, DB `ebike_qa`, hộp thư giả `QA/tools/smtp-sink.js` (2525/2526), khoá VNPay giả trong `qa-selenium.properties`, `APP_RATE_LIMIT_ENABLED=false`; bản thứ hai cổng 8089 bật rate limit khi cần. Chạy toàn bộ `com.ebike.qa.selenium` + kiểm từng lỗi của batch qua API/trình duyệt.
6. **Push + PR vào `develop`**. **Merge** khi: Opus duyệt, unit local chỉ đỏ đúng các `bug_*` của batch khác, Selenium/kiểm tay đạt. Từ 28/11 người dùng cho merge **không cần chờ CI**.
7. Song song: trong lúc một batch chạy Selenium thì batch kế tiếp được viết code; tối đa **một agent viết code + một agent chạy app** cùng lúc (cổng dùng chung). Có vòng lặp 30 phút tự tiếp tục (đã tắt khi dừng).

Quy ước khác: commit một dòng ngắn, không trailer; thông báo lỗi tiếng Việt, lỗi validate trả 400 (không 500); mật khẩu DB, khoá Gemini, khoá VNPay chỉ truyền qua biến môi trường, không ghi vào file.

## 3. Quyết định đã chốt

| # | Nội dung | Quyết định |
|---|---|---|
| D1 | IPN VNPay thành công đến muộn cho đơn đã huỷ (M-21) | Trả "00", thanh toán PAID, đơn giữ CANCELLED, ghi nhật ký **sau commit**, manager thấy "Đã thanh toán, cần hoàn tiền"; khách thấy "Đã thanh toán — cửa hàng sẽ liên hệ hoàn tiền". |
| D2 | PAY_LATER giao khi chưa thu tiền (M-20) | Chặn DELIVERED khi chưa PAID (B5, chưa làm). |
| D3 | Giao nhận RETURNED | Chỉ khi chưa DELIVERED; hoàn kho, đơn → CANCELLED (B5, chưa làm). |
| D4 | Banner trang chủ (M-01) | Ban đầu: khôi phục ảnh cũ. **Đổi lại:** ảnh cũ có watermark và là xe hãng khác, từng bị gỡ có chủ đích (9c34f60) → dùng ảnh catalogue `kinetic-butterfly/source-03.png`. |
| D5 | Trần phí giao | 5.000.000 ₫/xe. |
| D6 | Đổi email ở profile | Cần mật khẩu hiện tại (B4). |
| D7 | Thay `confirm()/prompt()` (M-16) | Trong B8, commit riêng. |
| D8 | 8 xe "Xe đạp điện" là xe máy điện (M-05) | Chuyển danh mục (B10). |
| D9 | Push/merge | Tự merge khi đủ điều kiện ở mục 2.6. |
| B1b | 4 điểm gia cố sau B1 | Làm cả 4 (người dùng: "hoàn thành 4 điểm"). |
| B3-1 | Phí dịch vụ hồ sơ = 0 | Giữ quy tắc > 0 (dịch vụ là tuỳ chọn theo đơn, bảng giá có trạng thái ACTIVE). |
| B3-2 | Đơn tổng thanh toán = 0 | Từ chối khi tạo đơn và khi báo giá: 400 "Tổng thanh toán của đơn phải lớn hơn 0." (trả góp tối thiểu 20% nên không ảnh hưởng). |
| B3-3 | Dashboard bỏ qua thanh toán thiếu `paidAt` | Dùng chung cách tính với báo cáo (lấy ngày đặt đơn); không cần SQL (0 dòng thiếu). |

## 4. Chi tiết từng batch

### B1 — PR #42 (đã merge)
- U-01: bộ đếm sai OTP được lưu (`@Transactional(noRollbackFor = ResponseStatusException.class)` trên `verifyCode`), sai 3 lần khoá phiên; phiên đọc bằng `findLockedById` (`PESSIMISTIC_WRITE`) để gọi song song không vượt giới hạn và một mã không đặt được hai đơn. Rate limit mới: verify 10/5 phút, register 5/10 phút.
- U-02: gửi lại trong 60 s → 429 "Vui lòng đợi N giây…".
- U-07: user không tồn tại → 401 cùng body với sai mật khẩu (bcrypt giả cho thời gian tương đương).
- C-01: `VnPayController.resolveClientIp` dùng `getRemoteAddr()`.
- Kiểm: Opus 2 lượt; unit 3776 (chỉ `bug_*` đỏ); Selenium 180 (7 `bug_*` đỏ như dự kiến); kiểm tay OTP/cooldown/login/rate limit (8089)/IP VNPay đều đạt.

### B1b — PR #43 (đã merge)
- Cooldown và giới hạn theo (email, người gửi): cột mới `requester_key` = HMAC của IP (không lưu IP gốc). Giới hạn/ngày: 3 phiên bị khoá và 5 lần gửi cho mỗi người gửi, 50 thư mỗi email.
- OTP lưu `HMAC("otp:"+code)` với khoá `APP_ORDER_EMAIL_OTP_HMAC_SECRET`; **profile prod không khởi động nếu thiếu khoá**; dev tự tạo khoá ngẫu nhiên + cảnh báo.
- Đăng nhập: kiểm mật khẩu trước; bị khoá + sai mật khẩu → 401 như mọi trường hợp; đúng mật khẩu → 403 "Tài khoản đang bị khóa."; tài khoản đã xoá → 401.
- DB: `setup_ebike_database.sql` + `backend/database/update_otp_requester_key.sql` (đã chạy trên `ebike_qa`).
- **Khi deploy:** đặt `APP_ORDER_EMAIL_OTP_HMAC_SECRET` và chạy `update_otp_requester_key.sql`.
- Kiểm: Opus 3 lượt; Selenium 7 `bug_*` đỏ như dự kiến; kiểm tay (127.0.0.1 vs ::1, HMAC trong DB, giới hạn, login, prod thiếu khoá) đạt.

### B2 — PR #44 (đã merge)
- `taste.css`: hai `@import` (Google Fonts, Phosphor) lên đầu file. Hero dùng ảnh catalogue (xem D4). `KnownDefectsTest`: tag `bug` ở từng phương thức; `-Dgroups=bug` chọn đúng các lỗi còn mở. Test mới `StaticAssetsTest`.
- Kiểm: Opus 2 lượt (có thử đột biến); Selenium chỉ `bug_*` đỏ; font/icon/hero kiểm trên 4 trang và màn 375 px.

### B3 — PR #46 (đã merge, `d3879f8`)
- U-06 khuyến mãi dùng chung `normalizeMaxDiscount`, giảm giá kẹp trong [0, tạm tính]; U-10/M-24 thuế trước bạ 0–100 %, phí giao ≤ 5.000.000 ₫/xe, phí hồ sơ > 0; tổng thanh toán ≤ 0 bị từ chối ở báo giá, tạo đơn và manager sửa số lượng (kiểm trước khi đổi tồn kho); M-21 (D1), U-03, U-04, M-25/U-11 (một định nghĩa doanh thu), M-22 (hoàn tiền cần ghi chú).
- Kiểm: Opus 3 lượt; unit 3817, chỉ 55 `bug_*` đỏ; Selenium 180, chỉ 5 `bug_*` của `KnownDefectsTest` đỏ; kiểm tay đủ các mã lỗi (IPN tự ký HMAC) đều đạt.

### B4 — PR #47 (đã merge, `755b4e0`)
- `AccountFieldRules` dùng chung (email ≤ 255, họ/tên ≤ 100, username, mật khẩu ≥ 8, không trim mật khẩu) cho đăng ký, profile, admin tạo/sửa (chỉ kiểm trường gửi lên và thay đổi); đổi email cần mật khẩu hiện tại (D6); tỉnh/thành theo danh sách, lưu đúng tên; 10 xe mỗi sản phẩm cộng mọi màu (báo giá, đơn, giỏ, trang giỏ, manager sửa — chỉ khi tăng); `DataIntegrityViolationException` và lỗi "data too long" của driver (SQLState 22001 / mã 1406) → 400; giới hạn `postalCode` 20, `country` 100.
- Kiểm: Opus 3 lượt; unit chỉ 37 `bug_*` đỏ; Selenium 180, chỉ 4 `bug_*` đỏ; kiểm tay hơn 35 trường hợp; kiểm lại U-08 trên app thật đạt.
- Nhánh `fix/qa-validation` trên GitHub là bản WIP cũ `20ec2e3` (không dùng); code đã merge nằm ở `fix/qa-input-validation` (force-push bị chặn nên đẩy nhánh mới).

### B5 — PR #49 (đã merge, `85c0c21`)
- Giao nhận chỉ đi tới, khoá khi đơn đã giao; khoá số khung/số máy khi đã giao; D2: không giao khi thanh toán chưa PAID (kể cả đơn chưa có bản ghi thanh toán), thông báo theo cách thanh toán; D3: hoàn trả chỉ cho đơn giao tận nhà đã gửi đi, bắt buộc lý do, đi qua đường huỷ đơn chung (hoàn kho, đóng thanh toán chờ, đơn đã PAID hiện "cần hoàn tiền"); U-05 `limit < 1` → 400, mặc định tối đa 2000.
- Selenium: `Flow.deliver()` và 2 test giao diện bấm "Xác nhận đã thu" trước khi giao (theo D2), assertion giữ nguyên.
- Kiểm: Opus 2 lượt; unit chỉ 34 `bug_*` đỏ; Selenium 180, chỉ 4 `bug_*` đỏ (AdminCatalog chập chờn, chạy lại đạt); kiểm tay đủ các trường hợp.
- PR #48 đã đóng: commit `c8cf177` trên nhánh `fix/qa-fulfilment` lỡ chứa 115 file `QA/tools/mails/*.eml` (địa chỉ thử + tên máy). Thư mục đó nay nằm trong `.gitignore` và `.git/info/exclude`.

### B6–B11 — đã merge (#51 B6, #52 B7, #53 B9, #55 B10, #54 B8, #56 B11)
- B6 (`fix/qa-access-privacy`): `user:view` không đọc được tài khoản admin (404); sửa địa chỉ/tuỳ chọn của người khác chỉ chính chủ hoặc ROLE_ADMIN (403 đồng nhất); danh sách khách của manager bỏ tài khoản admin; tự xoá tài khoản xoá nhật ký đăng nhập (orphan removal); đơn/huỷ đơn/tạo VNPay của người khác → 404 như id không tồn tại. Helper chung `security/AdminAccounts`.
- B7 (`fix/qa-catalog`): cột `search_text` (bỏ dấu, `đ→d`) cập nhật khi lưu và làm mới lúc khởi động; LIKE escape `!`; lọc giá theo `coalesce(discountPrice, price)`; min > max → 400; sắp xếp tên theo Collator tiếng Việt; brand mặc định `KINETIC`; ảnh kiểm magic bytes (JPEG/PNG/WebP/GIF), chặn SVG, tên file ≤ 100 ký tự; Gemini không retry 400/401/403. **Triển khai:** chạy `backend/database/update_products_search_text.sql` trước khi khởi động (ddl-auto=validate).
- B9 (`fix/qa-chatbot`, trên B7): FAQ khớp theo từ giữ dấu (chỉ so câu hỏi y hệt mới bỏ dấu); đọc nhiều cách viết ngân sách; câu hỏi giá trống sau gợi ý dùng xe vừa gợi ý; câu hỏi showroom trả danh sách thật; câu hỏi sản phẩm tự nhiên trả danh sách xe; lỗi Gemini/câu trả lời bị cắt → fallback; prompt chống chèn lệnh; nhãn loại xe theo storefront. Định dạng tiền chatbot vẫn "200,000 VND" (Locale.US) để giữ test cũ — xem §5.
- B10 (`fix/qa-low-docs`): sửa 4 NPE / trang đầu lịch sử kho; 8 xe chuyển sang danh mục mới "Xe máy điện" (D8) + sửa `update_verified_electric_catalog.sql` cho khớp; bỏ hứa song ngữ VI/EN; ghi chú rate limit theo từng JVM. **Triển khai:** chạy `update_products_motorbike_category.sql`.
- B8 (`fix/qa-ui`, trên B6): trang lỗi HTML cho route storefront (API vẫn JSON); header/footer dùng chung, hiện "Tài khoản" khi đã đăng nhập; mã khuyến mãi sai giữ bảng giá + "Bỏ mã"; lỗi hiện cạnh trường; cột quyền ở /admin/roles; một hàm định dạng giá vi-VN; nhãn enum tiếng Việt thống nhất (E_SCOOTER "Xe tay ga điện", E_MOTORBIKE "Xe máy điện"); vùng bấm, aria-label, skip link; M-16: `dialog.js` thay toàn bộ 16 chỗ `confirm()/prompt()` (11 luồng), helper Selenium `Ui` điều khiển dialog.

## 5. Việc phát sinh chưa làm (ngoài kế hoạch)
- Gộp IPv6 theo /64 cho rate limiter và `requester_key` (một dải IPv6 hiện tạo vô số "người gửi").
- `VnPayServiceImpl.prepareExistingPayment`: mỗi lần thanh toán lại tạo mã giao dịch mới → khách trả ở tab VNPay cũ thì IPN trả "01" và tiền không được ghi nhận (lỗi có từ trước, nên làm batch riêng).
- Test Selenium chập chờn (StaleElementReference): `StorefrontTest.product_savingsCalculatorMatchesTheApi`, `AdminCatalogTest.categoryCreateEditDeleteWithConfirm`, `CustomerAreaTest.orderDetailShowsTimelineItemsAndPricing` — sửa cách chờ ở B11.
- Tự host Google Fonts và Phosphor (bớt phụ thuộc unpkg/Google, không gửi IP người xem).
- Đăng ký vẫn trả 409 khi trùng username/email (lộ tài khoản tồn tại) — ngoài phạm vi B1.
- Chưa kiểm với SMTP thật và VNPay sandbox thật (chờ khoá).
- Đặt giao nhận PREPARING tự chuyển đơn PENDING → PROCESSING (`syncOrderStatusWithShipment`), bỏ qua bước xác nhận trả góp (phát hiện ở B5).
- Chatbot nên dùng `DocumentFormat.money` ("1.234.000 ₫") thay cho "200,000 VND"; cần đổi cùng khoảng 10 assertion cũ (phát hiện ở B9).
- Chatbot: chưa có FAQ trả góp riêng ("trả góp" trả về FAQ tư vấn chung); danh sách từ chung là chỉnh tay, FAQ mới chỉ có từ chung sẽ không khớp.
- Nhánh `fix/qa-fulfilment` trên GitHub còn commit `c8cf177` chứa thư QA — chờ người dùng quyết định xoá.
- Tìm "xe máy điện" ra 0 kết quả: `search_text` chỉ gồm tên + mô tả, chưa có tên danh mục (phát hiện ở B10).
- Manager đọc được tài khoản MANAGER khác qua `GET /users/{id}` (B6 chỉ ẩn ADMIN) — xác nhận có đúng ý không.
- Dữ liệu showroom trong DB không dấu ("Go Vap", "Quan 1"), chatbot in nguyên văn.
- Upload ảnh thật chưa kiểm trên app (máy QA không có khoá AWS S3).

## 6. Cách tiếp tục
Kế hoạch B1–B11 đã xong. Việc tiếp theo (nếu làm): các mục ở §5, kiểm với SMTP thật và VNPay sandbox thật.
Khi triển khai: đặt `APP_ORDER_EMAIL_OTP_HMAC_SECRET`; chạy `update_otp_requester_key.sql`, `update_products_search_text.sql` (trước khi khởi động), `update_products_motorbike_category.sql`.
Lệnh: Maven `C:/Users/lemin/.m2/wrapper/dists/apache-maven-3.10.0-bin/39q0qgmngdu329psje7bjgne79/apache-maven-3.10.0/bin/mvn -o` trong `backend/`; Selenium QA `mvn -o test -Dtest='com.ebike.qa.selenium.**.*Test' -Dsurefire.failIfNoSpecifiedTests=false -Dqa.baseUrl=http://localhost:8088`. Không bao giờ `git add` thư mục `QA/tools/mails`.
