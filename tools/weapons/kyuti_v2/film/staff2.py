"""The Wing Scepter: KyutiCorgi's staff after Kyle's two references (2026-12-24). Grip 0,0,0, up +Y, front -Z, her right +X."""
from staff import *
P={k:hx(v) for k,v in dict(w0='ffffff',w1='f3f8f7',w2='dde8ea',w3='bccdd6',w4='93a9ba',g0='ffe9a8',g1='efc35c',g2='c98f38',g3='8f5b28',s1='3a5768',s2='2b4256',s3='1f3043',m0='c9f5dc',m1='93e2bd',m2='56bf9b',m3='2f8f7c',
  p0='fff6ec',p1='ffd9c0',p2='fdb29a',p3='f2847c',e0='b8f5cf',e1='4fc58d',e2='1f8a66',l1='8ccf78',l2='4f9f5c').items()}
Q=.5
def catmull(K,n):
    K=np.array(K,float); from lite import CubicSpline
    d=np.r_[0,np.cumsum(np.linalg.norm(np.diff(K[:,:3],axis=0),axis=1))]; c=CubicSpline(d,K); return c(np.linspace(0,d[-1],n+1))
def sweep(m,b,K,n,col,flat=.72,rim=True):
    """a smooth carved bar along K = [(x,y,z,thickness)]: short turned boxes, a ridge down the middle. col(s,face,u) with s 0..1"""
    p=catmull(K,n)
    for i in range(n):
        a,c=p[i],p[i+1]; d=c[:3]-a[:3]; L=np.linalg.norm(d); t=(a[3]+c[3])/2; o=(a[:3]+c[:3])/2; y=d/L; x=np.cross(y,[0,0,1.]); x/=np.linalg.norm(x); R=np.stack([x,y,np.cross(x,y)],1); s=(i+.5)/n; h=L/2+t*.16
        ends=('up',) if i==n-1 else ('down',) if i==0 else ()
        def pt(f,ii,j,w,hh): return col(s,f,(ii+.5)/w)
        m.box(b,o-[t/2,h,t*flat/2],o+[t/2,h,t*flat/2],pt,px=Q,only=('north','south','east','west')+ends,rot=R,piv=o)
        if rim: k=t*.33; m.box(b,o-[k,h*.995,k],o+[k,h*.995,k],lambda f,ii,j,w,hh:col(s,'ridge',.5),px=Q,only=('north','south','east','west'),rot=R@Ry(45),piv=o)
def feather(m,b,o,L,W,ang,bend,z,tilt,cols,tip=.0,yaw=0.,px=Q):
    """one plate with a curved, pointed feather cut out of it. ang: lean from upright towards +X"""
    two=isinstance(cols[0],list); n=int(round(L/px)); bw=abs(bend)*L; k=int(round((W+bw)/px))+1; x0=-W/2-(bw if bend<0 else 0)
    CC=cols
    def pt(i,j,f):
        cols=CC[0 if f=='south' else 1] if two else CC
        t=(j+.5)/n; X=x0+(i+.5)*px-bend*L*t**1.7; w=W/2*min(1,.55+t*3.2)*(1-max(0,(t-.50)/.50)**2.1); e=X/w if w>.12 else 9
        if abs(e)>1: return cols[1] if abs(X)<px*.55 and t<.985 else None
        if tip and t>1-tip: return cols[4]
        if X>w-px*1.05: return cols[3]
        if abs(X)<px*.5: return cols[2] if t<.86 else cols[0]
        return cols[0] if X<0 else cols[1]
    m.box(b,(o[0]+x0,o[1],o[2]+z-.09),(o[0]+x0+k*px,o[1]+n*px,o[2]+z+.09),cut(pt),px=px,only=NS,rot=Ry(yaw)@Rz(-ang)@Ry(tilt),piv=(o[0],o[1],o[2]+z))
