"""Plan new vehicle files and narrowly scoped definition synchronization."""
from dataclasses import dataclass, field
import os
from pathlib import Path
import re
import subprocess
from tempfile import NamedTemporaryFile

from .assets import Definition, ID, Vehicle, owned_models, vehicles
from .geometry import merge, simplify
from .mqo import Material, Mesh, Model, Object

ROOT = Path(__file__).resolve().parents[2]


@dataclass
class Change:
    path: Path
    data: bytes
    original: bytes | None


@dataclass
class Plan:
    changes: list = field(default_factory=list)
    notes: list = field(default_factory=list)
    definition: Vehicle | None = None
    definition_path: Path | None = None
    model_source: Path | None = None
    replacement_model: bool = False

    def add(self, path, data, *, update=False):
        path = path.resolve()
        if any(change.path == path for change in self.changes):
            raise ValueError(f"duplicate destination: {path}")
        original = path.read_bytes() if path.is_file() else None
        if original is not None and not update:
            raise ValueError(f"destination already exists: {path}")
        if original != data:
            self.changes.append(Change(path, data, original))

    def validate(self):
        if self.definition is None:
            return
        vehicle = self.definition
        files = {change.path: change.data for change in self.changes}
        data = files.get(self.definition_path)
        if data is None:
            data = self.definition_path.read_bytes()
        for name, path in vehicle.textures().items():
            if path not in files and not path.is_file():
                raise ValueError(f"{self.definition_path}: missing texture {name} ({path})")
        wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        command = [str(wrapper), "--quiet", "--console=plain", "validateDefinitions",
                   f"-PdefinitionAssets={vehicle.root}", f"-PdefinitionPath={self.definition_path}"]
        identity = vehicle.root / vehicle.family / (vehicle.id + ".txt")
        if identity != self.definition_path:
            command.append(f"-PdefinitionIdentity={identity}")
        if self.replacement_model:
            command.append("-PdefinitionModel=planned")
        elif self.model_source is not None:
            command.append(f"-PdefinitionModel={self.model_source}")
        result = subprocess.run(command, cwd=ROOT, input=data, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT)
        output = result.stdout.decode("utf-8", errors="replace").splitlines()
        if result.returncode:
            diagnostics = [row for row in output if ": error: " in row]
            raise ValueError(f"{self.definition_path}: definition validation failed\n"
                             + "\n".join(diagnostics or output).strip())
        self.notes.extend(row for row in output if ": warning: " in row)
        if self.replacement_model:
            from .recipes import _validate_recipe_model
            if vehicle.model not in files:
                raise ValueError(f"{self.definition_path}: missing planned model {vehicle.model}")
            donor = Model.load(self.model_source) if self.model_source.is_file() else None
            _validate_recipe_model(vehicle, Model(files[vehicle.model]), files, donor=donor)

    def commit(self):
        self.validate()
        finished = []
        try:
            for change in self.changes:
                previous = change.path.read_bytes() if change.path.is_file() else None
                if previous != change.original:
                    raise ValueError(f"destination changed since planning: {change.path}")
            for change in self.changes:
                write_file(change.path, change.data, update=change.original is not None)
                finished.append(change)
        except (OSError, ValueError):
            for change in reversed(finished):
                if change.path.read_bytes() != change.data:
                    continue
                if change.original is None:
                    change.path.unlink()
                else:
                    write_file(change.path, change.original, update=True)
            raise


def write_file(path, data, *, update):
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, delete=False) as temp:
        staged = Path(temp.name)
        try:
            temp.write(data)
            temp.close()
            if update:
                os.replace(staged, path)
            else:
                os.link(staged, path)
        finally:
            staged.unlink(missing_ok=True)


def safe_text(value, label):
    if not value.strip() or any(char in value for char in "\r\n\0"):
        raise ValueError(f"{label} must be a nonempty single line")
    return value


def set_field(config, key, value):
    config.edit({i: None for i, field, _ in config.fields() if field == key.lower()})
    config.append(key, value)


