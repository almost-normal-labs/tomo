package mx.local.lupa;
import android.app.Service;
import android.content.Intent;
import android.os.*;
import com.sun.jna.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class Inference extends Service {
 static final int MSG_STEP=0,MSG_WARM=1,MSG_TRIM_VISION=2;
 public interface Bridge extends Library {
  int lupa_load(String model,String projector,int htp);
  int lupa_warm(String prefix);
  int lupa_trim_vision();
  int lupa_observed();
  int lupa_timing(int idx);
  int lupa_step(String prompt,Pointer rgb,int w,int h,byte[] out,int cap);
 }
 private Bridge bridge;
 private int backend=-10;
 private int requestedMode=1;
 private Messenger inbox;
 private final byte[] out=new byte[32768];
 public IBinder onBind(Intent intent){
  HandlerThread thread=new HandlerThread("Sico");
  thread.start();
  inbox=new Messenger(new Handler(thread.getLooper(),this::handle));
  return inbox.getBinder();
 }
 public boolean onUnbind(Intent i){
  android.os.Process.killProcess(android.os.Process.myPid());
  return false;
 }
 private void ensureLoaded(int htp){
  if(bridge==null)bridge=Native.load("lupa",Bridge.class);
  if(backend<0||requestedMode!=htp){
   requestedMode=htp;
   backend=bridge.lupa_load(Weights.file(this,0).getPath(),Weights.file(this,1).getPath(),htp);
  }
 }
 boolean handle(Message msg){
  Bundle data=msg.getData();
  if(msg.what==MSG_TRIM_VISION){
   try{if(bridge!=null&&backend>=0)bridge.lupa_trim_vision();}catch(Throwable ignored){}
   return true;
  }
  if(msg.what==MSG_WARM){
   try{
    ensureLoaded(msg.arg1);
    if(backend>=0){
     String prefix=data.getString("prefix");
     if(prefix!=null&&!prefix.isEmpty())bridge.lupa_warm(prefix);
    }
   }catch(Throwable ignored){}
   return true;
  }
  Message reply=Message.obtain();
  Bundle result=new Bundle();
  try(SharedMemory mem=data.getParcelable("image",SharedMemory.class)){
   ensureLoaded(msg.arg1);
   if(backend<0)throw new IllegalStateException();
   int w=data.getInt("w"),h=data.getInt("h");
   boolean text=mem==null&&w==0&&h==0;
   if(!text&&(w<1||h<1||w>1536||h>1536||mem.getSize()!=w*h*3))throw new IllegalArgumentException();
   ByteBuffer rgb=text?null:mem.mapReadOnly();
   try{
    int len=bridge.lupa_step(data.getString("prompt"),text?null:Native.getDirectBufferPointer(rgb),w,h,out,out.length);
    if(bridge.lupa_observed()!=0)result.putBoolean("matmul",true);
    if(len<=0){result.putInt("error",len);throw new IllegalStateException();}
    result.putString("output",new String(out,0,len,StandardCharsets.UTF_8));
   }finally{if(rgb!=null)SharedMemory.unmap(rgb);}
  }catch(Throwable failure){
   if(!result.containsKey("error"))result.putInt("error",backend<0?backend:-11);
  }
  result.putInt("backend",backend);
  result.putInt("backendMode",requestedMode);
  reply.setData(result);
  if(msg.replyTo!=null)try{msg.replyTo.send(reply);}catch(RemoteException ignored){}
  return true;
 }
}
