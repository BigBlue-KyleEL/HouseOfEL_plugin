"""2 Gusts (tap) and 3 Breeze (hold). The server lets a gust go on tick 0, a new one every 6 ticks at most."""
from k1 import *
GR=dict(KR,pl=0,yaw=-4,twist=-4,hy=0,hr=0,fr=(3.2,3.0,0),fl=(-2.8,-3.2,0),ra=(16,80),phi=12,el=74,roll=0,sl=1,ws=16,wind=.7,la=(18,30),lean=2,hx=0)      # wheel towards the target
def gust(K,n=16):
    a=keys(n,{0:{},**K}); t=T(n); return pin(wheelfit(a,90),None,ready(),k1=6)
def gust_a(n=16):
    """from the shoulder: the staff nods forward and flicks the wind off the wheel"""
    return gust({0:{**GR,'el':58,'ra':(12,94),'lean':8,'twist':10,'hp':3,'fr':(3.2,4.2,0),'fl':(-2.8,-4.0,0),'la':(-30,34),'ws':60,'wind':1.6,'up':-1.0},2:dict(el=34,ra=(10,98),lean=13,twist=16,up=-1.7,la=(-34,46),hz=1.0),4:dict(el=38,lean=11,twist=14),
      8:dict(el=66,ra=(18,80),lean=3,twist=2,up=-.5,ws=34,hz=0,la=(4,24),wind=1.),16:{**KR,'ws':14}},n)
def gust_b(n=16):
    """back of the hand: a sweep from her left to her right"""
    return gust({0:{**GR,'phi':-62,'el':44,'ra':(-34,84),'twist':-26,'lean':6,'side':-5,'hy':4,'la':(50,34),'ws':60,'wind':1.6,'up':-.9,'roll':14},2:dict(phi=10,el=36,ra=(16,92),twist=6,side=2,lean=10,roll=-6),4:dict(phi=70,el=40,ra=(58,86),twist=24,side=6,roll=-30,la=(20,64),up=-1.6),
      8:dict(phi=74,el=62,ra=(56,76),twist=12,side=2,ws=34,lean=2,la=(14,30),up=-.4,roll=-20),16:{**KR,'ws':14}},n)
def gust_c(n=16):
    """both hands, a short push like closing a window, up on her toes"""
    return gust({0:{**GR,'phi':-20,'el':70,'ra':(-6,70),'two':1.,'ls':5.,'twist':-6,'lean':4,'up':-.8,'ws':60,'wind':1.6,'sl':-2.},2:dict(phi=0,el=58,ra=(-2,86),lean=15,up=.7,hz=2.0,hp=-4,fr=(3.0,4.6,0),fl=(-2.6,-4.4,.0)),4:dict(phi=0,el=60,lean=14,up=.6),
      8:dict(two=.6,lean=4,up=-.4,hz=.4,ra=(12,76),ws=34,el=70),12:dict(two=0),16:{**KR,'ws':14}},n)
# ---------------------------------------------------------------- Breeze
BR=dict(KR,pl=0,yaw=-14,twist=2,lean=11,side=0,hy=10,hp=-3,hr=0,hx=0,hz=1.0,up=-1.0,fr=(4.0,5.0,0),fl=(-3.0,-4.6,0),ra=(2,78),two=1.,ls=-8.5,phi=14,el=52,roll=0,sl=6.,ws=72,wind=2.0,la=(10,60))
def breeze_in(n=6): return pin(wheelfit(keys(n,{0:KR,2:dict(lean=-4,up=-.4,pl=0,ra=(20,82),phi=40,el=74,ws=20,wind=.8),4:{**BR,'lean':14,'el':46},6:BR}),90),ready(),None)
def breeze(n=40):
    """she leans into it; the staff bucks a little, her heels slide back and she takes the step again"""
    c=hold(BR,n); t=T(n); w=2*np.pi*t/20; c['lean']+=1.6*np.sin(w-.4); c['hz']+=.7*np.sin(w); c['up']+=.35*np.sin(2*w); c['el']+=2.2*np.sin(2*w-.8)+1.*np.sin(5*w); c['phi']+=3.6*np.sin(w/2*1.)*0+3.*np.sin(w-.9); c['twist']+=3*np.sin(w-.5); c['hp']+=2*np.sin(w-1.); c['hr']+=2*np.sin(w); c['side']+=1.6*np.sin(w+.6); c['fl'][:,1]+=-.5*np.sin(w/2)**2; c['op']+=.16+.05*np.sin(3*w); return wheelfit(c)
