package com.kalender.falak;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.system.Os;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/** Public, region-specific data packs. The bundled Java database is never modified. */
final class OvertureRegionManager {
    static final ExecutorService EXECUTOR=Executors.newSingleThreadExecutor();
    private static final String BASE="https://github.com/muhnashikhuddin-beep/v1.1-beta/releases/download/overture-data/";
    private static final long MAX_DOWNLOAD=64L*1024*1024, MAX_DB=256L*1024*1024;
    private static final int MAX_MANIFEST=2*1024*1024;
    static File directory(Context context) {
        File dir=new File(context.getNoBackupFilesDir(),"overture-regions");
        if(!dir.isDirectory()) dir.mkdirs();
        return dir;
    }
    static File[] files(Context context) {
        File[] list=directory(context).listFiles((d,n)->n.matches("[a-z0-9-]{1,120}\\.db"));
        if(list==null)return new File[0];
        Arrays.sort(list);return list;
    }
    private static String slug(String s) throws IOException {
        if(s==null||!s.matches("[a-z0-9]+(?:-[a-z0-9]+)*")||s.length()>120)throw new IOException("Daerah tidak valid.");
        return s;
    }
    private static boolean trusted(URL u) {
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)
            &&(h.equals("github.com")||h.equals("release-assets.githubusercontent.com")||h.equals("objects.githubusercontent.com"));
    }
    private static HttpURLConnection connect(String asset) throws Exception {
        URL u=new URL(BASE+asset);
        for(int i=0;i<5;i++){
            if(!trusted(u))throw new IOException("Alamat unduhan ditolak.");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);
            c.setRequestProperty("Accept","application/octet-stream");
            c.setRequestProperty("User-Agent","Kalender-Falak-Overture");
            c.setUseCaches(false);
            int code=c.getResponseCode();
            if(code>=300&&code<400){String next=c.getHeaderField("Location");c.disconnect();if(next==null)throw new IOException("Unduhan tidak tersedia.");u=new URL(u,next);continue;}
            if(code!=200){c.disconnect();throw new IOException(code==404?"Paket daerah belum diterbitkan.":"Server data: HTTP "+code);}
            return c;
        }
        throw new IOException("Unduhan tidak tersedia.");
    }
    static JSONObject catalog(String province) throws Exception {
        province=slug(province);
        HttpURLConnection c=connect("catalog-"+province+".json");
        try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1){if(out.size()+n>MAX_MANIFEST)throw new IOException("Katalog terlalu besar.");out.write(b,0,n);}
            JSONObject data=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            if(!"kalender-falak-overture-packs-v1".equals(data.optString("schema"))||!province.equals(data.optString("province")))throw new IOException("Katalog tidak valid.");
            JSONArray rows=data.getJSONArray("packages");
            if(rows.length()>600)throw new IOException("Katalog tidak valid.");
            return data;
        }finally{c.disconnect();}
    }
    static JSONObject metadata(File f) throws Exception {
        try(SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
            Cursor c=db.rawQuery("SELECT id,province,label,version,count,updated,district,province_label FROM region_meta LIMIT 1",null)){
            if(!c.moveToFirst())throw new IOException("Metadata tidak tersedia.");
            JSONObject o=new JSONObject();
            o.put("id",c.getString(0));o.put("province",c.getString(1));o.put("label",c.getString(2));o.put("version",c.getString(3));o.put("count",c.getLong(4));o.put("updated",c.getString(5));o.put("district",c.getString(6));o.put("provinceLabel",c.getString(7));o.put("bytes",f.length());
            return o;
        }
    }
    static JSONArray installed(Context context) throws Exception {
        JSONArray list=new JSONArray();
        synchronized(AgendaPlacesDatabase.class){
            for(File f:files(context))try{list.put(metadata(f));}catch(Exception e){android.util.Log.w("Overture","Invalid optional pack",e);}
        }
        return list;
    }
    static JSONObject install(Context context,String province,String id) throws Exception {
        province=slug(province);id=slug(id);
        JSONObject catalog=catalog(province),p=null;
        JSONArray packages=catalog.getJSONArray("packages");
        for(int i=0;i<packages.length();i++){JSONObject row=packages.getJSONObject(i);if(id.equals(row.optString("id"))){p=row;break;}}
        if(p==null||!id.startsWith(province+"-"))throw new IOException("Paket tidak ditemukan.");
        String hash=p.getString("sha256"),asset=p.getString("asset"),version=p.getString("version");
        long bytes=p.getLong("bytes"),dbBytes=p.getLong("dbBytes"),count=p.getLong("count");
        if(!hash.matches("[a-f0-9]{64}")||!asset.equals(id+"-"+hash.substring(0,16)+".db.gz")||bytes<1||bytes>MAX_DOWNLOAD||dbBytes<1||dbBytes>MAX_DB||count<1||count>1000000)throw new IOException("Paket tidak valid.");
        File dir=directory(context),dest=new File(dir,id+".db");
        if(dest.isFile())try{JSONObject old=metadata(dest);if(version.equals(old.optString("version")))return old;}catch(Exception ignored){}
        if(dir.getUsableSpace()<bytes+dbBytes+8L*1024*1024)throw new IOException("Ruang penyimpanan tidak cukup.");
        File zipped=File.createTempFile("download-",".tmp",dir),tmp=null;
        try{
            tmp=File.createTempFile("install-",".tmp",dir);
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            HttpURLConnection c=connect(asset);
            try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(zipped)){
                byte[] b=new byte[65536];int n;long total=0;
                while((n=in.read(b))!=-1){total+=n;if(total>bytes)throw new IOException("Ukuran unduhan tidak sesuai.");digest.update(b,0,n);out.write(b,0,n);}
                if(total!=bytes)throw new IOException("Unduhan tidak lengkap.");
                out.getFD().sync();
            }finally{c.disconnect();}
            StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!hash.equals(hex.toString()))throw new IOException("Pemeriksaan integritas gagal.");
            try(InputStream in=new GZIPInputStream(new FileInputStream(zipped));FileOutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[65536];int n;long total=0;
                while((n=in.read(b))!=-1){total+=n;if(total>dbBytes)throw new IOException("Database tidak valid.");out.write(b,0,n);}
                if(total!=dbBytes)throw new IOException("Database tidak lengkap.");
                out.getFD().sync();
            }
            JSONObject meta=metadata(tmp);
            if(!id.equals(meta.getString("id"))||!province.equals(meta.getString("province"))||!version.equals(meta.getString("version"))||count!=meta.getLong("count"))throw new IOException("Metadata paket tidak cocok.");
            // SQLite 3.44 can falsely reject FTS4 databases opened read-only during
            // quick_check (fixed upstream in 3.45.1). Validate only the verified,
            // private staging file read-write; installed databases remain read-only.
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(tmp.getAbsolutePath(),null,SQLiteDatabase.OPEN_READWRITE|SQLiteDatabase.NO_LOCALIZED_COLLATORS)){
                db.disableWriteAheadLogging();
                try(Cursor check=db.rawQuery("PRAGMA quick_check",null)){
                    if(!check.moveToFirst())throw new IOException("Pemeriksaan database tidak memberikan hasil.");
                    String detail=check.getString(0);
                    if(!"ok".equalsIgnoreCase(detail)||check.moveToNext()){
                        android.util.Log.w("Overture","SQLite quick_check: "+detail);
                        String safe=detail==null?"tidak diketahui":detail.replaceAll("[\\r\\n]+"," ");
                        throw new IOException("Validasi SQLite gagal: "+safe.substring(0,Math.min(safe.length(),160)));
                    }
                }
                try(Cursor check=db.rawQuery("SELECT count(*) FROM places",null)){if(!check.moveToFirst()||check.getLong(0)!=count)throw new IOException("Jumlah data tidak cocok.");}
                // Explicit FTS4 verification also covers older SQLite versions
                // whose quick_check does not check the full-text index.
                db.execSQL("INSERT INTO place_search(place_search) VALUES('integrity-check')");
                try(Cursor check=db.rawQuery("SELECT p.name FROM place_search JOIN places p ON p.rowid=place_search.docid WHERE place_search MATCH ? LIMIT 1",new String[]{"masjid"})){check.moveToFirst();}
            }
            synchronized(AgendaPlacesDatabase.class){Os.rename(tmp.getAbsolutePath(),dest.getAbsolutePath());}
            return meta;
        }finally{zipped.delete();if(tmp!=null)tmp.delete();}
    }
    static void remove(Context context,String id) throws Exception {
        File dest=new File(directory(context),slug(id)+".db");
        synchronized(AgendaPlacesDatabase.class){if(dest.exists()&&!dest.delete())throw new IOException("Paket tidak dapat dihapus.");}
    }
    static JSONObject execute(Context context,String action,String province,String id) {
        JSONObject out=new JSONObject();
        try{
            if("catalog".equals(action))out.put("catalog",catalog(province));
            else if("install".equals(action))out.put("package",install(context,province,id));
            else if("remove".equals(action))remove(context,id);
            else if(!"status".equals(action))throw new IOException("Perintah tidak valid.");
            out.put("installed",installed(context));out.put("ok",true);
        }catch(Exception e){
            android.util.Log.w("Overture","Region pack operation failed",e);
            try{out.put("ok",false);out.put("error",e instanceof IOException&&e.getMessage()!=null?e.getMessage():"Paket belum dapat diproses.");out.put("installed",installed(context));}catch(Exception ignored){}
        }
        return out;
    }
}
