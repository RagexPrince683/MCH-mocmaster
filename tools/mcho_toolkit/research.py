"""Merge incremental vehicle research into an external reference database."""
from copy import deepcopy
import json
from math import isfinite
from pathlib import Path

from .variants import Plan


DATABASE_KEYS = {
    "schema_version", "database_name", "scale", "dimension_units", "metadata",
    "researched_vehicles", "unresearched_vehicles",
}
MEASUREMENT_FIELDS = {
    "overall_length_m", "hull_length_m", "width_m", "height_m",
}
def _read_json(path, label):
    path = Path(path).resolve()
    try:
        return json.loads(path.read_text(encoding="utf-8")), path
    except json.JSONDecodeError as error:
        raise ValueError(f"{label} is invalid JSON at line {error.lineno}, column {error.colno}: {path}") from error


def _finite_json(value, location):
    if isinstance(value, float) and not isfinite(value):
        raise ValueError(f"non-finite number at {location}")
    if isinstance(value, dict):
        for key, child in value.items():
            _finite_json(child, f"{location}.{key}")
    elif isinstance(value, list):
        for index, child in enumerate(value):
            _finite_json(child, f"{location}[{index}]")


def _identifier(record, location, *, allow_missing=False):
    identifier = record.get("internal_id")
    if identifier is None and allow_missing:
        return None
    if not isinstance(identifier, str) or not identifier or identifier != identifier.strip():
        raise ValueError(f"{location} requires a nonempty internal_id")
    return identifier


def _validate_database(data, path):
    if not isinstance(data, dict) or not DATABASE_KEYS.issubset(data):
        missing = sorted(DATABASE_KEYS - set(data)) if isinstance(data, dict) else sorted(DATABASE_KEYS)
        raise ValueError(f"database has an incompatible root schema; missing keys: {', '.join(missing)}")
    if isinstance(data["schema_version"], bool) or data["schema_version"] not in (1.0, "1.0"):
        raise ValueError(f"unsupported database schema_version {data['schema_version']!r}: {path}")
    if not isinstance(data["database_name"], str) or not isinstance(data["scale"], str) \
            or not isinstance(data["dimension_units"], str):
        raise ValueError("database_name, scale, and dimension_units must be strings")
    if not isinstance(data["metadata"], dict):
        raise ValueError("database metadata must be a JSON object")
    identifiers = {}
    for group in ("researched_vehicles", "unresearched_vehicles"):
        records = data[group]
        if not isinstance(records, list):
            raise ValueError(f"database {group} must be a JSON array")
        for index, record in enumerate(records):
            location = f"{group}[{index}]"
            if not isinstance(record, dict):
                raise ValueError(f"{location} must be a JSON object")
            identifier = _identifier(record, location, allow_missing=True)
            if identifier is not None:
                if identifier in identifiers:
                    raise ValueError(
                        f"duplicate internal_id {identifier!r} in {identifiers[identifier]} and {location}"
                    )
                identifiers[identifier] = location
    _finite_json(data, "database")
def _kind(value):
    if value is None:
        return None
    if isinstance(value, bool):
        return bool
    if isinstance(value, (int, float)):
        return "number"
    return type(value)


def _compatible_types(value, examples, location):
    if value is None:
        return
    known = {_kind(example) for example in examples if example is not None}
    if not known:
        if ".reference_image_urls." in location and value is not None and not isinstance(value, str):
            raise ValueError(f"incompatible patch schema at {location}: expected string or null")
        if location.endswith((".technical_drawing_urls", ".visual_reference_pages")) \
                and value is not None and not isinstance(value, list):
            raise ValueError(f"incompatible patch schema at {location}: expected array or null")
    if not known:
        return
    actual = _kind(value)
    if actual not in known:
        raise ValueError(
            f"incompatible patch schema at {location}: expected "
            f"{', '.join(sorted(kind.__name__ if isinstance(kind, type) else kind for kind in known))}, "
            f"got {actual.__name__ if isinstance(actual, type) else actual}"
        )


