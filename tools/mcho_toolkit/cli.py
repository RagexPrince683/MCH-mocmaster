"""Single command line for vehicle search, editing, inspection, and export."""
import argparse
import json
from math import isfinite
from pathlib import Path
import sys

from . import geometry
from .assets import FAMILIES, resolve_vehicle, vehicles
from .assembly import sections, read_pieces
from .exterior import FORMAT as EXTERIOR_FORMAT, SCHEMA as EXTERIOR_SCHEMA
from .exterior import build_candidate, compare_candidate, plan_candidate_export, safe_destination
from .index import AssetIndex, default_cache, search, unregistered_models
from .inspection import Report, asset_audit, audit_model, compare_dimensions
from .mqo import Model, Object, dimensions
from .preview import VIEWS, SILHOUETTE_AXES, prepare, render, render_silhouette_comparison
from .variants import Plan, create_variant, sync_definition
from .recipes import plan_vehicle_recipe
from .research import plan_research_merge
from . import blueprints

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/mcheli"


def model_input(args, value):
    path = Path(value)
    if path.suffix.lower() == ".mqo":
        if not path.is_file():
            raise ValueError(f"MQO file not found: {path}")
        return path.resolve(), None
    vehicle = resolve_vehicle(args.assets, value)
    return vehicle.model.resolve(), vehicle


def load(path):
    if path.suffix.lower() != ".mqo":
        raise ValueError(f"MQO geometry is required: {path.name}")
    return Model.load(path)


def short_path(path, root):
    return str(path.relative_to(root)) if path.is_relative_to(root) else str(path)


def triples(values, divisor=1):
    return " × ".join(f"{v / divisor:.3f}" for v in values) if values else "—"


def as_json(value):
    print(json.dumps(value, ensure_ascii=True, separators=(",", ":")))


def index_command(args):
    cache = (args.cache or default_cache(args.assets)).resolve()
    if cache.is_relative_to(ROOT) or cache.is_relative_to(args.assets):
        raise ValueError("index cache must be outside the repository and asset tree")
    index = AssetIndex(args.assets, cache)
    records, metadata = index.records()
    if args.command == "index":
        print(f"{len(records)} vehicles | {len(metadata)} MQOs | {index.parsed} parsed | {index.reused} reused")
        errors = [(path, row["error"]) for path, row in metadata.items() if "error" in row]
        for path, reason in errors[:5]:
            print(f"  {path}: {reason}")
        if errors:
            print(f"{len(errors)} MQOs could not be indexed")
        return int(bool(errors))
    if args.unregistered:
        if args.platform or args.uses or args.asset not in (None, "mqo"):
            raise ValueError("--unregistered accepts MQO paths and object names")
        rows = list(unregistered_models(records, metadata, args.query, family=args.family, object_name=args.object))
        if args.json:
            as_json([row | ({"model_metadata": metadata[row["path"]]} if args.details else {})
                     for row in rows[:args.limit]])
        else:
            for row in rows[:args.limit]:
                names = ", ".join(obj["name"] for obj in row["matches"][:4])
                print(f"{row['path']} | {row['faces']:,} faces" + (f" | {names}" if names else ""))
            if not rows or len(rows) > args.limit:
                print(f"{len(rows)} matches")
        return 0
    results = list(search(records, metadata, args.query, family=args.family, platform=args.platform,
                          asset=args.asset, object_name=args.object, uses=args.uses))
    if args.json:
        as_json([dict(row, model_metadata={path: metadata[path] for path in row["models"].values()
                                         if path in metadata} if args.details else None)
                 for row in results[:args.limit]])
    else:
        for row in results[:args.limit]:
            matches = ", ".join(item["name"] for item in row["matches"][:4])
            print(f"{row['key']} | {row['display']} | {row.get('platform') or '—'} | "
                  f"{row['faces']:,} faces" + (f" | {matches}" if matches else ""))
            if args.details:
                for role, path in row["models"].items():
                    print(f"  {role}: {path}")
                for path in row["textures"]:
                    print(f"  texture: {path}")
                print("  definition: " + row["definition"])
        if not results or len(results) > args.limit:
            print(f"{len(results)} matches")
    return 0


