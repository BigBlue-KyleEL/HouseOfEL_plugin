"""5 Whirl (slot 8): a dust devil 5 blocks in front of her, the light and playful cousin of the Eye. Every enemy within 5.5 blocks of ITS middle (not of her) goes for a ride round it for 3 seconds, 1 damage every half second."""
from storm import *
def whirl(n=30):
    """she stirs the air like tea, once round, and flicks it at them"""
    K={0:dict(KR,pl=0,yaw=0,twist=-10,hy=0,hr=0,ra=(30,100),phi=60,el=60,sl=3,lean=2,ws=60,wind=1.4,la=(24,40),up=-.6,op=.1),
       3:dict(phi=0,el=54,ra=(6,112),twist=6,lean=8,side=-2,ws=70,wind=1.8),6:dict(phi=-60,el=62,ra=(-14,108),twist=14,side=-4,lean=3),9:dict(phi=-150,el=70,ra=(4,122),twist=2,side=0,lean=-4),12:dict(phi=-262,el=62,ra=(34,112),twist=-12,side=4,lean=0,up=.4,hp=-4),
       15:dict(phi=-350,el=42,ra=(10,98),twist=8,side=0,lean=14,up=-1.7,hp=3,la=(-30,50),fr=(3.4,4.4,0),fl=(-2.8,-4.,0),ws=76,wind=2.),18:dict(phi=-352,el=44,lean=12,up=-1.4),
       23:dict(phi=-300,el=74,ra=(28,76),lean=1,up=-.2,la=(10,20),ws=36,wind=1.,op=0),30:{**KR,'phi':-280,'ws':14}}
    a=keys(n,K); a['phi']=np.where(T(n)>=26,a['phi'],a['phi']); a['phi'][-1]=-280; a['phi']=a['phi']+360; return pin(wheelfit(a,90),None,{**ready(),'phi':ready()['phi']},k1=4)
CL=dict(whirl=(whirl,0))
def fwhirl(n=30): return wheelfit(fpkeys(n,{0:dict(g=(20,-20,-32),rz=-16,rx=-8,ws=60,wind=1.4),3:dict(g=(17,-18,-35),rz=-4,rx=-22),6:dict(g=(15.5,-20.5,-33),rz=5,rx=-14),9:dict(g=(17,-22,-30),rz=0,rx=0),12:dict(g=(20,-21,-31),rz=-16,rx=-4),15:dict(g=(17,-18,-38),rz=-5,rx=-30,ws=76,wind=2.),18:dict(g=(17.2,-18.5,-37),rx=-27),24:dict(g=(18.5,-24,-32),rx=-2,rz=-8,ws=30,wind=.9),30:dict(ws=14)}),90)
FPC=dict(whirl=(fwhirl,0))
DUR=60
C5=np.array([0.,0,-80.]); WO=9.; FH=80.                                     # its foot (5 blocks ahead of her, and it stays there), degrees a tick the enemies ride round (a lap in 2 seconds), its height
def spine(y,t):
    """a dust devil never stands still: the foot stays, the top wanders"""
    k=y/FH; return np.array([(5.5*math.sin(t*.13)+3.*math.sin(t*.31+k*2.2))*k**1.3,0,(5.5*math.cos(t*.11)+3.*math.cos(t*.27+k*2.)) *k**1.3])
def funnel(k): return 3.5+27*k**1.45                                          # thin as a rope at the ground, open like a flower at the top
def swept5(i,u,a0,r0,n=3):
    """u ticks after the wind took enemy i of n: angle, distance, height. Evenly spaced round the outside, going up and down like the horses of a carousel"""
    k=S1(u/12); d=((i*360./n-a0+180)%360)-180; a=a0+d*k+WO*(max(0,u-12)+max(0,min(u,12))**2/24.); rr=(38,43)[i%2]+(26 if i>=8 else 0); r=r0+(rr-r0)*k; down=1-S1((u-DUR+10)/8); h=(13+9*math.sin(u*.21+i*2*math.pi*2/max(n,2)))*S1((u-1)/11)*down; return a,r,max(0,h),k*(.15+.85*down)
def streamer(s,c,t,a,k0,k1,turns,w,seed=0,keep=100,n=20,o=1.,up=0.,bulge=1.):
    """one long loose ribbon that climbs the funnel"""
    if k1-k0<.03: return
    K=np.linspace(k1,k0,n+1); A=(a+turns*360*(1-K))*D*1.; Xc=np.array([spine(k*FH,t) for k in K]); R=np.array([funnel(k) for k in K])*o*bulge; X=np.asarray(c,float)+Xc+np.stack([np.sin(A)*R,2+K*FH*o+up,-np.cos(A)*R],1); W=w*(.45+.75*K); U=np.stack([np.sin(A)*.35,.94+0*A,-np.cos(A)*.35],1)*W[:,None]/2; rib(s,X+U,X-U,windtex(seed,keep=int(keep)))
