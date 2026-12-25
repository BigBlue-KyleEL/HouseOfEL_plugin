"""Narashi's things. Staff: today's voxels cut into bones (V1) and the same design cleaned up (V2). Grip 0,0,0, up +Y, front -Z, teeth to -X. Bones: staff > ring parts, crescent, lantern > bub/bubg, tas0 > tas1"""
import sys
from filmcore import *; import functools
def hx(s): return tuple(int(s[i:i+2],16) for i in(0,2,4))
def jit(c,k): return tuple(int(max(0,min(255,v*(1+k)))) for v in c)
PLUM=[(34,14,32),(52,22,48),(72,32,66),(96,46,88),(124,64,112)]; LACQ=[(46,16,46),(70,26,70),(98,38,96),(128,54,124),(160,78,150)]; LEAF=[(84,14,58),(120,24,80),(158,40,106),(196,70,140),(226,120,176)]; GOLD=[(96,56,18),(150,98,34),(198,146,56),(232,190,92),(252,230,160)]
GLASS=[(58,30,120),(96,54,170),(146,90,206),(206,112,168),(240,130,110),(252,168,84),(255,214,140)]; GGOLD=[(196,128,30),(232,168,48),(248,204,84),(255,232,140),(255,253,232)]
AMB,COR,PNK,VIO=(242,163,58),(238,106,77),(224,80,143),(154,76,200); HIW,GLI,EDGE=(255,250,236),(255,214,110),(78,28,74)
TIP1=(-28+14)*.75; RC1=np.array([-.375,(15+14)*.75,0]); 
# ---------------------------------------------------------------- today's staff, voxel for voxel
def old_parts():
    import make_staff3d as ms,make_anchor3d as a3,make_scythe3d as s3
    full=dict(ms.staff_voxels()); FOOT,TOP=ms.FOOT,ms.TOP_SHAFT; RC,RO,RI=ms.RC,ms.R_OUT,ms.R_IN; hx_=int(RC[0]+RI*.62)+1; hy=int(RC[1]-RI*.72); cx,cy,r=ms.LANTERN[0],ms.LANTERN[1]+.6,3.5
    s=s3.Sculpt(); s.moon((RC[0]-2.6,RC[1]-.4),6.7,(RC[0]+.3,RC[1]+.4),5.0,1.6,part='lacq',rim=.8,base=1.4,keep=lambda x,y:x<RC[0]-.8 and math.hypot(x-RC[0],y-RC[1])<RI+.2); moon=set(s.v)
    top=int(RC[1]+RI); lan=set((0,y,-1 if y%2 else 0) for y in range(int(cy+r)+1,top))
    for x in range(-5,6):
        for y in range(int(cy-5),int(cy+6)):
            for z in range(-5,5):
                px,py,pz=x+.5-cx,y+.5-cy,z+.5; d=math.sqrt(px*px+py*py+pz*pz)
                if d<r or (r-.3<py<r+1 and math.hypot(px,pz)<1.6) or (-r-1<py<-r+.3 and math.hypot(px,pz)<1): lan.add((x,y,z))
    P=dict(staff={},crescent={},lantern={},bub={},tas0={},tas1={})
    for k in full:
        x,y,z=k; p=full[k]
        if k in lan and p in('gold','glass','chain'): b='bub' if p=='glass' else 'lantern'
        elif k in moon and p in('lacq','gold') and math.hypot(x+.5-RC[0],y+.5-RC[1])<RI: b='crescent'
        elif hx_-4<=x<=hx_+4 and y<=hy and x>3.4 and y>hy-16 and not (y>hy-1 and abs(x-hx_)>0): b='tas1' if y<=hy-7 else 'tas0'
        else: b='staff'
        P[b][k]=p
    assert sum(len(v) for v in P.values())==len(full)
    return P,full,a3
