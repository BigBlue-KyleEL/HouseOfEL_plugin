"""1 Carry. She holds it across her body with both hands, head of the staff at her left shoulder, hands low. The lantern and tassel answer every move."""
from film import *
KR=dict(yaw=16,lean=1,twist=-4,side=-1.5,hx=.7,hz=0,hy=-12,hp=2,hr=-2,fr=(3.6,1.2,0),fl=(-2.8,-1.8,0),ra=(-17,36),phi=-97,el=45,roll=-6,sl=0,two=1,ls=9.)
def hold(P_,n): return keys(n,{0:P_})
def breathe(c,k=1.,per=80):
    n=len(c['yaw']); t=np.arange(n)/SR; q=2*np.pi*t/per; c['up']+=k*(.30*np.sin(2*q)-.25); c['hx']+=k*.75*np.sin(q-.4); c['side']+=k*1.5*np.sin(q+.5); c['lean']+=k*1.0*np.sin(2*q-.6); c['twist']+=k*2.4*np.sin(q+.2); c['hy']+=k*7*np.sin(q-.8); c['hp']+=k*1.8*np.sin(2*q-1.1); c['hr']+=k*2.*np.sin(q-1.2); c['ra'][:,1]+=k*1.6*np.sin(2*q-.8); c['el']+=k*1.6*np.sin(q-.9); c['phi']+=k*2.*np.sin(2*q-1.4); return c
def ready(n=80): return breathe(hold(KR,n))
def under(a,n,w):
    """the breathing goes on underneath"""
    r=rep(ready(),n)
    for k in a:
        if k in WC or k in('pl','px','pz','bg','bs','cr','two'): continue
        d=r[k]-np.asarray(KR.get(k,BASE[k]),float); a[k]=a[k]+d*w.reshape(-1,*[1]*(d.ndim-1))
    return a
def one(K,n,w=None):
    a=keys(n,{0:KR,**K,n:KR}); a=under(a,n,np.interp(T(n),*(w or ([0,8,n-14,n],[1,.15,.15,1])))); return pin(a,ready(),ready())
def idle_blow(n=170):
    """uses the staff as what it is: a bubble wand. Deep breath, blows through the ring, a bubble grows ... she cannot leave it alone and pokes it"""
    BL=dict(two=0,ra=(2,74),phi=-92,el=50,roll=0,sl=12.)
    return one({8:dict(KR,up=-.4),20:dict(BL,ra=(8,60),el=62,sl=8,la=(10,20),hy=0,hp=2,yaw=4,twist=2),
     30:dict(BL,la=(22,46),hy=0,hp=0,lean=-1),44:dict(lean=-8,hp=-9,up=.3,la=(34,58),ra=(0,72),bs=.8),
     50:dict(lean=5,hp=6,up=-.8,la=(20,40),ra=(4,78),bs=.55),66:dict(lean=8,hp=7,up=-1.1,la=(18,36),bs=.5),80:dict(BL,lean=5,hp=2,up=-.8,bs=.7),
     90:dict(lean=-4,hp=-10,up=0,la=(26,40),ra=(24,56),phi=-20,el=80,sl=6,hy=-4,hr=6,bs=1.1),104:dict(lean=-2,hp=-22,up=.2,hr=9,hy=0,bs=1.,la=(16,30),ra=(36,46),phi=60,el=76,sl=2),
     112:dict(la=(26,94),hp=-20,hy=-16,lean=-2,twist=-8,up=.3),117:dict(la=(20,118),lean=5,twist=-17,up=1.6,hy=-18,hp=-24),120:dict(la=(20,108),lean=-9,twist=-4,up=-1.2,hp=6,hr=-4),
     128:dict(la=(40,74),lean=-6,up=-.8,hp=6,hr=-8,ra=(36,46),phi=60,el=76),134:dict(up=.6,hp=-8,hr=6,la=(46,84)),140:dict(up=-.8,hr=-6,la=(42,66)),146:dict(up=.3,hr=4,la=(30,50),ra=(12,42),phi=-50,el=72,sl=0),156:dict(two=.6,up=0,roll=0,hr=0,hp=2)},n,([0,8,20,130,156,n],[1,1,.1,.1,.6,1]))
