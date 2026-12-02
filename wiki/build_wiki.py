"""Build a portable reference and a MediaWiki 0.11 export from the mod registry and data."""
from collections import defaultdict
from datetime import datetime, timezone
from hashlib import sha1
from pathlib import Path
import argparse
import gzip
import json
import re
import shutil
import xml.etree.ElementTree as ET
from zipfile import ZipFile, ZIP_DEFLATED
from helpers_wiki import helpers_data, helpers_guides
from structures_data import enrich_structures, install_structure_textures
from loot_and_habitats import field_guides
from wiki_guides import ALIASES, GUIDES, add_system_registers
from body_studio import body_studio_guides
from wiki_icons import install_icons
from wiki_systems import systems_guides

WIKI = Path(__file__).resolve().parent
PROJECT = WIKI.parent
RESOURCES = PROJECT / "src/main/resources"
ASSETS = RESOURCES / "assets/mdkcosmetic"
DATA = RESOURCES / "data/mdkcosmetic"
MOD = "mdkcosmetic:"
VERSION_META = "Minecraft 1.21.1 · NeoForge 21.1.256"

SECTIONS = [
    ("plants", "Цветы и семена"), ("wood", "Деревья и древесина"), ("industry", "Экстракция и фермы"),
    ("memory", "Хранилище и устройства"), ("airship", "Корабль и механизмы"), ("building", "Блоки таинств"),
    ("equipment", "Оружие, броня и рюкзаки"), ("loot", "Ресурсы и добыча"), ("other", "Служебные блоки и прочее"),
]
SECTION_BY_ITEM = {
    "collector_weapon_pedestal": "equipment",
    "collector_import_bus": "memory", "collector_export_bus": "memory", "collector_recycler": "memory",
    "collector_monitor": "memory", "collector_spawner": "memory", "collector_sacrificial_frame": "memory",
    "collector_casing": "memory", "collector_link": "memory", "essence_worktable": "memory",
    "collector_soul_storage": "memory", "collector_autocraft_spire": "memory", "collector_meteor_block": "memory",
    "collector_void_portal": "memory", "collector_void_return": "memory",
}
STRUCTURES = {
    "soul": ("Хранилище души 3×3×3", ("collector_soul_storage", "collector_link", "collector_casing")),
    "memory": ("Корпус памяти 5×5×5", ("collector_memory_core", "collector_memory_casing")),
    "void": ("Финальная метеоритная конструкция", ("collector_meteor_block", "collector_void_portal")),
    "farm": ("Агроферма 3×3×3", ("collector_crop_farm", "collector_farm_casing")),
    "forest": ("Лесная ферма 3×3×3", ("collector_tree_farm", "collector_farm_casing")),
    "extractor": ("Экстракторная колба 5×5×5", ("collector_extractor", "collector_extract_casing")),
    "tank": ("Бак из шести секций", ("collector_essence_tank", "collector_essence_tank_glass")),
    "plant_press": ("Пресс растений 3×3×3", ("collector_plant_press", "collector_plant_press_casing")),
    "wood_press": ("Пресс древесины 3×3×4", ("collector_wood_press", "collector_wood_press_casing")),
    "geology": ("Генератор пород 3×3×3", ("collector_geology_generator", "collector_geology_casing")),
    "ore_crusher": ("Переработчик руд 3×3×3", ("collector_ore_crusher", "collector_geology_casing")),
    "compressor": ("Рудный компрессор 3×3×3", ("collector_ore_compressor", "collector_geology_casing")),
}
INTERNAL = {
    "collector_essence_tank_glass": [
        "Создаётся над шестью секциями после сборки основания бака 2×3. Для камеры нужен свободный слой сверху.",
        "Стекло имеет коллизию. Нажмите ПКМ с пустым или наполненным ведром, чтобы забрать или вернуть 1 000 мБ.",
        "Ломая стекло, вы разбираете секцию бака. Жидкость остаётся в ведущей секции или выпадает в запечатанном сосуде при её демонтаже.",
    ],
    "collector_void_portal": [
        "Портальная поверхность создаётся финальной конструкцией хранилища с метеоритными панелями.",
        "У портала есть права доступа. Пересеките поверхность, чтобы попасть на связанный с ядром участок VOID.",
    ],
    "collector_void_return": [
        "Возвратный луч появляется на участке VOID при входе через портал ядра.",
        "Пройдите через луч, чтобы вернуться. Правила возрождения и возврата учитывают действующую привязку корабля.",
    ],
}
TAG_LABELS = {
    "minecraft:planks": "любые доски", "minecraft:logs": "любые брёвна или древесина",
    "minecraft:wooden_slabs": "любые деревянные плиты", "minecraft:wool": "шерсть любого цвета",
    "minecraft:logs_that_burn": "горючие брёвна или древесина", "minecraft:stone_crafting_materials": "каменный материал для крафта",
    "minecraft:stone_tool_materials": "каменный материал для инструментов",
}
def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def translations(minecraft_assets):
    lang = {}
    cache = PROJECT / "build/moddev/artifacts"
    extra = next(cache.glob("neoforge-21.1.256-client-extra-aka-minecraft-resources.jar"), None)
    if extra:
        with ZipFile(extra) as archive:
            lang.update(json.loads(archive.read("assets/minecraft/lang/en_us.json")))
    if minecraft_assets:
        index = read(minecraft_assets / "indexes/17.json")
        digest = index["objects"]["minecraft/lang/ru_ru.json"]["hash"]
        lang.update(read(minecraft_assets / "objects" / digest[:2] / digest))
    lang.update(read(ASSETS / "lang/en_us.json"))
    lang.update(read(ASSETS / "lang/ru_ru.json"))
    return lang


