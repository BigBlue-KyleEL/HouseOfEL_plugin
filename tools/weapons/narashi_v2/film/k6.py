"""6 Bubble Lift and the ride. Crouch + hold: tick 0 = the column opens and she sits on her bubble at once. It rises 3.5 blocks a second while she holds, then flies like creative flight (10.9 b/s, sprint x 2, up / down 7.5)."""
from ride import *
SIT=dict(KR,sit=1.,up=1.8,yaw=0,twist=0,side=0,lean=-2,hy=0,hp=0,hr=0,hx=0,hz=-1.2,lp=(82,82),lq=(14,14),two=0,ra=(16,62),phi=20,el=74,roll=0,sl=2.,la=(26,24))
def sits(K,n,**k): return keys(n,{0:K})
def ride_call(n=26):
    """tick 0: crouched, the ring draws a circle over the ground, then the ground pushes back: a bubble comes up and sweeps her off her feet"""
    a=keys(n,{0:dict(KR,up=-4.4,lean=16,hp=6,two=0,ra=(8,60),phi=30,el=24,roll=0,sl=2,la=(20,30),sit=0,lp=(20,20),fr=(4.,1.6,0),fl=(-3.8,-1.6,0),bs=.6),2.5:dict(phi=200,el=16,up=-4.8,lean=18,bs=1.3),4.5:dict(sit=0.,phi=330,el=30),7.5:dict(sit=1,up=3.5,lean=-20,hp=-14,la=(70,110),ra=(52,96),phi=420,el=66,lp=(112,98),lq=(26,26)),
      11:dict(up=-.4,lean=9,hp=8,la=(66,70),ra=(40,70),lp=(76,84)),15:dict(up=2.6,lean=-7,la=(52,60),hp=-6,phi=385,el=76,ra=(24,64),lp=(90,82)),20:dict(up=1.8,lean=-3,la=(34,34),lp=(80,84),lq=(14,14)),26:dict(SIT,phi=380)}); return pin(a,None,ride_up(),k1=5)
def ride_up(n=40):
    """going up: legs swinging, waving the staff at everybody below"""
    c=hold(SIT,n); t=T(n); w=2*np.pi*t/20; c['lp'][:,0]+=16*np.sin(w); c['lp'][:,1]-=16*np.sin(w); c['up']+=.5*np.sin(2*w); c['side']+=5*np.sin(w/1.-.5); c['hr']-=7*np.sin(w-.9); c['la'][:,1]+=8*np.sin(w-.4); c['la'][:,0]+=6*np.cos(w); c['ra'][:,1]+=14*np.sin(w-.6)+20; c['phi']+=26*np.sin(w-.8); c['el']-=8*np.cos(w); c['hp']+=14+6*np.sin(w); c['hy']+=18*np.sin(w/2); c['twist']+=5*np.sin(w-.3); c['bs']=1.+.1*np.sin(2*w); return c
def ride_idle(n=80):
    """hovering: staff across her knees, feet dangling, she pats the bubble and it wobbles"""
    c=hold(dict(SIT,ra=(-2,52),phi=-84,el=16,sl=5,two=1.,ls=9.,lean=2,lp=(78,78),roll=20),n); t=T(n); w=2*np.pi*t/40; c['lp'][:,0]+=13*np.sin(2*w); c['lp'][:,1]+=13*np.sin(2*w+2.2); c['up']+=.55*np.sin(w); c['side']+=2.6*np.sin(w+.5); c['hy']+=26*np.sin(w/2-.2); c['hp']+=6*np.sin(w-.6); c['hr']+=5*np.sin(w/2+.4); c['lean']+=2.4*np.sin(w-.8); c['twist']+=5*np.sin(w/2)
    g=S1((t-46)/5)*S1((72-t)/6); pat=np.sin(np.pi*np.clip((t-50)/18,0,1)*3)**2*(t>50)*(t<68); c['two']=1-g; c['la'][:,0]=46*g+10*(1-g); c['la'][:,1]=26*g+20*(1-g)-13*pat*g; c['side']-=6*g; c['hy']-=26*g; c['hp']+=16*g; c['up']-=.8*pat*g; c['el']+=8*g; return c
