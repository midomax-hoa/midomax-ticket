/**
 * Ô ký điện tử dùng chung cho đơn nghỉ phép / bổ sung công.
 * Vẽ bằng chuột hoặc ngón tay trên canvas, xuất data URL PNG nền trong suốt.
 *
 * Dùng: var pad = initSignaturePad(canvas);
 *   pad.isEmpty()  -> chưa vẽ nét nào
 *   pad.toDataURL()-> 'data:image/png;base64,...'
 *   pad.clear()    -> xóa
 *   pad.loadDataUrl(url) -> đổ chữ ký đã lưu vào canvas
 */
function initSignaturePad(canvas) {
    var ctx = canvas.getContext('2d');
    var drawing = false, empty = true;

    // Canvas nét trên màn hình retina: vẽ theo kích thước hiển thị thật
    function fitSize() {
        var rect = canvas.getBoundingClientRect();
        if (rect.width === 0) return; // đang ẩn (modal chưa mở)
        var ratio = window.devicePixelRatio || 1;
        if (canvas.width === Math.round(rect.width * ratio)) return;
        var old = empty ? null : canvas.toDataURL();
        canvas.width = Math.round(rect.width * ratio);
        canvas.height = Math.round(rect.height * ratio);
        ctx.scale(ratio, ratio);
        ctx.lineWidth = 2.2;
        ctx.lineCap = 'round';
        ctx.lineJoin = 'round';
        ctx.strokeStyle = '#1e3a8a';
        if (old) loadDataUrl(old);
    }

    function pos(e) {
        var rect = canvas.getBoundingClientRect();
        var t = e.touches ? e.touches[0] : e;
        return { x: t.clientX - rect.left, y: t.clientY - rect.top };
    }

    function start(e) {
        fitSize();
        drawing = true;
        var p = pos(e);
        ctx.beginPath();
        ctx.moveTo(p.x, p.y);
        e.preventDefault();
    }
    function move(e) {
        if (!drawing) return;
        var p = pos(e);
        ctx.lineTo(p.x, p.y);
        ctx.stroke();
        empty = false;
        e.preventDefault();
    }
    function end() { drawing = false; }

    canvas.addEventListener('mousedown', start);
    canvas.addEventListener('mousemove', move);
    window.addEventListener('mouseup', end);
    canvas.addEventListener('touchstart', start, { passive: false });
    canvas.addEventListener('touchmove', move, { passive: false });
    canvas.addEventListener('touchend', end);

    function clear() {
        ctx.clearRect(0, 0, canvas.width, canvas.height);
        empty = true;
    }

    function loadDataUrl(url) {
        if (!url) return;
        fitSize();
        var img = new Image();
        img.onload = function () {
            clear();
            // Vẽ vào giữa canvas, giữ đúng tỉ lệ chữ ký đã lưu
            var rect = canvas.getBoundingClientRect();
            var scale = Math.min(rect.width / img.width, rect.height / img.height, 1);
            var w = img.width * scale, h = img.height * scale;
            ctx.drawImage(img, (rect.width - w) / 2, (rect.height - h) / 2, w, h);
            empty = false;
        };
        img.src = url;
    }

    /**
     * Xuất ảnh đã CẮT SÁT nét ký (bỏ khoảng trắng xung quanh) — người ký vẽ
     * lệch góc nào thì chữ ký vẫn nằm giữa ô trên phiếu.
     */
    function toDataURL() {
        var w = canvas.width, h = canvas.height;
        if (!w || !h) return canvas.toDataURL('image/png');
        var data = ctx.getImageData(0, 0, w, h).data;
        var minX = w, minY = h, maxX = -1, maxY = -1;
        for (var y = 0; y < h; y++) {
            for (var x = 0; x < w; x++) {
                if (data[(y * w + x) * 4 + 3] > 10) { // pixel có mực (alpha > 0)
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < 0) return canvas.toDataURL('image/png'); // canvas trống
        var pad = 8;
        minX = Math.max(0, minX - pad); minY = Math.max(0, minY - pad);
        maxX = Math.min(w - 1, maxX + pad); maxY = Math.min(h - 1, maxY + pad);
        var out = document.createElement('canvas');
        out.width = maxX - minX + 1;
        out.height = maxY - minY + 1;
        out.getContext('2d').drawImage(canvas, minX, minY, out.width, out.height, 0, 0, out.width, out.height);
        return out.toDataURL('image/png');
    }

    return {
        fitSize: fitSize,
        isEmpty: function () { return empty; },
        toDataURL: toDataURL,
        clear: clear,
        loadDataUrl: loadDataUrl
    };
}
