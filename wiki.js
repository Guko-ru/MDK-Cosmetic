"use strict";

const data = window.MDK_WIKI;
const byId = new Map(data.entries.map(article => [article.id, article]));
for (const [id, entry] of Object.entries(data.vanilla)) byId.set(id, {...entry, id, vanilla: true});
const structures = new Map(data.structures.map(structure => [structure.id, structure]));
const guides = new Map(data.guides.map(guide => [guide.id, guide]));
const sections = new Map(data.sections);
const liquids = new Map(data.industry.liquids.map(liquid => [liquid.id, liquid]));
const content = document.querySelector("#content");
const navigation = document.querySelector("#sections");
const search = document.querySelector("#search");
const {code: locale, t} = window.MDK_LOCALE;
const number = new Intl.NumberFormat(locale);
const collator = new Intl.Collator(locale);
const recipeTypes = {
  crafting_shaped: t("craftingTable"), crafting_shapeless: t("craftingTable"), meteor: t("meteorCraft"),
  smelting: t("furnace"), blasting: t("blastFurnace"), smithing_transform: t("smithingTable"),
  stonecutting: t("stonecutter"), campfire_cooking: t("campfire"), smoking: t("smoker")
};
const normalize = text => text.normalize("NFC").toLocaleLowerCase(locale).replaceAll("ё", "е").trim();
const reference = /\[\[([a-z_]+:[a-z0-9_/.\-]+)(?:\|([^\]]+))?\]\]/g;
const withoutLinks = value => value.replace(reference, (_, id, label) => label || referenceTitle(id));
const articles = data.entries.slice().sort((a, b) => collator.compare(a.title, b.title));
const recipeUsage = new Map();
for (const article of articles) {
  for (const recipe of article.recipes) for (const choices of recipe.slots) for (const choice of choices) {
    if (choice.id === article.id || !byId.has(choice.id)) continue;
    if (!recipeUsage.has(choice.id)) recipeUsage.set(choice.id, new Set());
    recipeUsage.get(choice.id).add(article.id);
  }
}
function searchIndex(title, aliases, body) {
  return {names: [title, ...aliases].map(normalize), body: normalize(withoutLinks(body))};
}
const index = new Map(articles.map(article => [article.id, searchIndex(article.title, [article.id, ...article.aliases], [
  ...article.notes.map(note => note.text), ...article.loot,
  ...article.recipes.flatMap(recipe => recipe.slots.flatMap(choices => choices.map(option => option.name)))
].join(" "))]));
const extraPages = [
  ...data.guides.map(guide => ({...guide, route: "#guide=" + guide.id, kind: t("guide"),
    index: searchIndex(guide.title, [guide.id], [guide.intro, ...guide.steps.flat(2)].join(" "))})),
  ...data.structures.map(structure => ({...structure, route: "#structure=" + structure.id, kind: t("structure"),
    index: searchIndex(structure.title, [structure.id, ...(structure.aliases || [])], structure.summary || "")}))
];
const searchable = [
  ...articles.map(article => ({...article, index: index.get(article.id)})),
  ...[...byId.values()].filter(article => article.vanilla).map(article =>
    ({...article, index: searchIndex(article.title, [article.id], "")})),
  ...extraPages
];
function score(record, query) {
  const tokens = query.split(/\s+/);
  const {names, body} = record.index;
  const priority = record.vanilla ? 5 : record.route ? 2 : 8;
  const labels = names.join(" ");
  if (names.includes(query)) return 500 + priority;
  if (names.some(name => name.startsWith(query))) return 400 + priority;
  if (names.some(name => name.includes(query))) return 350 + priority;
  if (tokens.every(token => labels.includes(token))) return 300 + priority;
  if (tokens.every(token => labels.includes(token) || body.includes(token))) return priority;
  return 0;
}
document.querySelector("#edition").textContent = t("edition", {version: data.version, platform: data.platform});
document.querySelector("#footer").textContent = t("footer", {version: data.version});