def rename_authoring_texture(path, data, names):
    if path.suffix.lower() != ".mqo":
        return data
    model = Model(data)

    def rename(match):
        old = match[2]
        file = old.replace("\\", "/").rsplit("/", 1)[-1]
        if file.casefold() not in names:
            return match[0]
        return match[1] + names[file.casefold()] + match[3]

    model.materials = [Material(re.sub(r'(tex\(")([^"]+)("\))', rename, mat.raw))
                       for mat in model.materials]
    return model.to_bytes()


def add_locale(plan, root, locale, vehicle_id, value):
    path = root / "lang" / (locale.lower() + ".lang")
    original = path.read_bytes() if path.exists() else b""
    key = f"item.mcheli:{vehicle_id}.name="
    if any(line.removeprefix(b"\xef\xbb\xbf").startswith(key.encode()) for line in original.splitlines()):
        raise ValueError(f"localization key already exists: {key} in {path.name}")
    newline = b"\r\n" if b"\r\n" in original else b"\n"
    if original and not original.endswith(b"\n"):
        original += newline
    plan.add(path, original + (key + value).encode("utf-8") + newline, update=True)


def create_variant(base, name, display, *, locales=None, recipe=None, shapeless=False,
                   icon=None, model=None, texture=None, lod=None, generate_lod=False):
    if not ID.fullmatch(name) or any(v.id.casefold() == name for v in vehicles(base.root)):
        raise ValueError("new ID must be unique and use lowercase letters, digits, _ or -")
    display = safe_text(display, "display name")
    locales = {"en_us": display, **(locales or {})}
    for locale, value in locales.items():
        if not re.fullmatch(r"[a-z]{2,3}_[a-z]{2}", locale) or "," in value:
            raise ValueError("localizations require ll_CC and names without commas")
        safe_text(value, "localized name")
    if recipe is not None:
        safe_text(recipe, "recipe")
    config = Definition.load(base.definition.path)
    target = Vehicle(base.root, base.family, name, config)
    config.path = base.definition.path.with_name(name + ".txt").resolve()
    plan = Plan(definition=target, definition_path=config.path, model_source=base.model,
                replacement_model=model is not None)
    texture_names = {base.id.casefold() + ".png": name + ".png"}
    updates = {}
    for i, key, value in config.fields():
        if key in ("itemid", "adddisplayname"):
            updates[i] = None
        elif key == "addtexture" and value.split("|", 1)[0].casefold() == base.id.casefold():
            updates[i] = name + value[len(base.id):]
        elif key in ("nameonmodernasradar", "nameonmodernaaradar") and value == base.display:
            updates[i] = display
        elif recipe is not None and key in ("addrecipe", "addshapelessrecipe"):
            updates[i] = None
    config.edit(updates)
    set_field(config, "DisplayName", display)
    for locale, value in sorted(locales.items()):
        language, country = locale.split("_")
        config.append("AddDisplayName", f"{language}_{country.upper()}, {value}")
        add_locale(plan, base.root, locale, name, value)
    if recipe is not None:
        config.append("AddShapelessRecipe" if shapeless else "AddRecipe", recipe)
    plan.notes.append("Definition inherits seats, cameras, animation, and compatible shared references")
    if recipe is None and (config.values("addrecipe") or config.values("addshapelessrecipe")):
        plan.notes.append("Recipe inherited from base")
    if not base.model.is_file() and model is None:
        raise ValueError(f"base model is missing: {base.model}")
    for source in owned_models(base):
        if (source.stem == base.id and model) or (source.stem == base.id + "_lod" and (lod or generate_lod)):
            continue
        target_name = name + source.stem[len(base.id):]
        destination = source.with_name(target_name + source.suffix)
        # A different model format under the same stem also occupies this ID.
        if target.named_model(target_name).is_file():
            raise ValueError(f"model destination already exists: {target_name}")
        plan.add(destination, rename_authoring_texture(source, source.read_bytes(), texture_names))
    if model:
        if model.suffix.lower() != ".mqo":
            raise ValueError("--model requires an MQO file")
        if target.model.is_file():
            raise ValueError(f"model destination already exists: {target.model}")
        Model.load(model)
        plan.add(base.model.with_name(name + ".mqo"), rename_authoring_texture(
            model, model.read_bytes(), texture_names))
    for role, path in base.dependencies():
        if not path.is_file() and (role != "lod" or not (lod or generate_lod)):
            if role == "lod":
                plan.notes.append("Base has no dedicated LOD. The runtime uses its fallback")
            else:
                raise ValueError(f"base {role} is missing: {path}")
    if lod or generate_lod:
        if base.family not in ("ships", "tanks"):
            raise ValueError("dedicated _lod models are supported for tanks and ships")
        if target.named_model(name + "_lod").is_file():
            raise ValueError("LOD model destination already exists")
        if lod:
            lod_bytes = rename_authoring_texture(lod, lod.read_bytes(), texture_names)
            lod_model = Model(lod_bytes)
            if not lod_model.objects:
                raise ValueError("LOD input has no objects")
            if any(obj.name == "$body" for obj in lod_model.objects):
                visible = set(lod_model.select("$body", section=True))
                if any(obj.mesh.faces and obj not in visible for obj in lod_model.objects):
                    raise ValueError("place all visible LOD geometry under $body")
        else:
            from .assembly import static_pieces
            if model:
                raise ValueError("use --lod for a replacement model or generate the LOD after editing")
            reduced = Model.empty()
            meshes = []
            for piece, mesh in static_pieces(base):
                # MCHeli binds the vehicle atlas independently of MQO material indices.
                unassigned = [face.edited(material=-1) for face in mesh.faces if len(face.vertices) in (3, 4)]
                meshes.append(Mesh(mesh.vertices, unassigned))
            if not meshes:
                raise ValueError("base has no geometry for an LOD")
            reduced.parts.insert(-1, Object.create("$body", merge(simplify(mesh) for mesh in meshes)))
            lod_bytes = reduced.to_bytes()
            plan.notes.append("Generated LOD is a neutral-pose starting point. Review its silhouette and face count")
        plan.add(base.model.with_name(name + "_lod.mqo"), lod_bytes)
        set_field(config, "LODModel", "true")

    source_texture = texture or base.texture()
    if not source_texture.is_file():
        raise ValueError(f"base texture is missing: {source_texture}")
    add_png(plan, target.texture(), source_texture)
    source_icon = icon or base.icon
    if source_icon.is_file() or icon:
        add_png(plan, target.icon, source_icon)
    elif config.get("enable3ditemicon", "true").casefold() == "false":
        raise ValueError("base disables 3D item icons and has no PNG. Supply --icon")
    else:
        plan.notes.append("The runtime will render the existing 3D item icon")
    plan.add(plan.definition_path, config.bytes())
    return plan


