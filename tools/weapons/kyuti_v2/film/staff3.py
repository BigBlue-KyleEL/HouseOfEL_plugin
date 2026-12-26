"""The Wind Scepter, final model: slim shaft, fluffy double wing. Grip 0,0,0, up +Y, front -Z, her right +X."""
from staff2 import *
SL=.76                                                                       # how slim: thickness against the first version
def octs(m,b,y0,y1,r,col,cap=False,px=Q):
    """slim eight-sided piece, 8 side faces, plus top and bottom only where they show"""
    k=r*.924; w=r*.42
    for a in(0,45): m.box(b,(-k,y0,-k),(k,y1,k),lambda f,i,j,ww,h:col(f,i,j,h),px=px,only=('east','west','north','south')+(('up','down') if cap and a==0 else ()),rot=Ry(a),piv=(0,y0,0),infl=0) if a==0 or cap else None
    return m
_rf=np.random.default_rng(12)
def fluff(m,b,o,L,W,ang,bend,z,th=1.5,tint=0,yaw=0.,n=3,px=.5,seed=0,back=False):
    """a downy feather: a plump soft body in n short pieces that curve, and soft lobes of down all round it. back = seen from behind"""
    r=np.random.default_rng(seed); p=np.array([o[0],o[1],o[2]+z],float); prof=[.60,.86,.66] if n==3 else [.80,.72]; A=Ry(yaw); tip=[None,(P['m0'],P['m1']),(P['w1'],P['w2'])][tint]
    for k in range(n):
        a=ang+bend*(k-(n-1)/2)*2/max(1,n-1); l=L*.86/n; d=A@Rz(-a)@np.array([0,1.,0]); c=p+d*l/2; w=W*prof[k]*.74; t=th*(1.,1.05,.7)[k] if n==3 else th*(1.,.75)[k]; last=k==n-1
        def pt(f,i,j,ww,h,k=k,last=last):
            u=(j+.5)/h; e=(i+.5)/ww
            if f in NS:
                if last and j==0 and i in(0,ww-1): return None
                sh=e<.24 if f=='north' else e>.76                             # the side towards the next feather lies in shade
                if tip and last and u<.40: return tip[1] if sh else tip[0]
                if tip and last and u<.55 and (i+k)%2: return tip[0]
                if sh or (k==0 and u>.72): return P['w2']
                return P['w1'] if (j+k*3)%5==4 and abs(e-.5)>.2 else P['w0']
            if tip and last and u<.40: return tip[1]
            return P['w2'] if f in('east','west') else P['w1']
        h=l*1.2; m.box(b,c-[w/2,h/2,t/2],c+[w/2,h/2,t/2],pt,px=px,only=('north','south','east','west')+(('up',) if last else ()),rot=A@Rz(-a),piv=c); p=p+d*l
    N=int(round(L/px)); K=int(round(W*1.35/px))|1; ph=r.uniform(0,3)
    def fr(i,j,f):
        t=(j+.5)/N; X=(i-(K-1)/2)*px-math.sin(bend*D)*L*.42*((2*t-1)**2-.35); w=W*.5*min(1,.40+t*2.4)*(math.sqrt(max(0,1-max(0,(t-.62)/.38)**2.2)) if t>.62 else 1); lobe=abs(math.sin(math.pi*(j*px/2.9+ph+(.5 if X>0 else 0)))); w*=.84+.24*lobe
        if abs(X)>w: return None
        if tip and t>.80: return tip[0]
        if tip and t>.72 and (i%3): return tip[0]
        if abs(X)>w-px*1.05 and lobe<.62: return P['w3']
        return P['w2'] if X>0 or t<.2 else P['w1']
    c=np.array([o[0],o[1],o[2]+z],float); m.box(b,c-[K*px/2,0,.08],c+[K*px/2,N*px,.08],cut(fr),px=px,only=NS,rot=A@Rz(-ang),piv=c)
