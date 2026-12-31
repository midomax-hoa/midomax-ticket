# Project Changelog

## [2026-12-31] Công Cụ Dụng Cụ: nhân bản tài sản

- Nút **Nhân bản** ở cột Thao tác (và popup thông tin tài sản) mở form thêm mới, chép danh mục, địa điểm văn phòng, loại, hãng, model, cấu hình, ngày mua, bảo hành, số lượng và thiết bị kèm theo. Mã kiểm kê lấy số gợi ý kế tiếp; serial, người nhận, bàn giao, ghi chú để trống; trạng thái "Trong kho". Chỉ tạo tài sản khi bấm lưu.

## [2026-12-31] Trang chủ người dùng: bỏ khung "Ticket của tôi"

- Bỏ khung 5 ticket gần nhất ở cuối trang chủ người dùng. Xem ticket qua ô "Ticket của tôi" trong Truy cập nhanh. Trang chủ Admin giữ nguyên "Ticket gần đây".

## [2026-12-30] Giao diện Tết Đinh Mùi 2027, tự về giao diện cũ sáng 15/03/2027

- **Lớp giao diện hẹn ngày**: bật từ 29/12/2026 tới hết 14/03/2027, không cần gỡ code hay deploy lại. Giao diện cũ giữ nguyên bên dưới; ngoài mùa Tết không trang nào tải CSS / JS / hình Tết. Tắt ngay khi cần: env `TET_THEME_ENABLED=false`. Đổi mốc: `TET_THEME_START`, `TET_THEME_RETURN`; giả lập ngày khi thử: `TET_THEME_TODAY`.
- **Có gì**: sidebar đỏ nhũ vàng, chân sidebar là dê trống đồng ngồi sau lớp mây mang tên tài khoản; trang chủ có banner và đếm ngược tới Giao thừa; các trang trong có dải chúc với đèn lồng, trên đèn chỉ dùng **sáu chữ Phúc, Lộc, Thọ, Tài, Phú, Quý** chia cho các mục menu (khai báo ở `TetStageTexts.LANTERNS`); trang đăng nhập là tờ lịch bloc; nút lì xì mở thiệp chúc rồi tới cây hái lộc, mỗi ngày một quẻ (hái rồi bấm lại vẫn ra cây, có nút xem lại quẻ), tới hết Rằm tháng Giêng (20/02/2027).
- **Cành hoa trên banner trang chủ**: đào, tuyết mai, mai vàng thay nhau, 40 giây một loài, cánh rơi đổi theo; máy đặt giảm chuyển động thì đứng yên một loài (`tet-doi-hoa-banner.js`). **Mặt trống đồng sau lưng dê** xoay chậm (45 giây một vòng) ở trang đăng nhập, banner trang chủ, chân sidebar và thiệp chúc; dê và đồ lễ đứng yên; chân sidebar là dê nửa người sừng hoa văn, bờm đỏ vàng, mẫu đơn trước ngực cho khác dê chân dung ở trang chủ và đăng nhập. **Đàn chim logo** trên mặt trống mỗi 45 giây lại mở hai cánh (đầu, thân và đuôi giữ nguyên như logo), đập vài nhịp rồi khép cánh lao đi, nối đuôi nhau bay chéo lên, nhỏ dần tới mất hẳn, rồi bay về thành logo ở đúng chỗ cũ; mỗi chuyến một cảnh: đội hình khác nhau, 3-4 con hăng hái lăn ngang, đảo cánh, lạng, vọt lên như máy bay phản lực, các con còn lại bay êm; máy đặt giảm chuyển động thì chim đậu yên (`tet-dan-chim-bay.js`, `tet-trong-dong-xoay.css`, `chim-lac-bay.html`, `trong-dong.svg`, `chim-logo-*.svg`). **Chuông thông báo** đầu trang là chuông nhũ vàng trên ô đỏ; số tin mới trên chuông hết bị giật (trước đây cả khung số co giãn liên tục, sửa trong `sidebar.html` nên giao diện thường cũng hết). Mâm lễ vật có bánh chưng và bánh tét. **Vợt pickleball Kamito** đứng cùng giày, bóng, cầu ở trang đăng nhập, banner trang chủ, dải Tết, chân menu, thiệp chúc và quẻ pickleball (`vot-pickleball.svg`).
- Bao lì xì: dê hoa văn mới ở thiệp, cây hái lộc và tờ quẻ; cây hái lộc là gốc mai bonsai trong chậu sơn son thếp vàng; gió thổi qua thì cánh mai rụng từ cây, bao lộc và đèn lồng đung đưa; pháo hoa bay lên rồi nổ; mở hộp thì hiệu ứng trang phía sau tạm dừng
- Đăng nhập: zoom to hoặc màn nhỏ vẫn là dê tràn khỏi trống; menu thiếu chỗ thì cuộn xuống thấy dê, khối tài khoản ghim đáy
- **Lời chúc theo giai đoạn**: trước Giao thừa, từ Mùng 1 đến Rằm, sau Rằm.
- **Chấm công**: lịch đánh dấu ngày nghỉ Tết 04/02 đến hết 10/02/2027. Theme chỉ hiển thị; tính công vẫn theo mục "Nghỉ lễ & làm bù", HR phải nhập 7 ngày này.
- Package `vn.midomax.helpdesk.tet`, các thư mục `tet-2027` trong `static/css`, `static/js`, `static/images`, `templates/fragments`. Hết mùa muốn dọn thì xoá các thư mục đó và những chỗ có chữ `tetTheme`. Test `TetThemeTest`, `TetThemePagesTest`, `TetThemeOffPagesTest`.

## [2026-12-30] Theo dõi công việc: trang Dự án, sprint, lịch họp và mail giao việc

- **Dự án** (`/work-reports/projects`): lưu điều lệ (mục tiêu, phạm vi, thời gian, link), thành viên và vai trò Product Owner / Scrum Master / Thành viên. Thành viên xem mọi việc của dự án, chỉ sửa việc của mình; Scrum Master sửa, giao lại việc, lập sprint, đặt lịch họp; Product Owner thêm quyền sửa điều lệ, thành viên, đổi tên, đóng dự án. Dự án **chưa lập** giữ nguyên luật xem cũ. Trang dự án là một tab của Theo dõi công việc: cùng tiêu đề, bộ đếm và hàng tab với Bảng, Danh sách… (`WorkReportPageFrame`, fragment `panelTop`).
- **Nối theo tên dự án** (`WorkProject.keyOf`, bỏ qua hoa thường), xét ở việc gốc, việc con đi theo việc cha. Tên đã có việc của người khác thì chỉ Admin lập được, để không ai tự nâng quyền. `WorkProjectAccess`, `WorkProjectNameGuard`.
- **Sprint**: mỗi dự án chạy một sprint một lúc; xếp việc từ trang dự án, popup việc hoặc Backlog; lọc Bảng / Danh sách / Timeline theo sprint, có tiến độ và biểu đồ việc còn lại. Trên biểu đồ có một câu tóm tắt ("Còn 3 việc, đang chậm hơn kế hoạch"); sprint chưa có việc thì ghi rõ vì sao chưa có biểu đồ. Thêm việc mới và chọn người làm ngay trong thẻ sprint. Đóng sprint thì chọn việc chưa xong đi đâu. Đo theo số việc gốc.
- **Lịch họp** (daily, review...): mail mời kèm tệp `.ics`, nhắc trước giờ họp bằng mail và chuông, hiện trên Lịch và bấm vào xem được chi tiết. Lịch được nhắc mỗi phút một lần (`WorkMeetingReminder*`), mỗi buổi chỉ nhắc một lần.
- **Ghi chép daily** (tab Daily của dự án): mỗi người ghi hôm qua đã làm / hôm nay sẽ làm / đang vướng gì, chỉ ghi được cho hôm nay và cho chính mình; ngày cũ chỉ xem. Báo vướng thì Product Owner và Scrum Master nhận chuông. Migration `V29` (`work_daily_notes`).
- **Biên bản cuối sprint** (trong thẻ sprint): kết quả review, điều làm tốt, điều cần cải thiện, việc cần làm ở sprint sau. Product Owner / Scrum Master ghi, kể cả sau khi đóng sprint; số liệu đã chốt không đổi. Migration `V30`.
- **Mail giao việc**: người được giao nhận mail kèm chuông; chỉ gửi tới tài khoản có trong hệ thống. Nhập Excel không gửi mail.
- **Dữ liệu**: migration `V28` (`work_projects`, `work_project_members`, `work_sprints`, `work_meetings`, `work_meeting_reminders`, cột `work_reports.sprint_id`).
- **Env tuỳ chọn**: `APP_WORK_MAIL_ENABLED` (mặc định `true`), `APP_WORK_MEETING_REMINDER_CRON` (mặc định mỗi phút, `-` để tắt).

## [2026-12-30] Công Cụ Dụng Cụ: thu hồi đổi trạng thái, thêm thiết bị kèm theo, địa chỉ biên bản

- **Lỗi (mức vừa)**: lập biên bản thu hồi chỉ tải file Word, tài sản vẫn "Đang sử dụng". Nay có trạng thái **Thu hồi**: tải biên bản xong thì tài sản đang tick đổi trạng thái, lượt sử dụng trong lịch sử được ghi ngày trả và lý do (`AssetReclaimStatusService`). Tên người giữ cuối vẫn để trên tài sản để tải lại được biên bản. Chọn tay "Thu hồi" ở form sửa cũng khép lịch sử; giao lại cho chính người cũ thì mở lượt mới.
- **Sửa kèm**: form sửa chỉ gộp máy cùng đợt có cùng trạng thái (trước đây lưu form làm máy đã thanh lý thành "Đang sử dụng"). Thu hồi theo người không tick sẵn máy "Trong kho" / "Đã thanh lý". Nhập Excel đổi người giữ hoặc ghi "Thu hồi" thì lịch sử sử dụng cũng được cập nhật.
- **Biên bản thu hồi có mục Thiết bị kèm theo** như biên bản bàn giao: tự điền thiết bị kèm theo đã lưu, thêm / bớt được, ghi chú in ở cột Ghi chú.
- **Địa chỉ trên biên bản** bàn giao, thu hồi và bản ký online lấy theo ô "Địa điểm sử dụng" của bên nhận; bỏ trống hoặc chỉ ghi tắt "HCM" thì in 183C Nguyễn Văn Đậu, Phường Bình Lợi Trung (`AssetDocAddress`). Không cần migration.
- Test: `AssetReclaimStatusTest`, `AssetReclaimDocServiceTest`.
## [2026-12-28] Bảo mật: bật chống giả mạo yêu cầu (CSRF) toàn hệ thống

- **Lỗ hổng (mức cao)**: CSRF tắt từ đầu, một trang web lạ có thể mượn phiên đăng nhập của nhân viên để gửi thao tác. Nay mọi yêu cầu ghi dữ liệu phải kèm mã; thiếu / sai mã → 403.
- **Cách gắn mã**: `js/csrf-token-attach-to-requests.js` (nạp trong `fragments/page-transition-head.html` và `login.html`) tự gắn vào fetch, `$.ajax` và mọi form POST, đọc cookie `HELPDESK-XSRF` ngay lúc gửi nên mở nhiều tab hay để trang đăng nhập qua đêm vẫn dùng được. **Trang mới có form / fetch ghi dữ liệu phải nạp script này** (test `CsrfScriptOnEveryPageTest` chặn nếu quên).
- **Link xoá GET → POST**: xoá máy chấm công, ca, ngày lễ, nhân viên. Nút bấm và câu hỏi xác nhận giữ nguyên.
- **Báo lỗi dễ hiểu**: hết phiên → trang đăng nhập; mã cũ → trang "Chưa lưu được dữ liệu"; tệp vượt dung lượng → báo giới hạn (`server.tomcat.max-swallow-size`, env `MAX_SWALLOW_SIZE` phải lớn hơn `MAX_REQUEST_SIZE`).
- `SecurityConfig`, `security/MaskedOrCookieCsrfTokenRequestHandler`, `security/CsrfRejectedHandler`. Test `CsrfProtectionTest`, `CsrfOversizedUploadTest`.

## [2026-12-28] Theo dõi công việc: hiện họ tên thay cho tài khoản mail

