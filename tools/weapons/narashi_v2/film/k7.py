"""7 Bubble Carry (friendly animals circle around her) and Bubble Trap (a fully soaped enemy floats, 3 seconds)."""
from k5 import *
import k1
from k6 import slowfall
def carry_reel(n=20):
    """got it! tick 0 = the bubble closes. She pulls the staff back like a fishing rod and the catch comes flying in"""
    return pin(keys(n,{0:dict(AIM,el=12),2.5:dict(ra=(0,96),el=20,lean=9,twist=24,up=-1.6),6:dict(ra=(14,120),el=96,phi=-4,lean=-14,up=.4,twist=-6,hp=-8,la=(70,70),bs=1.3,roll=20,fr=(3.6,3.,0),fl=(-3.6,-3.4,0)),9:dict(el=88,lean=-10,up=-.6),13:dict(ra=(40,84),phi=30,el=78,lean=-3,up=.3,la=(24,40),bs=1.,roll=0),20:CAR}),None,carry_idle(),k1=4)
CAR=dict(KR,ra=(52,72),phi=50,el=76,roll=0,sl=3.,two=0,la=(30,40),lean=-1,twist=0,hy=0,hp=-4,hr=0,up=-.4,fr=(3.4,1.2,0),fl=(-3.2,-1.2,0))
def carry_idle(n=80):
    """the roundabout: the staff is the pole in the middle, she sways to a tune, looks after whoever floats past and conducts with a finger"""
    c=hold(CAR,n); t=T(n); w=2*np.pi*t/20; h=2*np.pi*t/40; c['side']+=5*np.sin(h); c['hx']+=1.*np.sin(h); c['up']-=.6*(1-np.cos(w))/2; c['hr']-=8*np.sin(h-.5); c['twist']+=8*np.sin(h-.3); c['ra'][:,1]+=9*np.sin(w-.4); c['phi']+=16*np.sin(h-.6); c['el']-=5*(1-np.cos(h-.5)); c['hy']+=34*np.sin(2*np.pi*t/80); c['hp']-=5*np.cos(h)
    c['la'][:,1]=78+22*np.sin(w-.6); c['la'][:,0]=34+20*np.sin(h-.5); c['bs']=1+.1*np.sin(w); c['cr']=360*t/80; return c
def carry_wave(n=30):
    """bye bye! tick 0 = the last pop"""
    return pin(keys(n,{0:dict(CAR,la=(40,70)),4:dict(up=-1.4,lean=8,la=(20,40),hp=6),8:dict(up=.8,lean=-7,la=(30,158),hp=-10,hr=8,side=6,two=0),12:dict(la=(4,150),side=2,hr=2),16:dict(la=(34,156),side=6,hr=9),20:dict(la=(4,150),side=2,hr=2),24:dict(la=(26,120),up=0,lean=0,hp=0),30:KR}),None,ready(),k1=5)
def trap_laugh(n=52):
    """the enemy hangs in the air: she points the staff at him, doubles over, slaps her knee, wipes a tear"""
    a=keys(n,{0:dict(AIM,el=14),4:dict(AIM,ra=(-6,100),el=26,lean=-6,up=.5,hp=-14,twist=16,la=(20,20)),9:dict(ra=(-6,96),el=22,lean=-10,hp=-20),14:dict(ra=(10,58),el=60,phi=20,lean=34,up=-3.2,hp=14,la=(-6,46),twist=0,fr=(4.2,1.6,0),fl=(-4.2,-1.,0)),17:dict(la=(-4,20),lean=38),20:dict(la=(-6,56),lean=32,up=-2.6),23:dict(la=(-4,20),lean=38,up=-3.4),26:dict(la=(-6,56),lean=32,up=-2.6),29:dict(la=(-4,22),lean=36),35:dict(lean=-8,up=.3,hp=-16,ra=(10,48),el=64,la=(-20,130),hy=8),40:dict(la=(-6,136),hp=-8,hy=-6),44:dict(la=(0,60),lean=0,hp=0,hy=0),52:KR})
    t=T(n); a['up']+=.5*np.sin(2*np.pi*t/3.4)*C1((t-13)/3)*C1((38-t)/4); return pin(a,None,ready(),k1=6)
