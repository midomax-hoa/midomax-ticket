# Phase 06 — Test + review

## Overview
- **Priority:** Medium | **Status:** pending | **Depends:** Phase 05

## Test Scenarios
1. Happy path không manager: xuất → ticket → nhân viên ký → DONE ngay, file ký trong hồ sơ, ticket Resolved.
2. Có manager: ký xong ở SIGNED, manager xác nhận mới DONE.
3. Sai người: user khác mở ticket không thấy nút ký; gọi thẳng API sign bị 403.
4. Ký 2 lần / sign request đã DONE → từ chối.
5. Canvas rỗng → từ chối phía server.
6. Ticket bị xóa khi đang PENDING → sign request về trạng thái không gắn ticket (hoặc chặn xóa — quyết định lúc implement, ghi lại).
7. Mobile: ký bằng ngón tay trên màn nhỏ.
8. Luồng upload bản scan cũ vẫn hoạt động nguyên vẹn; luồng download docx để in vẫn nguyên.
9. PDF ký xong mở inline trong Chrome/Edge/mobile browser, tiếng Việt có dấu hiển thị đúng; nút tải về trả attachment.

## Review
- Chạy code-reviewer agent tập trung: authorization các endpoint sign, XSS ở khối UI mới, kích thước/định dạng ảnh chữ ký, path traversal khi lưu file.

## Todo
- [ ] Chạy hết scenario trên
- [ ] Code review + fix findings
- [ ] Cập nhật docs (docs-manager) nếu cần
