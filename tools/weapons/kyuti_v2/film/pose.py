"""Poses. A clip is a dict of channels, 3 samples a tick (after the leek's solver). solve() turns it into world frames for body and staff.
Channels: yaw pit hx hz up air lean side twist = hips and body; hy hp hr = head; fr fl = feet (x,z,lift); ra la = arms (heading out from the front, height 0..180)
phi el roll = staff: which way its top leans (0 ahead, 90 her right), 90 = upright, roll = which way the wheel looks (0 ahead); sl = hand up the shaft; two ls = left hand on it at ls
ws wheel degrees a tick; op tw = near / hidden half of the wing opens 0..1; wind = how hard the plumes blow; wx wy wz wyaw = where she walks"""
from cast import *
from lite import PchipInterpolator
SR=3                                                         # samples per tick
#            hips and chest                                      head            feet (x,z,lift)              arms: heading out from the front, height (0 down, 90 level, 180 up)
BASE=dict(yaw=0,pit=0,hx=0,hz=0,up=0,air=0,lean=0,side=0,twist=0, hy=0,hp=0,hr=0, fr=(2.6,1.5,0),fl=(-2.4,-1.2,0), ra=(0,10),la=(8,6), phi=0,el=60,roll=0,sl=0, two=0,ls=-5., tx=0,ty=0,tz=0, gk=0,cx=0,cy=16,cz=-5,tr=0,rs=-3.,wd=0, ws=5.,op=0,tw=0,wind=.4, pl=0,px=9.,pz=-3., wx=0,wy=0,wz=0,wyaw=0)
VEC={'fr':3,'fl':3,'ra':2,'la':2}
def T(n): return np.arange(int(round(n*SR))+1)/SR
def keys(n,K,base=None):
    """{tick:{channel:value}} -> smooth channels; what isn't mentioned stays at base"""
    b=dict(BASE); b.update(base or {}); t=T(n); o={}
    for c in BASE:
        k=[q for q in sorted(K) if c in K[q]]; d=VEC.get(c,1)
        if not k: v=np.repeat([np.atleast_1d(np.asarray(b[c],float))],len(t),0)
        else:
            V=np.array([np.atleast_1d(np.asarray(K[q][c],float)) for q in k]); v=PchipInterpolator(k,V,axis=0)(np.clip(t,k[0],k[-1])) if len(k)>1 else np.repeat(V,len(t),0)
        o[c]=v if d>1 else v[:,0]
    return o
def lag(x,hz=2.6,z=.55,loop=False):
    """follow-through: a damped spring chases the channel (hz in cycles a second)"""
    x=np.asarray(x,float); w=2*math.pi*hz/20/SR; p=x[0]*1.; v=p*0; o=np.empty_like(x)
    for r in range(3 if loop else 1):
        for i in range(len(x)):
            for _ in range(4): a=(x[i]-p)*w*w-2*z*w*v; v=v+a/4; p=p+v/4
            o[i]=p
    return o
def settle(c,end,k=6):
    """land exactly on the neighbour's pose"""
    n=len(c['yaw']); u=S1(np.arange(k*SR+1)/(k*SR))
    for q,v in c.items():
        if q in('wx','wy','wz','wyaw'): continue
        e=np.asarray(end[q],float); e=e[0] if e.ndim==(2 if q in VEC else 1) else e; c[q][n-k*SR-1:]=c[q][n-k*SR-1:]*(1-u.reshape(-1,*[1]*(c[q].ndim-1)))+e*u.reshape(-1,*[1]*(c[q].ndim-1))
    return c
def pin(c,start=None,end=None,k0=4,k1=6):
    """make a one-shot begin and end exactly on its neighbours: the small difference fades in or out"""
    n=len(c['yaw']); t=np.arange(n)/SR
    for v,at0,k in((start,True,k0),(end,False,k1)):
        if v is None: continue
        w=1-S1(t/k) if at0 else S1((t-(n-1)/SR+k)/k)
        for q in c:
            if q in('wx','wy','wz','wyaw'): continue
            d=v[q][0 if not at0 else 0]-c[q][0 if at0 else -1]
            if q in('ws',): continue
            if q in('yaw','phi','el','roll','pit'): d=d-360*np.round(d/360)
            c[q]=c[q]+w.reshape(-1,*[1]*(c[q].ndim-1))*d
    return c
def last(c):
    return {k:v[-1:] for k,v in c.items()}
