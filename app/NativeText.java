package eco;

import java.util.*;
import org.openpnp.Translations;
import org.openpnp.gui.support.PropertySheetWizardAdapter;
import org.openpnp.spi.PropertySheetHolder.PropertySheet;

/** Match OpenPnP widget captions in the active language. Never use captions as sheet IDs. */
final class NativeText {
 private static final Map<String,List<String>> keys=loadKeys();
 private static Map<String,List<String>> loadKeys(){
  Map<String,List<String>> result=new HashMap<>();
  ResourceBundle base=ResourceBundle.getBundle("org.openpnp.translations",Locale.ROOT);
  for(String key:base.keySet()){
   String value=base.getString(key);
   result.computeIfAbsent(value,k->new ArrayList<>()).add(key);
  }
  return result;
 }
 static boolean matches(String actual,String english){
  if(Objects.equals(actual,english))return true;
  if(actual==null)return false;
  for(String key:keys.getOrDefault(english,List.of())){
   try{if(actual.equals(Translations.getString(key)))return true;}
   catch(RuntimeException ignored){}
  }
  return false;
 }
 static String canonical(String actual,String... names){
  for(String name:names)if(matches(actual,name))return name;
  return null;
 }
 static boolean wizardIs(PropertySheet sheet,String simpleName){
  if(!(sheet instanceof PropertySheetWizardAdapter))return false;
  try{
   var field=PropertySheetWizardAdapter.class.getDeclaredField("wizard");
   field.setAccessible(true);Object wizard=field.get(sheet);
   return wizard!=null&&wizard.getClass().getSimpleName().equals(simpleName);
  }catch(ReflectiveOperationException ex){throw new IllegalStateException("Cannot identify OpenPnP wizard",ex);}
 }
}
