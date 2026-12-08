/*
 * Nguồn gợi ý người cho Tribute ("@tên") ở Báo cáo công việc: hỏi server (tối đa 10 người) thay vì
 * nạp sẵn cả danh sách tên vào trang. Server trả [{key: tên hiển thị, value: handle}].
 * Cách dùng: new Tribute({ values: WrPeopleSuggest.values, lookup: WrPeopleSuggest.lookup, ... }).
 * Chèn vào ô vẫn là item.original.value (handle) nên định dạng watchers / @mention giữ nguyên như trước.
 */
(function () {
    'use strict';
    var DELAY = 200, timer = null, ctrl = null;

    function esc(s) {
        return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
        });
    }

    /** Tribute gọi mỗi lần gõ; gộp các lần gõ liên tiếp, bỏ yêu cầu cũ khi có yêu cầu mới. */
    function values(text, cb) {
        clearTimeout(timer);
        if (ctrl) ctrl.abort();
        timer = setTimeout(function () {
            ctrl = window.AbortController ? new AbortController() : null;
            fetch('/work-reports/api/suggest-people?q=' + encodeURIComponent(text || ''),
                { headers: { 'Accept': 'application/json' }, signal: ctrl ? ctrl.signal : undefined })
                .then(function (res) { return res.ok ? res.json() : Promise.reject(new Error('HTTP ' + res.status)); })
                .then(function (list) { cb(Array.isArray(list) ? list : []); })
                .catch(function (e) { if (e.name !== 'AbortError') cb([]); });
        }, DELAY);
    }

    /** Server đã lọc (không dấu) rồi, nên không lọc lại ở client: coi mọi mục đều khớp ô đang gõ. */
    function lookup(item, mentionText) { return mentionText || item.value; }

    /** Dòng menu: avatar chữ cái đầu + @handle + tên hiển thị (đã escape). */
    function menuItem(item, withAt) {
        var h = item.original.value, name = item.original.key;
        return '<div class="mention-item" style="padding:4px 8px;display:flex;align-items:center;gap:8px;">' +
            '<div style="background:#070B3A;color:#fff;border-radius:50%;width:24px;height:24px;display:flex;align-items:center;justify-content:center;font-weight:bold;font-size:11px;">' +
            esc(h.charAt(0).toUpperCase()) + '</div>' +
            '<span class="fw-bold small text-dark">' + (withAt ? '@' : '') + esc(h) + '</span>' +
            (name && name !== h ? '<span class="small text-muted">' + esc(name) + '</span>' : '') +
            '</div>';
    }

    window.WrPeopleSuggest = { values: values, lookup: lookup, menuItem: menuItem };
})();
