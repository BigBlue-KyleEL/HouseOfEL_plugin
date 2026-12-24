"""Skill 2: mode switch. Leek -> Aura: 40 ticks of channel, flash on 40, wings, landing, 78 in all (two bars of 39).
Aura -> Leek: the same 40-tick channel played as a cool-down, and a pop; 58 in all."""
from film import *; from s1 import LR,AR,leek_ready,aura_ready,aura_walk,leek_walk,qleek
FL=40
def up_():
    n=78; K={0:LR,2.5:dict(up=-1.2,lean=5,el=48,ra=(6,66),hp=-10,twist=-12),
      6:dict(ra=(16,96),phi=80,el=70,roll=40,up=.3,lean=-5,hp=6,hy=14,la=(20,40),two=0),10:dict(ra=(-16,64),phi=62,el=72,roll=20,yaw=-4,twist=0,side=0,lean=3,hy=0,hp=-24,two=1,la=(-20,60),fr=(2.2,.4,0),fl=(-2.0,-.2,0),up=-.5,hx=0),
      14:dict(ra=(-16,62),phi=58,el=70,roll=16,hp=-30,lean=6,two=1,up=-.9),20:dict(ra=(-15,66),hp=-24,lean=3,two=1,up=-.3,phi=50,el=74,roll=10),
      24:dict(ra=(-14,92),hp=-6,lean=-2,two=.9,up=.4),28:dict(ra=(2,150),phi=0,el=88,hp=30,lean=-9,two=0,la=(34,54),up=1.6,air=0,yaw=0,fr=(2.2,1.2,0),fl=(-2.0,-.6,0)),
      32:dict(ra=(6,170),hp=46,lean=-13,la=(62,78),up=6.5,air=1,phi=10,el=84,fr=(2.4,3.4,0),fl=(-2.2,1.2,0)),34.5:dict(ra=(4,166),hp=40,lean=-10,la=(58,80),up=10,phi=8,el=84),
      37:dict(ra=(-26,86),phi=10,el=80,roll=0,two=1,la=(-20,70),hp=-34,lean=24,up=11,fr=(2.0,-7.6,0),fl=(-2.0,-5.6,0),twist=0),39.6:dict(ra=(-27,82),phi=10,el=80,two=1,hp=-40,lean=28,up=10.6,fr=(2.0,-8.2,0),fl=(-2.0,-6.2,0),twist=0,la=(-20,66)),
      41.4:dict(ra=(72,112),phi=74,el=34,roll=20,two=0,la=(74,112),hp=44,lean=-24,up=17,fr=(3.4,5.6,0),fl=(-3.2,3.2,0)),44:dict(ra=(70,106),phi=78,el=26,roll=24,la=(72,104),hp=34,lean=-19,up=17.6),
      49:dict(ra=(66,96),phi=80,el=20,la=(68,94),hp=16,lean=-10,up=15.5,fr=(3.0,3.6,0),fl=(-2.8,1.6,0)),52:dict(ra=(68,110),phi=78,el=34,la=(70,108),hp=4,lean=-6,up=11,air=1,roll=30),
      56.4:dict(ra=(56,92),phi=66,el=44,la=(50,72),hp=-14,lean=10,up=0,air=0,fr=(4.4,5.6,0),fl=(-3.0,-4.6,0),yaw=-14),58:dict(ra=(44,60),phi=84,el=6,la=(36,50),up=-1.6,lean=19,hp=-10,hy=10,yaw=-24,twist=-4,roll=60),
      60.5:dict(ra=(62,40),phi=118,el=-22,roll=92,la=(30,42),lean=15,up=-1.,yaw=-30,twist=-18,hy=26,hp=-4),64:dict(lean=5,up=0,la=(24,28),phi=104,el=-13,roll=96,ra=(58,41),hy=6,hp=8,twist=-14,fr=(4.4,4.6,0),fl=(-2.6,-3.8,0)),
      68:dict(hy=-30,hp=22,lean=2,side=1),72:dict(hy=-24,hp=20,lean=2),78:AR}
    c=keys(n,K); t=T(n); tr=np.interp(t,[12,24,33,34],[0,1,1.6,0]); c['el']+=tr*.9*np.sin(t*3.1); c['ra'][:,1]+=tr*.8*np.sin(t*2.7+1); c['side']+=tr*.7*np.sin(t*2.3); h=np.interp(t,[41,43,51,55],[0,1,1,0]); c['up']+=h*.8*np.sin(t*.7); c['fr'][:,1]+=h*np.sin(t*.45); c['fl'][:,1]+=h*np.sin(t*.45+1.4); return pin(c,leek_ready(),aura_ready())
