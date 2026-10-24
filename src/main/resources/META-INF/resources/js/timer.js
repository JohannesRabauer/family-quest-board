// Task timers: countdowns on cards and the task page, plus the "start now" / "finished" buttons.
(function () {
  'use strict';

  const body = document.body;
  const running = new Set();
  let audio = null;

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

  // The browser only allows sound after a tap, so the audio context is made on the first one.
  document.addEventListener('pointerdown', () => {
    if (audio || !window.AudioContext) { return; }
    try { audio = new AudioContext(); } catch (e) { /* no sound then */ }
  }, { once: true });

  function chime() {
    navigator.vibrate?.([200, 100, 200, 100, 400]);
    if (!audio) { return; }
    [660, 880, 1320].forEach((freq, i) => {
      const osc = audio.createOscillator();
      const gain = audio.createGain();
      const at = audio.currentTime + i * 0.22;
      osc.frequency.value = freq;
      gain.gain.setValueAtTime(0.0001, at);
      gain.gain.exponentialRampToValueAtTime(0.3, at + 0.02);
      gain.gain.exponentialRampToValueAtTime(0.0001, at + 0.5);
      osc.connect(gain).connect(audio.destination);
      osc.start(at);
      osc.stop(at + 0.55);
    });
  }

  function timeUp(el) {
    const card = el.closest('.card');
    const title = card ? card.dataset.title : document.querySelector('h1')?.textContent.trim();
    window.fqb.toast('⏰ ' + (body.dataset.msgTimerUp || '') + (title ? ' – ' + title : ''), 'due');
    chime();
  }

  function tick() {
    running.forEach((el) => {
      if (!el.isConnected) { running.delete(el); return; }
      const left = (el.timerEnd - Date.now()) / 1000;
      render(el, left);
      if (left <= 0) {
        running.delete(el);
        if (!el.timerWasUp) { timeUp(el); }
      }
    });
  }

  // Remaining seconds come from the server, so a phone with a wrong clock still counts correctly.
  function run(el, remaining) {
    el.timerEnd = Date.now() + remaining * 1000;
    el.timerWasUp = remaining <= 0;
    render(el, remaining);
    if (remaining > 0) { running.add(el); }
  }

  document.querySelectorAll('[data-timer][data-remaining]').forEach((el) => run(el, parseFloat(el.dataset.remaining)));
  setInterval(tick, 250);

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
    card.querySelectorAll('[data-timer]').forEach((el) => { running.delete(el); el.remove(); });
  }

  window.fqb.startTimer = startOnCard;
  window.fqb.stopTimer = stopOnCard;

  // Task page: start or finish with a little show, then reload to show the new state.
  document.querySelectorAll('[data-task-step]').forEach((form) => {
    form.addEventListener('submit', (e) => {
      e.preventDefault();
      const button = form.querySelector('button');
      button.disabled = true;
      fetch(form.action, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json' },
        body: new URLSearchParams(new FormData(form)),
        credentials: 'same-origin'
      }).then((response) => {
        if (!response.ok) {
          return response.text().then((text) => { throw new Error(text || window.fqb.errorText()); });
        }
        return response.json();
      }).then((result) => {
        const panel = document.querySelector('.task-detail');
        if (result.status === 'DOING') {
          launch(button);
          panel?.classList.add('wiggle');
          window.fqb.toast(form.dataset.msg || '🚀', 'gold');
          setTimeout(() => location.reload(), window.fqb.calm() ? 300 : 1300);
        } else {
          panel?.classList.add('celebrate');
          window.fqb.burst(button);
          if (result.points > 0) { window.fqb.floatText(button, '+' + result.points + ' ⭐'); }
          window.fqb.confetti(true);
          setTimeout(() => location.reload(), window.fqb.calm() ? 300 : 2600);
        }
      }).catch((error) => {
        window.fqb.toast(error.message, 'error');
        button.disabled = false;
      });
    });
  });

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
})();
