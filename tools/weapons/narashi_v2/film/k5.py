"""5 Bubble Shield (her stream on a friend: +1 a bubble, 8 at most, soaks damage, no fall damage) and the three soap stages on an enemy."""
from k4 import *
import k4
def shield_ok(n=30):
    """the shield is full: she knocks twice on the air, solid, and gives a big nod"""
    return pin(keys(n,{0:KR,4:dict(two=.0,up=-.9,lean=4,la=(10,60),yaw=0,twist=0,hy=0,hp=4,ra=(-4,44),phi=-50,el=66),7:dict(la=(-14,104),lean=-3,up=.4,hp=-6,twist=-10),9:dict(la=(-14,90),lean=4,twist=-14,hp=4),11:dict(la=(-14,106),lean=-1,twist=-9,hp=-4),13:dict(la=(-14,90),lean=4,twist=-14,hp=4),18:dict(la=(6,138),lean=-4,up=.4,hp=-10,hr=8,twist=2,bs=1.25),23:dict(la=(4,132),hp=6,hr=8,bs=1.),26:dict(two=.4,la=(10,80)),30:KR}),ready(),ready(),k0=2)
def look_up(n=20):
    """somebody is falling: she jumps round and throws the staff up at them. Tick 0 is the first shot"""
    return pin(over_aim(keys(n,{0:dict(AIM,ra=(4,84),el=30,lean=-2,up=-2.4,two=0,bs=.45,twist=10),1.5:dict(ra=(-4,96),el=34,lean=2,up=1.,twist=30,bs=.5),4:dict(ra=(-4,92),el=32,up=-1.4,twist=26,bs=1.15),8:dict(AIM,el=32,ra=(-4,92)),20:dict(AIM,el=30,ra=(-4,90))}),22),None,None)
CL=dict(shield_ok=(shield_ok,0),look_up=(look_up,0))
def fok(n=30): return fppin(fpkeys(n,{0:{},7:dict(g=(24,-17,-33)),9:dict(g=(23,-20,-35),rx=-12),11:dict(g=(24,-17,-33),rx=-5),13:dict(g=(23,-20,-35),rx=-12),18:dict(g=(24,-16,-33),rx=-4,rz=-14,bs=1.25),24:dict(g=(24,-18.5,-33),bs=1.),30:{}}))
def flookup(n=20): return fpkeys(n,{0:dict(g=(23,-18,-34),rx=-20,rz=-4,bs=.45),1.5:dict(g=(20,-15.5,-41),rx=-36,rz=0,bs=.5),4:dict(g=(21.5,-17.5,-38),rx=-26,rz=-5,bs=1.15),20:dict(g=(22,-19,-36),rx=-20,bs=1.)})
FPC=dict(shield_ok=(fok,0),look_up=(flookup,0))
# ---------------------------------------------------------------- the shield
@functools.lru_cache(None)
def shieldball(n,fr,d=12,pal='n'):
    """n of 14 pieces of the ball are there; they close round from the front (-Z) to the back"""
    m=Model(f'shield{n}{fr}',128); m.at.seen=_no3(); m.bone('ball',None,(0,0,0)); V=ballvox(d); C_=balltex(V,d,pal,fr,80); dirs=np.array([nrm(v) for v in((0,0,-1),(1,1,-1),(-1,-1,-1),(-1,1,-1),(1,-1,-1),(1,0,0),(0,1,0),(-1,0,0),(0,-1,0),(1,1,1),(-1,-1,1),(-1,1,1),(1,-1,1),(0,0,1))]); own={}
    for v,f in C_: own[(v,f)]=int(np.argmax(dirs@nrm(np.array(v)+.5+np.array(dict(FACES)[f])*.2)))
    m.sheets('ball',{v:1 for v in V},(0,0,0),1/d,lambda v,f:(C_[(v,f)] if own[(v,f)]<n-1 else (*C_[(v,f)][:3],170) if own[(v,f)]==n-1 else None),two=True); return m.ready()
class _no3(dict):
    def __contains__(s,k): return False
