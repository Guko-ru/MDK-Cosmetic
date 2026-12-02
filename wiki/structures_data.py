"""Assembly blueprints and local Minecraft model textures for the structure viewer."""
from collections import Counter
import json
from pathlib import Path
import re
from zipfile import ZipFile


MOD = "mdkcosmetic:"
PROJECT = Path(__file__).resolve().parents[1]
RESOURCES = PROJECT / "src/main/resources"
ASSETS = RESOURCES / "assets"
DATA = RESOURCES / "data/mdkcosmetic"

DESCRIPTIONS = {
    "soul": ("В центре куба 3×3×3 поставьте [[mdkcosmetic:collector_soul_storage|хранилище души]]. "
             "На середине передней грани поставьте [[mdkcosmetic:collector_link|связного]], повернув лицевую сторону наружу. "
             "Заполните оставшиеся 25 мест [[mdkcosmetic:collector_casing|корпусами коллекционера]]."),
    "memory": ("Сохраните готовое [[structure:soul|хранилище души 3×3×3]]. "
               "Поставьте [[mdkcosmetic:collector_memory_core|ядро памяти]] двумя блоками ниже центра души. "
               "Окружите его [[mdkcosmetic:collector_memory_casing|корпусами памяти]] по схеме. "
               "На верхнем ярусе требуется только обод, между полом и ободом — четыре угловые стойки."),
    "void": ("На готовой [[structure:memory|памяти]] заполните три боковые стенки [[mdkcosmetic:collector_meteor_block|метеоритными блоками]] "
             "между стойками. Для трёх панелей нужно 27 блоков. Их можно изготовить на обычном "
             "[[minecraft:crafting_table|верстаке]] из [[minecraft:obsidian|обсидиана]] и отвердевших эссенций. "
             "Вход со стороны [[mdkcosmetic:collector_link|связного]] оставьте свободным. "
             "В пустом квадрате наверху автоматически откроется [[mdkcosmetic:collector_void_portal|портал VOID]]."),
    "farm": ("Изготовьте детали на [[minecraft:crafting_table|обычном верстаке]]. Поставьте [[mdkcosmetic:collector_crop_farm|контроллер растениеводческой фермы]] и добавьте "
             "[[mdkcosmetic:collector_farm_casing|фермерские корпуса]] по слоям. "
             "Оставьте центральную клетку пустой. Когда видны грядки под фитолампами, сборка готова. Откройте панель или раму правой кнопкой мыши. Поле размечается от контроллера. Подробности настройки приведены в [[guide:automation|руководстве по фермам]]."),
    "forest": ("Изготовьте детали на [[minecraft:crafting_table|обычном верстаке]]. Поставьте [[mdkcosmetic:collector_tree_farm|контроллер лесной фермы]] и разместите "
               "[[mdkcosmetic:collector_farm_casing|фермерские корпуса]] по слоям. "
               "Оставьте центральную клетку пустой. На собранном питомнике видны саженцы и верхний подающий вал. ПКМ по раме открывает настройки. Радиус работы относится к посадкам вокруг машины. Оставьте деревьям достаточно высоты."),
    "extractor": ("Соберите пустую внутри колбу 5×5×5. [[mdkcosmetic:collector_extractor|Ядро экстрактора]] "
                  "стоит в центре верхнего слоя. В центре пола поставьте обычный корпус. Ранее собранные колбы с нижним ядром также работают. Остальную оболочку соберите из 97 [[mdkcosmetic:collector_extract_casing|корпусов экстрактора]]. "
                  "Подключите [[structure:tank|баки]] [[mdkcosmetic:collector_essence_pipe|трубами]]."),
    "tank": ("На одном уровне уложите шесть [[mdkcosmetic:collector_essence_tank|секций бака]] прямоугольником 2×3. "
             "Оставьте весь слой сверху свободным. [[mdkcosmetic:collector_essence_tank_glass|Стеклянная камера]] "
             "появится автоматически после сборки. Сквозь неё видна поверхность жидкости. Поднесите полное [[minecraft:bucket|ведро]] к основанию, чтобы перелить 1 000 мБ в бак, или пустое, чтобы набрать жидкость обратно."),
    "plant_press": ("В середину переднего края нижнего слоя поставьте [[mdkcosmetic:collector_plant_press|контроллер пресса растений]]. "
                    "Расположите 25 [[mdkcosmetic:collector_plant_press_casing|растительных корпусов]] по слоям. "
                    "Оставьте центр пустым, подведите [[mdkcosmetic:collector_essence_pipe|трубу]] к общей сети баков."),
    "wood_press": ("Поставьте [[mdkcosmetic:collector_wood_press|контроллер пресса древесины]] в середину переднего края основания. "
                   "Соберите оболочку длиной четыре блока из [[mdkcosmetic:collector_wood_press_casing|древесных корпусов]], "
                   "две внутренние клетки оставьте пустыми. Выведите [[mdkcosmetic:collector_essence_pipe|трубу]] к баку."),
    "geology": ("В центр передней грани поставьте [[mdkcosmetic:collector_geology_generator|контроллер генератора пород]]. "
                "Заполните внешние клетки 25 [[mdkcosmetic:collector_geology_casing|геологическими корпусами]], центральную оставьте пустой. "
                "Чтобы автоматически отправлять готовую породу и находки на склад, соедините генератор трубами с привязанным к памяти смесителем. Включите доставку в интерфейсе генератора. Кнопка уровня ускоряет цикл с 6 до 0,75 секунды на уровне 10. Для прямой передачи минералов поставьте конструкцию вплотную к [[structure:compressor|рудному компрессору]]."),
    "ore_crusher": ("Поставьте [[mdkcosmetic:collector_ore_crusher|переработчик руд]] на середину передней стенки куба 3×3×3. "
                    "Установите 25 [[mdkcosmetic:collector_geology_casing|геологических корпусов]], оставив центральную клетку пустой. Два зубчатых вала видны спереди. "
                    "Откройте корпус правой кнопкой, положите блок руды во вход и [[mdkcosmetic:power_essence|осколок]] в топливо. Нажмите «Пуск». "
                    "За 5 секунд валы раздробят один блок. На десятом уровне этот цикл занимает 2,75 секунды. Один [[mdkcosmetic:power_essence|осколок]] питает 10 минут активной работы. "
                    "Выход определяется серверной таблицей добычи блока с «Удачей III». Поддерживаются руды Minecraft, коллекционера и руды других модов с общими тегами. "
                    "Результаты появляются в двух выходных ячейках. Подключите корпус [[mdkcosmetic:collector_essence_pipe|эссенциальной трубой]] к "
                    "[[mdkcosmetic:collector_extractor|экстрактору]], привязанному к [[mdkcosmetic:collector_memory_core|ядру памяти]]. Тогда слот топлива скрывается и добыча автоматически поступает в хранилище. Если разорвать соединение, машина продолжит работу на остатке топлива, затем запросит новый [[mdkcosmetic:power_essence|осколок]]. "
                    "Эту доставку можно переключить в окне машины."),
    "compressor": ("В центр передней грани поставьте [[mdkcosmetic:collector_ore_compressor|контроллер рудного компрессора]]. "
                  "Заполните внешние клетки 25 [[mdkcosmetic:collector_geology_casing|геологическими корпусами]], оставив центр пустым. "
                  "Соедините внешнюю грань [[mdkcosmetic:collector_essence_pipe|трубой]] с сетью [[structure:tank|баков]]."),
}

