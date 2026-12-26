"""Poses (after the Wind Staff's solver). A clip is a dict of channels, 3 samples a tick; solve() turns it into world frames for body and staff.
yaw pit hx hz up air lean side twist = hips and body (lean + = forward, side + = to her left shoulder, twist + = left shoulder ahead); hy hp hr = head; fr fl = feet (x, z back +, lift)
ra la = arms (heading out from the front, height 0 down .. 180 up); phi el roll = staff: where its top leans (0 ahead, 90 her right, -90 her left), 90 = upright; roll turns it about itself
sl = how far up the shaft her right hand is; two ls = left hand on the shaft at about ls (the exact spot is solved, so it always touches)
sit lp ls_ = sitting: weight, how high the thighs are (r,l), spread (r,l); pl px pz = foot of the staff stands at px,pz
bs = size of the bubble in the lantern, bg = it is gold (0/1), cr = crescent turned round the ring (degrees), lw = lantern kicked about; wx wy wz wyaw = where she goes"""
from cast import *
from lite import PchipInterpolator
SR=3; ARM=math.hypot(9.1,.5)
BASE=dict(yaw=0,pit=0,bank=0,hx=0,hz=0,up=0,air=0,lean=0,side=0,twist=0, hy=0,hp=0,hr=0, fr=(2.6,1.5,0),fl=(-2.4,-1.2,0), ra=(0,10),la=(8,6), phi=0,el=60,roll=0,sl=0, two=0,ls=11., tx=0,ty=0,tz=0, sit=0,lp=(80,80),lq=(6,6), pl=0,px=9.,pz=-3., bs=1.,bg=0,cr=0,lw=0, wx=0,wy=0,wz=0,wyaw=0)
VEC={'fr':3,'fl':3,'ra':2,'la':2,'lp':2,'lq':2}; WC=('wx','wy','wz','wyaw'); ANG=('yaw','phi','el','roll','pit','cr')
def T(n): return np.arange(int(round(n*SR))+1)/SR
def keys(n,K,base=None):
    b=dict(BASE); b.update(base or {}); t=T(n); o={}
    for c in BASE:
        k=[q for q in sorted(K) if c in K[q]]; d=VEC.get(c,1)
        if not k: v=np.repeat([np.atleast_1d(np.asarray(b[c],float))],len(t),0)
        else: V=np.array([np.atleast_1d(np.asarray(K[q][c],float)) for q in k]); v=PchipInterpolator(k,V,axis=0)(np.clip(t,k[0],k[-1])) if len(k)>1 else np.repeat(V,len(t),0)
        o[c]=v if d>1 else v[:,0]
    if o['bg'].max()>0: o['bg']=(o['bg']>.5)*1.
    return o
def lag(x,hz=2.6,z=.55,loop=False):
    x=np.asarray(x,float); w=2*math.pi*hz/20/SR; p=x[0]*1.; v=p*0; o=np.empty_like(x)
    for r in range(3 if loop else 1):
        if r: p=p-(x[-1]-x[0])                                  # a loop that ends whole turns further on (the crescent) goes on, it does not run back
        for i in range(len(x)-loop):                            # the last one of a loop IS the first one
            for _ in range(4): a=(x[i]-p)*w*w-2*z*w*v; v=v+a/4; p=p+v/4
            o[i]=p
    if loop: o[-1]=o[0]+(x[-1]-x[0])
    return o
def pin(c,start=None,end=None,k0=4,k1=6):
    """a one-shot begins and ends exactly on its neighbours"""
    n=len(c['yaw']); t=np.arange(n)/SR
    for v,at0,k in((start,True,k0),(end,False,k1)):
        if v is None: continue
        w=1-S1(t/k) if at0 else S1((t-(n-1)/SR+k)/k)
        for q in c:
            if q in WC or q=='bg': continue
            d=v[q][0 if not at0 else -1]-c[q][0 if at0 else -1]
            if q in ANG: d=d-360*np.round(d/360)
            c[q]=c[q]+w.reshape(-1,*[1]*(c[q].ndim-1))*d
    return c
