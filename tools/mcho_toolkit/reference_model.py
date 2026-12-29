"""Select reviewed references and align exterior panels in model coordinates."""
from dataclasses import dataclass
from hashlib import sha256
import json
from math import dist, isfinite

from .blueprints import (DRAWING_TYPES, _crop_image, _open_image,
                         _original_reference, _require_pillow)
from .preview import SILHOUETTE_AXES


def _finite_point(value, label):
    if not isinstance(value, (list, tuple)) or len(value) not in (2, 3):
        raise ValueError(f"{label} must be a 2D or 3D point")
    point = tuple(float(item) for item in value)
    if not all(isfinite(item) for item in point):
        raise ValueError(f"{label} contains a non-finite coordinate")
    return point


def reference_profile(reference, profile_id):
    """Select a named component profile; no profile is fabricated if absent."""
    if not isinstance(reference, dict):
        raise ValueError("reference must be a JSON object")
    profiles = reference.get("profiles") or {}
    if not isinstance(profiles, dict):
        raise ValueError("reference profiles must be a JSON object")
    profile = profiles.get(profile_id)
    if not isinstance(profile, dict):
        return None
    points = profile.get("points")
    if not isinstance(points, list) or len(points) < 3:
        raise ValueError(f"reference profile {profile_id!r} has no complete 2D/3D point loop")
    profile = dict(profile)
    profile["points"] = [_finite_point(point, f"{profile_id} profile point") for point in points]
    profile["id"] = profile_id
    return profile


def component_attachment(reference, component_id):
    if not isinstance(reference, dict):
        raise ValueError("reference must be a JSON object")
    attachments = reference.get("attachments") or {}
    if not isinstance(attachments, dict):
        return None
    entry = attachments.get(component_id)
    if not isinstance(entry, dict):
        return None
    for key in ("parent", "point", "axis"):
        if key not in entry:
            raise ValueError(f"attachment {component_id!r} requires {key}")
    return {
        "component": component_id,
        "parent": str(entry["parent"]),
        "point": _finite_point(entry["point"], f"{component_id} attachment point"),
        "axis": _finite_point(entry["axis"], f"{component_id} attachment axis"),
        "constraints": entry.get("constraints") or [],
    }


PHOTO_VIEWS = ("left", "right", "front", "rear", "overhead", "front-three-quarter",
               "rear-three-quarter", "other")
VIEW_ORDER = {view: rank for rank, views in enumerate(
    (("left", "right"), ("front",), ("rear",), ("overhead",), ("front-three-quarter",),
     ("rear-three-quarter",), ("other",))) for view in views}
RENDER_VIEWS = {"overhead": "overhead", "front-three-quarter": "three-quarter"}
REFERENCE_CAMERAS = {"front", "rear", "left", "right", "overhead", "three-quarter",
                     "front-right-three-quarter", "rear-three-quarter", "rear-left-three-quarter"}


def point(values, size, label):
    if (not isinstance(values, (list, tuple)) or len(values) != size
            or not all(type(value) in (int, float) and isfinite(value) for value in values)):
        raise ValueError(f"{label} requires {size} finite numbers")
    return tuple(values)


def note(value, label):
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{label} requires a written explanation")
    return value.strip()


@dataclass
class ExteriorReference:
    key: str
    kind: str
    view: str
    camera: str
    image: object
    digest: str
    exact: bool
    shared_component: str | None = None
    mask: object | None = None
    frame: tuple | None = None
    landmarks: frozenset = frozenset()

    def project(self, xyz):
        scale, offset_x, offset_y = self.frame
        horizontal, vertical = project_view(self.view, xyz)
        return scale * horizontal + offset_x, scale * vertical + offset_y


def project_view(view, xyz):
    (horizontal, vertical), (right, up) = SILHOUETTE_AXES[view]
    return right * xyz[horizontal], -up * xyz[vertical]


