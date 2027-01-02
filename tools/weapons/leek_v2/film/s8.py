"""Skill 8 (ducky's feedback 2, 2027-01-02): the Shift stance in both modes and the guard of Aura Mode.
The stance: side-on, low, leek at the left hip like a sheathed blade, leaves behind him. Slash-throw = Leek Pearl; backwards shot =
Note Bullets fired behind him. The guard: leek level in front of him in both hands.
New against s1..s7: feet are given in the world (not turned with the hips), 'dk' sinks the hips, 'sp' splays the knees.
Java (our mod) bends the knees; Bedrock has one-piece legs: narrower, and the upper body sinks into them like vanilla's sneaking."""
from film import *; import art
from s1 import LR,AR,leek_ready,aura_ready,qleek,qaura,leek_walk,aura_walk
BASE.update(dk=0.,sp=0.,rg=0.,kr=6.,kl=-50.)                           # kr, kl: where the knee and the toes of each leg point (0 ahead, + right), as far as sp = 1
def wf(P):
    """feet of an old pose (turned with the hips) as places in the world"""
    P=dict(P); a=Ry(P.get('yaw',0))
    for k in('fr','fl'):
        if k in P: q=a@np.array([P[k][0],0,P[k][1]]); P[k]=(q[0],q[2],P[k][2])
    return P
def unw(c):
    """world feet -> the solver's"""
    R=rots(Ry,-c['yaw'])
    for k in('fr','fl'): q=mv(R,np.stack([c[k][:,0],0*c[k][:,0],c[k][:,1]],1)); c[k]=np.stack([q[:,0],q[:,2],c[k][:,2]],1)
    return c
LRw,ARw=wf(LR),wf(AR)
W8=lambda n,K,b=None:unw(keys(n,K,b or LRw))
# ---------------------------------------------------------------- the poses
S=dict(rg=1,yaw=62,lean=8.5,side=-6,twist=6,hx=0,hz=-.9,hy=58,hp=2,hr=0,fr=(1.9,-8.3,0),fl=(-2.6,6.3,0),up=0,dk=2.35,sp=1,gk=1,cx=-1.2,cy=14.6,cz=-5.6,phi=-112,el=-12,roll=0,sl=0,two=1,ls=3.5,tr=1,rs=-3.,wd=0,ra=(-30,50),la=(10,40))
G=dict(rg=1,yaw=40,lean=5,side=-4,twist=-14,hx=0,hz=-.6,hy=37,hp=-3,hr=0,fr=(2.2,-6.,0),fl=(-2.7,4.8,0),up=0,dk=1.3,sp=1,gk=1,cx=5.2,cy=24.,cz=-9.2,phi=-50,el=7,roll=90,sl=0,two=1,ls=17.,tr=1,rs=0.,wd=0,ra=(0,95),la=(0,95))
GL=dict(G,yaw=48,twist=-20,lean=7,side=-5,hy=45,hp=3,fr=S['fr'],fl=S['fl'],dk=3.,cy=25.4,phi=-42,el=9)
# ---------------------------------------------------------------- solving: knees, or one-piece legs that the body sinks into
TH,SH,AN=6.,6.,3.                                                    # thigh, shin with the foot in one line (Kyle: no kink at the shoe), height of the shoe
def yawto(v): return np.stack([np.sin(v*D),0*v,-np.cos(v*D)],1)
def leg_(j,c_,p):
    """thigh and shin from hip j to ankle c_, knee towards p"""
    d=c_-j; L=np.linalg.norm(d,axis=1); e=d/L[:,None]; L=np.clip(L,TH-SH+.05,TH+SH-.002); a=(TH*TH-SH*SH+L*L)/(2*L); p=p-e*(p*e).sum(1)[:,None]; p/=np.linalg.norm(p,axis=1)[:,None]
    K=j+e*a[:,None]+p*np.sqrt(np.maximum(0,TH*TH-a*a))[:,None]; A=j+e*L[:,None]
    def fr_(a,b,l): y=(a-b)/l; z=-p-y*(-p*y).sum(1)[:,None]; z/=np.linalg.norm(z,axis=1)[:,None]; return np.stack([np.cross(y,z),y,z],-1)
    return K,A,fr_(j,K,TH),fr_(K,A,SH)
def solve8(c,form='leek',Q=None,loop=False,knees=True):
    c=dict(c); n=len(c['yaw']); R0=rots(Ry,c['yaw'])
    rg=c['rg']; k=1-.24*(c['sp'] if not knees else rg)[:,None]; c['fr']=c['fr']*np.hstack([k,k,k*0+1]); c['fl']=c['fl']*np.hstack([k,k,k*0+1])
    F=solve(c,True,loop,form,None); W=F['W']; d=c['dk']*1.; Bs,wt=W['base']; legs=[]; air=c['air'].max()>.5
    for s,nm,x in(('r','right',1.9),('l','left',-1.9)):
        j=mv(W['root'][0],np.array([x,12.,0]))+W['root'][1]; f=c['f'+s]; P=mv(Bs@R0,np.stack([f[:,0],0*d,f[:,1]],1))+wt; P[:,1]+=f[:,2]; w=c['sp']; p=mv(Bs,yawto((1-w)*(-c['yaw']+7*np.sign(x))+w*c['k'+s])); legs.append([nm,x,j,P,p,f[:,2]])
        if knees and not air: h=np.hypot(P[:,0]-j[:,0],P[:,2]-j[:,2]); top=P[:,1]+np.sqrt(np.maximum(1.,(TH+SH-.03)**2-h*h)); d=np.maximum(d,(j[:,1]-top)*(1-rg))           # never lifted off a foot: the hips come down as far as the longer leg asks
    k=4; q=np.pad(d-c['dk'],2*k,'wrap' if loop else 'edge'); q=np.array([q[i-k:i+k+1].max() for i in range(k,len(q)-k)]); w=np.hanning(2*k+3)[1:-1]; d=c['dk']+np.convolve(q,w/w.sum(),'valid')       # eased, and never less than asked
    F['dk']=d; dn=np.stack([0*d,-d,0*d],1)
    for k in('root','waist','body','head','rightArm','rightItem','leftArm','leek'): W[k]=(W[k][0],W[k][1]+dn)
    for nm,x,j,P,p,lift in legs:
        if air: W[nm+'Shin']=W[nm+'Foot']=W[nm+'Leg']; continue
        if not knees:                                       # one piece: it stands on its edge like any leg there, turned the way its own toes point
            T=P.copy()
            for it in range(3): y=(j-T)/np.linalg.norm(j-T,axis=1)[:,None]; z=-p-y*(-p*y).sum(1)[:,None]; z/=np.linalg.norm(z,axis=1)[:,None]; R=np.stack([np.cross(y,z),y,z],-1); q=np.array([[X,0.,Z] for X in(-2,2) for Z in(-2,2)]); T[:,1]-=(np.einsum('nij,kj->nki',R,q)+T[:,None])[...,1].min(1)-P[:,1]
            W[nm+'Leg']=W[nm+'Shin']=W[nm+'Foot']=(R,T-mv(R,np.array([x,0.,0]))); F.setdefault('tilt',{})[nm]=np.degrees(np.arccos(np.clip(R[:,1,1],-1,1))); continue
        j0=j+dn*(1-rg)[:,None]; T=P.copy(); x4=np.array([[X,0.,Z] for X in(-2,2) for Z in(-2,2)])      # rg = 1: Kyle's choice, the stance of Bedrock: straight legs whose tops go up into the body
        st=(rg*(1-S1(lift/1.1)))[:,None]                    # straight while it stands; the knee only gives while the foot is in the air
        for it in range(4):                                 # it stands on the edge of its sole, like any leg in the game
            v=j0-T; L=np.linalg.norm(v,axis=1)[:,None]; M=TH+SH-.002; j=T+v*((1-st)*np.minimum(1,M/L)+st*M/L); K,A,Rt,Rs=leg_(j,T,p); T[:,1]-=(np.einsum('nij,kj->nki',Rs,x4)+A[:,None])[...,1].min(1)-P[:,1]
        W[nm+'Leg']=(Rt,j-mv(Rt,np.array([x,12.,0]))); W[nm+'Shin']=W[nm+'Foot']=(Rs,K-mv(Rs,np.array([x,6.,0])))
        F.setdefault('tilt',{})[nm]=np.degrees(np.arccos(np.clip(Rs[:,1,1],-1,1))); F.setdefault('short',{})[nm]=np.linalg.norm((A-P)[:,[0,2]],axis=1); F.setdefault('bend',{})[nm]=np.degrees(np.arccos(np.clip((Rt[:,:,1]*Rs[:,:,1]).sum(1),-1,1)))
    F['leaf']=flop(W['leek'],loop,sc=LS); F['Q']=Q(F) if Q else None; return F
