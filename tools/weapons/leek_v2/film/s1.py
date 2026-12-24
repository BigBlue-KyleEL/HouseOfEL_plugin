"""Skill 1: how he carries it. Leek Mode = a street performer keeping the beat; Aura Mode = calm, light, dangerous."""
from film import *
LR=dict(yaw=-16,lean=-3,twist=-8,side=1.5,hx=.5,hz=.2,hy=8,hp=2,fr=(4.0,2.4,0),fl=(-2.4,-1.8,0),ra=(26,62),la=(16,14),phi=84,el=66,roll=96,sl=-1.)     # Leek Mode ready: leek up in his hand, ticking like a metronome
AR=dict(yaw=-20,lean=4,twist=-10,side=-1,hx=0,hz=.4,hy=20,hp=-2,fr=(4.4,4.6,0),fl=(-2.6,-3.8,0),ra=(58,40),la=(22,26),phi=104,el=-16,roll=96,sl=-1.)      # Aura Mode ready: low behind him like a drawn sword
def hold(P,n): return keys(n,{0:P})
def leek_ready(n=39):
    c=hold(LR,n); t=T(n); b=2*np.pi*t/BEAT; q=2*np.pi*t/n; d=np.abs(np.sin(b/2))**1.5
    c['up']-=.75*d; c['fr'][:,2]+=0; c['fl'][:,2]=1.5*np.maximum(0,np.sin(b/2+.3))**3*0; c['lean']+=1.2*np.sin(b-.4); c['side']+=2.7*np.sin(b/2); c['hx']+=.8*np.sin(b/2); c['hp']+=-9*np.maximum(0,np.sin(b-.2))+1; c['hr']+=5*np.sin(b/2-.5); c['hy']+=3*np.sin(q); m=np.sin(b/2-.55); c['el']+=17*m*(1.25-.25*m*m)-1; c['phi']+=3*np.sin(b/2-.8); c['ra'][:,1]+=3.4*np.sin(b-.9); c['ra'][:,0]-=5*np.sin(b/2-.3); c['la'][:,1]+=5+6*np.sin(b/2+.6); c['la'][:,0]+=6*np.sin(b/2); c['twist']+=1.6*np.sin(b/2+.4)
    z=np.maximum(0,np.sin(b+.5)); c['fl'][:,2]+=.9*z; return c                                  # his front foot taps
def leek_idle(n=156):
    """four bars: nods along, spins the leek like a baton (Quaver is thrown off and lands on his head), catches, a last look at the tag"""
    r=rep(leek_ready(),n); t=T(n); K={0:{**LR},34:{**LR},
      39:dict(lean=3,twist=-14,ra=(16,40),phi=70,el=44,roll=80,hy=14,hp=-10,la=(10,24),up=-1.2),
      43:dict(lean=-4,twist=2,ra=(26,96),phi=60,el=70,roll=40,hy=20,hp=8,up=.3,la=(30,40)),
      46:dict(ra=(30,120),phi=20,el=130,roll=20,hy=16,hp=26,lean=-9,up=.4),50:dict(ra=(24,140),phi=0,el=330,roll=0,hy=12,hp=38,lean=-11,la=(46,62)),54:dict(ra=(24,146),el=560,hy=12,hp=42,up=.5,lean=-12),
      58:dict(ra=(22,150),el=790,hp=42,lean=-11,la=(58,74),up=.3),62:dict(ra=(20,134),el=790+20,hp=30,lean=-6,up=-.6),65:dict(ra=(14,96),phi=0,el=787,hp=4,lean=5,up=-1.4,hy=4,la=(30,30)),
      70:dict(ra=(8,86),phi=20,el=790,roll=20,hp=0,hy=0,lean=0,up=0,la=(14,18)),78:dict(ra=(8,84),phi=24,el=788,roll=24,hy=6,hp=14,lean=-3),
      92:dict(ra=(4,92),phi=40,el=796,roll=40,hy=6,hp=17,lean=-4,side=2,la=(12,20)),
      100:dict(ra=(18,74),phi=70,el=790,roll=80,hy=8,hp=6,lean=-2,la=(12,14)),106:{**LR,'el':720+62,'up':-.8},112:{**LR,'el':786}}
    a=keys(n,{k:{**v,**({'el':v['el']} if 'el' in v else {})} for k,v in K.items()}); 
    for k in a:                                                                                  # the beat goes on underneath
        if k in('wx','wy','wz','wyaw'): continue
        d=r[k]-np.asarray(LR.get(k,BASE[k]),float); a[k]=a[k]+d*(np.interp(t,[0,32,40,66,76,106,114,156],[1,1,.25,.25,.7,.7,1,1]).reshape(-1,*[1]*(d.ndim-1)))
    u=C1((t-46)/17); a['ty']=26*4*u*(1-u); a['tz']=-3*np.sin(np.pi*u)
    a['el']=np.where(t>=118,a['el']-720,a['el']); a['el'][-1]=a['el'][0]; return a
