"""Effects. Hard pixels only: 3D cubes, 3D notes, ribbons with cut-out textures, marks on the ground's own pixel grid."""
from pose import *; import functools
_B=np.array([corners(f,(-.5,-.5,-.5),(.5,.5,.5)) for f,_ in FACES],F32); _BN=np.array([n for _,n in FACES],F32)
def cubes(s,P,size,col,R=None,glow=1.,stretch=None):
    """P (n,3); size scalar/array; col palette key or list of keys"""
    P=np.asarray(P,F32).reshape(-1,3); n=len(P)
    if not n: return
    z=np.broadcast_to(np.asarray(size,F32),(n,)); k=z>.02; P=P[k]; z=z[k]; c=np.array([PI[col]]*n if isinstance(col,str) else [PI[q] for q in col])[k]; n=len(P)
    if not n: return
    B=np.repeat(_B[None],n,0)*(z[:,None,None,None] if stretch is None else (z[:,None]*np.asarray(stretch,F32)[k] if np.ndim(stretch)==2 else z[:,None]*np.asarray(stretch,F32)[None])[:,None,None,:]); N=np.repeat(_BN[None],n,0)
    if R is not None: R=np.asarray(R,F32); R=np.repeat(R[None],n,0) if R.ndim==2 else R[k]; B=np.einsum('nij,nfkj->nfki',R,B); N=np.einsum('nij,nfj->nfi',R,N)
    Q=(B+P[:,None,None]).reshape(-1,4,3); U=np.repeat(c,6)[:,None,None]*np.array([1.,0])+np.array([.5,.5]); s.add((Q,N.reshape(-1,3),np.broadcast_to(U,(n*6,4,2)).astype(F32),np.zeros(n*6,np.int32),glow))
def rnd(*k): return np.random.default_rng(abs(hash(tuple(int(q*97) if not isinstance(q,str) else sum(map(ord,q)) for q in k)))%(2**32))
def spin(n,r,t,sp=14.):
    a=r.uniform(0,360,n)+t*r.uniform(-sp,sp,n); b=r.uniform(0,360,n)+t*r.uniform(-sp,sp,n); return np.stack([Ry(x)@Rx(y) for x,y in zip(a,b)]) if n else np.zeros((0,3,3))
def chunks(s,t,p,n,speed,life,cols=('w','h','t','t','d','p'),size=1.5,g=.16,up=1.,spread=0.,seed=0,floor=True,glow=1.,flat=1.):
    """a burst at age t (ticks): thrown, falls, bounces once, crumbles away"""
    if not 0<=t<life*1.3: return
    r=rnd(seed,n,speed); a=r.uniform(0,2*np.pi,n); e=r.uniform(.05,1.,n)*up; v=np.stack([np.cos(a)*flat,e,np.sin(a)*flat],1); v/=np.linalg.norm(v,axis=1)[:,None]; v*=(speed*r.uniform(.45,1.1,n))[:,None]; L=life*r.uniform(.6,1.25,n); k=.9; dr=(1-k**t)/(1-k)
    P=np.asarray(p,float)+v*[dr,dr,dr]+np.stack([r.uniform(-1,1,n)*spread,r.uniform(0,.4,n)*spread,r.uniform(-1,1,n)*spread],1); P[:,1]-=.5*g*t*t
    if floor: y=P[:,1]; P[:,1]=np.where(y<.6,.6+np.abs(y-.6)*.18*np.exp(-np.abs(y)/14),y)
    z=size*r.uniform(.6,1.4,n)*np.ceil(C1((1-t/L)*1.8)*4)/4; cubes(s,P,z,[cols[i] for i in r.integers(0,len(cols),n)],spin(n,r,t if t<life*.7 else life*.7,18),glow)
