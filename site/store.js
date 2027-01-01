{
  const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
  const cards = $$(".card"), list = $("#basket ul"), name = $("#name"), wrong = $(".wrong"), pay = $(".pay"), text = $("#order"), tabs = $$(".kinds button");
  const OWNED = "https://raw.githubusercontent.com/sebyaka864/corvid-client/market/owned.json";
  let who = "", mine = new Set();
  const picked = new Map(), price = +document.querySelector(".shop [data-price]").dataset.price;

  const show = kind => {
    for (const t of tabs) { const on = t.dataset.kind === kind; t.setAttribute("aria-selected", on); t.tabIndex = on ? 0 : -1; }
    for (const k of $$(".kind")) k.hidden = k.id !== kind;
  };
  tabs.forEach((t, i) => {
    t.onclick = () => show(t.dataset.kind);
    t.onkeydown = e => {
      const by = { ArrowRight: 1, ArrowLeft: -1 }[e.key];
      if (by) { const to = tabs[(i + by + tabs.length) % tabs.length]; show(to.dataset.kind); to.focus(); }
    };
  });

  const draw = () => {
    for (const c of cards) { c.setAttribute("aria-pressed", picked.has(c.dataset.id)); c.disabled = mine.has(c.dataset.id); }
    list.replaceChildren(...[...picked].map(([id, title]) => {
      const li = document.createElement("li"), what = document.createElement("span"), out = document.createElement("button");
      what.textContent = title;
      out.type = "button";
      out.textContent = "×";
      out.ariaLabel = "Take out " + title;
      out.onclick = () => { picked.delete(id); draw(); };
      li.append(what, out);
      return li;
    }));
    $(".none").hidden = picked.size > 0;
    $(".login").hidden = !!who;
    $(".who").hidden = !who;
    $(".who b").textContent = who;
    $(".total b").textContent = `$${picked.size * price}`;
    if (text) {
      pay.inert = !who || !picked.size;
      // The launcher reads this: launcher/src/ranks.rs, order().
      text.value = pay.inert ? "" : `Corvid order for ${who}: ${[...picked.keys()].join(", ")}`;
    }
  };
  for (const c of cards) c.onclick = () => { picked.delete(c.dataset.id) || picked.set(c.dataset.id, c.dataset.name); draw(); };
  // owned.json names a player only by this hash.
  const hash = async text => [...new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text)))].map(b => b.toString(16).padStart(2, "0")).join("");
  const login = async to => {
    who = to;
    mine = new Set();
    try { to ? localStorage.setItem("corvid-name", to) : localStorage.removeItem("corvid-name"); } catch {}
    draw();
    if (!to) return;
    try {
      const key = await hash(to.toLowerCase()), answer = await fetch(OWNED);
      const has = answer.ok && (await answer.json()).find(e => e.name === key);
      if (!has || who !== to) return;
      mine = new Set(Object.keys(has.items).filter(id => has.items[id] > 0));
      for (const id of mine) picked.delete(id);
      draw();
    } catch {}
  };
  const named = text => /^[A-Za-z0-9_]{1,16}$/.test(text);
  name.oninput = () => wrong.hidden = true;
  $("#basket").onsubmit = e => {
    e.preventDefault();
    if (who) return;
    const to = name.value.trim();
    wrong.hidden = named(to);
    if (named(to)) login(to); else name.focus();
  };
  $("#logout").onclick = () => { login(""); name.focus(); };
  const copy = $("#copy");
  if (copy) copy.onclick = async () => {
    try { await navigator.clipboard.writeText(text.value); copy.textContent = "Copied"; } catch { text.select(); copy.textContent = "Press Ctrl+C"; }
    setTimeout(() => copy.textContent = "Copy the order", 2000);
  };

  // The game's Buy button and the launcher's Store link here with the player and what is tried on: #as=Alex&w_katana,halo
  const linked = () => {
    const ids = location.hash.slice(1).split(/[,&]/), as = ids.find(i => i.startsWith("as="))?.slice(3), found = cards.filter(c => ids.includes(c.dataset.id));
    if (as && named(as) && as !== who) login(as);
    for (const c of found) if (!mine.has(c.dataset.id)) picked.set(c.dataset.id, c.dataset.name);
    if (found.length) show(found[0].closest(".kind").id);
    draw();
  };
  $(".kinds").hidden = false;
  $("#basket").hidden = false;
  show(tabs[0].dataset.kind);
  linked();
  let kept = "";
  try { kept = localStorage.getItem("corvid-name") || ""; } catch {}
  if (!who && named(kept)) login(kept);
  addEventListener("hashchange", linked);
}
