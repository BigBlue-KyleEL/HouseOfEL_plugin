"""Skill 6: Return to 39 s Ago. The server moves him the instant the killing hit lands, so the show is in two places:
where he died an echo of him is played backwards for 39 ticks; where he was, he un-falls. 78 ticks in all, he can walk off at any time."""
from film import *; from s1 import AR,aura_ready,aura_run
KO=dict(pit=-88,up=-9.6,air=1,yaw=-10,lean=0,twist=0,side=0,hy=-10,hp=0,hr=0,ra=(80,60),la=(76,74),fr=(3.4,-1.0,0),fl=(-3.2,1.8,0),phi=70,el=2,roll=0,tx=15,ty=0,tz=6)
def ret(n=78):
    K={0:KO,5:KO,8:dict(pit=-74,up=-2,ra=(40,96),la=(40,100),tx=19,ty=6,tz=2,phi=16,el=40),11:dict(pit=-42,up=9,ra=(20,118),la=(18,122),fr=(3.4,-4,0),fl=(-3.2,-6,0),tx=16,ty=17,tz=-4,phi=-70,el=70,hp=10),
      14:dict(pit=-16,up=7,lean=-14,ra=(24,96),la=(22,104),tx=7,ty=10,tz=-3,phi=-150,el=50,fr=(3.2,2,0),fl=(-3.,-4,0)),17:dict(pit=0,up=1.,air=1,lean=-20,ra=(52,50),la=(36,72),tx=0,ty=0,tz=0,phi=-250,el=12,hp=24,hy=0,yaw=-14),19.5:dict(up=-1.8,air=0,lean=16,hp=-18,ra=(56,40),la=(20,40),phi=-252,el=-12,fr=(4.2,3.6,0),fl=(-2.8,-3.4,0),yaw=-26),
      22:dict(lean=20,up=-1.9,hp=-26),25:dict(lean=-13,up=.8,hp=26,la=(30,34),ra=(58,38),phi=-250,el=-14),27.5:dict(lean=-12,hp=22,up=.8),30:dict(lean=7,up=-.6,hp=-28,la=(-46,78),phi=-252),31.5:dict(la=(-46,66)),33:dict(la=(-46,80),hp=-30),34.5:dict(la=(-30,52)),36:dict(la=(-34,64),hp=-30),39:dict(lean=2,up=0,hp=0,la=(20,40),hy=-10),
      43:dict(hy=-54,hp=2,lean=0,twist=4,la=(26,30)),47:dict(hy=52,hp=4,twist=-10),50:dict(hy=10,hp=4),53:dict(lean=-9,hp=10,up=-.8,la=(50,70),hy=0),56:dict(lean=0,hp=34,la=(30,40),up=0),61:dict(hp=30,hr=5,la=(-6,150),lean=-3),64:dict(la=(-10,140),hp=26,hr=-4),67:dict(la=(-6,152),hp=24),71:dict(la=(22,60),hp=6,hr=0,hy=24),78:{**AR,'phi':AR['phi']-360,'pit':0,'tx':0,'ty':0,'tz':0}}
    c=keys(n,K); t=T(n); i=np.arange(len(t)); q=(t>=5)&(t<19); st=np.where(q,5+np.floor((t-5)/1.5)*1.5,t); j=np.round(st*SR).astype(int)                                            # the rewind stutters, like a tape
    for k in c: c[k]=np.where(q.reshape(-1,*[1]*(c[k].ndim-1)),c[k][j]*.72+c[k]*.28,c[k])
    return pin(c,None,aura_ready())
def q_ret(): 
    """he was left behind: comes in backwards along the stave, bumps into ducky's face, hugs his head"""
    return quaver('abs:-150,40,90',moves=[(30,'pt:-4,30,-13',21,8),(53,'pt:-12,34,-14',4,3),(58,'head:0',5,4),(73,'orb:13,31,78,.62',5,2)],face=((0,120),(30,120),(47,130),(51,180),(56,40),(58,0),(78,0)),K=dict(vis=[(0,0),(29.9,0),(30,1)],beak=[(0,0),(50,0),(51,1),(54,0),(56,1),(58,.3),(66,0)],size=[(0,1),(51,1),(52,.7),(54,1.2),(56,1)],blink=[(0,0),(59,0),(60,1),(67,1),(68,0)],bp=[(0,0),(58,0),(60,18),(67,18),(69,0)]))
