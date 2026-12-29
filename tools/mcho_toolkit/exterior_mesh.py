"""Build and check explicit, textured exterior meshes in model-local meters."""
from collections import defaultdict
from itertools import pairwise
from math import ceil, dist, floor, hypot, sqrt

from .geometry import cap_triangles, cross, dot, multiply, subtract
from .inspection import AtlasAlpha
from .mqo import Face, Material, Mesh, Model, Object, bounds, triangles, validate_name
from .reference_model import note, point


CONTACT_TOLERANCE = 0.001
EPSILON = 1e-7


def loop_edges(vertices):
    return pairwise((*vertices, vertices[0]))


def orient(a, b, c):
    x, y = subtract(b, a)
    u, v = subtract(c, a)
    return x * v - y * u


def filtered_alpha(atlas, uv):
    """Inspect every atlas texel whose bilinear support intersects this UV triangle."""
    flat = tuple(value for corner in uv for value in corner)
    low, high, fractional = atlas.footprint(flat)
    if low == high:
        return low, high, fractional
    triangle = [(u * atlas.width - .5, v * atlas.height - .5) for u, v in uv]
    low, high, fractional = 255, 0, False
    for row in range(ceil(min(y for _, y in triangle) - 1),
                     floor(max(y for _, y in triangle) + 1) + 1):
        intersections = [x for x, y in triangle if row - 1 <= y <= row + 1]
        for (ax, ay), (bx, by) in loop_edges(triangle):
            if ay != by:
                for edge_y in (row - 1, row + 1):
                    if min(ay, by) <= edge_y <= max(ay, by):
                        intersections.append(ax + (bx - ax) * (edge_y - ay) / (by - ay))
        for col in range(ceil(min(intersections) - 1), floor(max(intersections) + 1) + 1):
            value = atlas.pixels[col % atlas.width, row % atlas.height]
            low, high = min(low, value), max(high, value)
            fractional |= 0 < value < 255
    return low, high, fractional


def check_uv(vertices, uv, atlas, label):
    """Check the distortion of the linear surface-to-atlas map in actual texels."""
    a, b, c = vertices
    e, f = subtract(b, a), subtract(c, a)
    length = dist(a, b)
    f_x = dot(e, f) / length
    f_y = sqrt(dot(cross(e, f), cross(e, f))) / length
    p, q, r = [(u * atlas.width, v * atlas.height) for u, v in uv]
    area = abs(orient(p, q, r))
    if area <= 1e-6:
        raise ValueError(f"{label}: collapsed UV triangle")
    if f_y * length >= 0.0025 and (area < 1 or max(dist(p, q), dist(q, r), dist(r, p)) < 2):
        raise ValueError(f"{label}: surface samples too few atlas texels")
    dx = multiply(subtract(q, p), 1 / length)
    dy = multiply(subtract(subtract(r, p), multiply(dx, f_x)), 1 / f_y)
    trace = dot(dx, dx) + dot(dy, dy)
    determinant = area / (length * f_y)
    max_stretch = 6
    if trace / determinant > max_stretch + 1 / max_stretch:
        raise ValueError(f"{label}: UV stretch exceeds {max_stretch}:1 in atlas pixels")
    return filtered_alpha(atlas, uv)


def face_indices(row, count, label):
    if (not isinstance(row, list) or len(row) < 3
            or any(type(index) is not int or not 0 <= index < count for index in row)
            or len(set(row)) != len(row)):
        raise ValueError(f"{label}: need at least three distinct, valid vertex indices")
    return tuple(row)


