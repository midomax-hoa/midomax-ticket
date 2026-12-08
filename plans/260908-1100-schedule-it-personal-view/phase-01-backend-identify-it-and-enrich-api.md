# Phase 01 — Backend: nhận diện IT đăng nhập + enrich API it-schedule

## Overview
- **Priority:** High | **Status:** completed
- Thêm model attrs để template biết viewer là IT và email của họ; bổ sung 2 mốc thời gian vào API lịch ngày.

## Context Links
- [HomeController.java:95-104](../../source/helpdesk/src/main/java/vn/midomax/helpdesk/HomeController.java#L95-L104) — handler `/schedule`
- [TicketServiceImpl.java:414-422](../../source/helpdesk/src/main/java/vn/midomax/helpdesk/TicketServiceImpl.java#L414-L422) — build ticketSummary
- [ReporterIdentity.java](../../source/helpdesk/src/main/java/vn/midomax/helpdesk/ReporterIdentity.java) — `emailOf(auth)`

## Implementation Steps

### 1. HomeController — handler `schedule()`
Sau dòng `model.addAttribute("isAdmin", isAdmin);` thêm:

```java
boolean isIt = authentication != null && authentication.getAuthorities().stream()
        .anyMatch(a -> a.getAuthority().equals("ROLE_IT"));
model.addAttribute("isIt", isIt);
// Email viewer để template auto-select dropdown; null-safe cho tài khoản local
String currentEmail = ReporterIdentity.emailOf(authentication);
model.addAttribute("currentItEmail", isIt && currentEmail != null ? currentEmail.trim().toLowerCase() : "");
```

Lưu ý: option value trong dropdown là `it.email` (đã trim từ getItWorkloadStatus). So khớp phía JS nên dùng lowercase cả 2 phía (email 365 có thể khác hoa/thường).

### 2. TicketServiceImpl — `getItScheduleForDate`
Trong block `if (matchDate)` (dòng ~414), thêm vào `ticketSummary`:

```java
ticketSummary.put("slaDeadline", t.getSlaDeadline() != null ? t.getSlaDeadline().toString() : null);
ticketSummary.put("estimatedCompletionTime", t.getEstimatedCompletionTime() != null ? t.getEstimatedCompletionTime().toString() : null);
```

(`priority` đã có sẵn — không thêm lại.)

## Todo
- [x] HomeController: thêm `isIt`, `currentItEmail`
- [x] TicketServiceImpl: thêm 2 field vào ticketSummary
- [x] `mvn -q compile` trong `source/helpdesk` pass

## Success Criteria
- GET `/api/dashboard/it-schedule?date=...` trả thêm `slaDeadline`, `estimatedCompletionTime` (nullable).
- Model `/schedule` có `isIt`, `currentItEmail`.

## Risks
- Tài khoản local (không có email) → `currentItEmail` rỗng → frontend bỏ qua auto-select, không lỗi.
