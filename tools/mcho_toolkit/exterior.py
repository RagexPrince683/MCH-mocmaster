"""Candidate exterior modeling workflow, from reviewed images to staged MQO.

The JSON schema is also displayed by the construct and vehicle-recipe commands.
Coordinates are model-local meters (+Y up, +Z forward). Faces are authored with
outward counterclockwise winding. Python converts them to MQO winding and units.
"""
from dataclasses import dataclass
from hashlib import sha256
import json
from pathlib import Path

from .assembly import Piece
from .blueprints import REPOSITORY_ROOT, _require_pillow
from .exterior_mesh import build_model
from .mqo import Model, triangles
from .preview import Preview, render
from .reference_model import note, select_references
from .variants import Plan


FORMAT = "mcho-exterior-v1"
MINIMUM_SILHOUETTE_IOU = 0.75
SCHEMA = """Exterior recipe (mcho-exterior-v1)
  vehicle: exact variant ID. atlas: local PNG path relative to the recipe.
  materials: {material_name: "opaque" | "glass" | "cutout"}.
  references: [{id, variant, kind, view, inspection, image, crop_px?}].
    Use local images, or reference_package + optional reference_root at recipe level
    and catalogue_id + optional panel_key in place of image. Use original-pixel
    [x, y, width, height] for crop_px. Keep the verified variant and inspection note.
    kind: orthographic, photo, or isometric; views: left, right, front, rear,
    overhead, front-three-quarter, rear-three-quarter, other (photo with camera).
    Perspective rows can override camera with front, rear, left, right, overhead,
    three-quarter, front-right-three-quarter, rear-three-quarter, rear-left-three-quarter.
    For another variant, add shared_component with the exact component name.
    Shared-component views are visual evidence and omit calibration.
    Report blocking source conflicts with conflict. List uncertainties in limitations.
  landmarks: {feature_id: [x, y, z]} in model-local meters.
    For each orthographic reference, include landmarks: {feature_id: [px, py]} in
    crop pixels. Use three noncollinear visible features and link views by shared IDs.
    Include silhouette: [{outline: [[px, py], ...], holes?: [[[px, py], ...]]}]
    or {ink_threshold: 1..254} for a clean closed exterior ink drawing without labels.
  components: [{name, parent?, mount?, references, interpretation, vertices, faces}].
    Start with $body. Put parents before children and keep MQO sections contiguous.
    Unprefixed objects inherit the parent section. Set section to the active
    $-prefixed section for a deliberate override.
    references is a list of image IDs. interpretation records the visible evidence.
    mount: {parent: [x,y,z], child: [x,y,z], clearance_m?, reason?}.
    vertices: [[x,y,z], ...], meters, +Y up and +Z forward. Share vertex indices.
    faces: [{vertices: [indices in outward CCW order], material, uv: [[u,v], ...]}].
    UVs are normalized to the atlas, top-left origin. Use explicit atlas islands.
    For open surfaces supply openings: [{vertices: [boundary loop], reason}] and
    facing: {face: face_index, direction: [outward_x, outward_y, outward_z]}.
  limitations: [unverified features or perspective limitations].

Review and staging
  Run --compare PATH to write the comparison PNG outside the repository.
  Inspect each row and correct the recipe as needed. The PNG contains the candidate ID.
  Supply --review PATH with {developer, decision: "approved", comparison, comparison_sha256,
    references: {reference_id: {notes, discrepancies: [], blocking: false}}}.
  comparison is the PNG path relative to the review file. List remaining discrepancies
  per image. Use --output PATH --apply to stage a new MQO outside the repository.
  Staging approval covers this specific candidate. Production use remains suspended.
"""


@dataclass
class Candidate:
    label: str
    model: Model
    atlas: Path
    references: dict
    identity: str
    notes: list
    diagnostics: dict


def safe_destination(path, suffix):
    path = Path(path).resolve()
    if (path.suffix.lower() != suffix or path.is_relative_to(REPOSITORY_ROOT)
            or any((root / ".git").exists() or (root.name.casefold() == "mcheli"
                   and root.parent.name.casefold() == "assets") for root in path.parents)):
        raise ValueError(f"choose a new {suffix} staging path outside the repository")
    return path


