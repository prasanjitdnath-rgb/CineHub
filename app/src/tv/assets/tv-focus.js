(function () {
  if (window.tvFocus) return; window.tvFocus = true;
  var style = document.createElement('style');
  style.textContent = ':focus{outline:3px solid #FFB300!important;outline-offset:2px;box-shadow:0 0 12px #FFB300!important}';
  document.head.appendChild(style);
  var native = 'a[href],button,select,input,[tabindex]';
  function controls() {
    document.querySelectorAll('body *').forEach(function (e) {
      if (!e.matches(native) && getComputedStyle(e).cursor === 'pointer' &&
          getComputedStyle(e.parentElement).cursor !== 'pointer') e.tabIndex = 0;
    });
    return Array.prototype.filter.call(document.querySelectorAll(native), function (e) {
      var r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0;
    });
  }
  document.addEventListener('keydown', function (k) {
    var now = document.activeElement;
    if (k.key === 'Enter' && now && !now.matches('a,button,select,input')) { now.click(); return; }
    var d = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[k.key];
    if (!d) return;
    var all = controls(), from = now.getBoundingClientRect(), best = null, score = 1e9;
    if (now === document.body) best = all[0];
    else all.forEach(function (e) {
      var r = e.getBoundingClientRect();
      var x = r.x + r.width / 2 - from.x - from.width / 2, y = r.y + r.height / 2 - from.y - from.height / 2;
      var ahead = x * d[0] + y * d[1], aside = Math.abs(x * d[1]) + Math.abs(y * d[0]);
      if (e !== now && ahead > 5 && ahead + aside * 3 < score) { score = ahead + aside * 3; best = e; }
    });
    if (best) { best.focus(); k.preventDefault(); }
  }, true);
  controls();
})();