def _validate_patch_value(value, examples, location):
    _compatible_types(value, examples, location)
    if isinstance(value, dict):
        example_dicts = [example for example in examples if isinstance(example, dict)]
        allowed = set().union(*(example.keys() for example in example_dicts)) if example_dicts else set()
        unknown = set(value) - allowed
        extra_measurements = (location.endswith(".dimensions_m")
                              and all(key.endswith("_m") for key in unknown))
        if unknown and not extra_measurements:
            raise ValueError(f"incompatible patch schema at {location}: unknown fields {', '.join(sorted(unknown))}")
        for key, child in value.items():
            if extra_measurements and key in unknown and child is not None \
                    and not (isinstance(child, (int, float)) and not isinstance(child, bool)
                             or isinstance(child, list) and all(
                                 isinstance(item, (int, float)) and not isinstance(item, bool)
                                 for item in child)):
                raise ValueError(f"incompatible patch measurement at {location}.{key}")
            _validate_patch_value(child, [example[key] for example in example_dicts if key in example],
                                  f"{location}.{key}")
    elif isinstance(value, list):
        items = [item for example in examples if isinstance(example, list) for item in example]
        for index, child in enumerate(value):
            _validate_patch_value(child, items, f"{location}[{index}]")


def _validate_patches(records, templates):
    if not isinstance(records, list):
        raise ValueError("research patch must be a JSON array of records")
    seen = set()
    for index, record in enumerate(records):
        location = f"patch[{index}]"
        if not isinstance(record, dict):
            raise ValueError(f"{location} must be a JSON object")
        identifier = _identifier(record, location)
        if identifier in seen:
            raise ValueError(f"duplicate internal_id {identifier!r} in research patches")
        seen.add(identifier)
        _validate_patch_value(record, templates, location)
        _finite_json(record, location)
    return seen


def _list_identity(value, path):
    if not isinstance(value, dict):
        return None
    if path.endswith("visual_reference_pages"):
        return value.get("url")
    if path.endswith("conflicting_measurements"):
        return value.get("field")
    return None


def _is_numeric_tuple(values):
    return bool(values) and all(isinstance(value, (int, float)) and not isinstance(value, bool)
                                for value in values)


def _record_conflict(conflicts, record_id, path, old, new, old_record, patch_record):
    if path.startswith("dimensions_m."):
        field = path.rsplit(".", 1)[-1]
        if field in MEASUREMENT_FIELDS or field.endswith("_m"):
            old_sources = _measurement_sources(old_record, field)
            new_sources = _measurement_sources(patch_record, field)
            detail = (f"{record_id}.{path}: kept {old!r} from {old_sources or ['existing record']}; "
                      f"patch proposed {new!r} from {new_sources or ['patch record']}")
            if detail not in conflicts:
                conflicts.append(detail)
            return
    if old != new:
        conflicts.append(f"{record_id}.{path}: kept populated value {old!r}; patch value {new!r} was not applied")


def _measurement_sources(record, field):
    sources = []
    for conflict in record.get("conflicting_measurements") or []:
        if isinstance(conflict, dict) and conflict.get("field") == field:
            for value in conflict.get("values") or []:
                if isinstance(value, dict) and value.get("source"):
                    sources.append(value["source"])
    return list(dict.fromkeys(sources or record.get("source_urls") or []))


