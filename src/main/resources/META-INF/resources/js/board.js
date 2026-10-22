// Daily board: drag and drop between columns, the "next column" button and in-page reminders.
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

  function finished(card, result) {
    card.dataset.status = result.status;
    if (result.status === 'DONE') {
      card.querySelector('.advance')?.remove();
      window.fqb.confetti();
    }
    updateCounts();
  }

  // Drag and drop with SortableJS.
  document.querySelectorAll('.card-list[data-editable]').forEach((list) => {
    new Sortable(list, {
      group: 'board',
      animation: 160,
      filter: '.locked, a, button',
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

  // The ➜ button moves a card one column to the right.
  document.addEventListener('click', (e) => {
    const button = e.target.closest('[data-advance]');
    if (!button) { return; }
    const card = button.closest('.card');
    button.disabled = true;
    post('/tasks/' + button.dataset.advance + '/advance')
      .then((result) => {
        const next = document.querySelector('.card-list[data-status="' + result.status + '"]');
        if (next) { next.appendChild(card); }
        button.disabled = false;
        finished(card, result);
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
})();
