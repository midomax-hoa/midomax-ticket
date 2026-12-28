/*
 * Chế độ LỊCH của trang Báo cáo công việc — dựng bằng FullCalendar v6 (MIT).
 * Sự kiện lấy từ window.wrCalendarEvents (server nhúng sẵn, đã lọc quyền).
 * Bấm sự kiện → mở modal chi tiết sẵn có (openTaskDetailModal).
 * Kéo sự kiện sang ngày khác → POST /work-reports/update-inline {id, dueDate}; lỗi thì trả về ngày cũ.
 */
(function () {
    'use strict';
    var el = document.getElementById('wrCalendar');
    if (!el || !window.FullCalendar) return;

    function pad(n) { return n < 10 ? '0' + n : '' + n; }
    /** Định dạng server nhận ở update-inline: "yyyy-MM-dd HH:mm". */
    function toServerDate(d) {
        return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
    }

    var calendar = new FullCalendar.Calendar(el, {
        initialView: 'dayGridMonth',
        locale: 'vi',
        firstDay: 1,
        height: 'auto',
        dayMaxEvents: 4,
        eventDisplay: 'block',   // sự kiện có giờ cũng hiện thành khối màu (mặc định chỉ là chấm nhỏ)
        headerToolbar: { left: 'prev,next today', center: 'title', right: 'dayGridMonth,timeGridWeek,listMonth' },
        buttonText: { today: 'Hôm nay', month: 'Tháng', week: 'Tuần', list: 'Danh sách' },
        moreLinkText: function (n) { return '+ ' + n + ' việc'; },
        noEventsText: 'Không có công việc nào có hạn trong khoảng này',
        allDayText: 'Cả ngày',
        eventTimeFormat: { hour: '2-digit', minute: '2-digit', hour12: false },
        events: window.wrCalendarEvents || [],
        eventDidMount: function (info) {
            var p = info.event.extendedProps;
            info.el.title = info.event.title + '\nDự án: ' + (p.project || '—') + '\nPhụ trách: ' + (p.assignee ? window.WrUi.nameOf(p.assignee) : '—')
                + '\nTiến độ: ' + p.progress + '% · ' + p.sla;
        },
        eventClick: function (info) {
            info.jsEvent.preventDefault();
            if (typeof window.openTaskDetailModal === 'function') window.openTaskDetailModal(info.event.id);
        },
        eventDrop: function (info) {
            var body = new URLSearchParams();
            body.append('id', info.event.id);
            body.append('dueDate', toServerDate(info.event.start));
            fetch('/work-reports/update-inline', {
                method: 'POST',
                headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
                body: body.toString()
            })
                .then(function (res) { return res.ok ? res.text() : Promise.reject(new Error('HTTP ' + res.status)); })
                .then(function (data) {
                    if (data !== 'success') {
                        info.revert();
                        alert(typeof data === 'string' && data.indexOf('error: ') === 0 ? data.slice(7) : 'Không đổi được hạn chót.');
                    }
                })
                .catch(function () {
                    info.revert();
                    alert('Mất kết nối hoặc không có quyền sửa công việc này.');
                });
        }
    });
    calendar.render();
})();
