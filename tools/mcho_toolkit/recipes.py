"""Archived reference reviews and donor-model checks used by variant editing."""
from pathlib import Path
import json
from math import isfinite

from .assets import resolve_vehicle
from .assembly import static_pieces
from .mqo import Model, bounds, dimensions
from .variants import Plan
from .reference_model import reference_profile, component_attachment


FORMAT = "mcho-vehicle-recipe-v1"


def load_recipe(path):
    path = Path(path).resolve()
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict):
        raise ValueError("vehicle recipe must be a JSON object")
    if data.get("format", FORMAT) != FORMAT:
        raise ValueError(f"unsupported vehicle recipe format: {data.get('format')}")
    if not isinstance(data.get("base"), str) or not data["base"]:
        raise ValueError("vehicle recipe requires a base vehicle ID")
    operations = data.get("operations", [])
    if not isinstance(operations, list):
        raise ValueError("operations must be a JSON array")
    return data, path


def historical_dimensions(references, vehicle_id):
    if references is None:
        return {"hull": None, "complete": None, "status": "unverified: references not supplied"}
    references = Path(references)
    if not references.is_file():
        raise ValueError(f"historical reference file not found: {references}")
    data = json.loads(references.read_text(encoding="utf-8"))
    rows = data.get("researched_vehicles", []) if isinstance(data, dict) else []
    row = next((item for item in rows
                if isinstance(item, dict) and item.get("internal_id") == vehicle_id), None)
    if not row:
        return {"hull": None, "complete": None, "status": "unverified: no matching historical record"}
    measurements = row.get("dimensions_m")
    if not isinstance(measurements, dict):
        return {"hull": None, "complete": None, "status": "unverified: dimensions omitted"}

    hull_length = measurements.get("hull_length_m")
    hull_width = measurements.get("hull_width_m")
    hull_height = measurements.get("hull_height_m")
    hull = None
    if all(isinstance(value, (int, float)) and isfinite(value)
           for value in (hull_length, hull_width, hull_height)):
        hull = [hull_length, hull_width, hull_height]

    complete_length = measurements.get("overall_length_m")
    complete_width = measurements.get("width_m")
    complete_height = measurements.get("height_m")
    complete = None
    if all(isinstance(value, (int, float)) and isfinite(value)
           for value in (complete_length, complete_width, complete_height)):
        complete = [complete_length, complete_width, complete_height]

    missing = []
    if complete is None:
        missing.append("complete")
    if hull is None:
        missing.append("hull")
    status = "documented measurements" if not missing else "unverified: missing " + " and ".join(missing) + " measurements"
    return {"hull": hull, "complete": complete, "status": status}


def historical_blueprints(references, vehicle_id):
    if references is None:
        return None
    references = Path(references)
    if not references.is_file():
        return None
    data = json.loads(references.read_text(encoding="utf-8"))
    rows = (data.get("researched_vehicles", []) + data.get("unresearched_vehicles", [])
            if isinstance(data, dict) else [])
    row = next((item for item in rows
                if isinstance(item, dict) and item.get("internal_id") == vehicle_id), None)
    summary = row.get("blueprint_references") if row else None
    return summary if isinstance(summary, dict) else None


def _read_reference_package(directory, value):
    if not isinstance(value, str) or not value:
        raise ValueError("reference operation requires a package path")
    path = directory / value
    if not path.is_file():
        raise ValueError(f"reference data file not found: {path}")
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict):
        raise ValueError(f"reference data must be an object: {path}")
    return data


def _model_sections(model):
    return {obj.name for obj in model.objects if obj.name.startswith("$")}


def _recipe_model_requirements(vehicle, donor_sections):
    required = {"$body": str(vehicle.definition.path)}
    origins = {}
    for name in vehicle.parts(origins):
        group = "$" + name.casefold()
        # Legacy assets can omit animation meshes, including the first canopy alias.
        # Preserve the donor's actual groups and require all weapon assemblies.
        if donor_sections is None or group in donor_sections or name.startswith("weapon"):
            required[group] = origins[name]

    # Component ownership and bindings are enforced by the Java definition loader.
    # Extract only the names needed for a model still held in memory.
    references = {"addcomponenthitbox": (1, None), "addturrethitbox": (0, None),
                  "adderamodel": (1, 2), "addblowoutpanel": (2, 1)}
    for line, key, value in vehicle.definition.fields():
        if key not in references:
            continue
        location = f"{vehicle.definition.path}:{line + 1}: {key}"
        assembly_index, group_index = references[key]
        fields = [field.strip().casefold() for field in value.split(",")]
        if len(fields) <= assembly_index or (group_index is not None and len(fields) <= group_index):
            raise ValueError(f"{location}: invalid model reference: {value}")
        assembly = fields[assembly_index]
        if assembly.startswith("turret:"):
            required["$" + assembly.split(":", 1)[1]] = location
        if group_index is not None:
            required["$" + fields[group_index].lstrip("$")] = location
    return required


