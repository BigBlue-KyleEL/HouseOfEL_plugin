"""Everybody and everything around her. All original pixel art."""
from staff3 import *; from staff3 import P as PP
install()
def cross(m,b,w,h,fn,px=1.,y0=0.,o=(0,0),yaw=45):
    """two crossed cut-out plates, like a plant"""
    n,k=int(round(w/px)),int(round(h/px))
    for a in(yaw,yaw+90): m.box(b,(o[0]-w/2,y0,o[1]-.05),(o[0]+w/2,y0+h,o[1]+.05),cut(lambda i,j,f:fn(i,j,n,k)),px=px,only=NS,rot=Ry(a),piv=(o[0],y0,o[1]))
def grump():
    """the enemy: a green-skinned sleepwalker in a torn blue shirt"""
    g=dict(sk='86a56a',sk2='6f8d57',ha='57743f',ha2='638249',ha3='4a6535',ck='86a56a',li='3b4a2c',ey='1d1a1a',wh='4f6a92',wh2='43597c',or1='4f6a92',or2='43597c',bl='4a4468',bl2='3f3a5a',sh='4a4650',sh2='3a3640'); m=body(g,'grump'); return m
def friend(): return body(dict(sk='c98f68',sk2='b57d58',ha='2a2430',ha2='38303f',ha3='1f1a25',or1='7486c8',or2='6475b6',wh='f3f1ea',wh2='dcd8cc',bl='5b5148',bl2='4e453d',sh='c9c2b4',sh2='a39c8e',ck='c98f68',li='9a5a4c',ey='2b2024'),'friend')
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
def sniffer():
    """a big mossy garden beast with a very serious nose"""
    m=Model('sniffer',256); B=m.bone; r=np.random.default_rng(3); fur=lambda f,i,j,w,h:jit([(150,66,50),(134,56,44),(164,78,58)][(i*3+j*2)//5%3],0); moss=lambda f,i,j,w,h:(jit([(74,138,92),(92,160,102),(60,118,84)][(i//2+j//3)%3],0) if f=='up' or j<3+(i*7)%4 else fur(f,i,j,w,h)); cr=lambda f,i,j,w,h:(244,226,176) if (i+j)%5 else (226,202,146)
    B('n',None,(0,0,0)); B('n_body','n',(0,14,0)); m.box('n_body',(-10,8,-14),(10,22,16),moss); m.box('n_body',(-11,20,-12),(11,24,14),moss)
    for k in range(5): x=[-6,5,-2,7,1][k]; z=[-8,-2,4,9,11][k]; m.box('n_body',(x-1.5,24,z-1.5),(x+1.5,26+k%2,z+1.5),lambda f,i,j,w,h:P['p2'] if f=='up' and k%2 else (92,160,102))
    B('n_head','n_body',(0,16,-14)); m.box('n_head',(-6.5,8,-26),(6.5,20,-13),lambda f,i,j,w,h:((30,24,26) if f in('east','west') and 3<=j<=4 and (i in(4,5)) else moss(f,i,j,w,h))); m.box('n_head',(-7,8,-30),(7,14,-24),cr); B('n_nose','n_head',(0,14,-27)); m.box('n_nose',(-7.5,13,-31),(7.5,16.4,-24),lambda f,i,j,w,h:(206,92,72) if (i//3)%2 else (190,78,62))
    for s_,n in((1,'r'),(-1,'l')): b=B('n_ear_'+n,'n_head',(s_*6.5,18,-17)); m.box(b,(s_*6.5 if s_>0 else -8,6,-19.5),(8 if s_>0 else -6.5,18.5,-14.5),fur)
    for i,(x,z) in enumerate(((7,-9),(-7,-9),(7,1),(-7,1),(7,11),(-7,11))): b=B('n_leg%d'%i,'n',(x,9,z)); m.box(b,(x-3,0,z-3),(x+3,9.5,z+3),fur)
    return m.ready()
def post():
    """Pinwheel Post: a little sister of the staff, planted"""
    m=Model('post',256); B=m.bone; B('post',None,(0,0,0)); B('stake','post',(0,0,0)); st=lambda f,i,j,w,h:P['m1'] if ((j+i)//3)%2 else P['w0']
    m.box('stake',(-.9,0,-.9),(.9,17,.9),st,px=.6,only=('north','south','east','west')); octs(m,'stake',15.6,16.4,1.5,lambda f,i,j,h:P['g1'],True); octs(m,'stake',0,1.,1.7,lambda f,i,j,h:P['g2'],True); m.box('stake',(-.8,17,-.8),(.8,21,.8),lambda *a:P['w1'],px=.6,only=('north','south','east','west','up'))
    B('phead','stake',(0,19.5,0)); m.box('phead',(-.4,19.1,-2.0),(.4,19.9,1.4),lambda *a:P['g2'],px=.5); B('pwheel','phead',(0,19.5,-1.6))
    for k in range(4): c=k%2; b=B(f'pb{k}','pwheel',(0,19.5,-1.6),Rz(90*k+45)); fine_blade(m,b,(0,19.5,-1.9),9.6,P['m1'] if c else P['m0'],P['m3'] if c else P['m2'],P['m2'] if c else P['m1'],px=.6)
    ball(m,'pwheel',(0,19.5,-3.8),1.7,[P['p0'],P['p1'],P['p2'],P['p3']],.7)
    for s_,n in((1,'r'),(-1,'l')):
        b=B('pw_'+n,'phead',(s_*1.0,19,1.2))
        for i,(L,a) in enumerate(((11.5,34),(9.4,60),(7.2,88))): fluff(m,b,(s_*1.0,19+0*i,1.2),L,3.7,s_*a,s_*6,.3+.45*i,1.1,1,n=2,seed=70+i)
        tuft(m,b,(s_*2.0,19.4,.9),1.3,seed=80)
    B('bow','stake',(0,14.6,-1.))
    for s_ in(1,-1): m.box('bow',(0 if s_>0 else -3.6,13,-1.3),(3.6 if s_>0 else 0,16.2,-1.1),cut(lambda i,j,f,s_=s_:None if abs(j-2.5)>1.+.5*(i if s_>0 else 5-i) else P['p2'] if abs(j-2.5)<.5+.4*(i if s_>0 else 5-i) else P['p3']),px=.6,only=NS)
    return m.ready()
def kite():
    """Sunset Kite: the hidden half of the wing lets go and flies as a kite"""
    m=Model('kite',256); B=m.bone; B('kite',None,(0,0,0)); n=22
    def dia(i,j,f):
        x=(i+.5-n/2)/(n/2); y=(j+.5)/28; w=(y/.62) if y<.62 else (1-y)/.38
        if abs(x)>w: return None
        if abs(x)>w-.13: return P['g1']
        if abs(x)<.05 or abs(y-.62)<.022: return P['g2']
        return [P['p3'],P['p2'],P['p1'],P['p0'],P['m0']][min(4,int(y*4.2+(.35 if x>0 else 0)))]
    m.box('kite',(-n*.35,-12,-.1),(n*.35,-12+28*.7,.1),cut(dia),px=.7,only=NS); m.box('kite',(-.35,-11,.1),(.35,7,.7),lambda *a:P['g2'],px=.7); ball(m,'kite',(0,.2,-.6),1.3,[P['p0'],P['p1'],P['p2'],P['p3']],.7)
    for s_,k in((1,'r'),(-1,'l')):
        b=B('kw_'+k,'kite',(s_*6.4,1.5,.3))
        for i,(L,a) in enumerate(((15.,46),(12.4,68),(9.6,92),(7.,116))): fluff(m,b,(s_*6.0,1.8-.6*i,.3),L,4.6,s_*a,s_*7,.2+.4*i,1.2,1,n=2,seed=90+i)
        tuft(m,b,(s_*7.2,1.6,.0),1.7,seed=99)
    p='kite'; y=-12.
    for i in range(6):
        b=B(f'kt{i}',p,(0,y,0)); m.box(b,(-.2,y-4.6,-.1),(.2,y,.1),lambda *a:P['w3'],px=.6,only=NS); c=(P['p2'],P['m1'],P['g1'])[i%3]
        for s_ in(1,-1): m.box(b,(0 if s_>0 else -2.4,y-5.6,-.12),(2.4 if s_>0 else 0,y-3.2,.12),cut(lambda ii,j,f,s_=s_,c=c:None if abs(j-1.5)>.6+.5*(ii if s_>0 else 3-ii) else c),px=.6,only=NS)
        p=b; y-=4.6
    return m.ready()
def heart():
    m=Model('heart',64); m.bone('h',None,(0,0,0)); G={}
    for j,row in enumerate(('.##.##.','#######','#######','.#####.','..###..','...#...')):
        for i,c in enumerate(row):
            if c=='#':
                for z in(0,1): G[(i-3,5-j-3,z)]=P['p0'] if (i,j) in((1,1),(1,0),(2,0)) else P['p1'] if j<=1 and i<4 else P['p3'] if i>=5 or j>=4 else P['p2']
    m.vox('h',G,(-.5,0,-1),1.); return m.ready()
def small(kind):
    m=Model(kind,64); m.bone('d',None,(0,0,0))
    if kind=='down': fluff(m,'d',(0,-3.2,0),6.6,3.4,0,14,0,.9,0,n=2,seed=4)
    if kind=='downm': fluff(m,'d',(0,-3.2,0),6.6,3.4,0,14,0,.9,1,n=2,seed=5)
    if kind=='leaf': m.box('d',(-1.4,-2.1,-.05),(1.4,2.1,.05),cut(lambda i,j,f:None if abs(i-1.5)>1.9*math.sin(math.pi*(j+.8)/6.6) else P['l1'] if i<2 else P['l2']),px=.7,only=NS)
    if kind=='petal': m.box('d',(-1.4,-1.4,-.05),(1.4,1.4,.05),cut(lambda i,j,f:None if i+j in(0,6) else P['p1'] if i<2 else P['p2']),px=.7,only=NS)
    if kind=='curl':                                                     # the wind's own handwriting: a line that ends in a curl
        n=17; T=np.zeros((n,n),int)
        for q in np.linspace(0,1,400):
            if q<.42: x,y=1+q/.42*9.,3.2+1.2*math.sin(q*4)
            else: a=-math.pi/2+(q-.42)/.58*7.4; R=5.2*(1-(q-.42)/.58*.72); x,y=10+math.cos(a)*R,8.9+math.sin(a)*R
            w=1 if q>.1 else 0
            for dx in range(-w,w+1):
                for dy in range(-w,w+1):
                    i,j=int(x+dx*.6),int(y+dy*.6)
                    if 0<=i<n and 0<=j<n: T[j,i]=max(T[j,i],1 if q<.16 else 2 if q<.5 else 3)
        m.box('d',(-6,-6,-.05),(6,6,.05),cut(lambda i,j,f:None if not T[min(16,j),min(16,i)] else P[('m2','m1','w0')[T[min(16,j),min(16,i)]-1]]),px=12/17,only=NS)
    if kind=='plus':
        for a,b in(((-.8,-2.4,-.5),(.8,2.4,.5)),((-2.4,-.8,-.5),(2.4,.8,.5))): m.box('d',a,b,lambda f,i,j,w,h:P['m0'] if f in('up','north') else P['m2'],px=.8)
    return m.ready()
PL={}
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
_K={}
def G(n):
    if n not in _K:
        _K[n]=(get2() if n=='staff' else body() if n=='body' else friend() if n=='friend' else grump() if n=='grump' else sheep3() if n=='sheep' else sniffer() if n=='sniffer' else post() if n=='post' else kite() if n=='kite' else heart() if n=='heart' else fire(int(n[4:])) if n[:4]=='fire' else small(n) if n in('down','downm','leaf','petal','curl','plus') else plant(n))
    return _K[n]
if __name__=='__main__':
    ims=[]
    for nm,cy,d in(('friend',16,70),('grump',16,70),('sheep',11,48),('sniffer',14,84),('post',14,52),('kite',-4,72),('heart',0,18),('down',0,18),('curl',0,24),('plus',0,16),('sapling',7,36),('pot',8,36),('flower',7,30),('tree',16,80),('fire0',7,34),('leaf',0,10)):
        m=G(nm); print(nm,len(m.Q),end=' ')
        for yaw in(20,) if nm not in('post','kite','sniffer','sheep') else (0,35):
            s=Scene(); s.sky=((150,178,200),(212,226,230),(1,1,1),0); s.cloud=0; b=40 if cy<=0 else 0; W=m.world({'kw_r':(Ry(-14),np.zeros(3))} if nm=='kite' else {},(np.eye(3),np.array([0,b,0.]))); g=m.geo(W,s.tex); s.add(g); s.shadow(g[0]); a=yaw*D; L=np.array([0,b+cy,0.]); cam=L+np.array([math.sin(a)*d,d*.12,-math.cos(a)*d]); y,p=aim(cam,L); ims.append(s.draw(cam,y,p,40,380,340))
    sheet(ims,5,'../out/cast.jpg',1)
