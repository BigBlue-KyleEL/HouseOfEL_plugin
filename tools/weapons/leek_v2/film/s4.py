"""Skill 4: Sonic Speed. One clip per hop, 12 ticks from landing to landing, in three sizes that follow the speed stack.
Landings 1-2: nothing yet; from the 3rd +13% each, cap +117% at the 11th (that landing breaks the sound barrier)."""
from film import *; from s1 import AR,aura_ready,aura_run,fp_run
from s3 import targets
Hh=[0,.42,.753,1.001,1.166,1.249,1.252,1.177,1.024,.797,.495,.121,0]                 # a vanilla jump, blocks above the ground each tick
HOP=12
def L0(s): return dict(yaw=0,twist=8*s,lean=24,side=0,hx=0,hz=0,up=-1.8,air=0,hy=0,hp=4,hr=0,fr=(2.2,6.6 if s<0 else -6.4,0),fl=(-2.2,-6.4 if s<0 else 6.6,0),ra=(112,40),la=(140,40),phi=128,el=2,roll=96)
def hop(k,s=1):
    """k = 1..3 how wild, s = which foot. Lands and leaves on the same crouch so any hop can follow any other"""
    F=lambda a,b:dict(fr=(2.2,a,0),fl=(-2.2,b,0)) if s>0 else dict(fr=(2.2,b,0),fl=(-2.2,a,0))
    A=L0(s); B=L0(-s); K={0:A,12:B}
    if k==1:                                                           # a happy bound: arms swing up, knee high
        K[2]=dict(lean=12,up=0,air=1,ra=(52,60),la=(30,70),phi=116,el=18,hp=6,**F(6,-7)); K[5.5]=dict(lean=2,ra=(48,96),la=(44,100),phi=96,el=30,side=4*s,hp=10,twist=-6*s,**F(8.4,-6)); K[8.5]=dict(lean=8,ra=(84,70),la=(70,74),phi=112,el=10,hp=0,**F(4,-8)); K[10.8]=dict(lean=18,air=1,up=0,hp=-4,**F(-3,7))
    if k==2:                                                           # a long leap, turned side-on, leek drawing the line behind him
        K[1.8]=dict(lean=30,up=0,air=1,ra=(110,64),la=(20,80),phi=124,el=4,hp=6,twist=-14*s,**F(8,-8.8)); K[5]=dict(lean=16,side=10*s,twist=-34*s,ra=(96,86),la=(30,112),phi=100,el=10,hp=8,roll=80,**F(9.2,-9.2)); K[8.4]=dict(lean=24,side=4*s,twist=-10*s,ra=(110,66),la=(60,96),phi=122,el=6,hp=4,**F(8.4,-8.4)); K[10.8]=dict(lean=30,air=1,up=0,hp=-2,**F(-2,8))
    if k==3:                                                           # flat out: a flying arrow, legs together behind him
        K[1.6]=dict(lean=48,up=0,air=1,ra=(168,58),la=(168,58),phi=176,el=2,hp=10,twist=0,**F(6,9)); K[4.5]=dict(lean=74,up=3,ra=(176,40),la=(176,40),phi=180,el=6,hp=14,side=0,fr=(1.9,8.6,0),fl=(-1.9,8.0,0)); K[8]=dict(lean=66,up=2,ra=(172,50),la=(172,52),phi=178,el=6,hp=12,fr=(1.9,8.8,0),fl=(-1.9,8.2,0)); K[10.6]=dict(lean=36,up=0,air=1,hp=2,**F(-4,7))
    c=keys(HOP,K); t=T(HOP); u=np.sin(np.pi*t/12); c['roll']+=8*s*np.sin(2*np.pi*t/12); c['hr']+=3*s*u; return c
