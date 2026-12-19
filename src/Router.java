package mx.local.lupa;

import java.util.*;
import java.util.regex.*;
import static mx.local.lupa.Plan.*;

// Match the whole request. Never silently drop a second goal or rewrite dictation.
final class Router {
 static final Pattern Q_PREFIX=Pattern.compile("^(?:por favor )?(?:puedes |podrias |quiero saber |necesito saber )?(?:averigua |dime |muestrame |consulta |revisa )?");
 static final Pattern Q_BATTERY=Pattern.compile("(?:(?:cuanta|que porcentaje de|el porcentaje de|el nivel de|el estado de) (?:la |mi )?bateria(?: (?:me )?(?:queda|tengo|tiene|hay)(?: (?:en )?(?:mi |el )?(?:movil|telefono))?)?|(?:cuanto|que porcentaje) (?:me )?queda de bateria|bateria restante)(?: y (?:dime )?si (?:se )?esta cargando)?|(?:si )?(?:se )?esta cargando(?: (?:el |mi )?telefono)?");
 static final Pattern Q_STORAGE=Pattern.compile("(?:(?:cuanto|que) (?:espacio|almacenamiento)(?: (?:de almacenamiento|interno))?(?: (?:libre|disponible))?(?: (?:me )?(?:queda|tengo|hay))(?: (?:libre|disponible))?(?: en (?:el |mi )?(?:telefono|movil))?|(?:espacio|almacenamiento) (?:libre|disponible))");
 static final Pattern Q_TIME=Pattern.compile("que hora es|la hora(?: actual)?|hora actual");
 static final Pattern Q_DATE=Pattern.compile("que (?:dia|fecha) es hoy|la fecha de hoy|fecha de hoy");
 static final Pattern Q_VOL_GET=Pattern.compile("(?:a )?(?:cuanto|que nivel) (?:esta|tiene) el volumen|nivel de volumen|volumen actual");
 static final Pattern Q_VOL_UP=Pattern.compile("sube(?:le)? el volumen|mas volumen|aumenta(?:r)? el volumen");
 static final Pattern Q_VOL_DOWN=Pattern.compile("baja(?:le)? el volumen|menos volumen|reduce el volumen");
 static final Pattern Q_VOL_MUTE=Pattern.compile("silencia(?:r)?(?: el volumen| el telefono)?|pon(?:lo)? en silencio|quita el volumen|mute");
 static final Pattern Q_VOL_MAX=Pattern.compile("(?:pon(?:le)?|sube(?:le)?) el volumen al (?:maximo|100|cien)|volumen al (?:maximo|100|cien)");
 static final Pattern Q_VOL_PCT=Pattern.compile("(?:pon(?:le)?|ajusta) el volumen al? (\\d{1,3})(?: por ciento)?");
 static final Pattern Q_BRIGHT=Pattern.compile("(?:a )?(?:cuanto|que nivel) (?:esta|tiene) el brillo|nivel de brillo|brillo actual");
 static final Pattern Q_CONN=Pattern.compile("(?:esta )?(?:activado|encendido|prendido|conectado) el (?:wifi|wi fi|bluetooth|modo avion)|estado del? (?:wifi|wi fi|bluetooth|modo avion)");
 static final Pattern Q_MEDIA_PAUSE=Pattern.compile("pausa(?:r)?(?: la musica| el video| la reproduccion)?|deten(?:er)? la musica");
 static final Pattern Q_MEDIA_PLAY=Pattern.compile("(?:reanuda|continua)(?: la musica| el video)?|play");
 static final Pattern Q_MEDIA_NEXT=Pattern.compile("siguiente cancion|cambia(?:r)? de cancion|pasa(?:r)? de cancion");
 static final Pattern Q_MEDIA_PREV=Pattern.compile("cancion anterior|regresa(?:r)? la cancion|vuelve a la cancion anterior");
 static final Pattern R_SETTINGS=Pattern.compile("(?:por favor )?(?:abre|muestrame|llevame a|ve a|quiero ver|entra en) (?:los ajustes de |la configuracion de |el apartado de )?(?:la |el |las |los )?(bateria|pantalla|almacenamiento|bluetooth|wifi|wi fi|sonido|ajustes|configuracion|accesibilidad|notificaciones|aplicaciones|apps|ubicacion|gps|seguridad|fecha y hora|acerca del telefono)");
 static final Pattern R_NAV_MAPS=Pattern.compile("(?iu)^(?:por favor )?(?:como llegar|cómo llegar|llevame|llévame|ruta|navega|ir) (?:al|a) (.+)$");
 static final Pattern R_OPEN_URL=Pattern.compile("(?iu)^(?:por favor )?(?:abre|ve a|entra a|entra en) (?:https?://)?([a-z0-9-]+\\.(?:com|org|net|mx|es|io|dev|ai|edu|gov|tv)(?:/[^\\s]*)?)$");
 static final Pattern R_TIMER=Pattern.compile("^(?:por favor )?(?:pon|pone|ponme|crea|inicia|programa) (?:un )?(?:temporizador|timer|cuenta regresiva) (?:de |por )?(\\d{1,3}) (segundos?|minutos?|horas?)$");
 static final Pattern R_ALARM=Pattern.compile("^(?:por favor )?(?:pon|pone|ponme|crea|programa) (?:una )?alarma (?:a las |para las )?(\\d{1,2})(?: (\\d{2}))?(?: (am|pm|de la manana|de la tarde|de la noche))?$");
 static final Pattern R_OPEN_THEN=Pattern.compile("(?iu)^(?:por favor )?(?:abre|inicia|entra en|entra a|ve a) (.{1,48}?) (?:y|para) (?:luego |después )?(.+)$");
 static final Pattern R_SEARCH_IN_APP=Pattern.compile("(?iu)^(?:por favor )?(?:puedes |podrías )?(?:busca|búscame|buscar|pon|ponme|reproduce) (.+?) en (?:la app de |la app |el |la )?(youtube|you tube|maps|google maps|play store|google play|chrome|google|spotify)$");
 static final Pattern R_SEARCH_VERB=Pattern.compile("(?iu)^(?:busca|búscame|buscar|pon|ponme|reproduce)\\s+(.+)$");
 static final Pattern R_FILLER_QUERY=Pattern.compile("(?iu)^(?:(?:el|la|los|las|un|una)\\s+)?(?:(?:mejor(?:es)?|m[aá]s\\s+popular(?:es)?|m[aá]s\\s+vist[oa]s?|[uú]ltim[oa]s?|nuev[oa]s?)\\s+)?(?:videos?|v[ií]deos?|canci[oó]n|canciones|m[uú]sica|canal|cap[ií]tulo|episodio)(?:\\s+(?:m[aá]s\\s+popular(?:es)?|m[aá]s\\s+vist[oa]s?))?\\s+(?:sobre|acerca\\s+de|del|de)\\s+");
 static final Pattern R_SIMPLE_VERBS=Pattern.compile("(?iu)^(?:toca|pulsa|busca|escribe|lee|encuentra|localiza|abre|baja|sube|regresa)(?: .*)?$");
 static final Pattern R_LEAD_APP=Pattern.compile("(?iu)^(?:la app |la aplicación |la |el )");
 static final Pattern R_COMPOUND=Pattern.compile(".* (?:y luego|y dime|y revisa|y envia|y manda|y borra|y cambia|para que|y despues|y abre|y selecciona|y pon|y reproduce|y elige) .*");
 static final Pattern R_OPEN_ENDED=Pattern.compile(".*\\b(?:mejor|mejores|peor|mas popular|mas visto|mas vistos|mas reciente|ultimo|ultima|recomienda|elige|escoge|reproduce|ponme|video|videos|cancion|musica|resumen|resume|explica|compara|cual es|cuanto|donde|como|por que|quien|algun|alguno|alguna)\\b.*");
 static final Pattern NAV_LABEL=Pattern.compile("[\\p{L}\\p{M}0-9 &íÍ-]+");
 static final Pattern WAKE_PAT=Pattern.compile("(?iu)^(?:(?:oye|hey|ey|hola|ok|okay|por favor)[,\\s]+)*(?:tomo|tom[oó]|tomos)\\b[,:.!?\\s]*");
 static final Pattern YES_PAT=Pattern.compile("(?iu)^(?:s[ií]|claro|dale|hazlo|confirma(?:r)?|acepta(?:r)?|ok|okay|adelante|por favor|s[ií][,\\s]+(?:hazlo|confirma|dale))$");
 static final Pattern NO_PAT=Pattern.compile("(?iu)^(?:no|cancela(?:r)?|detente|deten(?:er)?|para|olv[ií]dalo|mejor no|no[,\\s]+(?:gracias|cancela))$");