def whirlfx(s,c,t,k=1.,fp=False):
    """three streamers winding up a slim funnel, a puff of curls at its foot, and a lot of leaves. No wall, no blades, no wheel on the ground: that is the Eye"""
    if not 0<=t<DUR+16: return
    c=np.asarray(c,float); o=1-(1-C1(t/11))**2.2; out=C1((t-DUR)/12.); kp=100*(1-out)**.8; a=19.*t; up=out*26; hit=max(0,1-(t%10)/3.) if 9<t<=DUR+2 else 0
    for i in range(3): streamer(s,c,t,a+i*120,min(.9,out*1.0),min(1.,.12+o*1.1),1.25,(9.,7.5,8.2)[i],seed=i,keep=kp,n=26,o=.35+.65*o,up=up*.4,bulge=1+.10*hit+.35*out)
    for b in range(4):                                                         # loose hoops that tip as they turn, like a hoop round a hip
        z=(.17,.38,.62,.90)[b]; r=funnel(z)*(1.12+.08*hit)*(.35+.65*o)*(1+.4*out); T_=Rz(13*math.sin(t*.23+b*1.7))@Rx(13*math.cos(t*.23+b*1.7)); swirl(s,c+spine(z*FH,t)+[0,z*FH*o+up*(.4+z),0],r,r*1.12,-2,3,(.80,.74,.70,.64)[b],a*(1.25-.12*b)+b*110,(4.6,5.6,6.6,7.8)[b]*o,14,seed=b+1,keep=kp*.92,tilt=T_)
    if out<1:
        ringwave(s,c+[0,.2,0],(12+2.5*hit)*o*(1+out),6.5*o,keep=kp,a0=-t*15,tiles=7,lean=.8); s.ring(c[0],c[2],15*o+2*math.sin(t*.4),2.2,('M0','M1'),keep=.6*o*(1-out))
    if t<9:                                                                   # the pull: a ring of wind runs in from the edge of the area, so everybody sees how far it reaches
        e=C1(t/8)**1.5; ringwave(s,c+[0,.2,0],AREA+(13-AREA)*e,9*C1((t+1)/2)*(1-.3*e),keep=95*C1((9-t)/2),a0=t*9,tiles=20,lean=-.2)
    if t<9: curls(s,c+[0,3,0],t,7,5.5,9,seed=2,size=1.1,flat=.5)
    L=[]
    for i in range(20):                                                       # leaves climb the funnel and fall out at the top
        z=((i*.618+t*.017)%1); q=(i*137.5+a*(1.0-.35*z))*D; R=(funnel(z)+4+5*((i*.37)%1))*(.35+.65*o)*(1+.5*out); y=3+z*(FH+4)*o+out*10-out*out*20*((i*.29)%1); p=c+spine(z*FH,t)+[math.sin(q)*R,max(1,y),-math.cos(q)*R]; L.append((('leaf','leaf','down','leaf','petal','leaf')[i%6],p,Ry(-math.degrees(q)+t*4)@Rx(t*11+i*50),(1.9 if i%3 else 1.45)*C1(t/5)*C1((1-out)*3)*min(1,6*z)*min(1,7*(1-z))))
    bits(s,L)
    if t>DUR: burst(s,c+[0,44,0],t-DUR,14,4.2,26,('leaf','leaf','down'),7,1.35,1.2,.035); curls(s,c+[0,8,0],t-DUR,6,5.,11,seed=3,size=1.1)
