package mx.local.lupa;
import java.util.*;
import java.text.Normalizer;
import java.util.regex.*;
final class Plan {
 record Step(String op,String arg){}
 static String norm(String s){
  if(s==null||s.isEmpty())return "";
  int len=s.length();
  boolean ascii=true;
  for(int i=0;i<len;i++){if(s.charAt(i)>=128){ascii=false;break;}}
  String src=ascii?s:Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
  int n=src.length();
  StringBuilder out=new StringBuilder(n);
  boolean space=true;
  for(int i=0;i<n;i++){
   char ch=src.charAt(i);
   if(!ascii){
    int t=Character.getType(ch);
    if(t==Character.NON_SPACING_MARK||t==Character.COMBINING_SPACING_MARK||t==Character.ENCLOSING_MARK)continue;
   }else if(ch>='A'&&ch<='Z'){
    ch=(char)(ch+32);
   }
   if((ch>='a'&&ch<='z')||(ch>='0'&&ch<='9')){
    out.append(ch);space=false;
   }else if(!space){
    out.append(' ');space=true;
   }
  }
  int end=out.length();
  if(end>0&&out.charAt(end-1)==' ')out.setLength(end-1);
  return out.toString();
 }
 static final String[][] rules={
  {"open","abre|abrir|inicia|ve a|entra a|entra en"},
  {"tap","toca|pulsa|presiona|haz clic en|selecciona"},
  {"search","busca|buscar|buscame"},
  {"write","escribe|escribir|pon el texto"},
  {"back","atras|regresa|vuelve|volver"},
  {"home","inicio|ir al inicio|regresa al inicio|vuelve al inicio|pantalla de inicio"},
  {"recent","recientes|aplicaciones recientes"},
  {"down","baja|desplazate hacia abajo|baja la pantalla"},
  {"up","sube|desplazate hacia arriba|sube la pantalla"},
  {"read","lee la pantalla|que hay en pantalla|que ves|leer pantalla"},
  {"ocr","lee la imagen|analiza la imagen|lee visualmente"}
 };
 static final Pattern LEADING_POLITE=Pattern.compile("(?iu)^(?:por favor|puedes|podrías)\\s+");
 static final Pattern TRAILING_PUNCT=Pattern.compile("[?.!]+$");
 static final Pattern QUERY_IN=Pattern.compile("(?iu)^¿?(?:puedes )?(?:busca|búscame|buscar) (.+) en ([^;]+)$");
 static final Pattern SPLIT_STEPS=Pattern.compile("(?iu)\\s*(?:;|,?\\s+y\\s+(?:luego\\s+|después\\s+)?(?=abre |toca |pulsa |busca |escribe |regresa$|baja$|sube$|lee |encuentra |localiza ))\\s*");
 static final Pattern FIND_STEP=Pattern.compile("(encuentra|localiza) .+");
 static final Pattern LEAD_OPEN=Pattern.compile("(?iu)^(?:la aplicación |la app |la |el )");
 static final Pattern LEAD_TAP=Pattern.compile("(?iu)^(?:el botón |el boton |donde dice )");
 static final Pattern[] RULE_PATTERNS=new Pattern[rules.length];
 static {
  for(int i=0;i<rules.length;i++)RULE_PATTERNS[i]=Pattern.compile("^(?:"+rules[i][1]+")"+(i<4?" (.+)":"")+"$");
 }
 static List<Step> parse(String raw){
  List<Step> out=new ArrayList<>();
  String cleaned=TRAILING_PUNCT.matcher(LEADING_POLITE.matcher(raw.trim()).replaceFirst("")).replaceFirst("");
  Matcher query=QUERY_IN.matcher(cleaned);
  if(query.matches()&&!cleaned.contains(";")&&!cleaned.contains(" y "))
   return List.of(new Step("open",query.group(2)),new Step("search",query.group(1)));
  for(String part:SPLIT_STEPS.split(cleaned,-1)){
   String p=part.strip(), n=norm(p);
   if(FIND_STEP.matcher(n).matches()){
    out.add(new Step("find",n.substring(n.indexOf(' ')+1)));
    if(out.size()>6)throw new IllegalArgumentException();
    continue;
   }
   boolean found=false;
   for(int i=0;i<rules.length;i++){
    Matcher m=RULE_PATTERNS[i].matcher(n);
    if(!m.matches()) continue;
    String arg="";
    if(i<4){
     int words=countWords(n,m.start(1));
     arg=stripLeadingWords(p,words);
     if(i==0) arg=LEAD_OPEN.matcher(arg).replaceFirst("");
     if(i==1) arg=LEAD_TAP.matcher(arg).replaceFirst("");
     if(norm(arg).isEmpty()) throw new IllegalArgumentException();
    }
    out.add(new Step(rules[i][0],arg)); found=true; break;
   }
   if(!found || out.size()>6) throw new IllegalArgumentException();
  }
  return out;
 }
 private static int countWords(String s,int end){
  int words=0;boolean in=false;
  for(int i=0;i<end;i++){
   if(s.charAt(i)==' '){in=false;}else if(!in){words++;in=true;}
  }
  return words;
 }
 private static String stripLeadingWords(String s,int words){
  int i=0,n=s.length();
  for(int w=0;w<words&&i<n;w++){
   while(i<n&&!Character.isWhitespace(s.charAt(i)))i++;
   while(i<n&&Character.isWhitespace(s.charAt(i)))i++;
  }
  return s.substring(i).strip();
 }
 static String alias(String s){
  String n=norm(s);
  return switch(n){
   case "wasap","guasap","whats app","what s app" -> "whatsapp";
   case "you tube","yu tub","youtube" -> "youtube";
   case "configuracion","ajustes","settings" -> "ajustes";
   case "camara de fotos","camera" -> "camara";
   case "clock" -> "reloj";
   case "my files","archivos","files" -> "mis archivos";
   case "calculator" -> "calculadora";
   case "gallery" -> "galeria";
   case "calendar" -> "calendario";
   case "phone" -> "telefono";
   case "contacts" -> "contactos";
   case "messages","sms" -> "mensajes";
   case "notes" -> "notas";
   case "weather" -> "clima";
   case "google chrome" -> "chrome";
   case "google maps" -> "maps";
   case "google play","google play store" -> "play store";
   default -> n;
  };
 }
 static String english(String s){
  return switch(norm(s)){
   case "bateria","uso de bateria" -> "Battery";
   case "pantalla" -> "Display";
   case "conexiones" -> "Connections";
   case "almacenamiento" -> "Storage";
   case "sonido","sonidos y vibracion" -> "Sounds and vibration";
   case "notificaciones" -> "Notifications";
   case "accesibilidad" -> "Accessibility";
   case "aplicaciones" -> "Apps";
   case "cuidado del dispositivo" -> "Device care";
   case "seguridad y privacidad" -> "Security and privacy";
   case "ubicacion","gps" -> "Location";
   case "acerca del telefono" -> "About phone";
   case "wifi","wi fi" -> "Wi-Fi";
   case "buscar" -> "Search";
   default -> s;
  };
 }
}
