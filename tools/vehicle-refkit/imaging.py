"""Image screening, duplicate fingerprints and contact sheets."""

from hashlib import sha256
from io import BytesIO
from math import ceil
from pathlib import Path
from textwrap import shorten

from PIL import Image, ImageDraw, ImageFont, ImageOps, ImageStat


FORMATS = {"JPEG": ".jpg", "PNG": ".png", "WEBP": ".webp", "TIFF": ".tif"}
Image.MAX_IMAGE_PIXELS = 45_000_000


def fingerprint(bits):
    return f"{int(''.join('1' if bit else '0' for bit in bits), 2):016x}"


def inspect(data, settings=None):
    with Image.open(BytesIO(data)) as image:
        extension = FORMATS.get(image.format)
        if not extension or getattr(image, "n_frames", 1) != 1:
            raise ValueError("Unsupported image format or multiple frames")
        if image.width * image.height > Image.MAX_IMAGE_PIXELS:
            raise ValueError("Image exceeds the pixel limit")
        image.verify()
    with Image.open(BytesIO(data)) as decoded:
        image = ImageOps.exif_transpose(decoded)
        width, height = image.size
        sample = image.convert("L")
        sample.thumbnail((256, 256))
        if settings:
            if max(width, height) < settings["min_long_edge"] or min(width, height) < settings["min_short_edge"]:
                raise ValueError(f"Below resolution floor ({width}×{height})")
            if ImageStat.Stat(sample).stddev[0] < 6:
                raise ValueError("Near-uniform image")
        pixels = list(sample.resize((9, 8), Image.Resampling.LANCZOS).get_flattened_data())
        grad = fingerprint(pixels[y * 9 + x] > pixels[y * 9 + x + 1] for y in range(8) for x in range(8))
        pixels = list(sample.resize((8, 8), Image.Resampling.LANCZOS).get_flattened_data())
        mean = sum(pixels) / 64
        average = fingerprint(pixel > mean for pixel in pixels)
    return dict(width=width, height=height, extension=extension, sha256=sha256(data).hexdigest(),
                difference_hash=grad, average_hash=average)


def duplicate(meta, other, threshold):
    if not other.get("sha256"):
        return False
    if meta["sha256"] == other["sha256"]:
        return True
    ratio = (meta["width"] * other["height"]) / (meta["height"] * other["width"])
    if not 0.96 <= ratio <= 1.04:
        return False
    return all((int(meta[k], 16) ^ int(other[k], 16)).bit_count() <= threshold
               for k in ("difference_hash", "average_hash"))


def sheet(rows, root, output):
    cols, width, height = 4, 376, 255
    canvas = Image.new("RGB", (cols * width, ceil(len(rows) / cols) * height), "#20262d")
    draw = ImageDraw.Draw(canvas)
    font = ImageFont.load_default(size=17)
    small = ImageFont.load_default(size=14)
    for index, row in enumerate(rows):
        x, y = index % cols * width, index // cols * height
        path = root / row["path"]
        with Image.open(path) as decoded:
            photo = ImageOps.exif_transpose(decoded).convert("RGB")
            photo.thumbnail((width - 12, 205))
        canvas.paste(photo, (x + (width - photo.width) // 2, y + (211 - photo.height) // 2))
        draw.text((x + 8, y + 211), f"#{row['id']}  {row['job_id'] or 'existing'}", fill="white", font=font)
        label = shorten(row["title"], 49, placeholder="…")
        draw.text((x + 8, y + 234), label, fill="#c1ccd6", font=small)
    output = Path(output)
    output.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(output, format="JPEG", quality=90, optimize=True)
