// Health Coach docs site — small vanilla script. No build step.
(function () {
  'use strict';

  /* ---------- scroll reveal ---------- */
  var reveals = document.querySelectorAll('.reveal');
  if ('IntersectionObserver' in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); }
      });
    }, { threshold: 0.12 });
    reveals.forEach(function (el, i) { el.style.transitionDelay = (i % 4) * 60 + 'ms'; io.observe(el); });
  } else {
    reveals.forEach(function (el) { el.classList.add('in'); });
  }

  /* ---------- live dashboard preview ---------- */
  var TARGET = { kcal: 2150, protein: 110, carbs: 270, fat: 70, fibre: 30, water: 2.5 };
  var FOODS = {
    idli:    { name: '2 idlis',       kcal: 210, protein: 8,  carbs: 44, fat: 1.5, fibre: 2.4 },
    sambar:  { name: 'Sambar bowl',   kcal: 130, protein: 4,  carbs: 18, fat: 4,   fibre: 3.2 },
    dal:     { name: 'Dal bowl',      kcal: 180, protein: 9,  carbs: 26, fat: 4.5, fibre: 5.5 },
    paneer:  { name: 'Paneer 100 g',  kcal: 265, protein: 18, carbs: 3,  fat: 20,  fibre: 0 },
    eggs:    { name: '2 eggs',        kcal: 155, protein: 13, carbs: 1,  fat: 11,  fibre: 0 },
    coffee:  { name: 'Filter coffee', kcal: 90,  protein: 3,  carbs: 12, fat: 3,   fibre: 0 },
    banana:  { name: 'Banana',        kcal: 105, protein: 1,  carbs: 27, fat: 0.4, fibre: 3.1 }
  };
  var state = { items: [], water: 1.0 }; // litres logged

  var $ = function (id) { return document.getElementById(id); };
  var fmt = function (n) { return Math.round(n).toLocaleString('en-US'); };
  var pct = function (v, t) { return Math.max(0, Math.min(100, (v / t) * 100)); };

  function status(value, target) {
    var p = value / target;
    if (value <= 0) return { key: 'nodata', label: 'No data yet', cls: '' };
    if (p < 0.6) return { key: 'low', label: 'Building up', cls: 'warn' };
    if (p < 1.0) return { key: 'low', label: 'Building up', cls: 'warn' };
    if (p <= 1.12) return { key: 'ok', label: 'Target met', cls: '' };
    return { key: 'over', label: 'Over the limit', cls: 'bad' };
  }

  function setRing(el, p) { if (el) el.style.setProperty('--p', Math.max(0, Math.min(1, p)) * 100); }

  function render() {
    var sums = { kcal: 0, protein: 0, carbs: 0, fat: 0, fibre: 0 };
    state.items.forEach(function (k) {
      var f = FOODS[k];
      sums.kcal += f.kcal; sums.protein += f.protein; sums.carbs += f.carbs; sums.fat += f.fat; sums.fibre += f.fibre;
    });

    // calorie ring
    var kcalPct = sums.kcal / TARGET.kcal;
    setRing($('vRing'), Math.min(1, kcalPct));
    $('vRing').style.setProperty('--c', kcalPct > 1.1 ? '#E05252' : '#F4893B');
    $('vKcal').textContent = fmt(sums.kcal);
    $('vTarget').textContent = 'of ' + fmt(TARGET.kcal) + ' kcal';

    // macros
    [['vPro', 'vProRing', sums.protein, TARGET.protein],
     ['vCarb', 'vCarbRing', sums.carbs, TARGET.carbs],
     ['vFat', 'vFatRing', sums.fat, TARGET.fat]].forEach(function (m) {
      $(m[0]).textContent = Math.round(m[2]);
      setRing($(m[1]), m[2] / m[3]);
    });

    // for you cards
    var fibPct = pct(sums.fibre, TARGET.fibre), watPct = pct(state.water, TARGET.water);
    $('vMiniPro').textContent = Math.round(pct(sums.protein, TARGET.protein)) + '%';
    $('vMiniProV').textContent = Math.round(sums.protein) + ' / ' + TARGET.protein + ' g';
    $('vMiniFib').textContent = Math.round(fibPct) + '%';
    $('vMiniFibV').textContent = sums.fibre.toFixed(1) + ' / ' + TARGET.fibre + ' g';
    $('vMiniWat').textContent = Math.round(watPct) + '%';
    $('vMiniWatV').textContent = state.water.toFixed(1) + ' / ' + TARGET.water + ' L';

    // flashcard
    var onTrack = [sums.protein / TARGET.protein, sums.carbs / TARGET.carbs, sums.fat / TARGET.fat]
      .filter(function (p) { return p >= 0.85 && p <= 1.12; }).length;
    var overall = (pct(sums.protein, TARGET.protein) + pct(sums.carbs, TARGET.carbs) + pct(sums.fat, TARGET.fat)) / 3;
    $('vFcPct').textContent = Math.round(overall) + '%';
    $('vFcPct2').textContent = Math.round(overall) + '%';
    setRing($('vFcRing'), overall / 100); setRing($('vFcRing2'), overall / 100);
    $('vFcSub').textContent = onTrack + ' of 3 on track';

    var rows = [
      ['vFPro', 'vBarPro', 'vBarPro2', 'vProS', 'vNudgePro', sums.protein, TARGET.protein, 'g', 'Add 1 bowl dal or 2 eggs to close today\'s protein gap.'],
      ['vFCarb', 'vBarCarb', 'vBarCarb2', 'vCarbS', null, sums.carbs, TARGET.carbs, 'g', null],
      ['vFFat', 'vBarFat', 'vBarFat2', 'vFatS', null, sums.fat, TARGET.fat, 'g', null]
    ];
    rows.forEach(function (r) {
      var val = r[5], tgt = r[6];
      $(r[0]).textContent = Math.round(val) + ' / ' + tgt + ' ' + r[7];
      var w = pct(val, tgt) + '%';
      $(r[1]).style.width = w; $(r[2]).style.width = w;
      var st = status(val, tgt);
      $(r[3]).textContent = st.label;
      if (r[4]) {
        $(r[4]).textContent = state.items.length === 0
          ? 'Protein builds muscle and keeps you full.'
          : (val < tgt * 0.7 ? r[7] : 'Good protein today. Keep it steady.');
      }
    });

    // coach nudge
    var coach = $('vCoach'), box = coach.parentElement;
    box.classList.remove('warn', 'bad');
    if (state.items.length === 0) {
      coach.innerHTML = 'Log a meal to get your first nudge.';
    } else if (kcalPct > 1.1) {
      box.classList.add('bad');
      coach.innerHTML = 'You are <b>over your calorie target</b>. Keep the next meal light.';
    } else if (sums.protein < TARGET.protein * 0.7) {
      box.classList.add('warn');
      coach.innerHTML = 'Calories look fine. <b>Protein is low</b> — add dal, eggs or paneer.';
    } else if (sums.protein >= TARGET.protein * 0.85) {
      coach.innerHTML = '<b>Protein is on track.</b> Add vegetables for fibre and you are set.';
    } else {
      coach.innerHTML = 'Good start. Keep logging to see your full day.';
    }

    // count + chip pressed state
    $('vMealCount').textContent = state.items.length + (state.items.length === 1 ? ' item' : ' items');
  }

  document.querySelectorAll('.food').forEach(function (btn) {
    btn.addEventListener('click', function () {
      state.items.push(btn.dataset.id);
      // tiny feedback: pulse the button
      btn.animate([{ transform: 'scale(.96)' }, { transform: 'scale(1)' }], { duration: 180, easing: 'ease-out' });
      render();
    });
  });
  document.querySelectorAll('.vfab').forEach(function (btn) {
    btn.addEventListener('click', function () {
      if (btn.dataset.add === 'water') state.water = Math.min(5, +(state.water + 0.25).toFixed(2));
      if (btn.dataset.add === 'sleep') state.water = Math.min(5, state.water); // sleep tracked separately in the app
      btn.animate([{ transform: 'scale(.95)' }, { transform: 'scale(1)' }], { duration: 180, easing: 'ease-out' });
      render();
    });
  });
  $('vReset').addEventListener('click', function () { state.items = []; state.water = 1.0; render(); });

  function flip() { $('vFlip').classList.toggle('flipped'); }
  $('vFlip').addEventListener('click', flip);
  $('vFlip').addEventListener('keydown', function (e) { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); flip(); } });
  $('vFlipBtn').addEventListener('click', flip);

  // Today's date line, local to the reader
  try {
    $('vDate').textContent = new Date().toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });
  } catch (e) {}
  render();
})();
