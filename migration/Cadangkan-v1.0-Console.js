(()=>{
  if(location.href!=="file:///android_asset/index.html" || !window.AndroidWidgetBridge || typeof AndroidWidgetBridge.saveTextFile!=="function") throw new Error("Buka Console WebView Kalender Falak APK asli, bukan situs lain.");
  const keys=["kalender_falak_kalender_data_v2","falak_al_anwar_kalender_data_v1","kalender_falak_last_state_v3","kalender_falak_saved_places_v1","kalender_falak_prayer_notif_v1","kalender_falak_widget_style_v1","kalender_falak_top_drawer_pinned_v1","kalender_falak_top_drawer_height_v1","kalender_falak_dt_panels_v1"];
  const storage={}; for(const k of keys){const v=localStorage.getItem(k); if(v!==null)storage[k]=v;}
  const cal=storage[keys[0]]||storage[keys[1]];
  if(!cal)throw new Error("Cadangan kosong atau data kalender tidak ditemukan. Jangan uninstall.");
  const n=(JSON.parse(cal).agendas||[]).length;
  const data={format:"kalender-falak-backup",schema:1,appId:"com.kalender.falak",createdAt:new Date().toISOString(),storage};
  const name="Kalender_Falak_v1.0_Cadangan_"+new Date().toISOString().replace(/[:.]/g,"-")+".json";
  if(!AndroidWidgetBridge.saveTextFile(name,JSON.stringify(data,null,2),"application/json"))throw new Error("Gagal menyimpan file. Jangan uninstall.");
  return "Tersimpan di Download/"+name+"; "+n+" agenda, "+Object.keys(storage).length+" kelompok data.";
})()
