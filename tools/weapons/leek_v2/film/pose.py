"""Poses. A clip is a dict of channels sampled 3 times a tick. solve() turns it into world frames for body, leek and Quaver."""
from core import *; from art import get,inst,LS
GO=1.1                                                       # he holds it a little above the bulb, so the bulb shows under his fist
from scipy.interpolate import PchipInterpolator
SR=3                                                         # samples per tick
BAR=39.; BEAT=BAR/4                                          # the hidden 39: four beats of his weapon are 39 ticks
#            hips and chest                                      head            feet (x,z,lift)              arms: heading out from the front, height (0 down, 90 level, 180 up)
BASE=dict(yaw=0,pit=0,hx=0,hz=0,up=0,air=0,lean=0,side=0,twist=0, hy=0,hp=0,hr=0, fr=(2.6,1.5,0),fl=(-2.4,-1.2,0), ra=(0,10),la=(8,6), phi=0,el=60,roll=0,sl=0, two=0,ls=-5., tx=0,ty=0,tz=0, gk=0,cx=0,cy=16,cz=-5,tr=0,rs=-3.,wd=0, wx=0,wy=0,wz=0,wyaw=0)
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
            if q in('yaw','phi','el','roll','pit'): d=d-360*np.round(d/360)
            c[q]=c[q]+w.reshape(-1,*[1]*(c[q].ndim-1))*d
    return c
def stick(c,k,P):
    """hold the leek at a point in the world (P: tick -> x,y,z) while k = 1: used when it is stuck in the ground and he moves round it"""
    t=T((len(c['yaw'])-1)/SR); b=dict(c); b['gk']=np.ones(len(t)); W=solve(b,secondary=False)['W']; R=W['body'][0]; d=np.einsum('nji,nj->ni',R,np.array([P(q) for q in t])-W['leek'][1]); w=np.array([k(q) for q in t])
    for i,a in enumerate(('cx','cy','cz')): c[a]=c[a]+w*d[:,i]
    return c
def last(c):
    return {k:v[-1:] for k,v in c.items()}
def gait(q,speed,cyc,duty=.5,lift=2.,fwd=0.):
    """one foot; q in cycles. planted: slides back exactly as fast as the ground (speed in units a tick, cyc ticks a cycle)"""
    q=np.mod(q,1); h=speed*cyc*duty/2; u=C1((q-duty)/(1-duty)); z=np.where(q<duty,-h+2*h*q/duty,h-2*h*(u*u*(3-2*u))); y=np.where(q<duty,0,lift*np.sin(np.pi*u)**1.2); return np.clip(z+fwd,-9.6,9.6),y
