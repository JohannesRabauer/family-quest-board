// Task photos: shrink in the browser before uploading, upload on the task page, previews in the
// "new task" form, and a full-screen viewer for every gallery ([data-gallery]).
(function () {
  'use strict';

  const body = document.body;
  const MAX_SIDE = 1920;

  // ---------- Shrinking ----------
  // Phone photos are 3–12 MB; a 1920px JPEG is a few hundred KB, uploads fast and is easy on the Pi.
  // Drawing on a canvas also drops the photo's location data. Animated GIFs stay as they are.
  async function shrink(file) {
    if (!/^image\//.test(file.type) || file.type === 'image/gif' || !window.createImageBitmap) { return file; }
    try {
      const bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
      const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
      if (scale === 1 && file.size < 1.5 * 1024 * 1024 && /jpeg|png|webp/.test(file.type)) {
        bitmap.close();
        return file;
      }
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(bitmap.width * scale);
      canvas.height = Math.round(bitmap.height * scale);
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#fff';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
      bitmap.close();
      const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.85));
      if (!blob) { return file; }
      return new File([blob], file.name.replace(/\.[^.]+$/, '') + '.jpg', { type: 'image/jpeg' });
    } catch (e) {
      return file; // e.g. a format this browser cannot draw: send it as it is
    }
  }

  // ---------- "New task" form: shrink and preview the chosen photos ----------
  document.querySelectorAll('form:not([data-photo-upload]) [data-photo-input]').forEach((input) => {
    const previews = input.closest('form').querySelector('[data-photo-previews]');
    const submit = input.closest('form').querySelector('button.primary');
    input.addEventListener('change', async () => {
      if (submit) { submit.disabled = true; }
      const files = await Promise.all(Array.from(input.files).map(shrink));
      try {
        const transfer = new DataTransfer();
        files.forEach((f) => transfer.items.add(f));
        input.files = transfer.files;
      } catch (e) { /* old browser: the originals are sent */ }
      if (previews) {
        previews.replaceChildren(...files.map((f) => {
          const img = document.createElement('img');
          img.src = URL.createObjectURL(f);
          img.alt = f.name;
          return img;
        }));
      }
      if (submit) { submit.disabled = false; }
    });
  });

  // ---------- Task page: upload right away ----------
  function bindUpload(section) {
    const form = section.querySelector('[data-photo-upload]');
    if (!form) { return; }
    const input = form.querySelector('[data-photo-input]');
    const upload = (fileList) => {
      const files = Array.from(fileList).filter((f) => /^image\//.test(f.type));
      if (!files.length) { return; }
      const grid = section.querySelector('.photo-grid');
      Promise.all(files.map(async (original) => {
        const tile = document.createElement('div');
        tile.className = 'photo uploading';
        tile.title = body.dataset.msgUploading || '';
        const img = document.createElement('img');
        img.src = URL.createObjectURL(original);
        img.alt = '';
        tile.appendChild(img);
        grid.insertBefore(tile, form);
        const data = new FormData();
        data.append('photos', await shrink(original));
        const response = await fetch(form.action, {
          method: 'POST',
          body: data,
          headers: { 'Accept': 'application/json' },
          credentials: 'same-origin'
        });
        if (!response.ok) {
          tile.remove();
          throw new Error(await response.text() || window.fqb.errorText());
        }
      })).then(() => {
        window.fqb.toast('📷 ' + (section.dataset.msgUploaded || ''), 'gold');
        return refresh(section);
      }).catch((error) => {
        window.fqb.toast(error.message, 'error');
        refresh(section);
      });
    };
    input.addEventListener('change', () => { upload(input.files); input.value = ''; });
    // Photos can also be dropped onto the "add" tile on a computer.
    const label = form.querySelector('label');
    label.addEventListener('dragover', (e) => { e.preventDefault(); form.classList.add('dragover'); });
    label.addEventListener('dragleave', () => form.classList.remove('dragover'));
    label.addEventListener('drop', (e) => { e.preventDefault(); form.classList.remove('dragover'); upload(e.dataTransfer.files); });
  }

  // Swaps in the fresh gallery instead of reloading, so a running timer keeps going undisturbed.
  function refresh(section) {
    return fetch(location.pathname, { credentials: 'same-origin' })
      .then((response) => response.text())
      .then((html) => {
        const fresh = new DOMParser().parseFromString(html, 'text/html').getElementById(section.id);
        if (!fresh) { location.reload(); return; }
        section.replaceWith(fresh);
        bindUpload(fresh);
      });
  }

  document.querySelectorAll('section[data-gallery]').forEach(bindUpload);

  // ---------- Viewer ----------
  let viewer = null;

  function open(gallery, start) {
    const items = Array.from(gallery.querySelectorAll('[data-photo]'));
    let index = start;
    const deleteConfirm = gallery.dataset.msgDelete || '';
    viewer = document.createElement('div');
    viewer.className = 'viewer';
    viewer.setAttribute('role', 'dialog');
    viewer.setAttribute('aria-modal', 'true');
    viewer.innerHTML =
      '<div class="viewer-top"><span class="viewer-count"></span><div class="viewer-actions">' +
      '<button type="button" class="viewer-delete" hidden></button>' +
      '<button type="button" class="viewer-close">✕</button></div></div>' +
      '<div class="viewer-stage"><img alt="">' +
      '<button type="button" class="viewer-nav viewer-prev">‹</button>' +
      '<button type="button" class="viewer-nav viewer-next">›</button></div>' +
      '<div class="viewer-caption"></div>';
    const img = viewer.querySelector('.viewer-stage img');
    const prev = viewer.querySelector('.viewer-prev');
    const next = viewer.querySelector('.viewer-next');
    const remove = viewer.querySelector('.viewer-delete');
    const close = viewer.querySelector('.viewer-close');
    close.setAttribute('aria-label', body.dataset.msgClose || 'Close');
    prev.setAttribute('aria-label', body.dataset.msgPrev || 'Previous');
    next.setAttribute('aria-label', body.dataset.msgNext || 'Next');
    remove.textContent = '🗑️ ' + (body.dataset.msgDelete || '');

    function show(i) {
      index = (i + items.length) % items.length;
      const item = items[index];
      img.src = item.dataset.photo;
      img.alt = item.querySelector('img')?.alt || '';
      img.style.animation = 'none';
      void img.offsetWidth;
      img.style.animation = '';
      viewer.querySelector('.viewer-count').textContent = items.length > 1 ? (index + 1) + ' / ' + items.length : '';
      viewer.querySelector('.viewer-caption').textContent = item.dataset.caption || '';
      prev.hidden = next.hidden = items.length < 2;
      remove.hidden = !item.dataset.delete;
      // Load the neighbours early, so swiping feels instant.
      [index + 1, index - 1].forEach((n) => { new Image().src = items[(n + items.length) % items.length].dataset.photo; });
    }

    function shut() {
      document.removeEventListener('keydown', keys);
      viewer.remove();
      viewer = null;
      items[index]?.focus();
    }

    function keys(e) {
      if (e.key === 'Escape') { shut(); }
      if (e.key === 'ArrowLeft') { show(index - 1); }
      if (e.key === 'ArrowRight') { show(index + 1); }
    }

    prev.addEventListener('click', () => show(index - 1));
    next.addEventListener('click', () => show(index + 1));
    close.addEventListener('click', shut);
    viewer.addEventListener('click', (e) => { if (e.target === viewer || e.target.classList.contains('viewer-stage')) { shut(); } });
    remove.addEventListener('click', () => {
      if (!window.confirm(deleteConfirm)) { return; }
      fetch(items[index].dataset.delete, { method: 'POST', credentials: 'same-origin', headers: { 'HX-Request': 'true' } })
        .then((response) => {
          if (!response.ok) { throw new Error(window.fqb.errorText()); }
          shut();
          return gallery.matches('section') ? refresh(gallery) : location.reload();
        })
        .catch((error) => window.fqb.toast(error.message, 'error'));
    });

    // Swipe left/right on phones.
    let startX = null;
    img.addEventListener('pointerdown', (e) => { startX = e.clientX; });
    img.addEventListener('pointerup', (e) => {
      if (startX === null) { return; }
      const dx = e.clientX - startX;
      startX = null;
      if (Math.abs(dx) > 50) { show(index + (dx < 0 ? 1 : -1)); }
    });

    document.addEventListener('keydown', keys);
    document.body.appendChild(viewer);
    show(index);
    close.focus();
  }

  document.addEventListener('click', (e) => {
    const link = e.target.closest('[data-gallery] [data-photo]');
    if (!link || e.ctrlKey || e.metaKey) { return; }
    e.preventDefault();
    const gallery = link.closest('[data-gallery]');
    open(gallery, Array.from(gallery.querySelectorAll('[data-photo]')).indexOf(link));
  });
})();