CL=dict(carry_reel=(carry_reel,0),carry_idle=(carry_idle,1),carry_wave=(carry_wave,0),trap_laugh=(trap_laugh,0))
FC_=dict(g=(24,-15.5,-34),rx=2,rz=-6,ry=152)
def fci(n=80): c=fpkeys(n,{0:FC_}); t=T(n); w=2*np.pi*t/40; c['g'][:,1]+=1.*np.sin(2*w); c['g'][:,0]+=1.2*np.sin(w); c['rz']-=6*np.sin(w-.4); c['cr']=360*t/80; return c
FPC=dict(carry_reel=(lambda:fpkeys(20,{0:dict(g=(21,-18,-38),rx=-26),2.5:dict(g=(20.5,-18,-41),rx=-34),6:dict(g=(24,-10,-30),rx=30,bs=1.3),9:dict(g=(24,-12,-31),rx=24),13:dict(g=(24,-16,-34),rx=0,bs=1.),20:FC_}),0),carry_idle=(fci,1),carry_wave=(lambda:fppin(fpkeys(30,{0:FC_,5:dict(g=(24,-24,-32)),9:dict(g=(24,-13,-34),rx=-8),16:dict(g=(24,-16,-34)),30:{}}),False,True),0),
 trap_laugh=(lambda:fppin(fpkeys(52,{0:dict(g=(21,-18,-38),rx=-26),4:dict(g=(20.5,-13,-40),rx=-30),9:dict(g=(20.5,-14,-40),rx=-28),15:dict(g=(24,-23,-33),rz=-18,rx=0),18:dict(g=(24,-21,-33)),21:dict(g=(24,-24,-33)),24:dict(g=(24,-21,-33)),27:dict(g=(24,-24,-33)),36:dict(g=(23.5,-17,-33),rz=-6),52:{}}),False,True),0))