def tr(node, lang):
    if isinstance(node, str):
        return node
    if isinstance(node, list):
        return "".join(tr(value, lang) for value in node)
    if not isinstance(node, dict):
        return str(node).lower() if isinstance(node, bool) else str(node)
    if "translate" in node:
        key = node["translate"]
        content = lang.get(key, node.get("fallback", key))
        args = [tr(arg, lang) for arg in node.get("with", [])]
        cursor = iter(range(len(args)))
        def replace(match):
            if match[0] == "%%":
                return "%"
            index = int(match[1]) - 1 if match[1] else next(cursor, -1)
            return args[index] if 0 <= index < len(args) else match[0]
        content = re.sub(r"%%|%(?:(\d+)\$)?[sd]", replace, content)
    else:
        content = str(node.get("text", node.get("keybind", "")))
    return content + tr(node.get("extra", []), lang)


def key_for(id, lang):
    namespace, path = id.split(":", 1)
    return next((key for kind in ("item", "block") if (key := f"{kind}.{namespace}.{path}") in lang), None)


def name_for(id, lang):
    key = key_for(id, lang)
    return lang[key] if key else id


def ingredient(value, lang):
    if not value:
        return []
    if isinstance(value, list):
        return [option for part in value for option in ingredient(part, lang)]
    if isinstance(value, dict) and "tag" in value:
        tag = value["tag"]
        return [{"id": "#" + tag, "name": TAG_LABELS.get(tag, "#" + tag)}]
    id = value if isinstance(value, str) else value.get("item") or value.get("id")
    return [{"id": id, "name": name_for(id, lang)}] if id else []