def q_up(): 
    """he hops off, conducts, is lit up from inside, finds out he has wings"""
    return quaver('head:0',moves=[(3,'pt:-12,30,-9',7,6),(26,'pt:-9,46,-8',8,2),(35,'pt:0,47,-11',3,1),(40,'pt:-15,40,-13',4,5),(54,'pt:-14,33,-12',6,2),(70,'orb:13,31,78,.62',8,2)],face=[(0,10),(3,10),(8,40),(20,90),(33,90),(36,0),(40,0),(41,-10),(56,-20),(59,70),(62,70),(64,-110),(67,-110),(70,360),(75,720),(78,720)],
      sing=[(10,34)],beat=.6,K=dict(vis=[(0,1)],bp=[(0,0),(58,0),(60,-14),(66,-14),(69,0)],blink=[(0,0),(36,0),(37,1),(39.5,1),(40.5,0),(57,0),(58,1),(59,0),(61,1),(62,0)],size=[(0,1),(36.5,1),(39.5,.72),(41,1.5),(44,1)],beak=[(0,0),(40,0),(41,1),(46,.6),(48,0),(59,0),(60,.9),(66,.7),(68,0)],wing=[(0,0),(9,10),(33,40),(36,0)]))
def down_():
    n=58; K={0:AR,3:dict(up=-.6,lean=7,hp=-6),8:dict(ra=(12,70),phi=20,el=62,roll=20,yaw=-18,twist=-6,hy=6,hp=0,lean=0,la=(16,20),fr=(3.6,2.2,0),fl=(-2.4,-1.6,0)),13:dict(ra=(2,74),phi=6,el=80,roll=0,hy=0,hp=6,lean=-3),18:dict(ra=(0,78),lean=-7,hp=16,up=.4,phi=4,el=84),
      21:dict(ra=(0,72),lean=9,hp=-2,up=-.7,la=(14,30)),27:dict(ra=(0,72),lean=11,hp=-4,up=-.8),30:dict(ra=(2,80),lean=-2,hp=12,up=0),35:dict(ra=(6,92),phi=8,el=86,lean=-5,hp=22,la=(24,34)),38:dict(ra=(8,70),phi=14,el=78,lean=7,up=-1.6,hp=-8),39.6:dict(ra=(8,68),lean=8,up=-1.7,hp=-8,phi=14,el=78),
      41.5:dict(ra=(10,122),phi=10,el=92,lean=-8,up=1.6,hp=30,la=(50,76),side=-2),45:dict(ra=(10,114),phi=20,el=88,lean=-6,up=.6,hp=22,la=(46,66)),49:dict(ra=(20,84),phi=60,el=74,roll=70,lean=1,up=-.9,la=(20,24),hp=2),53:dict(ra=(26,58),phi=90,el=54,roll=96,up=-.7,lean=1,hp=-12,hy=10,la=(18,18)),58:LR}
    return pin(keys(n,K,AR),aura_ready(),leek_ready())
def q_down(): 
    """his halo goes out, drops on his beak, he shakes it off"""
    return quaver('orb:13,31,78,.62',moves=[(4,'pt:-11,33,-10',8,3),(30,'pt:-9,26,-13',8,-1),(41,'pt:-12,38,-10',3,4),(47,'head:0',8,6)],face=[(0,0),(8,40),(22,60),(30,20),(40,10),(44,-60),(47,10),(58,10)],beat=.4,seed=4,K=dict(blink=[(0,0),(37,0),(38,1),(40,1),(41,0)],br=[(41,0),(42,30),(43,-30),(44,26),(45,-18),(46,0)],beak=[(0,0),(41,0),(42,1),(44,0)],size=[(0,1),(38,.8),(41,1.35),(44,1)]))
