"""2 Bubble Stream. The server lets the first bubble go on tick 0 of every tap (3 or 4 bubbles, one a tick) and allows a new tap after 220 ms = 5 ticks. So every clip starts in the strike; the next may start from tick 4."""
from k1 import *
import k1
AIM=dict(KR,two=0,yaw=-8,twist=22,lean=7,side=0,hx=0,hz=-.8,hy=0,hp=0,hr=0,up=-.9,fr=(3.8,4.6,0),fl=(-3.4,-4.2,0),ra=(-4,86),phi=-2,el=9,roll=62,sl=1.,la=(58,64))
def shot(K,n=24):
    """strike 0 to 4, points until 12 (today's 600 ms), home by 24"""
    return pin(keys(n,{0:dict(AIM,**K[0]),**{k:v for k,v in K.items() if k},8:dict(AIM,up=-.7),12:dict(AIM,up=-.5,lean=4),16:dict(AIM,ra=(-8,64),phi=-40,el=30,roll=30,twist=8,lean=2,up=-.3,la=(30,40),two=.25),24:KR}),None,ready(),k1=7)
def shot_a():
    """straight from the hip: a fencer's thrust, her whole side goes with it"""
    return shot({0:dict(ra=(6,74),el=14,phi=4,twist=8,lean=3,bs=.45,cr=0,lw=-30,sl=-1.),1.5:dict(ra=(-6,92),el=6,phi=-4,twist=32,lean=13,hz=-2.2,up=-1.8,sl=3.,la=(74,58),bs=.5),4:dict(ra=(-4,88),el=11,twist=26,lean=9,bs=1.2,lw=0),6.5:dict(bs=.95,sl=1.)})
def shot_b():
    """a backhand swipe, left to right, like wiping a table with water"""
    return shot({0:dict(ra=(-46,78),el=16,phi=-58,roll=20,twist=-20,side=-5,lean=4,la=(20,30),bs=.45,lw=-30),1.5:dict(ra=(-10,90),phi=-8,el=9,twist=10,roll=60,bs=.5),3:dict(ra=(20,90),phi=26,el=7,twist=36,side=5,roll=88,lean=10,up=-1.5,la=(84,72),bs=1.1,lw=0),5.5:dict(ra=(8,88),phi=12,twist=30,side=2,bs=1.)})
def shot_c():
    """both hands, down from the shoulder, up on her toes"""
    return shot({0:dict(two=1,ls=9,ra=(-12,96),el=50,phi=-10,roll=40,twist=-2,lean=-3,up=.6,hz=.6,bs=.45,lw=40),1.5:dict(two=1,ra=(-12,86),el=8,phi=-6,lean=16,up=1.0,hz=-1.6,hp=-6,bs=.5,sl=1.),3.5:dict(two=1,ra=(-12,82),el=2,lean=14,up=-1.6,bs=1.15,lw=0),6:dict(two=.6,el=8,lean=9)})
def shot_d():
    """scooped up from below, back foot kicks up"""
    return shot({0:dict(ra=(2,62),el=-16,phi=6,roll=100,twist=6,lean=14,up=-2.6,hz=-1.,la=(30,70),bs=.45,lw=-40),1.5:dict(ra=(-2,96),el=16,phi=-2,twist=26,lean=6,up=.3,fr=(3.6,6.5,2.6),la=(80,80),bs=.5),3.5:dict(ra=(-2,104),el=30,lean=-4,up=.4,fr=(3.6,7.4,4.6),hp=-6,side=-4,la=(90,92),bs=1.15,lw=0),6:dict(ra=(-4,92),el=16,fr=(3.8,5.4,1.0),lean=3)})
