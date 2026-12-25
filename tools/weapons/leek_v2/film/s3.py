"""Skill 3: Note Bullets. A tap = a conductor's flick, holding = he plays the leek like a guitar, down = rocket, wall = pushed back.
Shots leave on the click and then every 3 ticks (130 ms cap on 50 ms ticks): 13 shots in 39 ticks."""
from film import *; from s1 import LR,leek_ready,leek_walk,qleek,beatfp
AIM=dict(ra=(-6,96),phi=-2,el=6,roll=4,yaw=-34,twist=2,lean=7,hy=0,hp=0,la=(40,34),fr=(4.4,3.4,0),fl=(-2.6,-4.6,0),hx=0,hz=-.6)
def tap_a(n=16):
    """the leek whips down off the shoulder and points; a little flourish on the way home"""
    return pin(keys(n,{0:LR,1.7:{**AIM,'el':-4,'ra':(-4,100),'lean':11,'up':-1.2,'twist':10},2.9:{**AIM,'el':17,'lean':3,'up':-.4,'twist':-2,'side':-2},5:{**AIM,'el':8,'la':(56,52)},8:dict(ra=(20,104),phi=40,el=34,roll=20,yaw=-28,twist=-8,lean=0,la=(48,48),up=.3,hr=-6,hp=4,hy=4,side=2),11.5:dict(ra=(26,78),phi=70,el=72,roll=80,yaw=-20,twist=-10,lean=-3,la=(26,26),hy=8,up=0),16:LR}),leek_ready(),leek_ready(),2)
def tap_b(n=16):
    """backhand: across his chest and out"""
    return pin(keys(n,{0:LR,1.8:dict(ra=(-34,92),phi=-14,el=2,roll=-60,yaw=8,twist=22,lean=9,hy=0,la=(60,40),up=-1.,fr=(3.4,-1.6,0),fl=(-3.2,1.6,0),hp=0),3.:dict(ra=(-30,96),phi=-8,el=18,roll=-60,yaw=8,twist=14,lean=3,la=(66,56)),6:dict(ra=(2,110),phi=24,el=26,roll=-20,twist=-4,yaw=-6,lean=0,la=(50,44),up=.3,hr=6,hy=4),11:dict(ra=(24,80),phi=66,el=70,roll=70,yaw=-14,twist=-10,lean=-3,la=(24,24),hy=8,up=0),16:LR}),leek_ready(),leek_ready(),2)
GP=dict(yaw=-26,twist=-6,lean=-7,side=-3,hx=0,hz=.6,hy=0,hp=-3,fr=(6.0,4.6,0),fl=(-4.6,-3.8,0),up=-.6,phi=-64,el=17,roll=-24,gk=1,cx=2.4,cy=14.2,cz=-6.4,two=1,ls=7.5,ra=(-20,42),la=(-10,60))       # guitar
def strum(c,t,amp=1.):
    """13 shots in 39 ticks: down on one, up on the next; the whole body takes every hit"""
    p=np.mod(t,3)/3; k=np.where((np.floor(np.mod(t+1e-6,39)/3).astype(int)%2)==0,1.,-1.); hit=np.exp(-np.mod(t,3)/.9); a=k*np.cos(np.pi*C1(p*1.5)); acc=np.isin(np.floor(t/3).astype(int)%13,(0,3,6,8,10)).astype(float)
    c['ra'][:,1]+=-amp*13*a; c['ra'][:,0]+=amp*6*a; c['hp']+=amp*(-(10+13*acc)*hit+7); c['lean']+=amp*(4.5*hit*(1+.6*acc)-1.5); c['up']-=amp*(.7+.7*acc)*hit; c['el']+=amp*(4*hit*k+2.); c['cz']+=amp*1.0*hit; c['side']+=amp*2.6*np.sin(2*np.pi*t/19.5); c['hx']+=amp*1.0*np.sin(2*np.pi*t/19.5); c['twist']+=amp*4*np.sin(2*np.pi*t/39+.5); c['hr']+=amp*6*np.sin(2*np.pi*t/19.5+.8); c['phi']+=amp*4*np.sin(2*np.pi*t/39); return c
def solo(n=39):
    c=keys(n,{0:GP,39:GP}); t=T(n); strum(c,t); u=np.mod(t,39); z=np.maximum(0,np.sin(2*np.pi*t/9.75)); c['fl'][:,2]=0; c['fr'][:,2]=1.4*z; b=np.interp(u,[0,20,25,30,39],[0,0,1,.6,0]); c['lean']-=9*b; c['hp']+=16*b; c['el']+=14*b; return c