def registered_silhouette(model, reference):
    """Project model triangles into the landmark frame without scaling axes independently."""
    from PIL import Image, ImageChops, ImageDraw

    surfaces = []
    for obj in model.objects:
        mesh = obj.mesh
        vertices = [reference.project(tuple(value / 100 for value in vertex)) for vertex in mesh.vertices]
        surfaces.extend([vertices[i] for i in triangle]
                        for face in mesh.faces for triangle in triangles(face.vertices))
    width, height = reference.image.size
    left = min(0, *(int(p[0]) - 1 for face in surfaces for p in face))
    top = min(0, *(int(p[1]) - 1 for face in surfaces for p in face))
    right = max(width, *(int(p[0]) + 2 for face in surfaces for p in face))
    bottom = max(height, *(int(p[1]) + 2 for face in surfaces for p in face))
    full_size = (right - left, bottom - top)
    if full_size[0] > 4 * width or full_size[1] > 4 * height:
        raise ValueError(f"{reference.key}: model projects far outside the reference; check units and alignment")
    scale = min(1, 1200 / max(full_size))
    size = tuple(max(1, round(length * scale)) for length in full_size)
    reference_mask = Image.new("1", size)
    reference_mask.paste(reference.mask.resize((max(1, round(width * scale)), max(1, round(height * scale))),
                                               getattr(Image, "Resampling", Image).NEAREST).convert("1"),
                         (round(-left * scale), round(-top * scale)))
    model_mask = Image.new("1", size)
    draw = ImageDraw.Draw(model_mask)
    for face in surfaces:
        draw.polygon([((x - left) * scale, (y - top) * scale) for x, y in face], fill=1)
    common = ImageChops.logical_and(reference_mask, model_mask)
    union = ImageChops.logical_or(reference_mask, model_mask)
    score = common.convert("L").histogram()[255] / union.convert("L").histogram()[255]
    diagnostic = Image.new("RGB", size, "#f0f2f4")
    for mask, color in ((reference_mask, "#1e63ac"), (model_mask, "#bc3a21"), (common, "#333943")):
        diagnostic.paste(color, (0, 0, *size), mask)
    return score, diagnostic


def build_candidate(spec, spec_path):
    """Run deterministic validation on an explicitly authored recipe."""
    if not isinstance(spec, dict) or spec.get("format") != FORMAT:
        raise ValueError(f"use an explicit {FORMAT} recipe; see construct --help")
    if "target" in spec:
        raise ValueError("production targets are suspended; supply an external staging path")
    spec_path = Path(spec_path).resolve()
    mode, references = select_references(spec, spec_path.parent)
    limitations = spec.get("limitations")
    if not isinstance(limitations, list):
        raise ValueError("provide a limitations array for missing views or unverified exterior details")
    limitations = [note(value, "limitation") for value in limitations]
    atlas = (spec_path.parent / note(spec.get("atlas"), "atlas path")).resolve()
    if atlas.suffix.lower() != ".png" or any(c in atlas.name for c in '"\\\r\n'):
        raise ValueError("the exterior atlas must be a PNG with an MQO-compatible filename")
    atlas_bytes = atlas.read_bytes()
    _require_pillow()
    from PIL import Image
    from io import BytesIO

    with Image.open(BytesIO(atlas_bytes)) as image:
        if image.format != "PNG" or image.width * image.height > 40_000_000:
            raise ValueError("supply a PNG atlas within the 40-megapixel processing limit")
        model = build_model(spec, references, image, atlas.name)
    serialized = model.to_bytes()
    model = Model(serialized)
    digest = sha256(json.dumps(spec, sort_keys=True, separators=(",", ":")).encode())
    digest.update(serialized)
    digest.update(sha256(atlas_bytes).digest())
    diagnostics = {}
    for key, reference in references.items():
        digest.update(bytes.fromhex(reference.digest))
        digest.update(sha256(reference.image.tobytes()).digest())
        if reference.frame is not None:
            digest.update(repr(reference.frame).encode())
            digest.update(sha256(reference.mask.tobytes()).digest())
            diagnostics[key] = registered_silhouette(model, reference)
    covered = {reference.view for reference in references.values() if reference.exact}
    missing = [view for view in ("front", "rear", "left", "right", "overhead") if view not in covered]
    notes = [mode, f"Candidate: {digest.hexdigest()}",
             f"MQO: {len(model.objects)} objects, {sum(len(obj.mesh.faces) for obj in model.objects)} faces",
             f"Atlas: {atlas}", "Missing exact-variant views: " + (", ".join(missing) or "none")]
    for key, (score, _) in diagnostics.items():
        notes.append(f"{key}: registered silhouette intersection/union {score:.1%}"
                     + ("; resolve the mismatch before staging" if score < MINIMUM_SILHOUETTE_IOU else ""))
    notes.extend(f"Limitation: {value}" for value in limitations)
    notes.append("Production use remains suspended. Developer visual approval is required for staging.")
    return Candidate(spec["vehicle"], model, atlas, references, digest.hexdigest(), notes, diagnostics)


