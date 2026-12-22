"""Reference-derived profiles and calibration checks for the existing MQO toolkit."""
import json
from math import isfinite
from pathlib import Path


VIEWS = ("front", "rear", "left", "right", "overhead", "cross-section", "isometric")


def _finite_point(value, label):
    if not isinstance(value, (list, tuple)) or len(value) not in (2, 3):
        raise ValueError(f"{label} must be a 2D or 3D point")
    point = tuple(float(item) for item in value)
    if not all(isfinite(item) for item in point):
        raise ValueError(f"{label} contains a non-finite coordinate")
    return point


def load_calibrated_references(manifest_or_root, vehicle_id):
    """Load only catalogued reference metadata and its processed contour records."""
    manifest = Path(manifest_or_root)
    if manifest.is_dir():
        manifest = manifest / vehicle_id / "blueprints.json"
    if not manifest.is_file():
        return []
    data = json.loads(manifest.read_text(encoding="utf-8"))
    if not isinstance(data, dict) or not isinstance(data.get("references"), list):
        raise ValueError(f"incompatible blueprint manifest: {manifest}")
    views = []
    for reference in data["references"]:
        if not isinstance(reference, dict):
            continue
        for processed in reference.get("processing", []):
            if not isinstance(processed, dict):
                continue
            scale = processed.get("scale") or {}
            views.append({
                "view": processed.get("view") or reference.get("view"),
                "image": processed.get("image_path"),
                "mask": processed.get("silhouette_mask_path"),
                "contour": processed.get("external_contour_data_path"),
                "pixels_per_meter": processed.get("pixels_per_meter"),
                "scale_status": scale.get("status", "unestablished"),
                "verified": processed.get("verification_status") == "verified",
            })
    return views


def missing_reference_data(references, required_views=("front", "left", "right", "overhead")):
    available = {row.get("view") for row in references if row.get("view") in VIEWS}
    missing = [view for view in required_views if view not in available]
    uncalibrated = [row.get("view") for row in references
                    if row.get("pixels_per_meter") is None or row.get("scale_status") == "unestablished"]
    unverified = [row.get("view") for row in references if not row.get("verified")]
    return {"missing_views": missing, "uncalibrated_views": sorted(set(filter(None, uncalibrated))),
            "unverified_views": sorted(set(filter(None, unverified)))}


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


def silhouette_deviation(model_profile, reference_profile_points, tolerance=0.01):
    """Report normalized 2D bounds deviation. It does not verify image semantics."""
    if not model_profile or not reference_profile_points:
        return {"status": "unestablished", "missing": ["model or reference profile"]}
    model = [_finite_point(point, "model profile point") for point in model_profile]
    reference = [_finite_point(point, "reference profile point") for point in reference_profile_points]
    if any(len(point) != 2 for point in model + reference):
        raise ValueError("silhouette profiles must be 2D")
    def bounds(points):
        xs = [point[0] for point in points]
        ys = [point[1] for point in points]
        return (min(xs), min(ys), max(xs), max(ys))
    mb = bounds(model)
    rb = bounds(reference)
    deviations = [abs(a - b) for a, b in zip(mb, rb)]
    return {
        "status": "within_tolerance" if max(deviations) <= tolerance else "deviation",
        "model_bounds": mb,
        "reference_bounds": rb,
        "deviations": deviations,
    }


def alignment_error(actual_point, expected_point):
    actual = _finite_point(actual_point, "actual point")
    expected = _finite_point(expected_point, "expected point")
    if len(actual) != len(expected):
        raise ValueError("alignment points must use matching dimensions")
    distance = sum((a - b) * (a - b) for a, b in zip(actual, expected)) ** 0.5
    return {"actual": actual, "expected": expected, "distance": distance}