def ride_fly(n=20):
    """cruising: leaning in, knees tucked, the staff out ahead like the prow of a ship, one arm trailing"""
    c=hold(dict(SIT,lean=24,hp=-14,lp=(66,66),lq=(66,66),ra=(4,96),phi=0,el=16,roll=90,sl=1.,la=(150,34),twist=12,up=2.2,hz=0.),n); t=T(n); w=2*np.pi*t/20; c['up']+=.5*np.sin(w); c['lean']+=2*np.sin(w-.5); c['lp'][:,0]+=6*np.sin(w); c['lp'][:,1]+=6*np.sin(w+1.4); c['la'][:,1]+=6*np.sin(2*w); c['el']+=2.4*np.sin(w-.9); c['side']+=2*np.sin(w); c['hp']+=2*np.sin(w-1.); c['ra'][:,1]+=2*np.sin(w-.7); return c
def ride_fast(n=10):
    """sprinting: flat like a jockey, both hands on the staff, feet out behind, everything rattling"""
    c=hold(dict(SIT,lean=70,hp=-54,lp=(-80,-76),lq=(-8,-8),ra=(-8,150),two=1.,ls=9.,phi=0,el=6,roll=90,sl=0.,twist=4,up=4.,hz=3.),n); t=T(n); w=2*np.pi*t/10; c['up']+=.35*np.sin(2*w); c['lean']+=1.4*np.sin(2*w-.6); c['lp'][:,0]+=8*np.sin(2*w); c['lp'][:,1]-=8*np.sin(2*w); c['side']+=2.4*np.sin(w); c['el']+=1.8*np.sin(2*w-1.); c['hr']+=3*np.sin(w-.6); return c
def ride_turn(sg,n=20):
    """leaning into the turn like on a bicycle, the free arm out over the outside"""
    c=ride_fly(n); c['side']+=-sg*20; c['hr']+=sg*16; c['hy']+=sg*26; c['twist']+=-sg*4+4; c['phi']+=sg*26; c['hx']+=sg*1.4; c['lp'][:,0]+=-sg*9; c['lp'][:,1]+=sg*9
    c['la'][:,0]=(96 if sg>0 else 60)+0*T(n); c['la'][:,1]=(92 if sg>0 else 40)+5*np.sin(4*np.pi*T(n)/20); return c
def ride_left(): return ride_turn(-1)
def ride_right(): return ride_turn(1)
def ride_dive(n=20):
    """down: feet up in the air, staff pointing at the ground, mouth open"""
    c=ride_fly(n); t=T(n); w=2*np.pi*t/20; c['lean']+=52; c['el']-=46; c['ra'][:,1]+=14; c['hp']-=22; c['lq'][:]=-6; c['lp'][:,0]=-104+8*np.sin(3*w); c['lp'][:,1]=-92-8*np.sin(3*w); c['hz']+=3.; c['up']+=1.; c['la'][:,0]=70; c['la'][:,1]=118+10*np.sin(3*w); c['up']+=1.6; return c
def ride_climb(n=20):
    """up: hanging back, pulling the staff like reins"""
    c=ride_fly(n); t=T(n); w=2*np.pi*t/20; c['lean']-=44; c['el']+=46; c['ra'][:,1]+=14; c['hp']-=2; c['lq'][:]=20; c['lp'][:,0]=96+6*np.sin(w); c['lp'][:,1]=90-6*np.sin(w); c['two']=1.+0*t; c['ls']=9.+0*t; c['up']-=.6; return c
def ride_hop(n=26):
    """tap crouch: pop! It throws her up, one somersault, and the staff opens as a parasol"""
    a=keys(n,{0:dict(SIT,ra=(10,66),lean=8,up=0.,lp=(92,92)),2.5:dict(up=1.5,lean=-10,ra=(20,130),la=(30,140),lp=(40,40),sit=1.),5:dict(sit=1.,lp=(70,70),lean=20,hp=10,pit=0),16:dict(pit=-360,lp=(88,88),lean=24,hp=8,ra=(14,110),la=(50,70)),20:dict(pit=-360,lp=(20,8),lean=0,ra=(10,164),phi=0,el=84,roll=0,sl=2,la=(40,90)),26:PAR}); a['pit'][-1]=0; a['pit']=np.where(T(n)>16.2,a['pit']+360,a['pit']); return pin(a,None,ride_float(),k1=4)