def flip(s=1):
    """at the cap, every now and then: a front flip with the leek as the wheel's rim"""
    A=L0(s); B=L0(-s); K={0:{**A,'pit':0},1.6:dict(lean=46,pit=6,up=0,air=1,ra=(50,120),la=(40,120),phi=20,el=50,hp=0,fr=(2.2,-2,0),fl=(-2.2,2,0)),3.4:dict(lean=56,pit=84,up=5,ra=(10,120),la=(10,120),phi=4,el=20,hp=-20,fr=(2.2,-8.5,0),fl=(-2.2,-7.8,0)),6:dict(lean=58,pit=196,up=8,ra=(8,116),la=(8,116),fr=(2.2,-9,0),fl=(-2.2,-8.6,0),phi=0,el=14),8.6:dict(lean=26,pit=318,up=5,ra=(20,120),la=(20,116),fr=(2.2,-3,0),fl=(-2.2,-6,0),phi=30,el=40,hp=0),10.6:dict(lean=20,pit=362,up=0,air=1,ra=(100,60),la=(100,60),phi=130,el=20,hp=0,fr=(2.2,-3 if s>0 else 7,0),fl=(-2.2,7 if s>0 else -3,0)),12:{**B,'pit':360}}
    return keys(HOP,K)
def flipfix(c):
    """in the flip the whole body turns about its middle: legs go with it"""
    return c
def stop(n=26):
    """brakes: heels in, leek down as an anchor, one arm for balance; then he straightens up as if nothing happened"""
    A=L0(1); K={0:A,2.6:dict(yaw=-64,twist=-12,lean=-14,side=-8,up=-2.6,air=0,hy=0,hp=0,fr=(6.4,4.4,0),fl=(-6.8,-3.4,0),ra=(60,46),la=(60,96),phi=120,el=-15,roll=60),8:dict(yaw=-62,twist=-14,lean=-11,side=-6,up=-2.2,ra=(60,44),la=(58,90),phi=120,el=-14,fr=(6.2,4.2,0),fl=(-6.4,-3.2,0),hp=2),12:dict(yaw=-56,lean=8,side=2,up=-1.2,la=(40,50),hy=10,hp=-6),17:dict(yaw=-40,lean=0,up=.2,la=(26,24),hy=22,hp=4,phi=146,el=-8,ra=(38,31)),26:AR}
    return pin(keys(n,K),None,aura_ready())
QH=lambda a,**k:(lambda:quaver(a,seed=3,**k))
CL=dict(sonic_hop1_r=(lambda:hop(1,1),'aura',QH('pt:-14,36,2'),0),sonic_hop1_l=(lambda:hop(1,-1),'aura',QH('pt:-14,36,2'),0),sonic_hop2_r=(lambda:hop(2,1),'aura',QH('head:0',K=dict(blink=[(0,.6),(12,.6)])),0),sonic_hop2_l=(lambda:hop(2,-1),'aura',QH('head:0',K=dict(blink=[(0,.6),(12,.6)])),0),
  sonic_hop3_r=(lambda:hop(3,1),'aura',QH('head:0',K=dict(blink=[(0,1),(12,1)],bp=[(0,-60),(12,-60)])),0),sonic_hop3_l=(lambda:hop(3,-1),'aura',QH('head:0',K=dict(blink=[(0,1),(12,1)],bp=[(0,-60),(12,-60)])),0),sonic_flip=(flip,'aura',QH('head:0',K=dict(blink=[(0,1),(12,1)])),0),sonic_stop=(stop,'aura',QH('pt:0,34,-34',moves=[(5,'pt:-13,31,-6',12,3)],face=((0,0),(6,170),(16,300),(26,360))),0))
FR=dict(g=(19,-13.5,-18),phi=-27,el=26,roll=30)
def fp_hop(k,s=1):
    a=(.5,1.,1.5)[k-1]; return fpkeys(12,{0:{**FR,'g':(18,-17,-17),'el':20},2.5:{**FR,'g':(18.6+a,-11.5,-18.5),'el':30+5*a,'phi':-30-3*a*s},6:{**FR,'g':(18.4+a,-11,-18+a),'el':32+6*a,'phi':-32-4*a},9.5:{**FR,'g':(18,-13,-18),'el':25},12:{**FR,'g':(18,-17,-17),'el':20}},FR)
