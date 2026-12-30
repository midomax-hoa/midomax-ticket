/* Đàn chim trên mặt trống đồng (Tết 2027): lúc đậu là logo xoay cùng trống; mỗi 45 giây cả đàn mở cánh,
   nối nhau chạy theo vành trống, bay chéo lên, nhỏ dần tới mất hẳn; vắng một lát rồi bay về, vào vành thì khép cánh lại thành logo ở đúng chỗ cũ.
   Mọi con đi chung một đường: vành trống -> vòng bay ngoài -> vành trống, con trước cách con sau 36 độ.
   Mỗi chuyến một cảnh: đội hình khác (DOI_HINH) và vài con hăng hái khác nhau làm trò (TRO), các con còn lại bay êm.
   Khung .tet-chim quay cùng trống nên toạ độ được xoay ngược lại, nhờ vậy hướng bay trên màn hình luôn cố định.
   Từng chỗ chỉnh hướng (--huong: độ, 0 = thẳng lên, dương = sang phải) và tầm xa (--xa: lần bề ngang trống) trong CSS. */
(function () {
    'use strict';
    if (!Element.prototype.animate || !CSS.supports('width', '1cqw') || matchMedia('(prefers-reduced-motion: reduce)').matches) return;

    const VONG = 45000, QUAY = 360 / VONG;             // trống quay một vòng / độ mỗi ms, khớp tet-trong-xoay
    const CAT_CANH = 2000, BAY = 27000, BUOC = 600;
    const R = .345, DO = Math.PI / 180, CUNG = R * DO; // bán kính vành chim đậu; độ dài ứng với 1 độ trên vành
    const KHUAT = 345;                                 // quãng khuất hẳn ở xa: dài hơn cả đàn (324 độ) nên có lúc trời vắng chim
    const NGHIENG = 11, TRUC = 29;                     // trong logo: thân ngóc lên 11 độ (bay thì nằm theo đường bay), cánh chếch 29 độ
    const muot = v => { v = Math.max(0, Math.min(1, v)); return v * v * (3 - 2 * v); };
    const du = (a, b) => ((a % b) + b) % b;
    const tren = g => ({ x: R * Math.sin(g * DO), y: -R * Math.cos(g * DO), g }); // g: góc theo chiều kim đồng hồ từ đỉnh

    /* Nhịp cánh như chim thật: đập 4 nhịp rồi khép cánh ra sau, lao đi như phản lực, lặp lại. Mỗi nhịp hạ cánh nhanh, nâng cánh chậm hơn.
       Trả về [cánh hạ bao nhiêu 0..1, đà -1..1 (tăng khi đập, tiêu dần khi lướt), cánh khép bao nhiêu 0..1] */
    const NHIP = 380, SO_NHIP = 4, LUOT = 1600;
    function nhipCanh(ms) {
        const dap = NHIP * SO_NHIP, t = du(ms, dap + LUOT);
        if (t >= dap) { const u = (t - dap) / LUOT; return [0, Math.cos(Math.PI * u), muot(u / .24) * muot((1 - u) / .24)]; }
        const i = Math.floor(t / NHIP), u = t / NHIP - i, q = u < .42 ? u / .42 : 1 + (u - .42) / .58;
        return [[.75, 1, 1, .7][i] * (.5 - .5 * Math.cos(Math.PI * q)), -Math.cos(Math.PI * t / dap), 0];
    }

    // Đội hình cả đàn. song: lượn sóng [biên độ, số sóng, 1 là hai tốp so le]; xoe: toả rộng ra. Độ dài tính theo bề ngang trống
    const DOI_HINH = [{}, { song: [.13, 2.5, 1] }, { xoe: .42 }, { song: [.13, 2, 0] }];
    /* Trò của những con hăng hái, kiểu máy bay phản lực biểu diễn, đầu luôn hướng tới trước.
       lan: số vòng lăn ngang quanh thân; dao: đảo cánh qua lại; lech: lạng sang hai bên; nga, vot: tách sang bên rồi vọt lên trước (độ) */
    const TRO = [{ lan: 2 }, { lan: 1, lech: .07 }, { dao: 1.15, lech: .11 }, { lan: 1, nga: .13, vot: 26 }];
    const NUA = .13; // nửa quãng làm trò, so với cả đường bay
    // Đang diễn tới đâu: 0 chưa tới, 1 đã xong
    const toi = (tro, v) => Math.max(0, Math.min(1, (v - tro.tam) / (2 * NUA) + .5));

    /* Mỗi chuyến chọn ngẫu nhiên 3-4 con không đứng cạnh nhau, mỗi con một trò lúc ra và một trò khác lúc về */
    function chonTro() {
        const dau = Math.floor(Math.random() * 10), doi = Math.floor(Math.random() * 4), chon = Math.random() < .5 ? [0, 3, 6] : [0, 2, 5, 7], tro = {};
        chon.forEach((c, i) => { tro[(dau + c) % 10] = [{ ...TRO[(doi + i) % 4], tam: .2 + .1 * Math.random() }, { ...TRO[(doi + i + 1) % 4], tam: .7 + .08 * Math.random() }]; });
        return tro;
    }

    /* Đường bay của con thứ k: ra ở mép phải, tới điểm xa nhất, về ở đỉnh trống (tính cho hướng 45 độ rồi xoay theo --huong) */
    function duongBay(huong, xa, doiHinh, tro, k) {
        const lech = huong - 45, f = xa * Math.SQRT1_2, ra = 100, e = tren(ra), n = tren(0), h = xa * .1;
        const doan = [[[e.x, e.y], [e.x + .06 * xa, e.y - .35 * xa], [f + h - .2 * xa, h - f + .2 * xa], [f, -f]],
            [[f, -f], [f - h - .1 * xa, -f - h + .1 * xa], [n.x + xa * .45, n.y], [n.x, n.y]]];
        const c = Math.cos(lech * DO), s = Math.sin(lech * DO), [cao, so, soLe] = doiHinh.song || [0, 0, 0];
        const goc = Array.from({ length: 161 }, (_, i) => {
            const d = doan[i > 80 ? 1 : 0], t = i > 80 ? (i - 80) / 80 : i / 80, m = 1 - t, he = [m * m * m, 3 * m * m * t, 3 * m * t * t, t * t * t];
            const [X, Y] = [0, 1].map(j => d.reduce((v, q, l) => v + q[j] * he[l], 0));
            return { x: X * c - Y * s, y: X * s + Y * c };
        });
        const chieu = (ds, i) => { const a = ds[Math.max(0, i - 1)], b = ds[Math.min(160, i + 1)], l = Math.hypot(b.x - a.x, b.y - a.y); return { x: (b.x - a.x) / l, y: (b.y - a.y) / l }; };
        // Lệch sang bên: mỗi con lượn một kiểu, cộng thêm đội hình và trò riêng; hai đầu bằng 0 để nhập vào vành trống êm
        const cong = goc.map((p, i) => {
            const v = i / 160, d = chieu(goc, i), song = cao * Math.sin(2 * Math.PI * so * v) * (soLe && k % 2 ? -1 : 1);
            const lac = (.045 * Math.sin(k * 2.1 + v * 13) + .015 * Math.sin(k * 4.7 + v * 23) + song + (doiHinh.xoe || 0) * (k * 4 % 10 - 4.5) / 9) * Math.sin(Math.PI * v) ** 2
                + tro.reduce((t, o) => { const u = Math.PI * toi(o, v); return t + (o.lech || 0) * Math.sin(2 * u) * Math.sin(u) + (o.nga || 0) * Math.sin(u) ** 2; }, 0);
            return { x: p.x - d.y * lac, y: p.y + d.x * lac };
        });
        let dai = 0;
        const diem = cong.map((p, i) => ({ ...p, v: i / 160, d: i ? dai += Math.hypot(p.x - cong[i - 1].x, p.y - cong[i - 1].y) / CUNG : 0 }));
        return { diem, tro, bay: dai, xaNhat: diem[80].d, sangPhai: huong > 0, ra: ra + lech, ve: lech };
    }

    /* Cả đàn: con nào đường ngắn thì khuất lâu hơn, nhờ vậy lúc rời và lúc về vành vẫn cách đều nhau */
    function lapDan(khung) {
        const css = getComputedStyle(khung), lay = (ten, md) => parseFloat(css.getPropertyValue(ten)) || md;
        const tro = chonTro(), dan = [...khung.children].map((_, k) => duongBay(lay('--huong', 0), lay('--xa', .9), DOI_HINH[khung.muc], tro[k] || [], k));
        const dai = Math.max(...dan.map(d => d.bay)) + KHUAT;
        return dan.map(d => ({ ...d, dai, khuat: dai - d.bay }));
    }

    /* Vị trí khi đã đi p độ kể từ mép thoát: âm là còn trên vành, quá vòng ngoài là đã về vành; v: 0..1 đã đi được bao nhiêu đường bay */
    function viTri(dg, p) {
        if (p <= 0) return { ...tren(dg.ra - p), v: 0 };
        if (p >= dg.dai) return { ...tren(dg.ve - (p - dg.dai)), v: 1 };
        if (p > dg.xaNhat) p = Math.max(dg.xaNhat, p - dg.khuat);
        let i = 1, j = dg.diem.length - 1;
        while (i < j) { const m = (i + j) >> 1; if (dg.diem[m].d >= p) j = m; else i = m + 1; }
        const a = dg.diem[i - 1], b = dg.diem[i], t = (p - a.d) / (b.d - a.d);
        return { x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t, v: a.v + (b.v - a.v) * t };
    }

    function khungHinh(dg, k) {
        const cho = 22 + 36 * k, dau = tren(cho), than = [], canh = [], canhBay = [], canhXa = [], matTrai = [], matPhai = [];
        const so = v => v.toFixed(3);
        // Đoạn đứng yên chỉ giữ mốc đầu và cuối
        const nap = (lop, moc) => {
            const [a, b] = lop.slice(-2);
            if (b && a.transform === moc.transform && b.transform === moc.transform && a.opacity === moc.opacity && b.opacity === moc.opacity) b.offset = moc.offset;
            else lop.push(moc);
        };
        /* Một cánh: cao = độ mở theo chiều đứng, cánh mảnh và dài ra khi sải */
        const theCanh = (lat, mo, cao, giuong, co) => `translateX(${so((co - 1) * 40)}%) scaleY(${so(lat * cao)}) rotate(${so(-(NGHIENG + giuong) * mo - TRUC)}deg) scale(${so(co * (1 + .2 * mo))}, ${so(co * (1 - .2 * mo))}) rotate(${TRUC}deg)`;
        /* lat: 1 cánh bên trái đường bay, -1 bên phải; mo: 0 là logo, 1 là đang bay; ha, nang, khep: từ nhipCanh */
        const ghi = (t, x, y, goc, co, lat, mo, ha, nang, khep, ro, caThan = true) => {
            const offset = t / VONG;
            // Hai cánh vỗ cùng lúc, luôn ở trên lưng; không đập xuống bụng hay đưa trước sau kẻo giống chèo thuyền
            const cao = 1 - .78 * mo * ha;
            // Đập cánh thì người nhích lên, lướt gió thì hạ dần
            if (caThan) than.push({ offset, opacity: +so(ro), transform: `translate(${so(x * 100)}cqw, ${so(y * 100)}cqw) rotate(${so(goc)}deg) translateY(${so(-.8 * mo * lat * co * nang)}cqw) scale(${so(co)})` });
            nap(matTrai, { offset, opacity: +so(Math.min(1, 1 + lat)), transform: `rotate(${so(-NGHIENG * mo)}deg)` });
            nap(matPhai, { offset, opacity: +so(Math.min(1, 1 - lat)), transform: `scaleY(-1) rotate(${so(-NGHIENG * mo)}deg)` });
            // Cánh logo và cánh sải cùng một thế, đổi qua nhau trong lúc mở hoặc khép cánh; mở hẳn rồi thì cánh logo đã ẩn, khỏi ghi
            const the = theCanh(lat, mo, cao, 14 - 33 * khep, 1);
            if (mo < 1) nap(canh, { offset, opacity: +so(Math.min(1, 2 - 2 * mo)), transform: the });
            nap(canhBay, { offset, opacity: +so(Math.min(1, 2 * mo)), transform: the });
            // Cánh bên kia xoè về phía đầu nhiều hơn để thấy rõ hai cánh; chỉ hiện khi bay
            nap(canhXa, { offset, opacity: +so(Math.min(1, mo * 2)), transform: theCanh(lat, mo, cao, 41 - 46 * khep, 1 - .1 * mo) });
        };
        let moCanh = null, roTruoc = 1, goc = cho; // cộng dồn để không quay giật qua mốc 360 độ
        ghi(0, dau.x, dau.y, goc, 1, 1, 0, 0, 0, 0, 1);
        // cach: còn bao nhiêu độ mới tới mép thoát; them: quãng đi thêm ngoài phần quay cùng trống để về đúng chỗ
        const cach = du(cho - QUAY * CAT_CANH - dg.ra, 360), them = dg.dai + dg.ve - dg.ra + 360;
        for (let i = 0; i <= BUOC; i++) {
            const tau = BAY * i / BUOC, deu = QUAY * tau + them * muot(i / BUOC) - cach;
            // Mở cánh ngay trước khi rời vành, hạ về đúng logo khi về vành
            const mo = muot((deu + 60) / 60) * muot((dg.dai + 60 - deu) / 60) * muot(i / BUOC * 25) * muot((1 - i / BUOC) * 25);
            // Nhịp tính từ lúc con chim đó mở cánh nên con nào rời trống cũng đang đập cánh; lúc lướt thì vọt lên trước một chút
            if (deu > -60 && moCanh === null) moCanh = tau;
            const [dap, nang, thu] = moCanh === null ? [0, 0, 0] : nhipCanh(tau - moCanh + (k % 3) * 160);
            const vDeu = viTri(dg, deu).v, p = deu - 14 * nang * mo + dg.tro.reduce((t, o) => t + (o.vot || 0) * Math.sin(Math.PI * toi(o, vDeu)) ** 2, 0);
            // xaDan: 0 ở vành trống, 1 ở nơi xa nhất
            const xaDan = Math.max(0, Math.min(1, p / dg.xaNhat, (dg.dai - p) / (dg.bay - dg.xaNhat)));
            const o = viTri(dg, p), a = viTri(dg, p - 1.5), b = viTri(dg, p + 1.5);
            // Lăn mình hoặc đảo cánh quanh thân; lúc lăn thì ngưng đập, khép bớt cánh cho giống phản lực
            let nghieng = 0, om = 0;
            dg.tro.forEach(t => {
                const u = toi(t, o.v);
                nghieng += 2 * Math.PI * (t.lan || 0) * muot(u) + (t.dao || 0) * Math.sin(4 * Math.PI * u) * Math.sin(Math.PI * u);
                if (t.lan) om = Math.max(om, Math.sin(Math.PI * u));
            });
            const ha = dap * (1 - om), khep = Math.max(thu, .6 * om);
            const xoay = QUAY * (CAT_CANH + tau), c = Math.cos(xoay * DO), s = Math.sin(xoay * DO);
            const huong = o.g !== undefined ? o.g : Math.atan2(b.y - a.y, b.x - a.x) / DO - 180;
            if (xaDan < 1) goc += du(huong + xoay - goc + 180, 360) - 180;
            // Chim nhìn ngang nên có trên có dưới: chặng bay về phía phải thì lật người để cánh luôn ở trên lưng
            const dangRa = p < dg.xaNhat, lan = Math.cos(nghieng);
            const lat = lan * (dangRa === dg.sangPhai ? 1 - 2 * muot((dangRa ? p : dg.dai - p) / 50) : 1);
            const co = 1 - .84 * xaDan ** 1.25, ro = muot((1 - xaDan) / .3);
            // Đang khuất hẳn hoặc còn đậu trên vành thì bỏ bớt mốc cho nhẹ; thân đi êm nên thưa gấp đôi cánh
            if ((ro > 0 || roTruoc > 0) && (mo > 0 || i % 4 === 0) || i % 20 === 0) ghi(CAT_CANH + tau, o.x * c - o.y * s, o.x * s + o.y * c, goc, co, lat, mo, ha, nang, khep, ro, i % 2 === 0 || !ro || !roTruoc);
            roTruoc = ro;
        }
        ghi(VONG, dau.x, dau.y, goc, 1, 1, 0, 0, 0, 0, 1);
        return [than, canh, canhBay, canhXa, matTrai, matPhai];
    }

    // Nhớ đội hình vừa bay để sang trang khác hay chuyến sau là một cảnh mới
    function mucKe() {
        let m = Math.floor(Math.random() * DOI_HINH.length);
        try { m = ((parseInt(sessionStorage.getItem('tetDoiHinh'), 10) + 1) || m) % DOI_HINH.length; sessionStorage.setItem('tetDoiHinh', m); } catch (e) { /* trình duyệt chặn lưu thì chọn ngẫu nhiên */ }
        return m;
    }

    function thaChim(khung) {
        const xoay = [khung, khung.parentElement].map(e => e.getAnimations().find(a => a.animationName === 'tet-trong-xoay')).find(Boolean);
        if (!xoay) return; // đang ẩn; khi hiện ra sẽ có animationstart
        (khung.dan || []).flat().forEach(a => a.cancel());
        if (khung.muc === undefined) khung.muc = mucKe();
        const dan = khung.dan = [], nhip = { duration: VONG, iterations: Infinity };
        // Tính từng con một để trang không khựng; dan khác đi nghĩa là đã thả lại đàn khác
        const tungCon = viec => { const bay = lapDan(khung); [...khung.children].forEach((con, k) => setTimeout(() => khung.dan === dan && viec(con, k, khungHinh(bay[k], k)), k * 40)); };
        tungCon((con, k, moc) => {
            const [b, em] = con.children, lop = [[con], [con, '::after'], [em], [con, '::before'], [b, '::before'], [b, '::after']];
            dan[k] = lop.map(([el, pseudoElement], i) => el.animate(moc[i], { ...nhip, pseudoElement }));
            xoay.ready.then(() => dan[k].forEach(a => { if (a.playState !== 'idle') a.startTime = xoay.startTime; }), () => {});
        });
        // Soạn chuyến sau trong lúc cả đàn đang đậu (hình đậu giữ nguyên là logo); tab bị ẩn nên hẹn trễ thì chờ lần đậu sau
        const DAU = CAT_CANH + BAY + 1000, henDoi = () => setTimeout(() => {
            if (khung.dan !== dan) return;
            const t = du(xoay.currentTime || 0, VONG);
            if (t >= DAU && t < VONG - 2000) {
                khung.muc = mucKe();
                tungCon((con, k, moc) => dan[k].forEach((a, i) => a.effect.setKeyframes(moc[i])));
            }
            henDoi();
        }, du(DAU - (xoay.currentTime || 0), VONG) + 200);
        henDoi();
    }

    document.querySelectorAll('.tet-chim').forEach(thaChim);
    // Mở thiệp hoặc đổi cỡ màn hình làm trống hiện lại từ đầu: thả chim lại cho khớp
    document.addEventListener('animationstart', e => {
        if (e.animationName !== 'tet-trong-xoay') return;
        const khung = e.target.matches('.tet-chim') ? e.target : e.target.querySelector(':scope > .tet-chim');
        if (khung) thaChim(khung);
    });
})();