def objects_command(args):
    path, vehicle = model_input(args, args.input)
    model = load(path)
    selected = model.select(args.object, args.section) if args.object else model.objects
    if args.json:
        as_json({"model": str(path), "bounds": model.bounds(), "dimensions": dimensions(model.bounds()),
                 "objects": [dict(name=obj.name, bounds=obj.mesh.bounds(),
                                  dimensions=dimensions(obj.mesh.bounds()), faces=len(obj.mesh.faces),
                                  vertices=len(obj.mesh.vertices), materials=dict(obj.mesh.materials()))
                             for obj in selected],
                 "materials": [{"name": mat.name, "texture": mat.texture} for mat in model.materials]})
        return 0
    print(f"{vehicle.key if vehicle else path.name} | {len(model.objects)} objects | "
          f"{triples(dimensions(model.bounds()), 100)} blocks (X/Y/Z)")
    for obj in selected[:args.limit]:
        print(f"  {obj.name} | {len(obj.mesh.vertices)}v {len(obj.mesh.faces)}f | "
              f"{triples(dimensions(obj.mesh.bounds()), 100)} blocks | M "
              + (",".join(map(str, sorted(obj.mesh.materials()))) or "—"))
    if len(selected) > args.limit:
        print(f"  {len(selected) - args.limit} more objects")
    for i, material in enumerate(model.materials[:args.limit]):
        texture = material.texture
        label = texture.replace("\\", "/").split("/")[-1] if texture else "—"
        print(f"  M{i} {material.name} | {label}")
    return 0


def audit_command(args):
    report = Report(args.limit)
    options = dict(face_limit=args.face_limit, gap=args.gap, tolerance=args.tolerance,
                   expected=args.dimensions, ground_y=args.ground_y)
    if args.all:
        if args.input or args.reference or args.object or args.dimensions or args.ground_y is not None:
            raise ValueError("--all cannot select a vehicle, reference, dimensions, or ground level")
        pool = vehicles(args.assets)
        if args.family:
            pool = [v for v in pool if v.family == args.family]
        for vehicle in pool:
            try:
                asset_audit(vehicle, report, **options)
            except (ValueError, OSError, LookupError) as error:
                report.add("error", vehicle.key, str(error))
        label = f"{len(pool)} vehicles"
    else:
        if not args.input:
            raise ValueError("select a vehicle or MQO file, or use audit --all")
        path, vehicle = model_input(args, args.input)
        label = vehicle.key if vehicle else path.name
        if vehicle and not args.object:
            reference = resolve_vehicle(args.assets, args.reference) if args.reference else None
            asset_audit(vehicle, report, reference=reference, **options)
        else:
            model = load(path)
            if args.object:
                model = model.extract(model.select(args.object, args.section))
            audit_model(model, path, report, vehicle=vehicle, face_limit=args.face_limit, gap=args.gap)
            if args.dimensions:
                compare_dimensions(model.bounds(), label, args.dimensions, args.tolerance, report)
    if args.json:
        as_json(dict(asset=label, totals=report.totals, findings=report.findings))
    else:
        print(f"{label} | {report.totals['error']} errors | {report.totals['review']} review | "
              f"{report.totals['info']} notes")
        for level, location, description in sorted(report.findings, key=lambda item: item[0]):
            print(f"  {level} {location}: {description}")
    return int(bool(report.totals["error"]))


def show_plan(plan, args):
    print("Applied" if args.apply else "Dry run")
    for note in plan.notes:
        print(f"  {note}")
    for change in plan.changes:
        action = "update" if change.original is not None else "create"
        print(f"  {action} {short_path(change.path, args.assets)} ({len(change.data):,} bytes)")
    if not plan.changes:
        print("  No changes")


def finish(plan, args):
    if args.apply:
        plan.commit()
    else:
        plan.validate()
    show_plan(plan, args)
    return 0


def model_output(path, args, *, protected=None, required=False):
    if args.in_place:
        if args.output or required:
            raise ValueError("--in-place conflicts with this output selection")
        target = path
    elif args.output:
        target = args.output.resolve()
        if target == path:
            raise ValueError("use --in-place to modify the selected target MQO")
    elif required or args.apply:
        raise ValueError("give --output PATH or explicitly select --in-place")
    else:
        target = path
    if protected and target == protected:
        raise ValueError("the source model is protected. Choose a different destination")
    if target.suffix.lower() != ".mqo":
        raise ValueError("MQO output needs a .mqo extension")
    return target


