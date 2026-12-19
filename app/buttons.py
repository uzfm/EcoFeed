from java.awt.event import ActionListener
from java.io import File
from java.lang import System
from javax.swing import Timer, SwingUtilities, JOptionPane
from org.openpnp.gui import MainFrame
from org.openpnp.model import Configuration
from org.openpnp.machine.reference.feeder.wizards import ReferencePushPullFeederConfigurationWizard as Wizard

execfile(File(System.getProperty('eco.home'),'position.py').getAbsolutePath(),globals())

key='PandaplacerOCR.buttons.v1'
def field(panel,name):
    member=Wizard.getDeclaredField(name)
    member.setAccessible(True)
    return member.get(panel)

def launch(mode):
    source=File(System.getProperty('eco.home'),'bridge.py')
    execfile(source.getAbsolutePath(),dict(mode=mode,machine=Configuration.get().getMachine(),__name__='ocr_buttons'))

class Click(ActionListener):
    def __init__(self,mode,owner):
        self.mode=mode
        self.owner=owner
    def actionPerformed(self,event):
        try:
            if self.mode=='part':
                selected=MainFrame.get().getFeedersTab().getSelections()
                if len(selected)!=1 or selected[0]!=self.owner:
                    raise Exception('Select this feeder first')
            launch(self.mode)
        except Exception as e:
            JOptionPane.showMessageDialog(None,unicode(e))

def bind(button,action,mode,owner):
    if button.getClientProperty(key) or button.getAction()!=action or len(button.getActionListeners())!=1: return
    hook=Click(mode,owner)
    label=button.getText()
    button.setAction(None)
    button.setText(label+' [AI]')
    button.setToolTipText('Pandaplacer OCR - current camera frame' if mode=='part' else 'Pandaplacer OCR - confirm XY movement')
    button.addActionListener(hook)
    button.putClientProperty(key,True)

def visit(panel):
    if isinstance(panel,Wizard):
        owner=field(panel,'feeder')
        for b,a,m in [('btnSetPartByOcr','performOcrAction','part'),('btnOcrAllFeeders','allFeederOcrAction','all')]:
            bind(field(panel,b),field(panel,a),m,owner)
        original=field(panel,'btnSmartClone')
        if original and original.getParent() and not original.getClientProperty('clone.failed'):
            try: addClone(panel,owner,original)
            except:
                original.putClientProperty('clone.failed',True)
                import traceback
                traceback.print_exc()
    elif panel.isShowing() and hasattr(panel,'getComponents'):
        for child in panel.getComponents(): visit(child)

class Watch(ActionListener):
    def actionPerformed(self,event):
        try: visit(MainFrame.get().getFeedersTab())
        except:
            event.getSource().stop()
            import traceback
            traceback.print_exc()

def install():
    root=MainFrame.get().getRootPane()
    old=root.getClientProperty(key)
    if old: old.stop()
    timer=Timer(400,Watch())
    root.putClientProperty(key,timer)
    timer.start()

SwingUtilities.invokeLater(install)