def gait(q,speed,cyc,duty=.5,lift=2.,fwd=0.):
    q=np.mod(q,1); h=speed*cyc*duty/2; u=C1((q-duty)/(1-duty)); z=np.where(q<duty,-h+2*h*q/duty,h-2*h*(u*u*(3-2*u))); y=np.where(q<duty,0,lift*np.sin(np.pi*u)**1.2); return np.clip(z+fwd,-9.6,9.6),y
def rots(f,a): return np.stack([f(v) for v in a])
def frame(phi,el,roll): return rots(Ry,-phi)@rots(Rx,-(90-el))@rots(Ry,roll)
def mv(R,v): return np.einsum('nij,...j->ni' if np.ndim(v)==1 else 'nij,nj->ni',R,v)
def solve(c,loop=False):
    foot=-G('staff').foot; n=len(c['yaw']); R0=rots(Ry,c['yaw'])@rots(Rz,c['bank']); Rw=R0@rots(Rx,-c['lean'])@rots(Rz,c['side'])@rots(Ry,c['twist']); Z=np.zeros(n); W={}
    L={}; low={}; hl=np.einsum('nji,nj->ni',R0,np.stack([c['hx'],Z,c['hz']],1))*(1-c['air'])[:,None]; st=c['sit']
    for k,(s,x) in enumerate((('r',1.9),('l',-1.9))):
        f=c['f'+s]-np.stack([hl[:,0],hl[:,2],Z],1); a=np.degrees(np.arcsin(np.clip(f[:,1]/12,-.95,.95))); b=np.degrees(np.arcsin(np.clip((f[:,0]-x)/12/np.cos(a*D),-.9,.9))); L[s]=rots(Rx,-a*(1-st)+c['lp'][:,k]*st)@rots(Rz,b*(1-st))
        L[s]=rots(Ry,-(1 if s=='r' else -1)*c['lq'][:,k]*st)@L[s]; q=np.array([[X,-12,z] for X in(-1.9,1.9) for z in(-2,2)]); low[s]=np.einsum('nij,kj->nki',L[s],q)[...,1].min(1)
    g=-12-np.minimum(low['r'],low['l']); hy=g*(1-c['air'])+c['up']; hy=np.where(c['air']>1e-3,np.maximum(hy,g+np.minimum(c['up'],0)*np.clip(1-2*c['air'],0,1)),hy); hy=hy*(1-st)+c['up']*st; hip=np.stack([c['hx'],hy,c['hz']],1); Bs=rots(Ry,c['wyaw']); wt=np.stack([c['wx'],c['wy'],c['wz']],1)
    piv=np.array([0,12.,0]); out=lambda R,t:(Bs@R,mv(Bs,t)+wt)
    tw=piv+hip-mv(Rw,piv); W['root']=out(R0,hip+piv*0+(piv-mv(R0,piv))); W['waist']=W['body']=out(Rw,tw)
    def child(p,r): G_=Rw@r; return G_,mv(Rw,p)+tw-mv(G_,p)
    hd=R0@rots(Ry,-c['hy'])@rots(Rx,c['hp'])@rots(Rz,c['hr']); rel=np.einsum('nji,njk->nik',Rw,hd)
    fy=np.degrees(np.arctan2(rel[:,0,2],rel[:,2,2])); fp=np.degrees(np.arcsin(np.clip(-rel[:,1,2],-1,1))); fr=np.degrees(np.arctan2(rel[:,1,0],rel[:,1,1])); rel=rots(Ry,np.clip(fy,-78,78))@rots(Rx,np.clip(fp,-60,62))@rots(Rz,np.clip(fr,-35,35)); W['head']=out(*child(np.array([0,24.,0]),rel))
    SRt,SLt=np.array([5.,22,0]),np.array([-5.,22,0]); ra=rots(Ry,-c['ra'][:,0])@rots(Rx,c['ra'][:,1]); la=rots(Ry,c['la'][:,0])@rots(Rx,c['la'][:,1]); A=child(SRt,ra); W['rightArm']=W['rightItem']=out(*A); fist=mv(A[0],np.array([5.5,12.9,0]))+A[1]
    if c['pl'].max()>0:                                      # the foot of the staff stays where it stands; the hand slides on the shaft
        k=c['pl']; q=np.einsum('nji,nj->ni',R0,fist-np.stack([c['px'],Z,c['pz']],1)); l=np.linalg.norm(q,axis=1); A0=frame(c['phi'],c['el'],0*Z)[:,:,1]; A2=A0*(1-k)[:,None]+q/l[:,None]*k[:,None]; A2/=np.linalg.norm(A2,axis=1)[:,None]; c=dict(c); c['el']=np.degrees(np.arcsin(np.clip(A2[:,1],-1,1))); c['phi']=np.degrees(np.unwrap(np.arctan2(A2[:,0],-A2[:,2]))); c['sl']=c['sl']*(1-k)+(l-foot)*k
    G_=R0@frame(c['phi'],c['el'],c['roll']+c['phi']); c=dict(c)
    if st.min()<.5:
        for _ in range(3):                                       # the foot of the staff never sinks into the ground: the hand slides instead
            yb=(fist-mv(G_,np.stack([Z,c['sl']+foot,Z],1)))[:,1]-1.2*np.sqrt(np.clip(1-G_[:,1,1]**2,0,1))+c['ty']; x=-yb+(c['air']>.5)*-99-99*np.clip(st*4,0,1); d=(np.maximum(x,0)+(np.where(x>1,x,np.where(x<-1,0,(x+1)**2/4))-np.maximum(x,0))*(1-c['pl']))/np.maximum(G_[:,1,1],.35); c['sl']=c['sl']-np.clip(d,0,9)
            if d.max()<.02: break
    lt=fist-mv(G_,np.stack([Z,c['sl'],Z],1))+mv(R0,np.stack([c['tx'],c['ty'],c['tz']],1)); w=c['two']; F_=dict(miss=np.zeros(n))
    if w.max()>0:                                            # left hand: the spot on the shaft that is exactly an arm's length away
        S=mv(Rw,SLt)+tw; ax=G_[:,:,1]; o=S-lt; m=np.einsum('ni,ni->n',o,ax); h2=np.einsum('ni,ni->n',o,o)-m*m; r=np.sqrt(np.maximum(ARM**2-h2,0)); a_,b_=m-r,m+r; y=np.where(np.abs(a_-c['ls'])<np.abs(b_-c['ls']),a_,b_); y=np.clip(y,foot*-1+3,13.2); F_['miss']=np.maximum(0,np.abs(np.linalg.norm(lt+ax*y[:,None]-S,axis=1)-ARM))*(w>.9); F_['ly']=y
        d=np.einsum('nji,nj->ni',Rw,lt+ax*y[:,None]-S); d/=np.linalg.norm(d,axis=1)[:,None]; hd_=-np.degrees(np.arctan2(d[:,0],-d[:,2])); el=np.degrees(np.arccos(np.clip(-d[:,1],-1,1))); la=orth(la*(1-w[:,None,None])+rots(Ry,hd_)@rots(Rx,el)@Rz(-2.9)*w[:,None,None])
    W['leftArm']=out(*child(SLt,la)); W['staff']=out(G_,lt); W['base']=(Bs,wt)
    for s,nm,x in(('r','rightLeg',1.9),('l','leftLeg',-1.9)):
        q=np.array([x,12.,0]); dn=np.where((c['air']>.5),0,-(hy-(-12-low[s]))+np.maximum(0,c['up']-.35))*(1-c['air'])*(1-np.clip(st*2.5,0,1)); R=R0@L[s]; W[nm]=out(R,mv(R0,q-piv+np.stack([Z,dn+c['f'+s][:,2]*(1-st),Z],1))+piv+hip-mv(R,q))
    if np.abs(c['pit']).max()>.01:                               # the whole body turned about the hips (flips)
        B0=Bs@R0; Qm=B0@rots(Rx,-c['pit'])@np.transpose(B0,(0,2,1)); ctr=mv(Bs,piv+hip)+wt
        for k in W:
            if k!='base': R,p=W[k]; W[k]=(Qm@R,mv(Qm,p-ctr)+ctr)
    F=dict(W=W,n=n,loop=loop,miss=F_['miss'],bs=lag(c['bs'],3.6,.32,loop),bg=c['bg'],cr=lag(c['cr'],2.2,.45,loop)); F['lag']=lagging(W['staff'],loop,c['lw']); return F
