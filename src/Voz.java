package mx.local.lupa;

import android.content.Context;
import android.media.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.File;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

// Dictado 100% local vía sherpa-onnx + Silero VAD:
// Soporta NVIDIA Parakeet TDT v3 0.6B (int8, máxima precisión) y Canary 180M Flash (int8, ligero).
final class Voz {
 interface Oyente{
  void estado(String texto);
  void parcial(String texto);
  void listo(String texto);
  void fallo(String texto);
 }

 private static final int SAMPLE_RATE=16000;
 private static final int VAD_WINDOW=512;
 private static final int MAX_SAMPLES=SAMPLE_RATE*14;
 private static final int NO_SPEECH_TIMEOUT_SAMPLES=SAMPLE_RATE*7;
 private static final Object VAD_LOCK=new Object();
 private static final Object ASR_LOCK=new Object();
 private static final float[] FALLBACK_BUF=new float[MAX_SAMPLES];
 private static final AtomicInteger asrGen=new AtomicInteger();
 private static volatile OfflineRecognizer recognizer;
 private static volatile String loadedEngine="";
 private static volatile Vad silero;

 static File parakeetDir(Context c){return new File(c.getNoBackupFilesDir(),"parakeet");}
 static File canaryDir(Context c){return new File(c.getNoBackupFilesDir(),"canary");}
 static boolean parakeetReady(Context c){
  File d=parakeetDir(c);
  return new File(d,"encoder.int8.onnx").length()>1000000
    && new File(d,"decoder.int8.onnx").length()>100000
    && new File(d,"joiner.int8.onnx").length()>100000
    && new File(d,"tokens.txt").length()>100;
 }
 static boolean canaryReady(Context c){
  File d=canaryDir(c);
  return new File(d,"encoder.int8.onnx").length()>1000000
    && new File(d,"decoder.int8.onnx").length()>1000000
    && new File(d,"tokens.txt").length()>100;
 }
 static boolean voiceReady(Context c){return parakeetReady(c)||canaryReady(c);}
 static String voiceName(Context c){return parakeetReady(c)?"Parakeet v3":(canaryReady(c)?"Canary 180M":"Sin modelo de voz");}
 static boolean isParakeetLoaded(){return recognizer!=null;}
 static void cancelPreload(){asrGen.incrementAndGet();}
 static void releaseParakeet(){
  asrGen.incrementAndGet();
  synchronized(VAD_LOCK){
   if(silero!=null){try{silero.release();}catch(Throwable ignored){}silero=null;}
  }
  synchronized(ASR_LOCK){
   if(recognizer!=null){try{recognizer.release();}catch(Throwable ignored){}recognizer=null;loadedEngine="";}
  }
 }
 static void releaseParakeetAsync(Runnable afterOnMain){
  asrGen.incrementAndGet();
  if(recognizer==null&&silero==null){
   if(afterOnMain!=null)Panel.main.post(afterOnMain);
   return;
  }
  Panel.ioWorker.execute(()->{
   releaseParakeet();
   if(afterOnMain!=null)Panel.main.post(afterOnMain);
  });
 }
 static void cleanUnusedVoice(Context c,String keepId){
  releaseParakeet();
  if(!"parakeet".equals(keepId))deleteRec(parakeetDir(c));
  if(!"canary".equals(keepId))deleteRec(canaryDir(c));
  deleteRec(new File(c.getFilesDir(),"voz"));
 }
 private static void deleteRec(File f){
  if(f==null||!f.exists())return;
  if(f.isDirectory()){File[] list=f.listFiles();if(list!=null)for(File ch:list)deleteRec(ch);}
  f.delete();
 }
 private static void ensureSilero(Context c){
  synchronized(VAD_LOCK){
   if(silero==null){
    SileroVadModelConfig sv=new SileroVadModelConfig();
    sv.setModel("silero_vad.onnx");
    sv.setThreshold(0.5f);
    sv.setMinSilenceDuration(0.28f);
    sv.setMinSpeechDuration(0.14f);
    sv.setMaxSpeechDuration(14.0f);
    sv.setWindowSize(VAD_WINDOW);
    VadModelConfig vc=new VadModelConfig();
    vc.setSileroVadModelConfig(sv);
    vc.setSampleRate(SAMPLE_RATE);
    vc.setNumThreads(1);
    vc.setProvider("cpu");
    vc.setDebug(false);
    silero=new Vad(c.getAssets(),vc);
   }
  }
 }
 private static void ensureRecognizer(Context c,int expectedGen){
  synchronized(ASR_LOCK){
   if(expectedGen>=0&&asrGen.get()!=expectedGen)return;
   String want=parakeetReady(c)?"parakeet":(canaryReady(c)?"canary":"");
   if(want.isEmpty())return;
   if(recognizer!=null&&want.equals(loadedEngine))return;
   if(recognizer!=null){try{recognizer.release();}catch(Throwable ignored){}recognizer=null;loadedEngine="";}
   OfflineModelConfig mc=new OfflineModelConfig();
   if(want.equals("parakeet")){
    File d=parakeetDir(c);
    OfflineTransducerModelConfig tr=new OfflineTransducerModelConfig();
    tr.setEncoder(new File(d,"encoder.int8.onnx").getPath());
    tr.setDecoder(new File(d,"decoder.int8.onnx").getPath());
    tr.setJoiner(new File(d,"joiner.int8.onnx").getPath());
    mc.setTransducer(tr);
    mc.setTokens(new File(d,"tokens.txt").getPath());
    mc.setModelType("nemo_transducer");
   }else{
    File d=canaryDir(c);
    OfflineCanaryModelConfig cn=new OfflineCanaryModelConfig();
    cn.setEncoder(new File(d,"encoder.int8.onnx").getPath());
    cn.setDecoder(new File(d,"decoder.int8.onnx").getPath());
    cn.setSrcLang("es");
    cn.setTgtLang("es");
    cn.setUsePnc(true);
    mc.setCanary(cn);
    mc.setTokens(new File(d,"tokens.txt").getPath());
   }
   mc.setNumThreads(4);
   mc.setProvider("cpu");
   mc.setDebug(false);
   OfflineRecognizerConfig rc=new OfflineRecognizerConfig();
   rc.setModelConfig(mc);
   rc.setDecodingMethod("greedy_search");
   OfflineRecognizer loaded=new OfflineRecognizer(null,rc);
   if(expectedGen>=0&&asrGen.get()!=expectedGen){
    try{loaded.release();}catch(Throwable ignored){}
    return;
   }
   recognizer=loaded;
   loadedEngine=want;
  }
 }
 static String transcribe(Context c,float[] samples){
  if(samples==null||samples.length<SAMPLE_RATE/10)return "";
  synchronized(ASR_LOCK){
   ensureRecognizer(c,-1);
   if(recognizer==null)return "";
   OfflineStream stream=recognizer.createStream();
   try{
    stream.acceptWaveform(samples,SAMPLE_RATE);
    recognizer.decode(stream);
    OfflineRecognizerResult res=recognizer.getResult(stream);
    return res==null||res.getText()==null?"":res.getText().strip();
   }finally{stream.release();}
  }
 }

