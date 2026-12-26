"""8 The hidden ones: Shepherd's Breeze, Sniffer Snack Wind, Garden Breath, Sunset Kite. Nothing here hurts anybody; they are little surprises she finds by herself."""
from k7 import *
Z3=np.zeros(3)
def herd(n=70):
    """she uses the crook for what it was made for: draws one lazy circle in the air, then pats her knee"""
    K={0:KR,8:dict(pl=0,ra=(26,96),phi=60,el=78,sl=2,lean=-3,hp=-6,la=(20,40),ws=22,wind=.9),16:dict(phi=0,el=62,ra=(10,110)),24:dict(phi=-70,el=66,ra=(-6,104)),32:dict(phi=-170,el=74,ra=(24,112)),40:dict(phi=-280,el=84,ra=(38,72),ws=14,lean=2,la=(12,30),hp=2),
       46:dict(lean=17,hp=-6,hy=-8,la=(8,30),up=-1.4,phi=-280,el=85),49:dict(la=(8,12)),52:dict(la=(10,32)),55:dict(la=(8,12)),58:dict(la=(12,34),lean=15),70:{**KR,'phi':-280}}
    return pin(wheelfit(keys(n,K),90),ready(),ready())
def peek(n=70):
    """leans over with a hand on her knee to see what the Sniffer smells"""
    K={0:KR,10:dict(lean=20,hz=1.5,up=-1.6,hp=-12,hy=10,hr=8,la=(6,46),fr=(3.4,2.4,0),fl=(-2.6,-2.,0)),24:dict(hr=-12,hy=-10,lean=23,up=-2.),36:dict(hr=10,hy=12,lean=20),50:dict(hr=-6,hy=0,lean=24,hp=-15),60:dict(lean=24),70:{}}
    a=keys(n,K); return pin(wheelfit(a,90),ready(),ready(),4,12)
def cheer(n=40):
    """found something! A hop with the staff up"""
    K={0:KR,3:dict(pl=0,up=-2.6,lean=8,ra=(30,70),la=(14,30),ws=30,op=.3),6:dict(up=3.6,air=1.,lean=-8,hp=-14,ra=(20,140),phi=40,el=88,sl=5,la=(40,140),op=1.,tw=.3,ws=50,wind=1.5),10:dict(up=6.,la=(50,150)),14:dict(up=0,air=0),16:dict(up=-2.,lean=6,ra=(24,110),la=(30,80)),22:dict(up=0,lean=-2,hr=10,ra=(26,96),la=(16,30),op=.4,tw=0,ws=24),40:KR}
    a=keys(n,K); return pin(wheelfit(a,90),ready(),ready())
def garden(n=20):
    """her walk with the wheel let down in front, so it brushes over the plants like a hand over tall grass"""
    c=walk(n); w=2*np.pi*T(n)/20; c['ra'][:]=(14,58); c['el'][:]=24; c['phi']=24*np.sin(w); c['sl'][:]=5; c['lean']+=5; c['hp']+=8; c['hy']=10*np.sin(w-.5); c['wind'][:]=.8; c['op'][:]=.25; c['ws'][:]=20; c['la'][:,0]=30; c['la'][:,1]=26+14*np.sin(w+1.7); return wheelfit(c)
KP=dict(KR,pl=0,yaw=6,twist=-4,lean=-9,hp=-30,hy=8,ra=(14,96),phi=20,el=76,sl=3,la=(22,34),op=.7,tw=0,ws=20,wind=1.,fr=(3.2,-1.4,0),fl=(-2.6,2.0,0))
def kite_up(n=36):
    """lets the hidden half of the wing go: a dip, a swing up, and then the line runs out and pulls her on her toes"""
    K={0:KR,7:dict(pl=0,up=-2.2,lean=12,twist=-16,hp=-8,ra=(40,40),phi=130,el=52,la=(20,30),ws=24,op=.5),12:dict(up=1.6,lean=-8,twist=6,ra=(16,132),phi=20,el=74,sl=3,hp=-28,op=1.,ws=40,wind=1.4),18:dict(up=2.4,hp=-36,la=(30,70)),26:dict(up=.4,la=(26,50)),36:KP}
    return pin(wheelfit(keys(n,K),90),ready(),kite())
