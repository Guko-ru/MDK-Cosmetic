"""Export the game's helper curriculum and shared artwork for the wiki."""
import math
import re


BRANCHES = ("builder", "mimic", "guardian", "phantom")
PREFIX = "screen.mdkcosmetic.helpers."
QUESTS = (200, 205, 210, 215, 220, 225, 230, 235, 245, 250, 255, 270, 300, 305, 310, 315, 320, 325, 330)
PORTRAITS = (5, 6, 7, 8, 9, 20, 21, 22, 23, 24, 25, 10, 26, 27, 28, 29, 30, 31, 32)
FORMS = ((28, "spider"), (30, "enderman"), (32, "vindicator"), (34, "husk"), (36, "wolf"),
         (38, "warden"), (148, "blaze"), (158, "shulker"), (168, "cave_spider"))
POWERS = (16, 18, 20, 24, 22, 25, 27, 276, 149, 159, 169)
SPRITE_ROWS = (4, 4, 6, 2)
SKILL_LINKS = {
    "curriculum_0_60_desc": {"камень": "minecraft:stone", "булыжник": "minecraft:cobblestone"},
    "curriculum_0_61_desc": {"железо": "minecraft:iron_ore"},
    "curriculum_0_62_desc": {"золото": "minecraft:gold_ore"},
    "curriculum_0_63_desc": {"лазурит": "minecraft:lapis_ore"},
    "curriculum_0_64_desc": {"редстоун": "minecraft:redstone_ore"},
    "curriculum_0_65_desc": {"алмазы": "minecraft:diamond_ore"},
    "curriculum_1_275_desc": {"сферы жадности": "mdkcosmetic:greed_orb"},
    "curriculum_1_49_desc": {"сферы жадности": "mdkcosmetic:greed_orb"},
    "curriculum_3_28_desc": {"кнопки": "minecraft:stone_button", "рычаги": "minecraft:lever", "двери": "minecraft:oak_door"},
    "curriculum_3_29_desc": {"сундуки": "minecraft:chest", "бочки": "minecraft:barrel"},
    "curriculum_0_91_desc": {"осколками": "mdkcosmetic:power_essence", "хранилища": "mdkcosmetic:collector_memory_core"},
    "curriculum_0_92_desc": {"осколок": "mdkcosmetic:power_essence", "хранилища": "mdkcosmetic:collector_memory_core"},
}