def rots(f,a): return np.stack([f(v) for v in a])
def frame(phi,el,roll): return rots(Ry,-phi)@rots(Rx,-(90-el))@rots(Ry,roll)
def mv(R,v): return np.einsum('nij,...j->ni' if np.ndim(v)==1 else 'nij,nj->ni',R,v)
def solve(c,secondary=True,loop=False,form='leek',Q=None,leekfix=None):
    n=len(c['yaw']); R0=rots(Ry,c['yaw']); Rw=R0@rots(Rx,-c['lean'])@rots(Rz,c['side'])@rots(Ry,c['twist']); Z=np.zeros(n); W={}
    L={}; low={}; hl=np.einsum('nji,nj->ni',R0,np.stack([c['hx'],Z,c['hz']],1))*(1-c['air'])[:,None]
    for s,x in(('r',1.9),('l',-1.9)):
        f=c['f'+s]-np.stack([hl[:,0],hl[:,2],Z],1); a=np.degrees(np.arcsin(np.clip(f[:,1]/12,-.95,.95))); b=np.degrees(np.arcsin(np.clip((f[:,0]-x)/12/np.cos(a*D),-.9,.9))); L[s]=rots(Rx,-a)@rots(Rz,b); q=np.array([[X,-12,z] for X in(-1.9,1.9) for z in(-2,2)]); low[s]=np.einsum('nij,kj->nki',L[s],q)[...,1].min(1)
    g=-12-np.minimum(low['r'],low['l']); hy=g*(1-c['air'])+c['up']; hip=np.stack([c['hx'],hy,c['hz']],1); Bs=rots(Ry,c['wyaw']); wt=np.stack([c['wx'],c['wy'],c['wz']],1)
    piv=np.array([0,12.,0]); out=lambda R,t:(Bs@R,mv(Bs,t)+wt)
    tw=piv+hip-mv(Rw,piv); W['root']=out(R0,hip); W['waist']=W['body']=out(Rw,tw)
    def child(p,r): G=Rw@r; return G,mv(Rw,p)+tw-mv(G,p)
    hd=R0@rots(Ry,-c['hy'])@rots(Rx,c['hp'])@rots(Rz,c['hr']); rel=np.einsum('nji,njk->nik',Rw,hd)
    # the neck only goes so far
    fy=np.degrees(np.arctan2(rel[:,0,2],rel[:,2,2])); fp=np.degrees(np.arcsin(np.clip(-rel[:,1,2],-1,1))); fr=np.degrees(np.arctan2(rel[:,1,0],rel[:,1,1])); rel=rots(Ry,np.clip(fy,-78,78))@rots(Rx,np.clip(fp,-55,60))@rots(Rz,np.clip(fr,-35,35)); H=child(np.array([0,24.,0]),rel); W['head']=out(*H)
    SRt,SLt=np.array([5.,22,0]),np.array([-5.,22,0]); ra=rots(Ry,-c['ra'][:,0])@rots(Rx,c['ra'][:,1]); la=rots(Ry,c['la'][:,0])@rots(Rx,c['la'][:,1]); A=child(SRt,ra); W['rightArm']=W['rightItem']=out(*A); fist=mv(A[0],np.array([6,13.,0]))+A[1]
    G=R0@frame(c['phi'],c['el'],c['roll']); lt=fist-mv(G,np.stack([Z,c['sl']*LS+GO,Z],1))+mv(R0,np.stack([c['tx'],c['ty'],c['tz']],1)); 
    if c['gk'].max()>0: k=c['gk'][:,None]; lt=lt*(1-k)+(mv(Rw,np.stack([c['cx'],c['cy'],c['cz']],1))+tw)*k        # leek held at a point on his chest, not by the right hand
    if c['tr'].max()>0:                                      # right hand reaches for the leek (used when the leek leads)
        p=lt+mv(G,np.stack([c['wd'],c['rs']*LS+GO*(1-c['gk']),Z],1)); d=np.einsum('nji,nj->ni',Rw,p-(mv(Rw,SRt)+tw)); d/=np.linalg.norm(d,axis=1)[:,None]; q=np.degrees(np.arctan2(d[:,0],-d[:,2])); el=np.degrees(np.arccos(np.clip(-d[:,1],-1,1))); k=c['tr'][:,None,None]; ra=orth(ra*(1-k)+rots(Ry,-q)@rots(Rx,el)@Rz(6.3)*k); W['rightArm']=W['rightItem']=out(*child(SRt,ra))
    w=c['two']
    if w.max()>0:                                            # left hand on the leek too
        p=lt+mv(G,np.stack([-c['wd'],c['ls']*LS+GO*(1-c['gk']),Z],1)); d=np.einsum('nji,nj->ni',Rw,p-(mv(Rw,SLt)+tw)); d/=np.linalg.norm(d,axis=1)[:,None]; hd_=-np.degrees(np.arctan2(d[:,0],-d[:,2])); el=np.degrees(np.arccos(np.clip(-d[:,1],-1,1))); aim_=rots(Ry,hd_)@rots(Rx,el)@Rz(-6.3); la=orth(la*(1-w[:,None,None])+aim_*w[:,None,None])
    W['leftArm']=out(*child(SLt,la)); W['leek']=out(G,lt); W['base']=(Bs,wt)
    for s,nm,x in(('r','rightLeg',1.9),('l','leftLeg',-1.9)):
        q=np.array([x,12.,0]); dn=np.maximum(0,-(-12-low[s]-hy))*-1; dn=np.where(c['air']>.5,0,-(hy-(-12-low[s])))*(1-c['air']); R=R0@L[s]; W[nm]=out(R,mv(R0,q+np.stack([Z,dn+c['f'+s][:,2],Z],1))+hip-mv(R,q))
    if np.abs(c['pit']).max()>.01:                               # the whole body turned about the hips (flips, falls)
        B0=Bs@R0; Qm=B0@rots(Rx,-c['pit'])@np.transpose(B0,(0,2,1)); ctr=mv(Bs,piv+hip)+wt
        for k in W:
            if k!='base': R,p=W[k]; W[k]=(Qm@R,mv(Qm,p-ctr)+ctr)
    F=dict(W=W,n=n,form=form,loop=loop); F['leaf']=flop(W['leek'],loop,sc=1. if c['wd'].max()>3 else LS) if secondary else None; F['Q']=Q(F) if Q else None; return F