def kite(n=80):
    """flying it: the line tugs, she gives a little and leans back"""
    c=hold(KP,n); w=2*np.pi*T(n)/80; tug=np.maximum(0,np.sin(2*w))**6; c['ra'][:,1]+=8*np.sin(2*w)+8*tug; c['el']+=5*np.sin(2*w-.7); c['phi']+=16*np.sin(w); c['up']+=.9*tug; c['lean']+=2.4*np.sin(2*w-2.2)-2*tug; c['side']+=3*np.sin(w-.4); c['hy']+=11*np.sin(w-.3); c['hp']+=3*np.sin(2*w); c['la'][:,1]+=8*np.sin(2*w-1.4); c['twist']+=4*np.sin(w-.2); c['hx']+=1.1*np.sin(w-.6); c['fl'][:,2]+=1.5*tug; c['fr'][:,2]+=1.6*np.maximum(0,np.sin(w+2.6))**4; return wheelfit(c)
def kite_end(n=34):
    """the last light goes; the wing comes home and settles, and she gives the staff a nod"""
    K={0:KP,8:dict(ra=(20,120),el=84,hp=-20,op=1.),14:dict(lean=-4,up=-1.2,hp=-6,ra=(28,84),op=.4,ws=30),20:dict(ra=(38,66),el=87,phi=80,hp=4,hy=16,op=0,ws=12),25:dict(hp=16,hy=16),30:dict(hp=0),34:KR}
    return pin(wheelfit(keys(n,K),90),kite(),ready())
CL=dict(herd=(herd,0),peek=(peek,0),cheer=(cheer,0),garden=(garden,1),kite_launch=(kite_up,0),kite=(kite,1),kite_end=(kite_end,0))
def fherd(n=70): return wheelfit(fpkeys(n,{0:{},12:dict(g=(19,-14,-31),rx=-14,ws=22),24:dict(g=(15.5,-15,-32),rz=-14,rx=-8),36:dict(g=(20,-15,-30),rz=-6,rx=8),50:{},70:{}}),90)
def fpeek(n=70): c=fidle(n); return c
def fcheer(n=40): return wheelfit(fpkeys(n,{0:{},3:dict(g=(18.5,-25,-31),ws=30),8:dict(g=(18.5,-12,-32),rx=-8,op=1.,ws=50,wind=1.5),16:dict(g=(18.5,-22,-31),op=.4),24:dict(ws=24,op=0),40:{}}),90)
def fgarden(n=20): c=fwalk(n); w=2*np.pi*T(n)/20; c['g'][:]=c['g']*[1,1,1]+np.array([-1.5,-3.0,-3.5]); c['rx'][:]=-30+2*np.sin(2*w); c['rz']=-4+7*np.sin(w); c['op'][:]=.25; return wheelfit(c)
FKP=dict(g=(18.5,-15,-31),rx=2,rz=-6,op=.7,ws=20,wind=1.)
def fkite_up(n=36): return wheelfit(fpkeys(n,{0:{},7:dict(g=(20,-25,-29),rx=16,ws=24,op=.5),12:dict(g=(18,-11,-32),rx=-10,op=1.,ws=40,wind=1.4),36:FKP}),90)
def fkite(n=80): c=fpkeys(n,{0:FKP}); w=2*np.pi*T(n)/80; c['g'][:,1]+=1.2*np.sin(2*w); c['rz']+=3*np.sin(w); c['rx']+=2.4*np.sin(2*w-.7); return wheelfit(c)
def fkite_end(n=34): return wheelfit(fpkeys(n,{0:FKP,8:dict(g=(18.5,-12,-31),op=1.),16:dict(g=(18.5,-23,-31),op=.4,rx=-6),24:dict(op=0),34:{}}),90)
FPC=dict(herd=(fherd,0),peek=(fpeek,0),cheer=(fcheer,0),garden=(fgarden,1),kite_launch=(fkite_up,0),kite=(fkite,1),kite_end=(fkite_end,0))
_F8={}
def F8():
    if not _F8:
        fc=lambda c,n:{q:v[np.arange(int(n*SR)+1)%(len(v)-1)] for q,v in c.items()}; _F8['fc']=fc
        from k2 import gust_a,fgust_a
        _F8['s']=solve(chain([rep(ready(),12),herd(),rep(ready(),32),gust_a(),rep(ready(),60)],2)); _F8['sf']=fpsolve(fjoin([fc(fidle(),12),fherd(),fc(fidle(),32),fgust_a(),fc(fidle(),60)],2))
        _F8['n']=solve(chain([rep(ready(),14),gust_a(),peek(),peek(),cheer(),rep(ready(),40)],2)); _F8['nf']=fpsolve(fjoin([fc(fidle(),14),fgust_a(),fc(fidle(),140),fcheer(),fc(fidle(),40)],2))
        g=rep(garden(),140); lg=rep(walk(28,1.9,14.),140); _F8['g']=solve(over(g,lg)); _F8['gf']=fpsolve(fc(fgarden(),140))
        _F8['k']=solve(chain([rep(ready(),14),kite_up(),rep(kite(),144),kite_end(),rep(ready(),30)],2)); _F8['kf']=fpsolve(fjoin([fc(fidle(),14),fkite_up(),fc(fkite(),144),fkite_end(),fc(fidle(),30)],2))
    return _F8