def recipes(catalog, lang):
    products = defaultdict(list)
    for path in sorted((DATA / "recipe").rglob("*.json")):
        raw = read(path)
        product = raw.get("result", {})
        id = product if isinstance(product, str) else product.get("id") or product.get("item")
        if not id or not id.startswith(MOD):
            continue
        count = product.get("count", 1) if isinstance(product, dict) else 1
        kind = raw["type"].split(":")[-1]
        entry = {"id": path.relative_to(DATA / "recipe").with_suffix("").as_posix(), "kind": kind, "count": count}
        if kind == "crafting_shaped":
            pattern = raw["pattern"]
            entry["columns"] = len(pattern[0])
            entry["slots"] = [ingredient(raw["key"].get(letter), lang) for line in pattern for letter in line]
        elif kind == "crafting_shapeless":
            entry["columns"] = min(3, len(raw["ingredients"]))
            entry["slots"] = [ingredient(part, lang) for part in raw["ingredients"]]
        elif kind in ("smelting", "blasting", "campfire_cooking", "smoking", "stonecutting"):
            entry["columns"] = 1
            entry["slots"] = [ingredient(raw["ingredient"], lang)]
        elif kind == "smithing_transform":
            entry["columns"] = 3
            entry["slots"] = [ingredient(raw.get(part), lang) for part in ("template", "base", "addition")]
        else:
            continue
        if raw.get("cookingtime"):
            entry["seconds"] = raw["cookingtime"] / 20
        products[id].append(entry)
    for recipe in catalog["meteor"]:
        result = recipe["result"]
        slots = []
        for choices in recipe["slots"]:
            options = []
            for item in choices:
                name = tr(item["name"], lang)
                option = {"id": item["id"], "name": name}
                if item.get("potion"):
                    option["potion"] = item["potion"]
                    effects = [dict(effect, name=tr(effect["name"], lang)) for effect in item.get("potionEffects", [])]
                    option["potionEffects"] = effects
                    details = [f"{effect['name']} · ур. {effect['amplifier'] + 1} · {effect['ticks'] // 20} с" for effect in effects]
                    if details:
                        option["name"] += " (" + ", ".join(details) + ")"
                options.append(option)
            slots.append(options)
        products[result["id"]].append({"id": recipe["id"], "kind": "meteor", "count": result["count"],
                                         "swap": recipe["swapCenters"], "columns": 3,
                                         "slots": slots})
    return products


def group(path, species):
    if path in SECTION_BY_ITEM:
        return SECTION_BY_ITEM[path]
    if re.search(r"_mystery_", path):
        return "building"
    if path.startswith("collector_ship_"):
        return "airship"
    if path.startswith(("element_", "essence_bucket_", "collector_essence_", "collector_extract", "collector_farm_",
                        "collector_crop_farm", "collector_tree_farm", "collector_sealed_essence", "collector_geology_",
                        "collector_plant_press", "collector_wood_press", "collector_ore_compressor", "collector_ore_crusher")):
        return "industry"
    if path.startswith(("collector_memory_", "unstable_wayfinder_", "stable_wayfinder")):
        return "memory"
    if re.search(r"_(?:flower|seeds|crop)$", path) and any(path.startswith(s + "_") for s in species[0]):
        return "plants"
    if any(path.removeprefix("stripped_").startswith(s + "_") for s in species[1]):
        return "wood"
    if re.search(r"(helmet|chestplate|leggings|boots|_backpack|collector_sword|collector_pickaxe)", path):
        return "equipment"
    if (path.startswith("collector_ore_") or path.endswith("_spawn_egg")
            or path in {"collector_soul", "collector_memory", "power_essence", "charged_power_essence",
                        "power_concentrate", "purified_collector_coin", "greed_orb", "productivity_orb"}):
        return "loot"
    return "other"


def find_icon(id):
    namespace, path = id.split(":", 1)
    if namespace != "mdkcosmetic":
        return None
    seen = set()
    def model_io(location):
        key = location.removeprefix(MOD)
        if ":" in key or key in seen:
            return None
        seen.add(key)
        file = ASSETS / "models" / (key + ".json")
        return read(file) if file.exists() else None
    def texture(value, textures):
        for _ in range(10):
            if not value or not value.startswith("#"):
                break
            value = textures.get(value[1:])
        if not value or not value.startswith(MOD):
            return None
        relative = value.removeprefix(MOD) + ".png"
        return relative if (ASSETS / "textures" / relative).is_file() else None
    for location in ("item/" + path, "block/" + path):
        data = model_io(location)
        chain = {}
        while data:
            chain = data.get("textures", {}) | chain
            data = model_io(data.get("parent", "")) if data.get("parent") else None
        for key in ("layer0", "front", "side", "all", "texture", "particle", *chain):
            if icon := texture(chain.get(key), chain):
                return icon
    for prefix in ("item", "block"):
        relative = f"{prefix}/{path}.png"
        if (ASSETS / "textures" / relative).is_file():
            return relative
    return None