WORLD = {
    "shard_city": ("Город осколков", ["Города осколков", "Городе осколков", "городу осколков", "Мёртвый город", "Мёртвом городе"],
                   "Заброшенный город в Верхнем мире. Северные ворота ведут на городские улицы. "
                   "Сундук в жилом доме содержит добычу деревенского сундука и с шансом 30% даёт один "
                   "[[mdkcosmetic:power_essence|осколок]]. Туман начинается примерно за 40 блоков от края города. "
                   "Если хотя бы один слот брони без защиты коллекционера, туман наносит 2 сердца магического урона каждые 30 секунд. "
                   "Открытие сундуков или дверей и разрушение блоков привлекают стражей на сложностях выше мирной. У стража есть шанс 0,01% оставить [[mdkcosmetic:rune_t1|руну Т1]]. После смерти колосса выпадают пять [[mdkcosmetic:rune_t1|рун Т1]], и город перестаёт призывать стражу. "
                   "Новый город состоит из пяти кварталов и 100 домов. Улицы шириной восемь блоков ведут к подходам домов. "
                   "В красном тумане дальность обзора составляет около 10 блоков. С полным комплектом Т1 туман становится голубым, а видимость увеличивается примерно до 56 блоков. "
                   "Полный комплект Т2 и выше возвращает дальность обзора. Уже созданные города сохраняют свой план. Если в старом доме повреждён пол, оператор может встать рядом и ввести /mdkcity_floor preview. Команда отмечает подходящие пустые клетки в пределах 16 блоков. В течение 30 секунд введите /mdkcity_floor apply с того же места. Игра ещё раз проверит каждую клетку и восстановит подтверждённые участки."),
    "collector_origin": ("Кратер коллекционера", ["Кратер происхождения", "Кратере коллекционера", "место падения"],
                         "Древнее место падения в Верхнем мире. На краю кратера остались развалины деревни. "
                         "Возле дна находится [[mdkcosmetic:collector_meteor_block|метеорит]], "
                         "на стенках и в породе встречается [[mdkcosmetic:collector_ore_stone|руда коллекционера]]. "
                         "Спуск длинный и крутой, подготовьте безопасный путь обратно."),
    "nether_labyrinth": ("Цитадель Пепельного Легиона", ["адский лабиринт", "адской цитадели", "Цитадели Пепельного Легиона"],
                         "Военный лабиринт 300×300 в Нижнем мире. Четыре внешних входа ведут к двенадцати рядам кварталов и арене 50×50. "
                         "Пятиблочные проходы связывают казармы, кузницы, сторожевые башни, шатры, стрельбища и командные залы. "
                         "Здесь встречаются огненная глориоза, пирит и десять складских сундуков. "
                         "Смотрите [[guide:expeditions|подготовку и награды]]."),
    "archon_city": ("Город Архонтов", ["Города Архонтов", "Городе Архонтов", "город Края"],
                    "Нейтральный город 193×193 на внешних островах Края. В новых городах четыре башни Края, две обсерватории и три торговых двора окружают центральную площадь. Уровни улиц соединяются с естественным рельефом террасами, а над пустотами проходят мосты. "
                    "На мосты ведут пурпуровые лестницы. Внутри башен можно подняться по лестницам до крыши. "
                    "Архонт живёт на площади. При нападении жители и правитель защищают город вместе. После смерти правителя торговля и заселение навсегда прекращаются. "
                    "Подробности торговли и боя описаны в [[guide:expeditions|руководстве]]."),
    "void_arena": ("Арена Предела", ["арене Предела", "арены Предела", "арену Предела"],
                    "Парящий остров в VOID. Четыре гильдейских дома стоят вокруг восьмиугольных трибун. "
                    "У южных ворот глашатай с книгой принимает заявки. Выберите бой с маской Бездны, десяткой гладиаторов или сражение «Каждый за себя» на 50 противников. "
                    "Каждая из этих побед приносит [[mdkcosmetic:rune_t4|руну Т4]]. В четвёртом режиме против вас выступает сам глашатай. За победу дают пять [[mdkcosmetic:power_essence|осколков коллекции тайн]]. "
                    "Подготовка и правила описаны в [[guide:void_arena|руководстве по поединкам]]."),
    "void_island": ("Остров лазурной дымки", ["остров VOID", "острова VOID", "Острове лазурной дымки"],
                    "Торговые острова VOID появляются примерно через 10 000 блоков в новых участках мира. У 5% странников есть одна [[mdkcosmetic:rune_t4|руна Т4]] за 32 [[mdkcosmetic:purified_collector_coin|очищенные монеты]]. Под пурпуровой площадкой встречается [[mdkcosmetic:void_opal_ore|Руда опала Бездны]], "
                    "у краёв растёт призрачная орхидея. Узкий деревянный причал ведёт к крытому медью павильону. Под ним торгует странник в доспехах Т4. Слева от причала находится астролябия, справа — навес для грузов. "
                    "Соберите комплект Т4, чтобы увидеть остров издалека."),
}

