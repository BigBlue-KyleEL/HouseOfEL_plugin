"""Skill 7, the hidden ones. Leek Pearl: the leek leaves on the click like a javelin, Quaver on board; where it lands he stands and pulls it out.
Encore: the 39th hit in a row. Seven bell notes three ticks apart = seven poses, then a bow. Mobs hold still for 117 ticks."""
from film import *; from s1 import LR,AR,leek_ready,leek_walk,qleek,beatfp; from s3 import qshot,SH,solo,solo_in,shot,EYE,FA,fkick,fp_solo,cat_fp,rep_fp,strum,GP
HIDE=dict(ty=-400)
def pearl(n=16):
    """he is sneaking when he throws: all the wind-up is already in the crouch"""
    K={0:dict(yaw=-30,twist=-20,lean=16,up=-2.2,ra=(30,150),phi=0,el=24,roll=0,hy=0,hp=6,la=(10,96),fr=(4.4,5.2,0),fl=(-2.8,-4.2,0)),1.6:dict(yaw=6,twist=34,lean=30,up=-1.6,ra=(-24,86),la=(130,40),hy=0,hp=10,fr=(3.4,4.8,.6),fl=(-3.0,-6.4,0)),3.6:dict(yaw=14,twist=30,lean=34,up=-1.2,ra=(-40,44),la=(140,56),fr=(2.6,9.0,5.0),fl=(-2.4,-4.4,0),hp=16),
      6:dict(yaw=8,twist=16,lean=20,up=-.4,ra=(-24,40),fr=(2.8,7.8,3.2),la=(110,40)),9:dict(yaw=-6,twist=0,lean=0,up=.2,ra=(6,40),la=(-24,146),fr=(3.4,2.4,0),fl=(-2.4,-1.8,0),hp=14),13:dict(la=(-26,150),hp=16,lean=-3),16:dict(LR,la=(-24,146),ra=(8,30),hp=14)}
    return keys(n,K,LR)
def land(n=30):
    """there he is, holding on to a leek that is stuck in the ground. One tug. Two. Then it comes out all at once"""
    S=dict(yaw=-10,twist=0,gk=1,cx=0,cy=15.5,cz=-9.,phi=0,el=-72,roll=0,two=1,tr=1,rs=-4,ls=-1,hy=0)
    K={0:{**S,'lean':50,'up':-2.4,'hp':-22,'hz':.6,'fr':(4.4,-1.6,0),'fl':(-4.2,2.4,0)},4:{**S,'lean':46,'up':-1.4,'hp':-14,'hz':1.2},7:{**S,'lean':37,'up':-1.2,'hp':4,'hz':2.6},8.5:{**S,'lean':50,'up':-2.2,'hz':.8,'hp':-16},12:{**S,'lean':38,'up':-2.2,'hz':3.4,'fr':(4.8,-5.4,0),'fl':(-4.4,-4.4,0),'hp':6},14:{**S,'lean':33,'up':-2.4,'hz':4.2,'hp':14},
      15.4:dict(gk=0,two=0,tr=0,lean=-30,up=1.,hz=5.4,ra=(16,140),phi=14,el=60,la=(60,120),hp=26,fr=(3.8,-6.8,2.6),fl=(-3.2,1.0,0)),18:dict(lean=-12,ra=(14,150),phi=10,el=100,la=(76,100),hz=3.,fr=(3.8,3.4,0),up=-.8,hp=10),22:dict(lean=6,hz=.4,phi=40,el=84,ra=(20,96),la=(24,30),hp=-4,up=-.6,yaw=-14),30:{**LR,'gk':0,'two':0,'tr':0}}
    c=keys(n,K,LR); t=T(n); q=((t>5)&(t<15)); c['lean']+=q*1.2*np.sin(t*3.4); stick(c,lambda q:1.,lambda q:(1.2+.25*math.sin(q*3.9)*(5<q<15),float(np.interp(q,[0,4,7,8.5,12,14,15.4],[7.6,7.6,8.4,7.7,9.0,9.8,12])),float(np.interp(q,[0,14,15.4],[-12.4,-11.6,-9])))); return pin(c,None,leek_ready())
