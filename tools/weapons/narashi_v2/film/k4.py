"""4 Gold Bubble and Bubble Rain. Fully fed it turns gold, and the ring of her staff opens round it in the sky: sun rays, and the plum crescent running round once in the 5 seconds of rain, like the hand of a clock."""
from k3 import *
import k3
SKYR=dict(KR,two=0,ls=8.,yaw=0,twist=0,side=0,lean=-3,hy=0,hp=-16,hr=0,hx=0,ra=(10,164),la=(30,96),phi=0,el=24,roll=0,sl=8.5,bg=1,up=-.4,fr=(3.6,1.4,0),fl=(-3.4,-1.4,0))
def gold_yes(n=32):
    """the bubble turns gold: she drops everything and jumps, fists in the air"""
    a=pin(keys(n,{0:dict(KR,bg=1),2:dict(up=-3.4,lean=13,hp=4,ra=(-8,30),bs=.5),6:dict(two=0,up=7.,air=1,lean=-9,hp=-26,ra=(28,158),la=(28,158),phi=20,el=84,roll=0,sl=2,bs=1.7,fr=(3.4,5.6,0),fl=(-3.4,4.6,0),cr=0),10:dict(up=8,air=1,cr=200),14:dict(up=-3.,air=0,lean=9,hp=-6,fr=(4.2,1.4,0),fl=(-4.,-1.4,0),bs=.9,ra=(26,120),la=(30,120)),18:dict(up=-.6,lean=0,hp=-14,la=(16,140),ra=(26,104),cr=360),21:dict(la=(20,96),up=-1.4,lean=5),24:dict(la=(14,146),up=.4,lean=-3,hp=-14),28:dict(la=(20,70),ra=(4,60),phi=-60,el=62,up=0)}),ready(),ready(),k0=1); a['bg'][:]=1; return a
def rain_call(n=16):
    """tick 0: it rains. Foot of the staff on the ground, then the whole staff goes up like a baton"""
    a=keys(n,{0:dict(KR,bg=1,two=0,ra=(24,96),phi=30,el=80,up=1.2,lean=-5,hp=-10,sl=5,la=(20,60)),2.5:dict(ra=(30,58),el=88,phi=40,up=-3.4,lean=12,hp=8,la=(48,40),sl=3,bs=.5,fr=(4.4,1.,0),fl=(-4.2,-1.4,0)),5:dict(up=-2.6,lean=8,hp=-6,bs=1.5),10:dict(ra=(14,150),la=(24,130),up=1.6,lean=-8,hp=-24,phi=-60,el=60,sl=7,bs=1.2),16:SKYR}); a['bg'][:]=1; return pin(a,None,rain())
def rain(n=40):
    """she conducts it: staff turning overhead, hips and knees dancing the other way, up on the toes at every beat (one beat = 10 ticks)"""
    c=hold(SKYR,n); t=T(n); w=2*np.pi*t/20; b=2*np.pi*t/10; c['phi']=c['phi']+18*t; c['el']+=7*np.cos(b-.4); c['la'][:,1]+=44*np.cos(b-.4); c['la'][:,0]+=22*np.sin(w); c['hx']+=1.6*np.sin(w); c['side']+=6*np.sin(w-.3); c['yaw']+=16*np.sin(w/2); c['twist']+=10*np.sin(w-.9); c['up']+=.9*np.cos(b)-.6; c['lean']+=3*np.cos(b-.7); c['hr']-=9*np.sin(w-.8); c['hp']+=7*np.cos(b-1.); c['hy']+=10*np.sin(w-.5); c['ra'][:,1]+=5*np.cos(b-.6); c['bs']=1.1+.22*np.cos(b-.5); c['cr']=360*t/40
    c['fr'][:,2]=1.5*np.clip(np.sin(w+.3),0,1)**1.5; c['fl'][:,2]=1.5*np.clip(-np.sin(w+.3),0,1)**1.5; return c
