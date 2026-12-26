"""7 Eye of the Storm: 8 seconds, radius 5, it walks with her. Heals every 10 ticks inside, enemies the storm touches are swept round her in its wall (1.5 every 10 ticks), at the end all within 7 land in one heap 4 blocks ahead.
The idea: seen from above the storm IS her pinwheel, and she is its pearl. At the end its wind folds up into two great wings that clap."""
from k6 import *
import film
S0=20.; LEN=160.; END=S0+LEN; FLY=15.                                        # film tick of the start, server length, flight of the thrown enemies
EY=dict(KR,pl=0,yaw=0,twist=0,hy=0,hr=0,lean=-6,hp=-10,up=7.,air=1.,ra=(20,146),phi=0,el=90,roll=0,sl=6,la=(62,78),ws=75,wind=2.1,op=1.,tw=1.,fr=(2.6,1.2,-1.),fl=(-2.6,-1.6,1.2),hx=0,hz=0)
def eye_start(n=24):
    """the staff decides. It drags her arm up, the wing splits into a pair, her feet leave the ground"""
    K={0:dict(KR,ws=30,wind=1.,op=.2),2:dict(pl=0,up=-1.6,lean=6,hp=-8,ra=(34,70),el=88,ws=54,wind=1.8,op=.5,tw=0,hy=26),5:dict(lean=-8,hp=-20,up=.4,ra=(26,118),phi=40,el=90,sl=2,la=(40,60),ws=70,op=1.,tw=.1,hy=20,air=0),
       9:dict(up=2.8,air=1.,ra=(20,150),phi=0,lean=-12,hp=-22,la=(70,104),tw=.7,sl=6,fr=(2.8,2.6,-2.),fl=(-2.8,-3.2,0),hy=6,yaw=0,twist=0),14:dict(up=6.6,tw=1.,lean=-10,la=(72,96),hp=-16),24:EY}
    a=keys(n,K); a['air']=np.interp(T(n),[0,5.5,8,24],[0,0,1,1]); return pin(wheelfit(a,90),ready(),eye())
def eye(n=40):
    """floating: slow and easy in the middle of all that wind"""
    c=hold(EY,n); t=T(n); w=2*np.pi*t/40; c['up']+=1.3*np.sin(w); c['lean']+=2.4*np.sin(w-.6); c['side']+=2.6*np.sin(w+1.2); c['twist']+=4*np.sin(w+.3); c['hy']+=7*np.sin(w-.4); c['hp']+=4*np.sin(w-1.); c['la'][:,1]+=9*np.sin(w-1.1); c['la'][:,0]+=6*np.sin(w); c['ra'][:,1]+=2.5*np.sin(w-.6); c['el']+=1.8*np.sin(2*w)*0; c['fr'][:,1]+=1.8*np.sin(w-1.3); c['fl'][:,1]+=1.8*np.sin(w-1.9); c['fr'][:,2]+=.8*np.sin(w-1.5); c['fl'][:,2]+=.8*np.sin(w-.7); c['op']+=.10*np.sin(2*w); c['tw']+=0; return wheelfit(c)
