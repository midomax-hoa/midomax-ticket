/*
 * Ghim chế độ xem mặc định của Báo cáo công việc (Bảng / Backlog / Danh sách / Lịch / Timeline / Dashboard).
 * Ghi cookie wrPinnedView; server (WorkReportPinnedView) đọc khi vào /work-reports không có ?view=.
 * Mỗi trình duyệt nhớ riêng, không cần lưu DB.
 */
(function () {
    var COOKIE = 'wrPinnedView';
    var btn = document.getElementById('wrPinView');
    var tabs = document.querySelectorAll('.wr-tabs a[href]');

    function viewOf(a) {
        try { return new URL(a.href, location.href).searchParams.get('view'); } catch (e) { return null; }
    }

    // Đánh dấu ghim nhỏ trên đúng tab đang là mặc định
    function mark(pinned) {
        tabs.forEach(function (a) { a.classList.toggle('wr-pinned', !!pinned && viewOf(a) === pinned); });
    }

    // Trang Dự án không có nút ghim (không ghim được) nhưng vẫn phải thấy tab nào đang ghim
    if (!btn) {
        var saved = document.cookie.match(/(?:^|; )wrPinnedView=([^;]*)/);
        mark(saved ? decodeURIComponent(saved[1]) : '');
        return;
    }

    function render(pinned) {
        var on = pinned === btn.dataset.view;
        btn.classList.toggle('on', on);
        btn.querySelector('span').textContent = on ? 'Đã ghim' : 'Ghim chế độ này';
        btn.title = on ? 'Đang là chế độ mặc định — bấm để bỏ ghim'
                       : 'Ghim chế độ này làm mặc định khi mở Theo dõi công việc';
        mark(pinned);
    }

    btn.addEventListener('click', function () {
        var pinned = btn.dataset.pinned === btn.dataset.view ? '' : btn.dataset.view;
        // path=/work-reports: cookie chỉ gửi kèm trang này; 1 năm
        document.cookie = COOKIE + '=' + encodeURIComponent(pinned) + '; path=/work-reports; SameSite=Lax; max-age=' + (pinned ? 31536000 : 0);
        btn.dataset.pinned = pinned;
        render(pinned);
    });

    render(btn.dataset.pinned || '');
})();