def qleek_idle(): return quaver('head:0',moves=[(44,'pt:-7,43,-3',8,5),(60,'head:0',7,4)],face=[(0,10),(20,10),(26,70),(34,10),(44,0),(53,200),(60,360),(70,340),(84,390),(98,370),(110,370),(130,300),(138,370),(156,370)],sing=[(4,22),(120,150)],beat=1.,K=dict(fz=[(0,0),(43,0),(46,30),(60,-30),(70,0)],wing=[(0,0),(39,0),(41,60),(44,0),(65,0),(67,50),(73,0)],br=[(64,0),(67,22),(71,-18),(75,12),(79,0)]))
def leek_walk(n=39):
    """a strut: the leek marks the beat, one step a beat-half"""
    sp=3.45; c=hold({**LR,'yaw':-6,'hy':2,'twist':-4,'lean':1,'ra':(22,62),'phi':76,'el':64,'roll':90},n); t=T(n); q=t/BEAT; w=2*np.pi*q
    z,y=gait(q,sp,BEAT,.5,2.6); c['fr']=np.stack([2.3+0*t,z,y],1); z,y=gait(q+.5,sp,BEAT,.5,2.6); c['fl']=np.stack([-2.1+0*t,z,y],1)
    c['up']+=1.1+.9*np.cos(2*w-.6); c['side']+=3.2*np.sin(w-.3); c['hx']+=.7*np.sin(w-.2); c['twist']+=7*np.sin(w+1.4); c['lean']+=1.6*np.cos(2*w); c['hr']-=3*np.sin(w-.6); c['hp']+=3.5*np.cos(2*w-1.); c['la'][:,1]=16+30*np.maximum(0,np.sin(w+1.7))+0*t; c['la'][:,0]=np.where(True,14+8*np.sin(w),0); c['el']+=9*np.cos(2*w-1.5); c['phi']+=8*np.sin(w-.8); c['ra'][:,1]+=11*np.cos(2*w-1.3); c['wz']=-sp*t; return c
def leek_run(n=39):
    """arms pumping, the leek is his relay baton; Quaver lies flat on his head and hangs on"""
    sp=4.49; cy=BEAT; c=hold({**LR,'yaw':0,'twist':0,'lean':17,'hy':0,'hp':3,'side':0,'ra':(6,40),'phi':12,'el':62,'roll':84,'sl':-1.},n); t=T(n); q=t/cy; w=2*np.pi*q
    z,y=gait(q,sp,cy,.36,4.6,-.6); c['fr']=np.stack([2.0+0*t,z,y],1); z,y=gait(q+.5,sp,cy,.36,4.6,-.6); c['fl']=np.stack([-2.0+0*t,z,y],1)
    c['up']+=1.2+1.7*np.cos(2*w-2.3); c['twist']+=11*np.sin(w+1.4); c['side']+=2.4*np.sin(w-.4); c['lean']+=2*np.cos(2*w-.6); c['hp']+=2.5*np.cos(2*w-1.6); c['la'][:,0]=-6+0*t; c['la'][:,1]=10+62*np.sin(w+1.7); c['ra'][:,1]=30-58*np.sin(w+1.7); c['el']+=-34*np.sin(w+1.5); c['phi']+=5*np.sin(w-1.); c['wz']=-sp*t; return c
def aura_ready(n=78):
    """almost nothing moves, and it's all on purpose: slow breath, weight in the back leg, leek alive in his hand"""
    c=hold(AR,n); t=T(n); q=2*np.pi*t/n; c['up']+=.35*np.sin(2*q)-.3; c['hx']+=.6*np.sin(q-.3); c['lean']+=1.2*np.sin(2*q-.5); c['twist']+=1.6*np.sin(q); c['side']+=.9*np.sin(q+.7); c['hy']+=3*np.sin(q-.6); c['hp']+=1.3*np.sin(2*q-1.); c['ra'][:,1]+=2.2*np.sin(2*q-1.1); c['el']+=2.6*np.sin(2*q-1.7); c['phi']+=2.4*np.sin(q-1.1); c['roll']+=4*np.sin(q); c['la'][:,1]+=3*np.sin(2*q-.8); c['la'][:,0]+=4*np.sin(q-.4); return c