def body8():
    """the stand-in with legs of three parts: thigh, shin, shoe. Where two parts meet they share their corners, as the mod draws it"""
    o=art.body(); m=Model('standin8',128); m.bones={k:v for k,v in o.bones.items()}; m.at=o.at
    for s,x in(('right',1.9),('left',-1.9)): m.bones[s+'Shin']=(s+'Leg',np.array([x,6.,0])); m.bones[s+'Foot']=(s+'Shin',np.array([x,AN,0]))
    for b in o.boxes:
        if 'Leg' not in b['bone']: m.boxes.append(b); continue
        for nm,y0,y1 in(('Leg',6.,12.),('Shin',AN,6.),('Foot',0.,AN)):
            a_,b_=b['a'].copy(),b['b'].copy(); a_[1]=max(a_[1],y0) if y0 else a_[1]; b_[1]=min(b_[1],y1) if y1<12 else b_[1]; F={}
            for f,(u0,v0,u1,v1) in b['faces'].items():
                if f=='up' and y1<12 or f=='down' and y0>0: continue
                F[f]=(u0,v0,u1,v1) if f in('up','down') else (u0,v0+12-y1,u1,v0+12-y0)
            m.boxes.append(dict(bone=b['bone'].replace('Leg',nm),a=a_,b=b_,faces=F))
    m.ready(); J=[]; bi={n:i for i,n in enumerate(m.bn)}
    for s in('right','left'):
        for up,lo,y in(('Leg','Shin',6.),('Shin','Foot',AN)): k=np.isin(m.B,[bi[s+up],bi[s+lo]])[:,None]&(np.abs(m.Q[...,1]-y)<1e-3); J.append((s+up,s+lo,k))
    g0=m.geo
    def geo(W,*a,**kw):
        g=g0(W,*a,**kw)
        if kw.get('skip') or kw.get('only'): return g
        v=g[0]
        for up,lo,k in J: q=m.Q[k]; v[k]=(q@W[up][0].T+W[up][1]+q@W[lo][0].T+W[lo][1])/2
        return g
    m.geo=geo; return m
art._C['body']=body8()
def still(P,n=6): return W8(n,{0:P},P)
def add(c,**k):
    for q,v in k.items(): c[q]=c[q]+v
    return c
def sway(c,t,T_,a=1.):
    """a low, slow breath: ribs and shoulders, then the leek a moment later; the hips hardly move"""
    w=2*np.pi*t/T_; c['lean']+=a*1.1*np.sin(w); c['dk']+=a*.16*np.sin(w-.5); c['cy']+=a*.22*np.sin(w-.7); c['el']+=a*1.3*np.sin(w-1.1); c['hp']-=a*.9*np.sin(w-.3); return c
# ---------------------------------------------------------------- the stance
def st_in(n,P0,ready,loop):
    """the leek swings round in front of him to the left hip while the right foot steps through; it clicks home a moment after his weight is down"""
    L=P0 is LRw; M=dict(hy=34,hp=-2,la=(20,60),gk=0,two=0,tr=0)
    K={0:P0,1.2:dict(up=.25,dk=.0,yaw=P0['yaw']-5,ra=(P0['ra'][0]+8,P0['ra'][1]+10),lean=-2,fr=(P0['fr'][0],P0['fr'][1],.5)),
       3.4:{**M,'yaw':14,'twist':10,'lean':8,'side':-5,'dk':1.3,'ra':(6,70),'phi':22,'el':20 if L else 8,'roll':20,'fr':(3.,-3.2,1.8),'fl':(-2.,2.2,.5),'sp':.75,'up':0,'hx':.2,'hz':-.4},
       5.4:dict(gk=1,tr=1,two=.8,rg=1,yaw=50,twist=14,lean=11,side=-7,dk=2.19,hy=52,phi=-62,el=4,roll=0,cx=-.2,cy=16.4,cz=-7.4,ls=4.5,rs=-3,fr=(1.9,-8.4,.3),fl=(-2.5,6.,.5),sp=1),
       6.6:{**S,'dk':2.91,'lean':11.5,'cx':-2.2,'cy':14.0,'cz':-5.0,'phi':-118,'el':-16,'hp':-1},8.2:{**S,'dk':2.23,'lean':8,'cx':-1.0},n:S}
    return pin(W8(n,K,P0),ready,loop,1.5,3)