- Bộ lọc người, avatar, thẻ, Danh sách, Backlog, Lịch, Timeline, Dashboard, ô chọn người, gợi ý @ và nội dung chuông hiện họ tên; danh sách người xếp theo họ tên, tìm được cả tên lẫn tài khoản. Trùng họ tên thì kèm tài khoản "Lê Văn Trung (trung1)"; chưa có họ tên thì giữ tài khoản.
- Dữ liệu lưu, tham số URL và chữ chèn sau @ vẫn là tài khoản. `WorkReportPeopleNames` (template: `wrPeople.name / initial`), JS: `WrUi.nameOf / initialOf`. Cột người phụ trách ở Danh sách rộng 210px.
- Sửa kèm: khối "Theo dõi công việc" ở trang Dashboard không hiện (đọc `allowedModules` trước khi được tính).

## [2026-12-26] Mail gửi ở nền, ticket báo đúng người, vá bảo mật, tăng tốc

- **Mail**: lưu ticket không còn chờ Microsoft; bảng công gửi dần ở nền, có trạng thái từng người, không gửi trùng (`MailDispatcher`, `TimesheetMailQueueService`, bảng `timesheet_mail_status`, env tuỳ chọn `APP_MAIL_TIMESHEET_DELAY_MS`).
- **Ticket**: đổi người xử lý báo đúng người và không báo lặp; chuông ticket mới tới đúng Admin / IT (vai trò lưu dạng `ROLE_*`); tab đã đóng và ô chọn người xử lý hiển thị đúng.
- **Bảo mật (mức nghiêm trọng)**: gỡ `spring-data-rest` vì tự mở API đọc / sửa / xoá mọi bảng cho người dùng thường.
- **Hiệu năng**: giảm truy vấn user mỗi request, cache và nén tệp tĩnh, thêm chỉ mục.

## [2026-12-26] Ticket: người nhận xử lý không tự xác nhận hoàn thành, kể cả ticket do chính mình gửi

- **Lỗ hổng (mức vừa)**: từ 21/12 chỉ người gửi được xác nhận hoàn thành. Nhưng IT tạo ticket (hộ người dùng gọi điện / nhắn) thì người gửi chính là IT đó; tự nhận xử lý xong vẫn thấy nút "Xác nhận hoàn thành" và tự đóng được — thực chất vẫn là IT xác nhận thay người dùng.
- **Nay** (`TicketController.userConfirmResolve`): người XỬ LÝ ticket bấm xác nhận → 403, kể cả khi họ là người gửi. Người xử lý = đang đứng tên nhận việc (assignee) HOẶC là người đã bấm báo hoàn thành (`tickets.resolved_by`, migration `V27`). Phải xét cả người báo hoàn thành: chỉ xét assignee thì lách được bằng cách không gán / gỡ gán rồi tự xác nhận. Ticket loại này không ai xác nhận thì tự đóng sau 3 ngày (`TicketAutoCloseScheduler`).
- **Sửa kèm (mức vừa)**: IT mở lại ticket (In Progress) rồi báo xong lần nữa thì mốc tính 3 ngày tự đóng được ghi mới (`stampResolved`); trước đây giữ mốc lần đầu nên ticket có thể bị tự đóng gần như ngay, người gửi không kịp kiểm tra.
- **Giao diện** (`fragments/ticket-modals.html`): `/ticket/detail` trả thêm `viewerIsHandler`; người vừa gửi vừa xử lý thấy hộp "Đang chờ người gửi xác nhận" thay cho hai nút xác nhận / báo còn lỗi.
- Không đổi: người gửi không phải người xử lý vẫn xác nhận / báo còn lỗi như cũ; IT muốn làm tiếp thì tự chuyển trạng thái In Progress.
- Test: `TicketOnlyReporterConfirmsTest.nguoiNhanXuLyKhongTuXacNhanKeCaKhiLaNguoiGui`, `.nguoiBaoHoanThanhKhongTuXacNhanDuChuaGanHoacGoGan`.

## [2026-12-26] Rà soát toàn bộ phần thay đổi (3 lượt soát độc lập) — các điểm đã sửa

- **Ô đánh giá (mức vừa)**: ai cũng tạo được ô, nên người tạo ô có thể đổi "Tốt" thành "Kém" hoặc xoá ô đang chứa đánh giá của người khác. Nay ô đã chứa việc do người khác tạo thì chỉ Admin đổi tên / xoá (`WorkBoardColumnService.assertReviewBoxOwner`, `WorkReportRepository.countInColumnNotCreatedBy`).
- **Bộ lọc tick nhiều (mức vừa)**: Enter ở ô tìm khi chưa gõ gì đi theo link "Mọi dự án / Mọi công việc" làm mất hết ô đã tick → nay Enter = Áp dụng, có chữ thì tick dòng khớp đầu tiên (`work-report-filter-dropdown-search.js`).
- **Bảng (mức vừa)**: chọn công việc, "Mọi công việc", "Bảng tổng", link việc cha / việc con trên thẻ làm rơi bộ lọc người / ngày → nay giữ nguyên.
- **Nhập Excel**: dòng chỉ có cột Loại việc (kéo sẵn cả cột) coi là dòng trống; ô quá 255 ký tự báo lỗi theo dòng thay vì lỗi DB; ô công thức lấy giá trị đã tính; lỗi hệ thống không còn in thông báo kỹ thuật ra màn hình.
- **Nhỏ**: khung chuông và menu lọc dự án không tràn màn hình điện thoại; nhãn "chờ nhận / đánh giá" ở Danh sách không còn bị cắt; chặn bấm hai lần khi thêm cột; gõ tay "@TIN" khi thêm việc con nhanh gửi đúng tài khoản "tin"; đang gõ dở việc con mà bấm "Thêm việc con" lần nữa không mất chữ.
- **Ghi nhận, chưa sửa**: bộ lọc công việc ở Bảng liệt kê mọi việc cha (chưa giới hạn số dòng); nhập Excel đọc cả file vào bộ nhớ trước khi áp giới hạn 2000 dòng; Dashboard và trang công việc nạp toàn bộ bảng `work_reports` mỗi lần mở; `WorkReportController` 1.169 dòng.

## [2026-12-26] Theo dõi công việc: ô đánh giá trên Bảng (nhìn lại sau khi hoàn thành)

- **Ô đánh giá**: nằm liền hàng sau các cột làm việc (viền cam + nhãn "Đánh giá", không tách vùng riêng); cuối Bảng có nút "Thêm ô đánh giá" ngay dưới "Thêm cột" — tên tự đặt (Tốt, Cần xem xét...). Kéo việc **đã hoàn thành** vào ô để đánh giá; trạng thái và tiến độ không đổi. Việc chưa xong kéo vào bị trả về kèm lý do. Kéo ra cột Hoàn thành = bỏ đánh giá, kéo sang ô khác = đổi đánh giá. Đổi tên / xoá ô ở menu ⋯ như cột thường; xoá ô thì việc về cột Hoàn thành.
- **Quyền**: chỉ người tạo việc hoặc Admin được đưa việc vào / đổi / rút khỏi ô đánh giá (`/work-reports/board/move` trả 403 cho người khác; danh sách `order` gửi kèm không kéo được việc khác vào hay ra khỏi ô). Người liên quan nhận chuông khi việc được đánh giá.
- **Nhãn đánh giá** (= tên ô) hiện ở Danh sách, popup chi tiết và cột "Đánh giá" trong file Excel xuất ra.
- **Đổi tên / xoá ô đánh giá**: chỉ người tạo ô hoặc Admin hệ thống (tên ô là nhãn đánh giá của mọi việc trong ô) — khác cột thường, ROLE_IT / quản lý không tự động có quyền này.
- Việc mới hoàn thành không tự rơi vào ô đánh giá (kể cả thêm thẻ nhanh gửi kèm id ô); việc đã đánh giá bị mở lại thì mất đánh giá, hoàn thành lần nữa về cột Hoàn thành.
- Thay đổi kèm theo: mỗi lần việc đổi trạng thái, cột đã lưu của thẻ được bỏ (`WorkReport.onUpdate`) — trước đây thẻ mở lại rồi hoàn thành lại sẽ quay về đúng cột Hoàn thành tự đặt cũ, nay về cột Hoàn thành đầu tiên. Kéo thẻ trên Bảng không bị ảnh hưởng.
- Kỹ thuật: `work_board_columns.review` (migration V26), `WorkBoardColumn.review`, `WorkBoardColumnService.reviewLabels/reviewLabelOf`, `fragments/work-report-review-tag`, test `WorkBoardReviewColumnTest`.

## [2026-12-25] Chuông thông báo ở mọi trang; Dashboard công việc trong trang Dashboard

- **Chuông ở mọi trang**: trước đây chỉ trang nào tự đặt icon chuông ở thanh đầu trang mới có (Dashboard, Trang chủ, Ticket...), 16 trang còn lại (Mạng, Gia hạn, Tài sản, Chấm công, Sổ hoá đơn, Theo dõi công việc...) không có. Nay `fragments/sidebar.html` tự gắn chuông vào `.topbar` khi trang chưa có (`ensureTopbarBell`), dùng chung khung thông báo sẵn có. Trang Theo dõi công việc đặt chuông sẵn trên hàng nút Excel. Sửa kèm: số đỏ không còn đè lên tiêu đề "Thông Báo Hệ Thống" trong khung thông báo.
- **Dashboard công việc trong trang Dashboard**: cuối trang `/dashboard` có khối "Theo dõi công việc" (4 ô số liệu + 4 biểu đồ, nhúng lại `fragments/work-report-dashboard-view`). Chỉ người vào được phân hệ Theo dõi công việc mới thấy; số liệu tính trên việc họ được xem, không tính Backlog. `DashboardController`, `WorkReportTimelineAndDashboardViewBuilder.dashboardModel`.

## [2026-12-25] Theo dõi công việc: tiến độ chung của từng dự án ở Danh sách

- Mỗi nhóm dự án hiện thanh tiến độ, % và số việc xong ("1/3 việc xong"). % = trung bình tiến độ các việc cha người xem được thấy (không đổi theo bộ lọc, không tính Backlog); chỉ 100% khi mọi việc hoàn thành. `WorkReportTimelineAndDashboardViewBuilder.projectProgress`.

## [2026-12-25] Theo dõi công việc: bảng riêng của từng công việc (việc cha + việc con)

- Tab Bảng dùng một bộ lọc **Mọi công việc** dạng tick (thay cho lọc dự án, tìm được theo cả tên dự án). Tick từ 2 việc → chỉ hiện các việc cha đó. Tick 1 việc (hoặc bấm số việc con "2/5" trên thẻ) → `?view=board&task=id`, bảng chỉ còn việc cha đó và từng việc con, mỗi việc một thẻ, kéo-thả đổi trạng thái như bảng tổng, dùng chung các cột.
- Kéo xong thẻ việc cha và tiến độ tự cập nhật tại chỗ; "Thêm việc con" ngay trong cột (tên, @người, tiến độ). Người chỉ được giao việc con vẫn không thấy các việc con khác.
- `WorkReportTaskBoard`, `WorkReportBoardAndCalendarViewBuilder.buildTaskBoard`. Test `WorkReportTaskBoardTest`.

## [2026-12-24] Theo dõi công việc: file mẫu nhập Excel có Loại việc và ghi rõ trường bắt buộc

- Cột đầu **Loại việc** chọn Việc cha / Việc con; cột **Thuộc việc cha** chọn từ danh sách việc cha đã điền trong file (sheet ẩn `DS viec cha`). Việc con để trống Dự án thì lấy theo việc cha.
- Tiêu đề ghi (BẮT BUỘC) / (không bắt buộc) và khác màu, bấm vào ô hiện chú thích, ô bắt buộc còn thiếu tô hồng; sheet hướng dẫn thành bảng từng cột. File mẫu cũ vẫn nhập được.

## [2026-12-23] Theo dõi công việc: nhận việc / từ chối kèm lý do

- Giao hoặc chuyển việc cho người khác: việc ở trạng thái "Chờ nhận", người được giao bấm **Nhận việc** hoặc **Từ chối** (bắt buộc ghi lý do) trong popup chi tiết. Tự giao cho mình, việc cũ và việc nhập Excel không cần nhận.
- Người giao và người tạo được báo chuông; việc bị từ chối hiện nhãn đỏ + nút **Giao lại**, lý do lưu cả vào bình luận, không còn tính vào "việc đang giao cho bạn" của người từ chối.
- Migration `V25`; `WorkReportAcceptanceController`, `work-report-task-accept-or-decline.js`. Test `WorkReportAcceptanceTest`.