function node(type, text, className) {
  const element = document.createElement(type);
  if (text) element.textContent = text;
  if (className) element.className = className;
  return element;
}
function link(hash, label, className) {
  const element = node("a", label, className);
  element.href = hash;
  return element;
}
function articleHash(id) { return "#item=" + encodeURIComponent(id); }
function itemLink(id, label, illustrated = true) {
  const article = byId.get(id);
  if (!article) return node("span", label || id);
  const result = link(articleHash(id), "", illustrated ? "item-link" : "");
  if (illustrated && article.icon) result.append(icon(article));
  result.append(document.createTextNode(label || article.title));
  return result;
}
function referenceTitle(id) {
  const [kind, key] = id.split(":");
  if (kind === "guide") return guides.get(key)?.title || id;
  if (kind === "structure") return structures.get(key)?.title || id;
  return byId.get(id)?.title || id;
}
function prose(text, parent) {
  let last = 0;
  for (const match of text.matchAll(reference)) {
    parent.append(document.createTextNode(text.slice(last, match.index)));
    const [ , id, label ] = match;
    const [kind, key] = id.split(":");
    parent.append(kind === "guide" || kind === "structure" ?
      link(`#${kind}=${key}`, label || referenceTitle(id), "topic-link") : itemLink(id, label));
    last = match.index + match[0].length;
  }
  parent.append(document.createTextNode(text.slice(last)));
  return parent;
}
function icon(article) {
  if (!article?.icon) return document.createTextNode("");
  const img = node("img", null, "icon");
  img.src = "icons/" + article.icon;
  img.alt = "";
  img.loading = "lazy";
  return img;
}
function itemIcon(id) { return icon(byId.get(id)); }
function ingredientLink(option) {
  const result = itemLink(option.id, option.name, false);
  result.classList.add("item-link");
  result.prepend(icon(option));
  return result;
}
function choiceKey(choices) {
  return choices.map(choice => choice.potion || choice.id).join("|");
}
function appendList(parent, values) {
  const list = node("ul");
  for (const value of values) {
    const line = node("li");
    line.append(value);
    list.append(line);
  }
  parent.append(list);
}
function categoryOfLocation(params) {
  return byId.get(params.get("item"))?.section ?? params.get("section");
}
function renderNav(params) {
  navigation.replaceChildren(node("p", t("guides"), "nav-title"));
  for (const guide of data.guides) {
    navigation.append(navLink("#guide=" + guide.id, guide.title, params.get("guide") === guide.id));
  }
  navigation.append(navLink("#structures=1", t("allStructures"), params.has("structures") || params.has("structure")));
  navigation.append(node("p", t("catalog"), "nav-title"));
  navigation.append(navLink("#all=1", t("allArticles"), params.has("all") && !search.value));
  for (const [key, label] of sections)
    navigation.append(navLink("#section=" + key, label, categoryOfLocation(params) === key && !search.value));
}
function navLink(hash, label, chosen) {
  const element = link(hash, label, chosen ? "active" : "");
  if (chosen) element.setAttribute("aria-current", "page");
  return element;
}
function card(article) {
  const entry = link(article.route || articleHash(article.id), "", "card");
  const heading = node("span", article.title);
  heading.append(node("small", article.kind || article.id.replace("mdkcosmetic:", "")));
  entry.append(icon(byId.get(article.items?.[0]) || article), heading);
  return entry;
}
function categoryCards() {
  const cards = node("div", null, "cards");
  for (const [key, label] of sections) {
    const available = articles.filter(article => article.section === key);
    if (!available.length) continue;
    const category = link("#section=" + key, "", "card");
    const title = node("span", label);
    title.append(node("small", t("articleCount", {count: number.format(available.length)})));
    category.append(icon(available.find(article => article.icon)), title);
    cards.append(category);
  }
  return cards;
}
function welcome() {
  const intro = node("section", null, "hero");
  intro.append(node("p", t("tagline"), "tagline"), node("h1", t("heroTitle")), node("p", t("heroIntro")));
  const offline = node("p", t("offlineIntro") + " ");
  offline.append(link("https://github.com/Guko-ru/MDK-Cosmetic/releases/download/v1.20.42-multiloader/MDK-Cosmetic-Wiki-1.20.42.zip", t("offlineLink")),
    document.createTextNode(". " + t("offlineSteps")));
  intro.append(offline, node("p", t("inGame")));
  const guides = node("div", null, "cards");
  for (const guide of data.guides) {
    const entry = link("#guide=" + guide.id, "", "card");
    const title = node("span", guide.title);
    title.append(node("small", withoutLinks(guide.intro)));
    entry.append(title);
    guides.append(entry);
  }
  content.replaceChildren(intro, node("h2", t("guides")), guides, node("h2", t("itemsBlocks")), categoryCards());
}
function catalog(title, matching, hint) {
  const count = node("p", t("resultCount", {count: number.format(matching.length)}), "counter");
  count.setAttribute("role", "status");
  const cards = node("div", null, "cards");
  cards.append(...matching.map(card));
  content.replaceChildren(node("h1", title), count, matching.length ? cards : node("p", hint || t("emptySection")));
}
function trail(...items) {
  const path = node("nav", null, "breadcrumbs");
  path.setAttribute("aria-label", t("breadcrumb"));
  path.append(link("#", t("home")));
  for (const item of items) {
    const divider = node("span", "·");
    divider.setAttribute("aria-hidden", "true");
    path.append(divider, item);
  }
  return path;
}
function guidePage(guide) {
  const page = node("article", null, "article");
  page.append(trail(node("span", guide.title)), node("h1", guide.title), prose(guide.intro, node("p", null, "lead")));
  if (guide.id === "helpers" || guide.id === "wheels") {
    window.MDK_HELPERS.render(page, data.helpers, guide.id, {itemLink, node, icon, itemIcon,
      appendRichText: (element, text) => prose(text, element)});
  }
  for (const [title, paragraphs] of guide.steps) {
    page.append(node("h2", title));
    const dataTable = guide.tables?.[title];
    if (dataTable) {
      const area = node("div", null, "guide-table-area");
      const table = node("table", null, "guide-table");
      const header = node("thead");
      const head = node("tr");
      for (const name of dataTable.headers) {
        const cell = node("th", name);
        cell.scope = "col";
        head.append(cell);
      }
      header.append(head);
      table.append(header);
      const body = node("tbody");
      for (const values of dataTable.rows) {
        const row = node("tr");
        for (const value of values) row.append(prose(value, node("td")));
        body.append(row);
      }
      table.append(body);
      area.append(table);
      page.append(area);
      continue;
    }
    for (const paragraph of paragraphs) page.append(prose(paragraph, node("p", null, "guide-paragraph")));
  }
  content.replaceChildren(page);
}
function parts(parent, options) {
  const codes = new Map();
  for (const choices of options) if (choices.length) {
    const id = choiceKey(choices);
    if (!codes.has(id)) codes.set(id, String.fromCharCode(65 + codes.size));
  }
  const label = node("div", null, "parts");
  const known = new Set();
  for (const choices of options) if (choices.length) {
    const id = choiceKey(choices);
    if (known.has(id)) continue;
    known.add(id);
    const pair = node("span");
    pair.append(node("kbd", codes.get(id)), document.createTextNode(" "));
    const addChoices = target => choices.forEach((choice, i) => {
      if (i) target.append(document.createTextNode(" / "));
      target.append(ingredientLink(choice));
    });
    if (choices.length > 4) {
      const more = node("details", null, "alternatives");
      const list = node("div");
      addChoices(list);
      more.append(node("summary", `${choices[0].tag || t("alternatives")} · ${number.format(choices.length)}`), list);
      pair.append(more);
    } else addChoices(pair);
    label.append(pair);
  }
  parent.append(label);
  return codes;
}
function grid(columns, slots, codes) {
  const output = node("div", null, "grid");
  output.style.setProperty("--cols", columns);
  for (const choices of slots) {
    if (!choices.length) {
      const empty = node("div", null, "empty");
      empty.setAttribute("aria-label", t("emptySlot"));
      output.append(empty);
      continue;
    }
    const first = choices[0];
    const ids = choiceKey(choices);
    const title = choices.map(choice => choice.name).join(" / ");
    const slot = link(articleHash(first.id));
    slot.title = title;
    slot.setAttribute("aria-label", title);
    slot.append(icon(first), node("span", codes.get(ids), "number"));
    output.append(slot);
  }
  return output;
}
function recipeCard(recipe, article) {
  const block = node("section", null, "recipe");
  block.append(node("h3", t("recipeAmount", {
    recipe: recipeTypes[recipe.kind] || recipe.kind, count: number.format(recipe.count)
  })));
  const layout = node("div", null, "craft-layout");
  const holder = node("div", null, "panels");
  const result = node("div", null, "recipe-result");
  const output = node("div", null, "result-slot");
  output.append(icon(article), node("span", number.format(recipe.count)));
  result.append(node("span", t("result"), "panel-label"), output, itemLink(article.id, article.title, false));
  layout.append(holder, result);
  block.append(layout);
  const codes = parts(block, recipe.slots);
  if (recipe.kind === "meteor") {
    ["leftPanel", "rearPanel", "rightPanel"].forEach((name, i) => {
      const panel = node("div");
      panel.append(node("span", t(name), "panel-label"), grid(3, recipe.slots.slice(i * 9, i * 9 + 9), codes));
      holder.append(panel);
    });
    if (recipe.swap) block.append(node("p", t("swapPanels")));
  } else if (recipe.kind.startsWith("crafting_")) {
    const slots = Array.from({length:9}, () => []);
    recipe.slots.forEach((choices, index) => { slots[Math.floor(index / recipe.columns) * 3 + index % recipe.columns] = choices; });
    holder.append(grid(3, slots, codes));
    if (recipe.kind === "crafting_shapeless") block.append(node("p", t("shapeless")));
  } else {
    holder.append(grid(recipe.columns, recipe.slots, codes));
    if (recipe.seconds) block.append(node("p", t("duration", {seconds: number.format(recipe.seconds)})));
  }
  return block;
}
function structureCard(structure) {
  return window.MDKStructures.render(structure, {
    iconFor: id => data.icons[id] ? "icons/" + data.icons[id] : "",
    nameFor: id => byId.get(id)?.title || id,
    itemHref: id => byId.has(id) ? articleHash(id) : "",
    textures: data.structureTextures,
    prose
  });
}
function structurePage(structure) {
  const page = node("article", null, "article");
  page.append(trail(link("#structures=1", t("structures")), node("span", structure.title)), node("h1", structure.title));
  if (structure.summary) page.append(prose(structure.summary, node("p", null, "lead")));
  page.append(structureCard(structure));
  if (structure.items.length) {
    page.append(node("h2", t("relatedBlocks")));
    appendList(page, structure.items.map(id => itemLink(id)));
  }
  content.replaceChildren(page);
}
function industryCard(article) {
  const liquid = data.industry.liquids.find(entry => entry.bucket === article.id || entry.source === article.id || entry.inputs?.includes(article.id));
  const blend = data.industry.blends.find(entry => entry.solid === article.id || entry.refinesTo === article.id || entry.id === liquid?.id);
  if (!liquid && !blend) return null;
  const block = node("section", null, "recipe");
  const matching = liquid || liquids.get(blend.id);
  const title = node("h3", matching.name);
  const color = node("span", null, "liquid-color");
  color.style.background = "#" + matching.color.toString(16).padStart(6, "0");
  title.prepend(color);
  block.append(title);
  const extractYield = t("extractYield", {amount: number.format(data.industry.extract)});
  if (matching.inputs?.length) {
    const text = node("p", t("compressor") + " ");
    matching.inputs.forEach((id, index) => {
      if (index > 0) text.append(document.createTextNode(", "));
      text.append(itemLink(id));
    });
    text.append(document.createTextNode(" · " + extractYield));
    block.append(text);
  } else if (matching.source) {
    const text = node("p");
    text.append(itemLink(matching.source), document.createTextNode(" · " + extractYield));
    block.append(text);
  }
  if (blend) {
    const mix = node("p");
    const first = liquids.get(blend.first), second = liquids.get(blend.second);
    const input = t("unitMb", {amount: number.format(data.industry.mixInput)});
    const output = t("outputMb", {amount: number.format(data.industry.mixOutput)});
    const hardenAmount = number.format(data.industry.harden);
    mix.append(itemLink(first.bucket, first.name), document.createTextNode(` ${input} + `),
      itemLink(second.bucket, second.name), document.createTextNode(` ${input} · ${output}`));
    const solid = node("p", t("hardening", {amount: hardenAmount}) + " · ");
    solid.append(itemLink(blend.solid));
    const bottle = node("p");
    if (blend.potionIcon) {
      const potion = icon({icon: blend.potionIcon});
      potion.classList.add("potion-preview");
      bottle.append(potion);
    }
    bottle.append(document.createTextNode(t("bottling", {amount: number.format(data.industry.bottle)}) + " "));
    bottle.append(itemLink("minecraft:glass_bottle", t("emptyBottle")), document.createTextNode(" · " + t("effect", {
      effect: blend.effect, level: number.format(blend.level), seconds: number.format(blend.seconds)
    })));
    block.append(mix, bottle, solid);
    if (blend.refinesTo) {
      const refined = node("p", t("resourceYield", {amount: hardenAmount}) + " · ");
      refined.append(itemLink(blend.refinesTo));
      block.append(refined);
    }
  }
  return block;
}
function articlePage(article) {
  const page = node("article", null, "article");
  page.append(trail(article.vanilla ? node("span", "Minecraft") : link("#section=" + article.section, sections.get(article.section)), node("span", article.title)));
  const head = node("header", null, "article-head");
  head.append(icon(article), node("h1", article.title));
  const facts = node("div", null, "metadata");
  facts.append(node("code", article.id), node("span", t(article.vanilla ? "vanillaIngredient" :
    article.block ? (article.item ? "block" : "structureBlock") : "item")));
  if (article.stack > 1) facts.append(node("span", t("stack", {count: number.format(article.stack)})));
  if (article.durability) facts.append(node("span", t("durability", {count: number.format(article.durability)})));
  page.append(head, facts);
  if (article.vanilla) page.append(link(article.href, t("minecraftWiki"), "wiki-out"));
  if (article.notes?.length) {
    page.append(node("h2", t("obtaining")));
    appendList(page, article.notes.filter(note => !note.warning).map(note => prose(note.text, node("span"))));
    for (const note of article.notes.filter(note => note.warning)) page.append(prose(note.text, node("p", null, "alert")));
  }
  if (article.recipes?.length) {
    const recipes = node("details", null, "recipe-spoiler");
    const list = node("div");
    list.append(...article.recipes.map(recipe => recipeCard(recipe, article)));
    recipes.append(node("summary", t("recipes", {count: number.format(article.recipes.length)})), list);
    page.append(recipes);
  }
  if (article.loot?.length) {
    page.append(node("h2", t("loot")));
    appendList(page, article.loot.map(value => prose(value, node("span"))));
  }
  const industry = industryCard(article);
  if (industry) page.append(node("h2", t("extractor")), industry);
  const attached = data.structures.filter(structure => structure.items.includes(article.id));
  if (attached.length) {
    page.append(node("h2", t("blueprints")));
    appendList(page, attached.map(structure => link("#structure=" + structure.id, structure.title, "topic-link")));
    if (attached.length === 1) page.append(structureCard(attached[0]));
  }
  const uses = recipeUsage.get(article.id);
  if (uses?.size) {
    const details = node("details");
    const list = node("div");
    appendList(list, Array.from(uses, id => itemLink(id)));
    details.append(node("summary", t("usedInRecipes", {count: number.format(uses.size)})), list);
    page.append(details);
  }
  content.replaceChildren(page);
}
function render() {
  const params = new URLSearchParams(location.hash.slice(1));
  const value = normalize(search.value);
  renderNav(params);
  if (value) {
    const matches = searchable.map(entry => ({entry, order: score(entry, value)})).filter(match => match.order)
      .sort((a, b) => b.order - a.order || collator.compare(a.entry.title, b.entry.title));
    catalog(t("searchResults"), matches.map(match => match.entry), t("noResults"));
  } else if (params.has("item")) {
    const article = byId.get(params.get("item"));
    if (article) articlePage(article);
    else content.replaceChildren(node("h1", t("notFound")), link("#all=1", t("allArticles")));
  } else if (params.has("guide")) {
    const guide = data.guides.find(entry => entry.id === params.get("guide"));
    if (guide) guidePage(guide); else welcome();
  } else if (params.has("structure")) {
    const structure = structures.get(params.get("structure"));
    if (structure) structurePage(structure); else welcome();
  } else if (params.has("structures")) {
    catalog(t("structures"), extraPages.filter(entry => entry.route.startsWith("#structure=")));
  } else if (sections.has(params.get("section"))) {
    catalog(sections.get(params.get("section")), articles.filter(article => article.section === params.get("section")));
  } else if (params.has("all")) catalog(t("allArticles"), articles);
  else welcome();
}
document.querySelector("#search-form").addEventListener("submit", event => event.preventDefault());
search.addEventListener("input", render);
document.addEventListener("click", event => {
  if (!search.value || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
  const anchor = event.target.closest("a[href^='#']");
  if (anchor && (anchor.hash === location.hash || anchor.getAttribute("href") === "#")) {
    search.value = "";
    render();
  }
});
document.addEventListener("keydown", event => {
  if (event.key === "/" && !event.altKey && !event.ctrlKey && !event.metaKey
      && !["INPUT", "TEXTAREA", "SELECT"].includes(document.activeElement.tagName)) {
    event.preventDefault();
    search.focus();
  }
});
window.addEventListener("hashchange", () => {
  if (location.hash === "#main") return;
  search.value = "";
  render();
  document.querySelector("#main").focus({preventScroll: true});
  window.scrollTo(0, 0);
});
render();