def solo_in(n=6): c=keys(n,{0:LR,2:{**GP,'el':40,'gk':.6,'two':.4,'up':-1.2},4:GP,6:GP}); t=T(n); strum(c,t,np.interp(t,[0,3,6],[0,.8,1])); return pin(c,leek_ready(),solo(),2.5,3)
def solo_out(n=18):
    """last chord: windmill arm, leek to the sky, and back on the shoulder"""
    c=keys(n,{0:GP,1.5:dict(ra=(10,96),lean=-12,hp=14,gk=1),4:dict(ra=(30,176),lean=-15,hp=24,two=1,up=.8,el=38,fr=(6.4,5.2,0)),6.6:dict(ra=(-4,64),lean=12,hp=-16,two=1,up=-2.,el=20,gk=1),8.5:dict(ra=(-10,40),lean=8,two=.8,up=-1.4,hp=-10),11:dict(gk=0,ra=(6,120),phi=10,el=70,roll=40,two=0,lean=-6,hp=12,yaw=-20,la=(40,70),up=.4,side=2,twist=-4),14:dict(ra=(20,84),phi=66,el=76,roll=80,la=(24,28),hp=4,lean=-3,hy=8),18:LR}); return pin(c,solo(),leek_ready())
JP=dict(yaw=0,twist=0,lean=16,side=0,hx=0,hz=0,hy=0,hp=-34,ra=(-28,54),la=(-24,54),phi=0,el=-80,roll=0,two=1,ls=1.,sl=-4.5,air=1,up=0,fr=(4.4,1.8,0),fl=(-4.2,4.6,0))
def jet(n=39):
    """riding the kick: knees out, wobbling, one jolt every 3 ticks"""
    c=keys(n,{0:JP,39:JP}); t=T(n); hit=np.exp(-np.mod(t,3)/.9); q=2*np.pi*t/39
    c['up']+=1.5*hit-.6; c['lean']+=3*np.sin(3*q)-3*hit; c['side']+=6*np.sin(2*q+.4); c['yaw']+=10*np.sin(q); c['twist']+=5*np.sin(2*q+1); c['fr'][:,1]+=2.4*np.sin(4*q)+1.6*hit; c['fl'][:,1]+=2.4*np.sin(4*q+2.4)+1.6*hit; c['fr'][:,0]+=.9*np.sin(3*q); c['fl'][:,0]-=.9*np.sin(3*q+1); c['el']+=3*np.sin(3*q+1)+3*hit; c['hp']+=9*np.sin(q)-6*hit+3; c['hr']+=6*np.sin(2*q); return c
def jet_in(n=5):
    c=keys(n,{0:LR,1:dict(up=-2.2,lean=22,hp=-34,ra=(-10,60),phi=20,el=-20,roll=20),2.4:{**JP,'lean':24,'up':-.5,'air':.3},5:JP}); return pin(c,leek_ready(),jet(),2.5,2.5)
def jet_out(n=30):
    """out of notes: the leaves open like a parasol, he sinks, lands on one foot and pretends it was easy"""
    c=keys(n,{0:JP,3:dict(ra=(2,120),la=(40,90),phi=20,el=10,two=0,sl=0,lean=0,hp=10,air=1),6:dict(ra=(-4,172),phi=0,el=89,roll=0,la=(50,64),lean=-5,hp=24,fr=(2.4,-1.4,0),fl=(-2.6,3.6,0)),13:dict(ra=(-4,170),phi=0,el=88,la=(54,58),lean=-3,hp=-8,fr=(2.3,-2.0,0),fl=(-2.6,4.4,0),air=1,up=0),15:dict(air=0,up=-.4),16.4:dict(up=-2.4,lean=14,hp=-12,ra=(4,140),la=(60,70),fr=(4.2,3.8,0),fl=(-3.2,-4.4,0),air=0,yaw=-10),20:dict(up=.2,lean=-4,ra=(10,110),phi=60,el=78,la=(24,30),hp=8,yaw=-14,twist=-6),25:dict(phi=80,el=62,ra=(22,72),up=-.5,hp=-4,hy=10),30:LR},JP); t=T(n); f=np.interp(t,[4,6,13,15],[0,1,1,0]); c['side']+=f*6*np.sin(t*.55); c['hx']+=f*1.4*np.sin(t*.55-.5); c['fr'][:,1]+=f*np.sin(t*.8); c['fl'][:,1]+=f*np.sin(t*.8+2); return pin(c,jet(),leek_ready())