# ---------------------------------------------------------------- the circle, with the sums of BubbleCarry.java
RAD=4.5                                                                        # blocks from her, was 1.5 (Kyle 2026-12-24)
KIND=dict(sheep=dict(hh=20.8,D=27.),hen=dict(hh=11.2,D=19.2)); MOB=[('sheep',34.,-118.,40.),('hen',-52.,-104.,-30.),('sheep',-6.,-150.,200.)]
W0,W1=112.,170.
def meat(t): return np.array([0.,0,-3.45*(np.clip(t,W0,W1)-W0)])
CATCH=[(10,3,0),(36,3,1),(62,4,2)]; POPS=[186.,208.,230.]
class Carry:
    def __init__(s,end=330):
        P=[np.array([m[1],0.,m[2]]) for m in MOB]; V=[np.zeros(3) for _ in MOB]; Y=[m[3] for m in MOB]; st=['free']*3; off=[None]*3; slot=[0,1,2]; turned=0.; move=np.zeros(3); s.P=[];s.Y=[];s.T=[]; s.shots=[]; s.caught=[None]*3; s.popped=[None]*3; pend=[]; popn=0; s.aim=[(-99.,0.)]
        for t in range(end):
            c=meat(t); d=(c-meat(t-1))/16; move=move*.6+d*.4; e=c+EYE
            def fire(k,n): 
                q=P[k]+V[k]*2.+[0,KIND[MOB[k][0]]['hh']/2,0]; a=server_line(e,q-e); L=max(1.,np.linalg.norm(q-a)-KIND[MOB[k][0]]['D']*(.5 if st[k]=='held' else .3)); dr=nrm(q-a); s.shots.append((t,n,a,dr,L,k)); s.aim.append((t,math.degrees(math.atan2((q-e)[0],-(q-e)[2])))); pend.append((t+L/SPD,k))
            for (t0,n,k) in CATCH:
                if t==t0: fire(k,n)
            if popn<3 and t==POPS[popn]: 
                H=[k for k in range(3) if st[k]=='held']; k=max(H,key=lambda k:-(P[k]-c)[2]-.0*abs((P[k]-c)[0])); fire(k,3); popn+=1
            for (th,k) in list(pend):
                if t>=th: 
                    pend.remove((th,k))
                    if st[k]=='free': st[k]='held'; s.caught[k]=th; V[k]=np.array([0,4.,0])
                    elif st[k]=='held': st[k]='down'; s.popped[k]=th; V[k]*=.4
            H=[k for k in range(3) if st[k]=='held']; turned+=1/20/RAD
            for k in H:
                if off[k] is None: q=P[k]-c; off[k]=math.atan2(q[2],q[0])-turned
            if H:                                                             # even places
                base=sorted(H,key=lambda k:off[k]%(2*math.pi)); m=len(H); o0=off[base[0]]%(2*math.pi); O=[off[k]%(2*math.pi) for k in base]; mean=np.mean([O[i]-i*2*math.pi/m for i in range(m)])
                for i,k in enumerate(base): off[k]=O[i]+.08*(mean+i*2*math.pi/m-O[i])
            for k in range(3):
                hh=KIND[MOB[k][0]]['hh']
                if st[k]=='held':
                    a=turned+off[k]; bob=.25*math.sin(2*math.pi*(t/50+slot[k]/3)); g=c/16+[math.cos(a)*RAD+move[0]*2,1+bob,math.sin(a)*RAD+move[2]*2]; v=(g-P[k]/16)*.3; n=np.linalg.norm(v); v=v/n*.6 if n>.6 else v; V[k]=(v+move)*16; tg=math.degrees(math.atan2(math.sin(a),math.cos(a)))+180; Y[k]+=((tg-Y[k]+180)%360-180)*.06
                elif st[k]=='down': V[k]=np.array([V[k][0]*.9,(V[k][1]-.16)*.98,V[k][2]*.9]); 
                P[k]=P[k]+V[k]
                if P[k][1]<=0 and st[k]=='down': P[k][1]=0; V[k]=np.array([math.sin(math.radians(Y[k]))*.9,0,-math.cos(math.radians(Y[k]))*.9]) if t-s.popped[k]>24 else np.zeros(3)
            s.P.append([p.copy() for p in P]); s.Y.append(list(Y)); s.T.append(list(st))
        s.P=np.array(s.P); s.Y=np.array(s.Y)
    def at(s,k,t): t=min(max(t,0),len(s.P)-1.001); i=int(t); f=t-i; return s.P[i,k]*(1-f)+s.P[i+1,k]*f,s.Y[i,k]*(1-f)+s.Y[i+1,k]*f
def yawtrack(ts,aim,back=()):
    """she turns to the target in the 6 ticks before the shot"""
    y=np.zeros(len(ts)); cur=0.
    for (t,a) in sorted(list(aim)+list(back)):
        if t<0: continue
        a=cur+((a-cur+180)%360-180); y=np.where(ts>=t-7,cur+(a-cur)*S1((ts-t+7)/6.5),y); cur=a
    return y
def holdball(s,c,D_,t,age,seed=0,own=False,dent=None,v=(0,0,0)):
    """the bubble round somebody: snaps shut with a wobble, then breathes"""
    c=np.asarray(c,float); k=1+.5*math.exp(-age/1.5)*math.cos(age*1.2) if age<14 else 1; q=wob(t+seed*7,1.3)*k; M=np.diag(q); sp=np.linalg.norm(v)
    if sp>1.: d=nrm(v); M=(np.eye(3)+min(.22,sp*.022)*(np.outer(d,d)-.5*(np.eye(3)-np.outer(d,d))))@M
    if dent is not None: d,a=dent; M=(np.eye(3)+a*np.outer(d,d)-a*.4*(np.eye(3)-np.outer(d,d)))@M
    if own:
        if np.linalg.norm(c-s.eye)<D_*.5+2: return
        seethru(s,ball(12,'n',int(t/4)%4,64,.62),M@face(s,c)*D_,c,1.,.55)
    else: seethru(s,ball(12,'n',int(t/4)%4,76,0),M*D_,c,1.,.55)
    if age<8:
        for i in range(2): band(s,c,D_*.5+2+(1.9+i)*age,(3.2-i)*(1-age/8),'n',100*C1((8-age)/4),12,.25,ang=i*30.)
