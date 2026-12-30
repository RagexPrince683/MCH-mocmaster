# Vehicle RefKit — portable reference acquisition

This is a photo-oriented adaptation of the **RefKit browser acquisition** runner from Zealot's `Military ref/_tools/refkit/acquisition.py`. It replaces the original Minecraft archive/indexing portion with image decoding, reference folders, source metadata, review sheets and a checkpointed queue. The image screening and contact sheet implementation is copied from the original `_tools/imaging.py`.

## Why this exists

Codex can run the downloader as ordinary Python from its terminal. It does **not** need Desktop Computer Control, the limited CLI browser, a browser extension, a signed-in personal browser, or an image attachment for every photo. A dedicated Playwright-managed Chromium runs headless in the background and exits when the task ends. Downloads become ordinary local files that Codex can inspect individually with its image-viewing tool.

## Install once (Windows)

Extract the folder wherever it is convenient, preferably inside an authorized project/workspace. Open PowerShell there, then run:

```powershell
powershell -ExecutionPolicy Bypass -File .\setup.ps1
```

This creates a local Python virtual environment, installs dependencies and managed Chromium, then runs an offline smoke test. Python 3.11+ is required. Chromium is intentionally not bundled; it is installed by Playwright. Do not copy another person's browser profile, credentials, browser binaries, reference library or cache.

On Linux or macOS, run these commands from the tool directory with Python 3.11 or later.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
PLAYWRIGHT_BROWSERS_PATH="$PWD/.refkit-browsers" .venv/bin/python -m playwright install chromium
.venv/bin/python vehicle_refkit.py self-test
```

Linux may also need Playwright system dependencies. No elevated privileges are required on Windows in a normal workspace.

## Quick usage

Set `$ref = '.\.venv\Scripts\python.exe'` in PowerShell. A public direct image URL or a public page containing photos can be added without attaching a single image to the ChatGPT/Codex conversation:

```powershell
& $ref vehicle_refkit.py run --vehicle 'Exact vehicle variant' --view 'exterior side' --urls 'https://example.org/replace-with-public-photo-page'
& $ref vehicle_refkit.py sheets --vehicle 'Exact vehicle variant'
```

The URL is an illustrative placeholder; replace it with the actual photo or page. For many URLs, vehicles, viewpoints, or specific page galleries, copy `manifest.example.json` to `manifest.json`, replace the example with source entries, and run:

```powershell
& $ref vehicle_refkit.py run --manifest manifest.json
& $ref vehicle_refkit.py sheets
& $ref vehicle_refkit.py report
```

- Each source requires `vehicle` and `url`; optionally include `view`, `selector`, `max_images`, `creator`, `license`, and `notes`.
- For pages with unrelated pictures use a known gallery's CSS selector such as `main img`; the default is `img`. Actual rendered image URLs and public original photo links are retrieved, not text snippets or page screenshots. The largest qualifying displayed images are considered first. No image is assumed relevant merely because the page title matches.
- Defaults: eight images per page, a 960 px long edge and 540 px short edge; adjust to `--min-long 640 --min-short 420` only when the available reference warrants it. Limits are screening thresholds, not quality acceptance.
- `--root 'path'` can select a project-specific reference library; keep it the same when resuming. Use the same root for `sheets` and `report`.
- `run --retry-failed` can retry failed, deferred or no-image entries after checking the cause. Do not immediately retry 429s. Access-restricted sources remain blocked. Edit/add a replacement source instead. The queue is append-only by exact vehicle and URL; previously complete sources are not silently re-fetched. Use a new root for a fresh campaign.
- Each run is sequential and throttled. Do not start concurrent processes against one root. The runner does not circumvent CAPTCHA, sign-ins, paid access, disabled downloads, or site restrictions. Use public photos that you are permitted to retrieve, obey site terms, preserve provenance, and do not redistribute copyrighted material as your own.

## Output

Default root: `Vehicle References/`

- `references/<vehicle>/` — validated original image bytes, local filenames suitable for image tools. Exact variant labels remain in metadata.
- `queue.json` — resumable source state and per-attempt outcomes.
- `index.json` — individual image path, source and media URLs, attribution where supplied, view, size and fingerprints. Status is **candidate**, not visually accepted.
- `REPORT.md` — source outcomes and blockers.
- `review/*.jpg` — 12-image contact sheets with ID labels. Use these to triage, then open each relevant full-resolution reference and verify model/variant, perspective, finish, and relevance. The script cannot itself verify the depicted vehicle reliably from pixels.

The downloader is for research references supporting visual asset modeling and texture repairs. No reference photo should be embedded directly into an asset or redistributed without appropriate rights. If an image cannot be retrieved, use an available local copy or ask for that specific attachment.

## Agent integration

Hand your coding agent the contents of `PARTNER-INSTRUCTIONS.md`. Put the essential rules into your project-local `AGENTS.md` after adjusting the tool path. A local image file or contact sheet is the handoff to the agent, not a web search snippet or a mere claim that a page was visited.

## Scope

This does not retain the original Minecraft schematic/archive handlers, provider-specific Planet Minecraft/MediaFire download-button logic, ad-blocker extension, profile, or proprietary project files. Those are unnecessary for the vehicle photo workflow. It also does not scrape search engines or magically locate references from a vehicle name; supply appropriate public source URLs via the agent's available search mechanism when supplemental references are necessary. Pages with a gallery requiring custom interaction, an inaccessible CDN, verification, or restrictions may need another source or a specific local attachment.
