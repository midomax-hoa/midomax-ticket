/*
 * Tab BACKLOG: ghi nhanh việc "để sau" (POST /work-reports/api/quick-create status=BACKLOG, theo dự án đang lọc)
 * và "Đưa lên Bảng" (POST /work-reports/update-inline status=PLANNING — cùng endpoint + luật với đổi trạng thái).
 * "Đưa vào sprint": POST /work-reports/task-sprint — server chuyển việc lên Bảng rồi xếp vào sprint đã chọn.
 */
(function () {
    'use strict';
    var root = document.querySelector('.wr-bl');
    if (!root) return;

    function post(url, params) {
        return fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
            body: new URLSearchParams(params).toString()
        });
    }

    var form = document.getElementById('wrBacklogAdd');
    if (form) {
        var input = form.querySelector('input');
        input.focus();
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            var title = input.value.trim();
            if (!title) return;
            var params = { taskTitle: title, status: 'BACKLOG' };
            var project = form.querySelector('[data-quick-project]'); // có khi đang lọc dự án
            if (project) params.projectName = project.value;
            input.disabled = true;
            post('/work-reports/api/quick-create', params)
                .then(function (res) { return res.json(); })
                .then(function (d) {
                    if (d && d.status === 'success') { location.reload(); return; }
                    input.disabled = false;
                    alert((d && d.message) || 'Không thêm được việc vào backlog.');
                })
                .catch(function () { input.disabled = false; alert('Mất kết nối, chưa thêm được việc.'); });
        });
    }

    /** Việc đã rời Backlog: bỏ dòng khỏi danh sách, giảm số đếm. */
    function leave(item) {
        item.classList.add('is-gone');
        setTimeout(function () {
            item.remove();
            var left = root.querySelectorAll('.wr-bl-item').length;
            root.querySelector('.wr-bl-head h3 b').textContent = left;
            var tab = document.querySelector('.wr-tab-count');
            if (tab) { if (left) tab.textContent = String(Math.max(0, parseInt(tab.textContent, 10) - 1)); else tab.remove(); }
            if (!left) location.reload();
        }, 250);
    }

    root.addEventListener('click', function (e) {
        var pick = e.target.closest('[data-bl-sprint]');
        if (!pick) return;
        var item = pick.closest('.wr-bl-item');
        pick.disabled = true;
        post('/work-reports/task-sprint', { id: item.getAttribute('data-id'), sprintId: pick.getAttribute('data-bl-sprint') })
            .then(function (res) {
                if (res.ok) { leave(item); return; }
                return res.json().catch(function () { return {}; }).then(function (d) {
                    pick.disabled = false;
                    alert(res.status === 400 && d.message ? d.message : 'Bạn không đưa được việc này vào sprint.');
                });
            })
            .catch(function () { pick.disabled = false; alert('Mất kết nối, chưa đưa được việc vào sprint.'); });
    });

    root.addEventListener('click', function (e) {
        var btn = e.target.closest('[data-bl-go]');
        if (!btn) return;
        var item = btn.closest('.wr-bl-item');
        btn.disabled = true;
        post('/work-reports/update-inline', { id: item.getAttribute('data-id'), status: 'PLANNING' })
            .then(function (res) { return res.text(); })
            .then(function (t) {
                if (t !== 'success') {
                    btn.disabled = false;
                    alert(t && t.indexOf('error: ') === 0 ? t.slice(7) : 'Không đưa lên Bảng được, vui lòng thử lại.');
                    return;
                }
                leave(item);
            })
            .catch(function () { btn.disabled = false; alert('Mất kết nối hoặc không có quyền sửa việc này.'); });
    });
})();
