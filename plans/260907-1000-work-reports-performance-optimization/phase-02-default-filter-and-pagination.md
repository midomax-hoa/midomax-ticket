# Phase 02: Default Filter + Pagination

## Overview
- Priority: MEDIUM | Status: done
- Giảm lượng dữ liệu mỗi pageload: mặc định lọc tuần hiện tại, phân trang khi xem "Tất cả", statistics bằng COUNT.

## Context
- `WorkReportController.java` GET handler, `WorkReportRepository.java`, `templates/work-reports.html` (filter bar + list).

## Implementation steps
1. **Default dateFilter=WEEK**: đổi `defaultValue = "ALL"` → `"WEEK"` cho param `dateFilter`; template hiển thị đúng option đang chọn (đã bind `currentDateFilter`). Thêm option "Tất cả" vẫn chọn được.
2. **Đẩy date filter xuống query**: thêm vào `WorkReportRepository` các method dạng `findByStartDateAfterOrderByUpdatedAtDesc` hoặc dùng `@Query` với `WHERE (COALESCE(start_date, created_at) >= :from)`. KISS: 1 method `@Query` nhận `from` nullable là đủ, giữ lọc assignee/project/status hiện có.
3. **Phân trang parent reports**: khi dateFilter=ALL, áp `Pageable` (size 30-50) trên báo cáo cha (`parentId IS NULL`); thêm param `page`, render nút chuyển trang trong template. Với dateFilter=WEEK/TODAY thường ít record — không cần phân trang.
   - Lưu ý: phân trang PHẢI áp sau filterByGroupScope với user thường → đơn giản nhất: phân trang in-memory (subList) trên list đã lọc; chấp nhận đọc list đầy đủ nhưng chỉ render 1 trang (DOM + subtasks batch chỉ cho trang đó).
4. **Statistics bằng COUNT**: thêm `long countByStatusIgnoreCase(String status)` (+ count tổng) cho admin/manager; user thường giữ đếm trên list đã lọc quyền (không tránh được vì quyền lọc ở Java).
5. **subtasksMap/childReportsMap chỉ build cho trang hiện tại** (danh sách parent sau phân trang).

## Todo
- [x] Default WEEK + UI option
- [x] ~~Query có WHERE date~~ (skipped — see Implementation notes)
- [x] Phân trang parent (in-memory subList) + nút trang trong template
- [x] ~~COUNT statistics cho admin/manager~~ (skipped — see Implementation notes)
- [x] Batch subtasks chỉ theo trang
- [x] Compile + smoke test các filter/paging kết hợp

## Implementation notes

- **Default dateFilter**: Changed from ALL → WEEK; page param added as safe-parsed String with default 1 and clamped range.
- **Pagination**: In-memory subList with size 50, applied only when dateFilter=ALL, after group-scope and visibility filtering; subtasksMap and childReportsMap built only for current page.
- **Skipped optimizations** (Step 2, Step 4):
  - Repository `@Query WHERE date`: Not needed — full list must be loaded anyway for Java-side visibility filtering, childReportsMap, and statistics.
  - COUNT statistics: Statistics still computed on allReports; admin/manager use same calculated stats as before (YAGNI principle).
  - Rationale: Extra SQL queries would add DB roundtrips without eliminating the load.
- **Template**: Pagination nav preserves existing filters in links; empty-state message distinguishes active date filter.
- **Quality**: Compile passed; code-reviewer status DONE with one hardening applied (page param parse).

## Success criteria
- Mặc định vào trang chỉ thấy báo cáo tuần này, load < 1s.
- Chọn "Tất cả" có phân trang, mỗi trang ≤ 50 báo cáo cha.
- Số thống kê đầu trang không đổi so với trước.

## Risks
- Export Excel phải giữ nguyên xuất TOÀN BỘ theo filter (không theo trang) — kiểm tra endpoint /export không bị ảnh hưởng bởi param page.
- User quen thấy tất cả có thể bối rối → giữ dropdown filter rõ ràng, nhớ lựa chọn qua query param.
