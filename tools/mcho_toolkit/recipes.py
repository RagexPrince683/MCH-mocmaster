"""Planning for reusable, ordered vehicle assembly recipes."""
from pathlib import Path
import json
from math import isfinite

from . import geometry
from .assets import resolve_vehicle
from .mqo import Model, Object, dimensions
from .variants import Plan, create_variant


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
    if hull_width is None:
        hull_width = measurements.get("width_m")
    hull_height = measurements.get("hull_height_m")
    if hull_height is None:
        hull_height = measurements.get("height_m")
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
    status = "verified measurements" if not missing else "unverified: missing " + " and ".join(missing) + " measurements"
    return {"hull": hull, "complete": complete, "status": status}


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


def plan_vehicle_recipe(spec, assets, *, references=None, standalone_output=None):
    recipe, spec_path = load_recipe(spec)
    target = recipe.get("target")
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

    result = create_variant(base, target["id"], target.get("display_name") or target["id"],
                            locales=target.get("locales"),
                            recipe=target.get("recipe"),
                            shapeless=bool(target.get("shapeless")),
                            icon=Path(target["icon"]).resolve() if target and target.get("icon") else None,
                            model=None,
                            texture=Path(target["texture"]).resolve() if target and target.get("texture") else None,
                            lod=Path(target["lod"]).resolve() if target and target.get("lod") else None,
                            generate_lod=bool(target.get("generate_lod"))) if target else Plan()
    if target:
        result.notes.insert(0, f"Vehicle recipe {FORMAT}: {target['id']} from {base.key}")

    for operation in recipe["operations"]:
        if not isinstance(operation, dict):
            raise ValueError("each operation must be a JSON object")
        op = operation.get("op") or operation.get("operation")
        if op not in ("extract", "replace", "remove", "transform", "mirror", "construct",
                      "merge", "weld", "simplify", "uv"):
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

        elif op == "construct":
            factories = {"extrude": geometry.extrude, "loft": geometry.loft, "bevel": geometry.bevel,
                         "surface": geometry.bezier_surface, "wheel": geometry.wheel,
                         "track": geometry.track}
            shape = operation.get("shape")
            if shape not in factories:
                raise ValueError(f"unknown construction shape: {shape}")
            parameters = operation.get("parameters", {})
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
            model.parts.insert(-1, Object.create(name, mesh, model.newline))

    reference_id = (target or {}).get("reference") or recipe.get("reference") or base.id
    if references is None:
        references = recipe.get("references")
    if isinstance(references, str):
        references = Path(references)
        if not references.is_absolute():
            references = spec_path.parent / references
    historical = historical_dimensions(references, reference_id)
    measured = model.bounds()
    actual = dimensions(measured) if measured else None
    if actual:
        actual = [value / 100 for value in actual]
    result.notes.append("Hull and complete assembled dimensions are reported separately")
    if historical["hull"] is None:
        result.notes.append("Hull dimensions unverified: historical measurement unavailable")
    else:
        result.notes.append("Historical hull target: " + " × ".join(f"{value:.3f}" for value in historical["hull"]) + " m")
    if historical["complete"] is None:
        result.notes.append("Complete assembled dimensions unverified: historical measurement unavailable")
    else:
        result.notes.append("Historical complete target: " + " × ".join(f"{value:.3f}" for value in historical["complete"]) + " m")
    if actual:
        result.notes.append("Measured assembled MQO: " + " × ".join(f"{value:.3f}" for value in actual) + " blocks")
    result.notes.append("Model operations validate source names before the plan can be applied")

    model_bytes = model.to_bytes()
    if target:
        _replace_change(result, base.root / "models" / base.family / (target["id"] + ".mqo"), model_bytes)
    elif standalone_output:
        destination = Path(standalone_output).resolve()
        if destination.suffix.lower() != ".mqo":
            raise ValueError("MQO recipe output needs a .mqo extension")
        result.add(destination, model_bytes)
    else:
        raise ValueError("target is required unless --output is supplied")
    return result
