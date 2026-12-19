package mx.local.lupa;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

// Widget de pantalla de inicio: una barra de tinta con el orbe. Tocarla abre la barra para escribir;
// el micrófono abre la barra escuchando.
public class Widget extends AppWidgetProvider {
 public void onUpdate(Context c,AppWidgetManager m,int[] ids){
  int layout=c.getResources().getIdentifier("widget","layout",c.getPackageName());
  int raiz=c.getResources().getIdentifier("widget_raiz","id",c.getPackageName());
  int mic=c.getResources().getIdentifier("widget_mic","id",c.getPackageName());
  for(int id:ids){
   RemoteViews v=new RemoteViews(c.getPackageName(),layout);
   v.setImageViewResource(c.getResources().getIdentifier("widget_mascota","id",c.getPackageName()),
    c.getResources().getIdentifier(Mascota.elegida(c)==Mascota.FANTASMITA?"ic_fantasmita":"ic_tomo","drawable",c.getPackageName()));
   v.setOnClickPendingIntent(raiz,abrir(c,false));
   v.setOnClickPendingIntent(mic,abrir(c,true));
   m.updateAppWidget(id,v);
  }
 }
 static void refrescar(Context c){
  AppWidgetManager m=AppWidgetManager.getInstance(c);
  new Widget().onUpdate(c,m,m.getAppWidgetIds(new ComponentName(c,Widget.class)));
 }
 static PendingIntent abrir(Context c,boolean escuchar){
  Intent i=new Intent(c,Atajo.class).putExtra(Atajo.ESCUCHAR,escuchar).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION);
  return PendingIntent.getActivity(c,escuchar?2:3,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
}
