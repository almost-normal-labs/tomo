package mx.local.lupa;
import android.app.PendingIntent;
import android.content.Intent;
// Mosaico de ajustes rápidos: abre la barra flotante escuchando.
public class Tile extends android.service.quicksettings.TileService {
 public void onClick(){
  if(isLocked()) return;
  Intent i=new Intent(this,Atajo.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(Atajo.ESCUCHAR,true);
  startActivityAndCollapse(PendingIntent.getActivity(this,1,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
 }
}