def idle_twirl(n=100):
    """a drum major's twirl, thrown up and caught, foot of the staff slammed down: BOOM. Bubbles jump out of the lantern, and she loves it"""
    a=one({6:dict(KR,up=-1.2,lean=4),12:dict(two=0,ra=(24,70),phi=-60,el=70,sl=7,la=(20,20),yaw=0,twist=8,up=0,hy=8),
     18:dict(ra=(20,96),phi=0,el=40,roll=0,sl=9,la=(40,36),lean=-2),26:dict(ra=(16,112),phi=360-90,el=30,sl=9,la=(56,60),up=.4,hp=-8),34:dict(phi=720-120,el=24,ra=(16,122),sl=9,la=(60,70),hp=-14),42:dict(phi=960,el=34,ra=(18,132),sl=9,up=1.1,hp=-20),
     48:dict(phi=1080+40,el=78,ra=(24,142),up=2.0,lean=-6,hp=-24,la=(66,96),sl=6,air=0),53:dict(phi=1080+90,el=88,ra=(30,62),up=-3.2,lean=11,sl=3,hp=10,la=(52,60),fr=(4.4,.6,0),fl=(-4.0,-1.4,0),pl=.0,bs=.6),
     58:dict(up=-2.4,lean=6,hp=0,ra=(30,64),bs=1.35),64:dict(up=0,lean=-4,hp=-10,hr=6,la=(52,40),fr=(3.8,1.0,0),fl=(-3.4,-1.6,0),bs=1.),
     74:dict(up=.2,hr=-6,hp=-6,la=(50,38),ra=(30,60),phi=1080+80,el=86,sl=3),82:dict(phi=1080+0,el=74,ra=(6,52),sl=1,la=(26,40),hr=0,hp=0),91:dict(two=.7)},n,([0,6,14,70,90,n],[1,1,.1,.1,.6,1])); return a
def idle_shake(n=60):
    """holds the lantern to her ear, gives it a shake, nods: still full"""
    return one({10:dict(two=1,ra=(-12,56),el=66,phi=-80,sl=-1,hr=10,hy=-26,hp=4),16:dict(hr=13),20:dict(el=76,ra=(-10,62),up=.5,phi=-70),23:dict(el=60,ra=(-14,54),up=-.6,phi=-92),26:dict(el=76,ra=(-10,62),up=.6,phi=-70),29:dict(el=60,ra=(-14,54),up=-.6,phi=-92),32:dict(el=72,up=.3,phi=-78,bs=1.2),
     40:dict(hr=2,hy=-30,hp=12,el=66),45:dict(hp=-6),49:dict(hp=12),53:dict(hp=0,hr=-2)},n,([0,8,14,44,56,n],[1,1,.2,.2,.8,1]))
WALK=3.45; RUN=4.49
def walk(n=20,sp=WALK,cy=10.):
    """a cheeky, bouncing march; shoulders swing against the hips"""
    c=hold({**KR,'yaw':0,'twist':0,'hy':0,'hr':0,'hx':0,'side':0,'lean':3,'ra':(-12,42),'phi':-90,'el':54},n); t=T(n); q=t/cy; w=2*np.pi*q
    z,y=gait(q,sp,cy,.5,3.0); c['fr']=np.stack([2.2+0*t,z,y],1); z,y=gait(q+.5,sp,cy,.5,3.0); c['fl']=np.stack([-2.0+0*t,z,y],1)
    c['up']+=1.2+1.05*np.cos(2*w-.6); c['side']+=3.6*np.sin(w-.3); c['hx']+=.8*np.sin(w-.2); c['twist']+=8*np.sin(w+1.4); c['lean']+=1.6*np.cos(2*w); c['hr']-=3.4*np.sin(w-.6); c['hp']+=2.4*np.cos(2*w-1.); c['ra'][:,1]+=4*np.cos(2*w-1.3); c['el']+=4*np.sin(w-1.)+2*np.cos(2*w-1.7); c['phi']+=5*np.sin(w-.6); c['hy']+=2*np.sin(w); c['wz']=-sp*t; return c