def leek_in(n=10): return st_in(n,LRw,leek_ready(),leek_st())
def aura_in(n=10): return st_in(n,ARw,aura_ready(),aura_st())
THUMB=lambda t,a,b:np.interp(t,[a,a+5,b,b+1.1,b+2.4,b+4],[0,1,1,-.25,.08,0])          # the blade a thumb's width out of the sheath, and home with a click
def leek_st(n=156):
    """low and patient. He thumbs the leek out an inch and clicks it home; Quaver leans over the brow to look at him upside down, and he looks up"""
    c=W8(n,{0:S},S); t=T(n); sway(c,t,39); w=2*np.pi*t/n; c['hx']+=.35*np.sin(w); k=THUMB(t,34,58); R=frame(np.array([S['phi']]),np.array([S['el']]),np.array([0.]))[0]; d=Ry(-S['twist'])@R@np.array([0,-1.5,0]); c['cx']+=k*d[0]; c['cy']+=k*d[1]; c['cz']+=k*d[2]; c['hy']+=-13*np.interp(t,[30,36,58,63],[0,1,1,0])*1.; c['hp']-=9*S1((t-30)/6)*S1((66-t)/7); c['dk']+=.25*np.exp(-((t-59.5)/1.6)**2)
    u=S1((t-100)/8)*S1((134-t)/9); c['hp']+=15*u; c['lean']-=3*u; c['hr']+=4*u*np.sin((t-100)*.22); return c
def qst(**k): return quaver('head:0',K=dict(bp=[(0,0),(30,0),(37,14),(56,14),(59,-10),(63,0),(94,0),(101,38),(130,38),(137,0)],fz=[(94,0),(101,0)],blink=[(106,0),(107,1),(108,0),(118,0),(119,1),(120,0)],bh=[(58,0),(59.5,1.3),(61,0)],wing=[(57,0),(59,55),(62,0),(97,0),(100,40),(104,15),(128,15),(133,40),(137,0)]),sing=[(70,88)],beat=.25,**k)
def aura_st(n=156):
    """so still that only the light moves. One long breath; the eyes go left and back; the back foot finds a better place"""
    c=W8(n,{0:S},S); t=T(n); sway(c,t,78,1.25); w=2*np.pi*t/n; c['hx']+=.3*np.sin(w+1); u=S1((t-44)/9)*S1((78-t)/8); c['hy']-=24*u; c['hr']-=3*u; c['twist']-=2*u
    v=S1((t-98)/6)*S1((126-t)/10); c['dk']+=.45*v; c['lean']+=3*v; c['el']-=3*v; c['cx']-=.3*v; P=W8(n,{0:S,98:dict(fl=S['fl']),101:dict(fl=(-3.,7.0,.9)),104:dict(fl=(-3.1,7.2,0)),136:dict(fl=(-3.1,7.2,0)),141:dict(fl=(-2.8,6.8,.5)),145:dict(fl=S['fl']),156:dict(fl=S['fl'])},S); c['fl']=P['fl']; return c
SP8=1.036                                                          # sneaking: 0.3 of walking, in units a tick
def st_walk(n=39,cyc=BEAT):
    """suri-ashi: the feet slide, the hips stay on one height, the front foot stays in front"""
    c=keys(n,{0:{**S,'dk':2.07,'hz':-.2}},S); t=T(n); w=2*np.pi*t/cyc
    for s,x,z0,o in(('fr',1.9,-5.3,0.),('fl',-2.6,4.5,.5)): z,y=gait(t/cyc+o,SP8,cyc,.56,.6); c[s]=np.stack([x+0*t,z+z0,y],1)
    c['twist']+=1.8*np.sin(w+.6); c['hx']+=.3*np.sin(w); c['side']+=.8*np.sin(w-.4); c['el']+=1.3*np.sin(w-1.); c['cy']+=.2*np.sin(2*w-.8); c['hp']-=.8*np.cos(2*w); c['wz']=-SP8*t; c=unw(c); c['dk']=(lambda W:(W['root'][0]@np.array([0,12.,0])+W['root'][1])[:,1])(solve(c,False)['W'])-9.45; return c                 # one height, whatever the feet do
def st_out(n,P1,ready,loop):
    """up again: the leek comes out past the hip, one turn of the wrist, and his feet close"""
    L=P1 is LRw; K={0:S,1.4:dict(dk=2.59,lean=10.5),2.6:dict(fr=(1.9,-5.,1.1),fl=(-1.8,5.4,.4),dk=3.),4.2:dict(gk=0,two=0,tr=0,yaw=18,twist=-4,lean=3,side=-2,dk=1.3,ra=(0,72),la=(20,40),phi=14,el=34,roll=40,hy=24,hp=4,fr=(3.,-1.2,1.3),fl=(-2.1,2.2,.3),sp=.7),
      7:{**P1,'up':.4,'lean':P1['lean']-3,'dk':0,'el':P1['el']+(26 if L else 14),'phi':P1['phi']-14,'fr':(P1['fr'][0],P1['fr'][1],.3)},n:P1}
    return pin(W8(n,K,S),loop,ready,2,3)
def leek_out(n=11): return st_out(n,LRw,leek_ready(),leek_st())
def aura_out(n=11): return st_out(n,ARw,aura_ready(),aura_st())
# ---------------------------------------------------------------- slash-throw
REL=1.7                                                             # the leek leaves his hand
def throw(n=18):
    """everything he has coiled up goes at once: hips, chest, arm. One flat cut from the left hip, the leek leaves as it points ahead; he slides after it on the front foot"""
    F_=dict(gk=0,two=0,tr=0)
    K={0:dict(S,kl=-50),.7:dict(yaw=40,twist=14,lean=12,side=-9,dk=2.75,gk=.5,two=.2,tr=.6,phi=-66,el=-4,cx=1,cz=-8,hy=40,fr=(1.9,-9.,.9)),
       REL:{**F_,'yaw':2,'twist':-6,'lean':19,'side':-3,'dk':2.19,'ra':(-4,88),'phi':0,'el':2,'roll':0,'hy':4,'hp':8,'la':(44,34),'fr':(1.9,-9.6,1.1),'fl':(-2.6,6.2,0),'sp':1,'kl':-38},
       3.0:{**F_,'yaw':-26,'twist':-30,'lean':20,'side':3,'dk':2.35,'ra':(66,88),'phi':96,'el':4,'hy':-22,'hp':7,'la':(70,52),'fr':(2.,-9.2,0),'fl':(-2.8,5.4,.5),'hz':-1.9,'sp':1,'kl':-24},
       4.6:dict(yaw=-32,twist=-38,lean=19,dk=2.51,ra=(98,82),phi=120,la=(78,62),hz=-2.1,hy=-29,kl=-20,fl=(-2.9,4.9,0)),8:dict(yaw=-28,twist=-30,lean=16,dk=2.35,ra=(90,72),la=(70,52),hz=-1.7,hy=-25,hp=6,fr=(2.,-8.4,0),fl=(-2.9,4.9,0),kl=-20),
       12.5:dict(yaw=10,twist=0,lean=6,side=-2,dk=2.6,ra=(20,38),la=(-18,136),hy=12,hp=12,hz=-.6,fr=(2.4,-6.6,0),fl=(-2.9,4.9,0),kl=-36),n:dict(yaw=14,twist=0,lean=3,side=-2,dk=2.3,ra=(10,28),la=(-24,146),hy=14,hp=14,hz=-.4,sp=.9)}
    c=W8(n,K,S); t=T(n); c['wz']=-13*(1-np.exp(-np.maximum(0,t-.4)/2.6)); return pin(c,leek_st(),None,.7)
