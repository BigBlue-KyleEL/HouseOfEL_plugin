"""Core: voxel models, bones, drawing. Units: 16 per block, Y up, front -Z, his right = +X."""
import numpy as np,ctypes,lite as cv2,math,json,os,uuid,base64,io,copy
from PIL import Image
HERE=os.path.dirname(os.path.abspath(__file__)); _l=cv2.NoEngine(); VP=ctypes.c_void_p; D=math.pi/180; F32=np.float32
WHITE,HI,TEAL,DK,NAVY=(250,255,254),(134,238,226),(57,197,187),(18,120,120),(10,46,58); PINK,PINK2=(236,92,162),(170,44,112); LEAF1,LEAF2,LEAF3,LEAF4=(112,172,58),(78,138,42),(56,104,36),(36,76,30)
PALC=dict(w=WHITE,h=HI,t=TEAL,d=DK,n=NAVY,p=PINK,q=PINK2,a=LEAF1,b=LEAF2,c=LEAF3,e=LEAF4,k=(20,24,32),dirt=(122,88,60),dirt2=(98,70,48),stone=(128,130,132),stone2=(98,100,104),grass=(98,142,72),dust=(196,186,160),cream=(238,240,206),gold=(250,222,140),black=(8,14,20))
PALK=list(PALC); PALT=np.zeros((1,len(PALK),4),np.uint8); PALT[0]=[(*PALC[k],255) for k in PALK]; PI={k:i for i,k in enumerate(PALK)}
def Rx(a): c,s=math.cos(a*D),math.sin(a*D); return np.array([[1,0,0],[0,c,-s],[0,s,c]])
def Ry(a): c,s=math.cos(a*D),math.sin(a*D); return np.array([[c,0,s],[0,1,0],[-s,0,c]])
def Rz(a): c,s=math.cos(a*D),math.sin(a*D); return np.array([[c,-s,0],[s,c,0],[0,0,1]])
C1=lambda x:np.clip(x,0,1)
def S1(x): x=C1(x); return x*x*(3-2*x)
FACES=[('north',(0,0,-1)),('south',(0,0,1)),('east',(1,0,0)),('west',(-1,0,0)),('up',(0,1,0)),('down',(0,-1,0))]
def corners(f,a,b):
    x0,y0,z0=a; x1,y1,z1=b
    return dict(north=[(x1,y1,z0),(x0,y1,z0),(x1,y0,z0),(x0,y0,z0)],south=[(x0,y1,z1),(x1,y1,z1),(x0,y0,z1),(x1,y0,z1)],east=[(x1,y1,z1),(x1,y1,z0),(x1,y0,z1),(x1,y0,z0)],west=[(x0,y1,z0),(x0,y1,z1),(x0,y0,z0),(x0,y0,z1)],
      up=[(x0,y1,z0),(x1,y1,z0),(x0,y1,z1),(x1,y1,z1)],down=[(x0,y0,z1),(x1,y0,z1),(x0,y0,z0),(x1,y0,z0)])[f]
class Atlas:
    def __init__(s,w=256): s.w=w; s.h=0; s.x=s.y=s.r=0; s.items=[]; s.seen={}
    def put(s,p):
        k=(p.shape,p.tobytes())
        if k in s.seen: return s.seen[k]
        h,w=p.shape[:2]
        if s.x+w>s.w: s.x=0; s.y+=s.r; s.r=0
        u=(s.x,s.y,s.x+w,s.y+h); s.items.append((u,p)); s.x+=w; s.r=max(s.r,h); s.h=max(s.h,s.y+h); s.seen[k]=u; return u
    def image(s):
        H=1
        while H<s.h: H*=2
        im=np.zeros((H,s.w,4),np.uint8)
        for u,p in s.items: im[u[1]:u[3],u[0]:u[2]]=p
        return im
