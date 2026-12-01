(() => {
  'use strict';
  const dropdown = document.querySelector('.account-dropdown');
  if (!dropdown) return;
  document.addEventListener('click', event => {
    if (!dropdown.contains(event.target)) dropdown.open = false;
  });
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape' && dropdown.open) {
      dropdown.open = false;
      dropdown.querySelector('summary').focus();
    }
  });
  dropdown.addEventListener('focusout', () => {
    requestAnimationFrame(() => {
      if (!dropdown.contains(document.activeElement)) dropdown.open = false;
    });
  });
  const logout = dropdown.querySelector('[data-account-logout]');
  logout?.addEventListener('click', async () => {
    logout.disabled = true;
    try {
      const response = await fetch('/api/v1/auth/logout', {method: 'POST', credentials: 'same-origin'});
      if (!response.ok) throw Error();
      location.assign('/');
    } catch {
      logout.disabled = false;
      logout.textContent = 'Chưa đăng xuất được. Bấm để thử lại';
    }
  });
})();
