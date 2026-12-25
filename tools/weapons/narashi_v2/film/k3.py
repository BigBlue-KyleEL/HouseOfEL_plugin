"""3 Big Bubble. Held 1.5 s the stream turns into a bubble (radius 0.5 to 1.4 blocks in 1.5 s), let go = tick 0 of big_send. She makes it like the giant-bubble people in a park do: whole body stirring the ring in wider and wider circles."""
from k2 import *
import k2
def stir(t,n,per,a,ph=0.):
    """the ring goes round in circles of size a; hips and shoulders go against it"""
    w=2*np.pi*t/per+ph; return dict(phi=a*1.5*np.sin(w),el=a*1.0*np.cos(w),hx=-a*.085*np.sin(w-.5),hz=.05*a*np.cos(w-.4),side=-a*.22*np.sin(w-.7),twist=a*.45*np.sin(w-.3),up=-.05*a*(1-np.cos(w-.5)),hr=a*.14*np.sin(w-.9),hy=-a*.2*np.sin(w-.6),lean=-a*.12*np.cos(w-.3))
GB=dict(KR,yaw=0,two=1,ls=9.,twist=4,lean=-3,side=0,hx=0,hz=.8,hy=0,hp=-4,hr=0,up=-1.6,fr=(4.6,2.6,0),fl=(-4.4,-2.2,0),ra=(-18,46),phi=0,el=44,roll=0,sl=0)
def big_grow(n=30):
    c=hold(GB,n); t=T(n); a=6+20*S1(t/24); S=stir(t,n,10.,a); 
    for k,v in S.items(): c[k]+=v
    c['lean']-=5*S1(t/26); c['up']-=1.2*S1(t/20); c['bs']=1.1+.22*np.sin(2*np.pi*t/5); c['cr']=36*t/3; return c
def big_hold(n=20):
    """fully grown and heavy: she hangs back against it, arms shaking, still stirring slowly"""
    c=hold(dict(GB,lean=-8,up=-2.8),n); t=T(n); S=stir(t,n,20.,15.)
    for k,v in S.items(): c[k]+=v
    c['el']+=1.4*np.sin(2*np.pi*t/2.5); c['up']+=.25*np.sin(2*np.pi*t/2.5); c['bs']=1.25+.1*np.sin(2*np.pi*t/5); c['cr']=360*t/20; return c
def big_send(n=34):
    """tick 0: the shove. Hips, shoulders, both arms, and a hop after it. Then she shades her eyes to watch it go"""
    return pin(keys(n,{0:dict(GB,lean=-6,up=-2.6,ra=(-18,52),el=56,hz=1.8,bs=1.3,cr=0),1.2:dict(lean=8,hz=-1.,ra=(-16,78),el=30,sl=0),2.6:dict(lean=22,hz=-3.4,up=-.4,ra=(-14,92),el=12,twist=10,fr=(4.2,6.0,0),fl=(-4.0,-5.4,0),hp=-10,bs=.55),4.5:dict(up=1.2,lean=18,el=18,fr=(4.0,6.4,2.6)),7:dict(up=-1.6,lean=9,el=26,ra=(-12,76),bs=.9,fr=(4.0,5.2,0)),
      11:dict(two=.3,lean=0,el=58,phi=20,ra=(10,54),up=-.2,la=(20,70),hp=-6,twist=0,hz=0,roll=0,bs=1.),15:dict(two=0,la=(-22,128),lean=3,up=.35,hp=-10,hy=-6,phi=56,el=78,ra=(30,46),sl=2,fr=(3.4,3.0,0),fl=(-3.2,-2.4,0)),23:dict(la=(-22,128),lean=5,up=.5,hy=6,hp=-10),27:dict(la=(10,60),lean=1,up=0,phi=10,el=66),34:KR}),None,ready(),k1=6)
