"""Publish Overture regional SQLite packs compatible with Kalender Falak build 102."""
import datetime as dt
import gzip
import hashlib
import json
import math
import os
from pathlib import Path
import re
import sqlite3
import subprocess
import sys
import tempfile
import time
import unicodedata
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
STATE = ROOT / "data/overture/status.json"
TAG = "overture-data"
SCHEMA = "kalender-falak-overture-packs-v1"
STAC = "https://stac.overturemaps.org/catalog.json"
GEO = "https://www.geoboundaries.org/api/current/gbOpen/IDN/"
LICENSES = {"CDLA-Permissive-2.0", "CC0-1.0"}
PROVINCES = [
("dki-jakarta","DKI Jakarta"),("jawa-tengah","Jawa Tengah"),("jawa-timur","Jawa Timur"),
("jawa-barat","Jawa Barat"),("banten","Banten"),("di-yogyakarta","DI Yogyakarta"),
("bali","Bali"),("aceh","Aceh"),("sumatera-utara","Sumatera Utara"),
("sumatera-barat","Sumatera Barat"),("riau","Riau"),("kepulauan-riau","Kepulauan Riau"),
("jambi","Jambi"),("sumatera-selatan","Sumatera Selatan"),("bangka-belitung","Kep. Bangka Belitung"),
("bengkulu","Bengkulu"),("lampung","Lampung"),("nusa-tenggara-barat","Nusa Tenggara Barat"),
("nusa-tenggara-timur","Nusa Tenggara Timur"),("kalimantan-barat","Kalimantan Barat"),
("kalimantan-tengah","Kalimantan Tengah"),("kalimantan-selatan","Kalimantan Selatan"),
("kalimantan-timur","Kalimantan Timur"),("kalimantan-utara","Kalimantan Utara"),
("sulawesi-utara","Sulawesi Utara"),("gorontalo","Gorontalo"),("sulawesi-tengah","Sulawesi Tengah"),
("sulawesi-barat","Sulawesi Barat"),("sulawesi-selatan","Sulawesi Selatan"),("sulawesi-tenggara","Sulawesi Tenggara"),
("maluku","Maluku"),("maluku-utara","Maluku Utara"),("papua","Papua"),("papua-barat","Papua Barat"),
("papua-selatan","Papua Selatan"),("papua-tengah","Papua Tengah"),("papua-pegunungan","Papua Pegunungan"),
("papua-barat-daya","Papua Barat Daya")]
LABELS = dict(PROVINCES)
MAX_GZ = 64 * 1024 * 1024
MAX_DB = 256 * 1024 * 1024