CL=dict(to_aura=(up_,'leek',q_up,0),to_leek=(down_,'aura',q_down,0))
P2=dict(g=(12,-12.5,-22),phi=-8,el=84,roll=0)
def fp_up(): return fpkeys(78,{0:FPL,2.5:dict(g=(13,-15.5,-20),el=60),7:dict(g=(11.5,-12,-23),phi=-10,el=80,roll=0),14:P2,24:{**P2,'g':(12,-11,-23)},30:{**P2,'g':(13,-6,-25),'phi':-4},34.5:{**P2,'g':(13.2,-5,-25),'phi':-4},37:dict(g=(10.5,-15.5,-19),phi=-6,el=80),39.6:dict(g=(10.2,-16,-18.6),phi=-6,el=80),41.4:dict(g=(18,-7,-24),phi=38,el=62,roll=30),50:dict(g=(18,-8,-24),phi=36,el=60,roll=34),56:dict(g=(18.5,-6,-22),phi=30,el=72,roll=30),59.5:dict(g=(16,-19,-17),phi=30,el=12,roll=60),64:dict(g=(15,-14,-19),phi=-20,el=38,roll=40),70:FPA,78:FPA},FPL)
def fp_down(): return fpkeys(58,{0:FPA,8:dict(g=(12,-11.5,-22),phi=-12,el=78,roll=0),18:dict(g=(11.8,-10.5,-23),phi=-8,el=84),22:dict(g=(10.8,-11.5,-20),phi=-8,el=80),28:dict(g=(10.8,-11.7,-20),phi=-8,el=80),35:dict(g=(12,-9.5,-23),el=86),39.6:dict(g=(12,-15,-20),el=78),41.6:dict(g=(12.5,-5.5,-25),phi=-10,el=88,roll=0),46:dict(g=(12.5,-7,-24),phi=-14,el=84),52:dict(g=(13.5,-14.5,-21),phi=-30,el=62,roll=8),58:FPL},FPA)
FPC=dict(to_aura=(fp_up,'leek',0),to_leek=(fp_down,'aura',0))
# ---------------------------------------------------------------- the show
ORDER=[(4,'roots'),(9,'leaf0'),(15,'leaf4'),(21,'leaf1'),(27,'leaf3'),(33,'leaf2')]
def hang(t): return float(np.interp(t,[0,35.5,39.9,40,200],[0,35.5,36.4,40,200]))
def helix(b,u,t):
    """the road the notes come in on: wide and low, then tight round him and up to the leek"""
    u=np.asarray(u,float); r=62*(1-u)**1.15+6.5; h=2+50*u**1.35; a=u*9.2+t*.075; return b+np.stack([np.cos(a)*r,h,np.sin(a)*r],-1)
