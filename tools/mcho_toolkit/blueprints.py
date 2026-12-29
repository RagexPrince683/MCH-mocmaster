"""Acquire, catalogue, and process vehicle blueprint references."""
from datetime import datetime, timezone
import hashlib
import io
import json
import os
from math import isfinite
from pathlib import Path
import re
import ssl
from html.parser import HTMLParser
from urllib.parse import quote, unquote, urlencode, urljoin, urlparse
from urllib.request import HTTPRedirectHandler, HTTPSHandler, Request, build_opener

from .variants import Plan


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DATABASE = REPOSITORY_ROOT / "research" / "vehicles" / "vehicle_references-v3.json"
DEFAULT_ROOT = REPOSITORY_ROOT / "research" / "blueprints"
VIEWS = ("front", "rear", "left", "right", "overhead", "cross-section", "isometric",
         "front-three-quarter", "rear-three-quarter", "other")
ORTHOGRAPHIC_VIEWS = ("front", "rear", "left", "right", "overhead")
DRAWING_TYPES = {"drawing", "technical_drawing", "pdf_page"}
PHOTO_TYPE = "perspective_photograph"
PHOTO_SEARCH = "(photo OR photograph OR side OR front OR rear OR walkaround)"
DRAWING_SEARCH = "(drawing OR blueprint OR diagram OR orthographic)"
PHOTO_PRIORITY = {"left": 1, "right": 1, "side-profile": 1, "front": 2, "rear": 3,
                  "overhead": 4, "front-three-quarter": 5, "rear-three-quarter": 6}
MAX_DOWNLOAD_BYTES = 30 * 1024 * 1024
USER_AGENT = "MCHeliOverdriveBlueprintToolkit/1.0 (public research acquisition)"
DRAWING_TERMS = ("technical drawing", "blueprint", "orthographic", "drawing", "diagram",
                 "schematic", "plan view", "elevation", "section", "cross section", "dimensions")
REPUTABLE_TERMS = ("museum", "archive", "museum archive", "manufacturer", "technical manual")
SAFE_LICENSES = ("cc0", "cc by", "cc-by", "creativecommons.org/licenses/by/",
                 "creativecommons.org/publicdomain/", "public domain", "public-domain", "pdm")
EXTENSIONS = {".png", ".jpg", ".jpeg", ".tif", ".tiff", ".webp", ".bmp"}


def _supported_host(host):
    host = (host or "").casefold()
    return host in ("commons.wikimedia.org", "upload.wikimedia.org", "archive.org",
                    "en.wikipedia.org", "www.wikipedia.org", "tankarchives.com",
                    "www.tankarchives.com", "panzerserra.blogspot.com",
                    "blogger.googleusercontent.com", "lh3.googleusercontent.com") \
        or host.endswith(".archive.org") or host.endswith(".blogspot.com") \
        or host.endswith(".googleusercontent.com")


class _SafeRedirectHandler(HTTPRedirectHandler):
    def redirect_request(self, request, response, code, message, headers, new_url):
        target = urlparse(new_url)
        if target.scheme != "https" or not _supported_host(target.hostname):
            raise ValueError(f"source redirect is outside supported HTTPS hosts: {new_url}")
        return super().redirect_request(request, response, code, message, headers, new_url)


def _read_database(path):
    path = Path(path).resolve()
    if not path.is_file():
        raise ValueError(f"research database not found: {path}")
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as error:
        raise ValueError(f"research database is invalid JSON at line {error.lineno}: {path}") from error
    if not isinstance(data, dict):
        raise ValueError("research database root must be a JSON object")
    return data, path


def _vehicle_record(database, vehicle_id):
    if not isinstance(vehicle_id, str) or not re.fullmatch(r"[A-Za-z0-9_-]+", vehicle_id):
        raise ValueError("vehicle must be an exact internal vehicle identifier")
    groups = [database.get(group, []) for group in ("researched_vehicles", "unresearched_vehicles")]
    if any(not isinstance(group, list) for group in groups):
        raise ValueError("research database vehicle collections must be JSON arrays")
    matches = [
        record for group in ("researched_vehicles", "unresearched_vehicles")
        for record in database.get(group, [])
        if isinstance(record, dict) and record.get("internal_id") == vehicle_id
    ]
    if len(matches) != 1:
        raise ValueError(f"expected exactly one research record for internal_id {vehicle_id!r}, found {len(matches)}")
    record = matches[0]
    designation = record.get("historical_designation")
    if not isinstance(designation, str) or not designation.strip():
        raise ValueError(f"{vehicle_id} has no historical_designation in the research database")
    return record