def dirt(s,t,p,n,speed,life=16,size=2.2,seed=0,up=1.6,spread=4.,flat=1.): chunks(s,t,p,n,speed,life,('dirt','dirt2','grass','grass','dirt','stone'),size,.30,up,spread,seed,True,0.,flat)
def bolt(s,a,b,seed=0,w=1.,fork=True,pink=True,jag=.16):
    """electric bolt: boxes along a jagged line, white core, teal shell, pink on the forks"""
    a=np.asarray(a,float); b=np.asarray(b,float); L=np.linalg.norm(b-a)
    if L<1: return
    r=rnd(seed,L); m=max(2,int(L/5)); u=np.linspace(0,1,m+1); d=(b-a)/L; e=np.cross(d,[.3,1,.2]); e/=np.linalg.norm(e); f=np.cross(d,e); o=r.uniform(-1,1,(m+1,2))*L*jag*min(1,30/L); o[0]=o[-1]=0; P=a+(b-a)*u[:,None]+e*o[:,:1]+f*o[:,1:]; seg(s,P[:-1],P[1:],w*.55,'w'); seg(s,P[:-1],P[1:],w*1.15,['h' if i%3 else 't' for i in range(m)],back=.45)
    if fork and m>3:
        i=int(r.integers(1,m-1)); q=P[i]+(d*.5+e*r.uniform(-1,1)+f*r.uniform(-1,1))*L*.24; mid=(P[i]+q)/2+e*r.uniform(-2,2); X=np.array([P[i],mid,q]); seg(s,X[:-1],X[1:],w*.7,['t','p' if pink else 'd'])
def seg(s,A,B,w,col,glow=1.,back=0.):
    A=np.asarray(A,float); B=np.asarray(B,float); d=B-A; L=np.linalg.norm(d,axis=1); k=L>1e-3; A,B,d,L=A[k],B[k],d[k],L[k]; n=len(A)
    if not n: return
    col=[col]*n if isinstance(col,str) else [c for c,q in zip(col,k) if q]; z=d/L[:,None]; h=np.where(np.abs(z[:,1:2])<.9,np.array([[0,1.,0]]),np.array([[1.,0,0]])); x=np.cross(h,z); x/=np.linalg.norm(x,axis=1)[:,None]; R=np.stack([x,np.cross(z,x),z],-1); w=np.broadcast_to(np.asarray(w,float),(n,)); cubes(s,(A+B)/2,np.ones(n),col,R,glow,np.stack([w,w,L*(1-back*.4)+w*.6],1))
# ---------------------------------------------------------------- ribbons
def rib(s,A,B,tex,u0=0.,u1=1.,glow=2.,U=None):
    """strip between the lines A and B (n,3); tex (h,w,4) runs along with u"""
    n=len(A)-1
    if n<1: return
    h,w=tex.shape[:2]; u=(np.linspace(u0,u1,n+1) if U is None else np.asarray(U))*w; Q=np.stack([A[:-1],A[1:],B[:-1],B[1:]],1); UV=np.stack([np.stack([u[:-1],0*u[:-1]],1),np.stack([u[1:],0*u[1:]],1),np.stack([u[:-1],0*u[:-1]+h],1),np.stack([u[1:],0*u[1:]+h],1)],1); N=np.cross(Q[:,1]-Q[:,0],Q[:,2]-Q[:,0]); N/=np.linalg.norm(N,axis=1)[:,None]+1e-6; s.add((Q.astype(F32),N.astype(F32),UV.astype(F32),np.full(n,s.tex.add(tex),np.int32),glow))
