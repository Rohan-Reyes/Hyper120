/* Hyper120 site script: no libraries, no trackers. Each block runs only on the page that has its elements. */
(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  var esc = function (t) { return String(t).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); };
  var label = { 120: ['p-ok', 'Up to 120'], 90: ['p-maybe', '90 max'], 60: ['p-amb', '60 max'] };

  // reveal on scroll (content stays visible without JS)
  document.documentElement.classList.add('js');
  var revs = document.querySelectorAll('.reveal');
  if ('IntersectionObserver' in window && !reduce) {
    var io = new IntersectionObserver(function (es) { es.forEach(function (e) { if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); } }); }, { rootMargin: '0px 0px -6% 0px' });
    revs.forEach(function (el) { io.observe(el); });
  } else revs.forEach(function (el) { el.classList.add('in'); });

  // supporters (from /supporters.json, newest first): hidden strip on the home page, chips on supporters.html
  var wall = $('supporters'), chipWall = $('wall-names');
  if (wall || chipWall) fetch('/supporters.json', { cache: 'no-cache' }).then(function (r) { return r.ok ? r.json() : null; }).then(function (d) {
    return (d && Array.isArray(d.diamond) ? d.diamond : []).map(function (x) { return String((x && x.name) || '').trim(); }).filter(Boolean).reverse();
  }).catch(function () { return []; }).then(function (names) {
    if (chipWall) {
      names.forEach(function (n, i) {
        var li = document.createElement('li'); li.textContent = n; li.style.setProperty('--i', Math.min(i, 30)); chipWall.append(li);
      });
      if (!names.length) $('wall-empty').hidden = false;
      else if (location.hash === '#qr') $('qr').scrollIntoView();   // the names pushed the QR down
      return;
    }
    if (!names.length) return;
    var el = $('supporters-names');
    names.forEach(function (n, i) {
      if (i) el.append(document.createTextNode('  ·  '));
      var s = document.createElement('span'); s.textContent = n; el.append(s);
    });
    wall.hidden = false;
  });

  // live stats (from /stats.json, as live): installs and active users
  var live = document.querySelectorAll('[data-stat]');
  if (live.length) fetch('/stats.json', { cache: 'no-cache' }).then(function (r) { return r.ok ? r.json() : null; }).then(function (s) {
    if (!s) return;
    var date = new Date(s.sampled_at), nf = new Intl.NumberFormat(), ok = false;
    live.forEach(function (m) {
      var v = s[m.dataset.stat];
      if (Number.isSafeInteger(v) && v >= 0) { m.textContent = nf.format(v); m.closest('.stat').hidden = false; ok = true; }
    });
    var t = $('stats-date');
    if (ok && t && Number.isFinite(date.getTime())) {
      t.dateTime = date.toISOString();
      t.textContent = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(date);
      $('stats-live-note').hidden = false;
    }
  }).catch(function () {});

  // lightbox
  var lb = $('lightbox');
  if (lb) {
    var lbi = $('lightbox-img'), last = null;
    var close = function () { lb.classList.remove('open'); if (last) last.focus(); };
    document.querySelectorAll('[data-zoom]').forEach(function (b) {
      b.addEventListener('click', function () { var img = b.querySelector('img'); lbi.src = img.src; lbi.alt = img.alt; last = b; lb.classList.add('open'); lb.focus(); });
    });
    lb.addEventListener('click', close);
    addEventListener('keydown', function (e) {
      if (!lb.classList.contains('open')) return;
      if (e.key === 'Tab') { e.preventDefault(); lb.focus(); }   // keep focus in the dialog
      else if (e.key === 'Escape' || e.key === 'Enter') { e.preventDefault(); close(); }   // not Space: its keyup would re-click the zoom button
    });
  }

  // copy buttons
  document.querySelectorAll('[data-copy]').forEach(function (b) {
    b.addEventListener('click', function () {
      var pre = $(b.dataset.copy);
      var text = Array.prototype.filter.call(pre.childNodes, function (n) { return n !== b; }).map(function (n) { return n.textContent; }).join('').trim();
      if (navigator.clipboard) navigator.clipboard.writeText(text).then(function () { b.textContent = 'Copied'; setTimeout(function () { b.textContent = 'Copy'; }, 1400); });
    });
  });

  // frame pacing lanes
  var lanes = Array.prototype.slice.call(document.querySelectorAll('.lane canvas'));
  if (lanes.length) {
    var PERIOD = 1.6, size = function (c) {
      var dpr = Math.min(devicePixelRatio || 1, 2);
      c.width = c.clientWidth * dpr; c.height = c.clientHeight * dpr;
      c.getContext('2d').setTransform(dpr, 0, 0, dpr, 0, 0);
    };
    lanes.forEach(size); addEventListener('resize', function () { lanes.forEach(size); if (reduce) requestAnimationFrame(draw); });
    var ease = function (p) { return 0.5 - 0.5 * Math.cos(p * Math.PI * 2); };
    var visible = true;
    if ('IntersectionObserver' in window) new IntersectionObserver(function (es) { visible = es[0].isIntersecting; if (visible && !reduce) requestAnimationFrame(draw); }).observe(lanes[0].parentNode.parentNode);
    var draw = function (now) {
      var t = (reduce ? 1.1e3 : now) / 1000;
      lanes.forEach(function (c) {
        var hz = +c.dataset.hz, ctx = c.getContext('2d'), w = c.clientWidth, h = c.clientHeight, r = 11, pad = r + 4;
        ctx.clearRect(0, 0, w, h);
        ctx.strokeStyle = '#26304a'; ctx.lineWidth = 2; ctx.setLineDash([2, 6]);
        ctx.beginPath(); ctx.moveTo(pad, h / 2); ctx.lineTo(w - pad, h / 2); ctx.stroke(); ctx.setLineDash([]);
        var frame = Math.floor(t * hz), trail = hz === 120 ? 12 : 6, col = hz === 120 ? '76,195,255' : '169,180,204';
        for (var k = trail; k >= 0; k--) {
          var ft = (frame - k) / hz, x = pad + ease((ft / PERIOD) % 1) * (w - pad * 2);
          ctx.beginPath(); ctx.arc(x, h / 2, k === 0 ? r : r * 0.8, 0, Math.PI * 2);
          ctx.fillStyle = k === 0 ? 'rgb(' + col + ')' : 'rgba(' + col + ',' + (0.32 * (1 - k / (trail + 1))) + ')';
          ctx.fill();
        }
      });
      if (!reduce && visible) requestAnimationFrame(draw);
    };
    requestAnimationFrame(draw);
  }

  // run once when an element comes into view
  var once = function (el, fn) {
    if (!('IntersectionObserver' in window)) return fn();
    var o = new IntersectionObserver(function (es) { if (es[0].isIntersecting) { o.disconnect(); fn(); } }, { threshold: 0.35 });
    o.observe(el);
  };
  var tween = function (a, b, ms, set) {
    var t0; if (reduce) return set(b);
    var f = function (t) { t0 = t0 || t; var k = Math.min(1, (t - t0) / ms); set(a + (b - a) * (1 - Math.pow(1 - k, 4))); if (k < 1) requestAnimationFrame(f); };
    requestAnimationFrame(f);
  };

  // numbers count up (the page already holds the final value)
  if (!reduce) document.querySelectorAll('[data-count]').forEach(function (el) {
    once(el, function () { tween(+el.dataset.from || 0, +el.dataset.count, 1400, function (v) { el.textContent = Math.round(v).toLocaleString('en-US'); }); });
  });

  // the story: the phone and the number follow the step in view
  var stage = $('stage');
  if (stage) {
    var bar = document.querySelector('header.site'), chaps = [].slice.call(document.querySelectorAll('.chap'));
    var pics = stage.querySelectorAll('img'), num = stage.querySelector('.st-num b'), shown = 120, goal = 120, run = 0, now = -1, wait = false;
    // the app icon's dial: 48 frame ticks lit as a motion trail; the story hides every second one at 60
    (function () {
      var N = 48, lit = 34, ramp = [[99, 102, 241], [56, 189, 248], [45, 212, 191]], h = '';
      for (var i = 0; i < N; i++) {
        var a = -Math.PI / 2 + i * 2 * Math.PI / N, t = 1 - (N - 1 - i) / (lit - 1), col = '#26304a', op = 0.6;
        if (t >= 0) { var k = Math.min(1, Math.floor(t * 2)), f = t * 2 - k; col = 'rgb(' + ramp[k].map(function (v, n) { return Math.round(v + (ramp[k + 1][n] - v) * f); }) + ')'; op = 0.25 + 0.75 * t; }
        h += '<line x1="' + (100 + 84 * Math.cos(a)) + '" y1="' + (100 + 84 * Math.sin(a)) + '" x2="' + (100 + 94 * Math.cos(a)) + '" y2="' + (100 + 94 * Math.sin(a)) + '" stroke="' + col + '" opacity="' + op.toFixed(2) + '"/>';
      }
      $('ring').innerHTML = h;
    })();
    var tag = stage.querySelector('.float.a'), TAGS = [['DISPLAY MODE', '120.0 Hz'], ['DISPLAY MODE', '60.0 Hz'], ['TICKED', '3 games'], ['REQUEST', 'Sent'], ['VERDICT', 'Works'], ['THEME', 'Light']];
    var fit = function () { document.documentElement.style.setProperty('--bar', bar.offsetHeight + 'px'); };
    var show = function (n) {
      if (n === now) return;
      if (now >= 0) { tag.children[0].textContent = TAGS[n][0]; tag.children[1].textContent = TAGS[n][1]; tag.classList.remove('swap'); void tag.offsetWidth; tag.classList.add('swap'); }
      now = n; stage.dataset.step = n;
      chaps.forEach(function (c, k) { c.classList.toggle('now', k === n); });
      pics.forEach(function (p, k) { p.classList.toggle('on', k === n || (n === 5 && k === 3)); if (k === n) p.removeAttribute('aria-hidden'); else p.setAttribute('aria-hidden', 'true'); });
      var to = +chaps[n].dataset.hz; stage.classList.toggle('low', to === 60);
      if (to !== goal) { goal = to; var id = ++run; tween(shown, to, 900, function (v) { if (id === run) { shown = v; num.textContent = Math.round(v); } }); }
    };
    var look = function () {
      wait = false;
      var small = innerWidth <= 900, line = small ? stage.getBoundingClientRect().bottom + 60 : innerHeight * 0.55, best = 0;
      chaps.forEach(function (c, k) { if (c.getBoundingClientRect().top <= line) best = k; });
      if (small && scrollY < 40) best = 0;
      show(best);
    };
    fit(); look();
    tag.addEventListener('animationend', function () { tag.classList.remove('swap'); });
    var rig = stage.querySelector('.st-rig');
    if (!reduce && matchMedia('(hover:hover)').matches) addEventListener('pointermove', function (e) {
      if (innerWidth <= 900 || scrollY > $('story').offsetHeight) return;
      rig.style.setProperty('--ry', (e.clientX / innerWidth - 0.5) * 14 + 'deg'); rig.style.setProperty('--rx', (0.5 - e.clientY / innerHeight) * 9 + 'deg');
    }, { passive: true });
    // nothing turns while the story is out of view
    if ('IntersectionObserver' in window) new IntersectionObserver(function (es) { stage.classList.toggle('idle', !es[0].isIntersecting); }).observe($('story'));
    addEventListener('scroll', function () { if (!wait) { wait = true; requestAnimationFrame(look); } }, { passive: true });
    addEventListener('resize', function () { fit(); look(); });
  }

  // landing mini game search
  var mq = $('mini-q');
  if (mq) {
    var mres = $('mini-res'), mall = $('mini-all'), mg = [];
    var mdraw = function () {
      var t = mq.value.trim().toLowerCase();
      var list = (t ? mg.filter(function (g) { return g.name.toLowerCase().includes(t) || g.packages.some(function (p) { return p.toLowerCase().includes(t); }); }) : mg.filter(function (g) { return g.cap === 120; })).slice(0, 4);
      mres.innerHTML = list.length ? list.map(function (g) { return '<li><b>' + esc(g.name) + '</b><span class="pill ' + label[g.cap][0] + '"><i></i>' + label[g.cap][1] + '</span></li>'; }).join('')
        : '<li class="none">Not in the list yet. <a class="lnk" href="supported.html#games">See all games</a></li>';
      mall.href = 'supported.html' + (t ? '?q=' + encodeURIComponent(t) : '') + '#games';
      mall.textContent = 'See all ' + mg.length + ' games →';
    };
    mq.addEventListener('input', mdraw);
    mq.addEventListener('keydown', function (e) { if (e.key === 'Enter') location.href = mall.href; });
    fetch('games.json', { cache: 'no-cache' }).then(function (r) { return r.json(); }).then(function (d) { mg = d.games; mdraw(); }).catch(function () {});
  }

  // full game list (supported.html)
  var q = $('q'), glist = $('glist'), chips = $('chips');
  if (q && glist && chips) {
    var games = [], cap = 0;
    var hl = function (t, s) { var e = esc(t); if (!s) return e; var i = t.toLowerCase().indexOf(s); return i < 0 ? e : esc(t.slice(0, i)) + '<mark>' + esc(t.slice(i, i + s.length)) + '</mark>' + esc(t.slice(i + s.length)); };
    var gdraw = function () {
      var s = q.value.trim().toLowerCase();
      var match = function (g) { return !s || g.name.toLowerCase().includes(s) || g.packages.some(function (p) { return p.toLowerCase().includes(s); }); };
      Array.prototype.forEach.call(chips.children, function (b) { var c = +b.dataset.cap; b.querySelector('span').textContent = games.filter(function (g) { return match(g) && (!c || g.cap === c); }).length; });
      var shown = games.filter(function (g) { return match(g) && (!cap || g.cap === cap); }).sort(function (a, b) { return b.cap - a.cap || a.name.localeCompare(b.name); });
      glist.innerHTML = shown.length ? shown.map(function (g) { return '<div class="grow" tabindex="0" role="button" aria-expanded="false"><b>' + hl(g.name, s) + '</b><span class="pill ' + label[g.cap][0] + '"><i></i>' + label[g.cap][1] + '</span><span class="short">' + esc(g.short) + '</span><span class="tip">' + esc(g.tip) + '</span></div>'; }).join('')
        : '<p class="gempty">No game matches "' + esc(q.value) + '". It may not be tested yet: if it has a 90/120 FPS option in its settings, Hyper120 asks the phone not to hold it at 60. Check it in a match. <a class="lnk" href="https://github.com/Rohan-Reyes/Hyper120/issues/new/choose" target="_blank" rel="noopener">Tell us how it runs →</a></p>';
      if ($('gcount')) $('gcount').textContent = shown.length === 1 ? '1 game' : shown.length + ' games';
      var url = new URL(location.href); s ? url.searchParams.set('q', q.value.trim()) : url.searchParams.delete('q'); history.replaceState(null, '', url);
    };
    var toggle = function (r) { if (!r) return; r.classList.toggle('open'); r.setAttribute('aria-expanded', r.classList.contains('open')); };
    glist.addEventListener('click', function (e) { toggle(e.target.closest('.grow')); });
    glist.addEventListener('keydown', function (e) { if ((e.key === 'Enter' || e.key === ' ') && e.target.classList.contains('grow')) { e.preventDefault(); toggle(e.target); } });
    chips.addEventListener('click', function (e) { var b = e.target.closest('button'); if (!b) return; cap = +b.dataset.cap; Array.prototype.forEach.call(chips.children, function (x) { x.classList.toggle('on', x === b); x.setAttribute('aria-pressed', x === b); }); gdraw(); });
    q.addEventListener('input', gdraw);
    q.value = new URLSearchParams(location.search).get('q') || '';
    fetch('games.json', { cache: 'no-cache' }).then(function (r) { return r.json(); }).then(function (d) { games = d.games; gdraw(); })
      .catch(function () { glist.innerHTML = '<p class="gempty">Couldn\'t load the game list. Try again in a moment.</p>'; if ($('gcount')) $('gcount').textContent = 'Couldn\'t load the game list.'; });
  }

  // phone catalogue (phones.html), same drawing as live
  var grid = $('grid');
  if (grid && q && $('brands')) {
    var NS = 'http://www.w3.org/2000/svg', phones = [], brand = '', uid = 0;
    var el = function (tag, cls, text) { var e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
    var sv = function (parent, tag, at) { var e = document.createElementNS(NS, tag); for (var k in at) e.setAttribute(k, at[k]); parent.append(e); return e; };
    var n = function (v) { return Number(v) || 0; }, hex = function (v, d) { return /^#[0-9a-f]{6}$/i.test(v) ? v : d; };
    var art = function (p) {
      var s = document.createElementNS(NS, 'svg'), id = 'p' + uid++;
      s.setAttribute('viewBox', '0 0 100 111'); s.setAttribute('class', 'art'); s.setAttribute('aria-hidden', 'true');
      var defs = sv(s, 'defs', {});
      var grad = function (name, a, b, op) { var g = sv(defs, 'linearGradient', { id: id + name, x1: 0, y1: 0, x2: 1, y2: 1 }); sv(g, 'stop', { offset: 0, 'stop-color': a, 'stop-opacity': op }); sv(g, 'stop', { offset: 1, 'stop-color': b, 'stop-opacity': op }); };
      grad('s', '#ffffff', '#000000', .2); grad('m', '#aeb9c9', '#3b4556', 1);
      var box = function (o, fill, extra) { var at = { x: o.x, y: o.y, width: o.w, height: o.h, rx: o.r, fill: fill }; for (var k in extra) at[k] = extra[k]; return sv(s, 'rect', at); };
      var back = { x: 1, y: 1, w: 98, h: 206, r: 14 };
      box(back, hex(p.body, '#334155'), {}); box(back, 'url(#' + id + 's)', { stroke: '#fff', 'stroke-opacity': .4, 'stroke-width': 1.2 });
      (p.islands || []).forEach(function (i) {
        var o = { x: n(i.x), y: n(i.y), w: n(i.w), h: n(i.h), r: Math.min(n(i.r), n(i.w) / 2, n(i.h) / 2) };
        box(o, hex(p.accent, '#1e293b'), {}); box(o, 'url(#' + id + 's)', { stroke: '#fff', 'stroke-opacity': .35, 'stroke-width': .9 });
      });
      (p.lenses || []).forEach(function (l) {
        var x = n(l.x), y = n(l.y), d = n(l.d) / 2;
        sv(s, 'circle', { cx: x, cy: y, r: d, fill: 'url(#' + id + 'm)' });
        sv(s, 'circle', { cx: x, cy: y, r: d * .86, fill: '#0a101c' });
        sv(s, 'circle', { cx: x, cy: y, r: d * .5, fill: '#14263f', stroke: '#38bdf8', 'stroke-opacity': .25, 'stroke-width': d * .07 });
        sv(s, 'circle', { cx: x - d * .3, cy: y - d * .32, r: d * .11, fill: '#fff', 'fill-opacity': .7 });
      });
      if (p.flash) { var w = Math.max(3, n(p.flash.w)), h = Math.max(3, n(p.flash.h)); box({ x: n(p.flash.x) - w / 2, y: n(p.flash.y) - h / 2, w: w, h: h, r: Math.min(w, h) / 2 }, '#fdf3d0', {}); }
      return s;
    };
    var card = function (p) {
      var c = el('div', 'glass pcard' + (p.lenses ? '' : ' plain')), works = n(p.works), all = n(p.reports), low = works * 2 < all ? 'low' : '';
      c.append(el('h2', '', p.name));
      if (p.chip) c.append(el('div', 'chipset ' + (/^[a-z]+$/.test(p.vendor) ? p.vendor : ''), p.chip + ' · ' + n(p.hz) + ' Hz'));
      var r = el('div', 'res');
      if (all) { r.append(el('b', low, works + ' of ' + all), ' got above 60 FPS'); } else r.textContent = 'No reports yet';
      c.append(r);
      var m = el('div', 'meter'), bar = el('i', low); bar.style.width = (all ? works / all * 100 : 0) + '%'; m.append(bar); c.append(m);
      var a = el('a', '', 'Report yours'); a.target = '_blank'; a.rel = 'noopener';
      a.href = 'https://github.com/Rohan-Reyes/Hyper120/issues/new?' + new URLSearchParams({ template: 'compatibility.yml', title: '[Compatibility] ' + p.name, device: p.name + ' (' + p.code + ')' });
      c.append(a);
      if (p.lenses) c.append(art(p));
      return c;
    };
    var pdraw = function () {
      var t = q.value.trim().toLowerCase();
      var list = phones.filter(function (p) { return p.name.toLowerCase().startsWith(brand) && [p.name, p.chip, p.code].join(' ').toLowerCase().includes(t); });
      grid.replaceChildren.apply(grid, list.length ? list.map(card) : [el('p', 'gempty', 'No phone matches that.')]);
      if ($('pcount')) $('pcount').textContent = list.length === 1 ? '1 phone' : list.length + ' phones';
    };
    q.addEventListener('input', pdraw);
    $('brands').addEventListener('click', function (e) {
      var b = e.target.closest('button'); if (!b) return;
      brand = b.dataset.b;
      Array.prototype.forEach.call(b.parentNode.children, function (o) { o.classList.toggle('on', o === b); o.setAttribute('aria-pressed', o === b); });
      pdraw();
    });
    fetch('phones.json').then(function (r) { if (!r.ok) throw 0; return r.json(); }).then(function (d) {
      phones = d.phones.sort(function (a, b) { return (!!b.lenses - !!a.lenses) || n(b.reports) - n(a.reports); });
      $('foot').textContent = phones.reduce(function (s, p) { return s + n(p.reports); }, 0) + ' reports, one vote per person and phone. Last change ' + d.updated + '. A game’s own 60 FPS limit counts against the phone too, so treat a low score as a hint. Drawings are ours, simplified.';
      pdraw();
    }).catch(function () { grid.replaceChildren(el('p', 'gempty', 'The catalog could not load. Please try again later.')); if ($('pcount')) $('pcount').textContent = 'The catalog could not load.'; });
  }

  // beta sign-up: same endpoint and fields as live
  var f = $('f');
  if (f && $('go')) {
    var msg = $('msg'), go = $('go'), lv = $('leave');
    var say = function (text, bad) { msg.textContent = text; msg.className = bad ? 'bad' : ''; };
    var busy = function (on) { go.disabled = on; lv.disabled = on; };   // one request at a time, from either button
    var send = function (leave) {
      var email = f.email.value.trim();
      if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) { say('Enter your email address.', true); f.email.focus(); return; }
      if (!leave && !f.consent.checked) { say('Tick the box first.', true); f.consent.focus(); return; }
      busy(true);
      say('Sending…');
      fetch('/api/beta/signup', { method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(leave ? { email: email, leave: true } : { email: email, phone: f.phone.value, website: f.website.value, consent: true }) })
        .then(function (r) { return r.json().then(function (j) { return { code: r.status, j: j }; }); })
        .then(function (r) {
          busy(false);
          if (r.j.ok) { say(leave ? 'Removed.' : "You're on the list."); if (!leave) f.reset(); }
          else say(r.j.error === 'email' ? 'That email address doesn’t look right.' : 'That didn’t work. Try again later.', true);
        })
        .catch(function () { busy(false); say('That didn’t work. Check your connection and try again.', true); });
    };
    f.addEventListener('submit', function (e) { e.preventDefault(); send(false); });
    $('leave').addEventListener('click', function () { send(true); });
  }
})();