MODEL_OVERRIDES = {
    "mdkcosmetic:collector_essence_tank": "mdkcosmetic:block/collector_essence_tank",
    "mdkcosmetic:collector_autocraft_spire": "mdkcosmetic:block/collector_autocraft_spire_base",
    "mdkcosmetic:spire_chamber": "mdkcosmetic:block/collector_autocraft_spire_chamber",
    "mdkcosmetic:spire_crown": "mdkcosmetic:block/collector_autocraft_spire_crown",
}
VISUAL_ONLY = {
    "mdkcosmetic:spire_chamber": "mdkcosmetic:collector_autocraft_spire",
    "mdkcosmetic:spire_crown": "mdkcosmetic:collector_autocraft_spire",
    "mdkcosmetic:empty_sacrificial_field": "mdkcosmetic:collector_sacrificial_frame",
}
PEDESTAL = MOD + "collector_weapon_pedestal"
for tile in range(6):
    visual = PEDESTAL if tile == 1 else PEDESTAL + "_tile_" + str(tile)
    MODEL_OVERRIDES[visual] = MOD + "block/collector_weapon_pedestal_" + str(tile)
    if tile != 1:
        VISUAL_ONLY[visual] = PEDESTAL

TEXTURE_OVERRIDES = {
    "mdkcosmetic:empty_sacrificial_field": "minecraft:block/black_concrete",
    "mdkcosmetic:collector_void_return": "mdkcosmetic:block/collector_meteor_block",
}
FACE_KEYS = {
    "up": ("up", "top", "end", "all", "particle"),
    "down": ("down", "bottom", "end", "all", "particle"),
    "north": ("north", "front", "side", "all", "particle"),
    "south": ("south", "back", "side", "all", "particle"),
    "east": ("east", "side", "all", "particle"),
    "west": ("west", "side", "all", "particle"),
}


