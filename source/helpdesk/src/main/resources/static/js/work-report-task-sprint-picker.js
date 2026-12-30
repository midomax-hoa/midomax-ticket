/*
 * Ô chọn sprint trong popup chi tiết công việc (#detailSprintBox). data.sprint từ GET /work-reports/detail/{id};
 * null = không hiện (việc con, dự án chưa có sprint, người ngoài dự án). Lưu: POST /work-reports/task-sprint.
 */
(function () {
    'use strict';
    var box = document.getElementById('detailSprintBox'), select = document.getElementById('detailSprint');
    if (!box || !select) return;
    var taskId = null, saved = '';

    function option(value, text) {
        var o = document.createElement('option');
        o.value = value;
        o.textContent = text;
        return o;
    }

    /** Gọi mỗi lần popup đổ dữ liệu (work-report-task-detail-modal.js). */
    window.WrSprint = {
        render: function (data) {
            var s = data.sprint;
            box.classList.toggle('d-none', !s);
            if (!s) return;
            taskId = data.report.id;
            select.replaceChildren(option('', 'Chưa xếp vào sprint'));
            s.options.forEach(function (o) { select.appendChild(option(String(o.id), o.name + ' (' + o.status.toLowerCase() + ')')); });
            select.value = s.current == null ? '' : String(s.current);
            if (select.selectedIndex < 0) select.value = '';
            saved = select.value;
            select.disabled = !s.canEdit;
            select.title = s.canEdit ? 'Chọn sprint cho việc này' : 'Bạn chỉ xem được sprint của việc này';
        }
    };

    select.addEventListener('change', function () {
        var id = taskId;
        select.disabled = true;
        window.WrUi.post('/work-reports/task-sprint', { id: id, sprintId: select.value })
            .then(function (res) {
                if (res.ok) {
                    window.WrDetail.markDirty();
                    return window.WrDetail.show(id); // việc Backlog vào sprint thì trạng thái cũng đổi
                }
                return res.json().catch(function () { return {}; }).then(function (d) {
                    throw new Error(res.status === 400 && d.message ? d.message : 'Bạn không đổi được sprint của việc này.');
                });
            })
            .catch(function (e) {
                select.disabled = false;
                select.value = saved;
                alert(e instanceof TypeError ? 'Mất kết nối, chưa đổi được sprint.' : e.message);
            });
    });
})();