FPC=dict(sonic_hop1=(lambda:fp_hop(1),'aura',1),sonic_hop2=(lambda:fp_hop(2),'aura',1),sonic_hop3=(lambda:fp_hop(3),'aura',1))
# ---------------------------------------------------------------- one long run, with the real numbers
bonus=lambda n:0 if n<3 else min(1.17,(n-2)*.13)
NH=16; PLAN=[1,1,1,2,2,2,2,2,2,2,3,3,'f',3,3,2]             # hop played after landing 0..15 (landing 0 = first take-off)
T0=30; LT=[T0+HOP*i for i in range(NH+1)]                       # ticks of the landings
def R_(n): b=bonus(n); return 16*(2+5.8*b/1.17) if b>0 else 0   # molotov radius, units
G_={}
def G():
    if not G_:
        L=[rep(aura_ready(),12),keys(18,{0:AR,8:dict(lean=24,ra=(140,40),la=(140,44),phi=160,el=8,yaw=0,hy=0,twist=0),18:L0(1)})]; a=aura_run(18) if 0 else rep(aura_run(),18); m=len(a['fr']); w=S1(np.arange(m)/m*2)[:,None]
        for c in('fr','fl'): L[1][c]=L[1][c]*(1-w)+a[c]*w; L[1][c][-7:]=L[1][c][-7:]*(1-S1(np.linspace(0,1,7)))[:,None]+np.array(L0(1)[c])*S1(np.linspace(0,1,7))[:,None]
        s=1
        for p in PLAN: L.append(flip(s) if p=='f' else hop(p,s)); s=-s
        if s<0: pass
        L.append(stop()); L.append(rep(aura_ready(),34)); c=cat([{k:v for k,v in q.items()} for q in L]); n=len(c['yaw']); t=np.arange(n)/SR
        c['lean']=np.where(t>=LT[13],c['lean']-0,c['lean']); v=np.zeros(n)
        for i in range(NH): v[(t>=LT[i])&(t<LT[i+1])]=5.7*(1+bonus(i))
        v[(t>=12)&(t<T0)]=np.interp(t[(t>=12)&(t<T0)],[12,T0],[0,5.2]); e=t>=LT[-1]; v[e]=5.7*(1+bonus(NH))*np.exp(-(t[e]-LT[-1])/3.6)*(t[e]<LT[-1]+14); c['wz']=-np.concatenate([[0],np.cumsum(v[:-1])/SR]); y=np.zeros(n)
        for i in range(NH): q=(t>=LT[i])&(t<LT[i+1]); y[q]=np.interp(t[q]-LT[i],range(13),Hh)*16
        c['wy']=y; mv_=[(10,'pt:-14,36,2',14,2),(LT[3],'head:0',8,4),(LT[10],'head:0',5,3),(LT[16]-2,'pt:0,36,-60',7,2),(LT[16]+8,'pt:-13,31,-6',13,3),(LT[16]+26,'orb:13,31,78,.62',10,2)]
        G_['F']=solve(c,form='aura',Q=quaver('orb:13,31,78,.62',moves=mv_,face=((0,0),(LT[16]+4,0),(LT[16]+10,170),(LT[16]+20,190),(LT[16]+28,360)),seed=3,K=dict(blink=[(0,0),(LT[3],0),(LT[4],.6),(LT[10],.6),(LT[10]+2,1),(LT[16]-1,1),(LT[16],0)],bp=[(0,0),(LT[10],0),(LT[10]+4,-52),(LT[16]-2,-52),(LT[16],0)],beak=[(0,0),(LT[16]+14,0),(LT[16]+16,1),(LT[16]+19,0),(LT[16]+21,1),(LT[16]+24,0),(LT[16]+26,1),(LT[16]+29,0)],bh=[(0,0),(T0,0)]))); G_['z']=c['wz']; G_['n']=n/SR
        f=cat_([fpkeys(T0,{0:FPA,14:FPA,24:FR,T0:{**FR,'g':(18,-17,-17),'el':20}},FPA)]+[fp_hop(3 if p=='f' else p,1) for p in PLAN]+[fpkeys(44,{0:{**FR,'g':(18,-17,-17),'el':20},3:dict(g=(17,-15,-22),phi=30,el=30),9:dict(g=(17,-14,-22),phi=28,el=34),20:FPA,44:FPA},FPA)]); G_['fp']=fpsolve(f,'aura',quaver('pt:-17,-7,-30',moves=[(LT[3],'leek:16',8,3),(LT[16],'pt:-24,5,-44',7,2),(LT[16]+8,'pt:-17,-7,-30',14,2)],face=((0,20),(LT[3],0),(LT[16]+4,0),(LT[16]+12,170),(LT[16]+26,380)),K=dict(blink=[(0,0),(LT[10],0),(LT[10]+2,1),(LT[16],1),(LT[16]+1,0)])))
    return G_
