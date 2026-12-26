"""1 Carry: ready, idle moments, walk, run. The pinwheel answers every step."""
from film import *
KR=dict(yaw=-10,lean=-1,twist=-6,side=1.,hx=-.6,hz=0,hy=6,hp=0,hr=2,fr=(3.0,1.4,0),fl=(-2.5,-1.2,0),ra=(38,66),la=(14,9),phi=80,el=87,roll=0,pl=1,px=10.5,pz=-4.5,ws=4.5,wind=.35)
def hold(P_,n): return keys(n,{0:P_})
def breathe(c,k=1.,per=80):
    n=len(c['yaw']); t=np.arange(n)/SR; q=2*np.pi*t/per; c['up']+=k*(.28*np.sin(2*q)-.2); c['hx']+=k*.55*np.sin(q-.4); c['side']+=k*1.0*np.sin(q+.5); c['lean']+=k*.9*np.sin(2*q-.6); c['twist']+=k*1.6*np.sin(q+.2); c['hy']+=k*4*np.sin(q-.8); c['hp']+=k*1.6*np.sin(2*q-1.1); c['hr']+=k*1.5*np.sin(q-1.2); c['la'][:,1]+=k*2.6*np.sin(2*q-.9); c['ra'][:,1]+=k*1.0*np.sin(2*q-.8); c['wind']+=k*.12*np.sin(q+1); return c
def ready(n=80): return breathe(hold(KR,n))
def under(a,n,w):
    """the breathing of the ready pose goes on underneath"""
    r=rep(ready(),n)
    for k in a:
        if k in('wx','wy','wz','wyaw','ws','pl','px','pz'): continue
        d=r[k]-np.asarray(KR.get(k,BASE[k]),float); a[k]=a[k]+d*w.reshape(-1,*[1]*(d.ndim-1))
    return a
def idle_blow(n=160):
    """brings the wheel down to her face, takes a breath, blows. It spins far better than she expected"""
    K={0:KR,14:{**KR},
     20:dict(lean=2,hp=6,hy=8,ra=(30,58),pl=1,ws=4.5),
     30:dict(pl=0,ra=(4,62),phi=-30,el=46,roll=150,sl=9,la=(14,46),lean=-1,twist=6,hy=0,hp=6,ws=4.5),
     42:dict(pl=0,ra=(-6,70),phi=-52,el=27,roll=176,sl=17,la=(26,62),two=0,lean=-2,twist=8,hy=-14,hp=5,hr=4,ws=5),
     52:dict(lean=-7,hp=-9,up=.2,la=(28,64),hy=-14,ra=(-6,72),el=27,ws=4.5,wind=.35),                       # breath in
     56:dict(lean=8,hp=15,up=-.9,hy=-15,ra=(-6,71),ws=8,wind=.5),                                         # blow
     60:dict(lean=9,hp=14,up=-.9,ws=50,wind=2.),66:dict(lean=8,hp=12,ws=58,wind=2.1,ra=(-6,72),el=27),
     70:dict(lean=-8,hp=-6,up=.4,ws=54,wind=1.8,hy=-10,ra=(-2,80),el=31,la=(52,76),fr=(3.0,1.4,0),fl=(-2.5,-1.2,0)),             # startled
     80:dict(lean=-6,hp=2,up=0,hr=8,ws=44,wind=1.4,la=(60,92),ra=(-2,78)),
     86:dict(up=1.4,air=.0,hr=-8,la=(56,100),lean=-3,ws=38,hp=-6),92:dict(up=-.9,hr=8,la=(50,84),ws=33),98:dict(up=1.2,hr=-7,la=(54,98),ws=28),104:dict(up=-.7,hr=5,la=(44,70),ws=24,wind=.8,ra=(-2,74),phi=-50,el=30,roll=176,sl=16,lean=-1,hp=0),
     118:dict(pl=0,ra=(12,66),phi=0,el=62,roll=70,sl=6,la=(20,26),hy=6,hp=-3,hr=2,ws=12),
     130:dict(pl=1,ra=(38,68),phi=80,el=88,roll=0,sl=0,la=(14,12),up=-.8,ws=6,wind=.5),136:dict(up=0,ws=4.5),160:KR}
    a=under(keys(n,K),n,np.interp(T(n),[0,14,30,124,140,160],[1,1,.25,.25,1,1])); a['ws']*=1; return pin(wheelfit(a),ready(),ready())