def compare_candidate(candidate, output, *, blender=None, size=480):
    from PIL.PngImagePlugin import PngInfo

    output = safe_destination(output, ".png")
    preview = Preview(candidate.label,
                      [(Piece(output, obj, candidate.model.materials), obj.mesh)
                       for obj in candidate.model.objects], candidate.atlas)
    rows = []
    for key, ref in candidate.references.items():
        score, diagnostic = candidate.diagnostics.get(key, (None, None))
        if score is not None:
            caption = f"{score:.1%} overlap / blue: reference / red: model"
        elif ref.shared_component:
            caption = f"Shared component / {ref.shared_component}"
        else:
            caption = "Perspective / visual interpretation"
        rows.append((key, ref.camera, ref.image, caption, diagnostic))
    metadata = PngInfo()
    metadata.add_text("mcho_candidate", candidate.identity)
    views = tuple(dict.fromkeys(row[1] for row in rows))
    render([preview], output, views=views, blender=blender, size=size,
           comparison_rows=rows, png_metadata=metadata)
    return sha256(output.read_bytes()).hexdigest()


def plan_candidate_export(candidate, output, review_path):
    """Require a current comparison and a developer decision for every selected image."""
    from io import BytesIO
    from PIL import Image

    output = safe_destination(output, ".mqo")
    if review_path is None:
        raise ValueError("render and inspect --compare output, then supply the developer's --review")
    review = json.loads(review_path.read_text(encoding="utf-8"))
    if not isinstance(review, dict):
        raise ValueError("developer review must be a JSON object")
    note(review.get("developer"), "developer reviewer")
    if review.get("decision") != "approved":
        raise ValueError("staging needs an explicit developer approval")
    comparison = review_path.parent / note(review.get("comparison"), "comparison PNG path")
    image_bytes = comparison.read_bytes()
    if sha256(image_bytes).hexdigest() != review.get("comparison_sha256"):
        raise ValueError("review does not identify the exact comparison PNG by SHA-256")
    with Image.open(BytesIO(image_bytes)) as image:
        if image.format != "PNG" or image.info.get("mcho_candidate") != candidate.identity:
            raise ValueError("comparison belongs to a different candidate; render and review the current geometry")
    failing = [key for key, (score, _) in candidate.diagnostics.items() if score < MINIMUM_SILHOUETTE_IOU]
    if failing:
        raise ValueError("resolve registered silhouette discrepancies before staging: " + ", ".join(failing))
    records = review.get("references")
    if not isinstance(records, dict) or records.keys() != candidate.references.keys():
        raise ValueError("review must cover each reference shown in the comparison")
    notes = list(candidate.notes)
    for key, entry in records.items():
        if not isinstance(entry, dict):
            raise ValueError(f"{key}: supply a written reference comparison record")
        notes.append(f"{key}: {note(entry.get('notes'), 'visual comparison notes')}")
        if entry.get("blocking") is not False:
            raise ValueError(f"{key}: resolve blocking discrepancies before staging")
        discrepancies = entry.get("discrepancies")
        if not isinstance(discrepancies, list):
            raise ValueError(f"{key}: list remaining discrepancies, or use an empty array")
        notes.extend(f"{key} remaining discrepancy: {note(value, 'discrepancy')}" for value in discrepancies)
    plan = Plan(notes=notes)
    plan.add(output, candidate.model.to_bytes())
    return plan