def cat_(L): return {k:np.concatenate([c[k][:-1] for c in L[:-1]]+[L[-1][k]]) for k in L[0]}
Z=lambda t:float(np.interp(t*SR,np.arange(len(G()['z'])),G()['z'])); Yy=lambda t:0. if t<T0 or t>=LT[-1] else float(np.interp((t-T0)%12,range(13),Hh))*16
DUM=[(4,-34,-10),(6,36,-14),(8,-40,8),(8,48,-20),(11,-52,-26),(11,56,-6),(11,-30,-70),(13,44,-30),(13,-60,10),(15,-44,-40)]
def dummies(s,t):
    for j,(n,x,dz) in enumerate(DUM):
        z=Z(LT[n])+dz; q=t-LT[n]-math.hypot(x,dz)/70; far=abs(z-Z(t))
        if far>620: continue
        k=min(1.5,.5+bonus(n)); d=np.array([x,dz],float); d/=np.linalg.norm(d); lean=0;h=0;p=np.array([x,z],float)
        if q>0: f=1-math.exp(-q/4.5); p=p+d*34*k*f; h=max(0,(9*k)*math.sin(min(1,q/9)*math.pi)); lean=-(80*k)*min(1,q/2.5)*math.exp(-max(0,q-9)/3.2)*(1 if q<16 else .9**(q-16))
        mob(s,'dummy',tuple(p),180-math.degrees(math.atan2(d[0],-d[1]))+180 if q>0 else 180,t,lean,h)
