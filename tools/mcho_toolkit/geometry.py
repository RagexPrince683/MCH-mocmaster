"""Mesh operations in raw MQO coordinates. Construction takes explicit profiles."""
from collections import defaultdict
from itertools import pairwise
from math import cos, dist, floor, isfinite, radians, sin, tau

from .mqo import Face, Mesh


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def subtract(a, b):
    return tuple(x - y for x, y in zip(a, b))


def multiply(vector, factor):
    return tuple(value * factor for value in vector)


def cross(a, b):
    x, y, z = a
    u, v, w = b
    return y * w - z * v, z * u - x * w, x * v - y * u


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def normal(a, b, c):
    # MQO records clockwise faces. The runtime uses the opposite order.
    return cross(subtract(c, a), subtract(b, a))


def transform(mesh, *, move=(0, 0, 0), rotate=(0, 0, 0), scale=(1, 1, 1),
              pivot=(0, 0, 0), reverse=False):
    """Scale about pivot, rotate X/Y/Z in degrees, then translate."""
    if not all(isfinite(value) for value in (*move, *rotate, *scale, *pivot)) or 0 in scale:
        raise ValueError("transforms require finite values and nonzero scales")
    turns = [(cos(radians(angle)), sin(radians(angle))) for angle in rotate]
    vertices = []
    for point in mesh.vertices:
        point = [a * b for a, b in zip(subtract(point, pivot), scale)]
        for axis, (c, s) in enumerate(turns):
            i, j = (axis + 1) % 3, (axis + 2) % 3
            point[i], point[j] = c * point[i] - s * point[j], s * point[i] + c * point[j]
        vertices.append(add(add(point, pivot), move))
    flip = (sum(value < 0 for value in scale) % 2 == 1) ^ reverse
    return Mesh(vertices, [face.edited(reverse=True) for face in mesh.faces] if flip else list(mesh.faces))


def mirror(mesh, axis, plane=0):
    scale = [1, 1, 1]
    pivot = [0, 0, 0]
    scale[axis], pivot[axis] = -1, plane
    return transform(mesh, scale=scale, pivot=pivot)


def merge(meshes):
    vertices, faces = [], []
    for mesh in meshes:
        offset = len(vertices)
        for face in mesh.faces:
            if any(not 0 <= index < len(mesh.vertices) for index in face.vertices):
                raise ValueError("repair invalid vertex indices before merging")
            faces.append(face.edited(vertices=[index + offset for index in face.vertices]))
        vertices.extend(mesh.vertices)
    return Mesh(vertices, faces)


def place(mesh, offsets):
    return merge(transform(mesh, move=offset) for offset in offsets)


def remap_uv(mesh, scale=(1, 1), offset=(0, 0)):
    faces = []
    for face in mesh.faces:
        if face.uv is None:
            faces.append(face)
        else:
            faces.append(face.edited(uv=[value * scale[i % 2] + offset[i % 2]
                                         for i, value in enumerate(face.uv)]))
    return Mesh(list(mesh.vertices), faces)


def project_uv(mesh, axes=(0, 1), region=(0, 0, 1, 1)):
    if len(set(axes)) != 2:
        raise ValueError("UV projection requires two distinct axes")
    if not mesh.vertices:
        return mesh
    lo, hi = mesh.bounds()
    u, v, width, height = region
    values = [(u + (point[axes[0]] - lo[axes[0]]) / (hi[axes[0]] - lo[axes[0]] or 1) * width,
               v + (point[axes[1]] - lo[axes[1]]) / (hi[axes[1]] - lo[axes[1]] or 1) * height)
              for point in mesh.vertices]
    return Mesh(list(mesh.vertices), [face.edited(uv=[uv for index in face.vertices for uv in values[index]])
                                      for face in mesh.faces])


def profile_normal(profile):
    """Return the right-hand area normal of a closed loop."""
    origin = profile[0]
    n = (0, 0, 0)
    for a, b in pairwise([*profile, origin]):
        n = add(n, cross(subtract(a, origin), subtract(b, origin)))
    return n