def aura_idle(n=156):
    """turns the blade over, looks along it, feels light: his heels leave the ground for a bar, and he comes down without a sound"""
    r=rep(aura_ready(),n); t=T(n); K={0:AR,30:AR,40:dict(ra=(30,58),phi=70,el=10,roll=60,hy=30,hp=-6,lean=3),50:dict(ra=(18,82),phi=18,el=34,roll=8,hy=14,hp=4,twist=-6,yaw=-22,lean=0,la=(18,20)),
      62:dict(ra=(14,88),phi=-30,el=38,roll=-20,hy=4,hp=6,la=(20,40)),70:dict(ra=(14,86),phi=-34,el=36,roll=160,hy=2,hp=5),80:dict(ra=(30,58),phi=40,el=10,roll=150,hy=12,hp=8,twist=-6,la=(48,52),lean=-4),
      90:dict(ra=(52,48),phi=96,el=-10,roll=94,la=(54,58),hp=16,lean=-7,yaw=-18,hy=16,fr=(3.4,3.0,0),fl=(-2.6,-1.4,0)),108:dict(ra=(54,50),phi=100,el=-10,roll=94,la=(56,60),hp=18,lean=-8,hy=16),122:dict(ra=(52,40),phi=106,el=-14,roll=94,la=(30,32),hp=-4,lean=5,hy=28),134:AR}
    a=keys(n,K); 
    for k in a:
        if k in('wx','wy','wz','wyaw'): continue
        a[k]=a[k]+r[k]-np.asarray(AR.get(k,BASE[k]),float)
    f=PchipInterpolator([0,82,96,110,121,124,130,156],[0,0,3.6,3.9,.4,-.9,0,0])(t); a['up']+=f; a['air']=np.interp(t,[82,85,118,121],[0,1,1,0]); g=a['air']; a['fr'][:,1]+=g*1.2*np.sin(t*.3); a['fl'][:,1]+=g*1.4*np.sin(t*.3+1.6); return a
def aura_walk(n=39):
    """a slow, long, level stride; the leek draws a line behind him"""
    sp=3.45; c=hold({**AR,'yaw':-8,'hy':6,'twist':-6,'lean':6},n); t=T(n); q=t/BEAT; w=2*np.pi*q; z,y=gait(q,sp,BEAT,.52,1.2); c['fr']=np.stack([2.2+0*t,z,y],1); z,y=gait(q+.5,sp,BEAT,.52,1.2); c['fl']=np.stack([-1.8+0*t,z,y],1)
    c['up']+=1.0+.35*np.cos(2*w); c['twist']+=5*np.sin(w+1.4); c['side']+=1.4*np.sin(w-.3); c['hp']+=1*np.cos(2*w); c['la'][:,0]=20+0*t; c['la'][:,1]=16+13*np.sin(w+1.7); c['ra'][:,1]+=5*np.sin(w-1.5); c['el']+=2.5*np.sin(w-2.2); c['phi']+=4*np.sin(w-1.); c['wz']=-sp*t; return c
def aura_run(n=39,sp=4.49):
    """low, arms trailing, almost no bounce"""
    c=hold({**AR,'yaw':0,'twist':0,'lean':33,'hy':0,'hp':2,'side':0,'ra':(150,46),'la':(150,50),'phi':166,'el':10,'roll':96},n); t=T(n); q=t/BEAT; w=2*np.pi*q; z,y=gait(q,sp,BEAT,.34,3.6,1.); c['fr']=np.stack([1.9+0*t,z,y],1); z,y=gait(q+.5,sp,BEAT,.34,3.6,1.); c['fl']=np.stack([-1.9+0*t,z,y],1)
    c['up']+=1.4+.9*np.cos(2*w-2.3); c['twist']+=6*np.sin(w+1.4); c['side']+=2*np.sin(w-.4); c['lean']+=1.2*np.cos(2*w); c['ra'][:,1]+=5*np.sin(2*w-1); c['la'][:,1]+=5*np.sin(2*w-1.8); c['el']+=4*np.sin(2*w-2.); c['phi']+=3*np.sin(w-1); c['wz']=-sp*t; return c
