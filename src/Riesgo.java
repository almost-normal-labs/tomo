package mx.local.lupa;

import java.util.regex.Pattern;

// Cuándo pide permiso tomo.: solo antes de algo que cuesta dinero, sale hacia otra persona o no se puede deshacer.
// Todo lo demás lo hace sin preguntar. Es Java puro para poder probarlo en la computadora.
final class Riesgo {
 // Botones que hacen algo delicado por sí mismos.
 static final Pattern FUERTE=Pattern.compile("\\b(?:pagar|paga|pay|comprar|compra ahora|buy|purchase|checkout|finalizar compra|realizar pedido|pedir ahora|place order|"+
  "transferir|transfer|retirar|depositar|donar|donate|suscribirse|suscribirme|suscribir|subscribe|cancelar suscripcion|unsubscribe|reservar|book now|"+
  "enviar|envia|send|mandar|publicar|publish|post|tweet|postear|compartir ubicacion|share location|llamar|call|videollamada|video call|"+
  "eliminar|elimina|borrar|borra|delete|remove|quitar|erase|vaciar|empty trash|desinstalar|uninstall|instalar|install|"+
  "restablecer|reset|formatear|cerrar sesion|sign out|log out|logout|bloquear|block|confirmar|confirm|autorizar|authorize|permitir|allow|firmar)\\b");
 // Botones genéricos: dependen de lo que diga la pantalla («¿Eliminar la alarma?» · Aceptar).
 static final Pattern GENERICO=Pattern.compile("(?:ok|okay|aceptar|acepto|accept|agree|si|yes|continuar|continue|siguiente|next|listo|done|hecho|proceder|proceed|finalizar|finish|terminar|aplicar|apply)(?: .*)?");
 static final Pattern CONTEXTO=Pattern.compile("\\b(?:pagar|pago|pay|payment|comprar|compra|buy|purchase|checkout|transfer\\w*|enviar|send|publicar|publish|"+
  "elimin\\w*|borrar\\w*|delet\\w*|remov\\w*|eras\\w*|desinstal\\w*|uninstall\\w*|restablec\\w*|reset\\w*|formatear\\w*|cerrar sesion|sign out|log out|suscri\\w*|subscri\\w*|permitir|allow)\\b");
 static final Pattern MENSAJES=Pattern.compile(".*(?:whatsapp|telegram|messag|mms|android\\.gm|mail|outlook|instagram|facebook|twitter|slack|discord|teams|signal).*");
 static final Pattern BUSCADOR=Pattern.compile(".*\\b(?:busca|buscar|busqueda|search|url|direccion web|web address)\\b.*");

 // etiqueta: lo que dice el botón. pantalla: todo el texto visible.
 static boolean toque(String etiqueta,String pantalla){
  String n=Plan.norm(etiqueta);
  if(n.isEmpty())return CONTEXTO.matcher(Plan.norm(pantalla)).find();
  // Una etiqueta larga es contenido (un chat, una noticia), no un botón: cuenta solo cómo empieza.
  String corto=n;
  int spaces=0,third=-1;
  for(int i=0;i<n.length();i++){
   if(n.charAt(i)==' '){
    spaces++;
    if(spaces==3)third=i;
    else if(spaces==7){corto=n.substring(0,third);break;}
   }
  }
  if(FUERTE.matcher(corto).find())return true;
  return GENERICO.matcher(corto).matches()&&CONTEXTO.matcher(Plan.norm(pantalla)).find();
 }
 // Intro manda mensajes en un chat; en un buscador solo busca.
 static boolean intro(String pkg,String campo,String pantalla){
  if(BUSCADOR.matcher(Plan.norm(campo)).matches())return false;
  return MENSAJES.matcher(pkg).matches()||CONTEXTO.matcher(Plan.norm(pantalla)).find();
 }
 // Reemplazar un texto largo es perder un borrador; unas palabras, no.
 static boolean borrador(String actual){return actual.strip().length()>40;}
}
