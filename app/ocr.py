from pathlib import Path
import sys, re, xml.etree.ElementTree as ET
import numpy as np
import cv2
import onnxruntime as ort
from importlib.util import find_spec

def lines(image):
    b,g,r = cv2.split(image)
    # Remove red diagnostic lines on archived OpenPnP frames.
    overlay = ((r>190)&(g<90)&(b<90)).astype('uint8')
    gray = cv2.inpaint(r, cv2.dilate(overlay,np.ones((3,3),np.uint8)),5,cv2.INPAINT_TELEA)
    h,w = gray.shape
    white = cv2.threshold(gray,0,255,cv2.THRESH_BINARY+cv2.THRESH_OTSU)[1]
    contours,_ = cv2.findContours(white,cv2.RETR_EXTERNAL,cv2.CHAIN_APPROX_SIMPLE)
    if not contours: return
    c = max(contours,key=cv2.contourArea)
    if cv2.contourArea(c)<w*h*.065: return
    mask = np.zeros_like(gray)
    cv2.drawContours(mask,[c],0,255,-1)
    edge = max(5,w//80)
    mask = cv2.erode(mask,np.ones((edge,edge),np.uint8))
    gray[mask==0]=255
    ink = cv2.threshold(gray,0,255,cv2.THRESH_BINARY_INV+cv2.THRESH_OTSU)[1]
    boxes = [tuple(map(int,row[:4])) for row in cv2.connectedComponentsWithStats(ink)[2][1:]
             if row[4]>w*h*.00015 and row[2]<w*.45 and row[3]<h*.85]
    if not boxes: return
    height=max(b[3] for b in boxes)
    if height<h*.05: return
    boxes=sorted(b for b in boxes if b[3]>=height*.08)
    if len(boxes)<2: return
    ordered=sorted(boxes,key=lambda b:b[1])
    end=ordered[0][1]+ordered[0][3]
    cuts=[]
    for i,(_,y,_,d) in enumerate(ordered[1:],1):
        if y-end>height*.06:
            cuts.append((y-end,i))
        end=max(end,y+d)
    if cuts:
        _,i=max(cuts)
        groups=[sorted(ordered[:i]),sorted(ordered[i:])]
        if all(max(b[3] for b in group)>=height*.4 for group in groups):
            result=[crop(ink,group) for group in groups]
            if all(row is not None for row in result): return result
            return
    row=crop(ink,boxes)
    if row is not None: return [row]

def label(image):
    rows=lines(image)
    if rows and len(rows)==1: return rows[0]

def crop(ink,boxes):
    height=max(b[3] for b in boxes)
    top=min(y for x,y,a,d in boxes)
    bottom=max(y+d for x,y,a,d in boxes)
    if bottom-top>height*1.6: return
    spans=[]
    for x,y,a,d in boxes:
        if spans and x<=spans[-1][1]+height*.05:
            spans[-1][1]=max(x+a,spans[-1][1])
        else: spans.append([x,x+a])
    line=255-ink[top:bottom]
    gap=np.full((bottom-top,max(1,int(height*.11))),255,np.uint8)
    out=[]
    for x,end in spans:
        if out: out.append(gap)
        out.append(line[:,x:end])
    return np.hstack(out)

def engine():
    model=Path(find_spec('rapidocr_onnxruntime').origin).parent/'models/ch_PP-OCRv4_rec_infer.onnx'
    opts=ort.SessionOptions()
    opts.intra_op_num_threads=2
    session=ort.InferenceSession(str(model),opts,providers=['CPUExecutionProvider'])
    chars=['']+session.get_modelmeta().custom_metadata_map['character'].splitlines()+[' ']
    def read(line):
        im=cv2.resize(line,(max(1,round(40*line.shape[1]/line.shape[0])),40),interpolation=cv2.INTER_AREA)
        im=cv2.copyMakeBorder(im,4,4,6,6,cv2.BORDER_CONSTANT,value=255)
        arr=np.repeat(im[None,None],3,axis=1).astype(np.float32)/127.5-1
        scores=session.run(None,{session.get_inputs()[0].name:arr})[0][0]
        ids=scores.argmax(1)
        keep=(ids!=0)&(ids!=np.r_[0,ids[:-1]])
        return ''.join(chars[i] for i in ids[keep]).strip(),round(float(scores.max(1)[keep].min(initial=1)),3)
    return read

def identify(text, parts):
    compact=lambda s: re.sub(r'\s+', '', s)
    key=compact(text)
    exact=[s for s in parts if compact(s)==key]
    if len(exact)==1: return exact[0]
    # Only resolve I/1 in a numeric value with unit and tolerance.
    if not exact and re.fullmatch(r'[Il][0-9.]*[KkMR][0-9]+%',key):
        matches=[s for s in parts if compact(s)=='1'+key[1:]]
        if len(matches)==1: return matches[0]

if __name__=='__main__':
    path=Path(sys.argv[1])
    frame=cv2.imdecode(np.fromfile(path,np.uint8),cv2.IMREAD_COLOR)
    rows=lines(frame)
    if not rows:
        print('Етикетку не знайдено. Перевірте фокус, освітлення та положення камери.')
        sys.exit(0)
    width=max(row.shape[1] for row in rows)
    line=np.vstack([cv2.copyMakeBorder(row,0,0,0,width-row.shape[1],cv2.BORDER_CONSTANT,value=255) if i==0 else cv2.copyMakeBorder(row,max(3,row.shape[0]//5),0,0,width-row.shape[1],cv2.BORDER_CONSTANT,value=255) for i,row in enumerate(rows)])
    preview=cv2.resize(line,None,fx=min(480/line.shape[1],120/line.shape[0]),fy=min(480/line.shape[1],120/line.shape[0]),interpolation=cv2.INTER_AREA)
    cv2.imencode('.png',preview)[1].tofile(str(path)+'.preview.png')
    read=engine()
    texts,scores=zip(*(read(row) for row in rows))
    score=min(scores)
    raw=' '.join(texts)
    entries=ET.parse(sys.argv[2] if len(sys.argv)>2 else Path.home()/'.openpnp2/parts.xml').findall('part')
    parts=[p.attrib['id'] for p in entries]
    part=identify(raw,parts) if all(texts) else None
    if len(rows)==2 and all(texts):
        options={part} if part else set()
        for value,package in (texts,texts[::-1]):
            ids=[p.get('id') for p in entries if p.get('package-id')==package.strip()]
            match=identify(value,ids)
            if match: options.add(match)
        part=next(iter(options)) if len(options)==1 else None
    for i,text in enumerate(texts):
        print(('OCR    ' if not i else 'OCR 2  ')+(text or '—'))
    print('Part ID    '+(part or 'немає однозначного збігу'))
    if score<.8 or (part and ''.join(part.split()) not in [''.join(t.split()) for t in (*texts,raw)]):
        print('Перевірте символи на фото.')
    print('Призначення фідера не змінено.')