def artwork(branch, node, default, rank):
    stage = None
    if branch == 0:
        for start, end, first, repeat in (
            (60, 71, 0, False), (72, 74, 15, True), (75, 79, 16, True),
            (80, 82, 12, False), (83, 85, 17, True), (86, 90, 18, True),
        ):
            if start <= node <= end:
                default = 20 + first + (0 if repeat else node - start)
    elif branch == 1:
        for start, tile in zip(QUESTS, PORTRAITS):
            if start <= node < start + 4:
                default, stage = tile, node - start + 1
                break
        forms = [value for value, _ in FORMS]
        if node in forms:
            index = forms.index(node)
            default = PORTRAITS[11 if index == 5 else index - int(index > 5)]
        default = {16: 26, 18: 27, 20: 28, 22: 29, 149: 30, 159: 31, 169: 32,
                   24: 33, 25: 34, 27: 35}.get(node, default)
    elif branch == 2:
        if 62 <= node <= 81:
            default = 20 + (5 + (node - 62) // 2 if node % 2 == 0 else 15)
            if node % 2 == 1:
                rank = (node - 61) // 2
        if 82 <= node <= 101:
            default = 20 + (16 + (node - 82) // 2 if node % 2 == 0 else 26)
            if node % 2 == 1:
                rank = (node - 81) // 2
        default = {0: 19, 60: 20, 102: 21, 103: 22, 104: 23, 105: 24}.get(node, default)
    elif branch == 3:
        default = 20 if node == 4 else 21 + node - 60 if 60 <= node <= 68 else default
    specialty = default >= 20
    return {"sheet": BRANCHES[branch] + ("_specialties" if specialty else ""),
            "rows": SPRITE_ROWS[branch] if specialty else 4, "tile": default % 20 if not specialty else default - 20,
            "rank": rank, "stage": stage}


def positions(nodes, bearing, turns, width):
    """Use the same leaf-weighted angles and ring spacing as HelperSkillTree."""
    children = {node["id"]: [] for node in nodes}
    for node in nodes:
        if node["parent"] >= 0:
            children[node["parent"]].append(node["id"])
    weights, depths = {}, []

    def weight(id):
        if id not in weights:
            weights[id] = max(1, sum(weight(child) for child in children[id]))
        return weights[id]

    def place(id, depth, start, end):
        if depth == len(depths):
            depths.append([])
        depths[depth].append((id, (start + end) / 2))
        routes = children[id]
        total = sum(weight(child) for child in routes)
        angle = start
        for child in routes:
            next_angle = angle + (end - start) * weight(child) / total
            place(child, depth + 1, angle, next_angle)
            angle = next_angle

    place(0, 0, bearing - math.pi, bearing + math.pi)
    points = {0: (0, 0)}
    radius = 0
    for depth, ring in enumerate(depths[1:], 1):
        angles = sorted(angle for _, angle in ring)
        gap = min((b - a for a, b in zip(angles, angles[1:] + [angles[0] + math.tau]))) if len(angles) > 1 else math.pi
        radius = max(radius + 71, 50 / (2 * math.sin(max(.01, gap) / 2)))
        turn = turns * min(1, depth / 7)
        for id, angle in ring:
            points[id] = (round(radius * math.cos(angle + turn) * width, 2), round(radius * math.sin(angle + turn), 2))
    if len(points) != len(nodes):
        raise ValueError("The helper curriculum has unlinked nodes")
    for node in nodes:
        node["x"], node["y"] = points[node["id"]]


def helpers_data(project, lang):
    java = project / "src/main/java/com/mdk/cosmetic"
    source = (java / "HelperCurriculum.java").read_text(encoding="utf-8")
    branches = [[] for _ in BRANCHES]
    item_ids = {"mdkcosmetic:power_essence", "mdkcosmetic:charged_power_essence"}
    for row in re.findall(r"new Node\(([^\n]+)\)", source):
        fields = row.split(",")
        if len(fields) != 15:
            raise ValueError(f"Unrecognized curriculum node: {row}")
        id, parent, title, detail, active, icon, rank, _, _, item, count, shards, mob, kills, level = fields
        title, detail = title.strip('"'), detail.strip('"')
        branch = int(title.split("_")[1])
        id, parent = int(id), int(parent)
        item_id = "minecraft:" + item.split(".")[-1].lower() if item != "null" else None
        mob = mob.split(".")[-1].lower() if mob != "null" else None
        if item_id:
            item_ids.add(item_id)
        description = lang[PREFIX + detail]
        for label, target in SKILL_LINKS.get(detail, {}).items():
            description = description.replace(label, f"[[{target}|{label}]]")
            item_ids.add(target)
        branches[branch].append({"id": id, "parent": parent, "name": lang[PREFIX + title],
                                 "description": description, "active": active == "true",
                                 "icon": artwork(branch, id, int(icon), int(rank)), "item": item_id,
                                 "quantity": int(count), "shards": int(shards), "mob": mob and lang.get(f"entity.minecraft.{mob}", mob),
                                 "kills": int(kills), "level": int(level)})
    colors = re.search(r"COLORS\s*=\s*\{([^}]+)\}", (java / "CollectorHelpers.java").read_text(encoding="utf-8"))[1]
    layout = (java / "client/HelperSkillTree.java").read_text(encoding="utf-8")
    bearings, turns, widths = (list(map(float, re.search(rf"{key}\s*=\s*\{{([^}}]+)\}}", layout)[1].split(",")))
                              for key in ("BEARINGS", "TURNS", "WIDTHS"))
    trees = []
    for index, (branch, nodes, hue) in enumerate(zip(BRANCHES, branches, colors.split(","))):
        positions(nodes, bearings[index], turns[index], widths[index])
        trees.append({"id": branch, "name": lang[PREFIX + branch], "color": "#" + hue.strip()[2:], "nodes": nodes})

    # The outer and inner slots follow CollectorRadial.register.
    def power(index):
        return (1, POWERS[index], "mimic_ability_" + str(index))

    def form(index):
        id, mob = FORMS[index]
        name = lang[PREFIX + "summon_warden"] if index == 5 else lang[PREFIX + "form_named"].replace("%s", lang.get("entity.minecraft." + mob, mob))
        return (1, id, name)

    entries = [
        (0, 1, "build_menu"), *map(power, range(8)), *map(form, range(6)),
        (1, 0, "recall_mimic"), (2, 1, "barrier"), (2, 16, "push"), (2, 49, "guard"),
        (2, 39, "recall_guard"), (2, 102, "guard_toggle"), (3, 0, "fly_now"), (3, 16, "cargo_key"),
        (3, 29, "interact_key"), (3, 49, "teleport_key"), (0, 80, "worker_logging"), (0, 60, "worker_mining"),
        (0, 91, "worker_auto_stress"), (0, 92, "worker_auto_repair"), *map(power, range(8, 11)),
        *map(form, range(6, 9)), (2, 60, "follow_guard"), (3, 60, "spectral_flight"),
        (3, 65, "creature_view"), (3, 68, "return_creature_view"),
    ]
    prerequisites = {"build_menu": 0, "recall_guard": 49, "guard_toggle": 0,
                     "interact_key": 28, "return_creature_view": 65}
    detail_keys = {"build_menu": "builder_action_desc", "guard_toggle": "guard_mode_desc",
                   "cargo_key": "cargo_key_desc", "teleport_key": "phantom_tp_desc"}
    wheel = [{"name": lang.get(PREFIX + label, label), "branch": BRANCHES[branch],
              "color": trees[branch]["color"], "skill": prerequisites.get(label, id),
              "icon": next((node["icon"] for node in branches[branch] if node["id"] == id), artwork(branch, id, 0, 0)),
              "description": lang.get(PREFIX + detail_keys.get(label, label + "_desc"))}
             for branch, id, label in entries]
    for entry in wheel:
        if entry["name"].endswith(" · выкл"):
            entry["name"] = entry["name"].removesuffix(" · выкл")
    sword = []
    for hand in ("Основная рука", "Вторая рука"):
        for name, item, color, desc in (
            ("Отталкивание", "minecraft:wind_charge", "#c88aff", "Выпускает от одной до трёх волн и сдвигает противника на 1–20 блоков. Восстановление длится 60 секунд."),
            ("Столб молний", "minecraft:lightning_rod", "#f3ce6b", "Разряды бьют в выбранное место 2–10 секунд с общим уроном до 10–100 ед. Восстановление длится 60 секунд."),
        ):
            sword.append({"name": name + " · " + hand.lower(), "item": item, "color": color, "description": desc})
            item_ids.add(item)
    sword.append({"name": "Провокация · нагрудник", "item": "mdkcosmetic:collector_chestplate", "color": "#ff885a",
                  "description": "При активации подходящие мобы в радиусе 5–16 блоков выбирают владельца целью. Восстановление длится 20 секунд."})
    item_ids.add("mdkcosmetic:collector_chestplate")
    for slot in range(6, 9):
        sword.append({"name": f"Свободная ячейка {slot}", "color": "#746c82",
                      "description": "В игре нажмите Shift + J и назначьте сюда доступное действие с надетой экипировки."})

    return {"trees": trees, "wheel": wheel, "outerCount": 25, "sword": sword, "itemIds": sorted(item_ids),
            "spriteFiles": [f"{branch}{suffix}.png" for branch in BRANCHES for suffix in ("", "_specialties")]}


def helpers_guides():
    return [
        {"id": "helpers", "title": "Помощники Коллекционера",
         "intro": "Четыре компаньона дают способности и выполняют задания. Они развиваются отдельно, поэтому начните с того, кто пригодится сейчас, и позже откройте остальных.",
         "steps": [
             ["Пробуждение", [
                 "Нажмите C, чтобы открыть снаряжение, и выберите «Навыки помощников». Нажмите центральную веху, внесите 1 [[mdkcosmetic:charged_power_essence|монету таинств]], а затем отдельно сделайте подношение из 32 [[mdkcosmetic:power_essence|осколков таинств]]. Это пробудит общее ядро навыков.",
                 "Выберите помощника и купите его корневую веху за 32 [[mdkcosmetic:power_essence|осколка]]. Компаньон появится на орбите. Корень открывает соседние вехи. Дальше навыки могут требовать предметы, личные победы над существами и определённое число уже изученных вех. Подношения берутся из инвентаря. Все четыре помощника могут быть пробуждены одновременно.",
                 "В «Способностях помощников» запускайте изученные действия и меняйте режимы. Для быстрого доступа зажмите L и выберите сектор [[guide:wheels|колеса способностей]]. Пассивные навыки работают без нажатия. За пробуждение первого компаньона, открытие всей четвёрки и завершение деревьев предусмотрены достижения.",
             ]],
             ["Рабочий", [
                 "После пробуждения Рабочего откройте строительное задание и укажите файл .schem или .litematic на своём компьютере. Поверните проекцию, задайте точку привязки и сверяйте материалы со списком. В выживании Рабочий расходует предметы из инвентаря или доступной связанной [[mdkcosmetic:collector_memory_core|памяти]]. В творческом режиме подготавливать материалы не нужно.",
                 "Перед запуском проверьте настройки сноса и пропуска. Разрешение расчищать мешающие блоки позволяет разобрать препятствия в разрешённой области. При пропуске неизвестной позиции Рабочий сообщает координаты и идёт дальше. Когда материалов или доступа не хватает, стройка встаёт на паузу. В «Истории работ» можно посмотреть журнал, восстановить прежнее задание или удалить его запись.",
                 "Ветки «Каменоломня» и «Дровосек» открывают самостоятельную добычу. Укажите радиус или отметьте участок, выберите доступные материалы и запустите сбор. У шахтёра добыча материала и сохранение рудного блока «Шёлковым касанием» изучаются отдельно. Ветви «Удачи» и «Эффективности» прокачиваются отдельно.",
                 "На 40-м уровне откройте погашение стресса и ремонт корабельных механизмов. Свяжите [[mdkcosmetic:collector_backpack_basic|рюкзак]] с доступной [[mdkcosmetic:collector_memory_core|памятью]] при помощи [[mdkcosmetic:collector_backpack_link_key|сердца коллекционера]] и наденьте его. Переключатели находятся в «Способностях помощников» и в колесе. Повреждённый механизм в пределах 16 блоков чинится 5 секунд за 1 [[mdkcosmetic:power_essence|осколок]].",
             ]],
             ["Мимик", [
                 "У Мимика две группы навыков. Личные способности усиливают игрока: лазание, случайный перенос на безопасную точку, усиление атаки и скорости, мягкое падение, ночное зрение, огнестойкость, сопротивление и снятие яда. Для лазания нажмите способность ещё раз, чтобы выключить её. У большинства остальных способностей есть перезарядка. «Берсерк» открывается с 50-го уровня и даёт эффекты [[mdkcosmetic:greed_orb|сферы жадности]].",
                 "Воплощение вызывает отдельное существо с 10 сердцами. Оно само атакует ближайших враждебных мобов, отвлекает часть нападающих и возвращается на орбиту по истечении времени, при гибели или по команде «Отозвать Мимика». Из воплощения не выпадают добыча и опыт. Чтобы открыть форму, дойдите по её цепочке подношений и выполните требования по победам. Для формы Хранителя достаточно одной победы, но финальная веха требует 50-й уровень Мимика.",
             ]],
             ["Защитник", [
                 "Физический барьер временно снижает входящий физический урон. Отталкивание наносит урон ближайшим противникам и освобождает место вокруг вас. Отдельные вехи добавляют автоматическую защиту и постоянные прибавки владельцу до 10 сердец и 10 единиц брони.",
                 "Призыв Стража превращает Защитника в золотого колосса с 400 сердцами. Наведитесь на свободную точку, вызовите его и настройте патруль в «Способностях помощников» кнопками радиуса. В режиме защиты он нападает на враждебных мобов и реагирует на нападение на хозяина. В пассивном режиме патрулирует. Изучив «Идти за мной», можно переключаться на сопровождение. Команда «Отозвать Стража» возвращает помощника на орбиту.",
             ]],
             ["Фантом", [
                 "Запустите «Управлять Фантомом» через способности или колесо. Камера идёт за маленьким кубом, а персонаж остаётся на месте. В физическом режиме можно пролезть в проём в один блок. Фантом начинает с одного сердца, может получить до 20 и открывает собственный груз по мере прокачки.",
                 "После изучения доступа к механизмам используйте ПКМ или G, чтобы нажать [[minecraft:stone_button|кнопку]], переключить [[minecraft:lever|рычаг]] или открыть [[minecraft:oak_door|дверь]]. Следующая веха открывает [[minecraft:chest|сундуки]], [[minecraft:barrel|бочки]] и другие контейнеры. Клавиша I открывает груз, если разблокированы слоты. После соответствующей вехи K переносит владельца в безопасную точку у Фантома.",
                 "Спектральный полёт пропускает через стены, но блокирует взаимодействие и груз. Начальная дальность 10 блоков, после улучшений 50. Отдельная цепочка открывает взгляд глазами мирных мобов, враждебных мобов, игроков и боссов. Наведитесь на цель и выберите «Взгляд существа». Команда «Вернуться к Фантому» возвращает управление кубом.",
             ]],
         ]},
        {"id": "wheels", "title": "Круговые меню",
         "intro": "Колесо выполняет выбранное действие при отпускании клавиши. Оба меню работают по направлению движения мыши.",
         "steps": [
             ["Колесо помощников · L", [
                 "Закройте открытые окна и удерживайте L. Слегка сдвиньте мышь для внутреннего кольца или дальше для внешнего. Игровой курсор скрыт, а текущий сектор подсвечивается. Отпустите L над нужным сектором. Если оставить мышь в центре, действие отменится.",
                 "Каждый цвет соответствует [[guide:helpers|одному помощнику]]. Серый сектор означает, что навык закрыт, перезаряжается или сейчас неприменим. Например, «Отозвать Стража» требует активного Стража, а «Открыть груз» доступно в физическом полёте Фантома после покупки слотов.",
             ]],
             ["Боевое колесо · J", [
                 "Зажмите J и переместите мышь к одному из восьми секторов. Отпустите клавишу для применения. В центре показываются изученные пассивные навыки. Серым отмечены недоступные действия. При смене снаряжения раскладка сохраняется.",
                 "Для настройки нажмите Shift + J. Выберите ячейку и перелистайте список до нужного действия. Для каждого активного навыка [[mdkcosmetic:collector_sword|меча]] есть два назначения — основная или вторая рука. Уровень определяется выбранным клинком, перезарядка одного действия общая для обеих рук. На то же колесо можно вынести изученные приёмы всех четырёх надетых частей брони, например Эгиду нагрудника и Попутный ветер ботинок. В каждом слоте можно очистить назначение.",
                 "Двойник появляется при попадании мечом. Страх обученного [[mdkcosmetic:collector_helmet|шлема]] срабатывает, когда вас ранит моб. Радиус и число режущих волн действуют на третьем ударе двумя оружиями. Каждый навык и его уровни разобраны в [[guide:pedestal_skills|руководстве по пьедесталу]].",
             ]],
             ["Переназначение", [
                 "Откройте настройки управления Minecraft и найдите категорию MDK Cosmetic. Клавиши удержания колёс можно изменить. Если достижения Minecraft или экран другого мода тоже назначены на L или J, в мире это нажатие откроет колесо. Назначьте достижениям или другому экрану отдельную клавишу. Для отдельных способностей есть свои назначения, по умолчанию они свободны.",
             ]],
         ]},
    ]