def orth(R):
    x=R[...,0]; x=x/np.linalg.norm(x,axis=-1,keepdims=True); y=R[...,1]; y=y-x*(x*y).sum(-1,keepdims=True); y/=np.linalg.norm(y,axis=-1,keepdims=True); return np.stack([x,y,np.cross(x,y)],-1)
def soft(x,lo,hi): return np.where(x>0,hi*np.tanh(x/hi),-lo*np.tanh(-x/lo))
SWING=15.                                                       # degrees a tick: faster than this a hanging thing no longer swings, it flickers
def calm(x,loop,hz=4.,top=SWING):
    """follows x closely, but never faster than top: where the staff goes over the top the cord used to jump from one side to the other within one tick"""
    w=2*math.pi*hz/20/SR/4; m=top/SR/4; p=x[0]*1.; v=p*0; o=np.empty_like(x)
    for r in range(4 if loop else 1):
        for i in range(len(x)-loop):
            for _ in range(4):
                v=v+(x[i]-p)*w*w-2*w*v; k=np.linalg.norm(v); v=v*min(1.,m/max(k,1e-9)); p=p+v
            o[i]=p
    if loop: o[-1]=o[0]
    return o
def pend(R,root,ln,hz,z,loop,lim,wind=0.,kick=None):
    """a weight on a cord: hangs down in the world, follows late. Returns angles about the staff's own X and Z"""
    n=len(R); tg=root+np.array([0,-1.,0])*ln; w=2*math.pi*hz/20/SR; p=tg[0].copy(); v=np.zeros(3); q=np.zeros((n,3))
    for rep in range(3 if loop else 1):
        if rep: p=p-(tg[-1]-tg[0])
        for i in range(n):
            if i and np.linalg.norm(tg[i]-tg[i-1])>26: p=p+tg[i]-tg[i-1]
            v+=(tg[i]-p)*w*w-2*z*w*v; p=p+v; d=p-root[i]; d=d/np.linalg.norm(d)*ln; p=root[i]+d; q[i]=p
    d=np.einsum('nji,nj->ni',R,q-root)/ln; b=np.degrees(np.arcsin(np.clip(d[:,0],-1,1))); f=np.sqrt(np.clip(1-d[:,0]**2,1e-6,1)); a=np.degrees(np.arctan2(-d[:,2],-d[:,1])); up=(d[:,1]>.35); a=np.where(up,a*np.clip((1-d[:,1])/.65,0,1),a)
    if kick is not None: a=a+kick
    return np.stack([soft(a,lim[0],lim[1]),soft(b,lim[2],lim[3])],1)
