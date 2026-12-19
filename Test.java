package mx.local.lupa;
public class Test {
 public static void main(String[] args){
  assert Plan.parse("Abre Ajustes y busca batería").size()==2;
  assert Plan.parse("¿Puedes buscar batería en Ajustes?").equals(Plan.parse("Abre Ajustes y busca batería"));
  assert Plan.parse("abre ajustes y encuentra pantalla").get(1).op().equals("find");
  assert Plan.parse("Por favor abre la cámara").get(0).arg().equals("cámara");
  assert Plan.parse("escribe Sol y Luna").get(0).arg().equals("Sol y Luna");
  assert Plan.parse("toca el botón Atrás").get(0).arg().equals("Atrás");
  assert Plan.parse("baja; sube; atrás").size()==3;
  assert Plan.alias("guasap").equals("whatsapp");
  assert Plan.alias("Clock").equals("reloj");
  assert Plan.english("batería").equals("Battery");
  assert Plan.english("texto privado").equals("texto privado");
  assert Router.query("¿Averigua cuánta batería me queda y dime si se está cargando?").equals("battery");
  assert Router.query("¿Cuánto espacio libre me queda?").equals("storage");
  assert Router.query("Averigua qué aplicación usa más batería").isEmpty();
  assert Router.route("Abre Ajustes y dime si ves Bluetooth").get(1).op().equals("vision");
  assert Router.route("Llévame a la configuración de pantalla").get(0).arg().equals("pantalla");
  assert Router.navigation("com.android.settings","Battery");
  assert Router.navigation("com.whatsapp","Buscar");
  for(String name:new String[]{"Enviar","Delete","Pagar","Compartir","Confirmar","Buy now","Battery saver","Activar","Wi-Fi","Allow","Buscar y borrar",""})
   assert !Router.navigation("com.android.settings",name);
  assert !Router.navigation("unknown.app","Search");
  assert Plan.parse("¿Qué hay en pantalla?").get(0).op().equals("read");
  for(String bad:new String[]{"","borra todo","abre","atrás;xyz","baja;baja;baja;baja;baja;baja;baja"}){
   try{Plan.parse(bad);throw new AssertionError(bad);}catch(IllegalArgumentException ok){}
  }
  // Solo lo delicado pide permiso.
  for(String b:new String[]{"Enviar","Pagar $250","Delete","Eliminar","Buy now","Llamar","Desinstalar","Confirmar","Allow","Cerrar sesión"})assert Riesgo.toque(b,""):b;
  for(String b:new String[]{"Battery","Sound & vibration","Wi-Fi","Buscar","Siguiente","OK","Compartir","Historial de pagos","Nueva nota","Llamadas","Juan: ya te mandé lo que había que enviar ayer por la tarde"})assert !Riesgo.toque(b,""):b;
  assert Riesgo.toque("Aceptar","¿Eliminar esta alarma?\nCancelar\nAceptar");
  assert !Riesgo.toque("Aceptar","Elige un color\nAceptar");
  assert Riesgo.toque("","Total $90\nPagar");
  assert !Riesgo.toque("","Fotos\nÁlbumes");
  assert Riesgo.intro("com.whatsapp","Mensaje","");
  assert !Riesgo.intro("com.whatsapp","Buscar","");
  assert !Riesgo.intro("com.android.chrome","Buscar o escribir URL","");
  // Equivalencia exacta de Plan.norm() frente a NFD + regex y nuevos atajos seguros.
  for(String sample:new String[]{"","   ","Batería 73 %","¿Árbol, Ñandú y pingüino!","Wi-Fi / Bluetooth_5.3","   MÚLTIPLES   espacios\t\nAQUÍ  ","123-abc"}){
   String expected=java.text.Normalizer.normalize(sample.toLowerCase(java.util.Locale.ROOT),java.text.Normalizer.Form.NFD)
     .replaceAll("\\p{M}","").replaceAll("[^a-z0-9]+"," ").trim();
   assert Plan.norm(sample).equals(expected):sample+" -> "+Plan.norm(sample)+" != "+expected;
  }
  assert Router.route("Abre las notificaciones").get(0).arg().equals("notificaciones");
  assert Router.route("Llévame a la configuración de accesibilidad").get(0).arg().equals("accesibilidad");
  assert Router.route("Abre los ajustes de ubicación").get(0).arg().equals("ubicacion");
  assert Router.route("Abre acerca del teléfono").get(0).arg().equals("acerca del telefono");
  assert Router.query("Sube el volumen").equals("vol_up");
  assert Router.query("¿A cuánto está el brillo?").equals("brightness");
  assert Router.query("¿Está activado el Bluetooth?").equals("bt_state");
  assert Router.query("¿Está encendido el Wi-Fi?").equals("wifi_state");
  assert Riesgo.toque("uno dos tres cuatro cinco seis eliminar",""):"7 words flagged";
  assert !Riesgo.toque("uno dos tres cuatro cinco seis siete eliminar",""):"8 words uses first 3";
  // Búsquedas abiertas / multi-paso y atajos nativos de búsqueda directa (YouTube, Maps, Play Store, Web).
  assert Router.route("Busca el mejor video de Luisito Comunica").equals(java.util.List.of(new Plan.Step("vision","Busca el mejor video de Luisito Comunica")));
  var yt=Router.route("Ve a YouTube y busca el mejor video de MrBeast");
  assert yt.size()==2&&yt.get(0).op().equals("app_search")&&yt.get(0).arg().equals("youtube\nMrBeast")&&yt.get(1).op().equals("vision"):yt;
  var yt2=Router.route("Abre YouTube y pon el video más popular de Veritasium");
  assert yt2.size()==2&&yt2.get(0).op().equals("app_search")&&yt2.get(0).arg().equals("youtube\nVeritasium")&&yt2.get(1).op().equals("vision"):yt2;
  var ytSimple=Router.route("Busca tutoriales de guitarra en YouTube");
  assert ytSimple.size()==1&&ytSimple.get(0).op().equals("app_search")&&ytSimple.get(0).arg().equals("youtube\ntutoriales de guitarra"):ytSimple;
  var maps=Router.route("Busca tacos cerca en Maps");
  assert maps.size()==1&&maps.get(0).op().equals("app_search")&&maps.get(0).arg().equals("maps\ntacos cerca"):maps;
  var spot=Router.route("Pon música de Daft Punk en Spotify");
  assert spot.size()==1&&spot.get(0).op().equals("app_search")&&spot.get(0).arg().equals("spotify\nDaft Punk"):spot;
  var tmr=Router.route("Pon un temporizador de 5 minutos");
  assert tmr.size()==1&&tmr.get(0).op().equals("timer")&&tmr.get(0).arg().equals("300"):tmr;
  var alm=Router.route("Pon una alarma a las 7 30 pm");
  assert alm.size()==1&&alm.get(0).op().equals("alarm")&&alm.get(0).arg().equals("19:30"):alm;
  assert Router.query("Pon el volumen al 50%").equals("vol_pct:50");
  assert Router.query("Sube el volumen al máximo").equals("vol_pct:100");
  assert Router.query("Pausa la música").equals("media_pause");
  assert Router.query("Siguiente canción").equals("media_next");
  assert Router.query("Canción anterior").equals("media_prev");
  var nav=Router.route("Cómo llegar al Aeropuerto Benito Juárez");
  assert nav.size()==1&&nav.get(0).op().equals("nav_maps")&&nav.get(0).arg().equals("Aeropuerto Benito Juárez"):nav;
  var url=Router.route("Abre wikipedia.org");
  assert url.size()==1&&url.get(0).op().equals("open_url")&&url.get(0).arg().equals("https://wikipedia.org"):url;
  var inYt=Router.inAppShortcut("com.google.android.youtube","Busca el mejor video de Luisito Comunica");
  assert inYt!=null&&inYt.size()==2&&inYt.get(0).op().equals("app_search")&&inYt.get(0).arg().equals("youtube\nLuisito Comunica")&&inYt.get(1).op().equals("vision"):inYt;
  var inYtSimple=Router.inAppShortcut("com.google.android.youtube","Busca tutoriales de piano");
  assert inYtSimple!=null&&inYtSimple.size()==1&&inYtSimple.get(0).op().equals("app_search"):inYtSimple;
  assert Router.inAppShortcut("com.whatsapp","Busca a Juan")==null;
  // Regresión R_FILLER_QUERY: nunca mutilar palabras reales ni cortar "del"/"de"/"video".
  assert Router.cleanSearchQuery("Depeche Mode").equals("Depeche Mode"):Router.cleanSearchQuery("Depeche Mode");
  assert Router.cleanSearchQuery("Del Toro").equals("Del Toro"):Router.cleanSearchQuery("Del Toro");
  assert Router.cleanSearchQuery("Videojuegos").equals("Videojuegos"):Router.cleanSearchQuery("Videojuegos");
  assert Router.cleanSearchQuery("videos de jazz").equals("jazz"):Router.cleanSearchQuery("videos de jazz");
  assert Router.cleanSearchQuery("el mejor video del mundo").equals("mundo"):Router.cleanSearchQuery("el mejor video del mundo");
  assert Router.cleanSearchQuery("el mejor video de Luisito Comunica").equals("Luisito Comunica"):Router.cleanSearchQuery("el mejor video de Luisito Comunica");
  // Manos libres: palabra de activación «Tomo» y confirmación por voz.
  assert Router.extractCommand("Tomo, sube el volumen",false).equals("sube el volumen");
  assert Router.extractCommand("Oye tomo abre WhatsApp",false).equals("abre WhatsApp");
  assert Router.extractCommand("Tomo",false).equals("__WAKE__");
  assert Router.extractCommand("conversación cualquiera",false)==null;
  assert Router.extractCommand("baja el brillo",true).equals("baja el brillo");
  assert Router.matchConfirm("Sí, hazlo.")==1;
  assert Router.matchConfirm("No, cancela")==-1;
  assert Router.matchConfirm("hola")==0;
  assert Router.route("Abre Ajustes y busca batería").size()==2&&Router.route("Abre Ajustes y busca batería").get(1).op().equals("search");
  System.out.println("OK");
 }
}
