import json, pathlib, unicodedata, re
from collections import Counter
root = pathlib.Path("hasil-uji")
data = json.loads((root / "overture-rembang-sarang.geojson").read_text(encoding="utf-8"))
def norm(s):
    return re.sub(r"[^a-z0-9]+", " ", unicodedata.normalize("NFKD", str(s)).lower()).strip()
records=[]
for f in data.get("features", []):
    p=f.get("properties") or {}
    n=p.get("names") or {}
    if isinstance(n, str):
        try: n=json.loads(n)
        except ValueError: n={"primary":n}
    name=n.get("primary") or p.get("name") or ""
    coords=(f.get("geometry") or {}).get("coordinates")
    if not name or not isinstance(coords,list) or len(coords)!=2: continue
    address=p.get("addresses") or []
    records.append({"name":name, "address":address, "coordinates":coords, "confidence":p.get("confidence")})
queries=["al anwar","sarang","rembang","pesantren","masjid","sekolah","pasar","puskesmas"]
report={"bbox":[111.29,-6.88,111.75,-6.60],"total_features":len(data.get("features",[])),"named_points":len(records),"matches":{}}
for q in queries:
    matched=[r for r in records if all(t in norm(r["name"]+" "+str(r["address"])) for t in norm(q).split())]
    report["matches"][q]={"count":len(matched),"examples":matched[:8]}
(root/"laporan-uji.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
print(json.dumps(report,ensure_ascii=False,indent=2))
assert records, "No named places extracted"