# ---------------------------------------------------------------- the shot behind him
B=dict(S,yaw=70,twist=14,lean=11,side=-9,cx=-.2,cy=15.2,cz=-6.2,phi=-103,el=0,hy=62,dk=2.51,hz=-1.0,fr=(1.9,-8.5,0),fl=(-2.6,6.1,0))
def kick(c,t,shots,a=1.):
    """each shot: the leek jumps towards him, elbows and chest close round it, the hips go forward under him and come back"""
    for i,s in enumerate(shots):
        u=t-s; h=a*np.where(u>=0,np.exp(-u/1.5),0)*S1(u/1.15)*1.25; R=1. if i%2 else -1.
        c['cz']-=.4*h; c['cx']+=3.4*h; c['cy']+=.9*h; c['el']+=11*h; c['phi']+=4*R*h; c['twist']+=9*h; c['lean']+=6*h; c['side']-=7*h; c['hz']-=1.3*h; c['dk']-=.2*h; c['hp']-=11*h; c['hr']+=5*R*h
    return c
def back(n=11):
    """one click. He holds the aimed pose long enough for the next click, so a row of them runs without a jump"""
    c=W8(n,{0:S,1:B,5.5:B,8.6:{**S,'dk':2.55},n:S},S); kick(c,T(n),[0]); return pin(c,leek_st(),leek_st(),.4,3)
def volley_back(shots,n):
    c=W8(n,{0:S,shots[0]:S,shots[0]+1:B,shots[-1]+5:B,shots[-1]+8.5:{**S,'dk':2.55},shots[-1]+11:S,n:S},S); return kick(c,T(n),shots)
# ---------------------------------------------------------------- the guard
def g_up(n=7):
    """from low behind him, up and over: the left palm slaps the leaves into place, and he leans into it"""
    K={0:ARw,.5:dict(fr=ARw['fr'],fl=ARw['fl']),1.9:dict(fl=(-2.8,.6,1.)),1.6:dict(yaw=-6,twist=-4,ra=(36,64),phi=60,el=20,roll=92,lean=2,la=(20,60),fr=(3.8,.4,1.8),dk=.6,hy=10,gk=0),3.1:{**G,'gk':.9,'tr':.9,'two':.75,'cy':26.2,'cz':-8.2,'el':16,'phi':-36,'dk':1.2,'fr':(1.9,-5.4,.5),'lean':0,'ls':15},
       4.3:{**G,'cz':-10.8,'cy':23.6,'lean':9,'dk':2.3,'hp':-6},n:G}
    return pin(W8(n,K,ARw),aura_ready(),g_hold(),1.2,2)
def g_hold(n=78):
    """leaning into it. His arms work a little, his eyes stay over the edge"""
    c=W8(n,{0:G},G); t=T(n); sway(c,t,39,.8); w=2*np.pi*t/n; c['hx']+=.4*np.sin(w); c['cz']+=.3*np.sin(w*2-.9); c['phi']+=1.6*np.sin(w+.5); c['roll']+=3*np.sin(w-.4); c['hy']+=3*np.sin(w-1.); return c
def jolt(c,t,s,a=1.):
    """a blow lands on the leek: arms fold, chin down, he gives half a step and pushes back"""
    u=t-s; h=a*np.where(u>=0,np.exp(-u/1.7)*np.cos(np.clip(u,0,6)*.62),0)*S1(u/.95)*1.15; c['cz']+=3.2*h; c['cy']-=.9*h; c['el']+=9*h; c['roll']+=16*h; c['phi']-=5*h; c['lean']-=11*h; c['twist']+=5*h; c['hz']+=1.9*h; c['dk']+=.9*np.abs(h); c['hp']-=9*h; c['hr']+=4*h; c['two']=np.clip(c['two'],0,1); return c
def g_hit(n=10): c=W8(n,{0:G},G); return pin(jolt(c,T(n),0),None,g_hold(),0,3)
def g_down(n=9):
    K={0:G,1.3:{**G,'cz':-10.2,'lean':7},3.6:dict(gk=0,two=0,tr=0,yaw=8,twist=-10,ra=(40,78),phi=54,el=26,roll=94,la=(30,60),lean=1,side=-1,dk=.8,hy=20,fr=(3.6,0,1.5),fl=(-2.4,-1.4,.2),sp=.5),6.4:{**ARw,'el':-26,'phi':112,'lean':7,'dk':.3},n:ARw}
    return pin(W8(n,K,G),g_hold(),aura_ready(),1,3)
def gl_hold(n=78):
    c=W8(n,{0:GL},GL); t=T(n); sway(c,t,39,.7); w=2*np.pi*t/n; c['hx']+=.3*np.sin(w); c['cz']+=.25*np.sin(w*2-.9); c['roll']+=3*np.sin(w-.4); c['hy']+=3*np.sin(w-1.); return c
def gl_hit(n=10): c=W8(n,{0:GL},GL); return pin(jolt(c,T(n),0,.85),None,gl_hold(),0,3)
def sink(a,b,la,lb,n=7):
    """guard, standing <-> crouching: the leek stays where it is, he goes down (or up) behind it"""
    m={k:(np.asarray(a[k],float)+np.asarray(b[k],float))/2 if k not in('fr','fl') else tuple((np.asarray(a[k])+np.asarray(b[k]))/2+[0,0,.5]) for k in a}; d=b['dk']>a['dk']; return pin(W8(n,{0:a,2.4:m,4.6:{**b,'dk':b['dk']+(.5 if d else -.3),'cy':b['cy']+(.7 if d else -.5)},n:b},a),la,lb,1,2)