def wheelfit(c,mult=180):
    """the wheel must end where it began, so loops and joins don't jump"""
    ws=c['ws']; tot=np.sum((ws[1:]+ws[:-1])/2/SR); c['ws']=ws*(round(tot/mult)*mult or mult)/tot; return c
def idle_twirl(n=120):
    """spins it over her head for fun, and it works better than planned: her feet leave the ground"""
    K={0:KR,6:{**KR},12:dict(up=-1.4,lean=5,hp=3,pl=1,ra=(34,58),la=(16,24)),
     18:dict(pl=0,up=.3,lean=-2,ra=(20,112),phi=80,el=62,roll=0,sl=8,la=(24,40),hp=-10,ws=8,twist=0,hy=4,yaw=-6),
     25:dict(ra=(24,158),phi=60,el=16,roll=0,sl=20,la=(40,70),hp=-18,ws=22,wind=1.1,lean=-3),
     34:dict(phi=-150,el=10,ws=38,wind=1.7,la=(56,84)),42:dict(phi=-460,el=9,ws=52,wind=2.1,op=.3,la=(60,92),ra=(24,166)),52:dict(phi=-900,el=9,ws=60,wind=2.2,op=.4,hp=6,la=(58,96)),
     60:dict(phi=-1230,el=10,ws=56,hp=20,la=(60,104),ra=(24,166)),70:dict(phi=-1560,el=14,ws=44,wind=1.7,op=.2,hp=12,la=(50,86),sl=20),
     77:dict(phi=-1670,el=40,ra=(26,130),sl=12,ws=30,wind=1.2,op=0,la=(40,60),lean=2,hp=8),83:dict(phi=-1720,el=78,ra=(36,78),sl=3,up=-1.9,lean=5,pl=0,ws=20,hp=8,la=(26,30)),87:dict(phi=-1720,el=87,pl=1,sl=0,ra=(38,66),up=-1.4,ws=15,wind=.7),
     94:dict(up=0,lean=-1,hp=-3,hr=5,la=(18,16),ws=10),104:dict(ws=6,hr=2,la=(14,10)),120:{**KR,'phi':-1720}}
    a=keys(n,K); t=T(n); a['phi']=np.where(t>90,a['phi']+1800,a['phi']); a['phi'][-1]=KR['phi']; lift=PchipInterpolator([0,40,47,56,66,76,82,120],[0,0,2.2,6.2,6.6,2.6,0,0])(t); a['up']+=lift; a['air']=np.interp(t,[39,42,79,82],[0,1,1,0]); g=a['air']
    a['fr'][:,2]+=0; a['fr'][:,1]+=g*(2.4*np.sin(t*.8)-1); a['fl'][:,1]+=g*(2.4*np.sin(t*.8+2.6)+1); a['side']+=g*4*np.sin(t*.33); a['yaw']+=g*8*np.sin(t*.2)
    a=under(a,n,np.interp(t,[0,6,18,86,104,120],[1,1,.1,.1,1,1])); return pin(wheelfit(a),ready(),ready())
