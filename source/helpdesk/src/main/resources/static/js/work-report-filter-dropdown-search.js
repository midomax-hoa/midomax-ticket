/*
 * Ô tìm trong dropdown lọc "Mọi người" / "Mọi dự án" ở Báo cáo công việc
 * (fragments/work-report-page-header-and-filters.html, menu có data-dd-search).
 * Lọc ngay trên danh sách đã có trong menu, không phân biệt hoa thường và dấu ("tin" khớp "Tín").
 * Mở menu → con trỏ vào ô tìm; Enter → chọn dòng khớp đầu tiên; ↓ → xuống danh sách (Bootstrap lo ↑↓ tiếp).
 */
(function () {
    'use strict';

    function fold(s) {
        return String(s || '').normalize('NFD').replace(/[̀-ͯ]/g, '')
            .replace(/[đĐ]/g, 'd').toLowerCase().trim();
    }

    function bind(menu) {
        var input = menu.querySelector('.wr-dd-search input');
        var empty = menu.querySelector('.wr-dd-empty');
        var items = Array.prototype.slice.call(menu.querySelectorAll('.dropdown-item'));
        if (!input) return;

        // Chữ để so khớp = tên hiển thị, bỏ chữ cái trên avatar (.wr-av) để "aa" không khớp nhầm "admin"
        var texts = items.map(function (a) {
            return fold(Array.prototype.map.call(a.childNodes, function (n) {
                return n.nodeType === 1 && n.classList.contains('wr-av') ? '' : n.textContent;
            }).join(''));
        });

        function visibleItems() { return items.filter(function (a) { return !a.hidden; }); }

        function apply() {
            var q = fold(input.value);
            items.forEach(function (a, i) { a.hidden = !!q && texts[i].indexOf(q) < 0; });
            if (empty) empty.hidden = visibleItems().length > 0;
        }

        input.addEventListener('input', apply);
        input.addEventListener('keydown', function (e) {
            var first = visibleItems()[0];
            if (e.key === 'Enter') {
                e.preventDefault();
                if (first) window.location.href = first.href;
            } else if (e.key === 'ArrowDown' && first) {
                e.preventDefault();
                first.focus();
            }
        });

        var dropdown = menu.closest('.dropdown');
        if (dropdown) {
            dropdown.addEventListener('shown.bs.dropdown', function () {
                input.value = '';
                apply();
                input.focus();
            });
        }
    }

    function init() { document.querySelectorAll('.wr-dd-menu[data-dd-search]').forEach(bind); }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
