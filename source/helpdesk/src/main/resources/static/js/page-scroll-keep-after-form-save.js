/*
 * Giữ vị trí cuộn sau khi bấm Lưu một form (POST → server redirect → tải lại trang).
 * Trước: lưu xong trang luôn về đầu, đang làm ở giữa danh sách phải cuộn tìm lại.
 * Khi gửi form POST: nhớ trang (path + query) và vị trí cuộn. Trang tải lại ĐÚNG địa chỉ đó trong
 * vòng 1 phút thì cuộn về chỗ cũ; về trang khác (vd thêm mới nhảy trang cuối) thì không đụng.
 * Nạp ở fragments/sidebar.html nên áp cho mọi trang có sidebar.
 */
(function () {
    var KEY = 'formSaveScroll';
    try {
        document.addEventListener('submit', function (e) {
            var f = e.target;
            if (!f || (f.method || '').toLowerCase() !== 'post' || f.target === '_blank') return;
            sessionStorage.setItem(KEY, JSON.stringify({
                url: location.pathname + location.search, y: window.scrollY, t: Date.now()
            }));
        }, true);

        var raw = sessionStorage.getItem(KEY);
        if (!raw) return;
        sessionStorage.removeItem(KEY);
        var s = JSON.parse(raw);
        if (!s || s.url !== location.pathname + location.search || Date.now() - s.t > 60000 || location.hash) return;
        if ('scrollRestoration' in history) history.scrollRestoration = 'manual';
        var go = function () { window.scrollTo(0, s.y); };
        document.addEventListener('DOMContentLoaded', go);
        window.addEventListener('load', go); // lần nữa sau khi ảnh / bảng đã đủ chiều cao
    } catch (err) { /* không được làm hỏng trang */ }
})();
