"""Prepare real MQO geometry for optional Blender background previews."""
from dataclasses import dataclass, field
import json
from math import isfinite
import io
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory

from .assembly import Piece, static_pieces
from .assets import material_texture
from .inspection import AtlasAlpha
from .mqo import Model, bounds, triangles
from .variants import Plan

VIEWS = ("front", "rear", "left", "right", "top", "three-quarter", "rear-three-quarter")


@dataclass
class Preview:
    label: str
    pieces: list
    atlas: Path | None
    notes: list = field(default_factory=list)
    gun_pose: tuple | None = None


def prepare(path, *, vehicle=None, selection=None, section=False, lod=False,
            untextured=False, texture=None, gun_pose=None):
    if path.suffix.lower() != ".mqo":
        raise ValueError(f"preview requires MQO geometry: {path.name}")
    atlas = texture or (vehicle.texture() if vehicle else None)
    if not untextured and atlas is not None and not atlas.is_file():
        raise ValueError(f"texture is missing: {atlas}. Supply --texture or --untextured")
    notes = []
    if gun_pose is not None and (vehicle is None or selection or lod):
        raise ValueError("gun pose requires a full-detail vehicle ID without an object selection")
    if vehicle and not selection:
        pieces = static_pieces(vehicle, lod=lod, notes=notes, gun_pose=gun_pose)
        if lod:
            notes.append("Authored LOD only. Distance selection and damage fallback require the game.")
    else:
        model = Model.load(path)
        objects = model.select(selection, section) if selection else model.objects
        pieces = [(Piece(path, obj, model.materials), obj.mesh) for obj in objects]
        notes.append("Explicit MQO selection. The vehicle renderer may exclude these objects.")
    if texture:
        notes.append("Using the supplied atlas override.")
    return Preview(vehicle.display if vehicle else path.stem, pieces, None if untextured else atlas,
                   notes, gun_pose)