def qleek(**k): return quaver('head:0',face=((0,10),),beat=1.,**k)
def qaura(r=13,h=30,T_=78,ph=.62): return quaver('orb:%s,%s,%s,%s'%(r,h,T_,ph),face=((0,0),),seed=3)
CL=dict(leek_ready=(leek_ready,'leek',lambda:qleek(sing=[(0,39)]),1),leek_idle=(leek_idle,'leek',qleek_idle,1),leek_walk=(leek_walk,'leek',lambda:qleek(),1),leek_run=(leek_run,'leek',lambda:quaver('head:0',face=((0,0),),beat=.3,K=dict(blink=[(0,.55),(39,.55)],bp=[(0,-14),(39,-14)])),1),
        aura_ready=(aura_ready,'aura',lambda:qaura(),1),aura_idle=(aura_idle,'aura',lambda:qaura(),1),aura_walk=(aura_walk,'aura',lambda:qaura(T_=39),1),aura_run=(aura_run,'aura',lambda:quaver('pt:-13,31,5',face=((0,0),),seed=3),1))
# ---------------------------------------------------------------- first person
def fp_leek_idle(n=156):
    c=fpkeys(n,{0:FPL,39:FPL,43:dict(g=(14,-16,-20),phi=-20,el=52,roll=8),47:dict(g=(13,-6,-24),phi=-14,el=120,roll=10),54:dict(g=(11,14,-28),phi=-10,el=380,roll=10),61:dict(g=(13,-5,-25),phi=-14,el=720+80,roll=10),65:dict(g=(13,-16,-22),phi=-22,el=720+58,roll=8),72:dict(g=(13.2,-13,-22),phi=-26,el=788,roll=8),92:dict(g=(11.5,-11.5,-22),phi=-24,el=796,roll=-30),104:{**FPL,'el':786},156:{**FPL,'el':786}},FPL); c['el']=np.where(T(n)>110,c['el']-720,c['el']); return beatfp(c)
def beatfp(c,k=1.,b=BEAT):
    t=np.arange(len(c['phi']))/SR; q=2*np.pi*t/b; c['g'][:,1]+=.55*k*np.sin(q-.5); c['g'][:,0]+=.35*k*np.sin(q/2); c['el']+=1.8*k*np.sin(q-1.2); c['phi']+=1.2*k*np.sin(q/2-.6); return c
def fp_walk(P,n=78,k=1.): c=fpkeys(n,{0:P},P); t=T(n); w=2*np.pi*t/BEAT; c['g'][:,0]+=1.3*k*np.sin(w); c['g'][:,1]+=-1.1*k*np.abs(np.sin(w))+.4; c['el']+=2.6*k*np.sin(2*w-1.4); c['phi']+=2.5*k*np.sin(w-.7); return c
def fp_run(P,n=78,k=1.): Q=dict(P); Q['g']=(P['g'][0]+1,P['g'][1]-1.5,P['g'][2]+1.5); c=fpkeys(n,{0:Q},Q); t=T(n); w=2*np.pi*t/BEAT; c['el']+=-10+4*k*np.sin(2*w-1.6); c['g'][:,0]+=2.2*k*np.sin(w); c['g'][:,1]+=-1.9*k*np.abs(np.sin(w))+.6; c['phi']+=5*k*np.sin(w-.7); return c
def fp_aura_idle(n=156):
    c=fpkeys(n,{0:FPA,30:FPA,46:dict(g=(12,-10,-22),phi=-20,el=58,roll=0),66:dict(g=(12,-9.5,-22.5),phi=-16,el=64,roll=-6),74:dict(g=(12.2,-9.5,-22),phi=-16,el=62,roll=170),96:{**FPA,'g':(17,-10.5,-20),'roll':184},118:{**FPA,'g':(17,-10.2,-20),'roll':200},126:{**FPA,'g':(17,-13.2,-20),'roll':260},142:{**FPA,'roll':390},156:{**FPA,'roll':390}},FPA); t=T(n); q=2*np.pi*t/78; c['g'][:,1]+=.5*np.sin(q); c['el']+=2*np.sin(q-.9); c['phi']+=1.5*np.sin(q/2); return c
if True:
    from film import *
    pass