def push(n=30):
    """5 shots into a wall: every one shoves him back on his heels; the last one nearly puts him on his back"""
    P={**AIM,'yaw':-20,'lean':-4,'fr':(4.,-6.4,0),'fl':(-3.2,3.6,0),'hz':2.4,'two':1,'ls':-4.5,'la':(-10,86),'hp':-2}
    c=keys(n,{0:LR,1.2:{**P,'lean':6,'el':0},3:P,12:P,14:{**P,'lean':-16,'el':24,'hz':3.6,'fr':(3.6,-8.4,0),'fl':(-3.2,1.4,0),'two':0,'la':(66,96),'hp':10},17:{**P,'lean':-20,'el':44,'hz':3.2,'two':0,'la':(80,120),'hp':14,'fr':(3.6,-6,0),'fl':(-3.4,6.4,0)},20.5:{**P,'lean':9,'el':20,'hz':.5,'two':0,'la':(40,50),'up':-1.6,'fr':(4,1,0),'fl':(-3,-2.4,0),'hp':-10},24:dict(lean=0,ra=(20,84),phi=70,el=70,roll=70,la=(24,24),yaw=-20,twist=-8,up=0,hp=2,two=0,hz=.2,fr=(4,2.4,0),fl=(-2.4,-1.8,0)),30:LR}); t=T(n)
    for k in range(5): h=np.where(t>=3*k,np.exp(-(t-3*k)/1.0),0)*(t<15); c['lean']-=5*h; c['el']+=9*h; c['hp']+=5*h; c['up']-=.7*h; c['ra'][:,1]+=4*h
    return pin(c,leek_ready(),leek_ready(),2)
SH=lambda a,b:[a+3*i for i in range(int((b-a)/3)+1) if a+3*i<b]
def qshot(shots,start='leek:9.5',**k):
    """Quaver is the one who fires: beak open, whole body kicks back, eyes shut on the big ones"""
    K={c:[(-9,0)] for c in('beak','bp','blink','size','fz')}; K['size']=[(-9,1)]
    for i,s in enumerate(shots):
        for c,V in(('beak',((-.05,0),(0,1),(1.3,.8),(2.3,0))),('bp',((-.05,0),(.35,24),(1.4,7),(2.5,0))),('size',((-.05,1),(.2,.82),(.9,1.14),(2.2,1))),('blink',((-.05,0),(.2,1),(1.2,1),(1.8,0)))): K[c]+=[(s+a,b) for a,b in V]
    for c in K: K[c]=sorted(K[c])
    return quaver(start,K={**{c:v for c,v in K.items() if c!='fz'},**k.pop('K',{})},**k)
CL=dict(note_tap_a=(tap_a,'leek',lambda:qshot([0],'head:0',face=((0,0),(16,0))),0),note_tap_b=(tap_b,'leek',lambda:qshot([0],'head:0',face=((0,0),(16,0))),0),note_solo_in=(solo_in,'leek',lambda:qshot(SH(0,6),'head:0',moves=[(0,'head:0',5,2)]),0),note_solo=(solo,'leek',lambda:qshot(SH(0,39),'head:0'),1),note_solo_out=(solo_out,'leek',lambda:quaver('head:0',moves=[(9,'head:0',7,7)],face=((0,0),(18,0)),K=dict(beak=[(0,0),(3,1),(6,1),(8,0)])),0),
  note_jet_in=(jet_in,'leek',lambda:quaver('head:0',moves=[(0,'head:0',5,3)]),0),note_jet=(jet,'leek',lambda:quaver('head:0',K=dict(blink=[(0,1),(39,1)],fx=[(0,-30),(39,-30)])),1),note_jet_out=(jet_out,'leek',lambda:quaver('head:0',moves=[(22,'head:0',7,4)],face=((0,0),(20,0),(30,0)),K=dict(blink=[(0,1),(5,1),(6,0)])),0),note_push=(push,'leek',lambda:qshot([0,3,6,9,12],'head:0',moves=[(13,'pt:-6,42,6',5,8),(19,'head:0',9,4)],face=((0,0),(13,0),(17,200),(22,360),(30,360))),0))
FA=dict(g=(15,-14.2,-17),phi=-12,el=17,roll=20)
def fkick(c,shots,a=1.):
    t=np.arange(len(c['phi']))/SR
    for i,s in enumerate(shots): h=np.where(t>=s,np.exp(-(t-s)/.95),0); c['g'][:,2]+=2.6*a*h; c['g'][:,1]+=.8*a*h; c['el']+=7*a*h; c['phi']+=(2.5 if i%2 else -2.5)*a*h; c['roll']+=(5 if i%2 else -5)*a*h
    return c