def gun(n=40):
    """held down: braced wide, both hands, the staff bucks with every burst (one each 5 ticks) and the crescent runs round the ring like a revolver. She is having the time of her life"""
    c=hold(dict(AIM,two=1,ls=8.,yaw=-20,twist=16,lean=12,side=-2,up=-2.3,hz=-.6,fr=(4.6,5.6,0),fl=(-4.0,-5.2,0),ra=(-16,82),phi=-3,el=8,roll=66,sl=.5,hp=-2),n); t=T(n); q=(t%5)/5; k=np.exp(-q*3.2)*(1-np.exp(-q*30)); w=2*np.pi*t/40
    c['sl']-=2.6*k; c['el']+=6*k+2.2*np.sin(3*w); c['lean']-=5*k; c['hz']+=1.2*k; c['twist']-=5*k; c['up']+=.7*k-.3; c['hp']+=3.5*k; c['hr']+=5*np.sin(w); c['hy']+=6*np.sin(w-.5); c['phi']+=5*np.sin(w)+1.5*np.sin(4*w); c['side']+=2.5*np.sin(w+.5); c['hx']+=.8*np.sin(w); c['bs']=1.05-.55*np.exp(-((t%5)/1.6)); c['lw']=-26*k; c['cr']=45*(np.floor(t/5+1e-6)+S1((t%5)/2.2)); c['fl'][:,1]-=.5*np.sin(w)**2; return c
def gun_end(n=20):
    """lets go: blows the smoke (a bubble) off the ring"""
    g=gun(); s0=dict(AIM,two=1,ls=8.,yaw=-20,twist=16,lean=12,side=-2,up=-2.3,hz=-.6,fr=(4.6,5.6,0),fl=(-4.0,-5.2,0),ra=(-16,82),phi=-3,el=8,roll=66,sl=.5,hp=-2)
    return pin(keys(n,{0:s0,4:dict(two=.4,ra=(-10,80),el=40,roll=40,lean=-2,twist=6,up=-.6,hp=2,bs=1.25),8:dict(two=0,ra=(-12,76),el=62,phi=-14,hp=4,lean=2,up=0,la=(40,50),bs=1.),12:dict(ra=(-14,60),el=60,phi=-60,two=.4),20:KR}),{**g},ready(),k0=2,k1=6)
CL=dict(shot_a=(shot_a,0),shot_b=(shot_b,0),shot_c=(shot_c,0),shot_d=(shot_d,0),gun=(gun,1),gun_end=(gun_end,0))
# ---------------------------------------------------------------- her view
def fshot(K,n=24): 
    c=fpkeys(n,{**K,9:dict(g=(22,-19.5,-35),rx=-18,rz=-10,ry=152,bs=1.),12:dict(g=(22.5,-20,-34),rx=-12),20:{},24:{}}); return fppin(c,False,True,k1=8)
