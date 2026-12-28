/*
 * Dải "Nhận việc / Từ chối" trong popup chi tiết công việc (window.WrAccept):
 * - Người được giao: 2 nút; Từ chối mở ô ghi lý do ngay tại chỗ (bắt buộc). Đã từ chối vẫn nhận lại được.
 * - Người giao / người khác: thấy đang chờ ai nhận, hoặc ai từ chối và vì sao (người giao có nút Giao lại).
 * POST /work-reports/api/{id}/respond. Cần: WrUi, WrDetail.
 */
(function () {
    'use strict';
    var box = document.getElementById('detailAccept');
    if (!box) return;
    var U = window.WrUi, esc = U.esc, reportId = null;

    function same(a, me) { return !!a && U.handle(a).toLowerCase() === me; }

    function render(r, me) {
        var mine = same(r.assignee, me), declined = r.acceptState === 'DECLINED';
        // Tải lại đúng việc đang gõ dở lý do (vd vừa tick checklist) → giữ ô đang gõ
        if (reportId === r.id && mine && r.acceptState === 'PENDING' && box.querySelector('textarea')) return;
        reportId = r.id;
        box.className = 'wr-banner wr-accept ' + (r.acceptState ? (declined ? 'no' : 'wait') : 'd-none');
        if (!r.acceptState) { box.innerHTML = ''; return; }
        var name = '<b>' + esc(U.nameOf(r.assignee)) + '</b>', giver = r.assignedBy || r.createdBy;
        var text = declined
            ? (mine ? 'Bạn đã từ chối việc này' : name + ' từ chối nhận việc') + ': ' + esc(r.declineReason)
            : (mine ? '<b>' + esc(U.nameOf(giver)) + '</b> giao việc này cho bạn.' : 'Đang chờ ' + name + ' nhận việc.');
        var buttons = '';
        if (mine) {
            buttons = '<button type="button" class="btn btn-sm btn-success" data-accept="yes">' + (declined ? 'Nhận lại việc' : 'Nhận việc') + '</button>' +
                (declined ? '' : '<button type="button" class="btn btn-sm btn-outline-light" data-accept="ask">Từ chối</button>');
        } else if (declined && (same(r.createdBy, me) || same(r.assignedBy, me))) {
            buttons = '<button type="button" class="btn btn-sm btn-light" data-wr-act="assign">Giao lại</button>';
        }
        box.innerHTML = '<i class="' + (declined ? 'fa-solid fa-ban' : 'fa-regular fa-hourglass-half') + '"></i><span class="grow">' + text + '</span>' + buttons;
    }

    function askReason() {
        box.innerHTML = '<form class="grow"><textarea class="wr-d-input" rows="2" maxlength="500" required ' +
            'placeholder="Lý do từ chối (bắt buộc) — người giao việc sẽ nhận được" aria-label="Lý do từ chối"></textarea>' +
            '<div class="wr-accept-act"><button type="submit" class="btn btn-sm btn-danger">Gửi từ chối</button>' +
            '<button type="button" class="btn btn-sm btn-outline-light" data-accept="cancel">Huỷ</button></div></form>';
        box.querySelector('textarea').focus();
    }

    function refresh() { box.innerHTML = ''; return window.WrDetail.show(reportId); }

    function send(accept, reason) {
        box.querySelectorAll('button').forEach(function (b) { b.disabled = true; });
        U.post('/work-reports/api/' + Number(reportId) + '/respond', { accept: accept, reason: reason || '' })
            .then(function (res) { if (!res.ok) throw new Error('HTTP ' + res.status); return res.json(); })
            .then(function (d) {
                if (d.status !== 'success') alert(d.message);
                window.WrDetail.markDirty();
                return refresh();
            })
            .catch(function (err) {
                console.error(err);
                alert('Lỗi kết nối, chưa gửi được!');
                box.querySelectorAll('button').forEach(function (b) { b.disabled = false; });
            });
    }

    box.addEventListener('click', function (e) {
        var b = e.target.closest('[data-accept]');
        if (!b) return;
        var kind = b.getAttribute('data-accept');
        if (kind === 'yes') send(true);
        else if (kind === 'ask') askReason();
        else refresh();
    });
    box.addEventListener('submit', function (e) {
        e.preventDefault();
        var area = box.querySelector('textarea'), reason = area.value.trim();
        if (!reason) { area.value = ''; area.reportValidity(); return; }
        send(false, reason);
    });
    box.addEventListener('keydown', function (e) {
        if (e.key === 'Escape' && box.querySelector('textarea')) { e.stopPropagation(); refresh(); } // chỉ đóng ô lý do
    });

    window.WrAccept = {
        render: render,
        /** Nhãn nhỏ cạnh tên việc con trong popup. */
        tag: function (k) {
            if (!k.acceptState) return '';
            var no = k.acceptState === 'DECLINED';
            return '<span class="wr-acc' + (no ? ' no' : '') + '"' + (no ? ' title="Lý do: ' + esc(k.declineReason) + '"' : '') + '>' + (no ? 'Từ chối' : 'Chờ nhận') + '</span>';
        }
    };
})();
