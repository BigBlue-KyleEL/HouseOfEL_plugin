import nfx
"""The white ride bubble: the same pixels as make_ride3d.py, repacked into sheets, plus the lift column and the raft."""
from k3 import *
def _orig():
    import make_ride3d as mr; return mr
@functools.lru_cache(None)
def ridemodel():
    mr=_orig(); m=Model('ride_bubble',512); m.at.seen=type('n',(dict,),{'__contains__':lambda s,k:False})(); B=m.bone; B('root',None,(0,0,0)); B('film','root',(0,0,0)); B('foam','root',(0,0,0)); B('beads','root',(0,0,0)); m.part={}
    fl=lambda v:(-v[0]-1,v[1],-v[2]-1); FMAP=dict(north='south',south='north',east='west',west='east',up='up',down='down')
    for nm,b in(('ride_film','film'),('ride_foam','foam'),('ride_beads','beads')):
        V=mr.a3.SHAPES[nm](); G_={fl(k):1 for k in V}; n0=len(m.boxes)
        m.sheets(b,G_,(0,0,0),1.,lambda v,f,V=V,nm=nm:(*mr.a3.colour(V,fl(v),FMAP[f]),mr.opacity(nm,fl(v),FMAP[f])),split=0.)
    return m.ready()
def ride(s,at_,t,age,move=(0,0,0),yaw=0.,grow=None,al=1.,near=False):
    """at_ = where she sits; the ball hangs 10.5 below. It swells up in 9 ticks, breathes, stretches with the speed and swings back under her"""
    m=ridemodel(); at_=np.asarray(at_,float); mv_=np.asarray(move,float); g=min(1,.15+age/9.) if grow is None else grow; q=t/20; b=.035*math.sin(q*210*D)+.015*math.sin(q*470*D); v=np.linalg.norm(mv_); sz=np.array([1+b,1-b,1+b])*g
    lean=Rx(max(-20,min(20,mv_[2]*1.7))+2.5*math.sin(q*120*D))@Rz(max(-20,min(20,-mv_[0]*1.7))+2.5*math.cos(q*95*D)); st=np.eye(3)
    if v>.5: d=mv_/v; e=min(.22,v*.0135); st=np.eye(3)+e*np.outer(d,d)-.45*e*(np.eye(3)-np.outer(d,d))
    c=at_+lean@np.array([0,-10.5*sz[1],0]); R=st@lean@np.diag(sz); Z=np.zeros(3); W=m.world({'film':(Ry(14*q),Z),'foam':(Ry(14*q*0+yaw*0),Z),'beads':(Ry(-40*q),np.array([0,1.5*math.sin(q*160*D),0]))},(R,c))
    for b_,gl in(('foam',.25),('film',.5),('beads',.5)):
        x=m.geo(W,s.tex,gl,only=(b_,)); s.al.append((*x[:4],gl,al,'one'))
    if at_[1]<150: k,X,Z_=s.area(c[0],c[2],13); s.sh[k]=np.where(np.hypot(X-LDIR[0]*0,Z_)<12.5*g,190,s.sh[k])
    return c
def ridepop(s,c,t,seed=0):
    if t<0 or t>22: return
    if t<2: signs(s,[('wstar',c,faceall(s,c)@Rz(20),3.2)])
    popball(s,c,28,'w',t,12,seed,1.5,13,.16,swell=.8,floor=False); band(s,c,12+4.5*t,5*(1-t/12),'w',100*C1((12-t)/5),14,.2) if t<12 else None
    r=rnd(seed,9); foam(s,[(np.asarray(c,float)+nrm(r.normal(size=3))*[1,.6,1]*(10+26*(1-.86**t))-[0,.05*t*t,0],5.5*(1-t/22)) for _ in range(9)])