def run_(n=20,sp=RUN,cy=10.):
    """head down, staff low across her, the lantern swinging behind and shaking out bubbles"""
    c=hold({**KR,'yaw':0,'twist':0,'hy':0,'hr':0,'hx':0,'side':0,'lean':17,'hp':-4,'ra':(-10,50),'phi':-104,'el':34,'ls':8.,'roll':0},n); t=T(n); q=t/cy; w=2*np.pi*q
    z,y=gait(q,sp,cy,.36,5.2,-.6); c['fr']=np.stack([2.0+0*t,z,y],1); z,y=gait(q+.5,sp,cy,.36,5.2,-.6); c['fl']=np.stack([-2.0+0*t,z,y],1)
    c['up']+=1.4+2.0*np.cos(2*w-2.3); c['twist']+=12*np.sin(w+1.4); c['side']+=3.*np.sin(w-.4); c['lean']+=2.2*np.cos(2*w-.6); c['hp']+=2.4*np.cos(2*w-1.6); c['ra'][:,1]+=7*np.cos(2*w-2.9); c['el']+=9*np.sin(w-.9)+3*np.cos(2*w-2.4); c['phi']+=8*np.sin(w-.5); c['wz']=-sp*t; return c
CL=dict(ready=(ready,1),idle_blow=(idle_blow,0),idle_twirl=(idle_twirl,0),idle_shake=(idle_shake,0),walk=(walk,1),run=(run_,1))
# ---------------------------------------------------------------- her view: the ring sits above her right thumb, the middle stays free
def fbob(c,k=1.,per=80): t=np.arange(len(c['rz']))/SR; q=2*np.pi*t/per; c['g'][:,1]+=k*.45*np.sin(2*q); c['g'][:,0]+=k*.3*np.sin(q); c['rz']+=k*1.3*np.sin(q-.5); c['rx']+=k*1.*np.sin(2*q-.9); return c
def fidle(n=80): return fbob(fpkeys(n,{0:{}}))
def fwalk(n=20): c=fpkeys(n,{0:{}}); w=2*np.pi*T(n)/10; c['g'][:,0]+=1.0*np.sin(w); c['g'][:,1]+=-1.2*np.abs(np.sin(w))+.4; c['rz']+=2.4*np.sin(w-.6); c['rx']+=2.*np.sin(2*w-1.2); return c
def frun(n=20): c=fpkeys(n,{0:dict(g=(24,-20,-32),rx=-12,rz=-20)}); w=2*np.pi*T(n)/10; c['g'][:,0]+=1.7*np.sin(w); c['g'][:,1]+=-2.*np.abs(np.sin(w))+.6; c['rz']+=4*np.sin(w-.6); c['rx']+=3.*np.sin(2*w-1.4); return c
def fone(K,n,**k): return fppin(fbob(fpkeys(n,{0:{},**K,n:{}}),.6),k0=5,k1=8)
def fblow(n=170): return fone({8:{},30:dict(g=(18.5,-23,-28),rz=-6,rx=6),44:dict(g=(19,-24,-27),rx=9,bs=.8),50:dict(g=(18,-22,-29),rx=0,bs=.55),66:dict(bs=.5),82:dict(g=(18,-22,-30),bs=.7),92:dict(g=(21,-22,-32),bs=1.1),120:dict(g=(22,-21,-33),rx=0),123:dict(g=(24,-23,-31),rx=6),134:dict(g=(23,-19.5,-33)),150:{}},n)
def ftwirl(n=100): return fone({6:dict(g=(23,-23,-32)),14:dict(g=(24,-10,-34),rx=-30,rz=-20,ry=152),22:dict(g=(24,2,-36),rx=-60,ry=152+200),34:dict(g=(24,6,-38),rx=-70,ry=152+540),44:dict(g=(24,4,-38),rx=-40,ry=152+720),49:dict(g=(24,-2,-36),rx=-6,rz=-6,ry=152+720),53:dict(g=(24,-26,-33),rx=2,rz=-6,bs=.6),58:dict(g=(24,-24.5,-33),bs=1.35),66:dict(g=(24,-22,-33),bs=1.),80:dict(ry=152+720),100:dict(ry=152+720)},n)
def fshake(n=60): return fone({10:dict(g=(23,-17,-30),rz=0),20:dict(g=(23,-14.5,-30)),23:dict(g=(23,-19,-30)),26:dict(g=(23,-14.5,-30)),29:dict(g=(23,-19,-30)),33:dict(g=(23,-16,-30),bs=1.2),44:dict(bs=1.)},n)
FPC=dict(ready=(fidle,1),walk=(fwalk,1),run=(frun,1),idle_blow=(fblow,0),idle_twirl=(ftwirl,0),idle_shake=(fshake,0))
# ---------------------------------------------------------------- the film
WARM=((104,156,224),(250,230,206),(1.02,1.,.96),0.)
def ringpt(F,t,off=(0,0,-3.)): W=at(F,max(0,t))[0]; return pt(W,G('staff').rc+np.array(off))
def idlebub(s,F,t,t0,fp=None):
    """t0 = tick the blow clip starts. The bubble hangs in the ring, lets go at 82, drifts up beside her, gets poked at 117"""
    u=t-t0
    if not 50<u<135: return
    gr=S1((u-51)/29.); d=3+12*gr; 
    if u<82: p=ringpt(F,t,(0,0,-2-6.5*gr)); 
    else:
        a=ringpt(F,t0+82,(0,0,-8.5)); b=at(F,t0+117)[0]; e=b['leftArm'][0]@np.array([-5.5,11.4,-1.2])+b['leftArm'][1]; e=e+nrm(e-(b['leftArm'][0]@np.array([-5.5,20,0])+b['leftArm'][1]))*7.4; q=S1((u-82)/33.); p=a+(e-a)*q+[1.6*math.sin(u*.24)*(1-q),1.2*math.sin(u*.31)+4*math.sin(math.pi*q),-5*math.sin(math.pi*q)]
    w=.07*math.sin(u*.9)*(1 if u<82 else math.exp(-(u-82)/14)+.25)
    if u<117.2: bub(s,p,d,'n',t,(1+w,1-w,1+w*.4 if u>=82 else .8+w),d=12)
    else: popball(s,p,d,'n',u-117.2,12,3,1.15,12); crumbs(s,u-118.4,p,8,2.6,9,'n',1.3,.2,.8,1.,4)
