// Small helpers used on every page: toasts, confirmations, confetti, theme, service worker.
(function () {
  'use strict';

  const body = document.body;

  function toast(text, kind) {
    const box = document.getElementById('toasts');
    if (!box) { return; }
    const el = document.createElement('div');
    el.className = 'toast' + (kind ? ' ' + kind : '');
    el.textContent = text;
    box.appendChild(el);
    setTimeout(() => el.classList.add('hide'), 4500);
    setTimeout(() => el.remove(), 5200);
  }

  function confetti() {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) { return; }
    const colors = ['#ff6b6b', '#fcc419', '#51cf66', '#4dabf7', '#cc5de8', '#ff922b'];
    const layer = document.createElement('div');
    layer.className = 'confetti';
    for (let i = 0; i < 80; i++) {
      const piece = document.createElement('i');
      piece.style.left = Math.random() * 100 + 'vw';
      piece.style.background = colors[i % colors.length];
      piece.style.animationDelay = Math.random() * 0.4 + 's';
      piece.style.animationDuration = 1.4 + Math.random() * 1.2 + 's';
      piece.style.transform = 'rotate(' + Math.random() * 360 + 'deg)';
      layer.appendChild(piece);
    }
    document.body.appendChild(layer);
    setTimeout(() => layer.remove(), 3200);
  }

  window.fqb = { toast, confetti, errorText: () => body.dataset.msgError || 'Error' };

  // Forms that ask before submitting (delete, redeem, ...).
  document.addEventListener('submit', (e) => {
    const form = e.target;
    if (form.dataset.confirm && !window.confirm(form.dataset.confirm)) {
      e.preventDefault();
    }
  });

  // Date pickers that navigate on change.
  document.querySelectorAll('[data-autosubmit]').forEach((input) => {
    input.addEventListener('change', () => input.form.submit());
  });

  // Show only the recurrence fields that belong to the chosen rule.
  const repeat = document.querySelector('[data-repeat]');
  if (repeat) {
    const update = () => document.querySelectorAll('[data-show-for]').forEach((el) => {
      el.hidden = el.dataset.showFor !== repeat.value;
    });
    repeat.addEventListener('change', update);
    update();
  }

  // Theme buttons on the settings page.
  const themeSwitch = document.querySelector('[data-theme-switch]');
  if (themeSwitch) {
    const current = () => { try { return localStorage.getItem('fqb-theme') || 'auto'; } catch (e) { return 'auto'; } };
    const mark = () => themeSwitch.querySelectorAll('button').forEach((b) => b.classList.toggle('active', b.dataset.themeValue === current()));
    themeSwitch.addEventListener('click', (e) => {
      const value = e.target.closest('button')?.dataset.themeValue;
      if (!value) { return; }
      try { localStorage.setItem('fqb-theme', value); } catch (err) { /* ignore */ }
      if (value === 'auto') { document.documentElement.removeAttribute('data-theme'); } else { document.documentElement.setAttribute('data-theme', value); }
      mark();
    });
    mark();
  }

  // htmx errors (e.g. an empty comment) come back as plain text.
  document.addEventListener('htmx:responseError', (e) => {
    toast(e.detail.xhr.responseText || window.fqb.errorText(), 'error');
  });
  document.addEventListener('htmx:afterSwap', () => document.getElementById('no-comments')?.remove());

  // Celebrate after picking a chore or redeeming something.
  const params = new URLSearchParams(location.search);
  if (params.has('picked') || params.has('redeemed')) {
    confetti();
  }

  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(() => { /* not on HTTPS: no PWA features */ });
  }
})();