def g_sink(): return sink(G,GL,g_hold(),gl_hold())
def g_rise(): return sink(GL,G,gl_hold(),g_hold())
def st_guard(n=7):
    """left click out of the stance: the leek comes off the hip and up, he stays down"""
    K={0:S,1.5:dict(cx=2.6,cy=18.5,cz=-8.4,phi=-84,el=2,twist=-6,ls=10,rs=-1.,roll=45),2.5:dict(cx=5.,cy=23,cz=-8.2,rs=0,twist=-16,phi=-62,el=10,ls=14,roll=70),3.4:{**GL,'cy':27,'cz':-8.2,'el':15},4.6:{**GL,'cz':-10.6,'cy':25,'dk':3.3},n:GL}; return pin(W8(n,K,S),aura_st(),gl_hold(),1,2)
def guard_st(n=8): return pin(W8(n,{0:GL,1.4:{**GL,'cz':-10},2.8:dict(cx=4.2,cy=21.5,cz=-8.4,rs=-.5,twist=-14),4.4:dict(cx=1.4,cy=17,cz=-7.6,phi=-88,el=-4,twist=-2,ls=8,rs=-2,roll=40,yaw=56,hy=52),6:{**S,'dk':2.75,'cx':-2.,'el':-15},n:S},GL),gl_hold(),aura_st(),1,2)

# ---------------------------------------------------------------- what he sees himself (the same on Java and Bedrock): low across the picture, or level in front of him
FS_=dict(g=(4.5,-13.2,-21),phi=-112,el=3,roll=0); FB=dict(g=(1.5,-12.2,-20),phi=-122,el=8,roll=0); FG=dict(g=(10.5,-11.,-22),phi=-88,el=7,roll=70); FGL=dict(g=(10.5,-9.6,-21),phi=-87,el=10,roll=74)
def fsway(c,a=1.,T_=39): t=np.arange(len(c['phi']))/SR; w=2*np.pi*t/T_; c['g'][:,1]+=.35*a*np.sin(w); c['el']+=1.1*a*np.sin(w-.8); c['phi']+=.8*a*np.sin(w/2); return c
def f_in(P,n=10): return fpkeys(n,{0:P,1.3:dict(g=(P['g'][0]+1,P['g'][1]+1.2,P['g'][2])),4:dict(g=(9,-9.5,-24),phi=-40,el=24,roll=20),6.4:dict(g=(3,-15.,-19.5),phi=-118,el=-3,roll=0),8:dict(g=(5,-12.8,-21.3),phi=-111,el=4),n:FS_},P)
def f_st(n=156): c=fsway(fpkeys(n,{0:FS_},FS_)); t=T(n); k=THUMB(t,34,58); c['g'][:,0]+=2.2*k; c['g'][:,1]+=.5*k; c['g'][:,2]-=.6*k; return c
def f_walk(n=39): c=fpkeys(n,{0:FS_},FS_); t=T(n); w=2*np.pi*t/BEAT; c['g'][:,0]+=.4*np.sin(w); c['g'][:,1]-=.3*np.abs(np.sin(w))-.15; c['el']+=1.1*np.sin(w-1); return c
def f_out(P,n=11): return fpkeys(n,{0:FS_,1.5:dict(g=(3.4,-14,-20),phi=-116),4.5:dict(g=(10,-9.5,-24),phi=-36,el=34,roll=30),7.5:dict(g=(P['g'][0]+.4,P['g'][1]+1.6,P['g'][2]),phi=P['phi']-4,el=P['el']+12,roll=P['roll']),n:P},FS_)
def f_throw(n=18): return fpkeys(n,{0:FS_,.6:dict(g=(2,-12,-19),phi=-122,el=2),REL:dict(g=(7,-7,-27),phi=-4,el=6,roll=0),3:dict(g=(24,-9,-20),phi=70,el=4),n:dict(g=(24,-20,-20),phi=70)},FS_)
def f_kick(c,shots):
    t=np.arange(len(c['phi']))/SR
    for i,s in enumerate(shots): h=np.where(t>=s,np.exp(-(t-s)/1.2),0)*S1((t-s)/1.1)*1.25; c['g'][:,2]-=3.5*h; c['g'][:,0]+=4.6*h; c['g'][:,1]+=2.6*h; c['el']-=12*h; c['phi']+=(4 if i%2 else -2)*h
    return c
def f_back(shots=(0,),n=11): return f_kick(fpkeys(n,{0:FS_,shots[0]:FS_,shots[0]+.6:FB,shots[-1]+5:FB,n:FS_} if shots[0] else {0:FS_,.6:FB,shots[-1]+5:FB,n:FS_},FS_),shots)
def f_up(P=FPA,n=7,E=FG):
    if P is FS_: return fpkeys(n,{0:P,1.6:dict(g=(7.4,-12,-22),phi=-102,el=5,roll=24),3.4:dict(g=(10.5,-8.4,-22),phi=-88,el=13,roll=62),4.6:dict(g=(10.5,E['g'][1]-.8,-24),phi=-88,el=7,roll=72),n:E},P)
    return fpkeys(n,{0:P,1.6:dict(g=(17,-9,-22),phi=-20 if P is FPA else -96,el=40 if P is FPA else 8,roll=50),3.1:dict(g=(11,-7.6,-23),phi=-74,el=20,roll=66),4.3:dict(g=(10.5,E['g'][1]-.8,-24.5),phi=-89,el=5,roll=70),n:E},P)
def f_hold(P=FG,n=78): return fsway(fpkeys(n,{0:P},P),.8)
def f_jolt(c,t,s): u=t-s; h=np.where(u>=0,np.exp(-u/1.7)*np.cos(np.clip(u,0,6)*.62),0)*S1(u/.95)*1.15; c['g'][:,2]+=5.*h; c['g'][:,1]-=1.6*h; c['el']+=10*h; c['roll']+=20*h; c['phi']-=5*h; return c
def f_down(P=FPA,n=9,E=FG):
    if P is FS_: return fpkeys(n,{0:E,1.3:dict(g=(10.5,-10,-22.5)),4.4:dict(g=(6.6,-12.6,-22),phi=-104,el=4,roll=26),6.4:dict(g=(3.6,-14.2,-20.4),phi=-114,el=1,roll=0),n:P},E)
    return fpkeys(n,{0:E,1.3:dict(g=(10.5,-11,-23.5)),4:dict(g=(17,-8.5,-22),phi=-40,el=34,roll=50),6.4:dict(g=(P['g'][0],P['g'][1]-1.4,P['g'][2]),phi=P['phi'],el=P['el']-6,roll=P['roll']),n:P},E)
