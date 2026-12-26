"""KyutiCorgi's staff: three designs, her paper corgi, a stand-in body. Original pixel art, all made here. Grip at 0,0,0, up = +Y, front = -Z."""
from filmcore import *
U=.75
def hx(s): return tuple(int(s[i:i+2],16) for i in(0,2,4))
def jit(c,k): return tuple(int(max(0,min(255,v*(1+k)))) for v in c)
C={k:hx(v) for k,v in dict(white='fbfdf6',cream='f5efd9',cream2='e4dabd',mint='b4f0c8',mint2='86dcab',jade='4fb894',jade2='2f8a7c',slate='40587c',slate2='2c3c5c',deep='1f2944',gold='ffc757',gold2='e5933a',gold3='b4682c',
  birch='e3c79c',birch2='c9a473',birch3='a07b4e',bark='74563a',stone='dce6df',stone2='b3c6c2',stone3='869ea2',apri='f4b468',apri2='de8f48',apri3='b86f36',pink='f39a98',leaf='8ccb6a',leaf2='5fa650',leaf3='3f7e46').items()}
rg=np.random.default_rng(7)
def turnz(G,k):
    """quarter turns about Z through the corner between voxels"""
    for _ in range(k%4): G={(-y-1,x,z):c for (x,y,z),c in G.items()}
    return G
def shaft(m,b,y0,y1,r,col,u=U):
    G={}
    for y in range(y0,y1):
        R=r(y) if callable(r) else r
        for x in range(-6,6):
            for z in range(-6,6):
                if math.hypot(x+.5,z+.5)<=R:
                    a=math.atan2(z+.5,x+.5)/(2*math.pi)%1; c=col(y,a,x,z)
                    if c: G[(x,y,z)]=c
    m.vox(b,G,(0,0,0),u); return m
def ribbon(m,name,parent,at,n,w,seg,ca,cb,tip=True):
    """a chain of short flat pieces that can stream; n bones"""
    p=parent; x,y,z=at
    for i in range(n):
        b=m.bone(f'{name}{i}',p,(x,y-i*seg,z)); W=w*(1-.06*i)
        def pt(f,a,j,ww,h,i=i):
            if f in('north','south'):
                if tip and i==n-1 and j>=h-2 and abs(a-(ww-1)/2)<(j-h+2.6): return None
                return cb if a in(0,ww-1) else (ca if (j+i*h)%5 else jit(ca,-.06))
            return cb
        m.box(b,(x-W/2,y-(i+1)*seg-.12,z-.18),(x+W/2,y-i*seg,z+.18),pt,px=.6); p=b
    return m
# ------------------------------------------------------------------------- A  the prize-pole pinwheel
NS=('north','south'); PX=.75
def cut(fn):
    """paint only front and back of a paper sheet; fn(col,row from the bottom,side) -> colour or None. Column 0 is the lowest x on both sides"""
    def p(f,i,j,w,h): return fn(w-1-i if f=='north' else i,h-1-j,f) if f in NS else C['cream2']
    return p
def paper_blade(m,b,o,L,flap,edge,back,depth=3.0,patch=False):
    """a real pinwheel quarter: one sheet whose free corner is bent forward and pinned to the hub.
    Own frame: up = the long pointed edge, right = where the paper bends. o = hub point"""
    n=int(round(L/PX)); h=n//2; W=h*PX; x0,y0,z0=o
    def sheet(i,j,f):
        if j>=n-i+.0 or i>=h: return None                                  # sloping outer edge
        if i==0 or j>=n-i-2: return edge
        return C['white'] if (i+j*2)%9 else C['cream']
    m.box(b,(x0,y0,z0-.2),(x0+W,y0+n*PX,z0+.2),cut(sheet),px=PX,only=NS)
    m.box(b,(x0+W-.35,y0,z0-depth),(x0+W,y0+h*PX,z0),lambda f,i,j,w,q:edge if j==0 or j==q-1 else (flap if f=='east' else back),px=PX,only=('east','west','up','down'))
    st=4; k=h/st                                                           # the bent corner comes back to the hub in steps
    for s in range(st):
        a=int(round(s*k)); e=int(round((s+1)*k)); z=z0-depth*(.42+.58*((s+1)/st)**.8)
        def fl(i,j,f,a=a):
            X=i+a+1
            if j>=X: return None
            if j==X-1: return edge
            if patch and 4<=X<=6 and 1<=j<=3: return C['gold'] if (X+j)%2 else C['gold2']
            return (flap if (X+j)%5 else jit(flap,.05)) if f=='north' else back
        m.box(b,(x0+a*PX,y0,z-.16),(x0+e*PX,y0+e*PX,z+.16),cut(fl),px=PX,only=NS)
        if s: m.box(b,(x0+a*PX-.16,y0,z),(x0+a*PX+.16,y0+a*PX,z+depth*.17),lambda *q:jit(flap,-.10),px=PX,only=('west','east'))