POSES=[dict(ra=(60,120),la=(50,40),phi=60,el=50,side=-6,yaw=-20,hx=1.4,hp=6,hy=20,fr=(5.4,1,0),fl=(-2.4,0,0)),dict(ra=(30,60),la=(70,130),phi=40,el=20,side=7,yaw=20,hx=-1.4,hp=8,hy=-24,fr=(2.4,0,0),fl=(-5.6,1,0)),dict(ra=(-20,100),la=(60,60),phi=-50,el=30,lean=8,twist=20,yaw=10,up=-1.6,hp=-6,hy=0,fr=(4,-3,0),fl=(-3.6,3.4,0)),
       dict(ra=(20,170),la=(30,50),phi=0,el=88,lean=-8,up=1,hp=30,hy=0,yaw=0,fr=(2.2,.4,0),fl=(-2.2,0,0)),dict(ra=(80,96),la=(80,96),phi=88,el=10,lean=0,up=-.4,yaw=0,hp=4,fr=(5.4,0,0),fl=(-5.2,0,0)),dict(ra=(20,40),la=(-30,150),phi=130,el=30,lean=6,side=5,yaw=-30,twist=-10,up=-1.4,hp=0,hy=12,fr=(5,3.4,0),fl=(-3.4,-3,0)),
       dict(ra=(24,158),la=(40,46),phi=26,el=66,lean=-12,side=-4,up=-.6,hp=24,hy=-8,yaw=-24,twist=6,fr=(6,3.6,0),fl=(-4,-2.6,0))]
def encore(n=58):
    """a new pose on every bell note (3 ticks each), a full turn between the 4th and 5th, hold the last one, bow"""
    K={0:dict(LR,ra=(10,80),phi=60,el=50,up=-1.6,lean=6)}; Y=[0,0,0,180,360,360,360]
    for i,p in enumerate(POSES):
        a=dict(roll=0,side=0,twist=0,hx=0,lean=0,up=0); a.update(p); a['yaw']=a['yaw']-Y[i]; a['phi']=a['phi']; K[i*3+1.7]=a; K[i*3+2.8]=dict(a,up=a['up']-.5)
    K[27]=dict(K[19.7]); K[30]=dict(K[19.7],lean=-15,hp=28); K[35]=dict(yaw=-360,lean=40,hp=-34,ra=(66,66),la=(-34,64),phi=92,el=10,up=-1.2,side=0,twist=0,hy=0,fr=(2.4,3.6,0),fl=(-2.4,-1.8,0),roll=40); K[41]=dict(K[35],lean=44); K[47]=dict(lean=-4,hp=8,ra=(24,80),phi=80,el=62,la=(20,20),up=.2,yaw=-366); K[58]={**LR,'yaw':LR['yaw']-360}
    return pin(keys(n,K,LR),None,leek_ready())
def q_enc(): return quaver('head:0',moves=[(1,'pt:0,48,0',5,2),(21,'tip:0',5,5),(31,'pt:-9,14,-12',5,4),(44,'head:0',9,7)],face=((0,0),(6,0),(18,720),(58,720)),sing=[(1,20)],K=dict(bp=[(0,0),(32,0),(35,34),(41,34),(44,0)],size=[(0,1),(1,1.4),(5,1.2),(21,1.2),(24,1)],wing=[(0,0),(2,60),(20,60),(24,0),(34,0),(36,60),(41,60),(43,0)]),beat=.5)
CL=dict(pearl_throw=(pearl,'leek',lambda:quaver('head:0',K=dict(vis=[(0,0),(16,0)])),0),pearl_land=(land,'leek',lambda:quaver('bulb:0',moves=[(15,'pt:-8,44,8',6,8),(22,'head:0',7,3)],face=((0,0),(15,0),(21,540),(30,720)),K=dict(br=[(0,0),(3,16),(6,-16),(9,12),(12,-8),(14,0)],blink=[(0,1),(5,1),(6,0)])),0),encore=(encore,'leek',q_enc,0))
def fp_land(n=30): S=dict(g=(4,-17,-17),phi=-4,el=-50,roll=0); return fpkeys(n,{0:S,7:{**S,'g':(5,-15,-16)},8.5:S,13:{**S,'g':(6,-13.5,-15)},14.2:dict(g=(12,-12,-19),phi=-6,el=10),15.4:dict(g=(16,-7,-24),phi=-4,el=70),18:dict(g=(15,-4,-25),phi=-8,el=96),30:FPL},FPL)
def fp_enc(n=58):
    K={0:FA}; 
    for i in range(7): K[i*3+1.7]=dict(g=(13+2.5*(i%2),-10-2*(i%3),-23),phi=(-30,24)[i%2],el=(60,80,50)[i%3],roll=60*i)
    K[24]=dict(K[19.7]); K[34]=dict(g=(14,-18,-19),phi=-20,el=30,roll=360); K[41]=dict(K[34]); K[58]={**FPL,'roll':368}; return fpkeys(n,K,FPL)
