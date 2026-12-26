"""Planning for reusable, ordered vehicle assembly recipes."""
from pathlib import Path
import json
from math import isfinite

from . import geometry
from .assets import resolve_vehicle
from .assembly import static_pieces
from .mqo import Model, Object, bounds, dimensions
from .variants import Plan, create_variant
from .reference_model import reference_profile, construction_profile, component_attachment, alignment_error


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


def resolve_source(args_assets, source, spec_dir):
    if isinstance(source, dict):
        source = source.get("vehicle") or source.get("model")
    if not isinstance(source, str):
        raise ValueError("component source must be a vehicle ID or MQO path")
    candidate = Path(source)
    if candidate.suffix.lower() == ".mqo":
        path = candidate if candidate.is_absolute() else spec_dir / candidate
        path = path.resolve()
        if not path.is_file():
            raise ValueError(f"source MQO not found: {path}")
        return path, Model.load(path), None
    vehicle = resolve_vehicle(args_assets, source)
    if not vehicle.model.is_file():
        raise ValueError(f"source vehicle model is missing: {vehicle.model}")
    return vehicle.model.resolve(), Model.load(vehicle.model), vehicle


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


def _objects(model, operation):
    names = operation.get("objects")
    if names is None:
        names = [operation.get("object") or operation.get("name")]
    if not isinstance(names, list):
        names = [names]
    if not names or any(not isinstance(name, str) or not name for name in names):
        raise ValueError("MQO operations require an object name")
    section = bool(operation.get("section", False))
    selected = []
    for name in names:
        selected.extend(model.select(name, section))
    unique = []
    for obj in selected:
        if not any(existing is obj for existing in unique):
            unique.append(obj)
    return unique


def _replace_change(plan, destination, data):
    for change in plan.changes:
        if change.path.resolve() == destination.resolve():
            change.data = data
            change.original = destination.read_bytes() if destination.is_file() else None
            return
    plan.add(destination, data, update=destination.is_file())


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


def _model_group_changes(before, after):
    def groups(model):
        return {obj.name.casefold(): obj.serialize(model.newline)
                for obj in model.objects if obj.name.startswith("$")}

    original, generated = groups(before), groups(after)
    removed = sorted(original.keys() - generated.keys())
    added = sorted(generated.keys() - original.keys())
    shared = original.keys() & generated.keys()
    replaced = sorted(name for name in shared if original[name] != generated[name])
    preserved = sorted(name for name in shared if original[name] == generated[name])
    return removed, added, replaced, preserved


