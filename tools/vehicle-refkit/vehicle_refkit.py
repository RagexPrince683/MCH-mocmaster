"""Terminal-only public photo reference acquisition, adapted from RefKit's queue workflow."""
from __future__ import annotations
import argparse
from datetime import datetime, timezone
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import re
import time
from urllib.parse import urlsplit

from imaging import inspect, duplicate, sheet
from PIL import Image, ImageDraw

BASE = Path(__file__).resolve().parent
BLOCKED = {401, 403, 407, 451}
TRANSIENT = {408, 425, 429, 500, 502, 503, 504}
CHALLENGE = re.compile(r'verify (?:that )?you are human|checking your browser|just a moment|security verification|complete (?:the )?captcha|access denied|sign in to (?:view|continue)', re.I)
IMAGE_EXT = re.compile(r'\.(?:jpe?g|png|webp|tiff?)(?:$)', re.I)

# Read actual rendered image elements, never search-result text. The optional
# enclosing link is useful on photo repository pages that expose an original.
EXTRACT = r'''els => els.flatMap(img => {
  if (!(img instanceof HTMLImageElement) || !img.complete || !img.naturalWidth || !img.naturalHeight) return [];
  const r=img.getBoundingClientRect();
  if (!r.width || !r.height || getComputedStyle(img).visibility === 'hidden') return [];
  const a=img.closest('a[href]');
  return [{url:img.currentSrc || img.src, original:a?.href || '',
    width:img.naturalWidth,height:img.naturalHeight,alt:img.alt || img.title || ''}];
})'''

def now(): return datetime.now(timezone.utc).isoformat(timespec='seconds')
def slug(s): return re.sub(r'[^a-z0-9]+', '-', s.lower()).strip('-')[:64] or 'reference'
def public_url(s):
    p=urlsplit(s)
    host=(p.hostname or '').lower()
    if p.scheme != 'https' or not host or p.username or p.password or p.port not in (None,443) or '.' not in host or host.endswith(('.local','.localhost','.internal','.test')) or re.fullmatch(r'[\d.]+',host):
        raise ValueError(f'Expected public HTTPS URL: {s}')
    return s

def atomic_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp=path.with_suffix('.tmp'); tmp.write_text(json.dumps(obj,indent=2,ensure_ascii=False)+'\n',encoding='utf-8'); tmp.replace(path)

def source_id(src): return sha256((src['vehicle']+'\0'+src['url']).encode()).hexdigest()[:16]

def state(root):
    file=root/'queue.json'
    return json.loads(file.read_text(encoding='utf-8')) if file.exists() else {'version':1,'sources':{},'images':[]}

def add_sources(data, sources):
    for raw in sources:
        src=dict(raw)
        src['url']=public_url(src['url']); src['vehicle']=str(src['vehicle']).strip()
        if not src['vehicle']: raise ValueError('vehicle is required')
        src.setdefault('view','unspecified'); src.setdefault('selector','img'); src.setdefault('max_images',8)
        if not 1<=int(src['max_images'])<=50: raise ValueError('max_images must be 1..50')
        key=source_id(src)
        if key not in data['sources']:
            data['sources'][key]={'source':src,'status':'queued','attempts':[]}
        else:
            data['sources'][key]['source'].update(src)


def save_image(root, data, key, src, url, blob, args, alt=''):
    if len(blob)>args.max_bytes: raise ValueError('Image exceeds byte limit')
    meta=inspect(blob, {'min_long_edge':args.min_long,'min_short_edge':args.min_short})
    for item in data['images']:
        # Do not discard same file from a second vehicle or variant assignment.
        if item['vehicle']==src['vehicle'] and duplicate(meta,item,0):
            prior=item.setdefault('additional_sources',[])
            link={'source_url':src['url'],'media_url':url,'view':src['view'],'creator':src.get('creator',''),'license':src.get('license','')}
            if link not in prior: prior.append(link)
            return False
    image_id=len(data['images'])+1
    target=Path('references')/slug(src['vehicle'])/f'{image_id:05d}-{slug(src["view"])}{meta["extension"]}'
    out=root/target; out.parent.mkdir(parents=True,exist_ok=True)
    temp=out.with_suffix(out.suffix+'.tmp'); temp.write_bytes(blob); temp.replace(out)
    data['images'].append(dict(meta,id=image_id,job_id=slug(src['vehicle']),vehicle=src['vehicle'],title=alt or src['view'],path=target.as_posix(),source_id=key,source_url=src['url'],media_url=url,view=src['view'],creator=src.get('creator',''),license=src.get('license',''),notes=src.get('notes',''),status='candidate',downloaded_at=now()))
    return True


def check_status(status):
    if status in BLOCKED: raise PermissionError(f'HTTP {status}; access restricted')
    if status in TRANSIENT: raise RuntimeError(f'HTTP {status}; deferred; respect Retry-After')
    if status>=400: raise ValueError(f'HTTP {status}')


