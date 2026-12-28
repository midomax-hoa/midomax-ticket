/*
 * Tự gắn mã chống giả mạo (CSRF) vào mọi yêu cầu ghi dữ liệu gửi về chính trang này:
 *   - fetch và XMLHttpRequest ($.ajax): thêm header X-HELPDESK-XSRF
 *   - form POST (kể cả form tạo bằng JS, form.submit(), form upload file): điền ô ẩn _csrf
 * Mã luôn đọc từ cookie NGAY LÚC GỬI, nên mở nhiều tab hay đăng nhập lại ở tab khác vẫn gửi đúng mã mới.
 * Không bao giờ gửi mã sang tên miền khác.
 * Phải nạp đồng bộ trong <head>, trước mọi script khác (fragments/page-transition-head.html, login.html).
 */
(function () {
    'use strict';
    var HEADER = 'X-HELPDESK-XSRF', FIELD = '_csrf';

    function token() {
        var m = document.cookie.match(/(?:^|;\s*)HELPDESK-XSRF=([^;]*)/);
        return m ? decodeURIComponent(m[1]) : '';
    }

    function isSameOrigin(url) {
        try { return new URL(url, document.baseURI).origin === window.location.origin; } catch (e) { return false; }
    }

    /** Mã cần gửi kèm; rỗng nếu chỉ đọc dữ liệu hoặc gửi ra ngoài. */
    function tokenFor(method, url) {
        return /^(GET|HEAD|OPTIONS|TRACE)$/i.test(method || 'GET') || !isSameOrigin(url) ? '' : token();
    }

    // ===== fetch =====
    var nativeFetch = window.fetch;
    window.fetch = function (input, init) {
        var request = input instanceof Request ? input : null;
        var value = tokenFor((init && init.method) || (request && request.method), request ? request.url : input);
        if (value) {
            var headers = new Headers((init && init.headers) || (request ? request.headers : undefined));
            headers.set(HEADER, value);
            init = Object.assign({}, init, { headers: headers });
        }
        return nativeFetch.call(window, input, init);
    };

    // ===== XMLHttpRequest ($.ajax) =====
    var xhr = XMLHttpRequest.prototype, nativeOpen = xhr.open, nativeSend = xhr.send;
    xhr.open = function (method, url) {
        this._csrfTarget = { method: method, url: url };
        return nativeOpen.apply(this, arguments);
    };
    xhr.send = function () {
        var target = this._csrfTarget, value = target ? tokenFor(target.method, target.url) : '';
        if (value) this.setRequestHeader(HEADER, value);
        return nativeSend.apply(this, arguments);
    };

    // ===== Form =====
    function fillForm(form, submitter) {
        // getAttribute: form có ô tên "action"/"method" thì form.action trả về ô đó chứ không phải địa chỉ
        function attr(name) {
            return (submitter && submitter.getAttribute('form' + name)) || form.getAttribute(name) || '';
        }
        var value = tokenFor(attr('method'), attr('action') || window.location.href);
        if (!value) return;
        var field = form.querySelector('input[name="' + FIELD + '"]');
        if (!field) {
            field = document.createElement('input');
            field.type = 'hidden';
            field.name = FIELD;
            form.appendChild(field);
        }
        field.value = value;
    }

    document.addEventListener('submit', function (e) { fillForm(e.target, e.submitter); }, true);

    // form.submit() không phát sự kiện submit nên phải chặn riêng
    var nativeSubmit = HTMLFormElement.prototype.submit;
    HTMLFormElement.prototype.submit = function () {
        fillForm(this);
        return nativeSubmit.call(this);
    };
})();