def show(s,F,t,fp=False):
    z=Z(t); W=at(F,t)[0]; b=W['base'][1]; n=max([i for i in range(NH+1) if LT[i]<=t] or [0]); B=bonus(n) if t>=T0 else 0; pw=B/1.17
    for i in range(1,NH+1):                                          # every stacked landing goes off like a dropped cymbal
        q=t-LT[i]; b_=bonus(i); k=b_/1.17
        if not 0<=q<16: continue
        c=np.array([0,0,Z(LT[i])]); r=R_(i)
        if b_==0: s.ring(0,c[2],5+q*3,1.5,('t','d'),keep=1-C1((q-1)/4)); dirt(s,q,c+[0,1,0],5,2,8,1.4,seed=i); continue
        u=1-(1-C1(q/5.5))**2.4; s.ring(0,c[2],max(4,r*u),3+5*k,keep=1-C1((q-3.5)/5),wob=3,seed=i); s.ring(0,c[2],max(3,r*u*.62),2+2.5*k,('h','t','d'),keep=1-C1((q-2)/5),seed=i+4)
        if k>.3 and q<8: circle(s,c,t*2,r*u*.9,1,1 if i%2 else -1,(1-C1((q-2)/5))*.9)
        chunks(s,q,c+[0,3,0],int(14+44*k),3.2+4.6*k,9+4*k,('w','h','t','t','p','d'),1.3+.7*k,.16,.8,seed=i); dirt(s,q,c+[0,1,0],int(8+26*k),2.6+2.6*k,12,1.7+.7*k,seed=i+30,spread=6+8*k)
        if q<5.5:
            m=2+int(round(6*k))
            for j in range(m): a=j*2*math.pi/m+i; d0=r*.25+q*r*.10; x=np.array([math.cos(a),0,math.sin(a)]); bolt(s,c+x*d0+[0,4,0],c+x*(d0+r*.42*(1-q/8))+[0,3+4*k,0],int(q/1.2)*9+j,(.8+.9*k)*(1-q/7))
        if q<11 and k>.2: m=int(12+14*k); H=np.array([(2+8*k)*math.exp(-q/3.2)*(.55+.45*math.sin(j*2.4+i)) for j in range(m)]); eqbars(s,c,r*(.35+.6*u),m,H,w=3+2*k)
        notes_(s,[(('8t','8p','2t','8w')[j%4],c+[math.cos(j*2.4+i)*r*.5*u,4+q*3.2-.13*q*q,math.sin(j*2.4+i)*r*.5*u],q*20+j*70,.62*C1((13-q)/5)) for j in range(int(3+6*k))])
        s.light(c+[0,8,0],tuple(np.array([60,190,180])*(.4+.6*k)*math.exp(-q/3.)),50+r*1.1)
        if i==11 and q<14:                                           # the sound barrier: three hoops of pixels he flew through
            for j in range(3):
                rr=(16+q*(11-3*j))*min(1,.4+q); m=int(24+rr*.9); a=np.arange(m)*2*np.pi/m+j; P=np.stack([np.cos(a)*rr,16+np.sin(a)*rr,np.full(m,c[2]-10-26*j-q*3)],1); P=P[P[:,1]>.5]; kp=rnd(i,j,4).random(len(P))>C1((q-4)/9); cubes(s,P[kp],(2.6-.5*j)*(1-q/22),('w','h','t')[j],Ry(q*9),1.,(1,1,2.2))
    if pw>0 or t<T0: aura(s,W['base'],t,1.,8,1.) 
    else: aura(s,W['base'],t)
    if pw>0 and t<LT[-1]+12:                                         # the tail: five stave lines that grow with the speed, and bolts
        A=3+9*pw; m=int(A*3); ts=np.maximum(T0,t-np.linspace(.4,A,m)); P=np.array([[2.2*math.sin(q*.9)*pw,Yy(q)+15+1.5*math.sin(q*.7),Z(q)+7] for q in ts]); up=np.stack([np.sin(ts*.35)*.6,np.cos(ts*.35)*0+1,0*ts],1); up/=np.linalg.norm(up,axis=1)[:,None]; w=(5+8*pw)*np.linspace(.75,1.25,m)[:,None]; stave(s,P,up,w,100-0,(0,.05*A)) if not fp and m>2 else None
        if not fp:
            for j in range(1+int(3*pw)):
                k=int(t/1.4); r=rnd(k,j,8); q0=t-r.uniform(.8,2+3*pw); 
                if q0>T0: p0=np.array([r.uniform(-9,9),max(2,Yy(q0)+r.uniform(3,26)),Z(q0)+8]); bolt(s,p0,p0+[r.uniform(-3,3),r.uniform(-3,3),16+26*pw],k*7+j,.6+.6*pw)
            G0=W['leek']; crackle(s,G0,t,3); trail(s,F,t,1.5+2.4*pw,20,37,seed=6)
        s.light(b+[0,14,6],tuple(np.array([40,140,130])*(.35+.65*pw)),60+40*pw)
    if t>=LT[-1]:
        q=t-LT[-1]; 
        if q<13:
            for j in range(4): dirt(s,q-j*1.6,(0,1,Z(LT[-1]+j*1.6)-3),9,3.,10,1.8,seed=j+90,spread=4)
        k,X,ZZ=s.area(0,Z(LT[-1]),220); s.put(k,((np.abs(X-3)<1.4)|(np.abs(X+5)<1.4))&(ZZ<0)&(ZZ>z-Z(LT[-1])-2)&(N3[k]>.22),'dirt2')
    s.light((b[0],8,b[2]),(16,60,56),60); return W,b,pw
