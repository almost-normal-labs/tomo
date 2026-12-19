package mx.local.lupa;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// tomo. en pixel art. Hay dos personajes, el Ajolote y el Fantasmita, con los mismos gestos: flotan en reposo,
// abren los ojos al escuchar, hacen magia con sombrero mientras trabajan, saltan al terminar y se echan si algo
// falla o cuando llevan rato sin uso. Cada cuadro se dibuja en una cuadrícula de 24×24 que se escala a pixeles enteros.
final class Mascota extends View {
 static final int REPOSO=0,ESCUCHA=1,PIENSA=2,ACTUA=3,PREGUNTA=4,LISTO=5,ERROR=6,DUERME=7;
 static final int AJOLOTE=0,FANTASMITA=1;
 static final int N=24,CUADRO=115,SUENO=20000;

 static int elegida(Context c){return c.getSharedPreferences("sico",0).getInt("mascota",AJOLOTE);}

 static int color(char ch,int quien){
  boolean a=quien==AJOLOTE;
  return switch(ch){
   case 'k' -> a?0xff8a2f52:0xff5458a8; // contorno
   case 'r' -> a?0xffffc3d0:0xfff4f3ff; // cuerpo
   case 'l' -> a?0xffffe4ea:0xffffffff; // luz
   case 's' -> a?0xfff8a0b6:0xffcbcefa; // sombra
   case 'g' -> 0xfff0527c;              // branquia
   case 'G' -> 0xffff86a3;
   case 'e' -> a?0xff3a1730:0xff2b2a55; // ojos y boca
   case 'i' -> a?0xffffffff:0xff8a90e6; // brillo del ojo
   case 'm' -> a?0xffb32e57:0xff8b3f78;
   case 'p' -> a?0xffff7799:0xffffa9c4; // cachetes
   case 'o' -> 0xffffc24b;
   case 'y' -> 0xffffe27a;
   case 'b' -> a?0xff6fc3ff:0xff7cc8ff;
   case 'h' -> a?0xffff5c86:0xffff7fa6;
   case 'z' -> a?0xffb9c4ff:0xffaeb6ff;
   case 'v' -> 0xff7b5bd6;              // sombrero
   case 'V' -> 0xffa98bf0;
   case 't' -> 0xffb07a4a;              // varita
   default -> 0;
  };
 }

 int estado=REPOSO;
 private int quien,t;
 private long quieto;
 private boolean dirty=true,corriendo,visible=true;
 boolean insomne; // en el menú no se duerme
 private final char[][] g=new char[N][N];
 private final int[] pixels=new int[N*N];
 private final Bitmap sprite=Bitmap.createBitmap(N,N,Bitmap.Config.ARGB_8888);
 private final RectF dst=new RectF();
 private final Paint p=new Paint();
 private final Runnable reloj=new Runnable(){public void run(){
  if(!corriendo||!visible)return;
  long ahora=android.os.SystemClock.uptimeMillis();
  if(estado==REPOSO&&!insomne&&ahora-quieto>SUENO){estado=DUERME;t=0;}
  // Dormida respira una vez por segundo: la burbuja está siempre encima y no debe gastar batería.
  else t+=estado==DUERME?8:1;
  dirty=true;invalidate();
  postDelayed(this,estado==DUERME?1000:CUADRO);
 }};

 Mascota(Context c){this(c,elegida(c));}
 Mascota(Context c,int quien){
  super(c);this.quien=quien;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  p.setAntiAlias(false);p.setFilterBitmap(false);quieto=android.os.SystemClock.uptimeMillis();
 }
 void quien(int q){if(q!=quien){quien=q;despertar();}}
 void estado(int e){
  if(e==REPOSO)quieto=android.os.SystemClock.uptimeMillis();
  if(e!=estado){estado=e;t=0;arrancar();}
 }
 void despertar(){quieto=android.os.SystemClock.uptimeMillis();if(estado==DUERME){estado=REPOSO;t=0;}arrancar();}
 private void arrancar(){
  dirty=true;invalidate();removeCallbacks(reloj);
  if(corriendo&&visible)postDelayed(reloj,CUADRO);
 }
 protected void onAttachedToWindow(){super.onAttachedToWindow();corriendo=true;quieto=android.os.SystemClock.uptimeMillis();arrancar();}
 protected void onDetachedFromWindow(){corriendo=false;removeCallbacks(reloj);super.onDetachedFromWindow();}
 // Con la pantalla apagada no hay nada que animar.
 public void onScreenStateChanged(int s){super.onScreenStateChanged(s);visible=s!=SCREEN_STATE_OFF;arrancar();}