def show_up(s,F,t,b,hand,fp=False):
    """everything around him. b = where he stands, hand = where the leek's leaves are"""
    w=hang(t); g=C1(w/34); s.sky=mix_sky(float(np.interp(t,[0,8,34,39.9,40.01,43,56,76],[0,.12,.80,.93,.0,.45,.5,.18]))); s.cloud=.75*float(np.interp(t,[10,34,50],[1,.25,1]))
    if t<FL:
        circle(s,b,w*3,float(np.interp(w,[0,6,36],[10,30,40])),C1(w/14),1.,1.,g)
        # the stave that carries 39 notes in
        U=np.linspace(0,1,64); m=C1(w/7); fade=U<=m; Pt=helix(b,U,w); up=np.repeat([[0,1.,0]],64,0)
        if m>.05: k=max(3,int(64*m)); (stave(s,Pt[:k],up[:k],8.*(1-.45*U[:k,None]),100,(0,m)) if not fp else None)
        L=[]
        for i in range(39):
            u=(w-(i-12))/13.
            if t>=35.5: u=min(u,.97) if u<1.02 else 2
            if 0<u<1: p=helix(b,u,w); L.append((('8t','8w','2t','8p','4t','2w')[i%6],p+[0,1.5,0],-math.degrees(u*9.2+w*.075)+90,.62*C1(u*5)*(1-.35*u)))
        notes_(s,L)
        n=26; H=np.array([(1+8*g*(.5+.5*math.sin(w*1.3+i*1.9)*math.sin(w*.61+i*.7)))*C1((w-4)/6) for i in range(n)]); 
        if t>=35.5: H=H*np.interp(t,[35.5,37.5],[1,.12])
        eqbars(s,b,float(np.interp(w,[4,36],[52,50])),n,H,yaw=w*.8)
        rising(s,b,w,rate=.6+2.2*g,r=34,h=46,seed=7,life=26,cols=('t','h','grass','d','p','dirt'))
        for q,nm in ORDER:                                             # a leaf turns: a small spark each time
            chunks(s,t-q,hand,10,1.3,7,('w','h','t'),1.1,.05,seed=q,floor=False)
        if t<35.5:
            for i in range(1+int(3*g)):
                k=int(w/2.2); r=rnd(k,i,2)
                if r.random()<.35+.6*g: a=r.uniform(0,6.28); d=r.uniform(14,30); q=b+np.array([math.cos(a)*d,r.uniform(1,34),math.sin(a)*d]); bolt(s,q,hand+r.uniform(-5,5,3),k*9+i,.55+.4*g)
        s.light(hand,tuple(np.array([44,150,140])*(.25+.9*g)*(1 if t<35.5 else .55)),60+60*g); s.light(b+[0,6,0],tuple(np.array([20,90,84])*g),80)
        if t>36: dots(s,b+[0,30,0],(t-36)/3.9,60,3,46,3); s.light(b+[0,30,0],(70,190,180),46)
    else:
        q=t-FL
        for i,(r0,sp,wd,k0) in enumerate(((8,15,7,1.),(4,10.5,4,.8))):
            r=r0+sp*q**.86; k=1-C1((q-3-i)/9); 
            if k>0 and r<430: s.ring(b[0],b[2],r,wd,keep=k,wob=3,seed=i+3)
        if q<11: circle(s,b,t*3+q*8,40+q*13,1.,-1,1-C1((q-2)/8))
        beam(s,b,q,13,r=66 if fp else 13); chunks(s,q,b+[0,30,0],110,8.5,17,('w','h','t','t','p','d'),2.1,.12,.9,seed=5); dirt(s,q,b+[0,1,0],50,5.5,16,2.2,seed=6,spread=14)
        n=26; H=np.array([13*np.exp(-q/3.4)*(.6+.4*math.sin(i*2.1)) for i in range(n)]); (eqbars(s,b,50+q*12,n,H,w=5) if q<10 else None)
        for i in range(8):                                             # eight bolts, as in the game
            if q<6: a=i*math.pi/4+.2; k=int(q/1.2); d0=10+q*9; bolt(s,b+[math.cos(a)*d0,22-q*2,math.sin(a)*d0],b+[math.cos(a)*(d0+44-q*5),14-q*2,math.sin(a)*(d0+44-q*5)],k*8+i,1.5-q*.18)
        L=[]
        for i in range(39):                                            # and the 39 notes go out into the world
            r=rnd(i,39); a=i*2.399; e=r.uniform(.1,1.0); sp=r.uniform(10,17); k=.9; d=sp*(1-k**q)/(1-k); z=.8*C1((20-q)/6)*r.uniform(.7,1.2); L.append((('8t','8w','2t','8p','4t')[i%5],b+np.array([math.cos(a)*math.cos(e)*d,26+math.sin(e)*d*.8+q*.4,math.sin(a)*math.cos(e)*d]),i*40+q*16,z)) if q<21 else None
        notes_(s,L); k=float(np.exp(-q/7)); s.light(b+[0,30,0],tuple(np.array([90,215,205])*(.35+k)),150+120*k) if q<26 else None
def put_up(s,F,t):
    tn={nm for q,nm in ORDER if hang(t)>=q}; form='leek' if t<FL else 'aura'
    if form=='aura': u=t-FL; W,lv,q=put(s,F,t,'aura',flash='w' if t<FL+.7 else 'h' if t<FL+1.4 else None,hs=float(np.interp(u,[0,2,5,8],[3.2,2.2,HS,HS])),hal=(flick(t,1) if u<9 else 1.)*float(np.interp(u,[0,4,10],[1.5,1.3,1.])))      # the hologram snaps in from outside
    else:
        W,lv,q,sh=turning(s,F,t,tn); put(s,F,t,'leek',leek=False,flash=None)
        s.shadow(np.concatenate(sh))
    return W,lv,q