def flipv(v): return (-v[0]-1,v[1],-v[2]-1)
FM=dict(north='south',south='north',east='west',west='east',up='up',down='down')
def staff1():
    P,full,a3=old_parts(); m=Model('staff_v1',256); u=.75; org=np.array([0,14*u,0]); B=m.bone; hy=int(15-6.9*.72); hx_=int(.5+6.9*.62)+1
    q=lambda x,y,z:np.array([-x*u,(y+14)*u,-z*u]); B('staff',None,(0,0,0)); B('crescent','staff',q(.5,15,0)); B('lantern','staff',q(.5,21,0)); B('bub','lantern',q(.5,14.2,0)); B('bubg','lantern',q(.5,14.2,0)); B('tas0','staff',q(hx_+.5,hy+1,.5)); B('tas1','tas0',q(hx_+.5,hy-6,0))
    c={}
    def col(v,f):
        k=flipv(v)
        if k not in c: c[k]={}
        if f not in c[k]: c[k][f]=a3.colour(full,k,FM[f])
        return c[k][f]
    for b,V in P.items():
        if b=='bub': continue
        m.sheets(b,{flipv(k):1 for k in V},org,u,col,split=.45)
    # the glass: a full little ball, so it can move on its own inside the bars
    bubble_in(m,'bub',(-.375,(14.2+14)*u,0),2.05,.7,GLASS); bubble_in(m,'bubg',(-.375,(14.2+14)*u,0),2.05,.7,GGOLD,True)
    m.R=6.45; return finish(m,TIP1,22.)
def finish(m,foot,lan):
    m.foot=foot; m.lan=np.array([m.bones['bub'][1][0],m.bones['bub'][1][1],0.]); m.rc=m.bones['crescent'][1]; return m.ready()
def bubble_in(m,b,c,r,u,P,gold=False):
    n=int(math.ceil(r/u)); G={}
    for x in range(-n,n):
        for y in range(-n,n):
            for z in range(-n,n):
                if math.sqrt((x+.5)**2+(y+.5)**2+(z+.5)**2)*u<=r+.05:
                    t=(n-y-.5)/(2*n); G[(x,y,z)]=P[min(5,int(t*6))] if not gold else P[4-min(4,int(t*5))]
    top=max(k[1] for k in G)
    for k in list(G):
        if k[2]<=-n+1 and k[0] in(0,1) and k[1] in(0,): G[k]=(255,244,232)
        if k==(1,1,-n): G[k]=(255,255,250)
    m.sheets(b,G,c,u)
