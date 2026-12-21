/*
 * Khung BÌNH LUẬN trượt bên hông modal chi tiết công việc (#detailChat) + thả cảm xúc Thích / Tim như mạng xã hội.
 * - Nút 💬 ở đầu modal / cột Thao tác mở khung; bình luận cũ ở trên, ô viết ở dưới (Ctrl+Enter để gửi).
 * - Thả cảm xúc: POST /work-reports/comments/react {commentId, type=LIKE|HEART} — bấm lần 2 là gỡ.
 * Modal chính (work-report-task-detail-modal.js) gọi WrComments.render(...) mỗi lần đổ dữ liệu.
 */
(function () {
    'use strict';
    var U = window.WrUi, modalEl = document.getElementById('taskDetailModal'), chat = document.getElementById('detailChat');
    if (!U || !modalEl || !chat) return;
    var feed = document.getElementById('detailCommentsFeed'), input = document.getElementById('detailNewCommentText');
    var LABEL = { LIKE: ['Thích', 'fa-thumbs-up', 'đã thích'], HEART: ['Tim', 'fa-heart', 'đã thả tim'] };
    var reportId = null;

    function setOpen(open) {
        chat.classList.toggle('open', open);
        chat.setAttribute('aria-hidden', open ? 'false' : 'true');
        modalEl.querySelectorAll('[data-wr-chat="toggle"]').forEach(function (b) {
            b.classList.toggle('on', open);
            b.setAttribute('aria-expanded', open ? 'true' : 'false');
        });
        if (open) {
            feed.scrollTop = feed.scrollHeight;
            setTimeout(function () { input.focus(); }, 250);
        }
    }

    function reactBtn(type, s) {
        var b = (s && s[type]) || { count: 0, by: [] }, on = !!(s && s.mine && s.mine.indexOf(type) !== -1), L = LABEL[type];
        var tip = b.count ? b.by.map(U.handle).join(', ') + ' ' + L[2] : L[0];
        return '<button type="button" class="wr-react ' + type.toLowerCase() + (on ? ' on' : '') + '" data-react="' + type + '" aria-pressed="' + on +
            '" title="' + U.esc(tip) + '"><i class="' + (on ? 'fa-solid ' : 'fa-regular ') + L[1] + '"></i><span>' + L[0] + '</span>' +
            (b.count ? '<b>' + Number(b.count) + '</b>' : '') + '</button>';
    }
    function reactBar(s) { return reactBtn('LIKE', s) + reactBtn('HEART', s); }

    function render(id, comments, reacts) {
        reportId = id;
        comments = comments || [];
        reacts = reacts || {};
        modalEl.querySelectorAll('[data-wr-chat-count]').forEach(function (el) {
            el.textContent = comments.length;
            el.setAttribute('data-count', comments.length);
        });
        feed.innerHTML = comments.length ? comments.map(function (c) {
            var body = U.esc(c.content).replace(/@([\w.\-]+)/g, '<span class="wr-at">@$1</span>');
            return '<div class="wr-cmt" data-cid="' + Number(c.id) + '">' + U.av(c.author) + '<div class="grow">' +
                '<div class="wr-cmt-head"><b>' + U.esc(c.author ? U.nameOf(c.author) : 'Ẩn danh') + '</b><small>' + U.esc(U.fmt(c.createdAt)) + '</small></div>' +
                '<div class="bub">' + body + '</div><div class="wr-reacts">' + reactBar(reacts[c.id]) + '</div></div></div>';
        }).join('') : '<p class="wr-chat-empty"><i class="fa-regular fa-comment-dots"></i>Chưa có bình luận nào.<br>Hãy là người mở đầu cuộc trò chuyện!</p>';
        feed.scrollTop = feed.scrollHeight;
    }

    function refresh() {
        return fetch('/work-reports/detail/' + encodeURIComponent(reportId))
            .then(function (res) { return res.json(); })
            .then(function (data) { if (data.report) render(data.report.id, data.comments, data.reactions); });
    }

    window.WrComments = { render: render, open: function () { setOpen(true); } };

    window.sendTaskComment = function () {
        var text = input.value.trim();
        if (!reportId || !text) return;
        U.post('/work-reports/comments/add', { workReportId: reportId, author: 'user', content: text })
            .then(function (res) { if (!res.ok) throw new Error('HTTP ' + res.status); input.value = ''; return refresh(); })
            .catch(function (err) { console.error(err); alert('Không gửi được bình luận!'); });
    };

    input.addEventListener('keydown', function (e) {
        if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) { e.preventDefault(); window.sendTaskComment(); }
    });

    modalEl.addEventListener('click', function (e) {
        var t = e.target.closest('[data-wr-chat]');
        if (t) { setOpen(t.getAttribute('data-wr-chat') === 'toggle' ? !chat.classList.contains('open') : false); return; }
        var btn = e.target.closest('[data-react]');
        if (!btn) return;
        var cmt = btn.closest('.wr-cmt'), bar = btn.parentElement;
        btn.disabled = true;
        U.post('/work-reports/comments/react', { commentId: cmt.getAttribute('data-cid'), type: btn.getAttribute('data-react') })
            .then(function (res) { if (!res.ok) throw new Error('HTTP ' + res.status); return res.json(); })
            .then(function (s) {
                bar.innerHTML = reactBar(s);
                var fresh = bar.querySelector('[data-react="' + btn.getAttribute('data-react') + '"]');
                if (fresh && fresh.classList.contains('on')) fresh.classList.add('pop');
            })
            .catch(function (err) { console.error(err); btn.disabled = false; alert('Không thả được cảm xúc, vui lòng thử lại.'); });
    });

    modalEl.addEventListener('hidden.bs.modal', function () { setOpen(false); });
})();