def _merge_value(old, new, path, record_id, conflicts, old_record, patch_record):
    if new is None:
        return deepcopy(old)
    if old is None:
        return deepcopy(new)
    if isinstance(old, dict) and isinstance(new, dict):
        result = deepcopy(old)
        for key, value in new.items():
            child_path = f"{path}.{key}" if path else key
            if key in result:
                result[key] = _merge_value(result[key], value, child_path, record_id, conflicts,
                                           old_record, patch_record)
            elif value is not None:
                result[key] = deepcopy(value)
        return result
    if isinstance(old, list) and isinstance(new, list):
        if not old:
            return deepcopy(new)
        if not new:
            return deepcopy(old)
        if _is_numeric_tuple(old) or _is_numeric_tuple(new):
            if old != new:
                _record_conflict(conflicts, record_id, path, old, new, old_record, patch_record)
            return deepcopy(old)
        result = deepcopy(old)
        for value in new:
            identity = _list_identity(value, path)
            existing_index = next((index for index, item in enumerate(result)
                                   if (identity is not None and _list_identity(item, path) == identity)
                                   or (identity is None and item == value)), None)
            if existing_index is None:
                result.append(deepcopy(value))
            elif identity is not None and isinstance(value, dict):
                result[existing_index] = _merge_value(
                    result[existing_index], value, f"{path}[{identity}]", record_id, conflicts,
                    old_record, patch_record
                )
        return result
    if old != new:
        _record_conflict(conflicts, record_id, path, old, new, old_record, patch_record)
    return deepcopy(old)


def _merge_record(existing, patch, conflicts):
    record_id = patch["internal_id"]
    original = deepcopy(existing)
    merged = deepcopy(existing)
    for key, value in patch.items():
        if key == "eligibility_status" and merged.get(key) == "pending_review" and value is not None:
            merged[key] = deepcopy(value)
            continue
        if key in merged:
            merged[key] = _merge_value(merged[key], value, key, record_id, conflicts, original, patch)
        elif value is not None:
            merged[key] = deepcopy(value)
    return merged


def _explicit_conflicts(records):
    result = []
    for record in records:
        for conflict in record.get("conflicting_measurements") or []:
            if not isinstance(conflict, dict):
                continue
            values = conflict.get("values") or []
            entries = []
            for value in values:
                if isinstance(value, dict):
                    measurement = value.get("value_m", value.get("value", value.get("max_m")))
                    if "value_m" in value and "max_m" in value:
                        measurement = f"{value['value_m']} to {value['max_m']}"
                    source = value.get("source", "source not specified")
                    note = value.get("note")
                    item = f"{measurement!r} ({source}{'; ' + note if note else ''})"
                else:
                    item = repr(value)
                entries.append(item)
            if len(entries) > 1:
                result.append(f"{record['internal_id']}.{conflict.get('field', 'measurement')}: "
                              + " versus ".join(entries))
    return result


def _missing_information(record):
    missing = []
    dimensions = record.get("dimensions_m")
    if not isinstance(dimensions, dict):
        missing.append("dimensions_m")
    else:
        for key, value in dimensions.items():
            if value is None or value == []:
                missing.append(f"dimensions_m.{key}")
        for key in ("overall_length_m", "hull_length_m", "width_m", "height_m"):
            if key not in dimensions and f"dimensions_m.{key}" not in missing:
                missing.append(f"dimensions_m.{key}")
    for key in ("source_urls", "technical_drawing_urls", "visual_reference_pages"):
        if not record.get(key):
            missing.append(key)
    images = record.get("reference_image_urls")
    if not isinstance(images, dict):
        missing.append("reference_image_urls")
    else:
        missing.extend(f"reference_image_urls.{key}" for key, value in images.items() if not value)
    geometry = record.get("geometry_descriptions")
    if not isinstance(geometry, dict):
        missing.append("geometry_descriptions")
    else:
        missing.extend(f"geometry_descriptions.{key}" for key, value in geometry.items() if not value)
    return missing


def _update_metadata(database):
    researched = database["researched_vehicles"]
    unresearched = database["unresearched_vehicles"]
    metadata = database["metadata"]
    researched_csv = sum(record.get("csv_commit") is not None for record in researched)
    unresearched_csv = sum(record.get("csv_commit") is not None for record in unresearched)
    metadata["researched_vehicle_count"] = len(researched)
    metadata["researched_csv_entries"] = researched_csv
    metadata["unresearched_csv_entries"] = unresearched_csv
    metadata["csv_total_entries"] = researched_csv + unresearched_csv