def orth(R):
    x=R[...,0]; x=x/np.linalg.norm(x,axis=-1,keepdims=True); y=R[...,1]; y=y-x*(x*y).sum(-1,keepdims=True); y/=np.linalg.norm(y,axis=-1,keepdims=True); return np.stack([x,y,np.cross(x,y)],-1)
def flop(G,loop,stiff=1.,sc=1.):
    """leaves, roots and tag lag behind the leek: small masses on springs. Returns degrees (about x, about z) for each."""
    R,t=G; n=len(R); P=[('leaf0',(-3,9),5.2),('leaf1',(-2,13),4.1),('leaf2',(0,15),3.5),('leaf3',(2,12),4.5),('leaf4',(3,9),5.6),('roots',(0,-3),6.5),('tag',(2.4,-4),2.6),('halo',(0,9),3.2)]; o={}
    for nm,(x0,ln),hz in P:
        y0=dict(roots=-6.,tag=7.1).get(nm,10.1); a=np.array([x0*.4,y0,0])*sc; tip=a+np.array([x0,ln,0])*sc; ln=ln*sc; w=2*math.pi*hz/20/SR*stiff; z=.16 if nm=='tag' else .2; tg=mv(R,tip)+t; p=tg[0].copy(); v=np.zeros(3); r=np.zeros((n,2)); grav=np.array([0,-1.,0])*(.02 if nm!='tag' else .0)
        for rep in range(3 if loop else 1):
            if loop and rep: p=p+(tg[0]-tg[-1]) if np.linalg.norm(tg[0]-tg[-1])>1e-6 else p
            for i in range(n):
                if i and np.linalg.norm(tg[i]-tg[i-1])>30: p=p+tg[i]-tg[i-1]              # a jump cut or teleport, not a movement
                v+=((tg[i]-p)*w*w-2*z*w*v)+grav*w*w*4; p=p+v; d=R[i].T@(p-t[i])-tip; q=math.degrees(1)/abs(ln); r[i]=(np.clip(d[2]*q*(1 if ln>0 else -1),-46,46),np.clip(-d[0]*q*(1 if ln>0 else -1),-46,46))
        if nm=='tag' and sc!=1: r[:,0]=np.clip(r[:,0]*.7+52,32,100); r[:,1]*=.6           # small leek: the tag rests on his knuckles instead of sinking into his fist
        o[nm]=r
    return o
def at(F,t):
    """world frames at any tick (fractions allowed): bone -> (R,t)"""
    x=t*SR; m=F['n']-1; x=x%m if F['loop'] else min(max(x,0),m); i=int(min(x,m-1)) if m else 0; f=x-i; W={}
    for k,(R,p) in F['W'].items(): W[k]=(orth(R[i]*(1-f)+R[i+1]*f),p[i]*(1-f)+p[i+1]*f)
    lv={k:v[i]*(1-f)+v[i+1]*f for k,v in F['leaf'].items()} if F['leaf'] else {}
    q=None
    if F['Q'] is not None: q={k:(v[i]*(1-f)+v[i+1]*f) for k,v in F['Q'].items()}; q['R']=orth(q['R'])
    return W,lv,q