CR=2.1*16; CH=192.
def column(s,c,t,open_=1.,close=0.,h=CH,near=30.):
    """the lift: white foam bubbles spiralling up, two soap ribbons round the edge, hoops running up. open_ 0..1 while it shoots up, close 0..1 when it ends"""
    c=np.asarray(c,float); H=h*open_; keep=100*(1-close)
    if H<4 or keep<2: return
    for i in range(12):
        r=rnd(i,71); sp=4.2+1.6*r.uniform(); u=((t*sp+i*h/12*1.0+r.uniform(0,40))%h); 
        if u>H or r.uniform()*100>keep: continue
        a=t*.09*(1+.3*(i%3))+i*2.4; q=CR*(.35+.6*((i*.618)%1)); p=c+[math.sin(a)*q,u+2,-math.cos(a)*q]; z=(6.4,9.,7.4)[i%3]*C1(u/20+.4)*C1((h-u)/16+.3); bub(s,p,z,'w',t+i*3,al=1.35,near=near)
    for j in range(2):
        k=np.linspace(0,1,15); y=k*H; a=(t*5.2+j*180)*D-y*.032; X=np.stack([c[0]+np.sin(a)*CR,c[1]+y+1,c[2]-np.cos(a)*CR],1); rib(s,X+[0,3.4,0],X-[0,3.4,0],lifttex(j,int(keep)),t*.06%1,t*.06%1+2.)
    for j in range(4):
        u=((t*3.6+j*h/4)%h)
        if u<H: band(s,c+[0,u,0],CR*(1.0+.05*math.sin(t*.2+j)),3.2*C1(u/16)*C1((h-u)/20),'w',keep*.9,12,.15,t*3+j*30)
    foam(s,[(c+[math.sin(i*.785+.2)*CR*(1.02+.05*math.sin(t*.3+i)),2.+.8*math.sin(t*.45+i*1.9),-math.cos(i*.785+.2)*CR*(1.02+.05*math.sin(t*.3+i))],(7,9.5,8)[i%3]*C1(open_*3)*(1-close)*(1+.08*math.sin(t*.5+i))) for i in range(8)]); s.ring(c[0],c[2],CR+5+2*math.sin(t*.3),2.6,('W','LI','B'),keep=.8*keep/100,wob=2); s.flat=getattr(s,'flat',0)+1