def octo(m,b,y0,y1,r,col,ends=False,c=(0,0)):
    """slim eight-sided shaft piece"""
    k=r*.924; w=r*.383*1.02; E0=('up','down') if ends else ()
    for a in(0,45):
        E=E0 if a==0 else ()
        m.box(b,(c[0]-k,y0,c[1]-k*.42),(c[0]+k,y1,c[1]+k*.42),lambda f,i,j,ww,h,a=a:col(f,i,j,h),px=Q,only=('east','west')+E,rot=Ry(a),piv=(c[0],y0,c[1])); m.box(b,(c[0]-k*.42,y0,c[1]-k),(c[0]+k*.42,y1,c[1]+k),lambda f,i,j,ww,h,a=a:col(f,i,j,h),px=Q,only=NS+E,rot=Ry(a),piv=(c[0],y0,c[1]))
def ball(m,b,o,r,cols,u=.5):
    G={}; n=int(r/u)+2
    for x in range(-n,n):
        for y in range(-n,n):
            for z in range(-n,n):
                d=math.sqrt((x+.5)**2+(y+.5)**2+(z+.5)**2)*u
                if d<=r: k=(-(x+.5)*.5+(y+.5)*.75-(z+.5)*.35)*u/r; G[(x,y,z)]=cols[0] if k>.62 else cols[1] if k>.12 else cols[2] if k>-.42 else cols[3]
    m.vox(b,G,o,u)
WC=(0.,34.,0.)                                                             # the pinwheel's centre
def fine_blade(m,b,o,L,f,e,bk,dep=2.0,px=Q):
    """the same true paper fold as design A, finer: pointed sheet, bent corner pinned under the pearl"""
    n=int(round(L/px)); h=n//2; W=h*px; x0,y0,z0=o
    def sheet(i,j,F):
        if i>=h or j>=n-i: return None
        if i==0 or j>=n-i-2: return P['g1'] if j>=n-i-1 or i==0 else P['w2']
        return P['w0'] if (i+2*j)%11 else P['w2']
    m.box(b,(x0,y0,z0-.1),(x0+W,y0+n*px,z0+.1),cut(sheet),px=px,only=NS); m.box(b,(x0+W-.2,y0,z0-dep),(x0+W,y0+h*px,z0),lambda F,i,j,w,q:e if j in(0,q-1) else f if F=='east' else bk,px=px,only=('east','west','up','down'))
    st=4
    for s in range(st):
        a,c=int(round(s*h/st)),int(round((s+1)*h/st)); z=z0-dep*(.45+.55*((s+1)/st)**.8)
        def fl(i,j,F,a=a): X=i+a+1; return None if j>=X else e if j==X-1 else (f if F=='north' else bk)
        m.box(b,(x0+a*px,y0,z-.1),(x0+c*px,y0+c*px,z+.1),cut(fl),px=px,only=NS)