def add_png(plan, target, source):
    data = source.read_bytes()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"expected PNG: {source}")
    plan.add(target, data)


def sync_definition(source, target, keys, *, output=None):
    if source.family != target.family:
        raise ValueError("definition synchronization requires the same vehicle family")
    if source.definition.path == (output or target.definition.path).resolve():
        raise ValueError("synchronization cannot write the source definition")
    config = Definition.load(target.definition.path)
    keys = {key.lower() for key in keys}
    if keys.intersection(("itemid", "displayname", "adddisplayname")):
        raise ValueError("use create-variant to assign a new vehicle identity")
    if missing := keys - {key for _, key, _ in source.definition.fields()}:
        raise ValueError("source has no fields for: " + ", ".join(sorted(missing)))
    matching = {i for i, key, _ in config.fields() if key in keys}
    start = min(matching, default=len(config.lines))
    rows = [source.definition.lines[i].rstrip("\r\n") + config.newline
            for i, key, _ in source.definition.fields() if key in keys]
    config.edit(dict.fromkeys(matching))
    if start and not config.lines[start - 1].endswith("\n"):
        config.lines[start - 1] += config.newline
    config.lines[start:start] = rows
    plan = Plan(notes=["Review synchronized fields: " + ", ".join(sorted(keys))],
                definition=Vehicle(target.root, target.family, target.id, config),
                definition_path=(output or target.definition.path).resolve())
    plan.add(plan.definition_path, config.bytes(), update=output is None)
    return plan
