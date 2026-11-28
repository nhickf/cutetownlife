from PIL import Image
import json,sys
T=Image.open(sys.argv[1]).convert('RGBA')
def tile(c,r): return T.crop((c*16,r*16,c*16+16,r*16+16))
def avg(im,box):
    px=[im.getpixel((x,y)) for x in range(box[0],box[2]) for y in range(box[1],box[3])]
    px=[p for p in px if p[3]>200]
    if not px: return None
    return tuple(sum(p[i] for p in px)//len(px) for i in range(3))
G=avg(tile(1,1),(4,4,12,12))
bases={'S':(6,7),'D':(6,10),'W':(6,13)}
out={}
for k,(c0,r0) in {'S':(0,6),'D':(0,9),'W':(0,12)}.items():
    # find a pure base tile: lowest grass-likeness among block
    best=None
    for r in range(r0,r0+3):
        for c in range(0,13):
            a=avg(tile(c,r),(2,2,14,14))
            if a is None: continue
            d=sum((x-y)**2 for x,y in zip(a,G))
            if best is None or d>best[0]: best=(d,c,r,a)
    B=best[3]
    pats={}
    for r in range(r0,r0+3):
        for c in range(0,13):
            t=tile(c,r); 
            if avg(t,(0,0,16,16)) is None: continue
            cs=[]
            ok=True
            for box in [(0,0,4,4),(12,0,16,4),(0,12,4,16),(12,12,16,16)]:
                a=avg(t,box)
                if a is None: ok=False;break
                dg=sum((x-y)**2 for x,y in zip(a,G)); db=sum((x-y)**2 for x,y in zip(a,B))
                cs.append('G' if dg<db else k)
            if not ok: continue
            # also check center consistent
            key=''.join(cs)
            pats.setdefault(key,[]).append([c,r])
    out[k]={'base':best[1:3],'baseColor':B,'patterns':pats}
out['G']=G
print(json.dumps({k:(v if k=='G' else {'base':v['base'],'n':{p:len(l) for p,l in v['patterns'].items()}}) for k,v in out.items()}))
json.dump(out,open('patterns.json','w'))
