{
  const $ = (s, of = document) => of.querySelector(s), $$ = (s, of = document) => [...of.querySelectorAll(s)];

  // The download for this computer; on a phone, and without scripts, the button leads to the list.
  {
    const ua = navigator.userAgent, get = $("#get"), phone = /Android|iPhone|iPad/.test(ua) || /Macintosh/.test(ua) && navigator.maxTouchPoints > 1;
    const one = (system, file, about) => {
      get.textContent = "Download for " + system;
      if (file) { get.href = "download/" + file; get.download = ""; }
      $("#about").textContent = about;
    };
    if (phone) { /* Nothing to install here. */ }
    else if (/Windows/.test(ua)) one("Windows", "CorvidSetup.exe", "Free, for Windows 10 and 11. If Windows says it protected your PC, press More info, then Run anyway: the installer is not signed yet.");
    else if (/Macintosh/.test(ua)) one("Mac", "Corvid-macOS.dmg", "Free, for Apple silicon and Intel. Experimental: macOS asks you to allow the first start.");
    else if (/Linux/.test(ua)) one("Linux", "", "Free, for Ubuntu, Debian, Fedora, Arch and others. Experimental.");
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

  // The trailer starts from its button only, with sound. Without scripts the button opens the file.
  {
    const box = $("#trailer"), video = $("video", box);
    $("#watch").onclick = e => { e.preventDefault(); box.showModal(); video.play().catch(() => {}); };
    box.onclose = () => video.pause();
    box.onclick = e => { if (e.target === box) box.close(); };
  }

  // Ranks given with a license key or by a developer (tools/ranks.py); the team is the developers and testers.
  fetch("https://raw.githubusercontent.com/sebyaka864/corvid-client/market/ranks.json").then(r => r.ok ? r.json() : []).then(ranks => {
    for (const r of ranks.filter(r => r.rank === "dev" || r.rank === "tester").sort((a, b) => (b.name === "alonee") - (a.name === "alonee"))) {
      const one = document.createElement("li"), name = document.createElement("b"), role = document.createElement("span");
      name.textContent = r.name;
      role.textContent = r.rank === "dev" ? "Developer" : "Tester";
      one.append(name, role);
      $("#team ul").append(one);
      $("#team ul").hidden = false;
    }
  }).catch(() => {});
}