def edit_command(args):
    path, _ = model_input(args, args.input)
    model = load(path)
    selected = [obj for name in args.object for obj in model.select(name, args.section)]
    if len({id(obj) for obj in selected}) != len(selected):
        raise ValueError("object selections overlap")
    if args.operation == "extract":
        model = model.extract(selected)
    elif args.operation == "rename":
        if len(selected) != 1 or not args.name:
            raise ValueError("rename requires one object and --name")
        model.rename(selected[0].name, args.name)
    elif args.operation == "merge":
        groups = sections(read_pieces(path))
        labels = {obj.name.casefold() for obj in selected}
        if sum(any(piece.obj.name.casefold() in labels for piece in group) for group in groups.values()) > 1:
            raise ValueError("merge objects within one section to preserve animation ownership")
        if any(obj.has_vertex_attributes for obj in selected):
            raise ValueError("merge would invalidate vertexattr")
        first = min(selected, key=model.parts.index)
        name = args.name or first.name
        if name != first.name:
            model.rename(first.name, name)
        mesh = geometry.merge(obj.mesh for obj in selected)
        if {"vertex", "face"} <= first.spans.keys():
            first.replace_mesh(mesh, topology=True)
        else:
            model.parts[model.parts.index(first)] = Object.create(name, mesh, model.newline)
        model.parts = [part for part in model.parts if part is first or part not in selected]
    else:
        for obj in selected:
            mesh = obj.mesh
            if not mesh.vertices:
                continue
            if args.operation == "transform":
                result = geometry.transform(mesh, move=args.translate, rotate=args.rotate, scale=args.scale,
                                            pivot=args.pivot, reverse=args.reverse)
            elif args.operation == "mirror":
                result = geometry.mirror(mesh, "xyz".index(args.axis), args.plane)
            elif args.operation == "weld":
                result = geometry.weld(mesh, args.tolerance, drop_collapsed=args.drop_collapsed)
            elif args.operation == "simplify":
                result = geometry.simplify(mesh, args.tolerance)
            elif args.project:
                result = geometry.project_uv(mesh, tuple("xyz".index(axis) for axis in args.project),
                                             args.region)
            else:
                result = geometry.remap_uv(mesh, args.uv_scale, args.uv_offset)
            changed_vertices = result.vertices != mesh.vertices
            changed_faces = result.faces != mesh.faces
            if changed_vertices or changed_faces:
                obj.replace_mesh(result, vertices=changed_vertices, faces=changed_faces,
                                 topology=args.operation in ("weld", "simplify"))
    destination = model_output(path, args, required=args.operation == "extract")
    plan = Plan(notes=[f"{args.operation}: " + ", ".join(obj.name for obj in selected)])
    plan.add(destination, model.to_bytes(), update=destination == path)
    return finish(plan, args)


def copy_command(args):
    source_path, source_vehicle = model_input(args, args.source)
    path, target_vehicle = model_input(args, args.target)
    source = load(source_path)
    model = load(path)
    objects = source.select(args.object, args.section)
    replacing = model.select(args.replace_object, args.section) if args.replace_object else []
    if args.section and not objects[0].name.startswith("$"):
        raise ValueError("select a $ section marker")
    if args.under and (args.section or any(obj.name.startswith("$") for obj in objects)):
        raise ValueError("copy individual unprefixed objects under an existing section")
    if replacing and replacing[0].name.startswith("$") != objects[0].name.startswith("$"):
        raise ValueError("replacement must preserve the section marker")
    if replacing and replacing[0].name.startswith("$") and not args.name:
        args.name = replacing[0].name if len(objects) == 1 else None
        if not args.name and replacing[0].name.casefold() != objects[0].name.casefold():
            raise ValueError("rename the incoming section marker to match the destination first")
    if args.name and args.name.startswith("$") != objects[0].name.startswith("$"):
        raise ValueError("copy name must preserve the $ section-marker prefix")
    if target_vehicle and not replacing and not args.under and not objects[0].name.startswith("$"):
        raise ValueError("select --under for an unprefixed object or explicitly replace an existing object")
    destination = model_output(path, args, protected=source_path)
    plan = Plan(notes=[f"Copy {len(objects)} selected objects from {source_path.name}"])
    if source_vehicle and target_vehicle and source_vehicle.texture() != target_vehicle.texture():
        if args.apply and not args.compatible_uv:
            raise ValueError("different vehicle atlases. Verify the UVs and supply --compatible-uv")
        plan.notes.append("Different vehicle atlases. Review the copied UVs against the target texture")
    model.copy_from(source, objects, replacing=replacing, name=args.name, under=args.under)
    plan.add(destination, model.to_bytes(), update=destination == path)
    return finish(plan, args)


def variant_command(args):
    base = resolve_vehicle(args.assets, args.base)
    locales = {}
    for entry in args.locale:
        locale, sep, name = entry.partition("=")
        if not sep:
            raise ValueError("--locale expects ll_CC=Name")
        locales[locale.lower()] = name
    plan = create_variant(base, args.name, args.display_name or args.name, locales=locales,
                          recipe=args.recipe or args.shapeless_recipe, shapeless=bool(args.shapeless_recipe),
                          icon=args.icon, model=args.model, texture=args.texture, lod=args.lod_from,
                          generate_lod=args.generate_lod)
    return finish(plan, args)


def sync_command(args):
    source = resolve_vehicle(args.assets, args.source)
    target = resolve_vehicle(args.assets, args.target)
    if args.in_place and args.output:
        raise ValueError("select --output or --in-place")
    if args.apply and not (args.in_place or args.output):
        raise ValueError("give --output PATH or explicitly select --in-place")
    if args.output and args.output.suffix.lower() != ".txt":
        raise ValueError("definition output needs a .txt extension")
    return finish(sync_definition(source, target, args.key, output=args.output), args)