def classify_note(value, lang):
    translated = tr(value, lang)
    key = value.get("translate", "") if isinstance(value, dict) else ""
    lower = translated.lower()
    warning = (any(token in key for token in ("danger", "warning", "hazard", ".risk."))
               or lower.startswith(("опасно", "осторожно", "внимание")))
    return {"text": translated, "warning": warning}


def loot_tables(lang):
    reports = defaultdict(list)
    for path in (DATA / "loot_table").rglob("*.json"):
        relative = path.relative_to(DATA / "loot_table").with_suffix("").as_posix()
        kind, name = relative.split("/", 1)
        if kind not in ("chests", "entities"):
            continue
        label = {"shard_city_house": "Сундук дома Города осколков",
                 "nether_labyrinth_supply": "Складской сундук Пепельной цитадели",
                 "collector_book": "Дополнительная таблица находок книги «Коллекционер»",
                 "shard_guard_t1_bonus": "Дополнительная таблица находок брони Стража осколков"}.get(name)
        if not label:
            label = lang.get("entity.mdkcosmetic." + name, name.replace("_", " "))
        for pool in read(path).get("pools", []):
            options = pool.get("entries", [])
            for item in options:
                id = item.get("name", "")
                if item.get("type") != "minecraft:item" or not id.startswith(MOD):
                    continue
                conditions = pool.get("conditions", []) + item.get("conditions", [])
                info = label
                if pool.get("rolls", 1) == 1 and len(options) == 1 and all(
                        condition.get("condition") == "minecraft:random_chance" for condition in conditions):
                    chance = 1.0
                    for condition in conditions:
                        chance *= condition["chance"]
                    info += " · " + f"{chance * 100:g}".replace(".", ",") + "% на один бросок таблицы"
                if info not in reports[id]:
                    reports[id].append(info)
    return reports


def materialize(catalog, lang):
    recipe_lookup = recipes(catalog, lang)
    loot_lookup = loot_tables(lang)
    species_data = read(ASSETS / "botany_guide.json")
    # The registered block paths are stable and include non-obtainable crop and wall-sign states.
    flowers = [entry["id"] for entry in species_data if entry["kind"] == "flower"]
    woods = [entry["id"] for entry in species_data if entry["kind"] == "wood"]
    registry_ids = {entry["id"] for entry in catalog["entries"]}
    expected = {MOD + id + "_flower" for id in flowers} | {MOD + id + "_sapling" for id in woods}
    if not expected <= registry_ids:
        raise ValueError("Botany guide does not match registry")
    entries = []
    for entry in catalog["entries"]:
        id = entry["id"]
        path = id.removeprefix(MOD)
        lines = [classify_note(value, lang) for value in entry["lines"]]
        lines.extend({"text": value, "warning": False} for value in INTERNAL.get(path, []))
        article = {key: value for key, value in entry.items() if key not in ("lines", "name")}
        title = tr(entry["name"], lang)
        if title.startswith(("item.", "block.")):
            title = name_for(id, lang)
        article.update(title=title, section=group(path, (flowers, woods)), notes=lines,
                       recipes=recipe_lookup[id], loot=loot_lookup[id], icon=find_icon(id))
        entries.append(article)
    return entries


