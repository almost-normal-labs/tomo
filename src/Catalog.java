package mx.local.lupa;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.StatFs;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

// Catálogo verificado de modelos IA + voz (STT), detección automática de hardware y descarga en 1 toque.
final class Catalog {
 record Spec(String label,String url,File dest,long size,String sha256){}

 record Profile(String id,String title,String subtitle,String aiId,String aiName,String voiceId,String voiceName,long totalBytes,int minRamGb){}

 record DeviceInfo(int ramGb,long freeBytes,String soc,boolean hexagon,String recommendedId){
  String summary(){
   return soc+" · "+ramGb+" GB RAM · "+(hexagon?"NPU Snapdragon":"CPU")+" · "+fmtGb(freeBytes)+" libres";
  }
 }

 interface Listener{
  void onProgress(String label,long done,long total);
  void onDone(boolean ok,String message);
 }

 static final List<Profile> PROFILES=List.of(
  new Profile("potente","Potente","Máxima inteligencia y voz multilingüe (12+ GB RAM)",
   "mai8b","MAI-UI-8B","parakeet","Parakeet TDT v3",
   Weights.mai8Sizes[0]+Weights.mai8Sizes[1]+653312901L+11845274L+6355277L+93939L,12),
  new Profile("equilibrado","Equilibrado","IA ágil y voz de alta precisión (8 GB RAM)",
   "mai2b","MAI-UI-2B","parakeet","Parakeet TDT v3",
   Weights.mai2Sizes[0]+Weights.mai2Sizes[1]+653312901L+11845274L+6355277L+93939L,8),
  new Profile("ligero","Ligero","Menor peso y RAM, ideal para 6 GB o poco espacio",
   "mai2b","MAI-UI-2B","canary","Canary 180M Flash",
   Weights.mai2Sizes[0]+Weights.mai2Sizes[1]+132678643L+74437848L+53555L,6)
 );

 static DeviceInfo inspect(Context c){
  int ramGb=8;
  var am=c.getSystemService(ActivityManager.class);
  if(am!=null){
   ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();
   am.getMemoryInfo(mi);
   ramGb=(int)Math.max(4,Math.round(mi.totalMem/(1024.0*1024.0*1024.0)));
  }
  long freeBytes=0;
  try{
   StatFs sf=new StatFs(c.getNoBackupFilesDir().getPath());
   freeBytes=sf.getAvailableBytes();
  }catch(Throwable ignored){}
  String soc=Build.SOC_MODEL==null||Build.SOC_MODEL.isBlank()?Build.HARDWARE:Build.SOC_MODEL;
  String upper=soc.toUpperCase(Locale.ROOT);
  boolean hexagon=new File("/vendor/lib64/libcdsprpc.so").exists()
   ||upper.startsWith("SM")||upper.startsWith("QCS")||upper.startsWith("QCM")||upper.contains("SNAPDRAGON");
  String rec;
  if(ramGb>=11&&freeBytes>=7_000_000_000L)rec="potente";
  else if(ramGb>=7&&freeBytes>=3_200_000_000L)rec="equilibrado";
  else rec="ligero";
  return new DeviceInfo(ramGb,freeBytes,soc,hexagon,rec);
 }

 static boolean isInstalled(Context c,Profile p){
  boolean aiOk="mai8b".equals(p.aiId)?Weights.isMai8(c):Weights.isMai2(c);
  boolean vOk="parakeet".equals(p.voiceId)?Voz.parakeetReady(c):Voz.canaryReady(c);
  return aiOk&&vOk;
 }

