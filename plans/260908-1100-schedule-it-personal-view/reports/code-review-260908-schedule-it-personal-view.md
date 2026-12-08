# Code Review: Cá nhân hóa trang /schedule cho IT

Ngày: 2026-09-08 | Reviewer: code-reviewer
Files: HomeController.java, TicketServiceImpl.java, schedule.html (chỉ diff uncommitted)

## Overall Assessment
Thay đổi gọn, đúng KISS. XSS qua inline JS an toàn nhờ Thymeleaf `th:inline="javascript"`. Match email đúng case. Không double-render. Có 1 bug hiển thị (MEDIUM vs MED) và 1 vector XSS mới ở modal (priority string).

## Critical Issues
Không có.

## High Priority
1. **Priority badge sai giá trị so sánh** — `schedule.html` (block mới): JS check `t.priority === 'MEDIUM'` nhưng codebase dùng `"MED"` (`Ticket.java:29` comment "HIGH, MED, LOW"; `EmailService.java:225`, `TicketServiceImpl.java:179` đều so `"MED"`). Ticket MED sẽ hiện badge `bg-secondary` thay vì `bg-warning`. Fix: đổi thành `t.priority === 'MED'` (hoặc chấp nhận cả hai).
2. **XSS vector MỚI qua `t.priority`** — priority là free String, nhận từ request param không validate (`TicketController.java:242,312,408` chỉ `toUpperCase()`), rồi được interpolate thẳng vào innerHTML: `` `<span class="badge ${prClass} ms-1">${t.priority}</span>` ``. Kẻ có quyền update ticket có thể lưu payload HTML vào priority và nó render cho mọi viewer IT/Admin của modal. Mức độ khai thác thấp (cần tài khoản hợp lệ) nhưng là surface mới do diff này thêm. Fix: whitelist ở JS (`['HIGH','MED','LOW'].includes(t.priority)` mới render) hoặc validate server-side trong TicketController.

## Medium Priority
3. **`fmt(s)` dùng `new Date(s)` với `LocalDateTime.toString()`** ("2026-09-08T10:00") — parse là local time trên browser hiện đại, OK vì server và user cùng timezone VN; nhưng nếu string có nano-seconds (`...T10:00:00.123456789`) Safari cũ có thể trả Invalid Date → hiện "Invalid Date" thay vì "—". Gợi ý: `t.getSlaDeadline().truncatedTo(ChronoUnit.MINUTES)` hoặc format bằng DateTimeFormatter ở server.
4. **Link "Mở ticket" trỏ generic `/ticket-management`** không kèm id/anchor — người dùng phải tự tìm ticket. Nếu trang hỗ trợ query (`?id=` hoặc `#ticket-{id}`) nên deep-link.

## Low Priority
5. `IS_ADMIN_VIEWER` (từ `isAdmin`) đã bao gồm ROLE_IT/ROLE_MANAGER — với IT cả 2 cờ đều true, điều kiện `IS_IT_VIEWER || IS_ADMIN_VIEWER` thực tế chỉ cần `IS_ADMIN_VIEWER`. Không sai, chỉ dư.

## Verified OK (theo focus)
- **XSS inline JS**: `th:inline="javascript"` + cú pháp `/*[[...]]*/` → Thymeleaf serialize/escape chuỗi thành JS literal an toàn (`'`, `<`...). `CURRENT_IT_EMAIL` không thể break out. Boolean flags an toàn.
- **Email matching case**: server `trim().toLowerCase()` (HomeController), JS `opt.value.trim().toLowerCase() === CURRENT_IT_EMAIL` → khớp đúng, không phân biệt hoa thường.
- **Double-render**: `onItDropdownChange()` tự gọi `renderCalendar`; cờ `autoSelected` đảm bảo chỉ render 1 lần dù match hay không. Đúng.
- **Null handling**: `emailOf()` trả null cho tài khoản local → model attr `""` → JS skip auto-select, render bình thường. `slaDeadline`/`estimatedCompletionTime` null → map value null → JSON null → `fmt(null)` trả "—". Đúng.
- **Non-IT regression**: non-IT có `IS_IT_VIEWER=false`, không auto-select, modal giữ nguyên hiển thị cũ (trừ ADMIN/MANAGER thấy thêm detail — có vẻ là chủ đích). Backend thêm 2 field vào ticketSummary không breaking cho consumer khác của API busy-dates? — endpoint trả thêm field, additive, an toàn.

## Pre-existing (không do diff này, chỉ ghi nhận)
- `t.title` và `t.category` (catLabel) interpolate innerHTML không escape → XSS pre-existing trong modal. Nên escape chung một thể khi fix issue #2 (helper `esc()`).
- `t.status` cũng interpolate thô nhưng là giá trị hệ thống kiểm soát.

## Recommended Actions
1. Sửa `'MEDIUM'` → `'MED'` (issue #1).
2. Whitelist priority trước khi render badge, hoặc thêm helper escape HTML dùng cho title/category/priority (fix luôn pre-existing).
3. (Tùy chọn) Deep-link "Mở ticket".

## Unresolved Questions
- `/ticket-management` có hỗ trợ query param/anchor để deep-link ticket không?
