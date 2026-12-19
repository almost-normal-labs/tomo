package mx.local.lupa;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.*;

// Actividad de un píxel que existe solo mientras tomo. escucha: Android entrega el micrófono a la app que está
// al frente, no a un servicio. No tapa nada ni recibe toques; el globo flotante muestra el dictado.
public class Escucha extends Activity {
 static Escucha viva;
 final Voz voz=new Voz();

 static void iniciar(Context c){
  if(viva!=null)return;
  c.startActivity(new Intent(c,Escucha.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION));
 }
 static void detener(){if(viva!=null)viva.finish();}
 static boolean terminar(){
  if(viva!=null&&viva.voz.activa&&Voz.voiceReady(viva)){viva.voz.terminar();return true;}
  detener();return false;
 }

 protected void onCreate(Bundle b){
  super.onCreate(b);
  Window w=getWindow();
  // Sí recibe foco: sin una ventana enfocada, el gesto «Atrás» haría que Android la dé por colgada.
  w.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
  w.setLayout(1,1);w.setGravity(Gravity.TOP|Gravity.START);w.setDimAmount(0);
  viva=this;
 }
 protected void onResume(){
  super.onResume();
  if(voz.activa)return;
  if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
   // Pedir permiso necesita una ventana normal: lo hace la casa de tomo.
   Superficie s=superficie();if(s!=null)s.aviso("Dame permiso de micrófono desde la app.");
   finish();return;
  }
  Superficie s=superficie();
  if(s!=null)s.escuchando(true);
  voz.escuchar(this,new Voz.Oyente(){
   public void estado(String t){}
   public void parcial(String t){Superficie s=superficie();if(s!=null)s.dictado(t);}
   public void listo(String t){Superficie s=superficie();finish();if(s!=null)s.dictadoFinal(t);}
   public void fallo(String t){Superficie s=superficie();finish();if(s!=null){s.escuchando(false);s.aviso(t);}}
  });
 }
 Superficie superficie(){return Agent.live==null?null:Agent.live.superficie;}
 // «Atrás» deja de escuchar.
 @Override public void onBackPressed(){Superficie s=superficie();if(s!=null)s.plegar();else finish();}
 protected void onPause(){
  super.onPause();
  if(voz.activa){voz.detener();Superficie s=superficie();if(s!=null)s.escuchando(false);}
  if(!isFinishing())finish();
 }
 protected void onDestroy(){if(viva==this)viva=null;super.onDestroy();}
}