def gait(q,speed,cyc,duty=.5,lift=2.,fwd=0.):
    """one foot; q in cycles. planted: slides back exactly as fast as the ground (speed in units a tick, cyc ticks a cycle)"""
    q=np.mod(q,1); h=speed*cyc*duty/2; u=C1((q-duty)/(1-duty)); z=np.where(q<duty,-h+2*h*q/duty,h-2*h*(u*u*(3-2*u))); y=np.where(q<duty,0,lift*np.sin(np.pi*u)**1.2); return np.clip(z+fwd,-9.6,9.6),y
def rots(f,a): return np.stack([f(v) for v in a])
def frame(phi,el,roll): return rots(Ry,-phi)@rots(Rx,-(90-el))@rots(Ry,roll)
def mv(R,v): return np.einsum('nij,...j->ni' if np.ndim(v)==1 else 'nij,nj->ni',R,v)
def solve(c,loop=False):
    n=len(c['yaw']); R0=rots(Ry,c['yaw']); Rw=R0@rots(Rx,-c['lean'])@rots(Rz,c['side'])@rots(Ry,c['twist']); Z=np.zeros(n); W={}
    L={}; low={}; hl=np.einsum('nji,nj->ni',R0,np.stack([c['hx'],Z,c['hz']],1))*(1-c['air'])[:,None]
    for s,x in(('r',1.9),('l',-1.9)):
        f=c['f'+s]-np.stack([hl[:,0],hl[:,2],Z],1); a=np.degrees(np.arcsin(np.clip(f[:,1]/12,-.95,.95))); b=np.degrees(np.arcsin(np.clip((f[:,0]-x)/12/np.cos(a*D),-.9,.9))); L[s]=rots(Rx,-a)@rots(Rz,b); q=np.array([[X,-12,z] for X in(-1.9,1.9) for z in(-2,2)]); low[s]=np.einsum('nij,kj->nki',L[s],q)[...,1].min(1)
    g=-12-np.minimum(low['r'],low['l']); hy=g*(1-c['air'])+c['up']; hy=np.where(c['air']>1e-3,np.maximum(hy,g+np.minimum(c['up'],0)*np.clip(1-2*c['air'],0,1)),hy); hip=np.stack([c['hx'],hy,c['hz']],1); Bs=rots(Ry,c['wyaw']); wt=np.stack([c['wx'],c['wy'],c['wz']],1)
    piv=np.array([0,12.,0]); out=lambda R,t:(Bs@R,mv(Bs,t)+wt)
    tw=piv+hip-mv(Rw,piv); W['root']=out(R0,hip); W['waist']=W['body']=out(Rw,tw)
    def child(p,r): G=Rw@r; return G,mv(Rw,p)+tw-mv(G,p)
    hd=R0@rots(Ry,-c['hy'])@rots(Rx,c['hp'])@rots(Rz,c['hr']); rel=np.einsum('nji,njk->nik',Rw,hd)
    # the neck only goes so far
    fy=np.degrees(np.arctan2(rel[:,0,2],rel[:,2,2])); fp=np.degrees(np.arcsin(np.clip(-rel[:,1,2],-1,1))); fr=np.degrees(np.arctan2(rel[:,1,0],rel[:,1,1])); rel=rots(Ry,np.clip(fy,-78,78))@rots(Rx,np.clip(fp,-55,60))@rots(Rz,np.clip(fr,-35,35)); H=child(np.array([0,24.,0]),rel); W['head']=out(*H)
    SRt,SLt=np.array([5.,22,0]),np.array([-5.,22,0]); ra=rots(Ry,-c['ra'][:,0])@rots(Rx,c['ra'][:,1]); la=rots(Ry,c['la'][:,0])@rots(Rx,c['la'][:,1]); A=child(SRt,ra); W['rightArm']=W['rightItem']=out(*A); fist=mv(A[0],np.array([5.5,12.9,0]))+A[1]
    if c['pl'].max()>0:                                      # the foot of the staff stays where it stands; the hand slides on the shaft
        k=c['pl']; q=np.einsum('nji,nj->ni',R0,fist-np.stack([c['px'],Z,c['pz']],1)); l=np.linalg.norm(q,axis=1); e2=np.degrees(np.arcsin(np.clip(q[:,1]/l,-1,1))); h2=np.degrees(np.arctan2(q[:,0],-q[:,2])); A0=frame(c['phi'],c['el'],0*Z)[:,:,1]; A1=q/l[:,None]; A2=A0*(1-k)[:,None]+A1*k[:,None]; A2/=np.linalg.norm(A2,axis=1)[:,None]; c=dict(c); c['el']=np.degrees(np.arcsin(np.clip(A2[:,1],-1,1))); c['phi']=np.degrees(np.unwrap(np.arctan2(A2[:,0],-A2[:,2]))); c['sl']=c['sl']*(1-k)+(l-18.4)*k
    G=R0@frame(c['phi'],c['el'],c['roll']+c['phi']); c=dict(c)
    for _ in range(3):                                           # the foot of the staff never sinks into the ground: the hand slides down the shaft instead
        yb=(fist-mv(G,np.stack([Z,c['sl']+18.4,Z],1)))[:,1]+hy*0-1.4*np.sqrt(np.clip(1-G[:,1,1]**2,0,1))+c['ty']; x=-yb; d=(np.maximum(x,0)+(np.where(x>1,x,np.where(x<-1,0,(x+1)**2/4))-np.maximum(x,0))*(1-c['pl']))/np.maximum(G[:,1,1],.35); c['sl']=c['sl']-np.minimum(d,14); c['ls']=c['ls']*1.-np.minimum(d,10)*(c['two']>0)
        if d.max()<.02: break
    lt=fist-mv(G,np.stack([Z,c['sl'],Z],1))+mv(R0,np.stack([c['tx'],c['ty'],c['tz']],1)); 
    if c['gk'].max()>0: k=c['gk'][:,None]; lt=lt*(1-k)+(mv(Rw,np.stack([c['cx'],c['cy'],c['cz']],1))+tw)*k        # leek held at a point on his chest, not by the right hand
    if c['tr'].max()>0:                                      # right hand reaches for the leek (used when the leek leads)
        p=lt+mv(G,np.stack([c['wd'],c['rs'],Z],1)); d=np.einsum('nji,nj->ni',Rw,p-(mv(Rw,SRt)+tw)); d/=np.linalg.norm(d,axis=1)[:,None]; q=np.degrees(np.arctan2(d[:,0],-d[:,2])); el=np.degrees(np.arccos(np.clip(-d[:,1],-1,1))); k=c['tr'][:,None,None]; ra=orth(ra*(1-k)+rots(Ry,-q)@rots(Rx,el)@Rz(2.9)*k); W['rightArm']=W['rightItem']=out(*child(SRt,ra))
    w=c['two']
    if w.max()>0:                                            # left hand on the leek too
        p=lt+mv(G,np.stack([-c['wd'],c['ls'],Z],1)); d=np.einsum('nji,nj->ni',Rw,p-(mv(Rw,SLt)+tw)); d/=np.linalg.norm(d,axis=1)[:,None]; hd_=-np.degrees(np.arctan2(d[:,0],-d[:,2])); el=np.degrees(np.arccos(np.clip(-d[:,1],-1,1))); aim_=rots(Ry,hd_)@rots(Rx,el)@Rz(-2.9); la=orth(la*(1-w[:,None,None])+aim_*w[:,None,None])
    W['leftArm']=out(*child(SLt,la)); W['staff']=out(G,lt); W['base']=(Bs,wt)
    for s,nm,x in(('r','rightLeg',1.9),('l','leftLeg',-1.9)):
        q=np.array([x,12.,0]); dn=np.maximum(0,-(-12-low[s]-hy))*-1; dn=np.where(c['air']>.5,0,-(hy-(-12-low[s])))*(1-c['air']); R=R0@L[s]; W[nm]=out(R,mv(R0,q+np.stack([Z,dn+c['f'+s][:,2],Z],1))+hip-mv(R,q))
    if np.abs(c['pit']).max()>.01:                               # the whole body turned about the hips (flips, falls)
        B0=Bs@R0; Qm=B0@rots(Rx,-c['pit'])@np.transpose(B0,(0,2,1)); ctr=mv(Bs,piv+hip)+wt
        for k in W:
            if k!='base': R,p=W[k]; W[k]=(Qm@R,mv(Qm,p-ctr)+ctr)
    F=dict(W=W,n=n,loop=loop,op=c['op'],tw=c['tw'],wind=c['wind'],ang=np.concatenate([[0],np.cumsum((c['ws'][1:]+c['ws'][:-1])/2/SR)])); F['lag']=lagging(W['staff'],W['base'],c['wind'],loop); return F