 // ---------- Trazos ----------
 private void pon(char ch,int x,int y){if(x>=0&&x<N&&y>=0&&y<N)g[y][x]=ch;}
 private void fila(char ch,int a,int b,int y){for(int x=a;x<=b;x++)pon(ch,x,y);}
 private void dib(int x,int y,String... f){
  for(int j=0;j<f.length;j++)for(int i=0;i<f[j].length();i++){char c=f[j].charAt(i);if(c!='.')pon(c,x+i,y+j);}
 }
 private boolean lleno(int x,int y){return x>=0&&x<N&&y>=0&&y<N&&g[y][x]!='.'&&g[y][x]!='#';}
 private void contorno(){
  for(int y=0;y<N;y++)for(int x=0;x<N;x++)
   if(g[y][x]=='.'&&(lleno(x+1,y)||lleno(x-1,y)||lleno(x,y+1)||lleno(x,y-1)))g[y][x]='#';
  for(char[] f:g)for(int x=0;x<N;x++)if(f[x]=='#')f[x]='k';
 }
 private void correr(int dx){
  if(dx==0)return;
  for(char[] f:g){char[] o=f.clone();for(int x=0;x<N;x++)f[x]=x-dx>=0&&x-dx<N?o[x-dx]:'.';}
 }
 // Filas {desde,hasta}; sq 1 aplasta y -1 estira. Devuelve la fila superior.
 private int cuerpo(int[][] filas,int y0,int dy,int sq){
  int n=filas.length+(sq==1?-1:sq==-1?1:0);y0+=sq;
  for(int i=0;i<n;i++){
   int[] f=filas[sq==1&&i>=5?i+1:sq==-1&&i>5?i-1:i];
   int k=sq==1&&i>1?1:0;
   fila('r',f[0]-k,f[1]+k,y0+i+dy);
  }
  return y0+dy;
 }

