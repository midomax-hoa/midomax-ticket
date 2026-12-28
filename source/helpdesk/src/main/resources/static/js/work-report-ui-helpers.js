/*
 * Hàm dùng chung cho modal chi tiết công việc và khung bình luận (window.WrUi).
 * Mọi dữ liệu người dùng đi qua esc() trước khi chèn vào HTML.
 */
(function () {
    'use strict';
    function esc(s) {
        return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
        });
    }
    function handle(s) { return String(s || '').split('@')[0].trim(); }
    /** Cùng công thức màu với WorkReportTimelineAndDashboardViewBuilder.colorOf (String.hashCode Java). */
    function colorOf(name) {
        var s = String(name || '').trim().toLowerCase(), h = 0;
        if (!s) return 1;
        for (var i = 0; i < s.length; i++) h = (31 * h + s.charCodeAt(i)) | 0;
        return ((h % 6) + 6) % 6;
    }
    /* Họ tên theo tài khoản (khoá = handle viết thường): trang gửi sẵn cả danh sách, chi tiết công việc bổ sung data.names. */
    var names = Object.assign({}, window.wrPeopleNames);
    function setNames(map) { Object.assign(names, map || {}); }
    /** "dev02" → "Nguyễn Văn An"; chưa có họ tên trong hệ thống thì giữ tên tài khoản. */
    function nameOf(s) { var h = handle(s); return names[h.toLowerCase()] || h; }
    /** Chữ cái avatar: tên gọi (từ cuối) của họ tên, kiểu Việt Nam — "Nguyễn Văn An" → "A"; bỏ phần trong ngoặc ở cuối.
     *  Cùng quy tắc với WorkReportPeopleNames.initial (Java). */
    function initialOf(s) { var w = nameOf(s).replace(/\s*\([^)]*\)\s*$/, '').split(/\s+/).filter(Boolean); return ((w[w.length - 1] || '?').charAt(0)).toUpperCase(); }
    function av(name, extra) {
        var n = handle(name);
        return '<span class="wr-av wr-c' + colorOf(n) + (extra ? ' ' + extra : '') + '" title="' + esc(nameOf(name)) + '">' + esc(initialOf(name)) + '</span>';
    }
    function fmt(v, withYear) {
        if (!v) return '--';
        var d = new Date(v);
        if (isNaN(d)) return '--';
        var p = function (x) { return (x < 10 ? '0' : '') + x; };
        return p(d.getDate()) + '/' + p(d.getMonth() + 1) + (withYear ? '/' + d.getFullYear() : '') + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
    }
    function post(url, data) {
        return fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams(data).toString() });
    }
    window.WrUi = { esc: esc, handle: handle, colorOf: colorOf, av: av, fmt: fmt, post: post,
                    setNames: setNames, nameOf: nameOf, initialOf: initialOf };
})();