# ---------------------------------------------------------------- V2: the concept sheet, clean, in the same blocky style
U2=.5
def staff2_():
    m=Model('staff_v2',256); u=U2; B=m.bone; gy=43.5                                        # ring centre, voxels above the grip
    RCv=(0.,gy); q=lambda x,y,z=0.:np.array([x*u,y*u,z*u]); nz=np.random.default_rng(3)
    B('staff',None,(0,0,0)); B('crescent','staff',q(0,gy)); B('lantern','staff',q(0,gy+10.4)); B('bub','lantern',q(0,gy-.4)); B('bubg','lantern',q(0,gy-.4)); B('tas0','staff',q(-9.5,gy-9.5)); B('tas1','tas0',q(-9.5,gy-16.4))
    g=lambda k:GOLD[max(0,min(4,k))]
    # --- shaft, straight, a ribbon of gold wound round it
    G={}
    def disk(y0,y1,r,c):
        for y in range(y0,y1):
            for x in range(-5,5):
                for z in range(-5,5):
                    d=math.hypot(x+.5,z+.5)
                    if d<=r: G[(x,y,z)]=c(x,y,z,d) if callable(c) else c
    def wood(x,y,z,d):
        a=math.atan2(z+.5,x+.5)/(2*math.pi); w=(y*.085-a)%1
        if w<.24: return g(4) if w<.055 else g(3) if w<.15 else g(2)
        if w<.29: return PLUM[0]
        return PLUM[2] if (x*5+z*3+(y//5)*2)%7<3 else PLUM[1] if (x+y//3)%5 else PLUM[3]
    disk(-14,27,1.65,wood)                                                      # Kyle 2026-12-24: slimmer (was 2.75: 6 voxels across, now 4)
    disk(-15,-13,2.6,lambda x,y,z,d:g(4) if y==-14 and d>1.7 else g(2)); disk(-19,-15,2.2,lambda x,y,z,d:LACQ[3] if y>=-16 else LACQ[2] if y>=-18 else LACQ[1]); disk(-20,-19,1.6,g(2)); disk(-21,-20,1.6,g(3)); disk(-22,-21,.8,g(4))
    disk(27,30,2.6,lambda x,y,z,d:g(4) if y==29 else g(3) if y==28 else g(1)); disk(30,32,2.2,lambda x,y,z,d:LACQ[2]); 
    # --- ring: round, evenly thick, bright outer bevel, four sun rays
    Ro,Ri=13.4,10.7
    def ringcol(x,y,d,z):
        a=math.atan2(y,-x); lit=.5+.5*math.sin(a+.6)                                       # light from the upper left as she is seen from the front
        if d>Ro-.95: return g(4 if lit>.86 else 3)
        if d<Ri+.75: return g(1)
        return g(3 if lit>.6 else 2)
    for x in range(-15,15):
        for y in range(-15,15):
            d=math.hypot(x+.5,y+.5)
            if Ri<=d<=Ro and not (abs(x+.5)<3.5 and y<-9.2):
                for z in range(-2,2):
                    if z in(-2,1) and (d>Ro-.6 or d<Ri+.5): continue
                    G[(x,int(gy)+y,z)]=ringcol(x+.5,y+.5,d,z)
    for deg in(88,59,30,1):
        a=math.radians(deg); c,s_=-math.cos(a),math.sin(a)
        for x in range(-21,8):
            for y in range(-8,21):
                U_=(x+.5)*c+(y+.5)*s_; V=-(x+.5)*s_+(y+.5)*c
                if Ro-1<U_<Ro+3.7 and abs(V)<1.75:
                    for z in range(-2,2): G[(x,int(gy)+y,z)]=g(4) if U_>Ro+2.8 else g(3) if V*(-1)>.6 else g(2) if abs(V)<=.6 else g(1)
    # --- flower: leaves behind, petals, heart
    fy=31.5
    for x in range(-11,11):
        for y in range(-9,9):
            px,py=x+.5,y+.5; a=math.atan2(py,px); d=math.hypot(px,py)
            for t,L,w in((198,10.6,2.5),(228,8.8,2.3),(-18,10.6,2.5),(-48,8.8,2.3)):
                e=math.radians(t); U_=px*math.cos(e)+py*math.sin(e); V=-px*math.sin(e)+py*math.cos(e); k=w*math.sin(math.pi*min(1,max(0,U_/L))**.75)
                if 0<U_<L and abs(V)<k: G.setdefault((x,int(fy)+y,-1),LEAF[4] if abs(V)<.5 and U_<L*.8 else LEAF[3] if V*(1 if t<100 else -1)>0 else LEAF[2]); G.setdefault((x,int(fy)+y,0),LEAF[1])
    FL=("............","....3443....",".23.2332.32.",".2331331332.","332133331233","4433bBBb3344","3332bBBb2333","221122221122",".2331221332.",".11.2332.11.","....2332....","....1221....")
    for j,row in enumerate(FL):
        for i,c in enumerate(row):
            if c=='.': continue
            x,y=5-i,int(fy)+5-j; card=4<=i<=7 or 4<=j<=7
            for z in((-5,-4,-3) if card else (-4,-3)): G[(x,y,z)]=g(int(c)) if c.isdigit() else g(2)
            if c in'bB':
                for z in(-7,-6): G[(x,y,z)]=g(4) if c=='B' and j==5 else g(3) if c=='B' else g(3 if j==5 else 2)
    m.sheets('staff',G,(0,0,0),u,split=.13)
    # --- crescent: a plum moon that rides over the ring, gold rim, a gold vine in it. Its own bone, so it can travel round the ring
    M={}
    for x in range(-16,17):
        for y in range(-16,17):
            px,py=x+.5,y+.5; e=math.radians(200); qx,qy=px*math.cos(e)+py*math.sin(e),-px*math.sin(e)+py*math.cos(e)       # qx outward along the moon's back
            o=math.hypot(px,py); i=math.hypot(px-2.7*(-math.cos(math.radians(20)))*-1*-1,py-2.7*math.sin(math.radians(20)))
            if o<14.2 and i>10.75 and (px>-2.) and not (py<-10 and px<3):
                th=min(14.2-o,i-10.75)
                for z in range(-3,3):
                    a=math.atan2(py,px); vine=abs((14.2+10.75)/2-.6+1.15*math.sin(a*7.5)-(o+i)/2)<.55
                    M[(x,int(gy)+y,z)]=g(3 if py>-3 else 2) if th<.95 else g(2) if vine and z in(-3,2) and th>1.2 else LACQ[3] if o>12.6 else LACQ[2]
    m.sheets('crescent',M,(0,0,0),u)
    # --- lantern: link chain, bell cap with a brim, a cage of bars standing clear of the bubble, foot
    L={}
    cy=int(gy)
    for y,(xs,zs) in {cy+10:((-1,0),(-1,0)),cy+9:((-2,1),(-1,)),cy+8:((-2,1),(-1,)),cy+7:((-1,0),(-1,0))}.items():
        for x in xs:
            for z in zs: L[(x,y,z)]=g(2) if y%2 else g(3)
    for y,r,k in((cy+6,1.6,4),(cy+5,3.2,3),(cy+4,5.2,3)):
        for x in range(-6,6):
            for z in range(-6,6):
                d=math.hypot(x+.5,z+.5)
                if d<=r: L[(x,y,z)]=g(4) if (d>r-1.1 and y==cy+5) else g(2) if y==cy+4 and d>r-1 else g(k)
    def prof(y): return 4.9*math.sqrt(max(0,1-((y+.5)/6.)**2))+.2
    for y in range(-5,4):
        for i in range(6):
            a=(i+0)*math.pi/3; r=prof(y); x,z=int(math.floor(r*math.cos(a))),int(math.floor(r*math.sin(a))); L[(x,cy+y,z)]=g(3 if y>-2 else 2)
    for x in range(-6,6):
        for z in range(-6,6):
            d=math.hypot(x+.5,z+.5)
            if 4.4<=d<=5.4: L[(x,cy-1,z)]=g(3)
            if d<=3.: L[(x,cy-5,z)]=g(3) if d>1.8 else g(2)
            if d<=1.7: L[(x,cy-6,z)]=g(2)
    m.sheets('lantern',L,(0,0,0),u)
    bubble_in(m,'bub',q(0,gy-.4),2.3,.5,GLASS); bubble_in(m,'bubg',q(0,gy-.4),2.3,.5,GGOLD,True)
    # --- tassel: cord, two beads, a skirt of gold leaf over magenta leaf
    T0={};T1={}; ty=int(gy)-10; tx=-10
    for y in range(ty-1,ty+2): T0[(tx,y,-1)]=T0[(tx,y,0)]=g(2)
    for yb,r in((ty-3,1.7),(ty-6,1.35)):
        for x in range(-2,3):
            for y in range(-2,2):
                for z in range(-2,2):
                    if math.sqrt((x+.0)**2+(y+.5)**2+(z+.5)**2)<=r: T0[(tx+x,yb+y,z)]=g(4 if y>=0 and x<=0 else 3 if y>=0 else 2)
    for k,w in enumerate((1,2,2,3,3,3,3,2,2,1,1,0)):
        y=ty-8-k
        for x in range(-w,w+1):
            for z in range(-1 if w<2 else -2,1 if w<2 else 2):
                if w>=2 and abs(x)==w and z in(-2,1): continue
                gd=k<4 or (k<7 and (x%2==0)); T1[(tx+x,y,z)]=(g(4) if k<2 else g(3) if x%2 else g(2)) if gd else LEAF[4] if x==0 and k<9 else LEAF[3] if (x+k)%3 else LEAF[2]
    m.sheets('tas0',T0,(0,0,0),u); m.sheets('tas1',T1,(0,0,0),u); m.R=6.7; return finish(m,-22*u,gy*u)
# ---------------------------------------------------------------- her (a stand-in: loose dark hair, coral jacket)
def body(K=None,name='body'):
    m=Model(name,128); B=m.bone; B('root',None,(0,0,0)); B('waist','root',(0,12,0)); B('body','waist',(0,24,0)); B('head','body',(0,24,0)); B('rightArm','body',(5,22,0)); B('rightItem','rightArm',(6,13,0)); B('leftArm','body',(-5,22,0)); B('rightLeg','root',(1.9,12,0)); B('leftLeg','root',(-1.9,12,0))
    r=np.random.default_rng(4); K0=dict(sk='e9b78f',sk2='d49d78',ha='2e1f2b',ha2='3f2b3a',ha3='21161f',wh='fff4e2',wh2='ecd9c4',or1='f0805a',or2='d9653f',bl='4a3a63',bl2='3e3054',sh='f3ead8',sh2='c9b9a4',ey='3a2230',li='c95f62',ck='ee9d86',tr='ffc65e'); K={k:hx(v) for k,v in {**K0,**(K or {})}.items()}; J=lambda c:jit(K[c],r.uniform(-.025,.025))
    def face(i,j):
        if j<2 or (j==2 and i not in(3,4)) or i in(0,7): return 'ha2' if (i*3+j)%4==0 else 'ha'
        if j==4 and i in(1,2,5,6): return 'wh' if i in(1,6) else 'ey'
        if j==5 and i in(1,2,5,6): return 'ey' if i in(2,5) else 'wh'
        if j==6 and i in(1,6): return 'ck'
        if j==6 and i in(3,4): return 'li'
        return 'sk2' if j==7 else 'sk'
    hair=lambda i,j:'ha2' if (i*3+j*2)%5==0 else 'ha3' if (i+j*3)%7==0 else 'ha'
    m.box('head',(-4,24,-4),(4,32,4),lambda f,i,j,w,h:J(face(i,j) if f=='north' else 'sk2' if f=='down' else hair(i,j)))
    m.box('head',(-4,24,-4),(4,32,4),lambda f,i,j,w,h:J('tr' if j==1 and f!='up' and f!='south' and name=='body' else hair(i,j)) if (f in('up','south') or (f in('east','west') and (j<8 if (i<5 if f=='west' else i>2) else j<4)) or (f=='north' and (j<2 or (i in(0,7) and j<7)))) else None,infl=.45)
    if name=='body': m.box('head',(-3.6,17.5,3.2),(3.6,25,4.6),lambda f,i,j,w,h:None if j==h-1 and i%2 else J(hair(i,j+3)))       # hair down her back
    def tor(f,i,j,w,h):
        if j>=11: return J('bl')
        if f=='north': return J('wh' if (3<=i<=4 and j>0) or j<1 else 'tr' if j==9 else 'or2' if (i+j)%5==0 else 'or1')
        return J('tr' if j==9 else 'or2' if (i*2+j)%6==0 else 'or1')
    m.box('body',(-4,12,-2),(4,24,2),tor)
    arm=lambda f,i,j,w,h:J(('sk' if f=='down' else 'or2') if f in('up','down') else 'sk' if j>=10 else 'tr' if j==9 else 'or2' if (i*2+j)%6==0 else 'or1')
    m.box('rightArm',(4,12,-2),(7,24,2),arm); m.box('leftArm',(-7,12,-2),(-4,24,2),arm)
    leg=lambda f,i,j,w,h:J('sh2' if f=='down' else 'sh' if j>=9 else 'bl2' if (i+j*2)%5==0 else 'bl')
    m.box('rightLeg',(.02,0,-2),(3.98,12,2),leg); m.box('leftLeg',(-3.98,0,-2),(-.02,12,2),leg); return m.ready()
STAFF=[2]                                                                                    # which staff the films use
_K={}
def G(n):
    if n=='staff': n='staff%d'%STAFF[0]
    if n not in _K: _K[n]=dict(staff1=staff1,staff2=staff2_,body=body)[n]()
    return _K[n]
def view(m,L,yaw,cy,d,size=(420,560),b=20.,fov=40,sky=((112,160,214),(196,216,234),(1,1,1),0),pitch=.08):
    s=Scene(); s.sky=sky; s.cloud=0; W=m.world(L,(np.eye(3),np.array([0,b,0.]))); g=m.geo(W,s.tex); s.add(g); s.shadow(g[0]); a=yaw*D; k=np.array([0,b+cy,0.]); cam=k+np.array([math.sin(a)*d,d*pitch,-math.cos(a)*d]); y,p=aim(cam,k); return s.draw(cam,y,p,fov,*size)
if __name__=='__main__':
    ims=[]; hide={'bubg':(np.eye(3)*1e-3,np.zeros(3))}
    for n in('staff1','staff2'):
        m=G(n); print(n,'quads',len(m.Q),'texture',m.tex[0].shape,{b:int((m.B==i).sum()) for i,b in enumerate(m.bn)},m.Q.min((0,1)).round(1),m.Q.max((0,1)).round(1))
        for yaw,cy,d in((0,9,66),(30,21,30),(90,21,34),(0,21,30),(180,21,30)): ims.append(view(m,hide,yaw,cy,d))
    sheet(ims,5,'../out/staffs.jpg',.9)
