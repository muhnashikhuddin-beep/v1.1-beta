package com.kalender.falak;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;

public class FalakWidgetSettingsActivity extends Activity {
    private int id;
    private String mode;
    private SharedPreferences prefs;
    private LinearLayout body;
    private Preview preview;
    private Spinner layout, align, scale, date, prayer, agenda;
    private EditText primary, secondary, accent, bg, outlineColor;
    private SeekBar opacity, outlineWidth;
    private TextView opacityLabel, widthLabel;
    private CheckBox outline, shadow, divider, border, location, refresh;
    private final String[] layouts={"horizontal","vertical","auto"};
    private final String[] aligns={"center","left","right"};
    private final String[] scales={"normal","small","large"};
    private final String[] dates={"full","masehi","hijri","hide"};
    private final String[] prayers={"auto","show","hide"};
    private final String[] agendas={"always","if_any","hide"};
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        Intent result=new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
        setResult(RESULT_CANCELED,result);
        AppWidgetManager mgr=AppWidgetManager.getInstance(this);
        AppWidgetProviderInfo info=id==AppWidgetManager.INVALID_APPWIDGET_ID?null:mgr.getAppWidgetInfo(id);
        if(info==null || info.provider==null || !getPackageName().equals(info.provider.getPackageName())){finish();return;}
        ComponentName provider=info.provider;
        if(!provider.equals(new ComponentName(this,FalakWidgetProvider.class))
                && !provider.equals(new ComponentName(this,FalakWidgetCenterProvider.class))
                && !provider.equals(new ComponentName(this,FalakWidgetCompactProvider.class))){finish();return;}
        mode=FalakWidgetProvider.widgetModeFor(mgr,id);
        prefs=getSharedPreferences(FalakWidgetProvider.PREFS_NAME,MODE_PRIVATE);
        JSONObject payload=null;
        try{payload=new JSONObject(prefs.getString(FalakWidgetProvider.KEY_PAYLOAD,"{}"));}catch(Exception ignored){}
        JSONObject s=FalakWidgetProvider.resolveWidgetStyle(prefs,payload,mode,id);
        ScrollView sc=new ScrollView(this); sc.setFillViewport(true);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(14),dp(18),dp(24));sc.addView(body);setContentView(sc);
        TextView title=label("Pengaturan Widget");title.setTextSize(23);title.setTypeface(null,Typeface.BOLD);
        label("full".equals(mode)?"Lengkap":"center".equals(mode)?"Jam Tengah":"Jam Ringkas");
        label("Widget #" + id);
        preview=new Preview();body.addView(preview,new LinearLayout.LayoutParams(-1,dp(156)));
        String old=s.optString("layoutStyle","auto");
        if("centered".equals(old))old="vertical";if("columns".equals(old))old="auto";
        layout=choose("Tata letak jam",new String[]{"Horizontal (Sejajar)","Vertikal (Atas-bawah)","Otomatis"},layouts,old);
        align=choose("Perataan (Jam Tengah)",new String[]{"Tengah (Center)","Kiri (Left)","Kanan (Right)"},aligns,s.optString("textAlign","center"));
        scale=choose("Ukuran tulisan",new String[]{"Otomatis / Normal","Kecil","Besar"},scales,s.optString("fontScale","normal"));
        date=choose("Tanggal",new String[]{"Masehi dan Hijriyah","Masehi","Hijriyah","Sembunyikan"},dates,s.optString("dateFormat","full"));
        opacityLabel=label("Kepekatan latar");
        opacity=new SeekBar(this);opacity.setMax(100);opacity.setProgress(Math.max(0,Math.min(100,s.optInt("opacity",78))));body.addView(opacity);
        primary=colorField("Warna jam",s.optString("primaryText","#FFFFFF"));
        secondary=colorField("Warna Masehi",s.optString("secondaryText","#D6EEE5"));
        accent=colorField("Warna aksen / Hijriyah",s.optString("accentText","#FDE68A"));
        bg=colorField("Warna latar",s.optString("bgColor","#0A261E"));
        outline=check("Garis tepi tulisan",s.optBoolean("textOutline",s.optInt("opacity",78)<=45));
        outlineColor=colorField("Warna garis",s.optString("outlineColor","#000000"));
        widthLabel=label("Ketebalan garis");
        outlineWidth=new SeekBar(this);outlineWidth.setMax(5);outlineWidth.setProgress(Math.max(0,Math.min(5,s.optInt("outlineStep",2))));body.addView(outlineWidth);
        shadow=check("Bayangan tulisan",s.optBoolean("textShadow",false));
        divider=check("Garis pemisah",s.optBoolean("showDivider",true));
        border=check("Bingkai widget",s.optBoolean("borderOn",true));
        prayer=choose("Lima waktu sholat",new String[]{"Otomatis","Tampilkan","Sembunyikan"},prayers,s.optString("prayer5Mode","auto"));
        agenda=choose("Agenda",new String[]{"Selalu","Jika ada","Sembunyikan"},agendas,s.optString("agendaMode","always"));
        location=check("Lokasi",s.optBoolean("showLocation",true));
        refresh=check("Tombol refresh",s.optBoolean("showRefresh",true));
        if(!"center".equals(mode)){align.setEnabled(false);}
        if(!"full".equals(mode)){prayer.setEnabled(false);agenda.setEnabled(false);refresh.setEnabled(false);}
        AdapterView.OnItemSelectedListener select=new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int i,long l){redraw();}
            public void onNothingSelected(AdapterView<?> p){}
        };
        for(Spinner v:new Spinner[]{layout,align,scale,date,prayer,agenda})v.setOnItemSelectedListener(select);
        SeekBar.OnSeekBarChangeListener seek=new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean u){redraw();}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        };
        opacity.setOnSeekBarChangeListener(seek);outlineWidth.setOnSeekBarChangeListener(seek);
        TextWatcher watch=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){redraw();}
            public void afterTextChanged(Editable e){}
        };
        for(EditText v:new EditText[]{primary,secondary,accent,bg,outlineColor})v.addTextChangedListener(watch);
        for(CheckBox v:new CheckBox[]{outline,shadow,divider,border,location,refresh})v.setOnCheckedChangeListener((b,c)->redraw());
        Button save=new Button(this);save.setText("Simpan");body.addView(save);save.setOnClickListener(v->save());
        Button reset=new Button(this);reset.setText("Reset widget ini");body.addView(reset);
        reset.setOnClickListener(v->{prefs.edit().remove(FalakWidgetProvider.instanceStyleKey(id)).apply();finishConfiguration();});
        redraw();
    }
    private TextView label(String s){TextView v=new TextView(this);v.setText(s);v.setTextSize(14);v.setPadding(0,dp(12),0,dp(4));body.addView(v);return v;}
    private Spinner choose(String title,String[] labels,String[] values,String selected){
        label(title);Spinner v=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);v.setAdapter(a);
        for(int i=0;i<values.length;i++)if(values[i].equals(selected))v.setSelection(i);
        body.addView(v,new LinearLayout.LayoutParams(-1,dp(48)));return v;
    }
    private EditText colorField(String title,String value){label(title);EditText v=new EditText(this);v.setSingleLine(true);v.setText(value);v.setHint("#FFFFFF");body.addView(v);return v;}
    private CheckBox check(String title,boolean value){CheckBox v=new CheckBox(this);v.setText(title);v.setChecked(value);body.addView(v);return v;}
    private int color(EditText v,int fallback){return FalakWidgetProvider.parseHexColorSafe(v.getText().toString(),fallback);}
    private void redraw(){
        if(outlineWidth==null||preview==null||refresh==null)return;
        opacityLabel.setText("Kepekatan latar: "+opacity.getProgress()+"%");
        widthLabel.setText("Ketebalan garis: "+((outlineWidth.getProgress()+1)*0.5f)+" dp");
        outlineWidth.setEnabled(outline.isChecked());outlineColor.setEnabled(outline.isChecked());preview.invalidate();
    }
    private void save(){
        for(EditText v:new EditText[]{primary,secondary,accent,bg,outlineColor})if(!v.getText().toString().trim().matches("#[0-9a-fA-F]{6}")){v.setError("Gunakan #RRGGBB");v.requestFocus();return;}
        try{
            // Preserve options edited only in the application, including radius and border width.
            JSONObject o=new JSONObject(prefs.getString(FalakWidgetProvider.instanceStyleKey(id),"{}"));
            o.put("presetId","custom").put("presetLabel","Kustom");
            o.put("layoutStyle",layouts[layout.getSelectedItemPosition()]);o.put("textAlign",aligns[align.getSelectedItemPosition()]);o.put("fontScale",scales[scale.getSelectedItemPosition()]);
            o.put("dateFormat",dates[date.getSelectedItemPosition()]);o.put("opacity",opacity.getProgress());
            o.put("primaryText",primary.getText().toString().trim());o.put("secondaryText",secondary.getText().toString().trim());
            o.put("accentText",accent.getText().toString().trim());o.put("bgColor",bg.getText().toString().trim());
            o.put("textOutline",outline.isChecked());o.put("outlineColor",outlineColor.getText().toString().trim());o.put("outlineStep",outlineWidth.getProgress());
            o.put("textShadow",shadow.isChecked());o.put("showDivider",divider.isChecked());o.put("borderOn",border.isChecked());
            o.put("showLocation",location.isChecked());
            if("full".equals(mode)){o.put("prayer5Mode",prayers[prayer.getSelectedItemPosition()]);o.put("agendaMode",agendas[agenda.getSelectedItemPosition()]);o.put("showRefresh",refresh.isChecked());}
            prefs.edit().putString(FalakWidgetProvider.instanceStyleKey(id),o.toString()).apply();
            finishConfiguration();
        }catch(Exception e){Toast.makeText(this,"Pengaturan gagal disimpan",Toast.LENGTH_SHORT).show();}
    }
    private void finishConfiguration(){
        FalakWidgetProvider.updateAllWidgetsAsync(this);
        setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
        finish();
    }
    private final class Preview extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Preview(){super(FalakWidgetSettingsActivity.this);}
        private void text(Canvas c,String t,float x,float y,float size,int col){
            p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(size));
            p.setStyle(Paint.Style.FILL);p.clearShadowLayer();
            if(shadow.isChecked()){p.setColor(Color.BLACK);p.setShadowLayer(dp(2),dp(1),dp(1),Color.BLACK);c.drawText(t,x,y,p);p.clearShadowLayer();}
            if(outline.isChecked()){p.setColor(color(outlineColor,Color.BLACK));p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(dp((outlineWidth.getProgress()+1)*0.5f)*2);c.drawText(t,x,y,p);}
            p.setStyle(Paint.Style.FILL);p.setColor(col);c.drawText(t,x,y,p);
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);if(refresh==null)return;
            float w=getWidth(),h=getHeight();p.setStyle(Paint.Style.FILL);p.clearShadowLayer();p.setColor(0xff93a6b7);c.drawRect(0,0,w,h,p);
            p.setColor(FalakWidgetProvider.applyAlpha(color(bg,0xff0a261e),Math.round(opacity.getProgress()*2.55f)));c.drawRoundRect(dp(4),dp(4),w-dp(4),h-dp(4),dp(14),dp(14),p);
            if(border.isChecked()){p.setColor(color(accent,0xffeac676));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));c.drawRoundRect(dp(4),dp(4),w-dp(4),h-dp(4),dp(14),dp(14),p);p.setStyle(Paint.Style.FILL);}
            boolean horizontal=layout.getSelectedItemPosition()==2 || (layout.getSelectedItemPosition()==0&&"compact".equals(mode));
            float x=horizontal?w*.27f:w*.5f, dx=horizontal?w*.74f:w*.5f;
            float sz=scale.getSelectedItemPosition()==1?29:scale.getSelectedItemPosition()==2?38:34;
            if(horizontal)sz=Math.min(sz,Math.max(12,(w*.42f/dp(1))/3.3f));
            text(c,"05:17",x,h*(horizontal?.50f:.36f),sz,color(primary,Color.WHITE));text(c,"WIS",x,h*(horizontal?.65f:.50f),11,color(accent,0xfffde68a));
            if(date.getSelectedItemPosition()==0||date.getSelectedItemPosition()==1)text(c,"Selasa Legi, 15 Des",dx,h*(horizontal?.46f:.72f),11,color(secondary,Color.WHITE));
            if(date.getSelectedItemPosition()==0||date.getSelectedItemPosition()==2)text(c,"5 Rajab 1448 H",dx,h*(horizontal?.64f:.87f),12,color(accent,0xfffde68a));
        }
    }
}