def animals(s,C,t,own=False,near=18.):
    for k,(kind,*_ ) in enumerate(MOB):
        p,y=C.at(k,t); K=KIND[kind]; ca,po=C.caught[k],C.popped[k]; held=ca is not None and ca<=t<(po or 1e9); down=po and t>=po; v=(C.at(k,t+.5)[0]-C.at(k,t-.5)[0]); air=p[1]>1
        pre='s' if kind=='sheep' else 'h'; L={pre+'_head':Rx(6*math.sin(t*.2+k))@Ry(14*math.sin(t*.11+k*2))}; w=0; a=t-(ca or 0)
        if held or (down and air):
            f=(1. if a<22 else .35) if held else .6; w=math.sin(t*(1.5 if a<22 else .45)+k)
            if kind=='sheep':
                for i in range(4): L['s_leg%d'%i]=Rx(46*f*w*(1 if i in(0,3) else -1)+(18 if i<2 else -18))
            else: L.update(h_wr=Rz(70+50*f*w),h_wl=Rz(-70-50*f*w),h_lr=Rx(30*w*f-20),h_ll=Rx(-30*w*f-20))
            if held and a<10: L[pre+'_head']=Rx(-24)
            if down: L[pre+'_head']=Rx(-10)
        if kind=='hen' and not air: L['h_head']=Rx(-50*max(0,math.sin(t*.35))**6)
        c=p+[0,K['hh']/2,0]
        if np.linalg.norm(c-s.eye)>near: quad4(s,kind,(p[0],p[2]),y,t,p[1],1. if (down and not air and np.linalg.norm(v)>.3) else 0,L,shadow=p[1]<60)
        if held: holdball(s,c,K['D'],t,a,k,own,v=v if a<16 else (0,0,0))
        elif down and t-po<13: popball(s,c,K['D'],'n',t-po,8,k,1.2,11,.16,floor=False); crumbs(s,t-po,c,5,3.6,11,'n',1.8,.18,.8,6,k)
def _seqA(C):
    s0,s1,s2=[x[0] for x in CATCH]; c0,c1,c2=C.caught; w=over(carry_idle(),rep(k1.walk(),4)); L=[(ready(),0,1),(shot_a(),s0),(carry_reel(),c0),(carry_idle(),c0+18,1),(shot_b(),s1),(carry_reel(),c1),(carry_idle(),c1+18,1),(shot_c(),s2),(carry_reel(),c2),(carry_idle(),c2+18,1),(w,W0,1),(carry_idle(),W1,1)]; f=[(fidle(),0,1),(fshot_a(),s0),(FPC['carry_reel'][0](),c0),(fci(),c0+18,1),(fshot_b(),s1),(FPC['carry_reel'][0](),c1),(fci(),c1+18,1),(fshot_c(),s2),(FPC['carry_reel'][0](),c2),(fci(),c2+18,1)]
    for i,p in enumerate(POPS):
        L.append(((shot_a,shot_b,shot_c)[i](),p)); f.append(((fshot_a,fshot_b,fshot_c)[i](),p))
        if i<2: L.append((carry_idle(),p+11,1)); f.append((fci(),p+11,1))
    L+= [(carry_wave(),POPS[2]+10),(ready(),POPS[2]+40,1)]; f+=[(FPC['carry_wave'][0](),POPS[2]+10),(fidle(),POPS[2]+40,1)]; return L,f
def yawA(C,ts): return yawtrack(ts,C.aim,[(CATCH[-1][0]+34,0.)])
# ---------------------------------------------------------------- the trap
class Trap:
    def __init__(s,G0=8.,z0=-214.,x=16.,stop=1e9):
        s.x=x; s.z0=z0; s.h=[]; s.st=[]; s.trap=None; s.sh=[]; last=-99
        for i in range(9):
            t0=G0+5*i; n=(4,3)[i%2]; p=s.pos(t0+4)+[0,17,0]; a=server_line(EYE,p-EYE); L=np.linalg.norm(p-a)-6; s.sh.append((t0,n,a,nrm(p-a),L)); 
            for j in range(n):
                th=t0+j+L/SPD
                if s.trap: continue
                if len(s.st)>=3: s.trap=th; continue
                s.h.append(th)
                if th-last>=15: s.st.append(th); last=th
        s.sh=[q for q in s.sh if q[0]<=s.trap-2]; s.off=s.trap+60; s.P=s.pos(s.trap)
    def pos(s,t): t=min(t,s.trap if s.trap else t); return np.array([s.x+4*math.sin(t*.12),0,s.z0+1.15*t])
    def y(s,t):
        if t<s.trap: return 0.
        y=0
        for i in range(int(min(t,s.off)-s.trap)): y+=min(2.4,.25*(25.6-y))
        if t>s.off: y=max(0,y-slowfall(t-s.off))
        return y
