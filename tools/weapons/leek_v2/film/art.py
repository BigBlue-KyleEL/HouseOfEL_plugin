"""ducky's models: the leek in both forms, Quaver, a stand-in body, notes, a bit of world. Everything is original pixel art made here."""
from core import *
rng=np.random.default_rng(39)
LS=float(os.environ.get('LEEK','.45'))      # V2: size of the leek in his hand, seen from outside (V1 = 1). First person has its own size and did not change
def small(m,k=LS):
    for b in m.boxes: b['a']=b['a']*k; b['b']=b['b']*k
    for n,(p,o) in m.bones.items(): m.bones[n]=(p,o*k)
    return m.ready()
LU=.75                                                                    # one leek voxel in units
def hx(s): return tuple(int(s[i:i+2],16) for i in(0,2,4))
def jit(c,k): return tuple(int(max(0,min(255,v*(1+k)))) for v in c)
DIG={'0':('111','101','101','101','111'),'1':('010','110','010','010','111'),'3':('111','001','111','001','111'),'9':('111','101','111','001','111')}
def leaf_path(a0,L,bend,fold=None):
    x=y=0.; o=[]
    for i in range(int(L*2)):
        s=i/2/L; a=a0*(.5+bend*s)+(0 if fold is None or s<fold[0] else fold[1]*min(1,(s-fold[0])*6)); x+=math.sin(a*D)*.5; y+=math.cos(a*D)*.5; o.append((x,y,a,s))
    return o