P0=26.                                                                       # film tick of the press
AREA=88.                                                                     # it catches whoever is within 5.5 blocks of its own middle (Kyle): up to 10.5 blocks ahead of her, 5.5 to each side. Nobody at her far sides
MOBS=((-56.,-60.),(10.,-120.),(56.,-72.),(-34.,-112.),(100.,-20.),(-98.,-6.))
def rider(s,t,i,a,r,h,k,c,y0,near):
    """hangs in the wind like on a swing carousel: upright, head towards the middle, legs flung out, looking where it is going"""
    p=np.array([c[0]+math.sin(a*D)*r,c[1]-math.cos(a*D)*r])
    if np.linalg.norm([p[0]-s.eye[0],h+14-s.eye[1],p[1]-s.eye[2]])<near: return p
    w=math.sin(t*.55+i*1.3); y=y0+(((a+90-y0+180)%360)-180)*S1(k*1.4); L=dict(rightArm=Rx(165*k+10*w)@Rz(16*k),leftArm=Rx(150*k-12*w)@Rz(-22*k),rightLeg=Rx(26*w*k+10*k),leftLeg=Rx(-26*w*k+16*k),head=Rx(12*k+6*w*k)@Rz(8*w*k))
    m=G('grump'); R=Ry(-y)@Rz(-34*k-5*w*k)@Rx(7*w*k); pv=np.array([0,22.,0]); g=m.geo(m.world({q:(v,Z3) for q,v in L.items()},(R,np.array([p[0],h,p[1]])+pv-R@pv+[0,3*k,0])),s.tex); s.add((*g,'mob')); s.shadow(g[0])
    if k>.3:                                                                   # its own bit of wind, trailing behind
        X=np.array([[c[0]+math.sin((a-10-q)*D)*(r+2),h+17+3*math.sin(t*.3+q*.05+i),c[1]-math.cos((a-10-q)*D)*(r+2)] for q in np.linspace(0,52,8)]); wind(s,X,[0,1.,0],5.*k,seed=i,keep=90)
    return p
def mobs(s,t,off=(0,0),near=60,ms=MOBS):
    c=C5[[0,2]]+np.asarray(off,float); free=[p for p in ms if math.hypot(p[0]-C5[0],p[1]-C5[2])>AREA]; ms=[p for p in ms if p not in free]; n=len(ms)
    for i,p in enumerate(free):                                               # outside the area: they just keep coming
        p=np.array(p); d=p/np.linalg.norm(p); q=p+off-d*max(-40,(t-P0))*.32; y0=math.degrees(math.atan2(-p[0],p[1])); look_=C1((t-P0-10)/10)*C1((P0+DUR+6-t)/10)
        if np.linalg.norm([q[0]-s.eye[0],q[1]-s.eye[2]])>near: person(s,'grump',q,y0,t,zwalk(t,i+7))
    order=np.argsort([math.atan2(p[0]-C5[0],-(p[1]-C5[2])) for p in ms]); slot={int(m):q for q,m in enumerate(order)}      # they keep their order round the circle, so nobody crosses
    for i in range(n):
        p=np.array(ms[i])+off; j=slot[i]; u=t-P0-2-i*.7; d=p-off; d=d/np.linalg.norm(d); y0=math.degrees(math.atan2(-(p-off)[0],(p-off)[1])); dx,dz=p-c; a0=math.degrees(math.atan2(dx,-dz)); r0=math.hypot(dx,dz)
        if u<0:
            q=p+d*(-u)*.32
            if np.linalg.norm([q[0]-s.eye[0],q[1]-s.eye[2]])>near: person(s,'grump',q,y0,t,zwalk(t,i))
        elif u<DUR-1: a,r,h,k=swept5(j,u,a0,r0,n); rider(s,t,i,a,r,h,k,c,y0,near)
        else:                                                               # set down where it happens to be: dizzy, a few steps on in the same circle
            a,r,h,k=swept5(j,DUR-1.,a0,r0,n); v=u-DUR+1; k=C1(1-v/26); a=a+26*(1-math.exp(-v/7.)); q=c+np.array([math.sin(a*D)*r,-math.cos(a*D)*r])+np.array([math.sin(v*.2)*3,math.sin(v*.17)*3]); L=dict(rightArm=Rx(30)@Rz(50*k*math.cos(v*.5)+8),leftArm=Rx(20)@Rz(-50*k*math.cos(v*.5+1)-8),head=Rz(24*k*math.sin(v*.6))@Rx(14),rightLeg=Rx((16+16*C1(1-v/9))*k*math.sin(v*.5)),leftLeg=Rx(-(16+16*C1(1-v/9))*k*math.sin(v*.5)),waist=Rz(14*k*math.sin(v*.42)))
            if np.linalg.norm([q[0]-s.eye[0],q[1]-s.eye[2]])<near: continue
            person(s,'grump',q,a+90+40*S1((v-6)/12)+40*math.sin(v*.12)*C1(v/6),t,L); z=np.array([q[0],36.,q[1]]); bits(s,[('curl',z+[math.sin(v*.4+j_*2.1)*7,1+math.sin(v*.3+j_),-math.cos(v*.4+j_*2.1)*7],face(s,z)@Rz(-v*20),.42*k) for j_ in range(3)])