def world_up(s,F,t,fp=False):
    W=at(F,t)[0]; b=W['base'][1]; R,p=W['leek']; hand=p+R@np.array([0,18.*LS,0]); show_up(s,F,t,b,hand,fp)
    if t>=FL:
        q=t-FL; o=float(np.interp(q,[0,2.2,5,9,11,15,19,24],[.12,1.12,.95,1.0,.9,.75,.4,.1])); bt=float(np.interp(q,[0,2,5,8.5,10.5,13,17],[-.3,-.25,0,-.35,1.0,.2,0])); z=float(np.interp(q,[0,1.6,14,19,23],[.5,1.15,1.1,.8,0])); wings(s,W['body'],t,o,z,1,bt)
        if q<23: s.light(W['body'][1]+W['body'][0]@np.array([0,24,14.]),(60,170,160),90)
        if q>13: 
            B,bp=W['body']; r=rnd(1)
            for i in range(30): u=q-13-r.uniform(0,7); a=r.uniform(-1,1); P=bp+B@np.array([a*26,r.uniform(12,42),4]); cubes(s,[P+[0,-.9*u+.3*math.sin(u+i),1.2*u]],1.5*C1(u*3)*C1((9-u)/6),('h','w','t','p')[i%4],Ry(u*20)) if 0<u<9 else None
        if q>16: aura(s,W['base'],t,float(np.interp(q,[16,24],[2.2,1])),n=C1((q-16)/6)); s.light(b+[0,8,0],(16,60,56),60)
        crackle(s,W['leek'],t,3 if q<20 else 2); s.light(hand,(40,120,112),70)
        if 16.5<q<23: trail(s,F,t,min(3.6,q-16.4),13,37,seed=4)
    return W
CL_F={}
def G():
    if not CL_F:
        a=chain([rep(leek_ready(),20),up_(),rep(aura_ready(),24)],.7) if 0 else cat([rep(leek_ready(),0.4),up_(),rep(aura_ready(),20)]); CL_F['up']=solve(up_(),Q=q_up()); CL_F['down']=solve(down_(),form='aura',Q=q_down()); CL_F['post']=solve(aura_ready(),form='aura',loop=True,Q=quaver('orb:13,31,78,.62',seed=3)); CL_F['pre']=solve(leek_ready(),loop=True,Q=qleek()())if 0 else solve(leek_ready(),loop=True,Q=qleek())
        # walking while he channels: legs keep going, arms, chest and head play the switch
        u=up_(); w=aura_walk(); m=len(u['yaw']); w=rep(w,78); 
        for k in('fr','fl','wz','up'): u[k]=w[k] if k!='up' else w[k]+np.clip(u['up'],-2,1.5)*.4
        u['air'][:]=0; u['hx']=w['hx']; u['hz']=w['hz']; u['yaw']=np.interp(T(78),[0,10,56,66],[-10,0,0,-8]); u['lean']=u['lean']*.55+3; CL_F['walk']=solve(u,Q=quaver('head:0',moves=[(3,'pt:-12,30,-9',7,6),(40,'pt:-15,40,-13',4,5),(54,'pt:-14,33,-4',6,2)],face=((0,10),(10,40),(40,0),(78,0))))
        CL_F['fpup']=fpsolve(fp_up(),'leek',quaver('leek:12',moves=[(4,'pt:-15,-4,-34',8,4),(40,'pt:-17,2,-34',4,5),(56,'pt:-14,-5,-30',8,1)],face=[(0,-20),(5,30),(20,70),(38,70),(41,150),(58,150),(61,80),(64,230),(68,380),(78,380)],sing=[(12,34)],beat=.6,K=dict(beak=[(0,0),(41,1),(47,0),(59,0),(60,1),(66,0)],size=[(0,1),(37,1),(39.5,.7),(41,1.5),(44,1)]))); CL_F['fpdown']=fpsolve(fp_down(),'aura',quaver('pt:-17,-7,-30',moves=[(6,'pt:-13,-6,-30',8,2),(44,'leek:12',8,5)],face=((0,20),(8,60),(40,60),(46,-20)),K=dict(size=[(0,1),(38,.8),(41,1.35),(44,1)],br=[(41,0),(42,30),(43,-30),(44,26),(46,0)])))
    return CL_F
def seqfr(t):
    """what plays at film time t (0 = F pressed)"""
    g=G()
    if t<0: return g['pre'],t%39
    if t<78: return g['up'],t
    return g['post'],(t-78)%78
