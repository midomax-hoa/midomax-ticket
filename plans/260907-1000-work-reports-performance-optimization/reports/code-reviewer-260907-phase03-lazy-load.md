# Code Review — Phase 3: Lazy Load Subtasks

Reviewer: code-reviewer | Date: 2026-09-07
Scope: `fragments/work-report-subtask-rows.html` (new), `work-reports.html` (JS + container), `WorkReportController.java` (`GET /work-reports/{id}/subtasks-fragment`).
Compile: `mvnw compile` PASS.

## 1. Security — endpoint permission check: PASS
- `subtasksFragment` calls `assertCanAccessReport(id, auth)` (404 if missing, 403 if outside group scope) — same gate as detail API `/api/{id}`.
- Children additionally filtered via `filterByGroupScope(getChildReports(id), auth, users)` — actually STRICTER than the existing detail API, which returns children unfiltered. Consistent with list page rendering.
- `isAdmin` computed with identical role set (ADMIN/IT/MANAGER) as list endpoint; `currentUser` via `currentHandle` — delete-button visibility logic (`isAdmin || cr.createdBy == currentUser`) matches original. Server still enforces delete permission on POST, so this is display-only anyway.
- Fetch is same-origin GET → session cookie sent by default; no CSRF needed for GET. Delete form inside fragment uses `th:action`, so Thymeleaf injects CSRF hidden field at render time (same as before) if CSRF enabled.

## 2. Fragment markup fidelity: PASS
Line-by-line diff of removed block vs new fragment: identical markup. Only intended changes:
- `childReportsMap != null && childReportsMap.get(r.id) != null` → `childReports != null`; iteration `childReportsMap.get(r.id)` → `childReports`. Correct.
- `subtasksMap...get(r.id)` → `subtasks`. Correct.
- All `r.id` references (subtask-of-, add-row id, data-parent-id, `r.ownerConfirmed`) preserved; `r` supplied in model. All handlers are inline `onclick`, so `innerHTML` injection keeps them working; Bootstrap dropdowns use `data-bs-toggle` document delegation — works on injected DOM.

## 3. Thymeleaf syntax: PASS
- `th:fragment` on `th:block` valid; `:: subtaskRows` resolution path matches `templates/fragments/work-report-subtask-rows.html`.
- Escaped `''data-id''` inside `th:attr` onclick literal copied verbatim from working original.
- Null guards before every `th:each` present.

## 4. JS / race conditions

### M1 (Medium) — double-click during fetch opens create-modal spuriously
`toggleSubtaskTree` sets `data-loaded=true` BEFORE the awaited fetch. A second click while the fetch is in flight skips the fetch branch, finds `rows.length === 0`, and calls `openCreateSubReportModal(reportId, '')` even though the report has children. When the first call resumes it injects HTML and opens the tree behind the modal. Guard idea (do not implement now): track a `data-loading` state, or store the fetch Promise and await it on subsequent clicks.

### M2 (Medium/Low) — `showSubtaskInput` on an unloaded tree does nothing useful
`showSubtaskInput` reads `#subtask-add-row-{id}` / rows directly without triggering lazy load. Currently its only entry point is the add-row's own onclick, which exists only after the fragment loads, so no live bug today — but any future caller (e.g. a toolbar "add subtask" shortcut) will silently no-op on an unloaded container. Note only.

### L1 (Low) — error path re-toggles/opens modal
On fetch failure (`!res.ok` or network), code falls through to the toggle logic; with 0 rows it opens the create-sub-report modal — confusing after e.g. a transient 500. A `return` after the error branch would be cleaner.

### L2 (Low) — `expandSubtasksOf` after reload: correct
Both legacy DOMContentLoaded blocks removed; the surviving handler calls `toggleSubtaskTree(expandId)` after 100 ms. Page just reloaded → tree closed, `data-loaded` unset → fetch + open. Single call, correct. Theoretical only: user clicking the same toggle within that 100 ms window would cause open-then-close; negligible.

### L3 (Low) — behavior change: trees no longer auto-expand on page load
The removed DOMContentLoaded block auto-expanded every report with children. This is the intended point of the phase (DOM reduction) but is a visible UX change — badge count remains, worth mentioning in changelog/user comms.

### L4 (Low) — hardcoded `/work-reports/...` fetch URL breaks under a servlet context path. Consistent with all other fetches in this file, so pre-existing pattern, not a regression.

## 5. Perf notes (non-blocking)
- `subtasksFragment` runs `appUserRepository.findAll()` per expand (for assignee dropdown + scope map). Acceptable for click-frequency traffic; candidate for caching if user table grows.
- `deleteSubTaskItem` and child-report delete still `location.reload()`; after reload the tree is collapsed (previously auto-expanded). `expandSubtasksOf` is set for the update-modal path but NOT for `deleteSubTaskItem` — after deleting a simple subtask the user must re-expand. Minor UX regression; consider `sessionStorage.setItem('expandSubtasksOf', parentReportId)` before reload.

## Positive
- Permission model correctly reused, not reimplemented; fragment endpoint is stricter than the pre-existing JSON detail API.
- `data-loaded` cache with rollback on failure is a sensible retry design.
- Fragment documented with required model variables; markup copied verbatim (no drift).

## Critical issues
None.

## Score: 8.5/10
Deductions: M1 double-click race, L1 error-path modal, L4-adjacent UX nit on delete flow.

**Status:** DONE_WITH_CONCERNS
**Summary:** Phase 3 lazy-load is correct and secure; markup fidelity verified, compile passes. Concerns are non-blocking: double-click-during-fetch race (M1) and error-path fallthrough (L1).
**Concerns/Blockers:** M1 (spurious create-modal on rapid double click while fragment loads), L1 (fetch failure falls through to modal), delete-subtask flow loses expanded state after reload.
