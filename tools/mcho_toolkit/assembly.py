"""Static asset assembly in the MCHeli renderer's neutral local pose."""
from dataclasses import dataclass
from itertools import pairwise
from math import atan2, degrees, dist, isfinite

from .geometry import transform, merge
from .mqo import Model


@dataclass
class Piece:
    path: object
    obj: object
    materials: list


def sections(pieces):
    groups = {None: []}
    current = groups[None]
    for piece in pieces:
        if piece.obj.name.startswith("$"):
            current = []
            # The MQO renderer uses the first exact, case-sensitive range.
            groups.setdefault(piece.obj.name, current)
        current.append(piece)
    return groups


def read_pieces(path, loaded=None):
    model = loaded.get(path) if loaded is not None else None
    if model is None:
        model = Model.load(path)
    return [Piece(path, obj, model.materials) for obj in model.objects]


def merged_body(vehicle, loaded=None):
    """Use the same split and insertion order as W_MetasequoiaObject.withVariant."""
    pieces = read_pieces(vehicle.model, loaded)
    for role, path in vehicle.dependencies():
        if role not in ("sharedmodel", "interiormodel"):
            continue
        other = read_pieces(path, loaded)
        base, extra = (other, pieces) if role == "sharedmodel" else (pieces, other)
        groups = sections(base)
        if "$body" not in groups:
            raise ValueError(f"{role} assembly needs a $body section")
        extras = sections(extra)
        duplicate = (groups.keys() & extras.keys()) - {None}
        if duplicate:
            raise ValueError(f"{role} duplicates sections: {', '.join(sorted(duplicate))}")
        end = base.index(groups["$body"][-1]) + 1
        prefix = extras[None]
        pieces = base[:end] + prefix + base[end:] + extra[len(prefix):]
    return pieces


def crawler_path(fields):
    """Reproduce createCrawlerTrack's sampling and neutral-render rotations."""
    points = [tuple(map(float, field.split("/"))) for field in fields[3:]
              if field and not field.lower().startswith("steer/")]
    if len(points) < 4 or any(len(p) != 2 or not all(map(isfinite, p)) for p in points):
        raise ValueError("crawler path needs at least four finite Y/Z pairs")
    if fields[0].casefold() == "true":
        points.reverse()
    spacing = float(fields[1])
    if not isfinite(spacing):
        raise ValueError("crawler spacing must be finite")
    step = max(0.001, min(1000, spacing)) * 0.9
    samples, remainder = [points[0]], 0
    for a, b in pairwise([*points, points[0]]):
        remainder += dist(a, b)
        total = remainder
        for i in range(1, int(remainder / step) + 1):
            if len(samples) >= 8192:
                raise ValueError("crawler path exceeds 8192 links")
            samples.append(tuple(x + (y - x) * step * i / total for x, y in zip(a, b)))
            remainder -= step
    for i, point in enumerate(samples[:-1]):
        previous, following = samples[i - 1], samples[i + 1]
        y, z = point
        pr = degrees(atan2(previous[0] - y, previous[1] - z)) % 360
        nr = degrees(atan2(following[0] - y, following[1] - z)) + 180
        angle = (nr + pr) / 2 if 0.3 < abs(nr - pr) < 100 else nr
        # RenderCrawlerTrack translates on Y/Z. X already belongs to the link mesh.
        yield y * 100, z * 100, -angle


def pose_mesh(piece, fields):
    poses = list(crawler_path(fields))
    return merge(transform(piece.obj.mesh, move=(0, y, z), rotate=(angle, 0, 0))
                 for y, z, angle in poses)


def static_pieces(vehicle, *, lod=False, notes=None):
    if lod:
        pieces = read_pieces(dict(vehicle.dependencies())["lod"])
        groups = sections(pieces)
        return [(piece, piece.obj.mesh) for piece in groups.get("$body", pieces)]
    pieces = merged_body(vehicle)
    groups = sections(pieces)
    body = groups.get("$body", pieces)
    # Construction joints are drawn separately at runtime but start at zero.
    # In that pose their objects already lie in the assembled body coordinates.
    result = [(piece, piece.obj.mesh) for piece in body]
    shown = {id(piece) for piece in body}
    parts = vehicle.parts()
    for name, fields in parts.items():
        group = groups.get("$" + name)
        if group is None:
            path = vehicle.part_model(name)
            if path.is_file() and path.suffix.lower() == ".mqo":
                group = read_pieces(path)
            else:
                alias = {"canopy": "canopy0", "canopy0": "canopy"}.get(name)
                has_alias = alias and ("$" + alias in groups or vehicle.part_model(alias).is_file())
                if notes is not None and not has_alias:
                    notes.append(f"{name}: {path.suffix} parts unsupported" if path.is_file()
                                 else f"${name}: no configured mesh found")
                continue
        if name.startswith("crawler_track") and group:
            for piece in group:
                result.append((piece, pose_mesh(piece, fields)))
            if fields[-1].lower().startswith("steer/"):
                frame = groups.get(f"${name}_frame", [])
                result.extend((piece, piece.obj.mesh) for piece in frame)
                shown.update(map(id, frame))
        else:
            result.extend((piece, piece.obj.mesh) for piece in group if id(piece) not in shown)
        shown.update(map(id, group))
    extra_names = []
    if vehicle.family == "tanks":
        extra_names.append("$construction_glass")
        if vehicle.definition.get("enableturretpop").lower() == "true" and "weapon0" in parts:
            extra_names.append("$turret")
    elif vehicle.family == "planes":
        extra_names.append("$cockpit_glass")
    for directive, index in (("adderamodel", 2), ("addblowoutpanel", 1)):
        for value in vehicle.definition.values(directive):
            fields = value.split(",")
            if len(fields) > index:
                extra_names.append("$" + fields[index].strip().lower().lstrip("$"))
    for name in extra_names:
        group = groups.get(name, [])
        result.extend((piece, piece.obj.mesh) for piece in group if id(piece) not in shown)
        shown.update(map(id, group))
    if notes is not None:
        hidden = [piece.obj.name for piece in pieces if id(piece) not in shown and piece.obj.mesh.faces]
        if hidden:
            notes.append("No neutral render binding for " + ", ".join(hidden))
    return result
