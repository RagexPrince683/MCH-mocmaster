"""Incremental model metadata cache and concise vehicle search."""
from collections import Counter
from contextlib import closing
from dataclasses import dataclass
import hashlib
import json
from pathlib import Path
import sqlite3
from tempfile import gettempdir

from .assets import FAMILIES, slug, vehicles
from .mqo import Model, dimensions

CACHE_VERSION = 2


def model_metadata(path):
    model = Model.load(path)
    section = None
    objects = []
    for obj in model.objects:
        if obj.name.startswith("$"):
            section = obj.name
        box = obj.mesh.bounds()
        objects.append({"name": obj.name, "section": section, "bounds": box,
                        "dimensions": dimensions(box), "vertices": len(obj.mesh.vertices),
                        "faces": len(obj.mesh.faces), "materials": dict(obj.mesh.materials())})
    box = model.bounds()
    return {"bounds": box, "dimensions": dimensions(box), "objects": objects,
            "vertices": sum(obj["vertices"] for obj in objects),
            "faces": sum(obj["faces"] for obj in objects),
            "materials": [{"name": mat.name, "texture": mat.texture} for mat in model.materials]}


def default_cache(root):
    digest = hashlib.sha256(str(root).encode()).hexdigest()[:20]
    return Path(gettempdir()) / "mcho" / (digest + ".sqlite3")


@dataclass
class AssetIndex:
    root: Path
    cache: Path
    parsed: int = 0
    reused: int = 0

    def records(self):
        self.cache.parent.mkdir(parents=True, exist_ok=True)
        with closing(sqlite3.connect(self.cache, timeout=30)) as connection, connection:
            connection.execute("""CREATE TABLE IF NOT EXISTS mqo_metadata (
                root TEXT, path TEXT, stamp TEXT, data TEXT, PRIMARY KEY (root, path))""")
            root = str(self.root)
            snapshots = {path: (stamp, data) for path, stamp, data in connection.execute(
                "SELECT path, stamp, data FROM mqo_metadata WHERE root=?", (root,))}
            changed, seen, models = [], set(), {}
            for family in FAMILIES:
                for path in sorted((self.root / "models" / family).glob("*.mqo")):
                    relative = path.relative_to(self.root).as_posix()
                    stat = path.stat()
                    stamp = f"{CACHE_VERSION}:{stat.st_size}:{stat.st_mtime_ns}:{stat.st_ctime_ns}"
                    seen.add(relative)
                    if relative in snapshots and snapshots[relative][0] == stamp:
                        row = json.loads(snapshots[relative][1])
                        self.reused += 1
                    else:
                        try:
                            row = model_metadata(path)
                        except (ValueError, OSError, LookupError) as error:
                            row = {"error": str(error)}
                        changed.append((root, relative, stamp, json.dumps(row, ensure_ascii=True)))
                        self.parsed += 1
                    models[relative] = row
            connection.executemany("INSERT OR REPLACE INTO mqo_metadata VALUES (?, ?, ?, ?)", changed)
            connection.executemany("DELETE FROM mqo_metadata WHERE root=? AND path=?",
                                   ((root, path) for path in snapshots.keys() - seen))
        return self.vehicle_records(models), models

    def vehicle_records(self, metadata):
        def relative(path):
            return path.relative_to(self.root).as_posix()

        records = []
        for vehicle in vehicles(self.root):
            files = {"body": vehicle.model, **dict(vehicle.dependencies())}
            for name in vehicle.parts():
                path = vehicle.part_model(name)
                if path.is_file():
                    files[name] = path
            paths = {role: relative(path) for role, path in files.items()}
            textures = [relative(path) for path in vehicle.textures().values()]
            groups, counts = set(), Counter()
            lows, highs = [], []
            for role, path in paths.items():
                if role == "lod" or path not in metadata:
                    continue
                row = metadata[path]
                groups.update(obj["section"] for obj in row.get("objects", ()) if obj["section"])
                counts.update({key: row.get(key, 0) for key in ("vertices", "faces")})
                if row.get("bounds"):
                    low, high = row["bounds"]
                    lows.append(low)
                    highs.append(high)
            box = (tuple(map(min, zip(*lows))), tuple(map(max, zip(*highs)))) if lows else None
            records.append(dict(key=vehicle.key, id=vehicle.id, display=vehicle.display,
                                family=vehicle.family, platform=vehicle.platform, models=paths,
                                definition=relative(vehicle.definition.path), textures=textures,
                                icon=relative(vehicle.icon), groups=sorted(groups),
                                available_textures=[path for path in textures if (self.root / path).is_file()],
                                has_icon=vehicle.icon.is_file(),
                                animation_parts=list(vehicle.parts()), bounds=box,
                                dimensions=dimensions(box), **counts))
        return records


def search(records, metadata, query="", *, family=None, platform=None, asset=None,
           object_name=None, uses=None):
    query = slug(query)
    for record in records:
        if family and record["family"] != family:
            continue
        if platform and slug(platform) not in slug(record["platform"] or ""):
            continue
        if query and all(query not in slug(record[key] or "") for key in ("id", "display", "platform")):
            continue
        if uses:
            qualifier = "/" + uses.replace("\\", "/").lstrip("/").casefold()
            references = [*record["models"].values(), *record["textures"], record["icon"]]
            if not any(("/" + path.casefold()).endswith(qualifier) for path in references):
                continue
        if asset == "mqo" and not any(path in metadata for path in record["models"].values()):
            continue
        if asset in ("lod", "sharedmodel", "interiormodel") and asset not in record["models"]:
            continue
        if asset == "texture" and not record["available_textures"]:
            continue
        if asset == "icon" and not record["has_icon"]:
            continue
        if asset == "overlay" and not any(path.startswith("textures/skinoverlays/")
                                          for path in record["available_textures"]):
            continue
        if asset == "animation" and not record["groups"] and not record["animation_parts"]:
            continue
        matches = []
        if object_name:
            for role, path in record["models"].items():
                matches.extend({"role": role, **obj} for obj in metadata.get(path, {}).get("objects", ())
                               if object_name.casefold() in obj["name"].casefold())
            if not matches:
                continue
        yield {**record, "matches": matches}


def unregistered_models(records, metadata, query, *, family=None, object_name=None):
    references = {path for record in records for path in record["models"].values()}
    for path, model in metadata.items():
        if path in references or (family and path.split("/")[1] != family):
            continue
        if query and slug(query) not in slug(Path(path).stem):
            continue
        matches = [obj for obj in model.get("objects", ()) if object_name
                   and object_name.casefold() in obj["name"].casefold()]
        if not object_name or matches:
            yield {"path": path, "faces": model.get("faces", 0), "matches": matches}