def eye_throw(n=84):
    """starts 24 ticks before the end. Winds up with everything she has, one still moment, and throws on tick 24"""
    K={0:EY,8:dict(lean=-14,hp=-12,twist=-12,ra=(34,150),phi=120,el=74,la=(20,120),up=8.5,ws=80),16:dict(lean=-21,twist=-22,phi=165,el=46,ra=(48,150),la=(4,134),up=10.5,hp=2,sl=4,fr=(2.8,-2.4,-2.6),fl=(-2.8,-4.2,-1.),ws=95,wind=2.2),21:dict(lean=-22,twist=-23,phi=168,el=42,up=10.8,ra=(48,152)),
       24:dict(lean=14,twist=14,phi=360,el=52,ra=(10,112),la=(-40,40),up=6.5,hp=4,fr=(3.,3.,-2.),fl=(-3.,-4.,1.),op=1.,tw=1.),26:dict(lean=30,twist=20,el=14,ra=(6,92),la=(-52,52),up=.8,hz=2.5,sl=2,hp=-8),28:dict(up=-3.4,lean=32,el=9,hz=3.,fr=(3.8,5.8,0),fl=(-3.4,-5.,0)),
       34:dict(up=-2.6,lean=26,el=13,ws=60,la=(-46,44)),40:dict(up=-1.6,lean=12,hp=-6,el=30,ra=(12,84),la=(-20,24),tw=1.,op=.9,ws=40,wind=1.),
       46:dict(tw=.8,op=.6),52:dict(up=-.3,lean=-2,hz=.4,el=70,ra=(24,72),phi=420,tw=.05,op=.1,la=(10,16),hp=0,hy=0,fr=(3.0,1.8,0),fl=(-2.6,-1.6,0),ws=24,sl=0),57:dict(phi=440,el=87,ra=(38,66),tw=0,op=0,pl=1.),
       62:dict(hy=-16,hp=6,hr=12,lean=3,la=(30,60)),66:dict(hr=12,hy=-16,la=(34,92),hp=4),70:dict(hr=-4,hy=-6,hp=-3,la=(26,60),ws=12),76:dict(hy=4,hp=0,hr=2,la=(14,10)),84:{**KR,'phi':440,'ws':9}}
    a=keys(n,K); t=T(n); a['air']=np.interp(t,[0,25,27.5,84],[1,1,0,0]); a['phi'][-1]=440; a['phi']=a['phi']-0; a=pin(wheelfit(a,90),eye(),{**ready()}); return a
CL=dict(eye_start=(eye_start,0),eye=(eye,1),eye_throw=(eye_throw,0))
FE=dict(g=(20.5,-14.5,-33),rz=-10,rx=-6,ws=75,wind=2.1,op=1.,tw=0.)
def feye_start(n=24): return wheelfit(fpkeys(n,{0:dict(ws=30),2:dict(g=(18.5,-26,-31),ws=54,op=.5),6:dict(g=(19,-15,-33),rx=-10,ws=70,op=1.),11:dict(g=(20,-8.5,-33),rx=-12,rz=-12),24:FE}),90)
def feye(n=40): c=fpkeys(n,{0:FE}); w=2*np.pi*T(n)/40; c['g'][:,1]+=.9*np.sin(w); c['g'][:,0]+=.6*np.sin(w+1); c['rz']+=1.8*np.sin(w-.6); c['rx']+=1.6*np.sin(w-1.2); return wheelfit(c)
def feye_throw(n=84): return wheelfit(fpkeys(n,{0:FE,12:dict(g=(22,-7,-28),rz=-20,rx=14,ws=85),21:dict(g=(23.5,-5,-25),rz=-24,rx=24,ws=95),24:dict(g=(18,-9,-36),rz=-6,rx=-20),27:dict(g=(15.5,-23,-40),rz=-2,rx=-58,op=1.),34:dict(g=(16,-22,-39),rx=-50,ws=60),44:dict(g=(18,-22.5,-34),rx=-16,rz=-6,op=.7,ws=36,wind=1.),54:dict(op=.1,ws=22),62:{},84:dict(ws=9)}),90)
FPC=dict(eye_start=(feye_start,0),eye=(feye,1),eye_throw=(feye_throw,0))
# ---------------------------------------------------------------- the storm
def gwing():
    m=Model('gwing',256); B=m.bone; B('g',None,(0,0,0))
    for s_,k in((1,'r'),(-1,'l')):
        b0=B('gw_'+k,'g',(s_*8,34,10))
        for i,(L,W_,a,x,y) in enumerate(((92,19,48,30,58),(86,19,64,34,52),(76,18,80,34,46),(62,17,97,30,40),(46,15,116,24,36))): b=B(f'gf_{k}{i}',b0,(s_*x*.6,y*.75+6,10)); fluff(m,b,(s_*x*.6,y*.75+6,10),L,W_,s_*a,s_*7,2.2*i,4.,1,n=3,px=2.2,seed=120+i)
        for i,(L,W_,a) in enumerate(((44,16,52),(40,16,80),(32,14,108))): fluff(m,b0,(s_*12,40-3*i,8),L,W_,s_*a,s_*6,-3.+1.5*i,4.5,0,n=2,px=2.2,seed=140+i)
        tuft(m,b0,(s_*13,40,4.),7.5,seed=150)
    return m.ready()
_g=G
def G(n):
    from cast import _K
    if n=='gwing' and n not in _K: _K[n]=gwing()
    return _g(n)