def hubcap(m,b,o,R1=2.0,z0=0.,z1=-5.,c=('gold','gold2','gold3')):
    x,y,z=o; k=R1*.62
    for r in(0,45): m.box(b,(x-R1,y-k*.72,z+z1),(x+R1,y+k*.72,z+z1+1.3),lambda f,i,j,w,h:C[c[0]] if f=='north' else C[c[1]],px=PX,rot=Rz(r+22.5),piv=(x,y,z)); m.box(b,(x-k*.72,y-R1,z+z1),(x+k*.72,y+R1,z+z1+1.3),lambda f,i,j,w,h:C[c[0]] if f=='north' else C[c[1]],px=PX,rot=Rz(r+22.5),piv=(x,y,z),infl=.01)
    m.box(b,(x-.9,y-.9,z+z1-.7),(x+.9,y+.9,z+z1),lambda *a:C['white'] if a[0]=='north' else C[c[0]],px=.9); m.box(b,(x-.6,y-.6,z+z1+1.3),(x+.6,y+.6,z+z0),lambda *a:C[c[2]],px=PX,only=('east','west','up','down'))
def staff_a():
    m=Model('staff_a',256); m.bone('staff',None,(0,0,0)); top=32; yw=(top+2)*U; L=12.
    def pole(y,a,x,z):
        if y>=top-3: return C['slate2'] if y<top-1 else C['slate']
        if y in(top-4,-21): return C['gold'] if (x+z)%2 else C['gold2']
        if y<-21: return C['slate'] if y>-24 else C['slate2']
        if -5<=y<=5: return C['slate'] if (y+int(a*12))%4 else C['slate2']                                 # cloth grip
        if y in(6,-6): return C['gold2']
        k=(a+y/15.)%1; return C['jade'] if k<.09 or .49<k<.58 else C['mint'] if k<.5 else C['white']         # painted barber stripe
    shaft(m,'staff',-26,top,lambda y:2.3 if y in(top-4,6,-6,-21) or -5<=y<=5 else 1.6 if y<-24 else 1.95 if y<top-3 else 2.6,pole)
    m.bone('head','staff',(0,yw,0)); m.box('head',(-1.6,yw-2.2,-2.2),(1.6,yw+1.7,2.4),lambda f,i,j,w,h:C['slate2'] if j==h-1 else C['slate'] if (i+j)%4 else jit(C['slate'],.1),px=.8); m.box('head',(-1.1,yw+1.7,-1.3),(1.1,yw+2.6,1.5),lambda *a:C['gold2'],px=.8); m.box('head',(-.6,yw-.6,2.4),(.6,yw+.6,6.2),lambda f,i,j,w,h:C['gold'] if (i+j)%2 else C['gold2'],px=.6)
    # the tail vane turns it into the wind: a swallow's tail in paper on both sides of a slate rib
    m.bone('vane','head',(0,yw,5.5)); n=15; hh=17
    def vane(f,i,j,w,h):
        if f not in('east','west'): return C['jade2']
        z=i if f=='west' else w-1-i; y=abs(j-(h-1)/2); r=1.6+.50*z; c=(z-8)*1.05
        if y>r or y<c: return None
        return C['jade'] if y>r-1.2 or z==n-1 or (c>0 and y<c+1.2) else C['white'] if (z//2)%3==0 else C['mint']
    m.box('vane',(-.3,yw-hh*PX/2,5.6),(.3,yw+hh*PX/2,5.6+n*PX),vane,px=PX,only=('east','west'))
    m.box('vane',(-.45,yw-.45,5.6),(.45,yw+.45,11.2),lambda *a:C['slate'],px=PX)
    # the old wheel behind the paper: carved, pale, older than the village
    zf=-3.; m.bone('old','head',(0,yw,zf)); 
    for k in range(8):
        def seg(f,i,j,w,h): return (C['jade2'] if j==1 and 1<=i<=w-2 and (i%3) else C['stone'] if j==0 else C['stone2']) if f in NS else C['stone3']
        m.box('old',(-2.75,yw+5.2,zf-.55),(2.75,yw+7.6,zf+.45),seg,px=.8,rot=Rz(45*k),piv=(0,yw,zf))
        if k%2: m.box('old',(-.5,yw+1.,zf-.4),(.5,yw+5.4,zf+.3),lambda *a:C['stone3'],px=.8,rot=Rz(45*k),piv=(0,yw,zf))
    m.bone('wheel','head',(0,yw,zf-.9))
    for k,(f,e,bk) in enumerate((('mint','jade','mint2'),('jade','jade2','jade2'),('mint','jade','mint2'),('jade','jade2','jade2'))):
        b=m.bone(f'blade{k}','wheel',(0,yw,zf-.9),Rz(90*k+45)); paper_blade(m,b,(0,yw,zf-1.1),L,C[f],C[e],C[bk],patch=k==0)
    hubcap(m,'wheel',(0,yw,zf-.6),2.1,0.,-4.6)
    yn=(top-4)*U; ribbon(m,'rib_l','staff',(-1.9,yn,.9),6,2.7,3.0,C['gold'],C['gold2']); ribbon(m,'rib_r','staff',(1.9,yn,1.1),5,2.7,3.0,C['mint'],C['jade'])
    paw=('0101010','0101010','1000001','0011100','0111110','0111110'); yt=8.2; m.bone('tag','staff',(0,yt+6.2,-1.9))         # the prize ticket, tied on the pole
    def tg(f,i,j,w,h):
        if f not in NS: return C['cream2']
        if j in(0,h-1) or i in(0,w-1): return C['gold2'] if (i+j)%2 else None
        if j==1 and i==w//2: return C['slate2']
        if 3<=j<9 and 1<=i<8 and paw[j-3][i-1]=='1': return C['jade2']
        return C['white']
    m.box('tag',(-2.25,yt,-2.35),(2.25,yt+5.5,-2.05),tg,px=.5,only=NS); m.box('staff',(-1.75,yt+5.6,-1.75),(1.75,yt+6.2,1.75),lambda *a:C['gold3'],px=.6)
    m.spin={'wheel':1.,'old':-.25}; m.top=yw; return m.ready()
# ------------------------------------------------------------------------- B  the shepherd's fiddlehead
def staff_b():
    m=Model('staff_b',256); m.bone('staff',None,(0,0,0)); G={}; cy=31.; R0=12.2; cx=R0-2.5; P=[]; ys=cy
    for i in range(700):
        s=i/699
        if s<.55: t=s/.55; y=-26+t*(ys+26); P.append((-2.5*S1((y-8)/20),y,0,2.25-.35*t))
        else: t=(s-.55)/.45; a=math.pi-t*4.65; R=R0-2.6*max(0,(t-.62)/.38)**1.5; P.append((cx+math.cos(a)*R,cy+math.sin(a)*R,0,1.9-.95*t))
    nz=np.random.default_rng(2).uniform(-1,1,(90,16))
    for x,y,z,r in P:
        for i in range(math.floor(x-3),math.ceil(x+3)):
            for j in range(math.floor(y-3),math.ceil(y+3)):
                for k in range(-3,3):
                    if math.hypot(i+.5-x,j+.5-y,k+.5-z)>r+.05 or (i,j,k) in G: continue
                    a=int((math.atan2(k+.5-z,i+.5-x)/(2*math.pi)%1)*8); n=nz[(j//2+30)%90,a]
                    G[(i,j,k)]=C['birch3'] if n>.86 else C['birch2'] if n>.35 else C['birch']
    for q in list(G):
        if -5<=q[1]<=5 and q[0]<4: G[q]=C['jade'] if (q[1]+q[0]+q[2])%4 else C['jade2']
        if q[1] in(6,-6) and q[0]<4: G[q]=C['gold2']
        if q[1]<-23: G[q]=C['bark']
    M={}
    for i in range(60):                                                     # moss on the weather side of the bend
        a=math.pi*(.98-.62*i/59); x=cx+math.cos(a)*(R0+1.8); y=cy+math.sin(a)*(R0+1.8)
        for k in(-1,0): M[(math.floor(x),math.floor(y),k)]=C['leaf'] if (i//4+k)%3 else C['leaf2']
    m.vox('staff',{**M,**G},(0,0,0),U); hub=(cx*U,cy*U,-1.0)
    m.box('staff',(hub[0]-.55,hub[1],.0),(hub[0]+.55,hub[1]+(R0-1)*U,1.1),lambda f,i,j,w,h:C['birch3'] if j%3 else C['birch2'],px=.6)     # the twig that carries the wheel
    def leaf(b,o,L,w,a,c,cp,tilt=22,px=.6,fold=True):
        """two halves folded along the middle rib"""
        n=int(round(L/px)); k=int(round(w/px)); x,y,z=o
        for s in(1,-1):
            def pt(i,j,f,s=s):
                q=i if s>0 else k-1-i; W=k*math.sin(math.pi*min(1,(j+1.2)/(n+1.2)*.96))**.7
                if q+.4>W: return None
                return cp if q==0 else c if q+1.5>W else a
            m.box(b,(x if s>0 else x-k*px,y,z-.15),(x+k*px if s>0 else x,y+n*px,z+.15),cut(pt),px=px,only=NS,rot=Ry(s*tilt),piv=o)
    for n,(x,y,r) in enumerate(((0.4,20*U,-62),(-2.0,13*U,52),(.9,40.5*U,34))): p=(x,y,0); m.bone(f'leaf{n}','staff',p,Rz(r)); leaf(f'leaf{n}',p,6.6,2.4,C['leaf'],C['leaf2'],C['mint'])
    m.bone('wheel','staff',hub)
    for k in range(6):
        b=m.bone(f'blade{k}','wheel',(hub[0],hub[1],hub[2]-1.2),Rz(60*k)@Ry(30)); a,c=((C['white'],C['mint2']) if k%2 else (C['mint'],C['jade'])); leaf(b,(hub[0],hub[1]+1.1,hub[2]-1.2),6.7,2.5,a,c,C['jade2'] if k%2==0 else C['jade'],tilt=16)
    hubcap(m,'wheel',(hub[0],hub[1],hub[2]+.6),1.8,1.2,-3.6)
    yn=24*U; xn=-1.3; ribbon(m,'rib_l','staff',(xn-1.2,yn,1.6),6,2.4,2.8,C['cream'],C['jade']); ribbon(m,'rib_r','staff',(xn+1.2,yn,1.6),5,2.4,2.8,C['gold'],C['gold2'])
    for s in(1,-1): m.box('staff',(xn if s>0 else xn-4.8,yn-2.4,-1.95),(xn+4.8 if s>0 else xn,yn+2.4,-1.65),cut(lambda i,j,f,s=s:None if abs(j-3.5)>1.2+.62*(i if s>0 else 7-i) or ((i if s>0 else 7-i)==7 and j in(3,4)) else C['gold2'] if abs(j-3.5)>.2+.62*(i if s>0 else 7-i) else C['gold']),px=.6,only=NS)
    m.box('staff',(xn-1.,yn-1.3,-2.5),(xn+1.,yn+1.3,-1.5),lambda *a:C['gold2'],px=.6); m.spin={'wheel':1.}; m.top=hub[1]; m.cx=hub[0]; return m.ready()
# ------------------------------------------------------------------------- C  the little storm: three wheels, one funnel
def staff_c():
    m=Model('staff_c',256); m.bone('staff',None,(0,0,0)); top=52
    def pole(y,a,x,z):
        if y>=50 and False: return None
        if y in(-22,-6,6): return C['gold'] if (x+z)%2 else C['gold2']
        if y<-22: return C['stone'] if y>-25 else C['stone3']
        if -5<=y<=5: return C['white'] if (y+int(a*12))%4 else C['cream2']
        if y>14: return C['slate'] if y%5 else C['slate2']
        k=(a+y/13.)%1; return C['mint2'] if k<.13 else C['slate'] if k<.62 else C['slate2']
    shaft(m,'staff',-27,top-1,lambda y:2.6 if y in(-22,-6,6) else 2.25 if y<14 else 1.5,pole)
    for w,(y,r0,W,H,n,th,cols) in enumerate(((14,1.6,4.6,6.8,6,38,('mint2','jade','jade2')),(23,1.8,6.8,8.8,7,42,('mint','white','jade')),(33,2.0,9.4,12.0,8,45,('white','mint','jade')))):
        p=(0,y*U,0); m.bone(f'wheel{w}','staff',p); wn=int(round(W/PX)); hn=int(round(H/PX))
        for k in range(n):
            def sail(i,j,f):
                t=(j+.5)/hn; half=wn/2*(.34+.66*t); X=i+.5-wn/2
                if abs(X)>half or j>=hn-round(2.2*abs(X/half)**2) : return None
                return C[cols[2]] if abs(X)>half-1 or j>=hn-1-round(2.2*abs(X/half)**2) else C[cols[1]] if (j//2)%3==2 else C[cols[0]]
            R=Ry(360/n*k)@Rx(-th); b=m.bone(f'sail{w}_{k}',f'wheel{w}',p,Ry(360/n*k)); m.box(b,(-W/2,p[1],-r0-.15),(W/2,p[1]+hn*PX,-r0+.15),cut(sail),px=PX,only=NS,rot=Rx(-th)@Ry(24),piv=(0,p[1],-r0))
        for r in(0,45): m.box(f'wheel{w}',(-r0-.5,p[1]-.7,-r0-.5),(r0+.5,p[1]+.9,r0+.5),lambda f,i,j,ww,h:C['gold'] if f=='up' or i%2 else C['gold2'],px=PX,rot=Ry(r),piv=p,infl=-.02 if r else 0)
    F={}
    for i in range(200):
        s=i/199; a=-math.pi/2+s*8.4; R=5.2*(1-s*.82); x,y=math.cos(a)*R,math.sin(a)*R+top+3.4
        for q in(-1,0):
            for d in((0,0),(-1,0),(0,-1),(-1,-1)) if s<.72 else ((0,0),(-1,0)): F[(math.floor(x)+d[0],math.floor(y)+d[1],q)]=C['gold'] if s>.80 else C['stone'] if (i//18)%3 else C['mint2']
    m.bone('curl','staff',(0,top*U,0)); m.vox('curl',F,(0,0,0),U)
    yn=11.5*U; ribbon(m,'rib_l','staff',(-1.7,yn,1.6),5,2.2,2.8,C['mint'],C['jade']); ribbon(m,'rib_r','staff',(1.7,yn,1.6),4,2.2,2.8,C['gold'],C['gold2'])
    m.spin={'wheel0':1.6,'wheel1':-1.2,'wheel2':.9}; m.axis='y'; m.top=33*U; return m.ready()
# ------------------------------------------------------------------------- Pleat, a corgi folded out of a prize ticket
def pleat():
    """paper reads as big flat facets with one crease between them, never as speckle"""
    u=.7; m=Model('pleat',128); B=m.bone; B('pleat',None,(0,0,0)); by=1.7; A1,A2,A3=C['apri'],C['apri2'],hx('f9c98a'); W1,W2=C['white'],C['cream']
    B('p_body','pleat',(0,by+2.,0)); G={}
    for x in range(-3,3):
        for y in range(0,6):
            for z in range(-6,7):
                X=abs(x+.5)
                if X+max(0,y-2.6)*.8>3.6 or (z in(-6,6) and (y in(0,5) or X>2)): continue
                q=(z+6)/13; saddle=y>=2 and y>=2+abs(q-.5)*0; c=(A3 if (z+y)%13<6 else A1) if saddle else (W1 if (z-y)%9<6 else W2)
                if z<-3 or (z>4 and y<3): c=W1 if y%5 else W2
                G[(x,y,z)]=c
    m.vox('p_body',G,(0,by,0),u)
    m.box('p_body',(-3.0,by+1.5,-5.6*u),(3.0,by+4.75,-3.8*u),lambda f,i,j,w,h:C['jade2'] if j==h-1 else C['jade'] if (i+j)%4 else C['mint'],px=.7); m.box('p_body',(-.75,by+.6,-6.15*u),(.75,by+2.1,-5.2*u),lambda *a:C['gold'],px=.75)
    for i in range(4): z=(-2.4+i*2.1)*u; m.box('p_body',(-.17,by+4.1,z),(.17,by+5.1,z+1.0),lambda *a:W2,px=.5)                     # punched ticket edge along the spine
    B('p_neck','p_body',(0,by+3.6,-4.4*u)); B('p_head','p_neck',(0,by+3.8,-5.*u)); H={}; hy=by+3.3; hz=-5.4*u
    for x in range(-4,4):
        for y in range(0,7):
            for z in range(-5,1):
                X=abs(x+.5)
                if X+max(0,y-4.4)*.9>4.1 or (y==0 and X>3): continue
                blaze=X<1.0+(.9 if y<4 else 0) or y<2.6; c=(W1 if x<0 or y<2 else W2) if (blaze and z<0) else (A1 if (z+4)*1.+(y-2)*.8<3.2 else A3)
                H[(x,y,z)]=c if not(z>-1 and y<3) else A2
    for x in(-2,-1,0,1):
        for y in(0,1,2):
            for z in(-7,-6):
                if not(y==2 and z==-7): H[(x,y,z)]=W1 if y<2 else W2
    for x in(-1,0): H[(x,2,-7)]=C['deep']
    for x in(-3,2):
        for y in(3,4): H[(x,y,-5)]=C['deep']
    for x in(-4,3): H[(x,2,-5)]=C['pink']
    m.vox('p_head',H,(0,hy,hz),u)
    for x in(-3,2): m.box('p_head',(x*u+.08,hy+4.4*u,hz-5.08*u),(x*u+.38,hy+4.9*u,hz-4.9*u),lambda *a:C['white'],px=.3)
    B('p_lid','p_head',(0,hy+4*u,hz))
    for x in(-3,2): m.box('p_lid',(x*u-.03,hy+2.96*u,hz-4.86*u),(x*u+u+.03,hy+5.04*u,hz-4.6*u),lambda f,i,j,w,h:C['apri'] if j<h-1 else C['apri3'],px=.7)
    B('p_jaw','p_head',(0,hy+.1,hz-4*u)); m.box('p_jaw',(-1.3*u,hy-.8*u,hz-6.6*u),(1.3*u,hy-.03,hz-3.6*u),lambda f,i,j,w,h:W2,px=.7); m.box('p_jaw',(-.7*u,hy-.5*u,hz-7.3*u),(.7*u,hy-.1*u,hz-5*u),lambda f,i,j,w,h:C['pink'],px=.7)
    for s,n in((1,'r'),(-1,'l')):
        p=(s*2.35*u,hy+5.7*u,hz-1.6*u); b=B('p_ear_'+n,'p_head',p,Rz(-s*20)); wd=(5,5,4,3,2,1)
        for y,wv in enumerate(wd): m.box(b,(p[0]-wv*u/2,p[1]+y*u-.3,p[2]-.5),(p[0]+wv*u/2,p[1]+(y+1)*u-.3,p[2]+.4),lambda f,i,j,w,h,y=y,wv=wv:(C['pink'] if f=='north' and 0<i<w-1 and 0<y<5 else A2 if f=='south' or y>4 else A1),px=u,only=('north','south','east','west')+(('up',)))
    for n,x,z in(('fr',1,-4),('fl',-1,-4),('br',1,4.2),('bl',-1,4.2)):
        b=B('p_leg_'+n,'p_body',(x*1.2,by+.5,z*u)); m.box(b,(x*1.2-.7,0,z*u-.72),(x*1.2+.7,by+.1,z*u+.72),lambda f,i,j,w,h:W1 if j<h-1 else W2,px=.7,only=('north','south','east','west','down'))
    p=(0,by+3.9,6.6*u+.7); B('p_tail','p_body',p,Rx(-14))                           # the tail is a tiny pinwheel: he wags by spinning
    for k in range(4):
        r=Rz(90*k+45); f=C['mint'] if k%2 else C['jade']; e=C['jade'] if k%2 else C['jade2']
        m.box('p_tail',(p[0],p[1],p[2]-.12),(p[0]+1.8,p[1]+3.6,p[2]+.12),cut(lambda i,j,F:None if j>=6-i else (C['white'] if i and j<5-i else e)),px=.6,only=NS,rot=r,piv=p)
        m.box('p_tail',(p[0],p[1],p[2]+.7),(p[0]+1.8,p[1]+1.8,p[2]+.9),cut(lambda i,j,F:None if j>i else f),px=.6,only=NS,rot=r,piv=p); m.box('p_tail',(p[0]+1.55,p[1],p[2]),(p[0]+1.8,p[1]+1.8,p[2]+.8),lambda *a:e,px=.6,only=('east','west'),rot=r,piv=p)
    m.box('p_tail',(-.5,p[1]-.5,p[2]-1.),(.5,p[1]+.5,p[2]+1.4),lambda *a:C['gold'],px=.7); return m.ready()
# ------------------------------------------------------------------------- a stand-in for her own skin
def body(over=None,name='standin'):
    m=Model(name,128); B=m.bone; B('root',None,(0,0,0)); B('waist','root',(0,12,0)); B('body','waist',(0,24,0)); B('head','body',(0,24,0)); B('rightArm','body',(5,22,0)); B('rightItem','rightArm',(6,13,0)); B('leftArm','body',(-5,22,0)); B('rightLeg','root',(1.9,12,0)); B('leftLeg','root',(-1.9,12,0))
    r=np.random.default_rng(4); K=dict(sk='f3cba6',sk2='e3b48e',ha='7a4a30',ha2='93603f',ha3='613824',wh='fdf8ec',wh2='ece3cd',or1='c9776a',or2='b5655a',bl='5a6484',bl2='4e5876',sh='8c5638',sh2='6f4029',ey='3a2a2e',li='d0736a',ck='eda996'); K={k:hx(v) for k,v in {**K,**(over or {})}.items()}; J=lambda c:jit(K[c],r.uniform(-.03,.03))
    def face(i,j):
        if j<2 or (j==2 and i not in(3,)) or i in(0,7): return 'ha2' if (i*3+j)%4==0 else 'ha'
        if j==4 and i in(1,2,5,6): return 'wh' if i in(1,6) else 'ey'
        if j==5 and i in(1,2,5,6): return 'ey' if i in(2,5) else 'wh' if i in(1,6) else 'sk'
        if j==6 and i in(1,6): return 'ck'
        if j==6 and i in(3,4): return 'li'
        return 'sk2' if j==7 else 'sk'
    hair=lambda i,j:'ha2' if (i*3+j*2)%5==0 else 'ha3' if (i+j*3)%7==0 else 'ha'
    m.box('head',(-4,24,-4),(4,32,4),lambda f,i,j,w,h:J(face(i,j) if f=='north' else 'sk2' if f=='down' else hair(i,j)))
    m.box('head',(-4,24,-4),(4,32,4),lambda f,i,j,w,h:J(hair(i,j)) if (f in('up','south') or (f in('east','west') and (j<7 if (i<6 if f=='west' else i>1) or 1 else 0)) or (f=='north' and (j<2 or (j==2 and i not in(2,3)) or (i in(0,7) and j<8)))) else None,infl=.45)
    def tor(f,i,j,w,h):
        if j>=11: return J('wh2')
        if f=='north': return J('wh' if (2<=i<=5 and j>1) or j<1 else 'or2' if (i+j)%5==0 else 'or1')
        return J('or2' if (i*2+j)%6==0 else 'or1')
    m.box('body',(-4,12,-2),(4,24,2),tor); m.box('body',(-4,21,1),(4,25,3),lambda f,i,j,w,h:J('or1' if j<3 else 'or2'),infl=.2)
    arm=lambda f,i,j,w,h:J(('sk' if f=='down' else 'or2') if f in('up','down') else 'sk' if j>=10 else 'wh' if j>=8 else 'or2' if (i*2+j)%6==0 else 'or1')
    m.box('rightArm',(4,12,-2),(7,24,2),arm); m.box('leftArm',(-7,12,-2),(-4,24,2),arm)
    leg=lambda f,i,j,w,h:J('sh2' if f=='down' else 'sh' if j>=9 else 'wh' if j==8 else 'bl2' if (i+j*2)%5==0 else 'bl')
    m.box('rightLeg',(.02,0,-2),(3.98,12,2),leg); m.box('leftLeg',(-3.98,0,-2),(-.02,12,2),leg); return m.ready()
_C={}
def get(n):
    if n not in _C: _C[n]=dict(a=staff_a,b=staff_b,c=staff_c,pleat=pleat,body=body)[n]()
    return _C[n]
def wind(m,L,t=0.,k=1.,turn=None):
    """ribbons streaming, wheels turning: for stills. t ticks, k strength"""
    for n in m.bones:
        if n.startswith('rib_'):
            i=int(n[5:]); s=1 if n[4]=='l' else -1; L[n]=(Rx(-(30 if i==0 else 9+9*math.sin(t*.35-i*.9+s))*k)@Rz(s*(6 if i==0 else 5*math.sin(t*.31-i*.8))*k),np.zeros(3))
        if n=='tag': L[n]=(Rz(6*math.sin(t*.3)),np.zeros(3))
    ax=Ry if getattr(m,'axis','z')=='y' else Rz
    for n,q in m.spin.items(): L[n]=(ax((t*9 if turn is None else turn)*q),np.zeros(3))
    return L
if __name__=='__main__':
    ims=[]
    for nm,cy,d in(('a',11,92),('b',11,92),('c',13,92),('pleat',5,30),('body',16,70)):
        m=get(nm); from collections import Counter; print(Counter({n.rstrip('0123456789_'):0 for n in m.bn}+Counter(m.bn[i].rstrip('0123456789_') for i in m.B)) if 0 else dict(Counter(m.bn[i].rstrip('0123456789_') for i in m.B))); print(nm,len(m.boxes),'boxes',len(m.Q),'faces',m.tex[0].shape,'x',m.Q[...,0].min(),m.Q[...,0].max(),'y',m.Q[...,1].min(),m.Q[...,1].max(),'z',m.Q[...,2].min(),m.Q[...,2].max())
        for yaw in(0,90,35,-145):
            s=Scene(); s.sky=((168,190,206),(206,220,226),(1,1,1),0); s.cloud=0; b=0 if nm in('pleat','body') else 21; L=wind(m,{},6,1,12) if hasattr(m,'spin') else {}
            W=m.world(L,(np.eye(3),np.array([0,b,0.]))); s.add(m.geo(W,s.tex,0.)); s.shadow(m.geo(W,s.tex)[0]); a=yaw*D; cam=np.array([math.sin(a)*d,b+cy+d*.12,-math.cos(a)*d]); y,p=aim(cam,(0,b+cy,0)); ims.append(s.draw(cam,y,p,40,480,560))
    sheet(ims[:12],4,'../out/art1.jpg',1); sheet(ims[12:],4,'../out/art2.jpg',1)