def validate_topology(name, component, vertices, edges, neighbors, face_normals, signed_volume):
    """Every component is one edge-connected surface with explicitly declared openings."""
    used = set()
    border = set()
    fans = defaultdict(lambda: defaultdict(set))
    for (a, b), owners in edges.items():
        used.update((a, b))
        for vertex in (a, b):
            for face, _ in owners:
                fans[vertex][face].update(other for other, _ in owners if other != face)
        if len(owners) == 1:
            border.add(owners[0][1])
        elif len(owners) == 2 and owners[0][1] != owners[1][1]:
            first, second = (owner[0] for owner in owners)
            neighbors[first].add(second)
            neighbors[second].add(first)
        else:
            raise ValueError(f"{name}: nonmanifold or inconsistently wound edge {a}–{b}")
    if len(used) != len(vertices):
        raise ValueError(f"{name}: unused vertices or an incomplete surface")
    if len(reachable(neighbors, 0)) != len(face_normals):
        raise ValueError(f"{name}: disconnected faces; join the surface or give each part a validated mount")
    for vertex, fan in fans.items():
        if len(reachable(fan, next(iter(fan)))) != len(fan):
            raise ValueError(f"{name}: surfaces meet only at vertex {vertex}; make the seam edge-connected")

    declared = set()
    for opening in component.get("openings", []):
        if not isinstance(opening, dict):
            raise ValueError(f"{name}: describe each opening with its vertex loop and reason")
        reason = note(opening.get("reason"), f"{name} opening")
        ids = face_indices(opening.get("vertices"), len(vertices), f"{name} opening {reason}")
        for a, b in loop_edges(ids):
            edge = (a, b) if (a, b) in border else (b, a)
            if edge not in border or edge in declared:
                raise ValueError(f"{name}: opening {reason!r} does not match a unique boundary edge {a}–{b}")
            declared.add(edge)
    if declared != border:
        edge = min(border - declared)
        raise ValueError(f"{name}: undeclared open edges (first {edge[0]}–{edge[1]}); fit the seam or mark the opening")
    if border:
        anchor = component.get("facing", {})
        face = anchor.get("face")
        if type(face) is not int or not 0 <= face < len(face_normals):
            raise ValueError(f"{name}: open surface needs a facing.face and facing.direction (outward model vector)")
        direction = point(anchor.get("direction"), 3, f"{name} facing direction")
        if dot(face_normals[face], direction) <= 0:
            raise ValueError(f"{name}: open surface winding disagrees with its authored exterior direction")
    elif signed_volume <= EPSILON**3:
        raise ValueError(f"{name}: closed shell is inward-facing or encloses no volume")


def reachable(neighbors, start):
    connected, pending = set(), [start]
    while pending:
        index = pending.pop()
        if index not in connected:
            connected.add(index)
            pending.extend(neighbors[index] - connected)
    return connected


def build_component(component, name, materials, alpha, atlas):
    vertices = [point(row, 3, f"{name} vertex {index}")
                for index, row in enumerate(component.get("vertices", []))]
    if len(set(vertices)) != len(vertices):
        raise ValueError(f"{name}: coincident vertices; share their indices across connected faces")
    rows = component.get("faces")
    if not isinstance(rows, list) or not rows:
        raise ValueError(f"{name}: define the exterior faces explicitly")
    faces, face_normals, surface = [], [], []
    edges, neighbors, seen = defaultdict(list), defaultdict(set), set()
    volume = 0
    for index, row in enumerate(rows):
        label = f"{name} face {index}"
        if not isinstance(row, dict):
            raise ValueError(f"{label}: supply vertex indices, atlas material, and UVs")
        ids = face_indices(row.get("vertices"), len(vertices), label)
        if (key := frozenset(ids)) in seen:
            raise ValueError(f"{label}: duplicate or coincident face")
        seen.add(key)
        corners = [vertices[i] for i in ids]
        material = row.get("material")
        if material not in materials:
            raise ValueError(f"{label}: assign an existing atlas material")
        uv = row.get("uv")
        if not isinstance(uv, list) or len(uv) != len(ids):
            raise ValueError(f"{label}: provide one UV pair per corner")
        uv = [point(pair, 2, label + " UV") for pair in uv]
        if any(not 0 <= value <= 1 for pair in uv for value in pair):
            raise ValueError(f"{label}: UVs must lie inside the atlas (0 through 1)")
        if len(ids) <= 4:
            # Reversal keeps corner zero and uses the same 0–2 diagonal as MCHeli.
            groups = [tuple(range(len(ids)))]
        else:
            try:
                groups = list(cap_triangles(corners))
            except ValueError as error:
                raise ValueError(f"{label}: {error}") from error
        normals, coverage, uv_signs = [], [], set()
        for group in groups:
            mqo_face = Face(tuple(ids[i] for i in group), materials[material],
                            tuple(value for i in group for value in uv[i])).edited(reverse=True)
            faces.append(mqo_face)
            runtime_order = (group[0], *reversed(group[1:]))
            for order in triangles(runtime_order):
                xyz = tuple(corners[i] for i in order)
                a, b, c = xyz
                axis = cross(subtract(b, a), subtract(c, a))
                if hypot(*axis) <= EPSILON**2:
                    raise ValueError(f"{label}: degenerate runtime triangle")
                normals.append(axis)
                texels = [uv[i] for i in order]
                coverage.append(check_uv(xyz, texels, atlas, label))
                uv_signs.add(orient(*texels) > 0)
                surface.append((label, xyz, axis, bounds(xyz)))
                origin = vertices[0]
                volume += dot(subtract(a, origin), cross(subtract(b, origin), subtract(c, origin)))
        if any(dot(normals[0], axis) <= 0 for axis in normals[1:]):
            raise ValueError(f"{label}: folded face; split it into explicitly wound triangles")
        if len(uv_signs) > 1:
            raise ValueError(f"{label}: UV polygon folds over itself")
        if not any(high for _, high, _ in coverage):
            raise ValueError(f"{label}: fully transparent atlas region")
        if alpha[material] == "opaque" and any(low != 255 for low, _, _ in coverage):
            raise ValueError(f"{label}: opaque surface samples atlas transparency or its filter margin")
        if alpha[material] == "glass" and (not any(fractional for _, _, fractional in coverage)
                                           or any(low == 0 for low, _, _ in coverage)):
            raise ValueError(f"{label}: glass needs fractional atlas alpha without clear texels")
        if alpha[material] == "cutout" and any(fractional for _, _, fractional in coverage):
            raise ValueError(f"{label}: cutout needs binary atlas alpha")
        face_normals.append(normals[0])
        for a, b in loop_edges(ids):
            edges[tuple(sorted((a, b)))].append((index, (a, b)))

    validate_topology(name, component, vertices, edges, neighbors, face_normals, volume)
    mesh = Mesh([multiply(vertex, 100) for vertex in vertices], faces)
    return Object.create(name, mesh), surface


