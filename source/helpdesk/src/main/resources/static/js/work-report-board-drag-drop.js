/*
 * Kéo-thả thẻ trên chế độ BẢNG của trang Báo cáo công việc (thư viện SortableJS, MIT) — kiểu Trello:
 * - Kéo sang cột khác TRẠNG THÁI (vd vào cột "Hoàn thành" hoặc kéo ngược về "Đang làm") → đổi trạng thái qua
 *   POST /work-reports/update-inline {id, status} — cùng endpoint, cùng luật với chế độ Danh sách
 *   (server tự chặn hoàn thành khi còn việc con chưa xong; quá hạn thì hỏi lý do qua promptDelayReasonIfNeeded).
 * - Sau đó lưu cột + thứ tự thẻ qua POST /work-reports/board/move {id, columnId, order}.
 * - Kéo trong cùng cột / sang cột cùng trạng thái chỉ lưu vị trí.
 * - Ô ĐÁNH GIÁ (.wr-col-body[data-review]): chỉ nhận việc đã hoàn thành, không đổi trạng thái; server chỉ cho
 *   người tạo việc / Admin đánh giá, bị từ chối thì thẻ quay về chỗ cũ.
 * Bảng của một công việc (#wrBoard[data-task]): thẻ gồm việc cha + việc con; lưu xong thì lấy lại thẻ từ server
 * vì tiến độ / trạng thái việc cha tự tính theo việc con.
 * Người dùng huỷ hộp thoại hoặc server từ chối đổi trạng thái thì thẻ tự quay về chỗ cũ.
 */