@functools.lru_cache(None)
def lifttex(seed,keep,w=64,h=8):
    """two tiles wide so it can run"""
    t=np.zeros((h,w*4,4),np.uint8); r=np.random.default_rng(seed); n=np.kron(r.uniform(0,1,(h,w//4)),np.ones((1,4))); C_=('W','LI','RO','B')
    for j in range(h):
        for i in range(w):
            if j%3==2 and (i//8)%2 or n[j,i]>.92*keep/100: continue
            c=SUN['W'] if j==0 or j==4 else SUN[C_[(i//16+j//2+seed)%4]]
            for q in range(4): t[j,i+q*w]=(*c,255)
    return t
def rib(s,A,B,tex,u0=0.,u1=1.,glow=2.):
    n=len(A)-1; h,w=tex.shape[:2]; u=np.linspace(u0,u1,n+1)*w/4; Q=np.stack([A[:-1],A[1:],B[:-1],B[1:]],1); Z=0*u[:-1]; UV=np.stack([np.stack([u[:-1],Z],1),np.stack([u[1:],Z],1),np.stack([u[:-1],Z+h],1),np.stack([u[1:],Z+h],1)],1); N=np.cross(Q[:,1]-Q[:,0],Q[:,2]-Q[:,0]); N/=np.linalg.norm(N,axis=1)[:,None]+1e-6; s.add((Q.astype(F32),N.astype(F32),UV.astype(F32),np.full(n,s.tex.add(tex),np.int32),glow))
CLOUD=[]                                                                       # puffs: x, y, z, radius across, radius up, alpha
def _cloud():
    if CLOUD: return CLOUD
    r=np.random.default_rng(4)
    for i in range(3): a=i*2.094+.5; CLOUD.append((math.cos(a)*18,-9.,math.sin(a)*18,27.,9.,118))                                          # the floor: three wide flat ones
    for i in range(8): a=i*2*math.pi/8+.2; q=39+r.uniform(-3,3); R=(17.,12.5,15.,11.)[i%4]; CLOUD.append((math.cos(a)*q,-6+(3,-1,1,-3)[i%4],math.sin(a)*q,R,R*.74,(96,78,88,70)[i%4]))   # heaps round the rim
    for i in range(4): a=i*2*math.pi/4+.75; CLOUD.append((math.cos(a)*24,-17.,math.sin(a)*24,13.,7.,58))                                       # hanging below
    return CLOUD
@functools.lru_cache(None)
def raftmodel():
    """a little cloud made of overlapping see-through puffs: denser in the middle, thin at the edge, pinkish shade below (Kyle 2026-12-24)"""
    m=Model('raft',512); m.at.seen=type('n',(dict,),{'__contains__':lambda s,k:False})(); m.bone('r',None,(0,0,0)); u=3.
    for i,(X,Y,Z,R,H,al) in enumerate(_cloud()):
        m.bone(f'p{i}','r',(X,Y,Z)); n=int(R/u)+1; h=int(H/u)+1; G_={(x,y,z):1 for x in range(-n,n) for y in range(-h,h) for z in range(-n,n) if ((x+.5)*u/R)**2+((y+.5)*u/H)**2+((z+.5)*u/R)**2<1}
        def col(v,f,al=al,h=H/u):
            k=(v[1]+.5)/h; c=(255,255,255) if k>.15 or f=='up' else (250,246,252) if k>-.35 else (243,228,238); return (*c,int(al*(1.12 if f=='up' else .72 if f=='down' else 1. if k>.15 else .88)))
        m.sheets(f'p{i}',G_,(X,Y,Z),u,col)
    return m.ready()
def raft(s,c,t,k=1.,press=()):
    """the cloud on top. press = (x,z,depth) where somebody lands: it gives and springs back"""
    if k<=.02: return
    m=raftmodel(); c=np.asarray(c,float); L={}
    for i,(X,Y,Z,R,H,al) in enumerate(_cloud()): b=1+.035*math.sin(t*.11+i*1.7); L[f'p{i}']=(np.diag([b,1/b,b]),np.array([.8*math.sin(t*.06+i),.7*math.sin(t*.08+i*2.1),.8*math.cos(t*.07+i)])*(i>2))
    g=m.geo(m.world(L,(np.diag([k,min(1,k*1.3),k]),c)),s.tex,.6); Q=g[0].copy()
    for x,z,d in press: Q[...,1]-=(d*np.exp(-((Q[...,0]-x)**2+(Q[...,2]-z)**2)/500.)).astype(F32)
    see=((s.eye-Q.mean(1))*g[1]).sum(1)>0; s.flat=getattr(s,'flat',0)+int((~see).sum()); s.al.append((Q[see],*[np.asarray(a)[see] for a in g[1:4]],.6,C1(k),'one'))                       # only the sides that face you: each puff reads as one soft body
if __name__=='__main__':
    m=ridemodel(); print('ride bubble quads',len(m.Q),{b:int((m.B==i).sum()) for i,b in enumerate(m.bn)},'before: 3708'); r=raftmodel(); print('raft',len(r.Q))
    ims=[]
    for t in(3,30):
        s=stage(t,orbit((0,0,0),(30,110,60,40,0,44)),(0,0),sky=((104,156,224),(250,230,206),(1.02,1.,.96),0.),near=5); ride(s,(0,46,0),t,t); ims.append(shoot(s))
    s=stage(40,orbit((0,0,0),(30,230,120,90,0,60)),(0,0),near=5); column(s,(0,0,0),40.); raft(s,(0,192,0),40.); ims.append(shoot(s)); print('column+raft faces',cost(s))
    s=stage(40,orbit((0,0,0),(30,200,240,190,0,50)),(0,0),near=5); raft(s,(0,192,0),40.); column(s,(0,0,0),40.); ims.append(shoot(s)); sheet(ims,2,'../out/ride.jpg',.6)