# ------------------------------------------------ sheep
TAP=12+70+32-6.; SH=[(-120.,-120.,-8.,-38.,2.),(70.,-160.,20.,-46.,12.),(-150.,-10.,-36.,10.,6.),(150.,-70.,44.,-24.,16.)]
def sheep(s,t,near=0):
    for i,(x0,z0,x1,z1,d) in enumerate(SH):
        a=np.array([x0,z0]); b=np.array([x1,z1]); L=np.linalg.norm(b-a); T0_=12+d; sp=2.2; u=np.clip((t-T0_)*sp,0,L); p=a+(b-a)*u/L; go=0<u<L; f=b-a if go else (-p if u>0 else np.array([1.,-.3])); y=math.degrees(math.atan2(f[0],-f[1])); 
        if not go and u<=0: y=70+40*i
        else:
            k=S1((t-T0_+4)/6) if go else 1; h1=math.degrees(math.atan2(-p[0],p[1])); k2=C1((t-T0_-L/sp)/6); y=(70+40*i)*(1-k)+y*k if go else math.degrees(math.atan2((b-a)[0],-(b-a)[1]))+(((h1-math.degrees(math.atan2((b-a)[0],-(b-a)[1]))+180)%360)-180)*k2
        hop=5*abs(math.sin((t-T0_)*.30)) if go else 0; nod=26*max(0,math.sin(t*.12+i)) if u<=0 else 0; wool=True; tilt=0; h=hop
        if i==0:
            v=t-TAP-1.2
            if v>=0: wool=False; h=7*math.sin(math.pi*C1(v/9)); tilt=10*math.sin(v*1.2)*math.exp(-v/8); nod=30*S1((v-16)/6)*(1-S1((v-34)/6)); y+=22*math.sin(max(0,v-16)*.35)*(1-S1((v-34)/6))*C1((v-16)/4)
        animal(s,p,y,t+i*3,h,1. if go else 0.,nod,wool,look=0,tilt=tilt)
        if go and int(t/7)!=int((t-1)/7) : pass
        if go: q=np.array([p[0],2,p[1]]); wind(s,[np.array([p[0]-math.sin(y*D)*(14+8*k_)+3*math.sin(k_*1.4+t*.4),5+3*math.sin(t*.2+k_+i),p[1]+math.cos(y*D)*(14+8*k_)]) for k_ in range(5)],[0,1.,0],3.2,seed=i,keep=80)
        if i==0 and 0<=t-TAP-1.2<50:
            v=t-TAP-1.2; q=np.array([p[0],14.,p[1]]); burst(s,q,v,12,6.5,30,('down','downm','down'),5,1.35,1.2,.035); curls(s,q,v,6,6.,11,seed=4,size=1.3); 
            for j in range(2+1):                                        # the wool itself: vanilla drop + one extra
                w=C1(v/12); e=np.array([p[0]+(-16,12,-2)[j],0,p[1]+(10,14,-18)[j]]); r=q+(e-q)*w+[0,16*4*w*(1-w)*.6+(2.5+1.2*math.sin(v*.15+j))*w,0]; woolcube(s,r,v*8+j*50)
def woolcube(s,p,a):
    from cast import _K
    if 'wcube' not in _K:
        m=Model('wcube',64); m.bone('w',None,(0,0,0)); r=np.random.default_rng(1); m.box('w',(-3,-3,-3),(3,3,3),lambda f,i,j,w,h:P['w0'] if (i*7+j*5)%4 else P['w2']); _K['wcube']=m.ready()
    g=_K['wcube'].geo(_K['wcube'].world({},(Ry(a),np.asarray(p,float)+[0,4,0])),s.tex,.2); s.add(g); s.shadow(g[0])