def big_brace(n=44):
    """BOOM. The wind hits her, arm up, one foot slides back; then a jump with the staff in the air: YES"""
    return pin(keys(n,{0:KR,2:dict(two=.2,yaw=-30,twist=-14,lean=-10,up=-2.4,hz=2.4,hy=30,hp=14,la=(-10,96),ra=(20,40),phi=60,el=52,roll=0,fr=(4.6,6.8,0),fl=(-3.4,-2.6,0),bs=.7),6:dict(two=0,la=(-16,112),lean=-12,hz=3.4,up=-2.6),11:dict(la=(-14,108),lean=-8,hz=3.),
      16:dict(la=(6,70),hp=-4,hy=10,lean=2,up=-1.,hz=1.,yaw=-10,twist=0,el=66),20:dict(up=-3.2,lean=12,hp=6,la=(24,20),ra=(20,52),el=70,phi=30,yaw=0,fr=(3.8,2.,0),fl=(-3.6,-1.6,0)),24:dict(up=5.5,air=1,lean=-8,hp=-22,la=(20,160),ra=(20,152),el=86,phi=0,sl=2,fr=(3.0,5.4,0),fl=(-2.8,-2.4,0),bs=1.4),28:dict(up=5.8,air=1),32:dict(up=-2.6,air=0,lean=8,la=(26,110),ra=(20,100),el=80,fr=(3.8,1.6,0),fl=(-3.4,-1.8,0)),36:dict(up=-.4,lean=0,la=(20,50),ra=(4,54),phi=-50,el=62,sl=0),40:dict(two=.6),n:KR}),ready(),ready(),k0=1,k1=6)
CL=dict(big_grow=(big_grow,0),big_hold=(big_hold,1),big_send=(big_send,0),big_brace=(big_brace,0))
GF=dict(g=(21,-17,-33),rx=-16,rz=-4,ry=152)
def fstir(c,t,per,a): w=2*np.pi*t/per; c['g'][:,0]+=.13*a*np.sin(w); c['g'][:,1]+=.10*a*np.cos(w); c['rz']-=a*.8*np.sin(w); c['rx']+=a*.6*np.cos(w); return c
def fgrow(n=30): c=fpkeys(n,{0:GF}); t=T(n); c=fstir(c,t,10.,6+14*S1(t/24)); c['bs']=1.1+.22*np.sin(2*np.pi*t/5); c['cr']=36*t/3; return c
def fhold_(n=20): c=fpkeys(n,{0:GF}); t=T(n); c=fstir(c,t,20.,12.); c['g'][:,1]+=.25*np.sin(2*np.pi*t/2.5); c['bs']=1.25+.1*np.sin(2*np.pi*t/5); c['cr']=360*t/20; return c
def fsend(n=34): return fppin(fpkeys(n,{0:dict(GF,g=(22,-16,-29),rx=6,bs=1.3),2.6:dict(g=(19.5,-17,-42),rx=-44,rz=0,bs=.55),5:dict(g=(20,-15.5,-41),rx=-36),9:dict(g=(22,-19,-35),rx=-14,rz=-8,bs=1.),20:{},34:{}}),False,True,k1=10)
def fbrace(n=44): return fppin(fpkeys(n,{0:{},2:dict(g=(26,-23,-28),rz=-26,rx=8,bs=.7),8:dict(g=(26.5,-23.5,-28),rz=-28,rx=8),16:dict(g=(24,-22,-32),rz=-10,rx=0),20:dict(g=(24,-26,-32)),25:dict(g=(22.5,-9,-34),rx=-12,rz=-4,bs=1.4),29:dict(g=(22.5,-10,-34)),34:dict(g=(24,-23,-33),bs=1.),44:{}}),True,True,k0=1)
FPC=dict(big_grow=(fgrow,0),big_hold=(fhold_,1),big_send=(fsend,0),big_brace=(fbrace,0))
# ---------------------------------------------------------------- the bubble, with the server's own numbers
RMAX=1.4*16; RMIN=.5*16
def growpos(eye,d,r): d=nrm(d); e=nrm(np.cross(d,[0,1.,0])); return np.asarray(eye,float)+d*(17.6+r)+e*4.8+[0,-3.2,0]
class Big:
    """grows from t0, launched at t1, floats 1.92 units a tick at its target, rises 1.92 with every feed"""
    def __init__(s,eye,d,t0,t1,target,feeds=(),tpop=None,keep=9.):
        s.t0,s.t1=t0,t1; s.eye,s.d=eye,d; s.feeds=sorted(feeds); p=growpos(eye,d,RMAX); P=[p.copy()]; t=t1; last=-99; i=0; s.pop=tpop
        while t<t1+400:
            aim_=np.asarray(target(t),float)+[0,16,0]-p
            while i<len(s.feeds) and s.feeds[i]<=t: p=p+[0,1.92,0]; last=t; i+=1
            if t-last<24: aim_[1]=0
            if tpop is None and np.linalg.norm(np.asarray(target(t))+[0,min(32,max(0,p[1])),0]-p)<RMAX+keep*.6: s.pop=t; break
            if tpop is not None and t>=tpop: break
            p=p+nrm(aim_)*1.92; P.append(p.copy()); t+=1
        s.P=np.array(P)
    def r(s,t): return RMIN+(RMAX-RMIN)*C1((t-s.t0)/30.)
    def pos(s,t):
        if t<s.t1: return growpos(s.eye,s.d,s.r(t))
        x=min(t-s.t1,len(s.P)-1.001); i=int(x); return s.P[i]*(1-x+i)+s.P[i+1]*(x-i)
    def fed(s,t): return sum(1 for f in s.feeds if f<=t)