def lagging(Gs,loop,kick):
    R,t=Gs; m=G('staff'); o={}; at_=lambda b:mv(R,m.bones[b][1])+t
    o['lan']=pend(R,at_('lantern'),6.,1.55,.13,loop,(76,76,24,24),kick=kick); o['t0']=pend(R,at_('tas0'),4.,1.9,.16,loop,(80,62,62,20)); T1=pend(R,at_('tas0'),8.,1.15,.12,loop,(88,70,70,24)); o['t1']=np.clip((T1-o['t0'])*1.25,-60,60)
    return {k:calm(v,loop) for k,v in o.items()}
def local(F,i0,f,t):
    g=lambda v:v[i0]*(1-f)+v[min(i0+1,len(v)-1)]*f; Z=np.zeros(3); I=np.eye(3); a,b=g(F['lag']['lan']); L={'lantern':(Rx(a)@Rz(b),Z)}; a,b=g(F['lag']['t0']); L['tas0']=(Rx(a)@Rz(b),Z); a,b=g(F['lag']['t1']); L['tas1']=(Rx(a)@Rz(b),Z)
    k=max(.12,float(g(F['bs']))); sq=np.diag([k**.86,k**1.14,k**.86]); gd=F['bg'][i0]>.5; L['bub']=(sq if not gd else I*1e-3,Z); L['bubg']=(sq if gd else I*1e-3,Z); L['crescent']=(Rz(-float(g(F['cr']))),Z); return L
def at(F,t):
    x=t*SR; m=F['n']-1; x=x%m if F['loop'] else min(max(x,0),m); i=int(min(x,m-1)) if m else 0; f=x-i; W={k:(orth(R[i]*(1-f)+R[i+1]*f),p[i]*(1-f)+p[i+1]*f) for k,(R,p) in F['W'].items()}; return W,local(F,i,f,t)