def _coverage_note(database):
    researched = database["researched_vehicles"]
    unresearched = database["unresearched_vehicles"]
    identified_researched = sum(isinstance(record.get("internal_id"), str) for record in researched)
    identified_unresearched = sum(isinstance(record.get("internal_id"), str) for record in unresearched)
    total = identified_researched + identified_unresearched
    percentage = identified_researched / total * 100 if total else 0
    missing_ids = sum(record.get("internal_id") is None for record in researched + unresearched)
    return (f"Coverage (identified records): {identified_researched}/{total} researched "
            f"({percentage:.1f}%); {identified_unresearched} unresearched; "
            f"{missing_ids} records without internal_id excluded.")


def plan_research_merge(database_path, patch_paths, *, repository_root):
    database_path = Path(database_path).resolve()
    repository_root = Path(repository_root).resolve()
    if database_path.is_relative_to(repository_root):
        raise ValueError(f"reference database must be outside the repository: {database_path}")
    if not database_path.is_file():
        raise ValueError(f"reference database not found: {database_path}")
    database, _ = _read_json(database_path, "database")
    _validate_database(database, database_path)

    templates = database["researched_vehicles"]
    if not templates:
        raise ValueError("database has no researched records to define the patch schema")
    patches = []
    patch_ids = set()
    for path in patch_paths:
        values, patch_path = _read_json(path, "research patch")
        if not isinstance(values, list):
            raise ValueError(f"research patch must be a JSON array: {patch_path}")
        for record in values:
            if isinstance(record, dict) and isinstance(record.get("internal_id"), str):
                if record["internal_id"] in patch_ids:
                    raise ValueError(f"duplicate internal_id {record['internal_id']!r} across research patches")
                patch_ids.add(record["internal_id"])
            patches.append(record)
    _validate_patches(patches, templates)

    researched_by_id = {
        record["internal_id"]: record for record in database["researched_vehicles"]
        if isinstance(record.get("internal_id"), str)
    }
    unresearched_by_id = {
        record["internal_id"]: record for record in database["unresearched_vehicles"]
        if isinstance(record.get("internal_id"), str)
    }
    conflicts = []
    changed_records = []
    promoted = 0
    added = 0
    for patch in patches:
        identifier = patch["internal_id"]
        if identifier in researched_by_id:
            merged = _merge_record(researched_by_id[identifier], patch, conflicts)
            index = database["researched_vehicles"].index(researched_by_id[identifier])
            database["researched_vehicles"][index] = merged
            researched_by_id[identifier] = merged
        elif identifier in unresearched_by_id:
            merged = _merge_record(unresearched_by_id[identifier], patch, conflicts)
            database["unresearched_vehicles"].remove(unresearched_by_id[identifier])
            database["researched_vehicles"].append(merged)
            researched_by_id[identifier] = merged
            del unresearched_by_id[identifier]
            promoted += 1
        else:
            merged = deepcopy(patch)
            database["researched_vehicles"].append(merged)
            researched_by_id[identifier] = merged
            added += 1
        changed_records.append(merged)

    explicit = _explicit_conflicts(changed_records)
    conflicts = list(dict.fromkeys(explicit + conflicts))
    _update_metadata(database)

    notes = [
        f"Merged {len(patches)} patch record(s): {promoted} promoted, {added} added, "
        f"{len(patches) - promoted - added} updated.",
        _coverage_note(database),
    ]
    for record in changed_records:
        missing = _missing_information(record)
        if missing:
            notes.append(f"Missing information for {record['internal_id']}: " + ", ".join(missing))
        else:
            notes.append(f"Missing information for {record['internal_id']}: none in the reported fields.")
    if conflicts:
        notes.append(f"Conflicting measurements and preserved populated values ({len(conflicts)}):")
        notes.extend("  " + conflict for conflict in conflicts)
    else:
        notes.append("Conflicting measurements: none reported.")

    plan = Plan(notes=notes)
    encoded = (json.dumps(database, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    plan.add(database_path, encoded, update=True)
    return plan
