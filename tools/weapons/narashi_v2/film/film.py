"""Film tools: cameras, her own view, captions, cost count, encoding (after the Wind Staff's film.py)."""
import subprocess; from nfx import *; from PIL import ImageDraw,ImageFont; from multiprocessing import Pool
FONT='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'; COST={}; SSQ=2
def cam_keys(K,t):
    """(tick,(angle round her: 0 = in front, 180 = behind, + her right; distance; height; look height; look ahead; fov))"""
    ts=[k[0] for k in K]; V=np.array([k[1] for k in K],float); return PchipInterpolator(ts,V)(np.clip(t,ts[0],ts[-1])) if len(ts)>1 else V[0]
def orbit(c,k,yaw0=0.):
    a,r,y,ly,lz,f=k; a=(a+yaw0)*D; w=yaw0*D; c=np.asarray(c,float); cam=c+[math.sin(a)*r,y,-math.cos(a)*r]; look_=c+[math.sin(w)*lz,ly,-math.cos(w)*lz]; yy,pp=aim(cam,look_); return cam,yy,pp,f
def stage(t,cam,c=(0,0),cloud=.7,near=52.,sky=None):
    s=Scene(); s.time=t; s.cloud=cloud; s.c=np.round(np.array(c,float)); s.eye=np.asarray(cam[0],float); s.near=near; s.cam=cam
    if sky: s.sky=sky
    return s
def shoot(s,seg=None,t=0):
    if seg is not None: COST.setdefault(seg.get('label',''),{})[round(t,1)]=cost(s)
    c=s.cam; return s.draw(c[0],c[1],c[2],c[3],1280,720,ss=SSQ)
def caption(px,lab,sub=''):
    if not lab: return px
    im=Image.fromarray(px); d=ImageDraw.Draw(im); f=ImageFont.truetype(FONT,26); g=ImageFont.truetype(FONT,17); d.rectangle((22,20,30,50),fill=COR)
    for dx,dy,c in((2,2,(44,24,44)),(0,0,(255,255,255))): d.text((40+dx,20+dy),lab,fill=c,font=f)
    if sub:
        for dx,dy,c in((1,1,(44,24,44)),(0,0,(255,226,168))): d.text((40+dx,54+dy),sub,fill=c,font=g)
    return np.asarray(im)
# ---------------------------------------------------------------- her own view. Eye at 0,0,0 looking to -z
FS=.62; FPB=dict(g=(23.5,-20.5,-33.),rz=-9.,rx=-5.,ry=152.,bs=1.,bg=0.,cr=0.,lw=0.)
def fpkeys(n,K,base=None):
    b={**FPB,**(base or {})}; t=T(n); o={}
    for c in b:
        k=[q for q in sorted(K) if c in K[q]]; v=np.array([np.atleast_1d(np.asarray(K[q][c],float)) for q in k]) if k else np.array([np.atleast_1d(np.asarray(b[c],float))]); k=k or [0]; y=PchipInterpolator(k,v,axis=0)(np.clip(t,k[0],k[-1])) if len(k)>1 else np.repeat(v,len(t),0); o[c]=y if c=='g' else y[:,0]
    if o['bg'].max()>0: o['bg']=(o['bg']>.5)*1.
    return o
def fpsolve(c,loop=False):
    n=len(c['rz']); I=np.repeat(np.eye(3)[None],n,0); R=rots(Rz,c['rz'])@rots(Rx,c['rx'])@rots(Ry,c['ry']); Gs=(R,c['g']/FS); return dict(W=dict(staff=Gs,base=(I,np.zeros((n,3)))),n=n,loop=loop,bs=lag(c['bs'],3.6,.32,loop),bg=c['bg'],cr=lag(c['cr'],2.2,.45,loop),lag=lagging(Gs,loop,c['lw']),c=c)
def fppin(c,start=True,end=True,k0=2,k1=5,base=None):
    """her view: begins and ends on the rest pose"""
    b={**FPB,**(base or {})}; n=len(c['rz']); t=np.arange(n)/SR
    for on,w,i in((start,1-S1(t/k0),0),(end,S1((t-(n-1)/SR+k1)/k1),-1)):
        if on:
            for q in c:
                if q!='bg': d=np.asarray(b[q],float)-c[q][i]; c[q]=c[q]+w.reshape(-1,*[1]*(c[q].ndim-1))*(d-360*np.round(d/360) if q=='cr' else d)   # a whole turn is not turned back
    return c
def fpdraw(s,F,t,shift=(0,0,0),arm=True,left=None):
    W,L=at(F,t); R,p=W['staff']; p=p*FS+np.asarray(shift,float); g=staffgeo(s,L,(R*FS,p)); s.fp.append(g); s.staffn=len(g[0]); m=G('staff'); X=m.world(L,(R*FS,p)); s.lanp=X['lantern'][0]@m.bones['bub'][1]+X['lantern'][1]
    if arm: b=G('body'); A=b.geo(b.world({},(np.eye(3),np.zeros(3))),s.tex,only=('rightArm',)); RR=Ry(-16)@Rx(82); c=p-(RR*.62)@np.array([5.5,12.6,0.]); s.fp.append((np.einsum('ij,nkj->nki',RR*.62,A[0])+c,np.einsum('ij,nj->ni',RR,A[1]),*A[2:])); s.body=getattr(s,'body',0)+len(A[0])
    return R,p