def fshot_a(): return fshot({0:dict(g=(23,-20,-33),rx=-14,rz=-6,ry=152,bs=.45,lw=-20),1.5:dict(g=(19.5,-16.5,-42),rx=-36,rz=0),4:dict(g=(21,-18,-38),rx=-26,rz=-5,bs=1.2,lw=0)})
def fshot_b(): return fshot({0:dict(g=(18.5,-19.5,-34),rx=-20,rz=12,ry=140,bs=.45),2:dict(g=(23,-17.5,-38),rx=-26,rz=-18),4:dict(g=(25,-18.5,-36),rx=-20,rz=-26,bs=1.1)})
def fshot_c(): return fshot({0:dict(g=(22,-14,-33),rx=6,rz=-6,ry=152,bs=.45,lw=20),1.5:dict(g=(20,-18.5,-41),rx=-40,rz=-3),4:dict(g=(20.5,-20.5,-39),rx=-34,rz=-5,bs=1.15,lw=0)})
def fshot_d(): return fshot({0:dict(g=(23,-26,-33),rx=-50,rz=-12,ry=160,bs=.45),1.5:dict(g=(21,-19,-39),rx=-24,rz=-4),4:dict(g=(21.5,-15.5,-37),rx=-6,rz=-6,bs=1.15)})
FG=dict(g=(20.5,-18.5,-38),rx=-26,rz=-5,ry=152)
def fgun(n=40): c=fpkeys(n,{0:FG}); t=T(n); q=(t%5)/5; k=np.exp(-q*3.2)*(1-np.exp(-q*30)); w=2*np.pi*t/40; c['g'][:,2]+=4.*k; c['g'][:,1]+=.8*k+.5*np.sin(2*w); c['g'][:,0]+=.5*np.sin(3*w); c['rx']+=9*k; c['rz']+=2.4*np.sin(w); c['bs']=1.05-.55*np.exp(-((t%5)/1.6)); c['lw']=-20*k; c['cr']=45*(np.floor(t/5+1e-6)+S1((t%5)/2.2)); return c
def fgun_end(n=20): return fppin(fpkeys(n,{0:FG,5:dict(g=(21,-15,-34),rx=2,rz=-4,bs=1.25),10:dict(g=(22,-16,-33),rx=0,bs=1.),20:{}}),False,True,k1=7)
FPC=dict(shot_a=(fshot_a,0),shot_b=(fshot_b,0),shot_c=(fshot_c,0),shot_d=(fshot_d,0),gun=(fgun,1),gun_end=(fgun_end,0))
# ---------------------------------------------------------------- effects. 16 units = 1 block
SPD=1.6*16; BD=.45*16
def shotfx(s,o,line,d,t,n=4,seed=0,stop=None,pal='n',fp=False,ring=None,shimmer=False,hits=True):
    """one tap. o = where the lantern is at tick 0, line = where the server starts it, d = aim. Bubbles leave on ticks 0,1,2,3, come out of the ring and join the server's line within 3 blocks. stop = distance until they meet something"""
    o=np.asarray(o,float); line=np.asarray(line,float); d=nrm(d)
    if t<0: return
    if t<5.5 and not fp: R=along(d); band(s,o+d*(3+2.2*t),(3.2+1.7*t)*(1 if t<4 else .9),2.6*C1((5.5-t)/3),pal,100*C1((5.8-t)/2.5),10,.25,tilt=R)
    if not fp: drops(s,o+d*3,d,t,seed)
    for i in range(n):
        u=t-i
        if u<0: continue
        r=rnd(seed,i,5); j=np.array([r.normal(),r.normal(),r.normal()])*2.5*D*.5; di=nrm(d+j); D_=stop[i] if isinstance(stop,(list,tuple)) else stop if stop else 512.; h=u*SPD; k=1-S1((h-4)/44.); of=(o-line)*k
        if h<D_:
            p=line+di*h+of; z=BD*(.42+.58*S1(u/2.6))*(1 if not fp else .35+.65*S1(u/3.2)); st=1+.55*math.exp(-u/1.6); wb=.06*math.sin(u*1.7+i)
            if not hasattr(s,'near') or np.linalg.norm(p-s.eye)>(7 if fp else 16): bub(s,p,z,pal,t*3+i*5,(1/math.sqrt(st)+wb,1/math.sqrt(st)-wb,st),R=along(di)@Rx(90))
            if shimmer: sparks(s,p,t+i*3,3,5,seed+i)
        elif hits: popball(s,line+di*D_,BD*1.35,pal,u-D_/SPD,6,seed*7+i,1.15,8)
@functools.lru_cache(None)
def _al(k): d=np.array(k); y=math.degrees(math.atan2(-d[0],-d[2])); x=math.degrees(math.asin(max(-1,min(1,d[1])))); return Ry(y)@Rx(x)@Rx(-90)
def along(d): return _al(tuple(np.round(nrm(d),4)))
def dirnow(F,t): return None
import nfx
SOAPL=[[(2.6,1.3,-1.8,1.32),(-2.7,.6,-2.2,.74),(3.4,5.4,.2,.62)],[],[(.4,33.0,-.4),(-2.8,32.4,1.8),(0,25.2,-4.8),(1.4,22.6,-3.8)]]
def soap(s,W,st,t,grow=1.,k=1.,off=0.):
    """foam on a mob, in three stages: a heap on one foot and a splash on the other; a thick foam ring round the waist; a foam hat and a foam beard. W = its bones"""
    L=[]; r=np.random.default_rng(3)
    for lv in range(st):
        g_=grow if lv==st-1 else 1.
        for i,q in enumerate(SOAPL[lv]):
            b=('rightLeg' if q[0]>0 else 'leftLeg') if lv==0 else 'head'; R,p=W[b]; z=(5.6,6.,6.4)[lv]*(q[3] if lv==0 else 1.18 if i in(0,2) else .88)*g_*k*(1+.06*math.sin(t*.35+i*2)); L.append((R@np.array(q[:3])+p,z))
    if st>=2: R,p=W['body']; z=.92*(grow if st==2 else 1.)*k*(1+.03*math.sin(t*.35+1)); softput(s,nfx.soapbelt(nfx.SOAPA[0]),R,R@np.array([0,12.6,0.])+p,z) if z>.05 else None
    softfoam(s,L)                                                          # Kyle 2026-12-24: the first foam, only see-through
