---
title: Work Reports Performance Optimization
status: completed
created: 2026-09-07
blockedBy: []
blocks: []
---

# Plan: Tối ưu lag trang /work-reports

Brainstorm report: `plans/reports/brainstorm-260907-work-reports-lag-optimization.md` (approved)

## Problem
- >500 báo cáo cha, mỗi GET /work-reports chạy ~1500+ query (recalc + reload + subtasks per row), không phân trang, render toàn bộ task con vào DOM → lag nặng.

## Phases

| Phase | File | Status | Impact |
|-------|------|--------|--------|
| 1. Query optimization | [phase-01-query-optimization.md](phase-01-query-optimization.md) | done | Giảm ~90% query |
| 2. Default filter + pagination | [phase-02-default-filter-and-pagination.md](phase-02-default-filter-and-pagination.md) | done | Giảm data/pageload |
| 3. Lazy load subtasks | [phase-03-lazy-load-subtasks.md](phase-03-lazy-load-subtasks.md) | done | Giảm DOM size |

## Key facts (verified)
- Tất cả write-path (create/update/delete subtask, child report) trong `WorkReportServiceImpl` ĐÃ gọi `recalculateParentProgress` — bỏ khỏi GET (controller L196) là an toàn, không cần migration recalc.
- `WorkSubTaskRepository` chưa có `findByWorkReportIdIn` — cần thêm.
- `appUserRepository.findAll()` gọi 3 lần/request trong controller.

## Dependencies
- Phase 2, 3 độc lập với nhau nhưng đều nên làm sau Phase 1.
- Không có plan khác đang mở (plans/ trống).

## Success criteria
- Pageload < 1s với >500 báo cáo; < 10 query/request cho Phase 1.
- Số liệu progress/thống kê không đổi so với trước.
