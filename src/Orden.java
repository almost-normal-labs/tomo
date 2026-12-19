package mx.local.lupa;

import android.content.Context;
import android.os.*;

// Una orden, venga de la hoja, el globo flotante o el widget: lo que Android contesta solo se responde aquí;
// lo demás se entrega al agente.
final class Orden {
 interface Salida{
  void respuesta(String titulo,String texto);
  void error(String texto);
  void inicio();
 }
 static final String SIN_ACCESO="Para empezar, activa tomo. en Accesibilidad.";

 static void ejecutar(Context c,String raw,boolean vision,Salida s){
  long t=SystemClock.elapsedRealtime();
  String task=raw==null?"":raw.strip();
  if(task.isEmpty()||task.length()>1200){s.error("Primero dime qué quieres, en hasta 1200 caracteres.");return;}
  var prefs=c.getSharedPreferences("sico",0);
  if(!vision){
   String query=Router.query(task);
   if(!query.isEmpty()){
    switch(query){
     case "battery" -> {
      var bm=c.getSystemService(BatteryManager.class);
      int level=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
      s.respuesta("Batería",(level>=0&&level<=100?level+" %":"")+(bm.isCharging()?" · cargando":" · sin cargar"));
     }
     case "storage" -> {
      var fs=new StatFs(Environment.getDataDirectory().getAbsolutePath());
      s.respuesta("Almacenamiento",android.text.format.Formatter.formatFileSize(c,fs.getAvailableBytes())+" libres");
     }
     case "date" -> s.respuesta("Hoy",java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy",java.util.Locale.forLanguageTag("es-MX"))));
     case "vol_get","vol_up","vol_down","vol_mute" -> {
      var am=c.getSystemService(android.media.AudioManager.class);
      int st=android.media.AudioManager.STREAM_MUSIC;
      if(query.equals("vol_up"))am.adjustStreamVolume(st,android.media.AudioManager.ADJUST_RAISE,android.media.AudioManager.FLAG_SHOW_UI);
      else if(query.equals("vol_down"))am.adjustStreamVolume(st,android.media.AudioManager.ADJUST_LOWER,android.media.AudioManager.FLAG_SHOW_UI);
      else if(query.equals("vol_mute"))am.setStreamVolume(st,0,android.media.AudioManager.FLAG_SHOW_UI);
      int cur=am.getStreamVolume(st),max=Math.max(1,am.getStreamMaxVolume(st));
      s.respuesta("Volumen",Math.round(cur*100f/max)+" %");
     }
     case "brightness" -> {
      int b=android.provider.Settings.System.getInt(c.getContentResolver(),android.provider.Settings.System.SCREEN_BRIGHTNESS,-1);
      s.respuesta("Brillo",b>=0?Math.round(b*100f/255f)+" %":"No disponible");
     }
     case "wifi_state" -> {
      boolean on=android.provider.Settings.Global.getInt(c.getContentResolver(),android.provider.Settings.Global.WIFI_ON,0)!=0;
      s.respuesta("Wi-Fi",on?"Activado":"Desactivado");
     }
     case "bt_state" -> {
      boolean on=android.provider.Settings.Global.getInt(c.getContentResolver(),android.provider.Settings.Global.BLUETOOTH_ON,0)!=0;
      s.respuesta("Bluetooth",on?"Activado":"Desactivado");
     }
     case "airplane_state" -> {
      boolean on=android.provider.Settings.Global.getInt(c.getContentResolver(),android.provider.Settings.Global.AIRPLANE_MODE_ON,0)!=0;
      s.respuesta("Modo avión",on?"Activado":"Desactivado");
     }
     case "media_pause","media_play","media_next","media_prev" -> {
      var am=c.getSystemService(android.media.AudioManager.class);
      int code=switch(query){
       case "media_pause" -> android.view.KeyEvent.KEYCODE_MEDIA_PAUSE;
       case "media_play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY;
       case "media_next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT;
       default -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS;
      };
      long now=SystemClock.uptimeMillis();
      am.dispatchMediaKeyEvent(new android.view.KeyEvent(now,now,android.view.KeyEvent.ACTION_DOWN,code,0));
      am.dispatchMediaKeyEvent(new android.view.KeyEvent(now,now,android.view.KeyEvent.ACTION_UP,code,0));
      s.respuesta("Multimedia",switch(query){case "media_pause" -> "Pausado";case "media_play" -> "Reproduciendo";case "media_next" -> "Siguiente";default -> "Anterior";});
     }
     default -> {
      if(query.startsWith("vol_pct:")){
       var am=c.getSystemService(android.media.AudioManager.class);
       int st=android.media.AudioManager.STREAM_MUSIC;
       int max=Math.max(1,am.getStreamMaxVolume(st));
       int pct=Integer.parseInt(query.substring(8));
       int target=Math.round(pct*max/100f);
       am.setStreamVolume(st,target,android.media.AudioManager.FLAG_SHOW_UI);
       s.respuesta("Volumen",Math.round(target*100f/max)+" %");
      }else{
       s.respuesta("Hora",android.text.format.DateFormat.getTimeFormat(c).format(new java.util.Date()));
      }
     }
    }
    prefs.edit().putString("last","Android local · "+(SystemClock.elapsedRealtime()-t)+" ms de consulta").apply();
    return;
   }
  }
  if(Agent.live==null){s.error(SIN_ACCESO);return;}
  if(vision){
   if(Weights.copying||!Weights.ready(c)){s.error("Falta importar el modelo para mirar la pantalla.");return;}
   s.inicio();
   Agent.live.goal(task,true);
   return;
  }
  var plan=Router.route(task);
  if(plan.stream().anyMatch(x->x.op().equals("vision"))&&(Weights.copying||!Weights.ready(c))){
   s.error("Esta orden necesita el modelo. Impórtalo en tomo.");return;
  }
  s.inicio();
  Agent.live.start(plan,task);
 }
}