PAR=dict(SIT,ra=(8,166),phi=0,el=82,roll=0,sl=2.,la=(36,58),lp=(14,4),lq=(6,6),lean=2,hp=10,up=0.)
def ride_float(n=40):
    """floating down under the staff, swinging like on a parachute"""
    c=hold(PAR,n); t=T(n); w=2*np.pi*t/40; c['bank']+=7*np.sin(w); c['lp'][:,0]+=16*np.sin(2*w-.6); c['lp'][:,1]-=16*np.sin(2*w-.6); c['la'][:,1]+=16*np.sin(2*w-.2); c['hy']+=22*np.sin(w-.6); c['hp']+=8*np.sin(2*w); c['phi']+=30*np.sin(w); c['el']-=5; c['twist']+=8*np.sin(w-.4); return c
def ride_land(n=20):
    """feet down, knees soft, staff on the shoulder: again!"""
    return pin(keys(n,{0:dict(PAR,sit=0,lp=(14,4),up=0),2:dict(sit=0,up=-4.2,lean=14,hp=6,ra=(16,110),la=(40,50),phi=20,el=74,fr=(3.8,2.4,0),fl=(-3.6,-2.,0)),7:dict(up=.6,lean=-5,hp=-10,ra=(8,50),phi=-60,el=62,la=(24,120),sl=0),12:dict(up=-.3,la=(20,70),two=.3,lean=0,hp=0),20:KR}),None,ready())
# ---------------------------------------------------------------- the flight, tick by tick like BubbleRide.java
R0=14.; RT=R0+68; GO=RT+34
KEYS=[(RT+1,0,0,0.,1,False),(RT+9,0,0,0.,0,False),(GO,1,0,0.,0,False),(GO+26,1,0,3.4,0,False),(GO+64,1,0,-3.8,0,False),(GO+92,1,0,-1.2,1,False),(GO+110,1,0,0.,-1,False),(GO+128,1,0,2.6,0,True),(GO+186,1,0,1.,0,False),(GO+196,0,0,0.,0,False)]          # tick, forward, left, degrees of turn a tick, climb, sprint
HOP=GO+214; 
class Flight:
    def __init__(s,end=600):
        x=np.array([0.,1.6,0.]); v=np.zeros(3); h=0.; s.X=[];s.V=[];s.H=[];s.C=[]; s.land=None
        for t in range(int(end)):
            k=[q for q in KEYS if q[0]<=t]; k=k[-1] if k else None; c='stand' if t<R0 else 'up' if t<RT else 'idle'
            if R0<=t<RT: v=np.array([0,min(2.8,193.6-x[1]),0.])
            elif t<HOP:
                if k: tr=k[3]; h+=tr*S1((t-k[0])/8); f=np.array([math.sin(h*D),0,-math.cos(h*D)])*k[1]*8.72*(2 if k[5] else 1); v=np.array([v[0]*.91+f[0]*.09,v[1]*.6+k[4]*6.*.4,v[2]*.91+f[2]*.09]); c='climb' if k[4]>0 else 'dive' if k[4]<0 else 'fast' if k[5] else 'left' if k[3]<-2 else 'right' if k[3]>2 else 'fly' if k[1] else 'idle'
                else: v=np.zeros(3)
            else:                                                             # off the bubble: slow falling, v = (v - 0.01) * 0.98
                if t==int(HOP): v=np.array([v[0]*.4,4.4,v[2]*.4])
                v=np.array([v[0]*.91,(v[1]-.16)*.98,v[2]*.91]); c='float'
                if x[1]+v[1]<=0 and s.land is None: s.land=t
                if s.land is not None: v=np.zeros(3); x[1]=0.; c='land'
            s.X.append(x.copy()); s.V.append(v.copy()); s.H.append(h); s.C.append(c); x=x+v
        s.X=np.array(s.X);s.V=np.array(s.V);s.H=np.array(s.H)
    def at(s,t): t=min(max(t,0),len(s.X)-1.001); i=int(t); f=t-i; g=lambda a:a[i]*(1-f)+a[i+1]*f; return g(s.X),g(s.V),g(s.H)
