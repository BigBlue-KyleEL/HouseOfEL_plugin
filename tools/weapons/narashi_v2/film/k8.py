"""8 The small ones: Deep Breath, Creeper Scare, Fire Fizz, Bloom Pop, Sunset Shimmer."""
from k7 import *
from k3 import big,Big,D0
class _no3(dict):
    def __contains__(s,k): return False
def deep_pump(n=40):
    """under water: she pumps the lantern like a bicycle pump, every squeeze sends air to somebody. Slow, floating, hair and tassel up"""
    c=hold(dict(KR,ra=(56,78),phi=54,el=76,roll=0,sl=3.,two=0,la=(40,70),up=0,lean=4,hp=-4,fr=(3.6,1.8,0),fl=(-3.4,-1.8,0),twist=6),n); t=T(n); w=2*np.pi*t/20; q=np.exp(-((t%20)/5)); c['up']+=1.*np.sin(w-.6); c['ra'][:,1]+=11*np.sin(w); c['la'][:,1]+=22*np.sin(w/1.-1.); c['la'][:,0]+=14*np.cos(w/2); c['side']+=4*np.sin(w/2); c['twist']+=7*np.sin(w/2-.4); c['hr']-=6*np.sin(w/2-.6); c['hy']+=16*np.sin(w/2-.2); c['el']-=6*np.sin(w-.5); c['bs']=1.42-.75*np.maximum(0,np.cos(w))**4; return c
def boo(n=34):
    """tick 0: she crouches and hides, then BOO, and a cat made of soap comes out of the lantern"""
    return pin(keys(n,{0:{},3:dict(up=-4.2,lean=20,hp=-8,ra=(26,30),phi=30,el=54,two=0,la=(16,46),twist=14,bs=.5),5:dict(up=-4.4,bs=.42),7.5:dict(up=2.2,lean=-10,hp=-4,ra=(34,150),phi=0,el=72,roll=0,sl=4,la=(74,150),twist=0,fr=(5.4,1.,0),fl=(-5.4,-1.,0),bs=1.6),9.5:dict(up=-.6,lean=14,hp=-14,ra=(30,138),la=(70,128)),12:dict(lean=8),18:dict(lean=9,hp=-10,la=(74,132),ra=(32,140),up=0,hy=0),21:dict(lean=-8,hp=-14,la=(20,30),ra=(20,70),el=78,up=.3,hr=0),24:dict(la=(20,26),lean=2,hp=6,up=-.8),27:dict(lean=-6,hp=-10,up=.3),34:KR}),ready(),ready(),k0=2)
def blow_tip(n=30):
    """fire's out: she brings the ring to her mouth and blows the steam off it, like a gunslinger"""
    return pin(keys(n,{0:dict(AIM),5:dict(ra=(-2,40),el=96,phi=0,lean=-2,twist=4,hp=0,sl=9,roll=0,la=(20,30),up=0,hy=0),9:dict(lean=-9,hp=-12,ra=(-2,44)),12:dict(lean=5,hp=10,bs=1.25,ra=(-2,40)),17:dict(lean=4,hp=10,bs=1.),21:dict(lean=-4,hp=-8,sl=5,el=84,ra=(10,44),hr=6),30:KR}),None,ready())
def sun_salute(n=60):
    """sunset: she lifts the ring until the sun sits in it, and turns the crescent round once"""
    return pin(keys(n,{0:{},6:dict(up=-1.2,lean=6,ra=(10,60),phi=0,el=78,two=0,la=(14,30),yaw=0,twist=0,hp=6),16:dict(ra=(16,150),el=88,roll=0,sl=2,lean=-6,up=.6,hp=-20,la=(26,60),bs=1.1,cr=0),24:dict(bs=1.4,la=(40,112)),44:dict(ra=(16,150),el=88,lean=-7,hp=-20,la=(42,116),up=.5,cr=360,bs=1.4),52:dict(ra=(14,80),el=80,lean=0,hp=0,la=(20,40),up=-.4,bs=1.),60:dict(KR,cr=360)}),ready(),ready())