SH=1.05*32
class Shield:
    """ev: (tick, +1 or -damage, direction it came from). Same sums as the server"""
    def __init__(s,ev,until=1e9):
        s.ev=sorted(ev,key=lambda e:e[0]); hp=0; s.log=[]; s.end=None
        for t,k,d in s.ev:
            if s.end: break
            hp=min(8,hp+k) if k>0 else max(0,hp+k); s.log.append((t,hp,k,nrm(d)))
            if hp<=0: s.end=t
        if s.end is None: s.end=until
    def hp(s,t): return ([0]+[x[1] for x in s.log if x[0]<=t])[-1]
    def draw(s,sc,c,t,yaw=0.,vel=(0,0,0),land=None,al=1.):
        c=np.asarray(c,float)
        if t>=s.end: popball(sc,c,SH,'n',t-s.end,12,4,1.5,13,.2); crumbs(sc,t-s.end,c,10,5.,12,'n',2.2,.2,.9,8,5) if t-s.end<13 else None; return
        h=s.hp(t)
        if h<=0: return
        n=int(math.ceil(14*h/8)); q=wob(t,1.1); M=np.eye(3); 
        for (tt,hh,k,d) in s.log:
            u=t-tt
            if 0<=u<12:                                                                  # dents where it is hit, bulges where it is fed
                a=(.055 if k>0 else .30)*math.exp(-u/3.2)*math.cos(u*1.15); M=M@(np.eye(3)-a*np.outer(d,d)+a*.45*(np.eye(3)-np.outer(d,d)))
                p=c+d*SH/2*(1-(0 if k>0 else .25*math.exp(-u/3)))
                if u<8: band(sc,p-d*(1+.5*u),2+(1.6 if k>0 else 2.6)*u,2.4*(1-u/8),'n' if k>0 else 'w',100*C1((8-u)/4),10,.2,tilt=along(d))
                if k<0: 
                    if u<3: signs(sc,[('wstar',p+d*2,faceall(sc,p)@Rz(30),(1.5,1.2,.7)[int(u)])])
                    crumbs(sc,u,p,6,3.4,9,'w',1.7,.18,.8,2,int(tt))
        if land is not None and 0<=t-land<22: u=t-land; k=.46*math.exp(-u/4.6)*math.cos(u*.72); M=M@np.diag([1+k*.62,1-k,1+k*.62]); c=c-[0,SH/2*k,0]
        v=np.asarray(vel,float); M=M@np.diag([1-min(.14,abs(v[1])*.006),1+min(.2,abs(v[1])*.009),1-min(.14,abs(v[1])*.006)]); seethru(sc,shieldball(n,int(t/4)%4),M@Ry(-yaw)@np.diag(q)*SH,c,al,.55)
# ---------------------------------------------------------------- what happens
FA=np.array([8.,0,-112.]); SA=[(8,4),(14,3),(20,3)]; HITS=[46.,63.,80.]
GA=[(34.,-190.),(-22.,-204.)]
def _sa():
    ev=[]; sh=[]
    for t,n in SA: p=FA+[0,17,0]; a=server_line(EYE,p-EYE); d=nrm(p-a); L=np.linalg.norm(p-a)-SH/2; sh.append((t,n,a,d,L)); ev+=[(t+j+L/SPD,1,-d) for j in range(n)]
    for i,t in enumerate(HITS): ev.append((t,-3,[(.7,.12,-.7),(-.75,.1,-.65),(.7,.2,-.7)][i]))
    return Shield(ev),sh
FALL=12.; CL_=np.array([-72.,0,-176.]); HT=22*16.
def fally(t):
    """a player's own fall: v = (v - 0.08) * 0.98 blocks a tick"""
    y=HT; v=0.; k=t-FALL
    for i in range(int(max(0,k))): v=(v-.08*16)*.98; y+=v
    if k>0: y+=(k-int(k))*(v-.08*16)*.98
    return max(0.,y),(v if y>0 else 0.)
