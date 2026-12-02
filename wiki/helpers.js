"use strict";

window.MDK_HELPERS = (() => {
  const numerals = ["", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"];
  const tau = Math.PI * 2;
  const clamp = (value, minimum, maximum) => Math.max(minimum, Math.min(maximum, value));

  function sprite(art, node) {
    const image = node("span", null, "helper-sprite");
    image.setAttribute("aria-hidden", "true");
    image.style.backgroundImage = `url("icons/gui/helpers/${art.sheet}.png")`;
    image.style.backgroundSize = `500% ${art.rows * 100}%`;
    image.style.backgroundPosition = `${(art.tile % 5) * 25}% ${Math.floor(art.tile / 5) * 100 / (art.rows - 1)}%`;
    if (art.rank) image.append(node("span", numerals[art.rank] ?? String(art.rank), "helper-rank"));
    if (art.stage) image.append(node("span", String(art.stage), "helper-stage"));
    return image;
  }

  function button(label, callback, node, style) {
    const control = node("button", label, style);
    control.type = "button";
    control.addEventListener("click", callback);
    return control;
  }

  function skillHash(branch, id) {
    return `#guide=helpers&branch=${encodeURIComponent(branch)}&skill=${id}`;
  }

  function skillTree(data, api) {
    const {node, itemLink} = api;
    const wrap = node("section", null, "helper-explorer");
    wrap.append(node("h2", "Деревья навыков"));
    const tabs = node("div", null, "helper-tabs");
    tabs.setAttribute("aria-label", "Выбор помощника");
    const actions = node("div", null, "helper-actions");
    const viewport = node("div", null, "helper-viewport");
    viewport.tabIndex = 0;
    viewport.setAttribute("aria-label", "Граф навыков. Перемещение стрелками, масштаб клавишами плюс и минус.");
    const map = node("div", null, "helper-map");
    viewport.append(map);
    const detail = node("aside", null, "helper-details");
    const panel = node("div", null, "helper-panel");
    panel.append(viewport, detail);
    const filter = node("input", null, "helper-filter");
    filter.type = "search";
    filter.placeholder = "Найти навык";
    filter.setAttribute("aria-label", "Поиск по названию навыка");
    const matches = node("div", null, "helper-matches");
    actions.append(filter,
      button("−", () => zoom(1 / 1.22), node, "helper-zoom"),
      button("+", () => zoom(1.22), node, "helper-zoom"),
      button("Показать всё", () => fit(), node));
    wrap.append(tabs, actions, matches, panel,
      node("p", "Перетащите схему, чтобы перемещаться. Колесо мыши меняет масштаб. Крупная иконка отмечает активную веху.", "helper-hint"));
    const parameters = new URLSearchParams(location.hash.slice(1));
    let tree, skills, edgeEls, skillEls, current, drag;
    let dx = 0, dy = 0, scale = .5, minimumScale = .12;

    function translate() {
      map.style.transform = `translate(${dx}px, ${dy}px) scale(${scale})`;
    }
    function fit() {
      if (!skills) return;
      const xs = tree.nodes.map(skill => skill.x), ys = tree.nodes.map(skill => skill.y);
      const left = Math.min(...xs), right = Math.max(...xs);
      const top = Math.min(...ys), bottom = Math.max(...ys);
      const factor = Math.min(Math.max(1, viewport.clientWidth - 30) / (right - left + 60),
        Math.max(1, viewport.clientHeight - 30) / (bottom - top + 60), 1.15);
      scale = Math.max(.03, factor);
      minimumScale = scale * .72;
      dx = -(left + right) * scale / 2;
      dy = -(top + bottom) * scale / 2;
      translate();
    }
    function zoom(ratio, x = 0, y = 0) {
      const next = clamp(scale * ratio, minimumScale, 1.95);
      dx = x - (x - dx) * next / scale;
      dy = y - (y - dy) * next / scale;
      scale = next;
      translate();
    }
    function focusSkill(skill) {
      scale = Math.max(scale, .8);
      dx = -skill.x * scale;
      dy = -skill.y * scale;
      translate();
      select(skill.id);
    }
    function select(id) {
      const skill = skills.get(id);
      if (!skill) return;
      current = id;
      const chain = new Set();
      for (let step = skill; step; step = skills.get(step.parent)) chain.add(step.id);
      for (const [child, line] of edgeEls) line.classList.toggle("helper-edge-active", chain.has(child));
      for (const [id, control] of skillEls) {
        control.setAttribute("aria-pressed", String(id === current));
        control.classList.toggle("helper-ancestor", id !== current && chain.has(id));
      }
      const intro = node("div", null, "helper-detail-intro");
      intro.append(sprite(skill.icon, node), node("h3", skill.name));
      const description = node("p");
      if (api.appendRichText) api.appendRichText(description, skill.description);
      else description.textContent = skill.description;
      const conditions = node("ul", null, "helper-conditions");
      const shardCost = node("li");
      shardCost.append(node("span", `${skill.shards} × `), itemLink("mdkcosmetic:power_essence"));
      conditions.append(shardCost);
      if (skill.item) {
        const offering = node("li");
        offering.append(node("span", `${skill.quantity} × `), itemLink(skill.item));
        conditions.append(offering);
      }
      if (skill.mob) conditions.append(node("li", `Победы · ${skill.mob} × ${skill.kills}`));
      if (skill.level) conditions.append(node("li", `Требуемый уровень · ${skill.level}`));
      detail.replaceChildren(intro, node("p", skill.id === 0 ? "Пробуждение помощника" :
        skill.active ? "Активный навык" : "Пассивная веха", "helper-kind"), description,
        node("h4", "Условия открытия"), conditions);
      const parent = skills.get(skill.parent);
      if (parent) {
        const prerequisite = node("p", "Предыдущая веха · ", "helper-prerequisite");
        prerequisite.append(button(parent.name, () => focusSkill(parent), node));
        detail.append(prerequisite);
      }
      const next = tree.nodes.filter(candidate => candidate.parent === id);
      if (next.length) {
        const successors = node("ul", null, "helper-next");
        for (const candidate of next) {
          const item = node("li");
          item.append(button(candidate.name, () => focusSkill(candidate), node));
          successors.append(item);
        }
        detail.append(node("h4", "Следующие вехи"), successors);
      }
    }
    function showMatches() {
      const query = filter.value.toLowerCase().trim().replaceAll("ё", "е");
      matches.replaceChildren();
      if (!query) return;
      const results = tree.nodes.filter(skill => skill.name.toLowerCase().replaceAll("ё", "е").includes(query));
      if (!results.length) matches.append(node("span", "Навык не найден в этом дереве."));
      for (const skill of results) matches.append(button(skill.name, () => {
        filter.value = "";
        showMatches();
        focusSkill(skill);
      }, node));
    }
    function switchTree(branch, requested = 0) {
      tree = branch;
      skills = new Map(tree.nodes.map(skill => [skill.id, skill]));
      skillEls = new Map();
      edgeEls = new Map();
      filter.value = "";
      showMatches();
      wrap.style.setProperty("--helper-hue", tree.color);
      for (const tab of tabs.children) tab.setAttribute("aria-pressed", String(tab.dataset.branch === tree.id));
      map.replaceChildren();
      for (const skill of tree.nodes) {
        const parent = skills.get(skill.parent);
        if (!parent) continue;
        const edge = node("span", null, "helper-edge");
        const vx = skill.x - parent.x, vy = skill.y - parent.y;
        edge.style.left = `${parent.x}px`;
        edge.style.top = `${parent.y}px`;
        edge.style.width = `${Math.hypot(vx, vy)}px`;
        edge.style.transform = `rotate(${Math.atan2(vy, vx)}rad)`;
        map.append(edge);
        edgeEls.set(skill.id, edge);
      }
      for (const skill of tree.nodes) {
        const tile = button(null, () => {
          if (!drag?.moved) select(skill.id);
        }, node, "helper-tile");
        tile.classList.toggle("helper-tile-active", skill.active);
        tile.classList.toggle("helper-tile-root", skill.id === 0);
        tile.setAttribute("aria-label", skill.name);
        tile.title = skill.name;
        tile.style.left = `${skill.x}px`;
        tile.style.top = `${skill.y}px`;
        tile.append(sprite(skill.icon, node));
        map.append(tile);
        skillEls.set(skill.id, tile);
      }
      fit();
      if (requested && skills.has(requested)) focusSkill(skills.get(requested));
      else select(0);
    }
    for (const branch of data.trees) {
      const choice = button(`${branch.name} · ${branch.nodes.length}`, () => switchTree(branch), node);
      choice.dataset.branch = branch.id;
      choice.style.setProperty("--branch-hue", branch.color);
      choice.prepend(sprite(branch.nodes[0].icon, node));
      tabs.append(choice);
    }
    viewport.addEventListener("wheel", event => {
      event.preventDefault();
      const rect = viewport.getBoundingClientRect();
      zoom(Math.exp(-event.deltaY * .0013), event.clientX - rect.left - rect.width / 2,
        event.clientY - rect.top - rect.height / 2);
    }, {passive: false});
    viewport.addEventListener("pointerdown", event => {
      if (event.button !== 0) return;
      drag = {id: event.pointerId, x: event.clientX, y: event.clientY, dx, dy, moved: false};
    });
    viewport.addEventListener("pointermove", event => {
      if (!drag || drag.id !== event.pointerId || !(event.buttons & 1) && event.pointerType === "mouse") return;
      const x = event.clientX - drag.x, y = event.clientY - drag.y;
      if (!drag.moved && Math.hypot(x, y) < 4) return;
      if (!drag.moved) viewport.setPointerCapture(event.pointerId);
      drag.moved = true;
      viewport.classList.add("helper-dragging");
      dx = drag.dx + x;
      dy = drag.dy + y;
      translate();
    });
    function endDrag(event) {
      if (drag?.id !== event.pointerId) return;
      viewport.classList.remove("helper-dragging");
      if (drag.moved) {
        // A click following pointerup belongs to the drag rather than a skill.
        setTimeout(() => { drag = null; }, 0);
      } else drag = null;
    }
    viewport.addEventListener("pointerup", endDrag);
    viewport.addEventListener("pointercancel", endDrag);
    viewport.addEventListener("pointerleave", event => {
      if (drag?.id === event.pointerId && !drag.moved) drag = null;
    });
    viewport.addEventListener("keydown", event => {
      if (event.target !== viewport) return;
      const movement = {ArrowLeft: [42, 0], ArrowRight: [-42, 0], ArrowUp: [0, 42], ArrowDown: [0, -42]};
      if (movement[event.key]) {
        dx += movement[event.key][0];
        dy += movement[event.key][1];
        translate();
      } else if (["+", "=", "-"].includes(event.key)) zoom(event.key === "-" ? 1 / 1.22 : 1.22);
      else if (event.key === "Home") fit();
      else return;
      event.preventDefault();
    });
    filter.addEventListener("input", showMatches);
    const branch = data.trees.find(candidate => candidate.id === parameters.get("branch")) ?? data.trees[0];
    switchTree(branch, Number(parameters.get("skill")));
    requestAnimationFrame(() => {
      if (tree !== branch) return;
      fit();
      const requested = Number(parameters.get("skill"));
      if (requested && skills.has(requested)) focusSkill(skills.get(requested));
    });
    return wrap;
  }

  function wheelDemo(entries, innerStart, data, api, title) {
    const {node, itemLink, itemIcon} = api;
    const wrapper = node("section", null, "helper-wheel-demo");
    wrapper.append(node("h2", title));
    const dial = node("div", null, "helper-dial");
    const canvas = node("canvas");
    canvas.width = canvas.height = 640;
    canvas.setAttribute("aria-hidden", "true");
    const context = canvas.getContext("2d");
    dial.append(canvas);
    const label = node("div", null, "helper-dial-label");
    const extra = node("p", "Наведите на сектор или выберите его с клавиатуры.", "helper-hint");
    const details = node("div", null, "helper-wheel-info");
    const fallback = node("details");
    const list = node("ol", null, "helper-sectors");
    fallback.append(node("summary", "Список секторов"), list);
    const rings = innerStart > 0 ? [
      {from: 0, count: innerStart, inner: 225, outer: 312},
      {from: innerStart, count: entries.length - innerStart, inner: 150, outer: 217},
    ] : [{from: 0, count: entries.length, inner: 135, outer: 312}];
    const controls = [];

    function highlight(selected = -1) {
      if (context) {
        context.clearRect(0, 0, 640, 640);
        for (const {from, count, inner, outer} of rings) {
          const step = tau / count;
          for (let position = 0; position < count; position++) {
            const id = from + position;
            const center = -Math.PI / 2 + step * position;
            context.beginPath();
            context.arc(320, 320, outer, center - step * .472, center + step * .472);
            context.arc(320, 320, inner, center + step * .472, center - step * .472, true);
            context.closePath();
            context.fillStyle = entries[id].color + (id === selected ? "77" : "25");
            context.strokeStyle = entries[id].color + (id === selected ? "ff" : "66");
            context.lineWidth = id === selected ? 3 : 1.5;
            context.fill();
            context.stroke();
          }
        }
      }
      for (const [id, marker] of controls.entries()) marker.setAttribute("aria-pressed", String(id === selected));
      const option = entries[selected];
      label.textContent = option?.name ?? "Выберите сектор";
      details.replaceChildren(extra);
      if (!option) return;
      const branch = option.branch && data.trees.find(tree => tree.id === option.branch);
      const skill = branch?.nodes.find(entry => entry.id === option.skill);
      if (api.appendRichText) {
        const paragraph = node("p");
        api.appendRichText(paragraph, option.description ?? skill?.description ?? "");
        details.replaceChildren(paragraph);
      } else details.replaceChildren(node("p", option.description ?? skill?.description));
      if (skill && branch) {
        const link = node("a", `Веха · ${skill.name}`);
        link.href = skillHash(branch.id, skill.id);
        details.append(link);
      } else if (option.item) details.append(itemLink(option.item));
    }
    for (const {from, count, inner, outer} of rings) {
      for (let offset = 0; offset < count; offset++) {
        const index = from + offset;
        const entry = entries[index];
        const angle = -Math.PI / 2 + tau * offset / count;
        const radius = (inner + outer) / 2;
        const marker = button(null, () => highlight(index), node, "helper-sector");
        marker.setAttribute("aria-label", entry.name);
        marker.title = entry.name;
        marker.style.left = `${50 + (100 * radius / 640) * Math.cos(angle)}%`;
        marker.style.top = `${50 + (100 * radius / 640) * Math.sin(angle)}%`;
        marker.style.setProperty("--sector-size", innerStart ? (from === 0 ? "7.4%" : "7.8%") : "12%");
        marker.style.setProperty("--helper-hue", entry.color);
        if (entry.icon) marker.append(sprite(entry.icon, node));
        else if (itemIcon && entry.item) marker.append(itemIcon(entry.item));
        else marker.textContent = String(index + 1);
        marker.addEventListener("pointerenter", () => highlight(index));
        marker.addEventListener("focus", () => highlight(index));
        dial.append(marker);
        controls.push(marker);
        const line = node("li");
        line.append(button(entry.name, () => highlight(index), node));
        list.append(line);
      }
    }
    dial.append(label);
    highlight();
    wrapper.append(dial, details, fallback);
    return wrapper;
  }

  function render(page, data, section, api) {
    if (!data) return;
    if (section === "helpers") page.append(skillTree(data, api));
    if (section === "wheels") {
      page.append(wheelDemo(data.wheel, data.outerCount, data, api, "Секторы помощников"),
        wheelDemo(data.sword, 0, data, api, "Боевое колесо · начальная раскладка"));
    }
  }
  return {render};
})();
