import sys, pathlib, json, sqlite3, re, time
root=pathlib.Path(sys.argv[1])
target=pathlib.Path(sys.argv[2]);target.parent.mkdir(parents=True,exist_ok=True)
target.unlink(missing_ok=True)
con=sqlite3.connect(target)
con.executescript("""
PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF; PRAGMA temp_store=MEMORY;
CREATE TABLE places(name TEXT NOT NULL,address TEXT NOT NULL,lat REAL NOT NULL,lon REAL NOT NULL,confidence REAL NOT NULL,category TEXT NOT NULL);
CREATE VIRTUAL TABLE place_search USING fts4(name,address,content='places',tokenize=unicode61);
""")
ids=set(); total=0; providers=set()
for path in sorted(root.rglob('*.json')):
    if path.name in ('manifest.json','laporan-uji.json'): continue
    p=json.loads(path.read_text())
    if p.get('schema')!='kalender-falak-overture-v1':continue
    assert p['id'] not in ids,p['id'];ids.add(p['id'])
    assert set(p['source']['licenses']) <= {'CDLA-Permissive-2.0','CC0-1.0'}
    providers.update(p['source'].get('datasets',[]))
    for n,a,lat,lon,c,k in p['rows']:
        assert n and -90<=lat<=90 and -180<=lon<=180
    con.executemany('INSERT INTO places VALUES (?,?,?,?,?,?)',p['rows']);total+=len(p['rows'])
assert len(ids)==73 and total==523294,(len(ids),total)
con.execute("INSERT INTO place_search(place_search) VALUES('rebuild')");con.commit()
con.execute("INSERT INTO place_search(place_search) VALUES('optimize')");con.commit()
assert con.execute('PRAGMA quick_check').fetchone()[0]=='ok'
assert con.execute('SELECT count(*) FROM places').fetchone()[0]==total
for q in ['al anwar sarang','kedungharjo','masjid rembang','pondok pesantren tuban','pasar pati','puskesmas blora','sma surabaya','masjid semarang']:
    start=time.monotonic()
    rows=con.execute("SELECT p.name,p.address,p.lat,p.lon FROM place_search JOIN places p ON p.rowid=place_search.docid WHERE place_search MATCH ? ORDER BY CASE WHEN lower(p.name)=? THEN 0 WHEN instr(lower(p.name),?)>0 THEN 1 WHEN instr(lower(p.name),?)>0 THEN 2 ELSE 3 END,p.confidence DESC,p.name LIMIT 24",(q,q,q,q.split()[0])).fetchall()
    assert rows,q
    print(q,rows[0],round((time.monotonic()-start)*1000),'ms')
con.close()
print("Verified districts",len(ids),"places",total,"db bytes",target.stat().st_size,"providers",sorted(providers))
