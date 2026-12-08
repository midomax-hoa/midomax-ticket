# Plan: tìm kiếm server-side, gợi ý tối đa 10 kết quả

Status: done (chưa commit) · 2026-12-08 · Yêu cầu: "các chỗ search thành search server-side, mỗi lần search 10 item" — user chọn kiểu **gợi ý (dropdown) tối đa 10**, phạm vi mọi trang nhiều thông tin.

## Đã có (dùng chung — KHÔNG sửa trừ khi báo lỗi)
- `static/js/server-typeahead-suggestions.js` + `static/css/server-typeahead-suggestions.css`, nạp từ `fragments/sidebar.html` (mọi trang).
  - `<input data-typeahead="/url">` → `GET /url?q=...` → JSON `{items:[{id,title,subtitle,badge,url}], more}`.
  - Chọn: có `url` → chuyển trang; không có url hoặc `data-typeahead-mode="pick"` → phát `typeahead:select` (event.detail = item) để trang tự mở modal.
  - Enter khi chưa chọn gợi ý → form submit như cũ (tìm đầy đủ). `data-typeahead-extra="#a,#b"` gửi kèm giá trị ô lọc khác (theo name hoặc id). `data-typeahead-min`. `KTypeahead.bind(el)`.
- `SearchSuggestionResponse.java`: `LIMIT=10`, `page()` (Pageable LIMIT+1), `clean(q)`, `fold()` (bỏ dấu TV), `matches(q, fields...)`, `of(rows, mapper)`, `filter(list, pred, mapper)`, `empty()`, record `Item(id,title,subtitle,badge,url)`.

## Quy ước endpoint
- `@GetMapping(".../api/suggest") @ResponseBody Map<String,Object>`; tham số `q` (+ tham số lọc phụ nếu cần). q rỗng sau clean → `empty()`.
- Đặt dưới tiền tố URL của phân hệ để `ModuleAccessInterceptor` tự chặn; trang ngoài interceptor thì kiểm quyền y như trang danh sách (cùng phạm vi dữ liệu: user thường chỉ thấy cái được phép thấy).
- Kết quả phải ĐÚNG phạm vi xem của trang gốc. Không trả dữ liệu nhạy cảm thừa.
- Ưu tiên khớp mã chính xác (#id / mã NV / mã tài sản) lên đầu; còn lại theo thứ tự hợp lý (mới nhất / tên).

## Phạm vi
| Nhóm | Ô tìm | Chọn gợi ý → |
|---|---|---|
| A | Báo cáo công việc `#wrSearch` | `openTaskDetailModal(id)` (pick) — giữ lọc tại chỗ |
| A | Tag @người theo dõi (Tribute) | Tribute `values` lấy từ server, ≤10 |
| A | Ticket `searchInput` | `openDetailModal(id)` (pick); Enter = tìm đầy đủ |
| B | Quản lý user `#userSearch` | mở modal sửa user đó |
| B | Gia hạn `#renSearch` | `/renewals/{id}/history` hoặc mở dòng |
| B | Nhân viên `search` | `/employees?id={id}&action=view` |
| B | Chấm công `search` | `/attendance?search={mã}&month&year` |
| B | Bảng công `search` | `/attendance/timesheet/preview?month&year&employeeCode` |
| B | Đơn từ (mới) | `/attendance/requests/{id}/view` |
| C | Tài sản `keyword` | mở đúng tài sản |
| C | Sổ hoá đơn `search` | lọc tới dòng đó |
| C | Chi phí quỹ (mới) | mở modal sửa chi phí |

Giữ lọc tại chỗ (bảng tick chọn hàng loạt, dữ liệu đã nạp đủ): quyền GPS, gán ca, đồng bộ user 365, người giữ license.

## Kiểm tra
- Mỗi nhóm: test MockMvc cho endpoint (khớp, giới hạn 10 + more, phạm vi quyền), `mvnw test` nhóm liên quan, Playwright trên snapshot.
- Review + cập nhật `docs/project-changelog.md`.