def cap_triangles(profile):
    """Ear-clip a simple planar loop, preserving its winding."""
    n = profile_normal(profile)
    drop = max(range(3), key=lambda i: abs(n[i]))
    if abs(n[drop]) < 1e-12:
        raise ValueError("cap has zero area")
    if any(abs(dot(n, subtract(point, profile[0]))) > dist(n, (0, 0, 0)) * 1e-6
           for point in profile):
        raise ValueError("caps must be planar")
    axes = [i for i in range(3) if i != drop]
    points = [tuple(p[i] for i in axes) for p in profile]

    def turn(a, b, c):
        x, y = subtract(points[b], points[a])
        u, v = subtract(points[c], points[a])
        return (x * v - y * u) * (1 if n[drop] * (-1 if drop == 1 else 1) > 0 else -1)

    ring = list(range(len(points)))
    while len(ring) > 3:
        for i, b in enumerate(ring):
            a, c = ring[i - 1], ring[(i + 1) % len(ring)]
            if turn(a, b, c) <= 1e-12:
                continue
            if any(min(turn(a, b, p), turn(b, c, p), turn(c, a, p)) >= -1e-12
                   for p in ring if p not in (a, b, c)):
                continue
            yield a, b, c
            del ring[i]
            break
        else:
            raise ValueError("cap profile must be simple and have nondegenerate corners")
    yield tuple(ring)


def framed_panel(outline, opening, corners, *, material=-1):
    """Triangulate a planar surround between matching outline and opening corners.

    Both loops use MQO winding. Each opening corner maps to the corresponding
    increasing index in the outline. Extra outline vertices follow the panel profile.
    """
    outline, opening = list(map(tuple, outline)), list(map(tuple, opening))
    if (len(opening) < 3 or len(opening) != len(corners)
            or list(corners) != sorted(set(corners))
            or not 0 <= corners[0] <= corners[-1] < len(outline)):
        raise ValueError("panel needs ordered outline indices for every opening corner")
    vertices = outline + opening
    faces = []
    for i, start in enumerate(corners):
        j = (i + 1) % len(corners)
        end = corners[j] + (len(outline) if j == 0 else 0)
        panel = [k % len(outline) for k in range(start, end + 1)]
        panel.extend((len(outline) + j, len(outline) + i))
        for tri in cap_triangles([vertices[k] for k in panel]):
            faces.append(Face(tuple(panel[k] for k in tri), material))
    return Mesh(vertices, faces)


def loft(sections, *, caps=True, material=-1):
    """Join corresponding vertices in closed profile loops with quads.

    Accept either consistent loop winding, including reflected profiles.
    Corresponding sections must keep their corners in the same order.
    """
    sections = [list(map(tuple, section)) for section in sections]
    if (len(sections) < 2 or len(sections[0]) < 3
            or any(len(s) != len(sections[0]) for s in sections)):
        raise ValueError("loft needs at least two matching closed profiles of three or more points")
    count = len(sections[0])
    normals = [profile_normal(section) for section in sections]
    signs = set()
    for row, (start, end) in enumerate(pairwise(sections)):
        advance = tuple(sum(b[i] - a[i] for a, b in zip(start, end)) / count
                        for i in range(3))
        for n in normals[row:row + 2]:
            projection = dot(n, advance)
            tolerance = 1e-9 * dist(n, (0, 0, 0)) * dist(advance, (0, 0, 0))
            if abs(projection) <= tolerance:
                if caps:
                    raise ValueError("capped loft sections must advance along their profile normals")
            else:
                signs.add(projection > 0)
    if len(signs) > 1:
        raise ValueError("loft sections have inconsistent winding or reverse direction")
    if signs == {False}:
        sections = [[loop[0], *reversed(loop[1:])] for loop in sections]
    faces = []
    for row in range(len(sections) - 1):
        for i in range(count):
            j = (i + 1) % count
            a, b = row * count, (row + 1) * count
            faces.append(Face((a + i, b + i, b + j, a + j), material))
    if caps:
        last = (len(sections) - 1) * count
        faces.extend(Face(tri, material) for tri in cap_triangles(sections[0]))
        faces.extend(Face(tuple(last + i for i in reversed(tri)), material)
                     for tri in cap_triangles(sections[-1]))
    return Mesh([point for loop in sections for point in loop], faces)


def extrude(profile, offset, **kwargs):
    profile = list(profile)
    return loft([profile, [add(point, offset) for point in profile]], **kwargs)


