# Phase 04 — Tài sản: ký biên bản bàn giao

**Model/Effort:** Sonnet medium · **Review:** Sonnet medium · **Trạng thái:** chưa làm · **Cần:** phase 01

`AssetSignRequest`: `signerIdentity` (email), `managerIdentity` (email), `createdBy` (IT), `ticketId`. Link: `/ticket/{ticketId}` nếu có, không thì `/asset-sign/{id}/preview`.

| Sự kiện | Chỗ | Báo cho |
|---|---|---|
| Lưu biên bản chờ ký | `AssetController` /assets/handover/save-for-signing :753, /handover :632 (saveForSigning) | người ký |
| Người ký đã ký | `AssetSignController` /asset-sign/{id}/sign :124 | quản lý (nếu có) "chờ xác nhận" + IT tạo |
| Quản lý xác nhận | /asset-sign/{id}/manager-confirm :154 | người ký + IT tạo: "biên bản đã hoàn tất" |

Bỏ qua: CRUD tài sản, thu hồi, kiểm kê, tài liệu (người nhận chỉ là tên, không phải tài khoản).

## Xong khi
- Test luồng: chờ ký → ký → xác nhận, mỗi bước đúng người nhận.
