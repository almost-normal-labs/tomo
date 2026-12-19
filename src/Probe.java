package mx.local.lupa;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.system.OsConstants;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

// Independent of accessibility and the user's screen. No action is dispatched.
final class Probe implements ServiceConnection {
 final Panel panel;
 final boolean cpu;
 android.app.Dialog dialog;
 long start;
 final Runnable timeout=()->finish("Tiempo agotado.");
 Probe(Panel p){panel=p;cpu=p.getSharedPreferences("sico",0).getBoolean("cpu",false);}
 void start(){
  start=SystemClock.elapsedRealtime();
  dialog=new Sello(panel).sheet("Prueba local",cpu?"Probando en CPU…":"Probando en la NPU…",
    Weights.modelName(panel)+" analiza una pantalla de batería inventada. No toca tu teléfono.",null,null,null,"Detener",this::close,false);
  dialog.setOnCancelListener(d->close());dialog.show();
  Panel.main.postDelayed(timeout,120000);
  if(!panel.bindService(new Intent(panel,cpu?Cpu.class:Inference.class),this,Context.BIND_AUTO_CREATE))
   finish("Servicio no disponible.");
 }
 public void onServiceDisconnected(ComponentName name){finish("El proceso se detuvo.");}
 public void onServiceConnected(ComponentName name,IBinder binder){
  if(panel.probe!=this)return;
  int w=480,h=1024;
  boolean detail=panel.getSharedPreferences("sico",0).getBoolean("detail",false);
  try(var mem=SharedMemory.create("demo",detail?w*h*3:300*640*3)){
   Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   Canvas c=new Canvas(image);c.drawColor(0xfff1f4f8);
   Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setTextSize(42);paint.setColor(0xff132036);
   c.drawText("Batería",24,105,paint);
   String[] labels={"73 % disponible","Estado: sin cargar","Ahorro de energía"};
   paint.setTextSize(26);
   for(int i=0;i<labels.length;i++){
    int y=170+i*108;paint.setColor(Color.WHITE);c.drawRoundRect(16,y,464,y+96,18,18,paint);
    paint.setColor(0xff132036);c.drawText(labels[i],44,y+58,paint);
   }
   if(!detail){w=300;h=640;Bitmap small=Bitmap.createScaledBitmap(image,w,h,true);image.recycle();image=small;}
   try{Mission.packRGB(image,mem);}finally{image.recycle();}
   mem.setProtect(OsConstants.PROT_READ);
   boolean mai=Weights.isMai(panel);
   String goal="Averigua cuánta batería me queda y dime si se está cargando.";
   String prompt,prefix="";
   if(mai){
    if(detail){prompt=Mission.maiPrompt(Mission.loadMaiSystem(panel),goal,"");}
    else{prompt=Mission.maiFastPrompt(goal,"");prefix=Mission.MAI_PREFILL;}
   }else{
    String system=Mission.loadSystem(panel);
    prompt=Mission.prompt(system,goal,"");
    if(!detail)prompt=Mission.fast(system,prompt);
   }
   Bundle data=new Bundle();data.putParcelable("image",mem);data.putInt("w",w);data.putInt("h",h);
   data.putString("prompt",prompt);
   int backendMode=cpu?0:panel.getSharedPreferences("sico",0).getInt("backendMode",1);
   Message msg=Message.obtain(null,Inference.MSG_STEP,backendMode,0);msg.setData(data);
   final String replyPre=prefix;
   msg.replyTo=new Messenger(new Handler(Looper.getMainLooper(),r->{
    if(panel.probe!=this)return true;
    Bundle result=r.getData();
    if(result.containsKey("error"))finish("Error "+result.getInt("error"));
    else{
     String description=Weights.modelName(panel)+" · "+Mission.mode(result)+"\n"+(SystemClock.elapsedRealtime()-start)+" ms incluida la carga";
     try{
      Decision d=Decision.parse(replyPre+result.getString("output"));
      finish(description+"\n\nResultado esperado: 73 %, sin cargar.\nRespuesta: "+(d.op().equals("answer")?d.text():"Propuso "+d.op()+". No se ejecutó."));
     }catch(Exception e){finish(description+"\nRespuesta sin acción válida.");}
    }
    return true;
   }));
   new Messenger(binder).send(msg);
  }catch(Exception e){finish("No se pudo preparar la prueba.");}
 }
 void finish(String result){
  if(panel.probe!=this)return;
  close();
  String msg=(cpu?"Prueba CPU":"Prueba Hexagon")+"\n"+result;
  panel.getSharedPreferences("sico",0).edit().putString("last",msg.split("\\n\\n",2)[0]).apply();
  new Sello(panel).sheet("Diagnóstico local",cpu?"Prueba en CPU":"Prueba en la NPU",result,null,null,null,"Cerrar",null,false).show();
 }
 void close(){
  if(panel.probe!=this)return;
  panel.probe=null;Panel.main.removeCallbacks(timeout);
  try{panel.unbindService(this);}catch(IllegalArgumentException ignored){}
  if(dialog!=null)dialog.dismiss();
 }
}