def fetch_image(context,url,referer,args):
    public_url(url)
    response=context.request.get(url,headers={'Referer':referer,'Accept':'image/*'},timeout=args.timeout*1000,max_redirects=3,fail_on_status_code=False)
    try:
        public_url(response.url); check_status(response.status)
        content_type=response.headers.get('content-type','').lower()
        if not content_type.startswith('image/'): raise ValueError(f'Not an image: {content_type}')
        length=response.headers.get('content-length','')
        if length.isdecimal() and int(length)>args.max_bytes: raise ValueError('Image exceeds byte limit')
        return response.url,response.body()
    finally: response.dispose()


def acquire(context,root,data,key,job,args):
    src=job['source']; page=context.new_page(); new=0; errors=[]; seen=set(); found=0
    def retain(url,blob,alt=''):
        nonlocal new,found
        if url in seen: return
        seen.add(url)
        new+=save_image(root,data,key,src,url,blob,args,alt)
        found+=1
        atomic_json(root/'queue.json',data)
    try:
        # Direct photos do not need page automation.
        if IMAGE_EXT.search(urlsplit(src['url']).path):
            url,blob=fetch_image(context,src['url'],src['url'],args); retain(url,blob)
        else:
            response=page.goto(src['url'],wait_until='domcontentloaded',timeout=args.timeout*1000)
            if response is None: raise ValueError('No navigation response')
            public_url(page.url); check_status(response.status)
            if response.headers.get('content-type','').lower().startswith('image/'):
                retain(response.url,response.body())
            else:
                page.wait_for_timeout(1000)
                text=page.title()+' '+page.locator('body').inner_text(timeout=5000)[:2000]
                if CHALLENGE.search(text): raise PermissionError('Login, verification or access challenge; stop here')
                # A few ordinary scrolls enable lazy-loaded images; no clicking ads,
                # bypassing access controls, or remote desktop manipulation.
                for _ in range(args.scrolls):
                    page.mouse.wheel(0,1100); page.wait_for_timeout(500)
                items=page.locator(src['selector']).evaluate_all(EXTRACT)
                items=sorted(items,key=lambda x:x['width']*x['height'],reverse=True)
                for item in items:
                    if found>=int(src['max_images']): break
                    if max(item['width'],item['height'])<args.min_long or min(item['width'],item['height'])<args.min_short: continue
                    urls=[]
                    for candidate in (item['original'],item['url']):
                        if candidate==item['original'] and not IMAGE_EXT.search(urlsplit(candidate).path): continue
                        try: public_url(candidate)
                        except ValueError: continue
                        if candidate not in urls and candidate not in seen: urls.append(candidate)
                    for candidate in urls:
                        try:
                            time.sleep(args.delay)
                            url,blob=fetch_image(context,candidate,page.url,args)
                            retain(url,blob,item['alt']); break
                        except PermissionError as e:
                            errors.append(str(e)); break
                        except RuntimeError as e:
                            # Stop this source on rate limiting/transient HTTP.
                            raise e
                        except Exception as e:
                            errors.append(f'{type(e).__name__}: {e}')
        if not found: return 'no-images', 'No qualifying public image bytes; '+('; '.join(errors[:3]) or 'adjust source/selector or supply local image')
        return 'complete', f'{new} new, {found-new} duplicate/previously catalogued; {len(errors)} retrieval errors'
    finally: page.close()


def run(args):
    from playwright.sync_api import sync_playwright
    root=args.root.resolve(); root.mkdir(parents=True,exist_ok=True)
    if args.manifest:
        raw=json.loads(args.manifest.read_text(encoding='utf-8-sig'))
        sources=raw['sources'] if isinstance(raw,dict) else raw
    else: sources=[]
    if args.urls:
        if not args.vehicle: raise ValueError('--vehicle required with --urls')
        sources.extend(dict(vehicle=args.vehicle,url=url,view=args.view,selector=args.selector,max_images=args.max_images) for url in args.urls)
    data=state(root); add_sources(data,sources)
    for job in data['sources'].values():
        if job['status']=='running' or args.retry_failed and job['status'] in {'failed','no-images','deferred'}:
            job['status']='queued'
    atomic_json(root/'queue.json',data)
    local=BASE/'.refkit-browsers'
    if local.exists(): os.environ.setdefault('PLAYWRIGHT_BROWSERS_PATH',str(local))
    with sync_playwright() as p:
        browser=p.chromium.launch(channel="chromium",headless=True)
        context=browser.new_context(accept_downloads=False,viewport={'width':1400,'height':1000})
        try:
            # No saved browser profile or credentials. Skip access restrictions.
            for key,job in data['sources'].items():
                if job['status']!='queued': continue
                job['status']='running'; atomic_json(root/'queue.json',data)
                try: status,detail=acquire(context,root,data,key,job,args)
                except PermissionError as e: status,detail='blocked',str(e)
                except RuntimeError as e: status,detail='deferred',str(e)
                except Exception as e: status,detail='failed',f'{type(e).__name__}: {e}'
                job.update(status=status,detail=detail); job['attempts'].append({'at':now(),'status':status,'detail':detail})
                atomic_json(root/'queue.json',data); print(f'{status:10} {job["source"]["vehicle"]}: {detail}',flush=True)
                time.sleep(args.delay)
        finally: context.close(); browser.close()
    export(root,data)