@functools.lru_cache(None)
def slash_tex(seed=0,pink=True,w=72,h=20):
    """swing trail: white-hot edge at the leaves, turquoise body, and in the tail only the five lines of a stave are left"""
    r=np.random.default_rng(seed); U,V=np.meshgrid(np.arange(w)/w,np.arange(h)/h); n=cv2.resize(r.uniform(0,1,(h//2,w//3)),(w,h),interpolation=cv2.INTER_NEAREST); i=np.full((h,w),-1); e=V+.10*(n-.5)
    i=np.where(e<.95-U*.2,3,i); i=np.where(e<.70-U*.35,2,i); i=np.where(e<.42-U*.3,1,i); i=np.where(e<.20-U*.16,0,i); body=n>U*1.75-.25; ln=(np.arange(h)%4==1)[:,None]&(U>.25)&(n>U*1.15-.45); c=np.array([WHITE,HI,TEAL,DK,PINK,NAVY]); i=np.where(body,i,-1); i=np.where(ln&(i<0),np.where(n>.78,4 if pink else 1,1),i); return np.dstack([c[np.clip(i,0,5)],np.where(i>=0,255,0)]).astype(np.uint8)
@functools.lru_cache(None)
def stave_tex(w=384,keep=100,col=0):
    """five lines, in two teals, with bar lines; keep = percent still there"""
    h=17; t=np.zeros((h,w,4),np.uint8); r=np.random.default_rng(5); n=cv2.resize(r.uniform(0,1,(h,w//2)),(w,h),interpolation=cv2.INTER_NEAREST)
    for j in range(0,17,4): t[j]=(*(HI if (j//4)%2==0 else TEAL),255); t[j,::23]=(*WHITE,255); t[j,1::23]=(*WHITE,255)
    t[:,::64]=(*TEAL,255); t[n>keep/100]=0; return t
def trail(s,F,t,age,a,b,seed=0,pink=True,n=None,fr=None,raw=False):
    """ribbon through where the leek has been: from a to b units along it, over the last `age` ticks"""
    if not raw: a,b=a*LS*.9,b*LS*1.12
    m=n or max(4,int(age*3)); ts=t-np.linspace(0,age,m+1); X=[]
    for q in ts: R,p=(fr or (lambda z:at(F,z)[0]['leek']))(max(q,0)); X.append((p+R@np.array([0,b,0.]),p+R@np.array([0,a,0.])))
    A=np.array([x[0] for x in X]); B=np.array([x[1] for x in X]); rib(s,A,B,slash_tex(seed,pink))
def stave(s,P,up,w,keep=100,u=(0,1),glow=2.): P=np.asarray(P,float); up=np.asarray(up,float); rib(s,P+up*w/2,P-up*w/2,stave_tex(384,int(keep)),*u,glow)
# ---------------------------------------------------------------- notes, aura, music
def notes_(s,L,glow=1.):
    """L: (kind '8t','2p','4w'..., pos, R or yaw, size)"""
    N=get('notes'); G={}
    for k,p,R,z in L:
        if z>.02: G.setdefault(k,[]).append((np.asarray(p,float),Ry(R) if np.ndim(R)==0 else R,z))
    for k,v in G.items(): s.add(inst(N[k],v,s.tex,glow))
def aura(s,base,t,scale=1.,h=8.,n=1.,seed=0,fp=False):
    """his approved Aura Mode rings: notes and teal / pink cubes on two flat rings, feet to waist"""
    R,p=base; L=[]; P=[];C=[];Z=[]
    for ring,(tilt,sp,rad,m) in enumerate(((6,5.,15.5,7),(-8,-7.,12.5,6))):
        M=R@Rz(tilt if ring else 0)@Rx(tilt)
        for i in range(m):
            if i>=m*n: continue
            a=t*sp+i*360/m; q=M@(Ry(a)@np.array([rad*scale,0,0]))+p+[0,h+(1.5*math.sin(t*.17+i*2) if ring else -1.5+math.sin(t*.13+i))*min(scale,1.5),0]
            if i%2==0: L.append((('8t','8p','2t','8w')[(i//2+ring)%4],q,Ry(-t*3+i*50),.42*min(1.7,scale**.5)))
            else: P.append(q); C.append('p' if (i+ring)%4==1 else 'h' if i%3 else 't'); Z.append(1.5*scale**.3)
        for j in range(int(26*n)):                                             # the ring itself, broken pixels
            if (j*7+ring*3)%5<2: continue
            a=t*sp*1.2+j*360/26; P.append(M@(Ry(a)@np.array([(rad+1)*scale,0,0]))+p+[0,h,0]); C.append('t' if j%3 else 'd'); Z.append(.6)
    notes_(s,L); cubes(s,P,Z,C,Ry(t*7)@Rx(30))
def rising(s,p,t,rate=.75,r=9.,h=26.,seed=0,life=22,cols=('t','h','d','p','t')):
    """sparks that climb off him"""
    i0=int((t-life)*rate); P=[];Z=[];C=[]
    for i in range(max(0,i0),int(t*rate)+1):
        a=t-i/rate; q=rnd(seed,i,3); u=a/(life*q.uniform(.7,1.))
        if not 0<=u<1: continue
        an=q.uniform(0,6.28); d=r*q.uniform(.4,1.); P.append(np.asarray(p,float)+[math.cos(an+u)*d,1+h*u**1.2*q.uniform(.5,1),math.sin(an+u)*d]); Z.append(1.05*(1-u)**.5); C.append(cols[i%len(cols)])
    cubes(s,P,Z,C,Ry(t*8))
def crackle(s,G,t,n=2,a=0,b=30,seed=0,w=.45):
    """tiny bolts running over the Aura leek"""
    R,p=G; k=int(t/1.5)
    for i in range(n):
        r=rnd(seed,k,i,7); y=r.uniform(a,b); an=r.uniform(0,6.28); q=np.array([math.cos(an)*2.6,y,math.sin(an)*2.6]); bolt(s,p+R@q*LS,p+R@(q+[r.uniform(-3,3),r.uniform(5,9),r.uniform(-3,3)])*LS*1.15,seed+k*3+i,w*.7,False)
def eqbars(s,c,R,n,H,w=3.,cols=('d','t','h','w'),y0=0.,yaw=0.,cap='p'):
    """an equalizer standing on the ground in a ring: H (n,) heights in blocks of 2.4 units"""
    P=[];C=[]
    for i in range(n):
        a=yaw*D+2*np.pi*i/n; m=int(round(H[i]))
        for j in range(m): P.append((c[0]+math.sin(a)*R,y0+1.2+j*2.4,c[2]-math.cos(a)*R)); C.append(cap if j==m-1 and m>2 else cols[min(3,int(j*4/9))])
    if P: ar=np.array(P); Rr=np.array([Ry(-math.degrees(math.atan2(q[0]-c[0],-(q[2]-c[2])))) for q in ar]); cubes(s,ar,1.,C,Rr,1.,(w,1.9,1.4))
def dots(s,p,t,n,r0,r1,seed,cols=('h','t','w','p')):
    """pixels pulled in from r1 to r0: t 0..1"""
    r=rnd(seed,n); u=C1(t*1.5-r.uniform(0,.5,n)); a=r.uniform(0,6.28,n)+u*2; e=r.uniform(-.7,.9,n); d=r1+(r0-r1)*u**2; P=np.asarray(p,float)+np.stack([np.cos(a)*np.cos(e)*d,np.sin(e)*d,np.sin(a)*np.cos(e)*d],1); P[:,1]=np.maximum(P[:,1],.6); z=np.where((u>0)&(u<1),1.3,0); cubes(s,P,z,[cols[i%len(cols)] for i in range(n)],Ry(t*300))
# ---------------------------------------------------------------- the neighbours
def mob(s,kind,pos,yaw,t=0.,lean=0.,h=0.,nod=0.,legs=0.,side=0.,flash=False):
    m=get(kind); M=(Ry(-yaw)@Rx(-lean)@Rz(side),np.array([pos[0],h,pos[1]],float)); L={}
    if kind=='sheep': L={'s_head':(Rx(nod),np.zeros(3)),**{'s_leg%d'%i:(Rx(legs*(1 if i in(0,3) else -1)),np.zeros(3)) for i in range(4)}}
    g=m.geo(m.world(L,M),s.tex,0.)
    if flash: g=(g[0],g[1],np.zeros_like(g[2])+[PI['w']+.5,.5],np.zeros_like(g[3]),1.)
    s.add((*g,'mob')); s.shadow(g[0])
def world(s): 
    m=get('world'); g=m.geo(m.world({}),s.tex,0.); s.add((*g,'far'))
def runworld(s,z,L=900):
    """endless scenery for long runs, nothing on the track"""
    m=get('run'); k=int(round(z/L))
    for i in(k-1,k,k+1): g=m.geo(m.world({},(np.eye(3),np.array([0,0,i*L],float))),s.tex,0.); s.add((*g,'far'))
def flock(s,t,beat=True,scare=None,mobs=((-62,-74,'sheep',150),(70,-60,'sheep',215),(-84,40,'sheep',60))):
    """sheep nod along; scare = (tick, centre, strength): they jump and turn their heads"""
    for i,(x,z,k,y) in enumerate(mobs):
        nod=0.;h=0.;lean=0.;q=t
        if beat: nod=-14*max(0,math.sin(2*math.pi*(t/BEAT)-.5-i*.35))+4
        if scare and t>scare[0]:
            d=math.hypot(x-scare[1][0],z-scare[1][1]); u=t-scare[0]-d/60; 
            if 0<u<40: h=scare[2]*9*max(0,math.sin(min(1,u/7)*math.pi))+2*max(0,math.sin((u-7)/4*math.pi))*(7<u<11); nod=26*min(1,u/2)*math.exp(-max(0,u-14)/8); y=y+(math.degrees(math.atan2(scare[1][0]-x,-(scare[1][1]-z)))-y+180)%360*0
        mob(s,k,(x,z),y,t,lean,h,nod)
# ---------------------------------------------------------------- the big pieces of his transformation
class _M: pass
@functools.lru_cache(None)
def blade():
    """one plasma leaf of the Aura leek, straight, root at the origin"""
    m=get('aura'); k=m.B==m.bn.index('leaf2'); o=_M(); o.Q=m.Q[k]/F32(LS)-np.array([0,13.5*.75,0],F32); o.N=m.N[k]; o.U=m.U[k]; o.tex=m.tex; return o
def wings(s,body,t,opn,size=1.,keep=1.,beat=0.):
    """the Electric Angel's wings: ten plasma leek leaves. opn 0..1 fans them out, beat bends them down"""
    R,p=body; b=blade(); A=[]
    if size<=.02: return
    u=int(keep*10)/10
    for sd in(1,-1):
        o=C1(opn); aa=(12+34*o+24*beat)*D; root=np.array([sd*1.6,21.,2.8]); L1=25*size*(.35+.65*o); arm=np.array([sd*math.sin(aa)*L1,math.cos(aa)*L1,4.+3*(1-o)]); M=Rz(-sd*aa/D)@Rx(12); A.append((root,M,(1.0*size*u,.98*L1/16.5,1.3*size*u)))
        for i in range(7):                                             # feathers along the arm: long and level at the wrist, short and hanging near his back
            f=i/6; g_=C1(o*1.5-.5*(1-f)); r0=root+arm*(.16+.84*f); a=176-(112*f**.85)*(.45+.55*g_)+beat*(26-10*f)+3*math.sin(t*.33+i*.8); ln=(.62+1.15*math.sin(math.pi*(.12+.62*f)))*size*(.3+.7*o); M=Rz(-sd*a)@Rx(-10-5*math.sin(t*.29+i)+14*(1-o)); A.append((r0+[0,0,.25*i],M,(1.35*size*u,ln,1.35*size*u)))
    A=[(p+R@q,R@M@np.diag(z),1.) for q,M,z in A]
    T=s.tex.add(b.tex[0]); 
    for q,M,_ in A: Mn=np.linalg.inv(M).T; N=(b.N@Mn.T.astype(F32)); N/=np.linalg.norm(N,axis=1)[:,None]; s.add((((b.Q@M.T.astype(F32))+q.astype(F32)),N,b.U,np.full(len(b.Q),T,np.int32),.86))
def circle(s,p,t,r,k=1.,rot=1.,keep=1.,bright=1.):
    """a stave bent into a circle on the grass: five rings, bar lines, note heads. k = how much of it is drawn"""
    K,X,Z=s.area(p[0],p[2],r+4); 
    if X.size==0 or r<3: return
    R=np.hypot(X,Z); A=np.mod(np.arctan2(Z,X)/(2*np.pi)+t*.004*rot,1); n=N3[K]<keep; dr=A<k; g=r*.105
    for i in range(5): q=r-i*g; s.put(K,(np.abs(R-q)<(1.1 if r>40 else .8))&dr&n,('w' if bright>.8 and i==0 else 'h') if i%2==0 else 't')
    s.put(K,(np.abs(np.mod(A*8,1)-.5)<.5/np.maximum(R,1)*1.3)&(R<r)&(R>r-4*g)&dr&n,'h')
    for j in range(13):
        a=(j/13+.02-t*.004*rot)*2*np.pi; 
        if (j/13+.02)%1>k: continue
        q=r-((j*7)%9)*g/2; x,z=math.cos(a)*q,math.sin(a)*q; s.put(K,(((X-x)*math.cos(a)+(Z-z)*math.sin(a))**2/(1.0*g)**2*4+(-(X-x)*math.sin(a)+(Z-z)*math.cos(a))**2/(1.5*g)**2*4<1)&n,'p' if j%4==1 else 'w')
def beam(s,p,t,life=12,r=13.,n=5,H=520):
    """five lines of light, straight up: the stave leaves for the sky"""
    if not 0<=t<life: return
    top=H*(1-(1-C1(t/3.5))**3); bot=H*C1((t-3.5)/(life-3.5))**1.6; w=np.interp(t,[0,1.2,life],[4.2,2.6,.4])
    for i in range(n):
        a=i*2*np.pi/n+.3+t*.05; q=np.asarray(p,float)+[math.cos(a)*r,0,math.sin(a)*r]; seg(s,[q+[0,bot,0]],[q+[0,max(top,bot+1),0]],w,'w' if i%2==0 else 'h')
def turning(s,F,t,turned,flash=None,spinh=None):
    """the leek while its parts change one by one: `turned` = set of bones already plasma"""
    W,lv,q=at(F,t); a,b=get('leek'),get('aura'); G=W['leek']; all_=set(turned)
    WL=a.world(leek_local({k:v for k,v in lv.items() if k in a.bones}),G); g=a.geo(WL,s.tex,0.,skip=tuple(all_)); s.add(g); sh=[g[0]]
    if all_: WB=b.world(leek_local({k:v for k,v in lv.items() if k in b.bones},t*9),G); g=b.geo(WB,s.tex,.55,only=tuple(all_)); s.add(g); sh.append(g[0])
    return W,lv,q,sh

@functools.lru_cache(None)
def blk():
    m=Model('blk',64); m.bone('b',None,(0,0,0)); r=np.random.default_rng(2); m.box('b',(-8,-16,-8),(8,0,8),lambda f,i,j,w,h:tuple(int(v) for v in GTILE[j,i]) if f=='up' else tuple(int(v*(1+r.uniform(-.09,.09))) for v in ((102,140,78) if f!='down' and j<2+(i*5)%3 else (122,88,60)))); return m.ready()
def blockwave(s,c,H,rad):
    """whole grass blocks jump out of the ground. H(x,z,dist) -> height in units, looked up per block"""
    x0,z0=np.floor((c[0]-rad)/16)*16+8,np.floor((c[2]-rad)/16)*16+8; g=np.arange(0,2*rad+16,16); X,Z=np.meshgrid(x0+g,z0+g); X=X.ravel();Z=Z.ravel(); d=np.hypot(X-c[0],Z-c[2]); h=H(X,Z,d); k=h>.6; ps=[(np.array([x,y,z]),np.eye(3),1.) for x,y,z in zip(X[k],h[k],Z[k])]; g_=inst(blk(),ps,s.tex,0.)
    if g_: s.add(g_)
@functools.lru_cache(None)
def grump_():
    """a small bad-tempered block of night, made up for these films"""
    m=Model('grump',64); m.bone('g',None,(0,0,0)); r=np.random.default_rng(4); from art import jit
    def f_(f,i,j,w,h):
        if f=='north' and j in(4,5) and i in(2,3,8,9): return (255,120,70) if j==5 or i in(3,8) else (40,24,48)
        if f=='north' and j==8 and 3<=i<=8: return (240,236,220) if i%2 else (24,16,30)
        return jit((74,56,92) if (i*3+j*5)%7 else (56,42,72),r.uniform(-.08,.08))
    m.box('g',(-6,2,-6),(6,14,6),f_)
    for x in(-3.5,3.5): m.box('g',(x-1.8,0,-3),(x+1.8,2.2,3),lambda *a:(44,34,58)); m.box('g',(x-1,14,-1),(x+1,17,1),lambda *a:(44,34,58))
    return m.ready()
def grump(s,pos,yaw,h=0.,lean=0.,side=0.,sq=0.,flash=False):
    m=grump_(); R=Ry(-yaw)@Rx(-lean)@Rz(side); g=m.geo({'g':(R@np.diag([1+sq*.5,1-sq,1+sq*.5])*.82,np.array([pos[0],h,pos[1]],float))},s.tex,0.)
    if flash: g=(g[0],g[1],np.zeros_like(g[2])+[PI['w']+.5,.5],np.zeros_like(g[3]),1.)
    s.add((*g,'mob')); s.shadow(g[0])
from art import DIG as DIG_
ICON=dict(rew=("...X....X","..XX...XX",".XXX..XXX","XXXX.XXXX",".XXX..XXX","..XX...XX","...X....X"),pause=("XX..XX",)*7)
DIGS={'0':('111','101','101','101','111'),'1':('010','110','010','010','111'),'2':('111','001','111','100','111'),'3':DIG_['3'],'4':('101','101','111','001','001'),'5':('111','100','111','001','111'),'6':('111','100','111','101','111'),'7':('111','001','010','010','010'),'8':('111','101','111','101','111'),'9':DIG_['9'],'-':('000','000','111','000','000')} if 'DIG_' in globals() else None
def icon(s,rows,p,yaw,u,col='h',col2='p',keep=1.,depth=1.):
    """pixel sign built from cubes, facing yaw (0 = seen from the front)"""
    R=Ry(-yaw); h=len(rows); w=len(rows[0]); P=[];C=[]
    for j,r in enumerate(rows):
        for i,c in enumerate(r):
            if c in 'X1': P.append(np.asarray(p,float)+R@np.array([-(i-(w-1)/2)*u,((h-1)/2-j)*u,0])); C.append(col2 if (i>=w/2) else col)
    k=rnd(3,len(P)).random(len(P))<keep; cubes(s,np.array(P)[k],u*.96,[c for c,q in zip(C,k) if q],R,1.,(1,1,depth))
def number(s,txt,p,yaw,u,**k): icon(s,tuple('0'.join(DIGS[c][j] for c in txt).replace('0','.') for j in range(5)),p,yaw,u,**k)
def ghost(s,F,t,col='h',keep=1.,off=(0,0,0),leek=True,glow=1.):
    """an echo of him: one flat colour, thinned out in chunks"""
    W,lv,q=at(F,t); b=get('body'); g=b.geo({k:W[k] for k in b.bn},s.tex,1.); L=[g]
    if leek: m=get(F['form']); L.append(m.geo(m.world(leek_local({k:v for k,v in lv.items() if k in m.bones}),W['leek']),s.tex,1.))
    for g in L:
        Q=g[0]+np.asarray(off,F32); n=len(Q); k=np.random.default_rng(5).random(n)<keep; s.add((Q[k],g[1][k],np.zeros((k.sum(),4,2),F32)+np.array([PI[col]+.5,.5],F32),np.zeros(k.sum(),np.int32),glow))
def clock(s,p,left,ang,r,keep=1.):
    """a clock on the grass with 39 marks; `left` of them still lit; hands at ang degrees"""
    K,X,Z=s.area(p[0],p[2],r+4); R=np.hypot(X,Z); A=np.mod(np.degrees(np.arctan2(X,-Z)),360); n=N3[K]<keep; s.put(K,(np.abs(R-r)<1.3)&n,'h'); s.put(K,(np.abs(R-r*.70)<.8)&n,'t'); m=np.floor(A/360*39); f=np.abs((A/360*39)%1-.5)*2*np.pi*R/39<1.7; s.put(K,f&(R>r*.76)&(R<r*.94)&(m<left)&n,'w'); s.put(K,f&(R>r*.76)&(R<r*.94)&(m>=left)&n,'d')
    for a,L,w,c in((ang,.66,2.0,'w'),(ang/12,.42,2.8,'p')): c_,s_=math.cos(a*D),math.sin(a*D); u=X*s_-Z*c_; v=X*c_+Z*s_; s.put(K,(u>0)&(u<r*L)&(np.abs(v)<w)&n,c)