## [2026-12-23] Theo dõi công việc: sửa lỗi người được giao tự dời hạn chót

- Lỗi (nghiêm trọng vừa): người được giao / người theo dõi đổi được hạn do người giao đặt, tránh được chấm quá hạn.
- Nay việc đã có hạn thì chỉ người tạo việc hoặc Admin được đổi (`WorkReport.deadlineLockedFor`), chặn ở server cho `/update-inline` và `/update`; giao diện khoá theo ở popup, Danh sách, form cập nhật, kéo thả Lịch. Việc chưa có hạn vẫn đặt được, trừ khi hạn mới của việc cha đè lên hạn đã khoá của việc con. Test `WorkReportDeadlineLockTest`.

## [2026-12-23] Theo dõi công việc: thêm việc con nhanh trong popup chi tiết

- Nút "Thêm việc con" dưới nhật ký mở ô nhập ngay tại chỗ (tên, @người phụ trách, tiến độ; Enter để thêm liên tiếp) thay vì form đầy đủ. Để trống người thì giao cho người phụ trách việc cha; hạn theo việc cha. Nút ở cột Thao tác cũng mở ô này; ở Danh sách, bấm "Thêm việc con" mở thẳng dòng nhập tại chỗ. Không còn form popup thêm việc con.
- Nhãn "IT phụ trách" đổi thành "Người phụ trách" (popup, Danh sách, Dashboard, form) vì phân hệ dùng chung toàn công ty.
- `/work-reports/api/create-subtask` báo chuông cho người được giao như form đầy đủ. Test `WorkReportQuickSubtaskTest`.

## [2026-12-23] Theo dõi công việc: lọc nhiều dự án cùng lúc

- Trước: bộ lọc dự án chỉ chọn được 1. Nay tick nhiều dự án rồi bấm **Áp dụng**; giữ nguyên khi đổi tab, lọc người / ngày, chuyển trang, xuất Excel. URL lặp `?project=A&project=B` (`WorkReportProjectFilter`, tên có dấu phẩy vẫn đúng).
- Đang lọc nhiều dự án mà thêm thẻ nhanh / ghi Backlog: có ô chọn việc mới thuộc dự án nào. Test `WorkReportMultiProjectFilterTest`.

## [2026-12-23] Theo dõi công việc: bấm "việc đang giao cho bạn" ra danh sách, chọn việc nào tới đúng việc đó

- Trước: dòng "N việc đang giao cho… · N việc chờ bạn chốt" chỉ là chữ; chuông giao việc / theo dõi / đổi trạng thái / bình luận bấm vào chỉ về trang chung.
- Nay: bấm từng số xổ khung danh sách kiểu chuông (`WorkReportPersonalTaskList`, gồm cả việc con, quá hạn lên đầu, chung luật với bộ đếm). Bấm một việc → `GET /work-reports/open/{id}` chuyển tới đúng trang của Danh sách (việc Backlog về tab Backlog), mở nhóm dự án + việc con, tô sáng dòng và mở chi tiết (`work-report-open-task-from-link.js`). Hai con số là nút bo tròn, có việc thì tô đỏ, 0 việc thì xám.
- Chuông mới của phân hệ dùng cùng link; chuông cũ đã lưu vẫn về trang chung. Việc đã xoá / không còn quyền xem thì báo rõ, không lộ nội dung. Test `WorkReportOpenTaskFromListTest` (5).

## [2026-12-22] Chuông thông báo: Admin/IT đúng nhóm thấy ticket mới

- Trước: chuông "Ticket mới" chỉ lưu cho người nhận `admin` và `it01@midomax.vn` → Admin/Manager/IT đăng nhập 365 không bao giờ thấy ticket mới; ticket chưa ai nhận mà người gửi báo "còn lỗi" thì không ai được báo.
- Nay: `TicketStaffBellRecipients` chọn mọi ADMIN/MANAGER + IT có nhóm trùng danh mục ticket (đúng phạm vi xem ticket), bỏ người gửi và người được giao; dùng cho chuông ticket mới và phản hồi còn lỗi khi chưa có người nhận. Tiêu đề chuông ticket mới hiện họ tên người gửi.
- `NotificationController`: tài khoản 365 tra AppUser theo email (trước tra theo tên hiển thị nên thiếu khóa họ tên). Icon riêng cho chuông "đã đóng" / "còn lỗi". Test `TicketStaffBellRecipientsTest`.

## [2026-12-22] Ticket: chỉ gửi mail khi cần xử lý, gom 1 luồng Outlook

- Trước: người gửi nhận 4 mail/ticket (tiếp nhận, đang xử lý, xử lý xong, đã đóng), IT nhận thêm mail đóng; mỗi mail một tiêu đề khác nhau → không gom luồng, giống spam.
- Nay (`EmailService.sendTicketNotification`): mail chỉ gửi khi người nhận cần làm gì — IT được giao việc (tạo kèm giao / giao lại), người gửi cần xác nhận (RESOLVED), IT nhận phản hồi còn lỗi (REOPENED). Tạo ticket, đang xử lý, đã đóng (kể cả tự đóng sau 3 ngày) chỉ báo chuông trong app. Người gửi còn 1 mail/ticket.
- Mọi mail dùng chung tiêu đề `[MIDOMAX IT] Ticket #id: tiêu đề` (`EmailService.mailSubject`) để Outlook gom một cuộc hội thoại; bước cụ thể nằm ở tiêu đề lớn trong thân mail. Test `TicketEmailOnlyWhenActionNeededTest` (5).

## [2026-12-21] Ticket: lý do đóng hiện họ tên người gửi thay email

- Trước: "Người dùng (tinnt@midomax.vn) xác nhận đã xử lý xong (hết lỗi)".
- Nay: xác nhận mới và ghi chú "còn lỗi" lưu họ tên (`TicketController.reporterNameOf`, lùi về email nếu chưa có họ tên); ticket cũ đã lưu email được thay bằng họ tên lúc hiển thị (`Ticket.getCloseReasonDisplay`, JSON `closeReasonDisplay`). Test `TicketOnlyReporterConfirmsTest.lyDoDongGhiHoTenNguoiGuiKhongPhaiEmail`.

## [2026-12-21] Ticket: chỉ người gửi xác nhận hoàn thành, IT không xác nhận thay

- Trước: khối "Xác nhận hoàn thành / Phản hồi còn lỗi" hiện cho mọi người mở ticket RESOLVED, API cho cả IT phụ trách / Admin gọi; IT còn chọn được "Closed" ở form sửa → đóng thay người gửi.
- Nay (`TicketController`): `/ticket/user-confirm-resolve` và `/ticket/user-report-issue` chỉ người gửi (403 với người khác), xác nhận chỉ khi ticket RESOLVED; `/ticket/update` và `/ticket/update-inline` chặn chuyển sang CLOSED (403) — CLOSED chỉ đến từ người gửi xác nhận hoặc tự đóng sau 3 ngày (`TicketAutoCloseScheduler`, giữ nguyên).
- Hộp chi tiết: khối xác nhận chỉ hiện cho người gửi (`viewerIsReporter` trong JSON); IT/Admin thấy "Đang chờ người gửi xác nhận… tự đóng khoảng HH:mm dd/MM/yyyy" (`Ticket.getAutoCloseAtStr`); lựa chọn Closed bị khoá với ticket chưa đóng. Test `TicketOnlyReporterConfirmsTest` (4).

## [2026-12-21] Chi tiết ticket hiện người gửi

- Hộp "Chi tiết Ticket" trước không có thông tin người gửi. Nay có khối **Người gửi**: avatar, họ tên (tra từ tài khoản), phòng ban · email, "Gửi lúc HH:mm dd/MM/yyyy".
- `GET /ticket/detail/{id}` điền `reporterDisplayName` (trước chỉ trang danh sách điền); `Ticket.getCreatedAtStr()` mới. Test `TicketDetailReporterInfoTest`.

## [2026-12-21] Quản lý User: lưu phân quyền không còn bỏ bộ lọc

- Trước: trang chỉ nhớ số trang; lưu phân quyền (AJAX) xong `location.reload()` → bộ lọc phòng ban / vai trò / nguồn / từ khoá trống, danh sách nhảy về đầu.
- Nay (`user-management.html`): bộ lọc lưu trong sessionStorage (`userMgmtFilters`) và khôi phục khi tải lại (giá trị chọn không còn tồn tại thì bỏ qua); mọi chỗ lưu dùng `reloadKeepView()` giữ cả vị trí cuộn.

## [2026-12-21] Lưu xong không còn nhảy về đầu / mất bộ lọc

- Trang tài sản: sửa tài sản xong trước nhảy về danh sách "Tất cả" (mất danh mục, tìm kiếm, trang đang xem). Nay form gửi kèm `returnQuery` → quay về đúng bộ lọc + trang (`AssetListReturnUrl.of`). Thêm mới vẫn nhảy tới trang chứa tài sản mới.
- Các thao tác khác trên trang tài sản (kiểm kê, xoá, bàn giao, thu hồi, biên bản, nhập Excel...) quay về đúng trang đang xem theo Referer cùng trang `/assets` (`AssetListReturnUrl.back`). Chỉ giữ `categoryId/status/keyword/page`, bỏ tham số lạ, Referer trang khác bị bỏ qua.
- Mọi trang có sidebar: bấm Lưu form xong, trang tải lại đúng địa chỉ cũ trong 1 phút thì cuộn về vị trí cũ (`static/js/page-scroll-keep-after-form-save.js`). Test `AssetListReturnUrlTest`.

## [2026-12-21] Bỏ gợi ý "VD: ..." trong các form

- Bỏ 54 gợi ý mờ "VD: ..." / "Ví dụ: ..." (placeholder) trong các form: tài sản & biên bản bàn giao, nhân sự, chấm công, chi phí, ngân sách, gia hạn, license 365, user, theo dõi công việc. Ô nhập để trống; gợi ý dạng "Tìm ..." của ô tìm kiếm giữ nguyên.

## [2026-12-21] Theo dõi công việc: nhập công việc / dự án cũ bằng Excel theo mẫu

- Nút **Nhập Excel** ở đầu trang → hộp gồm hướng dẫn, **Tải file mẫu** (`GET /work-reports/import-template`), chọn file `.xlsx` (≤ 5 MB) → `POST /work-reports/import`.
- File mẫu (`WorkReportImportTemplate`): sheet "Nhap cong viec" 12 cột cố định (Dự án*, Tên công việc*, Việc cha, Người phụ trách, Người theo dõi, Trạng thái, Tiến độ %, Ngày bắt đầu, Hạn, Ngày hoàn thành, Ưu tiên, Ghi chú), có danh sách chọn Trạng thái / Ưu tiên; sheet "Huong dan" ghi luật + ví dụ.
- Đọc file (`WorkReportImportParser`): sai mẫu (sheet/tiêu đề) thì từ chối; kiểm tra bắt buộc, trạng thái, % 0–100, ngày dd/MM/yyyy hoặc ngày Excel, hạn không trước ngày bắt đầu, ưu tiên. Tối đa 2000 dòng.
- Lưu (`WorkReportImportService`): **tất cả hoặc không** — tài khoản phụ trách/theo dõi phải có trong hệ thống, việc con phải trỏ đúng việc cha (cùng dự án) trong file, "Để sau" chỉ cho việc cha; lỗi báo theo số dòng Excel, không lưu dòng nào. Người nhập là người tạo; trống phụ trách = chính mình; Hoàn thành = 100% và giữ ngày hoàn thành thật (chấm đúng/trễ hạn); tiến độ việc cha tự tính theo việc con như hiện tại.
- Trang Theo dõi công việc nay hiện thông báo kết quả (thành công / lỗi) — trước đây thông báo sau khi tạo việc không hiện (`fragments/work-report-import-modal-and-result.html`).
- Đầu trang: Xuất Excel + Nhập Excel cùng một hàng, nút Thêm công việc ở hàng dưới. Test `WorkReportImportTest` (4).

## [2026-12-21] Danh mục tài sản gom về một hàng