def slug(value):
    value = unicodedata.normalize("NFKD", str(value)).encode("ascii","ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "-", value).strip("-")

ALIASES = {slug(label): key for key,label in PROVINCES}
ALIASES.update({key:key for key in LABELS})
ALIASES.update({
    "jakarta":"dki-jakarta","jakarta-raya":"dki-jakarta","jakarta-special-capital-region":"dki-jakarta","special-capital-region-of-jakarta":"dki-jakarta",
    "daerah-khusus-ibukota-jakarta":"dki-jakarta","daerah-khusus-jakarta":"dki-jakarta",
    "central-java":"jawa-tengah","east-java":"jawa-timur","west-java":"jawa-barat",
    "yogyakarta":"di-yogyakarta","daerah-istimewa-yogyakarta":"di-yogyakarta","special-region-of-yogyakarta":"di-yogyakarta",
    "north-sumatra":"sumatera-utara","west-sumatra":"sumatera-barat","south-sumatra":"sumatera-selatan",
    "riau-islands":"kepulauan-riau","kepulauan-bangka-belitung":"bangka-belitung",
    "bangka-belitung-islands":"bangka-belitung","west-nusa-tenggara":"nusa-tenggara-barat",
    "east-nusa-tenggara":"nusa-tenggara-timur","west-kalimantan":"kalimantan-barat","central-kalimantan":"kalimantan-tengah",
    "south-kalimantan":"kalimantan-selatan","east-kalimantan":"kalimantan-timur","north-kalimantan":"kalimantan-utara",
    "north-sulawesi":"sulawesi-utara","central-sulawesi":"sulawesi-tengah","west-sulawesi":"sulawesi-barat",
    "south-sulawesi":"sulawesi-selatan","southeast-sulawesi":"sulawesi-tenggara","north-maluku":"maluku-utara",
    "west-papua":"papua-barat","south-papua":"papua-selatan","central-papua":"papua-tengah",
    "highland-papua":"papua-pegunungan","papua-highlands":"papua-pegunungan","southwest-papua":"papua-barat-daya"})
def province_key(name):
    k = slug(name)
    for pre in ("provinsi-","province-of-"):
        if k.startswith(pre): k=k[len(pre):]
    return ALIASES.get(k) or ALIASES.get(k.replace("sumatra","sumatera"))

# geoBoundaries IDN ADM1/ADM2 represents 2020, before the 2022 Papua split.
# Assign existing ADM2 polygons to the legally established provinces; do not invent geometry.
# UU 14, 15, 16 and 29/2022. https://papuabarat-ppid.bpk.go.id/lhp/384
PAPUA_DISTRICTS={
    "papua-selatan": ["merauke","boven-digoel","mappi","asmat"],
    "papua-tengah": ["nabire","puncak-jaya","paniai","mimika","puncak","dogiyai","intan-jaya","deiyai"],
    "papua-pegunungan": ["jayawijaya","pegunungan-bintang","yahukimo","tolikara","mamberamo-tengah","yalimo","lanny-jaya","nduga"],
    "papua-barat-daya": ["sorong","sorong-selatan","raja-ampat","tambrauw","maybrat"],
    "papua": ["biak-numfor","jayapura","keerom","kepulauan-yapen","mamberamo-raya","sarmi","supiori","waropen"],
    "papua-barat": ["fakfak","kaimana","manokwari","manokwari-selatan","pegunungan-arfak","teluk-bintuni","teluk-wondama"]
}
PAPUA_LOOKUP={d:k for k,ds in PAPUA_DISTRICTS.items() for d in ds}
PAPUA_NAME_ALIASES={"boven-digul":"boven-digoel","star-mountains":"pegunungan-bintang",
    "central-mamberamo":"mamberamo-tengah","south-sorong":"sorong-selatan","south-manokwari":"manokwari-selatan",
    "yapen":"kepulauan-yapen","yapen-islands":"kepulauan-yapen","biak-noemfoor":"biak-numfor",
    "arfak-mountains":"pegunungan-arfak","bintuni-bay":"teluk-bintuni","wondama-bay":"teluk-wondama"}
def district_key(name):
    k=slug(name)
    k=re.sub(r"^(kabupaten|kab|kota|regency|city|municipality)-", "", k)
    k=re.sub(r"-(regency|city|municipality)$","",k)
    return PAPUA_NAME_ALIASES.get(k,k)
def papua_province(parent,name):
    if parent not in PAPUA_DISTRICTS:return parent
    return PAPUA_LOOKUP.get(district_key(name),parent)

def get_json(url, timeout=90):
    req = urllib.request.Request(url, headers={"Accept":"application/json","User-Agent":"Kalender-Falak-Overture"})
    with urllib.request.urlopen(req,timeout=timeout) as r:
        return json.load(r)

def latest():
    doc = get_json(STAC)
    version = doc.get("latest")
    if isinstance(version,str):version=version.rstrip("/")
    if not version:
        versions = [str(x.get("id") or x.get("title") or "") for x in doc.get("links", []) if x.get("rel")=="child"]
        versions = [x for x in versions if re.fullmatch(r"\d{4}-\d{2}-\d{2}\.\d+",x)]
        version = max(versions,default=None)
    if not isinstance(version,str) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}\.\d+",version):
        raise RuntimeError("Unexpected official STAC release")
    return version

def load_state():
    if not STATE.exists(): return {"provinces":{}}
    return json.loads(STATE.read_text())

def save_state(state):
    STATE.parent.mkdir(parents=True,exist_ok=True)
    STATE.write_text(json.dumps(state,ensure_ascii=False,indent=2,sort_keys=True)+"\n")

