"""Skill 5: All Might Chop. The stance is up to 78 ticks (rooted), the swing is the server's own ChopSwing: back 10, hang 4, down 5, impact on 19.
The giant leek is the same size at every tick as in the game (2 -> 6), upright, then straight over his head."""
from film import *; from s1 import AR,aura_ready
BACK,HANG,DOWN,REST,FADE,IMPACT=10,4,5,12,5,19; ST=78
def angle(t):
    if t<=0: return 0.
    if t<BACK: return -42*math.sin(math.pi/2*t/BACK)
    if t<BACK+HANG: return -42.
    if t<IMPACT: f=(t-BACK-HANG)/DOWN; return -42+130*f**3
    return 88-9*math.sin(math.pi*min(1,(t-IMPACT)/6))
UPG=dict(yaw=0,twist=0,side=0,hx=0,hz=0,hy=0,gk=1,tr=1,two=1,rs=0.,ls=0.,wd=5.2,cx=0,cy=33.4,cz=-1.,phi=0,el=90,roll=0,ra=(-50,146),la=(-50,146))
def stance(n=ST):
    """up it goes; it gets heavier with every beat, and he gets stubborner"""
    K={0:{**AR,'gk':0,'cx':6,'cy':14,'cz':-2,'wd':0,'two':0,'tr':0},2.6:dict(yaw=-14,twist=-10,lean=22,up=-2.6,hp=-12,hy=6,ra=(-18,52),la=(-14,54),phi=60,el=10,roll=60,gk=.4,tr=.3,two=.6,cx=1,cy=17,cz=-8,wd=2,fr=(5.0,3.4,0),fl=(-4.4,-3.0,0)),
      6.4:{**UPG,'lean':-9,'up':1.3,'hp':34,'cy':35.,'cz':-1.,'fr':(5.4,2.6,0),'fl':(-5.0,-2.2,0)},9:{**UPG,'lean':2,'up':-1.2,'hp':12},13:{**UPG,'lean':-2,'up':-.4,'hp':6},
      40:dict(lean=1,up=-1.3,hp=2,fr=(6.2,2.8,0),fl=(-5.8,-2.4,0)),62:dict(lean=5,up=-2.3,hp=-4,cy=33.),78:{**UPG,'lean':6,'up':-2.6,'hp':-2,'cy':32.8,'fr':(6.6,3.2,0),'fl':(-6.2,-2.8,0)}}
    c=keys(n,K); t=T(n); k=np.interp(t,[8,78],[0,1]); b=np.exp(-np.mod(t,BEAT)/2.2)*(t>9); c['up']-=(.3+.7*k)*b; c['lean']+=1.5*k*b; sw=np.sin(2*np.pi*t/19.5); c['hx']+=1.1*k*sw; c['side']-=2.4*k*sw; c['el']+=2.4*k*np.sin(2*np.pi*t/19.5-.9); c['phi'][:]=0; tr=k**1.3; c['lean']+=tr*.7*np.sin(t*3.3); c['side']+=tr*.8*np.sin(t*2.7+1); c['cx']+=tr*.22*np.sin(t*3.7); c['hp']+=tr*1.4*np.sin(t*3.1+.4); return pin(c,aura_ready())
def hurt(c,t0,kind):
    """added on top of whatever the stance is doing: 1 = a jolt, 2 = nearly to his knee, 3 = he only turns his head"""
    t=np.arange(len(c['yaw']))/SR-t0; e=lambda a,b,d:np.where(t<0,0,np.interp(t,[0,a,b,d],[0,1,.35,0]))
    if kind==1: k=e(1.2,5,10); w=np.where(t>0,np.exp(-t/4)*np.sin(t*1.1),0); c['lean']-=15*k; c['up']-=1.4*k; c['hp']+=20*k; c['hz']+=1.8*k; c['twist']-=9*k; c['el']+=7*w; c['fl'][:,1]+=2.4*k; c['side']-=4*k
    if kind==2: k=np.where(t<0,0,np.interp(t,[0,1.6,5,9,14],[0,1,1.08,.45,0])); w=np.where(t>0,np.exp(-t/5)*np.sin(t*.9),0); c['lean']+=22*k; c['up']-=4.4*k; c['hp']-=26*k; c['side']+=9*k; c['hx']-=1.6*k; c['fr'][:,1]-=4.6*k; c['fl'][:,1]+=5.2*k; c['el']-=6*w; c['cy']-=1.4*k; c['cx']+=.6*w
    if kind==3: k=np.where(t<0,0,np.interp(t,[0,3.5,11,16],[0,1,1,0])); j=np.where(t>=0,np.exp(-t/.9),0); c['hy']+=70*k; c['hp']+=-8*k; c['up']+=1.5*k-.6*j; c['lean']-=7*k; c['side']+=1.2*j; c['hr']+=5*k
    return c