# ---------------------------------------------------------------- the two films (854x480, no sound): python film8.py
import s3,s7
cutq=lambda c,a,b:{k:v[int(round(a*SR)):int(round(b*SR))+1] for k,v in c.items()}
def qk(shots,base=()):
    """Quaver for a row of shots behind him: turns round at the first, shouts with each"""
    K=dict(beak=[(-9,0)],bp=[(-9,0)],blink=[(-9,0)],wing=[(-9,0)])
    for s_ in shots: K['beak']+=[(s_-.05,0),(s_,1),(s_+1.4,.7),(s_+2.4,0)]; K['bp']+=[(s_-.05,0),(s_+.5,22),(s_+2.6,0)]; K['blink']+=[(s_-.05,0),(s_+.2,1),(s_+1.3,0)]; K['wing']+=[(s_-.05,0),(s_+.5,46),(s_+2.6,0)]
    return K
GR=(0,-30)
def blows(s,t,hits,dist=30.,x=0.,near=15.,white=.45):
    """a grump that jumps at him: every hit in `hits` lands on the leek"""
    z=-dist; h=0; lean=0; z-=0
    for q in hits:
        u=t-q
        if -7<u<=0: k=S1((u+7)/7); z=-dist+k*(dist-near); h=15*math.sin(math.pi/2*min(1,k*1.05)); lean=-16+34*k
        elif 0<u<8: k=1-(1-min(1,u/7))**2; z=-near-k*(dist-near); h=15*(1-min(1,u/6)**2); lean=18-18*k
    a=min([abs(t-q) for q in hits]+[9]); nxt=[q-t for q in hits if 7<q-t<12]; sq=.22*S1((12-nxt[0])/4) if nxt else 0; grump(s,(x,z),180,h,lean,0,sq,flash=0<=t-min(hits,key=lambda q:abs(t-q))<white); s.g[-1]=s.g[-1][:5]
def spark(s,F,t,hits,fp=False):
    """a stopped blow: short, hard, and it rings: one crisp star on the leek, pixels thrown back at the attacker, a ring on the ground"""
    for i,q in enumerate(hits):
        u=t-q
        if not 0<=u<9: continue
        W=at(F,q+.3)[0]; R,p=W['leek']; c=(p+R@np.array([0,7,0])) if not fp else EYE8+R@np.array([0,9,0])+p*1.6; c=c+[0,0,-3]
        chunks(s,u,c,16,3.2,7,('w','h','t','p'),1.2,.12,.8,seed=i+3,flat=1.); 
        if u<1.8:
            for j in range(7): a=j*.9+i; d=np.array([math.cos(a),math.sin(a),-.3]); seg(s,[c+d*(1+u*3)],[c+d*(4+u*5)],1.*(1-u/2),'w' if u<.7 else 'h')
        if not fp: s.ring(0,-3,7+u*5,1.8,('w','h','t'),keep=1-C1((u-2)/4),seed=i)
EYE8=np.array([0,22.4,0.])
_G8={}
def G8(kn):
    if kn in _G8: return _G8[kn]
    g={}; sl=lambda c,fm,Q=None:solve8(c,fm,Q,False,kn); R_=leek_ready(); A_=aura_ready()
    c=cat([rep(R_,39),leek_in(),leek_st(),leek_out(),rep(R_,26)]); q=39+10
    def shiftK(K,d): return {k:[(a+d,b) for a,b in v] for k,v in K.items()}
    KS=shiftK(dict(bp=[(0,0),(30,0),(37,14),(56,14),(59,-10),(63,0),(94,0),(101,38),(130,38),(137,0)],blink=[(106,0),(107,1),(108,0),(118,0),(119,1),(120,0)],bh=[(58,0),(59.5,1.3),(61,0)],wing=[(-7,0),(-5,45),(0,0),(57,0),(59,55),(62,0),(97,0),(100,40),(104,15),(128,15),(133,40),(137,0)]),q)
    g['st']=sl(c,'leek',quaver('head:0',beat=.5,K=KS,sing=[(q+70,q+88)]))
    g['wk']=sl(chain([cat([rep(R_,8,31),leek_in()]),rep(st_walk(),78),cat([cutq(leek_st(),0,4),leek_out(),rep(R_,16)])],4),'leek',quaver('head:0',beat=.2))
    t0=39; g['t0']=t0; c=cat([rep(leek_st(),39,117),throw(),{k:np.repeat(v[-1:],40*SR+1,0) for k,v in throw().items()}]); c['wz'][(t0+18)*SR-1:]=c['wz'][(t0+18)*SR-1]; n=len(c['yaw']); tt=np.arange(n)/SR; w=S1((tt-t0-18)/4); c['lean']+=w*.8*np.sin(tt*.2); c['dk']+=w*.15*np.sin(tt*.2); c['hp']+=w*3*S1((tt-t0-22)/20)
    g['th']=sl(c,'leek',quaver('head:0',moves=[(t0-9,'leek:6',6,5)],face=((0,0),(t0-9,0),(t0-3,170),(t0,180)),K=dict(vis=[(0,1),(t0+REL,1),(t0+REL+.1,0)],blink=[(t0-3,0),(t0-2,1),(t0+2,1)])))
    sh=[20,40,45,50,55,60,65]; g['sh']=sh; n=100; parts=[cat([rep(leek_st(),20,136),back(),rep(leek_st(),n-31)])]; c=parts[0]; v=volley_back([0.001]+[s_-40. for s_ in sh[2:]],60); i=40*SR
    for k in c:
        if k not in('wx','wy','wz','wyaw'): c[k][i:i+len(v[k])]=v[k][:len(c[k])-i]
    vel=0.; X=[0.]
    for k in range(n+1):
        if k in sh: vel+=.39
        X.append(X[-1]-vel*16); vel*=.546
    c['wz']=np.interp(np.arange(len(c['yaw']))/SR,np.arange(len(X)),X); g['bx']=X; g['bk']=sl(c,'leek',quaver('head:0',face=((0,0),(18.5,0),(21,180),(30,180),(35,0),(38.5,0),(41,180),(72,180),(80,360)),K=qk(sh)))
    # Aura Mode
    qa=quaver('orb:13,26,78,.62',face=((0,0),),seed=3)
    g['as']=sl(cat([rep(A_,30,48),aura_in(),aura_st(),aura_out(),rep(A_,24)]),'aura',qa)
    h=[46,70,82]; g['gh']=h; c=cat([rep(A_,20,58),g_up(),rep(g_hold(),78),g_down(),rep(A_,24)]); t=np.arange(len(c['yaw']))/SR
    for q_ in h: jolt(c,t,q_)
    hide=lambda a,b:quaver('orb:13,26,78,.62',moves=[(a,'pt:-9,30,13',7,3),(b,'orb:13,26,78,.62',12,3)],face=((0,0),),seed=3,K=dict(blink=[(a+6,0),(a+7,.5),(b,.5),(b+2,0)]))
    g['gd']=sl(c,'aura',hide(19,108)); g['gdn']=len(t)/SR
    h=[30,62]; g['lh']=h; c=cat([rep(g_hold(),12,66),g_sink(),rep(gl_hold(),60,18),g_rise(),rep(g_hold(),16)]); t=np.arange(len(c['yaw']))/SR
    for q_ in h: jolt(c,t,q_,.85)
    g['gl']=sl(c,'aura',hide(-9,99)); g['gln']=len(t)/SR
    h=[30,42]; g['ch']=h; c=cat([rep(aura_st(),16,140),st_guard(),rep(gl_hold(),39),guard_st(),rep(aura_st(),24)]); t=np.arange(len(c['yaw']))/SR
    for q_ in h: jolt(c,t,q_,.85)
    g['sg']=sl(c,'aura',hide(15,64)); g['sgn']=len(t)/SR
    # his own view
    cf=s3.cat_fp; rf=s3.rep_fp; qf=quaver('leek:12',face=((0,-20),))
    f=cf([rf(beatfp8(FPL),20),f_in(FPL),{k:v[:70*SR+1] for k,v in f_st().items()},rf(f_walk(),39),f_out(FPL),rf(beatfp8(FPL),16)]); g['f1']=fpsolve(f,'leek',quaver('leek:12',face=((0,-20),),moves=[(22,'leek:5',6,3),(140,'leek:12',6,4)])); g['f1n']=len(f['phi'])/SR
    f=cf([rf(f_st(),14),f_throw()]); g['f2']=fpsolve(f,'leek',quaver('leek:5',face=((0,-20),(14,0)))); fs=[14,34,39,44,49,54]; g['fs']=fs
    f=fpkeys(80,{0:FS_,14:FS_,14.6:FB,19:FB,25:FS_,34:FS_,34.6:FB,59:FB,65:FS_,80:FS_},FS_); g['f3']=fpsolve(f_kick(fsway(f,.6),fs),'leek',quaver('leek:5',face=((0,-20),(13,-20),(15,-150),(62,-150),(70,-20)),K=qk(fs))); vel=0.; X=[0.]
    for k in range(82):
        if k in fs: vel+=.39
        X.append(X[-1]-vel*16); vel*=.546
    g['fx']=X
    h=[32,50]; g['fh']=h; f=cf([rf(f_hold(FPA),10),f_up(),rf(f_hold(),47),f_down(),rf(f_hold(FPA),12)]); tt=np.arange(len(f['phi']))/SR
    for q_ in h: f_jolt(f,tt,q_)
    g['f4']=fpsolve(f,'aura',None); g['f4n']=tt[-1]
    h=[36]; g['fh2']=h; f=cf([rf(f_hold(FPA),8),f_in(FPA),rf(f_st(),8),f_up(FS_,7,FGL),rf(f_hold(FGL),22),f_down(FS_,9,FGL),rf(f_st(),8),f_out(FPA),rf(f_hold(FPA),8)]); tt=np.arange(len(f['phi']))/SR
    for q_ in h: f_jolt(f,tt,q_)
    g['f5']=fpsolve(f,'aura',None); g['f5n']=tt[-1]; _G8[kn]=g; return g
