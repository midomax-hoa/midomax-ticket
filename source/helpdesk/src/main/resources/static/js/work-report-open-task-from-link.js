/*
 * Đi tới đúng một công việc từ link /work-reports/open/{id} (khung "việc đang giao cho bạn", chuông thông báo).
 * Server chuyển về Danh sách (hoặc Backlog) kèm ?open=<id>&root=<id việc gốc>; ở đây mở nhóm dự án + cây việc con,
 * cuộn tới, tô sáng dòng rồi mở chi tiết. Bỏ 2 tham số khỏi URL ngay để tải lại trang (sau khi lưu) không mở lại.
 */
(function () {
    'use strict';
    var url = new URL(window.location.href);
    var id = url.searchParams.get('open'), root = url.searchParams.get('root') || id;
    if (!/^\d+$/.test(id || '') || !/^\d+$/.test(root)) return;
    url.searchParams.delete('open');
    url.searchParams.delete('root');
    history.replaceState(history.state, '', url.pathname + url.search + url.hash);

    async function go() {
        var row = document.getElementById('task-row-' + root) || document.querySelector('.wr-bl-item[data-id="' + root + '"]');
        var group = row && row.closest('.task-group');
        // Qua toggleGroup để nhóm được ghi nhớ, vẫn mở sau khi trang tải lại
        if (group && group.classList.contains('collapsed')) window.toggleGroup(group.id);
        if (row && id !== root && document.getElementById('subtasks-' + root)) {
            await window.toggleSubtaskTree(root);
            row = document.getElementById('subreport-item-' + id) || row;
        }
        if (row) {
            row.classList.add('wr-row-target');
            row.scrollIntoView({ block: 'center' });
        }
        window.openTaskDetailModal(id);
    }
    // Sau restoreOpenGroups (cũng chạy ở DOMContentLoaded, đăng ký trước)
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', go); else go();
})();