def rain_end(n=48):
    """the last burst, tick 0: she crouches into it, then rises, turns the staff once and poses: hand on the hip, two fingers up"""
    a=keys(n,{0:dict(SKYR,bg=1,phi=0),2.5:dict(two=0,up=-4.2,lean=17,hp=-30,ra=(40,84),la=(44,84),phi=60,el=60,roll=0,sl=3,bs=.45,fr=(5.2,2.4,0),fl=(-5.,-1.8,0)),6:dict(up=-3.8,lean=15,ra=(44,88),la=(50,92),bs=1.5),11:dict(up=1.2,lean=-9,hp=-24,ra=(30,120),la=(40,130),el=80,phi=90,fr=(4.0,1.6,0),fl=(-3.8,-1.4,0)),
      16:dict(phi=250,el=40,ra=(20,110),up=-.4,lean=0,hp=-8),21:dict(phi=420,el=84,ra=(38,52),sl=3,la=(30,60),up=-1.4,lean=3,yaw=0),26:dict(phi=430,el=87,ra=(38,56),la=(-6,140),hr=12,hy=6,hp=-4,side=5,hx=1.6,up=0,lean=-2,bs=1.),36:dict(la=(-6,142),hr=13,side=6,hx=1.8),42:dict(la=(14,60),hr=4,side=1,hx=.8,ra=(4,46),phi=330,el=64,two=.5),n:dict(KR,phi=KR['phi']+360,bg=0,bs=1)})
    a['bg']=(T(n)<30)*1.; return pin(a,None,ready(),k1=6)
CL=dict(gold_yes=(gold_yes,0),rain_call=(rain_call,0),rain=(rain,1),rain_end=(rain_end,0))
FR_=dict(g=(24,-8,-35),rx=-14,rz=-8,ry=152,bg=1,bs=1.1)
def bg1(c,f=None): c['bg']=np.ones_like(c['bg']) if f is None else f; return c
def fyes(n=32): return bg1(fppin(fpkeys(n,{0:{},2:dict(g=(24,-26,-32),bs=.5),7:dict(g=(24,-5,-34),rx=-14,bs=1.7,cr=0),14:dict(g=(24,-15,-34),bs=.9),18:dict(cr=360),24:dict(g=(24,-12,-34)),32:{}}),True,True,k0=1))
def frcall(n=16): return bg1(fpkeys(n,{0:dict(g=(24,-10,-33),rx=-4),2.5:dict(g=(24,-27,-32),rx=2,bs=.5),5:dict(g=(24,-26,-32),bs=1.5),12:dict(g=(24,-7,-35),rx=-16),16:FR_}))
def frain(n=40): c=fpkeys(n,{0:FR_}); t=T(n); w=2*np.pi*t/20; c['g'][:,0]+=1.5*np.sin(w); c['g'][:,1]+=1.2*np.cos(w); c['rz']-=8*np.sin(w-.3); c['rx']+=6*np.cos(w-.3); c['bs']=1.1+.22*np.cos(2*w-.5); c['cr']=360*t/40; return bg1(c)
def frend(n=48): c=fpkeys(n,{0:FR_,2:dict(g=(27,-24,-30),rz=-24,bs=.45),7:dict(g=(27,-23,-30),bs=1.5),13:dict(g=(24,-8,-34),rz=-6,ry=152),21:dict(ry=512,g=(24,-14,-34)),28:dict(g=(24,-19,-33),bs=1.),48:dict(ry=512)}); return bg1(fppin(c,False,True,k1=10,base=dict(ry=512.)),(T(n)<30)*1.)
FPC=dict(gold_yes=(fyes,0),rain_call=(frcall,0),rain=(frain,1),rain_end=(frend,0))
# ---------------------------------------------------------------- the sun in the sky
@functools.lru_cache(None)
def ballmix(d,lv,fr):
    """sunset above, gold below: the gold rises in hard steps. lv 0..d"""
    m=Model(f'mix{d}{lv}',256); m.at.seen=_no2(); m.bone('ball',None,(0,0,0)); V=ballvox(d); A=balltex(V,d,'n',fr,76); B_=balltex(V,d,'g',fr,120); e=-d//2+lv
    m.sheets('ball',{v:1 for v in V},(0,0,0),1/d,lambda v,f:(*PALS['g']['hi'],255) if v[1]==e else B_[(v,f)] if v[1]<e else A[(v,f)],two=True); return m.ready()
class _no2(dict):
    def __contains__(s,k): return False
