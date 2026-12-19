package mx.local.lupa;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;
import java.util.Arrays;
import java.util.regex.*;

// Servicio en primer plano de micrófono siempre abierto para accesibilidad y manos libres.
// Silero VAD corre continuamente (~1% CPU, ~5 MB RAM) y solo transcribe al detectar voz.
public class ManosLibres extends Service {
 static final String ACTION_STOP="mx.local.lupa.STOP_HANDSFREE";
 private static final String CHANNEL_ID="tomo_manos_libres";
 private static final int NOTIF_ID=42;
 private static final int SAMPLE_RATE=16000;
 private static final int VAD_WINDOW=512;

 static volatile boolean activo;
 private static volatile long lastActivityMs;
 private volatile boolean running;
 private Thread loopThread;

 static void marcarActividad(){lastActivityMs=SystemClock.elapsedRealtime();}

 static boolean enabled(Context c){
  return c.getSharedPreferences("sico",0).getBoolean("manos_libres",true);
 }

 static void iniciar(Context c){
  if(c==null||!enabled(c)||!Voz.voiceReady(c))return;
  if(c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0)return;
  try{
   c.startForegroundService(new Intent(c,ManosLibres.class));
  }catch(Throwable ignored){}
 }

 static void detener(Context c){
  if(c==null)return;
  try{c.stopService(new Intent(c,ManosLibres.class));}catch(Throwable ignored){}
 }

 public IBinder onBind(Intent i){return null;}