def align_panel(view, locations, landmarks, size, label):
    if not isinstance(locations, dict) or len(locations) < 3:
        raise ValueError(f"{label}: mark at least three corresponding landmarks in panel pixels")
    model, pixels = [], []
    for name, value in locations.items():
        if name not in landmarks:
            raise ValueError(f"{label}: landmark {name!r} has no model-space coordinates")
        pixel = point(value, 2, f"{label} landmark {name}")
        if any(not 0 <= value < bound for value, bound in zip(pixel, size)):
            raise ValueError(f"{label}: landmark {name!r} is outside the crop")
        pixels.append(pixel)
        model.append(project_view(view, landmarks[name]))
    mean_model = tuple(sum(axis) / len(model) for axis in zip(*model))
    mean_image = tuple(sum(axis) / len(pixels) for axis in zip(*pixels))
    x, y = zip(*[(p[0] - mean_model[0], p[1] - mean_model[1]) for p in model])
    xx, yy, xy = sum(v*v for v in x), sum(v*v for v in y), sum(a*b for a, b in zip(x, y))
    if xx * yy - xy * xy <= 1e-10 * (xx + yy)**2:
        raise ValueError(f"{label}: choose noncollinear landmarks spread across both image axes")
    scale = sum(dx * (p[0] - mean_image[0]) + dy * (p[1] - mean_image[1])
                for dx, dy, p in zip(x, y, pixels)) / (xx + yy)
    offset = tuple(p - scale * m for p, m in zip(mean_image, mean_model))
    residuals = [dist(p, tuple(scale * v + d for v, d in zip(m, offset)))
                 for p, m in zip(pixels, model)]
    tolerance = max(3, 0.006 * max(size))
    if scale <= 0 or max(residuals) > tolerance:
        worst = list(locations)[residuals.index(max(residuals))]
        raise ValueError(f"{label}: conflicting landmarks or wrong view orientation; "
                         f"{worst} differs by {max(residuals):.1f}px (limit {tolerance:.1f}px)")
    return scale, *offset


def exterior_mask(image, silhouette, label):
    """Trace a reviewed outline or extract the boundary of a clean closed ink drawing."""
    from PIL import Image, ImageDraw, ImageOps
    mask = Image.new("L", image.size)
    draw = ImageDraw.Draw(mask)

    def outline(loop):
        if not isinstance(loop, list) or len(loop) < 3:
            raise ValueError(f"{label}: a silhouette loop needs at least three points")
        pixels = [point(pixel, 2, f"{label} silhouette vertex") for pixel in loop]
        if any(not 0 <= value < bound for pixel in pixels for value, bound in zip(pixel, image.size)):
            raise ValueError(f"{label}: silhouette trace leaves the crop")
        return pixels

    if isinstance(silhouette, list) and silhouette:
        for region in silhouette:
            if not isinstance(region, dict) or "outline" not in region:
                raise ValueError(f"{label}: each silhouette region needs an outline")
            draw.polygon(outline(region["outline"]), fill=255)
            for hole in region.get("holes", []):
                draw.polygon(outline(hole), fill=0)
    elif isinstance(silhouette, dict) and type(silhouette.get("ink_threshold")) is int:
        threshold = silhouette["ink_threshold"]
        if not 1 <= threshold <= 254:
            raise ValueError(f"{label}: ink_threshold must lie between 1 and 254")
        rgba = image.convert("RGBA")
        gray = Image.new("RGB", image.size, "white")
        gray.paste(rgba, mask=rgba.getchannel("A"))
        ink = gray.convert("L").point(lambda value: 255 if value <= threshold else 0)
        if not ink.getbbox():
            raise ValueError(f"{label}: no ink found; check the threshold or trace the outline")
        padded = ImageOps.expand(ink, border=1)
        ImageDraw.floodfill(padded, (0, 0), 128)
        mask = padded.crop((1, 1, image.width + 1, image.height + 1)).point(
            lambda value: 0 if value == 128 else 255)
        if mask.histogram()[255] < ink.histogram()[255] * 1.2:
            raise ValueError(f"{label}: ink does not enclose a clear silhouette; trace the outline")
    else:
        raise ValueError(f"{label}: provide reviewed silhouette regions or a clean closed-ink threshold")
    bounds = mask.getbbox()
    if not bounds or min(bounds[:2]) == 0 or bounds[2] == image.width or bounds[3] == image.height:
        raise ValueError(f"{label}: silhouette is empty or clipped; supply an uncropped exterior view")
    return mask