EL=lambda t:90-angle(t)
def swing(n=58):
    """rear back, hang, throw everything after it, get shaken by the bounce, lean on it, laugh it off"""
    K={0:{**UPG,'lean':6,'up':-2.6,'hp':-2,'cy':32.8,'fr':(6.6,3.2,0),'fl':(-6.2,-2.8,0)},4:dict(lean=-10,up=-1.6,hp=20,cy=33.4,cz=0,hz=1.2),10:dict(lean=-27,up=.2,hp=26,cy=33.6,cz=1.,hz=2.6,fr=(5.4,-6.2,0),fl=(-4.8,5.2,0)),14:dict(lean=-30,up=.6,hp=22,cy=33.8,cz=1.2,hz=2.8,fr=(5.4,-7.4,1.6),fl=(-4.8,5.8,0)),
      16.4:dict(lean=-6,up=2.4,hp=4,cy=33.4,cz=-3,hz=.4,fr=(5.0,-5.0,2.2),fl=(-4.6,5.6,.6)),18:dict(lean=34,up=1.2,hp=-6,cy=28,cz=-9.4,hz=-1.6,fr=(5.0,-4.8,.8),fl=(-4.6,7.6,0)),19:dict(lean=60,up=-2.2,hp=-14,cy=18.8,cz=-11,hz=-3,fr=(5.2,-5.4,0),fl=(-4.8,8.4,0),phi=0),
      20.4:dict(lean=52,up=.8,hp=8,cy=19.6,cz=-11,fr=(5.2,-5.0,1.2),fl=(-4.8,8.0,1.4)),22:dict(lean=60,up=-1.8,hp=-4,cy=18.6,cz=-11,fr=(5.2,-5.4,0),fl=(-4.8,8.4,0)),25:dict(lean=57,up=-1.6,hp=-10),31:dict(lean=50,up=-1.2,hp=-4,hz=-2.6,cy=18.8,cz=-11,gk=1,tr=1,two=1,rs=0,ls=0,wd=5.2,phi=0,roll=0,fr=(5.2,-5.0,0),fl=(-4.8,7.6,0)),
      36:dict(lean=22,up=-.4,hp=4,gk=.5,tr=.6,two=.2,cy=17,cz=-8,phi=10,roll=20,ra=(0,70),la=(20,50),hz=-1),40:dict(lean=-6,up=.6,hp=16,gk=0,tr=0,two=0,ra=(20,76),la=(-28,128),phi=40,roll=40,hr=-6,hz=0,fr=(4.6,3.0,0),fl=(-3.0,-3.0,0),yaw=-14,twist=6),46:dict(lean=-3,hp=6,la=(-34,132),ra=(26,40),phi=110,roll=80,hr=6,hy=10,yaw=-24,up=0),51:dict(lean=2,la=(20,60),hp=0,hy=20),58:AR}
    c=keys(n,K); t=T(n); a=np.array([EL(q) for q in t]); e=PchipInterpolator([31,36,41,47,53,58],[2,30,52,14,-2,AR['el']])(np.clip(t,31,58)); c['el']=np.where(t<=31,a,e); z=np.where((t>19)&(t<27),np.exp(-(t-19)/2.6),0); c['cx']+=1.1*z*np.sin(t*4.2); c['side']+=3.4*z*np.sin(t*4.2+1); c['hr']+=6*z*np.sin(t*4.6); br=np.interp(t,[24,26,30,33],[0,1,1,0]); c['lean']+=br*4*np.sin((t-24)*1.05); c['up']+=br*.6*np.sin((t-24)*1.05); return pin(c,last(stance()),aura_ready())
def giant(t):
    """scale of the leek model so its length is what the server draws: size 2 -> 6"""
    z=2+4*min(1,max(0,t)/ST); 
    if t<8: z=.9/.45*0+np.interp(t,[0,2.4,3,6.4,9],[2.219*LS,2.219*LS*HS,2.219*LS*1.62,2.55,2.4])*1. if t<9 else z
    if t>ST+IMPACT+REST: z=2.219*LS+(6-2.219*LS)*(1-C1((t-ST-IMPACT-REST)/FADE))
    return z*16*1.24/44.
