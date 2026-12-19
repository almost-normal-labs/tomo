package mx.local.lupa;
import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.Toast;
import java.util.*;
import java.util.regex.Pattern;
import static mx.local.lupa.Plan.*;

public class Agent extends AccessibilityService {
 static final Pattern SEARCH_FIELD_PAT=Pattern.compile(".*(busca|busqueda|search).*");
 static Agent live;
 Mission mission;
 private final Handler idle=new Handler(Looper.getMainLooper());
 private ServiceConnection warm;
 private Messenger warmMessenger;
 private boolean warmCpu;
 private volatile Map<String,List<ComponentName>> appCache;
 private BroadcastReceiver pkgWatcher;

 void releaseWarm(){
  idle.removeCallbacksAndMessages(null);
  warmMessenger=null;
  if(warm!=null){try{unbindService(warm);}catch(IllegalArgumentException ignored){}warm=null;}
 }
 void trimWarmVision(){
  Messenger m=warmMessenger;
  if(m!=null){try{m.send(Message.obtain(null,Inference.MSG_TRIM_VISION));}catch(Exception ignored){}}
 }
 void releaseWarmIfTight(){
  if(warm==null)return;
  // Descarga solo mmproj (~752 MB) al abrir el micrófono para preservar el LLM caliente sin OOM.
  trimWarmVision();
  var am=getSystemService(ActivityManager.class);
  if(am!=null){
   ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();
   am.getMemoryInfo(mi);
   if(!mi.lowMemory&&mi.availMem>=1395864371L)return;
  }
  releaseWarm();
 }
 void keepWarm(boolean cpu){keepWarm(cpu,null);}
 void keepWarm(boolean cpu,String warmPrefix){
  PowerManager power=getSystemService(PowerManager.class);
  if(locked()||power.isPowerSaveMode()||power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_MODERATE)return;
  long ttl=Weights.isMai(this)?45000:180000;
  if(warm!=null&&warmCpu==cpu){
   idle.removeCallbacksAndMessages(null);
   idle.postDelayed(this::releaseWarm,ttl);
   return;
  }
  if(Voz.isParakeetLoaded())return;
  var am=getSystemService(ActivityManager.class);
  if(am!=null){
   ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();
   am.getMemoryInfo(mi);
   if(mi.lowMemory)return;
  }
  releaseWarm();
  int backendMode=cpu?0:getSharedPreferences("sico",0).getInt("backendMode",1);
  var c=new ServiceConnection(){
   public void onServiceConnected(ComponentName n,IBinder b){
    if(warm!=this)return;
    warmMessenger=new Messenger(b);
    if(warmPrefix!=null){
     try{
      Bundle d=new Bundle();d.putString("prefix",warmPrefix);
      Message m=Message.obtain(null,Inference.MSG_WARM,backendMode,0);m.setData(d);
      warmMessenger.send(m);
     }catch(Exception ignored){}
    }
   }
   public void onServiceDisconnected(ComponentName n){if(warm==this)releaseWarm();}
  };
  if(bindService(new Intent(this,cpu?Cpu.class:Inference.class),c,BIND_AUTO_CREATE|BIND_WAIVE_PRIORITY)){
   warm=c;warmCpu=cpu;idle.postDelayed(this::releaseWarm,ttl);
  }
 }
 void prewarmEngine(String visionGoal){
  if(!Weights.ready(this)||Weights.copying||mission!=null)return;
  var prefs=getSharedPreferences("sico",0);
  boolean cpu=prefs.getBoolean("cpu",false);
  boolean detail=prefs.getBoolean("detail",false);
  String prefix=Mission.warmPrefix(this,detail,visionGoal==null,visionGoal);
  keepWarm(cpu,prefix);
 }
 void prepareEngine(boolean cpu){if(warm!=null&&warmCpu!=cpu)releaseWarm();}
 public void onTrimMemory(int level){super.onTrimMemory(level);if(level!=TRIM_MEMORY_UI_HIDDEN){releaseWarm();appCache=null;Panel.release.run();}}
 boolean automatic(){return getSharedPreferences("sico",0).getBoolean("navigate",true);}
 void goal(String task,boolean visual){
  cancel();
  if(superficie!=null&&!superficie.trabajando)superficie.tarea(task);
  // Libera Parakeet/Canary fuera del hilo UI antes de cargar el modelo en :hexagon.
  Panel.main.removeCallbacks(Panel.release);
  Mission m=new Mission(this,task,visual);
  mission=m;
  long delay=Panel.foreground!=null?220:(Escucha.viva!=null?140:80);
  Voz.releaseParakeetAsync(()->{if(mission==m)m.begin(delay);});
 }
 final Handler h=new Handler(Looper.getMainLooper());
 final Deque<Step> queue=new ArrayDeque<>();
 int token,tries,scrolls;
 String expected;
 String task;
 long startTime;
 boolean launching;
 int steps;
 final Runnable proceed=this::tick;
 Superficie superficie;
 protected void onServiceConnected(){
  live=this;
  superficie=new Superficie(this);superficie.mostrarBurbuja();
  if(pkgWatcher==null){
   pkgWatcher=new BroadcastReceiver(){public void onReceive(Context c,Intent i){appCache=null;}};
   IntentFilter f=new IntentFilter();
   f.addAction(Intent.ACTION_PACKAGE_ADDED);f.addAction(Intent.ACTION_PACKAGE_REMOVED);
   f.addAction(Intent.ACTION_PACKAGE_CHANGED);f.addAction(Intent.ACTION_PACKAGE_REPLACED);
   f.addDataScheme("package");
   registerReceiver(pkgWatcher,f,Context.RECEIVER_NOT_EXPORTED);
  }
  Panel.ioWorker.execute(()->{try{loadApps(getPackageManager());}catch(Throwable ignored){}});
  Panel.connected();
 }
 void setMissionEvents(boolean active){
  try{
   AccessibilityServiceInfo info=getServiceInfo();
   if(info==null)return;
   int want=active
     ?(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED|AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED|AccessibilityEvent.TYPE_VIEW_SCROLLED)
     :AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
   long timeout=active?40:80;
   if(info.eventTypes!=want||info.notificationTimeout!=timeout){
    info.eventTypes=want;
    info.notificationTimeout=timeout;
    setServiceInfo(info);
   }
  }catch(Throwable ignored){}
 }
 public void onAccessibilityEvent(AccessibilityEvent e){
  int type=e.getEventType();
  if(type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
   if(superficie!=null)superficie.bloqueo(locked());
   if(mission!=null)mission.onWindowChanged();
  }else if((type==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED||type==AccessibilityEvent.TYPE_VIEW_SCROLLED)&&mission!=null){
   String epkg=value(e.getPackageName());
   if(!epkg.isEmpty()&&!epkg.equals(getPackageName())&&!epkg.equals("com.android.systemui")){
    mission.onContentChanged();
   }
  }
  if(launching&&expected!=null&&expected.contentEquals(value(e.getPackageName()))){
   launching=false;h.removeCallbacks(proceed);h.postDelayed(proceed,90);
  }
 }
 public void onInterrupt(){cancel();}
 public void onDestroy(){
  cancel();releaseWarm();
  if(pkgWatcher!=null){try{unregisterReceiver(pkgWatcher);}catch(IllegalArgumentException ignored){}pkgWatcher=null;}
  if(superficie!=null)superficie.destruir();
  if(live==this)live=null;
  super.onDestroy();
 }
 void cancel(){
  if(mission!=null){mission.close();mission=null;}
  token++;scrolls=0;queue.clear();h.removeCallbacksAndMessages(null);launching=false;task=null;
  if(superficie!=null)superficie.mostrar();
 }
 void fail(String msg){
  cancel();
  if(superficie!=null)superficie.fallo(msg);else Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
 }
 // Detener a petición tuya: no es un error.
 void detener(){cancel();if(superficie!=null)superficie.detenida();}
 boolean locked(){return getSystemService(KeyguardManager.class).isKeyguardLocked();}
 void start(List<Step> plan,String raw){
  cancel();
  if(plan.size()==1&&plan.get(0).op().equals("vision")){
   var root=getRootInActiveWindow();
   String fg=root==null?"":value(root.getPackageName());
   List<Step> fast=Router.inAppShortcut(fg,raw);
   if(fast!=null)plan=fast;
  }
  if(superficie!=null&&!superficie.trabajando)superficie.tarea(raw);queue.addAll(plan);expected=null;searchAttempts=0;tries=steps=0;task=raw;startTime=SystemClock.elapsedRealtime();
  for(Step s:plan){
   if(s.op().equals("vision")){
    Panel.main.removeCallbacks(Panel.release);
    int runId=token;String vArg=s.arg();
    Voz.releaseParakeetAsync(()->{if(token==runId&&mission==null)prewarmEngine(vArg);});
    break;
   }
  }
  String op=queue.peek().op();
  long delay=Panel.foreground==null?0:(op.equals("open")||op.equals("vision")?50:150);
  if(delay==0)tick();else h.postDelayed(proceed,delay);
 }
 void next(int delay){
  if(queue.remove().op().equals("search"))searchAttempts=0;tries=scrolls=0;
  steps++;
  if(!queue.isEmpty())h.postDelayed(proceed,delay);
  else{
   task=null;launching=false;
   if(superficie!=null)superficie.listo();
   getSharedPreferences("sico",0).edit().putString("last","Android · "+steps+" pasos · "+(SystemClock.elapsedRealtime()-startTime)+" ms hasta enviar la última acción").apply();
  }
 }
 void retry(String reason){
  if(++tries>18)fail(reason);else h.postDelayed(proceed,100);
 }
 // La respuesta, sin títulos: solo lo que preguntaste.
 void show(String text){
  if(superficie!=null)superficie.responder(text);else Toast.makeText(this,text,Toast.LENGTH_LONG).show();
 }
 // Pide permiso junto al objetivo, con el verbo como única palabra.
 void ask(String verbo,Rect target,Runnable yes){
  if(superficie==null){fail("Necesito tu permiso.");return;}
  superficie.preguntar(verbo,target,()->h.postDelayed(yes,90),this::detener);
 }
 // Texto visible de la pantalla, para saber si un «Aceptar» es delicado.
 static String texto(List<AccessibilityNodeInfo> all){
  StringBuilder s=new StringBuilder();
  for(var n:all){String t=label(n);if(!t.isBlank())s.append(t).append('\n');}
  return s.toString();
 }
 // Lo que hace, solo para lectores de pantalla: en el globo no se escribe.
 static String narracion(Step s){
  String a=s.arg();
  return switch(s.op()){
   case "open" -> "Abriendo «"+a+"»";
   case "app_search" -> "Buscando en «"+a.substring(0,Math.max(0,a.indexOf('\n')))+"»";
   case "timer" -> "Poniendo temporizador";
   case "alarm" -> "Poniendo alarma";
   case "nav_maps" -> "Abriendo ruta a «"+a+"»";
   case "open_url" -> "Abriendo sitio web";
   case "tap" -> "Buscando «"+a+"»";
   case "search" -> "Buscando el buscador";
   case "write" -> "Escribiendo «"+a+"»";
   case "read" -> "Leyendo la pantalla";
   case "ocr" -> "Leyendo la imagen";
   case "find" -> "Buscando «"+a+"» en la lista";
   case "down" -> "Bajando";
   case "up" -> "Subiendo";
   case "back" -> "Volviendo";
   case "home" -> "Yendo al inicio";
   case "recent" -> "Abriendo apps recientes";
   case "vision" -> "Mirando la pantalla";
   default -> "";
  };
 }
 void paso(String texto){if(superficie!=null)superficie.paso(texto);}
 private Map<String,List<ComponentName>> loadApps(PackageManager pm){
  Map<String,List<ComponentName>> map=new HashMap<>();
  for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
   String k=alias(r.loadLabel(pm).toString());
   map.computeIfAbsent(k,x->new ArrayList<>(1)).add(new ComponentName(r.activityInfo.packageName,r.activityInfo.name));
  }
  appCache=map;
  return map;
 }
 boolean openFromMission(String name){
  PackageManager pm=getPackageManager();
  Intent launch=resolveLaunch(pm,name);
  if(launch==null)return false;
  try{startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}
  catch(RuntimeException e){return false;}
 }
 private Intent resolveLaunch(PackageManager pm,String name){
  String key=alias(name);
  String action=switch(key){
   case "ajustes" -> android.provider.Settings.ACTION_SETTINGS;
   case "bateria","uso de bateria" -> "android.intent.action.POWER_USAGE_SUMMARY";
   case "almacenamiento" -> android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS;
   case "pantalla" -> android.provider.Settings.ACTION_DISPLAY_SETTINGS;
   case "bluetooth" -> android.provider.Settings.ACTION_BLUETOOTH_SETTINGS;
   case "wifi","wi fi" -> android.provider.Settings.ACTION_WIFI_SETTINGS;
   case "sonido" -> android.provider.Settings.ACTION_SOUND_SETTINGS;
   case "accesibilidad" -> android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS;
   case "notificaciones" -> android.provider.Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS;
   case "aplicaciones","apps" -> android.provider.Settings.ACTION_APPLICATION_SETTINGS;
   case "ubicacion","gps" -> android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS;
   case "seguridad" -> android.provider.Settings.ACTION_SECURITY_SETTINGS;
   case "fecha y hora" -> android.provider.Settings.ACTION_DATE_SETTINGS;
   case "acerca del telefono" -> android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS;
   default -> null;
  };
  if(action!=null){
   Intent launch=new Intent(action).setPackage("com.android.settings");
   ComponentName c=launch.resolveActivity(pm);
   if(c==null){launch=new Intent(action);c=launch.resolveActivity(pm);}
   expected=c==null?"com.android.settings":c.getPackageName();
   if(Build.MANUFACTURER.equalsIgnoreCase("samsung")){
    if(action.equals("android.intent.action.POWER_USAGE_SUMMARY"))expected="com.samsung.android.lool";
    if(action.equals(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)){
     expected="com.sec.android.app.myfiles";
     launch=new Intent("com.sec.android.app.myfiles.RUN_STORAGE_ANALYSIS").setPackage(expected);
    }
   }
   return launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
  }
  Map<String,List<ComponentName>> map=appCache!=null?appCache:loadApps(pm);
  List<ComponentName> hits=map.get(key);
  if(hits==null&&appCache!=null){map=loadApps(pm);hits=map.get(key);}
  if(hits!=null&&hits.size()==1){
   ComponentName cn=hits.get(0);
   if(getPackageName().equals(cn.getPackageName()))return null;
   expected=cn.getPackageName();
   return Intent.makeMainActivity(cn);
  }
  if(hits==null&&key.length()>=3){
   ComponentName partial=null;int matches=0;
   for(var entry:map.entrySet()){
    String k=entry.getKey();
    if(k.equals(key)||k.startsWith(key+" ")||k.endsWith(" "+key)||k.contains(" "+key+" ")){
     for(ComponentName cn:entry.getValue()){
      if(!getPackageName().equals(cn.getPackageName())){partial=cn;matches++;}
     }
    }
   }
   if(matches==1&&partial!=null){
    expected=partial.getPackageName();
    return Intent.makeMainActivity(partial);
   }
  }
  return null;
 }
 void open(String name){
  PackageManager pm=getPackageManager();
  String key=alias(name);
  Map<String,List<ComponentName>> map=appCache!=null?appCache:loadApps(pm);
  List<ComponentName> hits=map.get(key);
  if(hits!=null&&hits.size()>1){fail("Hay varias apps así.");return;}
  Intent launch=resolveLaunch(pm,name);
  if(launch==null&&steps==0&&Weights.ready(this)){goal(task,false);return;}
  if(launch==null||getPackageName().equals(expected)){fail("No encontré «"+name+"».");return;}
  try{launching=true;startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));next(280);}
  catch(RuntimeException e){fail("No pude abrirla.");}
 }
 void appSearch(String payload){
  int sep=payload.indexOf('\n');
  if(sep<=0){fail("No entendí qué buscar.");return;}
  String app=payload.substring(0,sep),query=payload.substring(sep+1).strip();
  if(query.isEmpty()){open(app);return;}
  PackageManager pm=getPackageManager();
  Intent launch;
  switch(app){
   case "youtube" -> {
    launch=new Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra(android.app.SearchManager.QUERY,query);
    if(launch.resolveActivity(pm)==null)launch=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.youtube.com/results?search_query="+android.net.Uri.encode(query)));
    expected="com.google.android.youtube";
   }
   case "maps" -> {
    launch=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+android.net.Uri.encode(query))).setPackage("com.google.android.apps.maps");
    if(launch.resolveActivity(pm)==null)launch.setPackage(null);
    expected="com.google.android.apps.maps";
   }
   case "play store" -> {
    launch=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("market://search?q="+android.net.Uri.encode(query)));
    expected="com.android.vending";
   }
   case "spotify" -> {
    launch=new Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
      .setPackage("com.spotify.music")
      .putExtra(android.app.SearchManager.QUERY,query);
    if(launch.resolveActivity(pm)==null)launch=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("spotify:search:"+android.net.Uri.encode(query)));
    expected="com.spotify.music";
   }
   default -> {
    launch=new Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY,query);
    expected=null;
   }
  }
  ComponentName c=launch.resolveActivity(pm);
  if(c!=null)expected=c.getPackageName();
  try{
   launching=true;
   startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
   next(queue.size()>1?420:180);
  }catch(RuntimeException e){goal(task,false);}
 }
 void setClock(String op,String arg){
  try{
   Intent i;
   if(op.equals("timer")){
    i=new Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
      .putExtra(android.provider.AlarmClock.EXTRA_LENGTH,Integer.parseInt(arg));
   }else{
    String[] hm=arg.split(":");
    i=new Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
      .putExtra(android.provider.AlarmClock.EXTRA_HOUR,Integer.parseInt(hm[0]))
      .putExtra(android.provider.AlarmClock.EXTRA_MINUTES,Integer.parseInt(hm[1]));
   }
   startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   next(180);
  }catch(RuntimeException e){goal(task,false);}
 }
 static String value(CharSequence s){return s==null?"":s.toString();}
 static String label(AccessibilityNodeInfo n){
  String t=value(n.getText());return t.isBlank()?value(n.getContentDescription()):t;
 }
 static List<AccessibilityNodeInfo> nodes(AccessibilityNodeInfo root){
  List<AccessibilityNodeInfo> all=new ArrayList<>(64);all.add(root);
  for(int i=0;i<all.size()&&all.size()<450;i++){
   var n=all.get(i);
   for(int j=0;j<n.getChildCount()&&all.size()<450;j++){
    var child=n.getChild(j);if(child!=null)all.add(child);
   }
  }
  all.removeIf(n->!n.isVisibleToUser());return all;
 }
 static AccessibilityNodeInfo clickable(AccessibilityNodeInfo n){
  for(int i=0;n!=null&&i<6;i++,n=n.getParent())if(n.isEnabled()&&n.isClickable())return n;
  return null;
 }
 boolean same(int window,String pkg){
  var root=getRootInActiveWindow();
  return !locked()&&root!=null&&root.getWindowId()==window&&pkg.equals(value(root.getPackageName()));
 }
 void tick(){
  launching=false;
  if(queue.isEmpty())return;
  if(locked()){fail("Desbloquea el teléfono.");return;}
  Step s=queue.peek();String op=s.op(),arg=s.arg();
  paso(narracion(s));
  if(op.equals("vision")&&expected==null){goal(arg,false);return;}
  if(op.equals("open")){open(arg);return;}
  if(op.equals("app_search")){appSearch(arg);return;}
  if(op.equals("timer")||op.equals("alarm")){setClock(op,arg);return;}
  if(op.equals("nav_maps")){
   try{
    Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("google.navigation:q="+android.net.Uri.encode(arg))).setPackage("com.google.android.apps.maps");
    if(i.resolveActivity(getPackageManager())==null)i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+android.net.Uri.encode(arg)));
    startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));next(180);
   }catch(RuntimeException e){goal(task,false);}
   return;
  }
  if(op.equals("open_url")){
   try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(arg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));next(180);}
   catch(RuntimeException e){goal(task,false);}
   return;
  }
  var root=getRootInActiveWindow();
  String pkg=root==null?"":value(root.getPackageName());
  if(pkg.isEmpty()||pkg.equals(getPackageName())||(expected!=null&&!pkg.equals(expected))){
   retry("La app no abrió.");return;
  }
  int window=root.getWindowId();
  if(op.equals("vision")){goal(arg,false);return;}
  if(op.equals("back")||op.equals("home")||op.equals("recent")){
   expected=null;
   if(performGlobalAction(op.equals("back")?GLOBAL_ACTION_BACK:op.equals("home")?GLOBAL_ACTION_HOME:GLOBAL_ACTION_RECENTS))next(380);
   else fail("No se pudo.");return;
  }
  expected=pkg;
  String lookup=pkg.equals("com.android.settings")&&Locale.getDefault().getLanguage().equals("en")?english(arg):arg;
  var all=nodes(root);
  if(pkg.contains("permissioncontroller")||pkg.contains("packageinstaller")){
   fail("Pantalla privada. Sigue tú.");return;
  }
  for(var n:all){
   if(n.isPassword()||(Build.VERSION.SDK_INT>=34&&n.isAccessibilityDataSensitive())){
    fail("Pantalla privada. Sigue tú.");return;
   }
  }
  if(op.equals("read")||op.equals("ocr")){
   Set<String> lines=new LinkedHashSet<>();
   for(var n:all){String lb=label(n);if(!lb.isBlank())lines.add(lb);}
   if(op.equals("ocr")||lines.isEmpty())visual(window,pkg,null);
   else report(String.join("\n",lines));
   return;
  }
  if(op.equals("find")){
   String needle=" "+norm(lookup)+" ";
   for(var n:all)if((" "+norm(label(n))+" ").contains(needle)){
    if(superficie!=null){Rect b=new Rect();n.getBoundsInScreen(b);superficie.escena().apuntar(b,null,false,null);}
    next(280);return;
   }
   if(scrolls++<7)for(var n:all)if(n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)){
    h.postDelayed(this::tick,450);return;
   }
   fail("No encontré «"+arg+"».");return;
  }
  if(op.equals("down")||op.equals("up")){
   for(var n:all)if(n.isScrollable()&&n.performAction(op.equals("down")?4096:8192)){next(420);return;}
   fail("Ya no hay más.");return;
  }
  boolean search=op.equals("search");
  if(search||op.equals("write")){
   var fields=new ArrayList<AccessibilityNodeInfo>();
   for(var n:all)if(n.isEnabled()&&n.isEditable()&&(!search||SEARCH_FIELD_PAT.matcher(norm(label(n)+" "+value(n.getHintText())+" "+value(n.getContentDescription()))).matches()))fields.add(n);
   if(fields.isEmpty()&&search&&searchAttempts>0)
    for(var n:all)if(n.isEnabled()&&n.isEditable()&&n.isFocused())fields.add(n);
   if(fields.size()>1)fields.removeIf(n->!n.isFocused());
   if(fields.size()==1){
    var n=fields.get(0);
    String original=label(n);
    Runnable write=()->{
     if(!same(window,pkg)||!n.refresh()||n.isPassword()||!label(n).equals(original)){
      fail("El campo cambió.");return;
     }
     Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,search?lookup:arg);
     if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)){fail("El campo rechazó el texto.");return;}
     if(search&&!Riesgo.intro(pkg,label(n)+" "+value(n.getHintText())+" "+value(n.getContentDescription()),texto(all))){
      int id=token;
      h.postDelayed(()->{
       if(id!=token||!same(window,pkg))return;
       if(n.refresh())n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
       next(260);
      },110);
      return;
     }
     next(360);
    };
    if(!search&&!n.isShowingHintText()&&Riesgo.borrador(original)){Rect b=new Rect();n.getBoundsInScreen(b);ask("Reemplazar",b,write);}
    else write.run();
    return;
   }
   if(!search){retry("Toca dónde escribo.");return;}
  }
  String target=search?"buscar":norm(lookup);
  Set<AccessibilityNodeInfo> matches=new HashSet<>();
  for(var n:all){
   String t=norm(label(n)),d=norm(value(n.getContentDescription()));
   if(target.equals(t)||target.equals(d)||(search&&(t.equals("search")||d.equals("search")||d.startsWith("buscar ")))){
    var c=clickable(n);if(c!=null)matches.add(c);
   }
  }
  if(matches.size()>1){fail("Hay varios «"+arg+"». Elige tú.");return;}
  if(matches.isEmpty()){
   if(tries<4){retry("");return;}
   if(search)fail("No encontré el buscador.");else visual(window,pkg,lookup);
   return;
  }
  var n=matches.iterator().next();
  String original=label(n);
  Rect bounds=new Rect();n.getBoundsInScreen(bounds);
  int id=token;
  // Ejecuta de inmediato el clic seguro y anima el cursor en paralelo (ahorra 150 ms).
  Runnable press=()->{
   if(id!=token)return;
   if(!same(window,pkg)||!n.refresh()||!n.isVisibleToUser()||!label(n).equals(original)||!n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){fail("No respondió.");return;}
   if(superficie!=null){
    superficie.escena().apuntar(bounds,null,false,()->superficie.escena().tocar(bounds.exactCenterX(),bounds.exactCenterY()));
    superficie.paso(search?"Abrí el buscador":"Toqué «"+(original.isBlank()?arg:original)+"»");
   }
   if(search){tries=0;h.postDelayed(proceed,140);}
   else next(200);
  };
  if(search){
   if(++searchAttempts>1){fail("No pude usar el buscador.");return;}
   if(automatic())press.run();else ask("Buscar",bounds,press);
  }else if(automatic()&&!Riesgo.toque(original,texto(all))&&!Riesgo.toque(arg,""))press.run();
  else ask(original.isBlank()?arg:original,bounds,press);
 }
 int searchAttempts;
 void report(String text){
  cancel();show(text.substring(0,Math.min(6000,text.length())));
 }
 void visual(int window,String pkg,String arg){
  int id=token;
  Runnable shoot=()->takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
   public void onFailure(int error){if(superficie!=null)superficie.mostrar();if(token==id)fail("No puedo ver esta pantalla.");}
   public void onSuccess(ScreenshotResult shot){
    if(superficie!=null)superficie.mostrar();
    try(var buffer=shot.getHardwareBuffer()){
     if(id!=token||!same(window,pkg))return;
     Bitmap hw=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());
     if(hw==null){fail("No puedo ver esta pantalla.");return;}
     Panel.imageWorker.execute(()->{
      try{
       var result=Vision.read(Agent.this,hw,arg);
       h.post(()->{
        if(token!=id||!same(window,pkg))return;
        if(arg==null){report(result.text().isBlank()?"Sin texto legible.":result.text());return;}
        Rect r=result.hit();
        if(r==null){fail("No encontré «"+arg+"».");return;}
        Runnable press=()->{
         if(id!=token)return;
         if(!same(window,pkg)){fail("La pantalla cambió.");return;}
         Path path=new Path();path.moveTo(r.centerX(),r.centerY());
         var gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,65)).build();
         Runnable gesto=()->{
          if(superficie!=null)superficie.escena().tocar(r.exactCenterX(),r.exactCenterY());
          if(!dispatchGesture(gesture,new GestureResultCallback(){
           public void onCompleted(GestureDescription g){if(superficie!=null)superficie.atravesar(false,null);if(id==token)next(380);}
           public void onCancelled(GestureDescription g){if(superficie!=null)superficie.atravesar(false,null);if(id==token)fail("No pude tocarlo.");}
          },null)){if(superficie!=null)superficie.atravesar(false,null);fail("No pude tocarlo.");}
         };
         if(superficie!=null)superficie.atravesar(true,gesto);else gesto.run();
        };
        if(automatic()&&!Riesgo.toque(arg,result.text())){
         if(superficie!=null)superficie.escena().apuntar(r,null,false,null);
         press.run();
        }else ask(arg,r,press);
       });
      }catch(Exception|LinkageError e){h.post(()->{if(token==id)fail("No puedo ver esta pantalla.");});}
      finally{hw.recycle();}
     });
    }
   }
  });
  if(superficie!=null)superficie.esconder(shoot);else shoot.run();
 }
}