def json_for_web(catalog, lang, entries):
    structures = []
    for structure in catalog["structures"]:
        title, ids = STRUCTURES[structure["id"]]
        layers = defaultdict(list)
        for cell in structure["cells"]:
            stack = cell["stack"]
            layers[cell["y"]].append([cell["x"], cell["z"], stack["id"]])
        structures.append({"id": structure["id"], "title": title, "items": [MOD + id for id in ids],
                           "layers": [[i, layers[key]] for i, key in enumerate(sorted(layers), 1)]})
    raw = catalog["industry"]
    industry = {key: value for key, value in raw.items() if key not in ("liquids", "blends")}
    industry["liquids"] = [{**liquid, "name": tr(liquid["name"], lang),
                              "bucket": liquid["bucket"]["id"],
                              "source": liquid.get("source", {}).get("id"),
                              "inputs": [item["id"] for item in liquid.get("inputs", [])]} for liquid in raw["liquids"]]
    industry["blends"] = [{**blend, "solid": blend["solid"]["id"], "effect": tr(blend["effect"], lang),
                           "refinesTo": blend.get("refinesTo", {}).get("id")}
                           for blend in raw["blends"]]
    structures = enrich_structures(structures, catalog.get("worldStructures", []), lang)
    guides = GUIDES[:1] + helpers_guides() + body_studio_guides(PROJECT) + GUIDES[1:] + systems_guides(PROJECT, lang)
    fields = field_guides(PROJECT, lang)
    farming_index = next(i for i, guide in enumerate(guides) if guide["id"] == "automation")
    guides[farming_index:farming_index] = fields
    add_system_registers(PROJECT, lang, guides)
    return {"version": catalog["version"], "sections": SECTIONS, "guides": guides, "structures": structures,
            "entries": entries, "industry": industry, "platform": VERSION_META, "helpers": helpers_data(PROJECT, lang)}


REFERENCE = re.compile(r"\[\[([a-z_]+:[a-z0-9_/.-]+)\|([^\]]+)\]\]")


def index_references(data):
    """Keep links in generated prose in both outputs without changing the JEI text."""
    targets = {entry["id"]: entry["title"] for entry in data["entries"]}
    for structure in data["structures"]:
        targets["structure:" + structure["id"]] = structure["title"]
    names = {}
    for id, title in targets.items():
        for label in [title, *ALIASES.get(id, [])]:
            if len(label) >= 5:
                names.setdefault(label.lower().replace("ё", "е"), id)
    for id, entry in data["vanilla"].items():
        label = entry["title"].lower().replace("ё", "е")
        if len(label) >= 5:
            names.setdefault(label, id)
    choices = sorted(names, key=len, reverse=True)
    aliases = re.compile(r"(?<![\w:-])(?:" + "|".join(re.escape(s).replace("е", "[её]") for s in choices)
                         + r")(?![\w-])", re.IGNORECASE)

    def add_links(value, current):
        def match(found):
            label = found[0]
            id = names[label.lower().replace("ё", "е")]
            return f"[[{id}|{label}]]" if id != current else label
        parts = re.split(r"(\[\[[^\]]*\]\]|\{[^}]+\})", value)
        return "".join(part if i % 2 else aliases.sub(match, part) for i, part in enumerate(parts))

    for entry in data["entries"]:
        entry["aliases"] = ALIASES.get(entry["id"], [])
        for note in entry["notes"]:
            note["text"] = add_links(note["text"], entry["id"])
        entry["loot"] = [add_links(line, entry["id"]) for line in entry["loot"]]
    for guide in data["guides"]:
        guide["intro"] = add_links(guide["intro"], "guide:" + guide["id"])
        guide["steps"] = [[title, [add_links(line, "guide:" + guide["id"]) for line in paragraphs]]
                          for title, paragraphs in guide["steps"]]
        for table in guide.get("tables", {}).values():
            table["rows"] = [[add_links(cell, "guide:" + guide["id"]) for cell in row] for row in table["rows"]]
    for structure in data["structures"]:
        if structure.get("summary"):
            structure["summary"] = add_links(structure["summary"], "structure:" + structure["id"])
    for tree in data["helpers"]["trees"]:
        for skill in tree["nodes"]:
            skill["description"] = add_links(skill["description"], "")
    for wheel in ("wheel", "sword"):
        for skill in data["helpers"][wheel]:
            if skill.get("description"):
                skill["description"] = add_links(skill["description"], "")


