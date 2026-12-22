"""Acquire, catalogue, and process vehicle blueprint references."""
from datetime import datetime, timezone
import hashlib
import io
import json
import os
from math import isfinite
from pathlib import Path
import re
import shutil
import subprocess
import ssl
from html.parser import HTMLParser
from urllib.parse import quote, urlencode, urlparse
from urllib.request import HTTPRedirectHandler, HTTPSHandler, Request, build_opener

from .variants import Plan


REPOSITORY_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DATABASE = REPOSITORY_ROOT / "research" / "vehicles" / "vehicle_references-v3.json"
DEFAULT_ROOT = REPOSITORY_ROOT / "research" / "blueprints"
VIEWS = ("front", "rear", "left", "right", "overhead", "cross-section", "isometric")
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
    try:
        with opener.open(request, timeout=25) as response:
            final = urlparse(response.geturl())
            if final.scheme != "https" or not _supported_host(final.hostname):
                raise ValueError(f"source redirected outside supported HTTPS hosts: {response.geturl()}")
            data = response.read(limit + 1)
            if len(data) > limit:
                raise ValueError(f"response exceeds {limit} bytes: {url}")
            return data, response.headers.get("Content-Type", "")
    except Exception as error:
        if "CERTIFICATE" not in str(error).upper() and "SSL" not in str(error).upper():
            raise
        executable = shutil.which("curl")
        if not executable:
            raise
        result = subprocess.run(
            [executable, "--fail", "--location", "--silent", "--show-error",
             "--max-time", "25", "--user-agent", USER_AGENT, "--max-filesize", str(limit), url],
            stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=30,
        )
        if result.returncode:
            raise ValueError("verified TLS retrieval failed: " + result.stderr.decode("utf-8", "replace")[-500:])
        data = result.stdout
        if len(data) > limit:
            raise ValueError(f"response exceeds {limit} bytes: {url}")
        suffix = Path(urlparse(url).path).suffix.casefold()
        content_type = "application/json" if "format=json" in url or suffix == ".json" else \
                       "image/" + ("jpeg" if suffix in (".jpg", ".jpeg") else suffix.lstrip(".")) \
                       if suffix in EXTENSIONS else "application/octet-stream"
        return data, content_type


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


def _commons_search(designation, limit):
    query = f'"{designation}"'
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
        })
    return candidates


def _archive_search(designation, limit):
    query = f'title:"{designation}" AND mediatype:image'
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
                "description": item.get("description", ""),
                "variant": designation if designation.casefold() in
                           " ".join((str(item.get("title", "")), str(item.get("description", "")))).casefold()
                           else None,
                "mime": file.get("format"),
                "size": size or None,
                "view_guess": _view_guess(name + " " + str(item.get("title", ""))),
            })
    return candidates


def _view_guess(value):
    text = str(value).casefold().replace("_", " ").replace("-", " ")
    terms = {
        "front": ("front", "fore", "bow"),
        "rear": ("rear", "back", "stern"),
        "left": ("left", "port", "side elevation", "profile"),
        "right": ("right", "starboard"),
        "overhead": ("overhead", "top view", "plan view", "top plan"),
        "cross-section": ("cross section", "section"),
        "isometric": ("isometric", "axonometric", "3d view"),
    }
    matches = [view for view, aliases in terms.items() if any(alias in text for alias in aliases)]
    return matches[0] if len(matches) == 1 else None


def _classify_image(title, description="", url="", view_hint=None):
    text = " ".join((str(title), str(description), str(url), str(view_hint))).casefold()
    view = _view_guess(text)
    perspective_terms = ("perspective", "isometric", "3d view", "museum", "walkaround",
                         "action", "firing", "on the road", "in position", "photograph",
                         "photo", "snapshot")
    drawing_terms = ("technical drawing", "blueprint", "orthographic", "scale drawing",
                     "plan view", "elevation", "schematic", "diagram", "drawing")
    image_type = "unknown"
    if any(term in text for term in drawing_terms):
        image_type = "technical_drawing" if "technical" in text or "blueprint" in text else "drawing"
    if any(term in text for term in perspective_terms):
        image_type = "perspective_photograph" if any(
            term in text for term in ("photograph", "photo", "snapshot", "museum",
                                      "action", "firing", "road", "position")) else "perspective"
    return view, image_type