 // ---------- Cara ----------
 private static final int ABIERTO=0,GRANDE=1,CERRADO=2,FELIZ=3,DORMIDO=4,APRETADO=5,LLOROSO=6;
 private static final int SONRISA=0,GATO=1,O=2,ABIERTA=3,LADO=4,LINEA=5,TRISTE=6,TIEMBLA=7;
 private int ojos,boca,mira,miraY,ceja,cachetes,dy0,dx0,sq0,ram0;
 private void ojo(int x,int y,boolean der){
  int u=x+(der?1:0);
  switch(ojos){
   case GRANDE -> dib(u,y,"ie","ee","ee","ee");
   case CERRADO -> dib(x,y+2,"eee");
   case FELIZ -> dib(x,y+1,".e.","e.e");
   case DORMIDO -> dib(x,y+2,"e.e",".e.");
   case APRETADO -> {if(der)dib(x,y+1,".ee","e..",".ee");else dib(x,y+1,"ee.","..e","ee.");}
   case LLOROSO -> dib(u,y,"ie","ee","ei","bb");
   default -> dib(u,y+1,"ie","ee","ee");
  }
 }
 private void cara(int dy){
  ojo(7+mira,8+dy+miraY,false);ojo(14+mira,8+dy+miraY,true);
  int y=12+dy;
  switch(boca){
   case SONRISA -> dib(10,y,"e..e",".ee.");
   case GATO -> dib(9,y,"e.ee.e",".e..e.");
   case O -> dib(11,y,"ee","mm","ee");
   case ABIERTA -> dib(9,y,"eeeeee","emmmme",".eppe.","..ee..");
   case LADO -> dib(11,y,"..e","ee.");
   case LINEA -> dib(11,y+1,"ee");
   case TRISTE -> dib(10,y,".ee.","e..e");
   case TIEMBLA -> dib(10,y,".e.e","e.e.");
  }
  if(ceja==1){dib(7,7+dy,"ee");dib(15,7+dy,"ee");}
  if(ceja==2){dib(7,4+dy,".e","e.");dib(15,4+dy,"e.",".e");}
  for(int x:new int[]{5,17}){fila('p',x,x+1,13+dy);if(cachetes==1)fila('p',x,x+1,12+dy);}
 }
 private static final int[] SALTO={1,0,-2,-3,-3,-2,0,1,0,0,-1,0,0,0,0,0};
 // Postura y cara de cada estado según el cuadro.
 private void guion(){
  ojos=ABIERTO;boca=SONRISA;mira=miraY=ceja=cachetes=dy0=dx0=sq0=ram0=0;
  switch(estado){
   case ESCUCHA -> {ram0=(t>>1)%2==1?2:1;ojos=GRANDE;boca=t%12<6?O:SONRISA;cachetes=1;}
   case PIENSA -> {ojos=t%16==0?CERRADO:ABIERTO;boca=LADO;mira=(t>>4)%2==1?1:-1;miraY=-1;}
   case ACTUA -> {ojos=t%32>28?CERRADO:ABIERTO;boca=t%24<14?LINEA:GATO;ceja=1;miraY=1;}
   case PREGUNTA -> {ram0=(t>>2)%2==1?2:0;ojos=GRANDE;boca=O;}
   case LISTO -> {
    int j=SALTO[t%16];dy0=Math.min(j,0);sq0=j==1?1:j<=-2?-1:0;
    ram0=j<0?2:j==1?-1:(t>>1)%2;ojos=FELIZ;boca=ABIERTA;cachetes=1;
   }
   case ERROR -> {
    if(t<7){dx0=t%2==1?1:-1;ram0=2;ojos=APRETADO;boca=TIEMBLA;}
    else{dy0=1;ram0=-2;ojos=LLOROSO;boca=(t>>2)%2==1?TRISTE:TIEMBLA;ceja=2;}
   }
   case DUERME -> {sq0=(t>>3)%2;ram0=-2;ojos=DORMIDO;boca=sq0==1?LINEA:O;}
   default -> {
    int r=t%96;
    if(r==20||r==21||r==50||r==51||r==54||r==55)ojos=CERRADO;
    if(r>28&&r<40)mira=1;else if(r>=40&&r<50)mira=-1;
    if(r>66&&r<86){ojos=FELIZ;boca=GATO;cachetes=1;}
   }
  }
 }
 private static final int[] FLOTA={0,0,-1,-1,-1,0},MECE={0,0,1,1,1,0},NADA={1,2,1,0};
 private static final String[] SOMBRERO={"......vv......",".....vVvv.....",".....vvvv.....","....vVvvvv....","...ovoooovo...","vvvvvvvvvvvvvv"};