def greatwings(s,c,u,dy=0.):
    """u = ticks from the throw. They unfold behind her from -22, rear back, clap on 0, and fall apart into down"""
    if not -22<=u<11: return
    o=S1((u+22)/10); back=S1((u+10)/8); clap=S1((u+1.6)/3.4) if u>-1.6 else 0; m=G('gwing'); L={}; Z=np.zeros(3); sc=.25+.75*o
    for k,sg in(('r',1),('l',-1)):
        L['gw_'+k]=(Ry(sg*(-34*back*(1-clap)+112*clap*1.-6*math.sin(u*.4)))@Rz(sg*(26*(1-o)-16*back*(1-clap)+22*clap)),Z)
        for i in range(5): L[f'gf_{k}{i}']=(Rz(sg*((1-o)*(-34-10*i)+ (6*math.sin(u*.5-i*.6))*(1-clap)-(i-2)*5*back*(1-clap)+(i-2)*4*clap)),Z)
    g=m.geo(m.world(L,(np.eye(3)*sc,np.asarray(c,float)+[0,dy+4,6])),s.tex,.42); k=C1((11-u)/4.) if u>4 else 1
    if k<1: n=len(g[0]); q=np.random.default_rng(2).uniform(0,1,n)<k; g=tuple(v[q] if i<4 else v for i,v in enumerate(g))
    s.add(g); s.shadow(g[0],k=190)
def storm(s,c,t,fp=False,seed=0):
    """t = ticks since the start (server clock)"""
    if t<0 or t>LEN+16: return
    c=np.asarray(c,float); o=1-(1-C1(t/14))**3; fin=C1((t-138)/20.); col=1-.55*S1(fin); a=9.*t+ (t-138)**2*.35*(t>138); R=84*o*col; kp=100*C1((LEN+2-t)/12)
    if kp>0:
        groundwheel(s,c,a,R,.9*kp/100*C1(t/6))
        for i in range(4): sail(s,c,a+90*i,22*o*col,R,(18 if fp else 50)*(1+.5*fin),1.,keep=kp*(1-.6*C1((t-136)/16)))
        for b in range(5 if not fp else 3):
            y=(8,30,54,80,106)[b] if not fp else (62,86,112)[b]; r=(80,82,87,95,106)[b] if not fp else (96,104,114)[b]; sg=1; keep=kp*(.95 if b else .7); swirl(s,c,r*o*col,(r+7)*o*col,y*o,(y+15)*o,.62,a*(1.05+.10*b)+b*137,(11+2.2*b)*o,16,seed=b,keep=keep)
        ringwave(s,c+[0,.2,0],R*1.03,12*o,keep=kp*.9,a0=a*.8,tiles=18,lean=.3)
        L=[]
        for i in range(9): q=(i*40+a*.72)*D; y=((i*.37)%1)*70+26+6*math.sin(t*.12+i*2); r=(74+16*((i*.61)%1))*o*col; L.append((('down','downm','down')[i%3],c+[math.sin(q)*r,y*o,-math.cos(q)*r],Ry(-math.degrees(q)+80)@Rz(60+20*math.sin(t*.15+i)),(2.5 if i%2 else 1.9)*o*C1(kp/40)))
        for i in range(10): q=(i*36+a*.9+17)*D; y=((i*.53+t*.012)%1)*84+4; r=(46+44*((i*.29)%1))*o*col; L.append((('leaf','petal')[i%2],c+[math.sin(q)*r,y,-math.cos(q)*r],Ry(t*9+i*30)@Rx(t*7),1.6*o*C1(kp/40)))
        if not fp: bits(s,L)
        else: bits(s,[l for l in L if l[1][1]-c[1]>40 or l[1][1]-c[1]<14])
    if t<12: ringwave(s,c+[0,.3,0],max(6,96*(1-(1-C1(t/9))**2)),16*C1((12-t)/5),keep=100*C1((12-t)/5),a0=t*6,tiles=16)