WALK=3.45; RUN=4.49
def walk(n=20,sp=WALK,cy=10.):
    """a light, springy step; the staff walks along upright and the wheel wakes up"""
    c=hold({**KR,'yaw':0,'twist':0,'hy':0,'hr':0,'hx':0,'lean':3,'pl':0,'ra':(24,60),'phi':10,'el':82,'roll':0,'la':(6,8),'ws':18,'wind':.95,'sl':-1.6},n); t=T(n); q=t/cy; w=2*np.pi*q
    z,y=gait(q,sp,cy,.5,2.7); c['fr']=np.stack([2.2+0*t,z,y],1); z,y=gait(q+.5,sp,cy,.5,2.7); c['fl']=np.stack([-2.0+0*t,z,y],1)
    c['up']+=1.1+.85*np.cos(2*w-.6); c['side']+=2.8*np.sin(w-.3); c['hx']+=.6*np.sin(w-.2); c['twist']+=6*np.sin(w+1.4); c['lean']+=1.3*np.cos(2*w); c['hr']-=2.4*np.sin(w-.6); c['hp']+=2.2*np.cos(2*w-1.); c['la'][:,1]=6+34*np.sin(w+1.7); c['ra'][:,1]+=5*np.cos(2*w-1.3)+3*np.sin(w-1.4); c['el']+=2.6*np.cos(2*w-1.7); c['phi']+=0; c['hy']+=1.5*np.sin(w); c['ws']+=5*np.cos(2*w-1); c['wz']=-sp*t; return wheelfit(c)
def run_(n=20,sp=RUN,cy=10.):
    """she runs the way every child runs with a pinwheel: arm up, wheel into the wind"""
    c=hold({**KR,'yaw':0,'twist':0,'hy':0,'hr':0,'hx':0,'side':0,'lean':15,'hp':-3,'pl':0,'ra':(16,112),'phi':4,'el':73,'roll':0,'la':(-8,20),'ws':45,'wind':1.8,'sl':2.,'op':.18},n); t=T(n); q=t/cy; w=2*np.pi*q
    z,y=gait(q,sp,cy,.36,4.8,-.6); c['fr']=np.stack([2.0+0*t,z,y],1); z,y=gait(q+.5,sp,cy,.36,4.8,-.6); c['fl']=np.stack([-2.0+0*t,z,y],1)
    c['up']+=1.3+1.8*np.cos(2*w-2.3); c['twist']+=9*np.sin(w+1.4); c['side']+=2.2*np.sin(w-.4); c['lean']+=1.8*np.cos(2*w-.6); c['hp']+=2.2*np.cos(2*w-1.6); c['la'][:,1]=8+58*np.sin(w+1.7); c['ra'][:,1]+=5*np.cos(2*w-2.9); c['el']+=4*np.cos(2*w-2.8); c['op']+=.05*np.cos(2*w); c['wz']=-sp*t; return wheelfit(c)
CL=dict(ready=(ready,1),idle_blow=(idle_blow,0),idle_twirl=(idle_twirl,0),walk=(walk,1),run=(run_,1))

# ---------------------------------------------------------------- her own view
def fbob(c,k=1.,per=80): t=np.arange(len(c['rz']))/SR; q=2*np.pi*t/per; c['g'][:,1]+=k*.45*np.sin(2*q); c['g'][:,0]+=k*.25*np.sin(q); c['rz']+=k*.9*np.sin(q-.5); c['rx']+=k*.9*np.sin(2*q-.9); return c
def fidle(n=80): return wheelfit(fbob(fpkeys(n,{0:{}})))
def fwalk(n=20): c=fpkeys(n,{0:dict(ws=18,wind=.95)}); w=2*np.pi*T(n)/10; c['g'][:,0]+=.9*np.sin(w); c['g'][:,1]+=-1.*np.abs(np.sin(w))+.4; c['rz']+=1.6*np.sin(w-.6); c['rx']+=1.8*np.sin(2*w-1.2); return wheelfit(c)
def frun(n=20): c=fpkeys(n,{0:dict(ws=45,wind=1.8,op=.18,g=(18.5,-20.5,-31),rx=-14,rz=-6)}); w=2*np.pi*T(n)/10; c['g'][:,0]+=1.5*np.sin(w); c['g'][:,1]+=-1.6*np.abs(np.sin(w))+.6; c['rz']+=2.4*np.sin(w-.6); c['rx']+=2.6*np.sin(2*w-1.4); return wheelfit(c)
def fblow(n=160): 
    c=fpkeys(n,{0:{},14:{},34:dict(g=(17,-26,-28),rz=-3,rx=6,ry=-186),52:dict(g=(17,-26.6,-28),rx=8,ws=4.5),57:dict(g=(17,-25.6,-29.5),rx=0,ws=20,wind=1.),61:dict(ws=52,wind=2.),68:dict(g=(18,-24.4,-32),rx=-9,ws=56,wind=2.1),80:dict(ws=44,wind=1.4),100:dict(ws=26,g=(17.5,-25.4,-30),rx=0),122:dict(g=(18.2,-24,-31.5),ws=12,rx=-3,ry=-190,wind=.6),140:{},160:{}}); return wheelfit(fbob(c))