def breeze_out(n=14):
    """the wind runs out; she blows a feather off the wheel"""
    return pin(wheelfit(keys(n,{0:{**BR,'op':.16},4:dict(lean=2,two=.5,el=68,ra=(12,72),up=-.3,ws=46,wind=1.3,op=.1,ls=-4),7:dict(two=0,ls=-4),9:dict(lean=-3,el=80,ra=(28,68),ws=26,wind=.8,op=0,hp=-4),14:{**KR,'ws':12}}),90),None,ready())
CL=dict(gust_a=(gust_a,0),gust_b=(gust_b,0),gust_c=(gust_c,0),breeze_in=(breeze_in,0),breeze=(breeze,1),breeze_out=(breeze_out,0))
# ---------------------------------------------------------------- her view
def fg(K,n=16): return wheelfit(fpkeys(n,{0:{},**K,n:dict(ws=12)}),90)
def fgust_a(): return fg({0:dict(rx=-20,g=(17,-20,-34),ws=60,wind=1.6),2:dict(rx=-34,g=(15.5,-17,-38)),4:dict(rx=-30,g=(16,-18,-37)),9:dict(rx=-2,g=(18.5,-24,-32),ws=30,wind=.9)})
def fgust_b(): return fg({0:dict(rz=6,rx=-12,g=(15.5,-21,-33),ws=60,wind=1.6),2:dict(rz=-16,rx=-22,g=(18,-19,-35)),4:dict(rz=-28,rx=-14,g=(21,-20.5,-33)),9:dict(rz=-16,g=(20,-23.5,-32),rx=-6,ws=30,wind=.9)})
def fgust_c(): return fg({0:dict(rx=-8,g=(17,-22,-31),ws=60,wind=1.6),2:dict(rx=-20,g=(16.5,-17.5,-41)),4:dict(rx=-19,g=(16.5,-18,-40)),9:dict(rx=-2,g=(18.5,-24,-31.5),ws=30,wind=.9)})
FB_=dict(rx=-24,rz=-10,g=(18.,-19.,-34),ws=72,wind=2.,op=.12)
def fbreeze_in(n=6): return wheelfit(fpkeys(n,{0:{},2:dict(rx=4,g=(18.5,-24.5,-30.5)),6:FB_}),90)
def fbreeze(n=40): c=fpkeys(n,{0:FB_}); t=T(n); w=2*np.pi*t/20; c['g'][:,0]+=.5*np.sin(w); c['g'][:,1]+=.5*np.sin(2*w)+.15*np.sin(6*w); c['rz']+=1.6*np.sin(w-.7); c['rx']+=1.6*np.sin(2*w-.7); return wheelfit(c)
def fbreeze_out(n=14): return wheelfit(fpkeys(n,{0:FB_,5:dict(rx=-6,g=(18.4,-22.5,-32.5),ws=44,wind=1.2,op=.05),10:dict(rx=0,g=(18.5,-24.2,-31.6),ws=22),14:dict(ws=12)}),90)
FPC=dict(gust_a=(fgust_a,0),gust_b=(fgust_b,0),gust_c=(fgust_c,0),breeze_in=(fbreeze_in,0),breeze=(fbreeze,1),breeze_out=(fbreeze_out,0))
# ---------------------------------------------------------------- effects
SPD=24.; GL=8                                                                 # units a tick, ticks of flight (12 blocks)
def gustfx(s,a,d,t,stop=None,kind=0,fp=False,wheel=None):
    """one gust: a curl of wind with two ribbons wound round its path and a feather in the middle. a = where it leaves, d = direction, stop = ticks until it meets something"""
    T_=stop if stop is not None else GL
    if t<0: return
    a=np.asarray(a,float); d=np.asarray(d,float)/np.linalg.norm(d); of=np.zeros(3) if wheel is None else np.asarray(wheel,float)-a; bl=lambda q:(1-S1(np.asarray(q,float)/62.))[...,None]*of; e=np.cross(d,[0,1.,0]); e/=np.linalg.norm(e); f=np.cross(e,d); h=min(t,T_)*SPD; tail=max(0,min(h,h-46+max(0,t-T_)*SPD*0)); fade=1 if t<=T_ else C1(1-(t-T_)/3.)
    if fade>0:
        L0=54*fade; z=np.linspace(0,1,9); q=h-z*min(L0,h+6)
        if kind==0 or kind==1:
            for sd in(0,1):
                an=q*.085*(1 if kind==0 else -1)+sd*np.pi+t*.9; r=(1.2+3.6*np.sin(np.pi*np.minimum(1,z*1.1+.08)))*(1.15 if not fp else 1.); X=a+bl(q)+d*q[:,None]+(e*np.cos(an)[:,None]+f*np.sin(an)[:,None])*r[:,None]; wind(s,X,f*np.cos(an)[:,None]*-1+e*np.sin(an)[:,None],3.6,seed=sd+kind*2,keep=100*fade)
        else:
            X=a+bl(q)+d*q[:,None]; wind(s,X+f*2.0*np.sin(q*.08)[:,None],f,6.2,seed=5,keep=100*fade); wind(s,X+e*3.4*np.sin(q*.08)[:,None],e,4.,seed=6,keep=100*fade)
        if t<=T_: p=a+d*h+bl(h); bits(s,[('curl',p+d*2,face(s,p)@Rz(-t*26*(1 if kind!=1 else -1)),(1.15,1.15,1.35)[kind]*(.6 if fp and t<1.5 else 1)),('down' if kind!=1 else 'downm',p-d*10,Rz(t*40)@Rx(50),.62)])
    if t>T_: p=a+d*T_*SPD; curls(s,p,t-T_,5,5.2,9,seed=kind,size=1.,flat=.7); burst(s,p,t-T_,4,3.4,14,seed=kind+3,size=.7,up=.8)