BONK=34.
def trapped(s,T_,t,near=24.):
    p=T_.pos(t); u=t-T_.trap; w=t-T_.off; y0=math.degrees(math.atan2(-p[0],p[2]))+180; y0=-math.degrees(math.atan2(-p[0],-p[2]))+180 if 0 else 0.; y=T_.y(t); n=sum(1 for x in T_.st if x<=t); g=C1((t-([0]+T_.st)[n])/5) if n else 1; yaw=180-math.degrees(math.atan2(p[0],-p[2]))*-1
    if u<0:
        ht=max([C1(1-(t-x)/4) for x in T_.h if x<=t] or [0]); foe(s,(p[0],p[2]),yaw,t,0,ht*.9,n,g); 
        return
    if w<0:                                                                 # inside: he runs, swims, pushes the wall, everything slips
        a=t*.95; push=(u%22)/22; k=math.sin(math.pi*C1(push*2.2))**2; sd=1 if int(u/22)%2 else -1; tl=(14*math.sin(u*.19)+10*k,24*math.sin(u*.13)*C1(u/8)); L=dict(rightLeg=Rx(52*math.sin(a))@Rz(6),leftLeg=Rx(-52*math.sin(a))@Rz(-6),rightArm=Rx(96*k+(70+40*math.sin(a*.8))*(1-k))@Rz(26*(1-k)),leftArm=Rx(96*k+(70-40*math.sin(a*.8))*(1-k))@Rz(-26*(1-k)),head=Ry(30*math.sin(u*.33)*(1-k))@Rx(-12*(1-k)),waist=Ry(12*math.sin(a*.5))); yw=yaw+u*1.6; b=u-BONK; d=Ry(-yw)@np.array([0,0,-1.]); dent=(d,.17*k)
        if b>=0: dent=(np.array([0,1,0]),-.34*math.exp(-b/4)*math.cos(b*.9)); tl=(tl[0]+40*math.exp(-b/6)*math.sin(b*.6),tl[1]); y+=6*math.exp(-b/7)*math.sin(b*.5)
    else:
        q=C1((w-20)/4); tl=(0,14*math.sin(w*.3)*(y>0)); yw=yaw+60*1.6; L=dizzy(t,1. if y>0 else C1((60-w)/20)); dent=None
        if y<=0: L=dict(rightArm=Rx(30)@Rz(20),leftArm=Rx(30)@Rz(-20),rightLeg=Rx(84)@Rz(12),leftLeg=Rx(84)@Rz(-12),head=Rz(20*math.sin(w*.35))@Rx(12*math.sin(w*.35+1)),waist=Rx(-8+4*math.sin(w*.35))); y=-9.5
    R=Ry(-yw)@Rx(tl[0])@Rz(tl[1]); pv=np.array([0,16.,0]); P=np.array([p[0],y,p[2]]); hb=u-BONK
    if w<16 or y<=0: 
        off=pv-R@pv; W=person(s,'grump',(P[0]+off[0],P[2]+off[2]),yw,t,L,h=P[1]+off[1],tilt=tl,shadow=y<60,hurt=C1(1-hb/6) if hb>=0 else 0); soap(s,W,3,t,1.)
    c=P+[0,16,0]
    if w<0: holdball(s,c,40.6,t,u,1,False,dent)
    elif w<13: popball(s,c,40.6,'n',w,12,5,1.4,13,.2); crumbs(s,w,c,8,4.6,12,'n',2.1,.2,.9,8,6)
    if 0<=hb<10: hit(s,c-[0,17,0],hb,1.,4)