class _ImageHTMLParser(HTMLParser):
    def __init__(self, page_url):
        super().__init__()
        self.page_url = page_url
        self.images = []

    def handle_starttag(self, tag, attrs):
        if tag.casefold() != "img":
            return
        attrs = dict(attrs)
        url = attrs.get("data-src") or attrs.get("src") or attrs.get("data-original")
        if not url:
            return
        url = url.strip()
        if url.startswith("//"):
            url = "https:" + url
        elif url.startswith("/"):
            parsed = urlparse(self.page_url)
            url = f"{parsed.scheme}://{parsed.netloc}{url}"
        if url.startswith("https://"):
            self.images.append({
                "url": url,
                "alt": attrs.get("alt", ""),
                "title": attrs.get("title", ""),
            })


def _targeted_queries(record):
    designation = record["historical_designation"]
    aliases = {
        designation,
        "Archer tank destroyer",
        "Valentine 17-pounder SP",
        "SP 17-PR Valentine I",
        record["internal_id"].replace("_", " "),
    }
    for key in ("historical_designation", "variant_differences", "production_and_service_status"):
        value = record.get(key)
        if isinstance(value, str):
            for match in re.findall(r"\b(?:Archer|Valentine|17-pounder|17 pdr)\b[^,.]{0,40}", value,
                                    flags=re.IGNORECASE):
                aliases.add(match.strip())
    base = sorted(alias for alias in aliases if len(alias) >= 5)
    queries = []
    for alias in base[:4]:
        queries.extend([
            f'"{alias}" orthographic drawing',
            f'"{alias}" technical drawing',
            f'"{alias}" scale drawing',
            f'"{alias}" blueprint',
            f'"{alias}" historical photograph',
        ])
    return list(dict.fromkeys(queries))


def _source_page_search(record, limit):
    urls = []
    urls.extend(("https://" + str(item["url"])[7:] if str(item["url"]).startswith("http://")
                 else str(item["url"]))
                for item in record.get("visual_reference_pages") or []
                if isinstance(item, dict) and isinstance(item.get("url"), str)
                and (item["url"].startswith("https://") or item["url"].startswith("http://")))
    urls.extend(("https://" + str(url)[7:] if str(url).startswith("http://") else str(url))
                for url in record.get("source_urls") or []
                if isinstance(url, str) and (url.startswith("https://") or url.startswith("http://")))
    candidates = []
    for page_url in urls:
        try:
            data, content_type = _request(page_url, limit=8 * 1024 * 1024)
        except (OSError, ValueError):
            continue
        if "text/html" not in content_type.casefold():
            continue
        try:
            html = data.decode("utf-8", "replace")
        except UnicodeDecodeError:
            continue
        parser = _ImageHTMLParser(page_url)
        parser.feed(html)
        for image in parser.images:
            text = " ".join((image["alt"], image["title"], page_url))
            relevance = " ".join((text, image["url"])).casefold()
            if not any(term in relevance for term in
                       ("archer", "valentine", "17pdr", "17-pounder", "17 pdr")):
                continue
            view, image_type = _classify_image(
                image["title"] or image["alt"], page_url, image["url"]
            )
            candidates.append({
                "provider": "database source page",
                "title": image["title"] or image["alt"] or Path(urlparse(image["url"]).path).name,
                "url": image["url"],
                "page_url": page_url,
                "license": "unknown",
                "attribution": "Source page; verify rights holder",
                "description": image["alt"],
                "variant": record["historical_designation"],
                "variant_match": "uncertain",
                "mime": "image/*",
                "size": None,
                "view_guess": view,
                "image_type": image_type,
            })
            if len(candidates) >= limit:
                return candidates
    return candidates


def search_references(designation, sources=("commons", "archive"), limit=20, record=None):
    if not isinstance(designation, str) or not designation.strip():
        raise ValueError("historical designation must be nonempty")
    if not 1 <= limit <= 50:
        raise ValueError("max results must be between 1 and 50")
    providers = {"commons": _commons_search, "archive": _archive_search,
                 "source-pages": lambda designation, limit: _source_page_search(record or {}, limit)}
    unknown = set(sources) - set(providers)
    if unknown:
        raise ValueError("unsupported automated source(s): " + ", ".join(sorted(unknown)))
    candidates = []
    for source in sources:
        candidates.extend(providers[source](designation, limit))
    for candidate in candidates:
        candidate["relevance_score"] = _score_candidate(candidate, designation)
        candidate["variant_match"] = (
            "designation_in_metadata" if designation.casefold() in
            " ".join(str(candidate.get(key) or "") for key in ("title", "description")).casefold()
            else "uncertain"
        )
    return sorted(candidates, key=lambda row: (-row["relevance_score"], row["provider"], row["title"]))