def bezier_surface(rows, u_steps, v_steps, *, material=-1):
    """Sample a rectangular tensor-product Bezier control net."""
    if (len(rows) < 2 or len(rows[0]) < 2 or min(u_steps, v_steps) < 1
            or any(len(row) != len(rows[0]) for row in rows)):
        raise ValueError("surface needs a rectangular control net and positive subdivisions")

    def curve(points, t):
        while len(points) > 1:
            points = [add(multiply(a, 1 - t), multiply(b, t)) for a, b in pairwise(points)]
        return tuple(points[0])

    vertices = [curve([curve(row, u / u_steps) for row in rows], v / v_steps)
                for v in range(v_steps + 1) for u in range(u_steps + 1)]
    stride = u_steps + 1
    faces = [Face((i, i + stride, i + stride + 1, i + 1), material)
             for i in range(v_steps * stride) if i % stride != u_steps]
    return Mesh(vertices, faces)


def bevel(profile, height, inset, *, material=-1):
    """Extrude a convex CCW XY profile along +Z with an inset on each end."""
    profile = list(map(tuple, profile))
    if len(profile) < 3 or not 0 < inset < height / 2:
        raise ValueError("bevel needs a convex loop and an inset less than half the height")
    edges = []
    for a, b in pairwise([*profile, profile[0]]):
        dx, dy = subtract(b, a)
        length = dist(a, b)
        if not length:
            raise ValueError("bevel requires distinct corners")
        n = (-dy / length, dx / length)
        edges.append((n, dot(n, a)))
    inner = []
    for i, (n, d) in enumerate(edges):
        prev, old = edges[i - 1]
        det = prev[0] * n[1] - prev[1] * n[0]
        if det <= 1e-9 or any(dot(n, point) < d - 1e-8 for point in profile):
            raise ValueError("bevel profile must be convex and counterclockwise")
        inner.append(((n[1] * (old + inset) - prev[1] * (d + inset)) / det,
                      (prev[0] * (d + inset) - n[0] * (old + inset)) / det))
    if any(dot(n, point) < d + inset - 1e-8 for n, d in edges for point in inner):
        raise ValueError("bevel inset exceeds the profile")
    return loft([[(x, y, z) for x, y in loop] for loop, z in
                 ((inner, 0), (profile, inset), (profile, height - inset), (inner, height))],
                material=material)


def wheel(center, width, rings, *, segments=24, material=-1):
    """Build an X-axis wheel from (fraction of width, radius) profile rings."""
    if (segments < 3 or width <= 0 or len(rings) < 2
            or any(radius <= 0 for _, radius in rings)
            or any(a[0] >= b[0] for a, b in pairwise(rings))):
        raise ValueError("wheel requires positive radii and axially ordered profile rings")
    profiles = [[add(center, (width * fraction, radius * cos(tau * i / segments),
                              radius * sin(tau * i / segments))) for i in range(segments)]
                for fraction, radius in rings]
    return loft(profiles, material=material)


def hull2(points):
    def half(sequence):
        out = []
        for point in sequence:
            while len(out) >= 2:
                x, y = subtract(out[-1], out[-2])
                u, v = subtract(point, out[-2])
                if x * v - y * u > 0:
                    break
                out.pop()
            out.append(point)
        return out[:-1]

    points = sorted(set(points))
    return half(points) + half(reversed(points))


def track(wheels, x, width, thickness, *, clearance=0, segments=24, material=-1):
    """Make a continuous static track band around (Y, Z, radius) road wheels."""
    if (not wheels or min(width, thickness) <= 0 or clearance < 0 or segments < 8
            or any(radius <= 0 for _, _, radius in wheels)):
        raise ValueError("track needs positive wheel radii, width and thickness")
    loop = hull2((y + (r + clearance + thickness) * cos(i * tau / segments),
                  z + (r + clearance + thickness) * sin(i * tau / segments))
                 for y, z, r in wheels for i in range(segments))
    # Intersect adjacent inward-offset supporting lines for constant band thickness.
    inner = []
    for i, point in enumerate(loop):
        a = subtract(point, loop[i - 1])
        b = subtract(loop[(i + 1) % len(loop)], point)
        na = multiply((-a[1], a[0]), 1 / dist(a, (0, 0)))
        nb = multiply((-b[1], b[0]), 1 / dist(b, (0, 0)))
        inner.append(add(point, multiply(add(na, nb), thickness / (1 + dot(na, nb)))))
    if any(dot(subtract(inner[(i + 1) % len(loop)], inner[i]),
               subtract(loop[(i + 1) % len(loop)], point)) <= 0
           for i, point in enumerate(loop)):
        raise ValueError("track thickness collapses its inner loop")
    vertices = [(x + dx, y, z) for dx, rim in
                ((-width / 2, loop), (width / 2, loop), (width / 2, inner), (-width / 2, inner))
                for y, z in rim]
    count = len(loop)
    faces = [Face((row * count + i, next_row * count + i,
                   next_row * count + j, row * count + j), material)
             for row in range(4) for next_row in [(row + 1) % 4]
             for i in range(count) for j in [(i + 1) % count]]
    return Mesh(vertices, faces)


