package mx.local.lupa;

import android.animation.ValueAnimator;
import android.content.*;
import android.graphics.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.*;
import android.widget.*;

// tomo. sobre cualquier app: una burbuja chiquita con el personaje dentro. Mientras trabaja no se estira ni cuenta
// nada: un aro gira a su alrededor y lo que hace se ve en la pantalla misma. Solo crece para mostrar lo que dictas,
// dejarte escribir o dar una respuesta. Si algo es delicado, el permiso se pide pegado al objetivo.
// Todo son capas de accesibilidad del propio servicio.
final class Superficie {
 final Agent a;
 final WindowManager wm;
 final Sello ui;
 final Context c;

 // El globo: la burbuja que se estira.
 Globo globo;LinearLayout pildora,cuerpo;Mascota mascota;Frase frase;EditText campo;Boton accion;
 WindowManager.LayoutParams pg;
 FrameLayout papelera;
 LinearLayout permiso;WindowManager.LayoutParams pper;
 Escena escena;WindowManager.LayoutParams pesc;

 static final int QUIETA=0,ESCUCHA=1,ESCRIBE=2,TRABAJA=3,PREGUNTA=4,AVISO=5;
 int fase=QUIETA;
 boolean burbujaVisible,trabajando,escuchando,vision,derecha=true,casa;
 int yBase=-1;
 String transcripcion="";
 Runnable siPendiente,noPendiente;
 final Runnable plegarSolo=this::plegarSiQuieta;
 static final PathInterpolator SALTO=new PathInterpolator(.3f,1.3f,.5f,1f);
 static final int PAPEL=0xfff1ebe1,OCRE=0xffe0ab45,BERMELLON=0xffc23b22,TINTA=0xf518161a,JADE=0xff45b09e;
 static final int LADO=40,MARGEN=1,AIRE=5;