CL=dict(ride_call=(ride_call,0),ride_up=(ride_up,1),ride_idle=(ride_idle,1),ride_fly=(ride_fly,1),ride_fast=(ride_fast,1),ride_left=(ride_left,1),ride_right=(ride_right,1),ride_dive=(ride_dive,1),ride_climb=(ride_climb,1),ride_hop=(ride_hop,0),ride_float=(ride_float,1),ride_land=(ride_land,0))
FB=dict(g=(23.5,-20.,-33.),rx=-10,rz=-12)
def fb(d,n,per,a=1.): c=fpkeys(n,{0:dict(FB,**d)}); w=2*np.pi*T(n)/per; c['g'][:,1]+=.8*a*np.sin(w); c['g'][:,0]+=.6*a*np.sin(w-1); c['rz']+=2.4*a*np.sin(w-.6); c['rx']+=2*a*np.sin(w-1.1); return c
FPC=dict(ride_call=(lambda:fpkeys(26,{0:dict(g=(22,-25,-32),rx=-40,rz=-20,bs=.6),3:dict(g=(18,-26,-34),rx=-52,rz=6,bs=1.3),7:dict(g=(25,-14,-32),rx=6,rz=-24),11:dict(g=(24,-24,-32),rx=-8),15:dict(g=(23.5,-17,-33)),26:dict(FB,bs=1.)}),0),ride_up=(lambda:fb({},40,20,1.6),1),ride_idle=(lambda:fb(dict(rz=-26,g=(24,-22,-33)),80,40,.8),1),ride_fly=(lambda:fb(dict(rx=-46,g=(22.5,-18.5,-38),rz=-6),20,20),1),ride_fast=(lambda:fb(dict(rx=-60,g=(21.5,-17.5,-41),rz=-3),10,5,.6),1),
 ride_left=(lambda:fb(dict(rx=-46,g=(23.5,-19,-38),rz=10),20,20),1),ride_right=(lambda:fb(dict(rx=-46,g=(23,-18,-38),rz=-24),20,20),1),ride_dive=(lambda:fb(dict(rx=-70,g=(22,-21,-38),rz=-6),20,20),1),ride_climb=(lambda:fb(dict(rx=-14,g=(23,-15,-35),rz=-8),20,20),1),
 ride_hop=(lambda:fpkeys(26,{0:FB,2.5:dict(g=(24,-26,-32),rx=4),6:dict(g=(24,-12,-33),rx=-20),16:dict(g=(24,-6,-33),rx=0,rz=-8),26:dict(g=(24,-2,-34),rx=0,rz=-6)}),0),ride_float=(lambda:fb(dict(g=(24,-2,-34),rx=0,rz=-6),40,40,1.4),1),ride_land=(lambda:fppin(fpkeys(20,{0:dict(g=(24,-2,-34),rx=0,rz=-6),3:dict(g=(24,-24,-32)),8:dict(g=(23.5,-18,-33)),20:{}}),False,True),0))
SH_=np.array([[-16.,10.],[15.,14.],[2.,-20.]])                                                # where the friends stand in the column
def _tl6():
    f=Flight(HOP+320); L=[(ready(),0,1)]; FL=[(fidle(),0,1)]; last='stand'; M=dict(up=ride_up,idle=ride_idle,fly=ride_fly,fast=ride_fast,left=ride_left,right=ride_right,dive=ride_dive,climb=ride_climb,float=ride_float)
    for t,c in enumerate(f.C):
        if c==last: continue
        if last=='stand': L.append((ride_call(),t)); FL.append((FPC['ride_call'][0](),t)); L.append((ride_up(),t+24,1)); FL.append((FPC['ride_up'][0](),t+24,1))
        elif c=='float': L.append((ride_hop(),t)); FL.append((FPC['ride_hop'][0](),t)); L.append((ride_float(),t+24,1)); FL.append((FPC['ride_float'][0](),t+24,1))
        elif c=='land': L.append((ride_land(),t)); FL.append((FPC['ride_land'][0](),t)); L.append((ready(),t+20,1)); FL.append((fidle(),t+20,1))
        else: L.append((M[c](),t,1)); FL.append((FPC['ride_'+c][0](),t,1))
        last=c
    end=len(f.X)-2; a=seq(L,end,6); n=len(a['yaw']); ts=np.arange(n)/SR; X=np.array([f.at(q)[0] for q in ts]); H=np.array([f.at(q)[2] for q in ts]); V=np.array([f.at(q)[1] for q in ts]); st=np.clip(a['sit'],0,1); lf=ts>=f.land
    a['wx']=X[:,0]; a['wz']=X[:,2]; a['wy']=np.where(ts<R0,0,(X[:,1]-10.5)*st); a['wy']=np.where(ts>=HOP,X[:,1]-10.5+10.5*S1((ts-HOP-4)/12),a['wy']); a['wy']=np.where(lf,0,a['wy']); a['wyaw']=-H; sp=np.hypot(V[:,0],V[:,2])
    e=np.where((ts>f.land-9)&(ts<f.land),(ts-f.land+9)/9,0)*0; F=solve(a); _F.update(f=f,F=F,fp=fpsolve(fseq(FL,end,6))); return _F
