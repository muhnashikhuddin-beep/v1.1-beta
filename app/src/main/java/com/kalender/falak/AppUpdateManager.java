package com.kalender.falak;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import javax.net.ssl.HttpsURLConnection;

/** Official stable APK updates; no arbitrary URL or silent installation. */
final class AppUpdateManager {
    interface Listener { void onState(String json); }
    private static final String REPO = "muhnashikhuddin-beep/v1.1-beta";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String RELEASE = "https://github.com/" + REPO + "/releases/download/";
    private static final String CERT = "8eecef2a6a69d72a04d1ca8df561f056fe1efa0116317c74723afff921a8c0fa";
    private static final long MAX_APK = 1024L * 1024 * 1024;
    private static final Pattern TAG = Pattern.compile("^build-([1-9][0-9]{0,9})$");
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final Listener listener;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile Release available;
    private static final class Release {
        final int build;
        final long size;
        final String url, digest;
        Release(int build, long size, String url, String digest) {
            this.build=build; this.size=size; this.url=url; this.digest=digest;
        }
    }
    AppUpdateManager(Activity activity, Listener listener) {
        this.activity=activity; this.listener=listener;
    }
    private long currentBuild() throws Exception {
        return version(activity.getPackageManager().getPackageInfo(activity.getPackageName(),0));
    }
    private static long version(PackageInfo p) {
        return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;
    }
    private void send(String state, String message, int progress) {
        try {
            JSONObject data=new JSONObject();
            data.put("state",state); data.put("message",message);
            data.put("available",available!=null);
            data.put("build",available==null?0:available.build);
            data.put("progress",progress);
            String json=data.toString();
            activity.runOnUiThread(()->{
                if(!activity.isFinishing()&&!activity.isDestroyed()) listener.onState(json);
            });
        }catch(Exception ignored){}
    }
    void check() {
        if(!busy.compareAndSet(false,true)) return;
        send("checking","Memeriksa pembaruan...",0);
        WORK.execute(()->{
            try {
                available=null;
                Release r=latest();
                if(r!=null && r.build>currentBuild()) {
                    available=r;
                    send("available","Build "+r.build+" tersedia ("+
                        String.format(Locale.ROOT,"%.1f",r.size/1048576.0)+" MB).",0);
                } else send("current",r==null?"Belum ada rilis pembaruan resmi.":"Aplikasi sudah menggunakan build terbaru.",0);
            }catch(Exception ex){
                android.util.Log.w("FalakUpdate","Check failed",ex);
                send("error","Gagal memeriksa pembaruan. Coba lagi.",0);
            }finally{busy.set(false);}
        });
    }
    private static boolean allowed(URL u) {
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equalsIgnoreCase(u.getProtocol()) && u.getUserInfo()==null &&
            (u.getPort()==-1||u.getPort()==443) &&
            (h.equals("api.github.com")||h.equals("github.com")||
             h.equals("release-assets.githubusercontent.com")||h.equals("objects.githubusercontent.com")||
             h.equals("github-releases.githubusercontent.com"));
    }
    private static HttpURLConnection connect(String address, boolean json) throws Exception {
        URL u=new URL(address);
        for(int i=0;i<6;i++) {
            if(!allowed(u)) throw new IOException("Untrusted download host");
            HttpsURLConnection c=(HttpsURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent","Kalender-Falak-Updater");
            c.setRequestProperty("Accept",json?"application/vnd.github+json":"application/octet-stream");
            int status=c.getResponseCode();
            if(status==301||status==302||status==303||status==307||status==308){
                String next=c.getHeaderField("Location"); c.disconnect();
                if(next==null)throw new IOException("Missing redirect");
                u=new URL(u,next); continue;
            }
            return c;
        }
        throw new IOException("Too many redirects");
    }
    private Release latest() throws Exception {
        HttpURLConnection c=connect(API,true);
        try {
            int status=c.getResponseCode();
            if(status==404)return null;
            if(status!=200)throw new IOException("HTTP "+status);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] b=new byte[8192]; int n;
                while((n=in.read(b))!=-1){if(out.size()+n>1048576)throw new IOException("Metadata too large");out.write(b,0,n);}
            }
            JSONObject rel=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            if(rel.optBoolean("draft")||rel.optBoolean("prerelease"))return null;
            String tag=rel.optString("tag_name");
            Matcher m=TAG.matcher(tag);
            if(!m.matches())return null;
            long code=Long.parseLong(m.group(1));
            if(code<100||code>2100000000L)return null;
            String name="Kalender-Falak-"+tag+".apk", expected=RELEASE+tag+"/"+name;
            JSONArray assets=rel.optJSONArray("assets");
            if(assets==null)throw new IOException("Release assets missing");
            for(int i=0;i<assets.length();i++){
                JSONObject a=assets.optJSONObject(i); if(a==null||!name.equals(a.optString("name")))continue;
                long size=a.optLong("size",-1);
                if(!"uploaded".equals(a.optString("state"))||size<=0||size>MAX_APK||
                    !expected.equals(a.optString("browser_download_url")))throw new IOException("Invalid APK asset");
                String digest=a.optString("digest","");
                if(!digest.matches("sha256:[0-9a-fA-F]{64}"))digest="";
                return new Release((int)code,size,expected,digest);
            }
            throw new IOException("Official APK not available yet");
        }finally{c.disconnect();}
    }
    private static String hex(byte[] bytes) {
        StringBuilder s=new StringBuilder(bytes.length*2);
        for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));
        return s.toString();
    }
    private static Signature[] signatures(PackageInfo p) {
        if(Build.VERSION.SDK_INT>=28)return p.signingInfo==null?null:p.signingInfo.getApkContentsSigners();
        return p.signatures;
    }
    private static String cert(PackageInfo p) throws Exception {
        Signature[] s=signatures(p);
        if(s==null||s.length!=1)throw new SecurityException("Expected exactly one signer");
        return hex(MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray()));
    }
    private void verify(File apk,Release r) throws Exception {
        if(apk.length()!=r.size)throw new IOException("APK size mismatch");
        if(!r.digest.isEmpty()){
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new FileInputStream(apk)){
                byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);
            }
            if(!r.digest.equalsIgnoreCase("sha256:"+hex(md.digest())))throw new SecurityException("APK hash mismatch");
        }
        PackageManager pm=activity.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo installed=pm.getPackageInfo(activity.getPackageName(),flags);
        PackageInfo incoming=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(incoming==null||!activity.getPackageName().equals(incoming.packageName)||
            version(incoming)!=r.build||version(incoming)<=version(installed)||
            !CERT.equals(cert(installed))||!CERT.equals(cert(incoming)))throw new SecurityException("APK package, build or signer mismatch");
    }
    void install() {
        Release r=available;
        if(r==null||!busy.compareAndSet(false,true))return;
        send("downloading","Menyiapkan unduhan...",0);
        WORK.execute(()->{
            File dir=new File(activity.getCacheDir(),"falak-updates");
            File apk=new File(dir,"build-"+r.build+".apk"), part=new File(dir,"build-"+r.build+".part.apk");
            try {
                boolean ready=false;
                if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create update cache");
                if(apk.exists()){
                    try{verify(apk,r);ready=true;}catch(Exception invalid){apk.delete();}
                }
                if(!ready){
                    if(dir.getUsableSpace()<r.size+8*1024*1024)throw new IOException("Insufficient storage");
                    HttpURLConnection c=connect(r.url,false);
                    try {
                        if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
                        long total=0; int last=-5;
                        try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part)){
                            byte[] b=new byte[65536];int n;
                            while((n=in.read(b))!=-1){
                                total+=n;if(total>r.size)throw new IOException("APK larger than expected");
                                out.write(b,0,n);int p=(int)(total*100/r.size);
                                if(p-last>=5){last=p;send("downloading","Mengunduh build "+r.build+" ... "+p+"%",p);}
                            }
                            out.getFD().sync();
                        }
                    }finally{c.disconnect();}
                    verify(part,r);
                    if(!part.renameTo(apk))throw new IOException("Cannot finalize APK");
                }
                busy.set(false);
                activity.runOnUiThread(()->{
                    if(activity.isFinishing()||activity.isDestroyed())return;
                    try {
                        if(Build.VERSION.SDK_INT>=26&&!activity.getPackageManager().canRequestPackageInstalls()){
                            send("permission","Izinkan instalasi dari Kalender Falak, lalu kembali dan tekan Pasang pembaruan.",100);
                            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:"+activity.getPackageName())));
                            return;
                        }
                        Uri uri=Uri.parse("content://"+activity.getPackageName()+".updates/"+apk.getName());
                        Intent intent=new Intent(Intent.ACTION_VIEW);
                        intent.setDataAndType(uri,"application/vnd.android.package-archive");
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        intent.setClipData(android.content.ClipData.newRawUri("APK",uri));
                        send("ready","APK terverifikasi. Konfirmasi pemasangan di Android.",100);
                        activity.startActivity(intent);
                    }catch(Exception e){send("error","Pemasangan belum dapat dibuka. Tekan Pasang pembaruan untuk mencoba lagi.",100);}
                });
            }catch(Exception e){
                android.util.Log.w("FalakUpdate","Download/verification failed",e);
                busy.set(false);
                send("error",e instanceof SecurityException?"APK ditolak: tanda tangan atau versi tidak cocok.":"Unduhan gagal atau penyimpanan tidak cukup. Coba lagi.",0);
            }finally{if(part.exists())part.delete();busy.set(false);}
        });
    }
}
