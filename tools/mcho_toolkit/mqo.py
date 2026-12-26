"""Round-trip editor for the text MQO subset used by W_MetasequoiaObject."""
from collections import Counter
from copy import deepcopy
from dataclasses import dataclass, field
from pathlib import Path
import math
import re

OBJECT = re.compile(r'^(\s*Object\s+)"([^"]*)"(\s*\{\s*)$', re.I)
MATERIAL = re.compile(r'^\s*Material\s+(\d+)\s*\{\s*$', re.I)
MESH_BLOCK = re.compile(r'^\s*(vertex|face)\s+(\d+)\s*\{\s*$', re.I)
ATTRIBUTE = re.compile(r'([A-Za-z][\w]*)\(((?:"[^"]*"|[^")])*)\)')
BINARY = re.compile(rb'(?im)^\s*(?:BVertex\s+\d+\s*\{|[^\r\n]+\s\[\d+\])\s*\r?$')


def number(value):
    if not math.isfinite(value):
        raise ValueError("cannot write non-finite coordinates")
    formatted = f"{value:.9f}".rstrip("0").rstrip(".")
    return "0" if formatted == "-0" else formatted


def encoding(data):
    page = re.search(rb'(?im)^CodePage[ \t]+([\w-]+)', data)
    if page:
        name = page[1].decode("ascii").lower()
        return f"cp{name}" if name.isdecimal() else name
    if data.startswith(b"\xef\xbb\xbf"):
        return "utf-8-sig"
    for name in ("utf-8", "cp932"):
        try:
            data.decode(name)
        except UnicodeDecodeError:
            continue
        return name
    return "latin-1"


def block_end(lines, start):
    depth = 1
    for i in range(start + 1, len(lines)):
        line = lines[i].strip()
        if line.startswith("}"):
            depth -= 1
        if line.endswith("{"):
            depth += 1
        if not depth:
            return i
    raise ValueError(f"unterminated MQO chunk on line {start + 1}")


def bounds(points):
    iterator = iter(points)
    first = next(iterator, None)
    if first is None:
        return None
    low, high = list(first), list(first)
    for point in iterator:
        for axis, value in enumerate(point):
            low[axis] = min(low[axis], value)
            high[axis] = max(high[axis], value)
    return tuple(low), tuple(high)


def dimensions(box):
    return tuple(b - a for a, b in zip(*box)) if box else None


def triangles(order):
    """MCHeli reverses MQO winding and splits quads across corner 0–2."""
    a, b, c, *rest = order
    yield c, b, a
    if rest:
        yield rest[0], c, a


@dataclass
class Face:
    vertices: tuple
    material: int = -1
    uv: tuple | None = None
    extras: dict = field(default_factory=dict)
    raw: str | None = None
    line_error: str | None = None

    @classmethod
    def parse(cls, line):
        attrs = dict(ATTRIBUTE.findall(line))
        try:
            count = int(line.split()[0])
            vertices = tuple(map(int, attrs.pop("V", "").split()))
            material = int(attrs.pop("M", "-1"))
            uv = attrs.pop("UV", None)
            uv = tuple(map(float, uv.split())) if uv is not None else None
            issue = None if count == len(vertices) else "face vertex count does not match V"
        except (ValueError, IndexError):
            # Keep the source line so unrelated edits can still round-trip it.
            return cls((), raw=line, line_error="invalid face syntax or UV coordinates")
        return cls(vertices, material, uv, attrs, line, issue)

    def edited(self, *, vertices=None, material=None, uv=None, reverse=False):
        if self.line_error:
            raise ValueError(self.line_error)
        result = Face(self.vertices if vertices is None else tuple(vertices),
                      self.material if material is None else material,
                      self.uv if uv is None else tuple(uv), dict(self.extras))
        if reverse and result.vertices:
            # Keep corner zero so the runtime still triangulates along 0–2.
            order = (0, *range(len(result.vertices) - 1, 0, -1))
            result.vertices = tuple(result.vertices[i] for i in order)
            if result.uv is not None:
                if len(result.uv) != 2 * len(result.vertices):
                    raise ValueError("cannot reverse malformed UV coordinates")
                result.uv = tuple(value for i in order for value in result.uv[2 * i:2 * i + 2])
            for key in ("COL", "CRS"):
                if key in result.extras:
                    values = result.extras[key].split()
                    if len(values) != len(order):
                        raise ValueError(f"cannot reverse malformed {key} coordinates")
                    # Each crease follows its corner's outgoing edge.
                    shift = 1 if key == "CRS" else 0
                    result.extras[key] = " ".join(values[i - shift] for i in order)
        return result

    def line(self, newline):
        if self.raw is not None:
            return self.raw
        indices = " ".join(map(str, self.vertices))
        line = f"\t\t{len(self.vertices)} V({indices})"
        if self.material != -1 or self.uv is not None:
            line += f" M({self.material})"
        if self.uv is not None:
            line += " UV(" + " ".join(map(number, self.uv)) + ")"
        for key, value in self.extras.items():
            line += f" {key}({value})"
        return line + newline


