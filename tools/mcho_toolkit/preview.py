"""Prepare real MQO geometry for optional Blender background previews."""
from dataclasses import dataclass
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
from .mqo import Model, bounds, triangles
from .variants import Plan

VIEWS = ("front", "rear", "left", "right", "top", "three-quarter")


@dataclass
class Preview:
    label: str
    pieces: list
    atlas: Path | None


def prepare(path, *, vehicle=None, selection=None, section=False, lod=False,
            untextured=False, texture=None):
    if path.suffix.lower() != ".mqo":
        raise ValueError(f"preview requires MQO geometry: {path.name}")
    atlas = texture or (vehicle.texture() if vehicle else None)
    if not untextured and atlas is not None and not atlas.is_file():
        raise ValueError(f"texture is missing: {atlas}. Supply --texture or --untextured")
    if vehicle and not selection:
        pieces = static_pieces(vehicle, lod=lod)
    else:
        model = Model.load(path)
        objects = model.select(selection, section) if selection else model.objects
        pieces = [(Piece(path, obj, model.materials), obj.mesh) for obj in objects]
    return Preview(vehicle.display if vehicle else path.stem, pieces, None if untextured else atlas)


def mesh_data(preview, untextured):
    materials, lookup = [], {}
    vertices, faces, used = [], [], set()
    missing, skipped = set(), 0
    for piece, mesh in preview.pieces:
        offset = len(vertices)
        # MQO Y-up -> Blender Z-up. Preserve handedness and convert to game units.
        vertices.extend((x / 100, -z / 100, y / 100) for x, y, z in mesh.vertices)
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
            key = str(texture.resolve()) if texture else None, color
            if key not in lookup:
                lookup[key] = len(materials)
                materials.append({"texture": key[0], "color": color})
            uv = face.uv if face.uv is not None else (0,) * (2 * len(face.vertices))
            for corners in triangles(range(len(face.vertices))):
                indices = [offset + face.vertices[i] for i in corners]
                used.update(indices)
                faces.append((indices, [(uv[i * 2], 1 - uv[i * 2 + 1]) for i in corners],
                              lookup[key], piece.obj.metadata.get("shading") == "1"))
    if not faces:
        raise ValueError(f"{preview.label}: selection has no renderable MQO faces")
    if not all(isfinite(value) for vertex in vertices for value in vertex):
        raise ValueError(f"{preview.label}: non-finite MQO geometry")
    box = bounds(vertices[i] for i in used)
    return {"label": preview.label, "vertices": vertices, "faces": faces, "materials": materials,
            "bounds": box}, missing, skipped


def render(previews, output, *, views, blender=None, size=480, untextured=False,
           ground=False, ground_y=None, replace=False, icon_size=None,
           reference_overlays=None):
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
        else:
            columns = min(3, len(views))
            rows = (len(views) + columns - 1) // columns
            sheet = Image.new("RGB", (columns * size, len(models) * rows * (size + 24)), "#21262d")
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
        final = directory / "sheet.png"
        sheet.save(final)
        plan = Plan()
        plan.add(output, final.read_bytes(), update=replace)
        plan.commit()
    return sorted(missing_textures), skipped_faces


def render_silhouette_comparison(model_path, references, output, *, replace=False, size=640):
    """Draw static orthographic MQO silhouettes beside reference crops."""
    try:
        from PIL import Image, ImageDraw
    except ImportError as error:
        raise ValueError("silhouette comparisons require Pillow from tools/requirements-dev.txt") from error
    if output.suffix.lower() != ".png":
        raise ValueError("silhouette comparison output must be a .png file")
    if output.exists() and not replace:
        raise ValueError(f"destination already exists: {output}")
    model = Model.load(model_path)
    box = model.bounds()
    if not box:
        raise ValueError("model has no renderable bounds")
    low, high = box
    axis_sets = {
        "left": ((2, 1), "Z/Y"),
        "rear": ((0, 1), "X/Y"),
        "overhead": ((0, 2), "X/Z"),
    }
    views = [view for view in ("left", "rear", "overhead") if view in references]
    if not views:
        raise ValueError("reference comparison requires left, rear, or overhead views")
    sheet = Image.new("RGB", (size, len(views) * size), "#21262d")
    draw = ImageDraw.Draw(sheet)
    for row, view in enumerate(views):
        axes, label = axis_sets[view]
        reference_path = Path(references[view])
        if not reference_path.is_file():
            raise ValueError(f"reference crop is missing: {reference_path}")
        with Image.open(reference_path) as source:
            reference = source.convert("RGB").resize((size, size), Image.Resampling.LANCZOS)
        panel = Image.new("RGB", (size, size), "white")
        pd = ImageDraw.Draw(panel)
        for obj in model.objects:
            mesh = obj.mesh
            for face in mesh.faces:
                if len(face.vertices) not in (3, 4):
                    continue
                points = []
                for index in face.vertices:
                    if not 0 <= index < len(mesh.vertices):
                        continue
                    point = mesh.vertices[index]
                    u = (point[axes[0]] - low[axes[0]]) / (high[axes[0]] - low[axes[0]]) * (size - 40) + 20
                    v = (high[axes[1]] - point[axes[1]]) / (high[axes[1]] - low[axes[1]]) * (size - 40) + 20
                    points.append((round(u), round(v)))
                if len(points) >= 3:
                    pd.polygon(points, fill=(232, 238, 242), outline=(38, 47, 56))
        combined = Image.blend(reference, panel, 0.42)
        sheet.paste(combined, (0, row * size))
        draw.text((12, row * size + 12), f"{view} / {label}", fill="#111827")
    buffer = io.BytesIO()
    sheet.save(buffer, format="PNG")
    plan = Plan()
    plan.add(output, buffer.getvalue(), update=replace)
    plan.commit()
    return output
