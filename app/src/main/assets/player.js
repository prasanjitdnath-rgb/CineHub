// Start at 0:28 once per video, and take TV remote commands. Nothing is restyled.
(function () {
  if (window.tvCmd) return;
  var started = '', sel = null;
  setInterval(function () {
    var v = document.querySelector('video');
    if (v && v.currentTime > 0 && v.duration > 60 && started !== v.currentSrc) {
      started = v.currentSrc;
      if (v.currentTime < 28) v.currentTime = 28;
    }
  }, 500);
  window.tvCmd = function (api, set) {
    var m = { api: api, set: set };
    window.postMessage(m, '*');
    for (var i = 0; i < window.frames.length; i++) window.frames[i].postMessage(m, '*');
  };
  function items() {
    return Array.prototype.filter.call(document.querySelectorAll('body *'), function (e) {
      var r = e.getBoundingClientRect(), s = getComputedStyle(e);
      if (!r.width || !r.height || r.width > innerWidth / 2 || s.visibility === 'hidden') return false;
      if (e.matches('select,button,li,[role=option]')) return true;
      return s.cursor === 'pointer' && getComputedStyle(e.parentElement).cursor !== 'pointer';
    });
  }
  window.tvClear = function () { if (sel) sel.style.filter = ''; };
  window.tvMove = function (dx, dy) {
    var all = items(), best = null, score = 1e9;
    if (all.indexOf(sel) < 0) best = all[0];
    else {
      var f = sel.getBoundingClientRect();
      all.forEach(function (e) {
        var r = e.getBoundingClientRect();
        var x = r.x + r.width / 2 - f.x - f.width / 2, y = r.y + r.height / 2 - f.y - f.height / 2;
        var ahead = x * dx + y * dy, aside = Math.abs(x * dy) + Math.abs(y * dx);
        if (e !== sel && ahead > 3 && ahead + aside * 3 < score) { score = ahead + aside * 3; best = e; }
      });
    }
    tvClear();
    sel = best || sel;
    if (sel) { sel.scrollIntoView({ block: 'nearest' }); sel.style.filter = 'brightness(1.6)'; }
  };
  window.tvAt = function () {
    if (!sel) return '';
    var r = sel.getBoundingClientRect();
    return (r.x + r.width / 2) + ',' + (r.y + r.height / 2) + ',' + innerWidth;
  };
})();