def targeted_search_references(record, sources=("commons", "archive"), limit=20):
    designation = record["historical_designation"]
    candidates = []
    seen_urls = set()
    for query in _targeted_queries(record):
        for source in sources:
            if source == "source-pages":
                continue
            try:
                if source == "commons":
                    rows = _commons_search(query, limit)
                elif source == "archive":
                    rows = _archive_search(query, limit)
                else:
                    continue
            except (OSError, ValueError):
                continue
            for candidate in rows:
                if candidate["url"] not in seen_urls:
                    seen_urls.add(candidate["url"])
                    candidates.append(candidate)
        if len(candidates) >= limit:
            break
    if "source-pages" in sources:
        for candidate in _source_page_search(record, limit):
            if candidate["url"] not in seen_urls:
                seen_urls.add(candidate["url"])
                candidates.append(candidate)
    for candidate in candidates:
        candidate["relevance_score"] = _score_candidate(candidate, designation)
        if candidate.get("variant_match") != "uncertain":
            candidate["variant_match"] = (
                "designation_in_metadata" if designation.casefold() in
                " ".join(str(candidate.get(key) or "") for key in ("title", "description")).casefold()
                else "uncertain"
            )
    return sorted(candidates, key=lambda row: (-row["relevance_score"], row["provider"], row["title"]))[:limit]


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
        if item.get("image_hash_sha256"):
            hashes.add(item["image_hash_sha256"])
        if item.get("source_url") and item.get("exclude_source_url", True):
            urls.add(item["source_url"])
    return hashes, urls


