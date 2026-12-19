package mx.local.lupa;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

// Puerta de entrada del widget, los accesos directos y el mosaico de ajustes rápidos: abre la barra flotante
// si el agente está activo; si no, la casa de tomo..
public class Atajo extends Activity {
 static final String ESCUCHAR="escuchar",BURBUJA="burbuja";
 protected void onCreate(Bundle b){
  super.onCreate(b);
  Intent i=getIntent();
  boolean escuchar=i.getBooleanExtra(ESCUCHAR,false);
  Agent agente=Agent.live;
  if(agente!=null&&agente.superficie!=null){
   if(i.getBooleanExtra(BURBUJA,false))agente.superficie.burbuja(true);
   else agente.superficie.abrir(escuchar);
  }else{
   startActivity(new Intent(this,Panel.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("listen",escuchar));
  }
  finish();
 }
}
