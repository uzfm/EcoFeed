"""Draw the conceptual tape coordinates diagram for the local help."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import math

root = Path(__file__).resolve().parents[1]
im = Image.new("RGB", (1440, 850), "#edf3f5")
g = ImageDraw.Draw(im)
def font(size, bold=False):
    path = Path("C:/Windows/Fonts") / ("segoeuib.ttf" if bold else "segoeui.ttf")
    return ImageFont.truetype(str(path), size) if path.exists() else ImageFont.load_default()
def label(x, y, text, size=24, color="#173847", bold=False):
    g.text((x,y),text,font=font(size,bold),fill=color)
def arrow(a,b,color="#08786d",width=4):
    g.line((a,b),fill=color,width=width)
    angle=math.atan2(b[1]-a[1],b[0]-a[0])
    pts=[b]+[(b[0]-15*math.cos(angle+t),b[1]-15*math.sin(angle+t)) for t in (-.45,.45)]
    g.polygon(pts,fill=color)
g.rectangle((0,0,1440,105),fill="#143948")
label(35,16,"EcoFeed • координати стрічки",36,"white",True)
label(35,64,"Схема зверху • умовний масштаб",20,"#b9e7e1")
g.rounded_rectangle((65,245,1370,640),radius=20,fill="#d5e4e6",outline="#78949d",width=3)
for x in (180,420,660,900,1140,1320):
    g.ellipse((x-27,292,x+27,346),fill="#607f8a",outline="#345762",width=3)
for x in (300,540,780,1020,1260):
    g.rounded_rectangle((x-59,430,x+59,558),radius=10,fill="#9db5bf",outline="#557680",width=3)
    g.rounded_rectangle((x-38,453,x+38,535),radius=6,fill="#32505c",outline="#244450",width=2)
    g.rectangle((x-34,455,x+34,468),fill="#d3e1e4")
    g.rectangle((x-34,520,x+34,532),fill="#d3e1e4")
for x in (420,660):
    g.ellipse((x-34,285,x+34,353),outline="#08786d",width=5)
g.line((420,319,660,319),fill="#08786d",width=3)
label(320,175,"Отвір 1",26,"#08786d",True);arrow((415,211),(420,282))
label(615,175,"Отвір 2",26,"#08786d",True);arrow((670,211),(660,282))
g.ellipse((747,449,813,539),outline="#f4a328",width=5)
arrow((780,692),(780,545),"#a86208")
label(650,705,"Центр забору XY",26,"#8a5000",True)
arrow((915,692),(1260,692))
label(950,705,"Напрямок протяжки",26,"#08786d",True)
g.line((300,590,540,590),fill="#335e70",width=3)
for x in (300,540):g.line((x,580,x,600),fill="#335e70",width=3)
label(303,610,"Крок кишень",21,"#335e70",True)
label(35,797,"Z забору та Z подачі задаються окремо в координатах станка.",22)
im.save(root/"app/help-images/Tape-coordinates.png")
