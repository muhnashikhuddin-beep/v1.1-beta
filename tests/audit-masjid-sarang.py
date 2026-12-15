"""Read-only comparison of the actual released Adventure pack against official Overture Places.
No package or APK is published; public mosque names are test cases, not imported data.
"""
import collections, gzip, hashlib, json, math, pathlib, re, sqlite3, subprocess, tempfile, unicodedata, urllib.request

BASE = "https://github.com/muhnashikhuddin-beep/v1.1-beta/releases/download/overture-data/"
OLD = {"CDLA-Permissive-2.0","CC0-1.0"}
NEW = OLD | {"Apache-2.0"}
CENTER = (-6.739836,111.671889)
# A geographic pilot, not the official Kecamatan boundary. Clip candidates to Rembang
# when possible via the same ADM2 polygon used by the publisher.
BBOX = (111.50,-6.90,111.80,-6.60)
REFERENCES = [
    ("Roudlotul Mallahin","Bajingjowo",CENTER),
    ("Jinni Wal Insi","Bajingjowo",None),
    ("Baitul Izzah","Bajingjowo",None),
    ("Nurul Muttaqin","Sendangmulyo",None),
    ("Hidayatullah","Sendangmulyo",None),
    ("Baitul Amal","Babaktulung",None),
    ("Jami Belitung","Kalipang",None),
    ("Asyiqotul Ulum","Kalipang",None),
    ("Al Jalil","Gonggang",None),
    ("Baitul Haq","Temperak",None),
    ("Jamius Shoghir","Karangmangu",None),
    ("Al Munawar","Karangmangu",None),
]
def get(url,limit=64*1024*1024):
    with urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"Kalender-Falak-coverage-audit"}),timeout=90) as r:
        data=r.read(limit+1)
        if len(data)>limit:raise ValueError("Response too large")
        return data

def norm(s):
    s=unicodedata.normalize("NFKD",str(s)).encode("ascii","ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+"," ",s).strip()

def compact(s):
    return "".join(t for t in norm(s).split() if t not in {"masjid","mosque","mushola","musala","mushalla","musolla","jami","agung"})

def km(a,b):
    a1,a2,b1,b2=map(math.radians,[*a,*b])
    h=math.sin((a1-b1)/2)**2+math.cos(a1)*math.cos(b1)*math.sin((a2-b2)/2)**2
    return 6371*2*math.asin(min(1,math.sqrt(h)))

def mosque(r):
    text=norm(r["name"]+" "+r["category"])
    return bool(re.search(r"\b(masjid|mosque|musala|mushola|mushalla|musolla|surau|prayer room|islamic place of worship)\b",text))

def near(r):
    lat,lon=r["lat"],r["lon"]
    return BBOX[0]<=lon<=BBOX[2] and BBOX[1]<=lat<=BBOX[3]

def reference_match(rows,ref):
    name,village,coord=ref
    target=compact(name)
    hits=[]
    for r in rows:
        n=compact(r["name"])
        if not n or not target or (target!=n and not(target in n and len(target)>=8)):continue
        # Without verified coordinates, require the village name in address or name
        # to call it confirmed; same-name points are only candidates.
        dist=km((r["lat"],r["lon"]),coord) if coord else None
        confirmed=(dist is not None and dist<=0.35) or (coord is None and norm(village) in norm(r["address"]+" "+r["name"]))
        hits.append({"name":r["name"],"address":r["address"],"lat":r["lat"],"lon":r["lon"],"distance_km":round(dist,3) if dist is not None else None,"confirmed":confirmed,"sources":r.get("sources",[])})
    return {"confirmed":any(x["confirmed"] for x in hits),"candidates":hits[:5],"candidate_count":len(hits)}

def summary(rows):
    mosques=[r for r in rows if mosque(r)]
    results=[{"name":n,"village":v,**reference_match(rows,(n,v,c))} for n,v,c in REFERENCES]
    return {"places":len(rows),"mosque_or_musala_name_category_matches":len(mosques),
            "reference_confirmed":sum(x["confirmed"] for x in results),
            "reference_with_candidates":sum(x["candidate_count"]>0 for x in results),"references":results}

