"""4 Clearing Wind (slot 7): radius 6. A wind-up of 4 ticks (0.2 s, Kyle 2026-12-24): the staff comes down and the server heals on tick 4, and the wave has washed over everybody by tick 12."""
from k3 import *
WU=4                                                                        # wind-up in ticks: the foot of the staff hits the ground, and the heal goes out, on this tick
def clear(n=30):
    """a breath in and up on her toes with the staff high, then its foot comes down hard, the wing snaps open and the wave runs out"""
    K={0:KR,2.4:dict(pl=0,yaw=0,twist=0,hy=0,hr=0,up=1.9,lean=-8,hp=-12,ra=(14,118),phi=0,el=90,sl=2,two=1.,ls=-5.,la=(10,84),ws=70,wind=1.6,op=.5,fr=(3.4,2.2,0),fl=(-3.4,-2.2,0),hz=0,hx=0),
       4:dict(up=-2.8,lean=9,hp=12,ra=(8,62),la=(10,60),el=90,sl=2,ls=-5,ws=76,wind=2.2,op=1.,tw=0),
       7:dict(up=-2.0,lean=5,hp=5,ls=-5),
       12.4:dict(up=1.5,lean=-9,hp=-15,two=.25,ra=(12,82),la=(46,96),ws=64,wind=1.9,op=1.),18:dict(two=0,up=1.1,lean=-7,hp=-11,la=(58,84),ws=42,wind=1.2,op=.7),
       23:dict(up=-.5,lean=1,hp=2,la=(26,24),ra=(34,68),phi=70,el=88,ws=24,op=.1,pl=.6),30:{**KR,'ws':12}}
    return pin(wheelfit(keys(n,K),90),ready(),ready(),2)
CL=dict(clear=(clear,0))
def fclear(n=30): return wheelfit(fpkeys(n,{0:{},2.4:dict(g=(17.5,-15.5,-33),rz=-3,rx=-8,ws=70,wind=1.8,op=.5),4:dict(g=(17.5,-27.5,-31),rx=2,ws=76,op=1.),7:dict(g=(17.5,-26,-31)),12.4:dict(g=(18.5,-20.5,-33),rx=-8,rz=-10,ws=64,op=1.),18:dict(ws=40,op=.6,wind=1.2),24:dict(g=(18.5,-24.3,-32),op=.1),30:dict(ws=12)}),90)
FPC=dict(clear=(fclear,0))
RAD=96.
def clearfx(s,c,t,fp=False):
    """two rings of curls run out over the ground, a column of wind stands up round her, feathers sail with the wave"""
    if -WU<=t<0 and not fp:                                                      # the breath in: a ring of wind runs home to her feet, leaves with it
        k=C1((t+WU)/1.2); R=10+44*C1(-t/WU)**1.3; ringwave(s,np.asarray(c,float)+[0,.2,0],R,8*k,keep=95*k,a0=-t*14,tiles=12,lean=-.3); bits(s,[(('leaf','down')[i%2],np.asarray(c,float)+[math.sin(i*.785-t*.2)*(R+4),5+3*(i%3),-math.cos(i*.785-t*.2)*(R+4)],Ry(i*50+t*20)@Rx(t*16),.95*k) for i in range(8)])
    if not 0<=t<26: return
    c=np.asarray(c,float); e=lambda u:1-(1-C1(u))**2.2
    R=RAD*e(t/9.); h=17*(1-.45*C1(t/11.)); k=C1((14-t)/4.)
    if k>0: ringwave(s,c+[0,.2,0],max(4,R),h*(1.0 if t>.6 else .5),keep=100*k,a0=t*5,tiles=20 if t>3 else 14); 
    if 2.<t<15: R2=RAD*.8*e((t-2)/9.); ringwave(s,c+[0,.2,0],max(4,R2),9*C1((15-t)/4),keep=100*C1((15-t)/4),a0=-t*7+20,tiles=16)
    if t<15:
        o=C1(t/2)*C1((15-t)/6)
        for i in range(2 if not fp else 0): swirl(s,c,7+t*.8,20+t*1.8,2+t*1.2,44+t*1.6,1.15,t*21+i*180,7*o,20,seed=i,keep=100*C1((15-t)/6))
    s.ring(c[0],c[2],max(2,R),5,('W','M0','M1','M2'),keep=C1((15-t)/6),wob=1.5); s.ring(c[0],c[2],max(2,R*.62),3,('M0','M1'),keep=.8*C1((12-t)/6),wob=1.5)
    L=[]
    for i in range(12): r=rnd(7,i); a=i*6.283/12+r.uniform(-.2,.2); q=c+[math.sin(a)*R*r.uniform(.55,.95),4+16*math.sin(math.pi*C1(t/22))*r.uniform(.5,1.2),-math.cos(a)*R*r.uniform(.55,.95)]; L.append((('down','leaf','downm','petal')[i%4],q,Ry(t*13+i*40)@Rx(t*9+i*30),.95*C1((24-t)/6)))
    bits(s,L)