def flash(s,W,t,q=WHEEL,k=1.):
    """the wheel lets go: one curl opens on it"""
    if 0<=t<5: p=pt(W,q); bits(s,[('curl',p,face(s,p)@Rz(-t*30),k*(.8+.5*t)*C1((5-t)/2.5))])
# a stage for the gusts: she faces -z; an enemy 9 blocks out, a friend 5 blocks out a little to the left
STEP=7; TAPS=[(i*STEP,'abcacb'[i%6]) for i in range(9)]
EN=(6.,-148.); FRI=(-15.,-84.)
def _combo():
    cs=[rep(ready(),10)]+[{k:v[:int(STEP*SR)+1+2*SR] for k,v in dict(a=gust_a,b=gust_b,c=gust_c)[k]().items()} for _,k in TAPS[:-1]]+[dict(a=gust_a,b=gust_b,c=gust_c)[TAPS[-1][1]](),rep(ready(),24)]; o=cs[0]
    for c in cs[1:]: o=fade(o,c,2)
    return o
def _fcombo():
    fc=lambda c,n:{q:v[np.arange(n*SR+1)%(len(v)-1)] for q,v in c.items()}; M=dict(a=fgust_a,b=fgust_b,c=fgust_c); cs=[fc(fidle(),10)]+[{k:v[:int(STEP*SR)+1+2*SR] for k,v in M[k]().items()} for _,k in TAPS[:-1]]+[M[TAPS[-1][1]](),fc(fidle(),24)]; return fjoin(cs,2)
def fjoin(cs,k=2):
    o=cs[0]
    for c in cs[1:]: m=k*SR; u=S1(np.arange(m+1)/m); o={q:np.concatenate([o[q][:-m-1],o[q][-m-1:]*(1-u.reshape(-1,*[1]*(o[q].ndim-1)))+c[q][:m+1]*u.reshape(-1,*[1]*(o[q].ndim-1)),c[q][m+1:]]) for q in o}
    return o
T0=8.                                                                       # film tick of the first tap (the 2-tick blend starts there)
_F2={}
WP=[]
def F2():
    if not _F2: _F2.update(tp=solve(_combo()),fp=fpsolve(_fcombo())); WP[:]=[pt(at(_F2['tp'],T0+tt+1.)[0],WHEEL) for tt,_ in TAPS]
    return _F2