class Model:
    """bones: name -> (parent, pivot). boxes: bone, from, to, faces {side: uv}."""
    def __init__(s,name,w=256): s.name=name; s.bones={}; s.rest={}; s.boxes=[]; s.at=Atlas(w); s.frames=None
    def bone(s,n,parent,piv,rest=None):
        """rest: a fixed turn of the bone about its pivot (blades at 60 degrees and so on)"""
        s.bones[n]=(parent,np.array(piv,float)); s.rest[n]=np.eye(3) if rest is None else rest; return n
    def box(s,bone,a,b,paint,infl=0.,px=1.,only=None,rot=None,piv=None):
        """paint(face,i,j,w,h) -> rgb or None; px = units per pixel"""
        a=np.array(a,float); b=np.array(b,float); z=np.maximum(1,np.round((b-a)/px)).astype(int); F={}
        for f,_ in FACES:
            if only and f not in only: continue
            w,h=dict(north=(z[0],z[1]),south=(z[0],z[1]),east=(z[2],z[1]),west=(z[2],z[1]),up=(z[0],z[2]),down=(z[0],z[2]))[f]; p=np.zeros((h,w,4),np.uint8)
            for j in range(h):
                for i in range(w):
                    c=paint(f,i,j,w,h)
                    if c is not None: p[j,i]=(*[int(max(0,min(255,q))) for q in c[:3]],255)
            F[f]=s.at.put(p)
        s.boxes.append(dict(bone=bone,a=a-infl,b=b+infl,faces=F,rot=rot,piv=np.array(piv if piv is not None else (a+b)/2,float))); return s
    def vox(s,bone,G,org,u,rot=None):
        """G: {(x,y,z): rgb}; voxel size u, voxel (0,0,0) starts at org. Greedy boxes, hidden faces dropped, one pixel per voxel."""
        left=set(G); org=np.array(org,float); 
        for k in sorted(G,key=lambda q:(q[1],q[2],q[0])):
            if k not in left: continue
            x,y,z=k; best=None
            for order in((0,1,2),(1,0,2),(2,1,0)):
                e=[1,1,1]
                for ax in order:
                    while True:
                        t=list(e); t[ax]+=1; r=[range(k[i]+(e[ax] if i==ax else 0),k[i]+t[i]) for i in range(3)]
                        if all((p,q,w) in left for p in r[0] for q in r[1] for w in r[2]): e=t
                        else: break
                if best is None or np.prod(e)>np.prod(best): best=e
            e=best; hi=(x+e[0],y+e[1],z+e[2]); F={}
            for p in range(x,hi[0]):
                for q in range(y,hi[1]):
                    for w in range(z,hi[2]): left.discard((p,q,w))
            for f,n in FACES:
                ax=[i for i in range(3) if n[i]][0]; lay=(hi[ax]-1 if n[ax]>0 else k[ax]); vis=False
                X=range(x,hi[0]);Y=range(hi[1]-1,y-1,-1);Z=range(z,hi[2])
                g=dict(north=lambda:[[(p,q,z) for p in reversed(X)] for q in Y],south=lambda:[[(p,q,hi[2]-1) for p in X] for q in Y],east=lambda:[[(hi[0]-1,q,w) for w in reversed(Z)] for q in Y],west=lambda:[[(x,q,w) for w in Z] for q in Y],up=lambda:[[(p,hi[1]-1,w) for p in X] for w in Z],down=lambda:[[(p,y,w) for p in X] for w in reversed(Z)])[f]()
                P=np.zeros((len(g),len(g[0]),4),np.uint8)
                for j,row in enumerate(g):
                    for i,c in enumerate(row):
                        P[j,i]=(*G[c],255)
                        if (c[0]+n[0],c[1]+n[1],c[2]+n[2]) not in G: vis=True
                if vis: F[f]=s.at.put(P)
            if F: s.boxes.append(dict(bone=bone,a=org+np.array(k)*u,b=org+np.array(hi)*u,faces=F))
        return s
    def sheets(s,bone,G,org,u,col=None,two=False,split=.0,alpha=None):
        """G: {(x,y,z): rgb or (rgb,alpha)}. For every direction and depth ONE sheet with cut-out pixels: looks exactly like the voxels, a fraction of the faces.
        col(voxel,face) overrides the colour (may return 4 values); two = also seen from behind; split: a sheet emptier than this is cut into its separate pieces"""
        org=np.array(org,float); AX=dict(north=(2,-1),south=(2,1),east=(0,1),west=(0,-1),up=(1,1),down=(1,-1)); L={}
        for v in G:
            for f,n in FACES:
                if (v[0]+n[0],v[1]+n[1],v[2]+n[2]) not in G: L.setdefault((f,v[AX[f][0]]),[]).append(v)
        for (f,lay_),V in sorted(L.items()):
            ax,sg=AX[f]; o=[i for i in range(3) if i!=ax]
            def emit(V):
                lo=[min(v[i] for v in V) for i in range(3)]; hi=[max(v[i] for v in V)+1 for i in range(3)]; p=lay_+(1 if sg>0 else 0); a=[lo[0],lo[1],lo[2]]; b=[hi[0],hi[1],hi[2]]; a[ax]=b[ax]=p
                w,h=dict(north=(b[0]-a[0],b[1]-a[1]),south=(b[0]-a[0],b[1]-a[1]),east=(b[2]-a[2],b[1]-a[1]),west=(b[2]-a[2],b[1]-a[1]),up=(b[0]-a[0],b[2]-a[2]),down=(b[0]-a[0],b[2]-a[2]))[f]; P=np.zeros((h,w,4),np.uint8)
                for v in V:
                    x,y,z=v; i,j=dict(north=(b[0]-1-x,b[1]-1-y),south=(x-a[0],b[1]-1-y),east=(b[2]-1-z,b[1]-1-y),west=(z-a[2],b[1]-1-y),up=(x-a[0],z-a[2]),down=(x-a[0],b[2]-1-z))[f]; c=G[v] if col is None else col(v,f); 
                    if c is not None: P[j,i]=(*[int(max(0,min(255,q))) for q in c[:3]],int(c[3]) if len(c)>3 else 255)
                s.boxes.append(dict(bone=bone,a=org+np.array(a)*u,b=org+np.array(b)*u,faces={f:s.at.put(P)},piv=org,two=two))
            left=set(V); area=lambda V:np.prod([max(v[i] for v in V)-min(v[i] for v in V)+1 for i in o])
            if split and len(V)/area(V)<split:
                while left:
                    st=[left.pop()]; c=[]
                    while st:
                        q=st.pop(); c.append(q)
                        for i in o:
                            for d in(-1,1):
                                r=list(q); r[i]+=d; r=tuple(r)
                                if r in left: left.discard(r); st.append(r)
                    emit(c)
            else: emit(V)
        return s
    def ready(s):
        s.tex=[s.at.image()] if s.frames is None else s.frames(s.at.image()); s.bn=list(s.bones); ix={n:i for i,n in enumerate(s.bn)}; Q=[];N=[];U=[];B=[]
        for b in s.boxes:
            for f,n in FACES:
                if f in b['faces']:
                    c=np.array(corners(f,b['a'],b['b']),float); r=b.get('rot'); Q.append(c if r is None else (c-b['piv'])@r.T+b['piv']); N.append(n if r is None else r@np.array(n,float)); u=b['faces'][f]; U.append([(u[0],u[1]),(u[2],u[1]),(u[0],u[3]),(u[2],u[3])]); B.append(ix[b['bone']])
        s.Q=np.array(Q,F32); s.N=np.array(N,F32); s.U=np.array(U,F32); s.B=np.array(B); return s
    def world(s,L,base=None):
        """L: bone -> (local rotation, local offset). Returns bone -> (R,t) in the world."""
        W={}; I=(np.eye(3),np.zeros(3)); base=base or I
        for n,(p,o) in s.bones.items():
            Rp,tp=W[p] if p else base; r,q=L.get(n,I); R=Rp@s.rest[n]@r; W[n]=(R,Rp@(o+q)+tp-R@o)
        return W
    def geo(s,W,tex,glow=0.,skip=(),frame=0,only=None):
        R=np.array([W[n][0] for n in s.bn],F32); T=np.array([W[n][1] for n in s.bn],F32); k=slice(None)
        if skip or only: k=np.array([(s.bn[b] not in skip) and (not only or s.bn[b] in only) for b in s.B])
        B=s.B[k]; N_=np.einsum('nij,nj->ni',R[B],s.N[k]); N_/=np.linalg.norm(N_,axis=1)[:,None]+1e-9; return (np.einsum('nij,nkj->nki',R[B],s.Q[k])+T[B][:,None],N_,s.U[k],np.full(len(B),tex.add(s.tex[frame%len(s.tex)]),np.int32),glow)
