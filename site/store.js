{
  const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
  const cards = $$(".card"), list = $("#basket ul"), name = $("#name"), pay = $(".pay"), text = $("#order"), tabs = $$(".kinds button");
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
    for (const c of cards) c.setAttribute("aria-pressed", picked.has(c.dataset.id));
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
    const who = name.value.trim(), good = /^[A-Za-z0-9_]{1,16}$/.test(who);
    $(".none").hidden = picked.size > 0;
    $(".wrong").hidden = !who || good;
    $(".total b").textContent = `$${picked.size * price}`;
    if (text) {
      pay.inert = !good || !picked.size;
      // The launcher reads this: launcher/src/ranks.rs, order().
      text.value = pay.inert ? "" : `Corvid order for ${who}: ${[...picked.keys()].join(", ")}`;
    }
  };
  for (const c of cards) c.onclick = () => { picked.delete(c.dataset.id) || picked.set(c.dataset.id, c.dataset.name); draw(); };
  name.oninput = draw;
  $("#basket").onsubmit = e => e.preventDefault();
  const copy = $("#copy");
  if (copy) copy.onclick = async () => {
    try { await navigator.clipboard.writeText(text.value); copy.textContent = "Copied"; } catch { text.select(); copy.textContent = "Press Ctrl+C"; }
    setTimeout(() => copy.textContent = "Copy the order", 2000);
  };

  // The game's Buy button links here with what is tried on: #w_katana,halo
  const linked = () => {
    const ids = location.hash.slice(1).split(","), found = cards.filter(c => ids.includes(c.dataset.id));
    for (const c of found) picked.set(c.dataset.id, c.dataset.name);
    if (found.length) show(found[0].closest(".kind").id);
    draw();
  };
  $(".kinds").hidden = false;
  $("#basket").hidden = false;
  show(tabs[0].dataset.kind);
  linked();
  addEventListener("hashchange", linked);
}