LAND=next(t for t in np.arange(FALL,FALL+80,.1) if fally(t)[0]<=0)
SB=[(FALL+7,4),(FALL+12,4),(FALL+17,3)]
def bpos5(t): return np.array([CL_[0]+30*S1((t-FALL+4)/14),0,CL_[2]+14*S1((t-FALL+4)/14)])
def _sb():
    ev=[];sh=[]
    for t,n in SB:
        for j in range(n):
            th=t+j+6
            for _ in range(6): p=bpos5(th)+[0,fally(th)[0]+16,0]; a=server_line(EYE,p-EYE); L=np.linalg.norm(p-a)-SH/2; th=t+j+L/SPD
            if j==0: sh.append((t,n,a,nrm(p-a),L))
            ev.append((th,1,-nrm(p-a)))
    return Shield(ev,LAND+60),sh
def _tl5():
    A,sa=_sa(); B,sb=_sb(); a=seq([(ready(),0,1),(shot_a(),8),(shot_b(),14),(shot_c(),20),(shield_ok(),34),(ready(),64,1)],140,1.5); fa=fseq([(fidle(),0,1),(fshot_a(),8),(fshot_b(),14),(fshot_c(),20),(fok(),34),(fidle(),64,1)],140,1.5)
    b=seq([(ready(),0,1),(look_up(),FALL+7),(over_aim(gun(),24),FALL+12,1),(over_aim(gun_end(),0),FALL+22),(shield_ok(),LAND+14),(ready(),LAND+44,1)],LAND+70,1.5); fb=fseq([(fidle(),0,1),(flookup(),FALL+7),(fgun(),FALL+12,1),(fgun_end(),FALL+22),(fok(),LAND+14),(fidle(),LAND+44,1)],LAND+70,1.5)
    _F.update(A=A,sa=sa,B=B,sb=sb,a=solve(a),b=solve(b),fa=fpsolve(fa),fb=fpsolve(fb)); return _F
_F={}
def F_():
    if not _F: _tl5()
    return _F
