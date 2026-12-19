# -*- coding: utf-8 -*-
from javax.imageio import ImageIO
from javax.swing import JOptionPane as Dialog, ImageIcon, SwingUtilities
from java.io import File, BufferedReader, InputStreamReader
from java.lang import ProcessBuilder, System
from java.util.concurrent import TimeUnit
from org.openpnp.gui import MainFrame
from org.openpnp.model import Configuration
from org.openpnp.util import UiUtils
from org.openpnp.machine.reference.feeder import ReferencePushPullFeeder

config=Configuration.get()
folder=File(System.getProperty("eco.home"))
window=MainFrame.get()

def scan(camera):
    frame=File.createTempFile("label-", ".png", folder)
    preview=File(frame.getPath()+".preview.png")
    try:
        ImageIO.write(camera.lightSettleAndCapture(), "png", frame)
        args=[File(folder,"runtime/python.exe").getPath(),"-X","utf8",File(folder,"ocr.py").getPath(),frame.getPath(),File(config.getConfigurationDirectory(),"parts.xml").getPath()]
        proc=ProcessBuilder(args).redirectErrorStream(True).start()
        if not proc.waitFor(30,TimeUnit.SECONDS):
            proc.destroyForcibly()
            raise Exception("OCR timeout")
        reader=BufferedReader(InputStreamReader(proc.getInputStream(),"UTF-8"))
        rows=[]
        while True:
            row=reader.readLine()
            if row is None: break
            rows.append(unicode(row))
        reader.close()
        if proc.exitValue(): raise Exception(u"\n".join(rows))
        part=None
        for row in rows:
            if row.startswith("Part ID    "):
                key=row[11:]
                if key!=u"немає однозначного збігу":
                    part=config.getPart(key)
                    if part and part.getId()!=key: part=None
        icon=ImageIcon(ImageIO.read(preview)) if preview.exists() else None
        return u"\n".join(rows),part,icon
    finally:
        frame.delete()
        preview.delete()

def review(results):
    for feeder,old,(msg,part,icon) in results:
        if feeder:
            msg=u"%s   [%s]\n%s"%(feeder.name,old.id if old else "-",msg)
        if feeder and part and part!=old:
            msg=msg.split(u"Призначення фідера")[0]+u"Призначити %s?"%part.id
            answer=Dialog.showConfirmDialog(window,msg,"Feeder OCR",Dialog.YES_NO_CANCEL_OPTION,Dialog.QUESTION_MESSAGE,icon)
            if answer in (Dialog.CANCEL_OPTION,Dialog.CLOSED_OPTION): break
            if answer==Dialog.YES_OPTION:
                if feeder.part!=old or machine.isBusy() or not machine.getFeeders().contains(feeder):
                    Dialog.showMessageDialog(window,u"Стан змінився. Повторіть сканування.")
                    break
                feeder.setPart(part)
                Dialog.showMessageDialog(window,u"%s → %s. Збережіть конфігурацію OpenPnP."%(feeder.name,part.id))
        else:
            Dialog.showMessageDialog(window,msg,"Feeder OCR",Dialog.PLAIN_MESSAGE,icon)

class Job(UiUtils.Thrunnable):
    def __init__(self,targets): self.targets=targets
    def thrun(self):
        camera=machine.defaultHead.defaultCamera
        results=[]
        for feeder,target in self.targets:
            if target:
                if not machine.isHomed() or not feeder.enabled or feeder.getOcrLocation()!=target:
                    raise Exception("Check Home and feeder coordinates")
                machine.defaultHead.moveToSafeZ()
                here=camera.location
                xy=target.convertToUnits(here.units)
                camera.moveTo(here.derive(xy.x,xy.y,None,None))
            results.append((feeder,feeder.part if feeder else None,scan(camera)))
        SwingUtilities.invokeLater(lambda: review(results))

def start():
    if machine.isBusy(): raise Exception("Machine busy")
    targets=[(None,None)]
    if mode=="part":
        selected=window.getFeedersTab().getSelections()
        if len(selected)!=1: raise Exception(u"Виберіть один фідер у Feeders.")
        targets=[(selected[0],None)]
    if mode=="all":
        if not machine.isHomed(): raise Exception("Home required")
        targets=[(f,f.getOcrLocation()) for f in machine.getFeeders() if isinstance(f,ReferencePushPullFeeder) and f.enabled and f.ocrRegion and f.ocrRegion.offsets]
        if not targets: raise Exception(u"Немає увімкнених PushPull з налаштованою областю OCR та зміщенням.")
        msg=u"Буде рух голови на Safe Z. Перевірте координати й вільний проїзд. Почати?\n"
        msg+=u"\n".join(u"%s   X %.3f   Y %.3f   %s"%(f.name,t.x,t.y,t.units) for f,t in targets)
        if Dialog.showConfirmDialog(window,msg,"All Feeder OCR",Dialog.YES_NO_OPTION)!=Dialog.YES_OPTION: return
    UiUtils.submitUiMachineTask(Job(targets))

try: start()
except Exception as exc: Dialog.showMessageDialog(window,unicode(exc),"Feeder OCR",Dialog.ERROR_MESSAGE)