def research_merge_command(args):
    plan = plan_research_merge(args.database, args.patch, repository_root=ROOT)
    return finish(plan, args)


def validate_blueprint_paths(args):
    args.root = args.root.resolve()
    args.database = args.database.resolve()


def blueprint_acquire_command(args):
    validate_blueprint_paths(args)
    sources = tuple(args.source or ("commons", "archive"))
    acquisition = blueprints.plan_acquisition(
        args.database, args.root, args.vehicle, sources=sources, limit=args.max_results, refresh=args.refresh
    )
    plan = blueprints.apply_acquisition(acquisition) if args.apply else acquisition[0]
    return finish(plan, args)


def blueprint_import_command(args):
    validate_blueprint_paths(args)
    plan = blueprints.plan_manual_import(
        args.database, args.root, args.vehicle, args.image, source_url=args.source_url,
        attribution=args.attribution, license_name=args.license, variant=args.variant,
        view=args.view, image_type=args.image_type,
    )
    return finish(plan, args)


def blueprint_select_command(args):
    validate_blueprint_paths(args)
    plan = blueprints.plan_view_assignment(
        args.database, args.root, args.vehicle, args.image_id, view=args.view,
        crop=args.crop, image_type=args.image_type,
    )
    return finish(plan, args)


def blueprint_process_command(args):
    validate_blueprint_paths(args)
    plan = blueprints.plan_processing(
        args.database, args.root, args.vehicle, args.image_id, view=args.view,
        crop=args.crop, calibration_pixels=args.calibration_pixels,
        calibration_axis=args.calibration_axis, verification_note=args.verification_note,
    )
    return finish(plan, args)


def blueprint_status_command(args):
    validate_blueprint_paths(args)
    as_json(blueprints.status(args.database, args.root, args.vehicle))
    return 0


def blueprint_batch_command(args):
    validate_blueprint_paths(args)
    final_status = 0
    for vehicle in dict.fromkeys(args.vehicles):
        plan_tuple = blueprints.plan_acquisition(
            args.database, args.root, vehicle, sources=tuple(args.source or ("commons", "archive", "source-pages")),
            limit=args.max_results, refresh=args.refresh,
        )
        plan = blueprints.apply_acquisition(plan_tuple) if args.apply else plan_tuple[0]
        print(f"Vehicle: {vehicle}")
        final_status |= finish(plan, args)
    return final_status


def blueprint_package_command(args):
    validate_blueprint_paths(args)
    plan = blueprints.plan_reference_package(args.database, args.root, args.vehicle)
    if not args.apply:
        as_json(blueprints.reference_package(args.database, args.root, args.vehicle))
    return finish(plan, args)


def blueprint_sheet_command(args):
    validate_blueprint_paths(args)
    region_data = json.loads(args.regions.read_text(encoding="utf-8"))
    regions = region_data.get("regions") if isinstance(region_data, dict) else None
    if not isinstance(regions, list):
        raise ValueError("sheet region file requires a JSON regions array")
    sheet_id = region_data.get("reference_id", args.image_id)
    if (not isinstance(sheet_id, str) or args.image_id not in (sheet_id, sheet_id[:16])
            or region_data.get("vehicle", args.vehicle) != args.vehicle):
        raise ValueError("sheet region file belongs to a different vehicle or source image")
    plan = blueprints.plan_processing(
        args.database, args.root, args.vehicle, args.image_id,
        regions=regions, native_size=region_data.get("native_size_px"),
    )
    return finish(plan, args)


def construct_command(args):
    spec_path = args.spec.resolve()
    spec = json.loads(spec_path.read_text(encoding="utf-8"))
    if (args.command == "vehicle-recipe" and isinstance(spec, dict)
            and spec.get("format", "mcho-vehicle-recipe-v1") != EXTERIOR_FORMAT):
        if args.compare or args.review or args.apply:
            raise ValueError("archived vehicle recipes support read-only reference inspection")
        return finish(plan_vehicle_recipe(spec_path, args.assets, references=args.references,
                                          standalone_output=args.output), args)
    if getattr(args, "references", None):
        raise ValueError("declare the reference package or image files in the exterior recipe")
    if args.apply and not args.output:
        raise ValueError("--apply requires an external --output .mqo")
    if args.review and not args.output:
        raise ValueError("--review requires --output")
    if args.output:
        if safe_destination(args.output, ".mqo").is_relative_to(args.assets):
            raise ValueError("choose a staging path outside the configured vehicle assets")
    if args.compare:
        if safe_destination(args.compare, ".png").is_relative_to(args.assets):
            raise ValueError("choose a comparison path outside the configured vehicle assets")
    candidate = build_candidate(spec, spec_path)
    if args.compare:
        comparison_hash = compare_candidate(candidate, args.compare, blender=args.blender)
        for line in candidate.notes:
            print(line)
        print(f"Comparison: {args.compare.resolve()}")
        print(f"Comparison SHA-256: {comparison_hash}")
        return 0
    if args.output:
        return finish(plan_candidate_export(candidate, args.output, args.review), args)
    return finish(Plan(notes=candidate.notes), args)