 static String extractCommand(String raw,boolean followUp){
  if(raw==null)return null;
  String s=raw.strip();
  if(s.isEmpty())return null;
  Matcher m=WAKE_PAT.matcher(s);
  if(m.find()){
   String rest=s.substring(m.end()).strip();
   return rest.isEmpty()?"__WAKE__":rest;
  }
  if(followUp)return s;
  return null;
 }
 static int matchConfirm(String raw){
  if(raw==null)return 0;
  String s=raw.replaceAll("[.!?¿¡]+$","").strip();
  if(YES_PAT.matcher(s).matches())return 1;
  if(NO_PAT.matcher(s).matches())return -1;
  return 0;
 }
 static final Set<String> SETTINGS_NAV=Set.of("battery","bateria","display","pantalla","connections","conexiones","storage","almacenamiento","accessibility","accesibilidad","sounds and vibration","sonidos y vibracion","notifications","notificaciones","device care","cuidado del dispositivo","apps","aplicaciones","about phone","acerca del telefono","general management","administracion general","security and privacy","seguridad y privacidad","advanced features","funciones avanzadas");
 static final Set<String> NAV_PKGS=Set.of("com.android.settings","com.samsung.android.lool","com.sec.android.app.myfiles","com.sec.android.gallery3d","com.sec.android.app.clockpackage","com.samsung.android.calendar","com.samsung.android.app.notes","com.google.android.youtube","com.google.android.apps.photos","com.whatsapp","com.google.android.gm","com.android.chrome","com.sec.android.app.sbrowser","com.google.android.apps.maps","com.samsung.android.contacts","com.google.android.contacts");
 static final Set<String> NAV_WORDS=Set.of("buscar","search","atras","back","navigate up","subir","home","inicio","biblioteca","library","albumes","albums","fotos","photos","archivos recientes","recent files","chats","carpetas","folders","categorias","categories","ajustes","settings","alarm","alarma","world clock","reloj mundial","stopwatch","cronometro","timer","temporizador","battery activity","actividad de bateria","ver todo","see all","explorar","explore");

