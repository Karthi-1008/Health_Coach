// Health Coach docs site — one small vanilla script. No build step, no framework.
(function () {
  'use strict';

  var $ = function (id) { return document.getElementById(id); };

  /* ================= scroll reveal ================= */
  var reveals = document.querySelectorAll('.reveal');
  if ('IntersectionObserver' in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); }
      });
    }, { threshold: 0.1 });
    reveals.forEach(function (el, i) { el.style.transitionDelay = (i % 4) * 70 + 'ms'; io.observe(el); });
  } else {
    reveals.forEach(function (el) { el.classList.add('in'); });
  }

  /* ================= call preview ================= */
  var CALL_SCRIPT = [
    { user: 'I had two idlis and sambar for breakfast.', reply: 'Saved: 2 idlis and a bowl of sambar. Was the sambar homemade or from a packet?' },
    { user: 'Homemade.', reply: 'Got it. I will ask for the ingredients next time. You are at 340 kcal so far.' },
    { user: 'How am I doing today?', reply: 'Calories are fine for this hour. Protein is a little low. Add dal, eggs or paneer to your next meal.' }
  ];

  var call = { phase: 'off', turn: 0, token: 0, timers: [] };

  function clearCallTimers() {
    call.token++;
    call.timers.forEach(clearTimeout);
    call.timers = [];
  }
  function later(fn, ms) {
    var tok = call.token;
    call.timers.push(setTimeout(function () { if (tok === call.token) fn(); }, ms));
  }
  function addLog(who, text) {
    var box = $('cLog');
    var row = document.createElement('div');
    row.className = 'log-line ' + who;
    if (who === 'note') {
      row.textContent = text;
    } else {
      var w = document.createElement('span');
      w.className = 'who';
      w.textContent = who === 'you' ? 'You' : 'Coach';
      var t = document.createElement('span');
      t.textContent = text;
      row.appendChild(w);
      row.appendChild(t);
    }
    box.appendChild(row);
    while (box.children.length > 4) box.removeChild(box.firstChild);
    box.scrollTop = box.scrollHeight;
  }

  function setCallPhase(phase) {
    call.phase = phase;
    var st = $('cState'), orb = $('cOrb'), title = $('cTitle'), hint = $('cHint');
    $('cYou').classList.toggle('on', phase === 'listening');
    $('cCoach').classList.toggle('on', phase === 'thinking' || phase === 'speaking');
    $('cStart').hidden = phase !== 'off';
    $('cEnd').hidden = phase === 'off';
    $('cInterrupt').hidden = phase !== 'speaking';
    orb.className = 'orb';
    if (phase === 'listening') {
      st.textContent = 'MIC ON'; st.className = 'call-state on';
      orb.classList.add('listening', 'active');
      title.textContent = 'Your turn — I\u2019m listening';
      hint.textContent = 'Speak when you are ready. I wait for you to finish.';
    } else if (phase === 'thinking') {
      st.textContent = 'MIC OFF'; st.className = 'call-state off';
      orb.classList.add('thinking', 'active');
      title.textContent = 'Thinking about your answer\u2026';
      hint.textContent = 'Please wait. The coach will answer, then listen again.';
    } else if (phase === 'speaking') {
      st.textContent = 'MIC OFF'; st.className = 'call-state off';
      orb.classList.add('speaking', 'active');
      title.textContent = 'Coach is speaking';
      hint.textContent = 'Tap \u201cInterrupt & talk\u201d to stop the reply and speak right away.';
    } else if (phase === 'gap') {
      st.textContent = 'MIC OFF'; st.className = 'call-state off';
      orb.classList.add('ready', 'paused');
      title.textContent = 'Your turn in a moment\u2026';
      hint.textContent = 'A short gap, so the mic does not hear the end of the reply.';
    } else {
      st.textContent = 'Call off'; st.className = 'call-state off';
      orb.classList.add('ready', 'paused');
      title.textContent = 'Call off';
      hint.textContent = 'Tap \u201cStart call\u201d to watch one call move from turn to turn.';
      $('cLive').textContent = '';
    }
  }

  function runListening() {
    var line = CALL_SCRIPT[call.turn % CALL_SCRIPT.length];
    setCallPhase('listening');
    $('cLive').textContent = '';
    later(function () { $('cLive').textContent = 'You: ' + line.user; }, 900);
    later(function () {
      $('cLive').textContent = '';
      addLog('you', line.user);
      setCallPhase('thinking');
      later(function () { runSpeaking(line); }, 1500);
    }, 2700);
  }

  function runSpeaking(line) {
    setCallPhase('speaking');
    addLog('coach', line.reply);
    $('cLive').textContent = 'Coach: ' + line.reply;
    var speakMs = Math.max(2300, line.reply.length * 40);
    later(function () {
      $('cLive').textContent = '';
      setCallPhase('gap');
      later(function () { call.turn++; runListening(); }, 700);
    }, speakMs);
  }

  function startCall() {
    clearCallTimers();
    $('cLog').innerHTML = '';
    addLog('note', 'Call started. The mic opens for your turn.');
    call.turn = 0;
    runListening();
  }

  function interruptCall() {
    if (call.phase !== 'speaking') return;
    var tok = call.token;
    call.timers.forEach(clearTimeout);
    call.timers = [];
    call.token = tok;
    addLog('note', 'You interrupted. The voice stops at once and the mic opens for your turn.');
    call.turn++;
    runListening();
  }

  function endCall() {
    clearCallTimers();
    setCallPhase('off');
    addLog('note', 'Call ended. The mic and the voice are both off.');
  }

  if ($('callCard')) {
    $('cStart').addEventListener('click', startCall);
    $('cInterrupt').addEventListener('click', interruptCall);
    $('cEnd').addEventListener('click', endCall);
  }

  /* ================= dashboard preview ================= */
  var TARGET = { kcal: 2150, protein: 110, carbs: 270, fat: 70, fibre: 30, water: 2.5 };
  var FOODS = {
    idli:   { name: '2 idlis',        src: 'seed', kcal: 210, protein: 8,  carbs: 44, fat: 1.5, fibre: 2.4 },
    sambar: { name: 'Sambar bowl',    src: 'seed', kcal: 130, protein: 4,  carbs: 18, fat: 4,   fibre: 3.2 },
    dal:    { name: 'Dal bowl',       src: 'seed', kcal: 180, protein: 9,  carbs: 26, fat: 4.5, fibre: 5.5 },
    paneer: { name: 'Paneer 100 g',   src: 'usda', kcal: 265, protein: 18, carbs: 3,  fat: 20,  fibre: 0 },
    eggs:   { name: '2 boiled eggs',  src: 'usda', kcal: 155, protein: 13, carbs: 1,  fat: 11,  fibre: 0 },
    coffee: { name: 'Filter coffee',  src: 'usda', kcal: 90,  protein: 3,  carbs: 12, fat: 3,   fibre: 0 },
    banana: { name: 'Banana',         src: 'usda', kcal: 105, protein: 1,  carbs: 27, fat: 0.4, fibre: 3.1 }
  };
  var state = { items: [], water: 1.0 };

  var fmt = function (n) { return Math.round(n).toLocaleString('en-US'); };
  var pct = function (v, t) { return Math.max(0, Math.min(100, (v / t) * 100)); };

  function status(value, target) {
    if (value <= 0) return { key: 'nodata', label: 'No data yet' };
    var p = value / target;
    if (p < 1.0) return { key: 'low', label: 'Building up' };
    if (p <= 1.12) return { key: 'ok', label: 'Target met' };
    return { key: 'over', label: 'Over the limit' };
  }

  function setRing(el, p) { if (el) el.style.setProperty('--p', Math.max(0, Math.min(1, p)) * 100); }

  function renderSaved(food) {
    var box = $('vSaved');
    if (!box) return;
    box.innerHTML = '';
    if (!food) {
      var hint = document.createElement('span');
      hint.textContent = 'Saved card will appear here with the food\u2019s data source.';
      box.appendChild(hint);
      return;
    }
    var s = document.createElement('span');
    s.appendChild(document.createTextNode('Saved: '));
    var b = document.createElement('b');
    b.textContent = food.name;
    s.appendChild(b);
    s.appendChild(document.createTextNode(' \u00b7 '));
    var tag = document.createElement('span');
    tag.className = 'src-tag ' + (food.src === 'seed' ? 'seed' : 'usda');
    tag.textContent = food.src === 'seed' ? 'Data: India seed table (approximate)' : 'Data: USDA FoodData Central';
    s.appendChild(tag);
    box.appendChild(s);
  }

  function render() {
    if (!$('vRing')) return;
    var sums = { kcal: 0, protein: 0, carbs: 0, fat: 0, fibre: 0 };
    state.items.forEach(function (k) {
      var f = FOODS[k];
      sums.kcal += f.kcal; sums.protein += f.protein; sums.carbs += f.carbs; sums.fat += f.fat; sums.fibre += f.fibre;
    });

    var kcalPct = sums.kcal / TARGET.kcal;
    setRing($('vRing'), Math.min(1, kcalPct));
    $('vRing').style.setProperty('--c', kcalPct > 1.1 ? '#E05252' : '#F4893B');
    $('vKcal').textContent = fmt(sums.kcal);

    [['vPro', 'vProRing', sums.protein, TARGET.protein],
     ['vCarb', 'vCarbRing', sums.carbs, TARGET.carbs],
     ['vFat', 'vFatRing', sums.fat, TARGET.fat]].forEach(function (m) {
      $(m[0]).textContent = Math.round(m[2]);
      setRing($(m[1]), m[2] / m[3]);
    });

    var fibPct = pct(sums.fibre, TARGET.fibre), watPct = pct(state.water, TARGET.water);
    $('vMiniPro').textContent = Math.round(pct(sums.protein, TARGET.protein)) + '%';
    $('vMiniProV').textContent = Math.round(sums.protein) + ' / ' + TARGET.protein + ' g';
    $('vMiniFib').textContent = Math.round(fibPct) + '%';
    $('vMiniFibV').textContent = sums.fibre.toFixed(1) + ' / ' + TARGET.fibre + ' g';
    $('vMiniWat').textContent = Math.round(watPct) + '%';
    $('vMiniWatV').textContent = state.water.toFixed(1) + ' / ' + TARGET.water + ' L';

    var onTrack = [sums.protein / TARGET.protein, sums.carbs / TARGET.carbs, sums.fat / TARGET.fat]
      .filter(function (p) { return p >= 0.85 && p <= 1.12; }).length;
    var overall = (pct(sums.protein, TARGET.protein) + pct(sums.carbs, TARGET.carbs) + pct(sums.fat, TARGET.fat)) / 3;
    $('vFcPct').textContent = Math.round(overall) + '%';
    $('vFcPct2').textContent = Math.round(overall) + '%';
    setRing($('vFcRing'), overall / 100); setRing($('vFcRing2'), overall / 100);
    $('vFcSub').textContent = onTrack + ' of 3 on track';

    var rows = [
      ['vFPro', 'vBarPro', 'vBarPro2', 'vFProS', 'vNudgePro', sums.protein, TARGET.protein, 'Add 1 bowl dal or 2 eggs to close today\u2019s protein gap.'],
      ['vFCarb', 'vBarCarb', 'vBarCarb2', 'vFCarbS', null, sums.carbs, TARGET.carbs, null],
      ['vFFat', 'vBarFat', 'vBarFat2', 'vFFatS', null, sums.fat, TARGET.fat, null]
    ];
    rows.forEach(function (r) {
      var val = r[5], tgt = r[6];
      $(r[0]).textContent = Math.round(val) + ' / ' + tgt + ' g';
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

    var coach = $('vCoach'), box = coach.parentElement;
    box.classList.remove('warn', 'bad');
    if (state.items.length === 0) {
      coach.textContent = 'Log a meal to get your first nudge.';
    } else if (kcalPct > 1.1) {
      box.classList.add('bad');
      coach.textContent = 'You are over your calorie target. Keep the next meal light.';
    } else if (sums.protein < TARGET.protein * 0.7) {
      box.classList.add('warn');
      coach.textContent = 'Calories look fine. Protein is low \u2014 add dal, eggs or paneer.';
    } else if (sums.protein >= TARGET.protein * 0.85) {
      coach.textContent = 'Protein is on track. Add vegetables for fibre and you are set.';
    } else {
      coach.textContent = 'Good start. Keep logging to see your full day.';
    }

    $('vMealCount').textContent = state.items.length + (state.items.length === 1 ? ' item' : ' items');
  }

  document.querySelectorAll('.food').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var f = FOODS[btn.dataset.id];
      state.items.push(btn.dataset.id);
      renderSaved(f);
      btn.animate([{ transform: 'scale(.96)' }, { transform: 'scale(1)' }], { duration: 180, easing: 'ease-out' });
      render();
    });
  });
  document.querySelectorAll('.vfab').forEach(function (btn) {
    btn.addEventListener('click', function () {
      if (btn.dataset.add === 'water') state.water = Math.min(5, +(state.water + 0.25).toFixed(2));
      if (btn.dataset.add === 'water2') state.water = Math.min(5, +(state.water + 1).toFixed(2));
      btn.animate([{ transform: 'scale(.95)' }, { transform: 'scale(1)' }], { duration: 180, easing: 'ease-out' });
      render();
    });
  });
  if ($('vReset')) {
    $('vReset').addEventListener('click', function () {
      state.items = []; state.water = 1.0; renderSaved(null); render();
    });
  }
  function flip() { $('vFlip').classList.toggle('flipped'); }
  if ($('vFlip')) {
    $('vFlip').addEventListener('click', flip);
    $('vFlip').addEventListener('keydown', function (e) { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); flip(); } });
    $('vFlipBtn').addEventListener('click', flip);
  }
  try {
    $('vDate').textContent = new Date().toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' });
  } catch (e) {}
  render();

  /* ================= USDA key card preview ================= */
  var fdbForm = $('fdbForm');
  if (fdbForm) {
    fdbForm.addEventListener('submit', function (e) {
      e.preventDefault();
      var input = $('fdbKey'), btn = $('fdbBtn'), msg = $('fdbMsg');
      var using = $('fdbUsing'), last = $('fdbLast');
      var key = input.value.trim();
      btn.disabled = true;
      btn.textContent = 'Checking\u2026';
      msg.className = 'set-msg';
      msg.textContent = 'Sending one small test request to USDA\u2026';
      setTimeout(function () {
        btn.disabled = false;
        btn.textContent = 'Save key';
        if (!key) {
          using.textContent = 'In use: Shared DEMO_KEY';
          last.textContent = 'Last test: test lookup (apple) \u2192 USDA FoodData Central (USDA: ok)';
          msg.className = 'set-msg ok';
          msg.textContent = 'No personal key saved. The shared DEMO_KEY works, but only for a few lookups a day.';
        } else if (key.length < 20) {
          using.textContent = 'In use: Shared DEMO_KEY (the new key was not accepted)';
          last.textContent = 'Last test: test lookup (apple) \u2192 not saved (USDA: HTTP 401)';
          msg.className = 'set-msg bad';
          msg.textContent = 'USDA rejected this key. Check that you copied the whole key.';
        } else {
          using.textContent = 'In use: Your USDA key (\u2026' + key.slice(-4) + ')';
          last.textContent = 'Last test: test lookup (apple) \u2192 USDA FoodData Central (USDA: ok)';
          msg.className = 'set-msg ok';
          msg.textContent = 'USDA FoodData Central answered. Food lookups will use this key.';
        }
      }, 700);
    });
  }
})();