 public int onStartCommand(Intent intent,int flags,int startId){
  if(intent!=null&&ACTION_STOP.equals(intent.getAction())){
   getSharedPreferences("sico",0).edit().putBoolean("manos_libres",false).apply();
   stopSelf();
   return START_NOT_STICKY;
  }
  if(!Voz.voiceReady(this)||checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
   stopSelf();
   return START_NOT_STICKY;
  }
  try{
   startForeground(NOTIF_ID,buildNotification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
  }catch(Throwable e){
   stopSelf();
   return START_NOT_STICKY;
  }
  if(!running){
   running=true;activo=true;
   loopThread=new Thread(this::listenLoop,"TomoHandsFree");
   loopThread.start();
  }
  return START_STICKY;
 }

 public void onDestroy(){
  running=false;activo=false;
  if(loopThread!=null){loopThread.interrupt();loopThread=null;}
  super.onDestroy();
 }

 private Notification buildNotification(){
  NotificationManager nm=getSystemService(NotificationManager.class);
  if(nm!=null&&nm.getNotificationChannel(CHANNEL_ID)==null){
   NotificationChannel ch=new NotificationChannel(CHANNEL_ID,"Manos libres",NotificationManager.IMPORTANCE_LOW);
   ch.setDescription("Escucha continua local para activar tomo. con tu voz");
   ch.setShowBadge(false);
   nm.createNotificationChannel(ch);
  }
  PendingIntent openPi=PendingIntent.getActivity(this,1,new Intent(this,Panel.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE);
  PendingIntent stopPi=PendingIntent.getService(this,2,new Intent(this,ManosLibres.class).setAction(ACTION_STOP),PendingIntent.FLAG_IMMUTABLE);
  int icon=getResources().getIdentifier("ic_mic","drawable",getPackageName());
  if(icon==0)icon=android.R.drawable.ic_btn_speak_now;
  return new Notification.Builder(this,CHANNEL_ID)
   .setSmallIcon(icon)
   .setContentTitle("tomo. escuchando")
   .setContentText("Di «Tomo» + tu orden · 100% local")
   .setOngoing(true)
   .setContentIntent(openPi)
   .addAction(new Notification.Action.Builder(null,"Pausar",stopPi).build())
   .build();
 }

 private void listenLoop(){
  com.k2fsa.sherpa.onnx.Vad vad=null;
  AudioRecord ar=null;
  try{
   com.k2fsa.sherpa.onnx.SileroVadModelConfig sv=new com.k2fsa.sherpa.onnx.SileroVadModelConfig();
   sv.setModel("silero_vad.onnx");
   sv.setThreshold(0.55f);
   sv.setMinSilenceDuration(0.35f);
   sv.setMinSpeechDuration(0.16f);
   sv.setMaxSpeechDuration(12.0f);
   sv.setWindowSize(VAD_WINDOW);
   com.k2fsa.sherpa.onnx.VadModelConfig vc=new com.k2fsa.sherpa.onnx.VadModelConfig();
   vc.setSileroVadModelConfig(sv);
   vc.setSampleRate(SAMPLE_RATE);
   vc.setNumThreads(1);
   vc.setProvider("cpu");
   vc.setDebug(false);
   vad=new com.k2fsa.sherpa.onnx.Vad(getAssets(),vc);

   int minBuf=AudioRecord.getMinBufferSize(SAMPLE_RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
   int bufBytes=Math.max(minBuf*2,VAD_WINDOW*2*16);
   short[] pcm=new short[VAD_WINDOW];
   float[] frame=new float[VAD_WINDOW];

   while(running){
    boolean busy=Habla.speaking
     ||Escucha.viva!=null
     ||(Panel.foreground!=null&&Panel.foreground.busy)
     ||(Agent.live!=null&&(Agent.live.mission!=null||!Agent.live.queue.isEmpty()));
    if(busy){
     if(ar!=null){try{ar.stop();}catch(Throwable ignored){}try{ar.release();}catch(Throwable ignored){}ar=null;vad.reset();}
     try{Thread.sleep(160);}catch(InterruptedException e){break;}
     continue;
    }
    if(ar==null){
     ar=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,SAMPLE_RATE,
       AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,bufBytes);
     if(ar.getState()!=AudioRecord.STATE_INITIALIZED){
      ar.release();ar=null;
      try{Thread.sleep(800);}catch(InterruptedException e){break;}
      continue;
     }
     ar.startRecording();
     vad.reset();
    }
    int read=ar.read(pcm,0,VAD_WINDOW,AudioRecord.READ_BLOCKING);
    if(read<=0)continue;
    for(int i=0;i<read;i++)frame[i]=pcm[i]/32768.0f;
    float[] input=read==VAD_WINDOW?frame:Arrays.copyOf(frame,read);
    vad.acceptWaveform(input);
    if(!vad.empty()){
     float[] seg=vad.front().getSamples();
     vad.pop();
     if(!running||seg==null||seg.length<SAMPLE_RATE/6)continue;
     handleSegment(seg);
    }
   }
  }catch(Throwable ignored){
  }finally{
   if(ar!=null){try{ar.stop();}catch(Throwable ignored){}try{ar.release();}catch(Throwable ignored){}}
   if(vad!=null){try{vad.release();}catch(Throwable ignored){}}
  }
 }

 private void handleSegment(float[] seg){
  Agent ag=Agent.live;
  if(ag==null||ag.superficie==null)return;
  if(Weights.isMai(this))ag.releaseWarmIfTight();
  String text=Voz.transcribe(this,seg);
  if(text==null||text.isBlank())return;

  if(ag.superficie.fase==Superficie.PREGUNTA){
   int c=Router.matchConfirm(text);
   if(c!=0){
    boolean yes=c>0;
    Panel.main.post(()->{if(Agent.live!=null&&Agent.live.superficie!=null&&Agent.live.superficie.fase==Superficie.PREGUNTA)Agent.live.superficie.decidir(yes);});
   }
   return;
  }

  boolean followUp=(SystemClock.elapsedRealtime()-lastActivityMs)<10000L;
  String cmd=Router.extractCommand(text,followUp);
  if(cmd==null)return;
  if("__WAKE__".equals(cmd)){
   marcarActividad();
   Panel.main.post(()->{
    if(Agent.live!=null&&Agent.live.superficie!=null){
     Agent.live.superficie.aviso("Te escucho");
     Habla.decir(this,"¿Sí?");
    }
   });
   return;
  }
  marcarActividad();
  String finalCmd=cmd;
  Panel.main.post(()->{
   if(Agent.live!=null&&Agent.live.superficie!=null){
    Agent.live.superficie.enviar(finalCmd);
   }
  });
 }
}