DRAWN=LS
def q_all(): return quaver('orb:13,31,78,.62',seed=3)
CL=dict(chop_stance=(stance,'aura',q_all,0),chop_hurt_1=(lambda:cut_(hurt(stance(),20,1),20,31),'aura',q_all,0),chop_hurt_2=(lambda:cut_(hurt(stance(),20,2),20,35),'aura',q_all,0),chop_hurt_3=(lambda:cut_(hurt(stance(),20,3),20,37),'aura',q_all,0),chop_swing=(swing,'aura',q_all,0))
def cut_(c,a,b): return {k:v[int(a*SR):int(b*SR)+1] for k,v in c.items()}
FPC={}
HITS=[(23,0),(41,1),(59,2)]; R0T=ST; IMP=ST+IMPACT; TOT=ST+58
G_={}
def gk_lift(c):
    """the big leek is thick: lift the grip so it lies on the ground, not in it"""
    return c
def qtrack():
    """he rides the tip, enjoys the view, understands too late, is catapulted, lands on ducky's head and sees notes"""
    return quaver('orb:13,31,78,.62',moves=[(1,'gt:0',7,4)],face=((0,0),(8,0),(20,60),(34,-60),(48,0),(ST+8,0),(ST+12,180),(ST+16,180),(IMP,0),(IMP+16,900),(IMP+22,1080)),K=dict(beak=[(0,0),(ST+10,0),(ST+11,1),(IMP+18,1),(IMP+20,0)],wing=[(0,0),(ST+9,0),(ST+11,70),(IMP,70),(IMP+20,0)],br=[(0,0),(IMP+20,0),(IMP+24,16),(IMP+28,-16),(IMP+32,14),(IMP+36,-10),(IMP+40,0)],size=[(0,1),(ST+13,1),(IMP-.5,.8),(IMP+1,1.2),(IMP+4,1)]))
import pose as _p
_old=_p.anchor
def anchor2(F,name):
    if name.startswith('gt:'):
        R,p=F['W']['leek']; n=len(R); t=np.arange(n)/SR; z=np.array([giant(q) for q in t]); P=p+R[...,1]*(45.*z)[:,None]+np.array([0,.5,0])
        i=int(IMP*SR); u=C1((t-IMP)/20); A=P[min(i,n-1)]; H=_old(F,'head:0'); fl=A*(1-u)[:,None]+H*u[:,None]+np.stack([0*t,96*4*u*(1-u)*.9,0*t-60*np.sin(np.pi*u)],1); return np.where((t>=IMP)[:,None],fl,P)
    return _old(F,name)
_p.anchor=anchor2
def G():
    if not G_:
        a=stance(); [hurt(a,t,i+1) for t,i in HITS]; c=cat([a,swing(),rep(aura_ready(),30)]); G_['F']=solve(c,form='aura',Q=qtrack())
        for q in('leaf','halo'): pass
    return G_
def big(s,F,t,glow=.62,flash=None):
    W,lv,q=at(F,t); z=giant(t) if t<TOT-22 else LS; m=get('aura'); R,p=W['leek']; g=m.geo(m.world(leek_local({k:v*(.8 if z>1.3 else 1) for k,v in lv.items() if k in m.bones},t*7),(R,np.zeros(3))),s.tex,glow,skip=('roots',) if z>1.3 else ()); Q=(g[0]/F32(LS)+R[:,1].astype(F32)*OFF(z))*z+p; a=angle(t-ST) if t>=ST else 0
    if t>IMP-1.5: Q[...,1]=np.maximum(Q[...,1]+4.5*C1((t-IMP+1.5)/1.5)*(z>1.2),.3)
    U=g[2]; T_=g[3]; gl=g[4]
    if flash: U=np.zeros_like(U)+[PI[flash]+.5,.5]; T_=np.zeros_like(T_); gl=1.
    G_n=(Q.astype(F32),g[1],U,T_,gl); s.add(G_n); s.shadow(Q); hq=float(np.interp(t,[0,2.4,3.6,TOT-21,TOT-14],[1,1,0,0,1])); holo(s,F,t,[G_n],hq*(flick(t,1) if TOT-21<t<TOT-14 else 1.)); return z      # the leek fills its hologram, then outgrows it