def detailed_plate(corners, thickness, inset=0, *, material=-1):
    """Create a layered armor plate from explicit, ordered 3D corners."""
    plate = [tuple(map(float, point)) for point in corners]
    if len(plate) < 3 or not isfinite(thickness) or thickness <= 0:
        raise ValueError("detailed_plate needs at least three corners and positive thickness")
    if inset < 0 or inset >= thickness:
        raise ValueError("plate inset must be nonnegative and smaller than thickness")
    normal_vector = normal(*plate[:3])
    length = dist(normal_vector, (0, 0, 0))
    if length <= 1e-12:
        raise ValueError("detailed_plate corners must not be collinear")
    offset = multiply(normal_vector, thickness / length)
    inner = [add(point, offset) for point in plate]
    plate.reverse()
    inner.reverse()
    profiles = [plate]
    if inset:
        profiles.append([add(point, multiply(normal_vector, inset / length)) for point in plate])
    return loft([*profiles, inner], material=material)


def recessed_surface(profile, recess, *, material=-1):
    """Create a surface with a recessed inset profile or an axial recess depth."""
    profile = [tuple(map(float, point)) for point in profile]
    if len(profile) < 3:
        raise ValueError("recessed_surface needs an outer profile")
    normal_vector = normal(*profile[:3])
    length = dist(normal_vector, (0, 0, 0))
    if length <= 1e-12:
        raise ValueError("recessed_surface profile must have area")
    if isinstance(recess, (int, float)):
        if recess <= 0:
            raise ValueError("recess depth must be positive")
        depth = recess
    elif isinstance(recess, dict):
        inset = recess.get("points")
        if not isinstance(inset, list) or len(inset) < 3:
            raise ValueError("recess inset requires at least three points")
        inset = [tuple(map(float, point)) for point in inset]
        depth = float(recess.get("depth", 0.1))
        if depth <= 0:
            raise ValueError("recess depth must be positive")
        outer = extrude(profile, multiply(normal_vector, depth / length), material=material)
        inner = extrude(inset, multiply(normal_vector, depth * 0.5 / length), material=material)
        return merge((outer, inner))
    else:
        raise ValueError("recess must be a positive depth or an inset object")
    return extrude(profile, multiply(normal_vector, depth / length), material=material)


def curved_surface(control_rows, u_steps, v_steps, *, material=-1):
    """Alias for an explicit Bezier curved shell or armor surface."""
    return bezier_surface(control_rows, u_steps, v_steps, material=material)


def hatch(center, radius, depth, *, segments=24, material=-1):
    """Create a detailed circular hatch component with a raised rim."""
    cx, cy, cz = center
    if radius <= 0 or depth < 0 or segments < 8:
        raise ValueError("hatch needs positive radius, nonnegative depth, and at least 8 segments")
    outer = [(cx + radius * cos(tau * i / segments),
              cy + radius * sin(tau * i / segments), cz) for i in range(segments)]
    inner = [(cx + radius * 0.82 * cos(tau * i / segments),
              cy + radius * 0.82 * sin(tau * i / segments), cz + depth) for i in range(segments)]
    mesh = loft([outer, inner], caps=depth > 0, material=material)
    if depth == 0:
        # The flat hatch has an upward rim and one upward center.
        mesh.faces.extend(Face(tuple(segments + i for i in reversed(tri)), material)
                          for tri in cap_triangles(inner))
    return mesh