HEAP=np.array([0.,0,-64.])
FOES=[(-74.,-34.),(60.,-66.),(-40.,-84.),(88.,10.),(10.,96.),(-84.,42.)]
OS=6.6                                                                       # degrees a tick they are carried round her: a lap in 2.7 seconds, slower than the wind itself
def swept(i,u,a0,r0):
    """u ticks after the storm caught enemy i: angle, distance from her, height. Spread out over the wall, high ones and low ones"""
    k=S1(u/14); a=a0+OS*(max(0,u-14)+max(0,min(u,14))**2/28.); r=r0+((88,95,84,92,86,97)[i%6]-r0)*k+3*math.sin(u*.13+i*2)*k; h=((6,24,13,33,9,19)[i%6]+6*math.sin(u*.17+i*1.7))*S1((u-1)/16); return a,r,max(0,h),k
Z3=np.zeros(3)
def foes(s,t,near=60):
    """t = server clock"""
    for i,p in enumerate(FOES):
        p=np.array(p); r0=np.linalg.norm(p); d=p/r0; y0=math.degrees(math.atan2(-p[0],p[1])); a0=math.degrees(math.atan2(p[0],-p[1])); st=3+i*.8
        if t<st:
            q=p+d*max(0,st-t)*.55; 
            if np.linalg.norm([q[0]-s.eye[0],14-s.eye[1],q[1]-s.eye[2]])>near: person(s,'grump',q,y0,t+20,zwalk(t+20,i))
            continue
        if t<LEN+1: a,r,h,k=swept(i,t-st,a0,r0); carried(s,t,i,a,r,h,k,y0=y0,near=near); continue
        a,r,h,k=swept(i,LEN+1-st,a0,r0); b=np.array([math.sin(a*D)*r,h,-math.cos(a*D)*r]); u=(t-LEN-1)/FLY; e=HEAP+np.array([math.cos(i*1.05)*8,(0,4.2,8.2,2.0,6.4,11.)[i],math.sin(i*1.05)*7]); f0=a+90
        if u<1:                                                                     # out of the wall, over her head, into the pile
            pos=b+(e-b)*u+[0,(30+.22*np.linalg.norm(b-e))*4*u*(1-u),0]; L=dizzy(t,1,i); R=Ry(-f0-300*u)@Rx(-38-54*u)@Rz(-30+160*u); pv=np.array([0,14.,0])
        else: v=t-LEN-1-FLY; bn=5*math.exp(-v/3.)*abs(math.sin(v*.9)); pos=e+[0,bn+2.,0]; tw=math.sin(v*.25+i)*math.exp(-((v+i*9)%46)/8.); L=dict(rightArm=Rz(70+30*tw)@Rx(20*i),leftArm=Rz(-60-24*tw)@Rx(-16*i),rightLeg=Rx(18+22*tw)@Rz(10),leftLeg=Rx(-14-18*tw)@Rz(-12),head=Rz(16*tw)); R=Ry(-i*61.)@Rz((-92,92,-88,96,-94,90)[i]); pv=np.array([0,3.,0])
        if np.linalg.norm(np.array(pos)-s.eye)<near: continue
        m=G('grump'); pv0=np.array([0,14.,0]); T_=np.array(pos,float)+pv-R@pv0; g=m.geo(m.world({q:(v,Z3) for q,v in L.items()},(R,T_)),s.tex); s.add((*g,'mob')); s.shadow(g[0])
    if t>LEN+1+FLY:
        v=t-LEN-1-FLY; q=HEAP+[0,30,0]
        if v>10: bits(s,[('curl',q+[math.sin(v*.25+j*2.1)*12,math.sin(v*.3+j)*2,-math.cos(v*.25+j*2.1)*12],face(s,q)@Rz(-v*14),.6*C1((v-10)/8)) for j in range(3)])
        burst(s,HEAP+[0,10,0],v,20,8.5,34,('down','downm','down','leaf'),9,1.5,1.5,.02); curls(s,HEAP+[0,5,0],v,9,9.,12,seed=3,size=1.5); chunks(s,v,HEAP+[0,1,0],14,5.,14,('soil','soil2','L2','L1'),2.2,.28,1.5,10.,8,True,0.); ringwave(s,HEAP+[0,.2,0],max(6,60*(1-(1-C1(v/8))**2)),12*C1((12-v)/6),keep=100*C1((12-v)/5),a0=v*5,tiles=13) if v<12 else None
        f=C1(v/46); fy=70-46*f; bits(s,[('downm',HEAP+[9*math.sin(v*.16)*(1-f),fy if f<1 else 24,2+4*math.sin(v*.11)*(1-f)],Rz(70*math.cos(v*.16)*(1-f)+80)@Ry(v*3*(1-f)),1.5)])     # the last feather