OFF=lambda z:6.6*C1((z-1.05)/.5)                                      # the big one stands on his palms, bulb end down (as the server draws it)
def leekpt(F,t,y,x=0.):
    W=at(F,t)[0]; R,p=W['leek']; z=giant(t); return p+R@np.array([x,y+OFF(z),0])*z
GR_=[(0,(86,-104),(17,-20),0.),(1,(-120,56),(-21,9),1.),(2,(26,124),(5,25),2.)]
def foes(s,t,F):
    """three grumps take turns; after the slam nobody is standing"""
    for i,(x0,z0),(x1,z1),ph in GR_:
        th=HITS[i][0]; a=np.array([x0,z0],float); b=np.array([x1,z1],float); d=(b-a)/np.linalg.norm(b-a); yaw=math.degrees(math.atan2(d[0],-d[1])); h=lean=sd=sq=0.; fl=False
        if t<th-14: q=(t+ph*3)%9.75; h=5*max(0,math.sin(q/6*math.pi)) if q<6 else 0; p=a+d*min(30,t*.7); sq=.18*(1 if q>8.4 else 0)
        elif t<th: u=(t-th+14)/14; h=8*abs(math.sin(u*math.pi*2)) if u<.7 else 15*math.sin(C1((u-.7)/.3)*math.pi*.55); p0=a+d*min(30,(th-14)*.7); p=p0+(b-p0)*S1(u); lean=16*C1((u-.7)/.3)
        else: u=t-th; p=b-d*(26*(1-math.exp(-u/3.)))+0; h=9*max(0,math.sin(min(1,u/6)*math.pi)); lean=-24*math.exp(-u/4); h+=1.6*max(0,math.sin((t+i*4)*.5))*(u>8)
        if t>=IMP:
            c=np.array([0,-48.]); q=t-IMP-np.linalg.norm(p-c)/40; o=(p-c)/np.linalg.norm(p-c)
            if q>0: f=1-math.exp(-q/6); p=p+o*96*f; h=max(0,46*math.sin(min(1,q/15)*math.pi)); lean=-q*34 if q<15 else -510+(-30)*0; sd=q*9 if q<15 else 135; lean=lean if q<15 else -180; h=h if q<15 else 13
        grump(s,tuple(p),yaw,h,lean,sd,sq)