CAM=[(-10,(-12,92,24,20,0,42)),(2,(-20,92,20,22,0,44)),(12,(-36,94,14,26,0,48)),(24,(-26,100,11,32,0,50)),(34,(-10,116,12,38,0,54)),(39.8,(-10,86,16,37,0,48)),(41.5,(-14,146,26,36,0,56)),(47,(-30,140,20,38,0,54)),(55,(-8,106,12,28,0,50)),(61,(36,86,14,20,0,46)),(69,(30,62,26,27,0,42)),(80,(22,86,22,20,0,42)),(96,(18,90,22,20,0,42))]
SEGS=[dict(v='hero',t0=-10,t1=94,label='Leek Mode to Aura Mode',sub='press F: 2 seconds, then the flash'),dict(v='hero2',t0=26,t1=62,speed=.33,label='Slower: the drop',sub='39 notes in, one breath of silence, 39 notes out'),dict(v='others',t0=0,t1=82,label='What others see'),dict(v='walk',t0=2,t1=76,label='While walking',sub='his legs keep going, only the upper body plays it'),dict(v='fp',t0=-4,t1=82,label='What ducky sees'),
 dict(v='down',t0=-6,t1=76,label='Aura Mode to Leek Mode',sub='the short one: he cools it down'),dict(v='downslow',t0=16,t1=50,speed=.5,label='Slower: phoo ... pop'),dict(v='fpdown',t0=-2,t1=62,label='What ducky sees')]
DORD=[(8,'halo'),(20,'leaf2'),(23,'leaf3'),(26,'leaf1'),(29,'leaf4'),(32,'leaf0'),(35,'roots')]
def world_down(s,F,t):
    W=at(F,t)[0]; b=W['base'][1]; R,p=W['leek']; lz=1. if F.get('fp') else LS; tip=p+R@np.array([0,20.*lz,0]); g=C1(t/36); s.sky=mix_sky(float(np.interp(t,[0,34,39,40,44,58],[.18,.34,.40,.06,.12,0])))
    if t<FL:
        aura(s,W['base'],t*(1-.3*g),1+1.0*C1((t-4)/34),8,1-.5*C1((t-20)/18)); circle(s,b,-t*2,34*(1-.7*C1((t-10)/28)),1,-1,1-.75*C1((t-24)/16),.5)
        for i in range(39):                                            # the light runs down the leek and off his hand in drops
            q=t-6-i*.85
            if 0<q<9: r=rnd(i,4); y0=p[1]-4; P=p+R@np.array([0,20-q*9,0])*lz if q<2.6 else p+[r.uniform(-6,6)*(q-2.6)/4,-4-(q-2.6)**2*1.3,r.uniform(-6,6)*(q-2.6)/4]; (cubes(s,[P],1.7*C1((9-q)/3),('h','t','w','p')[i%4],Ry(q*30)) if P[1]>.6 else s.ring(P[0],P[2],1+(q-2.6)*1.3,1.4,('h','t'),keep=C1((9-q)/4)))
        if 20<=t<30:                                                   # phoo
            M=W['head'][0]@np.array([0,27.,-5])+W['head'][1]
            for i in range(26): r=rnd(i,8); q=t-20-r.uniform(0,7); d=(tip-M); (cubes(s,[M+d*C1(q/3.5)*1.0+r.uniform(-1,1,3)*q*.9+[0,max(0,q-3)*1.6,0]],1.2*C1((7-q)/4),('w','h','cream')[i%3],Ry(q*25)) if 0<q<7 else None)
        for q,nm in DORD:
            chunks(s,t-q,tip,9,1.1,8,('t','h','p','a'),1.1,-.03,seed=q,floor=False)
            u=t-q
            if 0<=u<16: notes_(s,[(('8t','2t','8p','8w','4t','2w','8t')[q%7],tip+[4*math.sin(u*.5+q),u*1.5,3*math.cos(u*.4+q)],u*14,.6*C1(u/2)*C1((16-u)/5))])
        s.light(tip,tuple(np.array([44,130,122])*(1-.6*g)),70)
    else:
        q=t-FL; s.ring(b[0],b[2],6+q**.8*11,4,keep=1-C1((q-2)/7),seed=3); chunks(s,q,tip+[0,4,0],54,5.2,13,('a','b','h','w','p','t'),1.8,.13,.9,seed=2); chunks(s,q,b+[0,3,0],22,3.2,11,('h','t','w'),1.4,.12,.5,seed=8)
        for i in range(8):
            if q<4.5: a=i*math.pi/4; bolt(s,b+[math.cos(a)*(8+q*6),20,math.sin(a)*(8+q*6)],b+[math.cos(a)*(28+q*5),18,math.sin(a)*(28+q*5)],int(q/1.2)*8+i,.9)
        notes_(s,[(('8t','8w','2p')[i%3],tip+[math.cos(i*2.4)*q*2.2,q*1.6-.08*q*q,math.sin(i*2.4)*q*2.2],q*15+i*50,.65*C1((14-q)/5)) for i in range(9)] if q<14 else []); s.light(tip,tuple(np.array([90,190,170])*math.exp(-q/3)),110)
    return W