def _record_rejection(rejections, candidate, digest, reason, *, assessment=None, status="rejected",
                      exclude_url=True, page_number=None):
    hashes, urls = _rejection_keys(rejections)
    if digest in hashes or (exclude_url and candidate.get("url") in urls):
        return False
    row = {
        "image_hash_sha256": digest,
        "source_url": candidate.get("url"),
        "source_page_url": candidate.get("page_url"),
        "source_title": candidate.get("title"),
        "provider": candidate.get("provider"),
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
    if assessment.get("class") == "technical_drawing_candidate":
        return "accept", "technical_drawing"
    source_text = " ".join(str(candidate.get(key) or "")
                           for key in ("provider", "page_url", "title", "description")).casefold()
    reputable = any(term in source_text for term in REPUTABLE_TERMS) \
        or candidate.get("provider") in ("Internet Archive", "Wikimedia Commons")
    if assessment.get("class") == "photograph_candidate" and reputable \
            and candidate.get("variant_match") != "uncertain":
        return "accept", "historical_photo_candidate"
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
    manifest["missing_views"] = [
        view for view in VIEWS
        if not any(reference.get("view") == view for reference in manifest["references"])
    ]
    manifest["updated_at"] = datetime.now(timezone.utc).isoformat()
    encoded_manifest = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    plan.add(manifest_path, encoded_manifest, update=manifest_path.is_file())
    record["blueprint_references"] = {
        "manifest_path": Path(os.path.relpath(manifest_path, database_path.parent)).as_posix(),
        "reference_count": len(manifest["references"]),
        "missing_views": manifest["missing_views"],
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


def _open_image(data):
    try:
        from PIL import Image, UnidentifiedImageError
    except ImportError as error:
        raise ValueError("blueprint image processing requires Pillow from tools/requirements-dev.txt") from error
    try:
        image = Image.open(io.BytesIO(data))
        image.load()
    except (UnidentifiedImageError, OSError, ValueError) as error:
        raise ValueError("reference is not a supported, readable image") from error
    if image.width * image.height > 40_000_000:
        raise ValueError("image exceeds the 40-megapixel processing limit")
    return image.convert("RGB")


def _extract_pdf_pages(data):
    """Extract PDF pages if an optional PDF renderer is installed."""
    try:
        import fitz
    except ImportError:
        fitz = None
    if fitz is not None:
        document = fitz.open(stream=data, filetype="pdf")
        pages = []
        for index, page in enumerate(document):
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
    coverage = set()
    trusted_methods = {"documented_dimension_endpoint", "manual_measurement"}
    for reference in manifest.get("references", []):
        for processed in reference.get("processing", []):
            view = processed.get("view") or reference.get("view")
            scale = processed.get("scale") or {}
            if view in ("left", "right", "front", "rear", "overhead") \
                    and scale.get("status") in trusted_methods \
                    and isinstance(processed.get("pixels_per_meter"), (int, float)) \
                    and processed["pixels_per_meter"] > 0:
                coverage.add(view)
    return coverage


def plan_acquisition(database_path, root, vehicle_id, *, sources=("commons", "archive"), limit=20):
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    designation = record["historical_designation"]
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, designation)
    rejections, rejections_path = _load_rejections(root, vehicle_id)
    rejected_hashes, rejected_urls = _rejection_keys(rejections)
    coverage = _calibrated_coverage(manifest)
    if "left" in coverage and "overhead" in coverage and ({"front", "rear"} & coverage):
        plan = Plan(notes=[f"Exact database identifier: {vehicle_id}",
                           f"Exact historical designation query: {designation}",
                           "Calibrated drawing coverage is sufficient; no additional searches or downloads started.",
                           "Covered views: " + ", ".join(sorted(coverage))])
        existing_hashes = {item.get("image_hash_sha256") for item in manifest["references"]}
        return (plan, [], database, database_path, record, manifest, manifest_path, root,
                existing_hashes, None,
                rejections, rejections_path)
    cache_key = hashlib.sha256(
        json.dumps({"vehicle": vehicle_id, "sources": sorted(sources), "limit": limit},
                   sort_keys=True).encode("utf-8")
    ).hexdigest()
    cache_path = root / ".cache" / "search" / (cache_key + ".json")
    if cache_path.is_file():
        try:
            cached = json.loads(cache_path.read_text(encoding="utf-8"))
            candidates = cached.get("candidates") if isinstance(cached.get("candidates"), list) else None
        except json.JSONDecodeError:
            candidates = None
        if candidates is not None:
            plan = Plan(notes=[f"Exact database identifier: {vehicle_id}",
                               f"Exact historical designation query: {designation}",
                               "Automated sources: " + (", ".join(sources) if sources else "none"),
                               f"Reusing search cache: {cache_path}"])
            candidates = [candidate for candidate in candidates
                          if candidate.get("url") not in rejected_urls
                          and candidate.get("image_hash_sha256") not in rejected_hashes]
            if len(candidates) < len(cached.get("candidates", [])):
                plan.notes.append("Persistently rejected hashes and source URLs were removed from cached candidates.")
            for candidate in candidates:
                plan.notes.append(
                    f"{candidate.get('provider')} | score {candidate.get('relevance_score')} | "
                    f"{candidate.get('license')} | {candidate.get('title')} | {candidate.get('url')}"
                )
            plan.notes.append("Search cache replayed; downloads and metadata updates require --apply.")
            existing_hashes = {item.get("image_hash_sha256") for item in manifest["references"]}
            return (plan, candidates, database, database_path, record, manifest, manifest_path, root,
                    existing_hashes, cache_path, rejections, rejections_path)
    candidates = targeted_search_references(record, sources=sources, limit=limit)
    candidates = [candidate for candidate in candidates
                  if candidate.get("url") not in rejected_urls
                  and candidate.get("image_hash_sha256") not in rejected_hashes]
    existing_hashes = {item.get("image_hash_sha256") for item in manifest["references"]}
    plan = Plan(notes=[f"Exact database identifier: {vehicle_id}",
                       f"Exact historical designation query: {designation}",
                       "Automated sources: " + (", ".join(sources) if sources else "none")])
    downloaded = 0
    for candidate in candidates:
        plan.notes.append(
            f"{candidate['provider']} | score {candidate['relevance_score']} | "
            f"{candidate['license']} | {candidate['title']} | {candidate['url']}"
        )
        if candidate.get("variant_match") == "uncertain":
            plan.notes.append("  Variant match uncertain; candidate remains unverified")
        if candidate.get("view_guess"):
            plan.notes.append(f"  Possible view: {candidate['view_guess']} (unverified metadata guess)")
    if not candidates:
        plan.notes.append("No automatically retrievable, openly licensed candidate images found.")
    plan.notes.append("Search is read-only in dry-run mode; downloads and metadata updates require --apply.")
    return (plan, candidates, database, database_path, record, manifest, manifest_path, root,
            existing_hashes, cache_path, rejections, rejections_path)


def apply_acquisition(plan_tuple):
    (plan, candidates, database, database_path, record, manifest, manifest_path, root,
     existing_hashes, cache_path, rejections, rejections_path) = plan_tuple
    total_bytes = 0
    downloaded = 0
    existing_urls = {item.get("source_url") for item in manifest["references"]}
    if cache_path is not None:
        plan.add(cache_path, (json.dumps({"candidates": candidates}, ensure_ascii=False, indent=2) + "\n").encode("utf-8"),
                 update=cache_path.is_file())
    for candidate in candidates:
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
        image_data, content_type = _request(candidate["url"],
                                            limit=min(MAX_DOWNLOAD_BYTES, remaining_bytes))
        if content_type.casefold().startswith("application/pdf") or candidate["url"].casefold().endswith(".pdf"):
            pages = _extract_pdf_pages(image_data)
            if pages:
                plan.notes.append(
                    f"Extracted {len(pages)} PDF pages: {candidate['url']}"
                )
                for page_number, page_data in enumerate(pages, 1):
                    if page_data is None:
                        continue
                    digest = hashlib.sha256(page_data).hexdigest()
                    if digest in existing_hashes:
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
                        total_bytes += len(page_data)
                        existing_hashes.add(digest)
            else:
                plan.notes.append(
                    f"PDF found but page extraction is unavailable: {candidate['url']}"
                )
            continue
        if not content_type.casefold().startswith("image/"):
            _open_image(image_data)
        digest = hashlib.sha256(image_data).hexdigest()
        if digest in existing_hashes:
            plan.notes.append(f"Already acquired (SHA-256 {digest[:16]}): {candidate['title']}")
            continue
        try:
            image = _open_image(image_data)
        except ValueError as error:
            plan.notes.append(f"Rejected corrupted or unsupported image: {candidate['url']} ({error})")
            _record_rejection(rejections, candidate, digest, "corrupted_or_unsupported_image")
            continue
        if image.width < 640 or image.height < 480 or image.width * image.height < 307200:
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
            total_bytes += len(image_data)
            existing_hashes.add(digest)
    if downloaded:
        _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    else:
        plan.notes.append("No new images downloaded; database and manifest were not changed.")
    if rejections.get("rejected"):
        _plan_rejections(plan, rejections, rejections_path)
    return plan


def plan_manual_import(database_path, root, vehicle_id, image_path, *, source_url=None,
                       attribution=None, license_name=None, variant=None, view=None):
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
        image_type="drawing" if view in ("front", "rear", "left", "right", "overhead", "cross-section")
        else "perspective",
    )
    reference["visual_content"] = _visual_content(image)
    if _plan_image(plan, root, vehicle_id, image_data, reference, manifest):
        _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    return plan


