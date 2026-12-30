/*
 * Ô tìm khi thêm thành viên dự án: lọc danh sách theo họ tên / phòng ban, không phân biệt hoa thường và dấu.
 * Người đã tick vẫn được gửi dù đang bị ô tìm ẩn; nút ghi số người đang chọn.
 */
(function () {
    'use strict';
    function fold(s) {
        return String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase().trim();
    }
    document.querySelectorAll('[data-wp-picker]').forEach(function (form) {
        var search = form.querySelector('input[type=search]');
        var rows = Array.prototype.slice.call(form.querySelectorAll('.wp-picker-list label'));
        var empty = form.querySelector('.wr-dd-empty');
        var button = form.querySelector('[type=submit]');
        search.addEventListener('input', function () {
            var q = fold(search.value), shown = 0;
            rows.forEach(function (row) {
                row.hidden = !!q && fold(row.textContent).indexOf(q) < 0;
                if (!row.hidden) shown++;
            });
            empty.hidden = shown > 0;
        });
        // Enter ở ô tìm không được gửi form (dễ thêm nhầm người đã tick)
        search.addEventListener('keydown', function (e) { if (e.key === 'Enter') e.preventDefault(); });
        form.addEventListener('change', function () {
            var n = form.querySelectorAll('input[name=handle]:checked').length;
            button.textContent = n ? 'Thêm ' + n + ' người vào dự án' : 'Thêm vào dự án';
        });
    });
})();
