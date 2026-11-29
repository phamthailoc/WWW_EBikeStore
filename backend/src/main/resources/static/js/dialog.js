// The one confirm / ask dialog of the site (replaces window.confirm() and window.prompt()).
//   await KineticDialog.confirm('Xóa ảnh này?', {confirmLabel: 'Xóa', danger: true})  -> true | false
//   await KineticDialog.prompt('Lý do hủy đơn hàng', {required: true, requiredMessage: '...'}) -> text | null (cancelled)
// A native modal <dialog>: the page behind is inert, Tab stays inside, Esc cancels, focus returns to the control that opened it.
// The question is the dialog's accessible name. A required answer that is blank shows an inline error and keeps the dialog open.
(() => {
  'use strict';
  let counter = 0;
  const esc = value => String(value ?? '').replace(/[&<>"']/g, c => ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c]));

  function open(kind, question, options) {
    const o = options || {};
    return new Promise(resolve => {
      const opener = document.activeElement;
      const id = 'kinetic-dialog-' + (++counter);
      const ask = kind === 'prompt';
      const dialog = document.createElement('dialog');
      dialog.className = 'stock-dialog warranty-dialog kinetic-dialog';
      dialog.setAttribute('aria-labelledby', id + '-message');
      const field = ask
        ? (o.multiline === false
          ? `<input id="${id}-input" name="text" data-dialog-input type="text" maxlength="${o.max || 255}" ${o.inputMode ? `inputmode="${esc(o.inputMode)}"` : ''} autocomplete="off" ${o.required ? 'aria-required="true"' : ''} aria-describedby="${id}-error">`
          : `<textarea id="${id}-input" name="text" data-dialog-input rows="3" maxlength="${o.max || 1000}" ${o.required ? 'aria-required="true"' : ''} aria-describedby="${id}-error"></textarea>`)
        : '';
      const message = ask
        ? `<label id="${id}-message" for="${id}-input" data-dialog-message>${esc(question)}</label>`
        : `<p id="${id}-message" data-dialog-message>${esc(question)}</p>`;
      dialog.innerHTML = `<form method="dialog" novalidate>${o.title ? `<h2>${esc(o.title)}</h2>` : ''}${message}${field}`
        + `<p class="support-message error field-error" id="${id}-error" data-dialog-error role="alert" hidden></p>`
        + `<p class="dialog-actions"><button type="submit" class="button compact${o.danger ? ' danger' : ''}" data-dialog-ok>${esc(o.confirmLabel || (ask ? 'Xác nhận' : 'Đồng ý'))}</button>`
        + `<button type="button" class="button compact ghost" data-dialog-cancel>${esc(o.cancelLabel || 'Hủy')}</button></p></form>`;
      document.body.appendChild(dialog);
      const form = dialog.querySelector('form'), input = dialog.querySelector('[data-dialog-input]'), error = dialog.querySelector('[data-dialog-error]');
      if (input && o.initial != null) input.value = String(o.initial);
      let result = ask ? null : false;
      const showError = text => { error.textContent = text; error.hidden = !text; if (input) input.setAttribute('aria-invalid', text ? 'true' : 'false'); };
      form.addEventListener('submit', event => {
        event.preventDefault();
        if (ask) {
          const text = input.value;
          if (o.required && !text.trim()) { showError(o.requiredMessage || 'Vui lòng nhập nội dung.'); input.focus(); return; }
          result = o.required ? text.trim() : text;
        } else {
          result = true;
        }
        dialog.close();
      });
      if (input) input.addEventListener('input', () => showError(''));
      dialog.querySelector('[data-dialog-cancel]').addEventListener('click', () => dialog.close());
      // Esc closes a modal dialog through its own "cancel" event: result stays "cancelled"
      dialog.addEventListener('close', () => {
        dialog.remove();
        if (opener && opener.isConnected && typeof opener.focus === 'function') opener.focus();
        resolve(result);
      });
      dialog.showModal();
      (input || dialog.querySelector(o.danger ? '[data-dialog-cancel]' : '[data-dialog-ok]')).focus();
    });
  }

  window.KineticDialog = {
    confirm: (question, options) => open('confirm', question, options),
    prompt: (question, options) => open('prompt', question, options)
  };
})();
