{
  const $ = (s, of = document) => of.querySelector(s), $$ = (s, of = document) => [...of.querySelectorAll(s)];

  // The download for this computer. Without scripts all three are shown.
  {
    const ua = navigator.userAgent, tabs = $$(".systems button"), show = name => {
      for (const t of tabs) { const on = t.dataset.for === name; t.setAttribute("aria-selected", on); t.tabIndex = on ? 0 : -1; }
      for (const p of $$("[data-system]")) p.hidden = p.dataset.system !== name;
    };
    tabs.forEach((t, i) => {
      t.onclick = () => show(t.dataset.for);
      t.onkeydown = e => {
        const to = tabs[(i + (e.key === "ArrowRight" ? 1 : e.key === "ArrowLeft" ? 2 : 0)) % 3];
        if (to !== t) { show(to.dataset.for); to.focus(); }
      };
    });
    $(".systems").hidden = false;
    show(/Macintosh/.test(ua) ? "macos" : /Linux/.test(ua) && !/Android/.test(ua) ? "linux" : "windows");
  }

  // The menu's pages. Without scripts all are shown.
  {
    const tabs = $$(".tabs button"), show = name => {
      for (const t of tabs) { const on = t.dataset.show === name; t.setAttribute("aria-selected", on); t.tabIndex = on ? 0 : -1; }
      for (const f of $$("[data-view]")) f.hidden = f.dataset.view !== name;
    };
    tabs.forEach((t, i) => {
      t.onclick = () => show(t.dataset.show);
      t.onkeydown = e => {
        const by = { ArrowDown: 1, ArrowRight: 1, ArrowUp: -1, ArrowLeft: -1 }[e.key];
        if (by) { const to = tabs[(i + by + tabs.length) % tabs.length]; show(to.dataset.show); to.focus(); e.preventDefault(); }
      };
    });
    $(".tabs").hidden = false;
    // #cosmetics and #launcher are pages of it.
    const linked = () => { const t = tabs.find(t => "#" + t.dataset.show === location.hash); if (t) { show(t.dataset.show); $("#features").scrollIntoView(); } };
    show("mods");
    linked();
    addEventListener("hashchange", linked);
  }

  // The trailer starts from its button only, with sound. Without scripts it has the browser's controls.
  {
    const video = $("video"), play = $(".play");
    video.controls = false;
    play.hidden = false;
    play.onclick = () => { play.hidden = true; video.controls = true; video.focus(); video.play().catch(() => {}); };
  }

  // Ranks given with a license key or by a developer (tools/ranks.py); the team is the developers and testers.
  fetch("https://raw.githubusercontent.com/sebyaka864/corvid-client/market/ranks.json").then(r => r.ok ? r.json() : []).then(ranks => {
    for (const r of ranks.filter(r => r.rank === "dev" || r.rank === "tester").sort((a, b) => (b.name === "alonee") - (a.name === "alonee"))) {
      const one = document.createElement("div"), name = document.createElement("h3"), role = document.createElement("p");
      name.textContent = r.name;
      role.textContent = r.rank === "dev" ? "Developer" : "Tester";
      one.append(name, role);
      $(".team").append(one);
      $("#team").hidden = false;
    }
  }).catch(() => {});
}
