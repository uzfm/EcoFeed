# PandaplacerOCR.buttons.v1
try:
    from java.lang import System
    from java.io import File
    execfile(File(System.getProperty('eco.home'),'buttons.py').getAbsolutePath(),{'__name__':'pandaplacer_buttons'})
except:
    import traceback
    traceback.print_exc()