CL=dict(deep_pump=(deep_pump,1),boo=(boo,0),blow_tip=(blow_tip,0),sun_salute=(sun_salute,0))
def fdeep(n=40): c=fpkeys(n,{0:dict(g=(24,-14,-34),rx=-4,rz=-7)}); w=2*np.pi*T(n)/20; c['g'][:,1]+=1.8*np.sin(w); c['g'][:,0]+=1.2*np.sin(w/2); c['rz']+=4*np.sin(w/2-.5); c['bs']=1.42-.75*np.maximum(0,np.cos(w))**4; return c
FPC=dict(deep_pump=(fdeep,1),boo=(lambda:fppin(fpkeys(34,{0:{},3:dict(g=(24,-25,-31),rx=16,bs=.5),5:dict(bs=.42),7.5:dict(g=(22,-9,-38),rx=-22,rz=-4,bs=1.6),10:dict(g=(22,-12,-40),rx=-28),18:dict(g=(22.5,-12,-39),rx=-26),22:dict(g=(24,-20,-33),rx=0,bs=1.),34:{}})),0),
 blow_tip=(lambda:fppin(fpkeys(30,{0:FG,5:dict(g=(17,-19,-28),rx=8,rz=16),12:dict(g=(16.5,-20,-28),rx=10,bs=1.25),16:dict(g=(17,-19.5,-28),bs=1.),30:{}}),False,True),0),
 sun_salute=(lambda:fppin(fpkeys(60,{0:{},6:dict(g=(22,-24,-32),rx=0),17:dict(g=(11,-19,-40),rx=0,rz=0,ry=180,bs=1.1,cr=0),24:dict(bs=1.4),44:dict(g=(11,-19,-40),rz=0,ry=180,cr=360,bs=1.4),53:dict(g=(23,-22,-33),bs=1.),60:dict(cr=360)})),0))
# ---------------------------------------------------------------- 1 deep breath
SEA=((24,86,146),(74,178,200),(.60,.92,1.06),0.)
DF=[(-46.,-58.,0),(52.,-76.,1),(-88.,-128.,2)]
def seabed(s,t):
    s.cloud=0.
    k=(slice(0,MN_),slice(0,MN_)); a=np.roll(core.N1,(int(t*.9),int(t*.6)),(0,1)); b=np.roll(core.N1[::-1],(-int(t*.7),int(t*.8)),(0,1)); m=np.abs(a-b)<.022; s.map[m]=(150,214,206,150)
    for i in range(16):
        r=rnd(i,77); x,z=r.uniform(-230,230),r.uniform(-330,60)
        if math.hypot(x,z)<34 or math.hypot(x-s.eye[0],z-s.eye[2])<60: continue
        sw=9*math.sin(t*.08+i); g=G('grass'); H=1.8+r.uniform()*3.2; M=(Ry(r.uniform(0,360))@Rz(sw)@np.diag([1.5,H,1.5]),np.array([x,0,z])); s.add((*g.geo(g.world({},M),s.tex),'far'))
    for i in range(7):
        a=t*.02*(1+.2*(i%3))+i*.9; R=90+26*i; c=np.array([math.cos(a)*R,46+13*(i%4)+5*math.sin(t*.07+i),-110+math.sin(a)*R*.7])
        if np.linalg.norm(c-s.eye)>40: m=G('fish'); s.add((*m.geo(m.world({'f_tail':(Ry(28*math.sin(t*.9+i)),np.zeros(3))},(Ry(-math.degrees(a)+180)*1.05,c)),s.tex),))
MN_=core.MN
def friendpos(i,t): x,z,k=DF[i]; return np.array([x+5*math.sin(t*.06+k*2),30+9*k+4*math.sin(t*.1+k*2),z+4*math.cos(t*.06+k)])
FIRST=(20.,20.,40.)
def helmet(s,h,t,age):
    """a bubble round the head, white foam at the neck: that one can breathe"""
    k=1+.6*math.exp(-age/1.5)*math.cos(age*1.2); bub(s,h,17*k,'w',t,wob(t,1.6),d=12,al=.9); 
    if age<8: band(s,h,9+2.2*age,2.4*(1-age/8),'w',100*C1((8-age)/4),12,.2)