def ftwirl(n=120):
    c=fpkeys(n,{0:{},6:{},12:dict(g=(18.5,-25,-32)),20:dict(g=(18,-14,-32),rx=-20,ws=10),28:dict(g=(16,8,-30),rx=-52,rz=-14,ws=30,wind=1.5),40:dict(g=(15,22,-28),rx=-80,rz=-20,ws=52,wind=2.1),66:dict(g=(15,22,-28),rx=-80,rz=-20,ws=50,wind=1.8),76:dict(g=(17,4,-30),rx=-40,rz=-12,ws=28),84:dict(g=(18.5,-26.5,-32),rx=2,rz=-7,ws=18,wind=.8),92:dict(g=(18.5,-23,-32),rx=-5,ws=10),104:{},120:{}}); return wheelfit(fbob(c))
FPC=dict(ready=(fidle,1),walk=(fwalk,1),run=(frun,1),idle_blow=(fblow,0),idle_twirl=(ftwirl,0))
def movefx(s,W,t,k,who=None):
    """what the wheel leaves behind when she is quick: one thin ribbon and a feather now and then"""
# ---------------------------------------------------------------- the film
def _tl():
    a=chain([idle_blow(),rep(ready(),14),idle_twirl(),rep(ready(),12)],6); b=chain([rep(ready(),16),rep(walk(),76),rep(run_(),76),rep(walk(),30),rep(ready(),26)],7); f=[fpkeys,0]
    def fch(cs,k=6):
        o=cs[0]
        for c in cs[1:]:
            m=k*SR; u=S1(np.arange(m+1)/m); o={q:np.concatenate([o[q][:-m-1],o[q][-m-1:]*(1-u.reshape(-1,*[1]*(o[q].ndim-1)))+c[q][:m+1]*u.reshape(-1,*[1]*(o[q].ndim-1)),c[q][m+1:]]) for q in o}
        return o
    fr=lambda c,n:{q:v[np.arange(n*SR+1)%(len(v)-1)] for q,v in c.items()}
    return dict(a=solve(a),b=solve(b),fa=fpsolve(fch([fblow(),fr(fidle(),14),ftwirl(),fr(fidle(),12)])),fb=fpsolve(fch([fr(fidle(),16),fr(fwalk(),76),fr(frun(),76),fr(fwalk(),30),fr(fidle(),26)],7)))
_F={}
def F_():
    if not _F: _F.update(_tl())
    return _F
SEGS=[dict(v='a',t0=0,t1=300,label='1  Carry',sub='idle: blow on it, spin it'),dict(v='b',t0=8,t1=212,label='1  Carry',sub='walk, run: the faster she is, the faster it spins'),dict(v='slow',t0=46,t1=88,speed=.4,label='Slow: more than she expected'),dict(v='slow2',t0=206,t1=262,speed=.5,label='Slow: it lifts her'),
 dict(v='others',t0=60,t1=200,label='What others see'),dict(v='fpa',t0=20,t1=126,label='What she sees',sub='blowing on it'),dict(v='fpb',t0=6,t1=200,label='What she sees',sub='walk, run')]