 static List<Spec> filesFor(Context c,Profile p){
  List<Spec> out=new ArrayList<>();
  if("mai8b".equals(p.aiId)){
   out.add(new Spec("MAI-UI-8B (modelo)",
    "https://huggingface.co/mradermacher/MAI-UI-8B-i1-GGUF/resolve/main/MAI-UI-8B.i1-Q4_0.gguf?download=true",
    Weights.mai8File(c,0),Weights.mai8Sizes[0],Weights.mai8Hashes[0]));
   out.add(new Spec("MAI-UI-8B (visión)",
    "https://huggingface.co/mradermacher/MAI-UI-8B-GGUF/resolve/main/MAI-UI-8B.mmproj-Q8_0.gguf?download=true",
    Weights.mai8File(c,1),Weights.mai8Sizes[1],Weights.mai8Hashes[1]));
  }else{
   out.add(new Spec("MAI-UI-2B (modelo)",
    "https://huggingface.co/mradermacher/MAI-UI-2B-i1-GGUF/resolve/main/MAI-UI-2B.i1-Q4_0.gguf?download=true",
    Weights.mai2File(c,0),Weights.mai2Sizes[0],Weights.mai2Hashes[0]));
   out.add(new Spec("MAI-UI-2B (visión)",
    "https://huggingface.co/mradermacher/MAI-UI-2B-GGUF/resolve/main/MAI-UI-2B.mmproj-Q8_0.gguf?download=true",
    Weights.mai2File(c,1),Weights.mai2Sizes[1],Weights.mai2Hashes[1]));
  }
  if("parakeet".equals(p.voiceId)){
   File d=Voz.parakeetDir(c);
   String base="https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/";
   out.add(new Spec("Parakeet v3 (encoder)",base+"encoder.int8.onnx?download=true",
    new File(d,"encoder.int8.onnx"),653312901L,"269c3819b33395c9a85b68afa6378d76cb52ccb2f38cb9e657285c23e0a1ebe8"));
   out.add(new Spec("Parakeet v3 (decoder)",base+"decoder.int8.onnx?download=true",
    new File(d,"decoder.int8.onnx"),11845274L,"0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5"));
   out.add(new Spec("Parakeet v3 (joiner)",base+"joiner.int8.onnx?download=true",
    new File(d,"joiner.int8.onnx"),6355277L,"cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98"));
   out.add(new Spec("Parakeet v3 (tokens)",base+"tokens.txt?download=true",
    new File(d,"tokens.txt"),93939L,null));
  }else{
   File d=Voz.canaryDir(c);
   String base="https://huggingface.co/csukuangfj/sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8/resolve/main/";
   out.add(new Spec("Canary 180M (encoder)",base+"encoder.int8.onnx?download=true",
    new File(d,"encoder.int8.onnx"),132678643L,"7a75b4e2a5857a6dcc0819503bbe3fad66943db4a3ccf21d3f27c633667d303f"));
   out.add(new Spec("Canary 180M (decoder)",base+"decoder.int8.onnx?download=true",
    new File(d,"decoder.int8.onnx"),74437848L,"e41a2ab9c0c2fe81a1e8ade5a45fb02a74bc4db7d1f91b89a54a25e2cf79cba2"));
   out.add(new Spec("Canary 180M (tokens)",base+"tokens.txt?download=true",
    new File(d,"tokens.txt"),53555L,null));
  }
  return out;
 }

 static String fmtGb(long bytes){
  if(bytes>=1_000_000_000L)return String.format(Locale.forLanguageTag("es-MX"),"%.2f GB",bytes/(1024.0*1024.0*1024.0));
  return String.format(Locale.forLanguageTag("es-MX"),"%.0f MB",bytes/(1024.0*1024.0));
 }