def R1(): return leek_ready()
def A1(): return aura_ready()
FPC=dict(leek_ready=(lambda:beatfp(fpkeys(39,{0:FPL},FPL)),'leek',1),leek_idle=(fp_leek_idle,'leek',1),leek_walk=(lambda:fp_walk(FPL,39),'leek',1),leek_run=(lambda:fp_run(FPL,39),'leek',1),aura_idle=(fp_aura_idle,'aura',1),aura_walk=(lambda:fp_walk(FPA,39,.7),'aura',1),aura_run=(lambda:fp_run(FPA,39,.8),'aura',1))
def _tl():
    def comp(a,w,r,e): return chain([rep(a(),156),rep(w(),66),rep(r(),66),rep(e(),24)],7)
    L=comp(leek_idle,leek_walk,leek_run,leek_ready); A=comp(aura_idle,aura_walk,aura_run,aura_ready); L['wz']+=150; A['wz']+=150
    q=quaver('head:0',moves=[(44,'pt:-7,43,-3',8,5),(60,'head:0',7,4)],face=[(0,10),(20,10),(26,70),(34,10),(44,0),(53,200),(60,360),(70,340),(84,390),(98,370),(200,370),(219,360),(270,360),(300,380)],sing=[(4,22),(120,150)],beat=1.,K=dict(fz=[(0,0),(43,0),(46,30),(60,-30),(70,0)],wing=[(0,0),(39,0),(41,60),(44,0),(65,0),(67,50),(73,0)],br=[(64,0),(67,22),(71,-18),(75,12),(79,0)],blink=[(0,0),(218,0),(221,.6),(270,.6),(273,0)]))
    return dict(leek=solve(L,Q=q),aura=solve(A,form='aura',Q=quaver('orb:13,31,78,.62',moves=[(196,'pt:-13,33,6',12,3),(272,'orb:13,31,78,.62',12,3)],face=((0,0),(60,20),(100,-20),(156,0)),seed=3)),
      fpleek=fpsolve({k:np.concatenate([fp_leek_idle()[k],fp_walk({**FPL,'el':66})[k],fp_run({**FPL,'el':66})[k]]) for k in FPL},'leek',quaver('leek:12',moves=[(42,'pt:8,-1,-31',7,3),(58,'leek:12',9,5)],face=((0,-20),(8,-20),(14,150),(34,150),(40,0),(60,-20),(150,-20),(156,160),(176,160),(184,-20)),sing=[(10,30),(80,120)],beat=1.)),
      fpaura=fpsolve({k:np.concatenate([fp_aura_idle()[k],fp_walk(FPA,k=.7)[k],fp_run(FPA,k=.8)[k]]) for k in FPA},'aura',quaver('pt:-17,-7,-30',moves=[(56,'pt:-13,-1,-34',20,3),(110,'pt:-18,-7,-30',20,3)],face=((0,20),(50,20),(60,150),(90,150),(100,20)),seed=5)))
F={}
def fr():
    if not F: F.update(_tl())
    return F
SEGS=[dict(v='hero',f='leek',t0=0,t1=290,label='Leek Mode: the performer',sub='idle, walk, run'),dict(v='hero',f='aura',t0=0,t1=290,label='Aura Mode: the Electric Angel',sub='idle, walk, run'),dict(v='slow',f='leek',t0=38,t1=80,speed=.45,label='Slower: the leek toss',sub='Quaver was not warned'),dict(v='others',f='both',t0=160,t1=262,label='What others see'),
 dict(v='fp',f='leek',t0=34,t1=112,label='What ducky sees: Leek Mode'),dict(v='fp',f='leek',t0=208,t1=258,label='What ducky sees: Leek Mode',sub='running'),dict(v='fp',f='aura',t0=30,t1=132,label='What ducky sees: Aura Mode'),dict(v='fp',f='aura',t0=236,t1=276,label='What ducky sees: Aura Mode',sub='running')]
HC=[(0,(18,92,24,20,0,42)),(40,(34,78,16,24,0,46)),(56,(38,72,10,32,0,54)),(74,(28,58,24,27,0,46)),(98,(16,52,26,26,0,42)),(150,(-24,86,22,20,0,44)),(178,(-62,96,18,19,10,46)),(212,(-78,102,14,19,14,48)),(232,(-88,112,11,18,18,52)),(278,(-52,98,18,19,10,48)),(304,(-24,92,22,20,0,44))]
def fxaura(s,Fr,t,fp=False):
    W=at(Fr,t)[0]; b=W['base']; aura(s,b,t); rising(s,b[1],t,rate=.6); crackle(s,W['leek'],t,2); R,p=W['leek']; s.light(p+R@np.array([0,14*LS,0]),(40,120,112),70); s.light(b[1]+[0,8,0],(16,60,56),60)
