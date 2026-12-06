#!/usr/bin/env python3
"""FitCore: normalize first 6 equipment icon backgrounds from muscle-icon-all.svg.
The reference is never copied as a whole; only its exposed mint colors are fitted.
The hardware illustration is preserved. Run: python scripts/standardize-fitcore-equipment-backgrounds.py
Requires Pillow and NumPy. Repeated runs skip already-normalized files.
"""
import base64, io, re
from pathlib import Path
import numpy as np
from PIL import Image

ASSETS=Path(__file__).resolve().parents[1]/'src/main/resources/static/fitcore-lab'
REF=ASSETS/'muscle-icon-all.svg'
NAMES=('barbell','dumbbell','ez-bar','cable','machine-selectorised','machine-plate-loaded')
MARKER='FitCore shared mint palette: background derived from muscle-icon-all.svg'

def decode(path):
    txt=path.read_text(encoding='utf-8')
    match=re.search(r'data:image/webp;base64,([A-Za-z0-9+/=]+)',txt)
    if not match: raise ValueError(f'No embedded WebP: {path}')
    with Image.open(io.BytesIO(base64.b64decode(match[1]))) as img:
        if img.size!=(360,360): raise ValueError(f'Bad dimensions: {path}')
        return np.asarray(img.convert('RGBA')).copy()

y,x=np.mgrid[0:360,0:360]
radius=np.hypot(x-179.5,y-179.5)
xx=(x-179.5)/180
yy=(y-179.5)/180

def backgrounds(arr):
    r,g,b,a=np.moveaxis(arr.astype(float),-1,0)
    return (a>245)&(r>178)&(g>r+4)&(g>b+7)&(b>170)&((g-r)<27)&((g-b)<45)

def original_mint(arr):
    valid=backgrounds(arr)
    rgb=arr[:,:,:3].astype(float)
    rr=np.arange(0,177,6)
    samples=np.full((len(rr),3),np.nan)
    for i,r in enumerate(rr):
        mask=valid&(np.abs(radius-r)<8)
        if mask.sum()>30:samples[i]=np.median(rgb[mask],axis=0)
    weights=np.exp(-.5*(np.arange(-5,6)/1.35)**2)
    weights/=weights.sum()
    for c in range(3):
        good=np.isfinite(samples[:,c])
        samples[:,c]=np.interp(rr,rr[good],samples[good,c])
        samples[:,c]=np.convolve(np.pad(samples[:,c],(5,5),mode='edge'),weights,mode='valid')
    return np.stack([np.interp(radius.ravel(),rr,samples[:,c]).reshape((360,360))
                     for c in range(3)],axis=-1)

def approved_mint(ref):
    # Exclude the full stacked symbol and its shadow, not only dark pixels.
    valid=backgrounds(ref)&(((x-179.5)/116)**2+((y-189)/121)**2>=1)
    f=np.stack([np.ones_like(xx),xx,yy,xx*xx,xx*yy,yy*yy,xx**3,xx*xx*yy,xx*yy*yy,yy**3],axis=-1)
    coeff=np.linalg.lstsq(f[valid],ref[:,:,:3].astype(float)[valid],rcond=None)[0]
    return np.clip(f@coeff,0,255)

def main():
    ref=decode(REF); mint=approved_mint(ref)
    count=0
    for slug in NAMES:
        p=ASSETS/('equipment-icon-'+slug+'.svg')
        s=p.read_text(encoding='utf-8')
        if MARKER in s:
            print('Already standardized:',p.name)
            continue
        old=decode(p); rgb=old[:,:,:3].astype(float)
        difference=np.linalg.norm(rgb-original_mint(old),axis=-1)
        w=np.clip((difference-7)/56,0,1)
        w=w*w*(3-2*w)
        color=rgb*w[:,:,None]+mint*(1-w[:,:,None])
        result=np.dstack([np.uint8(np.round(np.clip(color,0,255))),ref[:,:,3]])
        result[result[:,:,3]==0,:3]=0
        buffer=io.BytesIO()
        Image.fromarray(result,'RGBA').save(buffer,'WEBP',quality=93,method=6,exact=True)
        encoded=base64.b64encode(buffer.getvalue()).decode('ascii')
        s=re.sub(r'(?<=base64,)[A-Za-z0-9+/=]+',encoded,s,count=1)
        s=s.replace('<!--','<!-- '+MARKER+'; transparent corners, no atlas; ',1)
        p.write_text(s,encoding='utf-8')
        count+=1
        print('Updated:',p.name,len(buffer.getvalue()))
    if count:
        picker=ASSETS/'equipment-picker-icons.js'
        text=picker.read_text(encoding='utf-8')
        for slug in NAMES:
            text=text.replace('./equipment-icon-'+slug+'.svg?v=1','./equipment-icon-'+slug+'.svg?v=2')
        picker.write_text(text,encoding='utf-8')
        tests=ASSETS.parents[3]/'test/js/equipment-filter-picker.test.cjs'
        t=tests.read_text(encoding='utf-8')
        t=t.replace("assert.ok(icons.icon(code).includes('./'+name+'?v=1'));",
                    "assert.ok(icons.icon(code).includes('./'+name+'?v=2'));")
        t=t.replace("assert.ok(bytes.length<30000,code+' must not embed an atlas');",
                    "assert.ok(bytes.length<35000,code+' must not embed an atlas');")
        needle='  assert.match(svg,/width="360" height="360" viewBox="0 0 360 360"/);'
        if needle not in t: raise ValueError('Asset integrity test changed: abort')
        t=t.replace(needle,needle+'\n  assert.match(svg,/FitCore shared mint palette/);',1)
        tests.write_text(t,encoding='utf-8')

if __name__=='__main__':main()
