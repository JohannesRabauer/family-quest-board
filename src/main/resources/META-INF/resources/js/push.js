// Settings page: turn Web Push on or off for this device.
(function () {
  'use strict';

  const status = document.querySelector('[data-push-status]');
  const enable = document.querySelector('[data-push-enable]');
  const disable = document.querySelector('[data-push-disable]');
  const test = document.querySelector('[data-push-test]');
  if (!status) { return; }

  const say = (key) => { status.textContent = status.dataset[key]; };
  const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);
  const standalone = window.matchMedia('(display-mode: standalone)').matches || navigator.standalone;

  function base64UrlToBytes(value) {
    const padded = (value + '='.repeat((4 - value.length % 4) % 4)).replace(/-/g, '+').replace(/_/g, '/');
    return Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
  }

  function postJson(url, data) {
    return fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data), credentials: 'same-origin' });
  }

  async function registration() {
    return navigator.serviceWorker.register('/sw.js').then(() => navigator.serviceWorker.ready);
  }

  async function refresh() {
    if (!('serviceWorker' in navigator) || !('PushManager' in window) || !('Notification' in window)) {
      say(isIos && !standalone ? 'msgIos' : 'msgUnsupported');
      return;
    }
    if (Notification.permission === 'denied') {
      say('msgDenied');
      return;
    }
    const reg = await registration();
    const sub = await reg.pushManager.getSubscription();
    say(sub ? 'msgOn' : 'msgOff');
    enable.hidden = !!sub;
    disable.hidden = !sub;
    test.hidden = !sub;
  }

  enable.addEventListener('click', async () => {
    try {
      const permission = await Notification.requestPermission();
      if (permission !== 'granted') { await refresh(); return; }
      const key = await fetch('/push/public-key', { credentials: 'same-origin' }).then((r) => r.text());
      const reg = await registration();
      const sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: base64UrlToBytes(key.trim()) });
      const res = await postJson('/push/subscribe', sub.toJSON());
      if (!res.ok) { throw new Error('subscribe failed'); }
    } catch (e) {
      window.fqb.toast(window.fqb.errorText(), 'error');
    }
    refresh();
  });

  disable.addEventListener('click', async () => {
    const reg = await registration();
    const sub = await reg.pushManager.getSubscription();
    if (sub) {
      await postJson('/push/unsubscribe', { endpoint: sub.endpoint });
      await sub.unsubscribe();
    }
    refresh();
  });

  test.addEventListener('click', async () => {
    await fetch('/push/test', { method: 'POST', credentials: 'same-origin' });
    window.fqb.toast(status.dataset.msgSent);
  });

  refresh();
})();
