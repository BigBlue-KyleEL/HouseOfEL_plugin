import os, sys
from PIL import Image
out=sys.argv[1]
SHAPE=["...OOOO..",
       "..OmvvvO.",
       ".OmgvbbvO",
       "OmvbbmbvO",
       "OvbbmbbvO",
       "OvbmbbbcO",
       ".Ovbbbvc.",
       ".OvvvvO..",
       "..OOOO..."]
def hexc(h): return tuple(int(h[i:i+2],16) for i in (1,3,5))+(255,)
PAL={"normal":{"O":"#0b0410","m":"#5a2580","v":"#3a1554","b":"#050108","g":"#a77ad8","c":"#8e1236"},
     "eclipse":{"O":"#1a0626","m":"#7a2ab0","v":"#4a1270","b":"#050108","g":"#e0c8ff","c":"#c0183e"}}
EMPTY={"O":"#0b0410","in":"#24132e"}
def img(kind, form="normal", cut=None):
    im=Image.new("RGBA",(9,9),(0,0,0,0))
    for y,row in enumerate(SHAPE):
        for x,ch in enumerate(row):
            if ch==".": continue
            full = kind=="full" or (kind=="half" and x>=cut)
            col = PAL[form][ch] if full else (EMPTY["O"] if ch=="O" else EMPTY["in"])
            im.putpixel((x,y),hexc(col))
    return im
img("empty").save(out+"empty.png")
for f,s in (("normal",""),("eclipse","_e")):
    img("full",f).save(out+f"full{s}.png")
    img("half",f,cut=4).save(out+f"half{s}.png")
prev=Image.new("RGBA",(10*64+16,2*80+16),(60,60,60,255))
for r,(f,s) in enumerate((("normal",""),("eclipse","_e"))):
    for i in range(10):
        k = "full" if i<6 else ("half" if i==6 else "empty")
        name = "empty.png" if k=="empty" else f"{k}{s}.png"
        ic = Image.open(out+name).resize((72,72),Image.NEAREST)
        prev.alpha_composite(ic,(8+i*64, 8+r*80))
prev.save(sys.argv[2])
print(sorted(os.listdir(out)))
