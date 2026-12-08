/* Giữ chiều dài trang cố định dù dữ liệu tăng: mỗi bảng trong .main-content nằm trong một khung cao tối đa
   (CSS .kfit-frame, ~8–10 dòng), cuộn bên trong, tiêu đề cột dính. Phân trang/bộ lọc của trang giữ nguyên.
   Bỏ qua: bảng trong popup, lịch (FullCalendar / lưới lịch), bảng đã nằm trong khung cuộn có giới hạn cao,
   và bảng có data-no-fit. Bảng do JS vẽ thêm sau khi tải trang cũng được đóng khung (MutationObserver). */
(function () {
  'use strict';
  var SKIP = '.modal, .fc, [data-no-fit], .calendar, .calendar-grid, .schedule-calendar';

  function hasCappedScrollParent(el, stop) {
    for (var p = el.parentElement; p && p !== stop; p = p.parentElement) {
      var cs = getComputedStyle(p);
      if (/(auto|scroll)/.test(cs.overflowY) && cs.maxHeight !== 'none') return true;
    }
    return false;
  }

  function frame(table, main) {
    if (table.dataset.kfit || table.closest(SKIP)) return;
    table.dataset.kfit = '1';
    // Bảng có menu xổ (dropdown) → không đóng khung, kẻo khung cuộn cắt mất menu
    if (table.querySelector('[data-bs-toggle="dropdown"], .dropdown-menu')) return;
    var host = table.parentElement;
    if (host.classList.contains('kfit-frame')) return;
    if (hasCappedScrollParent(table, main)) return;
    if (host.classList.contains('table-responsive') && host.children.length === 1) { host.classList.add('kfit-frame'); return; }
    var wrap = document.createElement('div');
    wrap.className = 'kfit-frame';
    host.insertBefore(wrap, table);
    wrap.appendChild(table);
  }

  function run() {
    var main = document.querySelector('.main-content');
    if (!main) return;
    main.querySelectorAll('table').forEach(function (t) { frame(t, main); });
  }

  function start() {
    run();
    var main = document.querySelector('.main-content');
    if (!main || !window.MutationObserver) return;
    var timer = null;
    new MutationObserver(function () { clearTimeout(timer); timer = setTimeout(run, 120); })
      .observe(main, { childList: true, subtree: true });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