def tuft(m,b,o,r_,seed=0,tint=0):
    """a ball of down"""
    q=np.random.default_rng(seed); o=np.array(o,float)
    for a,sx,sy in((0,1.,.78),(52,.86,.9)):
        s=np.array([r_*sx,r_*sy,r_*.8]); m.box(b,o-s,o+s,lambda f,i,j,w,h:(None if (i in(0,w-1) and j in(0,h-1)) else P['w2'] if j>=h-1 or f in('east','west') else P['w1'] if j>=h-2 else P['w0']),px=.55,rot=Rz(a+q.uniform(-14,14))@Ry(q.uniform(-20,20)),piv=o)
HEAD=(0.,24.5,0.); HS3=.86
def wind_staff():
    m=Model('wind_scepter',256); B=m.bone; B('staff',None,(0,0,0)); gold=lambda f,i,j,h:P['g0'] if j==0 else P['g2'] if j==h-1 and h>1 else P['g1']; g3=lambda f,i,j,h:P['g1'] if j==0 else P['g3'] if j==h-1 else P['g2']
    lac=lambda f,i,j,h:P['m2'] if (i+(j//2))%9==0 and 0 else P['s1'] if i==0 or f=='north' and i<=1 else P['s2']
    def rod(y0,y1,r,col): m.box('staff',(-r,y0,-r),(r,y1,r),lambda f,i,j,w,h:col(f,i,j,h),px=.45,only=('north','south','east','west')); m.box('staff',(-r*.98,y0,-r*.98),(r*.98,y1,r*.98),lambda f,i,j,w,h:col(f,i,j,h),px=.45,only=('north','south','east','west'),rot=Ry(45),piv=(0,y0,0))
    def ring(y,h,r,col): octs(m,'staff',y,y+h,r,col,True,px=.45)
    rod(-11,20.6,.80,lac); rod(-3.8,3.8,.97,lambda f,i,j,h:P['w1'] if (j//2)%4 else P['m1'])
    for y in(-4.3,3.8): ring(y,.5,1.25,gold)
    for y,h,r,c in((-11.6,.7,1.35,gold),(-13.5,1.9,.92,g3),(-14.1,.6,1.2,gold),(-16.4,2.3,.78,gold),(-18.4,2.,.42,g3)): ring(y,h,r,c)
    for y,h,r,c in((20.4,.6,1.45,gold),(21.0,1.4,1.05,g3),(22.4,.7,1.55,gold)): ring(y,h,r,c)
    W_=lambda f,i,j,h:P['w0'] if j==0 else P['w2']
    ring(18.0,1.1,1.2,W_); ring(23.1,1.2,1.2,W_); ball(m,'staff',(0,21.7,-1.15),.75,[P['e0'],P['e1'],P['e1'],P['e2']],.5)
    # --- head, drawn round (0,21) like before, then moved up to HEAD and scaled
    B('crook','staff',(0,21,0)); T=SL
    def por(s,f,u):
        if .235<s<.30 or .60<s<.655: return P['g0'] if f=='ridge' else P['g1']
        return P['w0'] if f=='ridge' else P['w3'] if f=='south' else P['w1'] if f=='west' else P['w2']
    K=[(0,21,.2,2.1),(2.4,23.0,.3,2.2),(6.4,25.4,.3,2.4),(9.4,29.6,.3,2.9),(10.1,34.4,.3,3.0),(8.4,39.4,.3,2.7),(4.4,43.0,.3,2.2),(-.8,44.0,.3,1.7),(-5.3,42.2,.3,1.2),(-7.7,38.6,.3,.8),(-6.7,36.6,.3,.42)]
    sweep(m,'crook',[(x,y,z,t*T) for x,y,z,t in K],18,por)
    au=lambda s,f,u:P['g0'] if f=='ridge' else P['g2'] if f in('east','south') else P['g1']
    sweep(m,'crook',[(x,y,z,t*T) for x,y,z,t in[(-.4,20.6,.1,1.5),(-3.4,22.4,.1,1.5),(-7.2,24.6,.1,1.35),(-9.4,28.2,.1,1.15),(-8.8,31.6,.1,.95),(-6.8,32.0,.1,.75),(-6.5,30.4,.1,.5)]],11,au,rim=False)
    sweep(m,'crook',[(9.6,34,.9,.7),(5,34.6,1.0,.6),(0,34,1.0,.8)],4,au,rim=False)
    R0=(10.4,33.0,.1); B('wing','crook',(9.8,33,.6),Ry(-16)); B('wing2','crook',(0,33,.6))
    def gleaf(o,L,a,z,px=.4):
        n=int(L/px); k=7
        def pt(i,j,f): t=(j+.5)/n; w=3.1*math.sin(math.pi*min(1,t**.8*.96+.03))**.9; X=i-3; return None if abs(X)>w+.3 else P['g0'] if X==0 else P['g1'] if X<0 else P['g2']
        m.box('crook',(o[0]-k*px/2,o[1],o[2]+z-.1),(o[0]+k*px/2,o[1]+n*px,o[2]+z+.1),cut(pt),px=px,only=NS,rot=Rz(-a)@Ry(14),piv=(o[0],o[1],o[2]+z))
    for a,L,z in((100,5.4,-.8),(138,7.4,-1.0),(174,5.6,-.8)): gleaf(R0,L,a,z)
    ball(m,'crook',(R0[0]-.3,R0[1]+.2,-1.5),1.1,[P['e0'],P['e1'],P['e1'],P['e2']],.55)
    # --- the fluffy wing, twice: the near half and the hidden half
    prim=[(8.2,39.8,23.5,5.4,9,10),(9.4,38.3,20.4,5.4,24,10),(10.2,36.6,17.0,5.2,40,9),(10.7,34.9,13.6,4.9,57,8),(10.7,33.3,10.4,4.5,76,6)]
    cov=[(7.7,40.6,12.6,4.6,17,7),(9.3,38.7,11.4,4.7,34,7),(10.2,36.5,9.6,4.5,53,6),(10.5,34.6,7.4,4.1,72,5)]
    for tw,(bn,wb,zs) in enumerate((('feather','wing',1),('twin','wing2',-1))):
        for i,(x,y,L,w,a,bd) in enumerate(prim):
            z=(.6+.5*i) if zs>0 else (2.9+.45*(4-i)); b=B(f'{bn}{i}',wb,(x,y,.6),Ry(0 if zs>0 else 9)); fluff(m,b,(x,y,.6),L,w,a+(0 if zs>0 else 4),bd,z,1.3,1,seed=i+10*tw)
        for i,(x,y,L,w,a,bd) in enumerate(cov): fluff(m,wb,(x,y,.6),L,w,a,bd,-.75+.38*i if zs>0 else 5.4-.38*i,1.4,0,n=2,seed=30+i+10*tw)
        for i,(x,y,r_) in enumerate(((7.7,41.6,1.75),(9.6,39.3,2.05),(10.6,36.6,1.9),(10.7,34.2,1.5))): tuft(m,wb,(x,y,-1.0+.15*i if zs>0 else 6.6-.15*i),r_,seed=50+i+tw*7,tint=i%2)
    # --- the pinwheel with the pearl as its hub
    B('wheel','crook',(0,34,-.6)); L=8.6
    for k in range(4):
        c=k%2; b=B(f'blade{k}','wheel',(0,34,-.6),Rz(90*k+45)); fine_blade(m,b,(0,34,-.9),L,P['m1'] if c else P['m0'],P['m3'] if c else P['m2'],P['m2'] if c else P['m1'])
    ball(m,'wheel',(0,34,-3.0),1.8,[P['p0'],P['p1'],P['p2'],P['p3']],.72)
    # --- vine on the upper shaft
    V=[(1.15*math.cos(t*6.6+.6),6.4+t*11.4,1.15*math.sin(t*6.6+.6),.46-.16*t) for t in np.linspace(0,1,12)]; sweep(m,'staff',V,11,lambda s,f,u:P['l2'] if f in('south','east') else P['l1'],flat=1.,rim=False)
    for t,a,L in((.22,70,2.8),(.5,-62,3.1),(.8,58,2.6)):
        x,z=1.2*math.cos(t*6.6+.6),1.2*math.sin(t*6.6+.6); y=6.4+t*11.4; n=int(L/.45)
        m.box('staff',(x-.9,y,z-.08),(x+.9,y+n*.45,z+.08),cut(lambda i,j,f,n=n:None if abs(i-1.5)>2.05*math.sin(math.pi*min(1,(j+.9)/(n+.5)))**.7 else P['e0'] if i==1 and j<n-1 else P['l1'] if i<2 else P['l2']),px=.45,only=NS,rot=Rz(-a if x>0 else -a),piv=(x,y,z))
    # --- downy tail plumes
    for c,(x,y,z,n,w,tint) in enumerate(((10.2,31.4,1.8,6,3.6,'m0'),(8.8,28.8,2.2,5,3.0,'m1'),(11.0,32.6,2.6,4,2.8,'m0'))):
        p='crook'; sg=4.2
        for i in range(n):
            b=B(f'tail{c}_{i}',p,(x,y-i*sg,z)); nn=int(round(sg/Q)); K_=int(round((w+1)/Q))|1
            def pt(ii,j,f,i=i):
                jj=(nn-1-j)+i*nn; t=(jj+.5)/(n*nn); X=(ii-(K_-1)/2)*Q; W=w*.5*min(1,.45+t*2.2)*math.sqrt(max(0,1-max(0,(t-.72)/.28)**2)); lb=abs(math.sin(math.pi*(jj*Q/3.0+(.5 if X>0 else 0)))); W*=.80+.26*lb
                return None if abs(X)>W else P[tint] if t>.80 or (t>.72 and ii%3) else P['w3'] if abs(X)>W-Q and lb<.6 else P['w2'] if X>Q else P['w0']
            m.box(b,(x-K_*Q/2,y-i*sg-nn*Q-.1,z-.09),(x+K_*Q/2,y-i*sg,z+.09),cut(pt),px=Q,only=NS); p=b
    c=np.array([0,21.,0]); h=np.array(HEAD)
    for n,(p,o) in list(m.bones.items()):
        if n!='staff': m.bones[n]=(p,(o-c)*HS3+h)
    for q in m.boxes:
        if q['bone']!='staff':
            for k_ in('a','b','piv'):
                if k_ in q: q[k_]=(q[k_]-c)*HS3+h
    m.spin={'wheel':1.}; m.top=(34-21)*HS3+HEAD[1]; m.nt=(6,5,4); return m.ready()
import staff2
def install(): staff2._C2[0]=wind_staff()
if __name__=='__main__':
    from collections import Counter; import time
    install(); m=get2(); print(len(m.boxes),'boxes',len(m.Q),'faces',m.tex[0].shape,dict(Counter(m.bn[i].rstrip('0123456789_') for i in m.B)),m.Q.min((0,1)),m.Q.max((0,1)))
    ims=[]
    for yaw,cy,d,op in((0,22,128,0),(90,22,128,0),(180,22,128,0),(35,22,128,0),(0,42,58,0),(35,42,58,0),(180,42,58,0),(10,42,62,1)):
        s=Scene(); s.sky=((150,178,200),(212,226,230),(1,1,1),0); s.cloud=0; W=m.world(life(m,6,12,.6,op),(np.eye(3),np.array([0,18,0.]))); g=m.geo(W,s.tex); s.add(g); s.shadow(g[0]); a=yaw*D; L=np.array([3*abs(math.cos(a)),18+cy,0]); cam=L+np.array([math.sin(a)*d,d*.05,-math.cos(a)*d]); y,p=aim(cam,L); ims.append(s.draw(cam,y,p,40,480,640))
    sheet(ims,4,'../out/sc3.jpg',1)