def orth(R):
    x=R[...,0]; x=x/np.linalg.norm(x,axis=-1,keepdims=True); y=R[...,1]; y=y-x*(x*y).sum(-1,keepdims=True); y/=np.linalg.norm(y,axis=-1,keepdims=True); return np.stack([x,y,np.cross(x,y)],-1)
TB=[((8.2,33.0,1.9),20.,2.4),((7.0,30.6,2.2),17.,2.9),((9.0,34.2,2.6),13.5,2.0)]
SWING=15.                                                       # degrees a tick: faster than this a hanging thing no longer swings, it flickers
def calm(x,loop,hz=4.,top=SWING):
    """only where x is too fast (the staff going over the top in idle_twirl): follows it closely, but never faster than top. As on Narashi's lantern"""
    if np.linalg.norm(np.diff(x,axis=0),axis=1).max()*SR<=top*1.2: return x
    w=2*math.pi*hz/20/SR/4; m=top/SR/4; p=x[0]*1.; v=p*0; o=np.empty_like(x)
    for r in range(4 if loop else 1):
        for i in range(len(x)-loop):
            for _ in range(4):
                v=v+(x[i]-p)*w*w-2*w*v; k=np.linalg.norm(v); v=v*min(1.,m/max(k,1e-9)); p=p+v
            o[i]=p
    if loop: o[-1]=o[0]
    return o