def _request(url, *, limit=2 * 1024 * 1024):
    parsed = urlparse(url)
    if parsed.scheme != "https":
        raise ValueError(f"automated retrieval requires HTTPS: {url}")
    if not _supported_host(parsed.hostname):
        raise ValueError(f"automated retrieval is not enabled for this host: {parsed.hostname}")
    request = Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json,image/*"})
    try:
        import certifi
        context = ssl.create_default_context(cafile=certifi.where())
    except ImportError:
        context = ssl.create_default_context()
    opener = build_opener(_SafeRedirectHandler, HTTPSHandler(context=context))
    with opener.open(request, timeout=25) as response:
        data = response.read(limit + 1)
        if len(data) > limit:
            raise ValueError(f"response exceeds {limit} bytes: {url}")
        return data, response.headers.get("Content-Type", "")


def _json_request(url):
    data, _ = _request(url)
    try:
        return json.loads(data.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise ValueError(f"invalid JSON response from {url}") from error


def _license_allowed(value):
    text = re.sub(r"<[^>]*>", " ", str(value or "")).casefold()
    return any(token in text for token in SAFE_LICENSES)


def _score_candidate(candidate, designation):
    text = " ".join(str(candidate.get(key) or "")
                    for key in ("title", "description", "variant")).casefold()
    score = 0
    if designation.casefold() in text:
        score += 100
    for word in ("orthographic", "technical drawing", "scale drawing", "blueprint",
                 "dimensioned drawing", "technical manual", "plan view", "elevation"):
        if word in text:
            score += 45
    for word in DRAWING_TERMS:
        if word in text:
            score += 15
    for word in REPUTABLE_TERMS:
        if word in text:
            score += 12
    return score


def _commons_search(designation, limit, *, photographs=False):
    query = f'"{designation}" {PHOTO_SEARCH if photographs else DRAWING_SEARCH}'
    params = urlencode({
        "action": "query", "format": "json", "generator": "search",
        "gsrsearch": query, "gsrnamespace": 6, "gsrlimit": min(limit, 50),
        "prop": "imageinfo", "iiprop": "url|size|mime|extmetadata",
    })
    payload = _json_request("https://commons.wikimedia.org/w/api.php?" + params)
    pages = payload.get("query", {}).get("pages", {})
    candidates = []
    for page in pages.values():
        info = (page.get("imageinfo") or [{}])[0]
        metadata = info.get("extmetadata") or {}
        license_name = metadata.get("LicenseShortName", {}).get("value", "")
        if not _license_allowed(license_name):
            continue
        image_url = info.get("url")
        if not image_url or urlparse(image_url).hostname not in ("upload.wikimedia.org",):
            continue
        candidates.append({
            "provider": "Wikimedia Commons",
            "title": page.get("title", ""),
            "url": image_url,
            "page_url": "https://commons.wikimedia.org/wiki/" + quote(page.get("title", "").replace(" ", "_")),
            "license": license_name,
            "attribution": metadata.get("Artist", {}).get("value")
                            or metadata.get("Credit", {}).get("value"),
            "description": metadata.get("ImageDescription", {}).get("value", ""),
            "variant": designation if designation.casefold() in
                       " ".join((page.get("title", ""), metadata.get("ImageDescription", {}).get("value", ""))).casefold()
                       else None,
            "mime": info.get("mime"),
            "size": info.get("size"),
            "view_guess": _view_guess(page.get("title", "")),
            "photo_search": photographs,
        })
    return candidates


def _archive_search(designation, limit, *, photographs=False):
    query = (f'title:"{designation}" AND mediatype:image '
             f'AND {PHOTO_SEARCH if photographs else DRAWING_SEARCH}')
    params = urlencode({"q": query, "fl[]": ["identifier", "title", "description", "mediatype"],
                        "rows": min(limit, 50), "output": "json"}, doseq=True)
    payload = _json_request("https://archive.org/advancedsearch.php?" + params)
    candidates = []
    for item in payload.get("response", {}).get("docs", []):
        if len(candidates) >= limit:
            break
        identifier = item.get("identifier")
        if not identifier:
            continue
        metadata = _json_request("https://archive.org/metadata/" + quote(identifier, safe=""))
        license_url = metadata.get("metadata", {}).get("licenseurl", "")
        if not _license_allowed(license_url):
            continue
        files = metadata.get("files", [])
        for file in files:
            if len(candidates) >= limit:
                break
            name = file.get("name", "")
            if Path(name).suffix.casefold() not in EXTENSIONS \
                    or str(file.get("private", "")).casefold() == "true":
                continue
            try:
                size = int(file.get("size", 0))
            except (TypeError, ValueError):
                size = 0
            if size > MAX_DOWNLOAD_BYTES:
                continue
            image_url = "https://archive.org/download/{}/{}".format(
                quote(identifier, safe=""), quote(name, safe="/"))
            candidates.append({
                "provider": "Internet Archive",
                "title": item.get("title") or name,
                "url": image_url,
                "page_url": "https://archive.org/details/" + quote(identifier, safe=""),
                "license": license_url,
                "attribution": metadata.get("metadata", {}).get("creator"),
                "description": " ".join((str(item.get("description") or ""), name)),
                "variant": designation if designation.casefold() in
                           " ".join((str(item.get("title", "")), str(item.get("description", "")))).casefold()
                           else None,
                "mime": file.get("format"),
                "size": size or None,
                "view_guess": _view_guess(name + " " + str(item.get("title", ""))),
                "photo_search": photographs,
            })
    return candidates


def _view_guess(value):
    text = str(value).casefold().replace("_", " ").replace("-", " ")
    if re.search(r"\b(?:three quarter|3[ /]4|three quarters)\b", text):
        front, rear = (bool(re.search(pattern, text)) for pattern in (r"\bfront\b", r"\brear\b"))
        if front != rear:
            return "front-three-quarter" if front else "rear-three-quarter"
        return None
    terms = {
        "front": ("front", "fore", "bow"),
        "rear": ("rear", "back", "stern"),
        "left": ("left side", "left profile", "port side", "left view"),
        "right": ("right side", "right profile", "starboard", "right view"),
        "overhead": ("overhead", "top view", "plan view", "top plan"),
        "cross-section": ("cross section", "section"),
        "isometric": ("isometric", "axonometric", "3d view"),
    }
    matches = [view for view, aliases in terms.items()
               if any(re.search(r"\b" + re.escape(alias) + r"\b", text) for alias in aliases)]
    if not matches and re.search(r"\b(?:side view|side profile|side elevation)\b", text):
        return "side-profile"
    return matches[0] if len(matches) == 1 else None


def _classify_image(title, description="", url="", view_hint=None):
    text = " ".join((str(title), str(description), unquote(urlparse(str(url)).path.rsplit("/", 1)[-1]),
                     str(view_hint or ""))).casefold()
    view = _view_guess(text)
    drawing_terms = ("technical drawing", "blueprint", "orthographic", "scale drawing",
                     "schematic", "diagram", "drawing")
    drawing = any(re.search(r"\b" + term + r"\b", text) for term in drawing_terms)
    photo = bool(re.search(r"\b(?:photos?|photographs?|snapshot|walkaround)\b", text))
    isometric = bool(re.search(r"\b(?:isometric|axonometric|3d view)\b", text))
    if isometric and (drawing or not photo):
        return view, "isometric_drawing"
    if photo:
        return view, PHOTO_TYPE
    if "perspective" in text or view in ("front-three-quarter", "rear-three-quarter"):
        return view, "perspective_drawing" if drawing else "unknown"
    if drawing:
        return view, "technical_drawing" if "technical" in text or "blueprint" in text else "drawing"
    return view, "unknown"


class _ImageHTMLParser(HTMLParser):
    def __init__(self, page_url):
        super().__init__()
        self.page_url = page_url
        self.images = []
        self.caption_tag = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        tag = tag.casefold()
        if self.images and (tag == "figcaption" or "tr-caption" in (attrs.get("class") or "").split()):
            self.caption_tag = tag
            self.images[-1]["caption"] = ""
        if tag != "img":
            return
        url = attrs.get("data-src") or attrs.get("src") or attrs.get("data-original")
        if not url:
            return
        url = urljoin(self.page_url, url.strip())
        if url.startswith("https://"):
            self.images.append({
                "url": url,
                "alt": attrs.get("alt", ""),
                "title": attrs.get("title", ""),
            })

    def handle_data(self, data):
        if self.caption_tag and data.strip():
            self.images[-1]["caption"] += " " + data.strip()

    def handle_endtag(self, tag):
        if tag == self.caption_tag:
            self.caption_tag = None


def _designations(record):
    aliases = record.get("aliases") or []
    if not isinstance(aliases, list):
        aliases = []
    values = [record["historical_designation"], *aliases, record["internal_id"].replace("_", " ")]
    return list(dict.fromkeys(value.strip() for value in values
                              if isinstance(value, str) and value.strip()))[:4]


def _source_pages(record):
    pages = {}
    for item in record.get("visual_reference_pages") or []:
        if isinstance(item, dict) and isinstance(item.get("url"), str):
            pages[item["url"]] = item
    for url in record.get("source_urls") or []:
        if isinstance(url, str):
            pages.setdefault(url, {})
    return {re.sub(r"^http://", "https://", url): item for url, item in pages.items()}


def _source_page_search(record, unavailable):
    candidates = []
    drawing_urls = record.get("technical_drawing_urls") or []
    if isinstance(drawing_urls, str):
        drawing_urls = [drawing_urls]
    for item in drawing_urls if isinstance(drawing_urls, list) else []:
        metadata = {"url": item} if isinstance(item, str) else item
        if not isinstance(metadata, dict) or not isinstance(metadata.get("url"), str):
            continue
        url = metadata["url"]
        candidates.append({"provider": "database source page", "title": metadata.get("title") or "Technical drawing",
                           "url": url, "page_url": metadata.get("page_url") or url,
                           "description": metadata.get("description"), "license": metadata.get("license") or "unknown",
                           "attribution": metadata.get("attribution"), "variant": metadata.get("variant")})
    pages = _source_pages(record)
    for page_url, metadata in pages.items():
        try:
            data, content_type = _request(page_url, limit=8 * 1024 * 1024)
        except (OSError, ValueError) as error:
            unavailable.append({"source": page_url, "reason": str(error)})
            continue
        if "text/html" not in content_type.casefold():
            unavailable.append({"source": page_url, "reason": "source is not a supported HTML page"})
            continue
        parser = _ImageHTMLParser(page_url)
        parser.feed(data.decode("utf-8", "replace"))
        page_candidates = []
        for image in parser.images:
            url = image["url"]
            if not _supported_host(urlparse(url).hostname):
                continue
            title = image["title"] or image.get("caption", "").strip() or unquote(Path(urlparse(url).path).name)
            view, image_type = _classify_image(title, image["alt"], url)
            page_candidates.append({
                "provider": "database source page",
                "title": title,
                "url": url,
                "page_url": page_url,
                "license": metadata.get("license") or "unknown",
                "attribution": metadata.get("attribution") or "Source page; rights holder unverified",
                "description": image["alt"],
                "variant": metadata.get("variant"),
                "view_guess": view,
                "image_type": image_type,
            })
        candidates.extend(page_candidates)
        if not page_candidates:
            unavailable.append({"source": page_url,
                                "reason": "no reference images identified in page metadata"})
    return candidates


def targeted_search_references(record, sources, limit):
    providers = {"commons": _commons_search, "archive": _archive_search}
    rows, unavailable = [], []
    designations = _designations(record)
    for source in sources:
        if source == "source-pages":
            rows.extend(_source_page_search(record, unavailable))
            continue
        for photographs in (False, True):
            for designation in designations:
                try:
                    rows.extend(providers[source](designation, limit, photographs=photographs))
                except (OSError, ValueError) as error:
                    unavailable.append({"source": source, "query": designation, "reason": str(error)})
                    break
    ranked = {}
    for candidate in rows:
        title = str(candidate.get("title") or "")
        description = str(candidate.get("description") or "")
        metadata = re.sub(r"[^a-z0-9]+", " ", (title + " " + description).casefold()).strip()
        matches = [name for name in designations if
                   " " + re.sub(r"[^a-z0-9]+", " ", name.casefold()).strip() + " " in " " + metadata + " "]
        view, image_type = _classify_image(title, description, candidate["url"])
        view = view or candidate.get("view_guess")
        if image_type == "unknown" and matches and (candidate.get("photo_search") or view in PHOTO_PRIORITY):
            image_type = PHOTO_TYPE
        if image_type == PHOTO_TYPE:
            if not matches or re.search(r"\b(?:thumbnail|scale model|model kit|video game|screenshot)\b", metadata):
                continue
            priority = PHOTO_PRIORITY.get(view, 7)
        elif image_type in DRAWING_TYPES:
            if not matches and candidate["provider"] != "database source page":
                continue
            priority = 0
        else:
            continue
        candidate.update(
            image_type=image_type,
            view_guess=view,
            variant_match="designation_in_metadata" if matches else "uncertain",
            priority=priority,
        )
        score = _score_candidate(candidate, record["historical_designation"])
        score += 30 if candidate["view_guess"] in ORTHOGRAPHIC_VIEWS else 0
        score += 35 if matches else 0
        candidate["relevance_score"] = score
        current = ranked.get(candidate["url"])
        if current is None or (priority, -score) < (current["priority"], -current["relevance_score"]):
            ranked[candidate["url"]] = candidate
    return sorted(ranked.values(), key=lambda row: (row["priority"], -row["relevance_score"], row["url"])), unavailable


def _manifest_path(root, vehicle_id):
    return root / vehicle_id / "blueprints.json"


def _rejected_path(root, vehicle_id):
    return root / vehicle_id / "rejected.json"


def _load_rejections(root, vehicle_id):
    path = _rejected_path(root, vehicle_id)
    if not path.is_file():
        return {"internal_id": vehicle_id, "rejected": []}, path
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as error:
        raise ValueError(f"rejected-reference file is invalid JSON at line {error.lineno}: {path}") from error
    if not isinstance(data, dict) or data.get("internal_id") != vehicle_id \
            or not isinstance(data.get("rejected"), list):
        raise ValueError(f"incompatible rejected-reference file: {path}")
    if any(not isinstance(item, dict) for item in data["rejected"]):
        raise ValueError(f"rejected-reference entries must be objects: {path}")
    return data, path


def _rejection_keys(rejections):
    hashes, urls = set(), set()
    for item in rejections.get("rejected", []):
        if item.get("image_hash_sha256") and item.get("reason") != "duplicate_image":
            hashes.add(item["image_hash_sha256"])
        if item.get("source_url") and item.get("exclude_source_url", True):
            urls.add(item["source_url"])
    return hashes, urls


def _record_rejection(rejections, candidate, digest, reason, *, assessment=None, status="rejected",
                      exclude_url=True, page_number=None):
    hashes, urls = _rejection_keys(rejections)
    if (digest in hashes and not exclude_url) or (exclude_url and candidate.get("url") in urls):
        return False
    row = {
        "image_hash_sha256": digest,
        "source_url": candidate.get("url"),
        "source_page_url": candidate.get("page_url"),
        "source_title": candidate.get("title"),
        "provider": candidate.get("provider"),
        "attribution": candidate.get("attribution"),
        "license": candidate.get("license"),
        "reason": reason,
        "local_status": status,
        "exclude_source_url": exclude_url,
    }
    if page_number is not None:
        row["pdf_page"] = page_number
    if assessment is not None:
        row["visual_content"] = assessment
    rejections["rejected"].append(row)
    return True


def _plan_rejections(plan, rejections, path):
    encoded = (json.dumps(rejections, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    plan.add(path, encoded, update=path.is_file())


def _visual_content(image):
    """Classify drawing-like versus photographic pixels without asserting vehicle identity."""
    from PIL import ImageFilter, ImageStat
    sample = image.convert("RGB")
    sample.thumbnail((96, 96))
    if sample.width < 1 or sample.height < 1:
        return {"class": "uncertain", "confidence": 0.0, "method": "pixel-statistics-v1"}
    gray = sample.convert("L")
    gray_mean, gray_deviation = ImageStat.Stat(gray).mean[0], ImageStat.Stat(gray).stddev[0]
    hsv = sample.convert("HSV")
    saturation = ImageStat.Stat(hsv).mean[1]
    pixels = list(gray.getdata())
    bright = sum(value >= 225 for value in pixels) / len(pixels)
    ink = sum(value <= 190 for value in pixels) / len(pixels)
    edges = list(gray.filter(ImageFilter.FIND_EDGES).getdata())
    edge_density = sum(value >= 35 for value in edges) / len(edges)
    if bright >= 0.40 and 0.008 <= ink <= 0.48 and saturation <= 45 \
            and 0.015 <= edge_density <= 0.42:
        return {
            "class": "technical_drawing_candidate",
            "confidence": round(min(0.94, 0.55 + bright * 0.24 + edge_density * 0.35), 3),
            "method": "pixel-statistics-v1",
            "features": {"bright_background_ratio": round(bright, 3),
                         "dark_ink_ratio": round(ink, 3),
                         "edge_density": round(edge_density, 3),
                         "mean_saturation": round(saturation, 2)},
        }
    if gray_deviation >= 30 and edge_density >= 0.035:
        image_class = "photograph_candidate" if saturation < 55 else "color_image_candidate"
        confidence = min(0.75, 0.4 + edge_density * 0.3 + gray_deviation / 300)
    else:
        image_class, confidence = "uncertain", 0.35
    return {
        "class": image_class,
        "confidence": round(confidence, 3),
        "method": "pixel-statistics-v1",
        "features": {"mean_gray": round(gray_mean, 2),
                     "gray_deviation": round(gray_deviation, 2),
                     "bright_background_ratio": round(bright, 3),
                     "dark_ink_ratio": round(ink, 3),
                     "edge_density": round(edge_density, 3),
                     "mean_saturation": round(saturation, 2)},
    }


def _content_decision(candidate, assessment):
    content = assessment.get("class")
    if candidate.get("image_type") == PHOTO_TYPE:
        if content in {"photograph_candidate", "color_image_candidate"}:
            return "accept", PHOTO_TYPE
        return "uncertain", "photograph requires direct review"
    if content == "technical_drawing_candidate":
        return "accept", "technical_drawing"
    if candidate.get("image_type") in DRAWING_TYPES and assessment.get("class") == "uncertain" \
            and assessment.get("features", {}).get("gray_deviation", 0) >= 12:
        return "accept", candidate["image_type"]
    return "uncertain", "visual_content_not_sufficiently_specific"


def _empty_manifest(vehicle_id, designation):
    return {
        "schema_version": 1,
        "internal_id": vehicle_id,
        "historical_designation": designation,
        "references": [],
        "missing_views": list(VIEWS),
        "updated_at": None,
    }


def _load_manifest(root, vehicle_id, designation):
    path = _manifest_path(root, vehicle_id)
    if not path.is_file():
        return _empty_manifest(vehicle_id, designation), path
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as error:
        raise ValueError(f"blueprint manifest is invalid JSON at line {error.lineno}: {path}") from error
    if not isinstance(data, dict) or data.get("internal_id") != vehicle_id \
            or not isinstance(data.get("references"), list):
        raise ValueError(f"incompatible blueprint manifest: {path}")
    if any(not isinstance(reference, dict) for reference in data["references"]):
        raise ValueError(f"blueprint manifest references must be objects: {path}")
    data["historical_designation"] = designation
    return data, path


def _save_metadata(plan, database, database_path, record, manifest, manifest_path):
    candidates = _candidate_views(manifest)
    manifest["missing_views"] = [view for view in VIEWS if view not in candidates]
    manifest["updated_at"] = datetime.now(timezone.utc).isoformat()
    encoded_manifest = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    plan.add(manifest_path, encoded_manifest, update=manifest_path.is_file())
    record["blueprint_references"] = {
        "manifest_path": Path(os.path.relpath(manifest_path, database_path.parent)).as_posix(),
        "reference_count": len(manifest["references"]),
        "missing_views": manifest["missing_views"],
        "missing_verified_views": _missing_verified_views(_calibrated_coverage(manifest)),
        "uncertain_variant_match_count": sum(
            reference.get("variant_match") == "uncertain" for reference in manifest["references"]
        ),
        "unverified_reference_count": sum(
            reference.get("verification_status") != "verified" for reference in manifest["references"]
        ),
        "verification_status": "unverified",
    }
    encoded_db = (json.dumps(database, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    plan.add(database_path, encoded_db, update=True)


def _require_pillow():
    try:
        import PIL
    except ImportError as error:
        raise ValueError("blueprint image processing requires Pillow from tools/requirements-dev.txt") from error


def _open_image(data, *, mode="RGB"):
    _require_pillow()
    from PIL import Image, UnidentifiedImageError
    try:
        image = Image.open(io.BytesIO(data))
        if image.width * image.height > 40_000_000:
            raise ValueError("image exceeds the 40-megapixel processing limit")
        image.load()
    except (UnidentifiedImageError, Image.DecompressionBombError, OSError) as error:
        raise ValueError("reference is not a supported, readable image") from error
    return image.convert(mode)


def _extract_pdf_pages(data):
    """Extract PDF pages if an optional PDF renderer is installed."""
    try:
        import fitz
    except ImportError:
        fitz = None
    if fitz is not None:
        document = fitz.open(stream=data, filetype="pdf")
        pages = []
        for page in document:
            pixmap = page.get_pixmap(matrix=fitz.Matrix(2, 2), alpha=False)
            pages.append(pixmap.tobytes("png"))
        document.close()
        return pages
    try:
        from pypdf import PdfReader
    except ImportError:
        try:
            from PyPDF2 import PdfReader
        except ImportError:
            return None
    reader = PdfReader(io.BytesIO(data), strict=False)
    if hasattr(reader, "pages"):
        return [None for _ in reader.pages]
    return None


def _extension_for(image_data, hint=""):
    from PIL import Image, UnidentifiedImageError
    try:
        with Image.open(io.BytesIO(image_data)) as image:
            fmt = (image.format or "").casefold()
    except (UnidentifiedImageError, OSError, ValueError) as error:
        raise ValueError("reference is not a supported, readable image") from error
    extensions = {"jpeg": ".jpg", "png": ".png", "tiff": ".tif", "bmp": ".bmp", "webp": ".webp"}
    extension = extensions.get(fmt)
    if extension is None:
        suffix = Path(urlparse(hint).path).suffix.casefold()
        extension = suffix if suffix in EXTENSIONS else ".png"
    return extension


def _reference_record(digest, original, *, url=None, page_url=None, attribution=None,
                      license_name=None, variant=None, provider="manual import", view=None,
                      view_guess=None, match="uncertain", source_title=None,
                      source_description=None, queried_designation=None, image_type="unknown"):
    return {
        "image_hash_sha256": digest,
        "original_path": original,
        "source_url": url,
        "source_page_url": page_url,
        "source_title": source_title,
        "source_description": source_description,
        "attribution": attribution,
        "license": license_name,
        "provider": provider,
        "retrieval_method": "public HTTPS API" if provider != "manual import" else "manual local import",
        "queried_designation": queried_designation,
        "variant": variant,
        "variant_match": match,
        "view": view,
        "view_guess": view_guess,
        "view_assignment": "manual" if view else None,
        "image_type": image_type,
        "verification_status": "unverified",
        "processing": [],
    }


def _plan_image(plan, root, vehicle_id, image_data, reference, manifest):
    if (root.is_relative_to(REPOSITORY_ROOT)
            and not _license_allowed(reference.get("license"))):
        raise ValueError("use an external --root for originals without confirmed redistribution rights")
    image = _open_image(image_data)
    extension = _extension_for(image_data, reference.get("source_url") or "")
    digest = hashlib.sha256(image_data).hexdigest()
    reference["image_hash_sha256"] = digest
    references = manifest["references"]
    if any(item.get("image_hash_sha256") == digest for item in references):
        plan.notes.append(f"Duplicate image skipped (SHA-256 {digest[:16]})")
        return False
    cache_path = root / ".cache" / (digest + extension)
    original_path = root / vehicle_id / "originals" / (digest + extension)
    reference["original_path"] = original_path.relative_to(root).as_posix()
    if cache_path.is_file():
        if hashlib.sha256(cache_path.read_bytes()).hexdigest() != digest:
            raise ValueError(f"cached image hash does not match its filename: {cache_path}")
        plan.notes.append(f"Reusing cached image content (SHA-256 {digest[:16]})")
    else:
        plan.add(cache_path, image_data)
    if original_path.is_file():
        if hashlib.sha256(original_path.read_bytes()).hexdigest() != digest:
            raise ValueError(f"existing original hash does not match its filename: {original_path}")
        plan.notes.append(f"Reusing existing original (SHA-256 {digest[:16]})")
    else:
        plan.add(original_path, image_data)
    reference["width_px"], reference["height_px"] = image.size
    references.append(reference)
    return True


def _calibrated_coverage(manifest):
    return {processed.get("view") or reference.get("view")
            for reference in manifest["references"]
            for processed in reference.get("processing", [])
            if verified_panel(reference, processed)}


def verified_panel(reference, processed):
    scale = processed.get("pixels_per_meter")
    return (reference.get("image_type") in DRAWING_TYPES
            and (processed.get("view") or reference.get("view")) in ORTHOGRAPHIC_VIEWS
            and processed.get("verification_status") == "verified"
            and processed.get("scale", {}).get("status") == "documented_dimension_endpoint"
            and isinstance(scale, (int, float)) and isfinite(scale) and scale > 0)


def _missing_verified_views(coverage):
    missing = [view for view in ("front", "rear", "overhead") if view not in coverage]
    if not coverage.intersection(("left", "right")):
        missing.append("side (left or right)")
    return missing


def plan_acquisition(database_path, root, vehicle_id, *, sources=("commons", "archive"), limit=20,
                     refresh=False):
    if not 1 <= limit <= 50:
        raise ValueError("max results must be between 1 and 50")
    sources = tuple(dict.fromkeys(sources))
    if set(sources) - {"commons", "archive", "source-pages"}:
        raise ValueError("unsupported automated source")
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    designation = record["historical_designation"]
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, designation)
    rejections, rejections_path = _load_rejections(root, vehicle_id)
    rejected_hashes, rejected_urls = _rejection_keys(rejections)
    plan = Plan(notes=[f"Exact database identifier: {vehicle_id}",
                       f"Historical designation: {designation}"])
    missing = _missing_verified_views(_calibrated_coverage(manifest))
    existing_hashes = {item.get("image_hash_sha256") for item in manifest["references"]}
    if not missing and not refresh:
        plan.notes.append("Verified orthographic coverage is complete. Reusing catalogued references.")
        return (plan, [], database, database_path, record, manifest, manifest_path, root,
                existing_hashes, None, rejections, rejections_path)
    plan.notes.append("Views needing manual verification: " + ", ".join(missing or ["none"]))
    inputs = {"version": 3, "vehicle": vehicle_id, "sources": sorted(sources),
              "designations": _designations(record), "source_pages": _source_pages(record),
              "drawing_urls": record.get("technical_drawing_urls")}
    cache_key = hashlib.sha256(json.dumps(inputs, sort_keys=True).encode("utf-8")).hexdigest()
    cache_path = root / ".cache" / "search" / (cache_key + ".json")
    search = None
    if cache_path.is_file() and not refresh:
        try:
            cached = json.loads(cache_path.read_text(encoding="utf-8"))
            if isinstance(cached, dict) and isinstance(cached.get("candidates"), list):
                search = cached
        except json.JSONDecodeError:
            pass
    if search is None:
        rows, unavailable = targeted_search_references(record, sources, min(50, max(limit, 20)))
        search = {"candidates": rows, "unavailable": unavailable}
    else:
        plan.notes.append("Reusing cached search results. Use --refresh to query the sources again.")
    for url, reason in search.get("unavailable_images", {}).items():
        plan.notes.append(f"Unavailable image: {url} ({reason})")
    for item in search.get("unavailable", []):
        plan.notes.append(f"Unavailable: {item['source']} ({item['reason']})")
    existing_urls = {item.get("source_url") for item in manifest["references"]}
    candidates = [candidate for candidate in search["candidates"]
                  if candidate["url"] not in rejected_urls | existing_urls
                  and candidate.get("image_hash_sha256") not in rejected_hashes | existing_hashes
                  and candidate["url"] not in search.get("unavailable_images", {})]
    candidates = candidates[:limit]
    for candidate in candidates:
        plan.notes.append(f"{candidate['provider']} | {candidate['image_type']} | "
                          f"{candidate.get('view_guess') or 'view unassigned'} | "
                          f"{candidate['title']} | {candidate['url']}")
    if not candidates:
        plan.notes.append("No new candidates. Select existing references or import attributed exterior images.")
    if missing:
        plan.notes.append("Automated selection requires manual view, variant, and scale review.")
    return (plan, candidates, database, database_path, record, manifest, manifest_path, root,
            existing_hashes, (cache_path, search), rejections, rejections_path)


def apply_acquisition(plan_tuple):
    (plan, candidates, database, database_path, record, manifest, manifest_path, root,
     existing_hashes, search_cache, rejections, rejections_path) = plan_tuple
    if candidates:
        _require_pillow()
    total_bytes = 0
    downloaded = 0
    existing_urls = {item.get("source_url") for item in manifest["references"]}
    search = search_cache[1] if search_cache is not None else {}
    unavailable_images = search.setdefault("unavailable_images", {})
    rejected_hashes, _ = _rejection_keys(rejections)
    for candidate in candidates:
        if root.is_relative_to(REPOSITORY_ROOT) and not _license_allowed(candidate.get("license")):
            plan.notes.append(f"External --root required for unknown-license original: {candidate['url']}")
            continue
        if candidate["url"] in existing_urls:
            plan.notes.append(f"Already catalogued source URL: {candidate['url']}")
            continue
        remaining_bytes = 100 * 1024 * 1024 - total_bytes
        if remaining_bytes < 1:
            plan.notes.append("Stopped at the 100 MiB per-run download limit.")
            break
        if candidate.get("size") and candidate["size"] > MAX_DOWNLOAD_BYTES:
            plan.notes.append(f"Skipped over-size image: {candidate['url']}")
            continue
        if candidate.get("size") and candidate["size"] > remaining_bytes:
            plan.notes.append(f"Skipped image exceeding the remaining per-run download budget: {candidate['url']}")
            continue
        if not candidate.get("size") and remaining_bytes < MAX_DOWNLOAD_BYTES:
            plan.notes.append("Stopped before an image of unknown size could exceed the 100 MiB run limit.")
            break
        try:
            image_data, content_type = _request(candidate["url"], limit=min(MAX_DOWNLOAD_BYTES, remaining_bytes))
        except (OSError, ValueError) as error:
            unavailable_images[candidate["url"]] = str(error)
            plan.notes.append(f"Unavailable image: {candidate['url']} ({error})")
            continue
        total_bytes += len(image_data)
        if content_type.casefold().startswith("application/pdf") or candidate["url"].casefold().endswith(".pdf"):
            try:
                pages = _extract_pdf_pages(image_data)
            except (OSError, RuntimeError, ValueError) as error:
                unavailable_images[candidate["url"]] = str(error)
                plan.notes.append(f"Unavailable PDF: {candidate['url']} ({error})")
                continue
            if pages and any(pages):
                existing_urls.add(candidate["url"])
                plan.notes.append(
                    f"Extracted {len(pages)} PDF pages: {candidate['url']}"
                )
                for page_number, page_data in enumerate(pages, 1):
                    if page_data is None:
                        continue
                    digest = hashlib.sha256(page_data).hexdigest()
                    if digest in existing_hashes | rejected_hashes:
                        continue
                    try:
                        page_image = _open_image(page_data)
                    except ValueError:
                        _record_rejection(rejections, candidate, digest, "corrupted_pdf_page",
                                          status="rejected", exclude_url=False,
                                          page_number=page_number)
                        continue
                    if page_image.width < 640 or page_image.height < 480:
                        _record_rejection(rejections, candidate, digest, "low_resolution_pdf_page",
                                          status="rejected", exclude_url=False,
                                          page_number=page_number)
                        continue
                    assessment = _visual_content(page_image)
                    decision, image_type = _content_decision(candidate, assessment)
                    if decision != "accept":
                        _record_rejection(rejections, candidate, digest,
                                          "visual_content_not_accepted", assessment=assessment,
                                          status="uncertain", exclude_url=False,
                                          page_number=page_number)
                        plan.notes.append(
                            f"PDF page {page_number} retained as uncertain metadata only: "
                            f"{candidate['url']}"
                        )
                        continue
                    reference = _reference_record(
                        digest, "", url=candidate["url"], page_url=candidate["page_url"],
                        attribution=candidate.get("attribution"), license_name=candidate.get("license"),
                        variant=candidate.get("variant"), provider=candidate["provider"],
                        view_guess=None, match="uncertain",
                        source_title=f"{candidate.get('title')} page {page_number}",
                        source_description=candidate.get("description"),
                        queried_designation=record["historical_designation"],
                        image_type=image_type,
                    )
                    reference["pdf_page"] = page_number
                    reference["visual_content"] = assessment
                    if _plan_image(plan, root, record["internal_id"], page_data, reference, manifest):
                        downloaded += 1
                        existing_hashes.add(digest)
            else:
                unavailable_images[candidate["url"]] = "PDF page extraction unavailable"
                plan.notes.append(
                    f"PDF found but page extraction is unavailable: {candidate['url']}"
                )
            continue
        digest = hashlib.sha256(image_data).hexdigest()
        if digest in existing_hashes | rejected_hashes:
            rejected = digest in rejected_hashes
            _record_rejection(rejections, candidate, digest, "rejected_content" if rejected else "duplicate_image")
            continue
        try:
            image = _open_image(image_data)
        except ValueError as error:
            plan.notes.append(f"Rejected corrupted or unsupported image: {candidate['url']} ({error})")
            _record_rejection(rejections, candidate, digest, "corrupted_or_unsupported_image")
            continue
        if max(image.size) < 640 or min(image.size) < 180 or image.width * image.height < 115200:
            plan.notes.append(
                f"Rejected low-resolution image: {candidate['url']} "
                f"({image.width} × {image.height})"
            )
            _record_rejection(rejections, candidate, digest, "low_resolution_image")
            continue
        assessment = _visual_content(image)
        decision, image_type = _content_decision(candidate, assessment)
        if decision != "accept":
            _record_rejection(rejections, candidate, digest,
                              "visual_content_not_accepted", assessment=assessment,
                              status="uncertain")
            plan.notes.append(
                f"Image not retained; visual type {assessment['class']} "
                f"({assessment['confidence']}) requires a stronger source/variant match: {candidate['url']}"
            )
            continue
        reference = _reference_record(
            digest, "", url=candidate["url"], page_url=candidate["page_url"],
            attribution=candidate.get("attribution"), license_name=candidate.get("license"),
            variant=candidate.get("variant"), provider=candidate["provider"],
            view_guess=candidate.get("view_guess"), match=candidate.get("variant_match", "uncertain"),
            source_title=candidate.get("title"), source_description=candidate.get("description"),
            queried_designation=record["historical_designation"],
            image_type=image_type,
        )
        reference["visual_content"] = assessment
        if _plan_image(plan, root, record["internal_id"], image_data, reference, manifest):
            downloaded += 1
            existing_hashes.add(digest)
    if search_cache is not None:
        cache_path, _ = search_cache
        plan.add(cache_path, (json.dumps(search, ensure_ascii=False, indent=2) + "\n").encode("utf-8"),
                 update=cache_path.is_file())
    if downloaded:
        _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    else:
        plan.notes.append("No new images downloaded; database and manifest were not changed.")
    if rejections.get("rejected"):
        _plan_rejections(plan, rejections, rejections_path)
    return plan


def plan_manual_import(database_path, root, vehicle_id, image_path, *, source_url=None,
                       attribution=None, license_name=None, variant=None, view=None, image_type="unknown"):
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    if view is not None and view not in VIEWS:
        raise ValueError(f"view must be one of: {', '.join(VIEWS)}")
    image_path = Path(image_path).resolve()
    if not image_path.is_file():
        raise ValueError(f"manual reference image not found: {image_path}")
    if image_path.stat().st_size > MAX_DOWNLOAD_BYTES:
        raise ValueError(f"manual reference image exceeds {MAX_DOWNLOAD_BYTES} bytes: {image_path}")
    image_data = image_path.read_bytes()
    image = _open_image(image_data)
    digest = hashlib.sha256(image_data).hexdigest()
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, record["historical_designation"])
    plan = Plan(notes=[f"Manual import for exact internal ID {vehicle_id}",
                       f"Image: {image_path} ({image.width} × {image.height})",
                       f"Attribution retained: {attribution or 'not supplied'}",
                       "Verification status remains unverified"])
    reference = _reference_record(
        digest, "", url=source_url, page_url=source_url, attribution=attribution,
        license_name=license_name, variant=variant, provider="manual import", view=view,
        view_guess=_view_guess(view) if view in VIEWS else None,
        image_type=image_type,
    )
    reference["visual_content"] = _visual_content(image)
    if _plan_image(plan, root, vehicle_id, image_data, reference, manifest):
        _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    return plan


def plan_view_assignment(database_path, root, vehicle_id, image_id, *, view, crop=None, image_type=None):
    if view not in VIEWS:
        raise ValueError(f"view must be one of: {', '.join(VIEWS)}")
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, record["historical_designation"])
    reference, data = _original_reference(root, manifest, image_id)
    if crop is not None:
        _crop_image(_open_image(data), crop)
    if image_type is not None:
        reference["image_type"] = image_type
    reference["view"] = view
    reference["view_assignment"] = "manual"
    reference["view_crop_px"] = list(crop) if crop else None
    plan = Plan(notes=[f"Manually assigned {view} view to {reference['image_hash_sha256'][:16]}",
                       "View assignment does not verify the image source or exact variant"])
    _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    return plan


def _trim_margins(image, threshold=20):
    from PIL import ImageChops
    rgb = image.convert("RGB")
    width, height = rgb.size
    corners = [rgb.getpixel(point) for point in
               ((0, 0), (width - 1, 0), (0, height - 1), (width - 1, height - 1))]
    background = tuple(round(sum(pixel[channel] for pixel in corners) / 4) for channel in range(3))
    backdrop = rgb.copy()
    backdrop.paste(background, (0, 0, width, height))
    difference = ImageChops.difference(rgb, backdrop).convert("L")
    bbox = difference.point(lambda value: 255 if value > threshold else 0).getbbox()
    if not bbox:
        return image.copy(), (0, 0, width, height)
    return image.crop(bbox), bbox


def _panel_regions(image):
    """Split only where broad blank gutters separate visible drawing panels."""
    gray = image.convert("L")
    width, height = gray.size
    pixels = gray.load()
    row_blank = [sum(pixels[x, y] < 210 for x in range(width)) <= max(2, width // 1000)
                 for y in range(height)]
    col_blank = [sum(pixels[x, y] < 210 for y in range(height)) <= max(2, height // 1000)
                 for x in range(width)]

    def spans(values, minimum):
        gaps, start = [], None
        for index, blank in enumerate(values + [False]):
            if blank and start is None:
                start = index
            elif not blank and start is not None:
                if index - start >= minimum:
                    gaps.append((start, index))
                start = None
        regions, start = [], 0
        for gap_start, gap_end in gaps:
            if gap_start - start >= minimum:
                regions.append((start, gap_start))
            start = gap_end
        if len(values) - start >= minimum:
            regions.append((start, len(values)))
        return regions or [(0, len(values))]

    rows = spans(row_blank, max(24, height // 12))
    columns = spans(col_blank, max(24, width // 12))
    regions = []
    for x0, x1 in columns:
        for y0, y1 in rows:
            region = image.crop((x0, y0, x1, y1))
            box = _trim_margins(region)[1]
            if box[2] - box[0] >= 40 and box[3] - box[1] >= 40:
                regions.append((x0 + box[0], y0 + box[1], x0 + box[2], y0 + box[3]))
    return regions if 1 < len(regions) <= 12 else []


def _mask_and_contour(image):
    from PIL import ImageFilter
    gray = image.convert("L")
    mask = gray.point(lambda value: 255 if value < 190 else 0)
    eroded = mask.filter(ImageFilter.MinFilter(3))
    contour = _image_difference(mask, eroded)
    raw = contour.load()
    points = []
    boundary_index = 0
    stride = max(1, image.width * image.height // 1500)
    for y in range(contour.height):
        for x in range(contour.width):
            if raw[x, y]:
                if boundary_index % stride == 0:
                    points.append((x, y))
                boundary_index += 1
    return mask, contour, points, boundary_index


def _image_difference(first, second):
    from PIL import ImageChops
    return ImageChops.subtract(first, second)


def _dimension_for_view(dimensions, view):
    axis_by_view = {
        "front": ("width_m", "height_m"),
        "rear": ("width_m", "height_m"),
        "left": ("overall_length_m", "height_m"),
        "right": ("overall_length_m", "height_m"),
        "overhead": ("overall_length_m", "width_m"),
        "cross-section": ("width_m", "height_m"),
    }
    axes = axis_by_view.get(view)
    if axes and isinstance(dimensions, dict):
        values = [dimensions.get(axis) for axis in axes]
        if all(isinstance(value, (int, float)) and not isinstance(value, bool)
               and isfinite(value) and value > 0 for value in values):
            return axes, values
    return None, None


def _original_reference(root, manifest, image_id):
    matches = [item for item in manifest["references"]
               if any(isinstance(identifier, str) and image_id in (identifier, identifier[:16])
                      for identifier in (item.get("image_hash_sha256"), item.get("external_reference_id")))]
    if len(matches) != 1:
        raise ValueError(f"expected one image matching {image_id!r} for {manifest['internal_id']}")
    reference = matches[0]
    digest = reference["image_hash_sha256"]
    vehicle_root = root / manifest["internal_id"]
    candidates = []
    if reference.get("original_path"):
        candidates.append(root / reference["original_path"])
    if reference.get("external_original_rel"):
        candidates.append(vehicle_root / "originals" / Path(reference["external_original_rel"]).name)
    candidates.extend((vehicle_root / "originals").glob(digest + ".*"))
    original = next((path for path in candidates if path.is_file()), None)
    if original is None:
        raise ValueError(f"original {digest[:16]} is unavailable under {vehicle_root}; locate the attributed original")
    data = original.read_bytes()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"original image hash does not match the manifest: {original}")
    return reference, data


def _crop_image(image, crop):
    if not isinstance(crop, (tuple, list)) or len(crop) != 4 or any(type(n) is not int for n in crop):
        raise ValueError("crop requires four integer values: x, y, width, and height")
    x, y, width, height = crop
    if min(x, y) < 0 or min(width, height) <= 0 or x + width > image.width or y + height > image.height:
        raise ValueError("crop must be a positive rectangle fully inside the original image")
    return image.crop((x, y, x + width, y + height))


def _panel_scale(record, reference, view, size, calibration, verification_note):
    status = {"status": "unestablished", "pixels_per_meter": None}
    drawing_view = view in ORTHOGRAPHIC_VIEWS + ("cross-section",) and reference.get("image_type") in DRAWING_TYPES
    if not drawing_view:
        if calibration is not None or verification_note:
            raise ValueError("calibration requires a manually selected drawing view")
        return status
    axes, _ = _dimension_for_view(record.get("dimensions_m"), view)
    if calibration is None:
        if not axes:
            return status
        axis = axes[0]
        pixels = size[0]
        method = "provisional_trimmed_bounds"
    else:
        axis = calibration.get("axis") or (axes[0] if axes else None)
        pixels = calibration.get("pixels")
        method = "documented_dimension_endpoint" if verification_note else "manual_measurement"
    horizontal = {"front": "width_m", "rear": "width_m", "cross-section": "width_m",
                  "left": "overall_length_m", "right": "overall_length_m", "overhead": "overall_length_m"}
    vertical = "width_m" if view == "overhead" else "height_m"
    if axis not in (horizontal.get(view), vertical):
        raise ValueError(f"{axis!r} is not an axis of the {view} drawing")
    dimension = (record.get("dimensions_m") or {}).get(axis)
    if type(dimension) not in (float, int) or not isfinite(dimension) or dimension <= 0:
        raise ValueError(f"no documented positive {axis} for the {view} drawing")
    max_span = size[1] if axis == vertical else size[0]
    if type(pixels) not in (float, int) or not isfinite(pixels) or not 0 < pixels <= max_span:
        raise ValueError(f"calibration span must fit the {axis} image axis")
    status.update(pixels_per_meter=pixels / dimension, status=method,
                  source_dimensions_m={axis: dimension}, pixel_measurement={"axis": axis, "pixels": pixels})
    return status


def _process_regions(plan, vehicle_root, record, reference, image, regions, *, trim=False):
    paths = {"image_path": ".png", "silhouette_mask_path": "_mask.png",
             "external_contour_image_path": "_contour.png", "external_contour_data_path": "_contour.json"}
    for region in regions:
        view, crop = region.get("view"), region.get("crop_px")
        review = region.get("verification_note")
        calibration = region.get("calibration")
        if not isinstance(calibration, dict):  # Legacy sheet annotations are descriptive text.
            calibration = None
        if review is not None and (not isinstance(review, str) or not review.strip()
                                   or view not in ORTHOGRAPHIC_VIEWS or calibration is None):
            raise ValueError("verification requires a review note, orthographic view, and measured calibration")
        if view is not None and view not in VIEWS:
            raise ValueError(f"unsupported drawing view: {view}")
        panel = _crop_image(image, crop)
        if trim:
            panel, (left, top, _, _) = _trim_margins(panel)
            crop = [crop[0] + left, crop[1] + top, panel.width, panel.height]
        scale = _panel_scale(record, reference, view, panel.size, calibration, review)
        settings = {"version": 1, "crop_px": list(crop), "view": view, "scale": scale,
                    "verification_note": review}
        key = hashlib.sha256(json.dumps(settings, sort_keys=True).encode("utf-8")).hexdigest()[:16]
        stem = f"{reference['image_hash_sha256'][:16]}_{key}"
        files = {field: "processed/" + stem + suffix for field, suffix in paths.items()}
        rows = reference.setdefault("processing", [])
        existing = next((row for row in rows if row.get("processing_key") == key), None)
        if existing and all((vehicle_root / path).is_file() for path in files.values()):
            plan.notes.append(f"{view or 'unassigned'}: reusing processed panel {key}")
            continue
        mask, contour, points, count = _mask_and_contour(panel)
        for field, content in zip(list(paths)[:3], (panel, mask, contour)):
            output = vehicle_root / files[field]
            buffer = io.BytesIO()
            content.save(buffer, format="PNG")
            plan.add(output, buffer.getvalue(), update=output.is_file())
        output = vehicle_root / files["external_contour_data_path"]
        contour_data = {"width_px": panel.width, "height_px": panel.height,
                        "method": "thresholded dark-ink mask; eroded-mask boundary pixels",
                        "external_boundary_pixels": points, "boundary_pixel_count": count,
                        "boundary_points_truncated": count > len(points),
                        "semantic_silhouette_verified": False}
        plan.add(output, (json.dumps(contour_data, indent=2) + "\n").encode("utf-8"), update=output.is_file())
        if existing is None:
            rows.append({"processing_key": key, **settings, **files,
                         "pixels_per_meter": scale["pixels_per_meter"],
                         "verification_status": "verified" if review else "unverified"})
        plan.notes.append(f"{view or 'unassigned'}: {panel.width} x {panel.height}px; {scale['status']}")


def plan_processing(database_path, root, vehicle_id, image_id, *, view=None, crop=None,
                    calibration_pixels=None, calibration_axis=None, verification_note=None,
                    regions=None, native_size=None):
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, record["historical_designation"])
    reference, image_data = _original_reference(root, manifest, image_id)
    image = _open_image(image_data)
    plan = Plan(notes=[f"Processing {reference['image_hash_sha256'][:16]} for {vehicle_id}",
                       "Extracted contours require semantic review before use as vehicle profiles."])
    if regions is not None:
        if native_size is not None and list(image.size) != native_size:
            raise ValueError("sheet dimensions do not match the region file")
        if not regions or any(not isinstance(region, dict) for region in regions):
            raise ValueError("sheet requires nonempty region objects")
        _process_regions(plan, manifest_path.parent, record, reference, image, regions)
    else:
        selected_view = view or reference.get("view")
        crop = crop or reference.get("view_crop_px")
        calibration = None
        if calibration_pixels is not None:
            calibration = {"axis": calibration_axis, "pixels": calibration_pixels}
        elif calibration_axis is not None:
            raise ValueError("a calibration axis requires a measured pixel span")
        if crop is None:
            if verification_note:
                raise ValueError("verification requires an explicit crop of the selected view")
            trimmed, (left, top, _, _) = _trim_margins(image)
            detected = _panel_regions(trimmed)
            crops = [[left + x, top + y, right - x, bottom - y] for x, y, right, bottom in detected]
            crops = crops or [[0, 0, image.width, image.height]]
        else:
            crops = [crop]
        if len(crops) > 1 and calibration:
            raise ValueError("calibration requires an explicit crop of one drawing view")
        regions = [{"view": selected_view if len(crops) == 1 else None, "crop_px": bounds,
                    "calibration": calibration, "verification_note": verification_note} for bounds in crops]
        _process_regions(plan, manifest_path.parent, record, reference, image, regions, trim=crop is None)
    if plan.changes:
        _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    return plan


def _candidate_views(manifest):
    return {view for reference in manifest["references"] if reference.get("image_type") in DRAWING_TYPES
            for view in [reference.get("view"), *(panel.get("view") for panel in reference.get("processing", []))]
            if view in ORTHOGRAPHIC_VIEWS + ("cross-section",)}


def status(database_path, root, vehicle_id):
    database, _ = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    manifest, _ = _load_manifest(Path(root).resolve(), vehicle_id, record["historical_designation"])
    references = manifest["references"]
    return {
        "internal_id": vehicle_id,
        "historical_designation": record["historical_designation"],
        "reference_count": len(references),
        "missing_views": [view for view in (*ORTHOGRAPHIC_VIEWS, "cross-section")
                          if view not in _candidate_views(manifest)],
        "photograph_candidates": sum(reference.get("image_type") == PHOTO_TYPE for reference in references),
        "missing_verified_views": _missing_verified_views(_calibrated_coverage(manifest)),
        "uncertain_variant_matches": sum(
            reference.get("variant_match") == "uncertain" for reference in references
        ),
        "unverified_references": sum(
            reference.get("verification_status") != "verified" for reference in references
        ),
    }


def reference_package(database_path, root, vehicle_id):
    database, _ = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    manifest, _ = _load_manifest(Path(root).resolve(), vehicle_id, record["historical_designation"])
    usable = []
    for reference in manifest["references"]:
        view = reference.get("view")
        panels = reference.get("processing", [])
        image_type = reference.get("image_type", "unknown")
        usable.append({
            "image_hash_sha256": reference.get("image_hash_sha256"),
            "view": view,
            "view_guess": reference.get("view_guess"),
            "image_type": image_type,
            "orthographic_candidate": image_type in DRAWING_TYPES and any(
                value in ORTHOGRAPHIC_VIEWS + ("cross-section",) for value in
                [view, *(panel.get("view") for panel in panels)]),
            "calibrated": any(verified_panel(reference, panel) for panel in panels),
            "verification_status": reference.get("verification_status", "unverified"),
            "variant_match": reference.get("variant_match", "uncertain"),
            "source_url": reference.get("source_url"),
            "source_page_url": reference.get("source_page_url"),
            "attribution": reference.get("attribution"),
            "license": reference.get("license") or "unknown",
            "original_path": reference.get("original_path"),
            "external_reference_id": reference.get("external_reference_id"),
            "external_original_rel": reference.get("external_original_rel"),
            "processing": panels,
        })
    package = {
        "format": "mcho-reference-package-v1",
        "internal_id": vehicle_id,
        "historical_designation": record["historical_designation"],
        "dimensions_m": record.get("dimensions_m"),
        "references": usable,
        "missing_views": [view for view in (*ORTHOGRAPHIC_VIEWS, "cross-section")
                          if view not in _candidate_views(manifest)],
        "missing_verified_views": _missing_verified_views(_calibrated_coverage(manifest)),
        "profiles": {},
        "attachments": {},
        "constraints": [],
        "warning": "Review variant identity and image type before using an orthographic or photographic reference.",
    }
    output = Path(root).resolve() / vehicle_id / "reference-package.json"
    if output.is_file():
        existing = json.loads(output.read_text(encoding="utf-8"))
        if existing.get("format") != package["format"] or existing.get("internal_id") != vehicle_id:
            raise ValueError(f"incompatible reference package: {output}")
        for field in ("profiles", "attachments", "constraints"):
            package[field] = existing.get(field) or package[field]
    return package


def plan_reference_package(database_path, root, vehicle_id):
    package = reference_package(database_path, root, vehicle_id)
    output = Path(root).resolve() / vehicle_id / "reference-package.json"
    plan = Plan(notes=[f"Recipe-compatible reference package for {vehicle_id}",
                       f"References: {len(package['references'])}",
                       f"Orthographic candidates: {sum(row['orthographic_candidate'] for row in package['references'])}",
                       f"Calibrated references: {sum(row['calibrated'] for row in package['references'])}",
                       "Existing reviewed profiles, attachments, and constraints are preserved"])
    plan.add(output, (json.dumps(package, ensure_ascii=False, indent=2) + "\n").encode("utf-8"),
             update=output.is_file())
    return plan