FPC=dict(pearl_land=(fp_land,'leek',0),encore=(fp_enc,'leek',0))
# ---------------------------------------------------------------- Leek Pearl: a real ender pearl arc, 1.5 blocks a tick, gravity 0.03, drag 0.99
TT=14; PIT=24*D
def flight():
    p=np.array([0,24.2,0.]); v=np.array([0,math.sin(PIT),-math.cos(PIT)])*1.5*16; O=[p.copy()]
    for _ in range(200):
        v=v*.99; v[1]-=.03*16; p=p+v; O.append(p.copy())
        if p[1]<4: break
    return np.array(O)
ARC=flight(); TL=TT+len(ARC)-1; ZL=ARC[-1][2]
pos=lambda q:np.array([np.interp(q,range(len(ARC)),ARC[:,i]) for i in range(3)])
def flying(s,q,t,fp=False):
    """the leek as a javelin, wobbling, Quaver riding it like a bull"""
    p=pos(q); d=pos(q+.4)-pos(q-.2); d/=np.linalg.norm(d); el=math.degrees(math.asin(d[1])); R=frame(np.array([3*math.sin(t*1.9)]),np.array([el+2.5*math.sin(t*1.7)]),np.array([t*22]))[0]; m=get('leek'); w=[(6*math.sin(t*2.1+i),-20-6*math.sin(t*1.7+i)) for i in range(7)]; L={('leaf%d'%i):(Rx(w[i][0]),np.zeros(3)) for i in range(5)}; g=m.geo(m.world(L,(R,p)),s.tex,.08); s.add(g); s.shadow(g[0])
    up=np.array([0,1.,0])-d*d[1]; up/=np.linalg.norm(up); Q=dict(P=p+d*5*LS+up*1.9*LS,R=Rx(el*.8)@Rz(9*math.sin(t*1.3)),wing=55+40*math.sin(t*2.4),beak=1.,blink=float(math.sin(t*.7)>.7),fx=-50,fz=10*math.sin(t*2),bp=-12+8*math.sin(t*1.5),br=10*math.sin(t*1.3),by=0,bh=.6*abs(math.sin(t*1.3)),step=0,tuck=0,vis=1,size=1); g=qgeo(s,Q); s.add(g); s.shadow(g[0])
    ts=np.linspace(max(0,q-9),q,30); P=np.array([pos(a)-d*6*LS*(a==q) for a in ts]); k=len(P); stave(s,P,np.repeat([up],k,0),np.linspace(2.,6.5,k)[:,None],100,(0,.4)) if q>1 else None
    if fp: return
    notes_(s,[(('8t','8p','2t','8w')[i%4],pos(max(0,q-1.2-i*1.5))+[4*math.sin(i*2.2),3*math.cos(i*1.9)-.1*(i*1.5)**1.5,0],t*12+i*40,.42*C1(1-i/7)) for i in range(6) if q>1.2+i*1.5])
    for i in range(3): r=rnd(int(t/1.4),i,9); bolt(s,p-d*(8+20*r.random())+r.uniform(-4,4,3),p-d*(24+26*r.random())+r.uniform(-6,6,3),int(t/1.4)*3+i,.5)
def stuck(c):
    return c