CF=np.array([-36.,0,-26.])
def mate(s,t,draw_=True):
    k=C1((t-6)/10)*C1((LEN+4-t)/8); L=stand(t,.6); L['rightArm']=Rx(20*k)@Rz(3+60*k+8*math.sin(t*.2)*k); L['leftArm']=Rx(20*k)@Rz(-3-60*k-8*math.sin(t*.2+1)*k); L['head']=Rx(-22*k)@Ry(12*math.sin(t*.09)*k)
    if t>LEN+18: g=C1((t-LEN-18)/5); L['rightArm']=Rx(160*g); L['leftArm']=Rx(160*g); L['head']=Rx(-8*g)
    h=1.8*abs(math.sin(t*.22))*k+(4*abs(math.sin((t-LEN-18)*.4)) if t>LEN+18 else 0)
    if draw_ and np.linalg.norm(CF+[0,18,0]-s.eye)>40: person(s,'friend',CF[[0,2]],30+160*0,t,L,h=h)
    for i in range(1,9):                                             # the heal comes every 10 ticks; one soft heart a second is enough to say so
        u=t-i*20.
        if draw_ and 0<=u<20:
            def go(u=u,i=i): e=C1(u/4)*C1((20-u)/8); bits(s,[('heart',CF+[0,37+h+u*.5,0]+face(s,CF)@np.array([(-3 if i%2 else 3),0,0]),face(s,CF)@Rz(7*math.sin(u*.4)),.95*e)]); s.ring(CF[0],CF[2],6+8*C1(u/9),2.4,('P1','P2','P3'),keep=C1((18-u)/10),wob=.7)
            film.late(s,film.BODY,go)
_F7={}
def F7():
    if not _F7:
        fc=lambda c,n:{q:v[np.arange(int(n*SR)+1)%(len(v)-1)] for q,v in c.items()}; n0=int(S0)+2; mid=int(LEN-24-24)+4
        _F7['a']=solve(chain([rep(ready(),n0),eye_start(),rep(eye(),mid),eye_throw(),rep(ready(),30)],2)); _F7['fp']=fpsolve(fjoin([fc(fidle(),n0),feye_start(),fc(feye(),mid),feye_throw(),fc(fidle(),30)],2))
        b=rep({**eye(),'up':eye()['up']*0,'air':eye()['air']*0},140); wk=rep(walk(28,1.9,14.),140); w=over(b,wk); _F7['w']=solve(w)
    return _F7