_F={}
def F_():
    if not _F: _tl6()
    return _F
def mvloc(v,h): return Ry(h)@v
def friends6(s,t,only=None,near=20.):
    """three friends step into the column, float up on their backs like in a lazy river, then stand and jump on the raft, and sink down softly when it melts"""
    pr=[]
    for i,(x,z) in enumerate(SH_):
        if only is not None and i not in only: continue
        t0=R0+16+i*9; top=CH; x0=np.array([[-70.,34.],[66.,50.],[30.,-78.]][i]); u=t-t0; yw=0.; h=0.; hr=None
        if u<0: k=S1((t-4-i*4)/(t0-4-i*4)); p=x0+(np.array([x,z])-x0)*k; L=walkL(t,1.3) if .02<k<.98 else stand(t,i); yw=math.degrees(math.atan2(-(x0[0]-x)*-1*-1,(x0[1]-z))) ; tl=(0,0)
        elif t<RT+14:                                                       # rising 3.2 units a tick, at the top hovering
            h=min(top,3.2*u); a=u*.05+i*2; p=np.array([x+3*math.sin(a),z+3*math.cos(a)]); k=C1(u/14)*C1((top+10-3.2*u)/40+.0) if h<top else 0; yw=i*100+u*2.2; w=math.sin(t*.22+i)
            if i==0: L=dict(rightArm=Rx(196)@Rz(20),leftArm=Rx(196)@Rz(-20),rightLeg=Rx(18+8*w),leftLeg=Rx(6-8*w),head=Rx(16)); tl=(78*k,6*w)
            elif i==1: L=dict(rightArm=Rx(30*w)@Rz(100+14*w),leftArm=Rx(-30*w)@Rz(-100-14*w),rightLeg=Rx(30*w),leftLeg=Rx(-30*w),head=Rx(20)@Ry(20*w)); tl=(-24*k+8*w,10*w)
            else: L=dict(rightArm=Rx(60+20*w),leftArm=Rx(60-20*w),rightLeg=Rx(96),leftLeg=Rx(96),head=Rx(-10+16*w)); tl=(8*w,8*w)
        elif t<RAFTEND:
            v=t-RT-14; h=top; q=[(-30.,16.),(26.,30.),(10.,-34.)][i]; k=S1(v/18); p=np.array([x,z])*(1-k)+np.array(q)*k; yw=i*120+30+v*(1.4 if i==1 else 0); L=stand(t,i); tl=(0,0)
            if v>14:
                j=((v+i*5)%16)/16; hh=(17,0,12)[i]*4*j*(1-j); h=top+hh; w=math.sin(v*.5+i)
                if i==1: L=walkL(t,1.4); a=v*.055; p=np.array([math.cos(a)*32,math.sin(a)*32]); yw=math.degrees(a)+180
                else: L=dict(rightArm=Rx(20)@Rz(100+40*w),leftArm=Rx(20)@Rz(-100-40*w),rightLeg=Rx(20*(hh>2)),leftLeg=Rx(-16*(hh>2)),head=Rx(-8)); pr.append((p[0],p[1],3.4*math.exp(-j*16/3.)))
        else:
            v=t-RAFTEND; h=max(0,top-slowfall(v)); p=np.array([(-30.,16.),(26.,30.),(10.,-34.)][i]); w=math.sin(t*.2+i); L=dict(rightArm=Rx(10)@Rz(120+16*w),leftArm=Rx(10)@Rz(-120-16*w),rightLeg=Rx(16*w),leftLeg=Rx(-16*w),head=Rx(8*w)) if h>0 else stand(t,i); yw=i*120+30+v; tl=(0,6*w) if h>0 else (0,0)
        if np.linalg.norm(np.array([p[0],h+16,p[1]])-s.eye)<near: continue
        m=G('friend'); R=Ry(-yw)@Rx(tl[0])@Rz(tl[1]); pv=np.array([0,16.,0]); g=m.geo(m.world({k:(v_,np.zeros(3)) for k,v_ in L.items()},(R,np.array([p[0],h+(1.6*math.sin(t*.2+i) if tl[0] else 0),p[1]])+(pv-R@pv))),s.tex); s.add((*g,'mob')); s.shadow(g[0]) if h<150 else None
    return pr