from s1 import beatfp
def beatfp8(P,n=39): return beatfp(fpkeys(n,{0:P},P))
L_='Leek Mode'; A8='Aura Mode'
FILM1=[dict(v='st',t0=24,t1=240,label='Shift: the stance',sub='down, wait, and up again (Java with our mod)'),dict(v='wk',t0=0,t1=116,label='Walking in the stance',sub='his feet slide, the leek stays at the hip'),
  dict(v='th',t0=18,t1=84,label='Shift + right click: the slash-throw',sub='today\'s Leek Pearl, with a new throw'),dict(v='th2',t0=35,t1=54,speed=.3,label='The same, slower'),
  dict(v='bk',t0=8,t1=90,label='Shift + left click: shooting behind him',sub='once, then clicking fast: he is pushed forward'),dict(v='bk2',t0=37,t1=54,speed=.35,label='The same, slower'),
  dict(v='f1',t0=8,t1=164,label='What ducky sees: stance and walking',sub='Java and Bedrock'),dict(v='f2',t0=2,t1=44,label='What ducky sees: the slash-throw'),dict(v='f3',t0=4,t1=78,label='What ducky sees: shooting behind him'),
  dict(v='st',kn=0,t0=30,t1=70,label='Bedrock: the stance',sub='legs cannot bend there'),dict(v='th',kn=0,t0=30,t1=66,label='Bedrock: the slash-throw'),dict(v='bk',kn=0,t0=34,t1=82,label='Bedrock: shooting behind him')]
FILM2=[dict(v='as',t0=14,t1=226,label='Shift: the stance',sub='Aura Mode: calmer, almost still (Java with our mod)'),dict(v='gd',t0=8,t1=136,label='Left click: the guard',sub='up, hold, three blocked hits, down'),dict(v='gd2',t0=43,t1=54,speed=.3,label='A blocked hit, slower'),
  dict(v='gl',t0=2,t1=100,label='Guard, then Shift: he sinks behind it'),dict(v='sg',t0=4,t1=92,label='Left click out of the stance',sub='the leek comes off the hip, he stays low'),
  dict(v='f4',t0=2,t1=84,label='What ducky sees: the guard',sub='Java and Bedrock'),dict(v='f5',t0=2,t1=88,label='What ducky sees: stance, guard, stance'),
  dict(v='as',kn=0,t0=24,t1=70,label='Bedrock: the stance',sub='legs cannot bend there'),dict(v='gd',kn=0,t0=14,t1=90,label='Bedrock: the guard'),dict(v='sg',kn=0,t0=8,t1=80,label='Bedrock: guard in the stance')]