CL=dict(return_39=(ret,'aura',q_ret,0))
def fp_ret(n=78): B=dict(g=(20,-34,-14),phi=60,el=0,roll=0); return fpkeys(n,{0:B,8:B,11:dict(g=(22,-10,-34),phi=-200,el=40),14:dict(g=(18,-6,-26),phi=-360,el=70),17:dict(g=(14.5,-16,-18),phi=-394,el=30,roll=30),20:dict(g=(14.5,-10.5,-21),phi=-394,el=54,roll=30),24:{**FPA,'phi':FPA['phi']-360},78:{**FPA,'phi':FPA['phi']-360}},B)
FPC=dict(return_39=(fp_ret,'aura',0))
# ---------------------------------------------------------------- the death, played by his echo
def fall(n=24):
    """what would have happened: the hit takes him off his feet"""
    c=keys(n,{0:dict(AR,lean=10),4:dict(lean=8,ra=(20,80),phi=30,el=30),7:dict(lean=-24,up=2,air=1,pit=-10,ra=(40,110),la=(40,112),hp=24,fr=(3,-5,0),fl=(-3,-6,0)),11:dict(pit=-44,up=11,lean=-14,ra=(30,120),la=(30,120)),17:{**KO,'pit':-84,'tx':8},19:{**KO,'up':-8.4,'pit':-92},21:KO,24:KO},AR); t=T(n); c['wz']=np.interp(t,[7,17,24],[0,34,38]); return c
G_={}
TH=34                                                         # tick of the killing hit in the first scene
def G():
    if not G_:
        a=aura_run(); a=rep(a,22); b=cat([a,rep(aura_ready(),12)]); b=fade_in(b); c=cat([b,fall()]); c['wz']-=0; G_['die']=solve(c,form='aura',Q=quaver('pt:-13,33,4',seed=3)); G_['ret']=solve(cat([ret(),rep(aura_ready(),24)]),form='aura',Q=q_ret()); G_['pre']=solve(aura_ready(),form='aura',loop=True,Q=quaver('orb:13,31,78,.62',seed=3)); G_['fp']=fpsolve(fp_ret(),'aura',quaver('abs:-90,10,-120',moves=[(30,'pt:-3,1,-17',21,4),(53,'pt:-17,-6,-30',9,2)],face=((0,150),(47,150),(51,190),(56,120),(64,20)),K=dict(vis=[(0,0),(29.9,0),(30,1)],size=[(0,1),(51,.8),(53,1.1),(55,1)],beak=[(0,0),(50,1),(56,0)])))
    return G_
def fade_in(b):
    m=6*SR; i=22*SR; u=S1(np.arange(2*m+1)/(2*m))
    for k in b:
        if k in('wx','wy','wz','wyaw'): continue
        v=b[k]; w=u.reshape(-1,*[1]*(v.ndim-1)); b[k][i-m:i+m+1]=v[i-m]*(1-w)+v[i+m]*w
    return b
def lamp(s,b,t):                                              # tape-rewind sign over his head
    pass
def boss(s,t):
    """a very large grump"""
    q=t-TH; z=np.interp(t,[0,20,TH-6,TH,TH+5],[-300,-240,-190,-134,-140]); h=np.interp(t,[TH-12,TH-8,TH-3,TH],[0,0,34,8]) if t<TH else 8*max(0,1-q/2); m=grump_(); sq=.2*math.exp(-abs(q)/1.6); R=Ry(180)@Rx(-np.interp(t,[TH-6,TH,TH+6],[0,20,0])); g=m.geo({'g':(R@np.diag([3.1*(1+sq),3.1*(1-sq),3.1*(1+sq)]),np.array([-3,h,z]))},s.tex,0.); s.add((*g,'mob')); s.shadow(g[0])
def scene_die(s,t):
    F=G()['die']; q=t-TH-4; world(s); boss(s,min(t,TH+4+max(0,q)*0)); b=at(F,min(t,TH))[0]['base'][1]
    if t<TH:
        put(s,F,t); aura(s,at(F,t)[0]['base'],t); s.sky=mix_sky(.16); s.light(b+[0,8,0],(16,60,56),60); return b
    k=t-TH; s.sky=mix_sky(float(np.interp(k,[0,1,4,36,41],[.05,.6,.72,.6,.2])))
    # one breath: everything stands still. then the echo runs his last seconds backwards, along the stave
    if k<4.: f=TH+7; ghost(s,F,f,'w' if k<1 else 'h',1.,leek=True); chunks(s,min(k,2.5),(0,20,b[2]-4),40,5,16,('w','p','h','q'),2,.1,.8,seed=2,floor=False); s.ring(0,b[2],12+min(k,2.5)*9,3,('w','p','q'),seed=2)
    elif k<39:
        u=k-4; back=TH+9-9*C1(u/7)-(max(0,u-7)**1.42)*.62; n=5
        for i in range(n):
            f=back-i*1.6
            if f>0.2: ghost(s,F,f,('w','h','t','d','p')[i],C1((38-k)/12)*(1-.17*i),leek=i<2)
        chunks(s,max(0,2.5+8-u),(0,20,b[2]-4),60,5,16,('w','p','h','t'),2,.1,.8,seed=2,floor=False) if u<10.5 else None
        ts=np.linspace(max(0,back-9),TH,40); P=np.array([[2.5*math.sin(a*.4),16+2*math.sin(a*.6),at(F,max(0,a))[0]['base'][1][2]] for a in ts]); stave(s,P,np.repeat([[0,1.,0]],40,0),11,100-100*C1((k-28)/10),(0,.6)); e=at(F,max(0,back))[0]['base'][1]; icon(s,ICON['rew'],e+[0,46,0],-60,1.7,keep=C1((39-k)/4)); clock(s,np.array([0,0,b[2]]),max(0,39-k),-k*47,42*S1(k/6),C1((40-k)/5)); s.light(e+[0,16,0],(50,170,160),100)
        notes_(s,[(('8t','8w','2t','8p')[i%4],[math.sin(i*2.1)*9,8+(i*7)%22,b[2]+ (i*37%150)+u*3.4],-90+i*20-u*9,.6*C1((38-k)/8)) for i in range(16)])
    if k>=2: number(s,'39',np.array([0,74,b[2]-10]),-50,2.6,col='w',col2='h',keep=C1((k-2)/3)*C1((41-k)/5)) if k<41 else None
    return b
