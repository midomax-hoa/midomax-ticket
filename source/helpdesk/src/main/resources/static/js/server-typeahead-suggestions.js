/*
 * Gợi ý tìm kiếm từ server (tối đa 10 kết quả) cho mọi ô tìm trong hệ thống.
 *
 * Gắn: <input data-typeahead="/duong-dan/api/suggest"> — tự nhận khi trang tải; ô sinh sau (trong modal)
 * gọi KTypeahead.bind(input). Server trả JSON {items:[{id,title,subtitle,badge,url}], more:boolean}.
 *
 * Chọn 1 gợi ý: có url → mở trang đó; không có url (hoặc data-typeahead-mode="pick") → phát sự kiện
 * "typeahead:select" trên ô (event.detail = item) để trang tự xử lý (mở modal, điền ô...).
 * Enter khi chưa chọn gợi ý nào → để form chạy như cũ (tìm đầy đủ trên server).
 * Tham số thêm: data-typeahead-min (số ký tự tối thiểu, mặc định 1), data-typeahead-extra="#idSelect,..."
 * (gửi kèm giá trị các ô lọc khác theo name/id của chúng).
 * Dựng DOM bằng textContent — không chèn HTML từ dữ liệu người dùng.
 */
(function () {
    'use strict';
    var DELAY = 250, uid = 0;

    function el(tag, cls, text) {
        var e = document.createElement(tag);
        if (cls) e.className = cls;
        if (text != null) e.textContent = text;
        return e;
    }

    /** Bỏ dấu từng ký tự (giữ nguyên độ dài chuỗi để vị trí khớp trùng với chuỗi gốc). */
    function fold(s) {
        return Array.prototype.map.call(s, function (ch) {
            var base = ch.normalize ? ch.normalize('NFD').charAt(0) : ch;
            return base === 'đ' || base === 'Đ' ? 'd' : base.toLowerCase();
        }).join('');
    }

    /** Tô đậm đoạn khớp từ khoá (không phân biệt hoa thường và dấu: "may in" tô "Máy in"), chỉ dùng text node. */
    function highlight(target, text, q) {
        var i = q ? fold(text).indexOf(fold(q)) : -1;
        if (i < 0) { target.textContent = text; return; }
        target.appendChild(document.createTextNode(text.slice(0, i)));
        target.appendChild(el('mark', null, text.slice(i, i + q.length)));
        target.appendChild(document.createTextNode(text.slice(i + q.length)));
    }

    function bind(input) {
        if (!input || input.__kta) return;
        input.__kta = true;
        var url = input.getAttribute('data-typeahead');
        var pickMode = input.getAttribute('data-typeahead-mode') === 'pick';
        var min = parseInt(input.getAttribute('data-typeahead-min') || '1', 10);
        var listId = 'kta-list-' + (++uid);
        var box = el('div', 'kta-box');
        var list = el('ul', 'kta-list');
        var foot = el('div', 'kta-foot');
        list.id = listId;
        list.setAttribute('role', 'listbox');
        box.appendChild(list);
        box.appendChild(foot);
        box.hidden = true;
        document.body.appendChild(box);
        input.setAttribute('role', 'combobox');
        input.setAttribute('aria-autocomplete', 'list');
        input.setAttribute('aria-controls', listId);
        input.setAttribute('aria-expanded', 'false');
        input.setAttribute('autocomplete', 'off');

        var items = [], active = -1, timer = null, ctrl = null, lastQ = null;

        function place() {
            var r = input.getBoundingClientRect();
            box.style.left = Math.max(8, r.left) + 'px';
            box.style.top = (r.bottom + 4) + 'px';
            box.style.width = Math.max(r.width, 300) + 'px';
        }
        // Kết quả về muộn sau khi đã rời ô tìm thì không bật khung lên nữa (tránh khung lơ lửng)
        function open() { if (document.activeElement !== input) return; place(); box.hidden = false; input.setAttribute('aria-expanded', 'true'); }
        function close() {
            box.hidden = true; active = -1;
            input.setAttribute('aria-expanded', 'false');
            input.removeAttribute('aria-activedescendant');
        }
        function setActive(i) {
            var lis = list.children;
            if (active >= 0 && lis[active]) lis[active].classList.remove('is-active');
            active = i;
            if (i >= 0 && lis[i]) {
                lis[i].classList.add('is-active');
                lis[i].scrollIntoView({ block: 'nearest' });
                input.setAttribute('aria-activedescendant', lis[i].id);
            }
        }
        function message(text, cls) {
            list.textContent = ''; items = [];
            list.appendChild(el('li', 'kta-msg ' + (cls || ''), text));
            foot.textContent = '';
            open();
        }
        function render(data, q) {
            items = (data && data.items) || [];
            list.textContent = ''; active = -1;
            if (!items.length) { message('Không có kết quả khớp "' + q + '"'); return; }
            items.forEach(function (it, i) {
                var li = el('li', 'kta-item');
                li.id = listId + '-' + i;
                li.setAttribute('role', 'option');
                var main = el('div', 'kta-main'), title = el('div', 'kta-title');
                highlight(title, String(it.title || ''), q);
                main.appendChild(title);
                if (it.subtitle) main.appendChild(el('div', 'kta-sub', String(it.subtitle)));
                li.appendChild(main);
                if (it.badge) li.appendChild(el('span', 'kta-badge', String(it.badge)));
                li.addEventListener('mousedown', function (e) { e.preventDefault(); choose(i); });
                li.addEventListener('mousemove', function () { if (active !== i) setActive(i); });
                list.appendChild(li);
            });
            var hasForm = !!input.form && !pickMode;
            foot.textContent = data.more
                ? 'Hiện 10 kết quả đầu — gõ thêm để lọc' + (hasForm ? ', hoặc Enter để xem tất cả' : '')
                : (hasForm ? '↑↓ chọn · Enter mở · Enter khi chưa chọn = tìm tất cả' : '↑↓ chọn · Enter để chọn');
            open();
        }
        function choose(i) {
            var it = items[i];
            if (!it) return;
            close();
            if (it.url && !pickMode) { window.location.href = it.url; return; }
            input.dispatchEvent(new CustomEvent('typeahead:select', { detail: it, bubbles: true }));
        }
        function extraParams(params) {
            var sel = input.getAttribute('data-typeahead-extra');
            if (!sel) return;
            document.querySelectorAll(sel).forEach(function (f) {
                if (f.value) params.set(f.name || f.id, f.value);
            });
        }
        function search() {
            var q = input.value.trim();
            if (q.length < min) { lastQ = null; close(); return; }
            if (q === lastQ && !box.hidden) return;
            lastQ = q;
            if (ctrl) ctrl.abort();
            ctrl = window.AbortController ? new AbortController() : null;
            var params = new URLSearchParams({ q: q });
            extraParams(params);
            message('Đang tìm…', 'is-loading');
            fetch(url + (url.indexOf('?') < 0 ? '?' : '&') + params.toString(),
                { headers: { 'Accept': 'application/json' }, signal: ctrl ? ctrl.signal : undefined })
                .then(function (res) { return res.ok ? res.json() : Promise.reject(new Error('HTTP ' + res.status)); })
                .then(function (data) { if (input.value.trim() === q) render(data, q); })
                .catch(function (e) { if (e.name !== 'AbortError') message('Không tìm được, vui lòng thử lại.', 'is-error'); });
        }

        input.addEventListener('input', function () { clearTimeout(timer); timer = setTimeout(search, DELAY); });
        input.addEventListener('focus', function () { if (input.value.trim().length >= min && items.length) open(); });
        input.addEventListener('blur', function () { clearTimeout(timer); setTimeout(close, 120); });
        input.addEventListener('keydown', function (e) {
            if (box.hidden) {
                if (e.key === 'ArrowDown' && input.value.trim().length >= min) { lastQ = null; search(); e.preventDefault(); }
                return;
            }
            if (e.key === 'ArrowDown') { setActive(Math.min(items.length - 1, active + 1)); e.preventDefault(); }
            else if (e.key === 'ArrowUp') { setActive(Math.max(0, active - 1)); e.preventDefault(); }
            else if (e.key === 'Enter' && active >= 0) { e.preventDefault(); choose(active); }
            else if (e.key === 'Enter' && pickMode) { e.preventDefault(); }
            else if (e.key === 'Escape') { close(); e.stopPropagation(); }
        });
        window.addEventListener('resize', function () { if (!box.hidden) place(); });
        window.addEventListener('scroll', function () { if (!box.hidden) place(); }, true);
    }

    window.KTypeahead = { bind: bind };
    function init() { document.querySelectorAll('input[data-typeahead]').forEach(bind); }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
