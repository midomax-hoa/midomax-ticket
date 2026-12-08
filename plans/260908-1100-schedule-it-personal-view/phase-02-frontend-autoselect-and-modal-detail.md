# Phase 02 — Frontend: auto-select bản thân + modal chi tiết ticket

## Overview
- **Priority:** High | **Status:** completed | **Depends:** Phase 01
- schedule.html: IT vào trang tự chọn mình trong dropdown; modal ngày hiện SLA/ETA/link cho viewer IT/Admin.

## Context Links
- [schedule.html:198-220](../../source/helpdesk/src/main/resources/templates/schedule.html#L198-L220) — dropdown + info box
- [schedule.html:263-357](../../source/helpdesk/src/main/resources/templates/schedule.html#L263-L357) — DOMContentLoaded + renderCalendar
- [schedule.html:430-465](../../source/helpdesk/src/main/resources/templates/schedule.html#L430-L465) — render modal ticket list

## Implementation Steps

### 1. Truyền flag từ Thymeleaf vào JS
Trong `<script th:inline="javascript">` đầu block:

```javascript
const IS_IT_VIEWER = /*[[${isIt != null && isIt}]]*/ false;
const IS_ADMIN_VIEWER = /*[[${isAdmin != null && isAdmin}]]*/ false;
const CURRENT_IT_EMAIL = /*[[${currentItEmail}]]*/ '';
```

### 2. Auto-select trong DOMContentLoaded (TRƯỚC lời gọi `window.renderCalendar(window.currentCalDate)` cuối cùng)

```javascript
if (IS_IT_VIEWER && CURRENT_IT_EMAIL) {
    const dropdown = document.getElementById('itStaffDropdown');
    if (dropdown) {
        for (const opt of dropdown.options) {
            if (opt.value && opt.value.trim().toLowerCase() === CURRENT_IT_EMAIL) {
                dropdown.value = opt.value;
                onItDropdownChange(); // hiện info box; renderCalendar bên trong sẽ lọc theo mình
                break;
            }
        }
    }
}
```

Lưu ý: `onItDropdownChange()` đã gọi `renderCalendar` → tránh render 2 lần: chỉ gọi `window.renderCalendar(window.currentCalDate)` cuối block khi KHÔNG auto-select thành công (dùng biến cờ `autoSelected`).

### 3. Modal chi tiết (hàm render trong `openItScheduleModal`)
Trong vòng lặp `it.tickets.forEach(t => ...)`, khi `IS_IT_VIEWER || IS_ADMIN_VIEWER` thêm sau title:

```javascript
let detailHtml = '';
if (IS_IT_VIEWER || IS_ADMIN_VIEWER) {
    const fmt = (s) => s ? new Date(s).toLocaleString('vi-VN', {day:'2-digit',month:'2-digit',hour:'2-digit',minute:'2-digit'}) : '—';
    detailHtml = `<div class="small text-muted ms-4">
        <span class="me-3"><i class="fa-regular fa-clock me-1"></i>SLA: ${fmt(t.slaDeadline)}</span>
        <span class="me-3"><i class="fa-solid fa-flag-checkered me-1"></i>Dự kiến xong: ${fmt(t.estimatedCompletionTime)}</span>
        <a href="/ticket-management?ticketId=${t.id}" class="text-decoration-none"><i class="fa-solid fa-arrow-up-right-from-square me-1"></i>Mở ticket</a>
    </div>`;
}
```

Ghép `detailHtml` vào cuối mỗi `<li>` của ticket. Badge priority: dùng `t.priority` đã có (`HIGH` đỏ, `MEDIUM` vàng, còn lại xám).

Kiểm tra trước: trang ticket-management có đọc query param `ticketId` để mở ticket không — nếu không, dùng link `/ticket-management` thường (KISS, không thêm tính năng deep-link trong scope này).

## Todo
- [x] Inline JS flags từ model
- [x] Auto-select + tránh double render
- [x] Modal: SLA/ETA/priority badge/link cho IT/Admin (kiểm tra: ticket-management không hỗ trợ ?ticketId → dùng link thường)
- [ ] Test tay: login IT (dropdown pre-selected, lịch lọc đúng), login user thường (không đổi), IT đổi sang IT khác vẫn hoạt động
- [x] Compile pass

## Success Criteria
- IT: vào trang thấy ngay lịch của mình, modal có chi tiết.
- User thường: `IS_IT_VIEWER=false`, `isAdmin=false` → không auto-select, modal như cũ.

## Risks
- Email option value khác hoa/thường với claim 365 → đã lowercase 2 phía.
- `th:inline` escaping: dùng cú pháp `/*[[...]]*/` chuẩn để giá trị được serialize an toàn.