@functools.lru_cache(None)
def sunring():
    """the ring of her staff, 12 rays, plum crescent on its own bone. Lies flat (axis up), radius 1 = the ring's middle"""
    m=Model('sunring',256); B=m.bone; B('ring',None,(0,0,0)); B('rays','ring',(0,0,0)); B('moon','ring',(0,0,0)); u=1/11.; g=lambda k:GOLD[max(0,min(4,k))]; G_={};Y={};M={}
    for x in range(-18,18):
        for z in range(-18,18):
            d=math.hypot(x+.5,z+.5); a=math.degrees(math.atan2(z+.5,x+.5))%30
            if 10.<=d<=12.4:
                for y in(-1,0): G_[(x,y,z)]=g(4) if d>11.6 else g(3) if d>10.8 else g(2)
            wd=abs(math.sin((a-15)*D))*d
            if 12.0<d<16.8 and wd<1.75-(.5 if d>15.4 else 0):
                for y in(-1,0): Y[(x,y,z)]=g(4) if d>15.2 else g(3) if wd<.8 else g(2)
            i=math.hypot(x+.5+2.6,z+.5)
            if d<13.4 and i>10.9 and x>-3:
                for y in(-2,-1,0,1): M[(x,y,z)]=g(3) if min(13.4-d,i-10.9)<.95 else LACQ[3] if (x+z)%5 else LACQ[4]
    m.sheets('ring',G_,(0,0,0),u); m.sheets('rays',Y,(0,0,0),u); m.sheets('moon',M,(0,0,0),u); return m.ready()
def sun(s,p,t,k=1.,moon=0.,spin_=0.,rays=1.,boom_=None,prec=None):
    """round the gold bubble. moon = degrees the crescent has run. boom_ = ticks since the last burst"""
    if k<.03: return
    pr=(t*1.2 if prec is None else prec); R=Ry(pr)@Rx(30)@Ry(-pr); rad=RMAX+7.; m=sunring(); Z=np.zeros(3); L={'ring':(Ry(spin_),Z),'rays':(np.diag([rays,1,rays]),Z),'moon':(Ry(-moon-spin_),Z)}; sc=rad*k; g=m.geo(m.world(L,(R@np.diag([1,.62,1])*sc,np.asarray(p,float))),s.tex,.55)
    if boom_ is not None: 
        n=len(g[0]); c=g[0].mean(1)-np.asarray(p,float); r=np.random.default_rng(4); q=r.uniform(0,1,n)<C1(1.25-boom_/9.); o=c/ (np.linalg.norm(c,axis=1)[:,None]+1e-6)*boom_*4.5*r.uniform(.6,1.2,n)[:,None]-np.array([0,.12*boom_**2,0]); g=((g[0]+o[:,None].astype(F32))[q],g[1][q],g[2][q],g[3][q],2.)
    s.add(g)
# ---------------------------------------------------------------- the rain, with the server's own rules
class Rain:
    """140 drops over 100 ticks, landing evenly in a circle of 14 blocks, flight 11 to 17 ticks, gravity 0.06; a drop within 0.8 blocks of somebody hits; one hit per target per 10 ticks"""
    def __init__(s,p,foes_,friends,seed=0,floor=0.):
        r=np.random.default_rng(seed); s.D=[]; s.hurt=[[] for _ in foes_]; s.heal=[[] for _ in friends]; p=np.asarray(p,float); A=[(np.array([x,0,z],float),0,i) for i,(x,z) in enumerate(foes_)]+[(np.array([x,0,z],float),1,i) for i,(x,z) in enumerate(friends)]; made=0
        for age in range(1,101):
            due=int(min(140,round(140*age/100))); at_=p+[0,math.sin(age/6.)*.96,0]
            while made<due:
                made+=1; a=r.uniform(0,2*np.pi); ds=math.sqrt(r.uniform())*224; land=np.array([at_[0]+math.cos(a)*ds,floor,at_[2]+math.sin(a)*ds]); o=nrm([math.cos(a),.35,math.sin(a)]); q=at_+o*RMAX*.95; n=int(r.integers(11,18)); v=np.array([(land[0]-q[0])/n,(land[1]-q[1]+.96*n*(n-1)/2)/n,(land[2]-q[2])/n]); P_=[q.copy()]; hit_=None
                for i in range(80):
                    for (c,k,j) in A:
                        if abs(q[0]-c[0])<12.8+4.8 and abs(q[2]-c[2])<12.8+4.8 and -12.8-8<q[1]-c[1]<28.8+12.8+8 and hit_ is None:
                            L=(s.hurt if k==0 else s.heal)[j]; tt=age+i
                            if not L or tt-L[-1]>=10: L.append(tt)
                            hit_=(k,j)
                    if hit_: break
                    nx=q+v; v=v-[0,.96,0]
                    if nx[1]<floor: P_.append(np.array([nx[0],floor+.5,nx[2]])); break
                    q=nx; P_.append(q.copy())
                s.D.append((age,np.array(P_),hit_))
        s.hurt=[sorted(h) for h in s.hurt]; s.heal=[sorted(h) for h in s.heal]
    def draw(s,sc,t,near=16.,every=1):
        """t = ticks since the rain began"""
        for i,(a,P_,h) in enumerate(s.D):
            u=t-a; n=len(P_)-1
            if u<0 or u>n+8: continue
            if u<n:
                k=int(u); q=P_[k]*(1-u+k)+P_[k+1]*(u-k); d=P_[k+1]-P_[k]; bub(sc,q,9.*C1(u/2+.45),'g',t*2+i*5,(.86,.86,1.3),R=along(d)@Rx(90),near=near)
            else:
                q=P_[-1]
                if h is None: crumbs(sc,u-n,q,3,2.,7,('G4','G3','G5'),1.7,.2,1.6,1,i); sc.ring(q[0],q[2],2+1.5*(u-n),1.6,('G4','G3'),keep=C1((7-u+n)/5),wob=.4) if u-n<7 else None
                elif h[0]==0: hit(sc,q,u-n,1.15,i)
