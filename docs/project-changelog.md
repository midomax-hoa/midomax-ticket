# Project Changelog

## [2026-09-07] Work Reports Performance Optimization — Phase 3: Lazy Load Subtasks

**Feature:** Implemented lazy-load subtasks on `/work-reports` page to reduce DOM overhead and improve pageload performance.

### Changes

- **New Fragment**: `templates/fragments/work-report-subtask-rows.html` — renders subtask and child report rows using Thymeleaf fragment `th:fragment="subtaskRows(report, subtasks, childReports)"`.
- **New Endpoint**: `GET /work-reports/{id}/subtasks-fragment` in `WorkReportController` — returns rendered fragment with security check via `assertCanAccessReport()` and group-scope filtering. Prevents unauthorized access to subtasks.
- **Client Behavior**: Trees now start collapsed with count badges in group header. Clicking expand fetches fragment on first load, caches via `data-loaded` attribute, subsequent collapses toggle visibility without refetching.
- **Removed**: Auto-expand-all on pageload. Intentionally removed to meet DOM reduction goal; trees require explicit user expand action.

### Impact

- Initial pageload DOM size reduced significantly (only parent rows + count badges rendered).
- Subtasks load on-demand via shared promise, preventing duplicate requests.
- Zero behavioral change for existing actions (edit, delete, overdue highlighting, etc.) — fragment reuses existing markup and event delegation.

### Testing

- All 3 WorkReportTest cases pass.
- 4 pre-existing unrelated test failures noted (not introduced by this phase).
- Code review: 8.5/10; all concerns addressed.

### Related Files

- `source/helpdesk/src/main/java/vn/midomax/helpdesk/WorkReportController.java` — new subtasksFragment() endpoint
- `source/helpdesk/src/main/resources/templates/fragments/work-report-subtask-rows.html` — new fragment file
- `source/helpdesk/src/main/resources/templates/work-reports.html` — updated to lazy-load fragments on expand
