"""Read-only pilot: BIG RBI named religious POIs near Sarang.
This is a geographic rectangle, not the official Sarang administrative boundary.
No public data package or APK is produced.
"""
import collections, json, math, pathlib, re, time, unicodedata, urllib.parse, urllib.request

BASE="https://geoservices.big.go.id/rbi/rest/services/BASEMAP/Rupabumi_Indonesia/MapServer"
BBOX=(111.50,-6.90,111.80,-6.60)
LAYERS={453:"ibadah 25K",296:"ibadah 10K",86:"ibadah 5K",452:"pendidikan 25K",300:"pendidikan 10K",90:"pendidikan 5K"}
REFERENCES=["Roudlotul Mallahin","Jinni Wal Insi","Baitul Izzah","Nurul Muttaqin","Hidayatullah","Baitul Amal","Jami Belitung","Asyiqotul Ulum","Al Jalil","Baitul Haq","Jamius Shoghir","Al Munawar"]
def norm(s):
    return re.sub(r"[^a-z0-9]+"," ",unicodedata.normalize("NFKD",str(s)).encode("ascii","ignore").decode().lower()).strip()
def compact(s):
    return "".join(w for w in norm(s).split() if w not in {"masjid","mesjid","musholla","mushola","musala","mushalla","musolla","langgar","surau","mosque","jami","agung"})
def fetch(url, params, post=False):
    encoded=urllib.parse.urlencode(params).encode("ascii")
    req=urllib.request.Request(url if post else url+"?"+encoded.decode("ascii"),data=encoded if post else None,headers={"User-Agent":"Kalender-Falak-BIG-pilot/1.0","Accept":"application/json"})
    with urllib.request.urlopen(req,timeout=25) as response:
        data=json.loads(response.read(12*1024*1024))
    if "error" in data:raise RuntimeError(str(data["error"]))
    return data

def mercator(lon,lat):
    return 6378137*math.radians(lon),6378137*math.log(math.tan(math.pi/4+math.radians(lat)/2))

def lonlat(x,y):
    if abs(x)<=180 and abs(y)<=90:return x,y
    return math.degrees(x/6378137),math.degrees(2*math.atan(math.exp(y/6378137))-math.pi/2)

def records(layer):
    url=f"{BASE}/{layer}/query"
    meta=fetch(f"{BASE}/{layer}",{"f":"json"})
    fields={f["name"] for f in meta.get("fields",[])}
    oid=meta.get("objectIdField") or next((f["name"] for f in meta.get("fields",[]) if f.get("type")=="esriFieldTypeOID"),"OBJECTID")
    wanted=",".join(x for x in [oid,"NAMOBJ","REMARK","FGSPRP","FGSIBD","FGSPND","FCODE"] if x in fields)
    if not wanted:raise RuntimeError("No supported attribute fields")
    xmin,ymin=mercator(BBOX[0],BBOX[1]);xmax,ymax=mercator(BBOX[2],BBOX[3])
    merc=",".join(str(round(v,3)) for v in [xmin,ymin,xmax,ymax])
    degrees=",".join(map(str,BBOX))
    envelope=json.dumps({"xmin":xmin,"ymin":ymin,"xmax":xmax,"ymax":ymax,"spatialReference":{"wkid":102100}},separators=(",",":"))
    common={"f":"json","where":"1=1","geometryType":"esriGeometryEnvelope","spatialRel":"esriSpatialRelIntersects"}
    variants=[
        ("native",{"geometry":merc,"inSR":102100},False),
        ("native-json",{"geometry":envelope,"inSR":102100},False),
        ("wgs84",{"geometry":degrees,"inSR":4326},False),
        ("native-post",{"geometry":merc,"inSR":102100},True),
    ]
    failures=[]
    for name,spatial,post in variants:
        try:
            q={**common,**spatial}
            # Return IDs first; avoids unsupported ordering/pagination parameters.
            result=fetch(url,{**q,"returnIdsOnly":"true","returnGeometry":"false"},post)
            if "objectIds" not in result:raise RuntimeError("Missing objectIds response")
            ids=result.get("objectIds") or []
            if len(ids)>5000:raise RuntimeError("Pilot record cap exceeded")
            rows=[]
            for i in range(0,len(ids),200):
                batch=ids[i:i+200]
                data=fetch(url,{"f":"json","objectIds":",".join(map(str,batch)),"outFields":wanted,"returnGeometry":"true"},post)
                if len(data.get("features",[]))!=len(batch):raise RuntimeError("Incomplete ID batch")
                rows.extend(data["features"])
            print(f"Layer {layer}: {name} ID query succeeded; {len(rows)} features",flush=True)
            return rows
        except Exception as e:failures.append(f"{name} ids: {e}")
        try:
            # A simple feature query in the native coordinate system.
            data=fetch(url,{**common,**spatial,"outFields":wanted,"returnGeometry":"true"},post)
            if "features" not in data:raise RuntimeError("No features response")
            rows=data["features"]
            if data.get("exceededTransferLimit") or len(rows)>=int(meta.get("maxRecordCount",1000)):raise RuntimeError("Incomplete response; need ID paging")
            print(f"Layer {layer}: {name} feature query succeeded; {len(rows)} features",flush=True)
            return rows
        except Exception as e:failures.append(f"{name} features: {e}")
    # A small attribute-only diagnostic distinguishes unavailable data service
    # from failure in the spatial filter. No nationwide records are fetched.
    try:
        diag=fetch(url,{"f":"json","where":"1=0","returnCountOnly":"true"})
        failures.append("empty attribute count: "+str(diag))
    except Exception as e:failures.append("empty attribute count: "+str(e))
    raise RuntimeError("; ".join(failures))
