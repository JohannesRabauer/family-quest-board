// Chore/reward editor: live preview tile, own emoji and the ± buttons.
(function () {
  'use strict';

  const form = document.querySelector('[data-catalog-form]');
  if (!form) { return; }

  const previewEmoji = document.querySelector('[data-preview-emoji]');
  const previewTitle = document.querySelector('[data-preview-title]');
  const previewValue = document.querySelector('[data-preview-value]');
  const titleInput = form.querySelector('[data-title-input]');
  const valueInput = form.querySelector('[data-value-input]');
  const customRadio = form.querySelector('[data-custom-radio]');
  const customInput = form.querySelector('[data-custom-emoji]');

  function pop(el) {
    el.classList.remove('pop');
    void el.offsetWidth;
    el.classList.add('pop');
  }

  titleInput.addEventListener('input', () => { previewTitle.textContent = titleInput.value; });

  form.addEventListener('change', (e) => {
    if (e.target.name === 'emoji') {
      previewEmoji.textContent = e.target.value || '⭐';
      pop(previewEmoji);
    }
  });

  customInput.addEventListener('input', () => {
    customRadio.value = customInput.value.trim();
    customRadio.checked = true;
    previewEmoji.textContent = customRadio.value || '⭐';
    pop(previewEmoji);
  });
  customInput.addEventListener('focus', () => { customRadio.checked = true; });

  valueInput.addEventListener('input', () => { previewValue.textContent = valueInput.value; });
  form.querySelectorAll('[data-step]').forEach((button) => {
    button.addEventListener('click', () => {
      const min = parseInt(valueInput.min, 10) || 0;
      const next = Math.max(min, (parseInt(valueInput.value, 10) || 0) + parseInt(button.dataset.step, 10));
      valueInput.value = next;
      previewValue.textContent = next;
      pop(previewValue.parentElement);
    });
  });
})();