def wob(t,k=1.): return np.array([1+k*(.035*math.sin(t*.55)+.018*math.sin(t*1.27)),1-k*(.035*math.sin(t*.55)+.012*math.sin(t*1.1)),1+k*(.03*math.sin(t*.55+.8))])
def big(s,B,t,F=None,own=False,yaw=0.,pal='n',d=16,pull=None):
    """the bubble itself with what is inside it: every third feed shows as a small bubble tumbling about in there"""
    if t<B.t0 or t>=(B.pop or 1e9): return
    p=B.pos(t); r=B.r(t); q=wob(t,1.4 if t<B.t1 else 1.); 
    if t>=B.t1: u=t-B.t1; q=q*np.array([1-.22*math.exp(-u/5)*math.cos(u*.8),1+.0*u+.10*math.exp(-u/6)*math.cos(u*.8),1+.26*math.exp(-u/5)*math.cos(u*.8)])
    for f in B.feeds:
        u=t-f
        if 0<=u<9: q=q*(1+.10*math.exp(-u/3)*math.sin(u*1.3+.6))
    if own and t<B.t1+6: k=C1((t-B.t1)/6); bub(s,p,2*r,pal,t,q,Ry(-yaw),al=.8 if k<.5 else 1.,d=d,win=.70 if t<B.t1+3 else .9)
    else: bub(s,p,2*r,pal,t,q,d=d)
    n=min(8,(B.fed(t)+2)//3)
    for i in range(n):
        a=t*.13*(1+.15*(i%3))+i*2.4; b=t*.09+i*1.7; R_=r*.52; o=np.array([math.sin(a)*math.cos(b),math.sin(b)*.9,math.cos(a)*math.cos(b)])*R_; bub(s,p+o,7.2*(.8+.25*(i%3)),pal,t*2+i*3)
    if B.t0<=t<B.t1 and F is not None:                                                    # the film still hangs on the ring: a stretched neck of soap
        W=at(F,t)[0]; a=pt(W,G('staff').rc); b=p+nrm(a-p)*r*.93; k=np.linspace(0,1,5)[:,None]; X=a*(1-k)+b*k; e=nrm(np.cross(b-a,s.eye-a)); w=np.array([10,6.6,5.2,6.6,10.5])*(.55+.45*C1((t-B.t0)/10)); streak(s,X,e,w,pal,3,92)
def gather(s,B,t,seed=0):
    """drops pulled in out of the air while it grows (as today, but bigger and fewer)"""
    if not B.t0<=t<B.t1: return
    p=B.pos(t); r=B.r(t); P_=[];Z=[];C_=[]
    for i in range(int((t-B.t0-9)*1.2),int((t-B.t0)*1.2)+1):
        if i<0: continue
        q=rnd(seed,i,61); u=(t-B.t0-i/1.2)/9
        if 0<=u<1: v=nrm(q.normal(size=3)); P_.append(p+v*(r+26*(1-u**1.6))); Z.append(1.9*(1-.4*u)); C_.append(('AQ','W','K','A','B')[i%5])
    if P_: P_=np.array(P_); P_[:,1]=np.maximum(P_[:,1],.7); cubes(s,P_,Z,C_,Ry(t*9),.8)
def boom(s,p,t,pal='n',R=94.,ground=0.,seed=0,big_=1.):
    """the pop: a white crack, the film in pieces, two hoops of soap, foam rolling out to exactly where it still hurts"""
    if not 0<=t<26: return
    p=np.asarray(p,float)
    if t<2.2: signs(s,[('star',p,faceall(s,p)@Rz(20),6.2*big_*(1 if t<1.2 else .7))])
    popball(s,p,2*RMAX,pal,t,16,seed,1.35,15,.20,swell=1.)
    if 1<=t<12: u=(t-1)/11; k=100*C1((12-t)/6); band(s,p,20+72*(1-(1-u)**2.4),9*(1-u)+2,pal,k,16,.2,t*5); 
    if 1.5<=t<10: u=(t-1.5)/8.5; band(s,p,16+46*(1-(1-u)**2.4),7*(1-u)+1.5,pal,100*C1((10-t)/5),14,.2,-t*6,tilt=Rx(62)@Rz(30))
    if t<14 and p[1]<150: q=np.array([p[0],ground,p[2]]); puffring(s,q,t,R,11,8.5,14,seed,2.5); s.ring(p[0],p[2],max(4,R*(1-(1-C1(t/10))**2.4)),4.,('W','B','K','V'),keep=C1((13-t)/6),wob=2.); s.flat=getattr(s,'flat',0)+1
    crumbs(s,t-1,p,10,8.5,15,pal,2.8,.26,.9,6,seed+3)
def chain_pop(s,p,t,st,seed=0,h=17.):
    """a soaped enemy goes: the foam on it swells for 3 ticks, then everything bursts off it at once"""
    if not 0<=t<16: return
    q=np.asarray(p,float)+[0,h,0]; popball(s,q,(15,20,26)[st-1],'n',t,6,seed,1.25,9,.2,swell=.8); hit(s,q,t,(1.,1.3,1.7)[st-1],seed)
    if t<11: u=t/11; foam(s,[(np.asarray(p,float)+[math.sin(i*2.1+seed)*(5+16*(1-(1-u)**2)),4+7*(i%3)+10*u-14*u*u,-math.cos(i*2.1+seed)*(5+16*(1-(1-u)**2))],(3.4+st*.5)*(1-u**2)) for i in range(2+st)])
def spread_dirs(n):
    """the server's own directions (BubbleRules.spreadDirections, flatten 0.45)"""
    g=math.pi*(3-math.sqrt(5)); o=[]
    for i in range(n): y=(1-(i/max(1,n-1))*2)*.45; r=math.sqrt(1-y*y); o.append(np.array([math.cos(g*i)*r,y,math.sin(g*i)*r]))
    return o
def spread(s,p,t,n,foes_=(),pal='n'):
    """partly fed: everything she fed it flies out all round, 1 block a tick, 10 blocks far"""
    if not 0<=t<17: return
    for i,d in enumerate(spread_dirs(n)):
        a=np.asarray(p,float)+d*RMAX*.9; L=160.
        if d[1]<0: L=min(L,(a[1]-2)/-d[1])
        for f in foes_:
            q=np.asarray(f,float)+[0,16,0]-a; k=q@d
            if k>0 and np.linalg.norm((q-d*k)*[1,.45,1])<9: L=min(L,k)
        h=t*16
        if h<L: bub(s,a+d*h,BD*(1+.1*math.sin(t+i)),pal,t*3+i*5,(.9,.9,1.2),R=along(d)@Rx(90),near=16)
        else: crumbs(s,t-L/16,a+d*L,2,2.,6,pal,1.8,.2,.8,1,i)
# ---------------------------------------------------------------- the film
FOE=[(-20.,-196.,2),(14.,-226.,3),(48.,-190.,2),(-62.,-236.,3),(-118.,-206.,1),(104.,-262.,2),(-40.,-330.,1),(66.,-360.,3)]          # x, z, soap at the end
H0=6.; G0=H0+30; REL=G0+40; TARGET=lambda t:np.array([14.,0,-226+.0*t])
FEED=[REL+22+5*i for i in range(5)]
D0=nrm(np.array([14.,16,-226.])-EYE)
def _build():
    B=Big(EYE,D0,G0,REL,TARGET); fs=[]; sh=[]
    for i,t in enumerate(FEED):
        n=(4,3)[i%2]; p=B.pos(t+4); a=server_line(EYE,p-EYE); d=nrm(p-a); L=np.linalg.norm(p-a)-RMAX+2; sh.append((t,n,a,d,L)); fs+=[t+j+L/SPD for j in range(n)]
    return Big(EYE,D0,G0,REL,TARGET,fs),sh
def _tl3():
    B,sh=_build(); tp=B.pop; e=FEED[-1]+5; C_=[(ready(),0,1),(shot_a(),H0),(gun(),H0+5,1),(big_grow(),G0),(big_hold(),G0+30,1),(big_send(),REL),(over_aim(gun(),12),FEED[0],1),(gun_end(),e),(ready(),e+20,1),(big_brace(),tp+1),(ready(),tp+45,1)]
    FC_=[(fidle(),0,1),(fshot_a(),H0),(fgun(),H0+5,1),(fgrow(),G0),(fhold_(),G0+30,1),(fsend(),REL),(fgun(),FEED[0],1),(fgun_end(),e),(fidle(),e+20,1),(fbrace(),tp+1),(fidle(),tp+45,1)]
    fi=Fight([(H0+5*i,(3,4)[i%2],(1,0,2)[i%3]) for i in range(6)],[(x,z,0.) for x,z,_ in FOE],stop=20); _F.update(B=B,sh=sh,F=solve(seq(C_,tp+70,2)),fp=fpsolve(fseq(FC_,tp+70,2)),fi=fi); return _F
def over_aim(c,up): c={k:v.copy() for k,v in c.items()}; c['el']+=up; c['ra'][:,1]+=up*.8; c['lean']-=up*.5; c['hp']-=up*.6; return c
_F={}
def F_():
    if not _F: _tl3()
    return _F
def SPN(A): return int(round(6+18*min(1,len(A['B'].feeds)/24)))
def foes3(s,t,A,near=40.):
    B=A['B']; tp=B.pop; fi=A['fi']; pp=B.P[-1]; order=np.argsort([math.hypot(x-pp[0],z-pp[2]) for x,z,_ in FOE]); rk={int(k):i for i,k in enumerate(order)}
    for k,(x,z,st) in enumerate(FOE):
        H=[h for h in fi.hits[k] if h<=t]; ht=C1(1-(t-H[-1])/5) if H else 0; p=np.array([x,0,z]); y=math.degrees(math.atan2(-x,z)); dd=math.hypot(x-pp[0],z-pp[2]); c=tp+1+rk[k]//4; b=c+2+rk[k]*1.5; L=zwalk(t,k*2.,.2); h=0.; tl=(0,0); g=1.; stn=st
        if dd<94+8 and t>tp:                                                             # inside the blast: thrown
            u=t-tp; o=nrm([x-pp[0]+.01,0,z-pp[2]]); q=min(1,u/9); p=p+o*30*(1-(1-q)**2); h=30*q*(1-q)*2.2; ht=max(ht,C1(1-(u-3)/7)); L=dizzy(t,C1(u/2),k); tl=(0,0) if u<3 else (-88*C1((u-3)/6),0)
        elif t>c: ht=max(ht,C1(1-(t-c)/6)); L=dizzy(t,C1((t-c)/2)*C1((c+18-t)/6),k) if t<c+18 else L
        if t>c: g=1+.55*C1((t-c)/max(1,b-c)); 
        gone=t>=(tp+24 if dd<102 else 1e9)
        if np.linalg.norm(p+[0,16,0]-s.eye)>near and not gone:
            W=person(s,'grump',(p[0],p[2]),y,t,L,h=h,hurt=ht,tilt=tl)
            if t<b: soap(s,W,stn,t,1.,g)
        if t>=b: chain_pop(s,p+[0,h,0],t-b,st,k)
        if gone: crumbs(s,t-tp-24,p+[0,4,0],8,2.6,12,'w',2.4,.12,1.2,5,k)
SEGS=[dict(v='a',t0=2,t1=REL+20,label='3  Big Bubble',sub='1.5 seconds of stream, then it turns into a bubble'),dict(v='b',t0=REL+16,t1=0,label='3  Big Bubble',sub='feeding it, and the pop'),dict(v='sg',t0=G0-2,t1=G0+32,speed=.45,label='Slow: like the giant-bubble people in a park'),dict(v='ss',t0=REL-3,t1=REL+22,speed=.45,label='Slow: off you go'),
 dict(v='sf',t0=FEED[0],t1=FEED[0]+28,speed=.5,label='Slow: what she feeds it stays inside'),dict(v='sp',t0=0,t1=0,speed=.35,label='Slow: every soaped enemy pops, nearest first'),dict(v='others',t0=REL-14,t1=0,label='What others see'),dict(v='fp',t0=4,t1=REL+26,label='What she sees',sub='it opens in the middle so she can still aim'),dict(v='fp',t0=0,t1=0,label='What she sees',sub='the pop')]
_tp=_build()[0].pop; SEGS[1]['t1']=_tp+48; SEGS[5].update(t0=_tp-2,t1=_tp+22); SEGS[6]['t1']=_tp+40; SEGS[8].update(t0=_tp-26,t1=_tp+44)
def draw(seg,t):
    A=F_(); v=seg['v']; B=A['B']; tp=B.pop; pp=B.P[-1]
    if v=='fp':
        k=sum(math.exp(-(t-q[0])/2.) for q in A['fi'].S if 0<=t-q[0]<9)*.35; dd=B.pos(t)-EYE if REL<t<tp else D0*200; g=S1((t-FEED[0]+6)/8)*S1((tp-t)/8) if t<tp else 0; d=nrm(D0*(1-g)+nrm(dd)*g); yw=math.degrees(math.atan2(d[0],-d[2])); pi_=-math.degrees(math.asin(d[1])); sh=2.6*math.exp(-(t-tp)/4)*math.sin((t-tp)*2.4) if 0<t-tp<16 else 0
        s=stage(t,eyecam(EYE,yw,pi_-k+sh),(0,-150),sky=WARM,near=4); world(s); fpdraw(s,A['fp'],t); L=lambda q:e2w(lanfp(A['fp'],q+1.4),EYE,yw,pi_); A['fi'].draw(s,t,L,fp=True,foes_=False)
        for (t0,n,a,d_,L_) in A['sh']: 
            if t>=t0: shotfx(s,L(t0),a,d_,t-t0,n,int(t0),L_,fp=True,hits=False)
        big(s,B,t,own=True,yaw=yw); foes3(s,t,A); boom(s,pp,t-tp); spread(s,pp,t-tp-1,SPN(A),[(x,0,z) for x,z,_ in FOE]); return look(s,seg,t)
    KA=[(2,(34,120,24,24,20,48)),(G0,(52,134,22,26,20,50)),(G0+34,(76,146,26,30,24,52)),(REL+2,(84,150,26,28,34,52)),(REL+20,(104,166,40,26,60,54))]
    KB=[(REL+16,(104,170,42,26,60,54)),(FEED[0]+20,(128,190,60,34,90,54)),(tp-26,(146,132,58,24,140,54)),(tp,(148,118,56,18,160,54)),(tp+16,(146,118,50,20,130,54)),(tp+48,(110,110,30,24,20,50))]
    K=dict(a=KA,b=KB,sg=[(G0-2,(150,120,44,28,10,48)),(G0+32,(118,140,44,28,20,50))],ss=[(REL-3,(98,120,18,28,26,50)),(REL+22,(82,132,18,28,40,50))]).get(v)
    if K: cam=orbit((0,0,0),cam_keys(K,t))
    elif v=='sf': p=B.pos(t); cam=orbit(p*[1,0,1],(118,96,p[1]+8,p[1],0,46))
    elif v=='sp': cam=orbit((pp[0],0,pp[2]),cam_keys([(tp-2,(150,250,150,10,0,54)),(tp+22,(162,262,150,10,10,54))],t))
    else: c=np.array([150,34,-60.]); f=B.pos(min(t,tp)); g=S1((t-REL)/60); y,p=aim(c,np.array([0,24,0])*(1-g)+(f*[1,.6,1])*g); cam=(c,y,p,62)
    s=stage(t,cam,(0,-150),sky=WARM,near=24); s.shake=1.6*math.exp(-(t-tp)/3.5) if 0<=t-tp<14 else 0; world(s); put(s,A['F'],t); A['fi'].draw(s,t,lambda q:lantern(A['F'],q),foes_=False)
    for (t0,n,a,d_,L_) in A['sh']:
        if t>=t0: shotfx(s,lantern(A['F'],t0+1.4),a,d_,t-t0,n,int(t0),L_,hits=False)
    for i,f in enumerate(B.feeds):
        u=t-f
        if 0<=u<7: q=B.pos(f); n=nrm(EYE-q); crumbs(s,u,q+n*RMAX,3,2.2,8,'w',1.4,.12,.8,1,i); band(s,B.pos(t)+n*(RMAX-1-1.4*u),3+3.2*u,2.2*(1-u/7),'n',100*C1((7-u)/4),10,.2,tilt=along(n))
    gather(s,B,t); big(s,B,t,A['F']); foes3(s,t,A); boom(s,pp,t-tp); spread(s,pp,t-tp-1,SPN(A),[(x,0,z) for x,z,_ in FOE])
    if G0<=t<REL and (t-G0)%20<14: q=(t-G0)%20; s.ring(0,0,8+3.0*q,2.2,('AQ','B'),keep=.7*C1((14-q)/8)); s.flat=getattr(s,'flat',0)+1
    if v=='others': person(s,'friend',(60,-26),30,t,stand(t))
    return shoot(s,seg,t)
if __name__=='__main__': main(sys.modules['__main__'])