(function () {
    'use strict';
    var board = document.getElementById('wrBoard');
    if (!board || !window.Sortable) return;

    function statusOf(s) {
        s = (s || 'PLANNING').toUpperCase();
        return s === 'PLANNING' || s === 'COMPLETED' ? s : 'PROGRESS';
    }

    function post(url, params) {
        return fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: new URLSearchParams(params).toString()
        });
    }

    /** Cập nhật số đếm cột + ô "Kéo thẻ vào đây" sau mỗi lần di chuyển. */
    function refreshColumns() {
        board.querySelectorAll('.wr-col').forEach(function (col) {
            var body = col.querySelector('.wr-col-body');
            var n = body.querySelectorAll('.wr-card').length;
            var countEl = col.querySelector('.wr-count');
            var hidden = parseInt(countEl.getAttribute('data-hidden') || '0', 10);
            countEl.textContent = n + hidden;
            body.classList.toggle('is-empty', n === 0);
        });
    }
    window.WrBoard = { refreshColumns: refreshColumns, post: post };

    var TASK_ID = board.getAttribute('data-task');
    var refreshSeq = 0;
    /** Lấy lại thẻ + thanh tên việc từ server, thay tại chỗ (giữ vị trí cuộn, không tải lại trang). */
    function refreshTaskBoard() {
        if (!TASK_ID) return;
        var seq = ++refreshSeq;
        fetch(window.location.href).then(function (res) { return res.ok ? res.text() : Promise.reject(new Error('HTTP ' + res.status)); })
            .then(function (html) {
                // Đang kéo / đang lưu thẻ khác thì thôi: lần lưu sau sẽ làm mới
                if (seq !== refreshSeq || justDragged || board.querySelector('.is-saving')) return;
                var doc = new DOMParser().parseFromString(html, 'text/html');
                var fresh = doc.querySelectorAll('#wrBoard .wr-col-body'), bodies = board.querySelectorAll('.wr-col-body');
                if (fresh.length !== bodies.length) { window.location.reload(); return; } // người khác vừa thêm / xoá cột
                bodies.forEach(function (body, i) { body.replaceChildren.apply(body, Array.prototype.slice.call(fresh[i].childNodes)); });
                var bar = document.getElementById('wrTaskBar'), newBar = doc.getElementById('wrTaskBar');
                if (bar && newBar) bar.replaceWith(newBar);
                refreshColumns();
                var search = document.getElementById('wrSearch');
                if (search) search.dispatchEvent(new Event('input')); // áp lại ô tìm + SLA cho thẻ mới
            })
            .catch(function (e) { console.warn('Chưa làm mới được bảng công việc', e); });
    }

    /** Trả thẻ về đúng vị trí cũ trong cột cũ. */
    function revert(evt) {
        var ref = evt.from.children[evt.oldIndex] || evt.from.querySelector('.wr-empty');
        evt.from.insertBefore(evt.item, ref);
        refreshColumns();
    }

    function flash(card, cls) {
        card.classList.add(cls);
        setTimeout(function () { card.classList.remove(cls); }, 1200);
    }

    function fail(evt, msg) {
        evt.item.classList.remove('is-saving');
        revert(evt);
        flash(evt.item, 'is-error');
        alert(msg);
    }

    /** Lưu cột + thứ tự thẻ trong cột đích. statusChanged: trạng thái vừa đổi xong → lỗi lưu vị trí không trả thẻ về cột cũ. */
    function savePlace(evt, statusChanged) {
        var card = evt.item, colId = evt.to.getAttribute('data-col-id');
        if (!colId) { card.classList.remove('is-saving'); flash(card, 'is-saved'); refreshTaskBoard(); return; }
        var order = Array.prototype.map.call(evt.to.querySelectorAll('.wr-card'), function (c) { return c.getAttribute('data-id'); });
        // Việc cha và việc con sắp thứ tự ở hai bảng khác nhau: không để bảng này ghi đè chỗ của việc cha trên bảng tổng
        if (TASK_ID) {
            var isRoot = card.getAttribute('data-id') === TASK_ID;
            if (isRoot && evt.from === evt.to) { card.classList.remove('is-saving'); refreshTaskBoard(); return; }
            order = isRoot ? [TASK_ID] : order.filter(function (id) { return id !== TASK_ID; });
        }
        post('/work-reports/board/move', { id: card.getAttribute('data-id'), columnId: colId, order: order.join(',') })
            .then(function (res) { return res.json().catch(function () { return {}; }); })
            .then(function (data) {
                card.classList.remove('is-saving');
                if (data.status === 'success') { flash(card, 'is-saved'); setTimeout(refreshTaskBoard, 600); }
                else { if (!statusChanged) revert(evt); flash(card, 'is-error'); alert(data.message || 'Không lưu được vị trí thẻ.'); }
            })
            .catch(function () {
                card.classList.remove('is-saving');
                flash(card, 'is-error');
                alert('Mất kết nối, chưa lưu được vị trí thẻ. Vui lòng tải lại trang.');
            });
    }

    /** Đổi trạng thái (luật nghiệp vụ ở server) rồi mới lưu vị trí. */
    function saveStatus(evt, status, reason) {
        var card = evt.item;
        var params = { id: card.getAttribute('data-id'), status: status };
        if (reason) params.delayReason = reason;
        card.classList.add('is-saving');
        post('/work-reports/update-inline', params)
            .then(function (res) { return res.ok ? res.text() : Promise.reject(new Error('HTTP ' + res.status)); })
            .then(function (data) {
                if (data !== 'success') {
                    fail(evt, typeof data === 'string' && data.indexOf('error: ') === 0 ? data.slice(7) : 'Không đổi được trạng thái, vui lòng thử lại.');
                    return;
                }
                card.setAttribute('data-status', status);
                card.classList.toggle('is-done', status === 'COMPLETED');
                if (reason) card.setAttribute('data-delay', reason);
                // Server đặt 100% khi hoàn thành, mở lại việc đã xong thì hạ về 90% (Đang làm) / 0% — hiện ngay trên thẻ.
                var bar = card.querySelector('.wr-bar i'), label = card.querySelector('.wr-prog b');
                var pct = status === 'COMPLETED' ? 100
                    : (bar && bar.style.width === '100%' ? (status === 'PROGRESS' ? 90 : 0) : null);
                if (bar && pct !== null) {
                    bar.style.width = pct + '%';
                    if (label) label.textContent = pct + '%';
                    bar.parentNode.classList.toggle('is-done', pct === 100);
                }
                savePlace(evt, true);
            })
            .catch(function () { fail(evt, 'Mất kết nối hoặc không có quyền sửa công việc này.'); });
    }

    function onEnd(evt) {
        setTimeout(function () { justDragged = false; }, 0);
        if (evt.from === evt.to && evt.oldIndex === evt.newIndex) return;
        refreshColumns();
        var card = evt.item;
        var status = evt.to.getAttribute('data-status');
        // Ô đánh giá không phải lối tắt để hoàn thành việc: việc chưa xong kéo vào thì trả về
        if (evt.to.getAttribute('data-review') === '1' && statusOf(card.getAttribute('data-status')) !== 'COMPLETED') {
            revert(evt);
            flash(card, 'is-error');
            alert('Chỉ việc đã hoàn thành mới đưa vào ô đánh giá được. Hãy hoàn thành việc trước rồi mới đánh giá.');
            return;
        }
        if (statusOf(card.getAttribute('data-status')) === status) {
            card.classList.add('is-saving');
            savePlace(evt);
            return;
        }
        var answered = false;
        var ask = window.promptDelayReasonIfNeeded;
        if (typeof ask !== 'function') { saveStatus(evt, status, ''); return; }

        ask(card.getAttribute('data-id'), status, status === 'COMPLETED' ? 100 : 0,
            card.getAttribute('data-due') || '', card.getAttribute('data-delay') || '',
            function (reason) { answered = true; saveStatus(evt, status, reason); });

        // Hộp thoại lý do trễ hạn đang mở: nếu đóng mà không gửi thì trả thẻ về cột cũ.
        var modalEl = document.getElementById('delayExplanationModal');
        if (!answered && modalEl) {
            modalEl.addEventListener('hidden.bs.modal', function () {
                setTimeout(function () { if (!answered) revert(evt); }, 0);
            }, { once: true });
        }
    }

    board.querySelectorAll('.wr-col').forEach(function (col) {
        var countEl = col.querySelector('.wr-count');
        var shown = col.querySelectorAll('.wr-card').length;
        countEl.setAttribute('data-hidden', String(parseInt(countEl.textContent, 10) - shown));
    });

    // Vừa kéo xong thì chuột nhả ra có thể sinh "click" → chặn để không mở nhầm hộp chi tiết.
    var justDragged = false;
    board.addEventListener('click', function (e) {
        if (!justDragged) return;
        e.stopPropagation();
        e.preventDefault();
    }, true);

    board.querySelectorAll('.wr-col-body').forEach(function (body) {
        Sortable.create(body, {
            group: 'wr-board',
            // Cột Hoàn thành luôn xếp theo mốc hoàn thành (mới nhất trên) — chỉ nhận thẻ vào, không sắp tay
            sort: body.getAttribute('data-status') !== 'COMPLETED',
            animation: 180,
            draggable: '.wr-card',
            filter: '.is-locked, .wr-empty',   // thẻ cha của người khác: trạng thái tự tính theo việc con
            preventOnFilter: false,            // vẫn cho bấm thẻ khoá để mở chi tiết
            // Kéo bằng sự kiện chuột/cảm ứng thay vì HTML5 drag gốc: nắm ở đâu trên thẻ cũng kéo được
            // (kể cả tên việc là <button> — Firefox không cho kéo gốc từ button); nhích < 5px vẫn tính là bấm.
            forceFallback: true, fallbackTolerance: 5, fallbackOnBody: true,
            delayOnTouchOnly: true, delay: 180,           // điện thoại: giữ 0,18s mới kéo, tránh lẫn với cuộn
            ghostClass: 'sortable-ghost',
            chosenClass: 'sortable-chosen',
            dragClass: 'sortable-drag',
            onStart: function () { justDragged = true; },
            onEnd: onEnd
        });
    });
})();