def fp_tap(n=16): return fkick(fpkeys(n,{0:FPL,1.2:{**FA,'el':8,'g':(14.5,-14,-21)},5:{**FA,'el':22},9:dict(g=(14,-10.5,-21),phi=-6,el=70,roll=0),16:FPL},FPL),[0])
def fp_solo(n=39): c=fkick(fpkeys(n,{0:FA,39:FA},FA),SH(0,n)); t=T(n); c['g'][:,0]+=.7*np.sin(2*np.pi*t/19.5); c['phi']+=2*np.sin(2*np.pi*t/39); return c
def fp_jet(n=39): J=dict(g=(14,-12.5,-17),phi=-14,el=14,roll=30); c=fkick(fpkeys(n,{0:J,39:J},J),SH(0,n),1.2); t=T(n); c['g'][:,0]+=1.1*np.sin(2*np.pi*t/13); return c
FPC=dict(note_tap=(fp_tap,'leek',0),note_solo=(fp_solo,'leek',1),note_jet=(fp_jet,'leek',1))
# ---------------------------------------------------------------- the shots
V=31.2
def shot(s,t,o,muz,d,hit,i,fp=False):
    """one bullet at age t (ticks): born at the leek, on the server's line within 2 ticks, five short stave lines behind it"""
    d=np.asarray(d,float); L=hit/V; o=np.asarray(o,float); muz=np.asarray(muz,float)
    P=lambda q:(lambda a:(o+d*max(9.6,V*q))*a+(muz+d*V*q*.8)*(1-a))(S1(q/2.2))
    if t<0: return
    if t<1.6:                                                         # muzzle: a small crown of pixels
        r=rnd(i,1); m=muz+d*3; x=np.cross(d,[0,1,0.01]); x/=np.linalg.norm(x); y=np.cross(x,d)
        for j in range(5): a=j*1.2566+i; q=(x*math.cos(a)+y*math.sin(a)); seg(s,[m+q*(1.5+t*3)],[m+q*(3.5+t*4.5)+d*3],.9*(1-t/2.2),'w' if t<.6 else 'h' if j%2 else 'p')
    if t<L:
        p=P(t); k=('8t','2t','8w','8p','4t','8t','2w')[i%7]; yw=math.degrees(math.atan2(-d[2],d[0])); notes_(s,[(k,p,yw+18*math.sin(t*2+i),.62*C1(.4+t))]); a=P(max(0,t-1.5)); x=np.cross(d,[0,1,.01]); x/=np.linalg.norm(x); y=np.cross(x,d)
        if t>.4:
            for j in range(5): q=y*(j-2)*1.15; seg(s,[a+q+d*(j%2)*4],[p-d*3.5+q],.34,('h','t','w','t','h')[j])
        return
    q=t-L; e=o+d*hit
    if q<7: chunks(s,q,e-d*3,9,3.0,7,('w','h','t','p'),1.3,.14,.9,seed=i+50); s.ring(e[0],e[2],3+q*3,1.6,('h','t'),keep=1-C1((q-1)/5),seed=i%9) if o[1]-e[1]>-99 and e[1]<8 else None
def volley(s,F,t,shots,aim,hitd,at_='leek',fp=None,off=0.):
    """all bullets of a burst. aim(t0)->(eye, dir), F gives where the leek is when it leaves"""
    for i,s0 in enumerate(shots):
        if not 0<=t-s0<30: continue
        o,d=aim(s0); 
        if fp is not None: m=fp(s0)
        else: W,_,q=at(F,s0+off); m=q['P']+q['R']@np.array([0,3.4,-3.2])*1.0
        shot(s,t-s0,o,m,d,hitd(s0) if callable(hitd) else hitd,i)
def targets(s,t,hits,ps):
    """training dummies: every note rocks them"""
    for j,(x,z) in enumerate(ps):
        l=0.; 
        for h in hits:
            if h[1]==j and 0<=t-h[0]<12: l+=-15*math.exp(-(t-h[0])/3.2)*math.cos((t-h[0])*1.15)
        fl=any(h[1]==j and 0<=t-h[0]<.8 for h in hits); mob(s,'dummy',(x,z),180,t,np.clip(l,-34,24),0,flash=False,side=l*.2)