def plan():
    version=latest()
    state=load_state().get("provinces",{})
    todo=[key for key,_ in PROVINCES if state.get(key,{}).get("version")!=version]
    print("Latest",version,"remaining",len(todo),flush=True)
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"],"a") as f:
            f.write(f"version={version}\nneeded={'true' if todo else 'false'}\n")

def boundary(level):
    meta=get_json(GEO+level+"/")
    doc=get_json(meta["gjDownloadURL"],180)
    return meta,doc["features"]

def load_areas():
    from shapely import make_valid
    from shapely.geometry import shape
    from shapely.strtree import STRtree
    m1,f1=boundary("ADM1")
    m2,f2=boundary("ADM2")
    provinces={}
    parents={}
    for f in f1:
        p=f["properties"]
        key=province_key(p["shapeName"])
        if key is None: 
            print("Unmapped province:",p["shapeName"],flush=True);continue
        g=make_valid(shape(f["geometry"]))
        if g.is_empty:continue
        if key in provinces:raise RuntimeError("Duplicate province "+key)
        provinces[key]=g
        parents[str(p.get("shapeID"))]=key
    keys=list(provinces)
    tree=STRtree([provinces[k] for k in keys])
    areas={k:[] for k in LABELS}
    for f in f2:
        p=f["properties"];name=str(p["shapeName"]);g=make_valid(shape(f["geometry"]))
        if g.is_empty:continue
        key=parents.get(str(p.get("ADM1_ID"))) or province_key(p.get("ADM1_NAME",""))
        if key not in provinces:
            pt=g.representative_point();hits=tree.query(pt,predicate="intersects")
            if len(hits)!=1:continue
            key=keys[int(hits[0])]
        key=papua_province(key,name)
        ident=str(p.get("shapeID") or name)
        areas[key].append((name,ident,g))
    source=[{"level":level,"source":m.get("boundarySource"),"license":m.get("boundaryLicense"),"url":GEO+level+"/"} for level,m in [("ADM1",m1),("ADM2",m2)]]
    source.append({"method":"Papua ADM2 reassignment based on 2022 provincial formation laws","url":"https://papuabarat-ppid.bpk.go.id/lhp/384"})
    for key in ("papua-selatan","papua-tengah","papua-pegunungan","papua-barat-daya"):
        actual={district_key(x[0]) for x in areas[key]}
        expected=set(PAPUA_DISTRICTS[key])
        if expected-actual:
            print("::warning::Missing district geometry for "+key+": "+str(sorted(expected-actual)),flush=True)
            areas[key]=[]  # Do not publish a partial or mislabeled new province.
        else:print("Mapped",key,[x[0] for x in areas[key]],flush=True)
    return areas,source

def digest(path):
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def pack_db(rows,key,province,name,version,updated,out,source):
    db=out/(key+".db")
    con=sqlite3.connect(db)
    try:
        con.executescript("""
PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;
CREATE TABLE places(name TEXT NOT NULL,address TEXT NOT NULL,lat REAL NOT NULL,lon REAL NOT NULL,confidence REAL NOT NULL,category TEXT NOT NULL);
CREATE VIRTUAL TABLE place_search USING fts4(name,address,content='places',tokenize=unicode61);
CREATE TABLE region_meta(id TEXT,province TEXT,label TEXT,version TEXT,count INTEGER,updated TEXT,district TEXT,province_label TEXT);
CREATE TABLE attribution(source TEXT NOT NULL);
""")
        con.executemany("INSERT INTO places VALUES (?,?,?,?,?,?)",rows)
        label=name+" - "+LABELS[province]
        con.execute("INSERT INTO region_meta VALUES (?,?,?,?,?,?,?,?)",(key,province,label,version,len(rows),updated,name,LABELS[province]))
        con.execute("INSERT INTO attribution VALUES (?)",(json.dumps(source,ensure_ascii=False),))
        con.execute("INSERT INTO place_search(place_search) VALUES('rebuild')")
        con.execute("INSERT INTO place_search(place_search) VALUES('optimize')")
        con.commit()
        if con.execute("PRAGMA quick_check").fetchone()[0]!="ok":raise RuntimeError("Corrupt SQLite")
        if con.execute("SELECT count(*) FROM places").fetchone()[0]!=len(rows):raise RuntimeError("Wrong row count")
        con.execute("SELECT p.name FROM place_search JOIN places p ON p.rowid=place_search.docid WHERE place_search MATCH ? LIMIT 1",("masjid",)).fetchall()
    finally:con.close()
    size=db.stat().st_size
    if not 0<len(rows)<=1000000 or not 0<size<=MAX_DB:raise RuntimeError("Database outside Android limits")
    gz=out/(key+".db.gz")
    with db.open("rb") as inp,gz.open("wb") as raw:
        with gzip.GzipFile(filename="",mode="wb",fileobj=raw,mtime=0,compresslevel=6) as dst:
            import shutil
            shutil.copyfileobj(inp,dst)
    sha=digest(gz); asset=key+"-"+sha[:16]+".db.gz"
    gz.rename(out/asset); db.unlink()
    if (out/asset).stat().st_size>MAX_GZ:raise RuntimeError("Compressed package too large")
    return {"id":key,"label":label,"district":name,"version":version,"updated":updated,"count":len(rows),"asset":asset,"sha256":sha,"bytes":(out/asset).stat().st_size,"dbBytes":size}