def verify_references(data):
    valid = {entry["id"] for entry in data["entries"]} | set(data["vanilla"])
    valid.update("guide:" + guide["id"] for guide in data["guides"])
    valid.update("structure:" + structure["id"] for structure in data["structures"])
    targets = set(REFERENCE.findall(json.dumps(data, ensure_ascii=False)))
    missing = sorted({id for id, _ in targets} - valid)
    if missing:
        raise ValueError("Unresolved wiki links: " + ", ".join(missing))


def mediawiki(data, output):
    ns = "http://www.mediawiki.org/xml/export-0.11/"
    ET.register_namespace("", ns)
    root = ET.Element(f"{{{ns}}}mediawiki", {"version": "0.11", "{http://www.w3.org/XML/1998/namespace}lang": "ru"})
    siteinfo = ET.SubElement(root, "siteinfo")
    for tag, value in (("sitename", "MDK Cosmetic"), ("dbname", "mdkcosmetic"), ("base", "https://example.invalid/wiki/MDK_Cosmetic"),
                       ("generator", "MDK Cosmetic Wiki Export"), ("case", "first-letter")):
        ET.SubElement(siteinfo, tag).text = value
    namespaces = ET.SubElement(siteinfo, "namespaces")
    ET.SubElement(namespaces, "namespace", {"key": "0", "case": "first-letter"})
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    prefix = "MDK Cosmetic/"
    titles = {entry["id"]: prefix + entry["id"].removeprefix(MOD) for entry in data["entries"]}
    labels = {entry["id"]: entry["title"] for entry in data["entries"]}
    industry = data["industry"]
    liquids = {liquid["id"]: liquid for liquid in industry["liquids"]}
    liquid_entries = {
        item: liquid for liquid in liquids.values() for item in (liquid["bucket"], liquid["source"]) if item
    }
    blends = {blend["id"]: blend for blend in industry["blends"]}
    blend_entries = {blend["solid"]: blend for blend in industry["blends"]}
    next_id = 0
    def link(id, label=None):
        label = label or labels.get(id, id)
        if id in titles:
            return f"[[{titles[id]}|{label}]]"
        if id in data["vanilla"]:
            return f"[{data['vanilla'][id]['href']} {label}]"
        return label
    def prose(value):
        return REFERENCE.sub(lambda m: link(m[1], m[2]), value)
    def page(title, content):
        nonlocal next_id
        next_id += 1
        number = str(next_id)
        row = ET.SubElement(root, "page")
        ET.SubElement(row, "title").text = title
        ET.SubElement(row, "ns").text = "0"
        ET.SubElement(row, "id").text = number
        revision = ET.SubElement(row, "revision")
        ET.SubElement(revision, "id").text = number
        ET.SubElement(revision, "timestamp").text = now
        author = ET.SubElement(revision, "contributor")
        ET.SubElement(author, "username").text = "MDK Cosmetic"
        ET.SubElement(revision, "origin").text = number
        ET.SubElement(revision, "model").text = "wikitext"
        ET.SubElement(revision, "format").text = "text/x-wiki"
        encoded = content.encode("utf-8")
        digest = int.from_bytes(sha1(encoded).digest(), "big")
        base36 = ""
        while digest:
            digest, digit = divmod(digest, 36)
            base36 = "0123456789abcdefghijklmnopqrstuvwxyz"[digit] + base36
        checksum = base36.zfill(31)
        ET.SubElement(revision, "text", {"{http://www.w3.org/XML/1998/namespace}space": "preserve",
                                        "bytes": str(len(encoded)), "sha1": checksum}).text = content
        ET.SubElement(revision, "sha1").text = checksum
    for guide in data["guides"]:
        titles["guide:" + guide["id"]] = prefix + "Руководства/" + guide["title"]
    for structure in data["structures"]:
        titles["structure:" + structure["id"]] = prefix + "Схемы/" + structure["id"]
    catalog = ["= MDK Cosmetic =", "", f"Версия {data['version']} · {VERSION_META}", "", "== Руководства =="]
    catalog.extend(f"* [[{prefix}Руководства/{guide['title']}|{guide['title']}]]" for guide in data["guides"])
    catalog.append("")
    for section, label in SECTIONS:
        catalog.extend([f"== {label} ==", ""])
        catalog.extend("* " + link(entry["id"], entry["title"]) for entry in data["entries"] if entry["section"] == section)
        catalog.append("")
    page("MDK Cosmetic", "\n".join(catalog))
    for guide in data["guides"]:
        lines = [f"= {guide['title']} =", "", prose(guide["intro"])]
        for title, paragraphs in guide["steps"]:
            lines.extend(["", f"== {title} =="])
            table = guide.get("tables", {}).get(title)
            if table:
                lines.append('{| class="wikitable"')
                lines.extend("! " + header for header in table["headers"])
                for row in table["rows"]:
                    lines.append("|-")
                    lines.extend("| " + prose(value) for value in row)
                lines.append("|}")
            else:
                lines.extend(prose(paragraph) + "\n" for paragraph in paragraphs)
        if guide["id"] == "helpers":
            for tree in data["helpers"]["trees"]:
                for skill in tree["nodes"]:
                    lines.append("* '''" + skill["name"] + "''' · " + skill["description"])
        page(prefix + "Руководства/" + guide["title"], "\n".join(lines + ["", "[[MDK Cosmetic|Справочник мода]]"]))
    for entry in data["entries"]:
        lines = [f"= {entry['title']} =", f"'''ID''' <code>{entry['id']}</code>", "", "== Получение и применение =="]
        lines.extend("* " + ("'''Внимание''' · " if note["warning"] else "") + prose(note["text"]) for note in entry["notes"])
        if entry["recipes"]:
            lines += ["", "== Рецепты =="]
        for recipe in entry["recipes"]:
            ingredients = [" / ".join(link(choice["id"], choice["name"]) for choice in options) or "—"
                           for options in recipe["slots"]]
            width = recipe["columns"]
            names = {"meteor": "Метеоритный крафт", "crafting_shaped": "Верстак", "crafting_shapeless": "Верстак",
                     "smelting": "Печь", "blasting": "Плавильная печь", "stonecutting": "Камнерез"}
            lines += [f"=== {names.get(recipe['kind'], recipe['kind'])} · {recipe['count']} шт. ==="]
            for index in range(0, len(ingredients), width):
                lines.append("* " + " | ".join(ingredients[index:index+width]))
        if entry["loot"]:
            lines += ["", "== Таблицы добычи =="] + ["* " + prose(text) for text in entry["loot"]]
        liquid = liquid_entries.get(entry["id"])
        blend = blend_entries.get(entry["id"]) or (liquid and blends.get(liquid["id"]))
        if liquid or blend:
            liquid = liquid or liquids[blend["id"]]
            lines += ["", "== Экстракторная установка ==", f"'''{liquid['name']}'''"]
            if liquid["inputs"]:
                variants = ", ".join(link(source) for source in liquid["inputs"])
                lines.append(f"* Компрессор · {variants} · {industry['extract']} мБ за предмет.")
            elif liquid["source"]:
                lines.append(f"* Экстракция · {link(liquid['source'])} даёт {industry['extract']} мБ.")
            if blend:
                first, second = liquids[blend["first"]], liquids[blend["second"]]
                lines.extend([
                    f"* Смешивание · {link(first['bucket'], first['name'])} + {link(second['bucket'], second['name'])}. "
                    f"По {industry['mixInput']} мБ каждого компонента, выход {industry['mixOutput']} мБ.",
                    f"* Розлив · {industry['bottle']} мБ и пустая бутылочка. "
                    f"{blend['effect']}, уровень {blend['level']}, {blend['seconds']} с.",
                    f"* Отверждение · {industry['harden']} мБ для получения предмета {link(blend['solid'])}.",
                ])
                if resource := blend.get("refinesTo"):
                    lines.append(f"* Ресурсы · {industry['harden']} мБ для {link(resource)}.")
        for structure in data["structures"]:
            if entry["id"] in structure["items"]:
                lines += ["", "== Конструкция ==", f"[[{prefix}Схемы/{structure['id']}|{structure['title']}]]"]
        page(titles[entry["id"]], "\n".join(lines + ["", "[[MDK Cosmetic|Справочник мода]]"]))
    for structure in data["structures"]:
        lines = [f"= {structure['title']} =", "", prose(structure.get("summary", ""))]
        if structure["layers"]:
            lines.append("Координаты X, Z даны относительно центра схемы.")
        for level, cells in structure["layers"]:
            lines += [f"== Слой {level} =="] + [f"* {x}, {z} · {link(id, id)}" for x, z, id in cells]
        page(prefix + "Схемы/" + structure["id"], "\n".join(lines))
    tree = ET.ElementTree(root)
    ET.indent(tree)
    tree.write(output, encoding="utf-8", xml_declaration=True)
    expected_pages = len(data["entries"]) + len(data["structures"]) + len(data["guides"]) + 1
    assert len(ET.parse(output).getroot().findall(f"{{{ns}}}page")) == expected_pages