def fjoin(cs,k=2):
    o=cs[0]
    for c in cs[1:]:
        m=max(1,int(round(k*SR))); u=S1(np.arange(m+1)/m); o={q:np.concatenate([o[q][:-m-1],o[q][-m-1:]*(1-u.reshape(-1,*[1]*(o[q].ndim-1)))+c[q][:m+1]*u.reshape(-1,*[1]*(o[q].ndim-1)),c[q][m+1:]]) for q in o}
    if o['bg'].max()>0: o['bg']=(o['bg']>.5)*1.
    return o
def fcut(c,n): return {q:v[np.arange(int(round(n*SR))+1)%(len(v)-1)] for q,v in c.items()}
def w2e(eye,yaw,pitch): return Rx(pitch)@Ry(yaw)
def e2w(q,eye,yaw=0.,pitch=0.): return np.asarray(eye,float)+Ry(-yaw)@Rx(-pitch)@np.asarray(q,float)
def eyecam(eye,yaw=0.,pitch=0.,fov=70): return (np.asarray(eye,float),yaw,pitch,fov)
def crosshair(px): cv2.line(px,(630,360),(650,360),(250,252,250),2); cv2.line(px,(640,350),(640,370),(250,252,250),2); return px
def look(s,seg=None,t=0): return crosshair(shoot(s,seg,t))
# ---------------------------------------------------------------- running a film
_M=None
def _job(a): i,seg,t=a; px=_M.draw(seg,t); return np.ascontiguousarray(caption(px,seg.get('label',''),seg.get('sub',''))).tobytes()
def times(seg): return np.arange(seg['t0'],seg['t1'],seg.get('speed',1.)/3)
def run(mod,out,mb=20.):
    global _M; _M=mod; J=[(i,s,float(t)) for i,s in enumerate(mod.SEGS) for t in times(s)]; sec=len(J)/60; br=min(9000,int(mb*8000/sec-100))
    if hasattr(mod,'F_'): mod.F_()
    ff=subprocess.Popen(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r','60','-i','-','-c:v','libx264','-preset','veryfast','-crf','19','-maxrate','%dk'%br,'-bufsize','%dk'%(br*2),'-pix_fmt','yuv420p','-movflags','+faststart',out],stdin=subprocess.PIPE)
    with Pool(2) as p:
        for b in p.imap(_job,J,6): ff.stdin.write(b)
    ff.stdin.close(); ff.wait(); print('saved %s %.1f s %.1f MB'%(out,sec,os.path.getsize(out)/1e6))
def stills(mod,spec,out='../out/st.jpg',cols=4,scale=.5):
    ims=[]
    for x in spec:
        i,ts=x.split(':')
        for t in ts.split(','): sg=mod.SEGS[int(i)]; ims.append(caption(mod.draw(sg,float(t)),sg.get('label',''),'t=%s  faces %s'%(t,list(COST.get(sg.get('label',''),{0:0}).values())[-1])))
    sheet(ims,cols,out,scale)
def peaks(mod,step=2.):
    for sg in mod.SEGS:
        COST.clear()
        for t in np.arange(sg['t0'],sg['t1'],step): mod.draw(sg,float(t))
        for k,v in COST.items(): b=max(v,key=v.get); print('  %-46s peak %5d faces at tick %g'%(k,v[b],b),flush=True)
def main(mod):
    a=sys.argv[1:]
    if a[0]=='stills': stills(mod,a[2:],cols=int(a[1]))
    elif a[0]=='peaks': peaks(mod,float(a[1]) if len(a)>1 else 2.)
    elif a[0]=='p':
        f,l=mod.CL[a[1]]; F=solve(f(),bool(l)); poses(F,[float(v) for v in a[2].split(',')],[float(v) for v in a[3].split(',')],**(dict(h=float(a[4])) if len(a)>4 else {}))
    else: run(mod,a[1])
def poses(F,ts,yaws,out='../out/look.jpg',dist=80,h=20,size=(300,300),fov=40):
    ims=[]; print('left hand off the shaft by at most %.2f'%F['miss'].max())
    for y in yaws:
        for t in ts:
            W=at(F,t)[0]; c=W['base'][1]; a=y*D; lk=c*[1,0,1]+[0,h,0]; cam=lk+np.array([math.sin(a),.12,-math.cos(a)])*dist; yy,pp=aim(cam,lk); s=stage(t,(cam,yy,pp,fov),c[[0,2]],0); put(s,F,t); ims.append(s.draw(cam,yy,pp,fov,*size,ss=1))
    sheet(ims,len(ts),out)
def fcutto(c,n): m=int(round(n*SR))+1; k=np.minimum(np.arange(m),len(c['rz'])-1); return {q:v[k] for q,v in c.items()}
def fseq(L,end,k=2.):
    k=round(k*SR)/SR; o=None
    for i,(c,s,*lp) in enumerate(L):
        e=(L[i+1][1]+k if i+1<len(L) else end)-s; c=fcut(c,e) if lp and lp[0] else fcutto(c,e); o=c if o is None else fjoin([o,c],k)
    return o
