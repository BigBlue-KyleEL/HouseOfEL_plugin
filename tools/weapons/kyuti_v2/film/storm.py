"""What the Eye of the Storm and Whirl share: blades of wind, the pinwheel on the ground, and somebody carried round in the wall."""
from k4 import *
import functools
Z3=np.zeros(3)
@functools.lru_cache(None)
def sailtex(keep=100,w=72,h=36):
    """a paper blade made of wind: white fold lines, mint body, gold at the very edge, plenty of holes"""
    t=np.zeros((h,w,4),np.uint8); r=np.random.default_rng(4); n=np.kron(r.uniform(0,1,(h//2,w//8+1)),np.ones((2,8)))[:,:w]
    for j in range(h):
        v=1-(j+.5)/h
        for i in range(w):
            u=(i+.5)/w; top=.97-.35*(1-u)**2; 
            if v>top or n[j,i]>keep/100: continue
            d=top-v; e=min(u,1-u)
            if d<.055: c='w0'
            elif d<.10: c='g1' if (i//3)%2 else None
            elif abs(((v*5.2+u*1.6)%1)-.5)<.13: c='w0'
            elif ((v*5.2+u*1.6)%1)>.80 and n[j,i]>.32: c=None
            else: c='m0' if v>.60 else 'm1' if v>.30 else 'm2'
            if v<.22 and n[j,i]>.55+v: c=None
            if u>.93 and n[j,i]>.5: c=None
            if c: t[j,i]=(*P[c],255)
    return t
def sail(s,c,a0,r0,r1,H,o,keep=100,nu=6,nv=2,sw=52,fold=30):
    """one blade of the great pinwheel: grows out of the ground near her and leans back as it goes out"""
    U=np.linspace(0,1,nu+1); V=np.linspace(0,1,nv+1); Pt=np.zeros((nu+1,nv+1,3))
    for i,u in enumerate(U):
        for j,v in enumerate(V): a=(a0-sw*u-fold*v**1.2*(1.1-.5*u))*D; r=(r0+(r1-r0)*u)*(1+.10*v)*o; Pt[i,j]=[math.sin(a)*r,.4+H*v*(.30+.70*u**.8)*o,-math.cos(a)*r]
    X=Pt+np.asarray(c,float); T_=sailtex(int(keep)); h,w=T_.shape[:2]; Qs=[];UVs=[];Ns=[]
    for i in range(nu):
        for j in range(nv): q=np.stack([X[i,j+1],X[i+1,j+1],X[i,j],X[i+1,j]]); n_=np.cross(q[1]-q[0],q[2]-q[0]); Qs.append(q); Ns.append(n_/(np.linalg.norm(n_)+1e-6)); UVs.append([(U[i]*w,(1-V[j+1])*h),(U[i+1]*w,(1-V[j+1])*h),(U[i]*w,(1-V[j])*h),(U[i+1]*w,(1-V[j])*h)])
    s.add((np.array(Qs,F32),np.array(Ns,F32),np.array(UVs,F32),np.full(len(Qs),s.tex.add(T_),np.int32),2.))
def groundwheel(s,c,ang,R,keep):
    """the same pinwheel drawn on the ground (one flat picture in game)"""
    k,X,Z=s.area(c[0],c[2],R+4)
    if X.size==0: return
    r=np.hypot(X,Z)/R; a=(np.degrees(np.arctan2(X,-Z))-ang+52*r)%90; K=(np.roll(N3,71,1)[k]<keep)&(r<1)&(r>.20); s.put(k,K&(a<3.2+1.5/np.maximum(r,.1)),'W'); s.put(k,K&(a>=5)&(a<20)&(((a*1.0+r*60)//4%2)==0),'M1'); s.put(k,K&(a>=20)&(a<30)&(((r*50)//3%3)==0),'M2'); s.put(k,(np.abs(r-.985)<.014)&(np.roll(N3,33,0)[k]<keep*.9),'W'); s.put(k,(np.abs(r-.955)<.010)&(np.roll(N3,33,0)[k]<keep*.7),'M1')
def carried(s,t,i,a,r,h,k,c=(0,0),y0=None,near=60):
    """one enemy in the wall: head out, feet trailing, looking where it is being taken"""
    p=np.array([c[0]+math.sin(a*D)*r,c[1]-math.cos(a*D)*r]); 
    if np.linalg.norm([p[0]-s.eye[0],h+14-s.eye[1],p[1]-s.eye[2]])<near: return p
    L=dizzy(t,k,i); w=math.sin(t*.8+i); L['rightLeg']=Rx(-24*k+18*w)@Rz(12*k); L['leftLeg']=Rx(22*k-18*w)@Rz(-10*k); y=a+90; y=y if y0 is None else y0+(((y-y0+180)%360)-180)*S1(k*1.2); m=G('grump'); R=Ry(-y)@Rx(-38*k+12*k*math.sin(t*.31+i))@Rz(-30*k+16*k*math.sin(t*.23+i*2)); pv=np.array([0,14.,0]); g=m.geo(m.world({q:(v,Z3) for q,v in L.items()},(R,np.array([p[0],h,p[1]])+pv-R@pv)),s.tex); s.add((*g,'mob')); s.shadow(g[0]); return p
