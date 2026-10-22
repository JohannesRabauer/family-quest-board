// Applies the saved light/dark choice before the page paints.
(function () {
  try {
    var theme = localStorage.getItem('fqb-theme');
    if (theme === 'light' || theme === 'dark') {
      document.documentElement.setAttribute('data-theme', theme);
    }
  } catch (e) { /* storage blocked: follow the system setting */ }
})();