 volatile int generation;
 volatile boolean activa;
 volatile boolean finishRequested;
 volatile boolean cancelled;

 void escuchar(Context c,Oyente o){
  detener();
  Panel.main.removeCallbacks(Panel.release);
  if(!voiceReady(c)){
   o.fallo("Descarga un modelo de voz en Configurar modelos.");
   return;
  }
  activa=true;finishRequested=false;cancelled=false;
  int id=++generation;
  o.estado("Te escucho…");
  escucharLocal(c.getApplicationContext(),o,id);
 }

 private void escucharLocal(Context c,Oyente o,int id){
  int ag=asrGen.get();
  if(recognizer==null){
   Panel.ioWorker.execute(()->{try{ensureRecognizer(c,ag);}catch(Throwable ignored){}});
  }
  Panel.worker.execute(()->{
   AudioRecord ar=null;
   try{
    ensureSilero(c);
    if(id!=generation||cancelled)return;
    synchronized(VAD_LOCK){silero.reset();}
    int minBuf=AudioRecord.getMinBufferSize(SAMPLE_RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    int bufBytes=Math.max(minBuf*2,VAD_WINDOW*2*16);
    ar=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,SAMPLE_RATE,
      AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,bufBytes);
    if(ar.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("AudioRecord init failed");
    ar.startRecording();
    Panel.main.post(()->{if(id==generation&&!cancelled)o.estado("Te escucho…");});

    short[] pcm=new short[VAD_WINDOW];
    float[] frame=new float[VAD_WINDOW];
    float[] fallbackBuf=FALLBACK_BUF;
    int fallbackLen=0;
    int totalRead=0;
    boolean heardSpeech=false;
    float[] segmentSamples=null;

    while(id==generation&&!cancelled&&!finishRequested&&totalRead<MAX_SAMPLES){
     int read=ar.read(pcm,0,VAD_WINDOW,AudioRecord.READ_BLOCKING);
     if(read<=0)break;
     for(int i=0;i<read;i++){
      float f=pcm[i]/32768.0f;
      frame[i]=f;
      if(fallbackLen<MAX_SAMPLES)fallbackBuf[fallbackLen++]=f;
     }
     totalRead+=read;
     float[] input=read==VAD_WINDOW?frame:Arrays.copyOf(frame,read);
     synchronized(VAD_LOCK){
      if(silero==null)return;
      silero.acceptWaveform(input);
      if(silero.isSpeechDetected())heardSpeech=true;
      if(!silero.empty()){
       segmentSamples=silero.front().getSamples();
       silero.pop();
       break;
      }
     }
     if(!heardSpeech&&totalRead>=NO_SPEECH_TIMEOUT_SAMPLES)break;
    }

    try{ar.stop();}catch(RuntimeException ignored){}
    ar.release();ar=null;

    if(id!=generation||cancelled)return;

    if(segmentSamples==null){
     synchronized(VAD_LOCK){
      if(silero!=null){
       silero.flush();
       if(!silero.empty()){
        segmentSamples=silero.front().getSamples();
        silero.pop();
       }
      }
     }
    }
    if(segmentSamples==null&&(heardSpeech||finishRequested)&&fallbackLen>=SAMPLE_RATE/4){
     segmentSamples=Arrays.copyOf(fallbackBuf,fallbackLen);
    }

    if(segmentSamples==null||segmentSamples.length<SAMPLE_RATE/10){
     Panel.main.post(()->{if(id==generation&&!cancelled){finalizar();o.listo("");}});
     return;
    }

    Panel.main.post(()->{if(id==generation&&!cancelled)o.estado("Transcribiendo…");});
    String text=transcribe(c,segmentSamples);
    Panel.main.post(()->{
     if(id==generation&&!cancelled){
      finalizar();
      if(!text.isEmpty())o.parcial(text);
      o.listo(text);
     }
    });
   }catch(Throwable e){
    if(ar!=null){try{ar.stop();}catch(RuntimeException ignored){}try{ar.release();}catch(RuntimeException ignored){}}
    Panel.main.post(()->{if(id==generation&&!cancelled){detener();o.fallo("No pude usar el micrófono.");}});
   }
  });
 }

 private void finalizar(){
  activa=false;finishRequested=false;
  Panel.main.removeCallbacks(Panel.release);
  Panel.main.postDelayed(Panel.release,60000);
 }

 void terminar(){
  finishRequested=true;
 }

 void detener(){
  generation++;activa=false;finishRequested=false;cancelled=true;
  Panel.main.removeCallbacks(Panel.release);
  Panel.main.postDelayed(Panel.release,60000);
 }
}