def main():
    catalog=json.loads(get(BASE+"catalog-jawa-tengah.json",2*1024*1024))
    pack=next(x for x in catalog["packages"] if x["id"]=="jawa-tengah-rembang")
    data=get(BASE+pack["asset"])
    assert len(data)==pack["bytes"] and hashlib.sha256(data).hexdigest()==pack["sha256"]
    with tempfile.TemporaryDirectory() as d:
        p=pathlib.Path(d)
        db=p/"actual.db"; db.write_bytes(gzip.decompress(data))
        assert db.stat().st_size==pack["dbBytes"]
        with sqlite3.connect(db) as conn:
            assert conn.execute("PRAGMA quick_check").fetchone()[0]=="ok"
            assert conn.execute("SELECT count(*) FROM places").fetchone()[0]==pack["count"]
            actual=[dict(zip(["name","address","lat","lon","category"],r)) for r in conn.execute("SELECT name,address,lat,lon,category FROM places")]
        actual=[r for r in actual if near(r)]
        raw=p/"raw.geojsonseq"
        subprocess.run(["overturemaps","download","--release",pack["version"],"--bbox="+",".join(map(str,BBOX)),"--type=place","-f","geojsonseq","-o",str(raw)],check=True,timeout=600)
        from shapely.geometry import Point,shape
        from shapely import make_valid
        meta=json.loads(get("https://www.geoboundaries.org/api/current/gbOpen/IDN/ADM2/",1024*1024))
        geo=json.loads(get(meta["gjDownloadURL"],256*1024*1024))
        districts=[make_valid(shape(f["geometry"])) for f in geo["features"] if norm(f["properties"]["shapeName"]) in {"rembang","kabupaten rembang","rembang regency"}]
        assert len(districts)==1,"Rembang boundary ambiguous"
        district=districts[0]
        old=[]; new=[]; apache=[]; rejected=collections.Counter(); seen=set()
        for line in raw.open(encoding="utf-8"):
            if not line.strip():continue
            f=json.loads(line.strip().lstrip("\x1e")); p0=f.get("properties") or {}; geo0=f.get("geometry") or {}
            if geo0.get("type")!="Point":continue
            c=geo0.get("coordinates") or []
            if len(c)<2 or not district.covers(Point(c[:2])):continue
            name=(p0.get("names") or {}).get("primary")
            if not name or p0.get("operating_status")=="permanently_closed":continue
            key=f.get("id") or p0.get("id") or (name,*c[:2])
            if key in seen:continue
            seen.add(key)
            sources=p0.get("sources") or []
            licenses={s.get("license") for s in sources}
            if not sources or not licenses<=NEW:
                rejected[str(sorted(str(x) for x in licenses))]+=1
                continue
            a=(p0.get("addresses") or [{}])[0] or {}
            address=", ".join(str(a[k]) for k in ["freeform","locality","postcode"] if a.get(k))
            r={"name":str(name),"address":address,"lat":float(c[1]),"lon":float(c[0]),"category":str(p0.get("basic_category") or (p0.get("taxonomy") or {}).get("primary") or ""),"sources":sorted({str(s.get("dataset") or s.get("provider") or "unknown") for s in sources})}
            new.append(r)
            if licenses<=OLD:old.append(r)
            else:apache.append(r)
        report={"scope":"Eastern Rembang pilot bounding box clipped to Rembang ADM2; not exact Sarang Kecamatan", "bbox":BBOX,"version":pack["version"],"reference_sources":["https://simas.kemenag.go.id/profil/masjid/01.4.14.17.05.000006","https://kuasarangsatu.blogspot.com/2020/07/data-masjid.html"],"published_pack":summary(actual),"same_release_current_license_filter":summary(old),"same_release_with_apache":summary(new),"newly_eligible_apache":summary(apache),"rejected_license_counts":dict(rejected),"note":"Names from KUA 2020 are sample references only. Candidate matches need village/coordinate verification. No SIMAS/KUA bulk data redistributed."}
        pathlib.Path("hasil-uji").mkdir(exist_ok=True)
        pathlib.Path("hasil-uji/laporan.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
        lines=["### Uji cakupan masjid desa — Rembang timur","Versi "+pack["version"],"", "| Dataset | Lokasi | Masjid/musala (nama/kategori) | Sampel cocok terverifikasi | Sampel dengan kandidat |","|---|---:|---:|---:|---:|"]
        for label,k in [("Adventure terbit","published_pack"),("Overture filter lama","same_release_current_license_filter"),("Overture + Apache 2.0","same_release_with_apache"),("Tambahan Apache 2.0 saja","newly_eligible_apache")]:
            s=report[k];lines.append(f"| {label} | {s['places']} | {s['mosque_or_musala_name_category_matches']} | {s['reference_confirmed']}/{len(REFERENCES)} | {s['reference_with_candidates']}/{len(REFERENCES)} |")
        lines+=["","| Sampel | Adventure | Overture + Apache |","|---|---|---|"]
        for a,b in zip(report["published_pack"]["references"],report["same_release_with_apache"]["references"]):
            def status(x):return "Cocok" if x["confirmed"] else ("Kandidat" if x["candidate_count"] else "Tidak ditemukan")
            lines.append(f"| {a['name']} ({a['village']}) | {status(a)} | {status(b)} |")
        lines+=["","Batas uji bukan batas Kecamatan Sarang. Hasil kandidat bukan bukti kecocokan. Tidak ada APK atau database baru yang diterbitkan."]
        result="\n".join(lines)+"\n"
        pathlib.Path("hasil-uji/ringkasan.md").write_text(result,encoding="utf-8")
        print(result)
        import os
        if os.getenv("GITHUB_STEP_SUMMARY"):
            with open(os.environ["GITHUB_STEP_SUMMARY"],"a") as f:f.write(result)
if __name__=="__main__":main()
