/*
 * Modal CHI TIẾT CÔNG VIỆC (fragments/work-report-task-detail-modal.html) — đổ dữ liệu từ GET /work-reports/detail/{id}.
 * Checklist / nhật ký lưu ngay trong modal (không đóng); trang tự tải lại khi đóng modal nếu có thay đổi.
 * Bình luận + thả cảm xúc: khung trượt bên hông (work-report-task-comments-drawer-and-reactions.js). Hàm chung: WrUi.
 * Thêm việc con: ô nhập nhanh ngay trong popup. Đổi trạng thái, giao lại, đổi hạn: gọi lại các hàm sẵn có của trang (updateStatusAjax,
 * openInlineAssignModal, openInlineDateModal) nên giữ nguyên luật server + giải trình trễ hạn.
 */
(function () {
    'use strict';
    var modalEl = document.getElementById('taskDetailModal');
    if (!modalEl) return;
    var ME = (modalEl.getAttribute('data-me') || '').toLowerCase();
    var IS_ADMIN = modalEl.getAttribute('data-admin') === 'true';
    var PRI = { URGENT: ['Khẩn cấp', 'p-urgent'], HIGH: ['Cao', 'p-high'], NORMAL: ['Bình thường', 'p-normal'], LOW: ['Thấp', 'p-low'] };
    var STATUS_TEXT = { BACKLOG: 'Backlog', PLANNING: 'Chưa bắt đầu', PROGRESS: 'Đang thực hiện', COMPLETED: 'Hoàn thành' };
    var SLA_CLS = { 'Đúng hạn': 'ok', 'Trễ hẹn': 'late', 'Quá hạn': 'over', 'Chưa kết thúc': 'open' };
    var current = null, dirty = false, returning = false, kidsById = {};

    var U = window.WrUi, esc = U.esc, handle = U.handle, colorOf = U.colorOf, av = U.av, fmt = U.fmt, post = U.post;

    function $(id) { return document.getElementById(id); }
    function slaTag(sla) { return '<span class="wr-sla ' + (SLA_CLS[sla] || 'open') + '">' + esc(sla || 'Chưa kết thúc') + '</span>'; }
    function hideThen(fn) {
        var inst = bootstrap.Modal.getInstance(modalEl);
        if (!inst) return fn();
        modalEl.addEventListener('hidden.bs.modal', function () { fn(); }, { once: true });
        inst.hide();
    }

    function viewOnlyOf(data) { return data.canEdit === false; }

    // ===== Thêm việc con nhanh: tên + @người + tiến độ; để trống người thì giao cho người phụ trách việc cha, hạn theo việc cha =====
    function clearQuickKid() {
        $('detailQuickKidInput').value = $('detailQuickKidWho').value = '';
        $('detailQuickKidPg').value = '0';
    }
    /** Gắn gợi ý "@" ở lần mở đầu tiên: lúc này trang đã tạo xong mentionTributeNameList. */
    var mentionAttached = false;
    function attachQuickKidMention() {
        if (mentionAttached || !window.mentionTributeNameList) return;
        window.mentionTributeNameList.attach($('detailQuickKidWho'));
        mentionAttached = true;
    }
    function toggleQuickKid(open) {
        var wasOpen = !$('detailQuickKidForm').classList.contains('d-none');
        $('detailQuickKidForm').classList.toggle('d-none', !open);
        $('detailQuickKidOpen').classList.toggle('d-none', open);
        if (!(open && wasOpen)) clearQuickKid(); // đang gõ dở mà bấm "Thêm việc con" lần nữa thì giữ chữ
        if (open) {
            attachQuickKidMention();
            $('detailQuickKidForm').scrollIntoView({ block: 'center' }); // mở từ cột Thao tác thì ô nằm dưới tầm nhìn
            $('detailQuickKidInput').focus();
        }
    }
    $('detailQuickKidOpen').addEventListener('click', function () { toggleQuickKid(true); });
    $('detailQuickKidClose').addEventListener('click', function () { toggleQuickKid(false); });
    $('detailQuickKidForm').addEventListener('keydown', function (e) {
        if (e.key === 'Escape') { e.stopPropagation(); toggleQuickKid(false); $('detailQuickKidOpen').focus(); } // chỉ đóng ô, không đóng popup
        else if (e.key === 'Enter' && e.target === $('detailQuickKidPg')) { e.preventDefault(); this.requestSubmit(); }
    });
    $('detailQuickKidWho').addEventListener('keydown', function (e) {
        // Đang mở gợi ý @ thì Escape chỉ đóng gợi ý
        if (e.key === 'Escape' && window.mentionTributeNameList && window.mentionTributeNameList.isActive) e.stopPropagation();
    });
    $('detailQuickKidForm').addEventListener('submit', function (e) {
        e.preventDefault();
        var input = $('detailQuickKidInput'), title = input.value.trim();
        if (!current || !title || input.disabled) return;
        var picked = window.WrPeopleSuggest.readPicked($('detailQuickKidWho'));
        if (!picked) return;
        var body = Object.assign({ parentId: current.id, taskTitle: title, status: 'PLANNING', progress: $('detailQuickKidPg').value }, picked);
        input.disabled = true;
        post('/work-reports/api/create-subtask', body)
            .then(function (res) { return res.json(); })
            .then(function (d) {
                if (d.status !== 'success') { alert(d.message || 'Không thêm được việc con!'); return; }
                dirty = true;
                clearQuickKid();
                return load(current.id);
            })
            .catch(function (err) { console.error(err); alert('Lỗi kết nối khi thêm việc con!'); })
            .then(function () { input.disabled = false; input.focus(); }); // giữ ô mở để nhập tiếp
    });

    function render(data) {
        var r = data.report, kids = data.childReports || [], checks = data.subtasks || [];
        if (!current || current.id !== r.id || viewOnlyOf(data)) toggleQuickKid(false); // sang việc khác thì đóng ô thêm nhanh
        current = r;
        kidsById = {};
        kids.forEach(function (k) { kidsById[k.id] = k; });
        window.currentDetailReportId = r.id;
        var mine = handle(r.createdBy).toLowerCase() === ME;
        U.setNames(data.names); // hiện họ tên thay vì tài khoản đăng nhập
        // Việc cha chỉ hiện làm ngữ cảnh (mình chỉ làm việc con): xem + bình luận, không sửa
        var viewOnly = viewOnlyOf(data);
        $('detailQuickKidOpen').disabled = $('detailKidSideBtn').disabled = viewOnly;
        $('detailQuickKidWho').placeholder = '@ ' + (r.assignee ? U.nameOf(r.assignee) : 'người phụ trách'); // để trống = người phụ trách việc cha
        var locked = viewOnly || (kids.length > 0 && !mine);
        $('detailIdLabel').textContent = '#' + r.id;
        $('detailProjectName').textContent = r.projectName || 'Dự án chung';
        $('detailTaskTitle').textContent = r.taskTitle || 'Nhiệm vụ';
        $('detailCreatedBy').textContent = r.createdBy ? U.nameOf(r.createdBy) : '--';
        $('detailCreatedAt').textContent = fmt(r.createdAt);
        $('detailAssignee').textContent = r.assignee ? U.nameOf(r.assignee) : 'Chưa giao';
        var a = $('detailAssigneeAv');
        a.className = 'wr-av wr-c' + colorOf(handle(r.assignee));
        a.textContent = r.assignee ? U.initialOf(r.assignee) : '+';
        var watchers = String(r.watchers || '').split(',').map(function (s) { return s.trim(); }).filter(Boolean);
        // Người theo dõi: avatar + họ tên (trước chỉ có chữ cái, không biết là ai)
        $('detailWatchersContainer').innerHTML = watchers.length ? watchers.map(function (w) {
            return '<span class="wr-d-person">' + av(w) + '<span>' + esc(U.nameOf(w)) + '</span></span>';
        }).join('') : '<span class="wr-muted">Chưa có</span>';
        var pri = PRI[String(r.priority || 'NORMAL').toUpperCase()] || PRI.NORMAL;
        $('detailPriority').className = 'wr-pri ' + pri[1];
        $('detailPriority').textContent = pri[0];
        $('detailDueDate').textContent = (r.startDate ? fmt(r.startDate) + ' → ' : '') + (r.effectiveDueDate ? fmt(r.effectiveDueDate) : 'Chưa đặt hạn');
        // Hạn đã đặt: chỉ người tạo việc / Admin đổi được (server cũng chặn)
        var dueLocked = viewOnly || !!data.dueLocked;
        $('detailDueBtn').disabled = dueLocked;
        $('detailDueBtn').title = dueLocked ? 'Hạn đã đặt — chỉ người tạo việc mới được đổi' : 'Đổi hạn chót';
        $('detailDueBtn').querySelector('i').className = dueLocked ? 'fa-solid fa-lock' : 'fa-regular fa-calendar';
        $('detailDueSideBtn').classList.toggle('d-none', dueLocked);
        // Nhãn đánh giá (việc đang nằm trong ô đánh giá trên Bảng) hiện cạnh SLA
        $('detailSla').outerHTML = '<span id="detailSla">' + slaTag(r.slaStatus) + (data.reviewLabel
            ? ' <span class="wr-review-tag" title="Đánh giá sau khi hoàn thành"><i class="fa-solid fa-star"></i>' + esc(data.reviewLabel) + '</span>' : '') + '</span>';

        var st = String(r.status || 'PLANNING').toUpperCase();
        st = STATUS_TEXT[st] ? st : 'PROGRESS';
        $('detailStatusSeg').querySelectorAll('button').forEach(function (b) {
            b.classList.toggle('on', b.getAttribute('data-status') === st);
            b.disabled = locked;
            b.title = viewOnly ? 'Bạn chỉ xem và bình luận được việc này'
                : (locked ? 'Trạng thái tự suy ra từ việc con — chỉ người tạo được chốt' : '');
            // Backlog chỉ dành cho việc cha (việc con đi theo việc cha)
            if (b.getAttribute('data-status') === 'BACKLOG') b.hidden = !!(r.parentId && r.parentId > 0);
        });
        var pct = r.progressPercentage || 0;
        $('detailProgressPct').textContent = pct + '%';
        $('detailProgressBar').style.width = pct + '%';
        $('detailProgressHint').textContent = (kids.length || checks.length)
            ? 'Tự tính từ ' + kids.length + ' việc con và ' + checks.length + ' mục checklist.'
            : 'Tiến độ theo trạng thái; cập nhật chi tiết bằng nút bút chì ở danh sách.';

        var banner = $('detailBanner');
        if (r.awaitingOwnerConfirm) {
            banner.className = 'wr-banner wait';
            banner.innerHTML = '<i class="fa-regular fa-clock"></i><span class="grow">Việc con đã xong hết — chờ <b>' + esc(r.createdBy ? U.nameOf(r.createdBy) : 'người tạo') + '</b> chốt hoàn thành.</span>' +
                (mine ? '<button type="button" class="btn btn-sm btn-success" onclick="confirmReportCompletion(' + Number(r.id) + ')">Xác nhận</button>' : '');
        } else if (st === 'COMPLETED') {
            banner.className = 'wr-banner done';
            banner.innerHTML = '<i class="fa-solid fa-check"></i><span class="grow">Đã hoàn thành' + (r.completedAt ? ' lúc ' + esc(fmt(r.completedAt, true)) : '') + '.</span>';
        } else if (viewOnly) {
            banner.className = 'wr-banner wait';
            banner.innerHTML = '<i class="fa-regular fa-eye"></i><span class="grow">Bạn chỉ xem và bình luận được việc này.</span>';
        } else {
            banner.className = 'wr-banner d-none';
        }
        window.WrAccept.render(r, ME);
        if (window.WrSprint) window.WrSprint.render(data);
        var hasDelay = r.delayReason && String(r.delayReason).trim();
        $('detailDelayReasonContainer').classList.toggle('d-none', !hasDelay);
        $('detailDelayReasonText').textContent = hasDelay ? r.delayReason : '';
        $('detailDailyReportTextarea').value = r.dailyReport || '';

        var kd = kids.filter(function (k) { return k.status === 'COMPLETED'; }).length;
        $('detailKidCount').textContent = kd + '/' + kids.length;
        $('detailKidList').innerHTML = kids.length ? kids.map(function (k) {
            var p = k.progressPercentage || 0;
            return '<div class="wr-kid"><input type="checkbox" ' + (k.status === 'COMPLETED' ? 'checked' : '') + ' data-kid="' + Number(k.id) + '" aria-label="Đánh dấu hoàn thành">' +
                '<a href="#" class="grow" data-open="' + Number(k.id) + '">' + esc(k.taskTitle) + '</a>' + window.WrAccept.tag(k) + av(k.assignee) +
                '<span class="wr-kid-due">' + esc(fmt(k.effectiveDueDate || k.dueDate)) + '</span>' +
                '<span class="wr-kid-pg"><i style="width:' + p + '%"></i></span><b>' + p + '%</b>' + slaTag(k.slaStatus) + '</div>';
        }).join('') : '<p class="wr-muted">Chưa có việc con.</p>';

        var cd = checks.filter(function (c) { return c.completed; }).length;
        $('detailSubtaskCount').textContent = cd + '/' + checks.length;
        $('detailSubtaskList').innerHTML = checks.map(function (c) {
            return '<div class="wr-cl-item' + (c.completed ? ' done' : '') + '"><input type="checkbox" ' + (c.completed ? 'checked' : '') + ' data-check="' + Number(c.id) + '" aria-label="Đánh dấu xong">' +
                '<span>' + esc(c.title) + '</span>' + (c.assignee ? av(c.assignee) : '') +
                '<button type="button" class="wr-icon-btn" data-del-check="' + Number(c.id) + '" title="Xoá mục"><i class="fa-regular fa-trash-can"></i></button></div>';
        }).join('');

        if (viewOnly) {
            $('detailSubtaskList').querySelectorAll('input, button').forEach(function (el) { el.disabled = true; });
        }
        $('detailDailyReportTextarea').readOnly = viewOnly;

        var del = $('detailDeleteForm');
        // Server chỉ cho NGƯỜI TẠO xoá (kể cả Admin cũng không) → chỉ hiện nút cho người tạo
        del.classList.toggle('d-none', !mine || viewOnly);
        del.action = '/work-reports/delete/' + Number(r.id);
        $('detailFactStatus').textContent = STATUS_TEXT[st];
        $('detailFactStart').textContent = fmt(r.startDate);
        $('detailFactDone').textContent = fmt(r.completedAt);
        $('detailFactConfirmed').textContent = kids.length ? (r.ownerConfirmed ? 'Rồi' : 'Chưa') : '--';
        $('detailFactHours').textContent = r.loggedHours ? r.loggedHours + ' giờ' : '--';
        if (window.WrComments) window.WrComments.render(r.id, data.comments, data.reactions);
    }

    function load(id) {
        return fetch('/work-reports/detail/' + encodeURIComponent(id)).then(function (res) { return res.json(); }).then(function (data) {
            if (!data.report) { alert('Không tìm thấy công việc hoặc bạn không có quyền xem.'); return false; }
            render(data);
            return true;
        });
    }

    function show(id) {
        return load(id).then(function (ok) { if (ok) bootstrap.Modal.getOrCreateInstance(modalEl).show(); return ok; })
            .catch(function (err) { console.error(err); alert('Lỗi kết nối khi tải chi tiết công việc!'); });
    }
    window.openTaskDetailModal = show;
    /** Cho work-report-task-detail-return-flow.js: tạm ẩn popup rồi mở lại mà không tải lại trang. */
    window.WrDetail = {
        show: show, hideThen: hideThen,
        markDirty: function () { dirty = true; },
        setReturning: function (v) { returning = v; }
    };
    window.toggleEditDetailReport = function () { $('detailDailyReportTextarea').focus(); };

    window.saveDetailReportNote = function () {
        if (!current) return;
        var btn = $('detailSaveNoteBtn');
        btn.disabled = true;
        post('/work-reports/update-inline', { id: current.id, dailyReport: $('detailDailyReportTextarea').value.trim() })
            .then(function (res) { return res.text(); })
            .then(function (t) {
                btn.disabled = false;
                if (t !== 'success') return alert(t && t.indexOf('error: ') === 0 ? t.slice(7) : 'Lỗi khi lưu nhật ký!');
                dirty = true;
                btn.textContent = 'Đã lưu ✓';
                setTimeout(function () { btn.textContent = 'Lưu nhật ký'; }, 1500);
            })
            .catch(function () { btn.disabled = false; alert('Lỗi kết nối khi lưu nhật ký!'); });
    };

    window.addDetailSubtask = function () {
        var input = $('detailNewSubtaskInput'), title = input.value.trim();
        if (!current || !title) return;
        post('/work-reports/subtasks/add', { workReportId: current.id, title: title, completed: 'false' })
            .then(function (res) { if (!res.ok) throw new Error('HTTP ' + res.status); input.value = ''; dirty = true; return load(current.id); })
            .catch(function (err) { console.error(err); alert('Không thêm được mục checklist!'); });
    };

    $('detailNewSubtaskInput').addEventListener('keydown', function (e) { if (e.key === 'Enter') { e.preventDefault(); window.addDetailSubtask(); } });

    modalEl.addEventListener('click', function (e) {
        var t = e.target, act = t.closest('[data-wr-act]');
        if (!current) return;
        var r = current;
        if (act) {
            var kind = act.getAttribute('data-wr-act');
            // Lưu xong các hộp này tải lại trang → WrDetailFlow tự mở lại popup; Huỷ thì quay lại ngay
            if (kind === 'assign') WrDetailFlow.via('inlineAssignModal', r.id, function () { openInlineAssignModal(r.id, r.assignee || '', r.watchers || ''); });
            else if (kind === 'date') WrDetailFlow.via('inlineDateModal', r.id, function () { openInlineDateModal(r.id); });
            else if (kind === 'child') toggleQuickKid(true); // nhập tại chỗ, không mở form đầy đủ
            return;
        }
        var seg = t.closest('#detailStatusSeg button');
        if (seg && !seg.disabled && !seg.classList.contains('on')) {
            WrDetailFlow.changeStatus(r, seg.getAttribute('data-status'), r.id);
            return;
        }
        var open = t.closest('[data-open]');
        if (open) { e.preventDefault(); load(open.getAttribute('data-open')); return; }
        var del = t.closest('[data-del-check]');
        if (del && confirm('Xoá mục checklist này?')) {
            post('/work-reports/subtasks/delete', { subTaskId: del.getAttribute('data-del-check') }).then(function () { dirty = true; return load(r.id); });
        }
    });
    modalEl.addEventListener('change', function (e) {
        var t = e.target;
        if (!current) return;
        if (t.hasAttribute('data-check')) {
            post('/work-reports/subtasks/toggle', { subTaskId: t.getAttribute('data-check'), completed: t.checked })
                .then(function () { dirty = true; return load(current.id); });
        } else if (t.hasAttribute('data-kid')) {
            // Trạng thái thật do server quyết định (có thể hỏi giải trình trễ hạn); xong thì popup việc cha hiện lại
            var k = kidsById[t.getAttribute('data-kid')] || {}, next = t.checked ? 'COMPLETED' : 'PROGRESS';
            t.checked = !t.checked;
            WrDetailFlow.changeStatus(k, next, current.id);
        }
    });
    modalEl.addEventListener('hidden.bs.modal', function () {
        if (returning) return; // chỉ tạm ẩn để hiện hộp khác — popup sẽ mở lại
        if (dirty) { dirty = false; if (typeof reloadKeepingGroups === 'function') reloadKeepingGroups(); else location.reload(); }
    });
})();
