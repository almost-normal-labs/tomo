package mx.local.lupa;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class Panel extends Activity {
 static Panel foreground;
 static final String ready="Dímelo con tu voz o escríbelo. Solo te pregunto antes de pagar, enviar o borrar.";
 static final String setup="Para empezar, activa tomo. en Accesibilidad.";
 static void connected(){
  if(foreground!=null){foreground.refreshAccess();if(setup.contentEquals(foreground.status.getText()))foreground.status.setText(ready);}
 }
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static final ExecutorService imageWorker=Executors.newFixedThreadPool(2);
 static final ExecutorService ioWorker=Executors.newSingleThreadExecutor();
 static final Handler main=new Handler(Looper.getMainLooper());
 static final Runnable release=()->worker.execute(Voz::releaseParakeet);
 Sello ui;
 EditText field;
 TextView status,models,modelTitle,where,access,engine,answer,answerHead;
 LinearLayout answerCard;
 FrameLayout mic;
 Mascota mascota;
 Sello.Icon micIcon;
 Probe probe;
 final Voz voz=new Voz();
 boolean busy,setupShown;
 SharedPreferences prefs(){return getSharedPreferences("sico",0);}
 int dp(float x){return ui.dp(x);}

 protected void onCreate(Bundle state){
  super.onCreate(state);
  ui=new Sello(this);
  Window w=getWindow();
  // Ventana transparente de pantalla completa: el velo y la hoja son nuestros, también bajo la barra de navegación.
  w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  w.setDecorFitsSystemWindows(false);w.setNavigationBarContrastEnforced(false);w.setStatusBarContrastEnforced(false);
  // El teclado llega como inset IME: la hoja se recorta y sube sola.
  w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);

  FrameLayout root=new FrameLayout(this);
  root.setBackgroundColor(ui.scrim);root.setOnClickListener(v->finish());
  root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

  // Hoja inferior: asa fija arriba y contenido desplazable con tope de altura.
  LinearLayout sheet=new LinearLayout(this);sheet.setOrientation(LinearLayout.VERTICAL);sheet.setClickable(true);
  GradientDrawable bg=ui.shape(ui.papel,0,0);float r=dp(28);bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});sheet.setBackground(bg);
  View handle=new View(this);handle.setBackground(ui.shape(ui.line,999,0));
  var hp=Sello.lp(dp(36),dp(4));hp.gravity=Gravity.CENTER_HORIZONTAL;hp.topMargin=dp(10);sheet.addView(handle,hp);
  ScrollView scroll=new ScrollView(this);
  scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(24),dp(14),dp(24),dp(24));
  scroll.addView(box);sheet.addView(scroll,Sello.lp(-1,-2));
  var sp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
  root.addView(sheet,sp);
  root.setOnApplyWindowInsetsListener((v,ins)->{
   var bars=ins.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   var bottom=ins.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.ime());
   sheet.setPadding(0,0,0,bottom.bottom);
   sp.topMargin=bars.top+dp(24);sheet.setLayoutParams(sp);
   return WindowInsets.CONSUMED;});
  setContentView(root);
  if(!ui.dark)w.getInsetsController().setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
  sheet.setTranslationY(getResources().getDisplayMetrics().heightPixels);
  root.setAlpha(0);
  root.post(()->{root.animate().alpha(1).setDuration(160);sheet.animate().translationY(0).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(2));});

  // Encabezado: sello, nombre y estado, como en hibi.
  LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
  mascota=new Mascota(this);mascota.insomne=true;top.addView(mascota,Sello.lp(dp(44),dp(44)));
  TextView name=ui.title("tomo.",26);var np=new LinearLayout.LayoutParams(0,-2,1);np.setMarginStart(dp(10));top.addView(name,np);
  engine=ui.pill("",ui.jadeText,ui.jadeSoft,ui.jade);top.addView(engine);
  Sello.Icon close=new Sello.Icon(this,Sello.Icon.CLOSE,ui.sumi);close.setContentDescription("Cerrar");
  close.setPadding(dp(11),dp(11),dp(11),dp(11));close.setBackground(ui.press(ui.shape(ui.washi,999,0),999));close.setOnClickListener(v->finish());
  var cp=new LinearLayout.LayoutParams(dp(44),dp(44));cp.setMarginStart(dp(10));top.addView(close,cp);
  box.addView(top);

  String today=java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE d 'de' MMMM",java.util.Locale.forLanguageTag("es-MX")));
  box.addView(ui.overline(today,ui.muted),ui.lp(-2,-2,24));
  box.addView(ui.title("¿Qué hacemos?",30),ui.lp(-1,-2,8));
  status=ui.text("",15,500,ui.muted);box.addView(status,ui.lp(-1,-2,8));

  // Compositor: lo que dices o escribes, con el micrófono a la mano.
  LinearLayout composer=new LinearLayout(this);composer.setOrientation(LinearLayout.VERTICAL);
  composer.setBackground(ui.shape(ui.washi,16,0));composer.setPadding(dp(18),dp(14),dp(12),dp(12));
  field=new EditText(this);field.setHint("Averigua qué app gasta más batería");
  field.setTextSize(TypedValue.COMPLEX_UNIT_SP,19);field.setTypeface(ui.sans(600));field.setTextColor(ui.sumi);field.setHintTextColor(ui.subtle);
  field.setBackground(null);field.setPadding(0,0,0,0);field.setMinLines(2);field.setMaxLines(5);field.setGravity(Gravity.TOP|Gravity.START);
  field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
  field.setLineSpacing(0,1.15f);
  composer.addView(field,Sello.lp(-1,-2));
  LinearLayout tools=new LinearLayout(this);tools.setGravity(Gravity.CENTER_VERTICAL);
  where=ui.text(Voz.voiceReady(this)?Voz.voiceName(this)+" · local":"Sin modelo de voz",13,600,ui.muted);
  tools.addView(where,new LinearLayout.LayoutParams(0,-2,1));
  mic=new FrameLayout(this);mic.setContentDescription("Hablar");mic.setClickable(true);mic.setFocusable(true);
  micIcon=new Sello.Icon(this,Sello.Icon.MIC,ui.accentText);
  var ip=new FrameLayout.LayoutParams(dp(24),dp(24));ip.gravity=Gravity.CENTER;mic.addView(micIcon,ip);
  mic.setOnClickListener(v->{
   if(busy){
    if(Voz.voiceReady(this)&&voz.activa){voz.terminar();status.setText("Transcribiendo…");}
    else stop();
   }else listen();
  });
  tools.addView(mic,Sello.lp(dp(52),dp(52)));
  composer.addView(tools,ui.lp(-1,-2,10));
  box.addView(composer,ui.lp(-1,-2,22));
  micState(false);

  // Respuesta inmediata para consultas que Android contesta solo.
  answerCard=new LinearLayout(this);answerCard.setOrientation(LinearLayout.VERTICAL);
  answerCard.setBackground(ui.shape(ui.washi,16,0));answerCard.setPadding(dp(20),dp(18),dp(20),dp(20));
  answerHead=ui.overline("Respuesta",ui.accentText);answerCard.addView(answerHead);
  answer=ui.text("",22,800,ui.sumi);answer.setLineSpacing(0,1.1f);answerCard.addView(answer,ui.lp(-1,-2,10));
  answerCard.setVisibility(View.GONE);
  box.addView(answerCard,ui.lp(-1,-2,14));

  box.addView(ui.primary("Hacerlo",this::automatic),ui.lp(-1,-2,20));
  TextView look=ui.secondary("Mirar la pantalla con IA",this::solve);
  look.setCompoundDrawablePadding(dp(10));
  box.addView(look,ui.lp(-1,-2,10));

  // Ideas para empezar: llenan el campo, no ejecutan nada.
  box.addView(ui.overline("Prueba decir",ui.muted),ui.lp(-2,-2,28));
  HorizontalScrollView ideasScroll=new HorizontalScrollView(this);ideasScroll.setHorizontalScrollBarEnabled(false);
  ideasScroll.setClipToPadding(false);
  LinearLayout ideas=new LinearLayout(this);
  for(String idea:new String[]{"Cuánta batería me queda","Qué app gasta más batería","Abre almacenamiento","Abre los ajustes de pantalla","Qué hora es"}){
   var p=new LinearLayout.LayoutParams(-2,-2);p.setMarginEnd(dp(8));
   ideas.addView(ui.chip(idea,()->{field.setText(idea);field.setSelection(idea.length());hideAnswer();status.setText("Revisa la orden y pulsa Hacerlo.");}),p);
  }
  // Las ideas corren hasta el borde de la hoja, como un carrusel.
  ideasScroll.setPadding(dp(24),0,dp(16),0);
  ideasScroll.addView(ideas);var ilp=ui.lp(-1,-2,10);ilp.leftMargin=ilp.rightMargin=-dp(24);box.addView(ideasScroll,ilp);

  // Cómo trabaja.
  // El asistente flotante y las formas de llamarlo.
  LinearLayout helper=ui.section(box,"Asistente");
  Sello.add(helper,mascotas());
  Sello.add(helper,switchRow("Manos libres (micrófono abierto)","Al iniciar tomo., escucha siempre. Di «Tomo» + tu orden, o responde sí o no","manos_libres",true,()->{
   if(prefs().getBoolean("manos_libres",true)){
    if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
     requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},2);
    }else ManosLibres.iniciar(this);
   }else ManosLibres.detener(this);
  }));
  Sello.add(helper,switchRow("Leer respuestas en voz alta","Habla respuestas y preguntas de permiso sin mirar la pantalla","voz_alta",true,null));
  Sello.add(helper,switchRow("Burbuja flotante","tomo. sobre cualquier app. Tócalo para hablarle; mantenlo pulsado para escribirle","burbuja",true,()->{
   if(Agent.live!=null&&Agent.live.superficie!=null)Agent.live.superficie.burbuja(prefs().getBoolean("burbuja",true));
  }));
  Sello.add(helper,ui.row("Otras formas de llamarlo","Widget, ajustes rápidos y botón lateral",null,()->ui.sheet("Atajos","Llama a tomo.",
    "Widget: mantén pulsado el fondo de pantalla › Widgets › tomo. El micrófono del widget lo abre escuchando.\n\n"+
    "Ajustes rápidos: desliza dos veces desde arriba, toca el lápiz y arrastra «tomo.».\n\n"+
    "Icono: mantén pulsado el icono de tomo. para ver «Hablar» y «Escribir».\n\n"+
    "Botón lateral de Samsung: Ajustes › Funciones avanzadas › Botón lateral › Pulsar dos veces › Abrir app › tomo.",
    null,null,null,"Entendido",null,false).show()));

  LinearLayout how=ui.section(box,"Cómo trabaja");
  Sello.add(how,switchRow("Actuar sin preguntar","Solo pide permiso para pagar, enviar, borrar o algo así","navigate",true,null));
  Sello.add(how,switchRow("Análisis detallado","Ve la pantalla con más resolución. Tarda más","detail",false,null));
  Sello.add(how,switchRow("Solo CPU","Para comparar o diagnosticar sin la NPU","cpu",false,this::refreshModels));

  // Modelos locales (IA + Voz).
  LinearLayout brain=ui.section(box,"Modelos en el teléfono");
  models=ui.pill("",ui.jadeText,0,ui.jade);models.setBackground(null);models.setPadding(0,0,0,0);
  LinearLayout statusRow=ui.row(Weights.modelName(this)+" · "+Voz.voiceName(this),null,models,null);
  modelTitle=(TextView)((LinearLayout)statusRow.getChildAt(0)).getChildAt(0);
  Sello.add(brain,statusRow);
  Sello.add(brain,ui.row("Elegir y descargar modelos","Recomendado según tu teléfono (IA + voz)",null,this::showSetupDialog));
  Sello.add(brain,ui.row("Importar archivo local","Si ya descargaste los GGUF manualmente",null,()->ui.sheet("Importar GGUF","Importar desde tu teléfono",
    "Acepta MAI-UI-8B, MAI-UI-2B o Sico-GUI-4B verificados por SHA-256.",
    null,"Importar modelo",()->pick(0),"Importar proyector",()->pick(1),false).show()));
  Sello.add(brain,ui.row("Probar con una pantalla ficticia","No toca tu teléfono",null,()->{
   if(!Weights.ready(this)||Weights.copying){refreshModels();return;}
   stop();Voz.releaseParakeetAsync(()->{if(!isFinishing()){probe=new Probe(this);probe.start();}});
  }));
  Sello.add(brain,ui.row("Diagnóstico local",null,value(Build.SOC_MODEL),()->ui.sheet("Diagnóstico",Build.SOC_MODEL,
    prefs().getString("last","Aún no hay inferencias."),null,null,null,"Cerrar",null,false).show()));

  // Permisos.
  LinearLayout perms=ui.section(box,"Permisos");
  access=ui.pill("",ui.jadeText,0,ui.jade);access.setBackground(null);access.setPadding(0,0,0,0);
  Sello.add(perms,ui.row("Accesibilidad","Leer la pantalla y pulsar por ti",access,()->ui.sheet("Control del teléfono","Accesibilidad",
    "tomo. puede leer ventanas, capturar la pantalla y pulsar controles para cumplir tus órdenes. No guarda audio ni capturas. Actívala en Aplicaciones instaladas solo si confías en esta APK.",
    null,"Abrir ajustes",()->{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));finish();},null,null,false).show()));

  TextView foot=ui.text("Para detener a tomo. mientras trabaja, toca el cuadrito de su globo o vuelve a abrirlo.",13,500,ui.muted);
  foot.setGravity(Gravity.CENTER);box.addView(foot,ui.lp(-1,-2,28));
 }

 // Los dos personajes, animados: tocar uno lo pone en la burbuja, el menú y el widget.
 LinearLayout mascotas(){
  LinearLayout row=new LinearLayout(this);row.setPadding(0,dp(14),0,dp(14));
  String[] nombres={"Ajolote","Fantasmita"};View[] fichas=new View[2];
  Runnable pintar=()->{for(int i=0;i<2;i++){boolean si=Mascota.elegida(this)==i;fichas[i].setBackground(ui.press(ui.shape(si?ui.accentSoft:ui.washi,16,si?ui.accent:0),16));fichas[i].setSelected(si);}};
  for(int i=0;i<2;i++){
   int q=i;
   LinearLayout f=new LinearLayout(this);f.setOrientation(LinearLayout.VERTICAL);f.setGravity(Gravity.CENTER);f.setPadding(dp(8),dp(14),dp(8),dp(12));
   Mascota m=new Mascota(this,i);m.insomne=true;f.addView(m,Sello.lp(dp(72),dp(72)));
   var lp=Sello.lp(-2,-2);lp.topMargin=dp(8);f.addView(ui.text(nombres[i],15,700,ui.sumi),lp);
   f.setContentDescription("Mascota: "+nombres[i]);f.setClickable(true);f.setFocusable(true);
   f.setOnClickListener(v->{
    prefs().edit().putInt("mascota",q).apply();pintar.run();mascota.quien(q);
    m.estado(Mascota.LISTO);m.postDelayed(()->m.estado(Mascota.REPOSO),1800);
    if(Agent.live!=null&&Agent.live.superficie!=null&&Agent.live.superficie.mascota!=null)Agent.live.superficie.mascota.quien(q);
    Widget.refrescar(this);
   });
   var fp=new LinearLayout.LayoutParams(0,-2,1);if(i==1)fp.setMarginStart(dp(10));
   row.addView(f,fp);fichas[i]=f;
  }
  pintar.run();return row;
 }
 TextView value(String s){TextView v=ui.text(s,15,600,ui.muted);v.setSingleLine();return v;}
 LinearLayout switchRow(String label,String hint,String key,boolean def,Runnable after){
  Sello.Toggle s=ui.toggle(prefs().getBoolean(key,def));
  s.listener=on->{prefs().edit().putBoolean(key,on).apply();if(after!=null)after.run();};
  s.setContentDescription(label);
  LinearLayout row=ui.row(label,hint,s,null);
  row.setOnClickListener(v->s.toggle());
  return row;
 }
 void micState(boolean on){
  mic.setBackground(ui.press(ui.shape(on?ui.accent:ui.accentSoft,999,0),999));
  micIcon.color(on?0xffffffff:ui.accentText);
  mic.setContentDescription(on?"Detener":"Hablar");
 }
 void hideAnswer(){answerCard.setVisibility(View.GONE);}
 void showAnswer(String head,String text){answerHead.setText(head.toUpperCase(java.util.Locale.forLanguageTag("es-MX")));answer.setText(text);answerCard.setVisibility(View.VISIBLE);}
 void refreshAccess(){
  if(access!=null)ui.state(access,Agent.live!=null?"Activa":"Inactiva",Agent.live!=null?0:1);
 }

 protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);}
 protected void onResume(){
  super.onResume();
  if(Agent.live!=null&&Agent.live.superficie!=null)Agent.live.superficie.enCasa(true);
  foreground=this;
  boolean cancelled=Agent.live!=null&&(Agent.live.mission!=null||!Agent.live.queue.isEmpty());
  if(cancelled){Agent.live.detener();getIntent().removeExtra("listen");}
  refreshModels();refreshAccess();
  if(ManosLibres.enabled(this)&&Voz.voiceReady(this)&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0){
   ManosLibres.iniciar(this);
  }
  if(!busy)status.setText(Agent.live==null?setup:ready);
  if(cancelled)status.setText("Detuve lo que estaba haciendo.");
  if(!setupShown&&(!Weights.ready(this)||!Voz.voiceReady(this))){
   setupShown=true;
   main.postDelayed(()->{if(!isFinishing()&&foreground==this)showSetupDialog();},240);
  }
  // Accesos directos del icono: si el agente está activo, la barra flotante los atiende.
  String atajo=getIntent().getStringExtra("atajo");
  if(atajo!=null){
   getIntent().removeExtra("atajo");
   if(Agent.live!=null&&Agent.live.superficie!=null){Agent.live.superficie.abrirDesdeFuera(atajo.equals("hablar"));finish();return;}
   if(atajo.equals("hablar"))getIntent().putExtra("listen",true);
  }
  if(getIntent().getBooleanExtra("listen",false)){getIntent().removeExtra("listen");if(!busy)listen();}
 }
 protected void onPause(){if(Agent.live!=null&&Agent.live.superficie!=null)Agent.live.superficie.enCasa(false);if(foreground==this)foreground=null;if(probe!=null)probe.close();stop();super.onPause();}
 void showSetupDialog(){
  Catalog.DeviceInfo dev=Catalog.inspect(this);
  Dialog dlg=new Dialog(this,android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
  dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
  card.setBackground(ui.shape(ui.papel,24,0));card.setPadding(dp(22),dp(20),dp(22),dp(20));

  LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
  Mascota m=new Mascota(this);m.insomne=true;head.addView(m,Sello.lp(dp(40),dp(40)));
  LinearLayout hTxt=new LinearLayout(this);hTxt.setOrientation(LinearLayout.VERTICAL);
  var htp=new LinearLayout.LayoutParams(0,-2,1);htp.setMarginStart(dp(12));
  hTxt.addView(ui.overline("Configuración inicial",ui.accentText));
  hTxt.addView(ui.title("Elige tus modelos",22),ui.lp(-1,-2,2));
  head.addView(hTxt,htp);
  card.addView(head);

  TextView hw=ui.text(dev.summary(),12,600,ui.muted);
  hw.setBackground(ui.shape(ui.washi,10,0));hw.setPadding(dp(12),dp(8),dp(12),dp(8));
  card.addView(hw,ui.lp(-1,-2,12));

  final Catalog.Profile[] selected={Catalog.PROFILES.get(0)};
  for(Catalog.Profile p:Catalog.PROFILES)if(p.id().equals(dev.recommendedId()))selected[0]=p;

  LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);
  View[] cards=new View[Catalog.PROFILES.size()];
  TextView progressLabel=ui.text("",13,600,ui.muted);
  ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
  bar.setMax(1000);bar.setVisibility(View.GONE);
  progressLabel.setVisibility(View.GONE);

  final AtomicBoolean downloading=new AtomicBoolean(false);
  final AtomicBoolean cancelFlag=new AtomicBoolean(false);
  final TextView[] actionBtn=new TextView[1];

  Runnable paint=()->{
   for(int i=0;i<Catalog.PROFILES.size();i++){
    Catalog.Profile p=Catalog.PROFILES.get(i);
    boolean on=selected[0].id().equals(p.id());
    cards[i].setBackground(ui.press(ui.shape(on?ui.accentSoft:ui.washi,14,on?ui.accent:ui.line),14));
   }
   if(!downloading.get()&&actionBtn[0]!=null){
    boolean inst=Catalog.isInstalled(this,selected[0]);
    actionBtn[0].setText(inst?"Ya instalado · Listo":"Descargar "+selected[0].title()+" ("+Catalog.fmtGb(selected[0].totalBytes())+")");
   }
  };

  for(int i=0;i<Catalog.PROFILES.size();i++){
   Catalog.Profile p=Catalog.PROFILES.get(i);
   boolean rec=p.id().equals(dev.recommendedId());
   boolean inst=Catalog.isInstalled(this,p);
   LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);
   item.setPadding(dp(14),dp(12),dp(14),dp(12));
   LinearLayout row1=new LinearLayout(this);row1.setGravity(Gravity.CENTER_VERTICAL);
   row1.addView(ui.text(p.title(),16,800,ui.sumi),new LinearLayout.LayoutParams(0,-2,1));
   if(inst)row1.addView(ui.pill("Instalado",ui.jadeText,ui.jadeSoft,ui.jade));
   else if(rec)row1.addView(ui.pill("Recomendado",ui.accentText,ui.accentSoft,ui.accent));
   item.addView(row1);
   item.addView(ui.text(p.aiName()+" + "+p.voiceName()+" · "+Catalog.fmtGb(p.totalBytes()),13,700,ui.sumi),ui.lp(-1,-2,4));
   item.addView(ui.text(p.subtitle(),12,500,ui.muted),ui.lp(-1,-2,2));
   item.setOnClickListener(v->{if(!downloading.get()){selected[0]=p;paint.run();}});
   list.addView(item,ui.lp(-1,-2,i==0?0:8));
   cards[i]=item;
  }
  card.addView(list,ui.lp(-1,-2,12));
  card.addView(progressLabel,ui.lp(-1,-2,12));
  card.addView(bar,ui.lp(-1,dp(6),6));

  actionBtn[0]=ui.primary("",()->{
   if(downloading.get()){
    cancelFlag.set(true);
    progressLabel.setText("Cancelando…");
    return;
   }
   Catalog.Profile p=selected[0];
   if(Catalog.isInstalled(this,p)){dlg.dismiss();refreshModels();return;}
   downloading.set(true);cancelFlag.set(false);Weights.copying=true;
   dlg.setCancelable(false);
   progressLabel.setVisibility(View.VISIBLE);bar.setVisibility(View.VISIBLE);bar.setProgress(0);
   progressLabel.setText("Conectando con Hugging Face…");
   actionBtn[0].setText("Cancelar descarga");
   refreshModels();
   ioWorker.execute(()->Catalog.downloadProfile(this,p,cancelFlag,new Catalog.Listener(){
    public void onProgress(String label,long done,long total){
     int pct=total>0?(int)Math.min(1000,(done*1000L)/total):0;
     bar.setProgress(pct);
     progressLabel.setText(label+" ("+Catalog.fmtGb(done)+" / "+Catalog.fmtGb(total)+")");
    }
    public void onDone(boolean ok,String message){
     downloading.set(false);Weights.copying=false;dlg.setCancelable(true);
     refreshModels();
     progressLabel.setText(message);
     if(ok){
      bar.setProgress(1000);
      status.setText(message);
      main.postDelayed(()->{if(dlg.isShowing())dlg.dismiss();},900);
     }else{
      paint.run();
     }
    }
   }));
  });
  paint.run();
  card.addView(actionBtn[0],ui.lp(-1,-2,16));
  card.addView(ui.secondary("Ahora no",()->{if(!downloading.get())dlg.dismiss();}),ui.lp(-1,-2,8));

  ScrollView sv=new ScrollView(this);sv.setVerticalScrollBarEnabled(false);sv.addView(card);
  dlg.setContentView(sv);
  Window dw=dlg.getWindow();
  if(dw!=null){
   dw.setBackgroundDrawableResource(android.R.color.transparent);
   dw.setLayout((int)(getResources().getDisplayMetrics().widthPixels*0.92f),ViewGroup.LayoutParams.WRAP_CONTENT);
  }
  dlg.show();
 }
 void refreshModels(){
  boolean cpu=prefs().getBoolean("cpu",false);
  if(where!=null)where.setText(Voz.voiceReady(this)?Voz.voiceName(this)+" · local":"Sin modelo de voz");
  if(modelTitle!=null)modelTitle.setText(Weights.modelName(this)+" · "+Voz.voiceName(this));
  if(Weights.copying){ui.state(models,"Descargando…",1);ui.state(engine,"Descargando",1);return;}
  if(Weights.ready(this)){
   String tag=Weights.modelTag(this);
   ui.state(models,"Listo · "+(cpu?"CPU":"NPU"),0);
   ui.state(engine,cpu?"Local "+tag+" · CPU":"Local "+tag+" · NPU",0);
  }else{
   ui.state(models,Weights.file(this,0).isFile()?"Falta el proyector":Weights.file(this,1).isFile()?"Falta el modelo":"Sin descargar",1);
   ui.state(engine,"Solo órdenes rápidas",1);
  }
  engine.setBackground(ui.shape(Weights.ready(this)?ui.jadeSoft:ui.ocreSoft,999,0));
 }
 void pick(int i){
  if(!Weights.copying)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),30+i);
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(result!=RESULT_OK||data==null||code<30||code>31||Weights.copying)return;
  Weights.copying=true;refreshModels();
  ioWorker.execute(()->{
   boolean ok=false;
   try{Weights.install(this,data.getData(),code-30);ok=true;}catch(Exception ignored){}
   Weights.copying=false;boolean success=ok;
   main.post(()->{refreshModels();status.setText(success?"Archivo verificado.":"Archivo incorrecto o falta espacio. Revisa la guía.");});
  });
 }
 void solve(){run(true);}
 void automatic(){run(false);}
 void run(boolean vision){
  stop();hideAnswer();
  Orden.ejecutar(this,field.getText().toString(),vision,new Orden.Salida(){
   public void respuesta(String titulo,String texto){showAnswer(titulo,texto);status.setText("Lo resolví sin mirar la pantalla.");}
   public void error(String texto){refreshModels();status.setText(texto);}
   public void inicio(){finish();}
  });
 }
 static void unpack(Context c,String name)throws IOException{
  File root=new File(c.getFilesDir(),name);
  File marker=new File(root,".ready");
  if(marker.isFile())return;
  unpackRec(c,name);
  if(root.isDirectory())try{marker.createNewFile();}catch(IOException ignored){}
 }
 private static void unpackRec(Context c,String name)throws IOException{
  File file=new File(c.getFilesDir(),name);
  String[] names=c.getAssets().list(name);
  if(names!=null&&names.length>0){file.mkdirs();for(String child:names)unpackRec(c,name+"/"+child);return;}
  if(file.isFile())return;
  file.getParentFile().mkdirs();
  File tmp=new File(file+".part");
  try(InputStream in=c.getAssets().open(name);OutputStream out=new FileOutputStream(tmp)){in.transferTo(out);}
  if(!tmp.renameTo(file))throw new IOException();
 }
 public void onRequestPermissionsResult(int code,String[] p,int[] g){
  super.onRequestPermissionsResult(code,p,g);
  if(g.length>0&&g[0]==0){
   if(code==2)ManosLibres.iniciar(this);else listen();
  }else status.setText("Micrófono desactivado. Puedes escribir.");
 }
 void stop(){busy=false;if(mic!=null)micState(false);voz.detener();}
 void listen(){
  if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},1);return;}
  if(Agent.live!=null&&Weights.isMai(this))Agent.live.releaseWarmIfTight();
  busy=true;micState(true);hideAnswer();
  voz.escuchar(this,new Voz.Oyente(){
   public void estado(String t){status.setText(t);if(t.startsWith("Te escucho"))field.setText("");}
   public void parcial(String t){field.setText(t);field.setSelection(t.length());}
   public void listo(String t){busy=false;micState(false);status.setText(t.isBlank()?"No te escuché. Inténtalo otra vez.":"Revisa la orden y pulsa Hacerlo.");}
   public void fallo(String t){busy=false;micState(false);status.setText(t);}
  });
 }
}