def mesh_data(preview, untextured):
    from PIL import Image

    materials, lookup, atlases = [], {}, {}
    vertices, faces, used = [], [], set()
    missing, skipped = set(), 0
    for piece, mesh in preview.pieces:
        offset = len(vertices)
        # MQO Y-up -> Blender Z-up. Preserve handedness and convert to game units.
        vertices.extend((x / 100, -z / 100, y / 100) for x, y, z in mesh.vertices)
        draws = []
        for face in mesh.faces:
            if len(face.vertices) == 2 and not face.line_error:
                continue
            if len(face.vertices) > 4 and not face.line_error:
                skipped += 1  # The runtime drops n-gons. Keep preview geometry consistent.
                continue
            if face.line_error or len(face.vertices) not in (3, 4) or any(
                    not 0 <= index < len(mesh.vertices) for index in face.vertices):
                raise ValueError(f"{piece.path.name}:{piece.obj.name} has an invalid face. Run inspect")
            if face.uv is not None and (len(face.uv) != 2 * len(face.vertices)
                                        or not all(map(isfinite, face.uv))):
                raise ValueError(f"{piece.path.name}:{piece.obj.name} has invalid UVs. Run inspect")
            if face.uv is not None and face.raw and not any(
                    token.startswith("M(") for token in face.raw.split()):
                raise ValueError(f"{piece.path.name}:{piece.obj.name} needs M before UV for the loader")
            definition = piece.materials[face.material] if 0 <= face.material < len(piece.materials) else None
            texture, color = preview.atlas, (0.53, 0.57, 0.6, 1)
            if not untextured and not texture and definition:
                attrs = definition.attributes
                rgba = tuple(map(float, attrs.get("col", "").split()))
                if len(rgba) == 4:
                    color = rgba
                texture = material_texture(piece.path, definition.texture)
                if definition.texture and not texture:
                    missing.add(definition.texture)
            texture = str(texture.resolve()) if texture else None
            if texture and texture not in atlases:
                with Image.open(texture) as image:
                    atlases[texture] = AtlasAlpha(image)
            uv = face.uv if face.uv is not None else (0,) * (2 * len(face.vertices))
            for corners in triangles(range(len(face.vertices))):
                indices = [offset + face.vertices[i] for i in corners]
                coords = [(uv[i * 2], uv[i * 2 + 1]) for i in corners]
                alpha = atlases.get(texture)
                if alpha and alpha.fractional is not None:
                    _, high, fractional = alpha.footprint(tuple(k for point in coords for k in point))
                else:
                    high, fractional = 255, False
                draws.append((indices, coords, texture, color, fractional, high))
        # An isolated all-glass triangle is two-sided in the game's glass pass.
        # A reverse-wound pane on the same plane supplies its own inside face.
        winding = set()
        if any(fractional and high < 255 for _, _, _, _, fractional, high in draws):
            for indices, _, _, _, fractional, _ in draws:
                if fractional:
                    points = tuple(vertices[i] for i in indices)
                    winding.add(min(points[i:] + points[:i] for i in range(3)))
        for indices, coords, texture, color, fractional, high in draws:
            two_sided = False
            if fractional and high < 255:
                reverse = tuple(vertices[i] for i in reversed(indices))
                two_sided = min(reverse[i:] + reverse[:i] for i in range(3)) not in winding
            key = texture, color, fractional, two_sided
            if key not in lookup:
                lookup[key] = len(materials)
                materials.append({"texture": texture, "color": color, "fractional": fractional,
                                  "two_sided": two_sided})
            used.update(indices)
            faces.append((indices, [(u, 1 - v) for u, v in coords], lookup[key],
                          piece.obj.metadata.get("shading") == "1"))
    if not faces:
        raise ValueError(f"{preview.label}: selection has no renderable MQO faces")
    if not all(isfinite(value) for vertex in vertices for value in vertex):
        raise ValueError(f"{preview.label}: non-finite MQO geometry")
    box = bounds(vertices[i] for i in used)
    return {"label": preview.label, "vertices": vertices, "faces": faces, "materials": materials,
            "bounds": box}, missing, skipped