def plan_view_assignment(database_path, root, vehicle_id, image_id, *, view, crop=None):
    if view not in VIEWS:
        raise ValueError(f"view must be one of: {', '.join(VIEWS)}")
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, record["historical_designation"])
    reference = next((item for item in manifest["references"]
                      if image_id in (item.get("image_hash_sha256"), item.get("image_hash_sha256", "")[:16])),
                     None)
    if reference is None:
        raise ValueError(f"no image hash matches {image_id!r} for {vehicle_id}")
    original = Path(reference["original_path"])
    if not original.is_file():
        raise ValueError(f"original blueprint image is missing: {original}")
    if crop is not None:
        image = _open_image(original.read_bytes())
        x, y, width, height = crop
        if x < 0 or y < 0 or width <= 0 or height <= 0 \
                or x + width > image.width or y + height > image.height:
            raise ValueError("view crop must be a positive rectangle fully inside the original image")
    reference["view"] = view
    reference["view_assignment"] = "manual"
    reference["view_crop_px"] = list(crop) if crop else None
    reference["verification_status"] = "unverified"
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


def plan_processing(database_path, root, vehicle_id, image_id, *, view=None, crop=None,
                    calibration_pixels=None, calibration_axis=None):
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, record["historical_designation"])
    reference = next((item for item in manifest["references"]
                      if image_id in (item.get("image_hash_sha256"), item.get("image_hash_sha256", "")[:16])),
                     None)
    if reference is None:
        raise ValueError(f"no image hash matches {image_id!r} for {vehicle_id}")
    original = Path(reference["original_path"])
    if not original.is_file():
        raise ValueError(f"original blueprint image is missing: {original}")
    image_data = original.read_bytes()
    image = _open_image(image_data)
    if view is not None and view not in VIEWS:
        raise ValueError(f"view must be one of: {', '.join(VIEWS)}")
    selected_view = view or reference.get("view")
    if calibration_axis is not None and calibration_axis not in (
            "overall_length_m", "width_m", "height_m"):
        raise ValueError("calibration axis must be overall_length_m, width_m, or height_m")
    if calibration_pixels is not None and calibration_axis is None and selected_view in (None, "isometric"):
        raise ValueError("an explicit calibration axis is required for this view")
    crop = crop or reference.get("view_crop_px")
    if crop is not None:
        x, y, width, height = crop
        if x < 0 or y < 0 or width <= 0 or height <= 0 or x + width > image.width or y + height > image.height:
            raise ValueError("crop must be a positive rectangle fully inside the original image")
        selected = image.crop((x, y, x + width, y + height))
        regions = [((0, 0, selected.width, selected.height), selected)]
        crop_origin = (x, y)
    else:
        trimmed, trim_box = _trim_margins(image)
        detected = _panel_regions(trimmed)
        regions = [(box, trimmed.crop(box)) for box in detected] if detected else [
            ((0, 0, trimmed.width, trimmed.height), trimmed)
        ]
        crop_origin = (trim_box[0], trim_box[1])
    plan = Plan(notes=[f"Processing {reference['image_hash_sha256'][:16]} for {vehicle_id}",
                       "Any detected panel and silhouette are image-analysis candidates, not verified vehicle geometry"])
    processed_rows = []
    dimensions = record.get("dimensions_m")
    for number, (box, panel) in enumerate(regions, 1):
        panel_view = selected_view if len(regions) == 1 else None
        panel, margin_box = _trim_margins(panel)
        mask, contour, contour_points, contour_count = _mask_and_contour(panel)
        output_stem = f"{reference['image_hash_sha256'][:16]}_panel-{number:02d}"
        processed_path = root / vehicle_id / "processed" / (output_stem + ".png")
        mask_path = root / vehicle_id / "processed" / (output_stem + "_mask.png")
        contour_path = root / vehicle_id / "processed" / (output_stem + "_contour.png")
        for output, content in ((processed_path, panel), (mask_path, mask), (contour_path, contour)):
            buffer = io.BytesIO()
            content.save(buffer, format="PNG")
            plan.add(output, buffer.getvalue(), update=output.is_file())
        measured_axis = calibration_axis
        pixel_span = calibration_pixels
        scale = None
        scale_record = {
            "pixels_per_meter": None,
            "status": "unestablished",
            "source_dimensions_m": None,
            "pixel_measurement": None,
        }
        axes, values = _dimension_for_view(dimensions, panel_view)
        if axes and pixel_span is None:
            axis = axes[0]
            pixel_span = panel.width if axis != "height_m" else panel.height
            measured_axis = axis
            scale_record.update({
                "status": "provisional_trimmed_bounds",
                "uncertainty": "The cropped image bounds may include labels or omit vehicle extremities.",
            })
        if pixel_span is not None:
            if isinstance(pixel_span, bool) or not isinstance(pixel_span, (int, float)) \
                    or not isfinite(pixel_span) or pixel_span <= 0:
                raise ValueError("calibration pixel span must be a positive finite number")
            measured_axis = measured_axis or (axes[0] if axes else None)
            dimension = dimensions.get(measured_axis) if measured_axis and isinstance(dimensions, dict) else None
            if pixel_span > max(panel.width, panel.height):
                raise ValueError("calibration pixel span cannot exceed the selected panel dimensions")
            if isinstance(dimension, (int, float)) and not isinstance(dimension, bool) \
                    and isfinite(dimension) and dimension > 0:
                scale = pixel_span / dimension
                scale_record.update({
                    "pixels_per_meter": scale,
                    "source_dimensions_m": {measured_axis: dimension},
                    "pixel_measurement": {"axis": measured_axis, "pixels": pixel_span},
                    "status": "manual_measurement" if calibration_pixels is not None else "provisional_trimmed_bounds",
                    "uncertainty": "Manual pixel span and source variant require independent review."
                                   if calibration_pixels is not None else
                                   "Image bounds are only a proxy for the documented vehicle dimension.",
                })
        contour_json_path = root / vehicle_id / "processed" / (output_stem + "_contour.json")
        contour_json = {
            "width_px": panel.width,
            "height_px": panel.height,
            "method": "thresholded dark-ink mask; eroded-mask boundary pixels",
            "external_boundary_pixels": contour_points,
            "boundary_pixel_count": contour_count,
            "boundary_points_truncated": contour_count > len(contour_points),
            "semantic_silhouette_verified": False,
        }
        plan.add(contour_json_path, (json.dumps(contour_json, indent=2) + "\n").encode("utf-8"),
                 update=contour_json_path.is_file())
        processed_rows.append({
            "view": panel_view,
            "view_assignment": "manual" if panel_view else None,
            "crop_px": [crop_origin[0] + box[0] + margin_box[0],
                        crop_origin[1] + box[1] + margin_box[1],
                        margin_box[2] - margin_box[0], margin_box[3] - margin_box[1]],
            "margin_trim_px": list(margin_box),
            "image_path": str(processed_path),
            "silhouette_mask_path": str(mask_path),
            "mask_type": "approximate dark-ink foreground; silhouette semantics unverified",
            "external_contour_image_path": str(contour_path),
            "external_contour_data_path": str(contour_json_path),
            "pixel_to_meter": (1 / scale) if scale else None,
            "pixels_per_meter": scale,
            "scale": scale_record,
            "verification_status": "unverified",
        })
        plan.notes.append(f"Panel {number}: {panel.width} × {panel.height}px; view "
                          f"{panel_view or 'unknown'}; scale {scale_record['status']}")
    reference["processing"].extend(processed_rows)
    if len(regions) == 1 and panel_view:
        reference["view"] = panel_view
        reference["view_assignment"] = "manual"
    reference["verification_status"] = "unverified"
    _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    return plan


