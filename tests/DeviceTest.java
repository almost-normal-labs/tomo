package mx.local.lupa;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import com.sun.jna.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

// Installed only while testing, signed with the target app's certificate.
public final class DeviceTest extends Instrumentation {
 String test;
 public void onCreate(Bundle args){super.onCreate(args);test=args.getString("test","link");start();}
 private static void deleteRec(File f){
  if(f==null||!f.exists())return;
  if(f.isDirectory()){File[] list=f.listFiles();if(list!=null)for(File ch:list)deleteRec(ch);}
  f.delete();
 }
 public void onStart(){
  Bundle result=new Bundle();
  try{
   Context c=getTargetContext();
   File dir=c.getExternalFilesDir(null);
   if(test.equals("ocr")){
    Bitmap b=Bitmap.createBitmap(640,180,Bitmap.Config.ARGB_8888);
    Canvas cv=new Canvas(b);cv.drawColor(Color.WHITE);
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTextSize(54);p.setColor(Color.BLACK);
    cv.drawText("Batería 73 %",30,110,p);
    result.putString("ocr",Vision.read(c,b,null).text());
   }else if(test.equals("voice")){
    if(Voz.voiceReady(c)){
     try(var input=new FileInputStream(new File(dir,"test.wav"))){
      input.skip(44);
      byte[] raw=input.readAllBytes();
      float[] samples=new float[raw.length/2];
      for(int i=0;i<samples.length;i++){
       int lo=raw[i*2]&0xff,hi=raw[i*2+1];
       samples[i]=(short)((hi<<8)|lo)/32768.0f;
      }
      long t0=SystemClock.elapsedRealtime();
      String first=Voz.transcribe(c,samples);
      long t1=SystemClock.elapsedRealtime();
      String second=Voz.transcribe(c,samples);
      long t2=SystemClock.elapsedRealtime();
      result.putString("engine",Voz.voiceName(c));
      result.putString("voice",first);
      result.putLong("cold_ms",t1-t0);
      result.putLong("warm_ms",t2-t1);
      result.putString("voice2",second);
     }
    }else{
     result.putString("voice","missing_voice_model");
    }
   }else if(test.equals("import_parakeet")){
    File srcDir=new File(dir,"parakeet"),dstDir=Voz.parakeetDir(c);
    dstDir.mkdirs();
    for(String name:new String[]{"encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx","tokens.txt"}){
     File s=new File(srcDir,name),d=new File(dstDir,name),tmp=new File(dstDir,name+".part");
     if(s.isFile()){
      try(var in=new FileInputStream(s);var out=new FileOutputStream(tmp)){in.transferTo(out);}
      if(!tmp.renameTo(d))throw new IOException("rename "+name);
      s.delete();
     }
    }
    srcDir.delete();
    result.putString("parakeetReady",String.valueOf(Voz.parakeetReady(c)));
   }else if(test.equals("import_mai")){
    for(int i=1;i>=0;i--){
     File input=new File(dir,i==0?"mai8b.gguf":"mai8b-mmproj.gguf");
     if(input.isFile()){
      Weights.install(c,Uri.fromFile(input),i);
      input.delete();
     }
    }
    boolean ready=Weights.isMai(c);
    result.putString("maiReady",String.valueOf(ready));
    if(ready){
     // Borrar pesos obsoletos de Sico-GUI-4B (~3.3 GB) y Vosk desempaquetado (~50 MB).
     long freed=0;
     for(int i=0;i<2;i++){File old=Weights.sicoFile(c,i);if(old.isFile()){freed+=old.length();old.delete();}}
     File oldVoz=new File(c.getFilesDir(),"voz");
     if(Voz.parakeetReady(c)&&oldVoz.exists()){deleteRec(oldVoz);result.putBoolean("vozDeleted",true);}
     result.putLong("freedBytes",freed);
    }
   }else if(test.equals("cleanup_vosk")){
    File oldVoz=new File(c.getFilesDir(),"voz");
    boolean deleted=false;
    if(Voz.parakeetReady(c)&&oldVoz.exists()){deleteRec(oldVoz);deleted=true;}
    result.putBoolean("vozDeleted",deleted);
   }else if(test.equals("import")){
    for(int i=1;i>=0;i--){
     File input=new File(dir,i+".gguf");
     if(input.isFile())Weights.install(c,Uri.fromFile(input),i);
    }
    result.putString("ready",String.valueOf(Weights.ready(c)));
   }else{
    int backendMode=test.startsWith("cpu")?0:test.contains("gpu")?2:1;
    if(test.contains("oppoll0"))backendMode|=4;
    if(test.contains("oppoll100"))backendMode|=8;
    if(test.contains("norepack"))backendMode|=16;
    if(test.contains("dio"))backendMode|=32;
    if(test.contains("nommap"))backendMode|=64;
    var bridge=Native.load("lupa",Inference.Bridge.class);
    long t=SystemClock.elapsedRealtime();
    int mode=bridge.lupa_load(test.equals("link")?"/missing":Weights.file(c,0).getPath(),Weights.file(c,1).getPath(),backendMode);
    result.putString("model",Weights.modelName(c));
    result.putInt("backendMode",backendMode);
    result.putInt("mode",mode);
    result.putLong("load",SystemClock.elapsedRealtime()-t);
    sendStatus(1,result);
    if(mode>=0)runTest(c,bridge,result);
   }
  }catch(Throwable e){result.putString("failure",android.util.Log.getStackTraceString(e));}
  finish(-1,result);
 }
 void runTest(Context c,Inference.Bridge bridge,Bundle result)throws Exception{
  boolean mai=Weights.isMai(c);
  String system=mai?Mission.loadMaiSystem(c):Mission.loadSystem(c);
  for(int k=0;k<3;k++){
   int w=480,h=1024;
   Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   Canvas canvas=new Canvas(image);canvas.drawColor(0xfff1f4f8);
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTextSize(42);p.setColor(0xff132036);
   canvas.drawText(k==1?"Ajustes":"Batería",24,105,p);p.setTextSize(26);
   String[] items=k==1?new String[]{"Conexiones","Sonidos y vibración","Notificaciones","Pantalla","Batería","Aplicaciones","Accesibilidad"}:
      new String[]{k==0?"73 % disponible":"46 % disponible",k==0?"Estado: sin cargar":"Estado: cargando","Ahorro de energía"};
   for(int i=0;i<items.length;i++){
    int y=170+i*108;p.setColor(Color.WHITE);canvas.drawRoundRect(16,y,464,y+96,18,18,p);
    p.setColor(0xff132036);canvas.drawText(items[i],44,y+58,p);
   }
   if(test.contains("512")){w=240;h=512;image=Bitmap.createScaledBitmap(image,w,h,true);}
   else if(test.contains("fast")||test.contains("smart")){w=300;h=640;image=Bitmap.createScaledBitmap(image,w,h,true);}
   byte[] rgb=new byte[w*h*3];int j=0;
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int v=image.getPixel(x,y);rgb[j++]=(byte)(v>>16);rgb[j++]=(byte)(v>>8);rgb[j++]=(byte)v;
   }
   image.recycle();
   Memory m=new Memory(rgb.length);m.write(0,rgb,0,rgb.length);
   String goal="Averigua cuánta batería me queda y dime si se está cargando.";
   String prompt,prefix="";
   boolean tree=test.contains("tree");
   if(tree){
    StringBuilder screen=new StringBuilder(k==1?"[200,80] Ajustes\n":"[200,80] Batería\n");
    for(int i=0;i<items.length;i++)screen.append("[475,"+(210+i*105)+"] "+items[i]+"\n");
    if(mai){prompt=Mission.maiTreePrompt(goal,"",screen.toString());prefix=Mission.MAI_PREFILL;}
    else{prompt=Mission.treePrompt(goal,"",screen.toString());}
   }else if(mai){
    if(test.contains("smart")){prompt=Mission.maiSmartPrompt(goal,"");prefix=Mission.MAI_THINK_PREFILL;}
    else if(test.contains("fast")){prompt=Mission.maiFastPrompt(goal,"");prefix=Mission.MAI_PREFILL;}
    else{prompt=Mission.maiPrompt(system,goal,"");prefix=Mission.MAI_THINK_PREFILL;}
   }else{
    prompt=Mission.prompt(system,goal,"");
    if(test.contains("fast"))prompt=Mission.fast(system,prompt);
   }
   byte[] out=new byte[32768];
   long t=SystemClock.elapsedRealtime();
   int n=bridge.lupa_step(prompt,tree?null:m,tree?0:w,tree?0:h,out,out.length);
   result.putLong("ms"+k,SystemClock.elapsedRealtime()-t);
   result.putString("t"+k,bridge.lupa_timing(0)+"/"+bridge.lupa_timing(1)+"/"+bridge.lupa_timing(2)+" tok="+bridge.lupa_timing(3)+" pos="+bridge.lupa_timing(4)+" lcp="+bridge.lupa_timing(5));
   result.putInt("htp"+k,bridge.lupa_observed());
   result.putInt("bytes"+k,n);
   if(n>0)try{
    Decision d=Decision.parse(prefix+new String(out,0,n,StandardCharsets.UTF_8));
    result.putString("action"+k,d.op()+" "+d.text()+" "+d.x()+","+d.y());
   }catch(Exception e){result.putString("action"+k,"invalid "+new String(out,0,n,StandardCharsets.UTF_8).replaceAll("(?s).*?</think(?:ing)?>",""));}
   sendStatus(k+2,result);
  }
 }
}