def targets(i): return (np.array([EN[0],20,EN[1]]),None) if i%3!=1 else (np.array([FRI[0],20,FRI[1]]),'f')
def stage(s,F,t,fp=False,W=None,R=None,p=None,who=True):
    """gusts in the air, the enemy pushed, the friend healed"""
    hits=[]
    for i,(tt,k) in enumerate(TAPS):
        u=t-(T0+tt); tg,fr=targets(i)
        if u<0: continue
        a=np.array([4.,22.,-14.]) if not fp else np.array([9.,20.,-30.]); d=tg-a; L=np.linalg.norm(d); st=None
        if not fr: st=min(GL,(L-4)/SPD)
        else: d=np.array([FRI[0]+9,21,FRI[1]*2.4])-a
        if u<20: gustfx(s,a,d,u,st,dict(a=0,b=1,c=2)[k],fp,WP[i] if not fp else None)
        if not fr: hits.append(T0+tt+st)
        else:
            hp=T0+tt+(L)/SPD
            if (i//3)*21<=tt: heal(s,(FRI[0],0,FRI[1]),t-hp,1,big=1.1,seed=i) if healok(i) else None
    push=0; hop=0; fl=0; lean=0
    for h in hits:
        if t>=h: v=t-h; push+=5.6*(1-math.exp(-v/3.)); hop+=2.6*max(0,math.sin(math.pi*min(1,v/6))); lean+=16*math.exp(-v/4)*C1(v); fl=max(fl,1 if v<.7 else 0)
    if who:
        person(s,'grump',(EN[0],EN[1]-push),180,t,zwalk(t,.4,.8),h=hop,tilt=(-min(26,lean)*-1,0),flash=fl); glad=max([0]+[C1((t-(T0+tt+4))/3)*C1((T0+tt+22-t)/6) for i,(tt,k) in enumerate(TAPS) if targets(i)[1] and healok(i) and t>T0+tt+4]); L=stand(t,1.); L['leftArm']=Rx(150*glad)@Rz(-16*glad+3); L['head']=Ry(-20*glad)@Rx(-6*glad); person(s,'friend',FRI,170+20*0,t,L,h=1.6*glad*abs(math.sin(t*.5)))
def healok(i):
    """a friend can take a gust heal once a second"""
    ts=[T0+TAPS[j][0] for j in range(len(TAPS)) if targets(j)[1]]; last=-99; ok=[]
    for v in ts:
        if v-last>=20: ok.append(v); last=v
    return T0+TAPS[i][0] in ok
SEGS=[dict(v='hero',t0=0,t1=92,label='2  Gusts',sub='tap, tap, tap: three different flicks'),dict(v='side',t0=4,t1=92,label='2  Gusts',sub='a gust that passes a friend heals them'),dict(v='slow',t0=6,t1=32,speed=.3,label='Slow: nod, sweep, push'),dict(v='slowhit',t0=8,t1=36,speed=.35,label='Slow: the hit, and the heal in passing'),dict(v='others',t0=0,t1=92,label='What others see'),dict(v='fp',t0=0,t1=92,label='What she sees'),dict(v='friend',t0=4,t1=70,speed=.8,label='What the healed friend sees')]
def draw(seg,t):
    A=F2(); F=A['tp']; v=seg['v']; fpv=v in('fp','friend'); ey=np.array([FRI[0],26,FRI[1]])
    K=dict(hero=[(0,(-58,112,24,31,10,46)),(46,(-40,108,20,31,12,46)),(92,(30,118,24,31,8,46))],side=[(4,(-104,170,40,20,74,48)),(92,(-128,180,54,18,74,48))],slow=[(6,(-64,96,18,31,8,44)),(32,(-34,96,18,31,8,44))],slowhit=[(8,(-150,120,44,22,86,48)),(36,(-122,140,40,20,90,48))]).get(v)
    if K: cam=orbit((0,0,0),cam_keys(K,t))
    elif v=='others': c=np.array([-120,28,-170.]); cam=(c,*aim(c,(0,24,-62)),56)
    else: cam=eyecam((0,26,0),0,3) if v=='fp' else eyecam(ey,192,2)
    s=stage_(t,cam,(0,-60),near=8 if fpv else 52); world(s)
    if v=='fp': stage(s,F,t,True); fpdraw(s,A['fp'],t); s.fpc=1; return look(s,*cam)
    W=put(s,F,t)
    if v=='friend':
        for i,(tt,k) in enumerate(TAPS):
            u=t-(T0+tt); tg,fr=targets(i)
            if fr:
                a=np.array([4.,22.,-14.]); gustfx(s,a,np.array([FRI[0]+9,21,FRI[1]*2.4])-a,u,None,dict(a=0,b=1,c=2)[k],wheel=WP[i])
                if healok(i): friendheal(s,ey,192,u-3)
        return look(s,*cam)
    stage(s,F,t)
    for i,(tt,k) in enumerate(TAPS): flash(s,at(F,T0+tt+1)[0],t-(T0+tt))
    COST[t]=cost(s); return shoot(s)
def friendheal(s,eye,yaw,t,n=1,seed=0):
    """what a healed player sees: a few small, see-through hearts rising along the left and right edge. Nothing in the middle, nothing on top"""
    if not 0<=t<24: return
    def go():
        M=Ry(-yaw); L=[]; r=rnd(seed,4); m=4 if n==1 else 7
        for i in range(m):
            sd=1 if i%2 else -1; u=C1((t-i*1.6)/16); x=sd*(25+r.uniform(0,9)); q=np.asarray(eye)+M@np.array([x,-15+26*u,-32-r.uniform(0,5)])
            if 0<u<1: L.append(('plus' if i%4==2 else 'heart',q,M@Rz(7*math.sin(t*.35+i)),.62*math.sin(math.pi*u)**.6))
        bits(s,L); s.ring(eye[0],eye[2],9+9*C1(t/7),2.4,('P1','P2','P3'),keep=C1((18-t)/12),wob=.8)
    import film; film.late(s,film.OWN,go)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0](),loop=bool(CL[a[2]][1])); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')])
    else: main(sys.modules['__main__'])