SEGS=[dict(v='hero',t0=0,t1=250,label='7  Eye of the Storm',sub='8 seconds, radius 5'),dict(v='top',t0=40,t1=110,label='From above: the storm is her pinwheel, and she is the pearl'),dict(v='slow',t0=19,t1=58,speed=.45,label='Slow: they are swept off their feet'),dict(v='slowt',t0=END-22,t1=END+20,speed=.4,label='Slow: the wind becomes two great wings, and they clap'),dict(v='heap',t0=END+14,t1=END+64,speed=.8,label='One heap'),dict(v='walk',t0=10,t1=110,label='It walks with her, and so do they',sub='upper body only, her legs are free'),dict(v='others',t0=6,t1=END+50,speed=1.3,label='What others see (a little faster)'),dict(v='fp',t0=8,t1=END+46,label='What she sees'),dict(v='friend',t0=20,t1=110,label='What the friend inside sees')]
def draw(seg,t):
    A=F7(); v=seg['v']; u=t-S0
    if v=='walk':
        F=A['w']; c=at(F,t)[0]['base'][1]*[1,0,1]; cam=orbit(c,cam_keys([(10,(-50,236,58,36,0,50)),(110,(-86,240,62,36,0,50))],t)); s=stage_(t,cam,(0,c[2]),near=60); world(s); put(s,F,t); storm(s,c,22+t*1.); 
        for i,p in enumerate(((-70.,-120.),(74.,-190.),(66.,-60.),(-78.,-230.),(20.,-300.))):
            hit=next((q for q in np.arange(-22,t+.01,1.) if np.hypot(p[0]-at(F,max(0,q))[0]['base'][1][0],p[1]-at(F,max(0,q))[0]['base'][1][2]+(1.9*min(0,q)*-1))<98),None); y0=math.degrees(math.atan2(-(p[0]-c[0]),p[1]-c[2]))
            if hit is None:
                if np.linalg.norm([p[0]-s.eye[0],p[1]-s.eye[2]])>60: person(s,'grump',p,y0,t,zwalk(t,i))
            else: ch=at(F,max(0,hit))[0]['base'][1]; dx,dz=p[0]-ch[0],p[1]-ch[2]; a_,r_,h_,k_=swept(i,t-hit,math.degrees(math.atan2(dx,-dz)),np.hypot(dx,dz)); carried(s,t,i,a_,r_,h_,k_,c=(c[0],c[2]),y0=y0)
        COST[t]=cost(s); return shoot(s)
    F=A['a']; fpv=v in('fp','friend'); ey=CF+[0,26,0]
    if v=='hero': cam=orbit((0,0,0),cam_keys([(0,(-30,120,26,34,0,46)),(24,(-24,140,30,38,0,50)),(46,(-6,238,64,44,0,54)),(100,(34,262,84,40,0,54)),(150,(64,246,60,42,0,54)),(178,(86,200,40,40,24,54)),(200,(98,190,40,28,44,52)),(222,(74,160,34,26,40,50)),(250,(48,142,30,28,24,48))],t))
    elif v=='top': cam=(np.array([0,330.,34+0*t]),0,84,44)
    elif v=='slow': cam=orbit((0,0,0),cam_keys([(19,(-34,170,60,34,0,46)),(42,(-10,226,92,42,0,48)),(58,(2,232,84,42,0,48))],t))
    elif v=='slowt': cam=orbit((0,0,0),cam_keys([(END-22,(150,180,54,48,20,56)),(END,(142,190,50,40,30,56)),(END+20,(118,180,40,26,50,54))],t))
    elif v=='heap': cam=orbit(HEAP,cam_keys([(END+14,(54,110,30,18,0,46)),(END+64,(20,96,26,20,0,46))],t))
    elif v=='others': c=np.array([210,30,-196.]); cam=(c,*aim(c,(0,46,-10)),58)
    else: cam=eyecam((0,27+0*t,0),0,5) if v=='fp' else eyecam(ey,146,-8,76)
    s=stage_(t,cam,(0,-10),near=9 if fpv else 56,cloud=.75); world(s); up=0.
    storm(s,(0,0,0),u,fpv)
    if v=='fp':
        foes(s,u,20); mate(s,u); fpdraw(s,A['fp'],t); 
        if -9<t-END<4: greatfp(s,t-END)
        return look(s,*cam)
    W=put(s,F,t); foes(s,u,60 if v!='friend' else 24); 
    if v=='friend':
        k=0
        for i in range(1,9): friendheal(s,ey,146,u-i*20.,seed=i)
        return look(s,*cam)
    mate(s,u); greatwings(s,(0,0,0),t-END,dy=W['base'][1][1]); 
    if 0<=t-END<8: q=np.array([0,30,-30.]); curls(s,q,t-END,7,9.,8,seed=5,size=1.4,flat=.4); burst(s,(0,34,-20),t-END,10,9.,20,seed=8,size=1.4,up=.7,dirn=(0,0,-.8))
    COST[t]=cost(s); return shoot(s)
def greatfp(s,u):
    """in her own view the great wings only brush the two sides of the screen"""
    k=S1((u+9)/9.); L=[]
    for sg in(1,-1):
        for i in range(3): x=sg*(58-20*k+i*7); L.append(('down' if i%2 else 'downm',np.array([x,14+i*17-10*k,-62-26*k]),Rz(-sg*(20+26*k+i*13)),7.5*C1((4-u)/3)*C1((u+9)/3)))
    bits(s,L)
if __name__=='__main__':
    a=sys.argv
    if a[1]=='p': F=solve(CL[a[2]][0](),loop=bool(CL[a[2]][1])); poses(F,[float(v) for v in a[3].split(',')],[float(v) for v in a[4].split(',')],h=36,dist=132)
    else: main(sys.modules['__main__'])