def validate_panel_agreement(drawings):
    """Each silhouette is of the same complete exterior, in the same neutral pose."""
    extents = {}
    for ref in drawings:
        (horizontal, vertical), (right, up) = SILHOUETTE_AXES[ref.view]
        scale, offset_x, offset_y = ref.frame
        x0, y0, x1, y1 = ref.mask.getbbox()
        for axis, sign, low, high, offset in ((horizontal, right, x0, x1 - 1, offset_x),
                                               (vertical, -up, y0, y1 - 1, offset_y)):
            start, end = sorted((sign * (low - offset) / scale, sign * (high - offset) / scale))
            for other, lo, hi, px_per_meter in extents.get(axis, ()):
                tolerance = max(4 / scale + 4 / px_per_meter, 0.03 * max(end - start, hi - lo))
                if max(abs(start - lo), abs(end - hi)) > tolerance:
                    raise ValueError(f"{ref.key} and {other}: conflicting {'XYZ'[axis]} silhouette extents "
                                     f"({start:.2f}…{end:.2f} m vs {lo:.2f}…{hi:.2f} m); "
                                     "check the crop, landmarks and vehicle pose")
            extents.setdefault(axis, []).append((ref.key, start, end, scale))


def select_references(spec, directory):
    """Build only from reviewed images. Catalogue guesses never qualify an image."""
    variant = note(spec.get("vehicle"), "exact vehicle identifier")
    rows = spec.get("references")
    if not isinstance(rows, list) or not rows or any(not isinstance(row, dict) for row in rows):
        raise ValueError("supply reviewed reference images for the exact variant")
    _require_pillow()
    coordinates = spec.get("landmarks", {})
    if not isinstance(coordinates, dict):
        raise ValueError("landmarks must map feature IDs to model-local meter coordinates")
    landmarks = {name: point(value, 3, name) for name, value in coordinates.items()}
    catalogue, catalogue_root = None, None
    if spec.get("reference_package"):
        package = (directory / spec["reference_package"]).resolve()
        catalogue = json.loads(package.read_text(encoding="utf-8"))
        if (not isinstance(catalogue, dict) or catalogue.get("format") != "mcho-reference-package-v1"
                or catalogue.get("internal_id") != variant):
            raise ValueError("reference package must belong to the exact vehicle")
        catalogue_root = (directory / spec["reference_root"]).resolve() if spec.get("reference_root") else package.parent.parent
    from PIL import Image, ImageChops, ImageStat

    originals, panels, selected = {}, set(), {}
    photographs = {}
    for row in rows:
        key = note(row.get("id"), "reference ID")
        if key in selected:
            raise ValueError(f"duplicate reference ID: {key}")
        note(row.get("inspection"), f"{key} direct visual inspection")
        if row.get("conflict"):
            raise ValueError(f"{key}: resolve reference conflict: {row['conflict']}")
        exact = row.get("variant") == variant
        shared = None if exact else note(row.get("shared_component"), f"{key} shared component")
        if not exact:
            note(row.get("variant"), f"{key} source variant")
        kind, view = row.get("kind"), row.get("view")
        if kind == "orthographic":
            if view not in SILHOUETTE_AXES or (not exact and any(
                    name in row for name in ("landmarks", "silhouette"))):
                raise ValueError(f"{key}: whole-exterior calibration needs an exact-variant orthographic view; "
                                 "shared-component drawings are visual evidence only")
        elif kind == "photo":
            if view not in PHOTO_VIEWS or any(name in row for name in ("landmarks", "silhouette")):
                raise ValueError(f"{key}: use a photographic view without orthographic measurements")
        elif kind == "isometric":
            if view not in ("front-three-quarter", "rear-three-quarter"):
                raise ValueError(f"{key}: specify a three-quarter comparison for the isometric drawing")
        else:
            raise ValueError(f"{key}: select orthographic, photo, or isometric after inspecting the image")

        crop = row.get("crop_px")
        if "image" in row and "catalogue_id" not in row:
            path = (directory / row["image"]).resolve()
            if path not in originals:
                raw = path.read_bytes()
                originals[path] = {}, sha256(raw).hexdigest(), _open_image(raw, mode="RGBA")
            record, digest, image = originals[path]
        elif catalogue is not None and "catalogue_id" in row and "image" not in row:
            image_id = row["catalogue_id"]
            if image_id not in originals:
                record, raw = _original_reference(catalogue_root, catalogue, image_id)
                originals[image_id] = record, record["image_hash_sha256"], _open_image(raw, mode="RGBA")
            record, digest, image = originals[image_id]
            if "panel_key" in row:
                panel = next((p for p in record.get("processing", [])
                              if p.get("processing_key") == row["panel_key"]), None)
                if not panel or panel.get("view") != view or crop is not None:
                    raise ValueError(f"{key}: choose a matching catalogue panel or specify a crop")
                crop = panel["crop_px"]
        else:
            raise ValueError(f"{key}: provide one local image or one catalogue ID")
        if kind == "orthographic" and record.get("image_type") not in DRAWING_TYPES | {"unknown", None}:
            raise ValueError(f"{key}: catalogue classifies this source as non-orthographic; resolve the classification")
        if crop is not None:
            image = _crop_image(image, crop)
        if image.width * image.height < 115200 or min(image.size) < 180 or (
                kind != "orthographic" and max(image.size) < 640):
            raise ValueError(f"{key}: selected image area is too small for exterior review")
        background = Image.new("RGB", image.size, "white")
        background.paste(image, mask=image.getchannel("A"))
        image = background
        panel_digest = image.size, sha256(image.tobytes()).hexdigest()
        if panel_digest in panels:
            raise ValueError(f"{key}: duplicate reference pixels")
        panels.add(panel_digest)
        if kind == "photo":
            thumb = image.resize((32, 32), getattr(Image, "Resampling", Image).LANCZOS)
            for other, (original_digest, sample) in photographs.items():
                if digest == original_digest or max(ImageStat.Stat(ImageChops.difference(thumb, sample)).mean) <= 1.5:
                    raise ValueError(f"{key}: duplicate photographic reference {other}")
            photographs[key] = digest, thumb
        camera = row.get("camera", RENDER_VIEWS.get(view, view))
        if camera not in REFERENCE_CAMERAS or (kind == "orthographic" and "camera" in row):
            raise ValueError(f"{key}: use the calibrated camera or choose an available perspective camera")
        reference = ExteriorReference(key, kind, view, camera, image, digest, exact, shared)
        if kind == "orthographic" and exact:
            reference.frame = align_panel(view, row.get("landmarks"), landmarks, image.size, key)
            reference.landmarks = frozenset(row["landmarks"])
            reference.mask = exterior_mask(image, row.get("silhouette"), key)
        selected[key] = (kind, reference)

    drawings = [ref for _, ref in selected.values() if ref.frame is not None]
    photo_views = {ref.view for kind, ref in selected.values() if kind == "photo" and ref.exact}
    side = {"left", "right"}
    end = {"front", "rear", "overhead"}
    drawing_views = {ref.view for ref in drawings}
    if drawings:
        if not (drawing_views & side and drawing_views & end):
            raise ValueError("orthographic references are incomplete; align a side drawing and one front, rear, or "
                             "top drawing, or choose the photographic workflow if suitable drawings are unavailable")
        connected = {drawings[0].key}
        features = set(drawings[0].landmarks)
        while True:
            related = [ref for ref in drawings if ref.key not in connected and ref.landmarks & features]
            if not related:
                break
            for ref in related:
                connected.add(ref.key)
                features.update(ref.landmarks)
        if len(connected) != len(drawings):
            raise ValueError("orthographic alignment needs corresponding named features across views: "
                             + ", ".join(ref.key for ref in drawings if ref.key not in connected))
        validate_panel_agreement(drawings)
        mode = "Orthographic construction"
    else:
        if not (photo_views & side and photo_views & {"front", "rear", "front-three-quarter", "rear-three-quarter"}):
            raise ValueError("Codex-assisted modeling requires an exact-variant side photograph and a front, rear, "
                             "or three-quarter photograph from a different angle")
        mode = "Codex-assisted photographic construction"
    ordered = sorted(selected.values(), key=lambda item: (item[0] != "orthographic", item[0] != "photo",
                                                         VIEW_ORDER[item[1].view]))
    return mode, {ref.key: ref for _, ref in ordered}