- Trang tài sản: 15 chip danh mục trước xuống 3 hàng → nay **một hàng cuộn ngang**, chip nhỏ hơn; nút ‹ › chỉ hiện khi còn danh mục bị che, mép bị che mờ dần, lăn chuột dọc = cuộn ngang, chip đang chọn tự cuộn vào giữa. Mobile vẫn vuốt.
- File mới: `static/css/asset-category-strip-one-row-scroll.css`, `static/js/asset-category-strip-one-row-scroll.js`.

## [2026-12-21] Hết chớp nội dung khi chuyển trang / chuyển tab

- Trước: trang cũ mờ đi và trang mới hiện lên cùng lúc → giữa chừng cả hai nửa trong suốt, thẻ trắng tối xuống màu nền rồi sáng lại = chớp (cả khi đổi phân hệ lẫn đổi tab trong cùng mục).
- Nay (`fragments/sidebar.html`): trang cũ đứng yên, trang mới hiện dần đè lên 0,18s → màu chỉ đổi một chiều, không tối xuống.

## [2026-12-21] Đổi tên phân hệ "Báo cáo công việc" → "Theo dõi công việc"

- Chỉ đổi chữ hiển thị: sidebar, tiêu đề trang, đầu trang/khung bảng, ô trên trang chủ admin, tên phân hệ trong phân quyền (`AppModule.REPORTS`), sheet + tiêu đề file Excel xuất, nút ghim, modal tạo nhiệm vụ, thông báo lỗi.
- URL `/work-reports`, mã phân hệ `REPORTS`, bảng DB, quyền truy cập giữ nguyên.

## [2026-12-21] Sidebar hết chớp khi chuyển phân hệ

- Nguyên nhân: lúc trang mới hiện (pagereveal), font Be Vietnam Pro và Font Awesome chưa nạp xong → sidebar mới vẽ chữ font dự phòng, icon trống rồi mới đổi → chớp.
- `fragments/sidebar.html`: view transition giữ ảnh sidebar cũ (đã đủ font) 0,32s, sidebar thật của trang mới hiện ở cuối (chỉ khác mục đang chọn). Desktop; mobile và `prefers-reduced-motion` giữ nguyên.

## [2026-12-21] Chi tiết công việc hiện họ tên thay vì tài khoản

- Modal chi tiết công việc trước hiện tài khoản đăng nhập ("dev02"), người theo dõi chỉ là chữ cái → không biết là ai.
- `GET /work-reports/detail/{id}` trả thêm `names` (tài khoản → họ tên từ AppUser) **chỉ cho người có trong việc**: người tạo, phụ trách, theo dõi, phụ trách việc con/checklist, người bình luận (`WorkReportPeopleNames`), không lộ cả danh bạ.
- JS `WrUi.nameOf/initialOf`: IT phụ trách, "Tạo bởi", banner chờ chốt, người bình luận hiện họ tên; người theo dõi thành chip avatar + họ tên; chữ avatar lấy theo tên gọi (Nguyễn Văn **B**ảo → B). Chưa có họ tên thì giữ tài khoản.
- Không đổi dữ liệu đã lưu (lọc "việc của tôi" vẫn so khớp theo tài khoản). Test `WorkReportDetailPeopleNamesTest`.

## [2026-12-21] Báo cáo công việc: mặc định "Tất cả ngày" + ghim chế độ xem

- Bộ lọc ngày mặc định đổi từ "7 ngày qua" sang **Tất cả ngày** (`WorkReportController`, `dateFilter` mặc định `ALL`).
- Nút **"Ghim chế độ này"** cuối thanh tab: ghim Bảng / Backlog / Danh sách / Lịch / Timeline / Dashboard làm mặc định khi mở phân hệ; tab đã ghim có dấu ghim đỏ, bấm lại để bỏ ghim.
- Lưu ở cookie `wrPinnedView` (path `/work-reports`, 1 năm, mỗi trình duyệt nhớ riêng, không đổi DB). Server đọc cookie khi URL không có `?view=` (`WorkReportPinnedView`, chỉ nhận đúng 6 tên chế độ) nên mở thẳng đúng chế độ, không nhảy trang; `?view=` trên link vẫn ưu tiên.
- JS `work-report-pin-default-view.js`, test `WorkReportPinnedViewAndDefaultFilterTest`.

## [2026-12-21] Chuyển phân hệ mượt, hết chớp/nhảy trang

- **Nguyên nhân:** `kamito-theme.css` (kèm `@import` font Google) nạp ở CUỐI sidebar → mỗi lần đổi trang, trình duyệt vẽ sidebar trắng + font cũ trước rồi mới đổi màu/font; menu sidebar bị cuộn về đầu.
- Nạp sớm theme + font ngay đầu `fragments/sidebar.html` (link cũ ở cuối giữ nguyên để đúng thứ tự đè CSS, trình duyệt chỉ tải 1 lần).
- Cross-document **View Transitions**: fragment mới `fragments/page-transition-head.html` chèn vào `<head>` 30 trang (`@view-transition` + `rel="expect" #sidebar`), sidebar đứng yên, nội dung mờ chéo ~0,2s. Trình duyệt cũ bỏ qua, mobile không áp cho sidebar ngăn kéo, tôn trọng "giảm chuyển động".
- `js/sidebar-scroll-keep-on-navigation.js`: giữ vị trí cuộn menu khi đổi trang.
- Speculation rules: rê chuột vào mục menu ~200ms là tải trước HTML trang đích (chỉ prefetch, không chạy JS; bỏ qua logout và mục mở modal).
- Không đổi env, không đổi backend.

## [2026-12-21] Thiết bị kèm theo: có mã = tài sản riêng, trống mã = kèm theo máy chính

- Form tài sản, dòng "Thêm sản phẩm bàn giao cùng đợt": **có mã kiểm kê** → lưu thành tài sản riêng (in kèm mã như cũ); **dòng mới để trống mã** → thiết bị kèm theo của máy chính (chuột, bàn phím, sạc...), KHÔNG tạo dòng trong danh sách.
- Lưu ở cột mới `assets.accessories_json` (migration **V24**), helper `AssetAccessories`. Mở lại form Sửa hiện lại các dòng trống mã; xoá dòng rồi Lưu là bỏ thiết bị kèm theo.
- Lập biên bản bàn giao: mục "Phụ kiện kèm theo" tự điền thiết bị kèm theo của các máy đang chọn (tình trạng lấy theo máy chính), sửa/xoá được cho riêng biên bản đó.
- Dòng không mã đã lưu thành tài sản từ trước (có id) vẫn giữ là tài sản, không tự chuyển đổi.

## [2026-12-21] Sửa lỗi thêm sản phẩm không lưu & phụ kiện biên bản sinh mã

- **Thêm sản phẩm khi sửa tài sản không lưu**: `@RequestParam List<String>` biến MỘT ô trống (dòng chuột/bàn phím không mã) thành danh sách rỗng nên dòng bị bỏ qua; ô có dấu phẩy ("Chuột, bàn phím") còn bị tách làm hai làm lệch dòng. Nay đọc thẳng `request.getParameterValues` qua `AssetFormRows` (form tài sản + phụ kiện biên bản).
- **Phụ kiện trong biên bản bàn giao**: trước bấm "Lưu sản phẩm" / cờ `saveAccessories` thì mỗi phụ kiện bị cấp mã kiểm kê mới và tạo thành một dòng tài sản. Nay phụ kiện CHỈ in vào biên bản: không mã, không tạo tài sản. Bỏ nút "Lưu sản phẩm" và endpoint `/assets/handover/save-accessories`. Thiết bị cần theo dõi thì thêm ở form tài sản (mã kiểm kê để trống được).
- Test: `AssetExtraRowsAndAccessoriesTest`.

## [2026-12-19] Form tài sản: tách rõ Bên giao / Bên nhận

- Form Thêm/Sửa tài sản trước có hai khối giống hệt nhau ("Giao cho" và "Người giao (Bên A)") dễ nhầm. Nay là hai khung cạnh nhau, khác màu: **Bên giao (Bên A)** — IT / đại diện công ty (xanh navy, kèm thời gian bàn giao) và **Bên nhận (Bên B)** — người sử dụng tài sản (xanh lá). Nhãn từng ô ghi rõ "người giao" / "người nhận"; cách gọi A giao – B nhận khớp biên bản bàn giao. Mobile xếp dọc.
- Cột bảng "Giao cho" đổi thành "Bên nhận". Không đổi dữ liệu / tên trường gửi lên server.

## [2026-12-18] Nhập Excel công cụ dụng cụ khớp sổ "QUẢN LÝ TÀI SẢN HCM" (chỉnh hệ thống, chưa nhập dữ liệu)

- **Sửa lỗi nghiêm trọng**: cột "Tình trạng TS khi kiểm kê" trước bị hiểu là Trạng thái, nên nhập sổ sẽ ghi đè trạng thái mọi máy thành "sử dụng bình thường". Nay map đúng vào Tình trạng kiểm kê; thêm "Ngày kiểm kê gần nhất", "Người kiểm kê".
- Trạng thái chỉ đổi khi file có ghi; ô trống giữ trạng thái hiện tại (máy mới mặc định "Đang sử dụng").
- Tiêu đề 2 tầng ("Giao cho" → "Họ và tên | Bộ phận/vị trí | Địa điểm") được đọc đủ; trước người được giao / bộ phận ra rỗng.
- Bỏ dòng tiêu đề nhóm ("VP 188 TRẦN QUANG KHẢI", "KHO HCM", "Column1"...) không còn bị tạo thành tài sản rác.
- Chuẩn hoá mã lệch (`MDM--00527`, `MDM - 00203` → `MDM-00527`, `MDM-00203`); tài sản lỡ lưu mã lệch được khớp và sửa lại mã, không sinh bản trùng.
- Sheet phụ (vd. "DS THEO DÕI MÁY TÍNH 2026", cột "MÃ TS", "TÊN NHÂN VIÊN", "NHÀ SẢN XUẤT"...) bổ sung Nhà sản xuất / Model còn trống cho đúng mã.
- Nhận thêm cột "Tên tài sản" / "Tên thiết bị" nếu file có.
- Thông báo nhập liệt kê mã bị trùng trong file (sổ hiện có MDM-00236, MDM-00497 mỗi mã 2 dòng).
- Bảng: dòng phụ Loại/Model = "Hãng · Model", thiếu Model thì "Hãng · Thông tin chi tiết". Form: ô Thông tin chi tiết ghi rõ là tên thiết bị / cấu hình.
- Code: quy tắc cột tách ra `AssetImportRules`, ghi dữ liệu tách ra `AssetExcelImportService`; test `AssetImportNameColumnTest`, `AssetExcelImportServiceTest`.

## [2026-12-18] Phân trang gọn: không in hết toàn bộ số trang

- Trang Công cụ dụng cụ (`asset-management.html`) và Sổ hóa đơn (`invoice-ledger.html`) trước in đủ mọi số trang (vd. 110 trang tràn ngang). Nay chỉ hiện trang đầu, trang cuối, ±2 quanh trang hiện tại; khoảng lược thay bằng "…" (vd. `‹ 1 … 4 5 [6] 7 8 … 110 ›`).
- Quản lý Ticket (`ticket-management.html`) bổ sung trang đầu / trang cuối và "…" (trước chỉ hiện ±2, không nhảy về đầu/cuối được).
- Các trang phân trang bằng JS (Sổ hóa đơn phía client, Phân quyền GPS) đã gọn sẵn, không đổi.

## [2026-12-18] Bảng Công cụ dụng cụ: cột Loại/Model & độ rộng cột

- Cột Loại / Model: dòng phụ ghép "hãng · model" đúng (không còn dấu "·" trơ trọi khi thiếu hãng/model); không có hãng/model thì hiện Thông tin chi tiết (tên/cấu hình máy), tối đa 2 dòng, rê chuột xem đủ.
- Desktop: cột Giao cho rộng tối thiểu 200px, Danh mục 150px, Loại/Model 170–260px, mã kiểm kê không xuống dòng → tên người không rớt từng chữ.

## [2026-12-16] Phân quyền việc cha & duyệt đơn nghỉ (theo quyết định của chủ dự án)

