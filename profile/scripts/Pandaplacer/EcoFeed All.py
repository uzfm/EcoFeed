from java.lang import System
from java.io import File
mode='all'
execfile(File(System.getProperty('eco.home'),'bridge.py').getAbsolutePath(),globals())