G_={}
JN=(-9,-7,-5,-2,0,3,5); E0=30                                       # tick of hit number 39 in the Encore scene
FR_=[(-52,-62),(44,-78),(4,-92),(-78,-14),(70,-24)]
def G():
    if not G_:
        a=cat([sneak(),pearl(),{k:np.repeat(v[-1:],60*SR+1,0) for k,v in pearl().items()}]); G_['throw']=solve(a,Q=quaver('head:0',moves=[(6,'leek:7',5,4)],face=((0,0),(10,0)),K=dict(vis=[(0,1),(TT,1),(TT+.1,0)])))
        b=cat([land(),rep(leek_ready(),30)]); G_['land']=solve(b,Q=quaver('bulb:0',moves=[(15,'pt:-8,44,8',6,8),(22,'head:0',7,3)],face=((0,0),(15,0),(21,540),(30,720)),K=dict(br=[(0,0),(3,16),(6,-16),(9,12),(12,-8),(14,0)],blink=[(0,1),(5,1),(6,0)])))
        c=cat([rep(solo(),30),encore(),rep(leek_ready(),30)]); sh=SH(0,25); K=qshot(sh,'head:0'); G_['enc']=solve(c,Q=quaver('head:0',moves=[(E0+1,'pt:0,48,0',5,2),(E0+21,'tip:0',5,5),(E0+31,'pt:-9,14,-12',5,4),(E0+44,'head:0',9,7)],face=((0,0),(E0+6,0),(E0+18,720),(E0+58,720)),sing=[(E0+1,E0+20)],K=dict(beak=sum([[(s_-.1,0),(s_,1),(s_+1.4,.6),(s_+2.3,0)] for s_ in sh],[]),bp=[(0,0),(E0+32,0),(E0+35,34),(E0+41,34),(E0+44,0)],size=[(0,1),(E0,1),(E0+1,1.4),(E0+5,1.2),(E0+21,1.2),(E0+24,1)],wing=[(0,0),(E0+2,60),(E0+20,60),(E0+24,0),(E0+34,0),(E0+36,60),(E0+41,60),(E0+43,0)]))); G_['sh']=sh
        G_['fpl']=fpsolve(fp_land(),'leek',quaver('leek:-5',moves=[(15,'pt:-8,4,-30',6,3),(22,'leek:12',7,3)],face=((0,180),(15,180),(21,500),(30,700)))); f=cat_fp([rep_fp(fp_solo(),30),fp_enc()]); G_['fpe']=fpsolve(f,'leek',quaver('leek:9',moves=[(E0+1,'pt:-9,8,-36',5,2),(E0+44,'leek:12',9,5)],face=((0,0),(E0+1,0),(E0+5,180),(E0+20,900),(E0+44,900),(E0+58,1060)),sing=[(E0+1,E0+20)]))
    return G_