def render_command(args):
    views = VIEWS if args.views == "all" else tuple(args.views.split(","))
    if not views or any(view not in VIEWS for view in views) or len(set(views)) != len(views):
        raise ValueError("views must be a unique comma-separated selection or all")
    overlays = {}
    for entry in args.reference_overlay:
        view, sep, path = entry.partition("=")
        if not sep or view not in VIEWS:
            raise ValueError("--reference-overlay expects VIEW=PATH with a supported orthographic view")
        if view not in views:
            raise ValueError(f"reference overlay view {view} is not in --views")
        overlays[view] = path
    previews = []
    for value in args.inputs:
        path, vehicle = model_input(args, value)
        if args.lod:
            path = dict(vehicle.dependencies()).get("lod") if vehicle else None
            if path is None or not path.is_file():
                raise ValueError(f"{value} has no enabled dedicated LOD")
        previews.append(prepare(path, vehicle=vehicle, selection=args.object, section=args.section,
                                lod=args.lod, texture=args.texture, untextured=args.untextured,
                                gun_pose=args.gun_pose))
    if args.output.resolve().is_relative_to(args.assets):
        raise ValueError("put preview PNGs outside the asset tree")
    missing, skipped = render(previews, args.output, views=views, blender=args.blender, size=args.size,
                     untextured=args.untextured, ground=args.ground or args.ground_y is not None,
                     ground_y=args.ground_y, replace=args.replace,
                     reference_overlays=overlays)
    print(f"Wrote {args.output} | {len(previews)} models × {len(views)} views")
    if missing:
        print(f"  {len(missing)} unresolved MQO authoring textures used material colors")
    if skipped:
        print(f"  {skipped} n-gons skipped by the MCHeli loader")
    print("  Uses local assets. Live pose, overrides, glass depth sorting and LOD transitions require Minecraft.")
    for preview in previews:
        for note in preview.notes[:6]:
            print(f"  {preview.label}: {note}")
        if len(preview.notes) > 6:
            print(f"  {preview.label}: {len(preview.notes) - 6} more preview notices. Run audit for details.")
    return 0


def silhouette_comparison_command(args):
    path, vehicle = model_input(args, args.input)
    references = {}
    for entry in args.reference:
        view, sep, reference_path = entry.partition("=")
        if not sep or view not in SILHOUETTE_AXES or view in references:
            raise ValueError("--reference expects one VIEW=PATH per front, rear, left, right, or overhead view")
        references[view] = Path(reference_path).resolve()
    scales = {}
    for entry in args.scale:
        view, sep, value = entry.partition("=")
        if not sep or view not in references or view in scales:
            raise ValueError("--scale expects one VIEW=PIXELS_PER_METER per selected reference")
        scale = float(value)
        if not isfinite(scale) or scale <= 0:
            raise ValueError("reference scale must be a positive finite number")
        scales[view] = scale
    if args.output.resolve().is_relative_to(args.assets):
        raise ValueError("put silhouette comparisons outside the asset tree")
    preview = prepare(path, vehicle=vehicle, untextured=True)
    render_silhouette_comparison(preview, references, args.output, scales=scales,
                                 replace=args.replace, size=args.size)
    print(f"Wrote {args.output}")
    return 0


def icon_command(args):
    path, vehicle = model_input(args, args.input)
    if args.in_place:
        if not vehicle or args.output:
            raise ValueError("--in-place needs a vehicle ID and no --output")
        output = vehicle.icon
    elif args.output and not args.output.resolve().is_relative_to(args.assets):
        output = args.output
    else:
        raise ValueError("choose an external --output or explicitly select --in-place")
    if not args.apply:
        print(f"Dry run\n  {'update' if output.exists() else 'create'} {output}")
        return 0
    preview = prepare(path, vehicle=vehicle, texture=args.texture)
    missing, skipped = render([preview], output, views=("three-quarter",), blender=args.blender,
                              size=max(192, args.size * 2), icon_size=args.size, replace=args.in_place)
    print(f"Wrote {output} | {args.size} × {args.size} transparent PNG")
    if missing or skipped:
        print(f"  {len(missing)} unresolved authoring textures | {skipped} unsupported n-gons")
    return 0


def finite(value):
    result = float(value)
    if not isfinite(result):
        raise argparse.ArgumentTypeError("expected a finite number")
    return result


def positive_int(value):
    result = int(value)
    if result < 1:
        raise argparse.ArgumentTypeError("expected a positive integer")
    return result