def plan_sheet_regions(database_path, root, vehicle_id, image_id, regions):
    database, database_path = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    root = Path(root).resolve()
    manifest, manifest_path = _load_manifest(root, vehicle_id, record["historical_designation"])
    reference = next((item for item in manifest["references"]
                      if image_id in (item.get("image_hash_sha256"), item.get("image_hash_sha256", "")[:16])
                      or image_id in (item.get("external_reference_id"), item.get("external_reference_id", "")[:16])), None)
    if reference is None:
        raise ValueError(f"no image hash matches {image_id!r} for {vehicle_id}")
    original_rel = reference.get("external_original_rel")
    original = None
    if original_rel:
        external = root
        original = root / "valentine_archer" / "originals" / Path(original_rel).name
    if original is None or not original.is_file():
        original = root / vehicle_id / "originals" / (reference["image_hash_sha256"] + ".jpg")
    if not original.is_file():
        raise ValueError(f"sheet original is external-only and missing from {root}: {original_rel}")
    image = _open_image(original.read_bytes())
    dimensions = record.get("dimensions_m") or {}
    plan = Plan(notes=[f"Splitting calibrated-content regions from {image_id[:16]}",
                       "Region names and scales remain unverified until semantic review"])
    rows = []
    for region_number, region in enumerate(regions, 1):
        if not isinstance(region, dict):
            raise ValueError("sheet regions must be JSON objects")
        view = region.get("view")
        crop = region.get("crop_px")
        if view not in VIEWS:
            raise ValueError(f"unsupported sheet view: {view}")
        if not isinstance(crop, (list, tuple)) or len(crop) != 4:
            raise ValueError(f"{view} region requires crop_px [x, y, width, height]")
        x, y, width, height = map(int, crop)
        if x < 0 or y < 0 or width <= 0 or height <= 0 or x + width > image.width or y + height > image.height:
            raise ValueError(f"{view} crop must fit inside the native sheet")
        panel = image.crop((x, y, x + width, y + height))
        stem = f"{reference['image_hash_sha256'][:16]}_{view}-sheet-{region_number:02d}"
        image_path = root / vehicle_id / "processed" / (stem + ".png")
        mask_path = root / vehicle_id / "processed" / (stem + "_mask.png")
        contour_path = root / vehicle_id / "processed" / (stem + "_contour.png")
        mask, contour, points, count = _mask_and_contour(panel)
        for path, content in ((image_path, panel), (mask_path, mask), (contour_path, contour)):
            buffer = io.BytesIO()
            content.save(buffer, format="PNG")
            plan.add(path, buffer.getvalue(), update=path.is_file())
        json_path = root / vehicle_id / "processed" / (stem + "_contour.json")
        json_path_data = {"width_px": panel.width, "height_px": panel.height,
                          "view": view, "sheet_crop_px": crop,
                          "method": "thresholded dark-ink mask; eroded-mask boundary pixels",
                          "external_boundary_pixels": points,
                          "boundary_pixel_count": count,
                          "semantic_silhouette_verified": False}
        plan.add(json_path, (json.dumps(json_path_data, indent=2) + "\n").encode("utf-8"),
                 update=json_path.is_file())
        rows.append({"view": view, "view_assignment": "manual", "crop_px": crop,
                     "image_path": str(image_path), "silhouette_mask_path": str(mask_path),
                     "external_contour_image_path": str(contour_path),
                     "external_contour_data_path": str(json_path),
                     "scale": {"status": "provisional_sheet_region",
                               "source_dimensions_m": region.get("calibration"),
                               "uncertainty": "Native sheet endpoints and scale require semantic review"},
                     "pixels_per_meter": None, "verification_status": "unverified"})
    reference.setdefault("processing", []).extend(rows)
    reference["verification_status"] = "unverified"
    _save_metadata(plan, database, database_path, record, manifest, manifest_path)
    return plan