def helper(s,T_,t,near=30.):
    """a friend uses the three seconds: runs up and hits from below"""
    u=t-T_.trap; e=T_.P+[-9,0,20]; a=np.array([-104.,0,-60.]); k=C1((u-2)/(BONK-8)); p=a+(e-a)*k; yw=math.degrees(math.atan2((e-a)[0],-(e-a)[2])); b=u-BONK; L=walkL(t,1.5) if 0<k<1 else stand(t,2)
    if b>-8: w=np.interp(b,[-8,-3,0,3,14],[10,-30,196,176,6]); yw=20+(yw-20)*C1((-b-5)/3); L=dict(rightArm=Rx(w),leftArm=Rx(-20),head=Rx(-22),waist=Rx(np.interp(b,[-8,-3,0,4,14],[0,10,-10,-6,0])),rightLeg=Rx(10),leftLeg=Rx(-10)); 
    h=max(0,8*math.sin(math.pi*C1((b+3)/8))) if b>-3 else 0
    if b>16: L=stand(t,2); q=C1((b-16)/5); L['rightArm']=Rx(166*q+12*math.sin(t*.7)*q); yw=20+(170-20)*S1((b-14)/6)
    if np.linalg.norm(p+[0,16,0]-s.eye)>near: person(s,'friend',(p[0],p[2]),yw,t,L,h=h)
_F={}
def F_():
    if not _F:
        C=Carry(); L,f=_seqA(C); a=seq(L,320,3); n=len(a['yaw']); ts=np.arange(n)/SR; P=np.array([meat(q) for q in ts]); a['wx']=P[:,0]; a['wz']=P[:,2]; H=yawA(C,ts); a['wyaw']=-H
        T_=Trap(); g0=8.; e=T_.trap-1; b=seq([(ready(),0,1),(gun(),g0,1),(gun_end(),e),(trap_laugh(),e+12),(ready(),e+64,1)],240,2.5); fb=fseq([(fidle(),0,1),(fgun(),g0,1),(fgun_end(),e),(FPC['trap_laugh'][0](),e+12),(fidle(),e+64,1)],240,2.5)
        _F.update(C=C,a=solve(a),fa=fpsolve(fseq(f,320,3)),T=T_,b=solve(b),fb=fpsolve(fb),H=lambda q:float(np.interp(q,ts,H))); print('caught',C.caught,'popped',C.popped,'trap',T_.trap,'stacks',T_.st) if os.environ.get('V') else None
    return _F
TR=48.
SEGS=[dict(v='a',t0=2,t1=W1+4,label='7  Bubble Carry',sub='three friends at most, as long as she likes'),dict(v='b',t0=W1+4,t1=POPS[2]+48,label='7  Bubble Carry',sub='shoot them again to let them down'),dict(v='sc',t0=8,t1=34,speed=.4,label='Slow: hooked like a fish'),dict(v='sp',t0=POPS[0]-6,t1=POPS[0]+20,speed=.4,label='Slow: free again'),dict(v='t',t0=2,t1=TR+86,label='7  Bubble Trap',sub='soaped three times, then hit once more: 3 seconds in the air'),dict(v='st',t0=TR-4,t1=TR+24,speed=.4,label='Slow: caught'),dict(v='si',t0=TR+24,t1=TR+46,speed=.45,label='Slow: a friend uses the moment'),dict(v='others',t0=30,t1=W0+30,label='What others see'),dict(v='fpa',t0=6,t1=W0+34,label='What she sees'),dict(v='fpt',t0=6,t1=TR+70,label='What she sees',sub='the trap')]
def shotsA(s,F,C,t,lan,fp=False):
    for (t0,n,a,d,L,k) in C.shots:
        if 0<=t-t0<26: shotfx(s,lan(t0+1.4),a,d,t-t0,n,int(t0),L,fp=fp,hits=False)