def reach(s,t,o,off=(0,0)):
    """while she stirs, wind runs from the wheel into the whirlwind"""
    u=t-P0
    if not 0<=u<16: return
    for i in range(2):
        v=u-i*4.5; a=np.asarray(o,float); b=C5+[off[0],8+12*i,off[1]]; hd=C1((v+1.)/5.); tl=C1((v-2.5)/5.)
        if v<-1 or hd<=tl: continue
        z=np.linspace(hd,tl,9); sd=np.array([1.,0,0])*(16*(i-1)); X=a+(b-a)*z[:,None]+np.sin(np.pi*z)[:,None]*(sd+[0,9,0]); wind(s,X,[0,1,0],4.2,seed=i)
_F5={}
def F5():
    if not _F5:
        fc=lambda c,n:{q:v[np.arange(n*SR+1)%(len(v)-1)] for q,v in c.items()}; n0=int(P0)+2
        a=chain([rep(ready(),n0),whirl(),rep(ready(),70)],2); w=chain([rep(ready(),n0),whirl(),rep(ready(),4)],2); wk=chain([rep(ready(),n0-6),rep(walk(),30)],4); _F5['a']=solve(a); _F5['fp']=fpsolve(fjoin([fc(fidle(),n0),fwhirl(),fc(fidle(),70)],2))
        b=chain([rep(walk(20,1.9,20*.7*10/14.),20) if 0 else rep(walk(),20),whirl(),rep(walk(),60)],2); n=(len(b['yaw'])-1)//SR; _F5['w']=solve(over(b,rep(walk(),n)))
    return _F5
SEGS=[dict(v='hero',t0=0,t1=122,label='5  Whirl (slot 8)',sub='a light whirlwind in front of her, it takes everybody within 5.5 blocks of its middle, not of her'),dict(v='slow',t0=24,t1=50,speed=.35,label='Slow: she stirs it up'),dict(v='slowm',t0=26,t1=62,speed=.45,label='Slow: round and round, like a carousel'),dict(v='top',t0=20,t1=96,label='From above: the thin ring is its reach. The two at her far sides are left alone'),dict(v='end',t0=74,t1=118,speed=.7,label='Let go: very dizzy'),dict(v='others',t0=10,t1=108,label='What others see'),dict(v='walk',t0=0,t1=100,label='She can walk on, it stays where she made it'),dict(v='fp',t0=8,t1=114,label='What she sees')]
def draw(seg,t):
    A=F5(); v=seg['v']
    if v=='walk':
        F=A['w']; c=at(F,t)[0]['base'][1]*[1,0,1]; b=at(F,20)[0]['base'][1]*[1,0,1]+[-66,0,6]; o=(b[0],b[2]); cam=orbit((c+b+C5)/2,cam_keys([(0,(96,230,70,16,0,48)),(100,(70,236,74,16,0,48))],t)); s=stage_(t,cam,((c+b+C5)[0]/2,(c+b+C5)[2]/2),near=40); world(s); W=put(s,F,t); tt=t-20+P0; whirlfx(s,b+C5,tt-P0); mobs(s,tt,off=o); reach(s,tt,pt(W,WHEEL),off=o); return shoot(s)
    F=A['a']
    if v=='hero': cam=orbit(C5*.5,cam_keys([(0,(150,190,70,20,0,48)),(50,(128,204,74,22,0,48)),(122,(100,196,66,20,0,48))],t))
    elif v=='slow': cam=orbit((0,0,-20),cam_keys([(24,(-104,140,30,30,0,50)),(50,(-84,150,32,30,0,50))],t))
    elif v=='slowm': cam=orbit(C5,cam_keys([(26,(38,150,46,24,0,46)),(62,(4,150,46,24,0,46))],t))
    elif v=='top': cam=(np.array([0,290.,-36.]),0,80,46)
    elif v=='end': cam=orbit(C5,cam_keys([(74,(30,150,44,24,0,46)),(118,(60,136,34,20,0,46))],t))
    elif v=='others': q=np.array([150,36,-178.]); cam=(q,*aim(q,(-6,28,-58)),52)
    else: cam=eyecam((0,26,0),0,3)
    s=stage_(t,cam,(0,-60),near=8 if v=='fp' else 40); world(s); whirlfx(s,C5,t-P0,fp=v=='fp'); mobs(s,t,near=26 if v=='fp' else 60)
    if v=='fp': R,p=fpdraw(s,A['fp'],t); reach(s,t,fpworld(R,p,WHEEL,(0,26,0))+[0,0,-6]); COST[t]=cost(s); return look(s,*cam)
    if v=='top': s.ring(C5[0],C5[2],AREA,1.6,('W','M0'),keep=.62,wob=0.)
    W=put(s,F,t); reach(s,t,pt(W,WHEEL)); COST[t]=cost(s); return shoot(s)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0]()); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')])
    else: main(sys.modules['__main__'])
