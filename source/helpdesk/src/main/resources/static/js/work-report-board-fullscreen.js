/*
 * Xem chế độ BẢNG toàn màn hình: lớp phủ cố định (không dùng Fullscreen API để popup chi tiết / giải trình
 * nằm ngoài bảng vẫn hiện được). Nút icon ⛶ góc phải bảng, Esc để thoát; nhớ trạng thái trong localStorage.
 */
(function () {
    'use strict';
    var court = document.querySelector('.wr-court');
    var btn = court && court.querySelector('[data-board-max]');
    if (!btn) return;
    var KEY = 'wrBoardMax';

    function setMax(on) {
        court.classList.toggle('is-max', on);
        document.body.classList.toggle('wr-board-max-open', on);
        btn.querySelector('i').className = on ? 'fa-solid fa-compress' : 'fa-solid fa-expand';
        btn.title = on ? 'Thu về (Esc)' : 'Xem toàn màn hình (Esc để thoát)';
        btn.setAttribute('aria-label', btn.title);
        try { localStorage.setItem(KEY, on ? '1' : '0'); } catch (e) { /* trình duyệt chặn lưu: bỏ qua */ }
    }

    btn.addEventListener('click', function () { setMax(!court.classList.contains('is-max')); });

    // Pha capture trên window chạy TRƯỚC Bootstrap: Esc khi đang mở popup chỉ đóng popup, không thoát toàn màn hình.
    window.addEventListener('keydown', function (e) {
        if (e.key === 'Escape' && court.classList.contains('is-max') && !document.querySelector('.modal.show')) setMax(false);
    }, true);

    var saved = null;
    try { saved = localStorage.getItem(KEY); } catch (e) { /* bỏ qua */ }
    setMax(saved === '1');
})();
