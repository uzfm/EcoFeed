# -*- coding: utf-8 -*-
from org.openpnp.machine.reference.feeder import ReferencePushPullFeeder as PushPull
from org.openpnp.model import LengthUnit, Location
from org.openpnp.gui.support import AbstractConfigurationWizard
from javax.swing import JPanel, JButton, JOptionPane as D
from java.awt import GridLayout
from java.awt.event import ActionListener
from java.lang import Exception as JavaError
from math import hypot, isnan, isinf

mm=LengthUnit.Millimeters
names=['Location','Hole1Location','Hole2Location','FeedStartLocation','FeedMid1Location','FeedMid2Location','FeedMid3Location','FeedEndLocation']
labels=['Pick','Hole 1','Hole 2','Start','Mid 1','Mid 2','Mid 3','End']

def point(f,n):
    return getattr(f,'get'+n)().convertToUnits(mm)

def valid(f):
    if not isinstance(f,PushPull) or not f.isUsedAsTemplate(): return False
    a,b=point(f,'Hole1Location'),point(f,'Hole2Location')
    return a.isInitialized() and b.isInitialized() and hypot(a.x-b.x,a.y-b.y)>0.01 and f.getLocation().isInitialized()

def plan(source,cam):
    origin=point(source,'Location')
    cam=cam.convertToUnits(mm)
    dx,dy=cam.x-origin.x,cam.y-origin.y
    points=[]
    for name in names:
        p=point(source,name)
        if any(isnan(t) or isinf(t) for t in [p.x,p.y,p.z,p.rotation,dx,dy]):
            raise ValueError('Invalid coordinates')
        points.append(Location(mm,p.x+dx,p.y+dy,p.z,p.rotation) if p.isInitialized() else p)
    return dx,dy,points

def transfer(source,target,points):
    # Set the new reference frame before OpenPnP transforms the motion path.
    for name,p in zip(names[:3],points):
        getattr(target,'set'+name)(p)
    target.cloneFeederSettings(True,True,True,True,True,source)
    for name,p in zip(names,points):
        getattr(target,'set'+name)(p)
    if source.getOcrRegion() is None: target.setOcrRegion(None)
    target.resetCalibration()

def ready(panel,f,machine):
    tab=MainFrame.get().getFeedersTab()
    if list(tab.getSelections())!=[f] or not machine.getFeeders().contains(f):
        raise ValueError(u'Виберіть один цільовий фідер.')
    if panel.isDirty(): raise ValueError(u'Спочатку натисніть Apply або Reset на вкладці Configuration.')
    if f.isUsedAsTemplate(): raise ValueError(u'Виберіть новий фідер без позначки Use this one as Template.')
    if not f.part: raise ValueError(u'Спочатку виберіть деталь для нового фідера.')
    if not machine.isHomed() or machine.isBusy(): raise ValueError(u'Потрібен Home і зупинений станок.')
    return machine.getDefaultHead().getDefaultCamera()

def position(panel,f):
    machine=Configuration.get().getMachine()
    camera=ready(panel,f,machine)
    package=f.part.getPackage()
    choices=[s for s in machine.getFeeders() if s!=f and valid(s) and s.part and package and s.part.getPackage()==package]
    if not choices: raise ValueError(u'Немає шаблону для цього корпусу з двома різними отворами.')
    source=choices[0]
    if len(choices)>1:
        items=[u'%s [%s]'%(s.name,s.id) for s in choices]
        pick=D.showInputDialog(panel,u'Виберіть шаблон','Clone by Position',D.QUESTION_MESSAGE,None,items,items[0])
        if pick is None: return
        source=choices[items.index(pick)]
    before=camera.getLocation()
    dx,dy,points=plan(source,before)
    if hypot(dx,dy)<0.01: raise ValueError(u'Камера на точці шаблону. Наведіть її на нову деталь.')
    msg=u'%s → %s   (%s)\n%s   ΔX %+.3f   ΔY %+.3f мм\n'%(source.name,f.name,package.id,camera.name,dx,dy)
    for label,p in zip(labels,points):
        msg+=u'\n%s    X %.3f    Y %.3f    Z %.3f'%(label,p.x,p.y,p.z) if p.isInitialized() else u'\n%s    —'%label
    for name,label,new in zip(names[1:3],labels[1:3],points[1:3]):
        old=point(f,name)
        if old.isInitialized():
            msg+=u'\n%s vs saved:   ΔX %+.3f   ΔY %+.3f mm'%(label,new.x-old.x,new.y-old.y)
    msg+=u'\n\nДля паралельних однакових фідерів на одній висоті.\nЗамінити точки, подачу, Vision, OCR і Push-Pull?\nЛічильник подачі та калібрування скинуться. Деталь залишиться.\nРуху станка не буде.'
    if D.showOptionDialog(panel,msg,'Clone by Position',D.YES_NO_OPTION,D.WARNING_MESSAGE,None,[u'Застосувати',u'Скасувати'],u'Скасувати')!=0: return
    if ready(panel,f,machine).getLocation()!=before or not valid(source) or plan(source,before)[2]!=points:
        raise ValueError(u'Координати змінилися. Повторіть операцію.')
    reloadPanel=AbstractConfigurationWizard.getDeclaredMethod('loadFromModel')
    reloadPanel.setAccessible(True)
    source.getPipeline().clone()  # Check pipeline serialization before changing the target.
    transfer(source,f,points)
    reloadPanel.invoke(panel)
    D.showMessageDialog(panel,u'Перенесено. Відкрийте фідер заново, перевірте Push-Pull Motion і висоти до подачі. Збережіть конфігурацію.')

class CloneClick(ActionListener):
    def __init__(self,panel,owner): self.panel,self.owner=panel,owner
    def actionPerformed(self,event):
        try: position(self.panel,self.owner)
        except (Exception,JavaError) as error:
            D.showMessageDialog(self.panel,unicode(error),'Clone by Position',D.ERROR_MESSAGE)

def addClone(panel,owner,original):
    if original.getClientProperty('clone.position'): return
    parent=original.getParent()
    constraints=parent.getLayout().getConstraints(original)
    group=JPanel(GridLayout(2,1,0,2))
    button=JButton('Clone by Position')
    button.addActionListener(CloneClick(panel,owner))
    button.setToolTipText('Copy all settings using top camera XY. No machine motion.')
    parent.remove(original)
    group.add(original)
    group.add(button)
    parent.add(group,constraints)
    original.putClientProperty('clone.position',True)
    parent.revalidate()
    parent.repaint()