CA=[(0,(-28,128,30,33,0,42)),(40,(-52,98,26,26,4,42)),(62,(-66,82,24,26,6,42)),(96,(-40,96,26,27,2,44)),(130,(-22,118,28,32,0,44)),(178,(-16,132,22,37,0,46)),(214,(8,136,14,40,0,48)),(250,(20,138,18,38,0,46)),(300,(-14,130,28,33,0,43))]
CB=[(0,(-24,126,28,33,0,42)),(40,(-40,112,22,32,6,43)),(84,(-46,112,14,33,8,45)),(120,(-34,104,10,35,8,48)),(160,(-58,112,14,34,10,48)),(212,(-26,126,26,33,0,43))]
def wake(s,F,t,t0,t1):
    """running: two ribbons peel off the wing tip and the wheel, and a feather stays in the air"""
    if t<t0 or t>t1: return
    k=C1((t-t0)/6)*C1((t1-t)/6); ts=t-np.linspace(0,7,12)
    for q,w,sd in((np.array([15,56,2.]),2.6,1),(np.array([-3,34,-2.]),2.2,2)):
        X=np.array([pt(at(F,max(0,v))[0],q) for v in ts]); X[:,1]+=.8*np.sin(ts*.9+sd); wind(s,X,[0,1,.0],w*k,seed=sd,keep=90*k+5)
def puffs(s,F,t,ev):
    for tt,q,n,sp in ev:
        if 0<=t-tt<26: p=pt(at(F,tt)[0],q); burst(s,p,t-tt,n,sp,20,seed=int(tt),size=.55); curls(s,p,t-tt,3,sp*1.6,10,seed=int(tt),size=.7)
def draw(seg,t):
    A=F_(); v=seg['v']; s=Scene(); s.time=t; s.cloud=.7
    if v in('a','slow','slow2'):
        F=A['a']; world(s); W=put(s,F,t); puffs(s,F,t,[(59,WHEEL,7,2.6),(208+6,WHEEL,5,2.2)])
        if 42<t%1000<58: 
            m=W['head']; q=m[0]@np.array([0,26.5,-5.])+m[1]; wp=pt(W,WHEEL); k=C1((t-54)/2)*C1((59-t)/2)
            if k>0: wind(s,np.array([q+(wp-q)*u for u in np.linspace(1,0,6)]),[0,1,0],2.*k,seed=3)
        if 214<t<262: u=C1((t-214)/8)*C1((262-t)/8); c=W['base'][1]; swirl(s,c,7,15,2,24,1.3,t*17,3.2*u,18,seed=2,keep=85*u+10); s.ring(c[0],c[2],12+3*math.sin(t*.6),2,('M0','M1'),keep=.6*u)
        c=W['base'][1]; K=cam_keys(CA,t) if v=='a' else cam_keys([(40,(-74,70,24,28,10,40)),(70,(-60,74,24,28,8,40)),(90,(-50,80,24,29,6,42))],t) if v=='slow' else cam_keys([(204,(4,110,8,36,0,46)),(262,(34,112,12,34,0,46))],t); return shoot(s,orbit(c*[1,0,1],K))
    if v=='b':
        F=A['b']; W=at(F,t)[0]; c=W['base'][1]; s.c=np.round(c[[0,2]]); runworld(s,c[2]); put(s,F,t); wake(s,F,t,96,168); return shoot(s,orbit(c*[1,0,1],cam_keys(CB,t)))
    if v=='others':
        F=A['b']; W=at(F,t)[0]; c=W['base'][1]; s.c=np.round(c[[0,2]]); runworld(s,-300); put(s,F,t); wake(s,F,t,96,168); person(s,'friend',(-34,-452),40,t,stand(t)); cam=np.array([-140,30,-345.]); y,p=aim(cam,c+[0,32,-6]); return shoot(s,(cam,y,p,52))
    F=A['fa' if v=='fpa' else 'fb']; z=0
    if v=='fpb': c=at(A['b'],t)[0]['base'][1]; z=c[2]
    s.c=np.array([0,round(z)]); (runworld(s,z) if v=='fpb' else world(s)); R,p=fpdraw(s,F,t)
    if v=='fpa':
        for tt in(58,):
            if 0<=t-tt<26: R0,p0,_=fpat(F,tt); q=fpworld(R0,p0,WHEEL,(0,26,0)); burst(s,q*np.array([1,1,1])+[2,2,-6],t-tt,5,1.5,20,seed=3,size=.35)
    b=0 if v=='fpa' else .9*abs(math.sin(t*2*math.pi/10))*(16<t<196); return look(s,(0,26.5+b,z),0,3)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0](),loop=bool(CL[a[2]][1])); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')])
    else: main(sys.modules['__main__'])