def leek(form):
    A=form=='aura'; m=Model('leek_'+form,256); m.bone('leek',None,(0,0,0)); m.bone('roots','leek',(0,-8*LU,0)); S={}; col=np.random.default_rng(3).uniform(-1,1,24)
    if A: ramp=[(-9,hx('ffffff')),(-5,hx('f2fffd')),(0,hx('d4fbf4')),(5,hx('a6f2e6')),(10,hx('74e2d5')),(14,hx('46cfc2')),(99,hx('2fb3aa'))]
    else: ramp=[(-9,hx('f4f1dc')),(-6,hx('fbfae9')),(-1,hx('f8f8d4')),(3,hx('f0f5a6')),(6,hx('dbec8c')),(9,hx('c8dc76')),(12,hx('b0ca5c')),(14,hx('8fb546')),(99,hx('6b9c34'))]
    for y in range(-8,17):
        r=2.35 if y>-3 else 2.35+1.05*math.sin(math.pi*min(1,(y+8.6)/5.2))**.8 if y>-8 else 2.1
        if y>12: r=2.35+.12*(y-12)
        for x in range(-4,4):
            for z in range(-4,4):
                X,Z=x+.5,z+.5
                if math.hypot(X,Z)>r+.28: continue
                k=int((math.atan2(Z,X)/(2*math.pi)+.5)*12)%12; yy=y+col[k]*1.7; c=[c for t,c in ramp if yy<=t][0]
                n=col[(k*5+y//5)%24]; c=jit(c,.035*n-(.07 if k%3==0 else 0))
                if not A and y>=11 and (k+y)%4==0: c=hx('7ba63c')
                S[(x,y,z)]=c
    if A:                                                                  # five stave lines round the shank, with notes standing off them
        for i,y in enumerate((3,5,7,9,11)):
            for q in [q for q in S if q[1]==y]: S[q]=DK if (q[0]+q[2]+i)%5 else TEAL
        for x,y,z,c in((-1,4,-4,PINK),(-1,5,-4,PINK),(1,8,-4,WHITE),(1,9,-4,WHITE),(3,6,0,PINK),(3,7,0,PINK),(-4,10,0,WHITE),(-4,9,0,WHITE),(0,6,3,WHITE),(0,7,3,WHITE)): S[(x,y,z)]=c
    else:
        for q in [q for q in S if q[1] in(9,10)]: S[q]=PINK if (q[0]+q[1])%4 else PINK2                      # rubber band
        for q in [(x,y,z) for x in range(-4,4) for z in range(-4,4) for y in(9,10) if 2.4<math.hypot(x+.5,z+.5)<=3.35]: S[q]=PINK if (q[0]*2+q[2]+q[1])%5 else PINK2
    m.vox('leek',S,(0,0,0),LU)
    R={}; rr=np.random.default_rng(8)
    for i in range(11):
        a=i*2.4; r=.5+1.7*rr.random(); x=math.cos(a)*r; z=math.sin(a)*r
        for j in range(rr.integers(2,5)): R[(int(math.floor(x)),-9-j,int(math.floor(z)))]=(HI if (i+j)%3 else WHITE) if A else (hx('d8c79a') if (i+j)%3 else hx('b7a06c')); x+=rr.uniform(-.6,.6)+math.cos(a)*.35; z+=rr.uniform(-.6,.6)+math.sin(a)*.35
    m.vox('roots',R,(0,0,0),LU)
    # leaves: a wide flat fan like his pictures; number 3 is folded over like the first one
    k=1.16 if A else 1.; spec=[(-60,17,.95,None,0,-1.5),(-31,23,.75,None,1,2.6),(2,27,.3,None,-1,-2.6),(30,23,.8,(.64,70),1,2.2),(62,16,1.,None,0,-2.2)]
    used=set()
    for n,(a0,L,bend,fold,zo,bow) in enumerate(spec):
        b=m.bone('leaf%d'%n,'leek',(0,13.5*LU,0)); G={}; L=L*k; w0=1.7; pth=leaf_path(a0,L,bend,fold); rg=np.random.default_rng(20+n); cut=rg.integers(-3,1,9)
        for x,y,a,s in pth:
            W=w0+1.25*math.sin(math.pi*min(1,.10+s*.8))-.5*(s<.3); W=W*(1-.75*max(0,s-.72)/.28) if A else W
            for j in range(-8,9):
                o=j/2.
                if abs(o)>W: continue
                if not A and s*L>L+cut[int(o+4)]*.9: continue
                px,py=x+o*math.cos(a*D),14+y-o*math.sin(a*D); e=abs(o)/W; z=zo+(1 if e>.62 and s>.15 else 0)+int(round(bow*s*s*1.3))
                if A: c=WHITE if e<.24 and s<.75 else HI if e<.5 else TEAL if e<.86 else DK; c=PINK if s>.93 and n in(1,3) else HI if s>.9 else c
                else:
                    f=int(o*1.3+4+n); c=[LEAF1,LEAF2,LEAF3,LEAF2,LEAF4][(f+n)%5]; c=hx('a8c652') if s<.12 else LEAF1 if e<.2 else c; c=jit(c,rg.uniform(-.05,.05)); c=hx('9cc257') if s*L>L-1.4+cut[int(o+4)]*.9 else c
                q=(math.floor(px),math.floor(py),z)
                if s<.4 and q in used: continue                             # two leaves never share a voxel at the collar
                G[q]=tuple(int(v) for v in c)
        used|=set(G)
        m.vox(b,G,(0,0,-LU*.5),LU)
    if A:
        m.bone('halo','leek',(0,15*LU,0)); G={}
        for i in range(120):
            a=i*2*math.pi/120; q=(math.floor(8.2*math.cos(a)),0,math.floor(8.2*math.sin(a)))
            if 13<i<20: continue
            G[q]=WHITE if (i//6)%4==0 else PINK if 62<i<68 else HI if i%12<7 else TEAL
        m.vox('halo',G,(0,14*LU,0),LU)
    else:                                                                  # the tag: a red 01 (Kyle, 2026-12-24; it was 39)
        P=(3.2*LU,9.5*LU,-3.4*LU); m.bone('tag','leek',P); u=.5; m.box('tag',(P[0]-.2,P[1]-1.6,P[2]-.2),(P[0]+.2,P[1]+.2,P[2]+.2),lambda f,i,j,w,h:(250,250,240)); W,H=11,9
        def pt(f,i,j,w,h):
            if f not in('north','south'): return hx('d9cfa4')
            if j==0 and i in(0,10): return None
            if j in(0,8) or i in(0,10): return TEAL
            if j==1 and i==5: return hx('9a8a60')
            for d,x0 in(('0',2),('1',6)):
                if 2<=j<=6 and x0<=i<x0+3 and DIG[d][j-2][i-x0]=='1': return hx('dc1f2b')
            return hx('fbf7e4')
        m.box('tag',(P[0]-W*u/2,P[1]-1.4-H*u,P[2]-.25),(P[0]+W*u/2,P[1]-1.4,P[2]+.25),pt,px=u)
    return m.ready()
def quaver(form='leek'):
    """The living eighth note: note head = a duckling, stem and flag on its crown. Aura: halo and plasma wings (the Electric Angel)."""
    A=form=='aura'; u=.6; m=Model('quaver_'+form,128); m.bone('quaver',None,(0,0,0)); m.bone('q_body','quaver',(0,1.2,0)); G={}; r2=np.random.default_rng(1)
    for x in range(-5,5):
        for y in range(0,8):
            for z in range(-5,6):
                X,Y,Z=x+.5,y+.5-3.1+.10*x,z+.5
                if (X/3.9)**2+(Y/3.15)**2+(Z/3.7)**2>1.0: continue
                c=WHITE if (Z<-1.2 and Y<-.2 and abs(X)<2.3) else HI if Y>1.7 or (Y<-1.6) else TEAL; c=DK if Y<-2.4 and Z>0 else c; G[(x,y,z)]=jit(c,r2.uniform(-.03,.0))
    for q in((-1,4,4),(0,4,4),(-1,5,4),(0,5,4),(-1,5,5),(0,5,5)): G[q]=TEAL
    f=lambda x,y:min(z for (a,b,z) in G if (a,b)==(x,y))
    for x in(-3,-2,-1,0,1,2):                                             # a flat little face
        for y in(2,3,4): G[(x,y,-4)]=WHITE if y==2 and abs(x+.5)<2 else TEAL if y<4 or abs(x+.5)>2 else HI
    for x in(-3,2): G[(x,3,-4)]=G[(x,4,-4)]=NAVY; G[(x,2,-4)]=PINK
    m.vox('q_body',G,(0,1.2,0),u); by=1.2
    g=lambda s:(lambda F,i,j,w,h:s)
    for x in(-3,2): m.box('q_body',(x*u+.1,by+4.55*u,f(x,4)*u-.06),(x*u+.36,by+4.95*u,f(x,4)*u+.1),g(WHITE))            # glint
    zf=f(0,3)*u; m.box('q_body',(-.8*u,by+2.6*u,zf-1.25*u),(.8*u,by+3.2*u,zf+.2),g(PINK)); m.bone('q_beak','q_body',(0,by+2.5*u,zf)); m.box('q_beak',(-.6*u,by+2.15*u,zf-.95*u),(.6*u,by+2.6*u,zf+.2),g(PINK2))
    m.bone('q_lid','q_body',(0,by+3.5*u,0)); 
    for x in(-3,2): m.box('q_lid',(x*u-.04,by+2.96*u,f(x,3)*u+.12),(x*u+u+.04,by+5.04*u,f(x,3)*u+.42),lambda F,i,j,w,h:HI if j<h-1 else DK,px=.6)
    for s,n in((1,'r'),(-1,'l')):
        b=m.bone('q_wing_'+n,'q_body',(s*3.6*u,by+4.2*u,.2)); W={}
        if A:
            for i in range(7):
                for j in range(3-i//3): W[((3+i) if s>0 else -4-i,3+j+i//2,0)]=WHITE if j==1 and i<5 else HI if i<5 else PINK if i==6 else TEAL
        else:
            for i in range(3):
                for j in range(3-i): W[(3+(0 if i<2 else 1),2+j,-1+i) if s>0 else (-4-(0 if i<2 else 1),2+j,-1+i)]=HI if j else DK
        m.vox(b,W,(s*.05,by+.04,.05),u)
        m.bone('q_foot_'+n,'quaver',(s*1.3*u,1.3,0)); m.box('q_foot_'+n,(s*1.3*u-.4,0,-1.0),(s*1.3*u+.4,.4,.4),g(PINK)); m.box('q_foot_'+n,(s*1.3*u-.2,.4,-.2),(s*1.3*u+.2,1.5,.2),g(PINK2))
    m.bone('q_stem','q_body',(1.5*u,by+5.8*u,0)); T={(1,y,0):(NAVY if y<12 else DK) for y in range(5,13)}; m.vox('q_stem',T,(.04,by,.04),u); m.bone('q_flag','q_stem',(2*u,by+12.6*u,0)); K={}
    for i,(x,y) in enumerate([(2,12),(2,11),(3,11),(3,10),(4,10),(4,9),(5,9),(5,8),(5,7),(4,6)]): K[(x,y,0)]=NAVY if i<3 else DK if i<6 else TEAL if i<9 else HI
    m.vox('q_flag',K,(0,by,0),u)
    if A:
        m.bone('q_halo','q_body',(0,by+8.2*u,0)); H={}
        for i in range(60):
            a=i*2*math.pi/60; H[(math.floor(4.1*math.cos(a)),8,math.floor(4.1*math.sin(a)))]=WHITE if i%10<4 else HI
        m.vox('q_halo',H,(.05,by+.66,.05),u)
    return m.ready()
def body():
    """stand-in for ducky's own skin: dark hoodie with turquoise trim, headphones, 39 on the back"""
    m=Model('standin',128); B=m.bone; B('root',None,(0,0,0)); B('waist','root',(0,12,0)); B('body','waist',(0,24,0)); B('head','body',(0,24,0)); B('rightArm','body',(5,22,0)); B('rightItem','rightArm',(6,13,0)); B('leftArm','body',(-5,22,0)); B('rightLeg','root',(1.9,12,0)); B('leftLeg','root',(-1.9,12,0))
    r=np.random.default_rng(4); C=dict(h1=(62,70,88),h2=(74,84,104),h3=(50,56,72),skin=(214,166,132),skin2=(200,150,118),hair=(48,40,46),hair2=(70,58,62),pant=(92,98,114),pant2=(80,86,102),shoe=(232,238,238),wh=(244,250,250))
    def q(c): return lambda *a:None
    J=lambda c:jit(C.get(c,PALC.get(c,(255,0,255))) if isinstance(c,str) else c,r.uniform(-.035,.035))
    def face(i,j):
        if j<2 or (j==2 and i not in(3,4)) or (i in(0,7) and j<5): return 'hair2' if (i*3+j)%4==0 else 'hair'
        if j==4 and i in(1,2,5,6): return 'wh' if i in(1,6) else (26,40,52)
        if j==3 and i in(1,2,5,6): return 'hair'
        if j==6 and i in(3,4,5): return (170,104,92)
        return 'skin2' if j==7 else 'skin'
    def head(f,i,j,w,h): return J(face(i,j) if f=='north' else ('skin2' if f=='down' else ('hair2' if (i*3+j*2)%5==0 else 'hair') if (f in('south','up') or j<5 or (f=='east' and i<4) or (f=='west' and i>3)) else 'skin'))
    m.box('head',(-4,24,-4),(4,32,4),head); m.box('head',(-4,28,-4),(4,32,4),lambda f,i,j,w,h:J('hair2' if (i+j*2)%5==0 else 'hair') if (f in('up','south') or (j<2 or (j==2 and (i*7)%3!=0))) else None,infl=.35)
    m.box('head',(-1,32.4,-1),(1,33.4,1),lambda *a:J('wh')); m.box('head',(-4.6,32,-1),(4.6,33,1),lambda f,i,j,w,h:J('t'));
    for s in(1,-1): x=4.2 if s>0 else -5.8; m.box('head',(x,26,-2),(x+1.6,30,2),lambda f,i,j,w,h:J('wh' if (f in('east','west') and 0<i<w-1 and 0<j<h-1) else 't')); m.box('head',(4.2 if s>0 else -5.2,30,-1),(5.2 if s>0 else -4.2,33,1),lambda *a:J('t'))
    def tor(f,i,j,w,h):
        if f=='south' and 3<=j<=7:
            for d,x0 in(('3',0),('9',4)):
                if x0<=i<x0+3 and DIG[d][j-3][i-x0]=='1': return J('h')
        if f=='north': return J('wh' if i in(3,4) and j<2 else 't' if i==3 and j<10 else 'h3' if i==4 and j<10 or (j==8 and 1<=i<=6) else 't' if j==11 else 'h2' if (i*2+j)%5==0 else 'h1')
        return J('t' if j==11 and f in('east','west','south') else 'h2' if (i*2+j)%5==0 else 'h1')
    m.box('body',(-4,12,-2),(4,24,2),tor); m.box('body',(-4,21,1),(4,25,3),lambda f,i,j,w,h:J('h3' if j>2 else 'h2'),infl=.2)
    arm=lambda f,i,j,w,h:J(('skin' if f=='down' else 'h2') if f in('up','down') else 'skin' if j>=10 else 't' if j==9 else 'wh' if j in(3,) else 'h2' if (i*2+j)%5==0 else 'h1')
    m.box('rightArm',(4,12,-2),(8,24,2),arm); m.box('leftArm',(-8,12,-2),(-4,24,2),arm)
    leg=lambda f,i,j,w,h:J('t' if f=='down' or j==11 else 'shoe' if j>=9 else 'pant2' if (i+j*2)%5==0 else 'pant')
    m.box('rightLeg',(-.0+.02,0,-2),(3.98,12,2),leg); m.box('leftLeg',(-3.98,0,-2),(-.02,12,2),leg); return m.ready()
# ---------------------------------------------------------------- notes and little world
def notes():
    o={}
    for nm,(a,b,c) in dict(teal=(HI,TEAL,DK),white=(WHITE,WHITE,HI),pink=((255,170,205),PINK,PINK2)).items():
        E={}
        for x in range(0,4):
            for y in range(0,3):
                for z in range(0,2):
                    if (x in(0,3)) and y in(0,2) and not((x,y) in((3,2),(0,0))): continue
                    E[(x,y,z)]=a if y==2 else b if y==1 else c
        n8=dict(E); 
        for y in range(2,10): n8[(3,y,0)]=n8[(3,y,1)]=b if y>5 else c
        for x,y in((4,9),(4,8),(5,8),(5,7),(6,7),(6,6),(6,5)): n8[(x,y,0)]=n8[(x,y,1)]=a if y>7 else b
        n2=dict(E); 
        for (x,y,z),v in E.items(): n2[(x+7,y+1,z)]=v
        for y in range(2,10): n2[(3,y,0)]=n2[(3,y,1)]=c; n2[(10,y+1,0)]=n2[(10,y+1,1)]=c
        for x in range(3,11):
            for q in(0,1,2): n2[(x,8+q+(x-3)//4-0,0)]=n2[(x,8+q+(x-3)//4,1)]=a if q==2 else b
        n4=dict(E)
        for y in range(2,10): n4[(3,y,0)]=n4[(3,y,1)]=b if y>5 else c
        for k,V,cx in(('8',n8,3),('2',n2,5.5),('4',n4,2)):
            m=Model('note'+k+nm,128); m.bone('n',None,(0,0,0)); m.vox('n',V,(-cx,-4,-1),1.); o[k+nm[0]]=m.ready()
    return o
def inst(m,ps,tex,glow=1.):
    """many copies: ps = [(pos, R, scale)]"""
    if not ps: return None
    T=tex.add(m.tex[0]); R=np.array([p[1]*p[2] for p in ps],F32); P=np.array([p[0] for p in ps],F32); n=len(ps); k=len(m.Q); Q=(np.einsum('nij,qkj->nqki',R,m.Q)+P[:,None,None]).reshape(-1,4,3); N=np.einsum('nij,qj->nqi',R/np.array([p[2] for p in ps],F32)[:,None,None],m.N).reshape(-1,3); return Q,N,np.tile(m.U,(n,1,1)),np.full(n*k,T,np.int32),glow
def dummy():
    m=Model('dummy',128); m.bone('d',None,(0,0,0)); r=np.random.default_rng(6); st=lambda f,i,j,w,h:jit((206,172,92) if (i+j//3)%3 else (178,142,70),r.uniform(-.06,.06)); wd=lambda f,i,j,w,h:jit((126,92,56) if i%3 else (104,74,44),r.uniform(-.05,.05))
    m.box('d',(-1.5,0,-1.5),(1.5,10,1.5),wd); m.box('d',(-4,9,-3),(4,21,3),lambda f,i,j,w,h:(PINK if math.hypot(i-3.5,j-5.5)<1.6 else (246,246,238) if math.hypot(i-3.5,j-5.5)<3 else TEAL if math.hypot(i-3.5,j-5.5)<4.2 else st(f,i,j,w,h)) if f=='north' else st(f,i,j,w,h)); m.box('d',(-11,16,-1),(11,18.6,1),wd)
    m.box('d',(-3.5,21,-3.5),(3.5,28,3.5),lambda f,i,j,w,h:(60,44,30) if f=='north' and (j,i) in((2,1),(2,5),(3,1),(3,5),(5,2),(5,3),(5,4)) else st(f,i,j,w,h)); return m.ready()
def sheep():
    m=Model('sheep',128); r=np.random.default_rng(7); wo=lambda f,i,j,w,h:jit((240,238,230) if (i*3+j*5)%7 else (222,220,212),r.uniform(-.03,.03)); sk=lambda f,i,j,w,h:jit((196,160,140),r.uniform(-.04,.04))
    m.bone('s',None,(0,0,0)); m.bone('s_head','s',(0,15,-6)); m.box('s',(-5,8,-8),(5,18,8),wo); 
    def fc(f,i,j,w,h):
        if f=='north': return (30,28,34) if j==2 and i in(0,5) else (250,250,250) if j==2 and i in(1,4) else (222,150,150) if j==4 and i in(2,3) else sk(f,i,j,w,h)
        return sk(f,i,j,w,h)
    m.box('s_head',(-3,13,-12),(3,19,-6),fc); m.box('s_head',(-3.6,17,-10.5),(3.6,20.4,-5.4),wo)
    for i,(x,z) in enumerate(((3,-5.5),(-3,-5.5),(3,5.5),(-3,5.5))): b=m.bone('s_leg%d'%i,'s',(x,8,z)); m.box(b,(x-1.5,0,z-1.5),(x+1.5,8,z+1.5),lambda f,i,j,w,h:wo(f,i,j,w,h) if j<3 else sk(f,i,j,w,h))
    return m.ready()
def scenery(run=False):
    m=Model('world',1024); m.bone('w',None,(0,0,0)); r=np.random.default_rng(12)
    bark=lambda f,i,j,w,h:jit((112,84,54) if (i*5+(j//3)*3)%7>1 else (88,64,40),r.uniform(-.06,.06)); 
    def lf(f,i,j,w,h): v=r.random(); return None if v<.07 else jit((72,122,58) if v<.5 else (58,102,48) if v<.8 else (92,142,70),0)
    st=lambda f,i,j,w,h:jit((132,134,138) if ((i//4)*7+(j//3)*5)%4 else (108,110,114),r.uniform(-.05,.05)); gr=lambda f,i,j,w,h:jit((112,148,84),r.uniform(-.1,.1)) if f=='up' or (f!='down' and j<3+(i*7)%3) else jit((122,88,60),r.uniform(-.1,.1))
    def tree(x,z,h): m.box('w',(x,0,z),(x+16,h*16,z+16),bark,only=('north','south','east','west')); m.box('w',(x-32,h*16-24,z-32),(x+48,h*16+8,z+48),lf); m.box('w',(x-16,h*16+8,z-16),(x+32,h*16+40,z+32),lf)
    for x,z,h in((-272,-330,5),(180,-400,6),(330,-250,5),(-420,-120,6),(410,120,5),(-360,210,5),(-60,-520,7),(120,430,5),(-190,400,6)): tree(x,z,h)
    for x,z,w,d,h in((-560,-560,240,96,2),(300,-620,260,112,3),(-700,-60,96,240,2),(560,-80,112,260,2),(-160,600,300,96,2)): m.box('w',(x,0,z),(x+w,h*16,z+d),gr)
    for x,z,s in((-170,-150,14),(176,-120,10),(-150,170,12),(230,90,16)): m.box('w',(x,0,z),(x+s*1.4,s*.8,z+s),st)
    fl=[(250,240,240),(244,120,170),(250,220,110),(150,210,250)]
    for _ in range(90):
        a=r.uniform(0,6.283); d=r.uniform(70,420); x,z=math.cos(a)*d,math.sin(a)*d; c=fl[r.integers(4)]; h=r.integers(3,6); T=r.random()<.45
        if T: m.box('w',(x,0,z),(x+1,h,z+1),lambda *q:(70,124,58)); m.box('w',(x-1,h,z-1),(x+2,h+2,z+2),lambda f,i,j,w,hh,c=c:c)
        else:
            for k in range(4): dx,dz=r.uniform(-4,4,2); hh=r.integers(3,7); m.box('w',(x+dx,0,z+dz),(x+dx+1,hh,z+dz+1),lambda *q:jit((104,150,76),r.uniform(-.1,.1)))
    if run: m.boxes=[b for b in m.boxes if (min(abs(b['a'][0]),abs(b['b'][0]))>58 and b['a'][0]*b['b'][0]>0 or b['b'][1]<9 and min(abs(b['a'][0]),abs(b['b'][0]))>16) and abs(b['a'][2])<520]
    return m.ready()
_C={}
def get(n):
    if n not in _C: _C[n]=dict(leek=lambda:small(leek('leek')),aura=lambda:small(leek('aura')),quaver=lambda:quaver('leek'),angel=lambda:quaver('aura'),body=body,notes=notes,dummy=dummy,sheep=sheep,world=scenery,run=lambda:scenery(True))[n]()
    return _C[n]
if __name__=='__main__':
    ims=[]
    for nm,z,d,c in(('leek',9,64,8),('aura',9,64,8),('quaver',4.5,17,4),('angel',4.5,17,4),('body',16,60,16)):
        m=get(nm); print(nm,len(m.boxes),'boxes',len(m.Q),'faces',m.tex[0].shape)
        for yaw in(0,90,35,-140):
            s=Scene(); s.sky=((40,46,60),(70,80,98),(1,1,1),0); s.cloud=0; W=m.world({},(np.eye(3),np.array([0,30,0.]))); s.add(m.geo(W,s.tex,0.)); a=yaw*D; cam=np.array([math.sin(a)*d,30+c+d*.18,-math.cos(a)*d]); y,p=aim(cam,(0,30+c,0)); ims.append(s.draw(cam,y,p,40,480,480))
    sheet(ims,8,'/home/claude/ref/art.jpg',.5)
