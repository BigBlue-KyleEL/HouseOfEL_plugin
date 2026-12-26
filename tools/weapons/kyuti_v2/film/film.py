"""Film tools: cameras, her own view, captions, cost count, encoding."""
import sys,subprocess; from fx import *; from PIL import ImageDraw,ImageFont; from multiprocessing import Pool
FONT='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
def cam_keys(K,t):
    """K: (tick,(angle round her: 0 = in front, + her right; distance; height; look height; look ahead; fov))"""
    ts=[k[0] for k in K]; V=np.array([k[1] for k in K],float); return PchipInterpolator(ts,V)(np.clip(t,ts[0],ts[-1])) if len(ts)>1 else V[0]
def orbit(c,k,yaw0=0.):
    a,r,y,ly,lz,f=k; a=(a+yaw0)*D; w=yaw0*D; c=np.asarray(c,float); cam=c+[math.sin(a)*r,y,-math.cos(a)*r]; look=c+[math.sin(w)*lz,ly,-math.cos(w)*lz]; yy,pp=aim(cam,look); return cam,yy,pp,f
def stage_(t,cam,c=(0,0),cloud=.7,near=52.):
    """a scene that already knows its camera, so flat pieces can turn to it and nothing sits on the lens"""
    s=Scene(); s.time=t; s.cloud=cloud; s.c=np.round(np.array(c,float)); s.eye=np.asarray(cam[0],float); s.near=near; s.cam=cam; return s
OWN,BODY=.36,.50                                             # how solid healing looks: on your own screen, on somebody else
def late(s,a,fn):
    s.__dict__.setdefault('late',[]).append((a,fn))
def layered(s,cam):
    L=getattr(s,'late',[]); px=s.draw(*cam,1280,720,ss=SSQ)
    if not L: return px
    out=px.astype(np.float32); q0=px
    for a in sorted({a for a,_ in L}):
        [f() for b,f in L if b==a]; q=s.draw(*cam,1280,720,ss=SSQ); out+=a*(q.astype(np.float32)-q0); q0=q
    s.late=[]; return np.clip(out,0,255).astype(np.uint8)
MEASURE=[0]
def cost(s):
    if not MEASURE[0] or not getattr(s,'late',[]): return cost_(s)
    n=len(s.g); m=s.map.copy(); [f() for _,f in s.late]; c=cost_(s); del s.g[n:]; s.map[:]=m; return c
def cost_(s):
    """drawn faces of the staff and everything it causes; no bodies, no scenery"""
    return int(sum(len(g[0]) for g in s.g if len(g)<6)-getattr(s,'body',0)+sum(len(g[0]) for g in s.fp))
COST={}
def shoot(s,cam=None):
    cam=cam or s.cam; s.eye=np.asarray(cam[0],float); return layered(s,cam[:4])
SSQ=2
def caption(px,lab,sub=''):
    if not lab: return px
    im=Image.fromarray(px); d=ImageDraw.Draw(im); f=ImageFont.truetype(FONT,26); g=ImageFont.truetype(FONT,17); d.rectangle((22,20,30,50),fill=P['p2'])
    for dx,dy,c in((2,2,(20,34,44)),(0,0,(255,255,255))): d.text((40+dx,20+dy),lab,fill=c,font=f)
    if sub:
        for dx,dy,c in((1,1,(20,34,44)),(0,0,P['m0'])): d.text((40+dx,54+dy),sub,fill=c,font=g)
    return np.asarray(im)
# ---------------------------------------------------------------- first person. Eye at 0,0,0 looking to -z; the staff is the mirrored model, so the wing stays on the outside
FPR=dict(g=(18.5,-23.5,-32),rz=-7.,rx=-4.,ry=-192.); FS=.62; MIR=np.diag([-1.,1,1]); FPB=dict(**FPR,ws=5.,op=0.,tw=0.,wind=.4)
def fpkeys(n,K,base=None):
    b={**FPB,**(base or {})}; t=T(n); o={}
    for c in b:
        k=[q for q in sorted(K) if c in K[q]]; v=np.array([np.atleast_1d(np.asarray(K[q][c],float)) for q in k]) if k else np.array([np.atleast_1d(np.asarray(b[c],float))]); k=k or [0]; y=PchipInterpolator(k,v,axis=0)(np.clip(t,k[0],k[-1])) if len(k)>1 else np.repeat(v,len(t),0); o[c]=y if c=='g' else y[:,0]
    return o