### Changes
- Báo cáo công việc: người chỉ làm việc con được XEM + BÌNH LUẬN việc cha, không sửa (trạng thái, tag, checklist, thêm việc con, kéo thẻ). Modal chi tiết hiện thông báo "chỉ xem và bình luận" và khoá các nút sửa; nút Xoá chỉ hiện cho người tạo (khớp quyền server).
- Duyệt đơn nghỉ: trưởng phòng chỉ xem / tải phiếu / duyệt / từ chối đơn của phòng mình (nhân sự vẫn xem tất cả); danh sách 30 đơn gần nhất và bảng tổng kết tháng của trưởng phòng chỉ còn phòng mình; không ai tự duyệt đơn của chính mình (so cả mã chấm công lẫn máy chấm).
- Giữ nguyên: ngày lễ trùng ngày nghỉ theo ca vẫn cộng 1 công.
- Test mới: `LeaveRequestApprovalScopeTest`; thêm ca việc cha chỉ-xem vào `WorkReportParentAccessTest`.

## [2026-12-16] Công cụ dụng cụ: xem biên bản bàn giao / thu hồi theo từng máy

- Bỏ trang riêng `/assets/handover-records` (và nút trên thanh đầu trang). Ô "Giao cho" giữ nguyên như cũ, chỉ thêm link "Xem BBBG / thu hồi" dưới tên người.
- Bấm link mở popup chỉ xem: các biên bản giao nhận / thu hồi của máy đó, tab lọc Tất cả / Bàn giao / Thu hồi, trạng thái ký (Chờ ký / Đã ký / Hoàn tất / Biên bản tải lên), nút File, Xem, PDF đã ký. Một yêu cầu ký (bản gốc + PDF ký) chỉ hiện một dòng.
- API JSON `GET /assets/handover-records/asset/{assetId}` (module ASSETS).
- Bấm vào **mã kiểm kê** hoặc **tên người được giao** mở popup thông tin tài sản kèm đủ nút thao tác (Xem BBBG, Sửa, Lịch sử, Kiểm kê, Ảnh biên bản, Lập BB bàn giao / thu hồi, Xóa), khỏi kéo bảng sang cột cuối. Nút trong popup bấm hộ nút gốc của hàng nên hành vi không đổi (`static/js/asset-row-quick-actions.js`).
- File: `AssetHandoverRecordController`, `AssetHandoverRecordService`, `static/js/asset-handover-of-asset.js`, `static/css/asset-handover-of-asset.css`, test `AssetHandoverRecordPageTest`.

## [2026-12-16] Rà soát lỗi & bảo mật toàn hệ thống — đợt sửa 1

### Security (Critical/High)
- Đăng nhập form: bỏ mật khẩu mặc định "123" cho tài khoản chưa có mật khẩu (mọi tài khoản 365) và bỏ tài khoản ngầm admin/user. Tài khoản 365 chỉ đăng nhập bằng nút Microsoft.
- Chặn chèn script (XSS): escape tên danh mục / tiêu đề ticket ở Dashboard (biểu đồ danh mục, lịch IT), chuông thông báo (tiêu đề, nội dung, link chỉ cho đường dẫn nội bộ), lịch IT trong modal tạo ticket.
- File upload: chỉ ảnh thường + PDF được mở trực tiếp; HTML/SVG/loại khác buộc tải về, luôn kèm `X-Content-Type-Options: nosniff`.
- Kiểm tra phân hệ dùng đường dẫn đã giải mã → `/%61ssets` không lách được quyền Công cụ dụng cụ / Chi phí / Nhân sự.
- Báo cáo công việc: `/create` và `/api/quick-create` kiểm quyền với báo cáo cha — không tạo được việc con dưới báo cáo của người khác để "chui" vào xem/sửa.

### Fixes
- Cập nhật tên từ 365: khớp cả UPN; phần trước @ trùng nhiều người thì không đoán (trước đây có thể gán tên người khác); email có trên 365 nhưng tên trống thì giữ nguyên; đọc hết các trang Graph (>999 user); gọi Graph có timeout và ngoài transaction.
- Ticket mở lại (người dùng báo còn lỗi) xoá mốc "đã xong" cũ → không còn bị tự đóng ngay sau khi IT xử lý lại.
- Hóa đơn: trạng thái "chuyển khoản" không còn bị hiểu nhầm là "đã hủy"; gắn hạng mục ngân sách thì gắn luôn quỹ của hạng mục → tổng quỹ khớp tổng hạng mục.
- Ô gợi ý tìm kiếm: kết quả về muộn sau khi rời ô không tự bật khung gợi ý lên nữa.
- Test mới: `SecurityHardeningTest`, `WorkReportParentAccessTest`, thêm ca trùng prefix/UPN cho `M365NameSyncServiceTest`.

## [2026-12-16] Giao diện mobile: thu nhỏ phần trang trí, phóng to phần cần bấm

### Changes
- File mới `kamito-mobile-density.css` (chỉ áp dụng màn ≤ 767px), nạp sau `kamito-theme.css` ở sidebar.
- Thu gọn: tiêu đề trang 19px, ẩn dòng mô tả dài dưới tiêu đề, ô số liệu gọn (số 26px), hero trang chủ gọn (điểm 30px), đầu bảng Báo cáo công việc bớt avatar.
- Phóng to: ô nhập/chọn cao 44px, chữ 16px (iOS không tự zoom); ô tìm kiếm full ngang (báo cáo, ticket, user); bộ lọc báo cáo chia 2 cột; tab cuộn ngang không cắt chữ; bảng chữ 14px; nút phân trang 40px; cột Kanban gần full màn, vuốt dừng đúng cột.
- Kiểm tra Playwright ở 390px và 375px: không trang nào tràn ngang.
- Bảng Kanban toàn màn hình trên mobile: bỏ lề phải 40px, nút phóng to xuống dải sàn → cột không bị cắt, không che menu cột.
- Lịch hẹn ở Dashboard: đổi lưới ngày từ flex-wrap sang CSS grid 7 cột → các ngày cuối tháng không còn lệch cột (cả desktop và mobile).

## [2026-12-15] Quản lý user: cập nhật họ tên từ Microsoft 365

### Changes
- Logo MIDOMAX ở sidebar có không khí Giáng sinh (`sidebar-christmas-logo-decor.css`):
  - Mũ Noel đội lên chữ "M", đung đưa nhẹ; tuyết trắng rơi quanh logo.
  - Chỉ hiện trong tháng 12 (tự tắt khi hết mùa). Logo Kamito giữ nguyên.
  - Sidebar thu gọn hoặc người dùng tắt chuyển động thì không rơi tuyết.
- Nút "Cập nhật tên từ 365" ở Quản lý user (chỉ Admin, bấm tay): lấy danh sách user trên Microsoft 365 và đổi họ tên các tài khoản 365 trong app cho khớp (`M365NameSyncService`, `POST /api/admin/users/sync-365-names`).
- Chỉ đổi họ tên. Phòng ban, vai trò, quyền do Admin tự chỉnh trong app nên giữ nguyên; user local bỏ qua.
- Báo lại danh sách người đã đổi tên và các email không còn trên 365 (không xoá ai). Không lấy được danh sách từ 365 thì dừng, không đổi gì.

## [2026-12-09] Báo cáo công việc: chỉ người tạo / được giao / được tag mới thấy

### Changes
- Quyền xem báo cáo công việc áp chung cho mọi vai trò, kể cả Admin / Manager / IT (bỏ "Admin, Manager thấy tất cả" và "IT thấy việc của người cùng nhóm chuyên môn"). Luật nằm ở `WorkReportVisibility`:
  - Thấy báo cáo mình tạo, được giao hoặc được tag (watchers), kèm toàn bộ việc con của báo cáo đó.
  - Chỉ được giao / tag một việc con thì thấy thêm việc cha để cây không gãy, không thấy các việc con khác cùng cha.
- Vào Báo cáo công việc (menu, chuông, sau khi lưu) mở chế độ Bảng trước thay vì Danh sách.
- Dropdown lọc "Mọi người" / "Mọi dự án" có ô tìm ở đầu menu (`work-report-filter-dropdown-search.js`):
  - Mở menu là con trỏ vào ô tìm ngay.
  - Lọc không phân biệt hoa thường và dấu; Enter chọn dòng khớp đầu tiên, ↓ xuống danh sách.
- Áp đồng bộ cho danh sách, Bảng / Lịch / Timeline / Dashboard, Backlog, gợi ý tìm kiếm, chi tiết, xuất Excel và mọi API nhận ID báo cáo.

### Fixes
- Trưởng phòng / người được tag không mở được Báo cáo công việc: phân hệ chỉ cấp theo phòng ban hoặc cấp riêng, nên họ bấm chuông hay link thì bị đưa về trang chủ. Giờ trưởng phòng và người đã được tạo / giao / tag vào ít nhất 1 báo cáo luôn vào được phân hệ. Dữ liệu bên trong vẫn chỉ gồm việc mình liên quan.
- Tạo báo cáo mà không chọn người làm: nay giao cho chính người tạo. Trước đây hệ thống mặc định giao cho "tin", nên người này thấy cả báo cáo người khác tạo.
- Tài khoản Microsoft 365 (tên đăng nhập là tên hiển thị) trước đây không khớp được handle trong báo cáo khi lọc quyền xem. Nay lấy handle từ email như các phần khác.

## [2026-12-08] Tìm kiếm server-side: gợi ý tối đa 10 kết quả

### Changes
- Ô tìm kiếm dùng chung (`server-typeahead-suggestions.js/.css`, nạp từ sidebar): gõ → server trả tối đa 10 gợi ý (`{items, more}`), không phân biệt hoa thường và dấu tiếng Việt, chọn bằng ↑↓/Enter/chuột, Esc đóng; Enter khi chưa chọn vẫn tìm đầy đủ như cũ. `SearchSuggestionResponse` là dạng trả về chung (giới hạn 10, cắt từ khoá 100 ký tự).
- Endpoint gợi ý mới (theo đúng phạm vi xem của trang gốc):
  - Báo cáo công việc, tag @người (Tribute lấy từ server, ≤10), Ticket (theo vai trò ALL / IT / trưởng phòng / của mình).
  - Quản lý user (ADMIN), Gia hạn & License, Nhân viên, Chấm công, Bảng công, Đơn từ (ô tìm mới; trưởng phòng chỉ thấy đơn của phòng mình).
  - Tài sản (`?open=` mở đúng tài sản), Sổ hoá đơn (`?focus=` nhảy tới trang chứa dòng đó), Chi phí quỹ (ô tìm mới, mở modal sửa).
- Giữ lọc tại chỗ ở các bảng tick chọn hàng loạt (quyền GPS, gán ca, đồng bộ user 365, người giữ license).

### Fixes
- Trang Quản lý ticket: hàm `saveChanges` bị cụt từ lần commit đầu làm hỏng cả khối script cuối trang (Lưu sửa ticket, đổi trạng thái, ngăn lọc, Xuất Excel không chạy). Đã khôi phục phần đuôi hàm.

## [2026-12-08] Báo cáo công việc theo bản thiết kế bảng công việc Kamito

### Changes
- Sửa lỗi sau review Bảng công việc / Backlog:
  - Cột Hoàn thành luôn xếp việc mới xong lên đầu. Trước đây, sau một lần kéo sắp trong cột, việc vừa hoàn thành bị đẩy xuống cuối hoặc bị cắt khỏi 60 thẻ đầu. Cột này giờ chỉ nhận thẻ kéo vào, không sắp tay.
  - Kéo thẻ ra khỏi cột Hoàn thành (hoặc đổi trạng thái về Đang làm / Chưa làm) thì tiến độ hạ còn 90% / 0%. Trước đây việc vẫn giữ 100% nên vẫn bị tính là xong (SLA, gom tiến độ việc cha, mốc hoàn thành).
  - Backlog chỉ dành cho việc cha: server từ chối đưa việc con vào Backlog (trước đây việc con đó bị ẩn khỏi mọi chế độ xem mà vẫn chặn việc cha hoàn thành). Việc Backlog và việc con của chúng không còn lọt vào thống kê, các chế độ xem hay file xuất Excel.
  - Nếu một trạng thái không còn cột nào (2 người xoá cùng lúc), thẻ hiện ở cột mặc định thay vì biến mất.
  - Giới hạn 30 cột mỗi bảng và 1000 thẻ mỗi lần sắp. Báo lỗi khi mất mạng lúc lưu vị trí thẻ. Esc khi đang gõ tên cột / thêm thẻ không còn thoát chế độ toàn màn hình.