def category(name,remark,attributes,layer):
    n=norm(name);r=norm(remark)
    if re.search(r"\b(pesantren|ponpes|pondok pesantren)\b",n+" "+r):return "Pesantren"
    if re.search(r"\b(musala|mushala|musholla|mushola|mushalla|musolla|langgar|surau)\b",n+" "+r):return "Musala"
    if re.search(r"\b(masjid|mesjid|mosque)\b",n+" "+r) or (layer in {86,296,453} and (attributes.get("FGSPRP")==1 or attributes.get("FGSIBD")==1)):return "Masjid"
    return None
def main():
    seen=set();rows=[];counts={};errors={};unnamed=collections.Counter()
    for layer,label in LAYERS.items():
        try:
            features=records(layer)
            counts[layer]={"layer":label,"features":len(features),"classified":0}
            for feature in features:
                a=feature.get("attributes") or {};g=feature.get("geometry") or {}
                n=str(a.get("NAMOBJ") or "").strip();r=str(a.get("REMARK") or "").strip()
                c=category(n,r,a,layer)
                if not c:continue
                lon,lat=g.get("x"),g.get("y")
                if not isinstance(lon,(int,float)) or not isinstance(lat,(int,float)) or not math.isfinite(lon) or not math.isfinite(lat):continue
                lon,lat=lonlat(lon,lat)
                if not(BBOX[0]<=lon<=BBOX[2] and BBOX[1]<=lat<=BBOX[3]):continue
                counts[layer]["classified"]+=1
                if not n or norm(n) in {"masjid","mesjid","musala","musholla","mushola","pondok pesantren","pesantren","no name","tanpa nama","tidak ada nama","-","0"}:
                    unnamed[c]+=1;continue
                key=(norm(n),round(lat,4),round(lon,4))
                if key in seen:continue
                seen.add(key)
                rows.append({"name":n,"category":c,"lat":lat,"lon":lon,"layer":layer,"remark":r})
        except Exception as e:errors[layer]=str(e)
        time.sleep(1)
    totals=collections.Counter(x["category"] for x in rows)
    lines=["### Uji BIG RBI sekitar Sarang","Wilayah: kotak koordinat Rembang timur dan sekitarnya (bukan batas kecamatan).","","| Kategori | Titik bernama (deduplikasi perkiraan) |","|---|---:|"]
    for c in ["Masjid","Musala","Pesantren"]:lines.append(f"| {c} | {totals[c]} |")
    lines+=["","Titik tanpa nama spesifik per layer (dapat berulang): "+str(dict(unnamed)),"","| Layer | Fitur | Terklasifikasi |","|---|---:|---:|"]
    for i,a in counts.items():lines.append(f"| {i} {a['layer']} | {a['features']} | {a['classified']} |")
    lines+=["","| Nama contoh dari BIG | Kategori | Lintang | Bujur |","|---|---|---:|---:|"]
    for c in ["Masjid","Musala","Pesantren"]:
        for x in [r for r in rows if r["category"]==c][:5]:
            lines.append(f"| {x['name'].replace('|','/')} | {c} | {x['lat']:.6f} | {x['lon']:.6f} |")
    lines+=["","| Sampel lama | Kandidat nama BIG |","|---|---|"]
    for n in REFERENCES:
        key=compact(n)
        matches=[r for r in rows if key and (key==compact(r["name"]) or (len(key)>=8 and key in compact(r["name"])))]
        lines.append(f"| {n} | "+(", ".join(x["name"].replace("|","/") for x in matches[:3]) if matches else "Tidak ditemukan")+" |")
    lines+=["","Kandidat perlu verifikasi desa/koordinat. Kategori berdasarkan nama, atribut, dan catatan. Bukan hasil SINAR Gazeter; sumbernya RBI BIG. Belum ada paket publik.", "Kegagalan layer: "+json.dumps(errors,ensure_ascii=False)]
    report="\n".join(lines)+"\n"
    print(report,flush=True)
    import os
    if os.getenv("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"],"a",encoding="utf-8") as f:f.write(report)
    if not counts:raise RuntimeError("No BIG layer query succeeded; coverage is unknown, not zero")
    if not rows:raise RuntimeError("No named target records retrieved; do not treat this as a successful coverage test")
if __name__=="__main__":main()
