"""Narashi's effects. Sunset bands = her soap. Gold = fully fed. Pink hearts with a white shine going UP = healing, and nothing else. Hot coral shards going OUT and a red flinch = damage. Hard pixels only."""
from pose import *; import pose,filmcore as core
_src=open(core.os.path.join(core.HERE,'leekfx_ref.py'),encoding='utf-8').read(); exec(_src[_src.index('_B=np.array'):_src.index("# ---------------------------------------------------------------- ribbons")])
SUN=dict(A=AMB,C=COR,K=PNK,V=VIO,H=HIW,L=GLI,E=EDGE,W=(255,255,255),W2=(226,220,242),W3=(186,178,218),B=(170,236,250),RO=(255,186,222),LI=(204,184,255),G0=GOLD[0],G1=(196,128,30),G2=(232,168,48),G3=(248,204,84),G4=(255,232,140),G5=(255,253,232),R1=(255,96,132),R2=(206,38,86),R0=(255,190,204),D1=(255,74,40),D2=(176,26,34),ST1=(236,238,244),ST2=(196,200,214),ST3=(150,156,176),soil=(122,88,60),soil2=(98,70,48),gr=(98,142,72),gr2=(82,122,62),AQ=(120,206,236),AQ2=(70,150,206),dusty=(196,186,160))
PALC.update(SUN); core.PALK[:]=list(PALC); core.PALT=np.zeros((1,len(PALC),4),np.uint8); core.PALT[0]=[(*PALC[k],255) for k in PALC]; PI.clear(); PI.update({k:i for i,k in enumerate(PALC)})
def _ti(s): s.t=[core.PALT]; s.k={id(core.PALT):0}
Tex.__init__=_ti
PALS=dict(n=dict(b=(AMB,COR,PNK,VIO),hi=HIW,gl=GLI),s=dict(b=((255,186,64),(250,128,48),(236,78,70),(214,70,118)),hi=(255,244,205),gl=GLI,gt=(255,222,96),rate=.07),g=dict(b=((255,232,140),(248,204,84),(232,168,48),(196,128,30)),hi=(255,253,232),gl=(255,255,255),gt=(255,251,214),rate=.09),w=dict(b=((255,255,255),(240,236,250),(226,220,242),(208,200,232)),hi=(255,255,255),gl=(214,236,255)))
CHUNK=dict(n=('H','A','C','K','V','K'),s=('H','A','C','D1','K','L'),g=('G5','G4','G3','G2','G1','G3'),w=('W','W2','W','W3','B','RO'))
nrm=lambda v:np.asarray(v,float)/np.linalg.norm(v)
def ballvox(d): c=d/2; return {(x-d//2,y-d//2,z-d//2) for x in range(d) for y in range(d) for z in range(d) if (x+.5-c)**2+(y+.5-c)**2+(z+.5-c)**2<=c*c}
def balltex(V,d,pal,fr,alpha=92,window=None):
    """colour of every visible pixel of the ball: the bands of make_bubble3d.py, a rounder shine"""
    sp=PALS[pal]; X=[]
    for v in V:
        for f,n in FACES:
            if (v[0]+n[0],v[1]+n[1],v[2]+n[2]) not in V: p=np.array(v)+.5+np.array(n)*.5; X.append((v,f,nrm(p),int(d/2-p[1]+.5)))
    N=np.array([x[2] for x in X]); o={}; bh=max(1,d//6); r=np.random.default_rng(1000*d+17*fr+ord(pal)); shine=set(); gl=set()
    for s_ in((.45,.62,-.64),(-.45,.62,.64)):
        k=np.argsort(-N@nrm(s_)); shine|={int(i) for i in k[:{4:1,6:2}.get(d,d//2)]}
        if d>=10: e=nrm(np.array(s_)+[.30*np.sign(s_[0])*-1,.10,.16]); k=np.argsort(-N@e); shine|={int(i) for i in k[:2]}
    for s_ in((-.55,-.45,-.7),(.55,-.45,.7)): k=np.argsort(-N@nrm(s_)); gl|={int(i) for i in k[:1 if d<8 else 2]}
    for i,(v,f,n,row) in enumerate(X):
        if window is not None and abs(n@np.array([0,0,1.]))>window: continue
        b=((row+bh*fr)//bh)%4; c=(*sp['b'][b],alpha)
        if i in shine: c=(*sp['hi'],255)
        elif i in gl: c=(*sp['gl'],255)
        elif 'gt' in sp and r.random()<sp['rate']: c=(*sp['gt'],255)
        o[(v,f)]=c
    return o
class _no(dict):
    def __contains__(s,k): return False
@functools.lru_cache(None)
def ball(d=6,pal='n',fr=0,alpha=92,win=0):
    m=Model(f'ball{d}{pal}',64 if d<10 else 128 if d<20 else 256); m.at.seen=_no(); m.bone('ball',None,(0,0,0)); V=ballvox(d); C_=balltex(V,d,pal,fr%4,alpha,win or None); m.sheets('ball',{v:1 for v in V},(0,0,0),1/d,lambda v,f:C_.get((v,f)),two=True); return m.ready()
def seethru(s,m,R,p,al=1.,glow=.55,fp=False):
    Q=(m.Q@np.asarray(R,F32).T)+np.asarray(p,F32); N=m.N@np.asarray(R,F32).T; N=N/np.linalg.norm(N,axis=1)[:,None]; (s.fpal if fp else s.al).append((Q,N,m.U,np.full(len(Q),s.tex.add(m.tex[0]),np.int32),glow,al)); s.cost=getattr(s,'cost',0)+2*len(Q)
def bub(s,p,diam,pal='n',t=0.,sq=(1,1,1),R=None,al=1.,d=6,fp=False,win=0,glow=.55,near=0.):
    """a bubble: diam in units, sq = squash"""
    p=np.asarray(p,float)
    if diam<.3 or (near and np.linalg.norm(p-s.eye)<near): return
    seethru(s,ball(d,pal,int(t/4)%4,76,win),(np.eye(3) if R is None else R)@np.diag(np.asarray(sq,float))*diam,p,al,glow,fp)
@functools.lru_cache(None)
def shell(d=6,pal='n',level=0):
    """the same film as 14 solid pieces that can fly apart. level 0..2: more and more pixels gone"""
    m=Model(f'shell{d}{pal}{level}',128); m.at.seen=_no(); V=ballvox(d); C_=balltex(V,d,pal,0,255); dirs=[nrm(v) for v in((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1),*[(a,b,c) for a in(1,-1) for b in(1,-1) for c in(1,-1)])]; A=np.array(dirs); r=np.random.default_rng(d+level); own={}
    for v,f in C_: 
        n=nrm(np.array(v)+.5); own.setdefault(int(np.argmax(A@n)),{})[v]=1
    keep={k:r.random()>(0,.34,.68)[level] for k in C_}
    if d<10: keep={k:(r.random()>(0,.25,.55)[level]) for k in C_}
    for i,q in own.items():
        b=m.bone(f'p{i}',None,A[i]*.5); full=V
        m2={v:1 for v in q}; AX=FACES
        # only outer faces: neighbours inside the ball count as solid
        def col(v,f): return C_[(v,f)] if (v,f) in C_ and keep[(v,f)] else None
        n0=len(m.boxes); m.sheets(b,m2,(0,0,0),1/d,col)
        m.boxes[n0:]=[x for x in m.boxes[n0:] if m_any(m,x)]
    return m.ready()
def m_any(m,x):
    u=list(x['faces'].values())[0]
    for v,p in m.at.items:
        if v==u: return bool((p[...,3]>0).any())
    return True
def popball(s,p,diam,pal='n',t=0.,d=6,seed=0,sp=1.,life=10.,g=.22,push=(0,0,0),fp=False,swell=1.2,floor=True):
    """the pop: it swells, flashes, and breaks along its own pixels. The pieces fly, fall and crumble in three hard steps"""
    if t<0 or t>life+swell: return
    p=np.asarray(p,float)
    if t<swell: bub(s,p,diam*(1+.38*t/swell),pal,t,d=d,al=1.6,fp=fp,glow=.8); return
    u=t-swell; q=u/life; lv=0 if q<.38 else 1 if q<.7 else 2; m=shell(d,pal,lv); r=rnd(seed,d,7); k=.80; dr=(1-k**u)/(1-k); L={}
    for i,b in enumerate(m.bn):
        n=nrm(m.bones[b][1]); v=n*r.uniform(.7,1.25)*sp*diam*.19+np.asarray(push,float); o=v*dr/diam; o=o-np.array([0,.5*g*u*u/diam,0]); 
        if floor: o[1]=max(o[1],(.6-p[1])/diam-m.bones[b][1][1])
        L[b]=(Ry(u*r.uniform(-26,26))@Rx(u*r.uniform(-26,26))@Rz(u*r.uniform(-16,16))*(1-.45*q),o)
    g_=m.geo(m.world(L,(np.eye(3)*diam*1.05,p)),s.tex,2.); (s.fp if fp else s.g).append(g_); s.cost=getattr(s,'cost',0)+(2*len(g_[0]))
def crumbs(s,t,p,n,speed,life,pal='n',size=1.5,g=.16,up=1.,spread=0.,seed=0,flat=1.,floor=True): 
    if 0<=t<life*1.3: chunks(s,t,p,n,speed,life,CHUNK[pal] if isinstance(pal,str) else pal,size,g,up,spread,seed,floor,.9,flat)
@functools.lru_cache(None)
def lump(k=0):
    """one lump of foam"""
    d=4; m=Model(f'lump{k}',64); m.bone('f',None,(0,0,0)); V=ballvox(d); r=np.random.default_rng(k)
    m.sheets('f',{v:1 for v in V},(0,0,0),1/d,lambda v,f:SUN['W'] if f=='up' or (v[1]>0 and r.random()<.7) else SUN['B'] if r.random()<.04 else SUN['RO'] if r.random()<.05 else SUN['W3'] if f=='down' or v[1]<-1 else SUN['W2']); return m.ready()
def inst(s,m,ps,glow=0.,fp=False):
    """many copies: (pos, R, size)"""
    ps=[q for q in ps if q[2]>.03]
    if not ps: return
    T_=s.tex.add(m.tex[0]); R=np.array([np.asarray(q[1])*q[2] for q in ps],F32); X=np.array([q[0] for q in ps],F32); n=len(ps); k=len(m.Q); Q=(np.einsum('nij,qkj->nqki',R,m.Q)+X[:,None,None]).reshape(-1,4,3); z=np.array([q[2] for q in ps],F32)[:,None,None]; N=np.einsum('nij,qj->nqi',R/z,m.N).reshape(-1,3); (s.fp if fp else s.g).append((Q,N,np.tile(m.U,(n,1,1)),np.full(n*k,T_,np.int32),glow))
def foam(s,L,fp=False):
    """lumps of foam: (pos,size)"""
    g={}
    for i,(p,z) in enumerate(L): g.setdefault(i%3,[]).append((np.asarray(p,float),Ry(i*77),z))
    for k,v in g.items(): inst(s,lump(k),v,.35,fp)
SOAPA=[140]
@functools.lru_cache(None)
def soaplump(k=0,a=118):
    """exactly the first lump of foam (same blocks, same colours), only see-through (Kyle 2026-12-24)"""
    d=4; m=Model(f'soaplump{k}_{a}',64); m.at.seen=_no(); m.bone('f',None,(0,0,0)); V=ballvox(d); r=np.random.default_rng(k)
    m.sheets('f',{v:1 for v in V},(0,0,0),1/d,lambda v,f:(*(SUN['W'] if f=='up' or (v[1]>0 and r.random()<.7) else SUN['B'] if r.random()<.04 else SUN['RO'] if r.random()<.05 else SUN['W3'] if f=='down' or v[1]<-1 else SUN['W2']),a)); return m.ready()
@functools.lru_cache(None)
def soapbelt(a=140):
    """soap level 2: the same foam, grown together into one thick wobbly ring round the waist, with one drip down a thigh (Kyle 2026-12-25: level 1 and 2 must look different)"""
    u=1.5; m=Model(f'soapbelt_{a}',128); m.at.seen=_no(); m.bone('f',None,(0,0,0)); r=np.random.default_rng(6); G_={}
    H=[(i*math.pi/4+.2,(5.6,7.4,6.0,6.6,5.4,7.2,6.2,6.8)[i],(.2,1.5,-.8,.9,-.4,1.2,-1.,.4)[i]) for i in range(8)]; B=[(math.cos(q)*6.4,y,math.sin(q)*4.7,d/2) for q,d,y in H]+[(3.6,-4.4,-3.0,2.5)]
    for x in range(-8,8):
        for y in range(-6,5):
            for z in range(-7,7):
                p=np.array([x+.5,y+.5,z+.5])*u
                if any((p[0]-bx)**2+(p[1]-by)**2+(p[2]-bz)**2<R*R*1.12 for bx,by,bz,R in B): G_[(x,y,z)]=1
    m.sheets('f',G_,(0,0,0),u,lambda v,f:(*(SUN['W'] if f=='up' or (v[1]>=0 and r.random()<.7) else SUN['B'] if r.random()<.05 else SUN['RO'] if r.random()<.07 else SUN['W3'] if f=='down' or v[1]<-1 else SUN['W2']),a)); return m.ready()
def softput(s,m,R,p,z,al=1.,glow=.95):
    R=np.asarray(R,F32); Q=(m.Q@R.T)*z+np.asarray(p,F32); N=m.N@R.T; v=((s.eye-Q.mean(1))*N).sum(1)>0; s.flat=getattr(s,'flat',0)+int((~v).sum()); s.al.append((Q[v],N[v],m.U[v],np.full(int(v.sum()),s.tex.add(m.tex[0]),np.int32),glow,al,'one'))
def softfoam(s,L,a=None,al=1.,glow=.95):
    """see-through foam: (pos,size). Only the sides that face the viewer"""
    for i,(p,z) in enumerate(L):
        if z>.03: softput(s,soaplump(i%3,a or SOAPA[0]),Ry(i*77),p,z,al,glow)
@functools.lru_cache(None)
def sign(kind):
    m=Model(kind,64); m.bone('h',None,(0,0,0)); G_={}; H=SUN
    if kind=='heart':
        for j,row in enumerate(('.oo.oo.','owrrrro','owrrrrdo'[:7],'orrrrdo','.orrdo.','..odo..','...o...')):
            for i,c in enumerate(row):
                if c!='.':
                    for z in(0,1): G_[(3-i,3-j,z-1)]=dict(o=H['R2'],w=H['W'],r=H['R1'],d=(232,60,104))[c]
        m.sheets('h',G_,(-.5,-.5,0),1.)
    if kind=='plus':
        for i in range(-2,3):
            for j in range(-2,3):
                if abs(i)<1 or abs(j)<1: G_[(i,j,0)]=H['G5'] if i==0 and j==0 else H['G4'] if j>=0 else H['G3']
        m.sheets('h',G_,(-.5,-.5,-.5),1.)
    if kind in('star','gstar','wstar'):                                                                    # a hit: a white and coral spark with four hard points, one flat picture
        for i in range(-6,7):
            for j in range(-6,7):
                a,b=abs(i),abs(j); k=min(a,b)*2.4+max(a,b)
                if k<=6.2: G_[(i,j,0)]=H['W'] if k<2.6 else (H['L'] if k<4.2 else H['D1']) if kind=='star' else (H['W'] if k<3.6 else H['B']) if kind=='wstar' else (H['G5'] if k<4.2 else H['G3'])
        m.sheets('h',{k:v for k,v in G_.items()},(-.5,-.5,0),1.); m.boxes=[b for b in m.boxes if 'north' in b['faces']]
    return m.ready()
def face(s,p): c=getattr(s,'eye',np.array([0,30,-100.])); d=np.asarray(p,float)-c; return Ry(math.degrees(math.atan2(-d[0],-d[2]))+180)
def faceall(s,p): c=s.eye; d=nrm(np.asarray(c,float)-np.asarray(p,float)); y=math.degrees(math.atan2(-d[0],-d[2])); x=math.degrees(math.asin(d[1])); return Ry(y)@Rx(x)
def signs(s,L,fp=False):
    g={}
    for k,p,R,z in L: g.setdefault(k,[]).append((np.asarray(p,float),R,z))
    for k,v in g.items(): inst(s,sign(k),v,.9,fp)
def heal(s,p,t,h=34.,seed=0,big=1.):
    """healing: the drop opens on the head like a little crown, one heart rises, two follow, a gold ring at the feet"""
    if not 0<=t<24: return
    p=np.asarray(p,float); o=1-(1-C1(t/5))**3; pop=o*(1+.35*math.sin(math.pi*C1(t/6)))*C1((24-t)/5); q=p+[0,h+5+7*S1(t/16),0]; F_=face(s,q); L=[('heart',q,F_@Rz(6*math.sin(t*.45)),1.3*big*pop)]; r=rnd(seed,3)
    for i in range(3):
        a=i*2.1+r.uniform(0,2)+t*.10; u=C1((t-i*1.6)/17)
        if 0<u<1: e=p+[math.sin(a)*8,5+27*u,-math.cos(a)*8]; L.append(('plus' if i==1 else 'heart',e,face(s,e),(.9 if i==1 else .62)*big*math.sin(math.pi*u)**.6))
    signs(s,L); s.ring(p[0],p[2],5+8*o,2.6,('G4','G3'),keep=C1((18-t)/11),wob=.6); s.flat=getattr(s,'flat',0)+1
def hit(s,p,t,z=1.,seed=0):
    """damage: a hard spark and coral shards thrown outward"""
    if 0<=t<3.4: signs(s,[('star',p,faceall(s,p)@Rz(seed*37%90),(1.25,1.0,.65,.4)[int(t)]*z)])
    if 0<=t<9: crumbs(s,t,p,6,2.6*z,8,('W','D1','D1','D2','A'),1.5*z,.18,.7,1.,seed)
@functools.lru_cache(None)
def soaptex(kind='n',seed=0,w=96,h=10,keep=100):
    """a stretched soap film: bands along its length, white leading edge, ragged end"""
    r=np.random.default_rng(seed); t=np.zeros((h,w,4),np.uint8); n=np.kron(r.uniform(0,1,(h,w//4+1)),np.ones((1,4)))[:,:w]; B_=PALS[kind]['b']
    for j in range(h):
        c=PALS[kind]['hi'] if j==0 else B_[min(3,(j-1)*4//(h-1))]; en=(1.,.95,.86,.97,.78,.9,.66,.82,.55,.7)[j%10]
        for i in range(w):
            u=i/w
            if u>en or (u>.5 and n[j,i]<(u-.5)*1.4) or n[j,i]>keep/100+.001 or (j%5==3 and u>.1): continue
            t[j,i]=(*c,255)
    return t
def rib(s,A,B,tex,u0=0.,u1=1.,glow=2.):
    n=len(A)-1; h,w=tex.shape[:2]; u=np.linspace(u0,u1,n+1)*w; Q=np.stack([A[:-1],A[1:],B[:-1],B[1:]],1); Z=0*u[:-1]; UV=np.stack([np.stack([u[:-1],Z],1),np.stack([u[1:],Z],1),np.stack([u[:-1],Z+h],1),np.stack([u[1:],Z+h],1)],1); N=np.cross(Q[:,1]-Q[:,0],Q[:,2]-Q[:,0]); N/=np.linalg.norm(N,axis=1)[:,None]+1e-6; s.add((Q.astype(F32),N.astype(F32),UV.astype(F32),np.full(n,s.tex.add(tex),np.int32),glow))
def streak(s,X,up,w,kind='n',seed=0,keep=100): X=np.asarray(X,float); up=np.asarray(up,float); w=np.asarray(w,float)[:,None] if np.ndim(w) else w; rib(s,X+up*w/2,X-up*w/2,soaptex(kind,seed,keep=int(keep)))
@functools.lru_cache(None)
def bandtex(kind,keep,w=48,h=8,seed=2):
    """one tile of a running ring of soap film, drips on its lower edge"""
    r=np.random.default_rng(seed); t=np.zeros((h,w,4),np.uint8); n=np.kron(r.uniform(0,1,(h//2,w//3)),np.ones((2,3))); B_=PALS[kind]['b']; dr=[(i*7)%5 for i in range(w//3)]
    for j in range(h):
        for i in range(w):
            if n[j,i]>keep/100 or j>=h-dr[i//3]*.8: continue
            t[j,i]=(*(PALS[kind]['hi'] if j==0 else B_[min(3,(j-1)*4//(h-1))]),255)
    return t
def band(s,c,R,h,kind='n',keep=100,n=16,lean=.3,ang=0.,tilt=None):
    """a hoop of soap film round c"""
    if R<1 or h<.4: return
    a=(np.arange(n+1)*360/n+ang)*D; d=np.stack([np.sin(a),0*a,-np.cos(a)],1); A=d*(R+h*lean)+[0,h/2,0]; B=d*R-[0,h/2,0]; 
    if tilt is not None: A=A@tilt.T; B=B@tilt.T
    T_=bandtex(kind,int(keep)); H,W_=T_.shape[:2]; Q=np.stack([A[:-1],A[1:],B[:-1],B[1:]],1)+np.asarray(c,float); s.add((Q.astype(F32),d[:-1].astype(F32),np.repeat(np.array([[(0,0),(W_,0),(0,H),(W_,H)]],F32),n,0),np.full(n,s.tex.add(T_),np.int32),2.))
def sparks(s,p,t,n,r,seed=0,z=1.1,cols=('G4','G5','G3')):
    """gold glitter: small hard squares that blink, never fade"""
    q=rnd(seed,n,5); a=q.uniform(0,6.28,n); e=q.uniform(-1,1,n); ph=q.uniform(0,9,n); on=((t+ph)%9)<4.5; P_=np.asarray(p,float)+np.stack([np.cos(a)*np.sqrt(1-e*e),e,np.sin(a)*np.sqrt(1-e*e)],1)*r; cubes(s,P_[on],z*(.7+.6*((ph[on]*7)%1)),[cols[i%len(cols)] for i in range(int(on.sum()))],Ry(45)@Rx(45),1.)
def drops(s,p,d,t,seed=0,n=4,fp=False):
    """water flung off the staff with every shot"""
    if not 0<=t<8: return
    r=rnd(seed,n,2); d=nrm(d); v=d*2.4+np.stack([r.uniform(-1.1,1.1,n),r.uniform(-.2,1.3,n),r.uniform(-1.1,1.1,n)],1); P_=np.asarray(p,float)+v*((1-.86**t)/.14)-np.array([0,.14*t*t,0]); 
    if not fp: P_[:,1]=np.maximum(P_[:,1],.5)
    z=(1.15 if not fp else .45)*(1-t/8)**.5; c=['AQ','W','AQ','B','AQ2'][:n]
    if fp: tmp=s.g; s.g=[]; cubes(s,P_,z,(c*3)[:n],None,.9); s.fp+=s.g; s.g=tmp
    else: cubes(s,P_,z,(c*3)[:n],None,.9)
def puffring(s,p,t,R,n=9,z=3.2,life=11,seed=0,y=1.5):
    """a ring of foam rolling out along the ground"""
    if not 0<=t<life: return
    u=t/life; r=R*(1-(1-u)**2.2); foam(s,[(np.asarray(p,float)+[math.sin(i*6.283/n+seed)*r,y+1.5*math.sin(math.pi*u),-math.cos(i*6.283/n+seed)*r],z*(.75+.5*((i*7)%5)/5)*(1-u**2.2)) for i in range(n)])
def cost(s): return int(sum(len(g[0]) for g in s.g if len(g)<6)-getattr(s,'body',0)+sum(len(g[0]) for g in s.fp)+sum(len(g[0])*(1 if len(g)>6 else 2) for g in s.al)+2*sum(len(g[0]) for g in s.fpal)+getattr(s,'flat',0))