def draw(seg,t):
    G=fr(); s=Scene(); s.time=t; f=seg['f']; v=seg['v']
    if v=='fp':
        Fr=G['fp'+f]; z=150-(0 if t<156 else 3.45*(min(t,234)-156))-(0 if t<234 else 4.49*(t-234)); bob=(0 if t<156 else .9*abs(math.sin(math.pi*2*(t-156)/BEAT))); s.c=np.round(np.array([0,z])); s.sky=SKY['day'] if f=='leek' else SKY['dusk']; world(s); flock(s,t)
        if f=='aura': aura(s,(np.eye(3),np.array([0,0,z])),t); rising(s,(0,0,z),t,rate=.5,r=11,h=16); s.light((0,8,z),(24,80,76),60)
        fpput(s,Fr,t,crack=1 if f=='aura' else 0); return cross(s.draw((0,25.9+bob,z),0,2.,70))
    if v=='others':
        s.sky=mix_sky(.12)
        for q,dx,yw in(('leek',-26,-0),('aura',26,0)):
            Fr=G[q]; W=at(Fr,t)[0]; p=W['base'][1].copy(); Fr2=dict(Fr); Fr2['W']={k:(R,P+np.array([dx,0,0])) for k,(R,P) in Fr['W'].items()}; Q=dict(Fr['Q']); Q['P']=Q['P']+np.array([dx,0,0]); Fr2['Q']=Q
            put(s,Fr2,t)
            if q=='aura': fxaura(s,Fr2,t)
        s.c=np.round(np.array([0,p[2]])); s.map[:]=0; s.sh[:]=255; s.g=[]; s.lights=[]
        for q,dx in(('leek',-26),('aura',26)):
            Fr=G[q]; Fr2=dict(Fr); Fr2['W']={k:(R,P+np.array([dx,0,0])) for k,(R,P) in Fr['W'].items()}; Q=dict(Fr['Q']); Q['P']=Q['P']+np.array([dx,0,0]); Fr2['Q']=Q; put(s,Fr2,t)
            if q=='aura': fxaura(s,Fr2,t)
        world(s); flock(s,t); cam=(np.interp(t,[160,262],[70,-46]),26,p[2]-np.interp(t,[160,262],[128,92])); y,pp=aim(cam,(0,16,p[2])); return s.draw(cam,y,pp,44)
    Fr=G[f]; b=at(Fr,t)[0]['base'][1]; s.c=np.round(b[[0,2]]); s.sky=SKY['day'] if f=='leek' else SKY['dusk']; world(s); flock(s,t); put(s,Fr,t)
    if f=='aura': fxaura(s,Fr,t)
    k=cam_keys(HC,t).copy()
    if f=='aura': k[0]=-k[0]*.9; k=k+np.array([0,0,0,-1.,0,0])
    if v=='slow': k=np.array([np.interp(t,[38,80],[30,8]),np.interp(t,[38,54,80],[86,96,52]),12,np.interp(t,[38,54,66,80],[24,36,32,30]),0,46])
    if 38<=t<=66 and f=='leek': trail(s,Fr,t,2.2,22,33,seed=2) if 44<t<64 else None
    return s.draw(*orbit(b,k))
def events(seg):
    E=[]; f=seg['f']; Pn=(.84,1.,1.12,1.33,1.5,1.12,1.68,1.33)
    for i in range(33):
        t=i*BEAT; 
        if f!='aura': E+=[(t,'kick' if i%2==0 else 'hat',1,.35),(t+BEAT/2,'hat',1,.5)]
        else: E+=[(t,'hum',1. if (i//4)%2 else .75,.8)] if i%2==0 else []
        if t<156 and i%2==1: E.append((t,'pling' if f!='aura' else 'bell',Pn[(i//2)%8]*(1 if f!='aura' else .5),.35))
        if t>=156: E+=[(t,'step',1,.8),(t+BEAT/2,'step',1.2,.8)]
    if f in('leek',) and seg['v']!='fp' or f=='leek': E+=[(42,'whoosh',1,1),(48,'whoosh',1.2,1),(55,'whoosh',1.4,1),(65,'thud',1.6,.5),(44,'quack',1.3,1),(47,'quack',1.5,1),(66,'quack',.8,1)]
    return E
if __name__=='__main__': import s1; main(s1)