class Tex:
    def __init__(s): s.t=[PALT]; s.k={id(PALT):0}
    def add(s,a):
        if id(a) not in s.k: s.k[id(a)]=len(s.t); s.t.append(np.ascontiguousarray(a))
        return s.k[id(a)]
# ---------------------------------------------------------------- bbmodel export
def euler(R):
    """Blockbench turns x, then y, then z: R = Rz Ry Rx"""
    if R is None: return [0,0,0]
    R=np.asarray(R); y=math.asin(max(-1,min(1,-R[2,0]))); x=math.atan2(R[2,1],R[2,2]); z=math.atan2(R[1,0],R[0,0]); return [round(math.degrees(v),4)+0. for v in(x,y,z)]
def bbmodel(models,path,name,pre=None):
    """models: list of (Model, {root bone: parent bone in an earlier model}, prefix)"""
    U=lambda:str(uuid.uuid4()); d=dict(meta=dict(format_version='5.0',model_format='free',box_uv=False),name=name,model_identifier=name.lower().replace('-','_'),visible_box=[2,4,1],variable_placeholders='',variable_placeholder_buttons=[],timeline_setups=[],unhandled_root_fields={},elements=[],groups=[],outliner=[],textures=[],animations=[]); G={}; off=0
    for ti,(m,att) in enumerate(models):
        im=m.at.image() if m.frames is None else m.tex[0]; f=io.BytesIO(); Image.fromarray(im).save(f,'PNG'); h,w=im.shape[:2]
        d['textures'].append(dict(name=m.name+'.png',id=str(ti),uuid=U(),width=w,height=h,uv_width=w,uv_height=h,source='data:image/png;base64,'+base64.b64encode(f.getvalue()).decode(),mode='bitmap',internal=True))
        if ti==0: d['resolution']=dict(width=w,height=h)
        for n,(p,o) in m.bones.items():
            u=U(); d['groups'].append(dict(name=n,uuid=u,export=True,locked=False,scope=0,selected=False,visibility=True,origin=[round(float(v),4) for v in o],rotation=euler(m.rest.get(n)),bedrock_binding='',color=ti,children=[],reset=False,shade=True,mirror_uv=False,autouv=0,isOpen=True,primary_selected=False)); G[n]=dict(uuid=u,isOpen=True,children=[]); q=p or att
            (G[q]['children'] if q else d['outliner']).append(G[n])
        for b in m.boxes:
            u=U(); F={k:dict(uv=list(map(int,b['faces'][k])),texture=ti) if k in b['faces'] else dict(uv=[0,0,0,0],texture=None) for k,_ in FACES}
            d['elements'].append(dict(name=b['bone'],type='cube',**{'from':[round(float(v),4) for v in b['a']],'to':[round(float(v),4) for v in b['b']]},autouv=0,color=ti,origin=[round(float(v),4) for v in b['piv']] if b.get('rot') is not None else [0,0,0],rotation=euler(b.get('rot')),faces=F,uuid=u)); G[b['bone']]['children'].append(u)
    json.dump(d,open(path,'w')); return path