EYE=np.array([0,25.9,0]); TG=[(-34,-168),(0,-186),(36,-160)]
TAPS=[8,20,32]; HOLD=(46,46+6+78)
def aim_at(j): p=np.array([TG[j][0],20.,TG[j][1]]); o=EYE+[0,-3.2,0]; d=p-o; return o,d/np.linalg.norm(d),np.linalg.norm(d)-6
G_={}
def G():
    if not G_:
        a=[rep(leek_ready(),TAPS[0]),*[rep_(f,12) for f in(tap_a,tap_b)],tap_a(),None]; g=G_
        seq=cat([rep(leek_ready(),8),cut(tap_a(),12),fade_(tap_b(),tap_a(),12),fade_(tap_a(),tap_b(),14),solo_in(),rep(solo(),78),solo_out(),rep(leek_ready(),20)]); sh=TAPS+SH(*HOLD); k=HOLD[1]
        g['main']=solve(seq,Q=qshot(sh,'head:0',moves=[(46,'head:0',5,3),(k+9,'head:0',7,7)],face=((0,0),(8,0)))); g['shots']=sh
        # walking solo: legs from the walk, everything else plays
        u=cat([solo_in(),rep(solo(),78)]); w=rep(leek_walk(),84)
        for c in('fr','fl','wz'): u[c]=w[c]
        u['up']=w['up']+np.clip(u['up'],-2,1)*.5; g['walk']=solve(u,Q=qshot(SH(0,84),'head:0',moves=[(0,'head:0',5,2)]))
        # the rocket: real numbers, +0.39 a shot, at most 0.78, gravity 0.08, drag 0.98
        j=cat([rep(leek_ready(),8),jet_in(),rep(jet(),39),jet_out(),rep(leek_ready(),16)]); n=len(j['yaw']); y=np.zeros(n); vy=0.; h=0.; Y=[0.]; js=SH(9,50)
        for q in range(int(n/SR)+1):
            if q in js: vy=min(.78,max(vy,0)+.39)
            h=max(0,h+vy); vy=(vy-.08)*.98 if h>0 else 0; Y.append(h*16)
        land=next(i for i in range(55,len(Y)) if Y[i]<=0); g['jy']=Y; g['jland']=land; 
        # stretch the parasol so the feet meet the ground when he really lands
        o=jet_out(); m=land-52-13; hold_=rep({k_:v[int(9*SR):int(13*SR)+1] for k_,v in o.items()},1) if 0 else None
        par={k_:np.repeat(v[int(11*SR)][None],int(max(0,m)*SR)+1,0).astype(float) for k_,v in o.items()}; tt=np.arange(len(par['yaw']))/SR; par['side']+=6*np.sin(tt*.5); par['hx']+=1.4*np.sin(tt*.5-.5); par['fr'][:,1]+=1.2*np.sin(tt*.7); par['fl'][:,1]+=1.2*np.sin(tt*.7+2); par['yaw']+=8*np.sin(tt*.25)
        j=cat([rep(leek_ready(),8),jet_in(),rep(jet(),39),cut(o,11),par,{k_:v[int(11*SR):] for k_,v in o.items()},rep(leek_ready(),14)]); n=len(j['yaw']); j['wy']=np.interp(np.arange(n)/SR,np.arange(len(Y)),Y); g['jet']=solve(j,Q=quaver('head:0',moves=[(8,'head:0',5,3),(land+6,'head:0',7,4)],face=((0,0),(10,0)),K=dict(blink=[(0,0),(10,0),(11,1),(56,1),(58,0)],fx=[(0,0),(10,0),(13,-30),(50,-30),(56,30),(land,20),(land+4,0)]))); g['js']=js; g['jn']=n/SR
        p=cat([rep(leek_ready(),8),push(),rep(leek_ready(),16)]); n=len(p['yaw']); v=0.;x=0.;X=[0.]
        for q in range(int(n/SR)+1):
            if q in(8,11,14,17,20): v+=.39
            x+=v; v*=.62 if q<22 else .5; X.append(x*16)
        p['wz']=np.interp(np.arange(n)/SR,np.arange(len(X)),X); g['push']=solve(p,Q=qshot([8,11,14,17,20],'head:0',moves=[(21,'pt:-6,42,6',5,8),(27,'head:0',9,4)],face=((0,0),(21,0),(25,200),(30,360),(38,360)))); g['px']=X
        f1=cat_fp([({c:v[:12*SR+1] for c,v in fp_tap().items()}),fp_tap(),fpkeys(6,{0:FPL,3:FA,6:FA},FPL),rep_fp(fp_solo(),78),fpkeys(12,{0:FA,4:dict(g=(13,-7,-22),phi=-8,el=84,roll=0),12:FPL},FA)]); fs=[0,12]+SH(28,112); fkick(f1,[28,31]); g['fp']=fpsolve(f1,'leek',qshot(fs,'leek:9',face=((0,0),),moves=[])); g['fs']=fs
        f2=cat_fp([fpkeys(5,{0:FPL,3:dict(g=(14,-12.5,-17),phi=-14,el=14,roll=30),5:dict(g=(14,-12.5,-17),phi=-14,el=14,roll=30)},FPL),fp_jet(),fpkeys(26,{0:dict(g=(14,-12.5,-17),phi=-14,el=14,roll=30),5:dict(g=(11,-5,-24),phi=-4,el=86,roll=0),18:dict(g=(11,-5,-24),phi=-4,el=86,roll=0),26:FPL},FPL)]); g['fpj']=fpsolve(f2,'leek',quaver('pt:-9,7,-26',face=((0,20),),K=dict(blink=[(0,1),(44,1),(48,0)])))
    return G_