def render(previews, output, *, views, blender=None, size=480, untextured=False,
           ground=False, ground_y=None, replace=False, icon_size=None,
           reference_overlays=None, comparison_rows=None, png_metadata=None):
    if output.suffix.lower() != ".png":
        raise ValueError("preview output must have a .png extension")
    if output.exists() and not replace:
        raise ValueError(f"destination already exists: {output}")
    executable = blender or os.environ.get("MCHO_BLENDER") or shutil.which("blender")
    if not executable:
        raise ValueError("Blender is unavailable. Install it or pass --blender PATH")
    if not 96 <= size <= 2048:
        raise ValueError("preview size must be between 96 and 2048 pixels per tile")
    try:
        from PIL import Image, ImageDraw
    except ImportError as error:
        raise ValueError("previews require Pillow from tools/requirements-dev.txt") from error

    models, missing_textures, skipped_faces = [], set(), 0
    for preview in previews:
        model, missing, skipped = mesh_data(preview, untextured)
        models.append(model)
        missing_textures.update(missing)
        skipped_faces += skipped
    box = bounds(point for model in models for point in model["bounds"])
    folder = Path(__file__).resolve().parent
    with TemporaryDirectory(prefix="mcho-preview-") as temporary:
        directory = Path(temporary)
        data = {"assets": models, "views": views, "size": size, "bounds": box,
                "transparent": icon_size is not None,
                "ground": (ground_y if ground_y is not None else box[0][2]) if ground else None}
        job = directory / "job.json"
        job.write_text(json.dumps(data, ensure_ascii=True), encoding="utf-8")
        cmd = [str(executable), "--background", "--factory-startup", "--threads", "4",
               "--python-exit-code", "1", "--python", str(folder / "blender_preview.py"), "--", str(job)]
        log = directory / "blender.log"
        with log.open("wb") as out:
            result = subprocess.run(cmd, cwd=directory, stdout=out, stderr=subprocess.STDOUT,
                                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        if result.returncode:
            raise ValueError("Blender preview failed\n" + "\n".join(
                log.read_text(encoding="utf-8", errors="replace").splitlines()[-12:]))
        if icon_size is not None:
            with Image.open(directory / "0-0.png") as image:
                image = image.convert("RGBA")
                visible = image.getchannel("A").getbbox()
                if not visible:
                    raise ValueError("icon preview was fully transparent")
                image = image.crop(visible)
                image.thumbnail((icon_size - 4, icon_size - 4), getattr(Image, "Resampling", Image).LANCZOS)
                sheet = Image.new("RGBA", (icon_size, icon_size))
                sheet.paste(image, ((icon_size - image.width) // 2, (icon_size - image.height) // 2))
        elif comparison_rows:
            sheet = comparison_sheet(directory, views, comparison_rows, size)
        else:
            columns = min(3, len(views))
            rows = (len(views) + columns - 1) // columns
            content_height = len(models) * rows * (size + 24)
            sheet = Image.new("RGB", (columns * size, content_height + 44), "#21262d")
            draw = ImageDraw.Draw(sheet)
            for i, asset in enumerate(models):
                for j, view in enumerate(views):
                    x, y = j % columns * size, (i * rows + j // columns) * (size + 24)
                    tile = directory / f"{i}-{j}.png"
                    if not tile.is_file():
                        raise ValueError(f"Blender did not produce view {view}")
                    with Image.open(tile) as image:
                        rendered = image.convert("RGBA")
                        overlay = (reference_overlays or {}).get(view)
                        if overlay:
                            overlay_path = Path(overlay)
                            if not overlay_path.is_file():
                                raise ValueError(f"reference overlay is missing: {overlay_path}")
                            with Image.open(overlay_path) as reference:
                                reference = reference.convert("RGBA").resize(rendered.size)
                                rendered = Image.blend(rendered, reference, 0.28)
                        sheet.paste(rendered.convert("RGB"), (x, y))
                    label = f"{asset['label']} / {view}"
                    try:
                        draw.text((x + 8, y + size + 5), label, fill="#e6edf3")
                    except UnicodeEncodeError:
                        draw.text((x + 8, y + size + 5), label.encode("ascii", "replace").decode(),
                                  fill="#e6edf3")
            pose = previews[0].gun_pose
            pose_label = ("neutral pose" if pose is None else
                          f"weapon0 yaw {pose[0]:g}, pitch {pose[1]:g} degrees")
            draw.text((8, content_height + 3), f"Local assets / {pose_label}", fill="#e6edf3")
            draw.text((8, content_height + 16), "Culled faces and atlas alpha" if not untextured
                      else "Culled faces / textures disabled", fill="#e6edf3")
            draw.text((8, content_height + 29), "Live state and game lighting differ", fill="#e6edf3")
        final = directory / "sheet.png"
        sheet.save(final, pnginfo=png_metadata)
        plan = Plan()
        plan.add(output, final.read_bytes(), update=replace)
        plan.commit()
    return sorted(missing_textures), skipped_faces


def comparison_sheet(directory, views, rows, size):
    """Keep selected references next to textured views and registered silhouette diagnostics."""
    from PIL import Image, ImageDraw

    columns = 3 if any(diagnostic is not None for _, _, _, _, diagnostic in rows) else 2
    row_height = size + 44
    sheet = Image.new("RGB", (columns * size, len(rows) * row_height), "#21262d")
    draw = ImageDraw.Draw(sheet)
    for index, (key, view, source, caption, diagnostic) in enumerate(rows):
        y = index * row_height
        with Image.open(directory / f"0-{views.index(view)}.png") as render_image:
            sheet.paste(render_image.convert("RGB"), (size, y))
        for col, image in ((0, source), (2, diagnostic)):
            if image is None:
                continue
            tile = image.convert("RGB")
            tile.thumbnail((size, size), getattr(Image, "Resampling", Image).LANCZOS)
            sheet.paste(tile, (col * size + (size - tile.width) // 2, y + (size - tile.height) // 2))
        draw.text((8, y + size + 4), f"{key} / reference".encode("ascii", "replace").decode(), fill="white")
        draw.text((size + 8, y + size + 4), f"{view} / textured model", fill="white")
        draw.text(((2 if diagnostic is not None else 0) * size + 8, y + size + 4 + 15),
                  caption, fill="white")
    return sheet


SILHOUETTE_AXES = {
    "front": ((0, 1), (1, 1)),
    "rear": ((0, 1), (-1, 1)),
    "left": ((2, 1), (-1, 1)),
    "right": ((2, 1), (1, 1)),
    "overhead": ((2, 0), (-1, -1)),
}


def render_silhouette_comparison(preview, references, output, *, scales=None, replace=False, size=640):
    """Compare neutral assembled geometry with manually selected orthographic crops."""
    try:
        from PIL import Image, ImageDraw
    except ImportError as error:
        raise ValueError("silhouette comparisons require Pillow from tools/requirements-dev.txt") from error
    if output.suffix.lower() != ".png":
        raise ValueError("silhouette comparison output must be a .png file")
    if output.exists() and not replace:
        raise ValueError(f"destination already exists: {output}")
    if size < 160:
        raise ValueError("comparison tiles must be at least 160 pixels wide")
    data, _, _ = mesh_data(preview, untextured=True)
    vertices = [(x, z, -y) for x, y, z in data["vertices"]]
    faces = [indices for indices, _, _, _ in data["faces"]]
    points = [vertices[index] for index in {index for face in faces for index in face}]
    low, high = bounds(points)
    scales = scales or {}
    sheet = Image.new("RGB", (size * 2, len(references) * size), "#ebeff2")
    draw = ImageDraw.Draw(sheet)
    for row, (view, reference_path) in enumerate(references.items()):
        axes, signs = SILHOUETTE_AXES[view]
        model_size = tuple(high[axis] - low[axis] for axis in axes)
        if max(model_size) <= 0:
            raise ValueError(f"{view} model projection is empty")
        with Image.open(reference_path) as source:
            reference = source.convert("RGB")
        px_per_m = scales.get(view)
        margin = 36
        display_span = size - 2 * margin
        if px_per_m is None:
            factor = display_span / max(reference.size)
            model_scale = display_span / max(model_size)
            comparison = "Independent fit, uncalibrated"
        else:
            model_scale = display_span / max(*model_size, *(length / px_per_m for length in reference.size))
            factor = model_scale / px_per_m
            comparison = f"Common scale ({px_per_m:g} px/m source), independent centering"
        reference = reference.resize(tuple(max(1, round(dim * factor)) for dim in reference.size),
                                     Image.Resampling.LANCZOS)
        row_top = row * size
        center_y = row_top + size / 2
        sheet.paste(reference, ((size - reference.width) // 2, round(center_y - reference.height / 2)))
        centers = [(low[axis] + high[axis]) / 2 for axis in axes]
        def project(point):
            horizontal, vertical = [(point[axis] - center) * sign * model_scale
                                    for axis, center, sign in zip(axes, centers, signs)]
            return round(1.5 * size + horizontal), round(center_y - vertical)

        for face in faces:
            draw.polygon([project(vertices[index]) for index in face], fill="#465663")
        draw.text((12, row_top + 12), f"{view.upper()} | reference", fill="#111827")
        draw.text((size + 12, row_top + 12),
                  f"Neutral model | {model_size[0]:.3f} x {model_size[1]:.3f} blocks", fill="#111827")
        draw.text((12, row_top + size - 22), comparison, fill="#111827")
    buffer = io.BytesIO()
    sheet.save(buffer, format="PNG")
    plan = Plan()
    plan.add(output, buffer.getvalue(), update=replace)
    plan.commit()
    return output