def make_catalog(province,areas,version,boundary_source,out):
    from shapely.geometry import Point
    from shapely.strtree import STRtree
    from shapely.ops import unary_union
    if not areas:raise RuntimeError("No mapped district polygons")
    areas=sorted(areas,key=lambda a:(a[0],a[1]))
    geoms=[a[2] for a in areas]; tree=STRtree(geoms)
    bbox=",".join(f"{v:.7f}" for v in unary_union(geoms).bounds)
    raw=out/"raw.geojsonseq"
    subprocess.run(["overturemaps","download","--release",version,"--bbox="+bbox,"--type=place","-f","geojsonseq","-o",str(raw)],check=True,timeout=3600)
    rows=[[] for _ in areas];seen=set(); providers=set(); excluded=0
    for line in raw.open(encoding="utf-8"):
        line=line.strip().lstrip("\x1e")
        if not line:continue
        f=json.loads(line);p=f.get("properties") or {};g=f.get("geometry") or {}
        c=g.get("coordinates"); n=(p.get("names") or {}).get("primary")
        if g.get("type")!="Point" or not isinstance(c,list) or len(c)<2 or not n:continue
        lon,lat=map(float,c[:2])
        if not(math.isfinite(lon) and math.isfinite(lat) and -180<=lon<=180 and -90<=lat<=90):continue
        hits=tree.query(Point(lon,lat),predicate="intersects")
        if len(hits)==0:continue
        sources=p.get("sources") or []
        if not sources or any(s.get("license") not in LICENSES for s in sources):
            excluded+=1;continue
        if p.get("operating_status")=="permanently_closed":continue
        fid=f.get("id") or p.get("id") or (str(n),round(lat,6),round(lon,6))
        if fid in seen:continue
        seen.add(fid)
        i=int(min(hits))
        name=areas[i][0]
        addr=(p.get("addresses") or [{}])[0] or {}
        address=", ".join(dict.fromkeys(str(v).strip() for v in [addr.get("freeform"),addr.get("locality"),addr.get("postcode"),name,LABELS[province]] if v))
        conf=float(p.get("confidence") or 0)
        if not math.isfinite(conf):conf=0
        category=p.get("basic_category") or (p.get("taxonomy") or {}).get("primary") or ""
        rows[i].append((str(n),address,round(lat,6),round(lon,6),max(0,min(1,conf)),str(category)))
        providers.update(str(s.get("dataset") or s.get("provider") or "unknown") for s in sources)
    raw.unlink()
    updated=version.split(".")[0]
    source={"provider":"Overture Maps Places","version":version,"licenses":sorted(LICENSES),
            "attribution":"https://docs.overturemaps.org/attribution/","datasets":sorted(providers),"boundaries":boundary_source}
    base_ids=[province+"-"+slug(a[0])[:85] for a in areas]
    packages=[]
    for i,(name,ident,_) in enumerate(areas):
        if not rows[i]:continue
        key=base_ids[i]
        if base_ids.count(key)>1:key+="-"+hashlib.sha256(ident.encode()).hexdigest()[:8]
        rows[i].sort()
        packages.append(pack_db(rows[i],key,province,name,version,updated,out,source))
    if not packages:raise RuntimeError("No eligible places; previous catalog retained")
    catalog={"schema":SCHEMA,"province":province,"version":version,"source":source,"packages":packages,
             "districtsMapped":len(areas),"districtsWithData":len(packages),"licenseExcluded":excluded}
    path=out/f"catalog-{province}.json"
    path.write_text(json.dumps(catalog,ensure_ascii=False,indent=2)+"\n")
    if path.stat().st_size>2*1024*1024 or len(packages)>600:raise RuntimeError("Catalog outside Android limits")
    return catalog,path