def lagging(G,base,wind,loop):
    """plumes and feathers follow late: small masses on springs. For each plume (root pitch, root roll, tip pitch, tip roll) in the staff's own frame; for the wing a small flex"""
    R,t=G; n=len(R); Rb=base[0]; o={}; back=np.einsum('nij,j->ni',Rb,np.array([0,0,1.])); dt=1/SR
    for k,(b,ln,hz) in enumerate(TB):
        root=mv(R,np.array(b,float))+t; tg=root+np.array([0,-1.,0])*ln*(1-.30*np.minimum(wind,2.2)/2)[:,None]+back*(ln*(.10+.36*wind))[:,None]; A=[]
        for f in(hz,hz*.55):
            w=2*math.pi*f/20/SR; z=.34; p=tg[0].copy(); v=np.zeros(3); q=np.zeros((n,3))
            for rep in range(3 if loop else 1):
                if rep: p=p-(tg[-1]-tg[0])
                for i in range(n-loop):                          # the last one of a loop IS the first one
                    if i and np.linalg.norm(tg[i]-tg[i-1])>30: p=p+tg[i]-tg[i-1]
                    v+=(tg[i]-p)*w*w-2*z*w*v; p=p+v; q[i]=p
            if loop: q[-1]=q[0]+tg[-1]-tg[0]
            d=np.einsum('nji,nj->ni',R,q-root); d/=np.linalg.norm(d,axis=1)[:,None]+1e-6; ax=np.degrees(np.unwrap(np.arctan2(-d[:,2],-d[:,1]))); bz=np.degrees(np.arcsin(np.clip(d[:,0],-1,1))); A.append((ax,bz))
        o['t%d'%k]=np.stack([A[0][0],A[0][1],np.clip(A[1][0]-A[0][0],-70,70),np.clip(A[1][1]-A[0][1],-50,50)],1)
    tip=mv(R,np.array([14.,58,0]))+t; w=2*math.pi*3.4/20/SR; p=tip[0].copy(); v=np.zeros(3); q=np.zeros((n,2))
    for rep in range(3 if loop else 1):
        if rep: p=p-(tip[-1]-tip[0])
        for i in range(n-loop):
            if i and np.linalg.norm(tip[i]-tip[i-1])>40: p=p+tip[i]-tip[i-1]
            v+=(tip[i]-p)*w*w-2*.3*w*v; p=p+v; e=R[i].T@(p-tip[i]); q[i]=(np.clip(e[2]*1.6,-22,22),np.clip(-e[0]*1.6,-22,22))
    if loop: q[-1]=q[0]
    o['w']=q; return {k:calm(v,loop) for k,v in o.items()}
WV=2*math.pi/20
def local(F,i0,f,t):
    """staff bones at sample i0+f"""
    g=lambda v:v[i0]*(1-f)+v[min(i0+1,len(v)-1)]*f; Z=np.zeros(3); L={'wheel':(Rz(-float(g(F['ang']))),Z)}; wd=float(g(F['wind'])); op=float(g(F['op'])); tw=float(g(F['tw'])); fx,fz=g(F['lag']['w']); nt=G('staff').nt
    for k in range(3):
        a,b,a2,b2=g(F['lag']['t%d'%k]); n=nt[k]; L[f'tail{k}_0']=(Rx(a+(2+3*wd)*math.sin(WV*t+k*1.4))@Rz(b+2*math.sin(WV*t+k)),Z)
        for i in range(1,n): L[f'tail{k}_{i}']=(Rx(a2/(n-1)*1.2+(3+6*wd)*math.sin(WV*t-i*.95+k*1.4))@Rz(b2/(n-1)*1.2+(1.5+3.5*wd)*math.sin(WV*t-i*.8+k)),Z)
    fan=(4,7,10,13,16)
    for i in range(5):
        fl=(.8+1.3*wd)*math.sin(WV*t-i*.55); u=.35+.16*(4-i); L[f'feather{i}']=(Rz(-fan[i]*op-fl+fz*u)@Rx(fx*u),Z); L[f'twin{i}']=(Rz(-fan[i]*tw-fl*(1-1.6*tw)+fz*u)@Rx(fx*u*(1-2*tw)),Z)
    L['wing']=(Ry(6*op+1.5*math.sin(WV*t)),Z); L['wing2']=(Ry(-172*tw),np.array([1.7*tw,-.6*tw,-1.4*tw])); return L