def layers(cells):
    levels = {}
    for x, y, z, id_ in cells:
        levels.setdefault(y, []).append([x, z, id_])
    return [[y, layer] for y, layer in sorted(levels.items())]


def assembly(id_, title, summary, items, levels, **extras):
    return {"id": id_, "title": title, "summary": summary, "items": [MOD + item for item in items],
            "kind": "assembly", "layers": levels, **extras}


def enrich_structures(structures, world_structures, lang=None):
    result = [{**structure, "summary": DESCRIPTIONS[structure["id"]], "kind": "assembly"} for structure in structures]
    diagrams = {entry["id"]: entry for entry in result}
    tank = diagrams["tank"]
    tank["formed"] = [[2, [[x, z, MOD + "collector_essence_tank_glass"] for x, z, _ in tank["layers"][0][1]]]]
    portal = diagrams["void"]
    portal["formed"] = [[5, [[x, z, MOD + "collector_void_portal"] for x in range(-1, 2) for z in range(-1, 2)]]]

    tiles = [(i%3-1, 1, -(i//3), PEDESTAL if i==1 else PEDESTAL+"_tile_"+str(i)) for i in range(6)]
    result.append(assembly("weapon_pedestal", "Рунный пьедестал 3×2",
                           "Поставьте один [[mdkcosmetic:collector_weapon_pedestal|рунный пьедестал]] на место центральной клетки ближнего ряда. "
                           "Слева и справа требуется по свободной клетке и ещё три клетки за ними. "
                           "Откройте любую секцию. Положите в центр [[mdkcosmetic:collector_sword|меч]], [[mdkcosmetic:shard_guard_helmet|шлем]], [[mdkcosmetic:shard_guard_chestplate|нагрудник]], [[mdkcosmetic:shard_guard_leggings|поножи]], [[mdkcosmetic:shard_guard_boots|ботинки]] или [[mdkcosmetic:collector_pickaxe|мультитул]]. "
                           "Предмет парит над плитой, пока лежит в центральной ячейке. Наведите курсор на значок общей схемы и проверьте стоимость уровня. Оплата и выбор веток описаны в [[guide:pedestal_skills|руководстве по навыкам]].",
                           ["collector_weapon_pedestal"], layers([tiles[1]]), formed=layers(tiles[:1]+tiles[2:])))
    variants = []
    frame_id = MOD + "collector_sacrificial_frame"
    for size in range(3, 13):
        ring = [[x, 1, z, frame_id] for x in range(size) for z in range(size) if x in (0, size - 1) or z in (0, size - 1)]
        center = [[x, 1, z, MOD + "empty_sacrificial_field"] for x in range(1, size - 1) for z in range(1, size - 1)]
        variants.append({"label": f"{size}×{size}", "layers": layers(ring), "formed": layers(center)})
    result.append(assembly("sacrificial", "Жертвенный корпус", 
                           "Выложите горизонтальную квадратную рамку из [[mdkcosmetic:collector_sacrificial_frame|секций жертвенного корпуса]]. "
                           "Выберите наружный размер от 3×3 до 12×12. Уберите все блоки из внутренних клеток "
                           "и дождитесь появления чёрного поля. Для автоматического сбора добычи нажмите правой кнопкой сначала на [[mdkcosmetic:collector_memory_core|ядро памяти]], затем на любую секцию готовой рамки "
                           "с [[mdkcosmetic:collector_backpack_link_key|Сердцем коллекционера]] в руке. "
                           "Поле действует сразу после сборки. Находящееся в нём существо, включая игрока, может получать до 20 сердец урона в секунду. При действующей привязке добыча погибших от поля существ отправляется в память. Каждые два или три убитых моба дают дополнительный [[mdkcosmetic:power_essence|осколок]].",
                           ["collector_sacrificial_frame"], variants[0]["layers"], variants=variants,
                           formed=variants[0]["formed"], aliases=["Жертвенного корпуса", "жертвенная рамка"]))

    positions = [(-5, 0), (5, 0), (0, 5)]
    bases = [(x, 1, z, MOD + "collector_autocraft_spire") for x, z in positions]
    towers = [cell for x, z in positions for cell in ((x, 2, z, MOD + "spire_chamber"), (x, 3, z, MOD + "spire_crown"))]
    shell = [(x, y, z, id_) for y, level in portal["layers"] for x, z, id_ in level]
    result.append(assembly("spires", "Метеоритный автокрафт со шпилями",
                           "Начните с готовой [[structure:void|метеоритной конструкции]]. "
                           "Поставьте три [[mdkcosmetic:collector_autocraft_spire|шпиля]] на высоте ядра памяти "
                           "слева, справа и сзади, ровно в пяти блоках от центра. "
                           "Между краем корпуса и каждым шпилем останутся два свободных блока. "
                           "Верхние части вырастают при установке основания.",
                           ["collector_autocraft_spire"], layers(shell + bases), formed=layers(towers) + portal["formed"]))
    result.append(assembly("monitor", "Составной монитор",
                           "Поставьте [[mdkcosmetic:collector_monitor|модули монитора]] в одной вертикальной плоскости, "
                           "одной стороной к зрителю. Заполните все клетки прямоугольника. Пример показывает экран 3×4. "
                           "Используйте редактор для текста и привязки данных.",
                           ["collector_monitor"], layers([(x, y, 0, MOD + "collector_monitor") for x in range(3) for y in range(1, 5)])))
    landing = [(x, 1, z, "minecraft:bedrock") for x in range(-4, 5) for z in range(-4, 5)]
    landing += [(3, y, 0, MOD + "collector_void_return") for y in range(2, 5)]
    result.append(assembly("void_landing", "Посадочная площадка VOID",
                           "После первого прохода через [[mdkcosmetic:collector_void_portal|портал VOID]] "
                           "игра создаёт площадку 9×9 из [[minecraft:bedrock|бедрока]]. "
                           "Трёхблочный [[mdkcosmetic:collector_void_return|луч возврата]] находится на восточной стороне. "
                           "Пройдите через него, чтобы выйти из VOID. Площадка создаётся автоматически.",
                           ["collector_void_return"], layers(landing)))
    result.append(assembly("ship_demo", "Минимальная площадка корабля",
                           "Это пример небольшой связанной палубы. Разместите [[mdkcosmetic:collector_ship_control|пульт]] "
                           "и [[mdkcosmetic:collector_ship_helm|штурвал]] на блоках, попадающих в область склейки "
                           "[[mdkcosmetic:white_mystery_block|блоков таинств]]. Размер площадки можно менять. "
                           "Открывайте предпросмотр склейки перед запуском двигателя.",
                           ["collector_ship_control", "collector_ship_helm"],
                           layers([(x, 1, z, MOD + "white_mystery_block") for x in range(-1, 2) for z in range(-1, 2)] +
                                  [(-1, 2, 0, MOD + "collector_ship_control"), (1, 2, 0, MOD + "collector_ship_helm")])))

    placements = {}
    for path in sorted((DATA / "worldgen/structure_set").glob("*.json")):
        setting = json.loads(path.read_text(encoding="utf-8"))
        for structure in setting["structures"]:
            placements.setdefault(structure["structure"], setting["placement"])
    dimensions = {"nether_labyrinth": "minecraft:the_nether", "archon_city": "minecraft:the_end", "void_island": "mdkcosmetic:void", "void_arena": "mdkcosmetic:void"}
    for world in world_structures:
        id_ = world["id"]
        title, aliases, summary = WORLD[id_]
        structure = json.loads((DATA / "worldgen/structure" / f"{id_}.json").read_text(encoding="utf-8"))
        selector = structure["biomes"]
        if isinstance(selector, str) and selector.startswith("#"):
            namespace, path = split(selector[1:])
            tag = RESOURCES / "data" / namespace / "tags/worldgen/biome" / f"{path}.json"
            biomes = json.loads(tag.read_text(encoding="utf-8"))["values"]
        else:
            biomes = [selector] if isinstance(selector, str) else selector
        def biome_name(biome):
            namespace, path = split(biome)
            return (lang or {}).get(f"biome.{namespace}.{path}", path.replace("_", " ").capitalize())
        boxes = [[*cell[:6], world["palette"][cell[6]]] for cell in world["boxes"]]
        placement = placements[MOD + id_]
        prefix = f"/execute in {dimensions[id_]} run " if id_ in dimensions else "/"
        result.append({"id": id_, "title": title, "aliases": aliases, "summary": summary, "kind": "world", "items": [],
                       "layers": [], "boxes": boxes, "scale": world["scale"],
                       "biomes": [biome_name(biome) for biome in biomes],
                       "placement": [placement["spacing"], placement["separation"]] if "spacing" in placement else [],
                       "command": prefix + "locate structure " + MOD + id_})
    return result


class ModelAssets:
    def __init__(self, vanilla):
        self.vanilla = vanilla

    def read(self, location, group, suffix):
        namespace, path = split(location)
        relative = f"{namespace}/{group}/{path}{suffix}"
        if namespace == "minecraft":
            try:
                return self.vanilla.read("assets/" + relative)
            except KeyError:
                return None
        file = ASSETS / relative
        return file.read_bytes() if file.exists() else None

    def model(self, location):
        raw = self.read(location, "models", ".json")
        if raw is None:
            return {}, []
        parsed = json.loads(raw)
        textures, elements = self.model(parsed["parent"]) if "parent" in parsed else ({}, [])
        textures.update(parsed.get("textures", {}))
        return textures, parsed.get("elements", elements)

    def block_model(self, id_):
        if id_ in MODEL_OVERRIDES:
            return MODEL_OVERRIDES[id_]
        raw = self.read(id_, "blockstates", ".json")
        namespace, path = split(id_)
        if raw:
            state = json.loads(raw)
            candidates = list(state.get("variants", {}).values()) + [part["apply"] for part in state.get("multipart", [])]
            if candidates:
                first = candidates[0]
                return (first[0] if isinstance(first, list) else first)["model"]
        return f"{namespace}:block/{path}"

    def face_texture(self, textures, reference):
        seen = set()
        while reference and reference.startswith("#") and reference not in seen:
            seen.add(reference)
            reference = textures.get(reference[1:])
        return reference if reference and not reference.startswith("#") else None

    def face_data(self, block):
        if block in TEXTURE_OVERRIDES:
            return {"all": TEXTURE_OVERRIDES[block]}, []
        textures, elements = self.model(self.block_model(block))
        face_ids = {}
        mesh = []
        for face, candidates in FACE_KEYS.items():
            options = Counter(element["faces"][face]["texture"] for element in elements if face in element.get("faces", {}))
            aliases = (textures[key] for key in candidates if key in textures)
            refs = [ref for ref, _ in options.most_common()] + list(aliases)
            value = next((value for ref in refs if (value := self.face_texture(textures, ref))), None)
            if value:
                face_ids[face] = value
        if block.startswith(MOD):
            for element in elements:
                if "rotation" in element or any(high <= low for low, high in zip(element["from"], element["to"])):
                    continue
                faces = {face: ref for face, data in element.get("faces", {}).items()
                         if (ref := self.face_texture(textures, data["texture"]))}
                if faces:
                    mesh.append([[coordinate / 16 for coordinate in element["from"]],
                                 [coordinate / 16 for coordinate in element["to"]], faces])
        if not face_ids:
            namespace, path = split(block)
            face_ids["all"] = f"{namespace}:block/{path}"
        return face_ids, mesh


def split(id_):
    return id_.split(":", 1) if ":" in id_ else ("minecraft", id_)


def structure_ids(structures):
    ids = set()
    for structure in structures:
        ids.update(cell[6] for cell in structure.get("boxes", []))
        for definition in [structure, *structure.get("variants", [])]:
            for _, layer in definition.get("layers", []) + definition.get("formed", []):
                ids.update(cell[2] for cell in layer)
    return ids


def install_structure_textures(output, data):
    vanilla = PROJECT / "build/moddev/artifacts/neoforge-21.1.256-client-extra-aka-minecraft-resources.jar"
    if not vanilla.exists():
        raise FileNotFoundError("Build NeoForge 21.1.256 Minecraft artifacts before exporting structure previews")
    assets = {}
    copied = {}
    with ZipFile(vanilla) as file:
        reader = ModelAssets(file)
        def copy(ref):
            if ref not in copied:
                content = reader.read(ref, "textures", ".png")
                namespace, path = split(ref)
                path = f"structure-textures/{namespace}/{path}.png"
                if content:
                    destination = output / path
                    destination.parent.mkdir(parents=True, exist_ok=True)
                    destination.write_bytes(content)
                copied[ref] = path if content else None
            return copied[ref]
        def faces(mapping):
            return {face: local for face, ref in mapping.items() if (local := copy(ref))}
        for id_ in sorted(structure_ids(data["structures"])):
            simple, mesh = reader.face_data(id_)
            assets[id_] = {"faces": faces(simple)}
            if mesh:
                pieces = [[start, end, faces(mapping)] for start, end, mapping in mesh]
                if id_.startswith(PEDESTAL):
                    _, elements = reader.model(reader.block_model(id_))
                    for piece, element in zip(pieces, elements, strict=True):
                        piece.append({side: face["uv"] for side, face in element["faces"].items()})
                assets[id_]["mesh"] = pieces
    data["structureTextures"] = assets
    data["structureDisplay"] = VISUAL_ONLY