def parser():
    cli = argparse.ArgumentParser(prog="mcho", description=__doc__)
    cli.add_argument("--assets", type=Path, default=ASSETS, help="asset root containing models/ and textures/")
    cli.add_argument("--cache", type=Path, help="external SQLite model index")
    commands = cli.add_subparsers(dest="command", required=True)

    def command(name, help, handler):
        sub = commands.add_parser(name, help=help)
        sub.set_defaults(handler=handler)
        return sub

    def output_options(sub):
        sub.add_argument("--output", type=Path)
        sub.add_argument("--in-place", action="store_true", help="authorize changing the named target")
        sub.add_argument("--apply", action="store_true", help="write the displayed file plan")

    def selection(sub):
        sub.add_argument("--object", help="exact MQO object name")
        sub.add_argument("--section", action="store_true", help="include objects under a $ marker")

    def report_options(sub):
        sub.add_argument("--limit", type=positive_int, default=12)
        sub.add_argument("--json", action="store_true")

    command("index", "rebuild stale entries in the incremental asset index", index_command)
    find = command("find", "search vehicle IDs, displays, platforms, asset types, and MQO objects", index_command)
    find.add_argument("query", nargs="?", default="")
    find.add_argument("--family", choices=FAMILIES)
    find.add_argument("--platform")
    find.add_argument("--asset", choices=("mqo", "texture", "definition", "lod", "sharedmodel", "interiormodel",
                                          "icon", "overlay", "animation"))
    find.add_argument("--object", help="match any MQO object containing this substring")
    find.add_argument("--uses", help="find vehicles sharing a model, texture, or icon path or filename")
    find.add_argument("--unregistered", action="store_true", help="search MQOs without a recognized vehicle reference")
    find.add_argument("--details", action="store_true")
    report_options(find)

    objects = command("objects", "list MQO objects, dimensions, and materials", objects_command)
    objects.add_argument("input")
    selection(objects)
    report_options(objects)

    for name in ("inspect", "audit"):
        sub = command(name, "check geometry and references or audit an asset family", audit_command)
        sub.add_argument("input", nargs="?")
        sub.add_argument("--all", action="store_true")
        sub.add_argument("--family", choices=FAMILIES, help="restrict --all to one vehicle family")
        sub.add_argument("--face-limit", type=positive_int, default=50000)
        sub.add_argument("--gap", type=finite, default=25, help="island gap in MQO units")
        sub.add_argument("--dimensions", nargs=3, type=finite, help="expected X/Y/Z extents in blocks")
        sub.add_argument("--tolerance", type=finite, default=0.1, help="dimension and contact tolerance in blocks")
        sub.add_argument("--reference", help="explicit compatible reference vehicle for ground comparison")
        sub.add_argument("--ground-y", type=finite, help="reference contact height in blocks")
        selection(sub)
        report_options(sub)

    edit = command("edit", "perform a targeted MQO object edit", edit_command)
    edit.add_argument("input")
    edit.add_argument("operation", choices=("extract", "rename", "merge", "transform", "mirror", "weld", "simplify", "uv"))
    edit.add_argument("--object", action="append", required=True)
    edit.add_argument("--section", action="store_true")
    edit.add_argument("--name")
    for name, default in (("translate", (0, 0, 0)), ("rotate", (0, 0, 0)), ("scale", (1, 1, 1)),
                          ("pivot", (0, 0, 0))):
        edit.add_argument("--" + name, nargs=3, type=finite, default=default)
    edit.add_argument("--reverse", action="store_true")
    edit.add_argument("--axis", choices="xyz", default="x")
    edit.add_argument("--plane", type=finite, default=0)
    edit.add_argument("--tolerance", type=finite, default=0)
    edit.add_argument("--drop-collapsed", action="store_true")
    edit.add_argument("--project", choices=("xy", "xz", "yx", "yz", "zx", "zy"))
    edit.add_argument("--region", nargs=4, type=finite, default=(0, 0, 1, 1))
    edit.add_argument("--uv-scale", nargs=2, type=finite, default=(1, 1))
    edit.add_argument("--uv-offset", nargs=2, type=finite, default=(0, 0))
    output_options(edit)

    copy = command("copy-component", "copy or replace selected MQO geometry", copy_command)
    copy.add_argument("--source", required=True)
    copy.add_argument("--target", required=True)
    copy.add_argument("--object", required=True)
    copy.add_argument("--section", action="store_true")
    copy.add_argument("--under", help="insert under a target $ section marker")
    copy.add_argument("--replace-object", help="replace this target object or section")
    copy.add_argument("--name", help="new object name for a single-object copy")
    copy.add_argument("--compatible-uv", action="store_true", help="confirm cross-atlas UV compatibility")
    output_options(copy)

    variant = command("create-variant", "plan a new vehicle from an explicit base", variant_command)
    variant.add_argument("--base", required=True)
    variant.add_argument("--name", required=True, help="new vehicle ID")
    variant.add_argument("--display-name")
    variant.add_argument("--locale", action="append", default=[])
    recipe = variant.add_mutually_exclusive_group()
    recipe.add_argument("--recipe", help="existing AddRecipe syntax")
    recipe.add_argument("--shapeless-recipe", help="existing AddShapelessRecipe syntax")
    variant.add_argument("--icon", type=Path)
    variant.add_argument("--model", type=Path)
    variant.add_argument("--texture", type=Path)
    lod = variant.add_mutually_exclusive_group()
    lod.add_argument("--lod-from", type=Path)
    lod.add_argument("--generate-lod", action="store_true")
    variant.add_argument("--apply", action="store_true")

    sync = command("sync-definition", "transfer explicitly selected definition keys", sync_command)
    sync.add_argument("--source", required=True)
    sync.add_argument("--target", required=True)
    sync.add_argument("--key", action="append", required=True)
    output_options(sync)

    for name in ("construct", "vehicle-recipe"):
        build = command(name, "validate, compare, or stage explicitly authored exterior geometry",
                        construct_command)
        build.epilog = EXTERIOR_SCHEMA
        build.formatter_class = argparse.RawDescriptionHelpFormatter
        build.add_argument("--spec", type=Path, required=True, help="mcho-exterior-v1 JSON recipe")
        action = build.add_mutually_exclusive_group()
        action.add_argument("--compare", type=Path, help="write a new external reference comparison PNG")
        action.add_argument("--output", type=Path, help="stage a new external MQO after visual approval")
        build.add_argument("--review", type=Path, help="developer comparison record for staging")
        build.add_argument("--blender", help="Blender executable for the textured comparison")
        build.add_argument("--apply", action="store_true", help="write the approved staging MQO")
        if name == "vehicle-recipe":
            build.add_argument("--references", type=Path, help="historical data for archived read-only reviews")

    research_merge = command("research-merge",
                             "merge incremental vehicle research patches into an external reference database",
                             research_merge_command)
    research_merge.add_argument("--database", type=Path, required=True,
                                help="master JSON reference database outside the repository")
    research_merge.add_argument("--patch", type=Path, action="append", required=True,
                                help="incremental JSON patch; may be supplied more than once")
    research_merge.add_argument("--apply", action="store_true",
                                help="write the merged database; default is a dry run")

    blueprint = commands.add_parser(
        "blueprint", help="acquire, catalogue, and process vehicle exterior references"
    )
    blueprint_commands = blueprint.add_subparsers(dest="blueprint_command", required=True)

    def blueprint_command(name, help, handler):
        sub = blueprint_commands.add_parser(name, help=help)
        sub.set_defaults(handler=handler)
        sub.add_argument("--vehicle", required=True, help="exact internal vehicle ID from the research database")
        sub.add_argument("--database", type=Path, default=blueprints.DEFAULT_DATABASE,
                         help="external vehicle_references-v3.json")
        sub.add_argument("--root", type=Path, default=blueprints.DEFAULT_ROOT,
                         help="external blueprint storage root")
        sub.add_argument("--apply", action="store_true", help="authorize downloads or file/database writes")
        return sub

    acquire = blueprint_command("acquire", "search supported public sources by exact historical designation",
                                blueprint_acquire_command)
    acquire.add_argument("--source", action="append",
                         choices=("commons", "archive", "source-pages"),
                         help="source to search; repeat to select multiple (default: both)")
    acquire.add_argument("--refresh", action="store_true", help="repeat a cached source search")
    acquire.add_argument("--max-results", type=positive_int, default=20)

    manual = blueprint_command("import", "import a locally obtained exterior reference with attribution",
                               blueprint_import_command)
    manual.add_argument("--image", type=Path, required=True)
    manual.add_argument("--source-url")
    manual.add_argument("--attribution")
    manual.add_argument("--license")
    manual.add_argument("--variant")
    image_types = ("drawing", "technical_drawing", blueprints.PHOTO_TYPE, "isometric_drawing",
                   "perspective_drawing", "perspective", "unknown")
    manual.add_argument("--image-type", choices=image_types, default="unknown")
    manual.add_argument("--view", choices=blueprints.VIEWS,
                        help="manual view label; does not verify the source or variant")

    select_view = blueprint_command("select", "manually assign a view to an acquired image",
                                    blueprint_select_command)
    select_view.add_argument("--image-id", required=True, help="full or first 16 characters of SHA-256")
    select_view.add_argument("--image-type", choices=image_types)
    select_view.add_argument("--view", required=True, choices=blueprints.VIEWS)
    select_view.add_argument("--crop", nargs=4, type=int, metavar=("X", "Y", "WIDTH", "HEIGHT"))

    process = blueprint_command("process", "crop, split, calibrate, and extract drawing-image contours",
                                blueprint_process_command)
    process.add_argument("--image-id", required=True, help="full or first 16 characters of SHA-256")
    process.add_argument("--view", choices=blueprints.VIEWS, help="manual view selection")
    process.add_argument("--crop", nargs=4, type=int, metavar=("X", "Y", "WIDTH", "HEIGHT"),
                         help="manual rectangle in original-image pixels")
    process.add_argument("--calibration-pixels", type=positive_int,
                         help="measured pixel span of a documented vehicle dimension")
    process.add_argument("--calibration-axis", choices=("overall_length_m", "width_m", "height_m"))
    process.add_argument("--verification-note",
                         help="record manual variant, orthographic-view, and scale-endpoint verification")

    blueprint_status = blueprint_command("status", "show view coverage and verification state",
                                         blueprint_status_command)
    blueprint_status.set_defaults(apply=False)

    batch = blueprint_commands.add_parser("batch", help="acquire references for multiple internal IDs")
    batch.set_defaults(handler=blueprint_batch_command, apply=False)
    batch.add_argument("--database", type=Path, default=blueprints.DEFAULT_DATABASE,
                       help="external vehicle_references-v3.json")
    batch.add_argument("--root", type=Path, default=blueprints.DEFAULT_ROOT,
                       help="external blueprint storage root")
    batch.add_argument("--apply", action="store_true")
    batch.add_argument("vehicles", nargs="+", help="exact internal vehicle IDs")
    batch.add_argument("--source", action="append",
                       choices=("commons", "archive", "source-pages"),
                       help="source to search; repeat to select multiple")
    batch.add_argument("--refresh", action="store_true", help="repeat cached source searches")
    batch.add_argument("--max-results", type=positive_int, default=20)

    package = blueprint_command("package", "generate a recipe-compatible reference package",
                                blueprint_package_command)
    package.set_defaults(apply=False)

    sheet = blueprint_command("sheet", "split and process named regions from a multi-view blueprint sheet",
                              blueprint_sheet_command)
    sheet.add_argument("--image-id", required=True)
    sheet.add_argument("--regions", type=Path, required=True)

    for name, count in (("render", 1), ("compare", 2)):
        sub = command(name, "render matched orthographic MQO preview tiles", render_command)
        sub.add_argument("inputs", nargs=count)
        sub.add_argument("--views", default="three-quarter" if count == 1 else "front,left,three-quarter")
        sub.add_argument("--output", type=Path, required=True)
        sub.add_argument("--blender")
        sub.add_argument("--size", type=positive_int, default=480)
        sub.add_argument("--untextured", action="store_true")
        sub.add_argument("--texture", type=Path)
        sub.add_argument("--ground", action="store_true")
        sub.add_argument("--ground-y", type=finite)
        sub.add_argument("--lod", action="store_true")
        sub.add_argument("--gun-pose", type=finite, nargs=2, metavar=("YAW", "PITCH"),
                         help="pose a tank's main weapon in game angle conventions")
        sub.add_argument("--replace", action="store_true", help="replace an existing preview PNG")
        sub.add_argument("--reference-overlay", action="append", default=[],
                         metavar="VIEW=PATH",
                         help="blend a calibrated orthographic reference image into one rendered view")
        selection(sub)

    silhouette = command("silhouette-comparison",
                         "compare static MQO orthographic silhouettes with reference crops",
                         silhouette_comparison_command)
    silhouette.add_argument("input")
    silhouette.add_argument("--reference", action="append", required=True,
                            metavar="VIEW=PATH")
    silhouette.add_argument("--scale", action="append", default=[], metavar="VIEW=PIXELS_PER_METER")
    silhouette.add_argument("--output", type=Path, required=True)
    silhouette.add_argument("--replace", action="store_true")
    silhouette.add_argument("--size", type=positive_int, default=640)

    icon = command("icon", "generate a transparent inventory icon from actual MQO geometry", icon_command)
    icon.add_argument("input")
    icon.add_argument("--blender")
    icon.add_argument("--texture", type=Path)
    icon.add_argument("--size", choices=(32, 64, 128, 256), type=int, default=64)
    output_options(icon)

    return cli


def main(argv=None):
    cli = parser()
    args = cli.parse_args(argv)
    args.assets = args.assets.resolve()
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(errors="backslashreplace")
    if args.command not in {"construct", "vehicle-recipe"} and not args.assets.is_dir():
        cli.error(f"asset root does not exist: {args.assets}")
    try:
        return args.handler(args)
    except (ValueError, OSError, LookupError, TypeError) as error:
        print(f"mcho: {error}", file=sys.stderr)
        return 2