@dataclass
class Mesh:
    vertices: list
    faces: list

    def bounds(self):
        return bounds(point for point in self.vertices if all(map(math.isfinite, point)))

    def materials(self):
        return Counter(face.material for face in self.faces if face.material != -1)


@dataclass
class Material:
    raw: str

    @property
    def name(self):
        match = re.match(r'^\s*"([^"]*)"', self.raw)
        return match[1] if match else self.raw.strip()

    @property
    def attributes(self):
        return dict(ATTRIBUTE.findall(self.raw))

    @property
    def texture(self):
        return self.attributes.get("tex", "").strip('"') or None


class Object:
    def __init__(self, lines):
        self.lines = lines
        self.name = OBJECT.fullmatch(lines[0])[2]
        self.spans = {}
        self.issues = []
        self.has_vertex_attributes = False
        self.metadata = {}
        vertices, faces = [], []
        i = 1
        while i < len(lines) - 1:
            line = lines[i].strip()
            match = MESH_BLOCK.fullmatch(lines[i])
            if match:
                end = block_end(lines, i)
                key = match[1].lower()
                if key in self.spans:
                    raise ValueError(f"{self.name}: repeated {key} chunk")
                self.spans[key] = (i, end)
                rows = [row for row in lines[i + 1:end] if is_data(row)]
                if len(rows) != int(match[2]):
                    self.issues.append(f"{key} count declares {match[2]}, found {len(rows)}")
                if key == "face":
                    faces = [Face.parse(row) for row in rows]
                else:
                    for row in rows:
                        point = tuple(map(float, row.split()))
                        if len(point) != 3:
                            raise ValueError(f"{self.name}: invalid vertex row {row.strip()}")
                        vertices.append(point)
                i = end
            elif line.endswith("{"):
                self.has_vertex_attributes |= line.split()[0].lower() == "vertexattr"
                i = block_end(lines, i)
            elif " " in line or "\t" in line:
                key, value = line.split(None, 1)
                self.metadata[key.lower()] = value
            i += 1
        self.mesh = Mesh(vertices, faces)
        self.changed_vertices = self.changed_faces = False

    @classmethod
    def create(cls, name, mesh, newline="\n"):
        validate_name(name)
        if any(len(face.vertices) not in (2, 3, 4) for face in mesh.faces):
            raise ValueError(f"{name}: triangulate n-gons before exporting to MCHeli")
        obj = cls([f'Object "{name}" {{{newline}', f"\tshading 1{newline}",
                   f"\tfacet 45.0{newline}", f"\tvertex 0 {{{newline}", f"\t}}{newline}",
                   f"\tface 0 {{{newline}", f"\t}}{newline}", f"}}{newline}"])
        obj.mesh = mesh
        obj.changed_vertices = obj.changed_faces = True
        return obj

    def replace_mesh(self, mesh, *, vertices=True, faces=True, topology=False):
        if topology and self.has_vertex_attributes:
            raise ValueError(f"{self.name}: topology edits would invalidate vertexattr")
        for key, changed in (("vertex", vertices), ("face", faces)):
            if changed and key not in self.spans:
                raise ValueError(f"{self.name}: missing {key} chunk")
        self.mesh = mesh
        self.changed_vertices |= vertices
        self.changed_faces |= faces

    def serialize(self, newline):
        lines = self.lines[:]
        header = OBJECT.fullmatch(lines[0])
        if self.name != header[2]:
            lines[0] = f'{header[1]}"{self.name}"{header[3]}'
        changes = []
        if self.changed_vertices:
            changes.append(("vertex", ["\t\t" + " ".join(map(number, p)) + newline
                                       for p in self.mesh.vertices]))
        if self.changed_faces:
            changes.append(("face", [face.line(newline) for face in self.mesh.faces]))
        for key, rows in sorted(changes, key=lambda item: self.spans[item[0]][0], reverse=True):
            start, end = self.spans[key]
            indent = re.match(r'\s*', lines[start])[0]
            original_rows = lines[start + 1:end]
            rows = preserve_comments(original_rows, rows)
            count = sum(is_data(row) for row in rows)
            lines[start:end] = [f"{indent}{key} {count} {{{newline}", *rows]
        return "".join(lines)