 static String query(String raw){
  String n=Q_PREFIX.matcher(norm(raw)).replaceFirst("");
  if(Q_BATTERY.matcher(n).matches())return "battery";
  if(Q_STORAGE.matcher(n).matches())return "storage";
  if(Q_TIME.matcher(n).matches())return "time";
  if(Q_DATE.matcher(n).matches())return "date";
  if(Q_VOL_GET.matcher(n).matches())return "vol_get";
  if(Q_VOL_UP.matcher(n).matches())return "vol_up";
  if(Q_VOL_DOWN.matcher(n).matches())return "vol_down";
  if(Q_VOL_MUTE.matcher(n).matches())return "vol_mute";
  if(Q_VOL_MAX.matcher(n).matches())return "vol_pct:100";
  Matcher vp=Q_VOL_PCT.matcher(n);
  if(vp.matches()){
   int pct=Math.min(100,Integer.parseInt(vp.group(1)));
   return "vol_pct:"+pct;
  }
  if(Q_BRIGHT.matcher(n).matches())return "brightness";
  if(Q_CONN.matcher(n).matches()){
   if(n.contains("bluetooth"))return "bt_state";
   if(n.contains("avion"))return "airplane_state";
   return "wifi_state";
  }
  if(Q_MEDIA_PAUSE.matcher(n).matches())return "media_pause";
  if(Q_MEDIA_PLAY.matcher(n).matches())return "media_play";
  if(Q_MEDIA_NEXT.matcher(n).matches())return "media_next";
  if(Q_MEDIA_PREV.matcher(n).matches())return "media_prev";
  return "";
 }
 static boolean complexSearch(String arg){
  String a=norm(arg);
  if(R_COMPOUND.matcher(a).matches()||R_OPEN_ENDED.matcher(a).matches())return true;
  int words=0;boolean in=false;
  for(int i=0;i<a.length();i++){if(a.charAt(i)==' ')in=false;else if(!in){words++;in=true;}}
  return words>4;
 }
 static String searchAppKey(String app){
  return switch(alias(app)){
   case "youtube" -> "youtube";
   case "maps" -> "maps";
   case "play store" -> "play store";
   case "spotify" -> "spotify";
   case "chrome","google" -> "web";
   default -> "";
  };
 }
 static String searchAppKeyFromPkg(String pkg){
  if(pkg==null)return "";
  return switch(pkg){
   case "com.google.android.youtube" -> "youtube";
   case "com.google.android.apps.maps" -> "maps";
   case "com.android.vending" -> "play store";
   case "com.spotify.music" -> "spotify";
   case "com.android.chrome","com.sec.android.app.sbrowser" -> "web";
   default -> "";
  };
 }
 static List<Step> inAppShortcut(String pkg,String raw){
  String appKey=searchAppKeyFromPkg(pkg);
  if(appKey.isEmpty()||raw==null)return null;
  String trimmed=TRAILING_PUNCT.matcher(raw.strip()).replaceFirst("").strip();
  Matcher sv=R_SEARCH_VERB.matcher(trimmed);
  if(!sv.matches())return null;
  String q=cleanSearchQuery(sv.group(1));
  if(q.length()<2)return null;
  if(needsFollowupPick(raw,trimmed)&&!appKey.equals("spotify")){
   return List.of(new Step("app_search",appKey+"\n"+q),new Step("vision",raw));
  }
  return List.of(new Step("app_search",appKey+"\n"+q));
 }
 static String cleanSearchQuery(String text){
  String q=TRAILING_PUNCT.matcher(text.strip()).replaceFirst("").strip();
  String stripped=R_FILLER_QUERY.matcher(q).replaceFirst("").strip();
  return stripped.length()>=2?stripped:q;
 }
 static boolean needsFollowupPick(String raw,String rest){
  String n=norm(rest);
  return n.contains("mejor")||n.contains("popular")||n.contains("mas visto")||n.contains("ultimo")||n.contains("ultima")||n.contains("reproduce")||n.contains("pon ")||n.contains("ponme")||n.contains("elige")||n.contains("resumen")||n.contains("resume")||R_COMPOUND.matcher(norm(raw)).matches();
 }
 static List<Step> route(String raw){
  String n=norm(raw);
  Matcher sm=R_SETTINGS.matcher(n);
  if(sm.matches()){
   String target=sm.group(1);
   return List.of(new Step("open",target.equals("wi fi")?"wifi":target));
  }
  Matcher tm=R_TIMER.matcher(n);
  if(tm.matches()){
   int val=Integer.parseInt(tm.group(1));
   String u=tm.group(2);
   int secs=u.startsWith("hora")?val*3600:(u.startsWith("minuto")?val*60:val);
   if(secs>0&&secs<=86400)return List.of(new Step("timer",String.valueOf(secs)));
  }
  Matcher am=R_ALARM.matcher(n);
  if(am.matches()){
   int hr=Integer.parseInt(am.group(1)),mn=am.group(2)==null?0:Integer.parseInt(am.group(2));
   String per=am.group(3);
   if(per!=null){
    if((per.equals("pm")||per.contains("tarde")||per.contains("noche"))&&hr<12)hr+=12;
    else if((per.equals("am")||per.contains("manana"))&&hr==12)hr=0;
   }
   if(hr>=0&&hr<=23&&mn>=0&&mn<=59)return List.of(new Step("alarm",hr+":"+mn));
  }
  String trimmed=TRAILING_PUNCT.matcher(raw.strip()).replaceFirst("").strip();
  Matcher urlm=R_OPEN_URL.matcher(trimmed);
  if(urlm.matches())return List.of(new Step("open_url","https://"+urlm.group(1)));
  Matcher navm=R_NAV_MAPS.matcher(trimmed);
  if(navm.matches()){
   String dest=navm.group(1).strip();
   if(dest.length()>=2&&!R_SETTINGS.matcher(n).matches()&&!dest.toLowerCase(Locale.ROOT).startsWith("ajustes")&&!dest.toLowerCase(Locale.ROOT).startsWith("configuraci"))
    return List.of(new Step("nav_maps",dest));
  }
  Matcher sin=R_SEARCH_IN_APP.matcher(trimmed);
  if(sin.matches()){
   String appKey=searchAppKey(sin.group(2));
   String body=sin.group(1).strip();
   if(!appKey.isEmpty()&&!body.isEmpty()){
    String q=cleanSearchQuery(body);
    if(needsFollowupPick(raw,trimmed)&&!appKey.equals("spotify"))return List.of(new Step("app_search",appKey+"\n"+q),new Step("vision",raw));
    return List.of(new Step("app_search",appKey+"\n"+q));
   }
  }
  // Launch a named app directly (or jump straight to its search results) before handing complex goals to MAI-UI-8B.
  Matcher m=R_OPEN_THEN.matcher(trimmed);
  if(m.matches()){
   String app=R_LEAD_APP.matcher(m.group(1)).replaceFirst("").strip();
   String rest=m.group(2).strip();
   String appKey=searchAppKey(app);
   Matcher sv=R_SEARCH_VERB.matcher(rest);
   if(!appKey.isEmpty()&&sv.matches()){
    String q=cleanSearchQuery(sv.group(1));
    if(needsFollowupPick(raw,rest))return List.of(new Step("app_search",appKey+"\n"+q),new Step("vision",rest));
    return List.of(new Step("app_search",appKey+"\n"+q));
   }
   if(!R_SIMPLE_VERBS.matcher(rest).matches()||complexSearch(rest)){
    return List.of(new Step("open",app),new Step("vision",rest));
   }
  }
  try{
   List<Step> steps=parse(raw);
   for(int i=0;i<steps.size();i++){
    Step s=steps.get(i);
    if(s.op().equals("write"))continue;
    if(R_COMPOUND.matcher(norm(s.arg())).matches()||((s.op().equals("search")||s.op().equals("find")||s.op().equals("tap"))&&complexSearch(s.arg()))){
     if(i>0&&steps.get(0).op().equals("open")){
      return List.of(steps.get(0),new Step("vision",raw));
     }
     return List.of(new Step("vision",raw));
    }
   }
   return steps;
  }catch(IllegalArgumentException e){return List.of(new Step("vision",raw));}
 }
 static boolean navigation(String pkg,String label){
  if(!NAV_LABEL.matcher(label.strip()).matches())return false;
  String n=norm(label);
  if(pkg.equals("com.android.settings")&&SETTINGS_NAV.contains(n))return true;
  if(!NAV_PKGS.contains(pkg))return false;
  return NAV_WORDS.contains(n);
 }
}
