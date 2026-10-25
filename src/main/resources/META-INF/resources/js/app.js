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

  const calm = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  // Confetti rain; "big" adds more pieces and a few stars.
  function confetti(big) {
    if (calm()) { return; }
    const colors = ['#ff6b6b', '#fcc419', '#51cf66', '#4dabf7', '#cc5de8', '#ff922b'];
    const layer = document.createElement('div');
    layer.className = 'confetti';
    const count = big ? 160 : 90;
    for (let i = 0; i < count; i++) {
      const piece = document.createElement('i');
      if (big && i % 8 === 0) {
        piece.className = 'star';
        piece.textContent = '⭐';
      } else {
        piece.style.background = colors[i % colors.length];
        if (i % 3 === 0) { piece.classList.add('round'); }
      }
      piece.style.left = Math.random() * 100 + 'vw';
      piece.style.setProperty('--drift', (Math.random() * 160 - 80) + 'px');
      piece.style.animationDelay = Math.random() * 0.5 + 's';
      piece.style.animationDuration = 1.6 + Math.random() * 1.4 + 's';
      layer.appendChild(piece);
    }
    document.body.appendChild(layer);
    setTimeout(() => layer.remove(), 3800);
  }

  // A small "+5 ⭐" that floats up from an element.
  function floatText(element, text) {
    if (calm() || !element) { return; }
    const rect = element.getBoundingClientRect();
    const el = document.createElement('div');
    el.className = 'float-text';
    el.textContent = text;
    el.style.left = rect.left + rect.width / 2 + 'px';
    el.style.top = rect.top + 'px';
    document.body.appendChild(el);
    setTimeout(() => el.remove(), 1600);
  }

  // Stars that burst out of an element.
  function burst(element) {
    if (calm() || !element) { return; }
    const rect = element.getBoundingClientRect();
    for (let i = 0; i < 12; i++) {
      const star = document.createElement('div');
      star.className = 'burst-star';
      star.textContent = i % 2 ? '⭐' : '✨';
      const angle = (Math.PI * 2 * i) / 12;
      star.style.left = rect.left + rect.width / 2 + 'px';
      star.style.top = rect.top + rect.height / 2 + 'px';
      star.style.setProperty('--dx', Math.cos(angle) * 70 + 'px');
      star.style.setProperty('--dy', Math.sin(angle) * 70 + 'px');
      document.body.appendChild(star);
      setTimeout(() => star.remove(), 900);
    }
  }

  // Full-screen "all done" moment with a bouncing trophy.
  function celebrate(title, text) {
    confetti(true);
    if (calm()) { toast('🏆 ' + title); return; }
    const overlay = document.createElement('div');
    overlay.className = 'celebration';
    overlay.innerHTML = '<div class="celebration-card"><div class="trophy">🏆</div><h2></h2><p></p></div>';
    overlay.querySelector('h2').textContent = title;
    overlay.querySelector('p').textContent = text;
    overlay.addEventListener('click', () => overlay.remove());
    document.body.appendChild(overlay);
    setTimeout(() => overlay.classList.add('hide'), 3200);
    setTimeout(() => overlay.remove(), 3800);
  }

  window.fqb = { toast, confetti, floatText, burst, celebrate, calm, errorText: () => body.dataset.msgError || 'Error' };

  // Points pill: count up and sparkle when the balance grew since the last visit
  // (e.g. after a parent approved a task).
  const pill = document.querySelector('.pill.points b');
  if (pill && body.dataset.user) {
    const key = 'fqb-balance-' + body.dataset.user;
    const now = parseInt(pill.textContent, 10) || 0;
    let before = null;
    try { before = localStorage.getItem(key); localStorage.setItem(key, String(now)); } catch (e) { /* ignore */ }
    const old = before === null ? now : parseInt(before, 10);
    if (now > old && !calm()) {
      const target = pill.parentElement;
      let shown = old;
      pill.textContent = shown;
      const step = Math.max(1, Math.round((now - old) / 25));
      setTimeout(() => {
        const timer = setInterval(() => {
          shown = Math.min(now, shown + step);
          pill.textContent = shown;
          if (shown >= now) {
            clearInterval(timer);
            target.classList.add('bump');
            burst(target);
          }
        }, 40);
      }, 500);
      toast('⭐ +' + (now - old) + ' ' + (body.dataset.msgGained || ''), 'gold');
    }
  }

  // Give lists a staggered pop-in.
  document.querySelectorAll('.card-list, .tiles, .family-grid, .approval-list, .ledger').forEach((list) => {
    Array.from(list.children).forEach((child, i) => child.style.setProperty('--i', i));
  });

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

  // "Wie vorher": an earlier task fills the new-task form (the date stays as it is).
  document.querySelectorAll('[data-recent] .recent-chip').forEach((chip) => {
    chip.addEventListener('click', () => {
      const form = document.querySelector('form.form');
      const d = chip.dataset;
      const set = (name, value) => { const el = form.elements[name]; if (el && el.type !== 'radio' && !(el instanceof RadioNodeList)) { el.value = value; } };
      set('title', d.title);
      set('time', d.time);
      set('points', d.points);
      set('description', d.description);
      if (form.elements.assigneeId && d.assignee) { form.elements.assigneeId.value = d.assignee; }
      const duty = form.querySelector('input[name="primary"]');
      if (duty) { duty.checked = d.primary === 'true'; }
      // Symbol: one of the suggestions, or the "own symbol" field.
      const emojiRadio = Array.from(form.querySelectorAll('input[name="emoji"]')).find((r) => r.value === d.emoji && !r.hasAttribute('data-custom-radio'));
      if (emojiRadio) {
        emojiRadio.checked = true;
      } else if (d.emoji) {
        const custom = form.querySelector('.emoji-pick [data-custom-emoji]');
        custom.value = d.emoji;
        custom.dispatchEvent(new Event('input'));
      }
      // Length: a quick pick, the "other" field, or none.
      const durationRadio = Array.from(form.querySelectorAll('input[name="duration"]')).find((r) => r.value === d.duration && !r.hasAttribute('data-custom-radio'));
      if (durationRadio) {
        durationRadio.checked = true;
      } else {
        const custom = form.querySelector('[data-custom-duration]');
        custom.value = d.duration;
        custom.dispatchEvent(new Event('input'));
      }
      document.querySelectorAll('[data-recent] .recent-chip').forEach((c) => c.classList.toggle('active', c === chip));
      form.elements.title.focus();
    });
  });

  // Own symbol: typing one selects the "✍️" option.
  document.querySelectorAll('[data-custom-emoji]').forEach((input) => {
    const radio = input.closest('fieldset').querySelector('[data-custom-radio]');
    input.addEventListener('input', () => { radio.value = input.value.trim(); radio.checked = true; });
    input.addEventListener('focus', () => { radio.checked = true; });
  });

  // Own task length: typing minutes selects the "✍️" option.
  document.querySelectorAll('[data-duration-pick]').forEach((pick) => {
    const radio = pick.querySelector('[data-custom-radio]');
    const input = pick.querySelector('[data-custom-duration]');
    input.addEventListener('input', () => { radio.value = input.value.trim(); radio.checked = true; });
    input.addEventListener('focus', () => { radio.checked = true; });
  });

  // A task's history opens in a dialog on top of the task instead of a page of its own.
  document.addEventListener('click', (e) => {
    const link = e.target.closest('[data-history]');
    if (!link || e.ctrlKey || e.metaKey || !window.HTMLDialogElement) { return; }
    e.preventDefault();
    fetch(link.href, { credentials: 'same-origin' })
      .then((response) => response.text())
      .then((html) => {
        const content = new DOMParser().parseFromString(html, 'text/html').getElementById('history');
        if (!content) { location.href = link.href; return; }
        content.querySelector('.link')?.remove();
        const dialog = document.createElement('dialog');
        dialog.className = 'sheet';
        dialog.setAttribute('aria-label', content.querySelector('h1')?.textContent.trim() || '');
        const close = document.createElement('button');
        close.type = 'button';
        close.className = 'sheet-close';
        close.textContent = '✕';
        close.setAttribute('aria-label', body.dataset.msgClose || 'Close');
        close.addEventListener('click', () => dialog.close());
        dialog.append(close, content);
        dialog.addEventListener('close', () => dialog.remove());
        dialog.addEventListener('click', (ev) => { if (ev.target === dialog) { dialog.close(); } });
        document.body.appendChild(dialog);
        dialog.showModal();
      })
      .catch(() => { location.href = link.href; });
  });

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
  document.addEventListener('htmx:afterRequest', (e) => {
    if (e.detail.successful && e.target.matches('[data-reset-after]')) { e.target.reset(); }
  });
  // The CSP forbids eval, so htmx must not evaluate hx-on / js: attributes either.
  if (window.htmx) { window.htmx.config.allowEval = false; window.htmx.config.includeIndicatorStyles = false; }

  // Celebrate after picking a chore or redeeming something.
  const params = new URLSearchParams(location.search);
  if (params.has('picked') || params.has('redeemed')) {
    confetti();
  }

  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(() => { /* not on HTTPS: no PWA features */ });
  }
})();