def leek_local(lv,spin=0.):
    L={}
    for k,(a,b) in lv.items(): L[k]=(Rz(b)@Rx(a)@(Ry(spin) if k=='halo' else np.eye(3)),np.zeros(3))
    return L
def quaver_local(q):
    """acting channels -> bones"""
    L={}; w=float(q['wing']); z=np.zeros(3); L['q_wing_r']=(Rz(w),z); L['q_wing_l']=(Rz(-w),z); L['q_beak']=(Rx(-float(q['beak'])*34),z); L['q_lid']=(np.eye(3),np.array([0,0,-.62*float(q['blink'])])); L['q_stem']=(Rz(float(q['fz'])*.45)@Rx(float(q['fx'])*.45),z); L['q_flag']=(Rz(float(q['fz']))@Rx(float(q['fx']))@Ry(float(q['fz'])*1.2),z); L['q_body']=(Ry(-float(q['by']))@Rx(float(q['bp']))@Rz(float(q['br'])),np.array([0,float(q['bh']),0])); s=float(q['step']); L['q_foot_r']=(Rx(q['tuck']*60),np.array([0,max(0,s)+q['tuck']*.6,0])); L['q_foot_l']=(Rx(q['tuck']*60),np.array([0,max(0,-s)+q['tuck']*.6,0])); L['q_halo']=(Rz(-float(q['fz'])*.4)@Rx(-float(q['fx'])*.4),z); return L
def anchor(F,name):
    W=F['W']; R0,t0=W['base']; up=np.array([0,1.,0]); k,_,a=name.partition(':'); z=1. if F.get('fp') else LS
    if k=='leek':                                            # standing on the stalk like on a branch, at a units from the hand
        R,t=W['leek']; ax=R[...,1]; u=up-ax*ax[:,1:2]; l=np.linalg.norm(u,axis=1)[:,None]; u=np.where(l>.25,u/np.maximum(l,1e-6),-R[...,2]); return t+ax*float(a)*z+u*1.8*z
    if k=='tip': R,t=W['leek']; return t+mv(R,np.array([float(a or 0),30.5,-1.])*z)
    if k=='hang': R,t=W['leek']; return t+mv(R,np.array([0,30.5*z+3.2,-1.]))              # holding on to the last leaf
    if k=='bulb': R,t=W['leek']; return t+mv(R,np.array([0,-6.6,0])*z)+[0,1.5*z,0]
    if k=='head': R,t=W['head']; return mv(R,np.array([float(a or 0),33.4,0]))+t
    if k in('rsh','lsh'): R,t=W['body']; return mv(R,np.array([6.2 if k=='rsh' else -6.2,24.,0]))+t
    p=np.array([float(v) for v in a.split(',')])
    if k=='pt': return mv(R0@rots(lambda y:np.eye(3),np.zeros(len(R0))),p)+t0       # beside him, moving with him
    if k=='abs': return np.repeat([p],len(R0),0)
    if k=='orb':                                             # circles him: radius, height, ticks a turn, phase
        n=len(R0); i=np.arange(n)/SR; a=2*math.pi*(i/p[2]+p[3]); q=np.stack([np.sin(a)*p[0],p[1]+1.6*np.sin(a*2+1),-np.cos(a)*p[0]],1); return mv(R0,q)+t0
    raise KeyError(name)