def scene_ret(s,F,t,fp=False):
    """where he was 39 seconds ago"""
    s.sky=mix_sky(float(np.interp(t,[0,.5,4,24,39,46,78],[.16,.75,.74,.6,.42,.24,.17]))); o=np.zeros(3); W=at(F,t)[0] if not fp else None
    if t<43: clock(s,o,max(0,39-math.floor(t)),-t*52+(t>=5)*0,46*S1((t+1)/4),C1((43-t)/5))
    if t<22:                                                  # the burst runs backwards: chunks come out of the ground and fly home
        a=max(0,(20-t)); chunks(s,a if t>4 else 16,(0,18,0),90,6.4,21,('w','h','t','t','p','d'),2,.12,.9,seed=7); dirt(s,a if t>4 else 16,(0,1,0),26,4,20,2,seed=8,spread=8); r=C1(a/16); s.ring(0,0,8+r*96,4,keep=.35+.65*(1-r),seed=5)
    if 1<t<39:
        U=np.linspace(0,1,56); w=-t*.11; a=U*8.6+w; m=C1(t/4)*C1((39-t)/9); rr=70*U**1.3+13; P=np.stack([np.cos(a)*rr,30*(1-U)**1.2+3+4*np.sin(a*.7),np.sin(a)*rr],1); j=max(3,int(56*m)); (stave(s,P[:j],np.repeat([[0,1.,0]],j,0),8,100,(0,m)) if not fp else None)
        L=[]
        for i in range(39):                                   # 39 notes, one swallowed every tick, back into him
            u=(39-i)-t
            if 0<u<16: f=u/16; a=f*8.6*1.0+w+i; L.append((('8t','8w','2t','8p','4t')[i%5],(math.cos(a)*(8+f*66),18+8*math.sin(i)*f,math.sin(a)*(8+f*66)),math.degrees(a)*-1-t*8,.6*C1(u/2)*C1((16-u)/4)))
        notes_(s,L); s.light((0,18,0),(50,170,160),110)
    if 39<=t<48: s.ring(0,0,8+(t-39)*9,3,keep=1-C1((t-41)/6),seed=1); chunks(s,t-39,(0,20,0),30,3.4,9,('w','h','t'),1.5,.12,.8,seed=4)
    if not fp:
        if 2<t<23: icon(s,ICON['rew'],(0,47+.6*math.sin(t),0),np.interp(t,[0,23],[-30,-20]),1.5,keep=C1((t-2)/2)*C1((23-t)/3))
        if 19<=t<26: s.ring(0,0,6+(t-19)*4,2,('h','t','dust'),keep=1-C1((t-21)/5),seed=3)
        G0=W['leek']; crackle(s,G0,t,2); s.light(G0[1],(40,120,112),60)
        if 7<t<17: trail(s,F,t,2.4,20,36,seed=3)
    aura(s,(np.eye(3),o),-t if t<39 else t,1+1.4*C1((24-t)/20),8,C1((t-3)/10)); s.light((0,8,0),(16,60,56),60)
