"""Mathematical asset checks and separately labeled visual review candidates."""
from collections import Counter, defaultdict
from dataclasses import dataclass, field
from math import dist, floor, isfinite

from .assembly import merged_body, pose_mesh, read_pieces, sections
from .assets import material_texture
from .geometry import dot, normal
from .mqo import Model, bounds, dimensions, triangles


@dataclass
class Report:
    limit: int
    findings: list = field(default_factory=list)
    totals: Counter = field(default_factory=Counter)

    def add(self, level, location, description):
        self.totals[level] += 1
        if self.totals[level] <= self.limit:
            self.findings.append((level, location, description))


class AtlasAlpha:
    """Inspect the vehicle atlas using MQO UVs, which increase downward."""

    def __init__(self, image):
        self.alpha = image.convert("RGBA").getchannel("A")
        self.width, self.height = self.alpha.size
        self.opaque = self.alpha.getextrema() == (255, 255)
        self.fractional = self.alpha.point([0, *([255] * 254), 0]) if not self.opaque else None
        if self.fractional is not None and not self.fractional.getbbox():
            self.fractional = None
        self.footprints = {}
        self.pixels = self.alpha.load()

    @staticmethod
    def spans(minimum, maximum, size):
        start = floor(minimum * size - .5)
        length = min(size, floor(maximum * size + .5) - start + 1)
        first = start % size
        end = first + length
        return ((first, end),) if end <= size else ((first, size), (0, end - size))

    def footprint(self, uv):
        if self.opaque:
            return 255, 255, False
        xs = self.spans(min(uv[::2]), max(uv[::2]), self.width)
        ys = self.spans(min(uv[1::2]), max(uv[1::2]), self.height)
        key = xs, ys
        if key not in self.footprints:
            low, high, fractional = 255, 0, False
            for left, right in xs:
                for top, bottom in ys:
                    box = left, top, right, bottom
                    a, b = self.alpha.crop(box).getextrema()
                    low, high = min(low, a), max(high, b)
                    if self.fractional is not None:
                        fractional |= self.fractional.crop(box).getbbox() is not None
            self.footprints[key] = low, high, fractional
        return self.footprints[key]

    def samples(self, uv):
        uvs = tuple(zip(uv[::2], uv[1::2]))
        sampled = set()
        # Check the interior of the runtime's two triangles even when every
        # corner is opaque, as with a UV island spanning an atlas gutter.
        steps = 12
        for a, b, c in triangles(uvs):
            for i in range(steps + 1):
                for j in range(steps + 1 - i):
                    u = (a[0] * i + b[0] * j + c[0] * (steps - i - j)) / steps
                    v = (a[1] * i + b[1] * j + c[1] * (steps - i - j)) / steps
                    sampled.add(self.pixels[floor(u * self.width) % self.width,
                                            floor(v * self.height) % self.height])
                    if 0 in sampled and any(value > 0 for value in sampled):
                        return sampled
        return sampled


def islands(polygons):
    parent = {}

    def root(point):
        while point != parent[point]:
            parent[point] = parent[parent[point]]
            point = parent[point]
        return point

    for points in polygons:
        for point in points:
            parent.setdefault(point, point)
        first = root(points[0])
        for point in points[1:]:
            parent[root(point)] = first
    groups = defaultdict(list)
    for points in polygons:
        groups[root(points[0])].extend(points)
    return [bounds(points) for points in groups.values()]


def box_distance(a, b):
    return dist((0, 0, 0), [max(low - high2, low2 - high, 0)
                             for low, high, low2, high2 in zip(*a, *b)])


