/*
 * Bảng Công cụ dụng cụ: bấm vào mã kiểm kê hoặc tên người được giao (.asset-quick-open)
 * -> popup thông tin tài sản + toàn bộ nút thao tác, khỏi phải kéo bảng sang cột cuối.
 * Nút trong popup chỉ "bấm hộ" nút gốc ở cột Thao tác của đúng hàng đó, nên hành vi giữ nguyên.
 */
(function () {
    var SKIP = { 'Chọn để bàn giao': 1, 'STT': 1, 'Thao tác': 1, 'Mã kiểm kê': 1 };
    var modalEl = null;

    function ensureModal() {
        if (modalEl) return modalEl;
        modalEl = document.createElement('div');
        modalEl.className = 'modal fade';
        modalEl.id = 'assetQuickModal';
        modalEl.tabIndex = -1;
        modalEl.setAttribute('aria-labelledby', 'aqTitle');
        modalEl.innerHTML = '<div class="modal-dialog modal-dialog-centered modal-dialog-scrollable"><div class="modal-content border-0 shadow-lg">'
            + '<div class="modal-header"><h5 class="modal-title fw-bold mb-0" id="aqTitle"></h5>'
            + '<button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Đóng"></button></div>'
            + '<div class="modal-body"><dl class="aq-info" id="aqInfo"></dl><div class="aq-actions" id="aqActions"></div></div>'
            + '</div></div>';
        document.body.appendChild(modalEl);
        return modalEl;
    }

    // Mỗi dòng hiển thị trong ô (vd. tên / phòng ban) nối bằng " · "
    function cellText(td) {
        return (td.innerText || td.textContent || '').split('\n')
            .map(function (s) { return s.replace(/\s+/g, ' ').trim(); })
            .filter(Boolean).join(' · ');
    }

    // Đóng popup xong mới bấm nút gốc, tránh hai modal chồng nhau / mất focus
    function runAfterClose(fn) {
        modalEl.addEventListener('hidden.bs.modal', function once() {
            modalEl.removeEventListener('hidden.bs.modal', once);
            fn();
        });
        bootstrap.Modal.getInstance(modalEl).hide();
    }

    function addAction(box, iconHtml, label, btnClass, target) {
        var b = document.createElement('button');
        b.type = 'button';
        b.className = 'btn ' + btnClass;
        b.innerHTML = iconHtml;
        b.appendChild(document.createTextNode(' ' + label));
        b.addEventListener('click', function () { runAfterClose(function () { target.click(); }); });
        box.appendChild(b);
    }

    function open(tr) {
        ensureModal();
        var codeCell = tr.querySelector('td[data-label="Mã kiểm kê"]');
        document.getElementById('aqTitle').textContent = codeCell ? cellText(codeCell) : 'Tài sản';

        var info = document.getElementById('aqInfo');
        info.innerHTML = '';
        tr.querySelectorAll('td[data-label]').forEach(function (td) {
            var label = td.getAttribute('data-label');
            if (SKIP[label]) return;
            var val = cellText(td).replace(/( · )?\s*Xem BBBG$/, '');
            var dt = document.createElement('dt'); dt.textContent = label;
            var dd = document.createElement('dd'); dd.textContent = val || '—';
            info.append(dt, dd);
        });

        var box = document.getElementById('aqActions');
        box.innerHTML = '';
        var bbbg = tr.querySelector('.ho-view-link');
        if (bbbg) addAction(box, '<i class="fa-solid fa-file-signature"></i>', 'Xem BBBG / thu hồi', 'btn-outline-danger', bbbg);
        tr.querySelectorAll('.cell-actions .btn-group > button').forEach(function (orig) {
            var icon = orig.querySelector('i');
            var badge = orig.querySelector('.badge');
            var label = (orig.getAttribute('title') || '') + (badge ? ' (' + badge.textContent.trim() + ')' : '');
            var cls = (orig.className.match(/btn-outline-\w+/) || ['btn-outline-secondary'])[0];
            addAction(box, icon ? icon.outerHTML : '', label, cls, orig);
        });

        bootstrap.Modal.getOrCreateInstance(modalEl).show();
    }

    document.addEventListener('click', function (e) {
        var btn = e.target.closest('.asset-quick-open');
        if (!btn) return;
        var tr = btn.closest('tr');
        if (tr) open(tr);
    });
})();
