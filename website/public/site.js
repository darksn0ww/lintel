(function () {
  var root = document.documentElement;
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var store = {
    get: function (k) { try { return localStorage.getItem('lintel-' + k); } catch (e) { return null; } },
    set: function (k, v) { try { localStorage.setItem('lintel-' + k, v); } catch (e) {} }
  };

  /* ---------- content (1.0 features only; no unreleased 2.0 material) ---------- */
  var IMG = {
    'tv-home': ['/img/tv-home.jpg', 'Home screen with clock, weather, heating, now playing, favourite apps and Continue watching'],
    'tv-cameras': ['/img/tv-cameras.jpg', 'Camera thumbnails and inputs with icons for a Wii, PlayStation, Blu-ray player and soundbar'],
    'tv-weather': ['/img/tv-weather.jpg', 'Hour by hour forecast for the chosen day with a 10-day list'],
    'tv-panel': ['/img/tv-panel.jpg', 'Side panel with heating buttons, vacuum map and lights'],
    'tv-popup': ['/img/tv-popup.jpg', 'Front door camera in the corner of the screen'],
    'tv-music': ['/img/tv-music.jpg', 'Dim album art, clock, weather and home status'],
    'home-apple': ['/img/home-apple.jpg', 'Home screen in the Apple TV style: clock, weather, heating and calendar widgets over favourites and Continue watching'],
    'home-google': ['/img/home-google.jpg', 'Home screen in the Google TV style'],
    'saver-apple': ['/img/screensaver-apple.jpg', 'Dimmed screensaver with the time, weather, next events and the state of the home'],
    'saver-google': ['/img/screensaver-google.jpg', 'Dimmed screensaver in the Google TV style'],
    'music-apple': ['/img/music-apple.jpg', 'Dimmed music screen with album art, the time and the weather'],
    'music-google': ['/img/music-google.jpg', 'Dimmed music screen in the Google TV style']
  };
  var LOGO = '<svg viewBox="0 0 32 32" aria-hidden="true"><rect x="2" y="4" width="28" height="5" rx="1.5" fill="currentColor"/><rect x="5" y="9" width="3.5" height="19" rx="1" fill="currentColor"/><rect x="23.5" y="9" width="3.5" height="19" rx="1" fill="currentColor"/><rect x="11" y="14" width="10" height="7" rx="1.5" fill="var(--accent)"/></svg>';
  var GH = 'https://github.com/darksn0ww/';

  var PAGES = {
    tv: {
      name: 'Lintel for Google TV',
      eyebrow: 'Home screen for Google TV',
      h1: 'A calm home screen for your TV.',
      lede: 'No ads, no recommendations. Your weather, calendar, heating, cameras and favourite apps on one screen, in the style of Apple TV.',
      cmds: [['macOS or Linux', 'curl -fsSL https://lintel.brwn.is/tv/setup.sh | bash'], ['Windows (PowerShell)', 'irm https://lintel.brwn.is/tv/setup.ps1 | iex']],
      repo: 'lintel',
      shots: [['tv-home', 'Home'], ['tv-cameras', 'Cameras'], ['tv-weather', 'Weather'], ['tv-panel', 'Smart home'], ['tv-popup', 'Doorbell'], ['tv-music', 'Music']],
      styles: null,
      cap: 'Demo data throughout.',
      feats: [
        ['Widgets', 'Clock, weather with a forecast, heating and a calendar from any number of iCal links.'],
        ['Favourites and Continue watching', 'Your media apps in a row, with what you were halfway through right beneath.'],
        ['Now playing', 'Artwork with previous, play or pause and next, controlled from the remote.'],
        ['Cameras', 'Stills and live video from Home Assistant or RTSP links, plus doorbell pop-ups.'],
        ['Smart home', 'Heating, lights, plugs and a robot vacuum through Home Assistant.'],
        ['Wallpaper', 'Photos from Unsplash by category, with a New wallpaper tile, or your own picture.']
      ],
      steps: [
        ['Have the TV on your network', 'The script asks which device you have and walks you through turning debugging on. Keep the TV\'s IP address handy.'],
        ['Run one command', 'On a computer on the same network. It backs the TV up, installs the latest release and makes Lintel the home screen.', 0],
        ['Set it up from your phone', 'Scan the code on the TV and a short guide asks the questions: location, calendar, cameras.']
      ],
      table: null
    },
    portal: {
      name: 'Lintel for Portal',
      eyebrow: 'Home screen for Facebook Portal',
      h1: 'Give your Portal a second life.',
      lede: 'A calm, ad-free, touch-friendly home screen for the 10-inch Facebook Portal, with weather, calendars, cameras, smart home and music on it.',
      cmds: [['macOS or Linux', 'curl -fsSL https://lintel.brwn.is/portal/setup.sh | bash'], ['Windows (PowerShell)', 'irm https://lintel.brwn.is/portal/setup.ps1 | iex']],
      repo: 'lintel-portal',
      shots: [['home-apple', 'Home'], ['saver-apple', 'Screensaver'], ['music-apple', 'Music']],
      styles: { Apple: { 'home-apple': 'home-apple', 'saver-apple': 'saver-apple', 'music-apple': 'music-apple' }, Google: { 'home-apple': 'home-google', 'saver-apple': 'saver-google', 'music-apple': 'music-google' } },
      cap: 'Demo data throughout.',
      feats: [
        ['Touch all the way', 'Every tile, button and card responds to a tap. A long press rearranges your favourites.'],
        ['Screensaver', 'After a few minutes it dims to the time, weather, what is coming up and the state of your home.'],
        ['Music screen', 'Album art, the time and the weather, with the buttons in reach.'],
        ['Cameras and smart home', 'Live video from Home Assistant, a thermostat, lights, plugs and a vacuum map.'],
        ['Apps from TV', 'Spotify and Plex for TV run well on the Portal. Apple TV crashes and YouTube will not install.'],
        ['Settings from your phone', 'Scan a code on the Portal, with an optional PIN. Updates by themselves if you want.']
      ],
      steps: [
        ['Plug the Portal into a computer', 'By USB. Nothing needs installing first. The script helps you turn on USB debugging.'],
        ['Run one command', 'It backs the Portal up, installs Lintel, makes it the home screen and offers to remove Facebook apps you do not use.', 0],
        ['Unplug and set up from your phone', 'You only need the computer once. Wi-Fi debugging can be turned on so later updates need no cable.']
      ],
      table: [['Device', 'Status'],
        ['Facebook Portal, 10-inch (Android 10, 800x1280 touch)', ['ok', 'Supported']],
        ['Portal+, Portal Mini, Portal Go', ['', 'Untested']],
        ['Portal TV', ['', 'Use Lintel for Google TV']],
        ['Other Android 9+ touch screens', ['', 'May work']]]
    }
  };

  /* ---------- rendering ---------- */
  function cmdBox(c) {
    return '<p class="os">' + c[0] + '</p><div class="cmd"><code>' + c[1] + '</code><button type="button" data-copy="' + c[1] + '">Copy</button></div>';
  }
  function shotBlock(p, key) {
    var shotKey = p.shots[0][0];
    var buttons = p.shots.map(function (s) { return '<button type="button" data-shot="' + s[0] + '" aria-pressed="' + (s[0] === shotKey) + '">' + s[1] + '</button>'; }).join('');
    var styles = p.styles ? '<span class="sep"></span>' + Object.keys(p.styles).map(function (n, i) { return '<button type="button" data-style="' + n + '" aria-pressed="' + (i === 0) + '">' + n + ' style</button>'; }).join('') : '';
    var im = IMG[shotKey];
    return '<figure class="shot" data-key="' + key + '" data-cur="' + shotKey + '" data-style="' + (p.styles ? 'Apple' : '') + '"><div class="frame"><img src="' + im[0] + '" alt="' + im[1] + '"></div><div class="tabs" role="group" aria-label="Screenshots">' + buttons + styles + '</div><figcaption class="cap">' + p.cap + '</figcaption></figure>';
  }
  function product(key) {
    var p = PAGES[key];
    var other = key === 'tv' ? 'portal' : 'tv';
    var feats = p.feats.map(function (f) { return '<li><h3>' + f[0] + '</h3><p>' + f[1] + '</p></li>'; }).join('');
    var steps = p.steps.map(function (s) { return '<li><div><h3>' + s[0] + '</h3><p>' + s[1] + '</p>' + (s.length > 2 ? p.cmds.map(cmdBox).join('') : '') + '</div></li>'; }).join('');
    var table = p.table ? '<section id="devices"><h2>Supported devices</h2><div class="tablewrap" tabindex="0" role="region" aria-label="Supported devices"><table><thead><tr><th>' + p.table[0][0] + '</th><th>' + p.table[0][1] + '</th></tr></thead><tbody>' + p.table.slice(1).map(function (r) { return '<tr><td>' + r[0] + '</td><td><span class="tag ' + r[1][0] + '">' + r[1][1] + '</span></td></tr>'; }).join('') + '</tbody></table></div></section>' : '';
    return '<section class="hero rise"><div class="hero-text"><p class="eyebrow">' + p.eyebrow + '</p><h1>' + p.h1 + '</h1><p class="lede">' + p.lede + '</p><div class="row"><a class="btn" href="#install-' + key + '" data-jump>Install</a><a class="btn alt" href="' + GH + p.repo + '" target="_blank" rel="noopener">View on GitHub</a></div></div>' + shotBlock(p, key) + '</section>' +
      '<section id="features-' + key + '"><h2>What it does</h2><ul class="feat">' + feats + '</ul></section>' +
      '<section id="install-' + key + '"><h2>Install in one command</h2><ol class="steps">' + steps + '</ol></section>' + table +
      '<section><p class="lede" style="margin:0">Looking for the ' + (other === 'tv' ? 'Google TV' : 'Portal') + ' version? <a href="#' + other + '">Lintel for ' + (other === 'tv' ? 'Google TV' : 'Portal') + '</a>.</p></section>';
  }
  function home() {
    return '<section class="hero home rise"><div class="hero-text"><p class="eyebrow">Open source home screens</p><h1>The screen you look at every day, made calmer.</h1><p class="lede">Lintel replaces the busy, ad-filled home screen on a Google TV or a Facebook Portal with the things you actually check: time, weather, calendar, heating, cameras and music.</p></div></section>' +
      '<section><div class="choose">' +
      ['tv', 'portal'].map(function (k) {
        var p = PAGES[k]; var im = k === 'tv' ? IMG['tv-home'] : IMG['home-apple'];
        return '<a class="choice" href="#' + k + '"><div class="frame"><img src="' + im[0] + '" alt=""></div><h3>' + p.name + '</h3><p>' + (k === 'tv' ? 'For the TV in your living room. Remote friendly, in the style of Apple TV.' : 'For the 10-inch Portal. Touch friendly, with a screensaver and music screen.') + '</p><span class="go">' + (k === 'tv' ? 'lintel.brwn.is/tv' : 'lintel.brwn.is/portal') + ' &rarr;</span></a>';
      }).join('') + '</div></section>';
  }
  function chrome(screen) {
    var nav = [['home', 'Home'], ['tv', 'Google TV'], ['portal', 'Portal']];
    var links = '<span class="seg-nav"><i class="thumb" aria-hidden="true"></i>' + nav.slice(1).map(function (n) { return '<a href="#' + n[0] + '"' + (screen === n[0] ? ' aria-current="page"' : '') + '>' + n[1] + '</a>'; }).join('') + '</span>';
    var header = '<header class="top"><a class="brand" href="#home">' + LOGO + 'Lintel</a><nav aria-label="Main">' + links + '<button type="button" class="btn-ghost" id="open-display" aria-haspopup="dialog">Display</button></nav></header>';
    var sw = '<div class="switcher"><div role="navigation" aria-label="Mockup screens"><button type="button" id="sw-toggle" aria-expanded="false" aria-controls="sw-links">Mockup</button><span id="sw-links" hidden>' + nav.map(function (n) { return '<a href="#' + n[0] + '"' + (screen === n[0] ? ' aria-current="page"' : '') + '>' + n[1] + '</a>'; }).join('') + '</span></div></div>';
    var foot = '<footer><span>Lintel is open source and not affiliated with Google, Apple or Meta.</span><a href="' + GH + 'lintel" target="_blank" rel="noopener">lintel</a><a href="' + GH + 'lintel-portal" target="_blank" rel="noopener">lintel-portal</a></footer>';
    return '<div class="wrap">' + header + '<main id="main">' + (screen === 'home' ? home() : product(screen)) + '</main>' + foot + '</div>' + sw;
  }

  /* The glass oval slides from the previous page's link to the new one, like an iOS segmented control. */
  var lastThumb = null;
  var STATIC = !!document.body.dataset.static;
  function placeThumb() {
    var t = $('.thumb'), a = $('.seg-nav a[aria-current]');
    if (!t) return;
    if (!a) { t.style.opacity = '0'; return; }
    var to = { x: a.offsetLeft, w: a.offsetWidth };
    if (STATIC && !lastThumb) { try { lastThumb = JSON.parse(sessionStorage.getItem('lintel-thumb')); } catch (e) {} }
    t.style.transition = 'none';
    var from = lastThumb || to;
    t.style.width = from.w + 'px'; t.style.transform = 'translateX(' + from.x + 'px)'; t.style.opacity = '1';
    void t.offsetWidth;
    t.style.transition = '';
    t.style.width = to.w + 'px'; t.style.transform = 'translateX(' + to.x + 'px)';
    lastThumb = to;
    if (STATIC) { try { sessionStorage.setItem('lintel-thumb', JSON.stringify(to)); } catch (e) {} }
  }
  window.addEventListener('resize', function () { lastThumb = null; placeThumb(); });
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(function () { lastThumb = null; placeThumb(); });

  function route() {
    var h = (location.hash || '#home').slice(1);
    var screen = Object.prototype.hasOwnProperty.call(PAGES, h) ? h : 'home';
    $('#app').innerHTML = chrome(screen);
    document.title = (screen === 'home' ? 'Lintel' : PAGES[screen].name) + ' – ' + document.body.getAttribute('data-name');
    window.scrollTo(0, 0);
    var tg = $('#sw-toggle');
    if (tg) tg.addEventListener('click', function (e) {
      var l = $('#sw-links'), b = e.currentTarget;
      l.hidden = !l.hidden; b.setAttribute('aria-expanded', String(!l.hidden));
    });
    placeThumb();
    var open = $('#open-display');
    if (open) open.addEventListener('click', showPanel);
  }

  /* ---------- screenshot tabs, copy, in-page jumps ---------- */
  document.addEventListener('click', function (e) {
    var t = e.target.closest('button,a');
    if (!t) return;
    var fig = t.closest('.shot');
    if (fig && (t.dataset.shot || t.dataset.style)) {
      var p = PAGES[fig.dataset.key];
      if (t.dataset.shot) fig.dataset.cur = t.dataset.shot;
      if (t.dataset.style) fig.dataset.style = t.dataset.style;
      var k = p.styles ? p.styles[fig.dataset.style][fig.dataset.cur] : fig.dataset.cur;
      var im = IMG[k], img = $('img', fig);
      img.src = im[0]; img.alt = im[1];
      fig.querySelectorAll('[data-shot]').forEach(function (b) { b.setAttribute('aria-pressed', b.dataset.shot === fig.dataset.cur); });
      fig.querySelectorAll('[data-style]').forEach(function (b) { b.setAttribute('aria-pressed', b.dataset.style === fig.dataset.style); });
    }
    if (t.dataset.copy) {
      var done = function () { t.textContent = 'Copied'; setTimeout(function () { t.textContent = 'Copy'; }, 1500); };
      try { navigator.clipboard.writeText(t.dataset.copy).then(done, function () { t.textContent = 'Select'; }); } catch (err) { t.textContent = 'Select'; }
    }
    if (t.hasAttribute('data-jump')) {
      e.preventDefault();
      var el = document.getElementById(t.getAttribute('href').slice(1));
      if (el) el.scrollIntoView({ behavior: 'smooth' });
    }
  });

  /* ---------- display panel (remembered per viewer) ---------- */
  var prefs = { text: store.get('text') || '100', theme: store.get('theme') || 'auto', contrast: store.get('contrast') || 'auto', motion: store.get('motion') || 'auto' };
  var mq = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : { matches: false };
  function apply() {
    root.dataset.text = prefs.text;
    var dark = prefs.theme === 'dark' || (prefs.theme === 'auto' && (root.getAttribute('data-theme') === 'dark' || (!root.getAttribute('data-theme') && mq.matches)));
    root.dataset.mode = dark ? 'dark' : 'light';
    var hc = prefs.contrast === 'high' || (prefs.contrast === 'auto' && window.matchMedia && matchMedia('(prefers-contrast: more)').matches);
    if (hc) root.dataset.contrast = 'high'; else delete root.dataset.contrast;
    if (prefs.motion === 'auto') delete root.dataset.motion; else root.dataset.motion = prefs.motion;
  }
  var panel;
  function showPanel() {
    if (!panel) {
      panel = document.createElement('div');
      panel.className = 'panel';
      var seg = function (name, label, opts) {
        return '<fieldset><legend>' + label + '</legend><div class="seg">' + opts.map(function (o) { return '<label><input type="radio" name="' + name + '" value="' + o[0] + '"><span>' + o[1] + '</span></label>'; }).join('') + '</div></fieldset>';
      };
      panel.innerHTML = '<form role="dialog" aria-modal="true" aria-labelledby="dp-h"><h2 id="dp-h">Display</h2>' +
        seg('text', 'Text size', [['100', '100%'], ['125', '125%'], ['150', '150%']]) +
        seg('theme', 'Theme', [['auto', 'Auto'], ['light', 'Light'], ['dark', 'Dark']]) +
        seg('contrast', 'Contrast', [['auto', 'Auto'], ['high', 'High']]) +
        seg('motion', 'Motion', [['auto', 'Auto'], ['reduce', 'Reduced'], ['allow', 'Full']]) +
        '<p class="hint">Auto follows your device. Your choices are saved in this browser only.</p><button type="button" class="btn" id="dp-close">Done</button></form>';
      document.body.appendChild(panel);
      panel.addEventListener('change', function (e) {
        prefs[e.target.name] = e.target.value; store.set(e.target.name, e.target.value); apply();
      });
      panel.addEventListener('click', function (e) { if (e.target === panel || e.target.id === 'dp-close') hidePanel(); });
      document.addEventListener('keydown', function (e) { if (e.key === 'Escape' && !panel.hidden) hidePanel(); });
    }
    Object.keys(prefs).forEach(function (k) { var r = panel.querySelector('input[name=' + k + '][value="' + prefs[k] + '"]'); if (r) r.checked = true; });
    panel.hidden = false;
    $('input:checked', panel).focus();
  }
  function hidePanel() { panel.hidden = true; var o = $('#open-display'); if (o) o.focus(); }

  apply();
  if (mq.addEventListener) mq.addEventListener('change', apply);
  new MutationObserver(apply).observe(root, { attributes: true, attributeFilter: ['data-theme'] });
  if (STATIC) {
    placeThumb();
    var od = $('#open-display');
    if (od) od.addEventListener('click', showPanel);
  } else {
    window.addEventListener('hashchange', route);
    route();
  }
})();