def separation(first, second):
    return max(a - d for a, d in zip(first[0], second[1])) > EPSILON or any(
        c - b > EPSILON for b, c in zip(first[1], second[0]))


def coplanar_overlap(first, second):
    """Separate coplanar triangles on their edge axes. Contact along edges is allowed."""
    _, a, axis, _ = first
    _, b, _, _ = second
    length = hypot(*axis)
    if any(abs(dot(axis, subtract(vertex, a[0]))) > EPSILON * length for vertex in b):
        return False
    drop = max(range(3), key=lambda index: abs(axis[index]))
    a, b = ([tuple(value for i, value in enumerate(vertex) if i != drop) for vertex in triangle]
            for triangle in (a, b))
    for triangle in (a, b):
        for p, q in loop_edges(triangle):
            x, y = subtract(q, p)
            length = hypot(x, y)
            if length <= EPSILON:
                continue
            projection_a = [dot((-y, x), vertex) for vertex in a]
            projection_b = [dot((-y, x), vertex) for vertex in b]
            if min(max(projection_a), max(projection_b)) - max(
                    min(projection_a), min(projection_b)) <= EPSILON * length:
                return False
    return True


def reject_coincident_surfaces(surfaces):
    sweep = max(range(3), key=lambda axis: max(row[3][1][axis] for row in surfaces)
                - min(row[3][0][axis] for row in surfaces))
    active = []
    for surface in sorted(surfaces, key=lambda row: row[3][0][sweep]):
        label, _, _, box = surface
        active = [other for other in active if other[3][1][sweep] >= box[0][sweep] - EPSILON]
        for other in active:
            if not separation(box, other[3]) and coplanar_overlap(surface, other):
                raise ValueError(f"{label}: coincident or overlapping coplanar geometry with {other[0]}")
        active.append(surface)


def on_surface(location, surface):
    for _, vertices, axis, box in surface:
        if any(not low - CONTACT_TOLERANCE <= value <= high + CONTACT_TOLERANCE
               for value, low, high in zip(location, *box)):
            continue
        unit = multiply(axis, 1 / hypot(*axis))
        if abs(dot(unit, subtract(location, vertices[0]))) > CONTACT_TOLERANCE:
            continue
        if all(dot(unit, cross(subtract(b, a), subtract(location, a)))
               >= -CONTACT_TOLERANCE * dist(a, b) for a, b in loop_edges(vertices)):
            return True
    return False