def slam(s,F,t,t0):
    """foot of the staff hits the ground at 53: a ring of foam, and the lantern hiccups bubbles"""
    u=t-t0-53
    if not 0<=u<44: return
    W=at(F,t0+53)[0]; f=pt(W,(0,G('staff').foot,0)); f[1]=.3; puffring(s,f,u,20,9,3.6,12); 
    if u<9: s.ring(f[0],f[2],4+3.2*u,2.4,('W','B','LI'),keep=C1((9-u)/5),wob=1.)
    l=lantern(F,t0+53)
    for i in range(6):
        r=rnd(i,41); a=i*1.047+.4; v=np.array([math.cos(a)*r.uniform(.8,1.3),r.uniform(1.6,2.4),math.sin(a)*r.uniform(.8,1.3)]); q=u-i*.5; end=17+r.uniform(0,16)
        if q>0: dr=(1-.86**q)/.14; p=l+v*dr+[1.2*math.sin(q*.3+i),.10*q,0]; d=(4.2,6.2,5.)[i%3]*C1(q/4+.3); bub(s,p,d,'n',t+i*3) if q<end else popball(s,p,d,'n',q-end,6,i,1.,8)
def trailb(s,F,t,t0,t1,every=5.):
    """running: the lantern shakes out a bubble every other step"""
    for i in range(int((t-26)//every),int(t//every)+1):
        b=i*every
        if b<t0 or b>t1 or t<b: continue
        r=rnd(i,17); p=lantern(F,b); u=t-b; e=12+r.uniform(0,9); q=p+[r.uniform(-.25,.25)*u,.30*u+.8*math.sin(u*.35+i),-1.3*(1-.85**u)/.15]; d=r.uniform(3.6,6.2)*C1(u/3+.35); bub(s,q,d,'n',t+i,near=24) if u<e else popball(s,q,d,'n',u-e,6,i,1.,8)
def trailfp(s,F,t,t0,t1,every=5.):
    """the same bubbles as she sees them: small and faint, they slip out of the lantern, drift outward and pass her shoulder. The middle stays free"""
    for i in range(int((t-22)//every),int(t//every)+1):
        b=i*every; u=t-b
        if b<t0 or b>t1 or u<0: continue
        r=rnd(i,17); W,L=at(F,b); m=G('staff'); X=m.world(L,(W['staff'][0]*FS,W['staff'][1]*FS)); p=X['lantern'][0]@m.bones['bub'][1]+X['lantern'][1]; e=10+r.uniform(0,5); q=p+np.array([(.10+.34*r.uniform())*u+.3*math.sin(u*.45+i),(.42+.22*r.uniform())*u,.10*u]); d=(1.25+.75*r.uniform())*C1(u/3+.3)
        if u<e: bub(s,q,d,'n',t+i,fp=True,al=.8)
        else: popball(s,q,d,'n',u-e,6,i,1.,6,fp=True,floor=False)
def _tl():
    a=chain([rep(ready(),14),idle_shake(),idle_blow(),rep(ready(),8),idle_twirl(),rep(ready(),14)],1); b=chain([rep(ready(),16),rep(walk(),70),rep(run_(),76),rep(walk(),24),rep(ready(),24)],7)
    return dict(a=solve(a),b=solve(b),fa=fpsolve(fjoin([fcut(fidle(),14),fshake(),fblow(),fcut(fidle(),8),ftwirl(),fcut(fidle(),14)],1)),fb=fpsolve(fjoin([fcut(fidle(),16),fcut(fwalk(),70),fcut(frun(),76),fcut(fwalk(),24),fcut(fidle(),24)],7)))
_F={}
def F_():
    if not _F: _F.update(_tl())
    return _F
TB=13+59.; TT=TB+169+7                                                                   # when the blow and the twirl start on the time line
SEGS=[dict(v='a',t0=0,t1=TB+150,label='1  Carry',sub='ready, and two idle moments'),dict(v='a',t0=TT-4,t1=TT+96,label='1  Carry',sub='idle: the twirl'),dict(v='b',t0=6,t1=196,label='1  Carry',sub='walk, run'),
 dict(v='slow',t0=TB+100,t1=TB+134,speed=.38,label='Slow: she cannot leave it alone'),dict(v='slow2',t0=TT+38,t1=TT+74,speed=.4,label='Slow: the lantern hiccups'),dict(v='slow3',t0=100,t1=122,speed=.35,label='Slow: running'),
 dict(v='others',t0=52,t1=176,label='What others see'),dict(v='fpa',t0=TB+30,t1=TB+142,label='What she sees',sub='idle'),dict(v='fpt',t0=TT+4,t1=TT+90,label='What she sees',sub='idle: the twirl'),dict(v='fpb',t0=6,t1=180,label='What she sees',sub='walk, run')]
CA=[(0,(-26,118,24,22,0,40)),(50,(-38,92,20,24,0,40)),(TB+28,(-66,80,22,25,-4,42)),(TB+78,(-58,78,22,26,-6,42)),(TB+112,(6,78,22,30,0,46)),(TB+130,(12,84,22,29,0,45)),(TB+165,(-16,104,22,24,0,42)),(TT+10,(-22,110,20,25,0,44)),(TT+45,(-6,116,14,30,0,46)),(TT+70,(10,108,14,26,0,45)),(TT+110,(-6,110,20,24,0,42))]
CB=[(0,(-24,118,24,24,0,42)),(40,(-44,104,18,24,6,43)),(84,(-52,108,12,24,8,45)),(120,(-30,100,9,25,8,48)),(160,(-62,106,13,25,10,48)),(212,(-26,118,22,24,0,43))]
def draw(seg,t):
    A=F_(); v=seg['v']
    if v in('a','slow','slow2'):
        F=A['a']; c=at(F,t)[0]['base'][1]; K=cam_keys(CA,t) if v=='a' else cam_keys([(TB+100,(2,62,28,34,0,44)),(TB+134,(14,66,28,32,0,44))],t) if v=='slow' else cam_keys([(TT+38,(14,92,10,28,0,44)),(TT+74,(34,92,12,26,0,44))],t)
        s=stage(t,orbit(c*[1,0,1],K),sky=WARM,near=30); world(s); put(s,F,t); idlebub(s,F,t,TB); slam(s,F,t,TT); return shoot(s,seg,t)
    if v in('b','slow3'):
        F=A['b']; c=at(F,t)[0]['base'][1]; s=stage(t,orbit(c*[1,0,1],cam_keys(CB,t) if v=='b' else cam_keys([(100,(-62,76,14,22,2,42)),(122,(-40,76,12,22,2,42))],t)),c[[0,2]],sky=WARM,near=30); runworld(s,c[2]); put(s,F,t); trailb(s,F,t,88,162); return shoot(s,seg,t)
    if v=='others':
        F=A['b']; c=at(F,t)[0]['base'][1]; cam=np.array([-122,30,-330.]); y,p=aim(cam,c+[0,22,-6]); s=stage(t,(cam,y,p,50),c[[0,2]],sky=WARM); runworld(s,-300); put(s,F,t); trailb(s,F,t,88,162); person(s,'friend',(-40,-430),60,t,stand(t)); return shoot(s,seg,t)
    F=A['fb' if v=='fpb' else 'fa']; z=at(A['b'],t)[0]['base'][1][2] if v=='fpb' else 0.; b=.9*abs(math.sin(t*2*math.pi/10))*(16<t<180) if v=='fpb' else 0.
    eye=(0,26.5+b,z); s=stage(t,eyecam(eye,0,3),(0,z),sky=WARM,near=4); runworld(s,z) if v=='fpb' else world(s); fpdraw(s,F,t)
    if v=='fpb': trailfp(s,F,t,88,162)
    if v=='fpa':                                                                             # her own bubble: it leaves the ring towards the side, never over the middle
        u=t-TB; gr=S1((u-51)/29.); d=2+10*gr
        if 51<u<82: bub(s,s.lanp+[-1.5*gr,.4*gr,-2-3*gr],d*.9,'n',t,(1+.05*math.sin(u*.9),1-.05*math.sin(u*.9),.85),fp=True,d=12)
        elif 82<=u<134:
            a=np.array([17.5,-9,-34.]); q=S1((u-82)/34.); p=a+(np.array([13,11,-38.])-a)*q+[1.2*math.sin(u*.24),1.*math.sin(u*.31),0]
            if u<117.2: bub(s,p,d*.95,'n',t,fp=True,d=12)
            else: popball(s,p,d*.95,'n',u-117.2,12,3,1.,11,fp=True,floor=False)
            if 106<u<128: k=S1((u-106)/10)*S1((128-u)/8); b=G('body'); X=b.geo(b.world({},(np.eye(3),np.zeros(3))),s.tex,only=('leftArm',)); RR=Ry(-14)@Rx(118); tip=p+[-3,-3.5,3+ (2 if u<116 else 0)]; c=tip-(RR*.62)@np.array([-5.5,12,0.])+np.array([-6,-24,6])*(1-k); s.fp.append((np.einsum('ij,nkj->nki',RR*.62,X[0])+c,np.einsum('ij,nj->ni',RR,X[1]),*X[2:]))
    return look(s,seg,t)
if __name__=='__main__': main(sys.modules['__main__'])
