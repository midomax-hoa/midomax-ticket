/*
 * Giữ người dùng Ở LẠI popup chi tiết công việc sau mỗi thao tác (window.WrDetailFlow):
 * - Đổi trạng thái / tick việc con: lưu ngay; nếu cần giải trình trễ hạn thì tạm ẩn popup để hiện hộp giải trình,
 *   gửi xong (hoặc Huỷ) là popup tự mở lại với dữ liệu mới. Danh sách phía sau tải lại khi đóng popup.
 * - Giao lại / Đổi timeline / Thêm việc con: các hộp này lưu xong sẽ tải lại trang → nhớ id popup trong
 *   sessionStorage để mở lại sau khi tải; bấm Huỷ thì mở lại popup ngay.
 * Cần: WrDetail (work-report-task-detail-modal.js), promptDelayReasonIfNeeded + isTaskOverdue (work-reports.html).
 */
(function () {
    'use strict';
    var KEY = 'wrReopenDetail', MAX_AGE_MS = 60000;
    var D = window.WrDetail;
    if (!D) return;

    function reopen(id) { D.setReturning(false); return D.show(id); }

    function save(id, status, reason) {
        var data = { id: id, status: status };
        if (reason) data.delayReason = reason;
        return window.WrUi.post('/work-reports/update-inline', data)
            .then(function (res) { return res.text(); })
            .then(function (t) {
                if (t === 'success') { D.markDirty(); return; }
                alert(t && t.indexOf('error: ') === 0 ? t.slice(7) : 'Lỗi khi cập nhật trạng thái!');
            })
            .catch(function () { alert('Lỗi kết nối khi cập nhật trạng thái!'); });
    }

    /** Đổi trạng thái {@code rep} sang {@code next}, xong thì hiện lại popup {@code viewId}. */
    function changeStatus(rep, next, viewId) {
        var due = rep.effectiveDueDate || rep.dueDate;
        due = due ? String(due).replace('T', ' ').slice(0, 16) : '';
        var needReason = next === 'COMPLETED' && typeof window.isTaskOverdue === 'function' && window.isTaskOverdue(due, null);
        var run = function () {
            var answered = false, saving = null;
            // Có hộp giải trình: chỉ mở lại popup khi hộp đó ĐÃ ĐÓNG HẲN (mở chồng lúc đang đóng làm kẹt modal)
            var delayEl = needReason ? document.getElementById('delayExplanationModal') : null;
            var delayClosed = !delayEl ? Promise.resolve() : new Promise(function (done) {
                delayEl.addEventListener('hidden.bs.modal', function () { done(); }, { once: true });
            });
            window.promptDelayReasonIfNeeded(rep.id, next, next === 'COMPLETED' ? 100 : 0, due, rep.delayReason || '', function (reason) {
                answered = true;
                saving = save(rep.id, next, reason);
            });
            delayClosed.then(function () {
                // Huỷ giải trình → không lưu gì, quay lại popup; gửi giải trình → chờ lưu xong rồi quay lại
                return (answered ? saving : Promise.resolve()).then(function () { return reopen(viewId); });
            });
        };
        if (needReason) { D.setReturning(true); D.hideThen(run); } else run();
    }

    /** Mở hộp {@code modalId} (qua {@code openFn}) thay popup; hộp đó lưu xong tải lại trang → popup tự mở lại. */
    function via(modalId, viewId, openFn) {
        try { sessionStorage.setItem(KEY, JSON.stringify({ id: viewId, t: Date.now() })); } catch (e) { /* storage bị chặn */ }
        var target = document.getElementById(modalId);
        D.setReturning(true);
        D.hideThen(function () {
            openFn();
            if (target) target.addEventListener('hidden.bs.modal', function () {
                try { sessionStorage.removeItem(KEY); } catch (e) { /* bỏ qua */ }
                setTimeout(function () { reopen(viewId); }, 0); // Huỷ → quay lại popup
            }, { once: true });
        });
    }

    window.WrDetailFlow = { changeStatus: changeStatus, via: via };

    // Trang vừa tải lại sau khi lưu từ hộp giao việc / đổi hạn / thêm việc con → mở lại popup đang xem dở
    try {
        var saved = JSON.parse(sessionStorage.getItem(KEY) || 'null');
        sessionStorage.removeItem(KEY);
        if (saved && saved.id && Date.now() - saved.t < MAX_AGE_MS) window.openTaskDetailModal(saved.id);
    } catch (e) { /* bỏ qua */ }
})();
