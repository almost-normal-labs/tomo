package mx.local.lupa;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import java.util.regex.Pattern;
import static mx.local.lupa.Agent.*;

final class Navigation {
 static final Pattern UNSAFE_CLASS=Pattern.compile(".*(Switch|Toggle|CheckBox|SeekBar|RadioButton|WebView|Spinner|RatingBar).*");
 static final Pattern SEARCH_HINT=Pattern.compile("(buscar|search)(?: en ajustes| settings)?");

 static boolean safe(AccessibilityNodeInfo n,String pkg){
  if(!n.isEnabled()||!n.isVisibleToUser()||n.isCheckable()||n.isChecked()||n.isPassword()||
     n.isAccessibilityDataSensitive()||n.getStateDescription()!=null||!pkg.equals(value(n.getPackageName())))return false;
  return !UNSAFE_CLASS.matcher(value(n.getClassName())).matches();
 }
 static boolean permitted(AccessibilityNodeInfo button,String pkg){
  if(!safe(button,pkg)||!button.isClickable())return false;
  for(var parent=button.getParent();parent!=null;parent=parent.getParent()){
   if(value(parent.getClassName()).contains("WebView"))return false;
  }
  var items=new ArrayList<AccessibilityNodeInfo>();items.add(button);
  boolean matched=false;
  for(int i=0;i<items.size();i++){
   var n=items.get(i);
   if(!safe(n,pkg)||(i>0&&n.isClickable()))return false;
   String t1=value(n.getText()),t2=value(n.getContentDescription()),t3=value(n.getHintText());
   if(!t1.isBlank()){if(!Router.navigation(pkg,t1))return false;matched=true;}
   if(!t2.isBlank()){if(!Router.navigation(pkg,t2))return false;matched=true;}
   if(!t3.isBlank()){if(!Router.navigation(pkg,t3))return false;matched=true;}
   for(int j=0;j<n.getChildCount();j++){
    var child=n.getChild(j);
    if(child==null||items.size()>=18)return false;
    items.add(child);
   }
  }
  return matched;
 }
 static AccessibilityNodeInfo target(AccessibilityNodeInfo root,String pkg,int x,int y){
  if(root==null)return null;
  return target(nodes(root),pkg,x,y);
 }
 static AccessibilityNodeInfo target(List<AccessibilityNodeInfo> all,String pkg,int x,int y){
  if(all==null)return null;
  AccessibilityNodeInfo hit=null;Rect rect=new Rect();
  for(var n:all){
   n.getBoundsInScreen(rect);
   if(!rect.contains(x,y)||!n.isClickable()||!n.isEnabled())continue;
   if(hit!=null)return null;
   hit=n;
  }
  return hit!=null&&permitted(hit,pkg)?hit:null;
 }
 static boolean searchField(AccessibilityNodeInfo n,String pkg){
  if(n==null||!n.isEditable()||!n.isFocused()||!safe(n,pkg)||!Router.navigation(pkg,"search"))return false;
  if(!value(n.getText()).isBlank()&&!n.isShowingHintText())return false;
  return SEARCH_HINT.matcher(Plan.norm(value(n.getHintText()))).matches()||
    SEARCH_HINT.matcher(Plan.norm(value(n.getContentDescription()))).matches()||
    SEARCH_HINT.matcher(Plan.norm(label(n))).matches();
 }
}