SEGS=[dict(v='die',t0=0,t1=TH+44,label='Return to 39 s Ago',sub='the hit that should have killed him'),dict(v='ret',t0=0,t1=92,label='39 seconds earlier',sub='he un-falls: everything runs backwards for 39 ticks'),dict(v='slow',t0=2,t1=28,speed=.36,label='Slower: the tape runs back'),dict(v='others',t0=0,t1=62,label='What others see'),dict(v='fp',t0=-22,t1=74,label='What ducky sees')]
def draw(seg,t):
    s=Scene(); s.time=t; v=seg['v']; g=G()
    if v=='die':
        b=scene_die(s,t); flock(s,t,beat=t<TH,scare=(TH,(0,b[2]),.7),mobs=((92,-150,'sheep',250),(110,-20,'sheep',285))); s.shake=3.4*math.exp(-(t-TH)/2.) if TH<=t<TH+5 else 0; K=cam_keys([(0,(-46,104,18,20,6,46)),(TH-6,(-70,122,16,24,14,50)),(TH,(-74,124,16,26,12,50)),(TH+4,(-74,120,16,26,8,50)),(TH+16,(-96,150,20,28,-20,54)),(TH+44,(-112,176,28,26,-60,56))],t); z=at(g['die'],min(t,TH))[0]['base'][1][2]; return s.draw(*orbit((0,0,z),K))
    if v=='fp':
        if t<0:
            tt=TH+t; F=g['die']; b=at(F,tt)[0]['base'][1]; world(s); boss(s,tt); s.sky=mix_sky(.16); fpput(s,G()['fp'],77); return cross(s.draw((0,25.9,b[2]),0,-4,70))
        F=g['fp']; world(s); flock(s,t,beat=False,scare=(39,(0,0),.4)); scene_ret(s,F,t,True); eye=np.array([0,25.9,0]); s.g=[tuple(x[k] if i<4 else x for i,x in enumerate(q)) for q in s.g for k in [np.linalg.norm(q[0].mean(1)-eye,axis=1)>(24 if len(q)<6 else 0)]]
        fpput(s,F,t,leek=t>8)
        if 1<t<24:                                            # like an old tape: the sign in the corner, lines sliding back at the edges
            for i in range(14): r=rnd(int(t/2+i*.3),i,6); a=r.uniform(0,6.28); u=1-((t/2+i*.3)%1); p=eye+[math.cos(a)*70,math.sin(a)*38,-150+u*160]; seg_(s,p,30,.8,('h','t','w','p')[i%4])
            icon(s,ICON['rew'],eye+[-52,31,-80],180,1.3,keep=C1((t-1)/2)*C1((24-t)/3))
        if t<40: number(s,'%02d'%max(0,39-int(t)),eye+[50,31,-80],180,1.6,col='w',col2='h',keep=C1((40-t)/2))
        s.shake=2*math.exp(-t/2.); return cross(s.draw(eye,0,float(np.interp(t,[0,5,12,20,26],[-14,-14,-6,3,2])),70))
    F=g['ret']; world(s); flock(s,t,beat=t>44,scare=(39,(0,0),.4)); put(s,F,t); scene_ret(s,F,t); s.shake=1.2*math.exp(-t/2.)+(.8*math.exp(-(t-19)/1.4) if t>=19 else 0)
    if v=='others': cam=(np.interp(t,[0,62],[104,70]),30,-np.interp(t,[0,62],[92,104])); y,p=aim(cam,(0,18,0)); return s.draw(cam,y,p,52)
    K=cam_keys([(0,(-28,88,30,12,0,46)),(5,(-28,86,28,13,0,46)),(14,(-40,104,14,24,0,50)),(22,(-30,92,14,22,0,46)),(34,(-14,70,20,24,0,42)),(50,(-24,80,20,25,0,44)),(64,(-10,78,20,27,0,42)),(92,(-20,88,22,21,0,42))],t).copy()
    if v=='slow': K[0]-=30; K[1]*=.98
    return s.draw(*orbit((0,0,0),K))
def seg_(s,p,L,w,c): seg(s,[p],[p-np.array([0,0,L])],w,c)
def events(sg):
    v=sg['v']; R=[(4+i*1.5,'tick',1.6-.05*i,1.) for i in range(10)]+[(i,'tick',1.,.5) for i in range(20,39)]+[(5,'whoosh',2.,.9),(11,'whoosh',1.5,.8),(19.5,'thud',1.7,.6),(25,'whoosh',2.4,.5),(39,'ring',.75,.8),(39,'bell',1.,.7),(39,'bell',1.5,.6),(51,'thud',2.4,.4),(51,'quack',1.5,1.),(56,'quack',1.8,.9),(59,'quack',1.2,.7)]+[(i,'bell',2**((12-i//3)/12),.3) for i in range(1,37,3)]
    if v=='die': return [(TH,'boom',1.,1.),(TH,'crack',1.,.7),(TH-12,'whoosh',.5,1.)]+[(i*4.9,'step',1.,.7) for i in range(6)]+[(TH+4+i*1.6,'tick',1.7-.03*i,.9) for i in range(20)]+[(TH+4,'whoosh',2.,.9)]+[(TH+6+i*3,'bell',2**((12-i)/12),.4) for i in range(10)]
    if v=='fp': return R+[(0,'boom',1.,.9),(-12,'whoosh',.5,1.)]
    return R
if __name__=='__main__': import s6; main(s6)