def export(root,data):
    atomic_json(root/'index.json',data['images'])
    lines=['# Vehicle reference acquisition report','','Downloaded images are unreviewed candidates. Inspect actual pixels before using them.','',f'Images: {len(data["images"])}','']
    for job in data['sources'].values():
        src=job['source']; lines.append(f'- {job["status"]}: {src["vehicle"]} — {src["view"]} — {src["url"]} — {job.get("detail", "")}')
    (root/'REPORT.md').write_text('\n'.join(lines)+'\n',encoding='utf-8')
    print(f'Report: {root / "REPORT.md"}')


def sheets(root,vehicle=None):
    data=state(root); rows=[x for x in data['images'] if not vehicle or vehicle.casefold() in x['vehicle'].casefold()]
    for i in range(0,len(rows),12):
        output=root/'review'/f'{slug(vehicle or "all")}-{i//12+1:03d}.jpg'; sheet(rows[i:i+12],root,output); print(output)
    if not rows: print('No local images found in the selected catalog.')


def self_test():
    from tempfile import TemporaryDirectory
    from types import SimpleNamespace
    from playwright.sync_api import sync_playwright
    import base64
    img=Image.new('RGB',(1024,640),'#666666'); d=ImageDraw.Draw(img); d.rectangle((10,10,500,300),fill='#ffffff'); b=BytesIO(); img.save(b,format='PNG'); blob=b.getvalue()
    local=BASE/'.refkit-browsers'
    if local.exists(): os.environ.setdefault('PLAYWRIGHT_BROWSERS_PATH',str(local))
    with TemporaryDirectory() as tmp:
        root=Path(tmp); data={'version':1,'sources':{},'images':[]}; src={'vehicle':'sample','url':'https://example.org/photo','view':'side'}; add_sources(data,[src]); key=source_id(src)
        args=SimpleNamespace(max_bytes=18000000,min_long=960,min_short=540)
        assert save_image(root,data,key,src,src['url'],blob,args)
        assert not save_image(root,data,key,src,src['url'],blob,args)
        atomic_json(root/'queue.json',data); export(root,data); sheets(root)
        assert (root/'review'/'all-001.jpg').is_file()
        with sync_playwright() as p:
            browser=p.chromium.launch(channel="chromium",headless=True); page=browser.new_page()
            page.set_content('<img src="data:image/png;base64,'+base64.b64encode(blob).decode()+'">'); page.wait_for_function('document.images[0].naturalWidth > 0')
            assert page.locator('img').evaluate_all(EXTRACT)[0]['width']==1024
            browser.close()
    print('PASS: headless Chromium, rendered-image extraction, image validation, deduplication, queue/index and contact sheet (offline).')


def main():
    parser=argparse.ArgumentParser(description=__doc__); cmds=parser.add_subparsers(dest='command',required=True)
    r=cmds.add_parser('run'); r.add_argument('--root',type=Path,default=BASE/'Vehicle References'); r.add_argument('--manifest',type=Path); r.add_argument('--urls',nargs='+'); r.add_argument('--vehicle'); r.add_argument('--view',default='unspecified'); r.add_argument('--selector',default='img'); r.add_argument('--max-images',type=int,default=8); r.add_argument('--retry-failed',action='store_true'); r.add_argument('--min-long',type=int,default=960); r.add_argument('--min-short',type=int,default=540); r.add_argument('--max-bytes',type=int,default=18000000); r.add_argument('--timeout',type=int,default=30); r.add_argument('--scrolls',type=int,choices=range(0,9),default=2); r.add_argument('--delay',type=float,default=1.5)
    for name in ('report','sheets'):
        sub=cmds.add_parser(name); sub.add_argument('--root',type=Path,default=BASE/'Vehicle References');
        if name=='sheets': sub.add_argument('--vehicle')
    cmds.add_parser('self-test'); args=parser.parse_args()
    if args.command=='run':
        if args.delay<1 or args.min_long<1 or args.min_short<1 or args.max_bytes<1 or args.timeout<1: parser.error('Invalid limits; use delay >= 1 second')
        run(args)
    elif args.command=='report': args.root.mkdir(parents=True,exist_ok=True); export(args.root,state(args.root))
    elif args.command=='sheets': sheets(args.root,args.vehicle)
    else: self_test()

if __name__=='__main__': main()