 static void downloadProfile(Context c,Profile p,AtomicBoolean cancelled,Listener listener){
  Context app=c.getApplicationContext();
  List<Spec> specs=filesFor(app,p);
  long total=0,already=0;
  for(Spec s:specs){
   total+=s.size;
   if(s.dest.isFile()&&s.dest.length()==s.size)already+=s.size;
  }
  long need=total-already;
  if(need>0){
   long free=inspect(app).freeBytes;
   if(free>0&&free<need+250_000_000L){
    Panel.main.post(()->listener.onDone(false,"Necesitas al menos "+fmtGb(need+250_000_000L)+" libres."));
    return;
   }
  }
  long done=already;
  try{
   for(Spec s:specs){
    if(cancelled.get()){Panel.main.post(()->listener.onDone(false,"Descarga cancelada."));return;}
    if(s.dest.isFile()&&s.dest.length()==s.size)continue;
    final long baseDone=done,allTotal=total;
    Panel.main.post(()->listener.onProgress("Descargando "+s.label+"…",baseDone,allTotal));
    downloadVerified(s,cancelled,fileBytes->{
     long cur=baseDone+fileBytes;
     Panel.main.post(()->listener.onProgress("Descargando "+s.label+"…",cur,allTotal));
    });
    done+=s.size;
   }
   Weights.cleanUnusedAi(app,p.aiId);
   Voz.cleanUnusedVoice(app,p.voiceId);
   Panel.main.post(()->listener.onDone(true,p.aiName+" y "+p.voiceName+" listos."));
  }catch(InterruptedIOException e){
   Panel.main.post(()->listener.onDone(false,"Descarga cancelada."));
  }catch(Exception e){
   String msg=e.getMessage();
   Panel.main.post(()->listener.onDone(false,msg!=null&&!msg.isBlank()?msg:"Error de red o archivo dañado. Intenta de nuevo."));
  }
 }

 private interface ByteProgress{void onBytes(long n);}

 private static void downloadVerified(Spec s,AtomicBoolean cancelled,ByteProgress cb)throws Exception{
  File parent=s.dest.getParentFile();
  if(parent!=null)parent.mkdirs();
  File tmp=new File(s.dest.getPath()+".part");
  HttpURLConnection conn=openFollow(s.url);
  try{
   int code=conn.getResponseCode();
   if(code!=200)throw new IOException("El servidor respondió HTTP "+code+".");
   MessageDigest md=s.sha256!=null?MessageDigest.getInstance("SHA-256"):null;
   long got=0,lastEmit=0;
   try(InputStream in=new BufferedInputStream(conn.getInputStream(),131072);
       OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp),131072)){
    byte[] buf=new byte[131072];
    for(int n;(n=in.read(buf))!=-1;){
     if(cancelled.get())throw new InterruptedIOException();
     got+=n;
     if(got>s.size)throw new IOException("Tamaño inesperado en "+s.label+".");
     if(md!=null)md.update(buf,0,n);
     out.write(buf,0,n);
     if(got-lastEmit>=524288){lastEmit=got;cb.onBytes(got);}
    }
   }
   if(got!=s.size)throw new IOException("Descarga incompleta en "+s.label+".");
   if(md!=null){
    StringBuilder hex=new StringBuilder(64);
    for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
    if(!s.sha256.contentEquals(hex))throw new IOException("Verificación SHA-256 fallida en "+s.label+".");
   }
   if(s.dest.exists())s.dest.delete();
   if(!tmp.renameTo(s.dest))throw new IOException("No se pudo guardar "+s.label+".");
   cb.onBytes(got);
  }catch(Exception e){
   tmp.delete();
   throw e;
  }finally{
   conn.disconnect();
  }
 }

 private static HttpURLConnection openFollow(String url)throws IOException{
  String cur=url;
  for(int hop=0;hop<6;hop++){
   HttpURLConnection c=(HttpURLConnection)new URL(cur).openConnection();
   c.setInstanceFollowRedirects(false);
   c.setConnectTimeout(15000);
   c.setReadTimeout(30000);
   c.setRequestProperty("User-Agent","tomo-android/0.5");
   int code=c.getResponseCode();
   if(code==301||code==302||code==303||code==307||code==308){
    String loc=c.getHeaderField("Location");
    c.disconnect();
    if(loc==null||loc.isBlank())throw new IOException("Redirección inválida.");
    cur=new URL(new URL(cur),loc).toString();
    continue;
   }
   return c;
  }
  throw new IOException("Demasiadas redirecciones.");
 }
}