def world_(s,F,t,own=False):
    W=at(F,t)[0]; b=W['base'][1]; k=C1(t/ST); dmg=sum(C1((t-h)/1.5) for h,_ in HITS)/3; tip=leekpt(F,t,30); mid=leekpt(F,t,14); q=t-IMP
    s.sky=mix_sky(float(np.interp(t,[0,10,ST,IMP-1,IMP,IMP+3,IMP+26,TOT+20],[.16,.24,.78,.84,.05,.30,.34,.18]))); s.cloud=.75 if t<IMP else .75*(1-C1(q/3))+.55*C1((t-IMP-40)/30)
    if t<ST+30:
        aura(s,W['base'],t,1+.5*k,8)
    else: aura(s,W['base'],t,1+.5*(1-C1((t-ST-30)/10)),8)
    if t<IMP:                                                        # the stage: a stave on the ground, one ring brighter with every hit
        o=C1((t-4)/10); circle(s,b,t*2,(26+22*k)*o,1,1,1.,.4+.6*k); n=24; H=np.array([(1+(3+6*dmg)*k*(.5+.5*math.sin(t*.9+i*2.2)*math.sin(t*.37+i)))*o for i in range(n)]); H=H*(1 if t<ST+BACK else .15); eqbars(s,b,58+14*k,n,H,yaw=t*.6)
        if 2.4<=t<13: chunks(s,t-2.4,leekpt(F,min(t,5.),16),30,3.4,9,('w','h','t','p','h'),1.4,.05,.9,seed=41,floor=False); s.ring(b[0],b[2],5+(t-2.4)*4.2,2.2,('w','h','t'),keep=1-C1((t-5)/5),seed=6)      # the small leek becomes the giant one
        z=giant(t); hgt=33+36*z; U=np.linspace(0,1,46); m=C1((t-7)/20)*(1-C1((t-ST-2)/7))
        if m>.05: a=U*8.5-t*.16; rr=(9+9*z)*(1-.35*U); R,p=W['leek']; P=p+(np.stack([np.cos(a)*rr,(U*37+6)*z,np.sin(a)*rr],1))@R.T; j=max(3,int(46*m)); stave(s,P[:j],np.repeat([R[:,1]],j,0),3.+1.6*z,100,(0,m)); notes_(s,[(('8t','8w','2t','8p')[i%4],P[int((i*9+t*.7)%max(1,j-1))],t*8+i*50,.36*z) for i in range(5)])
        rising(s,b,t,rate=.8+1.6*k,r=20+20*k,h=40+50*k,life=26,cols=('t','h','grass','p' if dmg>.3 else 'd','t','dirt'),seed=2)
        for i in range(1+int(2*k+2*dmg)):
            r=rnd(int(t/1.7),i,4)
            if r.random()<.7: y=r.uniform(2,34); bolt(s,leekpt(F,t,y,r.uniform(-3,3)),leekpt(F,t,min(38,y+r.uniform(6,14)),r.uniform(-9,9)),int(t/1.7)*5+i,.5+.35*z,pink=dmg>.2)
        for j,(h,_) in enumerate(HITS):                               # what he takes goes up his arms into the leek as pink notes, and stays there
            u=t-h
            if u<0: continue
            if u<6: chunks(s,u,b+[[6,18,-6],[-7,19,3],[2,20,6]][j],16,3.4,7,('w','p','p','h','q'),1.5,.12,.7,seed=j,floor=False); s.ring(0,0,10+u*6,2.2,('w','p','q'),keep=1-C1((u-2)/4),seed=j)
            for i in range(4):
                a=i*1.57+j*.5+t*.13; y=min(32,(u-1-i*.4)*4.6); 
                if u>1+i*.4: R,p=W['leek']; notes_(s,[(('8p','4p')[i%2],p+R@(np.array([math.cos(a)*(5+j*1.5),6+(y-3*j if y>10 else y),math.sin(a)*(5+j*1.5)])*z),t*10,.30*z)])
        s.light(tip,tuple(np.array([60,170,160])*(.5+.6*k)),90+110*k); s.light(b+[0,20,-6],(26+30*dmg,90,86),70)
        if ST+10<=t<ST+14: dots(s,tip,(t-ST-10)/4,46,4,70,2,('w','h','p','t'))
        if t>ST+14: trail(s,F,t,min(3.8,t-ST-14),26*giant(t),45*giant(t),seed=1,pink=True,raw=True)
        for i in range(8):                                           # loose turf slides from under his feet
            r=rnd(i,77); a=r.uniform(0,6.28); u=C1((t-10-i*6)/14); s.put(*(lambda K,X,Z:(K,(np.abs(X)<1.6)&(np.abs(Z)<1.6)))(*s.area(b[0]+math.cos(a)*9,b[2]+math.sin(a)*9,3)),'dirt2') if u>.5 else None
        return
    c=np.array([0,0,-48.]); e=np.exp(-q/5.)
    # ground: a split along the leek, a crater, whole blocks jumping in a rolling ring out to nine blocks
    k_,X,Z=s.area(0,-70,260); f=C1((q-26)/26); dd=np.abs(X-3*np.sin(Z*.09)-2*np.sin(Z*.31)); L=150*C1(q/2.); s.put(k_,(dd<4.6*(1-C1((-Z-40)/110))+.4)&(Z+70>-8*0)&(Z+(-70)<0)&(Z-70>-L-0)&(N3[k_]>f),'dirt2'); s.put(k_,(dd<2.*(1-C1((-Z-40)/110)))&(Z-70<0)&(Z-70>-L)&(N3[k_]>f),'w' if q<3 else 'h' if q<9 else 't' if q<18 else 'd')
    kk,X,Z=s.area(0,-48,200); th=np.arctan2(Z,X); rr=np.hypot(X,Z); cr=np.abs((th/(2*np.pi)*13+.10*np.sin(rr*.11)+.05*np.sin(rr*.37+1))%1-.5)<(1.5*(1-rr/170))/np.maximum(rr,4)*2.; s.put(kk,cr&(rr<170*C1(q/3))&(N2[kk]>f),'t' if q<8 else 'dirt2')
    rw=24+(9*16-24)*C1(q/9)
    if q<16: blockwave(s,c,lambda x,z,d:np.maximum(0,13*(1-C1((q-4)/12))*C1(q/3)*np.exp(-((d-rw)/15)**2)+15*np.exp(-q/3.4)*np.exp(-((np.abs(x)-32)/13)**2)*((z<-6)&(z>-150))*(np.abs(x)>15)),190)
    for i,(w0,sp) in enumerate(((9,1.),(6,.7),(4,.46))): s.ring(0,-48,20+(q/9)**.8*150*sp,w0,keep=1-C1((q-6)/7),wob=4,seed=i+2)
    if q<9: circle(s,c,t*3,30+q*17,1,-1,1-C1((q-3)/6))
    
    for sd in(1,-1):
        for j,zz in enumerate((-20,-58,-96)): dirt(s,q-j*.35,(sd*20,2,zz),26,8.+j*.6,22,2.8,seed=j*2+sd+5,spread=13,up=2.7)
    chunks(s,q,c+[0,4,-30],80,15,18,('w','h','t','t','p','d'),2.5,.18,.55,seed=3,spread=46); 
    for i in range(12):
        if q<7: a=i*math.pi/6; x=np.array([math.cos(a),0,math.sin(a)]); d0=44+q*11; bolt(s,c+x*d0+[0,5,0],c+x*(d0+62-q*5)+[0,3+6*math.sin(i),0],int(q/1.2)*12+i,2.3-q*.26)
    n=34; H=np.array([9*math.exp(-q/3.6)*(.55+.45*math.sin(i*2.3)) for i in range(n)]); (eqbars(s,c,84+q*13,n,H,w=6.5) if q<10 else None)
    notes_(s,[(('8t','8p','2t','8w','4t')[i%5],c+[math.cos(i*2.4)*(46+q*rnd(i,1).uniform(5,10)),8+q*rnd(i,2).uniform(4,8)-.2*q*q,math.sin(i*2.4)*(20+q*rnd(i,1).uniform(4,9))],q*18+i*40,1.05*C1((22-q)/8)) for i in range(39)] if q<22 else [])
    for i in range(5):                                               # five straight lines fly on from the leaves
        if q<8: x=(i-2)*11; z0=-150-q*46; seg(s,[(x,4+abs(i-2),z0)],[(x,4+abs(i-2),z0-90*(1-q/9))],2.4*(1-q/9),'w' if i%2==0 else 'h')
    s.light(c+[0,16,0],tuple(np.array([90,215,205])*(.12+.9*np.exp(-q/2.6))),190); s.light(mid+[0,10,0],tuple(np.array([40,130,122])*(1 if q<14 else .5)),90)
    if q>=20:                                                        # Quaver sees notes
        h=W['head'][0]@np.array([0,43.,0])+W['head'][1]; m=C1((q-20)/2)*C1((44-q)/6); notes_(s,[(('8w','8p','8t')[i],h+[math.cos(t*.35+i*2.09)*7,1.2*math.sin(t*.5+i),math.sin(t*.35+i*2.09)*7],t*12,.24*m) for i in range(3)])
    if 27<q<37: 
        if q>12: dots(s,at(F,t)[0]['leek'][1],(q-27)/9,40,2,60,9)