def plan_vehicle_recipe(spec, assets, *, references=None, standalone_output=None):
    recipe, spec_path = load_recipe(spec)
    target = recipe.get("target")
    review_only = recipe.get("status") == "review_required"
    if review_only and (target is not None or standalone_output is not None):
        raise ValueError("resolve this recipe's reference review before exporting a model")
    if target is not None and not isinstance(target, dict):
        raise ValueError("target must be a JSON object")
    if target is not None:
        target = dict(target)
        target.setdefault("id", target.get("name"))
        if not isinstance(target["id"], str) or not target["id"]:
            raise ValueError("target requires a nonempty vehicle ID")
        assets_spec = recipe.get("assets")
        if isinstance(assets_spec, dict):
            for key in ("icon", "texture", "lod", "reference", "recipe", "shapeless",
                        "generate_lod", "display_name", "locales"):
                if key not in target and key in assets_spec:
                    target[key] = assets_spec[key]
        if "shapeless_recipe" in target:
            target.setdefault("shapeless", True)
            target.setdefault("recipe", target["shapeless_recipe"])
        for key in ("shapeless", "generate_lod"):
            if key in target and not isinstance(target[key], bool):
                raise ValueError(f"target.{key} must be a JSON boolean")
        for key in ("icon", "texture", "lod"):
            if isinstance(target.get(key), str):
                asset_path = Path(target[key])
                if not asset_path.is_absolute():
                    asset_path = spec_path.parent / asset_path
                target[key] = str(asset_path.resolve())
    base = resolve_vehicle(assets, recipe["base"])
    if not base.model.is_file():
        raise ValueError(f"base model is missing: {base.model}")
    model = Model.load(base.model)
    original_model = Model.load(base.model)

    result = create_variant(base, target["id"], target.get("display_name") or target["id"],
                            locales=target.get("locales"),
                            recipe=target.get("recipe"),
                            shapeless=target.get("shapeless", False),
                            icon=Path(target["icon"]).resolve() if target and target.get("icon") else None,
                            model=None,
                            texture=Path(target["texture"]).resolve() if target and target.get("texture") else None,
                            lod=Path(target["lod"]).resolve() if target and target.get("lod") else None,
                            generate_lod=target.get("generate_lod", False)) if target else Plan()
    if target:
        result.notes.insert(0, f"Vehicle recipe {FORMAT}: {target['id']} from {base.key}")

    if review_only:
        result.notes.append(recipe.get("review_note") or "Reference review required before model export.")
    for operation in recipe.get("operations", []):
        if not isinstance(operation, dict):
            raise ValueError("each operation must be a JSON object")
        op = operation.get("op") or operation.get("operation")
        if review_only and op not in ("profile", "attach"):
            raise ValueError("a review-required recipe may only inspect profiles and attachments")
        if op not in ("extract", "replace", "remove", "transform", "mirror", "construct",
                      "merge", "weld", "simplify", "uv", "profile", "attach", "align",
                      "component"):
            raise ValueError(f"unknown vehicle recipe operation: {op}")

        if op in ("extract", "replace"):
            source = operation.get("source")
            if "source" in operation:
                _, source_model, _ = resolve_source(assets, source, spec_path.parent)
            else:
                source_model = model
            if op == "replace":
                source_names = operation.get("with") or operation.get("with_object") or operation.get("object")
            else:
                source_names = operation.get("objects") or operation.get("with") or operation.get("object")
            if not isinstance(source_names, list):
                source_names = [source_names]
            if not source_names or any(not isinstance(name, str) or not name for name in source_names):
                raise ValueError(f"{op} requires at least one source object name")
            source_objects = []
            for name in source_names:
                source_objects.extend(source_model.select(name, bool(operation.get("source_section",
                                                                                operation.get("section", False)))))
            if not source_objects:
                raise ValueError(f"{op} source objects did not resolve")
            if op == "replace":
                destination_names = operation.get("object") or operation.get("replace") or operation.get("objects")
                if isinstance(destination_names, list):
                    if len(destination_names) != 1:
                        raise ValueError("replacement requires one target object")
                    destination_names = destination_names[0]
                replacing = model.select(destination_names, bool(operation.get("target_section",
                                                                               operation.get("section", False))))
                model.copy_from(source_model, source_objects, replacing=replacing,
                                name=operation.get("name"))
            else:
                under = operation.get("under")
                model.copy_from(source_model, source_objects, under=under,
                                name=operation.get("name"))

        elif op == "remove":
            selected = _objects(model, operation)
            selected_ids = {id(obj) for obj in selected}
            model.parts = [part for part in model.parts
                           if not isinstance(part, Object) or id(part) not in selected_ids]

        elif op in ("transform", "mirror", "weld", "simplify", "uv"):
            selected = _objects(model, operation)
            for obj in selected:
                mesh = obj.mesh
                if op == "transform":
                    edited_mesh = geometry.transform(mesh,
                        move=tuple(operation.get("translate", operation.get("move", [0, 0, 0]))),
                        rotate=tuple(operation.get("rotate", [0, 0, 0])),
                        scale=tuple(operation.get("scale", [1, 1, 1])),
                        pivot=tuple(operation.get("pivot", [0, 0, 0])),
                        reverse=bool(operation.get("reverse", False)))
                elif op == "mirror":
                    axis = operation.get("axis", "x")
                    if axis not in "xyz":
                        raise ValueError("mirror axis must be x, y, or z")
                    edited_mesh = geometry.mirror(mesh, "xyz".index(axis),
                                                  float(operation.get("plane", 0)))
                elif op == "weld":
                    edited_mesh = geometry.weld(mesh, float(operation.get("tolerance", 0)),
                                                drop_collapsed=bool(operation.get("drop_collapsed", False)))
                elif op == "simplify":
                    edited_mesh = geometry.simplify(mesh, float(operation.get("tolerance", 0)))
                else:
                    uv = operation.get("projection")
                    if uv:
                        axes = tuple("xyz".index(axis) for axis in uv.get("axes", "xy"))
                        edited_mesh = geometry.project_uv(mesh, axes, tuple(uv.get("region", [0, 0, 1, 1])))
                    else:
                        scale = tuple(operation.get("scale", [1, 1]))
                        offset = tuple(operation.get("offset", [0, 0]))
                        edited_mesh = geometry.remap_uv(mesh, scale, offset)
                changed_vertices = edited_mesh.vertices != mesh.vertices
                changed_faces = edited_mesh.faces != mesh.faces
                obj.replace_mesh(edited_mesh, vertices=changed_vertices, faces=changed_faces,
                                 topology=op in ("weld", "simplify"))

        elif op in ("profile", "attach", "align"):
            reference_path = operation.get("reference")
            reference_data = None
            if isinstance(reference_path, str):
                reference_data = _read_reference_package(spec_path.parent, reference_path)
            elif isinstance(operation.get("data"), dict):
                reference_data = operation["data"]
            if not isinstance(reference_data, dict):
                result.notes.append(f"{op}: missing reference data; no geometry was inferred")
                continue
            if op == "profile":
                profile_id = operation.get("profile") or operation.get("id")
                profile = reference_profile(reference_data, profile_id) if profile_id else None
                if profile is None:
                    result.notes.append(f"profile: missing reference profile {profile_id or 'unnamed'}")
                else:
                    result.notes.append(
                        f"profile {profile_id}: "
                        f"{len(profile['points'])} catalogued points; review verification before reconstruction"
                    )
            elif op == "attach":
                component_id = operation.get("component")
                attachment = component_attachment(reference_data, component_id) if component_id else None
                if attachment is None:
                    result.notes.append(
                        f"attach: missing attachment point data for {component_id or 'unnamed'}"
                    )
                else:
                    result.notes.append(
                        f"attach {component_id}: parent={attachment['parent']} "
                        f"point={tuple(attachment['point'])} axis={tuple(attachment['axis'])}"
                    )
            else:
                selected = _objects(model, operation)
                actual = operation.get("from")
                expected = operation.get("to")
                if actual is None or expected is None:
                    result.notes.append("align: missing from/to alignment points")
                else:
                    report = alignment_error(actual, expected)
                    if len(actual) != len(expected):
                        raise ValueError("align points must use matching dimensions")
                    move = tuple(b - a for a, b in zip(actual, expected))
                    for obj in selected:
                        obj.replace_mesh(
                            geometry.transform(obj.mesh, move=move),
                            vertices=True,
                            topology=False,
                        )
                    result.notes.append(
                        f"align: moved {len(selected)} object(s) by {move}; "
                        f"reference distance={report['distance']:.6f}"
                    )

        elif op == "merge":
            selected = _objects(model, operation)
            if any(obj.has_vertex_attributes for obj in selected):
                raise ValueError("merge would invalidate vertexattr")
            if len(selected) < 2:
                raise ValueError("merge requires at least two objects")
            first = min(selected, key=model.parts.index)
            name = operation.get("name", first.name)
            if name != first.name:
                model.rename(first.name, name)
            mesh = geometry.merge(obj.mesh for obj in selected)
            first.replace_mesh(mesh, topology=True)
            model.parts = [part for part in model.parts if part is first or part not in selected]

        elif op in ("construct", "component"):
            factories = {"extrude": geometry.extrude, "loft": geometry.loft, "bevel": geometry.bevel,
                         "surface": geometry.bezier_surface, "curved_surface": geometry.curved_surface,
                         "wheel": geometry.wheel, "track": geometry.track,
                         "detailed_plate": geometry.detailed_plate,
                         "framed_panel": geometry.framed_panel,
                         "recessed_surface": geometry.recessed_surface,
                         "hatch": geometry.hatch, "grille": geometry.grille,
                         "gun_mount": geometry.gun_mount, "suspension": geometry.suspension}
            shape = operation.get("shape")
            if shape not in factories:
                raise ValueError(f"unknown construction shape: {shape}")
            parameters = dict(operation.get("parameters", {}))
            if "reference_profiles" in operation:
                profile_ids = operation["reference_profiles"]
                if (shape not in ("extrude", "loft") or not isinstance(profile_ids, list)
                        or not all(isinstance(name, str) for name in profile_ids)
                        or (len(profile_ids) != 1 if shape == "extrude" else len(profile_ids) < 2)):
                    raise ValueError("provide one reviewed profile for extrude or at least two for loft")
                field = "profile" if shape == "extrude" else "sections"
                if field in parameters:
                    raise ValueError(f"reference_profiles already supplies {field}")
                package = _read_reference_package(spec_path.parent, operation.get("reference"))
                variant_id = (target or {}).get("reference") or recipe.get("reference") or base.id
                profiles = [construction_profile(package, name, variant_id) for name in profile_ids]
                parameters[field] = profiles[0] if shape == "extrude" else profiles
            mesh = factories[shape](**parameters)
            if "offsets" in operation:
                mesh = geometry.place(mesh, operation["offsets"])
            if "uv" in operation:
                mesh = geometry.project_uv(mesh, **operation["uv"])
            if not mesh.vertices or not mesh.faces:
                raise ValueError("construction produced an empty mesh")
            name = operation.get("name")
            if not isinstance(name, str):
                raise ValueError("construct requires a new MQO object name")
            if any(obj.name.casefold() == name.casefold() for obj in model.objects):
                raise ValueError(f"constructed object already exists: {name}")
            model.copy_from(model, [Object.create(name, mesh, model.newline)],
                            under=operation.get("under"))

    model = Model(model.to_bytes())
    if not target:
        _validate_recipe_model(base, model, donor=original_model)
    removed, added, replaced, preserved = _model_group_changes(original_model, model)
    for label, names in (("removed", removed), ("added", added),
                         ("replaced", replaced), ("preserved", preserved)):
        result.notes.append(f"Model groups {label}: {', '.join(names) if names else 'none'}")

    reference_id = (target or {}).get("reference") or recipe.get("reference") or base.id
    if references is None:
        references = recipe.get("references")
    if isinstance(references, str):
        references = Path(references)
        if not references.is_absolute():
            references = spec_path.parent / references
    historical = historical_dimensions(references, reference_id)
    blueprint_summary = historical_blueprints(references, reference_id)
    measured = (bounds(vertex for _, mesh in static_pieces(base) if mesh.faces for vertex in mesh.vertices)
                if review_only else model.bounds())
    actual = dimensions(measured) if measured else None
    if actual:
        actual = [value / 100 for value in actual]
    result.notes.append("Hull and complete assembled dimensions are reported separately")
    if historical["hull"] is None:
        result.notes.append("Full historical hull dimensions unavailable")
    else:
        result.notes.append("Historical hull target: " + " × ".join(f"{value:.3f}" for value in historical["hull"]) + " m")
    if historical["complete"] is None:
        result.notes.append("Complete assembled dimensions unverified: historical measurement unavailable")
    else:
        result.notes.append("Historical complete target: " + " × ".join(f"{value:.3f}" for value in historical["complete"]) + " m")
    if blueprint_summary:
        missing_views = blueprint_summary.get("missing_views", [])
        result.notes.append(
            f"Blueprint references: {blueprint_summary.get('reference_count', 0)} catalogued; "
            f"missing views: {', '.join(missing_views) if missing_views else 'none'}; "
            f"status: {blueprint_summary.get('verification_status', 'unverified')}"
        )
        result.notes.append("Blueprint references require visual review; database metadata does not verify image identity.")
    if actual:
        result.notes.append(("Measured neutral assembly (X/Y/Z): " if review_only else "Measured MQO (X/Y/Z): ") + " × ".join(f"{value:.3f}" for value in actual) + " blocks")
    if review_only:
        return result
    result.notes.append("Model operations validate source names before the plan can be applied")

    model_bytes = model.to_bytes()
    if target:
        result.replacement_model = True
        _replace_change(result, base.root / "models" / base.family / (target["id"] + ".mqo"), model_bytes)
    elif standalone_output:
        destination = Path(standalone_output).resolve()
        if destination.suffix.lower() != ".mqo":
            raise ValueError("MQO recipe output needs a .mqo extension")
        result.add(destination, model_bytes)
    else:
        raise ValueError("target is required unless --output is supplied")
    return result