# ------------------------------------------------ sniffer
TN=14.; NP=np.array([6.,0,-74.]); NY=205.                     # where it stands and faces; its nose is 19 units ahead of its feet
def seed_():
    from cast import _K
    if 'seed' not in _K:
        m=Model('seed',64); m.bone('p',None,(0,0,0)); m.box('p',(-2.2,1,-2.2),(2.2,6.4,2.2),lambda f,i,j,w,h:(236,186,92) if (i+j)%3==0 else (178,112,58)); m.box('p',(-1.2,6.4,-1.2),(1.2,8.6,1.2),lambda *a:P['l1']); _K['seed']=m.ready()
    return _K['seed']
def nosep(): return NP+np.array([math.sin(NY*D)*27,0,-math.cos(NY*D)*27])
FIND=120.
def sniffer_(s,t,near=0):
    u=t-TN-3; m=G('sniffer'); dn=S1((u-4)/9)*(1-S1((u-FIND-2)/14)); dig=C1((u-12)/4)*C1((FIND-u)/3); w=math.sin(t*.12); sn=math.sin(t*1.3)*(1 if u<4 else dn); L={}
    L['n_body']=(Rx(-3*w*(1-dn)-13*dn+2.4*math.sin(u*.9)*dig),np.array([0,-5.2*dn+.4*w*(1-dn),0])); L['n_head']=(Rx(-(24*dn)+(16*S1((u)/3)*(1-S1((u-5)/4)))+7*math.sin(u*.9+.8)*dig)@Ry(9*math.sin(u*.45)*dig+8*math.sin(t*.06)*(1-dn)),np.array([0,-1.5*dn,0])); L['n_nose']=(Rx(5*sn),np.array([0,.5*sn,0])); fl=26*max(0,math.sin(u*.9))*dig+30*math.exp(-max(0,u)/6.)*(u>0)*abs(math.sin(u*.8)); L['n_ear_r']=(Rz(-fl*-1),Z3); L['n_ear_l']=(Rz(-fl),Z3)
    for i in range(6): L['n_leg%d'%i]=(Rx((-34 if i<2 else 26 if i>3 else 0)*dn),np.array([0,-3.*dn,0]))
    if u>FIND+6: h=C1((u-FIND-8)/6); L['n_head']=(Rx(10*h+8*math.sin(u*.7)*h)@Rz(12*math.sin(u*.35)*h),Z3)
    g=m.geo(m.world(L,(Ry(-NY),NP)),s.tex); s.add((*g,'mob')); s.shadow(g[0]); n=nosep()
    if 0<=u<16: curls(s,n+[0,14,0],u,6,4.,12,seed=2,size=1.); burst(s,n+[0,14,0],u,5,3.2,16,seed=3,size=.9)
    if dig>0: 
        for k in range(int((u-12)//6),max(-1,int((u-12)//6)-3),-1):
            if k>=0: chunks(s,u-12-6*k,n+[(k%3-1)*4,1,(k%2)*4],5,4.,14,('soil','soil2','L2','L1'),1.9,.3,1.8,30.+k,8,True,0.)
        s.disc(n[0],n[2],9*C1((u-12)/20),'soil'); swirl(s,n,12,16,3,16,.7,t*10,3.*dig,12,seed=2,keep=70*dig)
        for j in range(3): a=t*.09+j*2.1; bits(s,[(('leaf','leaf','down')[j],n+[math.sin(a)*17,11+4*math.sin(t*.11+j),-math.cos(a)*17],Ry(t*6+j*50)@Rx(t*5),1.2*dig)])
    v=u-FIND
    if v>=0:
        o=C1(v/9); p=n+[-15*o,12*4*o*(1-o)*.9+(4+1.4*math.sin(v*.16))*o,-3*o]; f=seed_(); g=f.geo(f.world({},(Ry(v*7),p)),s.tex,.25); s.add(g); s.shadow(g[0]); burst(s,n+[0,6,0],v,9,4.5,24,('leaf','leaf','down'),12,1.2,1.2,.04); curls(s,n+[0,4,0],v,6,5.,11,seed=9,size=1.1)
        for j in range(5): a=j*1.257+v*.12; k=C1(v/6)*C1((34-v)/8); bits(s,[('leaf',p+[math.sin(a)*8,4+2*math.sin(v*.2+j),-math.cos(a)*8],Ry(-a/D),1.*k)])
# ------------------------------------------------ garden
r_=np.random.default_rng(12); PL=[]                              # only what somebody planted: two crops on farmland, one row of saplings. No flowers and no grass (that is Narashi's)
for z_ in np.arange(-24,-340,-16.):
    for x_,k_ in((-24,'wheat'),(-40,'carrot'),(-56,'wheat')): PL.append((x_,z_,k_,int(r_.integers(0,2)),r_.uniform(),r_.uniform(0,90)))
for z_ in np.arange(-32,-340,-48.):
    for x_ in(26,58): PL.append((x_,z_+(24 if x_>40 else 0),'sapling',0,r_.uniform(),r_.uniform(0,90)))
TREES=[(26.,-128.),(26.,-272.)]
def crop(kind,st):
    from cast import _K,cross,cut
    n=f'{kind}{st}'
    if n in _K: return _K[n]
    m=Model(n,128); m.bone('p',None,(0,0,0)); h=(5,9,13,16)[st]
    if kind=='wheat':
        c=[((110,170,70),(86,142,58)),((122,176,72),(92,146,58)),((176,176,76),(130,150,60)),((226,190,92),(196,152,64))][st]
        f=lambda i,j,f_:None if (i*5+3)%8>4 or j>=h-(i*7)%4 else (c[0] if st<3 or j<h*.45 else (240,210,120)) if (i+j)%3 else c[1]
    else:
        f=lambda i,j,f_:(232,126,48) if st==3 and j<2 and i%5 in(1,2) else None if j>=h*.62-(i*3)%4 or (i*7+j*j)%6>3 else P['l1'] if (i+j)%3 else P['l2']
    for x in(-4,4): m.box('p',(x-.05,0,-8),(x+.05,h,8),lambda F,i,j,w,hh:f(i,hh-1-j,F),only=('east','west')); m.box('p',(-8,0,x-.05),(8,h,x+.05),cut(f),only=NS)
    _K[n]=m.ready(); return m
def farmland():
    from cast import _K
    if 'farm' not in _K:
        m=Model('farm',128); m.bone('p',None,(0,0,0)); m.box('p',(-8,0,-8),(8,.5,8),lambda f,i,j,w,h:(74,48,32) if i%4==0 else (98,66,44) if (i*3+j*5)%7 else (88,58,38)); _K['farm']=m.ready()
    return _K['farm']
def plants(s,c,t,sp=1.9):
    L=[]; farm=farmland()
    for i,(x,z,k,st,ch,a) in enumerate(PL):
        if abs(z-c[2])>330: continue
        if k!='sapling': g=farm.geo(farm.world({},(np.eye(3),np.array([x,0,z]))),s.tex); s.add((*g,'mob'))
        if any(math.hypot(x-tx,z-tz)<4 for tx,tz in TREES): continue
        past=(-c[2]+z+math.sqrt(max(0,48**2-x*x)))/sp if abs(x)<48 else -9; w=C1((60-math.hypot(x-c[0],z-c[2]))/18)
        grown=[ (4+34*((ch*7+q*.37)%1)) for q in range(2) if (ch*13+q*.61)%1<.72] if abs(x)<48 else []        # chance, as in the game: most grow one step, some two, some none
        n=sum(past>g for g in grown); v=min([past-g for g in grown if past>g],default=99); pop=.30*math.sin(math.pi*C1(v/6)); lean=(7+7*math.sin(t*.45+i))*w*(1 if x>0 else -1)
        if k=='sapling': m=G('sapling'); z0=1+.16*n; S=np.diag([z0-pop*.4,z0+pop,z0-pop*.4]); R=Rz(-lean)@Ry(a)@S
        else: m=crop(k,min(3,st+n)); S=np.diag([1-pop*.3,1+pop,1-pop*.3]); R=Rz(-lean)@S
        q=m.geo(m.world({},(R,np.array([x,.5 if k!='sapling' else 0,z]))),s.tex); s.add((*q,'mob')); s.shadow(q[0])
        if v<15: [L.append(('leaf',np.array([x+math.sin(j*2.1+i)*v*.75,8+v*1.3-.05*v*v,z-math.cos(j*2.1+i)*v*.75]),Ry(v*20+j*90)@Rx(v*14),1.05*C1((15-v)/5))) for j in range(3)]
    for tx,tz in TREES:
        past=(-c[2]+tz+math.sqrt(max(0,48**2-tx*tx)))/sp-14
        if past<0: m=G('sapling'); q=m.geo(m.world({},(np.eye(3)*(1+.12*math.sin(t*1.1)*C1((past+8)/6)),np.array([tx,0,tz]))),s.tex)
        else: o=PchipInterpolator([0,3,5,8,11],[.18,1.16,.93,1.04,1.])(min(past,11)); m=G('tree'); q=m.geo(m.world({},(np.diag([2-o if o>1 else o,o,2-o if o>1 else o]),np.array([tx,0,tz]))),s.tex); burst(s,(tx,26,tz),past,12,7.,30,('leaf','leaf','down'),6,1.7,.9,.03); curls(s,(tx,20,tz),past,7,8.,12,seed=3,size=1.6)
        s.add((*q,'mob')); s.shadow(q[0])
    bits(s,L)
def fields(s,z):
    """the usual scenery without its own flowers and grass"""
    import fx
    if 'bare' not in fx._w:
        m=fx.scenery(True); m.boxes=[b for b in m.boxes if max(np.asarray(b['b'])-np.asarray(b['a']))>8]; fx._w['bare']=m.ready()
    m=fx._w['bare']; k=int(round(z/900))
    for i in(k-1,k,k+1): g=m.geo(m.world({},(np.eye(3),np.array([0,0,i*900.]))),s.tex,0.); s.add((*g,'far'))
def breath(s,c,t):
    """the breeze that walks with her: two low ribbons, a soft ring at three blocks and a few leaves"""
    for i in range(2): swirl(s,c,34+8*i,45,3+5*i,9+6*i,.55,-t*5+i*180,3.6,14,seed=i,keep=80)
    s.ring(c[0],c[2],48,1.8,('M0','M1','L1'),keep=.45,wob=1.2)
    for i in range(7): a=-t*.075+i*.9; r=30+14*((i*.37)%1); bits(s,[(('leaf','down','leaf','leaf')[i%4],c+[math.sin(a)*r,9+7*((i*.61)%1)+3*math.sin(t*.13+i),-math.cos(a)*r],Ry(t*8+i*40)@Rx(t*6),1.3)])
# ------------------------------------------------ kite
K0=14.+11; KH=118.
def kitepos(u):
    """u = server age. Bob and sway as on the server, but drawn higher and ahead of her: at the server's 2.6 blocks it would sit inside the staff's wing. Climbs in 26 ticks, comes home in the last 18"""
    q=np.array([-34+math.sin(u*.07)*9,KH+4*math.sin(u*.18),-62.+5*math.sin(u*.05)]); h=np.array([6.,54.,-10.]); a=S1(u/26); b=S1((u-184)/18) ; return h+(q-h)*(a*(1-b)),a*(1-b)
def drawkite(s,t,F=None,hand=None,c=np.zeros(3)):
    u=t-K0
    if not 0<=u<203: return
    p,k=kitepos(u); p=p+c; m=G('kite'); v=(kitepos(u+1)[0]-kitepos(u-1)[0])/2; L={}; fl=math.sin(u*.36); L['kw_r']=(Ry(-16-12*fl)@Rz(8*fl),Z3); L['kw_l']=(Ry(16+12*fl)@Rz(-8*fl),Z3)
    for i in range(6): L[f'kt{i}']=(Rz((9+3*i)*math.sin(u*.24-i*.85)-3*v[0])@Rx(-14-4*i+6*math.sin(u*.19-i*.7)),Z3)
    d_=np.array([4.,40,0])+c-p; d_[1]*=.62; zc=-d_/np.linalg.norm(d_); xc=np.cross([0,1.,0],zc); xc/=np.linalg.norm(xc); R=np.stack([xc,np.cross(zc,xc),zc],1)@Rz(-7*v[0]+8*math.sin(u*.09))@Rx(5*math.sin(u*.18+1)); kk=S1(u/12)*(1-S1((u-190)/12)); R=R if kk>.99 else R; q=m.geo(m.world(L,(R*(.45+1.05*k),p)),s.tex,.35); s.add(q); s.shadow(q[0])
    if hand is not None:
        a=np.asarray(hand,float); b=p+R@np.array([0,0,-1.]); n=9; X=np.array([a+(b-a)*w-[0,5*4*w*(1-w)*(1-.5*math.sin(u*.18)),0] for w in np.linspace(0,1,n)]); d=np.cross(b-a,X.mean(0)-s.eye); d=d/(np.linalg.norm(d)+1e-6)*(np.linalg.norm(X-s.eye,axis=1)*.0016)[:,None]; tx=np.zeros((2,4,4),np.uint8); tx[:]=(*P['w0'],255); global _TX; _TX=globals().get('_TX',tx); rib(s,X+d,X-d,_TX)
    L_=[]
    for i in range(6): w=(u*.9+i*13)%78; L_.append((('petal','down','leaf')[i%3],p+[-20+w*.9+4*math.sin(w*.1+i),6*math.sin(i*2.)+3*math.sin(w*.13+i),-6+8*math.sin(i*1.7)],Ry(w*8)@Rx(w*6),1.1*C1(w/10)*C1((78-w)/14)*k))
    bits(s,L_); 
    for i in range(2): wd=(u*1.3+i*45)%90; X=np.array([p+[-46+wd+z_*7,-4+12*i+2.5*math.sin((wd+z_*7)*.09),8-10*i] for z_ in range(6)]); wind(s,X,[0,1.,0],2.6*C1(wd/14)*C1((90-wd)/20)*k,seed=i,keep=85)
    if u<12: burst(s,(6,52,-10),u,8,4.5,20,('petal','down','downm'),4,1.2); curls(s,(6,52,-10),u,5,5.,10,seed=6,size=1.2)
    if u>199: burst(s,(6,52,-10),u-199,8,3.5,18,('petal','down'),4,1.)
SEGS=[dict(v='sh',t0=4,t1=158,label="8a  Shepherd's Breeze",sub='sheep follow her; a tap shears them, one extra wool'),dict(v='shs',t0=TAP-3,t1=TAP+22,speed=.35,label='Slow: the tap'),dict(v='shf',t0=TAP-16,t1=TAP+34,label='What she sees'),
      dict(v='sn',t0=4,t1=50,label='8b  Sniffer Snack Wind',sub='a tap makes the Sniffer dig right away'),dict(v='sn',t0=TN+108,t1=TN+168,label='6 seconds later',sub=''),dict(v='sns',t0=TN+FIND+1,t1=TN+FIND+22,speed=.35,label='Slow: one find'),dict(v='snf',t0=6,t1=46,label='What she sees'),
      dict(v='ga',t0=6,t1=136,label='8c  Garden Breath',sub='saplings and planted crops within 3 blocks grow while she walks'),dict(v='gas',t0=40,t1=62,speed=.35,label='Slow'),dict(v='gaf',t0=20,t1=90,label='What she sees'),dict(v='gao',t0=60,t1=120,label='What others see'),
      dict(v='ki',t0=4,t1=246,speed=1.25,label='8d  Sunset Kite',sub='once every sunset, 10 seconds'),dict(v='kis',t0=20,t1=46,speed=.35,label='Slow: half of the wing lets go'),dict(v='kif',t0=20,t1=90,label='What she sees when she looks up'),dict(v='kio',t0=90,t1=150,label='What others see')]
def draw(seg,t):
    A=F8(); v=seg['v']
    if v[:2]=='sh':
        F=A['s']; f=v=='shf'; tg=np.array([-8.,10,-38.])
        if f: cam=eyecam((0,26,0),-10,22)
        else: cam=orbit((0,0,0) if v=='sh' else (-4,0,-22),cam_keys([(4,(-140,250,96,14,30,46)),(70,(-154,190,62,18,26,46)),(110,(-120,130,40,16,26,46)),(158,(-104,124,36,16,26,46))],t) if v=='sh' else cam_keys([(TAP-3,(-96,92,24,14,8,46)),(TAP+22,(-80,92,26,14,8,46))],t))
        s=stage_(t,cam,(0,-30),near=10 if f else 30); s.nearhide=0; world(s); sheep(s,t); a=np.array([4.,22,-14]) if not f else np.array([9.,20.,-30.]); d=tg-a; W=None if f else put(s,F,t)
        if f: R,p=fpdraw(s,A['sf'],t); q=fpworld(R,p,WHEEL,(0,26,0),-10,22); gustfx(s,np.array([6.,20.,-14.]),tg-np.array([6.,20.,-14.]),t-TAP,1.2,0,True,wheel=q*.5); return look(s,*cam)
        flash(s,W,t-TAP); gustfx(s,a,d,t-TAP,1.2,0,wheel=pt(W,WHEEL)); 
        if 12<t<70: u=C1((t-14)/8)*C1((62-t)/8); q=pt(W,WHEEL); swirl(s,(q[0],0,q[2]),10,17,q[1]-4,q[1]+6,.8,-t*12,3.*u,14,seed=2,keep=85*u)
        COST[t]=cost(s); return shoot(s)
    if v[:2]=='sn':
        F=A['n']; f=v=='snf'; tg=nosep()+[0,14,0]
        if f: cam=eyecam((0,26,0),-2,16)
        elif v=='sn': cam=orbit((0,0,-34),cam_keys([(4,(-84,140,38,18,0,46)),(50,(-70,136,36,16,0,46)),(TN+108,(-108,136,36,16,0,46)),(TN+168,(-96,124,32,18,0,46))],t))
        else: cam=orbit(nosep(),cam_keys([(TN+FIND,(-96,76,22,12,0,46)),(TN+FIND+22,(-82,76,22,12,0,46))],t))
        s=stage_(t,cam,(0,-40),near=10 if f else 30); s.nearhide=0; world(s); sniffer_(s,t); a=np.array([4.,22,-14]) if not f else np.array([9.,20.,-30.]); d=tg-a; st=np.linalg.norm(d)/SPD
        if f: R,p=fpdraw(s,A['nf'],t); q=fpworld(R,p,WHEEL,(0,26,0),-2,16); gustfx(s,a,d,t-TN,st,0,True,wheel=q); return look(s,*cam)
        W=put(s,F,t); flash(s,W,t-TN); gustfx(s,a,d,t-TN,st,0,wheel=pt(W,WHEEL)); COST[t]=cost(s); return shoot(s)
    if v[:2]=='ga':
        F=A['g']; c=at(F,t)[0]['base'][1]*[1,0,1]; f=v=='gaf'
        if f: cam=eyecam((0,26+.8*abs(math.sin(t*math.pi/14)),c[2]),0,17)
        elif v=='ga': cam=orbit(c,cam_keys([(6,(-28,150,56,16,10,46)),(70,(-60,160,60,16,12,46)),(136,(-96,164,60,18,12,46))],t))
        elif v=='gas': cam=orbit(c+[0,0,-24],cam_keys([(40,(-62,96,26,14,0,46)),(62,(-50,96,26,14,0,46))],t))
        else: q=np.array([-120,30,-300.]); cam=(q,*aim(q,c+[0,22,-20]),46)
        s=stage_(t,cam,(0,c[2]),near=10 if f else 34); fields(s,c[2]-100); plants(s,c,t); breath(s,c,t)
        if f: fpdraw(s,A['gf'],t); return look(s,*cam)
        put(s,F,t); 
        if v=='gao': pass
        COST[t]=cost(s); return shoot(s)
    F=A['k']; u=t-K0; f=v=='kif'; dk=C1((t+30)/300)
    if f: cam=eyecam((0,26,0),-14*S1((t-26)/14)+3*math.sin(t*.05),-44*S1((t-26)/14),70)
    elif v=='ki': cam=orbit((0,0,0),cam_keys([(4,(-38,120,22,28,0,46)),(50,(-84,220,14,76,26,54)),(130,(-150,210,16,78,30,54)),(200,(-176,190,18,78,30,54)),(246,(-150,150,22,44,0,48))],t))
    elif v=='kis': cam=orbit((0,0,0),cam_keys([(20,(-104,130,18,44,8,52)),(46,(-122,190,14,72,28,54))],t))
    else: q=np.array([170,30,-150.]); cam=(q,*aim(q,(-6,64,-30)),52)
    s=stage_(t,cam,(0,0),near=10 if f else 30,cloud=.6); a,b=SKY['dusk'],((226,132,120),(255,206,150),(1.,.90,.86),.0); s.sky=tuple(np.array(b[i],float)*(1-dk)+np.array(a[i],float)*dk for i in range(4)); world(s)
    if f: R,p=fpdraw(s,A['kf'],t); drawkite(s,t,hand=fpworld(R,p,(0,40,0),(0,26,0),cam[1],cam[2])); return look(s,*cam)
    W=put(s,F,t); drawkite(s,t,hand=pt(W,(0,40,0)))
    if v=='kio': person(s,'friend',(66,-104),-56,t,{**stand(t),'head':Rx(-26),'rightArm':Rx(150)@Rz(8)})
    COST[t]=cost(s); return shoot(s)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0](),loop=bool(CL[a[2]][1])); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')],h=36,dist=132)
    else: main(sys.modules['__main__'])
