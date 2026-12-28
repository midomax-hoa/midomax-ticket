# Phase 07 — Icon, kiểm thử, changelog

**Model/Effort:** Haiku medium · **Review:** — · **Trạng thái:** chưa làm · **Cần:** 02–06

- `fragments/sidebar.html` `getNotifIcon`: icon cho các type mới (REPORT, LEAVE_*, ATTENDANCE_*, ASSET_SIGN_*, RENEWAL_*, ACCOUNT_*).
- Chạy toàn bộ test (chỉ còn 2 lỗi đã biết: `InvoiceLedgerTest.userThuongKhongVaoDuocSoHoaDon`, `ItdBudgetImportTest.parseItdBudgetFile`).
- E2E snapshot: mở chuông với danh sách mock nhiều loại → icon đúng, không lỗi console.
- `docs/project-changelog.md`: 1 mục tổng hợp chuông theo phân hệ.
- Commit + push `main`.