def _validate_recipe_model(vehicle, model, planned_files=(), *, donor=None):
    sections = _model_sections(model)
    available_sections = set(sections)
    for role, path in vehicle.dependencies():
        if role in ("sharedmodel", "interiormodel") and path.is_file():
            available_sections.update(_model_sections(Model.load(path)))

    missing = []
    baseline = _model_sections(donor) if donor is not None else None
    parts = vehicle.parts()
    for required, location in _recipe_model_requirements(vehicle, baseline).items():
        if required in available_sections:
            continue
        part = required[1:]
        if part in parts:
            path = vehicle.part_model(part)
            if path in planned_files or path.is_file():
                continue
        missing.append(f"{location}: unresolved model group {required}")
    if missing:
        raise ValueError("\n".join(missing))
    joints = vehicle.definition.values("constructionjoint")
    if joints:
        from .assembly import merged_body, sections
        moving = [name.strip() for joint in joints
                  for name in joint.split(",", 9)[9].split("/")]
        body = sections(merged_body(vehicle, {vehicle.model: model})).get("$body", [])
        tail = [piece.obj.name for piece in body[-len(moving):]]
        if len(body) <= len(moving) or sorted(tail) != sorted(moving) or any(
                name.startswith("$") for name in moving):
            raise ValueError(f"{vehicle.key}: put construction groups without $ at the end of $body")


def plan_vehicle_recipe(spec, assets, *, references=None, standalone_output=None):
    """Read archived donor reference reviews. Exterior authoring uses the new recipe format."""
    recipe, spec_path = load_recipe(spec)
    if (recipe.get("status") != "review_required" or recipe.get("target") is not None
            or standalone_output is not None):
        raise ValueError("legacy vehicle recipes are review-only; use mcho-exterior-v1 for model construction")
    base = resolve_vehicle(assets, recipe["base"])
    notes = [recipe.get("review_note") or "Reference review required."]
    for operation in recipe.get("operations", []):
        if not isinstance(operation, dict):
            raise ValueError("each reference review operation must be an object")
        kind = operation.get("op") or operation.get("operation")
        if kind not in ("profile", "attach"):
            raise ValueError("legacy vehicle reviews support only profile and attach inspection")
        data = operation.get("data")
        if "reference" in operation:
            data = _read_reference_package(spec_path.parent, operation["reference"])
        key = operation.get(kind) or operation.get("id")
        if not isinstance(data, dict) or not key:
            notes.append(f"{kind}: missing reference data or ID")
            continue
        if kind == "profile":
            profile = reference_profile(data, key)
            notes.append(f"{key}: {len(profile['points'])} catalogued points; review verification"
                         if profile else f"{key}: reference profile missing")
        else:
            attachment = component_attachment(data, key)
            notes.append(f"{key}: parent {attachment['parent']}, point {attachment['point']}, "
                         f"axis {attachment['axis']}" if attachment else f"{key}: attachment missing")

    reference_id = recipe.get("reference") or base.id
    if references is None and recipe.get("references"):
        references = spec_path.parent / recipe["references"]
    historical = historical_dimensions(references, reference_id)
    for key in ("hull", "complete"):
        expected = historical[key]
        notes.append(f"Historical {key}: " + (" × ".join(f"{value:.3f}" for value in expected) + " m"
                                                if expected else "measurement unavailable"))
    blueprint_summary = historical_blueprints(references, reference_id)
    if blueprint_summary:
        missing = ", ".join(blueprint_summary.get("missing_views", [])) or "none"
        notes.append(f"Catalogue missing views: {missing}; check variant identity visually")
    measured = dimensions(bounds(vertex for _, mesh in static_pieces(base) if mesh.faces
                                for vertex in mesh.vertices))
    if measured:
        notes.append("Measured neutral assembly (X/Y/Z): " +
                     " × ".join(f"{value / 100:.3f}" for value in measured) + " blocks")
    return Plan(notes=notes)
