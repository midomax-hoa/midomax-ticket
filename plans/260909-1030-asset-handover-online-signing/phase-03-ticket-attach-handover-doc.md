# Phase 03 — Ticket: đính kèm biên bản khi tạo

## Overview
- **Priority:** High | **Status:** pending | **Depends:** Phase 02
- Form tạo ticket (IT/Admin) thêm mục "Đính kèm biên bản chờ ký".

## Files
- Sửa: `TicketController.java` (`/ticket/create` L193), `fragments/ticket-modals.html` (form tạo ticket)

## Implementation
1. Form tạo ticket: dropdown "Biên bản chờ ký" (load từ API phase 02, hiện: loại + máy + người ký) — chỉ hiện cho IT/Admin.
2. `/ticket/create` nhận `signRequestId` (optional):
   - Validate sign request PENDING + chưa gắn ticket.
   - Sau khi tạo ticket: set `signRequest.ticketId`, đồng bộ reporter của ticket = `signerIdentity` (nhân viên được tag) nếu IT chưa nhập.
3. Ticket có sign request gắn kèm: tiêu đề gợi ý tự động "Ký biên bản bàn giao máy ..." (IT sửa được).

## Todo
- [ ] Dropdown trong form tạo ticket
- [ ] signRequestId trong /ticket/create + validate + gắn 2 chiều
- [ ] Compile + tạo thử ticket có biên bản

## Success Criteria
Tạo ticket chọn biên bản → sign request gắn ticketId, nhân viên thấy ticket trong "của tôi".
