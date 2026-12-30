// Giao diện Tết 2027: cành hoa trên banner trang chủ lần lượt nở đào → tuyết mai → mai vàng.
// Loài hoa tính theo đồng hồ nên mỗi lần mở trang có thể gặp một loài khác nhau, không cần lưu gì.
(function () {
    'use strict';
    var banner = document.querySelector('.tet-banner');
    if (!banner) return;

    var HOA = ['dao', 'tuyet-mai', 'mai'], NHIP = 40000; // mỗi loài nở 40 giây
    var canh = banner.querySelectorAll('.tet-bn-canh');

    function noHoa() {
        banner.setAttribute('data-hoa', HOA[Math.floor(Date.now() / NHIP) % HOA.length]);
    }

    function doiCanh(el) {
        el.setAttribute('data-hoa', banner.getAttribute('data-hoa'));
    }

    // Cánh đang rơi giữ màu cũ, rơi hết vòng (đang ẩn) rồi mới đổi theo cành đang nở.
    // Hẹn giờ thay vì nghe animationiteration: có người nghe sự kiện đó thì mọi hoạt ảnh trên trang đều phải báo về, máy yếu sẽ ì
    function henCanh(el) {
        var roi = el.getAnimations()[0], t = roi && roi.effect.getComputedTiming();
        setTimeout(function () { doiCanh(el); }, t && t.progress !== null ? (1 - t.progress) * t.duration : 0);
    }

    function henDoi() {
        setTimeout(function () { noHoa(); canh.forEach(henCanh); henDoi(); }, NHIP - Date.now() % NHIP + 50);
    }

    noHoa();
    canh.forEach(doiCanh);

    // Máy đặt giảm chuyển động: giữ yên một loài hoa
    if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) henDoi();
})();