def rep(c,n,start=0):
    m=len(c['yaw'])-1; i=(np.arange(int(round(n*SR))+1)+int(round(start*SR))); o={}
    for k,v in c.items():
        o[k]=v[i%m]
        if k in('wx','wy','wz'): o[k]=o[k]+(v[-1]-v[0])*(i//m)-v[i[0]%m]-(v[-1]-v[0])*(i[0]//m)
    return o
def fade(a,b,k=6):
    m=max(1,int(round(k*SR))); u=S1(np.arange(m+1)/m); o={}
    for c in a:
        w=u.reshape(-1,*[1]*(a[c].ndim-1)); A=a[c][-m-1:]; B=b[c][:m+1]
        if c in WC: da=np.diff(A,axis=0); db=np.diff(B,axis=0); s=a[c][-m-1]+np.concatenate([[0],np.cumsum(da*(1-u[1:])+db*u[1:])]); o[c]=np.concatenate([a[c][:-m-1],s,b[c][m+1:]-b[c][m]+s[-1]])
        elif c in ANG: d=360*np.round((A[-1]-B[0])/360); o[c]=np.concatenate([a[c][:-m-1],A*(1-w)+(B+d)*w,b[c][m+1:]+d])
        else: o[c]=np.concatenate([a[c][:-m-1],A*(1-w)+B*w,b[c][m+1:]])
    if o['bg'].max()>0: o['bg']=(o['bg']>.5)*1.
    return o
def chain(cs,k=6):
    """clips one after another; an entry may be (clip, own fade)"""
    o=cs[0]
    for c in cs[1:]: c,q=c if isinstance(c,tuple) else (c,k); o=fade(o,c,q)
    return o
LEGS=('fr','fl','up','hx','hz','air','wx','wy','wz','wyaw','yaw','sit','lp','lq')
def over(top,legs,k=1.):
    """upper body of one clip on the legs of another (walking while she casts): what the _up files do in the game"""
    o={q:(legs[q] if q in LEGS else top[q]).copy() for q in top}; return o
def put(s,F,t,staff=True,shadow=True,hide=(),off=(0,0,0)):
    W,L=at(F,t); o=np.asarray(off,float)
    if o.any(): W={k:(R,p+o) for k,(R,p) in W.items()}
    b=G('body'); g=b.geo({k:W[k] for k in b.bn},s.tex,skip=hide); s.add(g); sh=[g[0]]; s.body=getattr(s,'body',0)+len(g[0])
    if staff: g=staffgeo(s,L,W['staff']); s.add(g); sh.append(g[0]); s.staffn=len(g[0])
    if shadow and W['base'][1][1]<150: s.shadow(np.concatenate(sh))
    return W
def staffgeo(s,L,G_,**k): m=G('staff'); W=m.world(L,G_); return m.geo(W,s.tex,skip=tuple(b for b in('bub','bubg') if abs(np.linalg.det(W[b][0]))<1e-5),**k)
def pt(W,q): R,p=W['staff']; return R@np.asarray(q,float)+p
def lantern(F,t,W=None,L=None):
    """where the bubble in the lantern is right now"""
    if W is None: W,L=at(F,t)
    m=G('staff'); X=m.world(L,W['staff']); o=m.bones['bub'][1]; R,p=X['lantern']; return R@o+p
def bake(F):
    n=int(round((F['n']-1)/SR)); return n,[at(F,i if i<n or not F['loop'] else 0) for i in range(n+1)]
def cutto(c,n):
    """first n ticks of a clip; a longer wish holds its last frame"""
    m=int(round(n*SR))+1; k=np.minimum(np.arange(m),len(c['yaw'])-1); return {q:v[k] for q,v in c.items()}
def seq(L,end,k=2.):
    """L: (clip, start tick, loop?). Each one takes over k ticks after its start, like the game's blend"""
    k=round(k*SR)/SR
    o=None
    for i,(c,s,*lp) in enumerate(L):
        e=(L[i+1][1]+k if i+1<len(L) else end)-s; c=rep(c,e) if lp and lp[0] else cutto(c,e); o=c if o is None else fade(o,c,k)
    return o
