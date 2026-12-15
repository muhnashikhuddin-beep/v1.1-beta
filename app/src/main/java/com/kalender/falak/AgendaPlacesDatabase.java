package com.kalender.falak;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.Locale;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Indexed, offline, immutable data; only bounded rows cross the WebView bridge. */
final class AgendaPlacesDatabase {
    static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static SQLiteDatabase db;
    private static final String FILE = "overture-jawa-20261213.db";

    private static synchronized SQLiteDatabase open(Context context) throws Exception {
        if (db != null && db.isOpen()) return db;
        File dest = new File(context.getNoBackupFilesDir(), FILE);
        if (!dest.isFile() || dest.length() < 1000000) {
            File tmp = new File(dest.getParentFile(), FILE + ".tmp");
            try {
                try (InputStream in = context.getAssets().open("places/" + FILE);
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[128 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf,0,n);
                    out.getFD().sync();
                }
                if (!tmp.renameTo(dest)) throw new java.io.IOException("Cannot install offline database");
            } finally { if (tmp.exists()) tmp.delete(); }
        }
        db = SQLiteDatabase.openDatabase(dest.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
        return db;
    }

    static synchronized String search(Context context, String input) throws Exception {
        JSONArray out = new JSONArray();
        if (input == null || input.length() > 160) return out.toString();
        String q = Normalizer.normalize(input, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (q.length() < 3) return out.toString();
        String[] words = q.split(" +");
        if (words.length > 10) return out.toString();
        JSONArray candidates = new JSONArray();
        for (File pack : OvertureRegionManager.files(context)) {
            try (SQLiteDatabase region = SQLiteDatabase.openDatabase(pack.getAbsolutePath(), null,
                    SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS)) {
                JSONArray rows = new JSONArray();
                HashSet<Long> seen = new HashSet<>();
                query(region,q,q,words[0],seen,rows);
                if (rows.length()<12) query(region,q+"*",q,words[0],seen,rows);
                for(int i=0;i<rows.length();i++) candidates.put(rows.getJSONObject(i));
            } catch (Exception e) { android.util.Log.w("AgendaPlaces","Optional database unavailable",e); }
        }
        try {
            SQLiteDatabase conn = open(context);
            JSONArray rows = new JSONArray();
            HashSet<Long> seen = new HashSet<>();
            query(conn,q,q,words[0],seen,rows);
            if(rows.length()<12) query(conn,q+"*",q,words[0],seen,rows);
            for(int i=0;i<rows.length();i++) candidates.put(rows.getJSONObject(i));
        } catch(Exception e) { android.util.Log.w("AgendaPlaces","Bundled database unavailable",e); }
        java.util.ArrayList<JSONObject> ranked=new java.util.ArrayList<>();
        for(int i=0;i<candidates.length();i++) ranked.add(candidates.getJSONObject(i));
        ranked.sort((a,b)->Integer.compare(score(b,q),score(a,q)));
        HashSet<String> identities=new HashSet<>();
        for(JSONObject row:ranked){
            String key=row.optString("name").toLowerCase(Locale.ROOT)+"|"+row.optString("lat")+"|"+row.optString("lon");
            if(identities.add(key))out.put(row);
            if(out.length()>=12)break;
        }
        return out.toString();
    }

    private static int score(JSONObject row,String q){
        String name=row.optString("name").toLowerCase(Locale.ROOT);
        String address=row.optString("address").toLowerCase(Locale.ROOT);
        int score=name.equals(q)?100:name.startsWith(q)?70:name.contains(q)?50:0;
        for(String word:q.split(" ")) score+=name.contains(word)?8:address.contains(word)?3:0;
        return score;
    }

    private static void query(SQLiteDatabase conn, String match, String q, String first,
                              HashSet<Long> seen, JSONArray out) throws Exception {
        String sql = "SELECT p.rowid,p.name,p.address,p.lat,p.lon FROM place_search JOIN places p ON p.rowid=place_search.docid "
                + "WHERE place_search MATCH ? ORDER BY CASE WHEN lower(p.name)=? THEN 0 "
                + "WHEN instr(lower(p.name),?)>0 THEN 1 WHEN instr(lower(p.name),?)>0 THEN 2 ELSE 3 END,"
                + "p.confidence DESC,p.name LIMIT 24";
        try (Cursor c = conn.rawQuery(sql, new String[]{match,q,q,first})) {
            while (out.length() < 12 && c.moveToNext()) {
                if (!seen.add(c.getLong(0))) continue;
                JSONObject item = new JSONObject();
                item.put("name",c.getString(1)); item.put("address",c.getString(2));
                item.put("lat",String.format(Locale.US,"%.6f",c.getDouble(3)));
                item.put("lon",String.format(Locale.US,"%.6f",c.getDouble(4)));
                item.put("source","overture");
                out.put(item);
            }
        }
    }
}