def status(database_path, root, vehicle_id):
    database, _ = _read_database(database_path)
    record = _vehicle_record(database, vehicle_id)
    manifest, _ = _load_manifest(Path(root).resolve(), vehicle_id, record["historical_designation"])
    references = manifest["references"]
    return {
        "internal_id": vehicle_id,
        "historical_designation": record["historical_designation"],
        "reference_count": len(references),
        "missing_views": manifest.get("missing_views", list(VIEWS)),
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
        image_type = reference.get("image_type", "unknown")
        calibrated = any(
            processed.get("pixels_per_meter") is not None
            and processed.get("scale", {}).get("status") not in ("unestablished", None)
            for processed in reference.get("processing", [])
        )
        usable.append({
            "image_hash_sha256": reference.get("image_hash_sha256"),
            "view": view,
            "image_type": image_type,
            "orthographic_candidate": view in ("front", "rear", "left", "right", "overhead", "cross-section")
                                   and image_type in ("drawing", "technical_drawing", "pdf_page"),
            "calibrated": calibrated,
            "verification_status": reference.get("verification_status", "unverified"),
            "source_url": reference.get("source_url"),
            "license": reference.get("license") or "unknown",
            "original_path": reference.get("original_path"),
            "processing": reference.get("processing", []),
        })
    return {
        "format": "mcho-reference-package-v1",
        "internal_id": vehicle_id,
        "historical_designation": record["historical_designation"],
        "dimensions_m": record.get("dimensions_m"),
        "references": usable,
        "missing_views": [
            view for view in VIEWS
            if not any(row["view"] == view and row["orthographic_candidate"]
                       for row in usable)
        ],
        "profiles": [],
        "attachments": {},
        "constraints": [],
        "warning": "No geometry may be inferred without calibrated, variant-verified orthographic views.",
    }


def plan_reference_package(database_path, root, vehicle_id):
    package = reference_package(database_path, root, vehicle_id)
    root = Path(root).resolve()
    output = root / vehicle_id / "reference-package.json"
    plan = Plan(notes=[f"Recipe-compatible reference package for {vehicle_id}",
                       f"References: {len(package['references'])}",
                       f"Orthographic candidates: {sum(row['orthographic_candidate'] for row in package['references'])}",
                       f"Calibrated references: {sum(row['calibrated'] for row in package['references'])}",
                       "Profiles and attachments remain empty until semantic review supplies verified data"])
    plan.add(output, (json.dumps(package, ensure_ascii=False, indent=2) + "\n").encode("utf-8"),
             update=output.is_file())
    return plan
