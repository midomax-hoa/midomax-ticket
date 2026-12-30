/*
 * Buổi họp trên tab Lịch (window.WrMeetings), dùng bởi work-report-calendar-view.js.
 * Dữ liệu server nhúng sẵn: wrMeetingEvents (từng buổi), wrMeetingDetails (nội dung theo id cuộc họp).
 * Mọi chữ người dùng nhập gán bằng textContent / title, không ghép vào HTML.
 */
(function () {
    'use strict';
    var modal = document.getElementById('wrMeetingModal');
    var details = window.wrMeetingDetails || {};

    function detailOf(event) { return details[event.extendedProps.meeting]; }

    function tooltip(event) {
        var d = detailOf(event);
        return event.title + '\n' + event.extendedProps.when + '\nDự án: ' + d.project + (d.location ? '\nNơi họp: ' + d.location : '');
    }

    /** Điền một mục; không có giá trị thì ẩn cả dòng. */
    function fill(name, text) {
        var el = modal.querySelector('[data-meet="' + name + '"]');
        el.textContent = text || '';
        var row = el.closest('[data-meet-row]');
        if (row) row.hidden = !text;
        return el;
    }

    function link(name, url) {
        var a = modal.querySelector('[data-meet-link="' + name + '"]');
        a.hidden = !url;
        if (url) a.href = url; else a.removeAttribute('href');
    }

    function person(p) {
        var row = document.createElement('span'), av = document.createElement('span');
        av.className = 'wr-av wr-c' + p.color;
        av.textContent = p.initial;
        row.append(av, p.name);
        return row;
    }

    function open(event) {
        var d = modal && event && detailOf(event);
        if (!d || !window.bootstrap) return;
        if (modal.parentNode !== document.body) document.body.appendChild(modal); // ra khỏi khung lịch để luôn nằm trên cùng
        fill('title', event.title);
        fill('when', event.extendedProps.when);
        fill('type', d.type);
        fill('project', d.project);
        fill('repeat', d.repeat);
        fill('location', d.joinUrl ? '' : d.location);
        fill('sprint', d.sprint);
        fill('organizer', d.organizer);
        fill('agenda', d.agenda);
        modal.querySelector('[data-meet-closed]').hidden = !d.closed;
        modal.querySelector('[data-meet="count"]').textContent = d.attendees.length;
        modal.querySelector('[data-meet="people"]').replaceChildren.apply(modal.querySelector('[data-meet="people"]'), d.attendees.map(person));
        link('join', /^https?:\/\//i.test(d.joinUrl || '') ? d.joinUrl : null);
        link('board', d.sprintId ? '/work-reports?view=board&sprint=' + d.sprintId : null);
        link('daily', d.daily ? '/work-reports/projects/' + d.projectId + '?tab=daily' : null);
        link('project','/work-reports/projects/' + d.projectId + '?tab=meetings');
        bootstrap.Modal.getOrCreateInstance(modal).show();
    }

    /** Link /work-reports/meetings/{id} chuyển về đây kèm ?meeting=<mã buổi>: tới đúng ngày rồi mở chi tiết. */
    function openFromUrl(calendar) {
        var url = new URL(window.location.href), key = url.searchParams.get('meeting');
        if (!/^meeting-\d+-\d{12}$/.test(key || '')) return;
        url.searchParams.delete('meeting'); // tải lại trang thì không mở lại
        history.replaceState(history.state, '', url.pathname + url.search + url.hash);
        var event = calendar.getEventById(key);
        if (!event) return;
        calendar.gotoDate(event.start);
        // Bootstrap nạp ở cuối trang
        if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', function () { open(event); }); else open(event);
    }

    window.WrMeetings = {
        events: window.wrMeetingEvents || [],
        isMeeting: function (event) { return !!event.extendedProps.meeting; },
        tooltip: tooltip, open: open, openFromUrl: openFromUrl
    };
})();