def ail(s,p,t,wash,kind,h=30.):
    """what clings to a friend, and how the wave tears it off: t now, wash = the tick the wave gets there"""
    p=np.asarray(p,float); u=t-wash; n=11; P_=[];Z=[];C=[];L=[]; cols=dict(poison=('poison','grime','poison'),wither=('grime2','grime','grime2'))[kind]
    out=p/np.linalg.norm(p*[1,0,1]+1e-6)*[1,0,1]
    for i in range(n):
        r=rnd(3,i,len(kind)); a=i*2.4+t*.16*(1 if i%2 else -1); y=5+h*((i*.37+t*.013)%1); q=p+[math.sin(a)*6.6,y,-math.cos(a)*6.6]
        if u<0: P_.append(q); Z.append(2.1*r.uniform(.7,1.1)); C.append(cols[i%3])
        elif u<20:
            v=out*r.uniform(5,9)+np.array([r.uniform(-1.5,1.5),r.uniform(1.,3.),r.uniform(-1.5,1.5)]); q=p+[math.sin(i*2.4+wash*.16)*6.6,5+h*((i*.37+wash*.013)%1),-math.cos(i*2.4+wash*.16)*6.6]+v*(1-.86**u)/.14*.55; q[1]=max(1,q[1]-.05*u*u)
            if u<3.: P_.append(q); Z.append(2.1); C.append(cols[i%3])                     # dirt for a moment
            else: L.append(('down' if i%2 else 'downm',q,Ry(t*12+i*50)@Rx(t*8),.75*C1((20-u)/7)))       # and then it's feathers
    cubes(s,P_,Z,C,Ry(t*9)@Rx(20),.25); bits(s,L)
def flames(s,p,t,wash,sc=1.,seed=0):
    """fire that leans away from the wave and goes out in smoke"""
    p=np.asarray(p,float); u=t-wash; out=p/np.linalg.norm(p*[1,0,1]+1e-6)
    k=1. if u<0 else C1(1-u/3.)
    if k>0: lean=0 if u<0 else 40*C1(u/2.); ax=np.cross([0,1,0],out); a=lean*D; K=np.array([[0,-ax[2],ax[1]],[ax[2],0,-ax[0]],[-ax[1],ax[0],0]]); R=np.eye(3)+math.sin(a)*K+(1-math.cos(a))*K@K; m=G('fire%d'%(int(t/2+seed)%4)); inst(m,[(p,R@np.diag([1,k,1])@Ry(seed*40),sc)],s,1.)
    if 0<=u<18:
        r=rnd(seed,6); P_=[p+out*(u*1.4*r.uniform(.5,1.2))+[r.uniform(-4,4),3+u*1.3*r.uniform(.6,1.2),r.uniform(-4,4)] for i in range(5)]; cubes(s,P_,[3.2*sc*C1((18-u)/8)*C1((u+1)/2)]*5,['smoke2','smoke','smoke2','S','smoke'],Ry(t*4),0.)
