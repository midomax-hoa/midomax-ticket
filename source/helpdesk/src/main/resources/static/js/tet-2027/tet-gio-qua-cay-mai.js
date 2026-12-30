/* Gió thổi qua cây mai ở màn hái lộc: cánh hoa rời đúng chỗ bông mai trên cây, bay theo gió rồi rơi xuống nền mây;
   bao lộc và đèn lồng đung đưa quanh chỗ buộc dây theo cùng cơn gió, lắc nhỏ dần rồi đứng lại.
   Cứ CHU_KY giây có một cơn gió từ trái sang; giữa hai cơn chỉ lác đác vài cánh tự rụng.
   Đường bay tính sẵn thành keyframe transform nên card đồ hoạ tự chạy; đổi cỡ màn hình thì tính lại theo chỗ mới của cây. */
(function () {
  'use strict';
  var CHU_KY = 11, GIO_LUC = 2.4, GIO_DAI = 1.5, BUOC = .125; // giây
  // Vị trí vài chục bông mai trên cay-mai-bonsai.webp, tính theo % bề ngang và bề cao hình
  var BONG = [[43, 55.8], [39.2, 53.7], [71.8, 52.5], [67.6, 39.6], [40.6, 63.1], [70.1, 53.3], [16.8, 66.6], [45, 67.6], [66.7, 49.1], [57.8, 37.3], [53.3, 34.5],
    [64.7, 48.7], [19.7, 63.3], [63.5, 57.9], [65.3, 65.6], [64, 46.3], [66, 41], [67.5, 47.5], [52.6, 51.3], [74.1, 60.6], [33, 52.5], [62.8, 67.8],
    [48, 40.8], [49.6, 33], [63.2, 53.3], [42, 66.2], [65.4, 52.6], [67.6, 55.6], [77.8, 58.7], [66.9, 44.3], [26.7, 57.7], [28.7, 68.8], [18.9, 64.7],
    [55.8, 65.5], [33.2, 62], [49.2, 41.2], [76.9, 66.5], [50.1, 54.4], [44.7, 47], [13.9, 64.7], [85.5, 64.2], [86, 58.3], [70.1, 56.8], [53.7, 49.8]];

  function ngau(a, b) { return a + Math.random() * (b - a); }
  function gio(t) { return Math.exp(-Math.pow((t - GIO_LUC) / GIO_DAI, 2)); }

  /* Một cánh hoa: nằm yên trên bông tới lúc roi, bị gió cuốn đi, xuống tới dat (px) thì tan vào mây. co = cỡ cây so với bản vẽ */
  function duongBay(x, y, dat, roi, co) {
    var vx = 0, vy = 0, z = ngau(0, 360), lat = ngau(0, 360), pha = ngau(0, 6), nhip = ngau(2.2, 3.4), nang = ngau(.8, 1.25);
    var chieu = Math.random() < .5 ? -1 : 1, khung = [], t = roi, g, i = 0;
    function moc(tl, mo) {
      khung.push({ offset: Math.min(1, t / CHU_KY), opacity: mo, transform: 'translate(' + x.toFixed(1) + 'px,' + y.toFixed(1) + 'px) rotate(' + z.toFixed(0) + 'deg) rotateX(' + lat.toFixed(0) + 'deg) scale(' + tl + ')' });
    }
    t = 0; moc(.4, 0); t = roi - .25; moc(.4, 0); t = roi; moc(1, 1);
    while (y < dat && t < CHU_KY - .7) {
      t += BUOC; g = gio(t);
      vx += ((26 + 165 * g) * co * co / Math.max(co, .8) / nang - vx) * BUOC * 2.2;              // gió đẩy ngang; cây nhỏ (điện thoại) thì gió nhẹ hơn để hoa không bay hết ra ngoài
      vy += ((98 - 58 * g) * co * nang - vy) * BUOC * 1.8;               // rơi chậm, gió mạnh thì nâng lên
      x += (vx + 46 * co * Math.cos(pha + t * nhip) * (1 - .6 * g)) * BUOC; // lả lướt qua lại
      y += (vy + 18 * co * Math.sin(pha + t * nhip * 2)) * BUOC;
      z += chieu * (50 + 260 * g) * BUOC;
      lat += (80 + 260 * g) * BUOC;
      if (++i % 2 === 0) moc(1, 1);
    }
    t += .6; y += 10 * co; moc(.8, 0);
    t = CHU_KY; moc(.8, 0);
    return khung;
  }

  /* Đồ treo lắc như con lắc: gió đẩy sang phải, hết gió thì dao động tắt dần. day = độ dài dây (px) từ chỗ buộc tới
     đỉnh vật, tre = giây gió tới muộn hơn (gió đi từ trái sang), nang = góc gió đẩy, nhip = giây một lần đung đưa */
  function lungLay(vat, day, tre, nang, nhip) {
    var w = 2 * Math.PI / nhip, goc = 0, v = 0, khung = [], n = Math.round(CHU_KY / .02), i, t, k, rad;
    for (i = 0; i <= n; i++) {
      t = i * .02;
      if (i % 5 === 0) {
        k = goc * Math.min(1, (CHU_KY - t) / 1.5); // cuối chu kỳ về đúng thế đứng yên
        rad = k * Math.PI / 180;
        khung.push({ rotate: k.toFixed(2) + 'deg', translate: (-day * Math.sin(rad)).toFixed(2) + 'px ' + (day * (Math.cos(rad) - 1)).toFixed(2) + 'px' });
      }
      v += (w * w * (-nang * gio(t - tre) * (1 + .35 * Math.sin(t * 5)) - goc) - .26 * w * v) * .02;
      goc += v * .02;
    }
    return vat.animate(khung, { duration: CHU_KY * 1000, iterations: Infinity });
  }

  var dangLac = [];
  function lacDoTreo(hop, c) {
    dangLac.forEach(function (a) { a.cancel(); });
    dangLac = [];
    if (!c.width) return;
    hop.querySelectorAll('.tl-hai .tl-loc, .tl-hai .tl-den-cay, .tl-hai .tl-den').forEach(function (vat) {
      if (!vat.offsetWidth) return;
      var bao = vat.classList.contains('tl-loc'), x = (vat.offsetLeft + (vat.offsetParent === hop ? 0 : vat.offsetParent.getBoundingClientRect().left)) / innerWidth;
      var day = bao ? c.height * parseFloat(vat.style.getPropertyValue('--d')) / 100 : 0;
      dangLac.push(lungLay(vat, day, x * .8, bao ? ngau(9, 13) : ngau(6, 9), bao ? ngau(1.25, 1.6) : ngau(1.8, 2.2)));
    });
  }

  function tha(lop, cay, anh) {
    var c = cay.getBoundingClientRect(), k = lop.getBoundingClientRect(), i, la, b, roi, soCanh = c.width < 480 ? 32 : 54, co = c.width / 900, rong;
    lop.replaceChildren();
    lacDoTreo(lop.closest('dialog'), c);
    if (!c.width) return; // màn khác đang mở
    lop.style.translate = '';
    for (i = 0; i < soCanh; i++) {
      b = BONG[Math.floor(Math.random() * BONG.length)];
      // Phần lớn rụng dồn lúc gió tới, còn lại rụng lác đác sau cơn gió
      roi = i % 6 ? ngau(GIO_LUC - 1.7, GIO_LUC + 1.6) : ngau(GIO_LUC + 1.6, CHU_KY - 5);
      rong = c.width * ngau(.018, .029);
      la = document.createElement('i');
      la.style.cssText = 'width:' + rong.toFixed(1) + 'px;height:' + (rong * 1.42).toFixed(1) + 'px;background-image:url("' + anh + 'canh-hoa-mai.svg?v=1")';
      lop.appendChild(la);
      la.animate(duongBay(c.left - k.left + c.width * b[0] / 100, c.top - k.top + c.height * b[1] / 100, c.top - k.top + c.height * ngau(.9, 1.02), roi, Math.max(co, .55)),
        { duration: CHU_KY * 1000, iterations: Infinity });
    }
  }

  // Gọi một lần khi dựng hộp lì xì. Màn hái lộc hiện ra, ẩn đi hay đổi cỡ thì cỡ hình cây đổi theo, nhờ đó biết lúc thả và lúc dọn hoa
  window.tetGioQuaCayMai = function (hop, anh) {
    var lop = hop.querySelector('.tl-gio'), cay = hop.querySelector('.tl-cay-hinh'), cuon = hop.querySelector('.tl-cuon'), hen = 0, cu = 0;
    if (!lop || !lop.animate || !window.ResizeObserver || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    new ResizeObserver(function () { clearTimeout(hen); hen = setTimeout(function () { cu = cuon.scrollTop; tha(lop, cay, anh); }, 120); }).observe(cay);
    // Điện thoại thấp: cây cuộn được thì hoa đi theo cây
    cuon.addEventListener('scroll', function () { lop.style.translate = '0 ' + (cu - cuon.scrollTop) + 'px'; }, { passive: true });
  };
})();