 // ---------- Ajolote ----------
 private static final int[][] CABEZA={{8,15},{6,17},{5,18},{5,18},{4,19},{4,19},{4,19},{4,19},{5,18},{6,17}};
 // Tres ramas por lado, de la base a la punta; una postura por cada ánimo, de caídas (-2) a levantadas (2).
 private static final int[][][] RAMAS={
  {{4,10,3,11,2,12,2,13},{4,12,3,13,3,14,2,15},{5,14,4,15,4,16}},
  {{4,8,3,8,2,8,1,8},{4,11,3,11,2,12,1,12},{4,13,3,14,2,15}},
  {{4,8,3,7,2,6,1,5},{4,10,3,10,2,10,1,9},{4,13,3,13,2,13,1,14}},
  {{4,7,3,6,3,5,2,4},{4,10,3,9,2,8,1,8},{4,12,3,12,2,12,1,12}},
  {{5,6,4,5,4,4,3,3},{4,8,3,7,2,6,1,5},{4,11,3,10,2,10,1,9}}};
 private static final String[][] COLA={{"...ss","..sss","ssss.","sss.."},{".....","..sss","sssss","sss.."},{".....","sss..","sssss","..sss"}};
 private void ajolote(){
  boolean tumba=estado==DUERME||estado==ERROR&&t>=7,actua=estado==ACTUA,listo=estado==LISTO;
  int dy=tumba?4:(listo?dy0:FLOTA[(t>>1)%6])+1;
  // El cuerpo sigue a la cabeza con un cuadro de retraso.
  int cy=dy+((t>>1)%6==2&&!tumba&&!listo?1:0);
  boolean rap=listo||actua||estado==ESCUCHA;
  if(!tumba){
   String[] cola=COLA[(t>>(rap?1:2))%3];
   for(int j=0;j<cola.length;j++)dib(actua?4:15,15+cy+j,actua?new StringBuilder(cola[j]).reverse().toString():cola[j]);
  }
  int ram=estado==REPOSO||estado==PIENSA?MECE[(t>>1)%6]:actua?NADA[t%4]:ram0,gy=dy+(tumba?-1+(sq0==1?1:0):0);
  for(int[] r:RAMAS[ram+2])for(int i=0;i<r.length;i+=2){
   char ch=i>=r.length-4?'G':'g';int x=r[i],y=r[i+1]+gy;
   pon(ch,x,y);pon(ch,23-x,y);pon(ch,x,y+1);pon(ch,23-x,y+1);
  }
  if(!tumba){
   for(int y=15;y<=18;y++)fila('r',y==18?9:8,y==18?14:15,y+cy);
   fila('l',10,13,16+cy);fila('l',10,13,17+cy);
   if(listo&&dy<0){fila('r',7,8,18+cy);fila('r',15,16,18+cy);}
   else if((rap?t%2:(t>>2)%2)==1)fila('r',9,10,19+cy);else fila('r',13,14,19+cy);
   int u=(t>>1)%2;
   int[] b=switch(estado){
    case ESCUCHA -> new int[]{7,15,6,14,5,14-u};
    case LISTO -> new int[]{7,15,6,14-u,5,13-u};
    case PREGUNTA -> new int[]{7,16,6,16,5,15};
    default -> new int[]{7,16,6,(t>>2)%2==1?17:16};
   };
   for(int i=0;i<b.length;i+=2)for(int k=0;k<2;k++){pon('r',b[i],b[i+1]+cy+k);if(!actua)pon('r',23-b[i],b[i+1]+cy+k);}
   if(actua){int v=t%4<2?0:2;for(int k=0;k<2;k++){pon('r',16,16+cy+k);pon('r',17,16+cy-v+k);}}
  }
  int y0=cuerpo(CABEZA,5,dy,sq0);
  fila('l',8,11,y0+1);pon('l',7,y0+2);fila('s',8,15,y0+9-sq0);
  if(tumba){fila('r',8,9,19);fila('r',14,15,19);}
  contorno();correr(dx0);cara(dy+(sq0==1?1:0));
  if(actua){
   dib(5,dy,SOMBRERO);
   int v=t%4<2?0:2;pon('t',18,16+cy-v);pon('t',19,15+cy-v);brillo(20,14+cy-v,t%2==1);
   int k=t%8;pon('y',20+k%3,17+(k>>1));chispas(k,17);
  }
 }