 Superficie(Agent agent){
  a=agent;
  c=new ContextThemeWrapper(agent,android.R.style.Theme_Material_NoActionBar);
  wm=agent.getSystemService(WindowManager.class);
  ui=Sello.oscuro(c);
 }
 int dp(float x){return ui.dp(x);}
 Rect pantalla(){return wm.getCurrentWindowMetrics().getBounds();}
 Insets barras(){return wm.getCurrentWindowMetrics().getWindowInsets().getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());}
 static WindowManager.LayoutParams capa(int w,int h,int flags){
  var p=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,flags|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.TRANSLUCENT);
  p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
  return p;
 }
 static final int NF=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,NT=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
  NTM=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,NL=WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
  LS=WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,FUERA=WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
 void agregar(View v,WindowManager.LayoutParams p){try{wm.addView(v,p);}catch(RuntimeException ignored){}}
 void actualizar(View v,WindowManager.LayoutParams p){if(v!=null&&v.isAttachedToWindow())try{wm.updateViewLayout(v,p);}catch(RuntimeException ignored){}}
 void quitar(View v){if(v!=null&&v.isAttachedToWindow())try{wm.removeViewImmediate(v);}catch(RuntimeException ignored){}}

 // ---------- Escena (cursor) ----------
 Escena escena(){
  if(escena==null){
   escena=new Escena(ui);
   escena.alApuntar=this::esquivar;
   pesc=capa(-1,-1,NF|NT|NL|LS);
   agregar(escena,pesc);
   // El globo siempre por encima del cursor, para que nunca lo tape a él.
   if(globo!=null&&globo.isAttachedToWindow()){quitar(globo);agregar(globo,pg);}
  }
  return escena;
 }

 // ---------- El globo ----------
 final class Globo extends FrameLayout{
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path check=new Path();
  Globo(){super(c);setPadding(dp(AIRE),dp(AIRE),dp(AIRE),dp(AIRE));setClipToPadding(false);setClipChildren(false);}
  // Aro y palomita: lo único que la burbuja dice mientras trabaja, escucha o termina.
  protected void dispatchDraw(Canvas k){
   super.dispatchDraw(k);
   if(escondida||cuerpo.getVisibility()==View.VISIBLE)return;
   float d=ui.dp(1),x=pildora.getLeft()+pildora.getWidth()/2f,y=pildora.getTop()+pildora.getHeight()/2f,r=pildora.getHeight()/2f+1.5f*d;
   long t=android.os.SystemClock.uptimeMillis();
   p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(3*d);
   if(fase==TRABAJA){
    p.setColor(0xffe8573b);k.drawArc(x-r,y-r,x+r,y+r,(t%1100)*360f/1100,80,false,p);
    postInvalidateOnAnimation();
   }else if(fase==ESCUCHA){
    p.setColor(OCRE);p.setAlpha(Math.round(150+105*(float)Math.sin(t/260.0)));k.drawCircle(x,y,r,p);
    postInvalidateOnAnimation();
   }else if(fase==PREGUNTA){p.setColor(OCRE);k.drawCircle(x,y,r,p);
   }else if(hecho){
    float q=8*d,cx=derecha?x-r*.72f:x+r*.72f,cy=y+r*.72f;
    p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);k.drawCircle(cx,cy,q+1.5f*d,p);p.setColor(JADE);k.drawCircle(cx,cy,q,p);
    check.rewind();check.moveTo(cx-3.6f*d,cy+.2f*d);check.lineTo(cx-1*d,cy+2.8f*d);check.lineTo(cx+3.8f*d,cy-2.6f*d);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(0xffffffff);k.drawPath(check,p);
   }
  }
  public boolean dispatchTouchEvent(MotionEvent e){
   if(e.getActionMasked()==MotionEvent.ACTION_OUTSIDE){fuera();return true;}
   return super.dispatchTouchEvent(e);
  }
  public boolean dispatchKeyEvent(KeyEvent e){
   if(e.getKeyCode()==KeyEvent.KEYCODE_BACK&&e.getAction()==KeyEvent.ACTION_UP){plegar();return true;}
   return super.dispatchKeyEvent(e);
  }
 }
 // Un texto que mide lo que ocupa su renglón más largo, sin aire de más a la derecha.
 final class Frase extends TextView{
  Frase(){
   super(c);setTextSize(TypedValue.COMPLEX_UNIT_SP,14);setTypeface(ui.sans(650));setTextColor(PAPEL);setIncludeFontPadding(false);
   setLineSpacing(0,1.18f);setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
  }
  protected void onMeasure(int w,int h){
   super.onMeasure(w,h);
   Layout l=getLayout();if(l==null||l.getLineCount()<2)return;
   float m=0;for(int i=0;i<l.getLineCount();i++)m=Math.max(m,l.getLineWidth(i));
   int justo=(int)Math.ceil(m)+getPaddingLeft()+getPaddingRight();
   if(justo<getMeasuredWidth())super.onMeasure(MeasureSpec.makeMeasureSpec(justo,MeasureSpec.EXACTLY),h);
  }
 }
 final class Boton extends FrameLayout{
  final Sello.Icon icono;
  Boton(int forma){
   super(c);setClickable(true);setFocusable(true);
   icono=new Sello.Icon(c,forma,PAPEL);
   addView(icono,new FrameLayout.LayoutParams(dp(18),dp(18),Gravity.CENTER));
  }
  void como(int forma,int fondo,String desc,Runnable r){
   icono.kind(forma);setContentDescription(desc);
   setBackground(ui.press(ui.shape(fondo,999,0),999));setOnClickListener(v->r.run());
  }
 }
 void construir(){
  globo=new Globo();
  pildora=new LinearLayout(c);pildora.setGravity(Gravity.CENTER_VERTICAL);
  pildora.setPadding(dp(4),dp(4),dp(4),dp(4));pildora.setElevation(dp(3));
  fondo(false);
  mascota=new Mascota(c);

  cuerpo=new LinearLayout(c);cuerpo.setOrientation(LinearLayout.VERTICAL);cuerpo.setVisibility(View.GONE);
  frase=new Frase();
  cuerpo.addView(frase,new LinearLayout.LayoutParams(-2,-2));
  campo=new EditText(c);campo.setHint("Pídele algo a tomo.");campo.setMaxLines(3);
  campo.setTextSize(TypedValue.COMPLEX_UNIT_SP,15);campo.setTypeface(ui.sans(600));campo.setTextColor(PAPEL);campo.setHintTextColor(0xff8f8579);
  campo.setBackground(null);campo.setPadding(0,dp(8),0,dp(8));
  campo.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
  campo.setImeOptions(EditorInfo.IME_ACTION_SEND);
  campo.setOnEditorActionListener((v,id,ev)->{enviarCampo();return true;});
  var cursor=new android.graphics.drawable.GradientDrawable();cursor.setColor(0xffe8573b);cursor.setSize(dp(2),dp(18));campo.setTextCursorDrawable(cursor);
  campo.setVisibility(View.GONE);
  cuerpo.addView(campo,new LinearLayout.LayoutParams(dp(210),-2));
  accion=new Boton(Sello.Icon.ENVIAR);accion.como(Sello.Icon.ENVIAR,BERMELLON,"Enviar",this::enviarCampo);accion.setVisibility(View.GONE);

  globo.addView(pildora,new FrameLayout.LayoutParams(-2,-2));
  pildora.setOnTouchListener(new Arrastre());
  pildora.setContentDescription("tomo. Toca para hablarle; mantén pulsado para escribirle.");

  var prefs=a.getSharedPreferences("sico",0);
  derecha=prefs.getBoolean("bder",true);
  pg=capa(-2,-2,NF|NTM|NL|FUERA);
  pg.gravity=Gravity.TOP|(derecha?Gravity.RIGHT:Gravity.LEFT);
  pg.x=dp(MARGEN);
  lado();
  yBase=prefs.getInt("by",Math.round(pantalla().height()*.42f));pg.y=yBase;
  pg.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
 }
 // Dentro de su ventana, la píldora se pega al borde de la pantalla: al plegarse no salta.
 void lado(){
  var lp=(FrameLayout.LayoutParams)pildora.getLayoutParams();
  lp.gravity=Gravity.CENTER_VERTICAL|(derecha?Gravity.RIGHT:Gravity.LEFT);pildora.setLayoutParams(lp);
  // El personaje queda del lado del borde y la frase crece hacia el centro de la pantalla.
  pildora.removeAllViews();
  var cp=new LinearLayout.LayoutParams(-2,-2);cp.setMarginStart(dp(derecha?10:8));cp.setMarginEnd(dp(derecha?8:10));
  View[] orden=derecha?new View[]{accion,cuerpo,mascota}:new View[]{mascota,cuerpo,accion};
  for(View v:orden)pildora.addView(v,v==mascota?Sello.lp(dp(LADO),dp(LADO)):v==accion?Sello.lp(dp(36),dp(36)):cp);
 }
 void fondo(boolean bloque){pildora.setBackground(ui.shape(TINTA,bloque?20:999,0x24ffffff));}

 void burbuja(boolean on){
  a.getSharedPreferences("sico",0).edit().putBoolean("burbuja",on).apply();
  if(on)mostrarBurbuja();else ocultarBurbuja();
 }
 void mostrarBurbuja(){
  if(!a.getSharedPreferences("sico",0).getBoolean("burbuja",true))return;
  burbujaVisible=true;sincronizar();
 }
 void ocultarBurbuja(){burbujaVisible=false;sincronizar();}
 // Con la casa de tomo. abierta, la burbuja no hace falta.
 void enCasa(boolean dentro){casa=dentro;sincronizar();}
 // El globo existe si la burbuja está activa o si tomo. tiene algo que decir.
 void sincronizar(){
  boolean ver=(burbujaVisible&&!casa||fase!=QUIETA)&&!a.locked();
  if(ver){
   if(globo==null)construir();
   if(!globo.isAttachedToWindow())agregar(globo,pg);
  }else if(globo!=null)quitar(globo);
 }

 // ---------- Arrastrar, tocar ----------
 final class Arrastre implements View.OnTouchListener{
  float dx,dy;int sx,sy;boolean movio,largo;
  final Runnable pulsacionLarga=()->{if(!movio&&(fase==QUIETA||fase==ESCUCHA)){largo=true;escribir();}};
  public boolean onTouch(View v,MotionEvent e){
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN -> {dx=e.getRawX();dy=e.getRawY();sx=pg.x;sy=pg.y;movio=largo=false;mascota.animate().scaleX(.9f).scaleY(.9f).setDuration(90);a.h.postDelayed(pulsacionLarga,480);}
    case MotionEvent.ACTION_MOVE -> {
     float mx=e.getRawX()-dx,my=e.getRawY()-dy;
     if(!movio&&Math.hypot(mx,my)>dp(8)){movio=true;a.h.removeCallbacks(pulsacionLarga);if(fase==QUIETA)mostrarPapelera(true);}
     if(movio){pg.x=Math.round(derecha?sx-mx:sx+mx);pg.y=Math.round(sy+my);actualizar(globo,pg);if(fase==QUIETA)resaltarPapelera(sobrePapelera(e));}
    }
    case MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {
     a.h.removeCallbacks(pulsacionLarga);mascota.animate().scaleX(1).scaleY(1).setDuration(120);
     if(movio){
      boolean cerrar=fase==QUIETA&&sobrePapelera(e);mostrarPapelera(false);
      if(cerrar){burbuja(false);Toast.makeText(a,"Burbuja oculta. Vuelve a activarla desde tomo.",Toast.LENGTH_LONG).show();}
      else pegarAlBorde();
     }else if(!largo&&e.getActionMasked()==MotionEvent.ACTION_UP){
      // Con el teléfono ocupado el aviso puede llegar tarde: cuenta lo que duró el dedo.
      if(e.getEventTime()-e.getDownTime()>=480)pulsacionLarga.run();else tocar();
     }
    }
   }
   return true;
  }
 }
 void pegarAlBorde(){
  Rect s=pantalla();int w=globo.getWidth(),h=globo.getHeight();
  int izquierda=derecha?s.width()-w-pg.x:pg.x;
  derecha=izquierda+w/2>s.width()/2;
  pg.gravity=Gravity.TOP|(derecha?Gravity.RIGHT:Gravity.LEFT);
  pg.x=derecha?s.width()-w-izquierda:izquierda;
  lado();
  Insets b=barras();
  pg.y=Math.max(b.top+dp(8),Math.min(pg.y,s.height()-h-b.bottom-dp(24)));
  yBase=pg.y;
  actualizar(globo,pg);
  var an=ValueAnimator.ofInt(pg.x,dp(MARGEN));an.setDuration(260);an.setInterpolator(SALTO);
  an.addUpdateListener(x->{pg.x=(int)x.getAnimatedValue();actualizar(globo,pg);});an.start();
  a.getSharedPreferences("sico",0).edit().putBoolean("bder",derecha).putInt("by",yBase).apply();
 }
 void moverA(int y){
  if(globo==null)return;
  var an=ValueAnimator.ofInt(pg.y,y);an.setDuration(320);an.setInterpolator(SALTO);
  an.addUpdateListener(x->{pg.y=(int)x.getAnimatedValue();actualizar(globo,pg);});an.start();
 }
 void mostrarPapelera(boolean on){
  if(!on){quitar(papelera);return;}
  if(papelera==null){
   papelera=new FrameLayout(c);
   Sello.Icon x=new Sello.Icon(c,Sello.Icon.CLOSE,PAPEL);x.setPadding(dp(16),dp(16),dp(16),dp(16));
   papelera.addView(x,new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.CENTER));
   papelera.setBackground(ui.shape(0xe61e1c20,999,0x66f1ebe1));
  }
  var p=capa(dp(64),dp(64),NF|NT|NL);p.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;p.y=dp(72);
  agregar(papelera,p);
 }
 boolean sobrePapelera(MotionEvent e){
  Rect s=pantalla();
  return Math.hypot(e.getRawX()-s.width()/2f,e.getRawY()-(s.height()-dp(104)))<dp(80);
 }
 void resaltarPapelera(boolean on){if(papelera!=null){papelera.animate().scaleX(on?1.25f:1).scaleY(on?1.25f:1).setDuration(100);}}

 void tocar(){
  switch(fase){
   case QUIETA -> escuchar();
   case ESCUCHA -> {
    // Tocarlo mientras escucha: «ya terminé de hablar».
    if(Escucha.terminar()){mascota().estado(Mascota.PIENSA);break;}
    String t=transcripcion;
    if(!t.isBlank())enviar(t);else plegar();
   }
   // Tocarlo mientras trabaja lo detiene.
   case TRABAJA -> a.detener();
   // Una respuesta cortada se abre completa con el primer toque.
   case AVISO -> {if(cortada()){frase.setMaxLines(18);a.h.removeCallbacks(plegarSolo);plegarEn(20000);}else plegar();}
   default -> {}
  }
 }
 boolean cortada(){
  Layout l=frase.getLayout();
  return frase.isShown()&&frase.getMaxLines()<18&&l!=null&&l.getLineCount()>0&&l.getEllipsisCount(l.getLineCount()-1)>0;
 }
 void fuera(){
  if(fase==ESCRIBE&&campo.length()>0)return;
  if(fase==ESCUCHA||fase==ESCRIBE||fase==AVISO)plegar();
 }

 // ---------- Desplegar y plegar ----------
 // Sin texto, la burbuja se queda del mismo tamaño; con texto, crece justo lo que mide.
 boolean hecho;
 void desplegar(int nueva,CharSequence texto){
  a.h.removeCallbacks(plegarSolo);
  fase=nueva;hecho=false;
  sincronizar();
  boolean antes=cuerpo.getVisibility()==View.VISIBLE,escribe=nueva==ESCRIBE,abre=escribe||texto!=null&&texto.length()>0;
  accion.setVisibility(escribe?View.VISIBLE:View.GONE);
  campo.setVisibility(escribe?View.VISIBLE:View.GONE);
  frase.setVisibility(escribe?View.GONE:View.VISIBLE);
  cuerpo.setVisibility(abre?View.VISIBLE:View.GONE);
  boolean bloque=false;
  if(abre&&!escribe){
   int max=Math.min(pantalla().width()-dp(110),dp(nueva==AVISO?250:210));
   boolean dicta=nueva==ESCUCHA;
   frase.setMaxWidth(max);frase.setSingleLine(dicta);frase.setMaxLines(dicta?1:6);
   frase.setEllipsize(dicta?TextUtils.TruncateAt.START:TextUtils.TruncateAt.END);
   frase.setText(texto);
   frase.measure(View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
   bloque=frase.getLineCount()>2;
   frase.setPadding(0,bloque?dp(8):0,0,bloque?dp(8):0);
  }
  fondo(bloque);
  if(abre&&!antes){cuerpo.setAlpha(0);cuerpo.animate().alpha(1).setDuration(160);}
  pildora.setContentDescription(abre&&!escribe?"tomo. "+texto:switch(nueva){case TRABAJA -> "tomo. está trabajando. Toca para detenerlo.";case ESCUCHA -> "tomo. te escucha";case PREGUNTA -> "tomo. espera tu permiso";default -> "tomo.";});
  pg.flags=(escribe?0:NF)|NTM|NL|FUERA|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
  actualizar(globo,pg);globo.invalidate();
 }
 void plegar(){
  a.h.removeCallbacks(plegarSolo);
  if(escuchando)Escucha.detener();
  quitarPermiso();
  if(globo==null){fase=QUIETA;return;}
  enfocar(false);
  fase=QUIETA;hecho=false;
  cuerpo.setVisibility(View.GONE);accion.setVisibility(View.GONE);fondo(false);
  pildora.setContentDescription("tomo. Toca para hablarle; mantén pulsado para escribirle.");
  mascota.estado(Mascota.REPOSO);globo.invalidate();
  pg.flags=NF|NTM|NL|FUERA|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
  if(pg.y!=yBase&&yBase>=0)moverA(yBase);
  actualizar(globo,pg);
  sincronizar();
 }
 void plegarSiQuieta(){if(!trabajando&&!escuchando&&fase!=PREGUNTA&&!(fase==ESCRIBE&&campo.length()>0))plegar();}
 void plegarEn(long ms){a.h.removeCallbacks(plegarSolo);a.h.postDelayed(plegarSolo,ms);}
 void enfocar(boolean on){
  if(globo==null||!globo.isAttachedToWindow())return;
  mascota.insomne=on;mascota.despertar();
  var imm=a.getSystemService(InputMethodManager.class);
  if(on){
   pg.flags&=~NF;actualizar(globo,pg);
   a.h.postDelayed(()->{campo.requestFocus();imm.showSoftInput(campo,0);},160);
  }else{
   imm.hideSoftInputFromWindow(campo.getWindowToken(),0);campo.clearFocus();
  }
 }

 // ---------- Hablar y escribir ----------
 // Lo dictado desde la burbuja, el widget o el mosaico se ejecuta solo; lo que llega desde fuera de tomo.
 // (un acceso directo que cualquier app podría lanzar) se queda escrito y espera tu toque.
 boolean autoEnviar=true;
 void abrirDesdeFuera(boolean escuchar){autoEnviar=false;abrirGlobo(escuchar);}
 void abrir(boolean escuchar){autoEnviar=true;abrirGlobo(escuchar);}
 void abrirGlobo(boolean escuchar){
  if(a.locked())return;
  if(trabajando){sincronizar();return;}
  if(escuchar)escuchar();else escribir();
 }
 void escuchar(){
  transcripcion="";
  if(Weights.isMai(a))a.releaseWarmIfTight();
  mascota().estado(Mascota.ESCUCHA);
  desplegar(ESCUCHA,null);
  Escucha.iniciar(a);
 }
 void escribir(){
  if(escuchando)Escucha.detener();
  if(!Voz.isParakeetLoaded())a.prewarmEngine(null);
  mascota().estado(Mascota.REPOSO);
  if(!transcripcion.isBlank()&&campo.length()==0){campo.setText(transcripcion);campo.setSelection(campo.length());}
  desplegar(ESCRIBE,null);
  // Arriba, lejos del teclado.
  Rect s=pantalla();int alto=Math.round(s.height()*.3f);
  if(pg.y>alto)moverA(Math.max(barras().top+dp(12),alto));
  enfocar(true);
 }
 Mascota mascota(){if(globo==null)construir();return mascota;}

 void escuchando(boolean on){
  escuchando=on;
  if(on){if(fase!=ESCUCHA){transcripcion="";mascota().estado(Mascota.ESCUCHA);desplegar(ESCUCHA,null);}}
  else if(fase==ESCUCHA&&transcripcion.isBlank())plegar();
 }
 void dictado(String t){transcripcion=t;if(fase==ESCUCHA&&!t.isBlank()){if(cuerpo.getVisibility()==View.VISIBLE)frase.setText(t);else desplegar(ESCUCHA,t);}}
 void dictadoFinal(String t){
  escuchando=false;
  if(t==null||t.isBlank()){aviso("No te escuché");return;}
  transcripcion=t;
  if(autoEnviar){
   mascota().estado(Mascota.PIENSA);desplegar(ESCUCHA,t);
   enviar(t);
  }else escribir();
 }
 void enviarCampo(){String t=campo.getText().toString().strip();if(!t.isEmpty())enviar(t);}
 void enviar(String t){
  enfocar(false);
  Orden.ejecutar(a,t,vision,new Orden.Salida(){
   public void respuesta(String titulo,String texto){campo.setText("");transcripcion="";responder(texto);}
   public void error(String texto){fallo(texto);}
   public void inicio(){campo.setText("");transcripcion="";tarea(t);}
  });
 }

 // ---------- Lo que hace el agente ----------
 void tarea(String orden){
  trabajando=true;
  mascota().estado(Mascota.PIENSA);
  desplegar(TRABAJA,null);
  if(pg.y!=yBase&&yBase>=0)moverA(yBase);
 }
 // El texto del paso no se escribe en pantalla: queda para lectores de pantalla.
 void paso(String texto){trabaja(Mascota.ACTUA,texto);}
 void pensando(String texto){trabaja(Mascota.PIENSA,texto);}
 void trabaja(int estado,String texto){
  if(!trabajando)return;
  mascota().estado(estado);
  if(fase!=TRABAJA)desplegar(TRABAJA,null);
  if(texto!=null&&!texto.isBlank())pildora.setContentDescription("tomo. "+texto+". Toca para detenerlo.");
 }
 void listo(){
  trabajando=false;
  mascota().estado(Mascota.LISTO);
  desplegar(AVISO,null);hecho=true;globo.invalidate();
  pildora.setContentDescription("tomo. Listo");
  if(escena!=null)escena.desvanecer(600);
  ManosLibres.marcarActividad();
  plegarEn(1800);
 }
 void detenida(){
  trabajando=false;
  Habla.callar();
  if(escena!=null)escena.limpiar();
  plegar();
 }
 void responder(String texto){
  decir(Mascota.LISTO,texto);
  Habla.decir(a,texto);
  ManosLibres.marcarActividad();
  a.h.postDelayed(()->{if(!trabajando&&fase==AVISO)mascota.estado(Mascota.REPOSO);},2400);
  plegarEn(Math.min(15000,3500+50L*texto.length()));
 }
 void fallo(String texto){decir(Mascota.ERROR,sinPunto(texto));Habla.decir(a,sinPunto(texto));plegarEn(3500);}
 void aviso(String texto){decir(Mascota.REPOSO,sinPunto(texto));plegarEn(2500);}
 void decir(int estado,String texto){
  trabajando=false;quitarPermiso();
  if(escena!=null)escena.limpiar();
  mascota().estado(estado);
  desplegar(AVISO,texto);
 }
 static String sinPunto(String t){return t.endsWith(".")&&t.indexOf('.')==t.length()-1?t.substring(0,t.length()-1):t;}

 // ---------- Permiso ----------
 // Solo para lo delicado: «✕ | ✓ Enviar» pegado al objetivo, que queda marcado con el anillo ocre.
 void preguntar(String accion,Rect objetivo,Runnable si,Runnable no){
  // Basta el verbo: el resto ya se lee en el objetivo.
  String verbo=accion.length()>14&&accion.indexOf(' ')>2?accion.substring(0,accion.indexOf(' ')):accion;
  siPendiente=si;noPendiente=no;
  mascota().estado(Mascota.PREGUNTA);
  desplegar(PREGUNTA,null);
  Habla.decir(a,"¿Quieres que haga "+verbo+"? Di sí o no.");
  ManosLibres.marcarActividad();
  quitarPermiso();
  permiso=new LinearLayout(c);permiso.setGravity(Gravity.CENTER_VERTICAL);permiso.setPadding(dp(4),dp(4),dp(4),dp(4));
  permiso.setBackground(ui.shape(TINTA,999,0x24ffffff));
  Boton x=new Boton(Sello.Icon.CLOSE);x.como(Sello.Icon.CLOSE,0x1ff1ebe1,"No",()->decidir(false));
  permiso.addView(x,Sello.lp(dp(40),dp(40)));
  LinearLayout ok=new LinearLayout(c);ok.setGravity(Gravity.CENTER);ok.setPadding(dp(12),0,dp(16),0);
  ok.setBackground(ui.press(ui.shape(BERMELLON,999,0),999));ok.setOnClickListener(v->decidir(true));
  ok.addView(new Sello.Icon(c,Sello.Icon.CHECK,0xffffffff),Sello.lp(dp(18),dp(18)));
  TextView t=ui.text(verbo,14,750,0xffffffff);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setMaxWidth(dp(180));
  var tp=new LinearLayout.LayoutParams(-2,-2);tp.setMarginStart(dp(6));ok.addView(t,tp);
  ok.setContentDescription("Sí: "+verbo);
  var op=new LinearLayout.LayoutParams(-2,dp(40));op.setMarginStart(dp(4));permiso.addView(ok,op);
  int libre=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);permiso.measure(libre,libre);
  int w=permiso.getMeasuredWidth(),h=permiso.getMeasuredHeight();
  Rect s=pantalla();Insets b=barras();
  pper=capa(-2,-2,NF|NTM|NL|LS);pper.gravity=Gravity.TOP|Gravity.LEFT;
  if(objetivo==null){
   pper.x=derecha?s.width()-dp(LADO+AIRE*2+16)-w:dp(LADO+AIRE*2+16);pper.y=pg.y+dp(AIRE);
  }else{
   pper.x=Math.max(dp(8),Math.min(objetivo.centerX()-w/2,s.width()-w-dp(8)));
   pper.y=objetivo.bottom+dp(14);
   if(pper.y+h>s.height()-b.bottom-dp(8))pper.y=objetivo.top-h-dp(14);
   if(pper.y<b.top+dp(8))pper.y=s.height()/2-h/2;
   escena().apuntar(objetivo,null,true,null);
   Rect zona=new Rect(pper.x,pper.y,pper.x+w,pper.y+h);zona.union(objetivo);esquivar(zona);
  }
  agregar(permiso,pper);
  permiso.setAlpha(0);permiso.setTranslationY(dp(6));permiso.animate().alpha(1).translationY(0).setDuration(160);
 }
 void quitarPermiso(){if(permiso!=null){quitar(permiso);permiso=null;}}
 void decidir(boolean si){
  Runnable r=si?siPendiente:noPendiente;siPendiente=noPendiente=null;
  quitarPermiso();
  if(si){mascota.estado(Mascota.ACTUA);desplegar(TRABAJA,null);}
  if(r!=null)r.run();
 }
 // Si el cursor va hacia donde está el globo, el globo se cambia de mitad.
 void esquivar(Rect r){
  if(globo==null||!globo.isAttachedToWindow()||r==null)return;
  Rect s=pantalla();int w=globo.getWidth(),h=globo.getHeight();
  int izq=derecha?s.width()-w-pg.x:pg.x;
  Rect yo=new Rect(izq-dp(16),pg.y-dp(16),izq+w+dp(16),pg.y+h+dp(16));
  if(!Rect.intersects(yo,r))return;
  Insets b=barras();
  moverA(r.exactCenterY()>s.height()/2f?b.top+dp(16):Math.round(s.height()*.62f));
 }

 // ---------- Convivencia con el agente ----------
 // Antes de cada captura las capas se vuelven transparentes dos cuadros, para que el modelo vea solo la app.
 boolean escondida;
 View[] capas(){return new View[]{globo,escena,papelera,permiso};}
 void esconder(Runnable captura){
  boolean alguna=false;
  for(View v:capas())if(v!=null&&v.isAttachedToWindow()&&v.getVisibility()==View.VISIBLE&&v.getAlpha()>0f){alguna=true;break;}
  if(!alguna){captura.run();return;}
  escondida=true;
  for(View v:capas())if(v!=null)v.setAlpha(0);
  Choreographer.getInstance().postFrameCallback(t1->Choreographer.getInstance().postFrameCallback(t2->captura.run()));
  a.h.postDelayed(this::mostrar,2500);
 }
 void mostrar(){
  if(globo!=null&&globo.isAttachedToWindow()&&(pg.flags&NT)!=0)atravesar(false,null);
  if(!escondida)return;escondida=false;
  for(View v:capas())if(v!=null){v.setAlpha(1);v.invalidate();}
 }
 // Mientras el agente toca la pantalla, el globo deja pasar el gesto.
 void atravesar(boolean on,Runnable despues){
  if(globo!=null&&globo.isAttachedToWindow()){pg.flags=on?(pg.flags|NT):(pg.flags&~NT);actualizar(globo,pg);}
  if(despues!=null)a.h.postDelayed(despues,12);
 }
 void bloqueo(boolean bloqueado){
  if(bloqueado&&fase==PREGUNTA)a.detener();
  else if(bloqueado&&fase!=QUIETA&&!trabajando)plegar();
  sincronizar();
 }
 void destruir(){
  Escucha.detener();
  for(View v:capas())quitar(v);
  globo=null;escena=null;papelera=null;permiso=null;fase=QUIETA;
 }
}
