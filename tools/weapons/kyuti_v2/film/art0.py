from filmcore import *
def jit(c,k): return tuple(int(max(0,min(255,v*(1+k)))) for v in c)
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
_c={}
def world():
    if 1 not in _c: _c[1]=scenery()
    return _c[1]
_sheep=sheep
def sheep():
    if 2 not in _c: _c[2]=_sheep()
    return _c[2]
