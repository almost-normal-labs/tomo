package mx.local.lupa;
import org.json.JSONException;
class DecisionTest {
 static Decision parse(String j)throws Exception{
  return Decision.parse("ok</think><summary>Prueba</summary><tool_call>"+j+"</tool_call>");
 }
 public static void main(String[] args)throws Exception{
  assert Decision.parse("<model_answer>\n# 73 %\n</model_answer>").text().equals("73 %");
  try{Decision.parse("<model_answer><tool_call>{\"action_type\":\"click\",\"coordinate\":[1,1]}</tool_call></model_answer>");throw new AssertionError();}catch(JSONException expected){}
  assert parse("{\"action_type\":\"click\",\"coordinate\":[500,411]}").y()==411;
  assert parse("{\"action_type\":\"drag\",\"start_coordinate\":[0,2],\"end_coordinate\":[999,1000]}").ey()==1000;
  assert parse("{\"action_type\":\"answer\",\"text\":\"¡Sí!\"}").text().equals("¡Sí!");
  assert Decision.parse("{\"action_type\":\"click\",\"coordinate\":[475, 630]}").y()==630;
  assert Decision.parse("{\"action_type\":\"answer\",\"text\":\"73 %\"}</tool_call>").text().equals("73 %");
  // MAI-UI-8B format tests (2-coord, 4-coord box, open, swipe inversion, system_button, terminate, prefilled).
  assert Decision.parse("<thinking>Click battery.</thinking><tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"click\",\"coordinate\":[250,630]}}</tool_call>").y()==630;
  Decision box=Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"click\",\"coordinate\":[200,600,400,680]}}</tool_call>");
  assert box.x()==300&&box.y()==640;
  assert Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"open\",\"text\":\"WhatsApp\"}}</tool_call>").op().equals("open");
  assert Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"type\",\"text\":\"hola\"}}</tool_call>").op().equals("input_text");
  Decision tc=Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"type\",\"coordinate\":[450,82],\"text\":\"MrBeast\"}}");
  assert tc.op().equals("input_text")&&tc.x()==450&&tc.y()==82&&tc.text().equals("MrBeast");
  assert Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"swipe\",\"direction\":\"up\"}}</tool_call>").text().equals("down");
  assert Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"system_button\",\"button\":\"back\"}}</tool_call>").op().equals("navigate_back");
  assert Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"terminate\",\"status\":\"success\"}}</tool_call>").text().equals("complete");
  assert Decision.parse("<tool_call>{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"answer\",\"text\":\"73 %\"}}</tool_call>").text().equals("73 %");
  assert Decision.parse("<tool_call>\n{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"answer\",\"text\":\"Listo\"}}\n</tool_call>").text().equals("Listo");
  assert Decision.parse("<tool_call>\n{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"click\",\"coordinate\":[475,630]}}").y()==630;
  assert Decision.parse("<tool_call>\n{\"name\":\"mobile_use\",\"arguments\":{\"action\":\"answer\",\"text\":\"Quedan 73%\"}}").text().equals("Quedan 73%");
  for(String op:new String[]{"navigate_home","navigate_back","wait","keyboard_enter"})
   assert parse("{\"action_type\":\""+op+"\"}").op().equals(op);
  for(String bad:new String[]{"{}","{\"action_type\":\"shell\"}","{\"action_type\":\"click\",\"coordinate\":[-1,1]}","{\"action_type\":\"scroll\",\"direction\":\"x\"}","{\"action_type\":\"wait\"}{}","{\"action_type\":\"wait\"}</tool_call><tool_call>{\"action_type\":\"wait\"}"}){
   try{parse(bad);throw new AssertionError(bad);}catch(JSONException expected){}
  }
  System.out.println("Decision OK");
 }
}
