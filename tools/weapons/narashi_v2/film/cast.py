"""Everybody else. Original pixel art, stand-ins for the film."""
from nara import *; import nara
NS=('north','south')
P=dict(w0=(255,255,255),w1=(243,248,247),w2=(221,232,234),w3=(188,205,214),p0=(255,246,236),p1=(255,217,192),p2=(253,178,154),p3=(242,132,124),l1=(140,207,120),l2=(79,159,92),g1=(239,195,92),g2=(201,143,56))
def cut(fn):
    def p(f,i,j,w,h): return fn(w-1-i if f=='north' else i,h-1-j,f) if f in NS else (228,218,189)
    return p
def cross(m,b,w,h,fn,px=1.,y0=0.,o=(0,0),yaw=45):
    """two crossed cut-out plates, like a plant"""
    n,k=int(round(w/px)),int(round(h/px))
    for a in(yaw,yaw+90): m.box(b,(o[0]-w/2,y0,o[1]-.05),(o[0]+w/2,y0+h,o[1]+.05),cut(lambda i,j,f:fn(i,j,n,k)),px=px,only=NS,rot=Ry(a),piv=(o[0],y0,o[1]))
def sheep3():
    m=Model('sheep',128); r=np.random.default_rng(7); wo=lambda f,i,j,w,h:P['w0'] if (i//2+j//2)%3 else P['w1'] if j<h-2 else P['w2']; sk=lambda f,i,j,w,h:jit((214,178,158),r.uniform(-.03,.03))
    B=m.bone; B('s',None,(0,0,0)); B('s_wool','s',(0,13,0)); B('s_head','s',(0,15,-6)); m.box('s',(-3.6,8.5,-7),(3.6,15.5,7),sk)
    m.box('s_wool',(-5.4,7.6,-8.4),(5.4,18,8.4),wo); m.box('s_wool',(-4.4,17.5,-7.2),(4.4,19.2,7.2),wo); m.box('s_wool',(-6.2,9.4,-7.),(6.2,16.4,7.),wo)
    def fc(f,i,j,w,h):
        if f=='north': return (30,28,34) if j==2 and i in(0,5) else (250,250,250) if j==2 and i in(1,4) else (232,160,160) if j==4 and i in(2,3) else sk(f,i,j,w,h)
        return sk(f,i,j,w,h)
    m.box('s_head',(-3,13,-12),(3,19,-6),fc); m.box('s_head',(-3.6,16.6,-10.6),(3.6,20.6,-5.6),wo); 
    for s_ in(1,-1): m.box('s_head',(s_*3 if s_>0 else -5,16,-8.6),(5 if s_>0 else -3,17.4,-7.2),sk)
    for i,(x,z) in enumerate(((2.6,-5),(-2.6,-5),(2.6,5),(-2.6,5))): b=B('s_leg%d'%i,'s',(x,8.5,z)); m.box(b,(x-1.4,0,z-1.4),(x+1.4,8.6,z+1.4),lambda f,i,j,w,h:(70,60,62) if j>h-2 else sk(f,i,j,w,h))
    return m.ready()
def plant(kind):
    m=Model(kind,128); m.bone('p',None,(0,0,0)); r=np.random.default_rng(sum(map(ord,kind)))
    if kind=='sapling': cross(m,'p',14,14,lambda i,j,n,k:(120,88,54) if j<5 and i in(6,7) else None if j<4 or math.hypot(i-6.5,(j-8.5)*1.15)>5.4+((i*7+j*3)%3)*.5 else (P['l1'] if (i+j*2)%5<2 else P['l2'] if (i*2+j)%4 else (58,118,70)))
    if kind=='tree': m.box('p',(-2,0,-2),(2,16,2),lambda f,i,j,w,h:(120,88,54) if (i+j//2)%3 else (98,70,44)); m.box('p',(-10,13,-10),(10,25,10),lambda f,i,j,w,h:None if (i*5+j*3)%17==0 else P['l1'] if (i//2+j//2)%4==0 else P['l2'] if (i+j)%3 else (58,118,70)); m.box('p',(-6,25,-6),(6,31,6),lambda f,i,j,w,h:P['l1'] if (i//2+j//2)%3==0 else P['l2'])
    if kind in('pot','potb'):
        m.box('p',(-3,0,-3),(3,5.5,3),lambda f,i,j,w,h:(176,94,64) if j>1 else (200,112,78)); c=(P['p2'],P['p1']) if kind=='pot' else ((250,214,96),(255,240,170))
        cross(m,'p',9,11,lambda i,j,n,k:P['l2'] if j<6 and (i==4 or j in(2,3) and i in(2,3,5,6)) else c[0] if 5<=j<=9 and abs(i-4)+abs(j-7)<=2 else c[1] if j==7 and i==4 else None,y0=5.)
    if kind in('flower','flowerb','flowerc'):
        c=dict(flower=(P['p2'],P['p0']),flowerb=((250,214,96),(255,246,200)),flowerc=((170,196,250),(236,242,255)))[kind]; cross(m,'p',9,12,lambda i,j,n,k:c[1] if (i,j)==(4,9) else c[0] if abs(i-4)+abs(j-9)<=2 else P['l2'] if j<8 and i==4 or j in(3,4) and i in(3,5) or j==5 and i in(2,6) else None)
    if kind=='grass': cross(m,'p',12,9,lambda i,j,n,k:(P['l1'] if j>4 else P['l2']) if (i*5)%7<3 and j<4+(i*3)%6 else None)
    if kind=='fire': pass
    return m.ready()


def fire(fr):
    m=Model('fire%d'%fr,128); m.bone('p',None,(0,0,0)); r=np.random.default_rng(fr+4); H=r.integers(6,15,14)
    def f(i,j,n,k):
        h=H[i%14]*(1-.35*abs(i-6.5)/6.5)
        return None if j>h else (255,246,190) if j<h*.3 else (255,190,80) if j<h*.62 else (238,112,48)
    cross(m,'p',14,15,f); return m.ready()
GR=dict(sk='86a56a',sk2='6f8d57',ha='57743f',ha2='638249',ha3='4a6535',ck='86a56a',li='3b4a2c',ey='1d1a1a',wh='4f6a92',wh2='43597c',or1='4f6a92',or2='43597c',tr='3a4f74',bl='4a4468',bl2='3f3a5a',sh='4a4650',sh2='3a3640')
FR=dict(sk='c98f68',sk2='b57d58',ha='2a2430',ha2='38303f',ha3='1f1a25',or1='7486c8',or2='6475b6',wh='f3f1ea',wh2='dcd8cc',tr='dfe6ff',bl='5b5148',bl2='4e453d',sh='c9c2b4',sh2='a39c8e',ck='c98f68',li='9a5a4c',ey='2b2024')
VI=dict(sk='c79a78',sk2='b08463',ha='6b4a33',ha2='7a573e',ha3='5a3d2a',or1='7d5a4a',or2='6c4c3e',wh='a9836a',wh2='8a6650',tr='4f3a30',bl='6b4b40',bl2='5b3f36',sh='4a3a34',sh2='3a2d28',ck='c79a78',li='8a5a48',ey='2b3a24')
def sproutling():
    """stand-in for a creeper: a nervous hedge on four feet with a fuse. Our own little beast"""
    m=Model('sprout',128); B=m.bone; r=np.random.default_rng(8); lf=lambda f,i,j,w,h:jit([(98,170,84),(82,150,74),(118,190,96),(70,132,66)][(i*3+j*5+(i*j)%3)%4],r.uniform(-.04,.04)); B('c',None,(0,0,0)); B('c_body','c',(0,6,0)); B('c_head','c_body',(0,18,0)); B('c_fuse','c_head',(0,27,0))
    m.box('c_body',(-3.5,5,-2.5),(3.5,18,2.5),lf); m.box('c_body',(-4.2,10,-3.2),(4.2,13,3.2),lf)
    def fc(f,i,j,w,h):
        if f=='north':
            if j in(3,4) and i in(1,2,6,7): return (250,250,240) if (j==3 and i in(1,7)) else (24,34,24)
            if j==6 and 3<=i<=5: return (24,34,24)
            if j==7 and i in(3,5): return (24,34,24)
        return lf(f,i,j,w,h)
    m.box('c_head',(-4.5,18,-4.5),(4.5,27,4.5),fc); m.box('c_fuse',(-.5,27,-.5),(.5,31,.5),lambda f,i,j,w,h:(255,120,70) if j==0 else (222,208,178)); 
    for s_ in(1,-1): m.box('c_fuse',(0 if s_>0 else -3.4,27.2,-.05),(3.4 if s_>0 else 0,30,.05),cut(lambda i,j,f,s_=s_:None if abs(j-1)>((i if s_>0 else 2-i)<2) else (118,190,96)),only=NS)
    for i,(x,z) in enumerate(((2.2,-3.2),(-2.2,-3.2),(2.2,3.2),(-2.2,3.2))): b=B('c_leg%d'%i,'c',(x,6,z)); m.box(b,(x-2,0,z-2),(x+2,6,z+2),lf)
    return m.ready()
def hen():
    m=Model('hen',64); B=m.bone; B('h',None,(0,0,0)); B('h_head','h',(0,9,-3)); w=lambda f,i,j,ww,h:(250,248,240) if (i+j*2)%5 else (232,226,214); m.box('h',(-3,4,-4),(3,10,4),w); m.box('h',(-2,7,4),(2,12,6),w)
    m.box('h_head',(-2,9,-6),(2,15,-3),lambda f,i,j,ww,h:(24,22,26) if f in('east','west') and j==2 and i==(1 if f=='west' else 1) else w(f,i,j,ww,h)); m.box('h_head',(-1.5,11,-8),(1.5,13,-6),lambda *a:(246,176,62)); m.box('h_head',(-.6,15,-5.5),(.6,17,-3),lambda *a:(224,60,60)); m.box('h_head',(-1,9.5,-7),(1,11,-6),lambda *a:(224,60,60))
    for s_,n in((1,'r'),(-1,'l')): b=B('h_w'+n,'h',(s_*3,9.5,0)); m.box(b,(3 if s_>0 else -4,5,-3),(4 if s_>0 else -3,9.6,3),w); b=B('h_l'+n,'h',(s_*1.5,4,0)); m.box(b,(s_*1.5-.5,0,-.5),(s_*1.5+.5,4,.5),lambda *a:(246,176,62)); m.box(b,(s_*1.5-1.,0,-2),(s_*1.5+1.,.6,.5),lambda *a:(246,176,62))
    return m.ready()
def fish():
    m=Model('fish',64); B=m.bone; B('f',None,(0,0,0)); B('f_tail','f',(0,0,3)); c=lambda f,i,j,w,h:(255,150,60) if (i//2)%2 else (255,244,230); m.box('f',(-1,-2,-4),(1,2,3),c); m.box('f_tail',(-.1,-2.,3),(.1,2.,6),lambda f,i,j,w,h:(255,150,60),only=('east','west')); return m.ready()
_g0=nara.G
def G(n):
    if n in('staff','staff1','staff2','body'): return _g0(n)
    if n not in nara._K: nara._K[n]=body(FR,'friend') if n=='friend' else body(GR,'grump') if n=='grump' else body(VI,'villager') if n=='villager' else sheep3() if n=='sheep' else sproutling() if n=='sprout' else hen() if n=='hen' else fish() if n=='fish' else fire(int(n[4:])) if n[:4]=='fire' else plant(n)
    return nara._K[n]
WV=2*math.pi/20
def person(s,kind,pos,yaw=0.,t=0.,L=None,h=0.,spin_=0.,tilt=(0,0),flash=0.,shadow=True,hurt=0.,scale=1.,near=0.):
    m=G(kind); M=(Ry(-yaw-spin_)@Rx(tilt[0])@Rz(tilt[1]),np.array([pos[0],h,pos[1]],float)); M=(M[0]*scale,M[1]); W=m.world({k:(v,np.zeros(3)) if not isinstance(v,tuple) else v for k,v in (L or {}).items()},M); g=m.geo(W,s.tex)
    if near and np.linalg.norm(np.array([pos[0],h+16,pos[1]])-s.eye)<near: return W
    if hurt>0: g=(*g[:3],np.full_like(g[3],s.tex.add(tinted(m,hurt))),g[4])
    if flash: g=(g[0],g[1],np.zeros_like(g[2])+[PI['H']+.5,.5],np.zeros_like(g[3]),1.)
    s.add((*g,'mob') if getattr(s,'nearhide',1) else g)
    if shadow: s.shadow(g[0])
    return W
def stand(t,sd=0.,k=1.): b=math.sin(t*WV*.5+sd); return dict(waist=Rx(1.2*b),head=Ry(6*math.sin(t*.05+sd))@Rx(-2*b),rightArm=Rx(4*b)@Rz(3+b),leftArm=Rx(-4*b)@Rz(-3-b))
def walkL(t,sp=1.,arms=1.,sd=0.): w=math.sin(t*WV*sp*1.25+sd); return dict(rightLeg=Rx(32*w),leftLeg=Rx(-32*w),rightArm=Rx(-28*w*arms)@Rz(3),leftArm=Rx(28*w*arms)@Rz(-3),head=Rx(1.5*abs(w)))
def zwalk(t,sd=0.,k=1.): w=math.sin(t*WV*.9+sd)*k; return dict(rightLeg=Rx(24*w),leftLeg=Rx(-24*w),rightArm=Rx(86+5*w),leftArm=Rx(80-5*w),head=Rz(7*math.sin(t*.11+sd))@Rx(4),waist=Rz(3*w)@Rx(-4))
def dizzy(t,k=1.,sd=0.): w=math.sin(t*.9+sd); return dict(rightArm=Rx(20*w)@Rz(96*k),leftArm=Rx(-20*w)@Rz(-92*k),rightLeg=Rz(16*k)@Rx(14*w),leftLeg=Rz(-14*k)@Rx(-14*w),head=Rz(22*k*math.sin(t*.5+sd))@Rx(-14*k),waist=Rz(8*k*math.sin(t*.5)))
@functools.lru_cache(None)
def _tint(k,q):
    m=_byid[k]; t=m.tex[0].copy(); t[...,:3]=(t[...,:3]*(1-q)+np.array((235,52,40))*q).astype(np.uint8); return np.ascontiguousarray(t)
_byid={}
def tinted(m,k): _byid[m.name]=m; return _tint(m.name,round(min(1,k)*4)/4*.62)
def quad4(s,kind,pos,yaw,t=0.,h=0.,walk=0.,L=None,tilt=(0,0),shadow=True,hurt=0.):
    """sheep, hen, sprout, fish: root bone first"""
    m=G(kind); root=m.bn[0]; w=math.sin(t*WV*1.6)*walk*34; X={b:(Rx(w*(1 if b[-1] in'03r' else -1)),np.zeros(3)) for b in m.bn if '_l' in b}; X.update({k:(v,np.zeros(3)) if not isinstance(v,tuple) else v for k,v in (L or {}).items()}); W=m.world(X,(Ry(-yaw)@Rx(tilt[0])@Rz(tilt[1]),np.array([pos[0],h,pos[1]],float))); g=m.geo(W,s.tex)
    if hurt>0: g=(*g[:3],np.full_like(g[3],s.tex.add(tinted(m,hurt))),g[4])
    s.add((*g,'mob') if getattr(s,'nearhide',1) else g)
    if shadow: s.shadow(g[0])
    return W
from art0 import scenery
_w={}
def world(s,run=False,extra=None):
    k=(run,extra)
    if k not in _w: _w[k]=scenery(run)
    m=_w[k]; g=m.geo(m.world({}),s.tex,0.); s.add((*g,'far'))
def runworld(s,z,L=900):
    k=int(round(z/L)); m=_w.get((True,None)) or _w.setdefault((True,None),scenery(True))
    for i in(k-1,k,k+1): g=m.geo(m.world({},(np.eye(3),np.array([0,0,i*L],float))),s.tex,0.); s.add((*g,'far'))