def sneak(): return keys(TT,{0:LR,5:LR,9:dict(yaw=-20,twist=-12,lean=22,up=-2.4,ra=(20,84),phi=60,el=66,la=(16,30),hy=6,hp=-2,fr=(4.2,3.6,0),fl=(-2.6,-3.0,0)),12.6:dict(yaw=-32,twist=-24,lean=14,up=-2.4,ra=(34,150),phi=0,el=22,roll=0,hy=0,hp=6,la=(8,98),fr=(4.4,5.2,0),fl=(-2.8,-4.2,0)),14:dict(yaw=-30,twist=-20,lean=16,up=-2.2,ra=(30,150),phi=0,el=24,roll=0,hy=0,hp=6,la=(10,96),fr=(4.4,5.2,0),fl=(-2.8,-4.2,0))},LR)
def crowd(s,t):
    """the audience: hopping mad until the 39th note, then perfectly still"""
    q=t-E0
    for i,(x,z) in enumerate(FR_):
        a=math.hypot(x,z); d=np.array([-x,-z])/a; tq=(min(t,E0+a/50)+i*2.7)%9.75; h=5*max(0,math.sin(tq/6*math.pi)) if tq<6 else 0; f=(E0-min(t,E0))*.45; p=(x-d[0]*f,z-d[1]*f); yaw=math.degrees(math.atan2(d[0],-d[1])); fz=q>a/50; k=0 if not fz else C1((q-a/50)/2)
        hit=any(0<=t-(s0+3.4)<.8 for j,s0 in enumerate(G()['sh']) if (j//2)%5==i); grump(s,p,yaw,h if not fz else max(h,1.5),0 if not fz else 6*math.sin(i*2),0,0,flash=hit or (fz and q-a/50<.8))
        if fz and q<117:
            c=np.array([p[0],19+h,p[1]]); notes_(s,[(('8t','8w','8p')[j],c+[math.cos(t*.16+j*2.09+i)*9,1.2*math.sin(t*.2+j),math.sin(t*.16+j*2.09+i)*9],t*6+j*90,.34*k) for j in range(3)]); icon(s,ICON['pause'],c+[0,10,0],-30 if t<1e9 else 0,1.15,col='h',col2='h',keep=k); s.ring(p[0],p[1],9.5*k,1.6,('w','t'),seed=i)
def burst(s,q,fp=False):
    """encore: one huge note, 39 small ones, five spotlights that are the lines of a stave"""
    if q<0: return
    s.sky=mix_sky(float(np.interp(q,[0,1,3,46,60],[0,.0,.62,.55,.08])))
    for i,(w,sp) in enumerate(((7,17),(4,12))): s.ring(0,0,8+sp*q**.85,w,keep=1-C1((q-4)/7),seed=i+1) if q<14 else None
    chunks(s,q,(0,44,0),60,8,15,('w','h','t','p','t','d'),2.,.13,.9,seed=3); L=[]
    for i in range(39):
        a=i*2.399; r=rnd(i,12); f=1-math.exp(-q/7); R=20+(26+66*r.random())*f; y=40+(14+34*r.random())*f-.012*q*q*r.uniform(.6,1.4); L.append((('8t','8w','2t','8p','4t','2p')[i%6],(math.cos(a+q*.02)*R,max(3,y),math.sin(a+q*.02)*R),q*9+i*50,.9*C1(q/2)*C1((52-q-(i%9))/8)*r.uniform(.6,1.1)))
    if fp: L=[l for l in L if not(abs(math.atan2(l[1][0],-l[1][2]))<.3)]
    notes_(s,L)
    k=C1(q/3)*C1((50-q)/8)
    if k>0 and not fp:                                                # the big one over the stage
        z=(3.6+.5*math.exp(-(q%3)/.8)*(q<21))*S1(q/2.5); 
        if q<30: notes_(s,[('2t',(0,92+3*math.sin(q*.2),0),q*7,z*C1((30-q)/4))])
        for i in range(5):
            x=(i-2)*17; tx=(i-2)*(17+5*math.sin(q*.13+i)); seg(s,[(x*2.6,240,60)],[(tx,1,26-3*abs(i-2))],np.interp(q,[0,3,50],[3,1.5,.8])*k,('h','t','w','t','h')[i])
    circle(s,np.zeros(3),q*2,44*S1(q/5),1,1,C1((52-q)/8),1. if q%3<1.4 and q<21 else .5); n=26; H=np.array([k*(2+9*math.exp(-(q%3)/2)*(.5+.5*math.sin(i*2.2+q//3)) if q<21 else k*(1.5+2*math.sin(q*.6+i)**2)) for i in range(n)]); eqbars(s,(0,0,0),54,n,H,yaw=q); s.light((0,40,0),tuple(np.array([60,180,170])*(.35+.65*math.exp(-q/8))),150)
    if q<30 and not fp: number(s,'39',(0,68,0),np.interp(q,[0,30],[-26,-8]),2.7*S1(q/2),col='w',col2='p',keep=C1((30-q)/4))
SEGS=[dict(v='pearl',t0=0,t1=TL+50,label='Leek Pearl',sub='sneak + right click: Quaver flies first class'),dict(v='pslow',t0=TL+2,t1=TL+24,speed=.5,label='Slower: stuck ... stuck ... not stuck'),dict(v='pfp',t0=4,t1=TL+30,label='What ducky sees: Leek Pearl'),dict(v='enc',t0=0,t1=E0+84,label='Encore',sub='39 hits in a row: seven notes, seven poses, one bow'),dict(v='eslow',t0=E0-1,t1=E0+22,speed=.45,label='Slower: the seven poses'),dict(v='eothers',t0=E0-8,t1=E0+62,label='What others see',sub='the audience is not allowed to move'),dict(v='efp',t0=6,t1=E0+58,label='What ducky sees: Encore')]
def draw(seg,t):
    g=G(); s=Scene(); s.time=t; v=seg['v']
    if v[0]=='p':
        q=t-TT; ld=t-TL
        if v=='pfp':
            z=0 if ld<0 else ZL; s.c=np.round(np.array([0,(ZL/2) if ld<0 else ZL])); runworld(s,z)
            if 2.2<=q and ld<0: flying(s,q,t,True)
            if ld<0: F=fpsneak(); fpput(s,F,min(t,F['n']/SR-.4),leek=t<TT,quav=t<TT); return cross(s.draw((0,25.9-3.5*C1((t-6)/3)*(t<TT+6),0),0,float(np.interp(q,[0,12,len(ARC)-1],[-14,-12,2])),70))
            landfx(s,ld,-9); e_=np.array([0,25.9,ZL]); s.g=[tuple(x[k] if i<4 else x for i,x in enumerate(g_)) for g_ in s.g for k in [np.linalg.norm(g_[0].mean(1)-e_,axis=1)>(30 if len(g_)<6 else 0)]]; fpput(s,g['fpl'],min(ld,29.6)); s.shake=1.5*math.exp(-ld/2); return cross(s.draw((0,25.9,ZL),0,float(np.interp(ld,[0,12,16,24],[24,22,-6,2])),70))
        zc=0 if q<0 else pos(min(q,len(ARC)-1))[2]; s.c=np.round(np.array([0,np.clip(zc,ZL,0)])); runworld(s,zc)
        if ld<0:
            F=g['throw']; W,lv,qq=put(s,F,t,leek=t<TT); 
            if q>=0: flying(s,q,t); chunks(s,q,(4,30,-14),16,3,8,('w','h','t','p'),1.4,.1,.6,seed=3); s.ring(0,0,6+q*4,2,keep=1-C1((q-1.5)/4)) if q<7 else None
            p=np.array([0,20,0.]) if q<0 else pos(q); k=S1((q-1)/9); look=np.array([0,20,0])*(1-k)+p*k; a=np.interp(t,[0,TT,TT+12,TL],[52,66,84,110])*D; r=np.interp(t,[0,TT,TT+12,TL],[92,96,120,130]); cam=np.array([0,16,0])*(1-k)+(p*[1,.7,1]+[0,4,0])*k+np.array([math.sin(a)*r,4,-math.cos(a)*r]); cam[1]=max(cam[1],8); yy,pp=aim(cam,look); return s.draw(cam,yy,pp,48)
        F=dict(g['land']); F['W']={k:(R,p+np.array([0,0,ZL])) for k,(R,p) in F['W'].items()}; F['Q']=dict(F['Q'],P=F['Q']['P']+np.array([0,0,ZL])); put(s,F,ld,flash='w' if ld<.7 else None); landfx(s,ld)
        if 15<ld<18.5: trail(s,F,ld,min(2.4,ld-15),14,33,seed=3)
        K=cam_keys([(0,(110,130,10,16,0,48)),(5,(74,92,14,16,0,46)),(16,(50,92,14,22,0,48)),(30,(28,84,20,22,0,42)),(50,(20,84,22,20,0,42))],ld); 
        if v=='pslow': K=(np.interp(ld,[2,24],[-38,-62]),80,14,17,0,46)
        s.shake=1.6*math.exp(-ld/2)+(1.2*math.exp(-(ld-15)/1.5) if ld>=15 else 0); return s.draw(*orbit((0,0,ZL),K))
    q=t-E0; world(s); crowd(s,t); flock(s,t,beat=True,mobs=((-130,-130,'sheep',130),(136,-110,'sheep',235),(-120,80,'sheep',50))); burst(s,q,v=='efp'); s.shake=2.*math.exp(-q/3.) if q>=0 else 0
    if v=='efp':
        F=g['fpe']; sh=g['sh']
        for i,s0 in enumerate(sh):
            if 0<=t-s0<9: x,z=FR_[(i//2)%5]; o=EYE+[0,-3.2,0]; e=np.array([x,8,z])-o; Ld=np.linalg.norm(e)-8; qp=at(F,s0+.2)[2]; shot(s,t-s0,o,EYE+qp['P']+np.array([0,1.6,-5]),e/np.linalg.norm(e),Ld,i)
        s.g=[tuple(x[k] if i<4 else x for i,x in enumerate(g_)) for g_ in s.g for k in [np.linalg.norm(g_[0].mean(1)-EYE,axis=1)>(26 if len(g_)<6 else 0)]]; fpput(s,F,min(t,F['n']/SR-.4))
        if 0<=q<34: number(s,'39',EYE+[-46,30,-80],180,2.*S1(q/2),col='w',col2='p',keep=C1((34-q)/4))
        return cross(s.draw(EYE,float(np.interp(t,[0,5,7,11,13,17,19,23,E0,E0+20],[-38,-38,26,26,3,3,-60,-60,0,0])),4.,70))
    F=g['enc']; put(s,F,t); sh=g['sh']
    for i,s0 in enumerate(sh):
        if 0<=t-s0<9: x,z=FR_[(i//2)%5]; o=EYE+[0,-3.2,0]; e=np.array([x,8,z])-o; Ld=np.linalg.norm(e)-8; qp=at(F,s0+.3)[2]; shot(s,t-s0,o,qp['P']+qp['R']@np.array([0,3.4,-3.2]),e/np.linalg.norm(e),Ld,i)
    if -8<q<0: number(s,str(37+int((q+8)//4)) if q<-0 else '39',(0,56,0),-26,1.7,col='w',col2='h')
    if 0<=q<21: 
        u=q%3; s.ring(0,0,8+u*5,2,('w','h','p'),keep=1-C1((u-1)/2),seed=int(q//3))
    if v=='eothers': cam=(np.interp(q,[-8,62],[-120,-84]),34,-np.interp(q,[-8,62],[130,138])); y,p=aim(cam,(0,38,0)); return s.draw(cam,y,p,58)
    if v=='eslow': K=(np.interp(q,[-1,22],[-6,-34]),96,12,27,0,48); return s.draw(*orbit((0,0,0),K))
    K=cam_keys([(0,(-40,104,18,22,0,48)),(E0-4,(-30,96,14,26,0,50)),(E0+2,(-26,128,14,40,0,62)),(E0+20,(-8,140,14,40,0,62)),(E0+30,(4,96,14,28,0,50)),(E0+42,(10,74,20,20,0,42)),(E0+60,(-14,112,30,20,-10,50)),(E0+84,(-26,120,34,18,-10,50))],t); return s.draw(*orbit((0,0,0),K))
def landfx(s,q,z0=-13):
    c=np.array([0,0,ZL]); dirt(s,q,c+[0,1,-6],30,4,14,2.2,seed=2,spread=8); chunks(s,q,c+[0,10,0],44,5,13,('w','h','t','p','d'),1.7,.13,.8,seed=1); s.ring(0,ZL,6+q**.8*13,4,keep=1-C1((q-2)/7),seed=2) if q<11 else None; notes_(s,[(('8t','8p','2t')[i%3],c+[math.cos(i*1.05)*q*2.4,8+q*2.2-.1*q*q,math.sin(i*1.05)*q*2.4],q*16+i*60,.6*C1((13-q)/5)) for i in range(6)]) if q<13 else None
    k,X,Z=s.area(1,ZL+z0,30); r=np.hypot(X,Z); a=np.arctan2(Z,X); cr=np.abs((a/(2*np.pi)*7+.12*np.sin(r*.4))%1-.5)<.9/np.maximum(r,2); s.put(k,((r<5)|(cr&(r<20)))&(N3[k]>C1((q-40)/14)),'dirt2')
    if q>=14.6: dirt(s,q-14.6,c+[1,2,z0],34,4.6,16,2.2,seed=9,spread=5,up=2.4)
def fpsneak():
    if 'fps' not in G_: G_['fps']=fpsolve(fpkeys(30,{0:FPL,6:FPL,10:dict(g=(18,-10,-17),phi=-4,el=52),13:dict(g=(21,-8,-15),phi=4,el=22),14:dict(g=(20,-8,-19),phi=2,el=18),30:dict(g=(20,-8,-19))},FPL),'leek',quaver('leek:12',face=((0,-20),(10,0))))
    return G_['fps']
def events(sg):
    v=sg['v']
    if v[0]=='p': return [(12,'whoosh',.9,.6),(TT,'whoosh',1.5,1.),(TT+1,'pling',1.5,.6),(TT+6,'quack',1.7,.8),(TT+16,'quack',1.9,.8),(TT+30,'quack',2.,.8),(TL,'thud',1.4,1.),(TL,'pling',.75,.7),(TL+7,'step',.6,1.),(TL+12,'step',.5,1.),(TL+15,'thud',2.2,.8),(TL+15,'whoosh',1.4,1.),(TL+18,'quack',1.4,1.)]
    P=(.84,1.,1.12,1.33,1.12,1.5,1.68)
    return [(s,'pling',2**(JN[i%7]/12),.7) for i,s in enumerate(G()['sh'])]+[(E0,'boom',1.3,.6),(E0,'crack',1.2,.4)]+[(E0+3*i,'bell',p,1.) for i,p in enumerate(P)]+[(E0+3*i,'ring',p/2,.5) for i,p in enumerate(P)]+[(E0+3*i,'kick',1.,.5) for i in range(7)]+[(E0+33+i*2,'hat',1.,1.) for i in range(10)]+[(E0+36,'quack',1.4,.8)]
if __name__=='__main__': import s7; main(s7)
