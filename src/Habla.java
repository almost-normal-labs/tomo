package mx.local.lupa;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;

// Lectura en voz alta 100% offline usando el TTS nativo de Android (0 bytes extra en la APK).
final class Habla {
 private static volatile TextToSpeech tts;
 private static volatile boolean ready;
 static volatile boolean speaking;
 private static volatile String pending;

 static boolean enabled(Context c){
  return c.getSharedPreferences("sico",0).getBoolean("voz_alta",true);
 }

 static synchronized void decir(Context c,String texto){
  if(c==null||texto==null||texto.isBlank()||!enabled(c))return;
  Context app=c.getApplicationContext();
  String clean=texto.replace("·",",").strip();
  if(tts==null){
   pending=clean;
   tts=new TextToSpeech(app,status->{
    if(status==TextToSpeech.SUCCESS&&tts!=null){
     int res=tts.setLanguage(Locale.forLanguageTag("es-MX"));
     if(res==TextToSpeech.LANG_MISSING_DATA||res==TextToSpeech.LANG_NOT_SUPPORTED){
      tts.setLanguage(new Locale("es","ES"));
     }
     tts.setSpeechRate(1.08f);
     tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
      public void onStart(String id){speaking=true;}
      public void onDone(String id){speaking=false;ManosLibres.marcarActividad();}
      public void onError(String id){speaking=false;}
     });
     ready=true;
     String p=pending;pending=null;
     if(p!=null)speakNow(p);
    }
   });
   return;
  }
  if(ready)speakNow(clean);else pending=clean;
 }

 private static void speakNow(String text){
  TextToSpeech t=tts;
  if(t==null)return;
  speaking=true;
  Bundle params=new Bundle();
  t.speak(text,TextToSpeech.QUEUE_FLUSH,params,"tomo_"+System.currentTimeMillis());
 }

 static void callar(){
  pending=null;speaking=false;
  TextToSpeech t=tts;
  if(t!=null)try{t.stop();}catch(Throwable ignored){}
 }
}