def gold_floor(s,p,t,k,R=224.):
    """where it rains: one flat picture on the ground, a thin gold circle with 12 marks, turning slowly"""
    if k<=0: return
    K,X,Z=s.area(p[0],p[2],R+22); r=np.hypot(X,Z); a=(np.degrees(np.arctan2(X,-Z))+t*.6)%30; q=np.roll(N3,31,0)[K]<k; s.put(K,(np.abs(r-R)<1.7)&q,'G3'); s.put(K,(np.abs(r-R+5)<.8)&q,'G2'); s.put(K,(r>R)&(r<R+15)&((np.abs(a-15)*D*r)<(R+16-r)*.42)&q,'G4'); s.flat=getattr(s,'flat',0)+1
def beams(s,p,t,k,R=205.):
    """six hard-edged shafts of sunlight from the gold bubble to the ground, sweeping round slowly. One flat see-through sheet each"""
    if k<=0: return
    Q=[];N=[]
    for i in range(6):
        a=(i*60+t*1.6)*D; w=(8.5,5.5)[i%2]*D; f=lambda b,rr,y:np.array([p[0]+math.sin(b)*rr,y,p[2]-math.cos(b)*rr]); r1=R*(.70,.96)[i%2]; Q.append([f(a-w*2.2,RMAX*.9,p[1]),f(a+w*2.2,RMAX*.9,p[1]),f(a-w,r1,.6),f(a+w,r1,.6)]); N.append([0,0,1.])
    Q=np.array(Q,F32); m=len(Q); s.al.append((Q,np.array(N,F32),np.zeros((m,4,2),F32)+[PI['G4']+.5,.5],np.zeros(m,np.int32),1.,.24*k))