SEGS=[dict(v='hero',t0=-8,t1=TOT+24,label='All Might Chop',sub='3.9 seconds of taking it, then giving it back'),dict(v='slow',t0=ST-1,t1=IMP+9,speed=.3,label='Slower: the slam',sub='impact on tick 19 after he lets go'),dict(v='hits',t0=18,t1=ST-2,speed=.7,label='Closer: each hit feeds the leek'),dict(v='others',t0=52,t1=IMP+30,label='What others see'),dict(v='mine',t0=-14,t1=IMP+34,label='What ducky sees',sub='his camera pulls back, as you decided')]
def draw(seg,t):
    g=G(); F=g['F']; s=Scene(c=(0,-40)); s.time=t; v=seg['v']; u=max(t,0.); world(s); flock(s,t,beat=t<ST+6,scare=(IMP,(0,-48),1.5),mobs=((-120,-250,'sheep',150),(140,-120,'sheep',230),(-110,90,'sheep',40)))
    s.shake=float(np.interp(t,[10,ST,ST+BACK,ST+BACK+.5,IMP-.2],[0,.5,.6,.0,.3])) if t<IMP else 5.5*math.exp(-(t-IMP)/3.4)
    for h,_ in HITS:
        if 0<=t-h<6: s.shake+=1.3*math.exp(-(t-h)/1.5)
    foes(s,u,F)
    if v=='mine' and (t<0 or t>=IMP+15):
        FF=fpg(); k=(t+14)%60 if t<0 else 0; aura(s,(np.eye(3),np.zeros(3)),t); (world_(s,F,t) if t>0 else None); s.g=[tuple(x[kk] if i<4 else x for i,x in enumerate(gg)) for gg in s.g for kk in [np.linalg.norm(gg[0].mean(1)-[0,25.9,0],axis=1)>(17 if len(gg)<6 else 0)]]
        if t<0: s.sky=mix_sky(.16)
        fpput(s,FF,t+14 if t<0 else np.clip(t-IMP-15,0,18)+40,crack=1); return cross(s.draw((0,25.9,0),0,2.,70))
    put(s,F,u,leek=False); big(s,F,u,flash='w' if IMP<=t<IMP+.7 else None); world_(s,F,u)
    if t<0: s.sky=mix_sky(.16)
    if v=='mine':                                                    # client mod: 2x at once, out to 3.5x over the stance, behind him
        d=64*float(np.interp(t,[0,ST],[2.,3.5])); pit=10*D; look=np.array([0,25.9,0]); cam=look+[0,math.sin(pit)*d,math.cos(pit)*d]; return s.draw(cam,0,10.,70)
    if v=='others': cam=(np.interp(t,[52,IMP,IMP+30],[-190,-206,-196]),30,np.interp(t,[52,IMP+30],[40,-10])); y,p=aim(cam,(0,np.interp(t,[52,ST,IMP-4,IMP],[44,60,60,34]),-34)); return s.draw(cam,y,p,56)
    if v=='hits': K=cam_keys([(18,(-22,84,18,28,0,46)),(40,(-46,88,16,28,0,46)),(60,(-14,78,16,27,0,46)),(ST,(-8,86,14,30,0,48))],t); return s.draw(*orbit((0,0,0),K))
    if v=='slow': K=cam_keys([(ST-1,(-66,170,20,50,-4,58)),(ST+BACK,(-74,176,14,56,6,60)),(ST+14,(-76,176,14,56,10,60)),(IMP,(-80,178,50,18,50,58)),(IMP+9,(-82,186,58,10,52,56))],t); return s.draw(*orbit((0,0,0),K))
    K=cam_keys([(-8,(-24,92,22,20,0,42)),(5,(-20,104,12,28,0,48)),(20,(-30,122,10,38,0,54)),(42,(-10,138,9,46,0,58)),(62,(14,150,8,54,0,62)),(ST,(-20,176,9,60,0,64)),(ST+12,(-52,190,12,62,4,64)),(IMP-3,(-60,192,16,56,16,64)),(IMP,(-64,186,58,20,48,60)),(IMP+8,(-68,206,66,10,50,58)),(IMP+26,(-52,150,34,20,16,52)),(IMP+42,(-34,96,20,24,0,44)),(TOT+24,(-26,90,22,21,0,42))],t); return s.draw(*orbit((0,0,0),K))
