// Giao diện Tết 2027: đếm ngược Giao thừa trên banner trang chủ.
// Mốc có kèm múi giờ (+07:00) nên số đúng ở mọi múi giờ của máy người dùng.
(function () {
    'use strict';
    var khung = document.getElementById('tetDemNguoc');
    var moc = khung ? Date.parse(khung.getAttribute('data-moc')) : NaN;
    if (isNaN(moc)) return; // giữ nguyên số server đã render

    var PHUT = 60000, KHOA = 'tet-2027-da-sang-nam-moi', hen = null;

    function ghi(ten, so) {
        var o = khung.querySelector('[data-dem="' + ten + '"]');
        if (o) o.textContent = (so < 10 ? '0' : '') + so;
    }

    // Tải lại đúng một lần để server đổi sang banner năm mới. Đồng hồ máy chạy nhanh hơn server
    // thì trang tải lại vẫn là "trước Tết": khóa trong sessionStorage chặn vòng lặp.
    function sangNamMoi() {
        // Đang mở hộp thoại (có thể đang gõ ticket) thì chờ, không làm mất nội dung
        if (document.querySelector('.modal.show')) { hen = setTimeout(sangNamMoi, 15000); return; }
        try {
            if (sessionStorage.getItem(KHOA)) return;
            sessionStorage.setItem(KHOA, '1');
        } catch (e) {
            return; // không ghi được khóa thì thôi tải lại, tránh lặp vô hạn
        }
        location.reload();
    }

    function capNhat() {
        clearTimeout(hen);
        var con = Math.max(0, moc - Date.now()), phut = Math.floor(con / PHUT);
        ghi('ngay', Math.floor(phut / 1440));
        ghi('gio', Math.floor(phut / 60) % 24);
        ghi('phut', phut % 60);
        // Chờ thêm 5 giây sau 0 giờ cho chắc server cũng đã sang ngày mới
        hen = con === 0 ? setTimeout(sangNamMoi, 5000) : setTimeout(capNhat, con % PHUT + 50);
    }

    capNhat();
    // Tab nền bị trình duyệt làm chậm hẹn giờ: quay lại tab thì tính lại ngay
    document.addEventListener('visibilitychange', function () { if (!document.hidden) capNhat(); });
})();
