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

    /** Dòng menu: avatar + họ tên + tài khoản (chữ sẽ được chèn vào ô), đã escape. */
    function menuItem(item, withAt) {
        var h = item.original.value, name = item.original.key || h;
        return '<div class="mention-item" style="padding:4px 8px;display:flex;align-items:center;gap:8px;">' +
            '<div style="background:#070B3A;color:#fff;border-radius:50%;width:24px;height:24px;display:flex;align-items:center;justify-content:center;font-weight:bold;font-size:11px;">' +
            esc(window.WrUi.initialOf(h)) + '</div>' +
            '<span class="fw-bold small text-dark">' + esc(name) + '</span>' +
            (name !== h || withAt ? '<span class="small text-muted">' + (withAt ? '@' : '') + esc(h) + '</span>' : '') +
            '</div>';
    }

    /**
     * Đọc ô "@người" khi thêm việc con nhanh: người đầu phụ trách, những người sau theo dõi.
     * Trả {assignee?, watchers?} (rỗng = để server giao cho người phụ trách việc cha); có tên lạ thì báo và trả null.
     */
    function readPicked(input) {
        var typed = window.cleanMentionList(input.value);
        var all = (window.allAssigneeNames || []).map(String);
        var known = all.map(function (n) { return n.toLowerCase(); });
        var unknown = typed.filter(function (n) { return known.indexOf(n.toLowerCase()) < 0; })[0];
        // Gõ tay "@TIN" thì gửi đúng tên tài khoản "tin", không tạo ra một người phụ trách khác chỉ vì viết hoa
        var names = typed.map(function (n) { return all[known.indexOf(n.toLowerCase())]; });
        if (unknown) {
            alert('Không tìm thấy người tên "' + unknown + '". Gõ @ để chọn từ danh sách.');
            input.focus();
            return null;
        }
        var picked = {};
        if (names.length) picked.assignee = names[0];
        if (names.length > 1) picked.watchers = names.slice(1).join(',');
        return picked;
    }

    window.WrPeopleSuggest = { values: values, lookup: lookup, menuItem: menuItem, readPicked: readPicked };
})();
