/*
 * Hàng danh mục tài sản cuộn ngang (asset-management.html):
 * - nút ‹ › cuộn ~70% bề rộng, chỉ hiện khi còn danh mục bị che về phía đó;
 * - lăn chuột dọc trên hàng → cuộn ngang;
 * - danh mục đang chọn tự cuộn vào giữa khi mở trang.
 */
(function () {
    try {
        var wrap = document.querySelector('.cat-strip-wrap');
        if (!wrap) return;
        var strip = wrap.querySelector('.cat-strip');

        function update() {
            var max = strip.scrollWidth - strip.clientWidth;
            wrap.classList.toggle('can-prev', strip.scrollLeft > 2);
            wrap.classList.toggle('can-next', strip.scrollLeft < max - 2);
        }
        function step(dir) { strip.scrollBy({ left: dir * strip.clientWidth * 0.7, behavior: 'smooth' }); }

        wrap.querySelector('.cat-prev').addEventListener('click', function () { step(-1); });
        wrap.querySelector('.cat-next').addEventListener('click', function () { step(1); });
        strip.addEventListener('scroll', update, { passive: true });
        strip.addEventListener('wheel', function (e) {
            if (Math.abs(e.deltaY) <= Math.abs(e.deltaX) || strip.scrollWidth <= strip.clientWidth) return;
            e.preventDefault();
            strip.scrollLeft += e.deltaY;
        }, { passive: false });
        window.addEventListener('resize', update);

        var active = strip.querySelector('.cat-chip.active');
        if (active) {
            strip.style.scrollBehavior = 'auto';
            strip.scrollLeft = active.offsetLeft - (strip.clientWidth - active.offsetWidth) / 2;
            strip.style.scrollBehavior = '';
        }
        update();
    } catch (e) { /* lỗi ở đây không được làm hỏng trang tài sản */ }
})();
