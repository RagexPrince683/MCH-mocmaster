"""Resolve repository definitions, textures, section names, and model references."""
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
import re

from .mqo import encoding

FAMILIES = ("helicopters", "planes", "ships", "tanks", "vehicles")
MODEL_TYPES = (".mqo", ".obj", ".tcn")
ID = re.compile(r"[a-z0-9_-]+")
FIELD = re.compile(r"^([ \t]*)([A-Za-z0-9_]+)([ \t]*=[ \t]*)([^\r\n]*)(\r?\n)?$")
PLATFORM = re.compile(
    r"^(t[- ]?(?:34|44|54|55|62|64|72|80|84|90)|m[- ]?(?:4|41|42|46|47|48|60|113)|"
    r"c[- ]?(?:47|123|130)|b[- ]?17|p[- ]?51|f[- ]?(?:4|14|15|16|18)|"
    r"mig[- ]?(?:15|17|19|21|23|25|29)|su[- ]?(?:27|30|33|35)|"
    r"ah[- ]?(?:1|64)|mi[- ]?(?:8|24|28)|lancaster)(?!\d)", re.I)


def decode(data):
    return data.decode(encoding(data), errors="surrogateescape")


def slug(value):
    return re.sub(r"[^a-z0-9]", "", value.casefold())


def local_path(base, relative):
    """Resolve an asset reference without allowing it to escape the asset tree."""
    path = Path(relative.replace("\\", "/"))
    if path.anchor or ".." in path.parts or ":" in path.as_posix():
        raise ValueError(f"asset reference escapes {base.name}/: {relative}")
    return base / path


@dataclass
class Definition:
    path: Path
    lines: list
    encoding: str
    newline: str

    @classmethod
    def load(cls, path):
        data = path.read_bytes()
        codec = encoding(data)
        text = data.decode(codec, errors="surrogateescape")
        return cls(path, text.splitlines(keepends=True), codec, "\r\n" if "\r\n" in text else "\n")

    def fields(self):
        for i, line in enumerate(self.lines):
            match = FIELD.fullmatch(line)
            if match and match[4].strip():
                yield i, match[2].lower(), match[4].strip()

    def values(self, key):
        return [value for _, field, value in self.fields() if field == key]

    def get(self, key, default=""):
        return next(iter(reversed(self.values(key))), default)

    def edit(self, updates):
        rows = []
        for i, line in enumerate(self.lines):
            if i not in updates:
                rows.append(line)
            elif updates[i] is not None:
                match = FIELD.fullmatch(line)
                rows.append("".join(match.group(1, 2, 3)) + updates[i] + (match[5] or ""))
        self.lines = rows

    def append(self, key, value):
        if self.lines and not self.lines[-1].endswith("\n"):
            self.lines[-1] += self.newline
        self.lines.append(f"{key} = {value}{self.newline}")

    def bytes(self):
        return "".join(self.lines).encode(self.encoding, errors="surrogateescape")


@dataclass
class Vehicle:
    root: Path
    family: str
    id: str
    definition: Definition

    @property
    def key(self):
        return f"{self.family}/{self.id}"

    @property
    def display(self):
        return self.definition.get("displayname", self.id)

    @property
    def platform(self):
        shared = self.definition.get("sharedmodel") or self.definition.get("interiormodel")
        if shared:
            return shared
        for label in (self.id, self.display):
            if self.family == "tanks" and re.match(r"m[- ]?(?:41|42)(?!\d)", label, re.I):
                return "m41"  # The M42 Duster shares the M41 chassis.
            match = PLATFORM.match(label)
            if match:
                return slug(match[0])
        return None

    def named_model(self, name):
        return model_path(self.root / "models" / self.family, name)

    @property
    def model(self):
        return self.named_model(self.id)

    @property
    def lod_enabled(self):
        return self.family in ("tanks", "ships") and self.definition.get("lodmodel").casefold() == "true"

    def dependencies(self):
        for key in ("sharedmodel", "interiormodel"):
            value = self.definition.get(key).lower()
            if value and ((key == "sharedmodel" and self.family == "tanks")
                          or (key == "interiormodel" and self.family == "planes")):
                yield key, self.named_model(value)
        if self.lod_enabled:
            yield "lod", self.named_model(self.id + "_lod")

    def texture(self, name=None):
        name = self.id if name is None else name
        directory = self.root / "textures"
        prefix = "" if name.startswith("skinoverlays/") else self.family + "/"
        return local_path(directory, prefix + name + ".png")

    @property
    def icon(self):
        return local_path(self.root / "textures" / "items", self.id + ".png")

    def textures(self):
        names = [self.id]
        for value in self.definition.values("addtexture"):
            value = value.lower()
            names.extend(value.split("|") if "|skinoverlays/" in value else [value])
        return {name: self.texture(name) for name in names}

    def parts(self, origins=None):
        return animation_parts(self.family, self.definition, origins)

    def part_model(self, name):
        return self.named_model(f"{self.id}_{name}")


