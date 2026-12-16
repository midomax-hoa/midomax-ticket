/*
 * Xem biên bản bàn giao / thu hồi của MỘT máy (chỉ xem), mở từ link "Xem BBBG / thu hồi"
 * dưới tên người được giao trong bảng Công cụ dụng cụ.
 * Dữ liệu: GET /assets/handover-records/asset/{assetId} -> danh sách Row (JSON).
 * Cần: bootstrap, escDoc(), openDocViewer() đã có sẵn trong asset-management.html.
 */
(function () {
    var rows = [];
    var filter = 'ALL';

    function esc(s) { return window.escDoc ? window.escDoc(s) : String(s == null ? '' : s); }

    function renderItem(r) {
        var thumb = r.image && r.filePath
            ? '<button type="button" class="hoa-thumb" data-hoa-img="' + esc(r.filePath) + '" data-hoa-title="' + esc(r.typeLabel) + '">'
              + '<img src="' + esc(r.filePath) + '" alt="" style="width:100%;height:100%;object-fit:cover;border-radius:10px"></button>'
            : '<a class="hoa-thumb" href="' + esc(r.filePath || '#') + '" target="_blank" rel="noopener"><i class="fa-solid fa-file-pdf"></i></a>';
        var acts = [];
        if (r.filePath) {
            acts.push('<a class="btn btn-sm btn-outline-secondary" href="' + esc(r.filePath) + '" target="_blank" rel="noopener">'
                + '<i class="fa-solid fa-paperclip me-1"></i>File</a>');
        }
        if (r.signRequestId) {
            acts.push('<a class="btn btn-sm btn-outline-secondary" href="/asset-sign/' + encodeURIComponent(r.signRequestId) + '/preview" target="_blank" rel="noopener">'
                + '<i class="fa-solid fa-eye me-1"></i>Xem</a>');
        }
        if (r.signedPdfReady) {
            acts.push('<a class="btn btn-sm btn-outline-danger" href="/asset-sign/' + encodeURIComponent(r.signRequestId) + '/pdf" target="_blank" rel="noopener">'
                + '<i class="fa-solid fa-file-pdf me-1"></i>PDF đã ký</a>');
        }
        if (r.ticketId) {
            acts.push('<span class="btn btn-sm btn-light disabled">Ticket #' + esc(r.ticketId) + '</span>');
        }
        return '<div class="hoa-item">' + thumb + '<div class="hoa-body">'
            + '<div class="hoa-head"><span class="hoa-type ' + esc(r.docType) + '">' + esc(r.typeLabel) + '</span>'
            + '<span class="hoa-status ' + esc(r.statusCode) + '">' + esc(r.statusLabel) + '</span></div>'
            + '<div class="fw-semibold">' + esc(r.person || '—') + '</div>'
            + '<div class="hoa-meta">' + (r.docDateStr ? 'Ngày biên bản: ' + esc(r.docDateStr) + ' · ' : '')
            + 'Tạo lúc: ' + esc(r.timeStr || '—') + (r.personEmail ? ' · ' + esc(r.personEmail) : '') + '</div>'
            + (r.note ? '<div class="hoa-meta">' + esc(r.note) + '</div>' : '')
            + (acts.length ? '<div class="hoa-actions">' + acts.join('') + '</div>' : '')
            + '</div></div>';
    }

    function render() {
        var list = document.getElementById('hoaList');
        var counts = { ALL: rows.length, HANDOVER: 0, RECLAIM: 0 };
        rows.forEach(function (r) { if (counts[r.docType] != null) counts[r.docType]++; });
        Object.keys(counts).forEach(function (k) {
            var el = document.getElementById(k === 'ALL' ? 'hoaCntAll' : 'hoaCnt' + k);
            if (el) el.textContent = counts[k];
        });
        document.querySelectorAll('#handoverOfAssetModal [data-hoa-type]').forEach(function (b) {
            b.classList.toggle('on', b.getAttribute('data-hoa-type') === filter);
        });
        var shown = rows.filter(function (r) { return filter === 'ALL' || r.docType === filter; });
        list.innerHTML = shown.length ? shown.map(renderItem).join('')
            : '<div class="text-center py-4 text-muted"><i class="fa-solid fa-file-circle-question fs-2 mb-2 d-block"></i>'
              + 'Máy này chưa có biên bản ' + (filter === 'RECLAIM' ? 'thu hồi' : filter === 'HANDOVER' ? 'bàn giao' : 'bàn giao / thu hồi') + ' nào.</div>';
    }

    window.openHandoverOfAsset = function (assetId, code, person) {
        filter = 'ALL';
        rows = [];
        document.getElementById('hoaSub').textContent = (code || 'Tài sản') + (person ? ' · đang giao cho ' + person : '');
        document.getElementById('hoaList').innerHTML = '<div class="text-center py-4 text-muted"><div class="spinner-border text-danger mb-2"></div>'
            + '<p class="mb-0">Đang tải biên bản...</p></div>';
        bootstrap.Modal.getOrCreateInstance(document.getElementById('handoverOfAssetModal')).show();
        fetch('/assets/handover-records/asset/' + encodeURIComponent(assetId), { headers: { 'Accept': 'application/json' } })
            .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
            .then(function (data) { rows = Array.isArray(data) ? data : []; render(); })
            .catch(function () {
                document.getElementById('hoaList').innerHTML = '<div class="text-danger text-center py-4">Không tải được biên bản của máy này.</div>';
            });
    };

    document.addEventListener('click', function (e) {
        var tab = e.target.closest('#handoverOfAssetModal [data-hoa-type]');
        if (tab) { filter = tab.getAttribute('data-hoa-type'); render(); return; }
        var img = e.target.closest('#handoverOfAssetModal [data-hoa-img]');
        if (img && window.openDocViewer) window.openDocViewer(img.getAttribute('data-hoa-img'), img.getAttribute('data-hoa-title'));
    });
})();