def cut(c,n): return {k:v[:int(n*SR)+1] for k,v in c.items()}
def rep_(f,n): return cut(f(),n)
def fade_(b,a,n,k=2):
    """b starts while a was still finishing"""
    o={}; m=int(k*SR); i0=12*SR
    for c in b:
        v=b[c][:int(n*SR)+1].copy() if n*SR+1<=len(b[c]) else b[c].copy(); w=S1(np.arange(m+1)/m).reshape(-1,*[1]*(v.ndim-1)); A=a[c][i0:i0+m+1]
        if len(A)==m+1 and c not in('wx','wy','wz','wyaw'): v[:m+1]=A*(1-w)+v[:m+1]*w
        o[c]=v
    return o
def cat_fp(L): return {k:np.concatenate([c[k][:-1] for c in L[:-1]]+[L[-1][k]]) for k in L[0]}
def rep_fp(c,n): i=np.arange(int(n*SR)+1)%(len(c['phi'])-1); return {k:v[i] for k,v in c.items()}
SEGS=[dict(v='main',t0=0,t1=162,label='Note Bullets',sub='tap = a flick, hold = a solo'),dict(v='slow',t0=68,t1=94,speed=.4,label='Slower: Quaver does the shooting'),dict(v='jet',t0=2,t1=0,label='Firing down: the leek rocket'),dict(v='push',t0=2,t1=48,label='Firing at a wall: pushed back'),dict(v='walk',t0=0,t1=74,label='What others see',sub='his legs keep walking while he plays'),dict(v='fp',t0=-4,t1=122,label='What ducky sees'),dict(v='fpj',t0=0,t1=72,label='What ducky sees: the rocket')]
SEGS[2]['t1']=124
def hits_main(): 
    H=[]
    for i,s0 in enumerate(G()['shots']): j=[0,2,1][i] if i<3 else (i//3)%3; H.append((s0+aim_at(j)[2]/V,j))
    return H
def pulse(s,b,t,shots):
    for i,s0 in enumerate(shots):
        q=t-s0
        if 0<=q<5: s.ring(b[0],b[2],7+q*5,1.5,('h','t'),keep=1-C1((q-1.5)/3.5),seed=i%7)
def draw(seg,t):
    g=G(); s=Scene(); s.time=t; v=seg['v']
    if v in('main','slow'):
        F=g['main']; world(s); flock(s,t); W,_,_=put(s,F,t); targets(s,t,hits_main(),TG); js=[0,2,1]
        volley(s,F,t,g['shots'],lambda s0:aim_at(js[g['shots'].index(s0)] if s0<40 else (g['shots'].index(s0)//3)%3)[:2],lambda s0:aim_at(js[g['shots'].index(s0)] if s0<40 else (g['shots'].index(s0)//3)%3)[2]); pulse(s,(0,0,0),t,[q for q in g['shots'] if q>44])
        if 46<t<150:                                                   # the stage lights up while he plays
            k=C1((t-48)/8)*C1((HOLD[1]+5-t)/5); n=20; H=np.array([k*(1.2+3.2*(.5+.5*math.sin(t*1.05+i*2.3))*math.exp(-(t%3)/3)+1.2*math.sin(t*.5+i)) for i in range(n)]); eqbars(s,(0,0,0),34,n,np.maximum(H,0),w=4)
        if t>=HOLD[1]+3.8: q=t-HOLD[1]-4; notes_(s,[(('8t','2t','8p','4w')[i%4],[math.cos(i*1.05)*q*3,34+q*2.6-.09*q*q,math.sin(i*1.05)*q*3],q*18+i*60,.6*C1((14-q)/5)) for i in range(6)]) if 0<q<14 else None
        for s0,a in((TAPS[0],0),(TAPS[1],1),(TAPS[2],2)):
            if s0<t<s0+3.2: trail(s,F,t,min(2.2,t-s0),25,33,seed=a)
        s.light(W['leek'][1],(20,60,56),46) if t>46 else None; s.shake=.35*max([math.exp(-(t-q)/.8) for q in g['shots'] if q<=t and q>44]+[0])
        K=cam_keys([(0,(28,96,22,20,0,42)),(20,(52,100,18,20,6,44)),(40,(78,104,18,20,14,46)),(54,(38,92,12,21,0,46)),(80,(-18,80,9,22,0,48)),(104,(-60,96,14,21,6,48)),(124,(-20,86,20,22,0,44)),(140,(16,92,14,25,0,46)),(162,(20,92,22,20,0,42))],t)
        if v=='slow': K=np.array([np.interp(t,[68,94],[24,-12]),62,24,25,0,42])
        return s.draw(*orbit((0,0,0),K))
    if v=='jet':
        F=g['jet']; b=at(F,t)[0]['base'][1]; world(s); flock(s,t,scare=(9,(0,0),.6)); put(s,F,t)
        for i,s0 in enumerate(g['js']):
            if 0<=t-s0<26: W=at(F,s0)[0]; R,p=W['leek']; h=max(6.,p[1]-25*LS); r=rnd(i,6); shot(s,t-s0,p+[0,-20*LS,0],p+R@np.array([0,27*LS,0]),(lambda d:d/np.linalg.norm(d))(np.array([r.uniform(-.06,.06),-1,r.uniform(-.06,.06)])),h,i)
        if 9<=t<34: 
            for i,s0 in enumerate(g['js'][:8]): dirt(s,t-s0-.6,(0,1,0),6,2.6,11,1.7,seed=s0,spread=5)
        k=g['jland']; W=at(F,t)[0]; R,p=W['leek']
        if t>=k: chunks(s,t-k,b,14,2.6,9,('h','t','dust','w'),1.4,.12,.4,seed=2); s.ring(0,0,5+(t-k)*4,2,keep=1-C1((t-k-1)/5))
        if 56<t<k: rising(s,p+R@np.array([0,14*LS,0])-[0,6*LS,0],t,rate=.9,r=9,h=20,life=12)
        s.shake=.5*max([math.exp(-(t-q)/.8) for q in g['js'] if q<=t]+[0])+(1.1*math.exp(-(t-k)/1.5) if t>=k else 0); y=b[1]; ya=np.interp(t,np.arange(len(g['jy'])),np.convolve(np.pad(g['jy'],6,'edge'),np.ones(13)/13,'valid')); cam=np.array([math.sin(-.6+t*.008)*118,16+ya*1.03,-math.cos(-.6+t*.008)*118]); yy,pp=aim(cam,(0,ya+20,0)); return s.draw(cam,yy,pp,52)
    if v=='push':
        F=g['push']; b=at(F,t)[0]['base'][1]; world(s); put(s,F,t); m=wall(); gg=m.geo(m.world({}),s.tex,0.); s.add(gg); s.shadow(gg[0])
        for i,s0 in enumerate((8,11,14,17,20)):
            z=np.interp(s0,np.arange(len(g['px'])),g['px']); o=np.array([0,22.7,z])
            if 0<=t-s0<14: W,_,q=at(F,s0+.3); shot(s,t-s0,o,q['P']+q['R']@np.array([0,3.4,-3]),(0,0,-1.),z+44-1,i)
            if 0<=t-s0<9: dirt(s,t-s0,(2,.8,b[2]-5),7,2.2,9,1.5,seed=s0,spread=3); chunks(s,t-s0-.8,(0,22,-42),8,2.6,9,('stone','stone2','h'),1.6,.2,.8,seed=s0,glow=0.)
        k,X,Z=s.area(0,0,120); m_=(np.abs(np.abs(X-.4)-3)<1.3)&(Z<b[2]-3)&(Z>-4)&(N3[k]>.25); s.put(k,m_,'dirt2'); s.shake=.8*max([math.exp(-(t-q)/.9) for q in(8,11,14,17,20) if q<=t]+[0]); K=cam_keys([(0,(80,128,20,18,20,46)),(20,(64,118,16,18,14,46)),(30,(40,92,18,20,0,44)),(48,(26,88,22,20,0,42))],t); return s.draw(*orbit((0,0,b[2]),K))
    if v=='walk':
        F=g['walk']; b=at(F,t)[0]['base'][1]; s.c=np.round(b[[0,2]]); world(s); flock(s,t); put(s,F,t); TT=[(x,z-190) for x,z in TG]; H=[]
        for i,s0 in enumerate(SH(0,84)):
            z0=-3.45*s0; p=np.array([TT[(i//3)%3][0],20,TT[(i//3)%3][1]]); o=np.array([0,22.7,z0]); d=p-o; L=np.linalg.norm(d)-6; d/=np.linalg.norm(d); H.append((s0+L/V,(i//3)%3))
            if 0<=t-s0<26: q=at(F,s0+.3)[2]; shot(s,t-s0,o,q['P']+q['R']@np.array([0,3.4,-3.2]),d,L,i)
        targets(s,t,H,TT); pulse(s,b,t,SH(0,84)); y,p=aim((np.interp(t,[0,74],[-96,-70]),30,b[2]-np.interp(t,[0,74],[70,30])),(0,17,b[2]-14)); return s.draw((np.interp(t,[0,74],[-96,-70]),30,b[2]-np.interp(t,[0,74],[70,30])),y,p,50)
    if v=='fp':
        F=g['fp']; u=min(max(t,0),F['n']/SR-.4); world(s); flock(s,t); H=[]; fs=g['fs']
        for i,s0 in enumerate(fs):
            j=[0,2][i] if i<2 else (i//4)%3; H.append((s0+aim_at(j)[2]/V,j))
            if 0<=t-s0<28: o,d,L=aim_at(j); q=at(F,s0+.2)[2]; shot(s,t-s0,o,EYE+q['P']+np.array([0,1.6,-5]),d,L,i)
        targets(s,t,H,TG); fpput(s,F,u); yw=np.interp(t,[-4,0,8,12,26,30,39,42,51,54,62,66,75,78,86,90,99,102,112],[-11,-11,-11,12.5,12.5,-11,-11,0,0,12.5,12.5,-11,-11,0,0,12.5,12.5,-11,-11]); s.shake=.25*max([math.exp(-(t-q)/.8) for q in fs if q<=t]+[0]); return cross(s.draw((0,25.9,0),yw,2.,70))
    F=g['fpj']; world(s); flock(s,t,scare=(3,(0,0),.6)); y=np.interp(t+7,np.arange(len(g['jy'])),g['jy']); pit=float(np.interp(t,[0,3,42,50,64,72],[4,66,66,20,40,6])); fpput(s,F,min(t,69.5)); s.shake=.35*math.exp(-(t%3)/.8)*(t<43)
    for i,s0 in enumerate(SH(2,43)):
        if 0<=t-s0<26: h=np.interp(s0+7,np.arange(len(g['jy'])),g['jy']); pr=66*D; d=np.array([0,-math.sin(pr),-math.cos(pr)]); o=np.array([0,22.7+h,0]); shot(s,t-s0,o,o+d*20+np.array([8.5,0,0])+np.array([0,-math.cos(pr),math.sin(pr)])*7,d,(o[1])/math.sin(pr),i)
    return cross(s.draw((0,25.9+y,0),0,pit,70))
@functools.lru_cache(None)
def wall():
    m=Model('wall',256); m.bone('w',None,(0,0,0)); r=np.random.default_rng(3); m.box('w',(-48,0,-62),(48,64,-44),lambda f,i,j,w,h:jit((132,120,112) if (j%8 and (i+(j//8%2)*8)%16) else (96,86,82),r.uniform(-.05,.05))); return m.ready()
from art import jit
def events(seg):
    v=seg['v']; g=G(); PT=[2**(k/12) for k in(-9,-7,-5,-2,0,3,5,7,10,12)]; r=np.random.default_rng(39); P=lambda i:PT[(i*7+3*(i//3))%10]
    S={'main':g['shots'],'slow':g['shots'],'jet':g['js'],'push':[8,11,14,17,20],'walk':SH(0,84),'fp':g['fs'],'fpj':SH(2,43)}[v]; E=[(s,'pling',P(i),.75) for i,s in enumerate(S)]+[(s,'bell',P(i)/2,.35) for i,s in enumerate(S)]
    if v in('main','slow','walk','fp'): E+=[(s+5.4,'thud',2.4,.14) for s in S]+[(s,'kick' if i%4==0 else 'hat',1.,.4) for i,s in enumerate(S) if s>27]
    if v=='main': E+=[(8,'whoosh',1.5,.7),(20,'whoosh',1.7,.7),(32,'whoosh',1.5,.7)]+[(HOLD[1]+6.4,'pling',q,.7) for q in(.5,.75,1.,1.5)]+[(HOLD[1]+6.4,'kick',1,.8)]
    if v=='jet': E+=[(g['jland'],'thud',1.3,.6),(54,'whoosh',.8,.6),(g['jland']+8,'quack',1.1,.8)]
    if v=='push': E+=[(s+.3,'step',.7,.8) for s in S]+[(26,'quack',1.4,1.)]
    return E
if __name__=='__main__': import s3; main(s3)