def model_path(directory, name):
    paths = [local_path(directory, name + suffix) for suffix in MODEL_TYPES]
    return next((path for path in paths if path.is_file()), paths[0])


def vehicles(root):
    result = []
    for family in FAMILIES:
        for path in sorted((root / family).glob("*.txt")):
            result.append(Vehicle(root, family, path.stem, Definition.load(path)))
    return result


def resolve_vehicle(root, name):
    family, sep, name = name.replace("\\", "/").rpartition("/")
    pool = [vehicle for vehicle in vehicles(root) if not sep or family == vehicle.family]
    for predicate in (lambda v: name.casefold() == v.id.casefold(),
                      lambda v: slug(name) in (slug(v.id), slug(v.display))):
        matches = [vehicle for vehicle in pool if predicate(vehicle)]
        if len(matches) == 1:
            return matches[0]
        if matches:
            raise ValueError("ambiguous vehicle: " + ", ".join(v.key for v in matches))
    raise ValueError(f"unknown vehicle: {name}")


# Keys that yield a zero-based part name in the runtime definition loaders.
PART_NAMES = {
    "addparthatch": "hatch", "addpartslidehatch": "hatch",
    "addpartwheel": "wheel", "addpartsteeringwheel": "steering_wheel",
    "addcrawlertrack": "crawler_track", "addtrackroller": "track_roller",
    "addpartthrottle": "throttle", "addpartrotation": "rotpart",
    "addpartcamera": "camera", "addpartlg": "lg", "addpartlgrev": "lg",
    "addpartlghatch": "lg", "addpartsliderotlg": "lg", "addpartweaponbay": "wb",
    "addpartslideweaponbay": "wb", "addpartweapon": "weapon", "addpartrotweapon": "weapon",
    "addpartturretweapon": "weapon", "addpartturretrotweapon": "weapon",
    "addpartweaponmissile": "weapon", "addpartnozzle": "nozzle",
    "addpartrotor": "rotor", "addpartwing": "wing", "addpart": "part",
    "addpartcanopy": "canopy", "addpartslidecanopy": "canopy",
    "addpartlighthatch": "light_hatch",
}


def animation_parts(family, definition, origins=None):
    counts, latest = Counter(), {}
    parts = {}

    def add(name, fields):
        parts[name] = fields
        if origins is not None:
            origins[name] = f"{definition.path}:{line + 1}: {key}"

    for line, key, value in definition.fields():
        fields = [field.strip() for field in value.split(",")]
        if key == "addpartcontrolsurface":
            if family == "planes" and len(fields) in (10, 11):
                name = f"surface{counts['surface']}"
                counts["surface"] += 1
                add(name, fields)
            continue
        parent = {"addpartweaponchild": "weapon", "addchildpart": "part",
                  "addblade": "rotor", "addpartpylon": "wing"}.get(key)
        if parent:
            if parent not in latest:
                continue
            base = latest[parent]
            if key == "addblade":
                add("blade" + base.removeprefix("rotor"), fields)
                continue
            prefix = base + ("_pylon" if key == "addpartpylon" else "_")
        elif key in ("addrotor", "addrotorold"):
            prefix = "blade" if family == "helicopters" else "rotor"
        else:
            prefix = PART_NAMES.get(key)
        if prefix is None:
            continue
        if prefix == "canopy":
            minimum = 3 if key == "addpartslidecanopy" else 6
            if len(fields) >= minimum:
                number = counts[prefix]
                add(f"canopy{number}", fields)
                if number == 0:
                    add("canopy", fields)  # The first entry has a legacy alias.
                counts[prefix] += 1
            continue
        number = counts["throttle"] if prefix == "rotpart" else counts[prefix]
        counts[prefix] += 1
        name = f"{prefix}{number}"
        add(name, fields)
        if not parent:
            latest[prefix] = name
    return parts


def material_texture(model_path, reference):
    if not reference:
        return None
    reference = reference.replace("\\", "/")
    file = Path(reference)
    # Old authoring paths often embed an absolute installation location.
    candidates = [file if file.is_absolute() else model_path.parent / file,
                  model_path.parent / file.name]
    for parent in model_path.parents:
        if parent.name == "models":
            family = model_path.relative_to(parent).parts[0]
            candidates.append(parent.parent / "textures" / family / file.name)
            break
    return next((path for path in candidates if path.is_file()), None)


def owned_models(vehicle):
    """Resolve the primary model, configured outside parts, and dedicated LOD."""
    candidates = [vehicle.model, *(vehicle.part_model(name) for name in vehicle.parts())]
    candidates.extend(path for role, path in vehicle.dependencies() if role == "lod")
    return [path for path in dict.fromkeys(candidates) if path.is_file()]