def foe(s,p,yaw,t,sd=0.,hurt=0.,st=0,grow=1.,L=None,h=0.,walk=1.,knock=0.):
    q=np.array([p[0],0,p[1]],float); L=L or zwalk(t,sd,walk)
    if hurt>0: L=dict(L); L['waist']=Rx(10*hurt)@L.get('waist',np.eye(3)); L['head']=Rx(16*hurt)@L.get('head',np.eye(3))
    W=person(s,'grump',(q[0],q[2]),yaw,t,L,h=h,hurt=hurt)
    if st: soap(s,W,st,t,grow)
    return W
if __name__=='__main__' and len(sys.argv)>1 and sys.argv[1]=='p': main(sys.modules['__main__'])
EYE=np.array([0,25.9,0.]); HAND=np.array([4.,-2.4,0])
def server_line(eye,d): d=nrm(d); r=nrm(np.cross(d,[0,1.,0])); return np.asarray(eye,float)+d*9.6+r*4+[0,-2.4,0]
class Fight:
    """taps (tick, bubbles, target) at foes (x, z, walks towards her at speed). Works out who is hit when, with the server's own rules"""
    def __init__(s,shots,foes_,eye=None,stop=26.,keep=6.5):
        s.S=[]; s.foes=foes_; s.eye=eye or (lambda t:EYE); s.hits=[[] for _ in foes_]; s.stop=stop
        for i,(t,n,k) in enumerate(shots):
            e=np.asarray(s.eye(t),float); p=s.pos(k,t+6); a=server_line(e,p+[0,17,0]-e); L=np.linalg.norm(p+[0,17,0]-a)-keep; th=t+L/SPD; p=s.pos(k,th); a=server_line(e,p+[0,17,0]-e); d=nrm(p+[0,17+(i%3-1)*3,0]-a); L=np.linalg.norm(p+[0,17,0]-a)-keep; s.S.append((t,n,k,a,d,L,i))
            for j in range(n): s.hits[k].append(t+j+L/SPD)
        s.st=[]
        for h in s.hits:                                        # one new soap stage at most every 15 ticks (750 ms), three at most
            o=[]
            for x in sorted(h):
                if len(o)<3 and (not o or x-o[-1]>=15): o.append(x)
            s.st.append(o)
    def pos(s,k,t):
        x,z,v=s.foes[k][:3]; d=math.hypot(x,z); q=max(0,d-v*max(0,t)-s.stop)+s.stop if v else d; return np.array([x/d*q,0,z/d*q])
    def draw(s,sc,t,lan,pal='n',shimmer=False,skip=(),fp=False,foes_=True):
        for (t0,n,k,a,d,L,i) in s.S:
            if -.01<=t-t0<n+30: shotfx(sc,lan(t0+1.4),a,d,t-t0,n,i,L,pal,shimmer=shimmer,fp=fp)
        if not foes_: return
        for k in range(len(s.foes)):
            p=s.pos(k,t); e=np.asarray(s.eye(t),float); y=math.degrees(math.atan2(-(p[0]-e[0]),(p[2]-e[2]))); H=[x for x in s.hits[k] if x<=t]; ht=C1(1-(t-H[-1])/5) if H else 0.; n=sum(1 for x in s.st[k] if x<=t); g=C1((t-s.st[k][n-1])/5)*(1+.3*math.sin(math.pi*C1((t-s.st[k][n-1])/6))) if n else 1.; b=nrm([p[0]-e[0],0,p[2]-e[2]])*2.2*ht
            if np.linalg.norm(p+[0,16,0]-sc.eye)>40: foe(sc,(p[0]+b[0],p[2]+b[2]),y+(s.foes[k][3] if len(s.foes[k])>3 else 0),t,k*2.,ht if not n or H[-1]!=s.st[k][n-1] or 1 else 0,n,g,walk=1 if s.foes[k][2] else .15)