PRESS=30.; HIT=PRESS+WU; EV=(22.+PRESS)
FA=(-42.,-44.); FB=(46.,-34.); FIRES=((-30.,-62.),(-58.,-34.),(-60.,-56.))
wtick=lambda p:HIT+9.*(1-(1-min(.999,math.hypot(*p)/RAD))**(1/2.2))
def people(s,t,skip=()):
    for i,(p,kind) in enumerate(((FA,'fire'),(FB,'poison'))):
        w=wtick(p); bad=t<w; u=t-w; y=math.degrees(math.atan2(-p[0],p[1]))+0
        yaw=math.degrees(math.atan2(-p[0],-p[1]*-1)) if 0 else math.degrees(math.atan2(-p[0],p[1]))
        if bad and kind=='fire': j=t*.9; L=dict(rightArm=Rx(150+30*math.sin(j))@Rz(12),leftArm=Rx(150+30*math.sin(j+2))@Rz(-12),rightLeg=Rx(34*math.sin(j)),leftLeg=Rx(-34*math.sin(j)),head=Rz(12*math.sin(j*.7))@Rx(-10)); h=3*abs(math.sin(j)); yy=yaw+30*math.sin(t*.12)
        elif bad: L=dict(waist=Rx(-32+3*math.sin(t*.3)),head=Rx(30+4*math.sin(t*.3))@Rz(8*math.sin(t*.2)),rightArm=Rx(54)@Rz(-14),leftArm=Rx(50)@Rz(14),rightLeg=Rx(6),leftLeg=Rx(-8)); h=0; yy=yaw
        else:
            g=C1(u/5); blow=math.exp(-u/3.); L=stand(t,i); L['waist']=Rx(16*blow)@L['waist']; L['rightArm']=Rx(g*(150 if i==0 else 20)*C1((34-u)/10)+6)@Rz(20*g*C1((34-u)/10)+3); L['leftArm']=Rx(g*(20 if i==0 else 150)*C1((34-u)/10))@Rz(-20*g*C1((34-u)/10)-3); L['head']=Rx(-14*g*C1((34-u)/10)); h=3.2*abs(math.sin(u*.45))*C1(u/3)*C1((26-u)/10); yy=yaw
        if i not in skip: person(s,'friend',p,yy,t,L,h=h)
        q=(p[0],0,p[1])
        if i not in skip:
            if kind=='fire': flames(s,np.array(q)+[0,h+2,0],t,w,1.55,seed=1)
            else: ail(s,q,t,w,'poison')
            heal(s,(p[0],h,p[1]),t-w-1,3,big=1.25,seed=i,strong=True)
    for i,f in enumerate(FIRES): flames(s,(f[0],0,f[1]),t,wtick(f),1.1,seed=i+2)
_F4={}
def F4():
    if not _F4:
        fc=lambda c,n:{q:v[np.arange(n*SR+1)%(len(v)-1)] for q,v in c.items()}
        _F4.update(a=solve(chain([rep(ready(),int(PRESS)+2),clear(),rep(ready(),44)],2)),fp=fpsolve(fjoin([fc(fidle(),int(PRESS)+2),fclear(),fc(fidle(),44)],2)))
        base=chain([rep(walk(),22),clear(),rep(walk(),42)],2); n=(len(base['yaw'])-1)//SR; _F4['w']=solve(chain([over(base,rep(walk(),n))],2))
        ma=dict(_F4); 
    return _F4
