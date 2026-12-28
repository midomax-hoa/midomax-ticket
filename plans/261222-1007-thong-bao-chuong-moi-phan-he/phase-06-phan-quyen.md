# Phase 06 — Phân quyền tài khoản

**Model/Effort:** Haiku low · **Review:** Sonnet low · **Trạng thái:** chưa làm · **Cần:** phase 01

| Sự kiện | Chỗ | Báo cho | Link |
|---|---|---|---|
| Admin đổi role / trưởng phòng / module / nhóm IT / GPS | `AdminUserController` /update-role :216 | user được sửa: "quyền tài khoản đã được cập nhật" (liệt kê ngắn cái gì đổi) | `/` |

Bỏ qua: tạo user, reset mật khẩu, xoá, quyền phòng ban.

## Xong khi
- Test: admin sửa user khác → user có chuông; admin tự sửa mình → không.