def deep(s,F,t,lan,own=False):
    seabed(s,t); s.sky=SEA
    for i in range(3):
        x,z,k=DF[i]; p=friendpos(i,t); a=t-FIRST[i]; ok=C1((a-0)/6); w=math.sin(t*(.9-.55*ok)+i); yw=math.degrees(math.atan2(-(0-x)*-1,(0-z)*1))*0+(30,-40,60)[i]; L=dict(rightArm=Rx((70+50*w)*(1-ok)+(110+44*w)*ok)@Rz(40*(1-ok)+30*ok),leftArm=Rx((70-50*w)*(1-ok)+(110+44*w)*ok)@Rz(-40*(1-ok)-30*ok),rightLeg=Rx(36*w),leftLeg=Rx(-36*w),head=Rx(20*(1-ok)-24*ok)@Ry(26*w*(1-ok))); tl=(-54*ok-8,8*w)
        R=Ry(-yw)@Rx(tl[0])@Rz(tl[1]); pv=np.array([0,16.,0]); off=pv-R@pv
        if np.linalg.norm(p+[0,16,0]-s.eye)<34: continue
        W=person(s,'friend',(p[0]+off[0],p[2]+off[2]),yw,t,L,h=p[1]+off[1],tilt=tl); hd=W['head'][0]@np.array([0,4.,0])+W['head'][0]@np.zeros(3)+(W['head'][0]@np.array(G('friend').bones['head'][1])+W['head'][1])
        if a>=0: helmet(s,hd,t,a)
        for j in range(int(t//10)*10-20,int(t)+1,10):                         # the server's own half-second beat
            if j<FIRST[i]-10 or j<0: continue
            u=t-j; o=lan(j); T0=10.
            if u<T0: q=u/T0; e=2*q*q*(3-2*q)/2; c=o*(1-e)+hd*e+[0,16*math.sin(math.pi*q),0]; bub(s,c,6.6,'w',t+i,(1,1,1),near=16)
            elif u<T0+16 and j>=FIRST[i]: 
                for m_ in range(2): v=u-T0-m_*3; (bub(s,hd+[3*math.sin(v*.6+m_),8+2.*v,2*m_],3.4,'w',t+m_,near=12) if v>0 else None)
    if not own:
        for j in range(3): v=(t+j*9)%27; bub(s,np.array([3*math.sin(v*.5+j),34+2.1*v,-3]),2.6+j,'w',t+j,near=12)
# ---------------------------------------------------------------- 2 creeper scare
@functools.lru_cache(None)
def catball(blink=0):
    """a cat made of soap: her bubble with two ears, whiskers and a wide mouth"""
    d=12; m=Model('cat%d'%blink,256); m.at.seen=_no3(); m.bone('ball',None,(0,0,0)); V=ballvox(d); C_=balltex(V,d,'n',0,120); E={}
    for sx in(1,-1):
        for y in range(4):
            for x in range(4-y):
                for z in(-1,0): E[((2+x+y//2) if sx>0 else -3-x-y//2,4+y,z)]=1
    A={v:1 for v in V}; A.update(E); FC={}
    for (x,y) in((-4,0),(-3,0),(-3,1),(-4,1),(2,0),(3,0),(2,1),(3,1)): FC[(x,y)]=(*GOLD[0],255) if 0 else (255,232,140,255)
    for (x,y) in((-3,0),(2,0),(-3,1),(2,1)): FC[(x,y)]=(60,24,74,255)
    for (x,y) in((-1,-1),(0,-1)): FC[(x,y)]=(255,120,150,255)
    for (x,y) in((-2,-3),(-1,-2),(0,-2),(1,-3),(-1,-3),(0,-3)): FC[(x,y)]=(120,20,60,255)
    for (x,y) in((-2,-2),(1,-2)): FC[(x,y)]=(255,255,255,255)
    front={}
    for (x,y,z) in V: front[(x,y)]=min(z,front.get((x,y),99))
    def col(v,f):
        x,y,z=v
        if v in E and v not in V: return (*(PNK if f in('north',) and 0<y-4+1<3 and z==-1 else VIO),235)
        if f=='north' and (x,y) in FC and front.get((x,y))==z: return FC[(x,y)]
        return C_.get((v,f))
    m.sheets('ball',A,(0,0,0),1/d,col,two=True)
    for sx in(1,-1):
        for y in(-1.6,-3.0): m.box('ball',((5.6 if sx>0 else -9.4)/d,y/d,-4.2/d),((9.4 if sx>0 else -5.6)/d,(y+.4)/d,-3.9/d),lambda f,i,j,w,h:(255,255,255))
    return m.ready()
CATN=lambda:len(catball().Q)
BOO=46.; CLIFE=15.
def cat(s,p,t,dirz=180.,own=False):
    u=t-BOO-7
    if u<0: return
    if u<CLIFE: k=C1(u/2.6); k=k*(1+.35*math.exp(-u/2)*math.sin(u*1.4)); M=Ry(dirz)@Rz(6*math.sin(u*.9))*(46*k); q=np.asarray(p,float)+[0,6+u*1.1,-10-10*C1(u/4)]; seethru(s,catball(),M,q,1.,.6); band(s,q,20+5*u,4*(1-u/10),'n',100*C1((10-u)/5),16,.25,tilt=Rx(90)) if u<10 else None
    else: q=np.asarray(p,float)+[0,6+CLIFE*1.1,-20]; popball(s,q,44,'n',u-CLIFE,12,9,1.4,12,.2); crumbs(s,u-CLIFE,q,8,4.5,12,'n',2.1,.2,.9,8,2)
def runner(s,t):
    """a friend with two of them behind him hides behind her"""
    k=S1((t+6)/44); p=np.array([-44.,-300.])*(1-k)+np.array([-24.,34.])*k; near=k>.97
    if np.linalg.norm([p[0]-s.eye[0],0,p[1]-s.eye[2]])>54: 
        q=C1((t-44)/6); L=walkL(t,1.6) if not near else dict(rightArm=Rx(70*q)@Rz(-20*q),leftArm=Rx(70*q)@Rz(20*q),waist=Rx(-16*q),head=Ry(18*math.sin(t*.2))@Rx(8),rightLeg=Rx(3*math.sin(t*2.)),leftLeg=Rx(-3*math.sin(t*2.)))
        if t>90: a=C1((t-90)/5); L=stand(t); L['rightArm']=Rx(168*a+10*math.sin(t*.7)); L['leftArm']=Rx(168*a-10*math.sin(t*.7))
        yw=math.degrees(math.atan2(20,-334)) if not near else 0; yw=180+4 if not near else 184-184*S1((t-40)/6)*1.+0; person(s,'friend',p,yw,t,L)
def creepers(s,t):
    for i,(x,z,x1) in enumerate(((-34.,-372.,-22.),(8.,-392.,26.))):
        ta=40.; k=C1(t/ta); a=np.array([x,z]); b=np.array([x1,-150.-12*i]); p=a+(b-a)*k; u=t-BOO-8; h=0.; L={}; yw=180.; fl=0.; run=1.
        if t>=ta: run=0; L['c_head']=Ry(24*math.sin(t*.4+i)); 
        if t>32 and u<0: fl=.8*(math.sin(t*1.3)>0)*C1((t-32)/8)
        if u>=0:
            d=nrm(np.r_[b,0]); h=max(0,24*(u/9)*(1-u/9)*2) if u<9 else 0; yw=180+(180+720*0)*S1((u-1)/8); L=dict(c_fuse=(Rx(30*math.sin(u*2)*math.exp(-u/8)),np.array([0,8*math.exp(-u/5)*C1(u/2),0])),c_head=(np.eye(3),np.array([0,5*math.exp(-u/3)*C1(u),0]))); run=0
            if u>10: run=2.1; p=p+d[:2]*5.2*(u-10); L['c_body']=Rx(-14); L['c_head']=Ry(16*math.sin(u*.9)); h=abs(3*math.sin(u*.9)); yw=180+180-math.degrees(math.atan2(d[0],-d[1]))*-1*0+(math.degrees(math.atan2(d[0],-d[1])))
        if np.linalg.norm([p[0]-s.eye[0],16-s.eye[1],p[1]-s.eye[2]])>40: 
            quad4(s,'sprout',p,yw,t,h,run,L,hurt=0)
            if u>10: 
                for j in range(4): v=(u*1.+j*4)%16; crumbs(s,v,np.array([p[0]-d[0]*5*v,2,p[1]-d[1]*5*v]),1,1.4,12,('soil','gr','soil2'),2.4,.14,.8,3,j+i*7)
            if 0<=u<12: signs(s,[('wstar',np.array([p[0],42+h,p[1]]),faceall(s,np.array([p[0],42,p[1]])),(1.4,1.2,.9,.6)[min(3,int(u/3))])])
        if fl and u<0: sparks(s,np.array([p[0],33,p[1]]),t*2,3,5,i,1.6)
# ---------------------------------------------------------------- 3 fire fizz
FIRES=[(-92.,-118.),(-60.,-128.),(-28.,-134.),(6.,-136.),(40.,-130.),(74.,-120.)]; FSH=[(12,4,'f'),(34,3,0),(39,4,1),(44,3,2),(49,4,3),(54,3,4),(59,4,5)]
def burnpos(t): a=t*.1-.4; return np.array([30+30*math.cos(a),0,-92+22*math.sin(a)]) if t<18 else np.array([30+30*math.cos(1.4),0,-92+22*math.sin(1.4)])
def _fz():
    o=[]
    for t,n,k in FSH: p=burnpos(t+3)+[0,18,0] if k=='f' else np.array([FIRES[k][0],7,FIRES[k][1]]); a=server_line(EYE,p-EYE); L=np.linalg.norm(p-a)-(6 if k=='f' else 2); o.append((t,n,a,nrm(p-a),L,k,t+L/SPD))
    return o
def steam(s,p,t,n=10,seed=0,z=1.):
    """steam = pixel chunks that rise and crumble. White, so nobody takes it for damage"""
    if not 0<=t<26: return
    crumbs(s,t,p,n,2.4,22,('ST1','W','ST2','ST1'),2.3*z,-.075,1.1,7*z,seed,floor=False); band(s,np.asarray(p,float)+[0,1.5*t,0],6+2.4*t,3*(1-t/10),'w',100*C1((10-t)/5),12,.3) if t<10 else None
def flames(s,p,t,z=1.,i=0):
    m=G('fire%d'%(int(t/2.5+i)%4)); g=m.geo(m.world({},(np.eye(3)*z,np.asarray(p,float))),s.tex,1.); s.add(g); s.light(np.asarray(p,float)+[0,10*z,0],(150,80,30),70*z)
def fizz(s,t,near=30.):
    S=_fz()
    for (t0,n,a,d,L,k,th) in S:
        if k=='f': continue
        x,z=FIRES[k]
        if t<th: flames(s,(x,0,z),t,1.15,k)
        else: steam(s,(x,8,z),t-th,8,k)
        s.disc(x,z,9,(70,54,44),.75,2,k)
    th=S[0][6]; p=burnpos(t); u=t-th; w=math.sin(t*1.4); yw=math.degrees(t*.1-.4)+180 if u<0 else 0
    if np.linalg.norm(p+[0,16,0]-s.eye)<near: return
    if u<0: L=dict(rightArm=Rx(150+30*w)@Rz(30),leftArm=Rx(150-30*w)@Rz(-30),rightLeg=Rx(46*w),leftLeg=Rx(-46*w),head=Ry(30*w)@Rx(10)); person(s,'friend',(p[0],p[2]),yw,t,L,hurt=.6*(int(t/5)%2==0)); flames(s,p+[0,2,0],t,2.0); flames(s,p+[0,14,0],t+3,1.6,2)
    else:
        q=C1(u/4)*C1((16-u)/5); h=C1((u-22)/5); L=dict(rightArm=Rx(20*q+150*h+14*math.sin(t*.7)*h)@Rz(60*q),leftArm=Rx(20*q)@Rz(-60*q),head=Rx(-10*q)@Ry(22*math.sin(t*1.6)*q),waist=Ry(12*math.sin(t*1.6)*q)); person(s,'friend',(p[0],p[2]),172-0*u,t,L); steam(s,p+[0,18,0],u,12,31,1.4)
        for j in range(3):
            v=u-j*3-6
            if 0<v<18: crumbs(s,v,p+[0,30,0],2,1.,16,('ST1','ST2'),2.,-.06,1.,2,j,floor=False)
# ---------------------------------------------------------------- 4 bloom pop
BP=nrm(np.array([10.,34,-132.])-EYE); B8T=lambda t:np.array([10.,0,-152.])
def _b8():
    B=Big(EYE,BP,-50,-6,B8T,(),400); sh=[]; fs=[]
    for i in range(9):
        t=6+5*i; n=(4,3)[i%2]; p=B.pos(t+4); a=server_line(EYE,p-EYE); d=nrm(p-a); L=np.linalg.norm(p-a)-RMAX+2; sh.append((t,n,a,d,L)); fs+=[t+j+L/SPD for j in range(n)]
    B=Big(EYE,BP,-50,-6,B8T,fs[:24],fs[23]+30); fl=[]
    for i,f in enumerate(B.feeds[::2]): r=rnd(i,41); a=r.uniform(0,2*math.pi) if 0 else i*2.4; q=24*math.sqrt((i+.5)/12); p=B.pos(f); fl.append((f,np.floor((p[0]+q*math.cos(a))/8)*8+4,np.floor((p[2]+q*math.sin(a))/8)*8+4,('flower','flowerb','flowerc')[i%3]))
    return B,sh,fl
RMAX=1.4*16
def bloom(s,B,fl,t):
    """every feed: one drop of soap falls, and where it lands a flower stands in a puff of foam"""
    for i,(f,x,z,k) in enumerate(fl):
        y=B.pos(f)[1]-RMAX; T1=min(9.,math.sqrt(2*max(1,y)/.55)); u=t-f
        if u<0: continue
        if u<T1: b=max(2,y-.275*u*u); bub(s,(x,b,z),4.6,'n',t+i,(.86,1.25,.86),near=12); continue
        v=u-T1; m=G(k); s.add((*m.geo(m.world({},(Ry(i*40)@np.diag([1.25,1.25*(1+.45*math.exp(-v/2.2)*math.cos(v*1.3)),1.25]),np.array([x,0,z]))),s.tex),'far'))
        if v<9: foam(s,[(np.array([x+math.sin(j*1.57+i)*(2+1.3*v),1.6+1.*math.sin(math.pi*C1(v/9)),z+math.cos(j*1.57+i)*(2+1.3*v)]),4.4*C1((9-v)/5)) for j in range(4)]); sparks(s,np.array([x,12,z]),v,3,7,i)
# ---------------------------------------------------------------- 5 sunset
DUSK=((74,70,140),(255,166,104),(1.06,.86,.80),.05); SUNP=np.array([0,250.,-3000.])
@functools.lru_cache(None)
def sundisc():
    m=Model('sundisc',64); m.bone('s',None,(0,0,0)); m.box('s',(-8,-8,0),(8,8,.1),cut(lambda i,j,f:(255,250,214) if math.hypot(i-7.5,j-7.5)<6 else (255,214,120) if math.hypot(i-7.5,j-7.5)<7.6 else None),only=NS); return m.ready()
def dusk(s):
    s.sky=DUSK; m=sundisc(); s.add(m.geo(m.world({},(np.eye(3)*30.,SUNP)),s.tex,1.))
SS=[(70,4,(-40.,60,-240.)),(75,3,(0.,74,-240.)),(80,4,(44.,60,-240.)),(85,3,(16.,40,-220.)),(90,4,(-24.,52,-240.))]
def _ss(): return [(t,n,server_line(EYE,np.array(p)-EYE),nrm(np.array(p)-server_line(EYE,np.array(p)-EYE))) for t,n,p in SS]
# ----------------------------------------------------------------
_F={}
def F_():
    if _F: return _F
    A=lambda L,e,k=2.5:solve(seq(L,e,k)); f=lambda L,e,k=2.5:fpsolve(fseq(L,e,k)); fc=lambda n:FPC[n][0]()
    _F.update(deep=A([(ready(),0,1),(deep_pump(),6,1)],140),fdeep=f([(fidle(),0,1),(fdeep(),6,1)],140)); _F.update(boo=A([(ready(),0,1),(boo(),BOO),(ready(),BOO+34,1)],140),fboo=f([(fidle(),0,1),(fc('boo'),BOO),(fidle(),BOO+34,1)],140))
    _F.update(fizz=A([(ready(),0,1),(shot_a(),12),(ready(),30,1),(gun(),34,1),(blow_tip(),65),(ready(),95,1)],130),ffizz=f([(fidle(),0,1),(fshot_a(),12),(fidle(),30,1),(fgun(),34,1),(fc('blow_tip'),65),(fidle(),95,1)],130))
    _F.update(bloom=A([(over_aim(gun(),20),0,1),(gun_end(),52),(ready(),72,1)],150),fbloom=f([(fgun(),0,1),(fgun_end(),52),(fidle(),72,1)],150),B=_b8())
    _F.update(sun=A([(ready(),0,1),(sun_salute(),4),(over_aim(gun(),10),70,1),(gun_end(),95),(ready(),115,1)],140),fsun=f([(fidle(),0,1),(fc('sun_salute'),4),(fgun(),70,1),(fgun_end(),95),(fidle(),115,1)],140)); return _F
SEGS=[dict(v='deep',t0=2,t1=84,label='8  Deep Breath',sub='under water near her: everybody gets air'),dict(v='deeps',t0=12,t1=30,speed=.5,label='Slow: the air arrives'),dict(v='fdeep',t0=8,t1=58,label='What she sees'),
 dict(v='boo',t0=2,t1=108,label='8  Creeper Scare',sub='they are afraid of cats'),dict(v='boos',t0=BOO,t1=BOO+30,speed=.45,label='Slow: BOO'),dict(v='fboo',t0=18,t1=BOO+44,label='What she sees'),
 dict(v='fizz',t0=2,t1=100,label='8  Fire Fizz',sub='white steam: nobody is hurt, the fire is out'),dict(v='fizzs',t0=12,t1=32,speed=.45,label='Slow: put out'),dict(v='ffizz',t0=8,t1=84,label='What she sees'),
 dict(v='bloom',t0=2,t1=100,label='8  Bloom Pop',sub='every feed: a drop of soap, a flower'),dict(v='blooms',t0=26,t1=50,speed=.45,label='Slow: they are real flowers and stay'),dict(v='fbloom',t0=2,t1=62,label='What she sees'),
 dict(v='sun',t0=2,t1=62,label='8  Sunset Shimmer',sub='for the two minutes of sunset'),dict(v='sunb',t0=62,t1=118,label='8  Sunset Shimmer',sub='warmer bubbles that trail gold'),dict(v='suns',t0=74,t1=92,speed=.4,label='Slow: warm bands, gold sparks'),dict(v='fsun',t0=4,t1=100,label='What she sees')]
def shotL(s,L,F,t,pal='n',eye=None,fp=False,shim=False):
    for q in L:
        t0,n,a,d=q[:4]; Ln=q[4] if len(q)>4 else 420.
        if 0<=t-t0<28: o=lantern(F,t0+1.4) if not fp else e2w(lanfp(F,t0+1.4),*eye); shotfx(s,o,a,d,t-t0,n,int(t0),Ln,pal=pal,fp=fp,hits=False,shimmer=shim)
def draw(seg,t):
    A=F_(); v=seg['v']; fp=v[0]=='f' and v not in('fizz','fizzs'); k=v[1:] if fp else v.rstrip('s') if v not in('sun','suns','sunb') else 'sun'; k={'fizz':'fizz','deep':'deep','boo':'boo','bloom':'bloom','sun':'sun'}[k]; F=A[('f' if fp else '')+k]
    if fp:
        yw,pt_={'deep':(np.interp(t,[8,26,40,58],[-34,-30,26,30]),np.interp(t,[8,58],[-10,-14])),'boo':(0,np.interp(t,[18,BOO,BOO+8,BOO+44],[4,5,1,2])),'fizz':(np.interp(t,[8,24,33,60,70],[20,12,-34,30,24]),np.interp(t,[8,24,34,64,72],[4,6,9,9,4])),'bloom':(4,np.interp(t,[2,40,62],[-2,-4,10])),'sun':(np.interp(t,[4,16,46,60,72,80,90,100],[0,-13.3,-13.3,-4,-6,6,-2,0]),np.interp(t,[4,16,46,60,72],[-2,-7,-7,-5,-10]))}[k]
        s=stage(t,eyecam(EYE,yw,pt_),(0,-100),sky=WARM,near=4); s.nearhide=0; e=(EYE,yw,pt_); lan=lambda q:e2w(lanfp(F,q),*e)
    else:
        P=dict(deep=((0,30,-46),[(2,(150,150,30,22,30,54)),(84,(96,168,46,18,10,54))]),deeps=((-20,40,-28),[(12,(120,104,26,14,10,48)),(30,(92,100,18,14,10,48))]),boo=((0,0,-60),[(2,(128,176,40,22,-10,54)),(BOO,(104,186,34,24,-10,54)),(BOO+30,(98,190,34,24,-14,54)),(108,(60,190,30,20,30,50))]),boos=((0,0,-6),[(BOO,(26,150,22,38,0,56)),(BOO+30,(-14,170,22,50,0,58))]),
          fizz=((0,0,-60),[(2,(140,170,46,16,10,54)),(34,(112,176,44,16,10,56)),(62,(86,170,40,16,0,54)),(74,(20,120,22,24,46,46)),(100,(-20,112,20,22,50,46))]),fizzs=((30,0,-76),[(12,(136,96,28,18,0,50)),(32,(104,92,24,22,0,50))]),bloom=((4,0,-80),[(2,(118,176,46,26,-10,54)),(50,(96,176,50,28,0,54)),(100,(70,150,44,16,34,50))]),blooms=((10,0,-150),[(26,(100,112,40,22,0,50)),(50,(76,96,34,16,0,50))]),
          sunb=((0,0,0),[(62,(150,120,24,30,60,56)),(74,(122,130,24,30,70,58)),(100,(112,130,24,30,70,58)),(118,(150,120,26,30,60,56))]),suns=((0,20,-60),[(74,(120,96,16,14,20,50)),(92,(100,96,16,14,20,50))]))
        if v=='sun':                                                          # the camera, the ring and the sun in one line
            c=lantern(F,min(max(t,18),46)); d=nrm(c-SUNP); q=S1((t-4)/18)*S1((66-t)/14); cam_=c+d*92; off=np.array([44.,2.,20.])*(1-q); C_=cam_+off; y,p=aim(C_,c+np.array([0,-6,0])); cam=(C_,y,p,46)
        else: c,K=P[v]; cam=orbit(c,cam_keys(K,t)); 
        s=stage(t,cam,(0,-100),sky=WARM,near=20); lan=lambda q:lantern(F,q)
    world(s) if k!='deep' else None
    if fp: fpdraw(s,F,t)
    else: put(s,F,t)
    e=(EYE,yw,pt_) if fp else None
    if k=='deep': deep(s,F,t,lan,fp)
    if k=='boo': creepers(s,t); runner(s,t) if not fp else None; cat(s,lan(BOO+8) if not fp else e2w((9,9,-74),*e),t,0.,fp)
    if k=='fizz':
        S=_fz(); [shotL(s,[(q[0],q[1],q[2],q[3],q[4])],F,t,'n',e,fp) for q in S]; fizz(s,t)
        if 73<t<96 and not fp: steam(s,lan(77)+[0,2,-4],t-76,4,3,.35)
    if k=='bloom':
        B,sh,fl=A['B']; shotL(s,sh,F,t,'n',e,fp); big(s,B,t,None); bloom(s,B,fl,t); 
        if B.pop and t>=B.pop: boom(s,B.pos(B.pop),t-B.pop)
        for i,f in enumerate(B.feeds):
            u=t-f
            if 0<=u<7: q=B.pos(f); n=nrm(EYE-q); band(s,B.pos(t)+n*(RMAX-1-1.4*u),3+3.2*u,2.2*(1-u/7),'n',100*C1((7-u)/4),10,.2,tilt=along(n))
        if not fp and v=='bloom': person(s,'friend',(52,-96),-60,t,stand(t))
    if k=='sun':
        dusk(s); shotL(s,_ss(),F,t,'s',e,fp,True)
        if 20<t<54: sparks(s,lan(t),t*1.5,8,15,3,1.4)
    return look(s,seg,t) if fp else shoot(s,seg,t)
from k3 import boom
if __name__=='__main__': main(sys.modules['__main__'])
