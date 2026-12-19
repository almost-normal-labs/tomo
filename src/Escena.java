package mx.local.lupa;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

// Capa transparente sobre toda la pantalla: el cursor propio de tomo., el anillo del objetivo y la onda del toque.
// No recibe toques ni foco, y se esconde en cada captura para que el modelo vea solo la app.
final class Escena extends View {
 final Sello ui;
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 final Paint textPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
 final RectF drawRect=new RectF();
 final Path cursorPath=new Path();
 final DashPathEffect dashEffect;
 final float dp1;
 float cx=-1,cy=-1,alpha;
 RectF meta;String etiqueta;boolean pregunta;
 float onda=-1,ox,oy;
 ValueAnimator mover,ondaAnim,fade;
 // Avisa a la superficie hacia dónde va el cursor, para que la esfera se aparte.
 java.util.function.Consumer<Rect> alApuntar;

 Escena(Sello ui){
  super(ui.c);this.ui=ui;
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  dp1=ui.dp(1);
  dashEffect=new DashPathEffect(new float[]{10*dp1,7*dp1},0);
  textPaint.setTypeface(ui.sans(700));
  textPaint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,13,getResources().getDisplayMetrics()));
  textPaint.setColor(0xfff1ebe1);
 }

 // Lleva el cursor hasta el objetivo y lo rodea; luego ejecuta la acción.
 void apuntar(Rect r,String texto,boolean confirmar,Runnable despues){
  if(fade!=null)fade.cancel();
  meta=new RectF(r);etiqueta=texto;pregunta=confirmar;alpha=1;
  if(alApuntar!=null)alApuntar.accept(r);
  float tx=r.exactCenterX(),ty=r.exactCenterY();
  if(cx<0){cx=getWidth()*.5f;cy=getHeight()*.55f;}
  float sx=cx,sy=cy;
  if(mover!=null)mover.cancel();
  mover=ValueAnimator.ofFloat(0,1);mover.setDuration(confirmar?280:150);mover.setInterpolator(new DecelerateInterpolator(1.6f));
  mover.addUpdateListener(a->{float f=(float)a.getAnimatedValue();cx=sx+(tx-sx)*f;cy=sy+(ty-sy)*f;invalidate();});
  mover.addListener(new android.animation.AnimatorListenerAdapter(){public void onAnimationEnd(android.animation.Animator x){if(despues!=null)despues.run();}});
  mover.start();
 }
 void tocar(float x,float y){
  if(fade!=null)fade.cancel();
  // Al tocar, la pantalla puede cambiar: el anillo se va y queda solo la onda.
  ox=x;oy=y;meta=null;etiqueta=null;pregunta=false;alpha=1;cx=x;cy=y;
  if(alApuntar!=null)alApuntar.accept(new Rect(Math.round(x)-1,Math.round(y)-1,Math.round(x)+1,Math.round(y)+1));
  if(ondaAnim!=null)ondaAnim.cancel();
  ondaAnim=ValueAnimator.ofFloat(0,1);ondaAnim.setDuration(420);
  ondaAnim.addUpdateListener(a->{onda=(float)a.getAnimatedValue();invalidate();});
  ondaAnim.addListener(new android.animation.AnimatorListenerAdapter(){public void onAnimationEnd(android.animation.Animator x){onda=-1;desvanecer(200);}});
  ondaAnim.start();
 }
 void desvanecer(long espera){
  if(fade!=null)fade.cancel();
  fade=ValueAnimator.ofFloat(alpha,0);fade.setStartDelay(espera);fade.setDuration(300);
  fade.addUpdateListener(a->{alpha=(float)a.getAnimatedValue();if(alpha==0){meta=null;etiqueta=null;}invalidate();});
  fade.start();
 }
 void limpiar(){meta=null;etiqueta=null;pregunta=false;desvanecer(0);}

 protected void onDraw(Canvas c){
  if(alpha<=0||cx<0)return;
  int a=Math.round(255*alpha);
  float d=dp1;
  // Anillo del objetivo: bermellón al actuar, ocre punteado cuando espera tu visto bueno.
  if(meta!=null){
   drawRect.set(meta);drawRect.inset(-6*d,-6*d);drawRect.intersect(4*d,4*d,getWidth()-4*d,getHeight()-4*d);
   float rad=Math.min(18*d,Math.min(drawRect.width(),drawRect.height())/2);
   p.setStyle(Paint.Style.FILL);p.setColor(pregunta?0x33e0ab45:0x26d9472c);p.setAlpha(Math.round((pregunta?0x33:0x26)*alpha));
   c.drawRoundRect(drawRect,rad,rad,p);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3*d);p.setColor(pregunta?0xffe0ab45:0xffe8573b);p.setAlpha(a);
   p.setPathEffect(pregunta?dashEffect:null);
   c.drawRoundRect(drawRect,rad,rad,p);p.setPathEffect(null);
   if(etiqueta!=null&&!etiqueta.isBlank())etiqueta(c,drawRect,a);
  }
  // Onda del toque.
  if(onda>=0){
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4*d*(1-onda)+1);p.setColor(0xffe8573b);p.setAlpha(Math.round(255*(1-onda)*alpha));
   c.drawCircle(ox,oy,10*d+38*d*onda,p);
  }
  // Cursor de tomo.: flecha bermellón con borde de papel.
  cursorPath.rewind();
  cursorPath.moveTo(cx,cy);cursorPath.lineTo(cx,cy+24*d);cursorPath.lineTo(cx+6.5f*d,cy+18.5f*d);cursorPath.lineTo(cx+11*d,cy+28*d);
  cursorPath.lineTo(cx+15*d,cy+26*d);cursorPath.lineTo(cx+10.5f*d,cy+17*d);cursorPath.lineTo(cx+18*d,cy+17*d);cursorPath.close();
  p.setStyle(Paint.Style.FILL);p.setColor(0x55000000);p.setAlpha(Math.round(0x55*alpha));
  c.save();c.translate(1.5f*d,2.5f*d);c.drawPath(cursorPath,p);c.restore();
  p.setColor(0xffd9472c);p.setAlpha(a);c.drawPath(cursorPath,p);
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(0xfffff8f0);p.setAlpha(a);c.drawPath(cursorPath,p);
 }
 void etiqueta(Canvas c,RectF r,int a){
  float d=dp1;
  textPaint.setAlpha(a);
  String s=etiqueta.length()>48?etiqueta.substring(0,47)+"…":etiqueta;
  float w=textPaint.measureText(s)+24*d,h=30*d;
  float x=Math.max(8*d,Math.min(r.centerX()-w/2,getWidth()-w-8*d));
  float y=r.bottom+10*d;if(y+h>getHeight()-60*d)y=r.top-h-10*d;
  p.setStyle(Paint.Style.FILL);p.setColor(0xf01e1c20);p.setAlpha(Math.round(0xf0*a/255f));
  c.drawRoundRect(x,y,x+w,y+h,h/2,h/2,p);
  c.drawText(s,x+12*d,y+h/2-(textPaint.ascent()+textPaint.descent())/2,textPaint);
 }
}
