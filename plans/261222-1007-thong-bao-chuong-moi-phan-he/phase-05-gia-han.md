# Phase 05 — Gia hạn

**Model/Effort:** Haiku medium · **Review:** Sonnet low · **Trạng thái:** chưa làm · **Cần:** phase 01

`SoftwareLicense.ownerUsername` (email). Link `/renewals?type=<type>`.

| Sự kiện | Chỗ | Báo cho |
|---|---|---|
| Tạo / sửa khoản mà người phụ trách đổi | `RenewalController` /renewals/save :79 | người phụ trách mới: "bạn phụ trách khoản X" |
| Người khác gia hạn hộ | `RenewalActionController` /renewals/renew :44 | người phụ trách: "đã gia hạn đến …" |

Giữ nguyên chuông nhắc hạn của `RenewalAlertScheduler`.

## Xong khi
- Test: đổi owner báo owner mới; owner tự gia hạn không báo.
