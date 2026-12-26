"""Her effects. Teal, mint and white = wind. Peach hearts = healing, and only healing. Crisp pixels, no glow, few big shapes."""
from pose import *; import functools
exec(open(os.path.join(HERE,'leekfx_ref.py'),encoding='utf-8').read().split("# ---------------------------------------------------------------- ribbons")[0].split('import functools')[1])
def rib(s,A,B,tex,u0=0.,u1=1.,glow=2.,U=None):
    n=len(A)-1
    if n<1: return
    h,w=tex.shape[:2]; u=(np.linspace(u0,u1,n+1) if U is None else np.asarray(U))*w; Q=np.stack([A[:-1],A[1:],B[:-1],B[1:]],1); UV=np.stack([np.stack([u[:-1],0*u[:-1]],1),np.stack([u[1:],0*u[1:]],1),np.stack([u[:-1],0*u[:-1]+h],1),np.stack([u[1:],0*u[1:]+h],1)],1); N=np.cross(Q[:,1]-Q[:,0],Q[:,2]-Q[:,0]); N/=np.linalg.norm(N,axis=1)[:,None]+1e-6; s.add((Q.astype(F32),N.astype(F32),UV.astype(F32),np.full(n,s.tex.add(tex),np.int32),glow))
C4=lambda k:np.array(P[k] if k in P else PALC[k],np.uint8)
for k,v in dict(a='w0',b='m0',c='m1',e='m2',f='m3',s='w3',r='p2',o='p3',i='p1',y='g1').items(): pass
PALC.update({'W':P['w0'],'M0':P['m0'],'M1':P['m1'],'M2':P['m2'],'M3':P['m3'],'S':P['w3'],'P1':P['p1'],'P2':P['p2'],'P3':P['p3'],'Y':P['g1'],'L1':P['l1'],'L2':P['l2'],'grime':(74,62,84),'grime2':(52,44,62),'poison':(110,140,52),'smoke':(92,96,104),'smoke2':(124,128,134),'soil':(122,88,60),'soil2':(98,70,48)})
import filmcore as core; core.PALK[:]=list(PALC); core.PALT=np.zeros((1,len(PALC),4),np.uint8); core.PALT[0]=[(*PALC[k],255) for k in PALC]; core.PI.clear(); core.PI.update({k:i for i,k in enumerate(PALC)}); PALT=core.PALT
def _ti(s): s.t=[core.PALT]; s.k={id(core.PALT):0}
Tex.__init__=_ti
WCOL=('W','M0','M1','M2','W')
@functools.lru_cache(None)
def windtex(seed=0,w=96,h=12,keep=100):
    """a gust drawn by hand: white leading line, mint body, loose teal threads that fray at the tail (u=0 head, 1 tail)"""
    r=np.random.default_rng(seed); t=np.zeros((h,w,4),np.uint8); n=np.kron(r.uniform(0,1,(h,w//6+1)),np.ones((1,6)))[:,:w]; U=np.arange(w)/w
    for j in range(h):
        v=j/(h-1); c='w0' if j<=1 else 'm0' if v<.36 else 'm1' if v<.62 else 'm2'; start=[0,.0,.02,.05,.03,.10,.08,.16,.12,.22,.3,.36][j%12]*.8; end=[1.,.96,.9,.82,.95,.7,.86,.58,.74,.5,.62,.4][j%12]; gap=(j%4==3)
        for i in range(w):
            u=U[i]
            if u<start or u>end or (gap and u>.12) or (u>.45 and n[j,i]<(u-.45)*1.3) or n[j,i]>keep/100+.001: continue
            t[j,i]=(*P[c],255)
    return t
@functools.lru_cache(None)
def cresttex(seed=0,n=22,keep=100):
    """one tile of a running wind: loose streaks that rise into a big curl. Mostly air, so it never looks like water"""
    w=n*2; t=np.zeros((n,w,4),np.uint8); r=np.random.default_rng(seed); ns=np.kron(r.uniform(0,1,(n//2,w//2)),np.ones((2,2)))
    def dot(x,y,c,th=1):
        for di in range(th):
            for dj in range(th):
                i,j=int(x)+di,n-1-int(y)-dj
                if 0<=j<n and ns[j,i%w]<=keep/100: t[j,i%w]=(*P[c],255)
    for k,(y0,h_,c,x0,x1,th) in enumerate(((1.5,.42,'m2',.10,.80,1),(3.6,.52,'m1',.02,.86,2),(6.6,.50,'m0',.20,.84,2))):
        for q in np.linspace(x0,x1,150): dot(q*w,y0+h_*n*(.5-.5*math.cos(math.pi*(q-x0)/(x1-x0)))**1.6*(.55+.2*k),c,th)
    cx,cy,R=w*.66,n*.56,n*.36
    for q in np.linspace(0,1,120): dot(w*(.16+.5*q),n*(.10+.10*q)+n*.02,'w0',2)
    for q in np.linspace(0,1,420):
        a_=-math.pi/2+q*7.9; rr=R*(1-q*.74); dot(cx+math.cos(a_)*rr,cy+math.sin(a_)*rr,'w0' if q>.12 else 'm0',2)
    return t
def wind(s,X,up,w,seed=0,keep=100,u=(0,1)):
    """a ribbon of wind along the points X, head first"""
    X=np.asarray(X,float); up=np.asarray(up,float); w=np.asarray(w,float)[:,None] if np.ndim(w) else w; rib(s,X+up*w/2,X-up*w/2,windtex(seed,keep=int(keep)),*u)
def swirl(s,c,r0,r1,h0,h1,turns,ang,w,n=26,seed=0,keep=100,tilt=None,u=(0,1)):
    """a band of wind winding round c, from r0,h0 up to r1,h1"""
    k=np.linspace(0,1,n+1); a=ang*D-k*turns*2*np.pi; r=r0+(r1-r0)*k; X=np.stack([np.sin(a)*r,h0+(h1-h0)*k,-np.cos(a)*r],1)
    U=np.repeat([[0,1.,0]],n+1,0)*w/2+np.stack([np.sin(a),0*a,-np.cos(a)],1)*w*.22
    if tilt is not None: X=X@tilt.T; U=U@tilt.T
    rib(s,X+c+U,X+c-U,windtex(seed,keep=int(keep)),*u)
def wave(s,c,R,h,n=18,keep=100,lean=.35,a0=0.,rep=None,arc=360.):
    """a standing ring of wind curls, radius R"""
    if R<1 or h<.5: return
    a=(np.linspace(0,arc,n+1)+a0)*D; m=rep or max(6,int(round(2*np.pi*R*arc/360/(h*2)))); d=np.stack([np.sin(a),0*a,-np.cos(a)],1); B=c+d*R; A=B+d*h*lean+[0,h,0]; T=cresttex(0,keep=int(keep)); tt=np.ascontiguousarray(np.tile(T,(1,max(1,int(math.ceil(m/n))),1))); per=m/n; U=np.zeros(n+1)
    for i in range(n):
        q=per/ math.ceil(m/n) if m>n else per; u0=(i*per)%1; w_=tt.shape[1]; h_=tt.shape[0]; k=int(math.ceil(m/n)) if m>n else 1; uu=np.array([u0/k,(u0+per)/k])*w_; Q=np.stack([A[i],A[i+1],B[i],B[i+1]])[None]; Nn=np.array([d[i]]); UV=np.array([[(uu[0],0),(uu[1],0),(uu[0],h_),(uu[1],h_)]]); s.add((Q.astype(F32),Nn.astype(F32),UV.astype(F32),np.full(1,s.tex.add(WT(k)),np.int32),2.))
@functools.lru_cache(None)
def WT(k): return np.ascontiguousarray(np.tile(cresttex(0),(1,k+2,1)))
def ringwave(s,c,R,h,keep=100,a0=0.,lean=.35,tiles=None):
    """whole tiles, one quad each: cheap"""
    if R<1 or h<.6: return
    m=tiles or int(np.clip(round(2*np.pi*R/(h*2.1)),6,22)); a=(np.arange(m+1)*360/m+a0)*D; d=np.stack([np.sin(a),0*a,-np.cos(a)],1); B=c+d*R; A=B+d*h*lean+[0,h,0]; T=cresttex(0,keep=int(keep)); H,W_=T.shape[:2]; Q=np.stack([A[:-1],A[1:],B[:-1],B[1:]],1); s.add((Q.astype(F32),d[:-1].astype(F32),np.repeat(np.array([[(0,0),(W_,0),(0,H),(W_,H)]],F32),m,0),np.full(m,s.tex.add(T),np.int32),2.))
def inst(m,ps,s,glow=0.):
    if not ps: return
    T=s.tex.add(m.tex[0]); R=np.array([np.asarray(p[1])*p[2] for p in ps],F32); X=np.array([p[0] for p in ps],F32); n=len(ps); k=len(m.Q); Q=(np.einsum('nij,qkj->nqki',R,m.Q)+X[:,None,None]).reshape(-1,4,3); z=np.array([p[2] for p in ps],F32)[:,None,None]; N=np.einsum('nij,qj->nqi',R/z,m.N).reshape(-1,3); s.add((Q,N,np.tile(m.U,(n,1,1)),np.full(n*k,T,np.int32),glow))
def bits(s,L,glow=.35):
    """L: (kind,pos,R or yaw,size): feathers, leaves, petals, curls, hearts, pluses"""
    g={}
    for k,p,R,z in L:
        if z>.03 and (not hasattr(s,'near') or np.linalg.norm(np.asarray(p,float)-s.eye)>s.near): g.setdefault(k,[]).append((np.asarray(p,float),Ry(R) if np.ndim(R)==0 else R,z))
    for k,v in g.items(): inst(G(k),v,s,.85 if k in('heart','curl','plus') else glow)
def face(s,p):
    """turn towards the camera"""
    c=getattr(s,'eye',np.array([0,30,-100.])); d=np.asarray(p,float)-c; return Ry(math.degrees(math.atan2(-d[0],-d[2]))+0)
def heal(s,p,t,*a,**k):
    """see-through: it should be noticed, not looked at"""
    import film
    if 0<=t<26: film.late(s,film.BODY,lambda:heal_(s,p,t,*a,**k))
def heal_(s,p,t,n=1,h=33.,big=1.,seed=0,strong=False):
    """what healing looks like on somebody: one heart opens above the head, small ones and pluses climb the body, a soft peach ring at the feet. t ticks after the pulse"""
    if not 0<=t<26: return
    p=np.asarray(p,float); L=[]; F_=face(s,p); o=1-(1-C1(t/5))**3; pop=o*(1+.35*math.sin(math.pi*C1(t/6)))*C1((26-t)/5)
    for i in range(n): x=(i-(n-1)/2)*9.5; L.append(('heart',p+F_@np.array([x,h+4+5*S1(t/14)+1.2*math.sin(t*.5+i),0]),F_@Rz(6*math.sin(t*.45+i)),1.05*big*pop*(1 if i==(n-1)//2 else .78)))
    r=rnd(seed,int(p[0]),n)
    for i in range(5 if strong else 3):
        a=i*2*np.pi/(5 if strong else 3)+r.uniform(0,2)+t*.12; u=C1((t-i*1.3)/20)
        if 0<u<1: q=p+[math.sin(a)*7.5,4+26*u,-math.cos(a)*7.5]; L.append(('plus' if i%2 else 'heart',q,face(s,q),(.62 if i%2 else .46)*big*math.sin(math.pi*u)**.6))
    bits(s,L); s.ring(p[0],p[2],5+9*o,3.2,('P1','P2','P3'),keep=C1((20-t)/12),wob=.8)
def drift(s,c,t,n,r,h,sp=.6,kinds=('down','leaf','downm','petal'),seed=0,size=1.,life=40,out=0.,rise=.25):
    """feathers and leaves carried round in the air"""
    L=[]
    for i in range(n):
        q=rnd(seed,i,9); a=q.uniform(0,6.28)+t*WV*sp*q.uniform(.7,1.25); u=((t/life+q.uniform(0,1))%1); R=r*q.uniform(.7,1.1)+out*u; y=h*(q.uniform(.05,.8)+rise*u); L.append((kinds[i%len(kinds)],np.asarray(c,float)+[math.sin(a)*R,y,-math.cos(a)*R],Ry(-math.degrees(a)+90)@Rz(30*math.sin(t*.2+i))@Rx(t*7+i*50),size*q.uniform(.7,1.15)*min(1,4*u,4*(1-u))))
    bits(s,L)
def burst(s,p,t,n,sp,life=18,kinds=('down','downm','leaf'),seed=0,size=1.,up=1.,g=.05,dirn=None):
    """feathers thrown out that slow down and sink"""
    if not 0<=t<life*1.2: return
    r=rnd(seed,n,sp); L=[]; k=.84; dr=(1-k**t)/(1-k)
    for i in range(n):
        a=r.uniform(0,6.28); e=r.uniform(.1,1.)*up; v=np.array([math.cos(a),e,math.sin(a)]); v/=np.linalg.norm(v)
        if dirn is not None: v=v*.65+np.asarray(dirn); 
        l=life*r.uniform(.7,1.2); q=np.asarray(p,float)+v*sp*r.uniform(.5,1.1)*dr-[0,g*t*t*.5,0]; q[1]=max(q[1],.8); L.append((kinds[i%len(kinds)],q,Ry(a*57+t*9)@Rx(t*r.uniform(6,16)),size*r.uniform(.7,1.2)*C1((l-t)/5)))
    bits(s,L)
def curls(s,p,t,n,sp,life=11,seed=0,size=1.,flat=1.):
    """little curls of wind that run outwards"""
    if not 0<=t<life*1.2: return
    r=rnd(seed,n,3); L=[]; k=.8; dr=(1-k**t)/(1-k)
    for i in range(n): a=i*6.283/n+r.uniform(-.3,.3); v=np.array([math.cos(a),r.uniform(0,.5)*(2-flat),math.sin(a)]); q=np.asarray(p,float)+v*sp*dr*r.uniform(.8,1.1); L.append(('curl',q,face(s,q)@Rz(-t*6*(1 if i%2 else -1)),size*r.uniform(.6,1.)*min(1,t/2+.4)*C1((life-t)/4)))
    bits(s,L)
# ---------------------------------------------------------------- the others
def person(s,kind,pos,yaw=0.,t=0.,L=None,h=0.,spin_=0.,tilt=(0,0),flash=0.,shadow=True):
    m=G(kind); M=(Ry(-yaw-spin_)@Rx(tilt[0])@Rz(tilt[1]),np.array([pos[0],h,pos[1]],float)); W=m.world({k:(v,np.zeros(3)) if not isinstance(v,tuple) else v for k,v in (L or {}).items()},M); g=m.geo(W,s.tex)
    if flash: g=(g[0],g[1],np.zeros_like(g[2])+[core.PI['M0']+.5,.5],np.zeros_like(g[3]),1.)
    s.add((*g,'mob') if getattr(s,'nearhide',1) else g)
    if shadow: s.shadow(g[0])
    return W
def stand(t,sd=0.,k=1.): b=math.sin(t*WV*.5+sd); return dict(waist=Rx(1.2*b),head=Ry(6*math.sin(t*.05+sd))@Rx(-2*b),rightArm=Rx(4*b)@Rz(3+b),leftArm=Rx(-4*b)@Rz(-3-b))
def walkL(t,sp=1.,arms=1.,sd=0.): w=math.sin(t*WV*sp*1.25+sd); return dict(rightLeg=Rx(32*w),leftLeg=Rx(-32*w),rightArm=Rx(-28*w*arms)@Rz(3),leftArm=Rx(28*w*arms)@Rz(-3),head=Rx(1.5*abs(w)))
def zwalk(t,sd=0.,k=1.): w=math.sin(t*WV*.9+sd)*k; return dict(rightLeg=Rx(24*w),leftLeg=Rx(-24*w),rightArm=Rx(86+5*w),leftArm=Rx(80-5*w),head=Rz(7*math.sin(t*.11+sd))@Rx(4),waist=Rz(3*w)@Rx(-4))
def dizzy(t,k=1.,sd=0.): w=math.sin(t*.9+sd); return dict(rightArm=Rx(20*w)@Rz(96*k),leftArm=Rx(-20*w)@Rz(-92*k),rightLeg=Rz(16*k)@Rx(14*w),leftLeg=Rz(-14*k)@Rx(-14*w),head=Rz(22*k*math.sin(t*.5+sd))@Rx(-14*k),waist=Rz(8*k*math.sin(t*.5)))
def animal(s,pos,yaw,t=0.,h=0.,walk=0.,nod=0.,wool=True,look=0.,tilt=0.):
    m=G('sheep'); w=math.sin(t*WV*1.6)*walk*34; L={'s_leg%d'%i:(Rx(w*(1 if i in(0,3) else -1)),np.zeros(3)) for i in range(4)}; L['s_head']=(Ry(-look)@Rx(nod),np.zeros(3)); W=m.world(L,(Ry(-yaw)@Rz(tilt),np.array([pos[0],h+abs(w)*.03,pos[1]],float))); g=m.geo(W,s.tex,skip=() if wool else ('s_wool',)); s.add((*g,'mob')); s.shadow(g[0]); return W
from art0 import scenery
_w={}
def world(s,run=False,clean=0):
    k=(run,clean)
    if k not in _w: _w[k]=scenery(run)
    m=_w[k]; g=m.geo(m.world({}),s.tex,0.); s.add((*g,'far'))
def runworld(s,z,L=900):
    k=int(round(z/L)); m=_w.get((True,0)) or _w.setdefault((True,0),scenery(True))
    for i in(k-1,k,k+1): g=m.geo(m.world({},(np.eye(3),np.array([0,0,i*L],float))),s.tex,0.); s.add((*g,'far'))