DN=-3.5; HS=.88                                                         # neck shortening, size of the head
def scepter():
    m=Model('wing_scepter',256); B=m.bone; B('staff',None,(0,0,0)); gold=lambda f,i,j,h:P['g0'] if j==0 else P['g2'] if j==h-1 else P['g1']; g3=lambda f,i,j,h:P['g1'] if j==0 else P['g3'] if j==h-1 else P['g2']
    # shaft: dark lacquer, one thin mint wind line winding up it
    def lac(f,i,j,h): return P['s1'] if i==0 else P['s2']
    octo(m,'staff',-10.6,-4.6,1.12,lac); octo(m,'staff',4.6,17.6,1.12,lac)
    octo(m,'staff',-4.0,4.0,1.32,lambda f,i,j,h:P['w2'] if (j//2)%3 else P['m1'])                                     # wrapped grip
    for y in(-4.6,4.0): octo(m,'staff',y,y+.6,1.65,gold,True)
    # foot: a slim gold spear butt
    for y,h,r,c in((-11.2,.8,1.75,gold),(-13.3,2.1,1.2,g3),(-14.0,.7,1.6,gold),(-16.2,2.2,1.1,gold),(-18.0,1.8,.6,g3)): octo(m,'staff',y,y+h,r,c,True)
    # throat: gold cup, dew-green gem, two porcelain steps
    for y,h,r,c in((17.2,.8,1.9,gold),(18.0,1.6,1.45,g3),(19.6,.8,2.0,gold)): octo(m,'staff',y,y+h,r,c,True)
    W=lambda f,i,j,h:P['w0'] if j==0 else P['w3'] if j==h-1 else P['w1']
    octo(m,'staff',20.4,21.6,1.6,W,True); octo(m,'staff',14.6,16.0,1.55,W,True); ball(m,'staff',(0,18.8,-1.5),.95,[P['e0'],P['e1'],P['e1'],P['e2']])
    # the crook: a porcelain crescent that holds the wheel
    def por(s,f,u):
        if .235<s<.30 or .60<s<.655: return P['g0'] if f=='ridge' else P['g1']
        return P['w0'] if f=='ridge' else P['w3'] if f=='south' else P['w1'] if (f=='west')==(1>0) else P['w2']
    B('crook','staff',(0,21,0))
    sweep(m,'crook',[(0,21,.2,2.1),(2.4,23.0,.3,2.3),(6.4,25.4,.3,2.4),(9.4,29.6,.3,3.0),(10.1,34.4,.3,3.2),(8.4,39.4,.3,2.9),(4.4,43.0,.3,2.3),(-.8,44.0,.3,1.75),(-5.3,42.2,.3,1.2),(-7.7,38.6,.3,.75),(-6.7,36.6,.3,.38)],22,por)
    au=lambda s,f,u:P['g0'] if f=='ridge' else P['g2'] if f in('east','south') else P['g1']
    sweep(m,'crook',[(-.4,20.6,.1,1.5),(-3.4,22.4,.1,1.5),(-7.2,24.6,.1,1.35),(-9.4,28.2,.1,1.15),(-8.8,31.6,.1,.9),(-6.8,32.0,.1,.7),(-6.5,30.4,.1,.45)],13,au,rim=False)      # gold scroll on the other side
    sweep(m,'crook',[(9.6,34,.9,.9),(5,34.6,1.0,.8),(0,34,1.0,1.0)],5,au,rim=False)                                          # the arm that carries the axle
    # gold leaves and a gem where the wing grows out
    R0=(10.6,33.0,.1); B('wing','crook',(9.8,33,.6),Ry(-16)); 
    def gleaf(o,L,a,z,px=.4):
        n=int(L/px); k=7
        def pt(i,j,f): t=(j+.5)/n; w=3.3*math.sin(math.pi*min(1,t**.8*.96+.03))**.9; X=i-3; return None if abs(X)>w+.35 else P['g0'] if X==0 else P['g1'] if X<0 else P['g2']
        m.box('crook',(o[0]-k*px/2,o[1],o[2]+z-.12),(o[0]+k*px/2,o[1]+n*px,o[2]+z+.12),cut(pt),px=px,only=NS,rot=Rz(-a)@Ry(14),piv=(o[0],o[1],o[2]+z))
    for a,L,z in((88,6.4,-.7),(128,8.8,-1.0),(168,6.6,-.7)): gleaf(R0,L,a,z)
    ball(m,'crook',(R0[0]-.4,R0[1]+.3,-1.5),1.25,[P['e0'],P['e1'],P['e1'],P['e2']]); 
    # wing: folded-paper feathers in three layers, each long one on its own bone so the wing can open
    fr=[P['w0'],P['w1'],P['w2'],P['w3'],P['m1']]; bk=[P['w1'],P['w2'],P['w3'],P['w4'],P['m2']]
    prim=[(8.0,39.8,24.0,4.7,11,.15),(9.2,38.2,20.4,4.6,23,.13),(10.1,36.5,16.8,4.5,36,.11),(10.6,34.9,13.2,4.2,51,.08),(10.8,33.4,10.2,3.8,68,.05)]
    B('wing2','crook',(0,33,.6))                                            # the hidden half: swings round the shaft and becomes the other wing
    for i,(x,y,L,w,a,bd) in enumerate(prim):
        b=B(f'feather{i}','wing',(x,y,.6)); feather(m,b,(x,y,.6),L,w,a,bd,.1+.32*i,13,fr,tip=.17); b2=B(f'twin{i}','wing2',(x,y,.6),Ry(9)); feather(m,b2,(x,y,.6),L*.95,w,a+3,bd,1.5+.28*i,-12,[fr,bk],tip=.17)
    cov=[(6.8,41.0,10.2,4.0,17,.09),(8.6,39.2,9.8,4.0,31,.08),(9.8,37.2,8.6,3.9,46,.07),(10.5,35.2,7.0,3.6,62,.04)]
    c2=[P['w0'],P['w1'],P['m0'],P['w3'],P['m1']]
    for i,(x,y,L,w,a,bd) in enumerate(cov): feather(m,'wing',(x,y,.6),L,w,a,bd,-.8+.2*i,18,c2)
    sca=[(6.6,41.5,5.4,3.2,25),(8.8,39.4,5.2,3.2,40),(10.0,37.0,4.6,3.0,56)]
    c3=[P['m0'],P['m0'],P['m0'],P['m1'],P['m1']]
    for i,(x,y,L,w,a) in enumerate(sca): feather(m,'wing',(x,y,.6),L,w,a,.05,-1.65+.2*i,22,c3); feather(m,'wing2',(x,y,.6),L*1.7,w*1.15,a+3,.05,3.2-.1*i,-18,[c2,bk])
    # the pinwheel where the pearl of other scepters sits: here the pearl is its hub
    B('wheel','crook',(WC[0],WC[1],-.6)); L=8.6
    for k in range(4):
        c=k%2; b=B(f'blade{k}','wheel',(0,WC[1],-.6),Rz(90*k+45)); fine_blade(m,b,(0,WC[1],-.9),L,P['m1'] if c else P['m0'],P['m3'] if c else P['m2'],P['m2'] if c else P['m1'])
    ball(m,'wheel',(0,WC[1],-3.1),1.95,[P['p0'],P['p1'],P['p2'],P['p3']],.6)
    for a in(0,90,180,270): m.box('wheel',(-.3,WC[1]+1.2,-3.6),(.3,WC[1]+2.2,-2.5),lambda *q:P['g1'],px=Q,rot=Rz(a+45),piv=(0,WC[1],-3))
    # a thin living vine climbs the upper shaft
    K=[(1.65*math.cos(t*6.6+.6),7.0+t*11.6,1.65*math.sin(t*6.6+.6),.62-.22*t) for t in np.linspace(0,1,12)]
    sweep(m,'staff',K,16,lambda s,f,u:P['g1'] if s<.12 else P['l2'] if f in('south','east') else P['l1'],flat=1.,rim=False)
    for t,a,L in((.22,70,3.2),(.5,-62,3.6),(.8,58,3.0)):
        x,z=1.7*math.cos(t*6.6+.6),1.7*math.sin(t*6.6+.6); y=7+t*11.6; n=int(L/Q)
        m.box('staff',(x-1.,y,z-.1),(x+1.,y+n*Q,z+.1),cut(lambda i,j,f,n=n:None if abs(i-1.5)>2.05*math.sin(math.pi*min(1,(j+.9)/(n+.5)))**.7 else P['e0'] if i==1 and j<n-1 else P['l1'] if i<2 else P['l2']),px=Q,only=NS,rot=Rz(-a if x>0 else -a),piv=(x,y,z))
    # three long tail plumes that stream behind her
    for c,(x,y,z,n,w,ca,cb) in enumerate(((10.4,31.4,1.8,7,2.3,'w1','w3'),(9.0,28.8,2.0,6,1.9,'m0','m2'),(11.2,32.4,2.4,5,1.7,'w1','w3'))):
        p='crook'; sg=3.7
        for i in range(n):
            b=B(f'tail{c}_{i}',p,(x,y-i*sg,z)); t0=i/n
            def pt(ii,j,f,i=i): 
                nn=int(round(sg/Q)); t=(i+1-(j+.5)/nn)/n; W_=w*(.55+.9*t*(1-t)*1.4)*(1-max(0,(t-.78)/.22)**1.6); X=ii*Q+Q/2-w/2-.25
                return None if abs(X)>W_/2+.1 else P[cb] if X>W_/2-Q*.9 else P['w0'] if abs(X)<Q*.5 else P[ca] if t<.86 else P['m1']
            m.box(b,(x-w/2-.25,y-(i+1)*sg-.1,z-.09),(x+w/2+.25,y-i*sg,z+.09),cut(pt),px=Q,only=NS); p=b
    for n,(p,o) in list(m.bones.items()):                                    # neck shortened: everything above the hand's shaft moves down
        if n!='staff': m.bones[n]=(p,o-[0,DN,0])
    for q in m.boxes:
        if q['bone']!='staff' or q['a'][1]>5.5:
            q['a']=q['a']-[0,DN,0]; q['b']=q['b']-[0,DN,0]
            if 'piv' in q: q['piv']=q['piv']-[0,DN,0]
    for q in m.boxes:
        if q['bone']=='staff' and abs(q['b'][1]-(17.6-0))<.01 and q['a'][1]==4.6: q['b'][1]-=DN
    c=np.array([0,21-DN,0.])
    for n,(p,o) in list(m.bones.items()):
        if n!='staff': m.bones[n]=(p,(o-c)*HS+c)
    for q in m.boxes:
        if q['bone']!='staff':
            for k_ in('a','b','piv'):
                if k_ in q: q[k_]=(q[k_]-c)*HS+c
    m.spin={'wheel':1.}; m.top=(WC[1]-21)*HS+21-DN; m.nt=(7,6,5); return m.ready()
_C2={}
def get2():
    if 0 not in _C2: _C2[0]=scepter()
    return _C2[0]
def life(m,t=0.,turn=0.,wind_=1.,open_=0.,sway=0.,twin=None):
    """pose: wheel angle, plumes in the wind, wing 0 resting .. 1 spread"""
    L={'wheel':(Rz(turn),np.zeros(3))}
    for c,n in enumerate(m.nt):
        for i in range(n):
            a=(16+22*wind_ if i==0 else 3.5+5*wind_)+(3+6*wind_)*math.sin(t*.33-i*.85+c*1.4); L[f'tail{c}_{i}']=(Rx(-a)@Rz((4 if i==0 else 1.5)*(1+.4*c)+sway+(2+4*wind_)*math.sin(t*.27-i*.75+c)),np.zeros(3))
    fan=(6,8,10,12,14); tw=open_ if twin is None else twin
    for i in range(5):
        fl=1.2*math.sin(t*.16-i*.5); L[f'feather{i}']=(Rz(-fan[i]*open_-fl),np.zeros(3)); L[f'twin{i}']=(Rz(-fan[i]*tw-fl*(1-.3*tw)),np.zeros(3))
    L['wing2']=(Ry(-172*tw),np.array([1.7*tw,-.6*tw,-.6*tw]))
    L['wing']=(Ry(6*open_+2*math.sin(t*.12)),np.zeros(3)); return L
if __name__=='__main__':
    from collections import Counter
    m=get2(); print(len(m.boxes),'boxes',len(m.Q),'faces',m.tex[0].shape,dict(Counter(m.bn[i].rstrip('0123456789_') for i in m.B))); print(m.Q.min((0,1)),m.Q.max((0,1)))
    ims=[]
    for yaw,cy,d,op in((0,22,128,0),(90,22,128,0),(180,22,128,0),(35,22,128,0),(0,41,60,0),(35,41,60,0),(-40,41,60,0),(0,41,60,1)):
        s=Scene(); s.sky=((150,178,200),(212,226,230),(1,1,1),0); s.cloud=0; W=m.world(life(m,6,12,.6,op),(np.eye(3),np.array([0,18,0.]))); g=m.geo(W,s.tex); s.add(g); s.shadow(g[0]); a=yaw*D; L=np.array([3,18+cy,0]); cam=L+np.array([math.sin(a)*d,d*.05,-math.cos(a)*d]); y,p=aim(cam,L); ims.append(s.draw(cam,y,p,40,480,640))
    sheet(ims,4,'../out/sc1.jpg',1)
