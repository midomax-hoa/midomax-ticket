/*
 * Trang Dự án: hỏi lại trước khi gửi form có data-confirm, chặn gửi hai lần khi bấm đúp, mở lại hộp thoại vừa lưu lỗi (data-wp-open),
 * ô ngày giờ dùng flatpickr (không tải được thì còn ô của trình duyệt), ẩn "Lặp tới hết ngày" khi lịch họp không lặp, thêm việc mới ngay trong thẻ sprint.
 */
(function () {
    'use strict';
    document.addEventListener('submit', function (e) {
        if (e.defaultPrevented) return;
        var form = e.target;
        var question = form.getAttribute('data-confirm');
        if (form.hasAttribute('data-wp-sent') || (question && !window.confirm(question))) {
            e.preventDefault();
            return;
        }
        form.setAttribute('data-wp-sent', '');
    });
    // Bấm Quay lại: trình duyệt có thể hiện lại đúng trang cũ, các form phải gửi được tiếp
    window.addEventListener('pageshow', function () {
        document.querySelectorAll('form[data-wp-sent]').forEach(function (form) { form.removeAttribute('data-wp-sent'); });
    });
    // Điện thoại: thanh tab cuộn ngang, đưa tab đang mở vào giữa (chỉ cuộn thanh tab, không cuộn trang). Chờ load để bề rộng chữ, biểu tượng đã đúng
    window.addEventListener('load', function () {
        document.querySelectorAll('.wr-tabs a.active, .wp-tabs a.active').forEach(function (active) {
            var bar = active.parentElement;
            bar.scrollLeft += active.getBoundingClientRect().left - bar.getBoundingClientRect().left - (bar.clientWidth - active.offsetWidth) / 2;
        });
    });
    document.querySelectorAll('.modal[data-wp-open]').forEach(function (el) {
        bootstrap.Modal.getOrCreateInstance(el).show();
    });
    if (typeof flatpickr !== 'undefined') {
        document.querySelectorAll('[data-wp-date]').forEach(function (input) {
            flatpickr(input, { locale: 'vn', dateFormat: 'Y-m-d', altInput: true, altFormat: 'd/m/Y', allowInput: true });
        });
        // static: bảng chọn giờ nằm trong hộp thoại, nếu không hộp thoại giành lại con trỏ khi gõ giờ
        // Vì vậy ô giờ / phút của bảng chọn cũng nằm trong form: tách chúng ra (form=""), nếu không ô phút (bước 5) làm
        // trình duyệt lặng lẽ chặn gửi khi giờ họp lẻ như 13:57
        document.querySelectorAll('[data-wp-time]').forEach(function (input) {
            var picker = flatpickr(input, { locale: 'vn', enableTime: true, noCalendar: true, dateFormat: 'H:i', time_24hr: true, allowInput: true, static: true });
            [picker.hourElement, picker.minuteElement].forEach(function (el) { if (el) el.setAttribute('form', ''); });
        });
    }
    document.querySelectorAll('[data-wp-quick-task]').forEach(function (form) {
        var title = form.querySelector('[name=taskTitle]'), button = form.querySelector('button'), error = form.querySelector('.wp-quick-error');
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            if (button.disabled) return;
            title.value = title.value.trim();
            if (!title.value) { title.focus(); return; }
            button.disabled = true;
            error.hidden = true;
            fetch(form.action, { method: 'POST', body: new URLSearchParams(new FormData(form)) })
                .then(function (r) { return r.ok ? r.json() : Promise.reject(new Error()); })
                .then(function (res) {
                    if (res.status !== 'success') throw new Error(res.message || '');
                    window.location.reload(); // tên việc, tiến độ và biểu đồ đều do server dựng
                })
                .catch(function (err) {
                    button.disabled = false;
                    error.textContent = 'Chưa thêm được việc. ' + (err.message || 'Hãy tải lại trang rồi thử lại.');
                    error.hidden = false;
                });
        });
    });
    document.querySelectorAll('[data-wp-repeat]').forEach(function (select) {
        var until = select.closest('.wp-dates').querySelector('[data-wp-until]');
        function sync() { until.hidden = select.value === 'NONE'; }
        select.addEventListener('change', sync);
        sync();
    });
})();