def audit_model(model, path, report, *, vehicle=None, atlas=None, face_limit=50000, gap=25):
    names = Counter()
    duplicate_objects = {}
    for obj in model.objects:
        label = f"{path.name}:{obj.name}"
        names[obj.name.casefold()] += 1
        if names[obj.name.casefold()] == 2:
            report.add("review", label, "repeated object name")
        if any(c.isspace() for c in obj.name) or len(obj.name) < 2:
            report.add("error", label, "name is incompatible with the MCHeli MQO loader")
        for issue in obj.issues:
            report.add("error", label, issue)
        mesh = obj.mesh
        if any(not all(map(isfinite, v)) for v in mesh.vertices):
            report.add("error", label, "non-finite vertex coordinates")
        seen, polygons, atlas_gaps = set(), [], []
        edges, invisible = Counter(), 0
        for i, face in enumerate(mesh.faces, 1):
            face_label = f"{label} face {i}"
            if face.line_error:
                report.add("error", face_label, face.line_error)
                continue
            if len(face.vertices) == 2:
                continue  # Metasequoia line faces are ignored by MCHeli.
            if len(face.vertices) not in (3, 4):
                report.add("error", face_label, "MCHeli requires triangles or quads")
                continue
            if any(not 0 <= index < len(mesh.vertices) for index in face.vertices):
                report.add("error", face_label, "vertex index out of range")
                continue
            if not -1 <= face.material < len(model.materials):
                report.add("error", face_label, f"missing material index {face.material}")
            if face.uv is None:
                report.add("review", face_label, "missing UVs. The loader samples the atlas origin")
            elif len(face.uv) != 2 * len(face.vertices) or not all(map(isfinite, face.uv)):
                report.add("error", face_label, "wrong UV count or non-finite UV")
            elif any(value < 0 or value > 1 for value in face.uv):
                report.add("review", face_label, "UVs outside the atlas. Check intended wrapping")
            if face.raw and face.uv is not None and not any(
                    token.startswith("M(") for token in face.raw.split()):
                report.add("review", face_label, "UV field has no M field. Check loader alignment")
            points = tuple(mesh.vertices[index] for index in face.vertices)
            if not all(isfinite(v) for point in points for v in point):
                continue
            normals = [normal(*tri) for tri in triangles(points)]
            if len(set(points)) != len(points) or any(
                    dot(n, n) <= 1e-16 for n in normals):
                report.add("error", face_label, "degenerate face or quad triangle")
                continue
            if len(normals) == 2 and dot(*normals) < 0:
                report.add("review", face_label, "quad triangles face opposite directions")
            if (atlas and face.uv and len(face.uv) == 2 * len(points)
                    and all(map(isfinite, face.uv))):
                low, high, _ = atlas.footprint(face.uv)
                if low == 0:
                    samples = atlas.samples(face.uv) if high > 0 else {0}
                    if samples == {0}:
                        invisible += 1
                    elif 0 in samples:
                        atlas_gaps.append(i)
            for a, b in zip(points, (*points[1:], points[0])):
                edges[a, b] += 1
            key = tuple(sorted(points))
            if key in seen:
                report.add("review", face_label, "coincident face. Check deliberate two-sided geometry")
            seen.add(key)
            polygons.append(points)
        if atlas_gaps:
            report.add("review", label, f"{len(atlas_gaps)} faces span visible and clear atlas texels "
                       f"(first face {atlas_gaps[0]}). Check opaque panels for gutter crossings")
        if invisible:
            report.add("review", label, f"{invisible} faces sample only clear atlas texels")
        open_edges = sum(count == 1 and (b, a) not in edges and dist(a, b) > gap
                         for (a, b), count in edges.items())
        if open_edges:
            report.add("review", label, f"{open_edges} long open mesh edges. Check intended openings and door surrounds")
        if any(count == 2 and (b, a) not in edges for (a, b), count in edges.items()):
            report.add("review", label, "shared edges have matching directions. Check inconsistent winding")
        if polygons:
            fingerprint = frozenset(seen)
            if fingerprint in duplicate_objects:
                report.add("review", label, f"coincident geometry with {duplicate_objects[fingerprint]}")
            duplicate_objects[fingerprint] = obj.name
            boxes = islands(polygons)
            if len(boxes) > 1:
                boxes.sort(key=lambda box: dist(*box), reverse=True)
                if any(box_distance(boxes[0], box) > gap for box in boxes[1:]):
                    report.add("review", label, f"{len(boxes)} islands with a gap over {gap:g} MQO units")
    if sum(len(obj.mesh.faces) for obj in model.objects) > face_limit:
        report.add("review", path.name, f"model exceeds {face_limit:,} source faces")
    material_textures = {mat.texture: mat.name for mat in model.materials if mat.texture}
    for name, material in material_textures.items():
        if vehicle and vehicle.texture().is_file():
            # The game binds the vehicle atlas. Authoring paths often point at old installations.
            continue
        if not material_texture(path, name):
            report.add("review" if vehicle else "error", path.name,
                       f"material {material} has an unresolved authoring texture: {name}")


