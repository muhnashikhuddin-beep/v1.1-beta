package com.kalender.falak;

import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.RemoteViews;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/** Keeps native TextClock and all text outline copies synchronized. */
final class FalakWidgetViews {
    final RemoteViews remote;
    private final Context context;
    private final boolean outline, shadow;
    private final int outlineColor;
    private final float radius;
    private final Map<Integer,int[]> cache=new HashMap<>();
    FalakWidgetViews(Context context,boolean outline,int outlineColor,float widthDp,boolean shadow){
        this.context=context;
        this.outline=outline;this.outlineColor=outlineColor;this.shadow=shadow;
        this.radius=Math.max(.5f,Math.min(3f,widthDp))*context.getResources().getDisplayMetrics().density;
        remote=new RemoteViews(context.getPackageName(),R.layout.widget_falak_stable);
    }
    private int[] copies(int id){
        int[] old=cache.get(id);if(old!=null)return old;
        String name=context.getResources().getResourceEntryName(id);
        int[] a=new int[6];
        a[0]=context.getResources().getIdentifier(name+"_frame","id",context.getPackageName());
        if(a[0]!=0){
            for(int i=0;i<4;i++)a[i+1]=context.getResources().getIdentifier(name+"_ol"+i,"id",context.getPackageName());
            a[5]=context.getResources().getIdentifier(name+"_sh","id",context.getPackageName());
        }
        cache.put(id,a);return a;
    }
    private void mirror(int id,IntConsumer operation){
        operation.accept(id);int[] a=copies(id);
        if(a[0]==0)return;
        for(int i=1;i<a.length;i++)if(a[i]!=0)operation.accept(a[i]);
    }
    void setViewVisibility(int id,int visibility){
        int frame=copies(id)[0];remote.setViewVisibility(frame==0?id:frame,visibility);
    }
    void setTextColor(int id,int color){
        remote.setTextColor(id,color);
        int[] a=copies(id);if(a[0]==0)return;
        float[] x={-radius,radius,0,0}, y={0,0,-radius,radius};
        for(int i=0;i<4;i++){
            int v=a[i+1];if(v==0)continue;
            remote.setViewVisibility(v,outline?View.VISIBLE:View.GONE);
            if(outline){remote.setTextColor(v,outlineColor);remote.setFloat(v,"setTranslationX",x[i]);remote.setFloat(v,"setTranslationY",y[i]);}
        }
        if(a[5]!=0)remote.setViewVisibility(a[5],shadow?View.VISIBLE:View.GONE);
    }
    void setTextViewText(int id,CharSequence value){mirror(id,v->remote.setTextViewText(v,value));}
    void setTextViewTextSize(int id,int units,float value){mirror(id,v->remote.setTextViewTextSize(v,units,value));}
    void setString(int id,String method,String value){mirror(id,v->remote.setString(v,method,value));}
    void setCharSequence(int id,String method,CharSequence value){mirror(id,v->remote.setCharSequence(v,method,value));}
    void setInt(int id,String method,int value){remote.setInt(id,method,value);}
    void setImageViewBitmap(int id,Bitmap b){remote.setImageViewBitmap(id,b);}
    void setOnClickPendingIntent(int id,PendingIntent p){int frame=copies(id)[0];remote.setOnClickPendingIntent(frame==0?id:frame,p);}
}
