"""Attach game-rendered inventory images and expand recipe ingredient tags."""

from collections import defaultdict
from pathlib import Path
from urllib.parse import quote
from zipfile import ZipFile
import json
import shutil


MOD_DATA = Path(__file__).resolve().parent.parent / "src/main/resources/data"
BLOCK_PICK_ITEMS = {
    # The glass is rendered by the assembled tank. In-game Pick Block returns its section item.
    "mdkcosmetic:collector_essence_tank_glass": "mdkcosmetic:collector_essence_tank",
}


def _tags(archive):
    declarations = defaultdict(list)

    def add_tag(path, value):
        _, namespace, _, _, tag = path.split("/", 4)
        id = f"{namespace}:{tag.removesuffix('.json')}"
        if value.get("replace"):
            declarations[id].clear()
        declarations[id].extend(value.get("values", []))

    for path in archive.namelist():
        if path.startswith("data/") and "/tags/item/" in path and path.endswith(".json"):
            add_tag(path, json.loads(archive.read(path)))
    for file in sorted(MOD_DATA.glob("*/tags/item/**/*.json")):
        add_tag("data/" + file.relative_to(MOD_DATA).as_posix(), json.loads(file.read_text(encoding="utf-8-sig")))
    return declarations


def _expand_tag(id, declarations, active=frozenset()):
    if id in active:
        raise ValueError(f"Cycle in item tag {id}")
    for raw in declarations.get(id, []):
        value = raw["id"] if isinstance(raw, dict) else raw
        if value.startswith("#"):
            yield from _expand_tag(value[1:], declarations, active | {id})
        elif not isinstance(raw, dict) or raw.get("required", True) or value.split(":", 1)[0] in {"minecraft", "mdkcosmetic"}:
            yield value


def _translation(id, dictionary):
    namespace, path = id.split(":", 1)
    for prefix in ("item", "block"):
        if value := dictionary.get(f"{prefix}.{namespace}.{path}"):
            return value
    return path.replace("_", " ")


def install_icons(data, output, rendered_icons, vanilla_jar, lang, extra_ids=()):
    """Populate article/recipe icons plus the local metadata for vanilla links."""
    if not rendered_icons.is_dir():
        raise FileNotFoundError(f"Missing {rendered_icons}. Run Gradle runWikiIcons on NeoForge 21.1.256.")
    if not vanilla_jar.is_file():
        raise FileNotFoundError(f"Missing Minecraft resources archive {vanilla_jar}")
    with ZipFile(vanilla_jar) as archive:
        declarations = _tags(archive)
        english = json.loads(archive.read("assets/minecraft/lang/en_us.json"))

    article_by_id = {article["id"]: article for article in data["entries"]}
    required = set(article_by_id) | set(extra_ids)
    for liquid in data["industry"]["liquids"]:
        required.update(liquid["inputs"])
    required.update(blend["refinesTo"] for blend in data["industry"]["blends"] if blend["refinesTo"])
    for structure in data["structures"]:
        for _, cells in structure.get("layers", []):
            required.update(id for _, _, id in cells)
        required.update(cell[6] for cell in structure.get("boxes", []))
    for article in data["entries"]:
        for recipe in article["recipes"]:
            for choices in recipe["slots"]:
                expanded = []
                for option in choices:
                    id = option["id"]
                    if not id.startswith("#"):
                        expanded.append(option)
                        continue
                    members = list(dict.fromkeys(_expand_tag(id[1:], declarations)))
                    if not members:
                        raise ValueError(f"Recipe {recipe['id']} uses unresolved tag {id}")
                    expanded.extend({"id": member, "name": _translation(member, lang), "tag": option["name"]}
                                    for member in members)
                choices[:] = list({(option["id"], option.get("potion"), option["name"]): option for option in expanded}.values())
                required.update(option["id"] for option in choices)

    required.discard("minecraft:air")
    paths = {id: BLOCK_PICK_ITEMS.get(id, id).replace(":", "/", 1) + ".png" for id in sorted(required)}
    assets = set(paths.values())

    vanilla = {}
    for id, relative in paths.items():
        if id in article_by_id:
            article_by_id[id]["icon"] = relative
        elif id.startswith("minecraft:"):
            title = _translation(id, lang)
            query = quote(_translation(id, english).replace(" ", "_"), safe="")
            vanilla[id] = {"title": title, "icon": relative, "href": "https://minecraft.wiki/w/" + query}

    for article in data["entries"]:
        for recipe in article["recipes"]:
            for choices in recipe["slots"]:
                for option in choices:
                    id = option["id"]
                    potion = option.get("potion")
                    option["icon"] = "minecraft/potion/" + potion.replace(":", "/", 1) + ".png" if potion else paths[id]
                    assets.add(option["icon"])
                    if id in vanilla:
                        option["href"] = vanilla[id]["href"]
    for blend in data["industry"]["blends"]:
        blend["potionIcon"] = "mdkcosmetic/potion/" + blend["id"] + ".png"
        assets.add(blend["potionIcon"])
    unrendered = sorted(path for path in assets if not (rendered_icons / path).is_file())
    if unrendered:
        raise ValueError(f"{len(unrendered)} Minecraft icons are missing: {', '.join(unrendered)}")
    for relative in sorted(assets):
        destination = output / "icons" / relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(rendered_icons / relative, destination)
    data["icons"] = paths
    data["vanilla"] = vanilla
    return assets