def put_down(s,F,t):
    if t>=FL: return put(s,F,t,'leek',flash='w' if t<FL+.7 else None)
    back={nm for q,nm in DORD if t>=q}; n0=len(s.g); W,lv,q,sh=turning(s,F,t,{'leek','leaf0','leaf1','leaf2','leaf3','leaf4','roots','halo','tag'}-back); holo(s,F,t,list(s.g[n0:]),float(np.interp(t,[0,20,37],[1,1,.35]))*(flick(t,0) if t>20 else 1.)*(t<37),float(np.interp(t,[26,37],[HS,1.02]))); return put(s,F,t,'aura',leek=False)      # and sinks back into the leek
def draw(seg,t):
    g=G(); s=Scene(); s.time=t; v=seg['v']
    if v in('hero','hero2','others'):
        F,k=seqfr(t); world(s); flock(s,t,scare=(FL,(0,0),1.)); s.shake=float(np.interp(t,[0,34,39.9],[0,.5,.0])) if t<40 else 2.4*math.exp(-(t-40)/2.4)+(1.4*math.exp(-(t-57)/1.6) if t>=57 else 0)
        if F is g['up']:
            put_up(s,F,t); world_up(s,F,t)
            if t>=57: chunks(s,t-57,(0,1,0),16,2.2,8,('h','t','dust','w'),1.4,.12,.4,seed=9); s.ring(0,0,6+(t-57)*4,2.5,keep=1-C1((t-58)/6),seed=8)
        else:
            put(s,F,k)
            if t>=78: W=at(F,k)[0]; aura(s,W['base'],t); crackle(s,W['leek'],t,2); s.sky=mix_sky(.18); s.light((0,8,0),(16,60,56),60); s.light((10,8,16),(40,120,112),70)
        if v=='others': cam=(np.interp(t,[0,82],[92,40]),24,-np.interp(t,[0,40,82],[96,128,98])); y,p=aim(cam,(0,28 if t<40 else np.interp(t,[40,60],[34,22]),0)); return s.draw(cam,y,p,54)
        K=cam_keys(CAM,t).copy()
        if v=='hero2': K[0]+=14; K[1]*=.9
        return s.draw(*orbit((0,0,0),K))
    if v=='walk': F=g['walk']; b=at(F,t)[0]['base'][1]; s.c=np.round(b[[0,2]]); world(s); flock(s,t,scare=(FL,(0,b[2]),1.)); put_up(s,F,t); world_up(s,F,t); s.shake=1.8*math.exp(-(t-40)/2.4) if t>=40 else 0; return s.draw(*orbit(b,(np.interp(t,[0,78],[-70,-36]),112,16,24,14,52)))
    if v in('down','downslow'):
        world(s); flock(s,t,scare=(FL,(0,0),.5))
        if t<0: F=g['post']; put(s,F,t%78); W=at(F,t%78)[0]; aura(s,W['base'],t); s.sky=mix_sky(.18); s.light((0,8,0),(16,60,56),60)
        elif t<58: put_down(s,g['down'],t); world_down(s,g['down'],t)
        else: put(s,g['pre'],(t-58)%39)
        if t>=40: s.shake=.9*math.exp(-(t-40)/2)
        K=cam_keys([(-6,(-30,90,22,20,0,42)),(10,(-30,92,18,27,0,46)),(24,(-26,82,18,30,0,48)),(39,(-16,84,16,29,0,48)),(43,(-12,104,16,30,0,50)),(60,(4,80,24,21,0,42)),(76,(14,88,24,20,0,42))],t).copy()
        if v=='downslow': K[0]+=12; K[1]*=.86
        return s.draw(*orbit((0,0,0),K))
    # first person: nothing big in the middle, the leek and the edges do the work
    up=v=='fp'; F=g['fpup' if up else 'fpdown']; n=78 if up else 58; k=min(max(t,0),n-.01); world(s); flock(s,t,scare=(FL,(0,0),1. if up else .5)); W,lv,q=at(F,k); R,p=W['leek']; hand=np.array([0,25.9,0])+p+R@np.array([0,12.,0])
    if up:
        show_up(s,F,k,np.array([0,0,0.]),hand+[4,0,-6],True); s.g=[tuple(x[kk] if i<4 else x for i,x in enumerate(gg)) if 1 else gg for gg in s.g for kk in [np.linalg.norm(gg[0].mean(1)-[0,25.9,0],axis=1)>(27 if len(gg)<6 else 0)]]
        if t>=FL and t<62:                                            # the wing tips swing through at both edges
            o=float(np.interp(t-40,[0,2.2,9,11,18,22],[.1,1.1,1,.7,.6,.2])); B=(np.eye(3),np.array([0,-3.,6])); wings(s,B,t,o,float(np.interp(t-40,[0,1.6,14,20],[.6,1.5,1.4,0])),1,float(np.interp(t-40,[0,8.5,10.5,14],[0,-.3,1,0])))
        tn={nm for a,nm in ORDER if hang(k)>=a}
        if k<FL:
            fpput(s,F,k,leek=False); n0=len(s.g); FF=dict(F); a,b=get('leek'),get('aura'); L=leek_local({x:y for x,y in lv.items() if x in b.bones},k*9)
            for m,kw,gl in((a,dict(skip=tuple(tn)),0.),(b,dict(only=tuple(tn)) if tn else None,.55)):
                if kw is None: continue
                g_=m.geo(m.world({x:y for x,y in L.items() if x in m.bones},(R,np.zeros(3))),s.tex,gl,**kw); s.fp.append(((g_[0]*FS+p).astype(F32),*g_[1:]))
        else: fpput(s,F,k,'aura',flash='w' if t<40.7 else 'h' if t<41.4 else None,crack=2 if t<60 else 1)
        if t>60: aura(s,(np.eye(3),np.zeros(3)),t); 
        s.shake=(2.*math.exp(-(t-40)/2.4) if t>=40 else 0)
    else:
        world_down(s,dict(F,W={**F['W'],'leek':(F['W']['leek'][0],F['W']['leek'][1]+[0,25.9,0]),'head':(F['W']['head'][0],F['W']['head'][1]+[0,24,0])}),k); s.g=[tuple(x[kk] if i<4 else x for i,x in enumerate(gg)) for gg in s.g for kk in [np.linalg.norm(gg[0].mean(1)-[0,25.9,0],axis=1)>(17 if len(gg)<6 else 0)]]; back={nm for a,nm in DORD if k>=a}
        if k<FL:
            fpput(s,F,k,leek=False); a,b=get('leek'),get('aura'); ON={'leek','leaf0','leaf1','leaf2','leaf3','leaf4','roots','halo'}-back; L=leek_local({x:y for x,y in lv.items() if x in b.bones},k*9)
            for m,kw,gl in((a,dict(skip=tuple(ON|{'tag'})),0.),(b,dict(only=tuple(ON)),.55)): g_=m.geo(m.world({x:y for x,y in L.items() if x in m.bones},(R,np.zeros(3))),s.tex,gl,**kw); s.fp.append(((g_[0]*FS+p).astype(F32),*g_[1:]))
        else: fpput(s,F,k,'leek',flash='w' if t<40.7 else None)
    return cross(s.draw((0,25.9,0),0,2. if not up else float(np.interp(t,[0,30,40,50],[2,-3,-3,2])),70))