def slowfall(n):
    y=0;v=0
    for _ in range(int(max(0,n))): v=(v+.16)*.98; y+=v
    return y
RAFTEND=RT+14+100+0.
def lift(s,t,near=30.):
    if t<R0 or t>RAFTEND+20: return
    column(s,(0,0,0),t,S1((t-R0)/9),S1((t-RAFTEND)/14),near=near)
def floor6(s,t,pr):
    if t<RT+10 or t>RAFTEND+14: return
    k=S1((t-RT-10)/6)*(1+.12*math.sin(math.pi*C1((t-RT-12)/8))); q=t-RAFTEND
    if q<3: raft(s,(0,CH,0),t,k,pr)
    if q>0: r=rnd(3,8); softfoam(s,[(np.array([math.sin(i*.45)*46*(.4+.6*((i*.618)%1)),CH-3-.5*q-.09*q*q*(1+(i%3)*.3),-math.cos(i*.45)*46*(.4+.6*((i*.618)%1))]),(11,8,9.5)[i%3]*C1((14-q)/8)) for i in range(14)])
def wake6(s,A,t):
    """small foam bubbles left behind on the way, more the faster she is"""
    f=A['f']
    for i in range(int(t-20),int(t)+1):
        if i<GO or i>=HOP or i%3: continue
        X,V,_=f.at(i); sp=np.linalg.norm(V)
        if sp<2.5: continue
        u=t-i; r=rnd(i,5); p=X+[r.uniform(-9,9),-12+r.uniform(-7,7),r.uniform(-9,9)]-V*1.2+[0,.18*u,0]; bub(s,p,(4.4+3.2*r.uniform())*C1(u/2+.4)*C1((20-u)/6+.2),'w',t+i,al=1.3,near=14)
def riding(s,A,t,own=False):
    f=A['f']; X,V,H=f.at(t)
    if R0<=t<HOP:
        u=t-R0; g=min(1,.15+u/9.); at_=X+[0,0 if u>12 else -4*(1-u/12),0]; x=A['F']; i=int(min(t*SR,x['n']-1)); ride(s,at_,t,u,mvloc(V,0),H,g)
        if u<14: foam(s,[(np.array([math.sin(i*.9)*(9+u*.9),1.6+1.5*math.sin(u*.5+i),-math.cos(i*.9)*(9+u*.9)]),6*C1(u/3)*C1((14-u)/6)) for i in range(7)])
        for e in(38,):
            pass
    elif HOP<=t<HOP+23: Y,_,_=f.at(HOP-1); ridepop(s,Y+[0,-10.5,0],t-HOP,2)