- Trang chủ (admin-home, user-home): banner chào lâu lâu đổi sang ảnh showroom thật. Nền tường bê tông hiện 12 giây, sau đó một ảnh showroom hiện mờ dần trong 8 giây rồi quay lại tường, lần sau sang ảnh kế tiếp. Có 3 ảnh trong `static/images/showroom/`, chỉ tải khi tới lượt. Phía trái ảnh phủ lớp navy để chữ chào vẫn rõ, sọc đỏ/xanh mờ đi khi đang hiện ảnh. Thay đổi nằm ở `fragments/home-showroom.html` và `kamito-home-showroom.css` (v=2).
- Trang đăng nhập: thay logo Kamito cũ (`kamito-logo-red.png`) bằng logo mới `kamito-logo-moi-do.png` (chim + chữ KAMITO, như sidebar). Khung logo 52px → 62px, đúng tỉ lệ 900/513 để logo không đè lên dòng "IT Portal". Giữ nguyên bố cục và hiệu ứng luân phiên Midomax ↔ Kamito.
- Đầu trang mới: tiêu đề biển hiệu và khung "Nhóm IT · Báo cáo công việc". Khung có avatar, bộ đếm "việc đang giao cho bạn · việc chờ bạn chốt" và 5 tab: Bảng / Danh sách / Lịch / Timeline / Dashboard (`fragments/work-report-page-header-and-filters.html`).
- Bộ lọc:
  - Chip người và chip dự án lọc ở server, dùng lại tham số `assignee` / `project` như cũ.
  - Ô tìm (tên, nhật ký, #mã) và ô chọn SLA lọc ngay trên trang (`js/work-report-search-and-sla-filter.js`).
- Bảng:
  - Nền "tường sân tập" với cột "Chưa bắt đầu / Đang thực hiện / Hoàn thành".
  - Thẻ hiện ưu tiên, dự án, % tiến độ, hạn (đỏ khi quá hạn), việc con, checklist, giải trình, khoá, avatar người làm + người theo dõi, nút "Thêm công việc".
  - Kéo-thả giữ nguyên.
- Danh sách: tiêu đề nhóm dự án có vạch màu và số việc quá hạn, dòng "#mã · tạo bởi · bắt đầu" dưới tên việc, nhãn trạng thái tiếng Việt.
- Sửa lỗi cũ: ô trạng thái có class `progress` bị rule thanh tiến độ ép cao 6px.
- Tab Timeline mới (`fragments/work-report-timeline-view.html`):
  - Gantt 24 ngày quanh hôm nay, nhóm theo dự án, có vạch hôm nay.
  - Thanh màu theo trạng thái / SLA.
  - Việc con mở bằng nút "x/y".
- Tab Dashboard mới (`fragments/work-report-dashboard-view.html`):
  - 4 ô số liệu, tính cả việc con.
  - Biểu đồ CSS theo trạng thái, IT phụ trách, dự án (donut) và chấm SLA.
- Modal chi tiết công việc viết lại kiểu "mặt sau thẻ" nền navy (`fragments/work-report-task-detail-modal.html` + `js/work-report-task-detail-modal.js`):
  - Nội dung: IT phụ trách, người theo dõi, ưu tiên, thời gian · SLA, nút trạng thái, tiến độ, nhật ký, việc con, checklist, bình luận @mention.
  - Cột thao tác: thêm việc con / giao lại / đổi timeline / xoá.
  - Dữ liệu người dùng được escape trước khi chèn HTML.
- Timeline (sửa sau phản hồi):
  - Khung ngày tự giãn để chứa mọi việc, giới hạn 90 ngày trước và 60 ngày sau hôm nay. Ngày 1 của tháng và ô đầu ghi kèm tháng.
  - Mở tab tự cuộn tới hôm nay. Nhãn "%·tên" bám theo mép trái vùng đang xem.
  - Việc quá hạn: thanh đỏ kéo tới hôm nay. Việc chưa có hạn: thanh sọc từ ngày bắt đầu tới hôm nay.
- Sửa lỗi ô "x việc chờ bạn chốt" bị dính style khung cảnh báo của modal: đổi class thành `wr-mine-alert`, giới hạn `.wr-warn` trong `.wr-detail`.
- Sửa lỗi kéo thẻ ở chế độ Bảng:
  - Nắm vào tên việc (phần lớn nhất của thẻ) không kéo được, vì tên việc nằm trong `filter` của SortableJS và kéo HTML5 gốc không bắt đầu từ `<button>` trên một số trình duyệt. Nay dùng `forceFallback`: nắm ở đâu trên thẻ cũng kéo được. Nhích dưới 5px vẫn tính là bấm để mở chi tiết, và vừa kéo xong không mở nhầm chi tiết.
  - Tạo nhanh (`/work-reports/api/quick-create`) ghi đè `createdBy` bằng `authentication.getName()`, mà với Microsoft OAuth đó là tên hiển thị. Hậu quả: chính người tạo bị khoá kéo việc cha có việc con, và không xoá được việc của mình. Nay lưu đúng handle.
  - So sánh người tạo trên thẻ không phân biệt hoa/thường, khớp với backend. Thẻ bị khoá có tooltip giải thích lý do.
  - Việc tạo nhanh trước bản sửa vẫn lưu tên hiển thị trong DB, cần sửa dữ liệu tay nếu muốn mở khoá.
- Sidebar: logo Kamito bị thu nhỏ còn khoảng 40×23px. Nguyên nhân là CSS còn ép tỷ lệ `299/280` của file logo cũ, trong khi `kamito-logo-moi-do.png` có tỷ lệ 900×513. Nay dùng đúng tỷ lệ, cao 58px (khoảng 102×58px).
- Thẻ số liệu: icon trong ô màu bị lệch lên góc trên trái ở các trang không tự khai báo flex cho `.stat-icon` (ví dụ Quản lý tài sản / công cụ dụng cụ). `kamito-theme.css` nay tự căn giữa icon.
- Bộ lọc thu gọn còn 1 hàng: Tìm · Người · Dự án · SLA · Ngày.
  - Dãy chip người và dãy chip dự án đổi thành 2 nút dropdown "Mọi người ▾" / "Mọi dự án ▾", dùng chung CSS `.wr-dd-*`. Menu có avatar hoặc chấm màu kèm tên.
  - Khi đang lọc, nút hiện mục đang chọn và có viền đậm.
  - Vẫn dùng tham số `assignee` / `project` cũ. Đã gỡ CSS chip `.wr-chip` / `.wr-fgroup` không còn dùng. Ô "+N" trong cụm avatar đầu khung đổi thành dạng viên thuốc, chữ không tràn.
- Bình luận trong modal chi tiết chuyển sang khung trượt bên hông:
  - Mở bằng nút 💬 (có số bình luận) ở đầu modal hoặc nút "Bình luận" ở cột Thao tác.
  - Bình luận cũ ở trên, ô viết ở dưới như khung chat. Ctrl+Enter để gửi, @mention giữ nguyên.
  - Đóng modal thì khung tự đóng.
- Thả cảm xúc Thích 👍 / Tim ❤ cho bình luận: bấm lần 2 là gỡ. Rê chuột vào nút để xem ai đã thả.
  - Bảng mới `work_comment_reactions` (migration `V22`), duy nhất theo bình luận + người + loại, tự xoá theo bình luận.
  - Endpoint `POST /work-reports/comments/react` (`commentId`, `type=LIKE|HEART`). Kiểm tra quyền xem công việc như các endpoint khác. Loại lạ trả 400, bình luận không tồn tại trả 404.
  - `GET /work-reports/detail/{id}` trả thêm `reactions`.
  - Code: `WorkCommentReaction`, `WorkCommentReactionRepository`, `WorkCommentReactionService`. JS: `work-report-ui-helpers.js` (hàm dùng chung), `work-report-task-comments-drawer-and-reactions.js`. CSS: `work-report-task-comments-drawer.css`.
- Popup chi tiết công việc không còn mất sau mỗi thao tác (`js/work-report-task-detail-return-flow.js`):
  - Tick việc con hoặc đổi trạng thái: lưu ngay rồi popup hiện lại với dữ liệu mới, không tải lại trang.
  - Việc quá hạn: tạm ẩn popup để hiện hộp giải trình. Gửi xong, hoặc bấm Huỷ, popup mở lại; chỉ mở lại khi hộp giải trình đã đóng hẳn để tránh kẹt modal.
  - Danh sách phía sau tải lại khi đóng popup.
  - Giao lại / Đổi timeline / Thêm việc con: popup tự mở lại sau khi trang tải lại. Id được nhớ trong `sessionStorage` và chỉ hiệu lực 60 giây. Bấm Huỷ thì popup mở lại ngay.
- Bảng tuỳ biến kiểu Trello, cột tự đặt tên theo quy trình:
  - Migration `V23__cot_bang_cong_viec_tuy_bien.sql`: bảng `work_board_columns` (tên, trạng thái gốc PLANNING/PROGRESS/COMPLETED, vị trí), 3 cột mặc định như cũ; `work_reports` thêm `board_column_id`, `board_position`.
  - Cột: thêm cột (đặt tên + chọn thẻ trong cột là việc chưa bắt đầu / đang làm / hoàn thành), đổi tên (menu ⋯ hoặc bấm đúp tên), kéo tay nắm để sắp cột. Xoá cột chỉ người tạo cột hoặc quản lý; thẻ trong cột về cột đầu tiên cùng trạng thái; luôn giữ ≥ 1 cột cho mỗi trạng thái.
  - Thẻ: kéo sắp thứ tự trong cột, kéo sang cột khác. Cột khác trạng thái thì đổi trạng thái qua `update-inline` như cũ (hoàn thành, kéo ngược để mở lại, hỏi giải trình khi quá hạn, server từ chối thì thẻ quay về). Lưu cột + thứ tự qua `POST /work-reports/board/move` (UPDATE thẳng, không đổi `updatedAt`).
  - "+ Thêm thẻ" ngay cuối cột (Enter để thêm, theo dự án đang lọc), vẫn có link "Form đầy đủ".
  - Việc đổi trạng thái ở nơi khác hoặc việc mới tự về cột đầu tiên cùng trạng thái.
  - Code: `WorkBoardColumn`, `WorkBoardColumnRepository`, `WorkBoardColumnService`, `WorkBoardColumnController` (`/work-reports/board/columns`). JS: `work-report-board-drag-drop.js` (v3), `work-report-board-columns-editor.js`. CSS: `work-report-board-custom-columns.css`; bảng chuyển sang flex để số cột tuỳ ý.
- Tab Backlog (việc "để sau") — `view=backlog`, `fragments/work-report-backlog-view.html`, `js/work-report-backlog.js`, `css/work-report-backlog.css`:
  - Trạng thái mới `BACKLOG` (`WorkReport.STATUS_BACKLOG`, không cần migration). Chỉ dành cho việc cha.
  - Việc Backlog không lên Bảng / Danh sách / Lịch / Timeline / Dashboard và không tính vào thống kê, bộ đếm đầu trang; tab có badge số việc.
  - Ghi nhanh (Enter, theo dự án đang lọc), lọc người / dự án / ô tìm kiếm; xếp ưu tiên cao trước, cùng ưu tiên thì mới ghi lên trên (`WorkReportBacklogViewBuilder`).
  - "Đưa lên Bảng" = `update-inline status=PLANNING`. Popup chi tiết có thêm nút trạng thái "Backlog" để đẩy việc trên Bảng về backlog.
  - Việc Backlog có việc con bắt đầu làm → tự chuyển Đang thực hiện (`recalculateParentProgress`).
  - Test: `WorkReportBacklogTest` (2 test).
- Bảng: xem toàn màn hình (`js/work-report-board-fullscreen.js`, `css/work-report-board-fullscreen.css`):
  - Nút icon ⛶ góc phải bảng (không chữ). Bảng phủ cả trang, cột cao vừa màn hình; không dùng Fullscreen API nên popup chi tiết / giải trình vẫn mở được.
  - Esc thoát; Esc khi đang mở popup chỉ đóng popup. Nhớ trạng thái trong `localStorage`.
  - Bỏ hẳn khung vạch "tường sân" ở mọi chế độ (vạch đè lên cột, ô "Thêm cột" và nút toàn màn hình); giữ nền navy + dải sàn. Thanh cuộn ngang của bảng làm mảnh.
  - Kéo thẻ không còn bôi đen chữ trên thẻ.
  - Bản phóng to / thu nhỏ (zoom) làm thử đã bỏ theo yêu cầu.
- Backend: `WorkReportTimelineAndDashboardViewBuilder` chỉ đọc dữ liệu đã áp quyền xem. Không đổi luật nghiệp vụ hay endpoint.
- CSS: `css/work-report-kamito-board-and-list.css`, `css/work-report-kamito-timeline-dashboard-detail.css`. Rule `.wr-*` cũ trong `kamito-theme.css` đã gỡ.

### Testing
- Thêm `WorkReportTimelineAndDashboardViewBuilderTest` (5 test) và `WorkReportTest.testTimelineAndDashboardViewsRender`.
- Thêm `WorkBoardColumnTest` (5 test: thêm/đổi tên/sắp/xoá cột, kéo thẻ lưu cột + thứ tự, 409 khi trạng thái chưa khớp, thêm thẻ nhanh vào cột) và 2 test xếp thẻ theo cột trong `WorkReportBoardAndCalendarViewBuilderTest`.
- Playwright: đổi tên cột, sắp thẻ trong cột, kéo Hoàn thành ↔ Chưa bắt đầu, kéo việc quá hạn vào Hoàn thành (hộp giải trình), server từ chối thì thẻ quay về, kéo đổi vị trí cột, thêm thẻ nhanh, thêm và xoá cột.
- Cả bộ test: 112 test, 2 lỗi cũ không liên quan (InvoiceLedgerTest, ItdBudgetImportTest).
- Snapshot + Playwright: 5 chế độ xem không lỗi JS. Đã thử tìm kiếm + lọc SLA và mở modal chi tiết.

## [2026-12-07] Giao diện Kamito cho toàn hệ thống (giữ nguyên cấu trúc cũ)

### Changes
- Thêm `static/css/kamito-theme.css` — lớp áo chung: sidebar navy + vạch đỏ nghiêng ở mục đang chọn, nút chính đỏ Kamito, nền xám bê tông, chữ Be Vietnam Pro / Saira (tiêu đề trang, số liệu), đầu bảng chữ hoa nhỏ, tab gạch đỏ, popup đầu navy, banner & khối chấm công kiểu "tường sân" navy, bảng Board cột bê tông.
- Thêm `static/js/kamito-fit-scroll-frames.js` — mỗi bảng trong trang nằm trong khung cao tối đa 600px, cuộn bên trong, tiêu đề cột dính → trang không dài ra theo dữ liệu. Bỏ qua bảng trong popup/lịch và bảng đã có khung cuộn; gắn `data-no-fit` để loại trừ thủ công.
- `fragments/sidebar.html`: nạp 2 file trên ở cuối fragment (sau CSS của trang nên đè được), logo Kamito đổi sang `images/kamito-logo-moi-do.png`.
- Bám sát bản thiết kế: đầu trang không khung (tiêu đề biển hiệu 26px + cụm nút phải + chuông ô vuông), ô số liệu kiểu mockup (nhãn chữ hoa + icon góc phải, số lớn, sọc màu chéo theo màu icon), nhãn trạng thái chữ hoa.
- **Trang chủ Admin/User đổi sang bản showroom (trang-chu-v2)**: fragment chung `fragments/home-showroom.html` + `static/css/kamito-home-showroom.css` — banner tường bê tông + sọc đỏ/xanh + bảng 2 số lớn, hàng ô số liệu, lưới "Truy cập nhanh", khung "Ticket gần đây" (5 ticket mới nhất; user: của chính mình), lời chào theo giờ. Bỏ máy tính robot + nền thời tiết (`time-theme`, `ticket-rig` không còn nạp ở trang chủ; file vẫn giữ). `HomeController` thêm `homeTickets`, `homeNow`. `AdminHomeTest` viết lại theo bố cục mới.
- Giữ nguyên: hiệu ứng nút quantum + đàn chim ở logo sidebar, trang đăng nhập, route/nghiệp vụ.
- **Nội dung từng trang theo mockup** (chỉ đổi giao diện, giữ nguyên th:*, id, name, JS, phân quyền): Dashboard, Quản lý Ticket (+ popup ticket), Tài sản / License 365 / Gia hạn / Mạng, Tài chính (quỹ, ngân sách, đối chiếu, sổ hóa đơn — banner bê tông + sọc), Lịch trình, toàn bộ trang Chấm công & Duyệt đơn, Báo cáo công việc (danh sách / bảng / lịch; việc con vẫn thu gọn, nút "x/y việc con"), Nhân sự, Phân quyền User, Hồ sơ. Panel trắng viền mảnh, tiêu đề Saira chữ hoa, nhãn trạng thái chữ hoa có chấm màu cố định theo trạng thái, nút thao tác ô vuông viền.
- Menu con sidebar thụt vào có đường kẻ dọc như mockup.
- Chưa làm (cần dữ liệu/tính năng mới): biểu đồ "7 ngày qua" ở Dashboard, sơ đồ mạng/VLAN, ô tổng hợp & "luồng duyệt" ở Duyệt đơn, tab Timeline/Dashboard + popup kiểu Trello của bảng công việc.
- Test tiện ích `UiSnapshotRenderTest` (chỉ chạy khi `-Dui.snapshot=true`): render HTML các trang chính ra `target/ui-snapshots/` để soát giao diện không cần mật khẩu.

### Hoàn tác
- Xoá 2 dòng `<link kamito-theme.css>` / `<script kamito-fit-scroll-frames.js>` cuối `fragments/sidebar.html`, hoặc chép lại từ `backup/giao-dien-cu-20261207-1625/` (có bản .zip cùng tên).

### Testing
- Soát 23 trang bằng Playwright (render MockMvc, ADMIN) trước/sau; không lỗi JS mới.
- `mvnw test`: 106 test, 2 fail có sẵn từ trước, không liên quan giao diện (`InvoiceLedgerTest` 403↔302, `ItdBudgetImportTest` tổng OPEX).

## [2026-12-03] Công Cụ Dụng Cụ — Xuất biên bản thu hồi theo mẫu Word mới

### Changes
- Thêm nút **Lập biên bản thu hồi** (từng dòng + thanh chọn nhiều) trên `/assets`, modal `fragments/asset-reclaim-modal.html`.
- `POST /assets/reclaim` → `AssetReclaimDocService` điền mẫu `resources/docx-templates/bien-ban-thu-hoi-tai-san.docx` (tạo từ biên bản thật mới nhất, giữ nguyên định dạng).
- Tự điền: ngày, bên giao (người đang giữ tài sản), bên nhận/IT kiểm tra (mặc định người đã bàn giao, sửa được), tick lý do thu hồi, bảng tài sản (tối thiểu 3 dòng, thừa để ghi tay).
- Mục III–V, chữ ký: giữ ô trống để tick/ký tay.

### Quyết định thiết kế
- Điền placeholder vào file Word gốc thay vì dựng lại bằng code → đổi mẫu chỉ cần thay file, không sửa Java.
- Không đổi trạng thái tài sản khi xuất biên bản (chỉ sinh file).

### Testing
- `AssetReclaimDocServiceTest` (2 test): điền đủ, không sót placeholder, nhân bản/bớt dòng bảng, lý do "Khác".
- E2E Playwright: mở modal, POST trả docx 200, mở bằng Word khớp bố cục mẫu.

## [2026-09-21] Gia Hạn & Hợp Đồng — theo dõi ngày gia hạn gói cước, license, bảo trì

**Feature:** Trang mới `/renewals` gom mọi khoản có ngày hết hạn (gói cước mạng, tên miền/hosting, SSL/cloud, license phần mềm, hợp đồng bảo trì), kèm chuông nhắc hạn và nút gia hạn một bước có nối sang module tài chính.

### Changes

- **Schema** (`V19`, `V20`, `V21`): mở rộng `software_license` thêm 9 cột (`type`, `renew_cycle`, `cost_amount`, `owner_username`, `budget_item_id`, `default_fund_id`, `alert_days`, `active`, `last_alert_date`) + index `(active, expiry_date)`; bảng mới `renewal_history`; `assets` thêm `warranty_expiry`. Không tạo bảng gia hạn mới — `software_license` vốn đã là "thứ có ngày hết hạn", đẻ bảng thứ hai sẽ thành 2 chỗ cùng lưu một khái niệm.
- **Entity `SoftwareLicense`**: thành "khoản phải gia hạn" nói chung. Trạng thái và số ngày còn lại tách sang `RenewalStatusCalculator` để scheduler và trang danh sách dùng chung một bộ quy tắc.
- **Enum `RenewalType` / `RenewalCycle`**: lưu DB dạng chuỗi tên hằng (không dùng ordinal). `RenewalCycle.nextFrom()` là chỗ duy nhất tính hạn kế tiếp, dùng `plusMonths` để Java tự kẹp ngày cuối tháng.
- **Trang `/renewals`** (`RenewalController` + `renewals.html`): 5 ô thống kê (quá hạn / sắp hết hạn / chi ước tính tháng + năm / chưa gán phụ trách), tab lọc theo loại, sort theo hạn gần nhất (`NULLS LAST` để khoản vĩnh viễn không chiếm đầu bảng), lọc tại chỗ theo từ khóa / trạng thái / người phụ trách.
- **Nút "Đã gia hạn"** (`RenewalActionController` + `RenewalService`): một `@Transactional` làm trọn 5 việc — đẩy ngày, ghi `renewal_history`, tạo `ToolExpense`, khấu trừ `BudgetItem.spentAmount`, reset mốc nhắc. Bỏ trống quỹ thì vẫn gia hạn + ghi lịch sử, chỉ không tạo phiếu chi (van an toàn khi kế toán đã nhập tay).
- **Trang lịch sử** `/renewals/{id}/history`: mỗi lần gia hạn, từ ngày → đến ngày, số tiền, số hóa đơn, người thực hiện, có nối sang phiếu chi.
- **`RenewalAlertScheduler`**: chuông (`notifyBell`) cho người phụ trách ở mốc `alert_days`/7/1/0 ngày trước hạn, quá hạn nhắc lại mỗi 7 ngày. `last_alert_date` chống bắn lặp mỗi sáng. **Không tạo ticket tự động** — vài chục khoản gia hạn mà sinh ticket mỗi lần sẽ làm loãng hàng đợi ticket thật.
- **Bảo hành thiết bị**: `Asset.warrantyExpiry` + `AssetWarranty` + cột "Bảo hành" tô màu trên trang tài sản. Cố tình KHÔNG đưa vào bảng gia hạn — 200 laptop sẽ thành 200 dòng rác, mà hết bảo hành thì không ai đi "gia hạn". Ranh giới: có trả tiền định kỳ = khoản gia hạn; không = thuộc tính tài sản.
- **DRY**: rút `refreshBudgetItemSpent` (private trong `ExpenseController`) ra `BudgetSpentService` để luồng gia hạn dùng chung; rút `parseMoney` ra `MoneyParser` (trước đây `ExpenseController` và `InvoiceController` mỗi nơi một bản copy).
- **Link cũ**: `/assets/software-licenses` chuyển hướng sang `/renewals?type=PHAN_MEM`; xóa template `software-licenses.html` đã chết. Sidebar thêm mục "Gia Hạn & Hợp Đồng"; card "Đường truyền Internet" trong phân hệ Mạng trỏ sang `/renewals?type=MANG`.

### Quyết định thiết kế

- **Phân quyền**: `/renewals` cố tình KHÔNG khai trong `ModuleAccessInterceptor` vì trang trộn nội dung hai phân hệ (gói cước thuộc Mạng, license thuộc Công cụ dụng cụ) mà interceptor chỉ map được một phân hệ cho mỗi URL. `RenewalAccessGuard` kiểm "có Mạng HOẶC Công cụ dụng cụ" ngay trong controller — cùng cách làm với `/attendance/requests`.
- **Ghi phiếu chi đòi quyền riêng**: người phụ trách được bấm gia hạn nhưng chỉ người có phân hệ Tài chính (hoặc Admin/IT/Manager) mới ghi được phiếu chi. Nếu không chặn, nhân viên được gán phụ trách một gói Internet có thể POST `fundId` bất kỳ kèm số tiền tùy ý.
- **So khớp người phụ trách** dùng cùng luật với `ModuleAccessService.userOf` và `NotificationController`: khớp email đầy đủ HOẶC phần trước dấu @, qua `ReporterIdentity.emailOf`. Không so thẳng `auth.getName()` vì tài khoản 365 có thể trả tên hiển thị, còn form login cho gõ prefix.
- **Xóa cứng bị chặn** khi khoản đã có lịch sử gia hạn (`license_id` là khóa mềm, xóa sẽ để lại lịch sử mồ côi) — buộc dùng "Ngừng theo dõi".
- **Trôi ngày theo chu kỳ tháng** (31/01 → 28/02 → 28/03) được chấp nhận và ghi chú: gói cước tính theo ngày kích hoạt thực tế chứ không theo lịch cứng; muốn đúng ngày thì sửa tay ở modal.

### Testing

- `RenewalFlowTest` (11): render trang + từng tab loại, cột số ghế chỉ hiện ở tab phần mềm, tạo/sửa qua form, loại sai bị chặn, gia hạn không chọn quỹ, gia hạn khoản quá hạn tính từ hôm nay, trang lịch sử, chặn xóa khoản đã gia hạn, chặn user không có phân hệ, link cũ còn sống.
- `RenewalExpenseLinkTest` (9): gia hạn có quỹ tạo đúng phiếu chi + khấu trừ ngân sách + nối lịch sử; quỹ đã khóa thì rollback trọn (không đẩy ngày); chọn quỹ mà tiền 0 bị chặn; hạng mục lệch quỹ bị chặn; người phụ trách không có quyền tài chính không ghi được phiếu chi; owner khớp cả khi đăng nhập bằng prefix; người không liên quan bị 403.
- `RenewalAlertAndWarrantyTest` (18): kẹp ngày cuối tháng + năm nhuận, `ONE_TIME` không tự đẩy, làm tròn chi phí tháng, trạng thái theo `alertDays` riêng từng khoản (kể cả 0), khoản ngừng theo dõi, cấp vượt số mua chỉ áp cho phần mềm, trạng thái bảo hành tài sản, đọc số tiền, enum trả null với mã lạ.
- Tổng 38 test mới, pass hết. Flyway `V19`→`V21` áp thành công, Hibernate `ddl-auto=validate` pass.
- **Còn nợ:** chưa chạy E2E Playwright trên browser thật (thiếu tài khoản có phân hệ trên DB local). Render template đã được phủ bằng `MockMvc` gọi thật vào view.
- 4 test fail trong suite (`AdminHomeTest` x2, `InvoiceLedgerTest`, `ItdBudgetImportTest`) đã được xác nhận **fail y hệt trên HEAD sạch** — có sẵn từ trước, không liên quan thay đổi này.


## [2026-09-21] Chấm Công — Badge online hiện "0.5" & ô ký luôn trắng

**Fix:** Hai phản hồi từ người dùng sau khi chạy tính năng đơn làm việc online.

### Changes

- **Lịch chấm công**: ô ngày làm việc online không in ký hiệu `@` nữa mà in thẳng số công thực tế (`0.5`), cùng định dạng với các ô công khác — người xem không phải tra chú thích. Sửa ở `attendance-user.html` (`day.record.workDays`) và `attendance.html` (`rec.workDays`).
- **Ô ký điện tử**: bỏ đổ sẵn chữ ký đã lưu và xoá canvas mỗi lần mở/đóng modal ở cả 3 chỗ ký (`attendance-requests.html` — ký duyệt đơn, `attendance-user.html` — ký đơn, `fragments/ticket-modals.html` — ký biên bản bàn giao tài sản). Trước đây chữ ký của người ký trước còn dính lại, người ký tiếp phải bấm "Ký lại" mới xoá được — rủi ro ký nhầm chữ ký người khác.

### Testing

- Playwright trên app đang chạy (localhost:8080): lịch `/attendance` render 650 ô, không còn ký hiệu `@`; các trang `/attendance/my`, `/attendance/user`, `/attendance/requests` render sạch.
- Kịch bản ký: vẽ nét → đóng modal → mở lại → canvas không còn pixel mực (`inkAfterReopen = 0`).

## [2026-09-21] Chấm Công — Đơn "Làm Việc Online" (0,5 công/ngày)

**Feature:** Thêm loại đơn thứ ba `ONLINE` bên cạnh Phiếu đăng ký nghỉ (`LEAVE`) và Giấy bổ sung công (`SUPPLEMENT`). Mỗi ngày làm việc online được duyệt ghi nhận **0,5 ngày công**.

### Changes

- **Entity `LeaveRequest`**: thêm `TYPE_ONLINE`, hằng `ONLINE_WORK_DAYS = 0.5`, `isOnline()`, và `getDetailLabel()` — gom logic chọn nhãn phụ (loại phép / số thời gian / "0,5 công mỗi ngày") vào một chỗ thay vì lặp biểu thức điều kiện ở 3 template.
- **Entity `AttendanceRecord`**: thêm trạng thái `ST_ONLINE`.
- **`AttendanceService.applyApprovedRequest()`**: đơn online đã duyệt → `ST_ONLINE`, đúng 0,5 công, xoá phạt trễ/về sớm. Đổi sang package-private để test gọi trực tiếp.
- **`AttendanceController`**: thêm `resolveRequestType()` nhận 3 loại; tính `perDay` theo loại đơn; bảng tổng kết tháng đổi `double[2]` → `double[3]` (thêm cột công online); trang xem phiếu nhận thêm attribute `isOnline`.
- **`LeaveRequestDocService`**: thêm `writeOnlineBody()` — mẫu "ĐƠN ĐĂNG KÝ LÀM VIỆC ONLINE", tên file `DonLamViecOnline_*.docx`. Ô chữ ký dùng chung bố cục 3 cột với giấy bổ sung công.
- **Templates**: nút loại đơn thứ ba + badge `@` màu teal trên lịch (`attendance-user.html`, `attendance.html`), badge `b-online` và cột tổng kết công online (`attendance-requests.html`), thân phiếu online (`attendance-request-view.html`).

### Quyết định thiết kế

- **0,5 công cố định, không cộng dồn với máy chấm công**: ngày đã duyệt online luôn 0,5 công kể cả khi có quét vân tay/GPS tại văn phòng. Cộng dồn sẽ khiến người vừa lên văn phòng vừa khai online được 1 công, không đúng quy định.
- **Duyệt 2 cấp y hệt đơn nghỉ** (PENDING → HEAD_APPROVED → APPROVED): dùng lại toàn bộ luồng ký duyệt, chuông thông báo và file .docx sẵn có, không thêm nhánh nghiệp vụ mới.
- **Không cần migration**: `leave_requests.type` đang là `varchar(12)`, `attendance_records.status` là `varchar(255)` — đủ chứa "ONLINE".
- **Ngày lễ vẫn được ưu tiên**: ngày lễ hưởng nguyên 1 công nên đơn online trong ngày lễ không bị áp 0,5.

### Testing

- Compile sạch (`mvnw compile`).
- Test mới `AttendanceOnlineRequestTest` — 8/8 pass: tính công 1 ngày (0,5) và 4 ngày (2,0), đơn online đã duyệt phủ lên bản ghi máy chấm công, đơn nghỉ phép vẫn giữ 1 công, render lịch cá nhân / trang duyệt đơn / phiếu online, và tải được file .docx đúng tên.
- Full suite: 54 test, 4 lỗi **có sẵn từ trước** và không liên quan (`AdminHomeTest` chờ widget `dino-jump` chưa tồn tại trong bất kỳ template nào, `InvoiceLedgerTest` phân quyền sổ hóa đơn, `ItdBudgetImportTest` lệch tổng OPEX).
- **Chưa chạy E2E Playwright trên browser thật** — không có mật khẩu tài khoản test local.

### Related Files

- `source/helpdesk/src/main/java/vn/midomax/helpdesk/LeaveRequest.java`
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/AttendanceRecord.java`
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/AttendanceService.java`
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/AttendanceController.java`
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/LeaveRequestDocService.java`
- `source/helpdesk/src/main/resources/templates/attendance-user.html`
- `source/helpdesk/src/main/resources/templates/attendance.html`
- `source/helpdesk/src/main/resources/templates/attendance-requests.html`
- `source/helpdesk/src/main/resources/templates/attendance-request-view.html`
- `source/helpdesk/src/test/java/vn/midomax/helpdesk/AttendanceOnlineRequestTest.java` — mới

### Còn bỏ ngỏ

- Bảng công tháng (`attendance-timesheet`) và export Excel hiện gộp ngày online vào "ngày đi làm", chưa có cột riêng.
- Chưa giới hạn số ngày online mỗi tháng.


## [2026-09-18] Quản Lý Chi Tiêu — Thêm/Sửa/Xóa Hạng Mục Ngân Sách & Sửa Khoản Chi

**Feature:** Bổ sung CRUD còn thiếu ở phân hệ Quản Lý Tài Chính (`/expenses`). Trước đó hạng mục ngân sách chỉ tạo được bằng import Excel (không sửa/xóa được), và khoản chi chỉ thêm/xóa chứ không sửa được.

### Changes

- **New Service**: `BudgetItemService` — nghiệp vụ thêm/sửa/xóa hạng mục ngân sách + tính lại tổng quỹ. Tách khỏi `ExpenseController` vì logic dùng chung nhiều chỗ.
- **New Endpoints** (`ExpenseController`):
  - `POST /expenses/update` — sửa khoản chi (ToolExpense), tự hoàn tiền hạng mục cũ khi đổi hạng mục.
  - `POST /expenses/budget-item/add` — thêm hạng mục thủ công.
  - `POST /expenses/budget-item/{id}/update` — sửa hạng mục.
  - `POST /expenses/budget-item/{id}/delete` — xóa hạng mục.
- **New Repository Method**: `ToolExpenseRepository.findByBudgetItemId()` — phục vụ gỡ liên kết khi xóa hạng mục.
- **New Fragments**: tách modal khỏi `expense-management.html` (830 → 759 dòng):
  - `fragments/expense-modals.html` — modal thêm/sửa khoản chi, sửa/xóa quỹ.
  - `fragments/budget-item-modals.html` — modal thêm/sửa hạng mục, kế hoạch 12 tháng, import Excel.
- **DRY**: `saveMonthlyPlan()` dùng lại `budgetItemService.recalcFundTotal()`; `addExpense()`/`updateExpense()` dùng chung `refreshBudgetItemSpent()`.

### Quyết định thiết kế

- **Xóa hạng mục KHÔNG xóa hóa đơn/khoản chi liên quan** — chỉ gỡ liên kết (`budgetItemId = null`). Xóa theo sẽ làm số liệu quyết toán hụt mà không ai biết.
- **Hạng mục đã lập kế hoạch 12 tháng**: ô "Ngân sách cấp" bị khóa, số tiền luôn lấy theo tổng các tháng — tránh lệch số giữa hai màn hình.
- **Tổng quỹ = tổng hạng mục, nhưng không ghi 0**: xóa hết hạng mục thì giữ nguyên số tiền cấp của quỹ (cùng quy ước với import Excel). Nếu ghi 0 thì cột "Còn lại" thành số âm trông như lỗi.
- **Thành tiền tự tính** = đơn giá × số lượng khi người dùng chưa tự nhập.

### Testing

- Compile sạch (`mvnw compile`).
- E2E trên browser thật (Playwright MCP) toàn workflow: thêm hạng mục → sửa hạng mục → thêm khoản chi gắn hạng mục → sửa khoản chi → xóa hạng mục → xóa khoản chi. Kiểm chứng khấu trừ ngân sách, tổng quỹ tự tính lại, và khoản chi được giữ lại sau khi xóa hạng mục.
- Dữ liệu test đã dọn sạch khỏi DB local.

### Related Files

- `source/helpdesk/src/main/java/vn/midomax/helpdesk/BudgetItemService.java` — mới
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/ExpenseController.java` — 4 endpoint mới
- `source/helpdesk/src/main/java/vn/midomax/helpdesk/ToolExpenseRepository.java` — thêm findByBudgetItemId
- `source/helpdesk/src/main/resources/templates/fragments/expense-modals.html` — mới
- `source/helpdesk/src/main/resources/templates/fragments/budget-item-modals.html` — mới
- `source/helpdesk/src/main/resources/templates/expense-management.html` — nút Sửa/Xóa + JS nối modal

### Nợ kỹ thuật

- `ExpenseController` hiện 903 dòng (vượt ngưỡng 200 dòng của dự án). Đề xuất tách `BudgetItemController` (hạng mục + reconcile + import Excel) khỏi `ExpenseController` (quỹ + khoản chi) trong lần refactor riêng.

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