def events(seg):
    v=seg['v']; Pn=(.5,.56,.67,.75,.84,1.,1.12,1.33,1.5,1.68,2.)
    if v in('down','downslow','fpdown'): return [(0,'ring',.75,.6)]+[(q,'bell',(2.,1.68,1.5,1.33,1.12,1.,.84)[i]*.5,.7) for i,(q,_) in enumerate(DORD)]+[(20.5,'whoosh',2.2,.8),(40,'pling',1.68,1.),(40,'pling',1.12,.8),(40,'thud',1.7,.6),(40.5,'quack',1.2,1),(42.5,'quack',.9,1),(44,'bell',1.5,.8)]
    return [(0,'ring',.5,.7),(0,'riser',1.,1.)]+[(i,'pling',Pn[(i*4+i//3)%11 if i<30 else min(10,i-28)],.16+.012*i) for i in range(1,36)]+[(q,'zap',1.+.1*i,.9) for i,(q,_) in enumerate(ORDER)]+[(40,'boom',1.,1.),(40,'crack',1.,.9),(40,'ring',.75,1.),(40,'ring',1.12,.9),(40,'ring',1.5,.8),(50.5,'whoosh',.6,1.),(57,'thud',1.,.8),(59,'whoosh',1.3,1.),(60,'quack',1.4,1),(64,'quack',1.7,1),(41,'quack',1.9,1.)]
if __name__=='__main__': import s2; main(s2)
