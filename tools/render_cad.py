"""Render reference views from the exported W7 STL meshes (millimetres)."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import numpy as np
import struct

ROOT = Path(__file__).resolve().parents[1]
STL = ROOT / "cad/W7/STL"
OUT = ROOT / "app/help-images"
OUT.mkdir(parents=True, exist_ok=True)
FONT = Path("C:/Windows/Fonts/segoeui.ttf")
BOLD = Path("C:/Windows/Fonts/segoeuib.ttf")

def font(size, bold=False):
    path = BOLD if bold else FONT
    return ImageFont.truetype(str(path), size) if path.exists() else ImageFont.load_default()

def read_stl(path):
    data = path.read_bytes()
    count = struct.unpack_from("<I", data, 80)[0]
    if len(data) != 84 + count * 50:
        raise ValueError(f"Expected binary STL: {path}")
    return np.ndarray((count, 3, 3), dtype="<f4", buffer=data,
                      offset=96, strides=(50, 12, 4)).copy()

def render(draw, meshes, basis, box, colors):
    """Project triangles onto orthographic view axes and paint far faces first."""
    u, v, depth = (np.asarray(a, dtype=float) for a in basis)
    all_points = np.concatenate([m.reshape(-1, 3) for m in meshes])
    xy = np.column_stack((all_points @ u, all_points @ v))
    low, high = xy.min(axis=0), xy.max(axis=0)
    x, y, w, h = box
    scale = min(w / max(high[0]-low[0], 1e-6), h / max(high[1]-low[1], 1e-6))
    center = (low + high) / 2
    pixels = np.zeros((h, w, 4), dtype=np.uint8)
    depth_buffer = np.full((h, w), -np.inf)
    light = np.array([0.35, -0.45, 0.82])
    light /= np.linalg.norm(light)
    for mesh, color in zip(meshes, colors):
        projected = np.stack((mesh @ u, mesh @ v), axis=2)
        projected[:, :, 0] = x + w/2 + (projected[:, :, 0]-center[0])*scale
        projected[:, :, 1] = y + h/2 - (projected[:, :, 1]-center[1])*scale
        z = mesh @ depth
        normal = np.cross(mesh[:, 1]-mesh[:, 0], mesh[:, 2]-mesh[:, 0])
        length = np.linalg.norm(normal, axis=1)
        normal /= np.maximum(length[:, None], 1e-8)
        shade = np.clip(0.63 + 0.30 * np.abs(normal @ light), 0, 1)
        rgb = np.clip(np.asarray(color)[None, :] * shade[:, None], 0, 255).astype(int)
        projected[:, :, 0] -= x
        projected[:, :, 1] -= y
        for points, heights, face_color in zip(projected, z, rgb):
            x0=max(0, int(np.floor(points[:,0].min())))
            x1=min(w-1, int(np.ceil(points[:,0].max())))
            y0=max(0, int(np.floor(points[:,1].min())))
            y1=min(h-1, int(np.ceil(points[:,1].max())))
            if x1<x0 or y1<y0:continue
            a,b,c=points
            den=(b[1]-c[1])*(a[0]-c[0])+(c[0]-b[0])*(a[1]-c[1])
            if abs(den)<1e-8:continue
            xx,yy=np.meshgrid(np.arange(x0,x1+1)+.5,np.arange(y0,y1+1)+.5)
            wa=((b[1]-c[1])*(xx-c[0])+(c[0]-b[0])*(yy-c[1]))/den
            wb=((c[1]-a[1])*(xx-c[0])+(a[0]-c[0])*(yy-c[1]))/den
            wc=1-wa-wb
            zz=wa*heights[0]+wb*heights[1]+wc*heights[2]
            section=depth_buffer[y0:y1+1,x0:x1+1]
            mask=(wa>=-1e-5)&(wb>=-1e-5)&(wc>=-1e-5)&(zz>section)
            section[mask]=zz[mask]
            target=pixels[y0:y1+1,x0:x1+1]
            target[mask,:3]=face_color
            target[mask,3]=255
    # Highlight depth discontinuities so recesses and steps remain legible in plan views.
    valid=np.isfinite(depth_buffer)
    finite=depth_buffer[valid]
    if finite.size:
        span=max(float(finite.max()-finite.min()),1e-6)
        edge=np.zeros((h,w),dtype=bool)
        delta=max(.15,span*.035)
        for axis in (0,1):
            left=np.take(depth_buffer,range(depth_buffer.shape[axis]-1),axis=axis)
            right=np.take(depth_buffer,range(1,depth_buffer.shape[axis]),axis=axis)
            both=np.isfinite(left)&np.isfinite(right)
            diff=np.zeros_like(left)
            np.subtract(left,right,out=diff,where=both)
            mark=both&(np.abs(diff)>delta)
            if axis==0:edge[1:,:]|=mark
            else:edge[:,1:]|=mark
        pixels[edge,:3]=(pixels[edge,:3]*.65).astype(np.uint8)
    draw._image.paste(Image.fromarray(pixels),(x,y),Image.fromarray(pixels[:,:,3]))
    return high-low

TOP = ((1,0,0),(0,1,0),(0,0,1))
FRONT = ((1,0,0),(0,0,1),(0,-1,0))
SIDE = ((0,1,0),(0,0,1),(1,0,0))
u = np.array([1., 1., 0.]); u /= np.linalg.norm(u)
d = np.array([1., -1., 1.3]); d /= np.linalg.norm(d)
v = np.cross(d, u); v /= np.linalg.norm(v)
ISO = (u, v, d)
COLORS = {"Тіло": (116,170,194), "Кришка": (150,190,207),
          "Жовта": (245,190,68), "Зелена": (91,193,132)}
def color_for(title):
    return next((color for name,color in COLORS.items() if title.startswith(name)),(150,180,200))

def canvas(title, subtitle):
    im = Image.new("RGB", (1440, 1000), "#edf3f5")
    g = ImageDraw.Draw(im)
    g.rectangle((0,0,1440,115), fill="#143948")
    g.text((36,18), title, font=font(36, True), fill="white")
    g.text((36,68), subtitle, font=font(20), fill="#b9e7e1")
    return im, g

def panel(g, box, label):
    x,y,w,h = box
    g.rounded_rectangle((x,y,x+w,y+h), radius=15, fill="white", outline="#c6d7dd", width=2)
    g.text((x+16,y+10), label, font=font(22,True), fill="#163a48")

def main():
    meshes = []
    for path in sorted(STL.glob("*.stl")):
        mesh = read_stl(path)
        meshes.append((path, mesh))
        size = mesh.max(axis=(0,1))-mesh.min(axis=(0,1))
        title = path.stem.split("_")[0]
        im,g = canvas(title, "W7 • проєкції за STL • габарити в мм")
        boxes = [(24,135,684,410),(730,135,684,410),
                 (24,565,684,410),(730,565,684,410)]
        for box, label, basis in zip(boxes,
              ["Зверху • XY", "Спереду • XZ", "Збоку • YZ", "Ізометрія"],
              [TOP, FRONT, SIDE, ISO]):
            panel(g, box, label)
            x,y,w,h = box
            render(g,[mesh],basis,(x+35,y+50,w-70,h-100),[(120,180,201)])
        g.text((40,950),f"Габарити X × Y × Z: {size[0]:.2f} × {size[1]:.2f} × {size[2]:.2f} мм",
               font=font(20,True), fill="#163a48")
        im.save(OUT / (title + ".png"))
    im,g = canvas("EcoFeed W7 • складові", "Ізометрична проєкція експортованих STL")
    panel(g,(24,135,1000,835),"Розташування деталей")
    render(g,[m for _,m in meshes],ISO,(60,190,925,730),
           [color_for(p.stem.split("_")[0]) for p,_ in meshes])
    panel(g,(1040,135,374,835),"Позначення")
    for i,(p,m) in enumerate(meshes):
        title=p.stem.split("_")[0]
        color=color_for(title)
        y=205+i*100
        g.rounded_rectangle((1060,y,1096,y+36),radius=5,fill=color)
        g.text((1106,y+4),title,font=font(22,True),fill="#163a48")
    g.text((1060,660),"Геометрія STL",font=font(19),fill="#43636a")
    g.text((1060,690),"без допусків",font=font(19),fill="#43636a")
    im.save(OUT/"W7-assembly.png")
    opened = [(p,m) for p,m in meshes if not p.stem.startswith("Кришка")]
    im,g = canvas("EcoFeed W7 • без кришки", "Положення деталей за координатами STL")
    panel(g,(24,135,1000,835),"Розташування деталей")
    render(g,[m for _,m in opened],ISO,(60,190,925,730),
           [color_for(p.stem.split("_")[0]) for p,_ in opened])
    panel(g,(1040,135,374,835),"Позначення")
    for i,(p,m) in enumerate(opened):
        title=p.stem.split("_")[0];color=color_for(title);y=205+i*100
        g.rounded_rectangle((1060,y,1096,y+36),radius=5,fill=color)
        g.text((1106,y+4),title,font=font(22,True),fill="#163a48")
    im.save(OUT/"W7-open.png")
    # Separate the cover and gears along Z for an illustrative assembly view.
    offsets = {"Кришка": 42, "Жовта шестерня": 22, "Зелена шестерня": 17}
    separated = [m + np.array([0., 0., offsets.get(p.stem.split("_")[0], 0)])
                 for p, m in meshes]
    im,g = canvas("EcoFeed W7 • рознесений вигляд", "Деталі умовно піднято вздовж Z для огляду")
    panel(g,(24,135,1000,835),"Складові W7")
    render(g,separated,ISO,(60,190,925,730),
           [color_for(p.stem.split("_")[0]) for p,_ in meshes])
    panel(g,(1040,135,374,835),"Позначення")
    for i,(p,_) in enumerate(meshes):
        title=p.stem.split("_")[0];y=205+i*100
        g.rounded_rectangle((1060,y,1096,y+36),radius=5,fill=color_for(title))
        g.text((1106,y+4),title,font=font(22,True),fill="#163a48")
    g.text((1060,660),"Зміщення умовні",font=font(19),fill="#43636a")
    im.save(OUT/"W7-exploded.png")

if __name__ == "__main__":
    main()