def grille(center, width, height, depth, bars, *, vertical=True, material=-1):
    """Create a grille as separate modeled bars, preserving openings."""
    cx, cy, cz = center
    if min(width, height, depth) <= 0 or bars < 1:
        raise ValueError("grille needs positive dimensions and at least one bar")
    meshes = []
    if vertical:
        step = width / (bars + 1)
        for i in range(1, bars + 1):
            x = cx - width / 2 + i * step
            meshes.append(extrude(((x - 0.015, cy - height / 2, cz),
                                   (x + 0.015, cy - height / 2, cz),
                                   (x + 0.015, cy + height / 2, cz),
                                   (x - 0.015, cy + height / 2, cz)),
                                  (0, 0, depth), material=material))
    else:
        step = height / (bars + 1)
        for i in range(1, bars + 1):
            y = cy - height / 2 + i * step
            meshes.append(extrude(((cx - width / 2, y - 0.015, cz),
                                   (cx + width / 2, y - 0.015, cz),
                                   (cx + width / 2, y + 0.015, cz),
                                   (cx - width / 2, y + 0.015, cz)),
                                  (0, 0, depth), material=material))
    return merge(meshes)


def gun_mount(center, length, width, height, *, pivot=(0, 0, 0), material=-1):
    """Create a reference-facing gun shield and mounting block."""
    cx, cy, cz = center
    shield = extrude(((cx - width / 2, cy, cz),
                      (cx + width / 2, cy, cz),
                      (cx + width / 2, cy + height, cz),
                      (cx - width / 2, cy + height, cz)),
                     (0, 0, 0.12), material=material)
    receiver = extrude(((cx - width * 0.25, cy + height * 0.35, cz),
                        (cx + width * 0.25, cy + height * 0.35, cz),
                        (cx + width * 0.25, cy + height * 0.65, cz),
                        (cx - width * 0.25, cy + height * 0.65, cz)),
                       (0, 0, length), material=material)
    return merge((shield, receiver))


def suspension(center, wheel_positions, wheel_radius, width, *, arm_width=0.08,
               arm_depth=0.12, material=-1):
    """Create a layered road-wheel/suspension assembly from explicit wheel centers."""
    cx, cy, cz = center
    if wheel_radius <= 0 or width <= 0 or arm_width <= 0 or arm_depth <= 0:
        raise ValueError("suspension needs positive wheel, width, and arm dimensions")
    if not isinstance(wheel_positions, (list, tuple)) or not wheel_positions:
        raise ValueError("suspension needs at least one wheel position")
    meshes = []
    for position in wheel_positions:
        if not isinstance(position, (list, tuple)) or len(position) not in (2, 3):
            raise ValueError("wheel positions must be Y/Z or X/Y/Z points")
        point = tuple(map(float, position))
        if len(point) == 2:
            wheel_y, wheel_z = point
            wheel_x = cx
        else:
            wheel_x, wheel_y, wheel_z = point
        wheel_mesh = wheel((wheel_x, wheel_y, wheel_z), width,
                           ((-0.5, wheel_radius), (0.5, wheel_radius)),
                           segments=24, material=material)
        meshes.append(wheel_mesh)
        arm_profile = ((wheel_x - arm_width / 2, cy - arm_depth / 2, cz),
                       (wheel_x + arm_width / 2, cy - arm_depth / 2, cz),
                       (wheel_x + arm_width / 2, wheel_y, wheel_z),
                       (wheel_x - arm_width / 2, wheel_y, wheel_z))
        meshes.append(extrude(arm_profile, (0, 0, arm_depth), material=material))
    return merge(meshes)


def reindex(mesh, mapping, *, drop_collapsed):
    vertices, compact, faces = [], {}, []
    for face in mesh.faces:
        if face.line_error or any(not 0 <= index < len(mesh.vertices) for index in face.vertices):
            raise ValueError("repair invalid faces before editing topology")
        indexes = [mapping[i] for i in face.vertices]
        if len(set(indexes)) != len(indexes):
            if drop_collapsed:
                continue
            raise ValueError("welding would collapse a face")
        for i in indexes:
            if i not in compact:
                compact[i] = len(vertices)
                vertices.append(mesh.vertices[i])
        faces.append(face.edited(vertices=[compact[i] for i in indexes]))
    return Mesh(vertices, faces)