SEGS=FILM1+FILM2
W_,H_=854,480
def draw(seg,t):
    g=G8(seg.get('kn',1)); v=seg['v']; s=Scene(); s.time=t; kw=dict(w=W_,h=H_); z=0.
    if v[0]=='f': return draw_fp(s,g,v,t,kw)
    b=v.rstrip('2'); F=g[b]; W0=at(F,t)[0]['base'][1]; z=W0[2]; s.c=np.round(np.array([0,z])); (runworld(s,z) if b in('wk','bk','th') else world(s)); u=(t-seg['t0'])/(seg['t1']-seg['t0'])
    if b=='st': put(s,F,t); K=cam_keys([(24,(-30,92,18,20,0,42)),(60,(-58,80,13,17,0,42)),(112,(-90,74,10,16,0,42)),(172,(52,76,10,16,0,42)),(196,(40,80,13,17,0,42)),(222,(-10,88,17,20,0,42)),(240,(-28,92,18,20,0,42))],t); return s.draw(*orbit((0,0,0),K),**kw)
    if b=='as': s.sky=mix_sky(.22); put(s,F,t); K=cam_keys([(14,(-28,92,18,20,0,42)),(50,(-60,80,12,17,0,42)),(120,(-96,76,10,16,0,42)),(185,(-46,78,14,18,0,42)),(226,(-28,92,18,20,0,42))],t); return s.draw(*orbit((0,0,0),K),**kw)
    if b=='wk': put(s,F,t); return s.draw(*orbit((0,0,z),(-78+18*u,92,12,17,0,42)),**kw)
    if b=='th':
        t0=g['t0']; q=t-t0-REL; put(s,F,t,leek=q<0,quav=q<0,hal=0)
        if -1.2<q<5: fr=lambda a:(lambda X:X)(at(F,min(max(a,t0+.35),t0+REL+.5))[0]['leek']); trail(s,F,min(t,t0+REL+.5+max(0,0)),min(t-t0-.3,REL+.3),6,40,seed=4,n=22,fr=fr) if q<2.6 else None
        if q>=0:
            o=at(F,t0+REL)[0]['leek'][1]; p0=s7.pos
            try: s7.pos=lambda a,p0=p0:(lambda P:o+np.array([0,1.2,-4])+(P-[0,24.2,0])*[1,.55,1])(p0(a)); s7.flying(s,min(q,26),t)
            finally: s7.pos=p0
            chunks(s,q,o+[0,0,-8],14,3.,8,('w','h','t','p'),1.2,.1,.6,seed=3)
            if q<6: s.ring(0,z-8,5+q*4,1.8,('w','h','t'),keep=1-C1((q-1.5)/4))
            dirt(s,q,np.array([1.,1,z-10]),8,2.,10,1.4,seed=5,spread=2)
        if v=='th2': return s.draw(*orbit((0,0,z-4),(-38-26*u,72,12,17,0,42)),**kw)
        k=S1((q-1)/12)*S1((40-q)/12); return s.draw(*orbit((0,0,z-26*k),(-62+10*k,88+44*k,14,18,0,42)),**kw)
    if b=='bk':
        put(s,F,t)
        for i,s0 in enumerate(g['sh']):
            if not 0<=t-s0<9: continue
            R,p=at(F,s0+.3)[0]['leek']; m=p+R@np.array([0,13.,0]); zz=at(F,s0)[0]['base'][1][2]; s3.shot(s,t-s0,np.array([0,20.,zz]),m,np.array([0,-.03,1.]),150,i)
            dirt(s,t-s0,np.array([-1.5,1,zz+9]),6,1.8,9,1.3,seed=i,spread=2); s.ring(0,zz+4,5+(t-s0)*3.5,1.5,('h','t'),keep=1-C1((t-s0-1)/4),seed=i) if t-s0<5 else None
        zc=float(np.interp(t,[0,38,66,80],[0,0,at(F,66)[0]['base'][1][2]*.92,at(F,80)[0]['base'][1][2]])) if v=='bk' else z
        if v=='bk2': return s.draw(*orbit((0,0,z*.9),(-112+30*u,70,12,16,0,42)),**kw)
        return s.draw(*orbit((0,0,z*.72+2),(-96+12*u,98,14,18,0,42)),**kw)
    s.sky=mix_sky(.22); put(s,F,t); hits=g[dict(gd='gh',gl='lh',sg='ch')[b]]; blows(s,t,hits); spark(s,F,t,hits); s.shake=sum(.9*math.exp(-(t-q)/1.2) for q in hits if t>=q)
    K={'gd':(-64+20*u,92,16,18,-8,44),'gl':(-70+14*u,90,14,17,-8,44),'sg':(-60-16*u,90,13,17,-8,44)}[b]
    if v=='gd2': K=(-36-14*u,74,15,20,-6,42)
    return s.draw(*orbit((0,0,0),K),**kw)
def draw_fp(s,g,v,t,kw):
    F=g[v]; eye=np.array([0,25.9,0.]); pit=3.; low=lambda a,b:3.5*S1((t-a)/3)*S1((b-t)/3)
    if v=='f1': eye[1]-=low(20,148); eye[2]=-1.036*np.clip(t-100,0,39); 
    if v in('f2','f3'): eye[1]-=3.5
    if v=='f5': eye[1]-=low(8,74)
    if v=='f2': eye[2]=-13*(1-math.exp(-max(0,t-14.4)/2.6))
    if v=='f3': eye[2]=float(np.interp(t,range(len(g['fx'])),g['fx']))
    s.c=np.round(np.array([0,eye[2]])); runworld(s,eye[2]) if v in('f1','f2','f3') else world(s)
    if v=='f2':
        q=t-14-REL
        if q>=0:
            p0=s7.pos
            try: s7.pos=lambda a,p0=p0:(lambda P:eye*[1,0,0]+[3*math.exp(-a/2.),18.5,-32]+(P-[0,24.2,0])*[1,.75,1])(p0(a)); s7.flying(s,min(q,24),t,True)
            finally: s7.pos=p0
        else: fpput(s,F,t)
        if q>=0 and q<1.3: fpput(s,F,min(t,14+REL+.0)) if q<0 else None
        return cross8(s.draw(eye,0,-2.,70,**kw))
    if v in('f4','f5'):
        s.sky=mix_sky(.22); h=g['fh' if v=='f4' else 'fh2']; blows(s,t,h,44.,0.,27.,0.); s.shake=sum(1.3*math.exp(-(t-q)/1.3) for q in h if t>=q)
        for i,q in enumerate(h):
            if 0<=t-q<8: c=eye+[-1,-6,-22]; chunks(s,t-q,c,14,2.6,7,('w','h','t','p'),.8,.1,.9,seed=i+3); [seg(s,[c+np.array([math.cos(j*.9),math.sin(j*.9),0])*(2+(t-q)*3)],[c+np.array([math.cos(j*.9),math.sin(j*.9),0])*(5+(t-q)*5)],.7*(1-(t-q)/2),'w' if t-q<.7 else 'h') for j in range(7)] if t-q<1.8 else None
        s.g=[tuple(x[k] if i<4 else x for i,x in enumerate(g_)) for g_ in s.g for k in [np.linalg.norm(g_[0].mean(1)-eye,axis=1)>11]]
    if v=='f3': s.shake=sum(.8*math.exp(-(t-q)/1.) for q in g['fs'] if t>=q)
    fpput(s,F,min(t,F['n']/SR-.4)); return cross8(s.draw(eye,0,pit,70,**kw))
def cross8(px): y,x=H_//2,W_//2; px[y-1:y+1,x-7:x+7]=(240,250,250); px[y-7:y+7,x-1:x+1]=(240,250,250); return px
