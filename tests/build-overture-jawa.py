import collections, datetime, json, pathlib, re, subprocess, sys, unicodedata
import requests
from shapely.geometry import shape, Point
from shapely import make_valid
from shapely.strtree import STRtree
from shapely.ops import unary_union

groups={
"jawa-tengah": "Banjarnegara Banyumas Batang Blora Boyolali Brebes Cilacap Demak Grobogan Jepara Karanganyar Kebumen Kendal Klaten Kudus Magelang Pati Pekalongan Pemalang Purbalingga Purworejo Rembang Semarang Sragen Sukoharjo Tegal Temanggung Wonogiri Wonosobo Surakarta Salatiga".lower().split(),
"jawa-timur": "Bangkalan Banyuwangi Blitar Bojonegoro Bondowoso Gresik Jember Jombang Kediri Lamongan Lumajang Madiun Magetan Malang Mojokerto Nganjuk Ngawi Pacitan Pamekasan Pasuruan Ponorogo Probolinggo Sampang Sidoarjo Situbondo Sumenep Trenggalek Tuban Tulungagung Batu Surabaya".lower().split()
}
priority={"rembang","pati","blora","tuban"}
def norm(x):
    x=unicodedata.normalize("NFKD",str(x)).lower()
    return re.sub(r"[^a-z0-9]+"," ",x).strip()
def base(x):
    x=norm(x)
    x=re.sub(r"^(kabupaten|kab|kota|regency|city)\s+","",x)
    return re.sub(r"\s+(regency|city)$","",x)
mode=sys.argv[1]
out=pathlib.Path("hasil-db")
out.mkdir(exist_ok=True)
# Use the documented Indonesia ADM2 boundary source to group points. Do not redistribute polygons.
api="https://www.geoboundaries.org/api/current/gbOpen/IDN/ADM2/"
r=requests.get(api,timeout=60);r.raise_for_status();meta=r.json()
r=requests.get(meta["gjDownloadURL"],timeout=180);r.raise_for_status()
areas=[]
for f in r.json()["features"]:
    p=f["properties"];name=p["shapeName"];n=base(name)
    province=next((k for k,v in groups.items() if n in v),None)
    if not province:continue
    if mode=="prioritas":
        if n not in priority:continue
    elif province!=mode or n in priority:continue
    g=make_valid(shape(f["geometry"]))
    if g.is_empty:continue
    pt=g.representative_point()
    if not (108 <= pt.x <= 116.7 and -9.2 <= pt.y <= -5.3):continue
    areas.append((name,province,str(p.get("shapeID") or name),g))
if not areas:raise RuntimeError("No matching ADM2 boundaries")
expected=4 if mode=="prioritas" else 32 if mode=="jawa-tengah" else 37
print("ADM2",len(areas),"expected",expected,[a[0] for a in areas],flush=True)
geoms=[a[3] for a in areas]
tree=STRtree(geoms)
bounds=unary_union(geoms).bounds
bbox=",".join(f"{v:.6f}" for v in bounds)
print("Bounding box:",bbox,flush=True)
# CLI uses current official catalog; output is streamed, rather than a massive GeoJSON object.
subprocess.run(["overturemaps","download","--bbox="+bbox,"--type=place","-f","geojsonseq","-o","raw-places.geojsonseq"],check=True)
rows=[[] for a in areas]
counts=collections.Counter()
providers=set()
allowed={"CDLA-Permissive-2.0","CC0-1.0"}
for line in pathlib.Path("raw-places.geojsonseq").open(encoding="utf-8"):
    line=line.strip().lstrip("\x1e")
    if not line:continue
    f=json.loads(line);p=f.get("properties") or {};c=(f.get("geometry") or {}).get("coordinates")
    counts["downloaded"]+=1
    if not isinstance(c,list) or len(c)!=2:continue
    hits=tree.query(Point(c),predicate="intersects")
    if len(hits)==0:continue
    counts["inside"]+=1
    n=p.get("names") or {};name=n.get("primary") if isinstance(n,dict) else None
    if not name:continue
    src=p.get("sources") or []
    if not src or any(s.get("license") not in allowed for s in src):
        counts["license_excluded"]+=1;continue
    for s in src:
        providers.add(str(s.get("dataset") or s.get("provider") or "unknown"))
    i=int(hits[0]);district,province,_,_=areas[i]
    a=(p.get("addresses") or [{}])[0] or {}
    parts=[a.get(k) for k in ["freeform","locality","postcode"]]+[district,province.replace("-"," ").title()]
    address=", ".join(dict.fromkeys(str(v).strip() for v in parts if v))
    rows[i].append([str(name),address,round(float(c[1]),6),round(float(c[0]),6),round(float(p.get("confidence") or 0),3),str(p.get("basic_category") or "")])
manifest=[]
used=set()
for i,(district,province,ident,g) in enumerate(areas):
    data=rows[i];data.sort(key=lambda r:r[0].casefold())
    key=province+"-"+norm(district).replace(" ","-")
    if key in used:key+="-"+str(i)
    used.add(key)
    label=district+" - "+province.replace("-"," ").title()
    path=key+".json"
    package={"schema":"kalender-falak-overture-v1","id":key,"label":label,"source":{"provider":"Overture Maps Places","downloaded":datetime.date.today().isoformat(),"licenses":sorted(allowed),"attribution":"https://docs.overturemaps.org/attribution/","boundary_source":meta.get("boundarySource"),"boundary_license":meta.get("boundaryLicense"),"boundary_url":api,"datasets":sorted(providers)},"rows":data}
    (out/path).write_text(json.dumps(package,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
    manifest.append({"id":key,"label":label,"file":path,"count":len(data)})
report={"group":mode,"expected_districts":expected,"actual_districts":len(areas),"bbox":bounds,"counts":dict(counts),"total_places":sum(map(len,rows)),"packages":manifest}
(out/"manifest.json").write_text(json.dumps({"schema":"kalender-falak-overture-manifest-v1","packages":manifest},ensure_ascii=False,indent=2),encoding="utf-8")
(out/"laporan-uji.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
(out/"SUMBER.txt").write_text("Overture Maps Places: https://docs.overturemaps.org/attribution/\nCDLA-Permissive-2.0: https://cdla.dev/permissive-2-0/\nCC0-1.0: https://creativecommons.org/publicdomain/zero/1.0/\nData grouped using geoBoundaries IDN ADM2: "+str(meta.get("boundarySource"))+"\nBoundary license: "+str(meta.get("boundaryLicense"))+"\n"+api+"\n",encoding="utf-8")
print(json.dumps(report,ensure_ascii=False,indent=2),flush=True)
if report["total_places"]==0:raise RuntimeError("No places produced")