def check_mount(name, mount, surface, parent):
    if not isinstance(mount, dict):
        raise ValueError(f"{name}: declare mount.child and mount.parent points on the two surfaces")
    child = point(mount.get("child"), 3, f"{name} child mount")
    anchor = point(mount.get("parent"), 3, f"{name} parent mount")
    clearance = point([mount.get("clearance_m", 0)], 1, f"{name} mount clearance")[0]
    if clearance < 0:
        raise ValueError(f"{name}: mount clearance must be nonnegative")
    if clearance:
        note(mount.get("reason"), f"{name} intentional clearance")
    if (dist(anchor, child) > clearance + CONTACT_TOLERANCE
            or not on_surface(anchor, parent) or not on_surface(child, surface)):
        raise ValueError(f"{name}: floating or misaligned mount; check both attachment points and clearance")


def build_model(spec, references, atlas_image, texture_name):
    atlas = AtlasAlpha(atlas_image)
    if all(low == high for low, high in atlas_image.convert("RGB").getextrema()):
        raise ValueError("supply a detailed exterior atlas; the image has one solid RGB color")
    materials = spec.get("materials")
    if not isinstance(materials, dict) or not materials:
        raise ValueError("declare named atlas materials with an opaque, glass, or cutout alpha policy")
    if any(policy not in ("opaque", "glass", "cutout") for policy in materials.values()):
        raise ValueError("material alpha policies must be opaque, glass, or cutout")
    model = Model.empty()
    indices = {name: index for index, name in enumerate(materials)}
    for name in materials:
        if not name.strip() or any(character in name for character in '"\\\r\n'):
            raise ValueError(f"invalid MQO material name: {name!r}")
        model.materials.append(Material(f'\t"{name}" col(1 1 1 1) dif(0.8) amb(0.6) '
                                        f'emi(0) spc(0) power(5) tex("{texture_name}")\n'))
    components = spec.get("components")
    if (not isinstance(components, list) or not components
            or any(not isinstance(component, dict) for component in components)
            or components[0].get("name") != "$body"):
        raise ValueError("components must start with the explicit $body root")
    names, surfaces, sections = set(), {}, {}
    active_section = None
    orthographic = any(reference.frame is not None for reference in references.values())
    for component in components:
        name = note(component.get("name"), "component name")
        validate_name(name)
        if name.casefold() in names:
            raise ValueError(f"duplicate MQO object name: {name}")
        names.add(name.casefold())
        evidence = component.get("references")
        if (not isinstance(evidence, list) or not evidence or any(
                key not in references or not (references[key].exact
                                              or references[key].shared_component == name)
                for key in evidence)):
            raise ValueError(f"{name}: cite reviewed exact-variant or component-specific reference IDs")
        note(component.get("interpretation"), f"{name} exterior interpretation")
        parent = component.get("parent")
        if name == "$body":
            if parent is not None or "mount" in component:
                raise ValueError("$body is the root component")
            primary = {reference.view for reference in (references[key] for key in evidence)
                       if reference.exact and (reference.frame is not None if orthographic
                                               else reference.kind == "photo")}
            if not primary & {"left", "right"} or not primary - {"left", "right", "other"}:
                raise ValueError("$body needs reviewed side and end, overhead, or three-quarter evidence")
        elif parent not in surfaces:
            raise ValueError(f"{name}: put its named parent component before it")
        if name.startswith("$"):
            if "section" in component:
                raise ValueError(f"{name}: a $-prefixed object starts its own MQO section")
            active_section = name
        elif component.get("section", sections[parent]) != active_section:
            raise ValueError(f"{name}: place the object in its named MQO section before the next $ group")
        obj, surface = build_component(component, name, indices, materials, atlas)
        if parent is not None:
            check_mount(name, component.get("mount"), surface, surfaces[parent])
        surfaces[name] = surface
        sections[name] = active_section
        model.parts.insert(model.end_of_objects(), obj)
    reject_coincident_surfaces([triangle for surface in surfaces.values() for triangle in surface])
    return model