def quaver(start,moves=(),face=((0,0),),fly=(),sing=(),blink=None,K=None,stiff=1.,beat=0.,seed=0):
    """Quaver's part. moves: (tick, anchor, ticks, arc height); face: (tick, heading: 0 = ahead, + right); fly/sing: (from,to); K: extra keys {channel:[(tick,value)]}"""
    def make(F):
        n=F['n']; t=np.arange(n)/SR; P=anchor(F,start); air=np.zeros(n)
        for t0,a,d,h in moves:
            u=C1((t-t0)/d); e=u*u*(3-2*u); P=P*(1-e)[:,None]+anchor(F,a)*e[:,None]+np.stack([0*t,h*np.sin(np.pi*u),0*t],1); air=np.maximum(air,(u>0)&(u<1))
        for a,b in fly: air=np.maximum(air,(t>=a)&(t<=b))
        for nm,a0 in [(start,-1e9)]+[(m[1],m[0]) for m in moves]:
            if nm[:3] in('orb','pt:','abs'): e=min([m[0] for m in moves if m[0]>a0] or [1e9]); air=np.maximum(air,(t>=a0)&(t<=e))
        air=np.convolve(np.pad(air,3,'edge'),np.ones(7)/7,'valid'); R0=F['W']['base'][0]; Y=PchipInterpolator([f[0] for f in face],[f[1] for f in face])(np.clip(t,face[0][0],face[-1][0])) if len(face)>1 else np.full(n,float(face[0][1])); kk=lambda c,d=0.:np.interp(t,[a for a,_ in K[c]],[b for _,b in K[c]]) if K and c in K else np.full(n,float(d))
        P=P+np.stack([0*t,.55*np.sin(t*.9+seed)*air,0*t],1); bob=np.abs(np.sin(np.pi*(t/BEAT)))**.7*beat*(1-air)
        # tilt from acceleration; flag trails
        def spring(hz,z,g):
            p=P[0].copy(); v=np.zeros(3); w=2*math.pi*hz/20/SR; o=np.zeros((n,3))
            for rep in range(2 if F['loop'] else 1):
                for i in range(n):
                    if i and np.linalg.norm(P[i]-P[i-1])>30: p=p+P[i]-P[i-1]
                    v+=(P[i]-p)*w*w-2*z*w*v; p=p+v; o[i]=p-P[i]
            Rq=R0@rots(Ry,-Y); return np.einsum('nji,nj->ni',Rq,o)*g
        a=spring(2.2,.5,5.); b=spring(1.7,.28,9.); flap=np.where(np.arange(n)//2%4<2,62,-24)*1.; flap=np.convolve(np.pad(flap,1,'edge'),[.25,.5,.25],'valid'); wing=air*flap+(1-air)*(6+10*bob)+kk('wing')*(np.cos(t*2.6)*.5+.5)
        bl=np.zeros(n); r=np.random.default_rng(seed+11); q=r.uniform(8,30)
        while q<n/SR: bl=np.maximum(bl,np.interp(t,[q,q+.7,q+1.6,q+2.6],[0,1,1,0])); q+=r.uniform(22,55)*(1 if r.random()>.2 else .12)
        bl=np.maximum(bl,kk('blink')); bk=np.zeros(n)
        for s,e in sing: bk=np.maximum(bk,((t>=s)&(t<=e))*np.abs(np.sin(np.pi*t/BEAT*2)))
        return dict(P=P,R=R0@rots(Ry,-Y),wing=wing,beak=np.maximum(bk,kk('beak')),blink=bl,fx=np.clip(-b[:,2],-55,55)+kk('fx')+6*np.sin(t*.31+seed),fz=np.clip(b[:,0],-50,50)+kk('fz')-8*bob+5*np.sin(t*.23+1),bp=np.clip(a[:,2]*-1,-32,32)+kk('bp'),br=np.clip(a[:,0]*1.,-30,30)+kk('br')+7*np.sin(np.pi*t/BEAT)*beat*(1-air),by=kk('by'),bh=bob*.75+kk('bh'),step=.9*np.sin(np.pi*t/BEAT)*beat*(1-air)+kk('step'),tuck=air*.8,vis=kk('vis',1),size=kk('size',1.))
    return make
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
# ---------------------------------------------------------------- the hologram round the Aura leek (Kyle, 2026-12-24: 50 % bigger, subtle, third person only)
HS=1.5
def flick(t,on): return 1. if (int(t*1.5)*7+3)%5 not in((0,2) if on else (1,)) else .25
def holo(s,F,t,real,al=1.,hs=HS,lag=.8):
    """a see-through copy of the leek about its own middle. It follows a moment late; fine lines run along it and one bright band climbs it every bar"""
    if al<=.02: return
    m=get('aura'); W,lv,_=at(F,t-lag if F['loop'] else max(0,t-lag)); Wn=at(F,t)[0]; Rb,pb=Wn['base']; R0,p0=W['base']; M=Rb@R0.T; R,p=W['leek']; R=M@R; p=M@(p-p0)+pb; c=np.array([0,4.6,0])
    g=m.geo(m.world(leek_local({k:v*1.12 for k,v in lv.items() if k in m.bones}),(R,np.zeros(3))),s.tex,.75,skip=('roots','halo')); g=((g[0]*hs+p+R@c*(1-hs)).astype(F32),*g[1:])
    k=np.array([m.bn[b] not in('roots','halo') for b in m.B]); y=(m.Q[k][...,1]+4.2)/20.2*256; Y=np.arange(256)/256*20.2; T_=s.time; q=.34*(1+.12*math.sin(2*math.pi*T_/39))*np.where(((Y-T_*.11)%1.25)<.32,1.5,1.); b=(T_%39)/39*30-4; q=q+.30*np.clip(1-np.abs(Y-b)/1.7,0,1); tx=np.zeros((1,256,4),np.uint8); rm=np.interp(Y-4.2,[-3.5,2.5],[.35,1]); tx[0,:,0]=(np.clip(q*rm,0,1)*255); tx[0,:,1]=rm*255; tx[0,:,3]=255; s.__dict__.setdefault('keep',[]).append(tx)
    pat=(g[0],g[1],np.stack([y,np.full_like(y,.5)],-1).astype(F32),np.full(len(y),s.tex.add(tx),np.int32),1.); s.holo.append((g,pat,real,al))
# ---------------------------------------------------------------- putting him in a picture
def put(s,F,t,form=None,frame=0,spin=None,hide=(),leek=True,quav=True,shadow=True,glow=None,flash=None,hal=1.,hs=HS):
    """draw him, his leek and Quaver at tick t"""
    W,lv,q=at(F,t); form=form or F['form']; b=get('body'); g=b.geo({k:W[k] for k in b.bn},s.tex,0.,skip=hide); s.add(g); sh=[g[0]]
    if leek:
        m=get(form); WL=m.world(leek_local({k:v for k,v in lv.items() if k in m.bones},(t*9 if spin is None else spin)),W['leek']); g=m.geo(WL,s.tex,(.55 if form=='aura' else 0.) if glow is None else glow)
        if flash: g=(g[0],g[1],np.zeros_like(g[2])+[PI[flash]+.5,.5],np.zeros_like(g[3]),1.)
        s.add(g); sh.append(g[0])
        if form=='aura' and not F.get('fp'): holo(s,F,t,[g],hal,hs)
    if q is not None and quav and q['vis']>.5: g=qgeo(s,q,form); s.add(g); sh.append(g[0])
    if shadow: s.shadow(np.concatenate(sh))
    return W,lv,q
def qgeo(s,q,form='leek',big=1.25,flash=None):
    m=get('angel' if form=='aura' else 'quaver'); g=m.geo(m.world(quaver_local(q),(q['R'],np.zeros(3))),s.tex,.35 if form=='aura' else .12); return (g[0]*big*float(q['size'])+q['P'].astype(F32),*g[1:])
def bake_frames(F,form):
    """tick frames for the .bbmodel"""
    m=get(form); mq=get('angel' if form=='aura' else 'quaver'); n=int(round((F['n']-1)/SR)); o=[]
    for i in range(n+1):
        W,lv,q=at(F,i if i<n or not F['loop'] else 0); X=dict(W); X.pop('base'); X.update(m.world(leek_local({k:v for k,v in lv.items() if k in m.bones},0 if form=='leek' else 0),W['leek']))
        if q is not None: X.update(mq.world(quaver_local(q),(q['R'],q['P']-np.array([0,400.,0])*(q['vis']<.5))))         # not on stage yet: parked far below
        B=W['base']; X={k:(B[0].T@R,B[0].T@(p-B[1])) for k,(R,p) in X.items()}; o.append(X)
    return n,o
