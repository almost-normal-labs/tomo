package mx.local.lupa;
import org.json.*;
import java.util.*;

record Decision(String op,String text,int x,int y,int ex,int ey,String summary) {
 static String clean(String s,int max){
  return s.substring(0,Math.min(s.length(),max)).replace('<','‹').replace('>','›');
 }
 static int[] point(JSONArray a)throws JSONException{
  if(a.length()!=2&&a.length()!=4)throw new JSONException("coordinate");
  double[] vals=new double[a.length()];
  for(int i=0;i<a.length();i++){
   if(!(a.get(i) instanceof Number))throw new JSONException("coordinate");
   double v=a.getDouble(i);
   if(!Double.isFinite(v)||v<0||v>1000)throw new JSONException("range");
   vals[i]=v;
  }
  if(vals.length==2)return new int[]{(int)Math.round(vals[0]),(int)Math.round(vals[1])};
  return new int[]{(int)Math.round((vals[0]+vals[2])/2.0),(int)Math.round((vals[1]+vals[3])/2.0)};
 }
 static String invertDir(String dir)throws JSONException{
  return switch(dir){
   case "up" -> "down";
   case "down" -> "up";
   case "left" -> "right";
   case "right" -> "left";
   default -> throw new JSONException("direction");
  };
 }
 static Decision parse(String raw)throws JSONException{
  raw=raw.strip();
  if(raw.matches("(?s)<model_answer>[^<>]{1,4096}</model_answer>")){
   String answer=raw.substring(14,raw.length()-15).strip().replaceFirst("^#\\s+","").strip();
   if(!answer.isEmpty())return new Decision("answer",answer,0,0,0,0,"");
  }
  int a=raw.indexOf("<tool_call>"),b=raw.indexOf("</tool_call>");
  if(a<0&&raw.startsWith("{")){
   if(b>0){raw="<tool_call>"+raw;a=0;b=raw.indexOf("</tool_call>");}
   else if(b<0&&raw.endsWith("}")){raw="<tool_call>"+raw+"</tool_call>";a=0;b=raw.length()-12;}
  }else if(a>=0&&b<0&&raw.endsWith("}")){
   raw=raw+"</tool_call>";b=raw.length()-12;
  }
  if(a<0||b<=a||a!=raw.lastIndexOf("<tool_call>")||!raw.substring(b+12).isBlank())throw new JSONException("format");
  JSONTokener tk=new JSONTokener(raw.substring(a+11,b));
  JSONObject obj=new JSONObject(tk);
  if(tk.nextClean()!=0)throw new JSONException("trailing");

  String summary="";
  int start=raw.lastIndexOf("<summary>",a),end=raw.lastIndexOf("</summary>",a);
  if(start>=0&&end>start){
   summary=clean(raw.substring(start+9,end).strip(),220);
  }else{
   int ts=raw.lastIndexOf("<thinking>",a),te=raw.lastIndexOf("</thinking>",a);
   if(ts>=0&&te>ts)summary=clean(raw.substring(ts+10,te).strip(),220);
  }

  // MAI-UI-8B wrapper: {"name": "mobile_use", "arguments": {"action": ...}}
  boolean mai=false;
  if(obj.has("arguments")&&obj.get("arguments") instanceof JSONObject args){
   obj=args;mai=true;
  }else if(obj.has("action")&&!obj.has("action_type")){
   mai=true;
  }

  int x=0,y=0,ex=0,ey=0;
  String op,text="";
  if(mai){
   String act=obj.getString("action");
   switch(act){
    case "click","long_press","double_click","double_tap" -> {
     op=act.equals("double_click")?"double_tap":act;
     int[] p=point(obj.getJSONArray("coordinate"));x=p[0];y=p[1];
    }
    case "drag" -> {
     op="drag";
     int[] p1=point(obj.getJSONArray("start_coordinate"));x=p1[0];y=p1[1];
     int[] p2=point(obj.getJSONArray("end_coordinate"));ex=p2[0];ey=p2[1];
    }
    case "type" -> {
     op="input_text";
     if(!(obj.get("text") instanceof String s)||s.isBlank()||s.length()>4096)throw new JSONException("text");
     text=s;
     if(obj.has("coordinate")&&obj.get("coordinate") instanceof JSONArray ca){
      int[] p=point(ca);x=p[0];y=p[1];
     }
    }
    case "answer","ask_user" -> {
     op="answer";
     if(!(obj.get("text") instanceof String s)||s.isBlank()||s.length()>4096)throw new JSONException("text");
     text=s;
    }
    case "open" -> {
     op="open";
     if(!(obj.get("text") instanceof String s)||s.isBlank()||s.length()>120)throw new JSONException("app");
     text=s.strip();
    }
    case "swipe" -> {
     op="scroll";
     text=invertDir(obj.getString("direction"));
     if(obj.has("coordinate")&&obj.get("coordinate") instanceof JSONArray ca){
      int[] p=point(ca);x=p[0];y=p[1];
     }
    }
    case "system_button" -> {
     op=switch(obj.getString("button").toLowerCase(Locale.ROOT)){
      case "back" -> "navigate_back";
      case "home" -> "navigate_home";
      case "enter" -> "keyboard_enter";
      case "menu","recents" -> "recent";
      default -> throw new JSONException("button");
     };
    }
    case "terminate" -> {
     op="status";
     String st=obj.getString("status");
     text=switch(st){
      case "success","complete" -> "complete";
      case "fail","infeasible" -> "infeasible";
      default -> throw new JSONException("status");
     };
    }
    case "wait" -> op="wait";
    default -> throw new JSONException("unsupported");
   }
   return new Decision(op,text,x,y,ex,ey,summary);
  }

  // Sico-GUI-4B format: {"action_type": ...}
  op=obj.getString("action_type");
  switch(op){
   case "click","long_press","double_tap","drag" -> {
    int[] p=point(obj.getJSONArray(op.equals("drag")?"start_coordinate":"coordinate"));
    x=p[0];y=p[1];
    if(op.equals("drag")){int[] p2=point(obj.getJSONArray("end_coordinate"));ex=p2[0];ey=p2[1];}
   }
   case "answer","input_text" -> {
    if(!(obj.get("text") instanceof String s)||s.isBlank()||s.length()>4096)throw new JSONException("text");
    text=s;
   }
   case "status" -> {
    text=obj.getString("goal_status");if(!Set.of("complete","infeasible").contains(text))throw new JSONException("status");
   }
   case "scroll" -> {
    text=obj.getString("direction");if(!Set.of("up","down","left","right").contains(text))throw new JSONException("direction");
   }
   case "wait","navigate_back","navigate_home","keyboard_enter" -> {}
   default -> throw new JSONException("unsupported");
  }
  return new Decision(op,text,x,y,ex,ey,summary);
 }
}