def ground(vehicle, report, *, models, reference=None, ground_y=None, tolerance=0.1):
    def contact(v):
        parts = {name: fields for name, fields in v.parts().items()
                 if name.startswith(("crawler_track", "track_roller", "wheel", "lg"))}
        if not parts:
            return {}
        pieces = sections(merged_body(v, models))
        heights = {}
        for name, fields in parts.items():
            group = pieces.get("$" + name, [])
            if not group:
                path = v.part_model(name)
                if path.is_file() and path.suffix.lower() == ".mqo":
                    group = read_pieces(path, models)
            for piece in group:
                mesh = pose_mesh(piece, fields) if name.startswith("crawler_track") else piece.obj.mesh
                box = mesh.bounds()
                if box:
                    heights.setdefault(name, []).append(box[0][1] / 100)
        return {name: min(values) for name, values in heights.items()}

    try:
        contacts = contact(vehicle)
        baseline = contact(reference) if reference else {}
    except (OSError, ValueError, IndexError) as error:
        report.add("review", vehicle.key, f"ground analysis unavailable: {error}")
        return
    if not contacts:
        if ground_y is not None or reference:
            report.add("review", vehicle.key, "no supported running-gear objects for ground comparison")
        return
    tracks = [v for name, v in contacts.items() if name.startswith("crawler_track")]
    low = min(tracks or list(contacts.values()))
    reference_tracks = [v for name, v in baseline.items() if name.startswith("crawler_track")]
    expected = ground_y if ground_y is not None else min(reference_tracks or baseline.values(), default=None)
    if expected is not None and abs(low - expected) > tolerance:
        report.add("review", vehicle.key, f"neutral contact low Y {low:.3f} differs from {expected:.3f} blocks")
    elif expected is not None:
        report.add("info", vehicle.key, f"neutral contact low Y {low:.3f} and reference {expected:.3f} blocks")
    if len(tracks) > 1 and max(tracks) - min(tracks) > tolerance:
        report.add("review", vehicle.key,
                   f"neutral track extrema differ by {max(tracks) - min(tracks):.3f} blocks")
    if expected is None:
        report.add("info", vehicle.key, f"neutral contact low Y {low:.3f} blocks relative to render origin")


def asset_audit(vehicle, report, *, face_limit=50000, gap=25, expected=None, reference=None,
                ground_y=None, tolerance=0.1):
    paths = {"body": vehicle.model, **dict(vehicle.dependencies())}
    for role, path in paths.items():
        if not path.is_file():
            report.add("review" if role == "lod" else "error", vehicle.key,
                       f"missing {role} model: {path.name}")
    for name, path in vehicle.textures().items():
        if not path.is_file():
            report.add("error", vehicle.key, f"missing texture: {name}")
    if not vehicle.icon.is_file() and vehicle.definition.get("enable3ditemicon").casefold() == "false":
        report.add("error", vehicle.key, "missing PNG item icon with 3D icon disabled")
    embedded, models = set(), {}

    def load(path):
        try:
            model = Model.load(path)
        except (OSError, ValueError, LookupError) as error:
            report.add("error", path.name, str(error))
            return None
        models[path] = model
        return model

    for role, path in paths.items():
        if path.is_file() and path.suffix.lower() == ".mqo":
            model = load(path)
            if model and role != "lod":
                embedded.update(obj.name[1:] for obj in model.objects if obj.name.startswith("$"))
        elif path.is_file():
            report.add("info", vehicle.key, f"{role} uses {path.suffix}. Geometry inspection requires MQO")
    if vehicle.model in models:
        for name in vehicle.parts():
            if name in embedded:
                continue
            path = vehicle.part_model(name)
            if not path.is_file():
                level = "review" if name.startswith(("light_hatch", "surface")) else "error"
                report.add(level, vehicle.key, f"missing animation object \u0024{name} or {path.name}")
            elif path.suffix.lower() == ".mqo":
                load(path)
    atlas = None
    if vehicle.texture().is_file():
        try:
            from PIL import Image
            with Image.open(vehicle.texture()) as image:
                alpha = AtlasAlpha(image)
                if alpha.alpha.getextrema()[0] == 0:
                    atlas = alpha
        except ImportError:
            report.add("info", vehicle.key, "atlas alpha inspection requires Pillow")
        except OSError as error:
            report.add("error", vehicle.key, f"could not read vehicle atlas: {error}")
    for path, model in models.items():
        audit_model(model, path, report, vehicle=vehicle, atlas=atlas, face_limit=face_limit, gap=gap)
    for _, key, value in vehicle.definition.fields():
        if key not in ("addweapon", "addturretweapon"):
            continue
        for name in value.split(",", 1)[0].strip().casefold().split("/"):
            if name and name not in ("none", "null") and not (vehicle.root / "weapons" / (name + ".txt")).is_file():
                report.add("review", vehicle.key, f"unresolved weapon TXT: {name}")
    if expected is not None:
        base_boxes = [model.bounds() for path, model in models.items() if path != paths.get("lod")]
        compare_dimensions(bounds(point for box in base_boxes if box for point in box),
                           vehicle.key, expected, tolerance, report)
    if vehicle.model in models:
        ground(vehicle, report, models=models, reference=reference, ground_y=ground_y, tolerance=tolerance)


def compare_dimensions(box, label, expected, tolerance, report):
    size = dimensions(box)
    if size is None:
        report.add("error", label, "no finite model bounds to compare")
    elif any(abs(v / 100 - want) > tolerance for v, want in zip(size, expected)):
        actual = " × ".join(f"{v / 100:.3f}" for v in size)
        report.add("review", label, f"bounds {actual} blocks differ from the supplied dimensions")