SEGS=[dict(v='a',t0=4,t1=RT+30,label='6  Bubble Lift',sub='crouch + hold: the column opens and a bubble picks her up'),dict(v='b',t0=GO-6,t1=HOP+44,label='6  The ride',sub='fly, turn, climb, dive, speed up, hop off'),dict(v='land',t0=0,t1=0,label='6  The ride',sub='down under the staff'),dict(v='raft',t0=RT+6,t1=RT+76,label='Friends on the raft',sub='7 seconds, 7 x 7 blocks'),dict(v='sc',t0=R0-2,t1=R0+20,speed=.4,label='Slow: the ground pushes back'),dict(v='sp',t0=RT+4,t1=RT+34,speed=1.,label='Hovering'),dict(v='sh',t0=HOP-4,t1=HOP+24,speed=.45,label='Slow: pop, somersault, parasol'),dict(v='others',t0=R0-4,t1=RT+4,speed=1.4,label='What others see',sub='a little faster'),dict(v='fp',t0=R0-6,t1=R0+44,label='What she sees',sub='going up'),dict(v='fp',t0=GO+4,t1=HOP+22,label='What she sees',sub='flying')]
_l=Flight(HOP+320).land; SEGS[2].update(t0=_l-26,t1=_l+26)
def draw(seg,t):
    A=F_(); v=seg['v']; f=A['f']; F=A['F']; X,V,H=f.at(t)
    if v=='fp':
        e=X+[0,16.8,0] if t>=R0+6 else np.array([0,25.9-4*C1((t-R0+4)/4)+(X[1]+16.8-25.9)*S1((t-R0)/6),0]); Hs=np.mean([f.at(t-q)[2] for q in(0,2,4)]); pi_=np.interp(t,[R0-6,R0,R0+14,R0+40,GO,GO+91,GO+97,GO+108,GO+115,GO+126,GO+134,HOP,HOP+10],[18,24,8,20,6,4,-22,-20,30,26,6,8,14]); s=stage(t,eyecam(e,Hs,pi_),X[[0,2]],sky=WARM,near=5); world6(s,X); lift(s,t,24); pr=friends6(s,t,near=22); floor6(s,t,pr); riding(s,A,t,True); wake6(s,A,t); fpdraw(s,A['fp'],t); return look(s,seg,t)
    if v=='a': 
        g=S1((t-R0-6)/40); cam=orbit((0,X[1]*g,0),cam_keys([(4,(-30,120,26,20,0,46)),(R0+12,(-34,126,22,22,0,48)),(R0+44,(-46,150,34,8,0,54)),(RT,(-62,160,46,2,0,54)),(RT+30,(-84,120,24,12,0,50))],t)); c=cam
    elif v=='b':
        Hs=np.mean([f.at(t-q)[2] for q in range(0,14,2)]); Xs=np.mean([f.at(t-q)[0] for q in range(0,5)],0); K=cam_keys([(GO-6,(-60,110,14,8,0,50)),(GO+20,(-104,104,16,8,10,50)),(GO+44,(-150,110,26,8,16,52)),(GO+76,(-206,108,24,8,14,52)),(GO+100,(-258,112,4,8,10,52)),(GO+120,(-296,118,20,4,0,54)),(GO+150,(-338,104,12,6,-10,56)),(GO+186,(-398,106,14,8,0,54)),(HOP,(-446,104,8,12,0,50)),(HOP+44,(-440,116,4,10,0,50))],t); cam=orbit(Xs,K,Hs)
    elif v=='land': cam=orbit((X[0],X[1]*.75,X[2]),cam_keys([(_l-26,(-20,150,24,34,0,50)),(_l+26,(-10,104,20,22,0,44))],t),H)
    elif v=='raft': cam=orbit((0,CH,0),cam_keys([(RT+6,(24,190,70,8,0,52)),(RT+76,(-40,176,54,10,0,50))],t))
    elif v=='sc': cam=orbit((0,0,0),cam_keys([(R0-2,(-28,92,16,16,0,46)),(R0+20,(-12,108,14,34,0,48))],t))
    elif v=='sp': cam=orbit(X,cam_keys([(RT+4,(-26,84,10,6,0,46)),(RT+34,(14,84,14,6,0,46))],t))
    elif v=='sh': Y=f.at(HOP)[0]; cam=orbit(Y+(X-Y)*.7,cam_keys([(HOP-4,(-96,104,6,6,0,50)),(HOP+24,(-80,112,2,8,0,50))],t),H)
    else: c=np.array([150.,22,128.]); y,p=aim(c,np.array([0,max(26,X[1]*.62),0])); cam=(c,y,p,56)
    s=stage(t,cam,X[[0,2]] if v in('b','sh','land') else (0,0),sky=WARM,near=20); world6(s,X); lift(s,t); pr=friends6(s,t); floor6(s,t,pr); put(s,F,t); riding(s,A,t); wake6(s,A,t); return shoot(s,seg,t)
def world6(s,X):
    world(s)
    if abs(X[0])>420 or abs(X[2])>420:                                                    # more country further out
        for i in(-1,0,1):
            for j in(-1,0,1):
                k=(int(round(X[0]/1100))+i,int(round(X[2]/1100))+j)
                if k!=(0,0): m=_wm(); s.add((*m.geo(m.world({},(np.eye(3),np.array([k[0]*1100.,0,k[1]*1100.]))),s.tex,0.),'far'))
def _wm():
    import cast
    return cast._w[(False,None)]
if __name__=='__main__': main(sys.modules['__main__'])