def at(F,t):
    """world frames at any tick: bone -> (R,t), and the staff's own bones"""
    x=t*SR; m=F['n']-1; x=x%m if F['loop'] else min(max(x,0),m); i=int(min(x,m-1)) if m else 0; f=x-i; W={k:(orth(R[i]*(1-f)+R[i+1]*f),p[i]*(1-f)+p[i+1]*f) for k,(R,p) in F['W'].items()}; return W,local(F,i,f,t)
def cat(cs):
    """play clips one after another (their world motion adds up)"""
    o={k:[] for k in cs[0]}; w={k:0. for k in('wx','wy','wz','wyaw')}
    for i,c in enumerate(cs):
        a=w['wyaw']; Q=Ry(a); p=np.stack([c['wx'],c['wy'],c['wz']],1)@Q.T; e=slice(None) if i==len(cs)-1 else slice(0,-1)
        for k in c:
            v=p[:,'xyz'.index(k[1])]+w[k] if k in('wx','wy','wz') else c[k]+a if k=='wyaw' else c[k]; o[k].append(v[e]); 
            if k in w: w[k]=v[-1]
    return {k:np.concatenate(v) for k,v in o.items()}
def rep(c,n,start=0):
    """a loop cut to n ticks from a start tick"""
    m=len(c['yaw'])-1; i=(np.arange(int(round(n*SR))+1)+int(round(start*SR))); o={}
    for k,v in c.items():
        o[k]=v[i%m]
        if k in('wx','wy','wz'): o[k]=o[k]+(v[-1]-v[0])*(i//m)-v[i[0]%m]-(v[-1]-v[0])*(i[0]//m)
    return o
def fade(a,b,k=6):
    """join two clips with a k-tick cross-fade (both keep playing), world motion continues"""
    m=int(k*SR); u=S1(np.arange(m+1)/m); o={}
    for c in a:
        w=u.reshape(-1,*[1]*(a[c].ndim-1)); A=a[c][-m-1:]; B=b[c][:m+1]
        if c in('wx','wy','wz','wyaw'):
            da=np.diff(A,axis=0); db=np.diff(B,axis=0); s=a[c][-m-1]+np.concatenate([[0],np.cumsum(da*(1-u[1:])+db*u[1:])]); o[c]=np.concatenate([a[c][:-m-1],s,b[c][m+1:]-b[c][m]+s[-1]])
        else: o[c]=np.concatenate([a[c][:-m-1],A*(1-w)+B*w,b[c][m+1:]])
    return o
def chain(cs,k=6):
    o=cs[0]
    for c in cs[1:]: o=fade(o,c,k)
    return o

def put(s,F,t,who='body',staff=True,shadow=True,hide=(),off=(0,0,0),yaw=None):
    """draw her and the staff at tick t"""
    W,L=at(F,t); o=np.asarray(off,float)
    if o.any(): W={k:(R,p+o) for k,(R,p) in W.items()}
    b=G(who); g=b.geo({k:W[k] for k in b.bn},s.tex,skip=hide); s.add(g); sh=[g[0]]; s.body=getattr(s,'body',0)+len(g[0])
    if staff: m=G('staff'); g=m.geo(m.world(L,W['staff']),s.tex); s.add(g); sh.append(g[0]); s.cost=getattr(s,'cost',0)+len(g[0])
    if shadow: s.shadow(np.concatenate(sh))
    return W
def pt(W,q,staff=True):
    """a point given in the staff's frame -> world"""
    R,p=W['staff']; return R@np.asarray(q,float)+p
WHEEL=np.array([0,HEAD[1]+13*HS3,-3.0]); FOOT=np.array([0,-18.4,0])
def bake(F):
    """tick frames for the model files: every bone in her own space"""
    n=int(round((F['n']-1)/SR)); o=[]; m=G('staff')
    for i in range(n+1):
        W,L=at(F,i if i<n or not F['loop'] else 0); X=dict(W); X.pop('base'); X.update(m.world(L,W['staff'])); B=W['base']; o.append({k:(B[0].T@R,B[0].T@(p-B[1])) for k,(R,p) in X.items()})
    return n,o
