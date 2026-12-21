/*
 * Giữ vị trí cuộn của menu sidebar khi chuyển phân hệ.
 * Trước đây mỗi lần bấm sang trang khác, sidebar bị cuộn về đầu ("nhảy") nên phải kéo lại.
 * File nạp đồng bộ ngay sau khối sidebar (fragments/sidebar.html) để khôi phục TRƯỚC lần vẽ đầu tiên.
 */
(function () {
    var KEY = 'sidebarScrollTop';
    var sidebar = document.getElementById('sidebar');
    if (!sidebar) return;

    try {
        var saved = parseInt(sessionStorage.getItem(KEY), 10);
        if (saved > 0) sidebar.scrollTop = saved;
    } catch (e) { /* sessionStorage bị chặn (chế độ riêng tư) → bỏ qua */ }

    // pagehide chạy cả khi rời trang lẫn khi trang vào bfcache
    window.addEventListener('pagehide', function () {
        try { sessionStorage.setItem(KEY, String(sidebar.scrollTop)); } catch (e) { /* bỏ qua */ }
    });
})();