TA=[(12,3,0),(20,4,1),(28,3,0),(36,4,2),(44,3,1),(50,4,0),(55,3,2),(60,4,1),(65,3,0),(70,4,2)]; SC=(shot_a,shot_b,shot_c,shot_d); FC=(fshot_a,fshot_b,fshot_c,fshot_d); ORD=(0,1,2,0,3,1,0,2,3,1)
TG=[(8,3,0)]+[(13+5*i,(4,3)[i%2],(0,1,1,0,2,2,1,0,0,2)[i%10]) for i in range(11)]
FO=[(-26.,-172.,.75),(34.,-196.,.8),(2.,-232.,.9)]
def _tl():
    n=len(TA); a=seq([(ready(),0,1)]+[(SC[ORD[i]](),TA[i][0]) for i in range(n)]+[(ready(),94,1)],112,1.5); e=TG[-1][0]+5
    b=seq([(ready(),0,1),(shot_a(),8),(gun(),13,1),(gun_end(),e),(ready(),e+20,1)],e+34,1.5)
    wk=rep(walk(),96); top=seq([(rep(walk(),20),0,1)]+[(SC[ORD[i%10]](),10+7*i) for i in range(10)]+[(walk(),92,1)],96,1.5); w=over(top,wk)
    fa=fseq([(fidle(),0,1)]+[(FC[ORD[i]](),TA[i][0]) for i in range(n)]+[(fidle(),94,1)],112,1.5); fb=fseq([(fidle(),0,1),(fshot_a(),8),(fgun(),13,1),(fgun_end(),e),(fidle(),e+20,1)],e+34,1.5)
    z=lambda t:at(_F['w'],t)[0]['base'][1]
    _F.update(a=solve(a),b=solve(b),w=solve(w),fa=fpsolve(fa),fb=fpsolve(fb)); _F.update(ga=Fight(TA,FO),gb=Fight(TG,FO)); return _F
_F={}
def F_():
    if not _F: _tl()
    return _F
SEGS=[dict(v='a',t0=2,t1=98,label='2  Bubble Stream',sub='taps: four different shots, so a row never repeats'),dict(v='b',t0=0,t1=92,label='2  Bubble Stream',sub='held down: the machine gun'),dict(v='sa',t0=11,t1=49,speed=.33,label='Slow: hip, backhand, both hands, scoop'),dict(v='sb',t0=22,t1=42,speed=.33,label='Slow: the crescent turns like a revolver'),
 dict(v='w',t0=4,t1=92,label='While she walks',sub='upper body only, her legs keep walking'),dict(v='others',t0=4,t1=90,label='What others see'),dict(v='fpa',t0=2,t1=92,label='What she sees',sub='taps'),dict(v='fpb',t0=0,t1=90,label='What she sees',sub='held down')]