def build(args):
    catalog = read(args.catalog)
    lang = translations(args.minecraft_assets)
    entries = materialize(catalog, lang)
    uncovered = [entry["id"] for entry in entries if not entry["notes"] and not entry["recipes"] and not entry["loot"]]
    if uncovered:
        raise ValueError("Missing provenance for " + ", ".join(uncovered))
    if len({entry["id"] for entry in entries}) != len(entries):
        raise ValueError("Duplicate article IDs")
    data = json_for_web(catalog, lang, entries)
    out = args.output
    out.mkdir(parents=True, exist_ok=True)
    for name in ("index.html", "wiki.css", "wiki.js", "helpers.css", "helpers.js", "structures.css", "structures.js"):
        shutil.copy2(WIKI / name, out / name)
    mentioned = {id for id, _ in REFERENCE.findall(json.dumps(data, ensure_ascii=False)) if id.startswith("minecraft:")}
    ids = set(data["helpers"]["itemIds"]) | mentioned
    icons = install_icons(data, out, args.rendered_icons, args.vanilla_jar, lang, ids)
    for name in data["helpers"]["spriteFiles"]:
        dest = out / "icons" / "gui" / "helpers" / name
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(ASSETS / "textures" / "gui" / "helpers" / name, dest)
    install_structure_textures(out, data)
    index_references(data)
    verify_references(data)
    (out / "catalog.js").write_text("window.MDK_WIKI = " + json.dumps(data, ensure_ascii=False, separators=(",", ":")) + ";\n",
                                    encoding="utf-8")
    if args.game_catalog:
        args.game_catalog.parent.mkdir(parents=True, exist_ok=True)
        payload = {key: value for key, value in data.items() if key not in ("icons", "structureTextures")}
        args.game_catalog.write_bytes(gzip.compress(json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8"),
                                                    compresslevel=9, mtime=0))
    mediawiki(data, out / "MediaWiki.xml")
    with ZipFile(out.parent / (out.name + ".zip"), "w", ZIP_DEFLATED) as archive:
        for path in sorted(out.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(out).as_posix())
    print(f"Wiki {catalog['version']}: {len(entries)} entries, {sum(e['item'] for e in entries)} items, "
          f"{sum(e['block'] for e in entries)} blocks, {sum(len(e['recipes']) for e in entries)} recipes, {len(icons)} icons")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", type=Path, default=PROJECT / "build/wiki/catalog.json")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--minecraft-assets", type=Path, help="Optional game asset cache for vanilla Russian names")
    parser.add_argument("--game-catalog", type=Path, help="Pack a shared data snapshot for the native Minecraft guide")
    parser.add_argument("--rendered-icons", type=Path, default=PROJECT / "build/wiki/icons")
    parser.add_argument("--vanilla-jar", type=Path,
                        default=PROJECT / "build/moddev/artifacts/neoforge-21.1.256-client-extra-aka-minecraft-resources.jar")
    build(parser.parse_args())
