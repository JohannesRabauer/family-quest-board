// Daily board: drag and drop between columns, the forward/back buttons on each card and in-page reminders.
(function () {
  'use strict';

  const columns = ['TODO', 'DOING', 'DONE'];

  function post(url, data) {
    return fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json' },
      body: new URLSearchParams(data || {}),
      credentials: 'same-origin'
    }).then((response) => {
      if (!response.ok) {
        return response.text().then((text) => { throw new Error(text || window.fqb.errorText()); });
      }
      return response.json();
    });
  }

  function failed(error) {
    window.fqb.toast(error.message, 'error');
    setTimeout(() => location.reload(), 1500);
  }

  function updateCounts() {
    document.querySelectorAll('.column').forEach((col) => {
      const count = col.querySelector('.count');
      if (count) { count.textContent = col.querySelectorAll('.card').length; }
    });
    const total = document.querySelectorAll('.board .card').length;
    const done = document.querySelectorAll('.card-list[data-status="DONE"] .card').length;
    const bar = document.querySelector('.board-head .progress span');
    if (bar && total) { bar.style.width = Math.round(done * 100 / total) + '%'; }
    updateBadge();
  }

  function updateBadge() {
    if (!('setAppBadge' in navigator)) { return; }
    const open = document.querySelectorAll('.card-list[data-status="TODO"] .card, .card-list[data-status="DOING"] .card').length;
    (open ? navigator.setAppBadge(open) : navigator.clearAppBadge()).catch(() => {});
  }

  // The buttons a card shows depend on its column: To do → "go", Doing → "back" + "done", Done → "back".
  function renderSteps(card) {
    const steps = card.querySelector('[data-card-steps]');
    if (!steps) { return; }
    const msg = document.querySelector('.board')?.dataset || {};
    const id = card.dataset.id;
    const status = card.dataset.status;
    const button = (cls, attr, html, label) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'step ' + cls;
      b.setAttribute(attr, id);
      b.innerHTML = html;
      if (label) { b.setAttribute('aria-label', label); b.title = label; }
      return b;
    };
    const back = (label) => {
      const b = button('back', 'data-back', '↩ <span></span>', label);
      b.querySelector('span').textContent = msg.msgBack || '';
      return b;
    };
    const parts = [];
    if (status === 'DOING') { parts.push(back(msg.msgBackTodo)); }
    // Parents approving a finished task use "send back" in its approval buttons instead.
    if (status === 'DONE' && !card.querySelector('.card-actions')) { parts.push(back(msg.msgBackDoing)); }
    if (status === 'TODO') { parts.push(button('advance go', 'data-advance', '', null)); parts[parts.length - 1].textContent = msg.msgGo || '🚀'; }
    if (status === 'DOING') { parts.push(button('advance finish', 'data-advance', '', null)); parts[parts.length - 1].textContent = msg.msgFinish || '🎉'; }
    steps.replaceChildren(...parts);
  }

  function finished(card, result) {
    card.dataset.status = result.status;
    renderSteps(card);
    if (result.status === 'DONE') {
      card.querySelector('.duration-chip')?.remove();
      card.classList.remove('celebrate');
      void card.offsetWidth; // restart the animation
      card.classList.add('celebrate');
      const points = parseInt(card.dataset.points, 10) || 0;
      if (points > 0) { window.fqb.floatText(card, '+' + points + ' ⭐'); }
      window.fqb.burst(card);
      if (!checkAllDone()) { window.fqb.confetti(); }
    } else if (result.status === 'DOING') {
      card.classList.remove('wiggle');
      void card.offsetWidth;
      card.classList.add('wiggle');
    }
    updateCounts();
  }

  // Everything on today's board is done: the big celebration, once per board and day.
  function checkAllDone() {
    const board = document.querySelector('.board');
    if (!board) { return false; }
    const total = board.querySelectorAll('.card').length;
    const open = board.querySelectorAll('.card-list[data-status="TODO"] .card, .card-list[data-status="DOING"] .card').length;
    if (total === 0 || open > 0) { return false; }
    const key = 'fqb-alldone-' + (board.dataset.owner || '') + '-' + board.dataset.date;
    try {
      if (sessionStorage.getItem(key)) { return false; }
      sessionStorage.setItem(key, '1');
    } catch (e) { /* ignore */ }
    document.querySelector('.board-head .progress')?.classList.add('complete');
    window.fqb.celebrate(board.dataset.msgDoneTitle || '🏆', board.dataset.msgDoneText || '');
    return true;
  }

  // Drag and drop with SortableJS.
  document.querySelectorAll('.card-list[data-editable]').forEach((list) => {
    new Sortable(list, {
      group: 'board',
      animation: 160,
      // The whole card can be grabbed, its title included; only the buttons are left for tapping.
      filter: '.locked, button',
      preventOnFilter: false,
      draggable: '.card:not(.locked)',
      delay: 120,
      delayOnTouchOnly: true,
      ghostClass: 'dragging',
      onEnd: (event) => {
        if (event.from === event.to && event.oldIndex === event.newIndex) { return; }
        const card = event.item;
        const status = event.to.dataset.status;
        const order = Array.from(event.to.querySelectorAll('.card')).map((c) => c.dataset.id).join(',');
        post('/tasks/' + card.dataset.id + '/move', { status, order })
          .then((result) => finished(card, result))
          .catch(failed);
      }
    });
  });

  // The buttons on a card move it one column forward or back, without dragging.
  document.addEventListener('click', (e) => {
    const button = e.target.closest('[data-advance], [data-back]');
    if (!button) { return; }
    const card = button.closest('.card');
    const forward = button.hasAttribute('data-advance');
    card.querySelectorAll('.step').forEach((b) => { b.disabled = true; });
    post('/tasks/' + card.dataset.id + (forward ? '/advance' : '/back'))
      .then((result) => {
        const target = document.querySelector('.card-list[data-status="' + result.status + '"]');
        if (target) {
          if (forward) { target.appendChild(card); } else { target.prepend(card); }
        }
        finished(card, result);
        card.scrollIntoView({ block: 'nearest', behavior: window.fqb.calm() ? 'auto' : 'smooth' });
      })
      .catch(failed);
  });

  // While the page is open, show a toast when a task's time comes.
  const board = document.querySelector('.board');
  const isToday = board && board.dataset.date === new Date().toLocaleDateString('sv');
  if (isToday) {
    const now = new Date();
    document.querySelectorAll('.card[data-time]').forEach((card) => {
      if (!columns.slice(0, 2).includes(card.dataset.status)) { return; }
      const [h, m] = card.dataset.time.split(':').map(Number);
      const at = new Date(now.getFullYear(), now.getMonth(), now.getDate(), h, m);
      const wait = at - now;
      if (wait > 0 && wait < 24 * 3600 * 1000) {
        setTimeout(() => {
          if (['TODO', 'DOING'].includes(card.dataset.status)) {
            window.fqb.toast('⏰ ' + (document.body.dataset.msgDue || '') + ': ' + card.dataset.title, 'due');
            card.classList.add('ring');
          }
        }, wait);
      }
    });
  }
  updateBadge();
  const pageBoard = document.querySelector('.board');
  if (pageBoard && pageBoard.querySelectorAll('.card').length > 0
      && pageBoard.querySelectorAll('.card-list[data-status="TODO"] .card, .card-list[data-status="DOING"] .card').length === 0) {
    document.querySelector('.board-head .progress')?.classList.add('complete');
  }
})();