def draw(seg,t):
    A=F_(); v=seg['v']
    if v in('fpa','fpb'):
        F=A['f'+v[2]]; f=A['g'+v[2]]; k=sum(math.exp(-(t-q[0])/2.) for q in f.S if 0<=t-q[0]<9)*.35; tg=[q for q in f.S if q[0]<=t+3]; 
        aim_=[(q[0],f.pos(q[2],q[0])) for q in f.S]; ts=np.array([0]+[a[0] for a in aim_]); ys=np.array([0]+[math.degrees(math.atan2(a[1][0],-a[1][2])) for a in aim_]); ps=np.array([1.5]+[math.degrees(math.atan2(9,np.linalg.norm(a[1]))) for a in aim_]); yw=np.interp(t,ts-3,ys); pt_=np.interp(t,ts-3,ps)
        s=stage(t,eyecam(EYE,yw,pt_-k),(0,-120),sky=WARM,near=4); world(s); fpdraw(s,F,t); L=lambda t0:e2w(lanfp(F,t0),EYE,yw,pt_)
        f.draw(s,t,L,fp=True)
        for q in f.S:
            if 0<=t-q[0]<5: drops(s,lanfp(F,q[0])+[0,1,-2],[-.12,.05,-1],t-q[0],q[6],3,fp=True)
        return look(s,seg,t)
    if v=='w':
        F=A['w']; c=at(F,t)[0]['base'][1]; foes_=[(-40.,-330.),(44.,-390.),(6.,-470.)]; s=stage(t,orbit(c*[1,0,1],cam_keys([(4,(-46,120,24,22,16,48)),(92,(-128,128,30,24,60,50))],t)),c[[0,2]],sky=WARM,near=26); runworld(s,c[2]); put(s,F,t)
        if 'gw' not in A:
            A['gw']=[]
            for i in range(10): t0=10+7*i; b=at(F,t0)[0]['base'][1]; k=(0,1,0,2,1,1,2,0,2,1)[i]; p=np.array([foes_[k][0],17,foes_[k][1]]); a=server_line(b+EYE,p-b-EYE); A['gw'].append((t0,a,nrm(p-a),np.linalg.norm(p-a)-6,k,(3,4)[i%2]))
        for (t0,a,d,L,k,n) in A['gw']:
            if t>=t0: shotfx(s,lantern(F,t0+1.4),a,d,t-t0,n,int(t0),L)
        for k,p in enumerate(foes_): H=[q[0]+j+q[3]/SPD for q in A['gw'] if q[4]==k for j in range(q[5]) if q[0]+j+q[3]/SPD<=t]; ht=C1(1-(t-max(H))/5) if H else 0; foe(s,p,math.degrees(math.atan2(-(p[0]-c[0]),p[1]-c[2])),t,k,ht,min(3,int(len(H)/4+.8)) if H else 0)
        return shoot(s,seg,t)
    F=A['a' if v in('a','sa') else 'b']; f=A['ga' if v in('a','sa') else 'gb']
    K=dict(a=[(2,(36,112,22,24,10,46)),(34,(58,120,22,22,22,48)),(56,(120,126,30,22,60,52)),(98,(156,132,38,20,80,54))],sa=[(11,(52,92,16,22,12,46)),(30,(30,92,14,22,12,46)),(49,(60,96,16,22,14,46))],b=[(0,(60,112,18,22,12,46)),(26,(38,96,14,22,16,46)),(50,(150,120,32,24,70,52)),(92,(120,130,30,22,40,50))],sb=[(22,(48,70,18,23,16,44)),(42,(74,72,18,23,18,44))],others=[(0,(0,1,1,1,1,1))])[v]
    if v=='others': c=np.array([118,30,-96.]); y,p=aim(c,(0,18,-60)); cam=(c,y,p,60)
    else: cam=orbit((0,0,0),cam_keys(K,t))
    s=stage(t,cam,(0,-100),sky=WARM,near=22); world(s); put(s,F,t); f.draw(s,t,lambda q:lantern(F,q))
    if v=='others': person(s,'friend',(34,-14),14,t,stand(t))
    e=A['gb'].S[-1][0]+5
    if v in('b','others') and t>e+5: u=t-e-5; p=lantern(F,e+5)+[0,4+.9*u,0]; bub(s,p,7*C1(u/4+.2),'n',t) if u<16 else popball(s,p,7,'n',u-16,6,5,1.,8)
    return shoot(s,seg,t)
def lanfp(F,t):
    W,L=at(F,max(0,t)); R,p=W['staff']; m=G('staff'); X=m.world(L,(R*FS,p*FS)); return X['lantern'][0]@m.bones['bub'][1]+X['lantern'][1]
if __name__=='__main__': main(sys.modules['__main__'])