def gh(*args, capture=False):
    return subprocess.run(["gh",*args],check=True,text=True,stdout=subprocess.PIPE if capture else None).stdout

def release_assets():
    repo=os.environ["GITHUB_REPOSITORY"]
    rel=json.loads(gh("api",f"repos/{repo}/releases/tags/{TAG}",capture=True))
    assets=json.loads(gh("api","--paginate","--slurp",f"repos/{repo}/releases/{rel['id']}/assets?per_page=100",capture=True))
    return {a["name"]:a for page in assets for a in page}

def ensure_release():
    repo=os.environ["GITHUB_REPOSITORY"]
    r=subprocess.run(["gh","api",f"repos/{repo}/releases/tags/{TAG}"],capture_output=True,text=True)
    if r.returncode:
        if "HTTP 404" not in r.stderr:raise RuntimeError(r.stderr)
        gh("release","create",TAG,"--target","main","--prerelease","--latest=false","--title","Overture Maps - Data Adventure offline","--notes","Data lokasi saja, bukan APK. Overture Maps Places: https://docs.overturemaps.org/attribution/ ; CDLA Permissive 2.0 https://cdla.dev/permissive-2-0/ ; CC0 https://creativecommons.org/publicdomain/zero/1.0/. Batas daerah: geoBoundaries. Sumber dan versi tercantum dalam setiap katalog.")
    else:
        rel=json.loads(r.stdout)
        if not rel.get("prerelease") or rel.get("draft"):raise RuntimeError("Data release must be public prerelease, not latest APK")

def verify_asset(asset,row):
    if asset.get("state")!="uploaded" or asset.get("size")!=row["bytes"]:raise RuntimeError("Asset missing or wrong size")
    d=asset.get("digest")
    if d and d.lower()!="sha256:"+row["sha256"]:raise RuntimeError("Asset hash mismatch")

def publish(catalog,path,out):
    ensure_release()
    assets=release_assets()
    province=catalog["province"]
    old=None
    old_names=set()
    if path.name in assets:
        backup=out/"old";backup.mkdir()
        gh("release","download",TAG,"--pattern",path.name,"--dir",str(backup))
        old=backup/path.name
        previous=json.loads(old.read_text())
        old_ids={r["id"] for r in previous["packages"]}
        old_names={r["asset"] for r in previous["packages"] if r["asset"].startswith(r["id"]+"-") and r["id"].startswith(province+"-") and re.fullmatch(r"[a-z0-9-]+-[0-9a-f]{16}\.db\.gz",r["asset"])}
        new_ids={r["id"] for r in catalog["packages"]}
        if old_ids-new_ids:raise RuntimeError("Missing previously covered districts; retain old catalog")
        if sum(r["count"] for r in catalog["packages"]) < .6*sum(r["count"] for r in previous["packages"]):
            raise RuntimeError("Place count fell more than 40%; retain previous catalog for review")
    new_names={r["asset"] for r in catalog["packages"]}
    if len(assets)+len(new_names-assets.keys())+(path.name not in assets)>990:
        raise RuntimeError("GitHub release asset limit approaching")
    for r in catalog["packages"]:
        if r["asset"] in assets:verify_asset(assets[r["asset"]],r)
        else:gh("release","upload",TAG,str(out/r["asset"]))
    assets=release_assets()
    for r in catalog["packages"]:verify_asset(assets[r["asset"]],r)
    try:
        gh("release","upload",TAG,str(path),"--clobber")
        if release_assets()[path.name]["size"]!=path.stat().st_size:raise RuntimeError("Catalog upload mismatch")
    except Exception:
        if old is not None:gh("release","upload",TAG,str(old),"--clobber")
        raise
    # Only after catalog switch, discard superseded data packs from this province.
    for name in sorted(old_names-new_names):
        if name in assets:
            try:gh("release","delete-asset",TAG,name,"--yes")
            except subprocess.CalledProcessError:print("::warning::Could not clean old asset "+name,flush=True)
    print("Published",province,len(catalog["packages"]),"districts",flush=True)

