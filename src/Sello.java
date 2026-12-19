package mx.local.lupa;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

// «Sello sereno», la identidad de hibi y zeni, en vistas nativas: papel y tinta, una sola nota bermellón,
// jade y ocre solo para estados, Dela Gothic One en títulos y Albert Sans en todo lo demás.
final class Sello {
 final Context c;
 final boolean dark;
 final int washi,papel,raised,kraft,sumi,muted,subtle,line,control,accent,accentText,accentSoft,jade,jadeText,jadeSoft,ocre,ocreText,ocreSoft,scrim;
 static Typeface display,sans;

 Sello(Context context){this(context,null);}
 // Las capas flotantes van siempre en tinta: deben leerse sobre cualquier app.
 static Sello oscuro(Context c){return new Sello(c,true);}
 Sello(Context context,Boolean forceDark){
  c=context;
  dark=forceDark!=null?forceDark:(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
  washi=dark?0xff131114:0xfff6f1e8;papel=dark?0xff1d1a1e:0xffffffff;raised=dark?0xff27232a:0xffffffff;kraft=dark?0xff2d282d:0xffefe8db;
  sumi=dark?0xfff1ebe1:0xff1e1c20;muted=dark?0xffbfb4a5:0xff5a524a;subtle=dark?0xff857a6e:0xff9a8f80;
  line=dark?0xff3a343a:0xffe8dfcf;control=dark?0xff8c8174:0xff8f8475;
  accent=0xffc23b22;accentText=dark?0xfff27a5f:0xffc23b22;accentSoft=dark?0xff3d221e:0xfff9e3de;
  jade=dark?0xff45b09e:0xff2e8c7e;jadeText=dark?0xff72cbb9:0xff23705f;jadeSoft=dark?0xff163430:0xffe3f1ee;
  ocre=dark?0xffe0ab45:0xffd9a23a;ocreText=dark?0xffecc677:0xff7e5a12;ocreSoft=dark?0xff382d16:0xfff8edd5;
  scrim=dark?0xad060507:0x731e1c20;
  if(display==null){
   try{display=Typeface.createFromAsset(c.getAssets(),"fuentes/dela_gothic.ttf");}catch(RuntimeException e){display=Typeface.DEFAULT_BOLD;}
  }
 }
 int dp(float x){return Math.round(x*c.getResources().getDisplayMetrics().density);}

 static final java.util.Map<Integer,Typeface> weights=new java.util.HashMap<>();
 Typeface sans(int weight){
  return weights.computeIfAbsent(weight,w->{
   try{return new Typeface.Builder(c.getAssets(),"fuentes/albert_sans.ttf").setFontVariationSettings("'wght' "+w).build();}
   catch(RuntimeException e){return Typeface.create(Typeface.DEFAULT,w,false);}
  });
 }

 TextView text(String s,float sp,int weight,int color){
  TextView v=new TextView(c);v.setText(s);v.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);v.setTextColor(color);
  v.setTypeface(weight<0?display:sans(weight));v.setIncludeFontPadding(false);
  v.setLineSpacing(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,sp*.32f,c.getResources().getDisplayMetrics()),1f);
  return v;
 }
 TextView title(String s,float sp){TextView v=text(s,sp,-1,sumi);v.setLineSpacing(0,1.08f);return v;}
 TextView overline(String s,int color){TextView v=text(s.toUpperCase(new java.util.Locale("es","MX")),12,800,color);v.setLetterSpacing(.12f);return v;}

 GradientDrawable shape(int fill,float radius,int stroke){
  GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));
  if(stroke!=0)g.setStroke(dp(1),stroke);
  return g;
 }
 Drawable press(Drawable base,float radius){
  GradientDrawable mask=shape(0xff000000,radius,0);
  return new RippleDrawable(ColorStateList.valueOf(dark?0x33ffffff:0x1f1e1c20),base,mask);
 }
 static LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
 LinearLayout.LayoutParams lp(int w,int h,float top){var p=lp(w,h);p.topMargin=dp(top);return p;}

 // La única acción principal de la pantalla.
 TextView primary(String label,Runnable action){
  TextView b=text(label,17,800,0xffffffff);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(52));
  b.setPadding(dp(20),0,dp(20),0);b.setBackground(press(shape(accent,12,0),12));
  b.setOnClickListener(v->action.run());b.setFocusable(true);b.setClickable(true);
  return b;
 }
 TextView secondary(String label,Runnable action){
  TextView b=text(label,16,700,sumi);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));
  b.setPadding(dp(18),0,dp(18),0);b.setBackground(press(shape(papel,12,control),12));
  b.setOnClickListener(v->action.run());b.setFocusable(true);b.setClickable(true);
  return b;
 }
 TextView chip(String label,Runnable action){
  TextView b=text(label,14,600,sumi);b.setGravity(Gravity.CENTER);b.setSingleLine();b.setMinHeight(dp(40));
  b.setPadding(dp(14),0,dp(14),0);b.setBackground(press(shape(papel,999,line),999));
  b.setOnClickListener(v->action.run());
  return b;
 }
 // Estado con punto: jade listo, ocre pendiente, bermellón error.
 TextView pill(String label,int fg,int bg,int dot){
  TextView v=text(label,13,700,fg);v.setSingleLine();v.setGravity(Gravity.CENTER_VERTICAL);
  v.setPadding(dp(10),dp(6),dp(12),dp(6));v.setBackground(shape(bg,999,0));
  v.setCompoundDrawablesRelative(dot(dot,8),null,null,null);v.setCompoundDrawablePadding(dp(7));
  return v;
 }
 Drawable dot(int color,int size){
  GradientDrawable g=new GradientDrawable();g.setShape(GradientDrawable.OVAL);g.setColor(color);g.setBounds(0,0,dp(size),dp(size));
  return g;
 }
 void state(TextView v,String label,int kind){
  int fg=kind==0?jadeText:kind==1?ocreText:accentText;
  v.setText(label);v.setTextColor(fg);
  v.setCompoundDrawablesRelative(dot(kind==0?jade:kind==1?ocre:accent,8),null,null,null);
 }
 View divider(){View v=new View(c);v.setBackgroundColor(line);v.setLayoutParams(lp(-1,dp(1)));return v;}

 // Fila de ajustes al estilo de hibi: título, apoyo opcional, valor y chevrón.
 LinearLayout row(String label,String hint,View end,Runnable action){
  LinearLayout r=new LinearLayout(c);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(60));
  r.setPadding(0,dp(10),0,dp(10));
  LinearLayout words=new LinearLayout(c);words.setOrientation(LinearLayout.VERTICAL);
  words.addView(text(label,16,600,sumi));
  if(hint!=null){TextView h=text(hint,13,500,muted);h.setPadding(0,dp(4),0,0);words.addView(h);}
  r.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  if(end!=null){var p=new LinearLayout.LayoutParams(-2,-2);p.setMarginStart(dp(12));r.addView(end,p);}
  if(action!=null){
   Icon chevron=new Icon(c,Icon.CHEVRON,subtle);r.addView(chevron,new LinearLayout.LayoutParams(dp(20),dp(20)));
   r.setBackground(press(new ColorDrawable(0),8));r.setOnClickListener(v->action.run());
  }
  return r;
 }
 Toggle toggle(boolean on){return new Toggle(this,on);}

 // Interruptor de hibi: riel jade lleno cuando está activo y botón blanco que se desliza.
 static final class Toggle extends View {
  interface Listener{void changed(boolean on);}
  final Sello ui;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  boolean on;float pos;Listener listener;
  Toggle(Sello ui,boolean on){
   super(ui.c);this.ui=ui;this.on=on;pos=on?1:0;
   setClickable(true);setFocusable(true);setOnClickListener(v->toggle());
   setAccessibilityDelegate(new AccessibilityDelegate(){
    public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
     super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Switch.class.getName());info.setCheckable(true);info.setChecked(Toggle.this.on);}
   });
  }
  boolean isChecked(){return on;}
  void toggle(){
   on=!on;
   var a=android.animation.ValueAnimator.ofFloat(pos,on?1:0);a.setDuration(160);
   a.addUpdateListener(x->{pos=(float)x.getAnimatedValue();invalidate();});a.start();
   if(listener!=null)listener.changed(on);
  }
  protected void onMeasure(int w,int h){setMeasuredDimension(ui.dp(52),ui.dp(32));}
  protected void onDraw(Canvas c){
   float w=getWidth(),h=getHeight(),r=h/2;
   int off=ui.dark?0xff4a4249:0xffcfc5b6;
   p.setColor(blend(off,0xff23705f,pos));c.drawRoundRect(0,0,w,h,r,r,p);
   p.setColor(0xffffffff);float k=r-ui.dp(3);
   c.drawCircle(r+(w-2*r)*pos,r,k,p);
  }
  static int blend(int a,int b,float t){
   int ar=(a>>16)&255,ag=(a>>8)&255,ab=a&255,br=(b>>16)&255,bg=(b>>8)&255,bb=b&255;
   return 0xff000000|Math.round(ar+(br-ar)*t)<<16|Math.round(ag+(bg-ag)*t)<<8|Math.round(ab+(bb-ab)*t);
  }
 }
 LinearLayout section(LinearLayout parent,String name){
  TextView o=overline(name,muted);parent.addView(o,lp(-2,-2,28));
  LinearLayout list=new LinearLayout(c);list.setOrientation(LinearLayout.VERTICAL);
  parent.addView(list,lp(-1,-2,6));
  return list;
 }
 static void add(LinearLayout list,View row){
  if(list.getChildCount()>0){
   Context ctx=list.getContext();
   boolean isDark=(ctx.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
   View div=new View(ctx);div.setBackgroundColor(isDark?0xff3a343a:0xffe8dfcf);
   div.setLayoutParams(lp(-1,Math.round(ctx.getResources().getDisplayMetrics().density)));
   list.addView(div);
  }
  list.addView(row);
 }

 // Hoja inferior con el mismo trato que las de hibi: asa, cierre circular y una acción principal.
 Dialog sheet(String overline,String title,String message,Bitmap image,String yes,Runnable onYes,String no,Runnable onNo,boolean overlay){
  Dialog d=new Dialog(c,android.R.style.Theme_Material_Light_Dialog_NoActionBar);
  LinearLayout box=new LinearLayout(c);box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(24),dp(10),dp(24),dp(24));
  GradientDrawable bg=shape(raised,0,0);float r=dp(28);bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});box.setBackground(bg);
  View handle=new View(c);handle.setBackground(shape(line,999,0));
  var hp=lp(dp(36),dp(4));hp.gravity=Gravity.CENTER_HORIZONTAL;box.addView(handle,hp);
  LinearLayout head=new LinearLayout(c);head.setGravity(Gravity.TOP);
  LinearLayout words=new LinearLayout(c);words.setOrientation(LinearLayout.VERTICAL);
  if(overline!=null)words.addView(overline(overline,muted));
  TextView t=title(title,24);words.addView(t,lp(-1,-2,overline==null?0:8));
  head.addView(words,new LinearLayout.LayoutParams(0,-2,1));
  Icon close=new Icon(c,Icon.CLOSE,sumi);close.setBackground(press(shape(washi,999,0),999));
  close.setContentDescription("Cerrar");close.setPadding(dp(11),dp(11),dp(11),dp(11));
  close.setOnClickListener(v->d.cancel());
  var cp=new LinearLayout.LayoutParams(dp(44),dp(44));cp.setMarginStart(dp(12));head.addView(close,cp);
  box.addView(head,lp(-1,-2,18));
  if(message!=null&&!message.isEmpty()){
   TextView m=text(message,16,500,muted);
   ScrollView sv=new ScrollView(c){protected void onMeasure(int w,int h){
    super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.round(c.getResources().getDisplayMetrics().heightPixels*(image==null?.5f:.22f)),MeasureSpec.AT_MOST));}};
   sv.addView(m);box.addView(sv,lp(-1,-2,12));
  }
  if(image!=null){
   ImageView iv=new ImageView(c);iv.setAdjustViewBounds(true);iv.setImageBitmap(image);iv.setClipToOutline(true);
   iv.setBackground(shape(washi,16,line));iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
   iv.setMaxHeight(Math.round(c.getResources().getDisplayMetrics().heightPixels*.42f));
   iv.setContentDescription("Punto propuesto en la captura");
   box.addView(iv,lp(-1,-2,16));
  }
  if(yes!=null)box.addView(primary(yes,()->{d.dismiss();if(onYes!=null)onYes.run();}),lp(-1,-2,24));
  if(no!=null)box.addView(secondary(no,()->{d.dismiss();if(onNo!=null)onNo.run();}),lp(-1,-2,yes==null?24:10));
  d.setContentView(box);
  Window w=d.getWindow();
  w.setBackgroundDrawable(new ColorDrawable(0));
  w.setLayout(-1,-2);w.setGravity(Gravity.BOTTOM);w.setDimAmount(dark?.68f:.45f);
  w.getDecorView().setPadding(0,0,0,0);
  w.setDecorFitsSystemWindows(false);w.setNavigationBarContrastEnforced(false);
  // La ventana del diálogo baja hasta el borde; la hoja aparta la barra de navegación con su relleno.
  var attrs=w.getAttributes();attrs.setFitInsetsTypes(0);attrs.setFitInsetsSides(0);w.setAttributes(attrs);
  w.setWindowAnimations(android.R.style.Animation_InputMethod);
  // El diálogo no siempre recibe los insets: la altura de la barra se toma de las métricas de la ventana.
  int nav=c.getSystemService(WindowManager.class).getCurrentWindowMetrics().getWindowInsets().getInsets(WindowInsets.Type.navigationBars()).bottom;
  box.setPadding(dp(24),dp(10),dp(24),dp(24)+nav);
  if(overlay)w.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
  w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  return d;
 }

 // Íconos de trazo como los de hibi: 1.8 px sobre 24, puntas redondas.
 static final class Icon extends View {
  static final int MIC=0,CHEVRON=1,CLOSE=2,EYE=3,STOP=4,SPARK=5,CHECK=6,ENVIAR=7;
  int kind;
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path a=new Path();
  Icon(Context c,int kind,int color){
   super(c);this.kind=kind;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
   if(kind!=CLOSE)setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }
  void color(int c){p.setColor(c);invalidate();}
  void kind(int k){kind=k;invalidate();}
  protected void onDraw(Canvas canvas){
   float w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom(),s=Math.min(w,h)/24f;
   canvas.translate(getPaddingLeft()+(w-24*s)/2,getPaddingTop()+(h-24*s)/2);canvas.scale(s,s);
   p.setStrokeWidth(kind==CHEVRON?1.8f:2f);p.setStyle(Paint.Style.STROKE);
   a.rewind();
   switch(kind){
    case MIC -> {canvas.drawRoundRect(9,3,15,15,3,3,p);a.moveTo(5.5f,11);a.cubicTo(5.5f,19.5f,18.5f,19.5f,18.5f,11);canvas.drawPath(a,p);canvas.drawLine(12,18,12,21,p);}
    case CHEVRON -> {a.moveTo(9,6);a.lineTo(15,12);a.lineTo(9,18);canvas.drawPath(a,p);}
    case CLOSE -> {canvas.drawLine(6,6,18,18,p);canvas.drawLine(18,6,6,18,p);}
    case EYE -> {a.moveTo(2.5f,12);a.cubicTo(6,5.5f,18,5.5f,21.5f,12);a.cubicTo(18,18.5f,6,18.5f,2.5f,12);canvas.drawPath(a,p);canvas.drawCircle(12,12,3,p);}
    case STOP -> {p.setStyle(Paint.Style.FILL);canvas.drawRoundRect(7,7,17,17,2.5f,2.5f,p);}
    case CHECK -> {p.setStrokeWidth(2.6f);a.moveTo(5,12.5f);a.lineTo(10,17.5f);a.lineTo(19,7.5f);canvas.drawPath(a,p);}
    case ENVIAR -> {canvas.drawLine(12,19,12,5,p);a.moveTo(6,11);a.lineTo(12,5);a.lineTo(18,11);canvas.drawPath(a,p);}
    case SPARK -> {a.moveTo(12,3);a.cubicTo(12.6f,9,15,11.4f,21,12);a.cubicTo(15,12.6f,12.6f,15,12,21);a.cubicTo(11.4f,15,9,12.6f,3,12);a.cubicTo(9,11.4f,11.4f,9,12,3);a.close();canvas.drawPath(a,p);}
   }
  }
 }
}