SEGS=[dict(v='hero',t0=18,t1=LT[-1]+48,label='Sonic Speed',sub='every landing adds speed, the 11th breaks the sound barrier'),dict(v='slow',t0=LT[11]-3,t1=LT[13]+3,speed=.36,label='Slower: the sound barrier, and the flip after it'),dict(v='others',t0=LT[9],t1=LT[15]+2,label='What others see'),dict(v='fp',t0=20,t1=LT[-1]+34,label='What ducky sees')]
def draw(seg,t):
    g=G(); s=Scene(); s.time=t; v=seg['v']; F=g['F']; z=Z(t); s.c=np.round(np.array([0,z])); s.sky=mix_sky(.16)
    runworld(s,z); dummies(s,t); last=[LT[i] for i in range(3,NH+1) if LT[i]<=t]
    if last: k=bonus(LT.index(last[-1]))/1.17; s.shake=(.5+2.*k)*math.exp(-(t-last[-1])/2.2)
    if v=='fp':
        W,b,pw=show(s,F,t,True); y=Yy(t); eye=np.array([0,25.9+y,z]); s.g=[tuple(x[kk] if i<4 else x for i,x in enumerate(gg)) for gg in s.g for kk in [np.linalg.norm(gg[0].mean(1)-eye,axis=1)>(26 if len(gg)<6 else 0)]]
        if pw>0 and t<LT[-1]+4:                                      # speed at the edges only: short stave lines and bolts rushing past
            for j in range(int(6+16*pw)):
                k=int(t/3+j*.37); r=rnd(k,j,3); u=(t/3+j*.37)%1; a=r.uniform(0,2*math.pi); rr=r.uniform(40,64); p=eye+[math.cos(a)*rr*1.35,math.sin(a)*rr*.8,-150+u*190]
                if p[1]>1: seg_(s,p,16+34*pw,.8,('h','t','w','t','p')[j%5])
        fpput(s,g['fp'],min(t,g['fp']['n']/SR-.4),crack=2 if pw>.4 else 1); return cross(s.draw(eye,1.2*math.sin(math.pi*(t-T0)/12)*pw,3.,70+16*pw))
    put(s,F,t); W,b,pw=show(s,F,t); y=b[1]*.45; zz=z
    if v=='hero':
        K=cam_keys([(18,(60,96,18,20,6,44)),(T0+10,(78,108,16,20,14,48)),(LT[4],(92,128,18,22,20,52)),(LT[7],(112,150,24,24,30,58)),(LT[10],(124,140,28,24,36,60)),(LT[11]+4,(112,150,28,24,36,62)),(LT[13],(92,146,22,26,30,60)),(LT[15],(62,138,18,24,18,56)),(LT[16]+6,(46,136,16,20,8,50)),(LT[16]+22,(34,92,18,21,0,44)),(LT[16]+48,(26,84,22,20,0,42))],t); cam,yy,pp,f=orbit((0,y,zz),K); return s.draw(cam,yy,pp,f)
    if v=='slow': K=(np.interp(t,[LT[11]-3,LT[12],LT[13]+3],[64,88,104]),118,15,24,18,50); return s.draw(*orbit((0,y*1.2,zz),K))
    zc=Z(LT[13])+20; cam=(150,40,zc); yy,pp=aim(cam,(0,22+y,z)); return s.draw(cam,yy,pp,48)
def seg_(s,p,L,w,c): seg(s,[p],[p-np.array([0,0,L])],w,c)
def events(sg):
    E=[]
    for i in range(NH+1):
        b=bonus(i); k=b/1.17; t=LT[i]; E+=[(t,'step',1.,.9)]
        if b>0: E+=[(t,'thud',1.6-.7*k,.4+.6*k),(t,'zap',1.+k,.8),(t,'bell',2**((i-3)*2/12)*.75,.6),(t+1,'whoosh',.8+.5*k,.4+.6*k)]
    return E+[(LT[11],'boom',1.1,.9),(LT[11],'crack',1.,.8),(LT[13]+3,'whoosh',1.6,1),(LT[16]+1,'crack',.7,.35),(LT[16]+16,'quack',.9,.8),(LT[16]+21,'quack',.85,.8),(LT[16]+26,'quack',.8,.8)]
if __name__=='__main__': import s4; main(s4)