def run(version,limit):
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}\.\d+",version):raise ValueError("Invalid version")
    state=load_state(); records=state.setdefault("provinces",{})
    pending=[k for k,_ in PROVINCES if records.get(k,{}).get("version")!=version]
    if not pending:return
    areas,boundaries=load_areas()
    missing=[k for k in pending if not areas.get(k)]
    if missing:print("Unmapped provinces (not published):",missing,flush=True)
    # Unattempted/stale provinces first; prevent one failure from starving the rest.
    attempts=state.setdefault("attempts",{})
    pending.sort(key=lambda k:(k!="dki-jakarta",attempts.get(k,"")))
    start=time.monotonic()
    failures=[]
    for province in pending[:limit]:
        if time.monotonic()-start>3*3600:break
        attempts[province]=dt.datetime.now(dt.timezone.utc).isoformat()
        try:
            with tempfile.TemporaryDirectory(prefix="falak-overture-") as tmp:
                catalog,path=make_catalog(province,areas.get(province,[]),version,boundaries,Path(tmp))
                publish(catalog,path,Path(tmp))
            records[province]={"version":version,"districts":len(catalog["packages"]),"locations":sum(r["count"] for r in catalog["packages"]),
                               "updated":dt.datetime.now(dt.timezone.utc).isoformat()}
        except Exception as e:
            failures.append(province)
            print(f"::error::{province}: {e}",flush=True)
        finally:save_state(state)
    remaining=[k for k,_ in PROVINCES if records.get(k,{}).get("version")!=version]
    print("Remaining provinces:",remaining,flush=True)
    if failures:raise RuntimeError("Some provinces failed: "+", ".join(failures))

def selftest():
    with tempfile.TemporaryDirectory() as d:
        p=Path(d)
        row=pack_db([("Masjid Uji","Jakarta",-6.2,106.8,0.9,"place")],"dki-jakarta-uji","dki-jakarta","Uji","2026-11-18.0","2026-11-18",p,{})
        assert digest(p/row["asset"])==row["sha256"]
        db=p/"test.db"
        db.write_bytes(gzip.decompress((p/row["asset"]).read_bytes()))
        assert db.stat().st_size==row["dbBytes"]
        with sqlite3.connect(db) as c:
            assert c.execute("SELECT id,province,version,count FROM region_meta").fetchone()==("dki-jakarta-uji","dki-jakarta","2026-11-18.0",1)
            assert c.execute("SELECT p.name FROM place_search JOIN places p ON p.rowid=place_search.docid WHERE place_search MATCH ?",("masjid",)).fetchone()==("Masjid Uji",)
        assert len(PROVINCES)==38 and len(LABELS)==38
        assert province_key("Central Java")=="jawa-tengah"
        assert province_key("Jakarta Special Capital Region")=="dki-jakarta"
        assert papua_province("papua","Merauke Regency")=="papua-selatan"
        assert papua_province("papua","Kabupaten Mamberamo Tengah")=="papua-pegunungan"
        assert papua_province("papua","Puncak Jaya")=="papua-tengah"
        assert papua_province("papua-barat","Kota Sorong")=="papua-barat-daya"
        assert papua_province("papua-barat","Manokwari")=="papua-barat"
        assert papua_province("jawa-tengah","Kota Sorong")=="jawa-tengah"
    print("PASS synthetic Android-compatible SQLite, gzip, hash and FTS4")
if __name__=="__main__":
    if sys.argv[1]=="plan":plan()
    elif sys.argv[1]=="selftest":selftest()
    elif sys.argv[1]=="run":run(sys.argv[2],int(sys.argv[3]))
    else:raise ValueError("Unknown command")
