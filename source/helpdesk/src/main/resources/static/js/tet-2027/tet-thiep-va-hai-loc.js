/* Nút lì xì, thiệp chúc và hái lộc đầu xuân. Không gọi server: quẻ trong ngày giữ ở localStorage theo người dùng.
   Khoá "tet2027.loc.<tên đăng nhập>" = {day, que, bao}; ngày lấy từ server qua data-ngay của nút. */
(function () {
  'use strict';
  var NGAY_CUOI = '2027-02-20';
  var HEN_THUONG = 'Mai quay lại hái bao tiếp nhé';
  var HEN_CUOI = 'Hẹn anh chị em mùa lộc năm sau';
  var QUE = {
    'de': ['Đầu Đàn', 'Đi trước dẫn đường, việc khó cũng qua.'],
    'cau-long': ['Nhẹ Như Cầu', 'Việc tới tay là bay, ticket nào cũng gọn.'],
    'bong-da': ['Ghi Bàn', 'Đồng đội chuyền đúng chỗ, đầu năm ghi bàn liền.'],
    'pickleball': ['Phản Xạ', 'Chuyện gì tới cũng đỡ được.'],
    'giay': ['Bứt Tốc', 'Khởi động êm, về đích sớm.'],
    'thoi-vang': ['Đầy Kho', 'Lộc vào đều tay, túi ấm quanh năm.']
  };

  var mauNut = document.getElementById('tet-mau-nut-loc');
  var mauLoc = document.getElementById('tet-mau-loc');
  if (!mauNut || !mauLoc || !window.HTMLDialogElement || document.querySelector('.tet-nut-loc')) return;

  var nut = document.importNode(mauNut.content, true).querySelector('.tet-nut-loc');
  var cham = nut.querySelector('.tet-nut-loc-cham');
  var khoa = 'tet2027.loc.' + (nut.dataset.khoa || '');
  var hop = null, chon = null, henGio = 0, nenDung = [];
  var nho = null; // bản trong bộ nhớ, dùng khi localStorage bị chặn

  function hopLe(v) {
    return !!v && typeof v.day === 'string' && Object.prototype.hasOwnProperty.call(QUE, v.que);
  }

  function docLoc() {
    try {
      var v = JSON.parse(localStorage.getItem(khoa));
      if (hopLe(v)) return v;
    } catch (e) { /* bị chặn hoặc dữ liệu hỏng: dùng bản trong bộ nhớ */ }
    return nho;
  }

  function ghiLoc(v) {
    nho = v;
    try { localStorage.setItem(khoa, JSON.stringify(v)); } catch (e) { /* bị chặn: vẫn chơi được trong trang này */ }
  }

  function queHomNay() {
    var v = docLoc();
    return v && v.day === nut.dataset.ngay ? v.que : null;
  }

  function boc() {
    var cu = docLoc();
    var ds = Object.keys(QUE).filter(function (k) { return !cu || k !== cu.que; });
    return ds[Math.floor(Math.random() * ds.length)];
  }

  function capNhatCham() { cham.hidden = !!queHomNay(); }

  function moMan(ten) {
    hop.querySelectorAll('[data-man]').forEach(function (m) { m.hidden = m.dataset.man !== ten; });
    var tieuDe = hop.querySelector('[data-man="' + ten + '"] h2');
    hop.setAttribute('aria-labelledby', tieuDe.id);
    tieuDe.focus({ preventScroll: true });
  }

  function moQue(ma) {
    var anh = nut.dataset.anh + 'que-' + ma + '.svg?v=1';
    hop.querySelectorAll('[data-anh-que]').forEach(function (i) { i.src = anh; });
    hop.querySelector('[data-ten-que]').textContent = QUE[ma][0];
    hop.querySelector('[data-loi-que]').textContent = QUE[ma][1];
    hop.querySelector('[data-hen]').textContent = nut.dataset.ngay === NGAY_CUOI ? HEN_CUOI : HEN_THUONG;
    moMan('que');
  }

  // Đã hái hôm nay thì cây vẫn hiện, thiếu đúng bao đã hái; nút chính mở lại quẻ
  function moCay() {
    var ma = queHomNay(), baoDaHai = ma ? docLoc().bao : -1;
    var nutHai = hop.querySelector('[data-viec="hai"]');
    hop.querySelectorAll('.tl-loc').forEach(function (b, i) { b.disabled = !!ma; b.hidden = i === baoDaHai; });
    hop.querySelector('[data-luot]').textContent = ma ? 'Hôm nay đã hái lộc rồi' : 'Hôm nay còn 1 lượt';
    nutHai.textContent = ma ? 'Xem lại quẻ hôm nay' : 'Hái bao này';
    nutHai.disabled = !ma;
    moMan('hai');
  }

  function chonBao(bao) {
    if (henGio) return;
    chon = bao;
    hop.querySelectorAll('.tl-loc').forEach(function (b) { b.setAttribute('aria-pressed', String(b === bao)); });
    hop.querySelector('[data-viec="hai"]').disabled = !bao;
  }

  function hai() {
    if (henGio) return;
    capNhatNgay(); // cây có thể đã mở từ trước nửa đêm
    var ma = queHomNay();
    if (!chon) { if (ma) moQue(ma); else moCay(); return; }
    // Tab khác có thể đã hái trong lúc cây đang mở: giữ nguyên quẻ và bao đã có
    if (!ma) {
      ma = boc();
      ghiLoc({ day: nut.dataset.ngay, que: ma, bao: Array.from(hop.querySelectorAll('.tl-loc')).indexOf(chon) });
      capNhatCham();
    }
    chon.classList.add('dang-hai');
    var cho = matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 620;
    henGio = setTimeout(function () { xoaChon(); moQue(ma); }, cho);
  }

  function xoaChon() {
    clearTimeout(henGio);
    henGio = 0;
    if (chon) chon.classList.remove('dang-hai');
    chonBao(null);
  }

  // Hộp che kín trang nên hiệu ứng lặp phía sau (đàn chim, đèn, trống) tạm dừng cho nhẹ máy, đóng hộp thì chạy tiếp
  function dungNen() {
    nenDung = document.getAnimations().filter(function (a) {
      var e = a.effect; return a.playState === 'running' && e && e.target && !hop.contains(e.target) && e.getTiming().iterations === Infinity;
    });
    nenDung.forEach(function (a) { a.pause(); });
  }

  function dungHop() {
    hop = document.importNode(mauLoc.content, true).querySelector('dialog');
    document.body.appendChild(hop);
    if (window.tetGioQuaCayMai) window.tetGioQuaCayMai(hop, nut.dataset.anh);
    hop.addEventListener('click', function (e) {
      var bao = e.target.closest('.tl-loc');
      if (bao) { chonBao(bao); return; }
      var viec = e.target.closest('[data-viec]');
      if (!viec) return;
      if (viec.dataset.viec === 'nhan') moCay();
      else if (viec.dataset.viec === 'hai') hai();
      else hop.close();
    });
    hop.addEventListener('close', function () {
      xoaChon();
      nenDung.forEach(function (a) { if (a.playState === 'paused') a.play(); });
      nenDung = [];
      document.documentElement.classList.remove('tet-khoa-cuon');
      capNhatCham();
      nut.focus({ preventScroll: true });
    });
  }

  // Trang mở qua đêm: ngày in lúc tải trang đã cũ thì lấy ngày hiện tại theo giờ Việt Nam
  function capNhatNgay() {
    var nay = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' }); // yyyy-MM-dd
    if (nay > nut.dataset.ngay) nut.dataset.ngay = nay;
    capNhatCham();
  }

  nut.addEventListener('click', function () {
    capNhatNgay();
    if (nut.dataset.ngay > NGAY_CUOI) { location.reload(); return; } // hết mùa lộc
    if (!hop) dungHop();
    if (hop.open) return;
    document.documentElement.classList.add('tet-khoa-cuon');
    hop.showModal();
    dungNen();
    if (queHomNay()) moCay(); else moMan('thiep');
  });

  // Hái ở tab khác thì chấm "1" ở tab này cũng tắt
  window.addEventListener('storage', function (e) { if (e.key === khoa) capNhatCham(); });
  window.addEventListener('pageshow', capNhatNgay);
  document.addEventListener('visibilitychange', function () { if (!document.hidden) capNhatNgay(); });

  capNhatCham();
  document.body.appendChild(nut);
})();