def shimmerfall(s,p,t,k,seed=0,R=215.,n=38):
    """thin gold threads between the drops: one flat strip each, cheap filling"""
    A=[];B=[]
    for i in range(n):
        r=rnd(seed,i,int((t+i*1.7)//14)); u=((t+i*1.7)%14)/14; a=r.uniform(0,6.28); d=math.sqrt(r.uniform(.02,1))*R; y=p[1]*1.5*(1-u); q=np.array([p[0]+math.sin(a)*d,y,p[2]-math.cos(a)*d]); 
        if r.uniform()>k or np.linalg.norm(q-s.eye)<40: continue
        A.append(q); B.append(q+[0,13,0])
    if not A: return
    A=np.array(A);B=np.array(B); e=np.cross(B-A,s.eye-(A+B)/2); e=e/np.linalg.norm(e,axis=1)[:,None]*.75; Q=np.stack([B-e,B+e,A-e,A+e],1); nn=len(Q); s.add((Q.astype(F32),np.tile([0,0,1.],(nn,1)).astype(F32),np.zeros((nn,4,2),F32)+[PI['G4']+.5,.5],np.zeros(nn,np.int32),2.))
def fpheal(s,t,seed=0):
    """healed, in one's own view: hearts climb at the edges, the middle stays free"""
    if not 0<=t<24: return
    L=[]; r=rnd(seed,4)
    for i in range(7):
        sd=1 if i%2 else -1; u=C1((t-i*.9)/18); q=np.array([sd*(20+r.uniform(0,12)),-20+38*u,-34-r.uniform(0,8)])
        if 0<u<1: L.append(('heart' if i%3 else 'plus',q,Rz(8*math.sin(t*.4+i)),(.8 if i%3 else .7)*math.sin(math.pi*u)**.5))
    signs(s,L,fp=True)
FULL=34.; POP=FULL+34; END=POP+100; AUTO=120
P0=np.array([0,42.,-66.]); TG4=np.array([6.,0,-330.])
F4=[(-58.,-150.),(44.,-196.),(-10.,-236.),(96.,-132.),(-104.,-206.),(22.,-112.)]; FRN=[(-26.,-172.),(-82.,-92.)]; ME=(0.,0.)
def _path():
    p=P0.copy(); P_=[p.copy()]; fs=[];sh=[]; n=12; t=0; i=0; tap_=[4+5*k for k in range(8)]; nb=[3,4]; 
    k=0
    while n+sum(1 for f in fs)<24+0 and k<8: 
        for j in range(nb[k%2]): fs.append((tap_[k],j))
        k+=1
    T_=[]; pos=P0.copy(); pend_=[(tp_+j,tp_,j) for tp_,j in fs]; ev=[]
    # flight time to the bubble: solved on the way
    path=[pos.copy()]; last=-99; done=[]
    for t in range(0,int(POP)+1):
        for (a,tp_,j) in pend_:
            if (tp_,j) not in done and (t-a)*SPD>=np.linalg.norm(pos-EYE)-RMAX-9.6: done.append((tp_,j)); ev.append(float(t)); pos=pos+[0,1.92,0]; last=t
        d=TG4+[0,16,0]-pos
        if t-last<24: d[1]=0
        pos=pos+nrm(d)*1.92; path.append(pos.copy())
    return np.array(path),ev,tap_[:k],nb
PATH,EV,TAPS,NB=_path(); FULL=EV[-1]; POP=FULL+34; END=POP+100
def bpos(t):
    if t>POP: return PATH[int(POP)]+[0,math.sin((t-POP)/6.)*.96,0]
    x=min(max(t,0),len(PATH)-1.001); i=int(x); return PATH[i]*(1-x+i)+PATH[i+1]*(x-i)
def _best():
    b=None
    for sd in range(400):
        r=Rain(bpos(POP),F4,FRN+[ME],sd); v=[len(h) for h in r.hurt]; w=[len(h) for h in r.heal]; q=min(v)*2+min(w)*3+.3*sum(v)+.4*sum(w)
        if b is None or q>b[0]: b=(q,sd,v,w)
    return b
def _tl4():
    e=TAPS[-1]+5; g=over_aim(gun(),16); L=[(g,0,1),(gold_yes(),FULL+1),(ready(),FULL+33,1),(rain_call(),POP+1),(rain(),POP+17,1),(rain_end(),END),(ready(),END+48,1)]; f=[(fgun(),0,1),(fyes(),FULL+1),(fidle(),FULL+33,1),(frcall(),POP+1),(frain(),POP+17,1),(frend(),END),(fidle(),END+48,1)]
    a=seq(L,END+70,2); a['bg'][int((FULL+1)*SR):int((END+30)*SR)]=1; b=fseq(f,END+70,2); b['bg'][int((FULL+1)*SR):int((END+30)*SR)]=1; wk=rep(walk(),120); w=over(rep(rain(),120),wk); w['bg'][:]=1; import json; sd=json.load(open('../out/rainseed.json')); _F.update(F=solve(a),fp=fpsolve(b),w=solve(w),R=Rain(bpos(POP),F4,FRN+[ME],sd)); return _F
_F={}
def F_():
    if not _F: _tl4()
    return _F
def goldball(s,t,own=False):
    p=bpos(t); f=t-FULL; q=wob(t); r=2*RMAX
    for x in EV:
        u=t-x
        if 0<=u<9: q=q*(1+.09*math.exp(-u/3)*math.sin(u*1.3+.6))
    if t>=END: return
    if f<0: 
        bub(s,p,r,'n',t,q,d=16); n=min(8,(12+sum(1 for x in EV if x<=t)+2)//3)
        for i in range(n): a=t*.13*(1+.15*(i%3))+i*2.4; b=t*.09+i*1.7; bub(s,p+np.array([math.sin(a)*math.cos(b),math.sin(b)*.9,math.cos(a)*math.cos(b)])*RMAX*.52,7.2*(.8+.25*(i%3)),'n',t*2+i*3)
        return
    if f<13:                                                                              # it gulps, holds its breath, and the gold climbs up inside
        k=np.interp(f,[0,2,5,8,11,13],[1,.84,.88,.92,1.22,1.05]); q=np.array([2-k if k<1 else 1/math.sqrt(k),k,2-k if k<1 else 1/math.sqrt(k)]) if f<9 else np.ones(3)*k; lv=int(np.interp(f,[1,9.5],[0,16])); seethru(s,ballmix(16,lv,int(t/4)%4),np.diag(q)*r,p,1.,.6)
        for i in range(8): a=t*.13*(1+.15*(i%3))+i*2.4; b=t*.09+i*1.7; z=1-S1((f-3)/6); bub(s,p+np.array([math.sin(a)*math.cos(b),math.sin(b)*.9,math.cos(a)*math.cos(b)])*RMAX*.52*z,7.2*z,'n',t*2+i*3)
    else: bub(s,p,r*(1.+.05*math.exp(-(f-13)/4)*math.sin(f*1.4)),'g',t*1.5,q,d=16,al=1.25,glow=.75)
    if f>9.5: k=1+.0*f; k=np.interp(f,[9.5,12,14.5,17],[.45,1.24,.95,1.]); ry=np.interp(f,[9.5,13,16,18],[.62,.7,1.12,1.]); w=C1((t-POP)/100) if t>POP else 0.; pu=1+.035*math.sin((t-POP)*2*math.pi/10) if t>POP else 1.; sun(s,p,t,k*pu,360*w+20,t*3.5,ry)
    if 9.5<=f<17: u=f-9.5; band(s,p,RMAX+5+9*u,6*(1-u/7.5),'g',100*C1((7.5-u)/4),16,.2,t*4,tilt=Rx(30)); crumbs(s,u,p,10,6.5,11,'g',2.4,.18,1.,8,2)
    if f>10: sparks(s,p,t*1.3,9 if t<POP else 12,RMAX*1.5,5,2.2)
def finale(s,p,t):
    if not 0<=t<30: return
    if t<2.2: signs(s,[('gstar',p,faceall(s,p)@Rz(12),9.5*(1 if t<1.2 else .7))])
    popball(s,p,2*RMAX*1.1,'g',t,16,9,1.7,18,.16,swell=1.); 
    if t<11: sun(s,p,END,1.+.05*t,380,END*3.5,1.,boom_=t,prec=END*1.2)
    if 1<=t<14: u=(t-1)/13; band(s,p,24+110*(1-(1-u)**2.2),11*(1-u)+2,'g',100*C1((14-t)/6),16,.2,t*5)
    if 2<=t<12: u=(t-2)/10; band(s,p,20+64*(1-(1-u)**2.2),8*(1-u)+2,'n',100*C1((12-t)/5),14,.2,-t*6,tilt=Rx(66)@Rz(24))
    if 3<=t<30:                                                                          # gold confetti: hard squares that rain down slowly
        r=rnd(77,3); n=30; a=r.uniform(0,6.28,n); d=r.uniform(20,150,n); u=t-3; dr=(1-.82**u)/.18*.18; P_=np.stack([p[0]+np.sin(a)*d*dr,p[1]+r.uniform(-10,46,n)*dr-.075*u*u-1.0*u*r.uniform(.2,1,n),p[2]-np.cos(a)*d*dr],1); P_[:,1]=np.maximum(P_[:,1],.6); cubes(s,P_,2.6*C1((30-t)/9)*r.uniform(.7,1.3,n),[('G4','G3','G5','K','A')[i%5] for i in range(n)],spin(n,r,t,14),1.,(1,.18,1))
def cast4(s,t,A,near=40.,me=True,friendnear=True):
    R=A['R']; u0=t-POP; q=bpos(POP)
    for k,(x,z) in enumerate(F4):
        H=[h for h in R.hurt[k] if h<=u0]; ht=C1(1-(u0-H[-1])/6) if H else 0.; dead=None; y=math.degrees(math.atan2(-x,z)); st=(3,2,3,1,2,1)[k]; L=zwalk(t,k*1.7,.5 if u0<0 else .8); h=0; tl=(0,0); rk=sorted(range(6),key=lambda i:math.hypot(F4[i][0]-q[0],F4[i][1]-q[2])).index(k); c=1+rk//4; b=c+2+rk*1.5; g=1.
        if u0>c: ht=max(ht,C1(1-(u0-c)/6)); g=1+.55*C1((u0-c)/(b-c))
        if 0<u0: kk=C1(u0/3)*C1((112-u0)/6); L=dizzy(t,kk*(.45+.55*ht),k) if kk>0 else L; L['head']=Rx(-26*kk)@Ry(18*math.sin(t*.2+k)*kk)
        fall=len(H)>=len(R.hurt[k]) and len(H)>1 and u0-H[-1]>5
        if fall: v=u0-H[-1]-5; tl=(-88*C1(v/5)**1.6,0); L=dizzy(t,.7*C1((14-v)/8),k)
        if fall and u0-H[-1]>20:
            v=u0-H[-1]-20; crumbs(s,v,(x,4,z),8,2.6,12,'w',2.4,.12,1.2,6,k); continue
        if np.linalg.norm(np.array([x,16,z])-s.eye)>near:
            W=person(s,'grump',(x,z),y,t,L,hurt=ht,tilt=tl)
            if u0<b: soap(s,W,st,t,1.,g)
        if u0>=b: chain_pop(s,(x,0,z),u0-b,st,k)
    # a friend runs in, jumps and hits the gold bubble: that starts the rain
    a=np.array([-44.,-70.]); e=np.array(FRN[0]); r0=FULL+6; k=S1((t-r0)/22); po=a+(e-a)*k; L=walkL(t,1.5) if r0<t<r0+22 else stand(t,1.); h=0.; yw=math.degrees(math.atan2(e[0]-a[0],-(e[1]-a[1]))) if t<r0+22 else math.degrees(math.atan2(q[0]-e[0],-(q[2]-e[1])))
    j=t-(POP-7)
    if 0<=j<14: h=24*math.sin(math.pi*C1(j/14)); L=dict(rightArm=Rx(np.interp(j,[0,4,7,9,14],[20,200,190,60,20])),leftArm=Rx(30)@Rz(-30),rightLeg=Rx(24),leftLeg=Rx(-20),head=Rx(-26))
    hl=[R.heal[i] for i in range(3)]
    for i,(pp,yy,kn) in enumerate(((po,yw,'friend'),(np.array(FRN[1]),math.degrees(math.atan2(q[0]-FRN[1][0],-(q[2]-FRN[1][1]))),'friend'))):
        if u0>8: d=C1((u0-8)/8)*C1((132-u0)/8); LL=stand(t,i*2.); hop=abs(math.sin(t*2*math.pi/20+i))*3.2*d; LL['rightArm']=Rx(150*d+16*math.sin(t*.6))@Rz(8+6*math.sin(t*.4)); LL['leftArm']=Rx(150*d-16*math.sin(t*.6+i))@Rz(-8); LL['head']=Rx(-20*d)@Ry(10*math.sin(t*.3+i)); L,h=LL,hop
        elif i: L=stand(t,2.); L['head']=Rx(-16); h=0
        if friendnear and np.linalg.norm(np.array([pp[0],16+h,pp[1]])-s.eye)>near: person(s,kn,pp,yy,t,L,h=h)
        for x in hl[i]: heal(s,(pp[0],h,pp[1]),u0-x,34,i)
    if me:
        for x in hl[2]: heal(s,(0,0,0),u0-x,40,9)
SEGS=[dict(v='hero',t0=2,t1=POP+6,label='4  Gold Bubble',sub='the last bubble she feeds it turns it gold'),dict(v='hero2',t0=POP-9,t1=END+46,label='4  Bubble Rain',sub='5 seconds, 14 blocks around. Red flinch = damage, pink hearts = healing'),dict(v='sg',t0=FULL-2,t1=FULL+24,speed=.4,label='Slow: it opens like the ring of her staff'),dict(v='sh',t0=POP+36,t1=POP+60,speed=.4,label='Slow: friends are healed, enemies are hurt'),dict(v='sf',t0=END-4,t1=END+20,speed=.4,label='Slow: the crescent has come round'),
 dict(v='w',t0=10,t1=60,label='While she walks',sub='upper body only'),dict(v='others',t0=POP+4,t1=POP+76,label='What others see'),dict(v='fp',t0=FULL-10,t1=END+34,label='What she sees')]
def draw(seg,t):
    A=F_(); v=seg['v']; q=bpos(POP); u=t-POP
    if v=='w':
        F=A['w']; c=at(F,t)[0]['base'][1]; s=stage(t,orbit(c*[1,0,1],cam_keys([(10,(-34,112,20,26,0,48)),(60,(-70,112,24,26,0,48))],t)),c[[0,2]],sky=WARM,near=26); runworld(s,c[2]); put(s,F,t); return shoot(s,seg,t)
    if v=='fp':
        d=nrm(bpos(t)-EYE) if t<POP+10 else nrm(bpos(POP)-EYE); lo=nrm([.05,.02,-1.]); g=S1((t-POP-18)/16)*S1((END-14-t)/14); d=nrm(d*(1-g)+lo*g+[0,-.12,0]); yw=math.degrees(math.atan2(d[0],-d[2])); pi_=-math.degrees(math.asin(d[1])); sh=2.4*math.exp(-(t-END)/4)*math.sin((t-END)*2.4) if 0<t-END<16 else 0
        s=stage(t,eyecam(EYE,yw,pi_+sh),(0,-150),sky=WARM,near=4); world(s); gold_floor(s,q,t,min(C1(u/8),C1((104-u)/6))); fpdraw(s,A['fp'],t); goldball(s,t); cast4(s,t,A,30,me=False); A['R'].draw(s,u,30); shimmerfall(s,q,t,C1(u/8)*C1((100-u)/6)); beams(s,q,t,.6*(C1(u/6)*C1((100-u)/3)>.5)); finale(s,bpos(END),t-END)
        for x in A['R'].heal[2]: fpheal(s,u-x,int(x))
        for k_ in TAPS:
            if 0<=t-k_<24: p=bpos(k_+4); a=server_line(EYE,p-EYE); d_=nrm(p-a); shotfx(s,e2w(lanfp(A['fp'],k_+1.4),EYE,yw,pi_),a,d_,t-k_,NB[TAPS.index(k_)%2],k_,np.linalg.norm(p-a)-RMAX+2,fp=True,hits=False)
        return look(s,seg,t)
    K=dict(hero=[(2,(140,112,40,34,34,54)),(FULL-4,(130,130,30,44,24,56)),(FULL+16,(116,146,22,46,20,58)),(POP-6,(118,150,24,46,30,58)),(POP+6,(120,160,26,46,30,60))],hero2=[(POP-9,(118,150,24,46,30,58)),(POP+14,(132,164,34,44,50,64)),(POP+50,(156,176,50,34,70,64)),(END-22,(196,176,46,40,70,62)),(END+8,(214,176,36,50,60,64)),(END+22,(330,130,22,34,-40,50)),(END+46,(352,96,18,26,-44,46))]).get(v)
    if K: cam=orbit((0,0,-44),cam_keys(K,t))
    elif v=='sg': p=bpos(t); cam=orbit((p[0],0,p[2]),cam_keys([(FULL-2,(158,116,40,p[1]-3,0,52)),(FULL+24,(128,128,50,p[1]-3,0,52))],t))
    elif v=='sh': cam=orbit((-14,0,-190),cam_keys([(POP+36,(20,150,26,30,0,54)),(POP+60,(-8,150,30,30,0,54))],t))
    elif v=='sf': cam=orbit((q[0],0,q[2]),cam_keys([(END-4,(150,210,60,q[1]-12,0,56)),(END+20,(170,230,50,q[1]-24,0,58))],t))
    else: c=np.array([196,26,-40.]); y,p=aim(c,(0,34,-150)); cam=(c,y,p,66)
    s=stage(t,cam,(0,-150),sky=WARM,near=30); s.shake=1.8*math.exp(-(t-END)/3.5) if 0<=t-END<14 else 0; world(s); gold_floor(s,q,t,min(C1(u/8),C1((104-u)/6))); put(s,A['F'],t); goldball(s,t); cast4(s,t,A,46)
    for k_ in TAPS:
        if 0<=t-k_<24: p=bpos(k_+4); a=server_line(EYE,p-EYE); d_=nrm(p-a); shotfx(s,lantern(A['F'],k_+1.4),a,d_,t-k_,NB[TAPS.index(k_)%2],k_,np.linalg.norm(p-a)-RMAX+2,hits=False)
    A['R'].draw(s,u,30); shimmerfall(s,q,t,C1(u/8)*C1((100-u)/6)); beams(s,q,t,1.*(C1(u/6)*C1((100-u)/3)>.5)); finale(s,bpos(END),t-END)
    if 0<=t-POP-3.5<11 : puffring(s,(0,0,0),t-POP-3.5,24,9,3.8,11,2)
    return shoot(s,seg,t)
if __name__=='__main__':
    if sys.argv[1]=='seed':
        import json; b=_best(); print(b,'full',FULL,'pop',POP,'bubble',bpos(POP)); json.dump(int(b[1]),open('../out/rainseed.json','w')); V=[];W_=[]
        for sd in range(60): r=Rain(bpos(POP),F4,FRN+[ME],1000+sd); V+=[len(h) for h in r.hurt]; W_+=[len(h) for h in r.heal]
        print('average rain: hits per enemy %.2f, heals per friend %.2f'%(np.mean(V),np.mean(W_)))
    else: main(sys.modules['__main__'])
