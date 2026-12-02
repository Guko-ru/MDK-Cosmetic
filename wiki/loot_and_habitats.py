"""Drop odds and natural habitats for the shared player guide."""

import json

from wiki_guides import guide


def field_guides(project, lang):
    assets = project / "src/main/resources/assets/mdkcosmetic"

    def title(id):
        key = id.replace(":", ".", 1)
        return lang.get("item." + key, lang.get("block." + key, id.split(":", 1)[-1].replace("_", " ")))

    def link(id, prefix="mdkcosmetic", label=None):
        entry = f"{prefix}:{id}"
        return f"[[{entry}|{label or title(entry)}]]"

    def entity(id, fallback):
        return lang.get("entity.mdkcosmetic." + id, fallback)

    def chance(probability):
        return f"{probability * 100:.3g}%".replace(".", ",")

    rows = {"Цветы и семена": [], "Деревья и саженцы": []}
    habitat_notes = {
        "edelweiss": "С Y=125",
        "marsh_marigold": "Берега",
        "cardinal_flower": "Берега рек и болот",
        "ghost_orchid": "Под кронами",
        "water_lotus": "Поверхность воды",
        "baobab": "В саванне встречаются крупные деревья",
        "redwood": "Высокие группы деревьев",
    }
    for family in json.loads((assets / "botany_guide.json").read_text(encoding="utf-8")):
        id = family["id"]
        flower = family["kind"] == "flower"
        table = "Цветы и семена" if flower else "Деревья и саженцы"
        biomes = ", ".join(lang.get("biome." + key.replace(":", ".", 1), key) for key in family["biomes"])
        if id in habitat_notes:
            biomes += ". " + habitat_notes[id]
        rarity = f"1 из {family['rarity']} · {family['attempts']} {'попытка' if family['attempts'] == 1 else 'попытки'}"
        if id == "fire_lily":
            biomes = "Бастион в Нижнем мире. " + biomes
            rarity = "Проверка чанков бастиона"
        odds = " / ".join(map(chance, family["seed_chances"]))
        source = link(id + ("_seeds" if flower else "_sapling"))
        rows[table].append([link(id + ("_flower" if flower else "_log")), biomes, rarity, source + " · " + odds])
    grasses = project / "src/main/resources/data/mdkcosmetic/tags/block"
    plants = []
    for name in ("seed_grasses", "nether_seed_plants"):
        ids = json.loads((grasses / f"{name}.json").read_text(encoding="utf-8"))["values"]
        plants.append(", ".join(link(id.split(":", 1)[1], "minecraft") for id in ids))
    habitats = guide("botany_habitats", "Где искать цветы и деревья",
                     "В таблицах перечислены биомы и условия генерации. «1 из N» означает шанс пройти проверку редкости для чанка подходящего биома. Для появления растения ещё нужны подходящая поверхность и свободное место.",
                     ("Дополнительные семена",
                      f"В обычном мире источники диких семян — {plants[0]}. Шанс 1% на случайное семя из 19 местных видов.",
                      f"В Нижнем мире источники — {plants[1]}. Шанс 1% на {link('fire_lily_seeds')}. Добывайте в выживании без ножниц.",
                      "Для цветов проценты указаны для дикого цветка и зрелой культуры. Для саженцев указаны проценты по листве без «Удачи», затем с «Удачей» I, II и III."),
                     *[(name,) for name in rows])
    habitats["tables"] = {
        name: {"headers": ("Вид", "Биомы и условия", "Генерация", "Семена или саженец"), "rows": values}
        for name, values in rows.items()
    }

    shard = link("power_essence")
    rune = [link(f"rune_t{i}") for i in range(1, 5)]
    t2_armor = ", ".join(link("collector_" + p) for p in ("helmet", "chestplate", "leggings", "boots"))
    unique = [
        [entity("shard_sentinel", "Страж осколка"), "В действующем Городе осколков", rune[0], "0,01% · 1 шт."],
        [entity("shard_colossus", "Осколочный колосс"), "Победа над боссом Города осколков", rune[0], "100% · 5 шт."],
        [entity("ash_patrol", "Пепельный патруль"), "Патруль [[structure:nether_labyrinth|Адского лабиринта]]", rune[1], "0,01% · 1 шт."],
        [entity("ash_sentry", "Пепельный страж"), "Гарнизон [[structure:nether_labyrinth|Адского лабиринта]]", rune[1], "0,01% · 1 шт."],
        [entity("ash_colossus", "Пепельный колосс"), "Победа над боссом [[structure:nether_labyrinth|Адского лабиринта]]", rune[1], "100% · 5 шт."],
        [entity("ash_colossus", "Пепельный колосс"), "Победа зачтена игроку", link("charged_power_essence") + " и " + link("collector_pickaxe"), "100% · 1 монета. 2% · 1 мультитул."],
        [entity("archon_citizen", "Житель Края"), "Рабочий, страж или торговец [[structure:archon_city|Города Края]]", rune[2], "0,01% · 1 шт."],
        [entity("rift_archon", "Архонт Разлома"), "Победа над правителем [[structure:archon_city|Города Края]]", rune[2], "100% · 5 шт."],
        [entity("rift_archon", "Архонт Разлома"), "Победа зачтена игроку", link("purified_collector_coin"), "100% · 1 шт."],
        [entity("collector_soul_entity", "Душа коллекционера"), "Древний город", link("collector_soul"), "100% · 1 шт."],
        [entity("collector_heart", "Память коллекционера"), "Оригинал в подводном монументе", link("collector_memory"), "100% · 1 шт. с оригинала."],
        [entity("uno", "Уно"), "Последняя смерть Сердца коллекционера в Крае", link("collector_backpack_link_key"), "100% · 1 шт."],
        ["Душа, Память и Уно", "Дополнительный бросок за победу", t2_armor, "5% на одну из четырёх деталей. У каждой детали 1,25%."],
        [entity("void_trader", "Странник VOID"), "Ассортимент торговца", rune[3], "См. [[structure:void_island|остров торговца]]."],
        ["Противники Арены Предела", "Награда зарегистрированному игроку", rune[3] + " или " + shard, "За выигранный режим. [[guide:void_arena|Виды поединков и награды]]."],
    ]
    enchantment_rows = [
        ["Дракон Края, Иссушитель", "100%", "4"],
        ["Древний страж, разоритель, вызыватель, поборник, брутальный пиглин", "65%", "1"],
        ["Остальные монстры", "35%", "1"],
        ["Прочие живые существа", "10%", "1"],
    ]
    drops = guide("mob_loot", "Добыча с существ",
                  "Здесь собраны отдельные награды существ мода и шансы зачарования «Коллекционер». Для дополнительных наград боссов и рун учитывайте условие в строке существа.",
                  ("Условия получения",
                   f"Чтобы получить {shard} с помощью зачарования, добейте существо подходящим оружием с «Коллекционером». Подходит и брошенный зачарованный [[minecraft:trident|трезубец]]. Активная аура жадности удваивает число таких осколков.",
                   "У местных стражей и боссов, которые дают руны, броски на обычные осколки заменены правилами структуры. Для обычного случайного дропа учитывается правило мира doMobLoot."),
                  ("Особые награды",), ("Осколки от зачарования",))
    drops["tables"] = {
        "Особые награды": {"headers": ("Существо", "Условие", "Добыча", "Шанс и количество"), "rows": unique},
        "Осколки от зачарования": {"headers": ("Существо", "Шанс", "Осколков при успехе"), "rows": enchantment_rows},
    }
    return [drops, habitats]
