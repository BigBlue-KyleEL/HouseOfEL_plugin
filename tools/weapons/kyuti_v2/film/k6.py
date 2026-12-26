"""6 Pinwheel Post (slot 9): planted up to 5 blocks ahead, radius 4, +1 every 2 seconds, 15 seconds."""
from k5 import *
import film
def plant_(n=22):
    """dips the wheel to the ground and pulls: the little one comes up out of the grass as if it had been waiting"""
    K={0:dict(KR,pl=0,yaw=0,twist=8,hy=0,hr=0,lean=15,hp=10,up=-2.2,ra=(6,76),phi=0,el=24,sl=4,two=1.,ls=-6.5,la=(10,60),ws=40,wind=1.2,fr=(3.4,4.6,0),fl=(-2.8,-3.6,0)),
       2:dict(lean=20,hp=12,up=-3.2,ra=(4,68),el=14,ls=-6.5),6:dict(lean=-7,hp=-2,up=1.0,ra=(8,112),el=58,ls=-6.5,ws=58,wind=1.6,op=.4),
       10:dict(up=-.5,lean=-3,two=.3,ra=(16,92),el=66,hp=2,ls=-5),14:dict(two=0,lean=0,ra=(30,72),phi=60,el=82,sl=1,la=(24,34),hr=6,ws=24,op=0),22:{**KR,'ws':14}}
    return pin(wheelfit(keys(n,K),90),None,ready())
