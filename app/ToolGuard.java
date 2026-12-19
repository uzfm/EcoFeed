package eco;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.openpnp.gui.MainFrame;
import org.openpnp.model.Configuration;
import org.openpnp.util.UiUtils;

/** Serializes EcoFeed UI tasks and rejects stale tool selections before execution. */
final class ToolGuard {
 static final AtomicBoolean pending=new AtomicBoolean();
 record Selection(Object tool,Object nozzle){}
 static Selection selection(){
  var controls=MainFrame.get().getMachineControls();
  return new Selection(controls.getSelectedTool(),controls.getSelectedNozzle());
 }
 static void verify(Selection expected){
  Selection now=selection();
  if(now.tool()!=expected.tool()||now.nozzle()!=expected.nozzle())
   throw new IllegalStateException("Вибір інструмента змінився. Повторіть команду.");
 }
 static void submit(UiUtils.Thrunnable task){
  submit(task,()->{});
 }
 static void submit(UiUtils.Thrunnable task,Runnable finished){
  submit(task,finished,error->javax.swing.JOptionPane.showMessageDialog(null,error.getMessage(),"Помилка команди",javax.swing.JOptionPane.ERROR_MESSAGE));
 }
 static void submit(UiUtils.Thrunnable task,Runnable finished,Consumer<Throwable> onError){
  if(Configuration.get().getMachine().isBusy()||!pending.compareAndSet(false,true))
   throw new IllegalStateException("Команда вже виконується. Дочекайтеся завершення.");
  try{
   Selection expected=selection();
   UiUtils.submitUiMachineTask((java.util.concurrent.Callable<Void>)()->{
    verify(expected);task.thrun();return null;
   },result->{pending.set(false);finished.run();},error->{
    pending.set(false);
    try{finished.run();}finally{onError.accept(error);}
   });
  }catch(RuntimeException ex){pending.set(false);throw ex;}
 }
}