def is_data(line):
    line = line.strip()
    return bool(line and not line.startswith("//"))


def preserve_comments(original_rows, new_rows):
    """Keep comments and separators at their relative mesh row positions."""
    result, offset = [], 0
    for line in original_rows:
        if not is_data(line):
            result.append(line)
        elif offset < len(new_rows):
            result.append(new_rows[offset])
            offset += 1
    return result + new_rows[offset:]


def validate_name(name):
    if len(name) < 2 or any(char.isspace() or char in '"{}' for char in name):
        raise ValueError("MCHeli object names need at least two characters and no spaces or quotes")


class Model:
    def __init__(self, data):
        if BINARY.search(data):
            raise ValueError("binary MQO chunks are unsupported by the toolkit and MCHeli loader")
        self.encoding = encoding(data)
        content = data.decode(self.encoding, errors="surrogateescape")
        self.newline = "\r\n" if "\r\n" in content else "\n"
        lines = content.splitlines(keepends=True)
        if len(lines) < 2 or not lines[1].casefold().startswith("format text ver "):
            raise ValueError("expected a Metasequoia text MQO")
        self.parts = []
        self.materials = []
        self.material_chunk = None
        i = 0
        while i < len(lines):
            line = lines[i]
            if OBJECT.fullmatch(line):
                end = block_end(lines, i)
                self.parts.append(Object(lines[i:end + 1]))
                i = end + 1
            elif MATERIAL.fullmatch(line):
                if self.material_chunk is not None:
                    raise ValueError("repeated Material chunk")
                end = block_end(lines, i)
                self.material_chunk = tuple(lines[i:end + 1])
                self.materials = [Material(row) for row in lines[i + 1:end] if is_data(row)]
                self.parts.append(self.material_chunk)
                i = end + 1
            else:
                if line.rstrip().endswith("{"):
                    end = block_end(lines, i)
                    self.parts.extend(lines[i:end + 1])
                    i = end + 1
                else:
                    self.parts.append(line)
                    i += 1

    @classmethod
    def load(cls, path):
        return cls(Path(path).read_bytes())

    @classmethod
    def empty(cls):
        return cls(b"Metasequoia Document\nFormat Text Ver 1.2\nCodePage utf8\nEof\n")

    @property
    def objects(self):
        return [part for part in self.parts if isinstance(part, Object)]

    def bounds(self):
        return bounds(point for obj in self.objects for point in (obj.mesh.bounds() or ()))

    def select(self, name, section=False):
        objects = self.objects
        found = [i for i, obj in enumerate(objects) if obj.name.casefold() == name.casefold()]
        if len(found) != 1:
            raise ValueError(f"expected one object named {name!r}, found {len(found)}")
        start = found[0]
        end = start + 1
        if section:
            if not objects[start].name.startswith("$"):
                raise ValueError("section selection requires a $ marker")
            while end < len(objects) and not objects[end].name.startswith("$"):
                end += 1
        return objects[start:end]

    def rename(self, name, new_name):
        validate_name(new_name)
        obj, = self.select(name)
        if name.startswith("$") != new_name.startswith("$"):
            raise ValueError("renaming must preserve the $ section-marker prefix")
        if any(other is not obj and other.name.casefold() == new_name.casefold() for other in self.objects):
            raise ValueError(f"object already exists: {new_name}")
        obj.name = new_name

    def copy_from(self, source, objects, *, replacing=(), name=None, under=None):
        copied = deepcopy(list(objects))
        replacing = list(replacing)
        if name:
            validate_name(name)
            if len(copied) != 1:
                raise ValueError("renaming a copy requires a single object")
            copied[0].name = name
        original = self.objects
        if under and replacing:
            raise ValueError("choose a section destination or replacement")
        if under and any(obj.name.startswith("$") for obj in copied):
            raise ValueError("a $ section marker cannot be nested under another section")
        if replacing:
            anchor = replacing[0]
            index = self.parts.index(anchor)
        elif under:
            anchor = self.select(under, section=True)[-1]
            index = self.parts.index(anchor) + 1
        elif copied and all(not obj.name.startswith("$") for obj in copied):
            body = next((obj for obj in original if obj.name == "$body"), None)
            if body is not None:
                # Leave the tail of $body available for construction joint groups.
                index = self.parts.index(body) + 1
            else:
                # A shared-model variant puts its fixed objects before its first marker.
                marker = next((obj for obj in original if obj.name.startswith("$")), None)
                index = self.parts.index(marker) if marker is not None else self.end_of_objects()
        else:
            index = self.end_of_objects()
        existing = {obj.name.casefold() for obj in original if obj not in replacing}
        material_map = {}
        materials = list(self.materials)
        for obj in copied:
            if obj.name.casefold() in existing:
                raise ValueError(f"object already exists: {obj.name}")
            existing.add(obj.name.casefold())
            for index_used in obj.mesh.materials():
                if index_used in material_map:
                    continue
                if not 0 <= index_used < len(source.materials):
                    raise ValueError(f"{obj.name}: invalid source material {index_used}")
                material = source.materials[index_used]
                match = next((i for i, item in enumerate(materials)
                              if item.raw.strip() == material.raw.strip()), None)
                if match is None:
                    match = len(materials)
                    materials.append(material)
                material_map[index_used] = match
            faces = [face.edited(material=material_map[face.material])
                     if face.material in material_map and material_map[face.material] != face.material
                     else face for face in obj.mesh.faces]
            if faces != obj.mesh.faces:
                obj.replace_mesh(Mesh(obj.mesh.vertices, faces), vertices=False)
        self.parts[index:index] = copied
        self.parts = [part for part in self.parts if part not in replacing]
        self.materials = materials

    def end_of_objects(self):
        objects = self.objects
        if objects:
            return self.parts.index(objects[-1]) + 1
        return next((i for i, part in enumerate(self.parts) if isinstance(part, str)
                     and part.strip().casefold() == "eof"), len(self.parts))

    def extract(self, objects):
        from copy import copy

        result = copy(self)
        selected = set(objects)
        result.parts = [deepcopy(part) if isinstance(part, Object) else part for part in self.parts
                        if not isinstance(part, Object) or part in selected]
        result.materials = list(self.materials)
        return result

    def to_bytes(self):
        def material_text():
            nl = self.newline
            rows = [material.raw.rstrip("\r\n") + nl for material in self.materials]
            if self.material_chunk:
                rows = preserve_comments(self.material_chunk[1:-1], rows)
            return f"Material {len(self.materials)} {{{nl}" + "".join(rows) + f"}}{nl}"

        output = []
        inserted = not self.materials or self.material_chunk is not None
        for part in self.parts:
            if part is self.material_chunk:
                old_rows = [row for row in part[1:-1] if is_data(row)]
                if old_rows == [material.raw for material in self.materials]:
                    output.extend(part)
                else:
                    output.append(material_text())
            elif isinstance(part, Object):
                if not inserted:
                    output.append(material_text())
                    inserted = True
                output.append(part.serialize(self.newline))
            else:
                output.append(part)
        return "".join(output).encode(self.encoding, errors="surrogateescape")

    def save(self, path, *, overwrite=False):
        with Path(path).open("wb" if overwrite else "xb") as output:
            output.write(self.to_bytes())