CL=dict(plant=(plant_,0))
def fplant(n=22): return wheelfit(fpkeys(n,{0:dict(g=(17,-22,-34),rx=-40,rz=-2,ws=40,wind=1.2),2:dict(g=(16.5,-25,-35),rx=-52),6:dict(g=(18,-15,-31),rx=4,rz=-8,ws=58,wind=1.6,op=.4),10:dict(g=(18.5,-21,-31),rx=2),15:dict(ws=24,op=0),22:dict(ws=14)}),90)
FPC=dict(plant=(fplant,0))
PT=300.; PR=64.; EVERY=40
def postpose(t):
    """bones and height of the little one at age t (ticks)"""
    Z=np.zeros(3); L={}
    if t<0: return None
    g=PchipInterpolator([0,3,6,9,12],[-24,3.5,-1.2,.5,0])(min(t,12)); fold=C1((t-3)/6); pul=(t%EVERY); near=C1((pul-30)/10) if t<PT-10 else 0; hit=math.exp(-pul/5.) if t>EVERY-1 and t<=PT else 0; slow=1-.75*C1((t-PT+44)/44)
    A=12*min(t,PT); n=int(min(t,PT)//EVERY)                               # wheel: steady, quicker before each pulse
    ang=12*t*1.0+n*220+220*(near**2)-(0 if t<PT-44 else 4.2*(t-PT+44)**2/44*1.0)
    L['pwheel']=(Rz(-ang),Z)
    for k in range(4): L[f'pb{k}']=(Ry(80*(1-S1(fold))),Z)
    fl=10*math.sin(t*.35)*(.4+hit*1.6)+34*hit; up=S1((t-6)/6); rest=-60*(1-up); fall=-34*C1((t-PT+50)/40)*(t<PT+1)
    fw=0
    if t>PT: fw=46*math.sin((t-PT)*1.9)
    L['pw_r']=(Rz(rest*-1*-1+fl+fall+fw),Z); L['pw_l']=(Rz(-(rest*-1*-1+fl+fall+fw)),Z)
    wob=(3*math.sin(t*.16)+7*hit*math.sin(pul*1.1))+(9*math.sin(t*.5)*C1((t-PT+40)/30) if t<PT else 0); L['stake']=(Rz(wob*.5)@Rx(-4*hit),Z); L['phead']=(Ry(12*math.sin(t*.05))@Rx(-8*near+10*hit),Z)
    return L,float(g)
def postdraw(s,p,t,yaw=0.,rng=True):
    """the post and all its wind, age t"""
    if t<0 or t>PT+24: return
    p=np.asarray(p,float); L,g=postpose(t); m=G('post'); off=np.zeros(3); R=Ry(180-yaw); keep=1
    if t>PT: u=t-PT; off=np.array([6*math.sin(u*.35),.0+1.5*u+.10*u*u,-.06*u*u]); keep=C1((22-u)/3.); R=R@Rx(-18*C1(u/6))
    if keep>0:
        q=m.geo(m.world(L,(R,p+[0,g,0]+off)),s.tex); s.add(q); s.shadow(q[0])
    if t<10: chunks(s,t,p+[0,1,0],9,3.2,11,('soil','soil2','L2','L1'),1.7,.26,1.6,2.5,5,True,0.); curls(s,p+[0,4,0],t-3,5,4.,9,seed=2,size=.8)
    if t>PT:
        u=t-PT; burst(s,p+[0,8,0],u,6,2.6,16,seed=4,size=.8); 
        if u>16: burst(s,p+off+[0,18,0],u-16,8,3.,18,seed=6,size=.8)
    if 8<t<PT:
        o=C1((t-8)/8)*C1((PT-t)/14); swirl(s,p,6.5*o,10.5*o,3,17,1.0,t*13,3.0*o,14,seed=1,keep=90*o); L_=[]
        for i in range(4): a=t*2.1*D+i*np.pi/2; q=p+[math.sin(a)*PR*.96,3.6+.8*math.sin(t*.2+i),-math.cos(a)*PR*.96]; L_.append(('curl',q,face(s,q)@Rz(-t*7),.62*o))
        for i in range(3): a=-t*3.0*D+i*2.1; L_.append((('petal','leaf','down')[i],p+[math.sin(a)*22,9+4*math.sin(t*.13+i*2),-math.cos(a)*22],Ry(t*9+i*60)@Rx(t*6),.8*o))
        bits(s,L_); 
        if rng: s.ring(p[0],p[2],PR,1.6,('M0','M2'),keep=.42*o,wob=.8)
    n=int(min(t,PT)//EVERY)
    if n>=1:
        u=t-n*EVERY
        if u<13 and t<=PT+12: e=1-(1-C1(u/9))**2; k=C1((13-u)/4); ringwave(s,p+[0,.2,0],max(5,PR*e),9*(1-.35*e),keep=100*k,a0=u*6,tiles=14); film.late(s,film.BODY,lambda:s.ring(p[0],p[2],max(3,PR*e),3.6,('P1','P2','P3'),keep=k,wob=1.))
PP=np.array([4.,0,-66.]); PF=np.array([-30.,0,-92.]); PF2=np.array([40.,0,-88.]); T6=22.
def pulses(t0): return [t0+EVERY*k for k in range(1,8)]
def crowd6(s,t,skip=False):
    if not skip:
        gl=max(C1((t-q-3)/3)*C1((q+22-t)/8) for q in pulses(T6)); L=stand(t,.4); hurt=C1((T6+42-t)/8); L['waist']=Rx(-20*hurt)@L['waist']; L['head']=Rx(18*hurt-12*gl); L['leftArm']=Rx(50*hurt+130*gl)@Rz(12*hurt-16*gl-3); L['rightArm']=Rx(20*hurt)@Rz(3); person(s,'friend',PF[[0,2]],152,t,L,h=2*gl*abs(math.sin(t*.45)))
    for i,q in enumerate(pulses(T6)):
        if not skip: heal(s,PF,t-q-3,1,big=1.15,seed=i)
        heal(s,(0,0,0),t-q-7,1,h=36,big=.8,seed=i+9)
_F6={}
def F6():
    if not _F6:
        fc=lambda c,n:{q:v[np.arange(n*SR+1)%(len(v)-1)] for q,v in c.items()}; n0=int(T6)+2
        _F6['a']=solve(chain([rep(ready(),n0),plant_(),rep(ready(),300)],2)); _F6['fp']=fpsolve(fjoin([fc(fidle(),n0),fplant(),fc(fidle(),120)],2)); b=chain([rep(walk(),20),plant_(),rep(walk(),50)],2); n=(len(b['yaw'])-1)//SR; _F6['w']=solve(over(b,rep(walk(),n)))
    return _F6
SEGS=[dict(v='hero',t0=0,t1=112,label='6  Pinwheel Post (slot 9)',sub='planting, then a heal every 2 seconds, radius 4'),dict(v='slow',t0=20,t1=44,speed=.3,label='Slow: she pulls it out of the grass'),dict(v='live',t0=90,t1=152,speed=.8,label='How it lives: it takes a breath before every pulse'),dict(v='end',t0=276,t1=T6+PT+24,speed=.9,label='After 15 seconds: it gets tired, then flies away'),dict(v='others',t0=6,t1=92,label='What others see'),dict(v='walk',t0=0,t1=70,label='The same while she walks'),dict(v='fp',t0=10,t1=110,label='What she sees'),dict(v='friend',t0=40,t1=116,label='What the healed friend sees')]
def draw(seg,t):
    A=F6(); v=seg['v']
    if v=='walk':
        F=A['w']; c=at(F,t)[0]['base'][1]*[1,0,1]; cam=orbit(c,cam_keys([(0,(-52,160,40,26,20,48)),(70,(-96,170,44,22,20,50))],t)); s=stage_(t,cam,(0,c[2])); world(s); put(s,F,t); q=at(F,20)[0]['base'][1]*[1,0,1]; postdraw(s,q+PP,t-20); COST[t]=cost(s); return shoot(s)
    F=A['a']; fpv=v in('fp','friend'); ey=PF+[0,26,0]; ya=math.degrees(math.atan2(PP[0]-PF[0],-(PP[2]-PF[2])))
    K=dict(hero=[(0,(-44,150,40,24,34,50)),(50,(-60,154,40,22,38,50)),(112,(-84,160,44,20,38,50))]).get(v)
    if K: cam=orbit((0,0,0),cam_keys(K,t))
    elif v=='slow': cam=orbit(PP*.5,cam_keys([(20,(82,112,26,22,0,46)),(44,(66,112,26,22,0,46))],t))
    elif v=='live': cam=orbit(PP,cam_keys([(90,(126,78,26,15,0,46)),(152,(158,78,28,15,0,46))],t))
    elif v=='end': cam=orbit(PP,cam_keys([(276,(134,80,18,16,0,46)),(320,(146,86,16,22,0,48)),(346,(150,96,14,42,0,52))],t))
    elif v=='others': c=np.array([140,32,-150.]); cam=(c,*aim(c,(-4,18,-50)),52)
    else: cam=eyecam((0,26,0),0,8) if v=='fp' else eyecam(ey,ya,8)
    s=stage_(t,cam,(0,-60),near=8 if fpv else 34); world(s); postdraw(s,PP,t-T6)
    if v=='fp': crowd6(s,t); fpdraw(s,A['fp'],t); return look(s,*cam)
    put(s,F,t); crowd6(s,t,v=='friend')
    if v=='friend':
        for i,q in enumerate(pulses(T6)): friendheal(s,ey,ya,t-q-4,seed=i)
        return look(s,*cam)
    COST[t]=cost(s); return shoot(s)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0]()); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')])
    else: main(sys.modules['__main__'])