def fpg():
    if 'fp' not in G_: G_['fp']=fpsolve(fpkeys(60,{0:FPA,38:FPA,40:dict(g=(14,-20,-18),el=20),50:FPA,60:FPA},FPA),'aura',quaver('pt:-17,-7,-30',face=((0,20),)))
    return G_['fp']
def events(sg):
    E=[(0,'whoosh',.8,.7),(4,'ring',.5,.9)]
    for i in range(1,8): E+=[(i*BEAT,'kick',1.-.04*i,.5+.06*i),(i*BEAT,'bell',2**([0,2,5,7,9,12,14][i-1]/12)*.5,.5)]
    for h,i in HITS: E+=[(h,'thud',1.8,.8),(h+.3,'pling',[.75,1.,1.5][i],.8)]
    return E+[(38,'riser',.8,.9),(ST,'whoosh',.45,1.2),(ST+3,'whoosh',.5,1.),(ST+11.5,'quack',1.7,1.),(ST+14,'whoosh',.9,1.3),(IMP,'boom',.8,1.3),(IMP,'boom',1.2,.9),(IMP,'crack',.8,1.),(IMP+1,'ring',.5,.8),(IMP+1,'ring',.75,.7),(IMP+4,'crack',.5,.5),(IMP+20,'quack',.7,.8),(IMP+24,'quack',.62,.7),(IMP+13,'ring',1.,.4)]
if __name__=='__main__': import s5; main(s5)