@functools.lru_cache(None)
def cliff():
    m=Model('cliff',512); m.bone('w',None,(0,0,0)); r=np.random.default_rng(5); st=lambda f,i,j,w,h:jit((126,130,138) if ((i//5)*7+(j//4)*5)%4 else (102,106,116),r.uniform(-.05,.05)); gr=lambda f,i,j,w,h:jit((98,146,72),r.uniform(-.08,.08)) if f=='up' or j<4+(i*7)%3 else jit((122,88,60),r.uniform(-.08,.08)); X,Z=CL_[0],CL_[2]
    m.box('w',(X-88,0,Z-70),(X-10,HT-16,Z+26),st,px=2); m.box('w',(X-88,HT-16,Z-70),(X-8,HT,Z+28),gr,px=1); m.box('w',(X-110,0,Z-96),(X-30,HT*.55,Z+10),st,px=2); m.box('w',(X-10,0,Z-50),(X+8,60,Z+4),st,px=2); return m.ready()
def foesA(s,t,B,near=36.):
    """two grumps take turns knocking on the bubble. The third hit breaks it"""
    if B.end<1e8:
        for i,(x,z) in enumerate(GA):
            e=np.array([FA[0]+(25 if i==0 else -26),FA[2]-24]); a=np.array([x,z]); k=S1((t-4)/36); p=a+(e-a)*k; y=math.degrees(math.atan2(FA[0]-p[0],-(FA[2]-p[1]))); L=zwalk(t,i*2.,1-k*.8); H=[h for j,h in enumerate(HITS) if j%2==i]
            for h in H:
                u=t-h
                if -7<u<9: w=np.interp(u,[-7,-2.5,0,2,9],[86,170,58,62,86]); L=dict(L,rightArm=Rx(w),leftArm=Rx(w-8),waist=Rx(np.interp(u,[-7,-2.5,0,2,9],[-4,12,-22,-16,-4])))
            u=t-HITS[-1]
            bn=0
            if u>10: q=C1((u-10)/8); p=p+nrm(np.r_[p-FA[[0,2]],0])[:2]*34*(1-(1-q)**2); 
            hr=C1(1-(u-10)/6) if u>10 else 0
            if np.linalg.norm([p[0]-s.eye[0],16-s.eye[1],p[1]-s.eye[2]])>near: person(s,'grump',p,y,t,dizzy(t,.6,i) if 10<u<26 else L,hurt=hr); 
            if u>10: hit(s,np.array([p[0],20,p[1]]),u-10,1.2,i)
def friendA(s,t,B,see=True):
    hp=B.hp(t); u=t-HITS[-1]; L=stand(t,1.); L['head']=Rx(-4); y=-6; h=0; hr=0
    if hp>0 and t<B.end:
        k=C1((t-26)/6); hop=abs(math.sin(t*.33)); L=dict(rightArm=Rx(40*k+10*math.sin(t*.33))@Rz(60*k),leftArm=Rx(40*k-10*math.sin(t*.33))@Rz(-60*k),head=Ry(24*math.sin(t*.16))@Rx(-6),waist=Rz(5*math.sin(t*.33)),rightLeg=Rz(5),leftLeg=Rz(-5)); h=1.2+1.6*hop*k
        for x in HITS:
            v=t-x
            if 0<=v<8: L['waist']=Rx(12*math.exp(-v/3)); L['head']=Rx(16*math.exp(-v/3))
    if u>=0: hr=C1(1-u/6); v=C1(u/4)*C1((16-u)/6); L=dict(rightArm=Rx(30+60*v)@Rz(40*v),leftArm=Rx(-20*v)@Rz(-50*v),waist=Rx(16*v),head=Rx(10*v)); h=0
    if 6<=u<22: w=np.interp(u,[6,9,10.5,13,22],[20,190,50,40,6]); L=dict(rightArm=Rx(w),leftArm=Rx(-20),waist=Ry(np.interp(u,[6,9,10.5,22],[0,-30,40,0])),rightLeg=Rx(24),leftLeg=Rx(-20)); 
    if u>=26: k=C1((u-26)/5); L=stand(t); L['rightArm']=Rx(168*k+10*math.sin(t*.7)*k); L['head']=Ry(180*0); y=-6+180*S1((u-24)/6)
    if see: person(s,'friend',FA[[0,2]],y,t,L,h=h,hurt=hr)
    if u>=0 and see: hit(s,FA+[0,20,-8],u,1.,3)
    return h
def friendB(s,t,B,near=0.):
    y,v=fally(t); p=bpos5(t); k=C1((t-B.log[0][0])/5) if B.log else 0; u=t-LAND
    if t<FALL-4: L=walkL(t,.9); yw=70
    elif u<0: w=math.sin(t*1.5); a=1-k; L=dict(rightArm=Rx(60*a+150*k*0+20*w*a+70*k)@Rz(70*a+20*k+18*w*a),leftArm=Rx(60*a-20*w*a+70*k)@Rz(-70*a-20*k-18*w*a),rightLeg=Rx(34*w*a+70*k),leftLeg=Rx(-34*w*a+70*k),head=Rx(26*a-8*k),waist=Rx(18*a-10*k)); yw=100+20*(1-k)*math.sin(t*.4)
    else: q=C1((u-22)/9); L=dict(rightArm=Rx(70-60*q)@Rz(20+90*(1-q)*C1(u/3)),leftArm=Rx(70-60*q)@Rz(-20-90*(1-q)*C1(u/3)),rightLeg=Rx(78*(1-q)),leftLeg=Rx(78*(1-q)),head=Rx(-8)@Rz(10*math.sin(u*.8)*math.exp(-u/8)),waist=Rx(-10*(1-q))); yw=120
    if u>34: c=C1((u-34)/4); L['rightArm']=Rx(160*c+14*math.sin(t*.8)*c); L['leftArm']=Rx(160*c-14*math.sin(t*.8)*c); yw=125
    sit=9*(1-C1((u-22)/9)) if u>=0 else 9*k; bounce=max(0,5*math.exp(-u/7)*math.sin(u*.72)) if u>0 else 0
    h=y-sit+(3 if u>=0 and u<22 else 0)+bounce; 
    if np.linalg.norm(p+[0,y+16,0]-s.eye)>near: person(s,'friend',p[[0,2]],yw,t,L,h=max(h,-9.5),shadow=y<140)
    B.draw(s,p+[0,max(y+16,16),0],t,40,(0,v,0),LAND)
    if 0<=u<14: q=p*[1,0,1]; puffring(s,q,u,40,10,6.,13,3,2.); s.ring(q[0],q[2],10+3.4*u,3,('W','B','LI'),keep=C1((13-u)/7),wob=1.4); s.flat=getattr(s,'flat',0)+1; crumbs(s,u,q+[0,3,0],8,4.5,12,'w',2.,.22,.8,8,2)
SOAPT=[(10,(0,0)),(28,(1,1)),(46,(2,2))]
SEGS=[dict(v='a',t0=4,t1=124,label='5  Bubble Shield',sub='every bubble closes a piece; each hit costs pieces'),dict(v='sa',t0=HITS[1]-5,t1=HITS[1]+13,speed=.35,label='Slow: it dents, the friend does not'),dict(v='sa2',t0=HITS[2]-6,t1=HITS[2]+18,speed=.4,label='Slow: used up'),dict(v='b',t0=0,t1=LAND+54,label='5  Bubble Shield',sub='no fall damage: the bubble takes the landing'),dict(v='sb',t0=LAND-9,t1=LAND+18,speed=.4,label='Slow: the landing'),
 dict(v='soap',t0=0,t1=92,label='The three soap stages',sub='feet, belt, then a foam hat and a foam beard'),dict(v='others',t0=6,t1=104,label='What others see'),dict(v='fpa',t0=2,t1=92,label='What she sees'),dict(v='fpb',t0=FALL-6,t1=LAND+34,label='What she sees',sub='somebody is falling')]
def shots(s,F,L,t,lan,fp=False):
    for (t0,n,a,d,Ln) in L:
        if 0<=t-t0<30: shotfx(s,lan(t0+1.4),a,d,t-t0,n,int(t0),Ln,fp=fp,hits=False)
def draw(seg,t):
    A=F_(); v=seg['v']
    if v[:2]=='fp':
        f=A['f'+v[2]]; 
        if v=='fpa': d=FA+[-2,15,0]-EYE
        else: g=S1((t-FALL)/7); y=fally(t)[0]; d=(bpos5(t)+[0,y+16,0]-EYE)*g+(np.array([-30.,0,-176])*(1-g)); d=nrm(d)
        d=nrm(d); yw=math.degrees(math.atan2(d[0],-d[2])); pi_=-math.degrees(math.asin(d[1])); s=stage(t,eyecam(EYE,yw,pi_),(0,-120),sky=WARM,near=4); world(s); fpdraw(s,f,t)
        def lan(q):
            if v=='fpa': return e2w(lanfp(f,q),EYE,yw,pi_)
            y=fally(q)[0]; e=nrm(bpos5(q)+[0,y+16,0]-EYE); return e2w(lanfp(f,q),EYE,math.degrees(math.atan2(e[0],-e[2])),-math.degrees(math.asin(e[1])))
        shots(s,f,A['s'+v[2]],t,lan,True)
        if v=='fpa': foesA(s,t,A['A'],20); h=friendA(s,t,A['A']); A['A'].draw(s,FA+[0,16+h,0],t,180)
        else: m=cliff(); s.add((*m.geo(m.world({}),s.tex),'far')); friendB(s,t,A['B'])
        return look(s,seg,t)
    if v=='soap':
        P_=np.array([0.,-62.]); s=stage(t,orbit((0,0,0),cam_keys([(0,(28,96,24,17,0,38)),(60,(-22,96,20,18,0,38)),(66,(-14,124,24,18,0,40)),(92,(14,124,22,18,0,40))],t)),(0,0),sky=WARM,near=10); world(s)
        if t<63:
            H=[10,11,12,28,29,30,46,47,48]; n=sum(1 for x in(12,30,48) if t>=x); g=C1((t-[0,12,30,48][n])/5)*(1+.35*math.sin(math.pi*C1((t-[0,12,30,48][n])/7))) if n else 1; ht=max([C1(1-(t-x)/5) for x in H if t>=x] or [0]); w=t*WV*(1.9 if n else 1.); sl=min(1,n)
            L=zwalk(t,0,1.); L['rightLeg']=Rx((24+16*sl)*math.sin(w)); L['leftLeg']=Rx(-(24+16*sl)*math.sin(w)); L['waist']=Rz(3*math.sin(w)+(5+3*n)*sl*math.sin(t*.36))@Rx(-4-3*n*math.sin(t*.27)*sl); L['rightArm']=Rx(86-26*sl*n/2+18*sl*math.sin(t*.5))@Rz(12*n); L['leftArm']=Rx(80-26*sl*n/2-18*sl*math.sin(t*.5))@Rz(-12*n)
            foe(s,(3*sl*math.sin(t*.36),0),0,t,0,ht,n,g,L=L)
            for i,x in enumerate((8,9,10,26,27,28,44,45,46)):
                u=t-x; o=np.array([-40.,20,-86]); e=np.array([(-1,2,0)[i%3]*1.,(14,17,20)[i%3],-5.]); d=nrm(e-o); L_=np.linalg.norm(e-o)
                if 0<=u<L_/SPD: bub(s,o+d*u*SPD,BD,'n',t+i,near=8)
                elif u>0: popball(s,e,BD*1.05,'n',u-L_/SPD,6,i,1.3,6)
        else:
            for k in range(3): foe(s,(34*(k-1)*-1.,0),0,t,k*1.7,0,k+1,1.,walk=.4)
        return shoot(s,seg,t)
    if v in('a','sa','sa2','others'):
        F=A['a']; B=A['A']; K=dict(a=[(4,(150,112,40,26,50,52)),(28,(118,120,28,22,70,50)),(44,(70,118,22,20,104,48)),(84,(46,104,22,18,108,48)),(124,(70,128,28,20,80,50))],sa=[(HITS[1]-5,(36,0,0,0,0,0))]).get(v)
        if v in('sa','sa2'): cam=orbit(FA,cam_keys([(HITS[1]-5,(118,84,24,17,6,46)),(HITS[1]+13,(100,84,22,17,6,46))] if v=='sa' else [(HITS[2]-6,(76,88,22,17,6,48)),(HITS[2]+18,(52,92,22,17,6,48))],t))
        elif v=='others': c=np.array([-128,28,-60.]); y,p=aim(c,(4,16,-84)); cam=(c,y,p,56)
        else: cam=orbit((0,0,0),cam_keys(K,t))
        s=stage(t,cam,(0,-100),sky=WARM,near=20); world(s); put(s,F,t); shots(s,F,A['sa'],t,lambda q:lantern(F,q)); foesA(s,t,B,30); h=friendA(s,t,B); B.draw(s,FA+[0,16+h,0],t,180); return shoot(s,seg,t)
    F=A['b']; y=fally(t)[0]; p=bpos5(t)
    if v=='b': g=S1((t-FALL)/8)*S1((LAND+30-t)/20) ; c=np.array([92.,26+0*t,34.]); e=np.array([-8,20,-40.]); f=p+[0,y*.72+14,0]; k=S1((t-FALL+2)/10); yy,pp=aim(c,e*(1-k)+(e*.38+f*.62)*k); cam=(c,yy,pp,62)
    else: cam=orbit(p*[1,0,1],cam_keys([(LAND-9,(118,104,26,34,0,50)),(LAND+18,(96,92,18,18,0,48))],t))
    s=stage(t,cam,(0,-100),sky=WARM,near=20); world(s); m=cliff(); s.add((*m.geo(m.world({}),s.tex),'far')); put(s,F,t); shots(s,F,A['sb'],t,lambda q:lantern(F,q)); friendB(s,t,A['B']); return shoot(s,seg,t)
if __name__=='__main__': main(sys.modules['__main__'])
