"""Mesh editing and polygon triangulation in raw MQO coordinates."""
from collections import defaultdict
from itertools import pairwise
from math import cos, dist, floor, isfinite, radians, sin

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
    edges = list(pairwise((*ring, ring[0])))
    for i, (a, b) in enumerate(edges):
        for c, d in edges[i + 1:]:
            if {a, b} & {c, d}:
                continue
            if any(max(points[a][axis], points[b][axis]) < min(points[c][axis], points[d][axis])
                   or max(points[c][axis], points[d][axis]) < min(points[a][axis], points[b][axis])
                   for axis in (0, 1)):
                continue
            ab = sorted((turn(a, b, c), turn(a, b, d)))
            cd = sorted((turn(c, d, a), turn(c, d, b)))
            if ab[0] <= 0 <= ab[1] and cd[0] <= 0 <= cd[1]:
                raise ValueError("polygon outline crosses or touches itself")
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