def draw(seg,t):
    A=F_(); v=seg['v']; C=A['C']; T_=A['T']
    if v=='fpa':
        m=meat(t); e=m+EYE; yw=A['H'](t); near=[x for x in C.shots if -7<t-x[0]<8]; pt_=6.
        for x in near: q,_=C.at(x[5],x[0]); q=q+[0,10,0]-(meat(x[0])+EYE); pt_=6+(-math.degrees(math.asin(nrm(q)[1]))-6)*S1((t-x[0]+7)/6)*S1((x[0]+8-t)/5)
        s=stage(t,eyecam(e,yw,pt_),(m[0],m[2]-60),sky=WARM,near=4); s.nearhide=0; world(s); fpdraw(s,A['fa'],t); shotsA(s,A['fa'],C,t,lambda q:e2w(lanfp(A['fa'],q),e,A['H'](q),pt_),True); animals(s,C,t,True,14); return look(s,seg,t)
    if v=='fpt':
        q=T_.pos(t)+[0,17+T_.y(t)*.8,0]-EYE; d=nrm(q); yw=math.degrees(math.atan2(d[0],-d[2])); pt_=-math.degrees(math.asin(d[1])); s=stage(t,eyecam(EYE,yw,pt_),(0,-110),sky=WARM,near=4); world(s); fpdraw(s,A['fb'],t)
        for (t0,n,a,dd,L) in T_.sh:
            if 0<=t-t0<26: shotfx(s,e2w(lanfp(A['fb'],t0+1.4),EYE,yw,pt_),a,dd,t-t0,n,int(t0),L,fp=True,hits=False)
        trapped(s,T_,t); helper(s,T_,t); return look(s,seg,t)
    if v in('a','b','sc','sp','others'):
        m=meat(t); F=A['a']
        if v=='a': cam=orbit(m,cam_keys([(2,(146,132,40,22,40,54)),(CATCH[1][0],(96,176,56,20,30,54)),(CATCH[2][0]+6,(20,206,66,18,10,52)),(W0,(-24,200,66,16,0,50)),(W1+4,(-50,196,62,16,0,50))],t))
        elif v=='b': cam=orbit(m,cam_keys([(W1+4,(-50,196,62,16,0,50)),(POPS[0]+8,(-30,186,54,16,0,50)),(POPS[1]+8,(-70,186,54,16,0,50)),(POPS[2]+4,(-130,184,50,16,0,50)),(POPS[2]+48,(-166,150,36,18,0,48))],t))
        elif v=='sc': cam=orbit((22,0,-40),cam_keys([(8,(120,140,36,14,0,52)),(34,(40,150,40,16,0,52))],t))
        elif v=='sp': cam=orbit(m,cam_keys([(POPS[0]-6,(-86,136,34,14,26,52)),(POPS[0]+20,(-64,130,30,14,30,52))],t))
        else: c=np.array([-150,34.,-186.]); y,p=aim(c,(0,18,-20)); cam=(c,y,p,56)
        s=stage(t,cam,(m[0],m[2]-50),sky=WARM,near=20); world(s); put(s,F,t); shotsA(s,F,C,t,lambda q:lantern(F,q)); animals(s,C,t); return shoot(s,seg,t)
    F=A['b']; P=T_.P
    if v=='t':
        g=cam_keys([(2,(150,34,20,14,-70,56)),(34,(150,34,-10,14,-84,54)),(TR+6,(146,34,-30,20,-96,54)),(TR+34,(136,36,-60,24,-98,54)),(TR+62,(118,34,-106,20,-120,56)),(TR+86,(104,30,-100,12,-132,54))],t); c=np.array(g[:3]); y,p=aim(c,(6,g[3],g[4])); cam=(c,y,p,g[5])
    elif v=='st': cam=orbit(P,cam_keys([(TR-4,(24,110,24,22,0,48)),(TR+24,(-16,96,30,34,0,48))],t))
    else: cam=orbit(P,cam_keys([(TR+24,(-92,104,22,30,0,50)),(TR+46,(-110,96,24,32,0,50))],t))
    s=stage(t,cam,(0,-110),sky=WARM,near=20); world(s); put(s,F,t)
    for (t0,n,a,dd,L) in T_.sh:
        if 0<=t-t0<26: shotfx(s,lantern(F,t0+1.4),a,dd,t-t0,n,int(t0),L,hits=False)
    trapped(s,T_,t); helper(s,T_,t); return shoot(s,seg,t)
if __name__=='__main__': main(sys.modules['__main__'])