# ---------------------------------------------------------------- picture
_g=np.random.default_rng(5); GN=512; _a=_g.uniform(-1,1,(GN,GN)); _b=np.kron(_g.uniform(-1,1,(GN//4,GN//4)),np.ones((4,4))); _s=np.array([(93,127,70),(99,134,74),(105,141,79),(111,147,83)])
GTILE=np.ascontiguousarray(_s[np.clip(((_a*.5+_b*.32+.8)/1.6*4).astype(int),0,3)].astype(np.uint8))
SKY=dict(day=((112,164,222),(202,226,240),(1.,1.,1.),0.),dusk=((42,58,104),(224,158,150),(.80,.70,.78),.25),night=((8,16,34),(20,64,84),(.30,.46,.56),1.))
def mix_sky(k):
    """k 0..1 from day to teal night"""
    a,b=SKY['day'],SKY['night']; return tuple(np.array(a[i],float)*(1-k)+np.array(b[i],float)*k for i in range(4))
MN=1024; LDIR=np.array([.42,.80,-.42]); LDIR/=np.linalg.norm(LDIR)
_ax=np.arange(MN)-MN//2+.5; GX,GZ=np.meshgrid(_ax,_ax); GX=GX.astype(F32); GZ=GZ.astype(F32)
def _noise(n,cell,seed):
    r=np.random.default_rng(seed); g=r.uniform(0,1,(n//cell+2,n//cell+2)).astype(F32); return cv2.resize(g,None,fx=cell,fy=cell,interpolation=cv2.INTER_CUBIC)[:n,:n]
N1=np.clip(_noise(MN,16,1)*.6+_noise(MN,6,2)*.4,0,1); N2=np.random.default_rng(9).uniform(0,1,(MN,MN)).astype(F32); N3=cv2.resize(np.random.default_rng(10).uniform(0,1,(MN//3+1,)*2).astype(F32),None,fx=3,fy=3,interpolation=cv2.INTER_NEAREST)[:MN,:MN]
class Scene:
    """Collects everything of one moment, then draws it from any camera."""
    def __init__(s,c=(0,0)): s.tex=Tex(); s.g=[]; s.map=np.zeros((MN,MN,4),np.uint8); s.sh=np.full((MN,MN),255,np.uint8); s.lights=[]; s.sky=SKY['day']; s.c=np.round(np.array(c,float)); s.time=0.; s.cloud=.75; s.shake=0.; s.fp=[]; s.al=[]; s.fpal=[]
    def add(s,g):
        if g is None: return
        for x in (g if isinstance(g,list) else [g]):
            if len(x[0]): s.g.append(x)
    def light(s,p,col,r): s.lights.append((*p,*[c/255. for c in col],r))
    def shadow(s,Q,y0=0.,k=150):
        """hard pixel shadow of quads on the ground"""
        q=np.asarray(Q); t=(q[...,1]-y0)/LDIR[1]; x=q[...,0]-LDIR[0]*t-s.c[0]+MN/2; z=q[...,2]-LDIR[2]*t-s.c[1]+MN/2; m=np.zeros((MN,MN),np.uint8)
        for p in np.ascontiguousarray(np.round(np.stack([x,z],-1)).astype(np.int32)[:,[0,1,3,2]]): cv2.fillConvexPoly(m,p,1)
        s.sh[m>0]=k
    def area(s,x,z,r):
        i0=int(max(0,x-r-s.c[0]+MN/2)); i1=int(min(MN,x+r-s.c[0]+MN/2+1)); j0=int(max(0,z-r-s.c[1]+MN/2)); j1=int(min(MN,z+r-s.c[1]+MN/2+1)); k=(slice(j0,max(j0,j1)),slice(i0,max(i0,i1))); X=GX[k]+s.c[0]-x; Z=GZ[k]+s.c[1]-z; return k,X,Z
    def put(s,k,m,col,a=255): s.map[k][m]=(*(PALC[col] if isinstance(col,str) else col),a)
    def ring(s,x,z,r,w,cols=('w','h','t','d'),keep=1.,wob=2.5,seed=0):
        """a crisp ring: white-hot edge outside, darker inside; keep<1 crumbles in chunks"""
        k,X,Z=s.area(x,z,r+w+4)
        if X.size==0: return
        R=np.hypot(X,Z)-r-(np.roll(N1,seed*37,0)[k]-.5)*wob*2; K=np.roll(N3,seed*53,1)[k]<keep; n=len(cols)
        for i,c in enumerate(cols): s.put(k,(R<=w*(.5-i/n))&(R>w*(.5-(i+1)/n))&K,c)
    def disc(s,x,z,r,col,keep=1.,wob=2.,seed=0):
        k,X,Z=s.area(x,z,r+4)
        if X.size: s.put(k,(np.hypot(X,Z)<r-(np.roll(N1,seed*37,0)[k]-.5)*wob*2)&(np.roll(N3,seed*53,1)[k]<keep),col)
    def draw(s,cam,yaw,pitch,fov,w=1280,h=720,ss=2,roll=0.,extra=None):
        W,H=w*ss,h*ss; cam=np.array(cam,float); k=s.shake; tt=s.time; yaw+=k*.5*math.sin(tt*5.3); pitch+=k*.5*math.cos(tt*6.7); y,p=yaw*D,pitch*D
        fw=np.array([math.sin(y)*math.cos(p),-math.sin(p),-math.cos(y)*math.cos(p)]); rt=np.array([math.cos(y),0,math.sin(y)]); up=np.cross(rt,fw)
        if roll: c,q=math.cos(roll*D),math.sin(roll*D); rt,up=rt*c+up*q,up*c-rt*q
        f=H/2/math.tan(fov/2*D); px=np.empty((H,W,3),np.uint8); dp=np.empty((H,W),F32); a=lambda v:np.ascontiguousarray(np.asarray(v,F32)); z,hz,gt,st=s.sky
        P=a([*z,*hz,*gt,float(np.squeeze(st)),tt*1.2,s.cloud,s.c[0],s.c[1]]); L=a(np.array(s.lights,F32).reshape(-1,7)); arr=[a(cam),a(fw),a(rt),a(up),P,L]
        b=np.empty((h,w,3),np.uint8); bd=np.empty((h,w),F32); _l.back(b.ctypes.data_as(VP),bd.ctypes.data_as(VP),w,h,ctypes.c_float(f/ss),*[q.ctypes.data_as(VP) for q in arr[:5]],GTILE.ctypes.data_as(VP),GN,s.map.ctypes.data_as(VP),s.sh.ctypes.data_as(VP),MN,L.ctypes.data_as(VP),len(L))
        px=np.ascontiguousarray(cv2.resize(b,(W,H),interpolation=cv2.INTER_NEAREST)) if ss>1 else b; dp=np.ascontiguousarray(cv2.resize(bd,(W,H),interpolation=cv2.INTER_LINEAR)) if ss>1 else bd
        amb=np.asarray(gt,F32); s._draw(s.g,cam,fw,rt,up,f,W,H,px,dp,amb); s._blend(s.al,cam,fw,rt,up,f,W,H,px,dp,amb)
        if s.fp or s.fpal or extra:                                    # things held in front of the eye: always on top, seen from a fixed eye
            dp[:]=0; I=np.eye(3); s._draw(s.fp,np.zeros(3),np.array([0,0,-1.]),I[0],I[1],H/2/math.tan(35*D),W,H,px,dp,amb,fp=True); s._blend(s.fpal,np.zeros(3),np.array([0,0,-1.]),I[0],I[1],H/2/math.tan(35*D),W,H,px,dp,amb)
        return cv2.resize(px,(w,h),interpolation=cv2.INTER_AREA) if ss>1 else px
    def _draw(s,G,cam,fw,rt,up,f,W,H,px,dp,amb,fp=False):
        if not fp: G=[g if len(g)<6 else tuple(v[k] if i<4 else v for i,v in enumerate(g)) for g in G for k in [np.linalg.norm(g[0].mean(1)-cam,axis=1)>44 if len(g)>5 and g[5]=='far' else slice(None)]]
        if not fp: G=[g for g in G if len(g)<6 or g[5]!='mob' or np.linalg.norm(g[0].mean((0,1))-cam)>62]
        G=[g for g in G if len(g[0])]
        if not G: return
        Q=np.concatenate([g[0] for g in G]).astype(F32); N=np.concatenate([g[1] for g in G]).astype(F32); U=np.concatenate([g[2] for g in G]).astype(F32); T=np.concatenate([g[3] for g in G]).astype(np.int32); gl=np.concatenate([np.full(len(g[0]),g[4],F32) for g in G]); two=gl>=2; gl=np.minimum(gl,1)
        q=Q-cam.astype(F32); c=q.mean(1); ok=two|(np.einsum('ni,ni->n',N,c)<0); q=q[ok]; N=N[ok]; c=c[ok]; gl=gl[ok]; M=np.stack([rt,up,fw],1).astype(F32); v=np.ascontiguousarray(q@M)
        sh=(.83+.17*np.maximum(0,N@LDIR.astype(F32))+.10*np.maximum(0,N[:,1])-.13*np.abs(N[:,0]))[:,None]*amb[None]
        wc=c+cam.astype(F32)
        for l in ([] if fp else s.lights):
            l=np.array(l,F32); d=l[:3]-wc; r=np.linalg.norm(d,axis=1)+1e-3; k=np.maximum(0,1-(r/l[6])**2)**2*(.45+.55*np.maximum(0,np.einsum('ni,ni->n',N,d)/r)); sh=sh+k[:,None]*l[3:6][None]
        if fp and s.lights: sh=sh+.12*sum(np.array(l[3:6],F32) for l in s.lights[:1])
        sh=np.ascontiguousarray((sh*(1-gl[:,None])+gl[:,None]).astype(F32)); U=np.ascontiguousarray(U[ok]); T=np.ascontiguousarray(T[ok]); t=s.tex.t
        _l.quads(len(v),v.ctypes.data_as(VP),U.ctypes.data_as(VP),sh.ctypes.data_as(VP),T.ctypes.data_as(VP),(VP*len(t))(*[a.ctypes.data for a in t]),(ctypes.c_int*len(t))(*[a.shape[1] for a in t]),(ctypes.c_int*len(t))(*[a.shape[0] for a in t]),W,H,ctypes.c_float(f),px.ctypes.data_as(VP),dp.ctypes.data_as(VP))
    def _blend(s,G,cam,fw,rt,up,f,W,H,px,dp,amb):
        """see-through quads: both sides, far ones first. (Q,N,U,T,glow,alpha)"""
        G=[g for g in G if len(g[0])]
        if not G: return
        Q=np.concatenate([g[0] for g in G]).astype(F32); N=np.concatenate([g[1] for g in G]).astype(F32); U=np.concatenate([g[2] for g in G]).astype(F32); T=np.concatenate([g[3] for g in G]).astype(np.int32); gl=np.concatenate([np.full(len(g[0]),min(1,g[4]),F32) for g in G]); al=np.concatenate([np.full(len(g[0]),g[5],F32) for g in G])
        q=Q-np.asarray(cam,F32); c=q.mean(1); k=np.argsort(-np.einsum('ni,ni->n',c,c)); q,N,c,gl,al,U,T=q[k],N[k],c[k],gl[k],al[k],U[k],T[k]; N=np.where((np.einsum('ni,ni->n',N,c)>0)[:,None],-N,N); M=np.stack([rt,up,fw],1).astype(F32); v=np.ascontiguousarray(q@M)
        sh=(.86+.14*np.maximum(0,N@LDIR.astype(F32))+.08*np.maximum(0,N[:,1]))[:,None]*amb[None]; sh=sh*(1-gl[:,None])+gl[:,None]; sh=np.ascontiguousarray(np.concatenate([sh,al[:,None]],1).astype(F32)); U=np.ascontiguousarray(U); T=np.ascontiguousarray(T); t=s.tex.t
        _l.quadsb(len(v),v.ctypes.data_as(VP),U.ctypes.data_as(VP),sh.ctypes.data_as(VP),T.ctypes.data_as(VP),(VP*len(t))(*[a.ctypes.data for a in t]),(ctypes.c_int*len(t))(*[a.shape[1] for a in t]),(ctypes.c_int*len(t))(*[a.shape[0] for a in t]),W,H,ctypes.c_float(f),px.ctypes.data_as(VP),dp.ctypes.data_as(VP))
def aim(cam,look): d=np.array(look,float)-np.array(cam,float); return math.degrees(math.atan2(d[0],-d[2])),-math.degrees(math.atan2(d[1],math.hypot(d[0],d[2])))
def sheet(ims,cols,path,scale=1.):
    h,w=ims[0].shape[:2]; r=[np.hstack([ims[i] if i<len(ims) else np.zeros_like(ims[0]) for i in range(k,k+cols)]) for k in range(0,len(ims),cols)]; im=np.vstack(r)
    if scale!=1: im=cv2.resize(im,None,fx=scale,fy=scale,interpolation=cv2.INTER_AREA)
    Image.fromarray(im).save(path,quality=90)