def weld(mesh, tolerance=0, *, drop_collapsed=False):
    """Weld vertices within a distance of a retained representative. UVs are per face."""
    if not isfinite(tolerance) or tolerance < 0:
        raise ValueError("weld tolerance must be finite and nonnegative")
    mapping, buckets = [], defaultdict(list)
    for i, point in enumerate(mesh.vertices):
        cell = tuple(floor(v / tolerance) for v in point) if tolerance else point
        if tolerance:
            x, y, z = cell
            neighbors = ((x + a, y + b, z + c) for a in (-1, 0, 1)
                         for b in (-1, 0, 1) for c in (-1, 0, 1))
        else:
            neighbors = [cell]
        twin = next((j for key in neighbors for j in buckets.get(key, ())
                     if dist(point, mesh.vertices[j]) <= tolerance), None)
        if twin is None:
            buckets[cell].append(i)
        mapping.append(i if twin is None else twin)
    return reindex(mesh, mapping, drop_collapsed=drop_collapsed)


def simplify(mesh, tolerance=1e-6):
    """Remove redundant interior vertices of planar, uniformly mapped triangle fans."""
    if not isfinite(tolerance) or tolerance < 0:
        raise ValueError("simplification tolerance must be finite and nonnegative")
    incident = defaultdict(list)
    for i, face in enumerate(mesh.faces):
        for v in face.vertices:
            incident[v].append(i)
    removed, replacements = set(), []
    for center, indexes in incident.items():
        if len(indexes) < 3 or removed.intersection(indexes):
            continue
        faces = [mesh.faces[i] for i in indexes]
        if any(len(f.vertices) != 3 or f.extras or f.line_error or f.material != faces[0].material
               or f.uv != None and len(f.uv) != 6 for f in faces):
            continue
        # Consistent directed edges identify a closed, consistently wound fan.
        edges, uvs = {}, {}
        for f in faces:
            start = f.vertices.index(center)
            a, b = f.vertices[(start + 1) % 3], f.vertices[(start + 2) % 3]
            if a in edges or any(i < 0 or i >= len(mesh.vertices) for i in f.vertices):
                break
            edges[a] = b
            for corner, v in enumerate(f.vertices):
                uv = f.uv[2 * corner:2 * corner + 2] if f.uv is not None else None
                if v in uvs and uvs[v] != uv:
                    break
                uvs[v] = uv
            else:
                continue
            break
        else:
            ring = [next(iter(edges))]
            while edges.get(ring[-1]) in edges and edges[ring[-1]] not in ring:
                ring.append(edges[ring[-1]])
            if len(ring) != len(edges) or edges[ring[-1]] != ring[0]:
                continue
            origin = mesh.vertices[center]
            a, b = (subtract(mesh.vertices[v], origin) for v in ring[:2])
            plane = cross(a, b)
            area2 = dot(plane, plane)
            if area2 <= 1e-20:
                continue
            for p, q in pairwise([*ring, ring[0]]):
                c = subtract(mesh.vertices[p], origin)
                d = subtract(mesh.vertices[q], origin)
                if (abs(dot(plane, c)) > tolerance * area2 ** 0.5
                        or dot(plane, cross(c, d)) <= 0):
                    break
                if uvs[center] is not None:
                    if uvs[p] is None or uvs[ring[0]] is None or uvs[ring[1]] is None:
                        break
                    s, t = dot(cross(c, b), plane) / area2, dot(cross(a, c), plane) / area2
                    u0 = uvs[center]
                    predicted = add(u0, add(multiply(subtract(uvs[ring[0]], u0), s),
                                            multiply(subtract(uvs[ring[1]], u0), t)))
                    if dist(predicted, uvs[p]) > 1e-7:
                        break
            else:
                try:
                    triangles = list(cap_triangles([mesh.vertices[v] for v in ring]))
                except ValueError:
                    continue
                for tri in triangles:
                    ids = tuple(ring[i] for i in tri)
                    uv = tuple(value for i in ids for value in uvs[i]) if uvs[center] is not None else None
                    replacements.append(Face(ids, faces[0].material, uv))
                removed.update(indexes)
    faces = [face for i, face in enumerate(mesh.faces) if i not in removed] + replacements
    if not removed:
        return mesh
    return reindex(Mesh(mesh.vertices, faces), range(len(mesh.vertices)), drop_collapsed=False)
