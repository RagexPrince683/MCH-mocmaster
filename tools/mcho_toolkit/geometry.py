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


def cap_triangles(profile):
    """Ear-clip a simple planar loop, preserving its winding."""
    n = (0, 0, 0)
    for a, b in pairwise([*profile, profile[0]]):
        n = add(n, cross(a, b))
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


def loft(sections, *, caps=True, material=-1):
    """Join corresponding vertices in closed profile loops with quads.

    Viewed along the direction of travel, profiles must have normals pointing
    along that direction in ordinary right-hand winding.
    """
    sections = [list(map(tuple, section)) for section in sections]
    if (len(sections) < 2 or len(sections[0]) < 3
            or any(len(s) != len(sections[0]) for s in sections)):
        raise ValueError("loft needs at least two matching closed profiles of three or more points")
    count = len(sections[0])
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
