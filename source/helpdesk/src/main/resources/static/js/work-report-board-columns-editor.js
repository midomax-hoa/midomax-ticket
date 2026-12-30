/*
 * Tuỳ biến cột trên chế độ BẢNG (kiểu Trello): thêm cột, đổi tên (bấm đúp tên cột hoặc menu ⋯), xoá cột,
 * kéo tay nắm ⠿ để sắp lại cột, và thêm thẻ nhanh ngay cuối cột. Ô đánh giá (.is-review) là cột loại riêng, luôn xếp sau các cột làm việc.
 * API: /work-reports/board/columns (WorkBoardColumnController) + /work-reports/api/quick-create.
 * Dùng window.WrBoard.post từ work-report-board-drag-drop.js (nạp trước).
 */
(function () {
    'use strict';
    var board = document.getElementById('wrBoard');
    if (!board || !window.WrBoard) return;
    var post = window.WrBoard.post;
    var BASE = '/work-reports/board/columns';

    function json(res) { return res.json().catch(function () { return {}; }); }
    function ok(data, fallback) {
        if (data && data.status === 'success') return true;
        alert((data && data.message) || fallback);
        return false;
    }

    // ===== Đổi tên cột: thay tiêu đề bằng ô nhập, Enter/blur lưu, Esc huỷ =====
    function rename(col) {
        var title = col.querySelector('.wr-col-title');
        if (!title || col.querySelector('.wr-col-rename')) return;
        var old = title.textContent.trim();
        var input = document.createElement('input');
        input.className = 'wr-col-rename';
        input.maxLength = 80;
        input.value = old;
        title.hidden = true;
        title.after(input);
        input.focus();
        input.select();
        var done = false;
        function finish(save) {
            if (done) return;
            done = true;
            var name = input.value.trim();
            input.remove();
            title.hidden = false;
            if (!save || !name || name === old) return;
            title.textContent = name;
            post(BASE + '/' + col.getAttribute('data-col-id') + '/rename', { name: name }).then(json)
                .then(function (d) { if (!ok(d, 'Không đổi được tên cột.')) title.textContent = old; })
                .catch(function () { title.textContent = old; alert('Mất kết nối, chưa đổi được tên cột.'); });
        }
        input.addEventListener('keydown', function (e) {
            if (e.key === 'Enter') { e.preventDefault(); finish(true); }
            if (e.key === 'Escape') finish(false);
        });
        input.addEventListener('blur', function () { finish(true); });
    }

    function remove(col) {
        var name = col.querySelector('.wr-col-title').textContent.trim();
        var ask = col.classList.contains('is-review')
            ? 'Xoá ô đánh giá "' + name + '"?\nCác việc trong ô quay về cột Hoàn thành và mất nhãn đánh giá này, không mất công việc nào.'
            : 'Xoá cột "' + name + '"?\nCác thẻ trong cột sẽ chuyển về cột đầu tiên cùng trạng thái, không mất công việc nào.';
        if (!confirm(ask)) return;
        post(BASE + '/' + col.getAttribute('data-col-id') + '/delete', {}).then(json)
            .then(function (d) { if (ok(d, 'Không xoá được cột.')) location.reload(); })
            .catch(function () { alert('Mất kết nối, chưa xoá được cột.'); });
    }

    board.addEventListener('click', function (e) {
        var act = e.target.closest('[data-col-act]');
        if (act) {
            var col = act.closest('.wr-col');
            if (act.getAttribute('data-col-act') === 'rename') rename(col); else remove(col);
        }
    });
    board.addEventListener('dblclick', function (e) {
        var title = e.target.closest('.wr-col-title');
        var col = title && title.closest('.wr-col[data-col-id]');
        // Tên ô đánh giá = nhãn đánh giá của các việc trong ô: người khác không đổi được (server cũng chặn)
        if (col && col.getAttribute('data-col-id') && !col.hasAttribute('data-no-rename')) rename(col);
    });

    // ===== Thêm cột làm việc / thêm ô đánh giá (.wr-col-new[data-review]) =====
    board.querySelectorAll('.wr-col-new').forEach(function (newBox) {
        var review = newBox.getAttribute('data-review') === '1';
        var newBtn = newBox.querySelector('[data-col-new]');
        var newForm = newBox.querySelector('form');
        function toggleNew(open) {
            newForm.hidden = !open;
            newBtn.hidden = open;
            if (open) newForm.querySelector('input').focus(); else newForm.reset();
        }
        newBtn.addEventListener('click', function () { toggleNew(true); });
        newForm.querySelector('[data-col-new-cancel]').addEventListener('click', function () { toggleNew(false); });
        newForm.addEventListener('keydown', function (e) { if (e.key === 'Escape') toggleNew(false); });
        var busy = false; // chặn bấm / Enter hai lần tạo ra hai cột trùng tên
        newForm.addEventListener('submit', function (e) {
            e.preventDefault();
            var name = newForm.querySelector('input').value.trim();
            if (!name || busy) return;
            busy = true;
            post(BASE, review ? { name: name, review: 'true' } : { name: name, status: newForm.querySelector('select').value }).then(json)
                .then(function (d) { if (ok(d, 'Không thêm được cột.')) location.reload(); else busy = false; })
                .catch(function () { busy = false; alert('Mất kết nối, chưa thêm được cột.'); });
        });
    });

    // ===== Sắp lại cột: kéo tay nắm ⠿ ở đầu cột =====
    if (window.Sortable) {
        Sortable.create(board, {
            draggable: '.wr-col[data-col-id]',
            handle: '.wr-col-grip',
            filter: '.wr-col-new',
            // Ô đánh giá luôn đứng sau cột làm việc: chỉ đổi chỗ cột với cột, ô đánh giá với ô đánh giá
            onMove: function (e) {
                return e.related.classList.contains('wr-col')
                    && e.dragged.classList.contains('is-review') === e.related.classList.contains('is-review');
            },
            animation: 180,
            forceFallback: true, fallbackOnBody: true,
            ghostClass: 'wr-col-ghost',
            onEnd: function (evt) {
                if (evt.oldIndex === evt.newIndex) return;
                var ids = Array.prototype.map.call(board.querySelectorAll('.wr-col[data-col-id]'),
                    function (c) { return c.getAttribute('data-col-id'); }).filter(Boolean);
                post(BASE + '/reorder', { ids: ids.join(',') }).then(json)
                    .then(function (d) { ok(d, 'Không lưu được thứ tự cột.'); })
                    .catch(function () { alert('Mất kết nối, chưa lưu được thứ tự cột.'); });
            }
        });
    }

    // ===== Thêm thẻ nhanh cuối cột (như Trello) =====
    board.querySelectorAll('.wr-col-foot').forEach(function (foot) {
        var form = foot.querySelector('.wr-addcard');
        var btn = foot.querySelector('[data-add-card]');
        if (!form || !btn) return;
        var area = form.querySelector('textarea');
        var col = foot.closest('.wr-col');
        var who = form.querySelector('[data-add-who]'); // chỉ có ở bảng của một công việc: thẻ mới là việc con
        var mentionAttached = false;
        function toggle(open) {
            form.hidden = !open;
            btn.hidden = open;
            if (open && who && !mentionAttached && window.mentionTributeNameList) {
                window.mentionTributeNameList.attach(who);
                mentionAttached = true;
            }
            if (open) area.focus(); else form.reset();
        }
        if (who) who.addEventListener('keydown', function (e) {
            // Đang mở gợi ý @ thì Escape chỉ đóng gợi ý
            if (e.key === 'Escape' && !(window.mentionTributeNameList && window.mentionTributeNameList.isActive)) toggle(false);
        });
        btn.addEventListener('click', function () { toggle(true); });
        form.querySelector('[data-add-cancel]').addEventListener('click', function () { toggle(false); });
        area.addEventListener('keydown', function (e) {
            if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); form.requestSubmit(); }
            if (e.key === 'Escape') toggle(false);
        });
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var title = area.value.trim();
            if (!title || area.disabled) return;
            if (who) { addChild(title); return; }
            var params = { taskTitle: title, status: col.getAttribute('data-status') };
            if (col.getAttribute('data-col-id')) params.boardColumnId = col.getAttribute('data-col-id');
            var project = form.querySelector('[data-quick-project]'); // có khi đang lọc dự án
            if (project) params.projectName = project.value;
            var sprint = form.querySelector('[data-quick-sprint]'); // có khi đang lọc một sprint
            if (sprint) params.sprintId = sprint.value;
            area.disabled = true;
            post('/work-reports/api/quick-create', params).then(json)
                .then(function (d) { if (ok(d, 'Không thêm được thẻ.')) location.reload(); else area.disabled = false; })
                .catch(function () { area.disabled = false; alert('Mất kết nối, chưa thêm được thẻ.'); });
        });

        /** Thẻ mới trên bảng của một công việc = việc con của nó, nằm đúng cột đang thêm. */
        function addChild(title) {
            var picked = window.WrPeopleSuggest.readPicked(who);
            if (!picked) return;
            var status = col.getAttribute('data-status'), pg = form.querySelector('[data-add-progress]');
            var params = Object.assign({ parentId: board.getAttribute('data-task'), taskTitle: title, status: status }, picked);
            if (pg) params.progress = pg.value;
            area.disabled = true;
            post('/work-reports/api/create-subtask', params).then(json).then(function (d) {
                if (!ok(d, 'Không thêm được việc con.')) { area.disabled = false; return; }
                // Mặc định việc nằm ở cột đầu tiên cùng trạng thái; thêm ở cột tự đặt khác thì chuyển nó sang cột đó
                var first = board.querySelector('.wr-col[data-status="' + status + '"]');
                var ids = Array.prototype.map.call(col.querySelectorAll('.wr-card:not(.is-root)'), function (c) { return c.getAttribute('data-id'); });
                var place = first === col ? Promise.resolve()
                    : post('/work-reports/board/move', { id: d.id, columnId: col.getAttribute('data-col-id'), order: ids.concat(d.id).join(',') });
                return place.catch(function () { /* việc đã tạo xong, chỉ chưa nằm đúng cột tự đặt */ }).then(function () { location.reload(); });
            }).catch(function () { area.disabled = false; alert('Mất kết nối, chưa thêm được việc con.'); });
        }
    });
})();
