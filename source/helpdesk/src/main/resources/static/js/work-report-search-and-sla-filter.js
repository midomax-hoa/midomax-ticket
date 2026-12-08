/*
 * Lọc NGAY TRÊN TRANG cho Báo cáo công việc: ô "Tìm tên việc, nhật ký, #mã" (#wrSearch) + chọn SLA (#wrSla).
 * Áp cho mọi phần tử có data-q / data-sla đang hiển thị: thẻ Bảng (.wr-card), việc cha ở Danh sách (.task-wrapper),
 * dòng việc cha ở Timeline (.wr-tl-row không phải việc con). Chỉ ẩn/hiện, không gọi server.
 * Kèm: nút "x/y" mở việc con ở Timeline, và bấm vào khoảng trống của thẻ Bảng cũng mở chi tiết như mockup.
 */
(function () {
    'use strict';
    var search = document.getElementById('wrSearch');
    var sla = document.getElementById('wrSla');
    var countEl = document.getElementById('wrFilterCount');

    function norm(s) {
        return String(s || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/đ/g, 'd');
    }
    function items() {
        return Array.prototype.slice.call(document.querySelectorAll('.wr-card[data-q], .task-wrapper[data-q], .wr-tl-row[data-q]:not(.sub), .wr-bl-item[data-q]'));
    }

    function apply() {
        var q = norm(search ? search.value.trim() : ''), s = sla ? sla.value : '';
        var all = items(), shown = 0;
        all.forEach(function (el) {
            var ok = (!q || norm(el.getAttribute('data-q')).indexOf(q) !== -1) && (!s || el.getAttribute('data-sla') === s);
            el.classList.toggle('wr-filtered-out', !ok);
            if (ok) shown++;
            // Timeline: việc con đi theo việc cha
            if (el.classList.contains('wr-tl-row')) {
                document.querySelectorAll('.wr-tl-row[data-parent="' + el.getAttribute('data-tl-id') + '"]').forEach(function (k) {
                    k.classList.toggle('wr-filtered-out', !ok);
                });
            }
        });
        // Nhóm dự án ở Danh sách / Timeline rỗng sau khi lọc thì ẩn luôn tiêu đề nhóm
        document.querySelectorAll('.task-group').forEach(function (g) {
            var hit = !!g.querySelector('.task-wrapper:not(.wr-filtered-out)');
            g.classList.toggle('wr-filtered-out', !!(q || s) && !hit);
            if ((q || s) && hit) g.classList.remove('collapsed'); // nhóm mặc định thu gọn → mở ra để thấy kết quả
        });
        document.querySelectorAll('.wr-col').forEach(function (col) {
            var n = col.querySelectorAll('.wr-card:not(.wr-filtered-out)').length, c = col.querySelector('.wr-count');
            if (c && (q || s)) c.setAttribute('data-filtered', n + '/');
            else if (c) c.removeAttribute('data-filtered');
        });
        if (countEl) countEl.textContent = (q || s) ? 'Đang hiện ' + shown + '/' + all.length + ' việc' : '';
    }

    // Timeline: khung ngày có thể dài vài tháng → mở trang cuộn sẵn để hôm nay nằm gần mép trái vùng ngày
    var tl = document.querySelector('.wr-tl[data-today]');
    if (tl) {
        var cell = parseFloat(getComputedStyle(tl).getPropertyValue('--cell')) || 38;
        tl.scrollLeft = Math.max(0, (parseInt(tl.getAttribute('data-today'), 10) - 7) * cell);
        // Nhãn "%·tên" của thanh dài bắt đầu ngoài màn hình: đẩy chữ theo mép trái vùng đang xem (như sticky)
        var bars = Array.prototype.slice.call(tl.querySelectorAll('.wr-tl-bar'));
        var pinLabels = function () {
            var x = tl.scrollLeft;
            bars.forEach(function (b) {
                var hidden = x - b.offsetLeft;
                b.style.paddingLeft = (hidden > 0 ? Math.min(hidden, b.offsetWidth - 80) + 10 : 10) + 'px';
            });
        };
        var ticking = false;
        tl.addEventListener('scroll', function () {
            if (ticking) return;
            ticking = true;
            requestAnimationFrame(function () { ticking = false; pinLabels(); });
        });
        pinLabels();
    }

    if (search) search.addEventListener('input', apply);
    // Chọn gợi ý từ server (tìm cả việc ở trang khác / việc con / Backlog) → mở thẳng chi tiết việc đó
    if (search) search.addEventListener('typeahead:select', function (e) {
        if (e.detail && e.detail.id != null && typeof window.openTaskDetailModal === 'function') {
            window.openTaskDetailModal(e.detail.id);
        }
    });
    if (sla) sla.addEventListener('change', apply);

    document.addEventListener('click', function (e) {
        var tg = e.target.closest('[data-tl-toggle]');
        if (tg) {
            var open = !tg.classList.contains('open');
            tg.classList.toggle('open', open);
            document.querySelectorAll('.wr-tl-row[data-parent="' + tg.getAttribute('data-tl-toggle') + '"]').forEach(function (k) { k.hidden = !open; });
            return;
        }
        var card = e.target.closest('.wr-card');
        if (card && !e.target.closest('button, a, input') && typeof window.openTaskDetailModal === 'function') {
            window.openTaskDetailModal(card.getAttribute('data-id'));
        }
    });
})();