SEGS=[dict(v='hero',t0=0,t1=94,label='4  Clearing Wind (slot 7)',sub='fire, poison, wither and slowness come off, +6'),dict(v='hero2',t0=20,t1=84,label='Again, close to her'),dict(v='slow',t0=29,t1=52,speed=.25,label='Slow: a breath in, then the wave'),dict(v='slowf',t0=33,t1=56,speed=.3,label='Slow: the poison turns into feathers'),dict(v='others',t0=8,t1=80,label='What others see'),dict(v='walk',t0=0,t1=70,label='The same while she walks'),dict(v='fp',t0=10,t1=84,label='What she sees'),dict(v='friend',t0=6,t1=70,label='What the healed friend sees')]
def draw(seg,t):
    A=F4(); v=seg['v']
    if v=='walk':
        F=A['w']; W0=at(F,t)[0]['base'][1]; c=W0*[1,0,1]; cam=orbit(c,cam_keys([(0,(-40,150,34,28,0,46)),(70,(-66,156,34,28,0,46))],t)); s=stage_(t,cam,(0,c[2])); world(s); put(s,F,t); q=at(F,20)[0]['base'][1]*[1,0,1]; clearfx(s,q,t-20-WU); COST[t]=cost(s); return shoot(s)
    F=A['a']; fpv=v in('fp','friend'); ey=np.array([FB[0],26,FB[1]]); yawb=math.degrees(math.atan2(-FB[0],FB[1]))
    K=dict(hero=[(0,(-22,196,62,18,20,48)),(40,(-6,204,66,18,20,48)),(94,(22,192,56,18,20,48))],hero2=[(20,(-34,112,22,32,0,48)),(84,(18,112,22,32,0,48))],slow=[(29,(-14,190,58,18,20,50)),(52,(12,204,60,16,20,50))]).get(v)
    if K: cam=orbit((0,0,0),cam_keys(K,t))
    elif v=='slowf': c=np.array([70.,30,-104]); cam=(c,*aim(c,(36,18,-26)),52)
    elif v=='others': c=np.array([-168,30,60.]); cam=(c,*aim(c,(0,22,-20)),54)
    else: cam=eyecam((0,26,0),0,4) if v=='fp' else eyecam(ey,yawb,2)
    s=stage_(t,cam,(0,-10),near=8 if fpv else 44); world(s)
    if v=='fp': clearfx(s,(0,0,0),t-HIT,True); people(s,t); fpdraw(s,A['fp'],t); friendheal(s,(0,26,0),0,t-HIT-1); return look(s,*cam)
    put(s,F,t); clearfx(s,(0,0,0),t-HIT); people(s,t,skip=(1,) if v=='friend' else ()); heal(s,(0,0,0),t-HIT-1,1,h=36,seed=5) if v!='friend' else None
    if v=='friend':
        w=wtick(FB); M=Ry(-yawb); u=t-w; r=rnd(8,1); P_=[];Z=[];C=[];L=[]
        for i in range(12):
            q0=np.array([(-1 if i%2 else 1)*(12+r.uniform(0,12)),-13+r.uniform(0,26),-24-r.uniform(0,6)]); q0[1]+=2*math.sin(t*.2+i)
            if u<3: q=q0+(np.array([q0[0]*.3,2,-0])*max(0,u)); P_.append(ey+M@q); Z.append(2.0); C.append(('poison','grime','poison')[i%3])
            elif u<18: q=q0+np.array([q0[0]*.09,.6,0])*u*1.5; L.append(('down' if i%2 else 'downm',ey+M@q,M@Rz(t*8+i*40),.8*C1((18-u)/6)))
        cubes(s,P_,Z,C,M@Rz(20),.2); bits(s,L); friendheal(s,ey,yawb,u-1,n=3); return look(s,*cam)
    COST[t]=cost(s); return shoot(s)
def fpself(s,t):
    """her own heal in her own view: smaller, only at the lower left"""
    if not 0<=t<22: return
    L=[]
    for i in range(4): u=C1((t-i*1.2)/17); L.append(('heart' if i%2 else 'plus',np.array([-19-(i*37%9),26-20+30*u,-31.]),Rz(8*math.sin(t*.4+i)),.7*math.sin(math.pi*u)**.5 if 0<u<1 else 0))
    bits(s,L)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0]()); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')])
    else: main(sys.modules['__main__'])
