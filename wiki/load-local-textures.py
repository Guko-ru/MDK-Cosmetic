"""Install optional vanilla structure textures from the player's Minecraft JAR."""

import argparse
import json
from pathlib import Path, PurePosixPath
from zipfile import ZipFile


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("minecraft_jar", type=Path)
args = parser.parse_args()
wiki = Path(__file__).resolve().parent
names = json.loads((wiki / "vanilla-structure-textures.json").read_text(encoding="utf-8"))
missing = []
with ZipFile(args.minecraft_jar) as archive:
    for name in names:
        path = PurePosixPath(name)
        if path.is_absolute() or ".." in path.parts or path.suffix != ".png":
            raise ValueError(f"Invalid texture path {name!r}")
        source = "assets/minecraft/textures/" + name
        try:
            contents = archive.read(source)
        except KeyError:
            missing.append(name)
            continue
        target = wiki / "structure-textures/minecraft" / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(contents)
print(f"Loaded {len(names) - len(missing)} Minecraft textures.")
if missing:
    print("Textures unavailable in this JAR: " + ", ".join(missing))
