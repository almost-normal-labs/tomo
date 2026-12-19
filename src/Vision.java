package mx.local.lupa;
import android.content.Context;
import android.graphics.*;
import com.googlecode.tesseract.android.*;
final class Vision {
 record Reading(String text,Rect hit){}
 private static final Object LOCK=new Object();
 private static TessBaseAPI cached;
 private static final Runnable release=()->Panel.imageWorker.execute(()->{
  synchronized(LOCK){if(cached!=null){cached.recycle();cached=null;}}
 });
 static Reading read(Context c,Bitmap hw,String target)throws Exception{
  Panel.unpack(c,"tessdata");
  boolean copied=hw.getConfig()!=Bitmap.Config.ARGB_8888;
  Bitmap image=copied?hw.copy(Bitmap.Config.ARGB_8888,false):hw;
  String normTarget=target==null?null:Plan.norm(target);
  try{
   synchronized(LOCK){
    Panel.main.removeCallbacks(release);
    if(cached==null){
     TessBaseAPI api=new TessBaseAPI();
     if(!api.init(c.getFilesDir().getPath(),"spa")){api.recycle();throw new IllegalStateException();}
     api.setPageSegMode(11);
     cached=api;
    }
    try{
     cached.setImage(image);
     String text=cached.getUTF8Text();
     Rect hit=null;
     if(normTarget!=null){
      ResultIterator it=cached.getResultIterator();
      if(it!=null)try{
       it.begin();
       do{
        String line=it.getUTF8Text(2);
        if(line!=null&&Plan.norm(line).equals(normTarget)){
         if(hit!=null||it.confidence(2)<85){hit=null;break;}
         hit=it.getBoundingRect(2);
        }
       }while(it.next(2));
      }finally{it.delete();}
     }
     cached.clear();
     Panel.main.postDelayed(release,60000);
     return new Reading(text==null?"":text,hit);
    }catch(RuntimeException|LinkageError e){
     if(cached!=null){cached.recycle();cached=null;}
     throw e;
    }
   }
  }finally{if(copied)image.recycle();}
 }
}