 // ---------- Fantasmita ----------
 private static final int[][] SABANA={{9,14},{7,16},{6,17},{5,18},{5,18},{4,19},{4,19},{4,19},{4,19},{4,19},{4,19},{4,19},{4,19},{4,19}};
 private static final int[] ONDA={2,3,3,2,1,0};
 private void fantasmita(){
  boolean tumba=estado==DUERME||estado==ERROR,actua=estado==ACTUA;
  int dy=1+switch(estado){case LISTO -> Math.max(dy0,-2);case ERROR -> 1;case DUERME -> 1+(t>>3)%2;default -> FLOTA[(t>>1)%6];};
  int y0=cuerpo(SABANA,3,dy,sq0),yb=y0+14-sq0,v=actua||estado==LISTO?t:t>>1;
  // Tres ondas que corren por el borde; al echarse se vuelve un charquito.
  for(int x=4;x<=19;x++){int h=tumba?1:ONDA[(x+v)%6];for(int i=0;i<h;i++)pon(i==h-1?'s':'r',x,yb+i);}
  if(tumba)fila('s',3,20,yb+1);
  fila('s',6,17,yb-1);for(int y=y0+6;y<yb;y++)pon('s',19,y);
  fila('l',9,11,y0+1);
  int[] b=switch(estado){
   case ESCUCHA -> new int[]{3,11,2,10,2,9};
   case LISTO -> new int[]{3,10,2,9,1,8};
   case PREGUNTA -> new int[]{3,13,2,13,1,12};
   case ERROR,DUERME -> new int[]{3,14,3,15};
   default -> new int[]{3,13,2,(t>>2)%2==1?13:14};
  };
  for(int i=0;i<b.length;i+=2)for(int k=0;k<2;k++){pon('r',b[i],b[i+1]+dy+k);if(!actua)pon('r',23-b[i],b[i+1]+dy+k);}
  int u=t%4<2?0:2;
  if(actua){pon('r',20,13+dy-u);pon('r',21,12+dy-u);pon('r',20,12+dy-u);}
  contorno();correr(dx0);cara(dy+(sq0==1?1:0));
  if(actua){
   dib(5,dy-2,SOMBRERO);
   pon('t',21,11+dy-u);pon('t',22,10+dy-u);brillo(22,8+dy-u,t%2==1);
   int k=t%8;pon('y',19+k%3,k<20?26-k*2:3);chispas(k,16);
  }
 }

 // ---------- Adornos ----------
 private void brillo(int x,int y,boolean f){if(f)dib(x-1,y-1,".y.","yyy",".y.");else pon('y',x,y);}
 private void chispas(int k,int y){
  if(k<4){pon('y',1,y-k*2);pon('y',2,y-10+k*2);}else{pon('V',2,y+2-k*2);pon('V',1,k);}
 }
 private void adornos(){
  switch(estado){
   case ESCUCHA -> {if(t%12<9)dib(20,t%12<5?1:0,".oo",".o.","oo.","oo.");}
   case PIENSA -> {for(int i=0;i<(t>>2)%4;i++)dib(14+i*3,(t>>1)%3==i?0:1,"oo","oo");}
   case PREGUNTA -> {if(t%12!=0)dib(20,(t>>2)%2==1?0:1,"ooo","..o",".oo",".o.","...",".o.");}
   case LISTO -> {
    int k=t%16;
    if(k>1&&k<14){brillo(2,4,(t>>1)%2==1);brillo(21,3,(t>>1)%2==0);}
    if(k>10)dib(11,k>13?0:1,"h.h","hhh",".h.");
   }
   case ERROR -> {if(t>=7){int k=t%7,j=(k+3)%7;pon('b',6,15+k);pon('b',17,15+j);pon('b',6,14+k);pon('b',17,14+j);}}
   case DUERME -> {
    int k=(t>>2)%6;
    if(k>0)dib(17,k>3?4:5,"zz","zz");
    if(k>1)dib(20,k>3?0:1,"zzzz","..z.",".z..","zzzz");
   }
   default -> {}
  }
 }
 private void construir(){
  for(char[] f:g)java.util.Arrays.fill(f,'.');
  guion();
  if(quien==FANTASMITA)fantasmita();else ajolote();
  adornos();
  for(int y=0,k=0;y<N;y++)for(int x=0;x<N;x++)pixels[k++]=color(g[y][x],quien);
  sprite.setPixels(pixels,0,N,0,0,N,N);
  dirty=false;
 }
 protected void onDraw(Canvas c){
  if(dirty)construir();
  float w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom();
  float s=Math.min(w/N,h/N);if(s>=3)s=(float)Math.floor(s);
  float ox=Math.round(getPaddingLeft()+(w-s*N)/2f),oy=Math.round(getPaddingTop()+(h-s*N)/2f);
  dst.set(ox,oy,ox+N*s,oy+N*s);
  c.drawBitmap(sprite,null,dst,p);
 }
}