def fpsolve(c,loop=False):
    n=len(c['rz']); I=np.repeat(np.eye(3)[None],n,0); R=rots(Rz,c['rz'])@rots(Rx,c['rx'])@rots(Ry,c['ry']); W=dict(staff=(R,c['g']/FS),base=(I,np.zeros((n,3)))); return dict(W=W,n=n,loop=loop,op=c['op'],tw=c['tw'],wind=c['wind'],ang=np.concatenate([[0],np.cumsum((c['ws'][1:]+c['ws'][:-1])/2/SR)]),lag=lagging(W['staff'],W['base'],c['wind'],loop),c=c)
def fpat(F,t):
    W,L=at(F,t); R,p=W['staff']; return R@MIR*FS,p*FS,L
def fpdraw(s,F,t,shift=(0,0,0),arm=True):
    R,p,L=fpat(F,t); p=p+np.asarray(shift,float); m=G('staff'); g=m.geo(m.world(L,(R,p)),s.tex); s.fp.append(g); s.cost=getattr(s,'cost',0)+len(g[0])
    if arm: b=G('body'); A=b.geo(b.world({},(np.eye(3),np.zeros(3))),s.tex,only=('rightArm',)); RR=Ry(-16)@Rx(82); c=p-(RR*.62)@np.array([5.5,12.6,0.]); s.fp.append((np.einsum('ij,nkj->nki',RR*.62,A[0])+c,np.einsum('ij,nj->ni',RR,A[1]),*A[2:]))
    return R,p
def fpworld(R,p,q,eye,yaw=0.,pitch=0.):
    """a point on the held staff -> the place in the world it seems to be at"""
    v=R@np.asarray(q,float)+p; return np.asarray(eye,float)+Ry(-yaw)@Rx(-pitch)@v
def crosshair(px): cv2.line(px,(630,360),(650,360),(250,252,250),2); cv2.line(px,(640,350),(640,370),(250,252,250),2); return px
def eyecam(eye,yaw=0.,pitch=0.,fov=70): return (np.asarray(eye,float),yaw,pitch,fov)
def look(s,eye,yaw=0.,pitch=0.,fov=70): s.eye=np.asarray(eye,float); return crosshair(layered(s,(eye,yaw,pitch,fov)))
# ---------------------------------------------------------------- running a film
_M=None
def _job(a): i,seg,t=a; px=_M.draw(seg,t); return np.ascontiguousarray(caption(px,seg.get('label',''),seg.get('sub',''))).tobytes()
def times(seg): return np.arange(seg['t0'],seg['t1'],seg.get('speed',1.)/3)
def run(mod,out,mb=21.):
    global _M; _M=mod; J=[(i,s,float(t)) for i,s in enumerate(mod.SEGS) for t in times(s)]; sec=len(J)/60; br=min(9000,int(mb*8000/sec-100))
    ff=subprocess.Popen(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r','60','-i','-','-c:v','libx264','-preset','veryfast','-crf','19','-maxrate','%dk'%br,'-bufsize','%dk'%(br*2),'-pix_fmt','yuv420p','-movflags','+faststart',out],stdin=subprocess.PIPE)
    with Pool(2) as p:
        for b in p.imap(_job,J,6): ff.stdin.write(b)
    ff.stdin.close(); ff.wait(); print('saved %s %.1f s %.1f MB'%(out,sec,os.path.getsize(out)/1e6))
def stills(mod,spec,out='../out/st.jpg',cols=4,scale=.5):
    ims=[]
    for x in spec:
        i,ts=x.split(':')
        for t in ts.split(','): ims.append(caption(mod.draw(mod.SEGS[int(i)],float(t)),mod.SEGS[int(i)].get('label',''),'t=%s'%t))
    sheet(ims,cols,out,scale)
def main(mod):
    a=sys.argv[1:]
    if a[0]=='stills': stills(mod,a[2:],cols=int(a[1]))
    else: run(mod,a[1])
def poses(F,ts,yaws,out='../out/look.jpg',dist=118,h=30,size=(320,330),fov=40):
    ims=[]
    for y in yaws:
        for t in ts:
            s=Scene(); W=at(F,t)[0]; c=W['base'][1]; s.c=np.round(c[[0,2]]); put(s,F,t); a=y*D; lk=c*[1,0,1]+[3,h,0]; cam=lk+np.array([math.sin(a),.12,-math.cos(a)])*dist; yy,pp=aim(cam,lk); ims.append(s.draw(cam,yy,pp,fov,*size,ss=1))
    sheet(ims,len(ts),out)
