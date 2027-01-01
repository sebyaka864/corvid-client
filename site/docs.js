{
  const $ = (s, of = document) => of.querySelector(s), $$ = (s, of = document) => [...of.querySelectorAll(s)];
  const side = $(".side"), more = $(".more"), search = $("#docs-search"), found = $(".found"), find = $("#find");
  if (more) { more.setAttribute("aria-expanded", false); more.onclick = () => more.setAttribute("aria-expanded", side.classList.toggle("open")); }

  // Search: titles of pages, their parts and every mod.
  if (search) {
    const root = side.dataset.root + "docs/";
    let all;
    search.onfocus = () => all ??= fetch(root + "search.json").then(r => r.json()).catch(() => { all = null; return []; });
    search.oninput = async () => {
      const words = search.value.toLowerCase().split(/\s+/).filter(Boolean), list = await (all ?? search.onfocus());
      const score = ([title, , about, text]) => words.reduce((n, w) => {
        const t = title.toLowerCase();
        return n < 0 ? n : t.startsWith(w) ? n + 3 : t.includes(w) ? n + 2 : about.toLowerCase().includes(w) ? n + 1 : text?.includes(w) ? n + 0.5 : -1;
      }, 0);
      const best = words.length ? list.map(e => [score(e), e]).filter(e => e[0] > 0).sort((a, b) => b[0] - a[0]).slice(0, 9) : [];
      found.replaceChildren(...best.map(([, [title, to, about]]) => {
        const li = document.createElement("li"), a = document.createElement("a"), small = document.createElement("small");
        a.href = root + to; a.textContent = title; small.textContent = about;
        a.append(small); li.append(a); li.style.listStyle = "none";
        return li;
      }));
      if (words.length && !best.length) found.textContent = "Nothing found. Try a shorter word.";
      found.hidden = !words.length;
      $(".all").hidden = !!words.length;
    };
    search.onkeydown = e => {
      if (e.key === "Enter") $("a", found)?.click();
      if (e.key === "Escape") { search.value = ""; search.oninput(); }
    };
  }

  // A link to a mod or an old version opens what it is folded in.
  const open = () => {
    const at = document.getElementById(decodeURIComponent(location.hash.slice(1))), fold = at?.closest("details");
    if (fold) { fold.open = true; at.scrollIntoView(); }
  };
  addEventListener("hashchange", open);
  open();

  // Every mod: by its name, what it does and its settings.
  if (find) find.oninput = () => {
    const words = find.value.toLowerCase().split(/\s+/).filter(Boolean);
    for (const m of $$(".mod")) m.hidden = !words.every(w => m.textContent.toLowerCase().includes(w));
    for (const h of $$(".prose h2")) {
      let next = h.nextElementSibling, any = false;
      for (; next?.matches(".mod"); next = next.nextElementSibling) any ||= !next.hidden;
      h.hidden = !any;
    }
  };

  for (const pre of $$("pre")) {
    const b = Object.assign(document.createElement("button"), { type: "button", className: "copy", textContent: "Copy" });
    b.onclick = () => navigator.clipboard.writeText($("code", pre).textContent).then(() => { b.textContent = "Copied"; setTimeout(() => b.textContent = "Copy", 1500); });
    pre.append(b);
  }

  // The part being read is marked in the list on the right, or the version on the left.
  const links = new Map($$(".here a, .side:not([data-root]) a").map(a => [decodeURIComponent(a.hash.slice(1)), a]));
  if (links.size) {
    const heads = [...links.keys()].map(id => document.getElementById(id)).filter(Boolean);
    let queued = false;
    const mark = () => {
      queued = false;
      const now = heads.filter(h => h.getBoundingClientRect().top < 130).pop() ?? heads[0];
      for (const [id, a] of links) id === now.id ? a.setAttribute("aria-current", "true") : a.removeAttribute("aria-current");
    };
    addEventListener("scroll", () => { if (!queued) { queued = true; requestAnimationFrame(mark); } }, { passive: true });
    mark();
  }
}
