"""Read-only pilot: BIG RBI named religious POIs near Sarang.
This is a geographic rectangle, not the official Sarang administrative boundary.
No public data package or APK is produced.
"""
import collections, json, math, pathlib, re, time, unicodedata, urllib.parse, urllib.request

BASE="https://geoservices.big.go.id/rbi/rest/services/BASEMAP/Rupabumi_Indonesia/MapServer"
BBOX=(111.50,-6.90,111.80,-6.60)
LAYERS={86:"ibadah 5K",296:"ibadah 10K",453:"ibadah 25K",300:"pendidikan 10K",452:"pendidikan 25K"}
REFERENCES=["Roudlotul Mallahin","Jinni Wal Insi","Baitul Izzah","Nurul Muttaqin","Hidayatullah","Baitul Amal","Jami Belitung","Asyiqotul Ulum","Al Jalil","Baitul Haq","Jamius Shoghir","Al Munawar"]
def norm(s):
    return re.sub(r"[^a-z0-9]+"," ",unicodedata.normalize("NFKD",str(s)).encode("ascii","ignore").decode().lower()).strip()
def compact(s):
    return "".join(w for w in norm(s).split() if w not in {"masjid","mesjid","musholla","mushola","musala","mushalla","musolla","langgar","surau","mosque","jami","agung"})
def fetch(url, params):
    req=urllib.request.Request(url+"?"+urllib.parse.urlencode(params),headers={"User-Agent":"Kalender-Falak-BIG-pilot/1.0","Accept":"application/json"})
    with urllib.request.urlopen(req,timeout=45) as response:
        data=json.loads(response.read(12*1024*1024))
    if "error" in data:raise RuntimeError(str(data["error"]))
    return data
def records(layer):
    opts={"f":"json","where":"1=1","geometry":",".join(map(str,BBOX)),"geometryType":"esriGeometryEnvelope","inSR":4326,"outSR":4326,"spatialRel":"esriSpatialRelIntersects","returnGeometry":"true","outFields":"*","orderByFields":"OBJECTID ASC","resultRecordCount":500}
    out=[]
    for offset in range(0,5000,500):
        result=fetch(f"{BASE}/{layer}/query",{**opts,"resultOffset":offset})
        fs=result.get("features",[])
        out.extend(fs)
        if not result.get("exceededTransferLimit") and len(fs)<500:return out
        if not fs:return out
    raise RuntimeError("Record limit reached; pilot incomplete")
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
                if not isinstance(lon,(int,float)) or not isinstance(lat,(int,float)) or not math.isfinite(lon) or not math.isfinite(lat) or not(BBOX[0]<=lon<=BBOX[2] and BBOX[1]<=lat<=BBOX[3]):continue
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
    if not counts:raise RuntimeError("No BIG layer query succeeded")
if __name__=="__main__":main()
