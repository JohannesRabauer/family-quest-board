// Task timers: countdowns on cards and the task page, the alarm when time is up, and the
// "start now" / "finished" / "restart timer" buttons on the task page.
(function () {
  'use strict';

  const body = document.body;
  const running = new Set();
  const alarms = new Set();
  const stopButton = document.querySelector('[data-alarm-stop]');
  const ALARM_SECONDS = 10;
  let audio = null;
  let hideStop = null;

  function format(seconds) {
    const s = Math.max(0, Math.ceil(seconds));
    return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
  }

  function render(el, left) {
    const total = parseInt(el.dataset.total, 10) || 1;
    const text = el.querySelector('[data-timer-text]');
    if (text) { text.textContent = left <= 0 ? (body.dataset.msgTimerUp || '0:00') : format(left); }
    const bar = el.querySelector('.bar');
    if (bar) { bar.style.strokeDashoffset = String(Math.min(100, Math.max(0, 100 - left * 100 / total))); }
    el.classList.toggle('hurry', left > 0 && left <= 60);
    el.classList.toggle('up', left <= 0);
  }

  // ---------- Sound ----------
  // Browsers only allow sound after a tap, so the audio context is made (or woken up) on taps.
  // Alarms are scheduled ahead on the audio clock, which keeps running while the tab is in the
  // background; a push from the server covers a locked phone.
  function unlockAudio() {
    const Context = window.AudioContext || window.webkitAudioContext;
    if (!Context) { return; }
    try {
      if (!audio) { audio = new Context(); }
      if (audio.state === 'suspended') { audio.resume(); }
    } catch (e) { audio = null; return; }
    running.forEach((el) => { if (!el.alarm) { el.alarm = scheduleAlarm((el.timerEnd - Date.now()) / 1000); } });
  }
  document.addEventListener('pointerdown', unlockAudio, true);
  document.addEventListener('keydown', unlockAudio, true);

  // A gentle alarm clock: a soft three-note chime every second for ten seconds, getting louder.
  function scheduleAlarm(inSeconds) {
    if (!audio || audio.state === 'closed') { return null; }
    const at = audio.currentTime + Math.max(0, inSeconds);
    const master = audio.createGain();
    master.connect(audio.destination);
    const nodes = [];
    for (let s = 0; s < ALARM_SECONDS; s++) {
      const level = 0.05 + 0.2 * s / (ALARM_SECONDS - 1);
      [[0, 1047], [0.18, 784], [0.36, 1047]].forEach(([offset, freq]) => note(master, at + s + offset, freq, level, nodes));
    }
    const alarm = { master, nodes, at, end: at + ALARM_SECONDS + 0.5 };
    alarms.add(alarm);
    return alarm;
  }

  function note(destination, at, freq, level, nodes) {
    [[freq, 1], [freq * 2, 0.25]].forEach(([f, share]) => {
      const osc = audio.createOscillator();
      const gain = audio.createGain();
      osc.type = 'sine';
      osc.frequency.value = f;
      gain.gain.setValueAtTime(0.0001, at);
      gain.gain.exponentialRampToValueAtTime(level * share, at + 0.012);
      gain.gain.exponentialRampToValueAtTime(0.0001, at + 0.42);
      osc.connect(gain).connect(destination);
      osc.start(at);
      osc.stop(at + 0.45);
      nodes.push(osc);
    });
  }

  function cancelAlarm(alarm) {
    if (!alarm) { return; }
    alarms.delete(alarm);
    alarm.nodes.forEach((osc) => { try { osc.stop(); } catch (e) { /* already stopped */ } });
    alarm.master.disconnect();
  }

  function stopRinging() {
    alarms.forEach((alarm) => { if (audio && alarm.at <= audio.currentTime + 0.1) { cancelAlarm(alarm); } });
    if (stopButton) { stopButton.hidden = true; }
  }
  stopButton?.addEventListener('click', stopRinging);

  function showStopButton() {
    if (!stopButton) { return; }
    stopButton.hidden = false;
    clearTimeout(hideStop);
    hideStop = setTimeout(() => { stopButton.hidden = true; }, (ALARM_SECONDS + 1) * 1000);
  }

  function timeUp(el) {
    const card = el.closest('.card');
    const title = card ? card.dataset.title : document.querySelector('.task-detail h1')?.textContent.trim();
    window.fqb.toast('⏰ ' + (body.dataset.msgTimerUp || '') + (title ? ' – ' + title : ''), 'due');
    try { navigator.vibrate?.([300, 150, 300, 150, 600]); } catch (e) { /* not allowed yet */ }
    if (!el.alarm) { el.alarm = scheduleAlarm(0); }
    if (el.alarm) { showStopButton(); }
  }

  // ---------- Countdown ----------
  function tick() {
    running.forEach((el) => {
      if (!el.isConnected) { running.delete(el); cancelAlarm(el.alarm); return; }
      const left = (el.timerEnd - Date.now()) / 1000;
      render(el, left);
      if (left <= 0) {
        running.delete(el);
        timeUp(el);
      }
    });
  }

  // Remaining seconds come from the server, so a phone with a wrong clock still counts correctly.
  function run(el, remaining) {
    el.timerEnd = Date.now() + remaining * 1000;
    render(el, remaining);
    if (remaining > 0) {
      running.add(el);
      el.alarm = scheduleAlarm(remaining);
    }
  }

  function stop(el) {
    running.delete(el);
    cancelAlarm(el.alarm);
    el.alarm = null;
  }

  setInterval(tick, 250);
  document.addEventListener('visibilitychange', tick);

  // Used by the board when a card moves between columns.
  function startOnCard(card, remaining) {
    stopOnCard(card);
    card.querySelector('.duration-chip')?.remove();
    const chip = document.createElement('span');
    chip.className = 'chip timer-chip';
    chip.dataset.timer = '';
    chip.dataset.total = String((parseInt(card.dataset.duration, 10) || 0) * 60);
    chip.innerHTML = '⏳ <b data-timer-text></b>';
    card.querySelector('.card-meta')?.prepend(chip);
    run(chip, remaining);
  }

  function stopOnCard(card) {
    card.querySelectorAll('[data-timer]').forEach((el) => { stop(el); el.remove(); });
  }

  window.fqb.startTimer = startOnCard;
  window.fqb.stopTimer = stopOnCard;

  // ---------- Task page ----------
  function post(form) {
    return fetch(form.action, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json' },
      body: new URLSearchParams(new FormData(form)),
      credentials: 'same-origin'
    }).then((response) => {
      if (!response.ok) {
        return response.text().then((text) => { throw new Error(text || window.fqb.errorText()); });
      }
      return response.json();
    });
  }

  // Swaps in the fresh task panel instead of reloading, so the page keeps its permission to play sound.
  function refreshPanel(animation) {
    return fetch(location.href, { credentials: 'same-origin' })
      .then((response) => response.text())
      .then((html) => {
        const fresh = new DOMParser().parseFromString(html, 'text/html').querySelector('.task-detail');
        const old = document.querySelector('.task-detail');
        if (!fresh || !old) { location.reload(); return; }
        old.querySelectorAll('[data-timer]').forEach(stop);
        old.replaceWith(fresh);
        init(fresh);
        if (animation) { fresh.classList.add(animation); }
      })
      .catch(() => location.reload());
  }

  function bindStep(form) {
    form.addEventListener('submit', (e) => {
      e.preventDefault();
      if (form.dataset.ask && !window.confirm(form.dataset.ask)) { return; }
      const button = form.querySelector('button');
      button.disabled = true;
      post(form).then((result) => {
        const calm = window.fqb.calm();
        if (result.status === 'DOING' && form.querySelector('[name="to"]')) {
          launch(button);
          window.fqb.toast(form.dataset.msg || '🚀', 'gold');
          setTimeout(() => refreshPanel('wiggle'), calm ? 0 : 900);
        } else if (result.status === 'DOING') {
          refreshPanel('wiggle');
        } else {
          document.querySelector('.task-detail')?.classList.add('celebrate');
          document.querySelectorAll('.task-detail [data-timer]').forEach(stop);
          window.fqb.burst(button);
          if (result.points > 0) { window.fqb.floatText(button, '+' + result.points + ' ⭐'); }
          window.fqb.confetti(true);
          setTimeout(() => location.reload(), calm ? 300 : 2600);
        }
      }).catch((error) => {
        window.fqb.toast(error.message, 'error');
        button.disabled = false;
      });
    });
  }

  // A rocket that takes off from the button.
  function launch(element) {
    if (window.fqb.calm()) { return; }
    const rect = element.getBoundingClientRect();
    const rocket = document.createElement('div');
    rocket.className = 'rocket';
    rocket.textContent = '🚀';
    rocket.style.left = rect.left + rect.width / 2 + 'px';
    rocket.style.top = rect.top + rect.height / 2 + 'px';
    document.body.appendChild(rocket);
    window.fqb.burst(element);
    setTimeout(() => rocket.remove(), 1400);
  }

  function init(root) {
    root.querySelectorAll('[data-timer][data-remaining]').forEach((el) => run(el, parseFloat(el.dataset.remaining)));
    root.querySelectorAll('[data-task-step]').forEach(bindStep);
  }

  init(document);
})();
