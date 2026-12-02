(() => {
  "use strict";
  const faces = {
    up: [0, 1, 0], down: [0, -1, 0], north: [0, 0, -1],
    south: [0, 0, 1], east: [1, 0, 0], west: [-1, 0, 0]
  };
  const shading = { up: 0, down: .38, north: .37, south: .22, east: .29, west: .16 };
  const textures = new Map();
  const clamp = (value, minimum, maximum) => Math.min(maximum, Math.max(minimum, value));

  function el(type, text, className) {
    const node = document.createElement(type);
    if (text != null) node.textContent = text;
    if (className) node.className = className;
    return node;
  }

  function control(parent, label, input) {
    const group = el("label", label);
    group.append(input);
    parent.append(group);
    return input;
  }

  function itemLink(id, amount, options) {
    const target = window.MDK_WIKI.structureDisplay?.[id] || id;
    const url = options.itemHref?.(target);
    const link = el(url ? "a" : "span", null, "structure-item");
    if (url) link.href = url;
    const name = options.nameFor?.(target) || target;
    const icon = options.iconFor?.(target);
    if (icon) {
      const image = el("img");
      image.src = icon;
      image.alt = "";
      link.append(image);
    }
    link.append(document.createTextNode(name + (amount ? " × " + amount : "")));
    return link;
  }

  function materialColor(id) {
    if (id.includes("grass") || id.includes("leaves") || id.includes("moss")) return "#65834d";
    if (id.includes("planks") || id.includes("log") || id.includes("dirt")) return "#81654d";
    if (id.includes("copper")) return "#9b6351";
    if (id.includes("meteor") || id.includes("void")) return "#34203e";
    if (id.includes("sculk") || id.includes("glass")) return "#314e53";
    if (id.includes("end_stone")) return "#b4ae80";
    return "#545063";
  }

  function imageFor(path, redraw) {
    if (!path) return null;
    if (!textures.has(path)) {
      const image = new Image();
      textures.set(path, {image, listeners: new Set()});
      image.onload = () => {
        for (const callback of textures.get(path).listeners) callback();
        textures.get(path).listeners.clear();
      };
      image.onerror = () => textures.get(path).listeners.clear();
      image.src = path;
    }
    const texture = textures.get(path);
    if (!texture.image.complete) texture.listeners.add(redraw);
    return texture.image.complete && texture.image.naturalWidth ? texture.image : null;
  }

  function surface(box, face) {
    const [x, y, z, w, h, d] = box, right = x + w, high = y + h, near = z + d;
    switch (face) {
      case "up": return [[x, high, z], [right, high, z], [right, high, near], [x, high, near]];
      case "down": return [[x, y, near], [right, y, near], [right, y, z], [x, y, z]];
      case "north": return [[right, high, z], [x, high, z], [x, y, z], [right, y, z]];
      case "south": return [[x, high, near], [right, high, near], [right, y, near], [x, y, near]];
      case "east": return [[right, high, near], [right, high, z], [right, y, z], [right, y, near]];
      default: return [[x, high, z], [x, high, near], [x, y, near], [x, y, z]];
    }
  }

  function buildModel(structure, selected, layer, entire) {
    const model = window.MDK_WIKI.structureTextures || {};
    if (structure.kind === "world") {
      const columns = new Map();
      for (const box of structure.boxes) {
        const key = box[0] + "," + box[2];
        if (!columns.has(key)) columns.set(key, []);
        columns.get(key).push(box);
      }
      return structure.boxes.map(box => {
        const [x, y, z, w, h, d, id] = box;
        const covered = new Set();
        for (const [face, nextX, nextZ] of [
          ["east", x + w, z], ["west", x - structure.scale, z],
          ["south", x, z + d], ["north", x, z - structure.scale]
        ]) {
          if (columns.get(nextX + "," + nextZ)?.some(next => next[1] <= y && next[1] + next[4] >= y + h)) covered.add(face);
        }
        return {box, paths: model[id]?.faces || {}, covered};
      });
    }
    const definition = structure.variants?.[selected] || structure;
    const visible = new Map();
    for (const [level, cells] of definition.layers) {
      if (layer && (entire ? level > layer : level !== layer)) continue;
      for (const [x, z, id] of cells) visible.set([x, level - 1, z].join(), [x, level - 1, z, id]);
    }
    if (!layer) {
      for (const [level, cells] of definition.formed || []) {
        for (const [x, z, id] of cells) visible.set([x, level - 1, z].join(), [x, level - 1, z, id]);
      }
    }
    return [...visible.values()].flatMap(([x, y, z, id]) => {
      const visual = model[id] || {};
      if (visual.mesh?.length) {
        return visual.mesh.map(([start, end, paths, uv]) => ({
          box: [x + start[0], y + start[1], z + start[2], end[0] - start[0], end[1] - start[1], end[2] - start[2], id],
          paths, uv, mesh: true
        }));
      }
      const field = id.endsWith("empty_sacrificial_field");
      const height = field || id.endsWith("void_portal") ? .04 : 1;
      const covered = new Set(Object.entries(faces).filter(([, [dx, dy, dz]]) => visible.get([x + dx, y + dy, z + dz].join())?.[3] === id).map(([face]) => face));
      return [{box: [x, field ? y + .71 : y, z, 1, height, 1, id], paths: visual.faces || {}, covered}];
    });
  }

  function bound(model) {
    const low = [Infinity, Infinity, Infinity], high = [-Infinity, -Infinity, -Infinity];
    for (const {box} of model) for (let i = 0; i < 3; i++) {
      low[i] = Math.min(low[i], box[i]);
      high[i] = Math.max(high[i], box[i] + box[3 + i]);
    }
    return {
      center: low.map((value, i) => (value + high[i]) / 2),
      size: low.map((value, i) => high[i] - value)
    };
  }

  function paint(ctx, collection, camera, width, height, redraw, world, moving) {
    ctx.clearRect(0, 0, width, height);
    if (!collection.model.length) return;
    const {center, size: [dx, dy, dz]} = collection.bounds;
    const sin = Math.sin(camera.yaw), cos = Math.cos(camera.yaw);
    const pitchSin = Math.sin(camera.pitch), pitchCos = Math.cos(camera.pitch);
    const spanX = Math.abs(cos) * dx + Math.abs(sin) * dz;
    const spanY = Math.abs(pitchSin) * (Math.abs(sin) * dx + Math.abs(cos) * dz) + Math.abs(pitchCos) * dy;
    const scale = Math.min(width / Math.max(1, spanX), height / Math.max(1, spanY)) * .90 * camera.zoom;
    const eye = [sin * pitchCos, pitchSin, cos * pitchCos];
    function project([x, y, z]) {
      const dx = x - center[0], dy = y - center[1], dz = z - center[2];
      const forward = dx * sin + dz * cos;
      return [width / 2 + (dx * cos - dz * sin) * scale,
        height / 2 + (forward * pitchSin - dy * pitchCos) * scale, forward * pitchCos + dy * pitchSin];
    }
    const visible = Object.entries(faces).filter(([, n]) => n.reduce((sum, value, i) => sum + value * eye[i], 0) > .0001);
    const polygons = [];
    for (const {box, paths, uv, mesh, covered} of collection.model) {
      for (const [face] of visible) {
        if (covered?.has(face) || (mesh && !paths[face])) continue;
        const coords = surface(box, face).map(project);
        if (coords.every(([x]) => x < 0) || coords.every(([x]) => x > width)
            || coords.every(([, y]) => y < 0) || coords.every(([, y]) => y > height)) continue;
        const depth = coords.reduce((sum, point) => sum + point[2], 0) / coords.length;
        polygons.push({face, coords, depth, uv: uv?.[face], id: box[6], path: paths[face] || paths.all});
      }
    }
    polygons.sort((a, b) => a.depth - b.depth);
    ctx.imageSmoothingEnabled = false;
    for (const {face, coords, id, path, uv} of polygons) {
      const [a, b, c, d] = coords;
      const image = world && moving ? null : imageFor(path, redraw);
      ctx.beginPath();
      ctx.moveTo(a[0], a[1]);
      ctx.lineTo(b[0], b[1]);
      ctx.lineTo(c[0], c[1]);
      ctx.lineTo(d[0], d[1]);
      ctx.closePath();
      const glass = id.endsWith("tank_glass");
      ctx.globalAlpha = glass ? .5 : 1;
      if (image) {
        ctx.save();
        ctx.setTransform(b[0] - a[0], b[1] - a[1], d[0] - a[0], d[1] - a[1], a[0], a[1]);
        const size = Math.min(image.height, image.width);
        try {
          if (uv) {
            ctx.drawImage(image, uv[0]*image.width/16, uv[1]*size/16,
              (uv[2]-uv[0])*image.width/16, (uv[3]-uv[1])*size/16, 0, 0, 1, 1);
          } else ctx.drawImage(image, 0, 0, image.width, size, 0, 0, 1, 1);
        }
        catch (_) { /* The original texture can finish decoding between frames. */ }
        ctx.restore();
      } else {
        ctx.fillStyle = materialColor(id);
        ctx.fill();
      }
      if (!glass && shading[face]) {
        ctx.fillStyle = "rgba(11,8,23," + shading[face] + ")";
        ctx.fill();
      }
      if (!world) {
        ctx.strokeStyle = "rgba(13,9,20,.38)";
        ctx.lineWidth = .65;
        ctx.stroke();
      }
    }
    ctx.globalAlpha = 1;
  }

  function render(structure, options = {}) {
    const outer = el("section", null, "structure-preview");
    const world = structure.kind === "world";
    const header = el("div", null, "structure-controls");
    const view = el("canvas", null, "structure-canvas");
    view.tabIndex = 0;
    view.setAttribute("aria-label", "Трёхмерная схема " + structure.title + ". Используйте стрелки для поворота.");
    view.textContent = "Схема доступна по слоям в списке блоков.";
    const ctx = view.getContext("2d");
    const camera = {yaw: 2.5, pitch: .64, zoom: 1};
    let layer = 0, variant = 0, entire = true, dragging = null, scheduled = 0;
    let collection = {};
    let fullBounds;
    const legend = el("div", null, "structure-legend");
    const levels = el("select");
    const cumulative = el("input");
    cumulative.type = "checkbox";
    cumulative.checked = true;
    const variantPicker = el("select");
    const detail = el("details", null, "structure-layer-table");
    const plan = el("div");
    detail.append(el("summary", "Карта слоя сверху"), plan);

    function rebuild(drawLayers = false) {
      const definition = structure.variants?.[variant] || structure;
      if (drawLayers) {
        levels.replaceChildren(new Option("Готовая конструкция", "0"));
        for (const [level] of definition.layers) levels.append(new Option("Слой " + level, String(level)));
        levels.value = String(layer);
      }
      const model = buildModel(structure, variant, layer, entire);
      if (!layer) fullBounds = bound(model);
      collection = {model, bounds: fullBounds || bound(model)};
      legend.replaceChildren();
      const quantities = new Map();
      for (const [level, cells] of definition.layers || []) {
        if (layer && level !== layer) continue;
        for (const [, , id] of cells) quantities.set(id, (quantities.get(id) || 0) + 1);
      }
      for (const [id, amount] of quantities) legend.append(itemLink(id, amount, options));
      cumulative.disabled = layer === 0;
      detail.hidden = !layer;
      plan.replaceChildren();
      if (layer) topPlan(plan, definition.layers.find(([level]) => level === layer)?.[1] || [], options);
      queuePaint();
    }

    function queuePaint() {
      if (scheduled) return;
      scheduled = requestAnimationFrame(() => {
        scheduled = 0;
        const viewport = view.getBoundingClientRect();
        if (!viewport.width || !viewport.height || !ctx) return;
        const ratio = Math.min(2, window.devicePixelRatio || 1);
        const width = Math.round(viewport.width * ratio), height = Math.round(viewport.height * ratio);
        if (view.width !== width || view.height !== height) {
          view.width = width;
          view.height = height;
        }
        paint(ctx, collection, camera, width, height, queuePaint, world, !!dragging);
      });
    }

    if (structure.variants) {
      for (const {label} of structure.variants) variantPicker.append(new Option(label, String(variantPicker.length)));
      control(header, "Размер ", variantPicker);
      variantPicker.onchange = () => { variant = Number(variantPicker.value); layer = 0; rebuild(true); };
    }
    if (!world) {
      control(header, "Показывать ", levels);
      levels.onchange = () => { layer = Number(levels.value); rebuild(); };
      control(header, "Нижние слои ", cumulative);
      cumulative.onchange = () => { entire = cumulative.checked; rebuild(); };
    }
    const reset = el("button", "Сбросить ракурс");
    reset.type = "button";
    header.append(reset);
    reset.onclick = () => { Object.assign(camera, {yaw: 2.5, pitch: .64, zoom: 1}); queuePaint(); };
    view.addEventListener("pointerdown", event => {
      if (event.button !== 0) return;
      view.setPointerCapture(event.pointerId);
      dragging = [event.clientX, event.clientY];
      view.classList.add("dragging");
    });
    view.addEventListener("pointermove", event => {
      if (!dragging) return;
      camera.yaw += (dragging[0] - event.clientX) / 125;
      camera.pitch = clamp(camera.pitch + (event.clientY - dragging[1]) / 150, -.08, 1.55);
      dragging = [event.clientX, event.clientY];
      queuePaint();
    });
    for (const event of ["pointerup", "pointercancel", "lostpointercapture"]) view.addEventListener(event, () => {
      dragging = null;
      view.classList.remove("dragging");
      queuePaint();
    });
    function zoom(direction) {
      camera.zoom = clamp(camera.zoom * direction, .48, 4.4);
      queuePaint();
    }
    view.addEventListener("wheel", event => {
      event.preventDefault();
      zoom(event.deltaY > 0 ? .9 : 1.11);
    }, {passive: false});
    view.addEventListener("keydown", event => {
      switch (event.key) {
        case "ArrowLeft": camera.yaw += .15; break;
        case "ArrowRight": camera.yaw -= .15; break;
        case "ArrowUp": camera.pitch = clamp(camera.pitch + .13, -.08, 1.55); break;
        case "ArrowDown": camera.pitch = clamp(camera.pitch - .13, -.08, 1.55); break;
        case "+": case "=": zoom(1.11); break;
        case "-": zoom(.9); break;
        default: return;
      }
      event.preventDefault();
      queuePaint();
    });
    const help = world
      ? "Пример генерации. Зажмите мышь для поворота, используйте колесо для приближения."
      : "Зажмите мышь для поворота, используйте колесо для приближения. Выберите слой, чтобы сверить размещение блоков.";
    outer.append(header, view, el("p", help, "structure-hint"), legend, detail);
    if (world && structure.command) {
      const facts = el("div", null, "structure-facts");
      if (structure.biomes?.length) {
        facts.append(el("strong", "Подходящие биомы"),
          el("p", structure.biomes.join(", ")));
      }
      facts.append(el("strong", "Команда поиска"), el("code", structure.command));
      outer.append(facts);
    }
    rebuild(true);
    if (window.ResizeObserver) {
      const resize = new ResizeObserver(() => {
        if (!outer.isConnected) resize.disconnect();
        else queuePaint();
      });
      resize.observe(view);
    }
    return outer;
  }

  function topPlan(parent, cells, options) {
    if (!cells.length) return;
    const xs = cells.map(([x]) => x), zs = cells.map(([, z]) => z);
    const minX = Math.min(...xs), minZ = Math.min(...zs), maxX = Math.max(...xs), maxZ = Math.max(...zs);
    const grid = el("div", null, "structure-top-grid");
    grid.style.setProperty("--cols", maxX - minX + 1);
    const byCell = new Map(cells.map(([x, z, id]) => [[x, z].join(), id]));
    for (let z = minZ; z <= maxZ; z++) for (let x = minX; x <= maxX; x++) {
      const id = byCell.get([x, z].join());
      const cell = el("span");
      cell.title = "X " + x + ", Z " + z + (id ? " · " + (options.nameFor?.(id) || id) : " · Пусто");
      if (id) cell.append(itemLink(id, 0, options));
      grid.append(cell);
    }
    parent.append(grid);
  }

  window.MDKStructures = {render};
})();
