"""3 Breeze: hold. 60 degrees wide, 6 blocks long; friends +1 every second, enemies slowed."""
from k2 import *
def over(upper,legs):
    """her upper body from one clip, her walking from another"""
    n=min(len(upper['yaw']),len(legs['yaw'])); o={k:v[:n].copy() for k,v in upper.items()}
    for k in('fr','fl','wx','wy','wz','wyaw'): o[k]=legs[k][:n].copy()
    o['up']=legs['up'][:n]*.9; o['hz']=o['hz']*.2; o['yaw']=o['yaw']*0+legs['yaw'][:n]; o['side']=o['side']+(legs['side'][:n]-legs['side'].mean())*.6; o['pl']=o['pl']*0; return o
HOLD=120
def _tl3():
    st=chain([rep(ready(),14),breeze_in()],2); a=chain([chain([st,rep(breeze(),HOLD)],2),breeze_out()],2); a=chain([a,rep(ready(),26)],4)
    w=chain([rep(ready(),10),breeze_in(),rep(breeze(),90),breeze_out(),rep(ready(),16)],2); n=(len(w['yaw'])-1)//SR; sp=1.4; lg=rep(walk(20,sp,14*20/20*1.) if 0 else walk(28,sp,14.),n); b=over(w,lg)
    return dict(a=solve(a),b=solve(b))
TB0=16.; TB1=TB0+4+HOLD                                                     # breeze blows between these film ticks
def _f3():
    fc=lambda c,n:{q:v[np.arange(n*SR+1)%(len(v)-1)] for q,v in c.items()}; return fpsolve(fjoin([fc(fidle(),14),fbreeze_in(),fc(fbreeze(),HOLD),fbreeze_out(),fc(fidle(),28)],2))
_F3={}
def F3():
    if not _F3: _F3.update(_tl3()); _F3['fp']=_f3()
    return _F3
FR=(-20.,-66.); E1=(20.,-86.); E2=(40.,-66.)
def coneshape(u): return u
def breezefx(s,o,dirn,t,t0,t1,k=1.,n=7,fp=False,L=100.,seed=0):
    """o = the wheel, dirn = where the cone points. Long ribbons that fan out, turn slowly round the axis and carry feathers and leaves"""
    if t<t0 or t>t1+14: return
    o=np.asarray(o,float); d=np.asarray(dirn,float); d/=np.linalg.norm(d); e=np.cross(d,[0,1.,0]); e/=np.linalg.norm(e); f=np.cross(e,d); reach=min(L,(t-t0)*13.); back=max(0,(t-t1)*13.); T_=24.; items=[]
    for i in range(n):
        ph=((t*1.0)/T_+i/n)%1; hd=ph*L*1.35; tl=max(back,hd-46-10*(i%3)); hd=min(hd,reach); 
        if hd-tl<5: continue
        z=np.linspace(hd,tl,11); a0=i*2*np.pi/n+(i%2)*.4; an=a0+z*.018+t*.03*(1 if i%2 else 1); r=z*math.tan(25*D)*(.62+.38*((i*5)%n)/n)+1.5; X=o+d*z[:,None]+(e*np.cos(an)[:,None]+f*np.sin(an)[:,None])*r[:,None]; X[:,1]=np.maximum(X[:,1],2.5); fade=C1((L*1.35-ph*L*1.35)/26)
        wind(s,X,e*np.sin(an)[:,None]*-1+f*np.cos(an)[:,None],(3.0+z*.055)*k,seed=i,keep=100*min(1,fade+.05))
        if fade>.3 and hd>14 and i%2==0: items.append(('curl',X[0],face(s,X[0])@Rz(-t*18),.55+hd*.007))
    for i in range(8):
        r_=rnd(seed,i,int((t+i*4)//30)); ph=((t+i*4)%30)/30; z=ph*L; 
        if z>reach or z<back or ph<.06: continue
        a=r_.uniform(0,6.28)+t*.08; q=o+d*z+(e*math.cos(a)+f*math.sin(a))*z*.40*r_.uniform(.3,1.); q[1]=max(q[1],1.5); items.append((('down','leaf','downm','petal')[i%4],q,Ry(t*16+i*40)@Rx(t*11+i*60),(.8 if i%4!=1 else .9)*min(1,3*(1-ph))))
    bits(s,items)
def slowed(s,p,t,k=1.):
    """slowness: two small slate-mint curls drag at the ankles"""
    p=np.asarray(p,float); bits(s,[('curl',p+[math.sin(t*.35+i*3.14)*6,3.2,-math.cos(t*.35+i*3.14)*6],face(s,p)@Rz(-t*14+i*90),.42*k) for i in(0,1)])
def folk(s,t,t0,t1,mv=0.,fpfriend=False):
    """the friend is refreshed, two enemies wade against the wind"""
    on=C1((t-t0-5)/5)*C1((t1+6-t)/6)
    for i,(p,sd) in enumerate(((E1,.3),(E2,2.1))):
        z0=p[1]-10+max(0,min(t,t0+5))*.55+.10*max(0,min(t,t1)-t0-5)+.6*max(0,t-t1-2)*C1((t-t1)/6); y=180+math.degrees(math.atan2(p[0],-z0))*1.; L=zwalk(t,sd,1-.45*on); L['waist']=Rx(-26*on-4)@Rz(4*math.sin(t*.4+sd)*on); L['rightArm']=Rx(86+34*on); L['leftArm']=Rx(80+42*on); L['head']=Rx(18*on)@Rz(6*math.sin(t*.3+sd)); person(s,'grump',(p[0],z0),y,t,L); 
        if on>.3: slowed(s,(p[0],0,z0),t+i*5,on)
    if not fpfriend:
        pul=[t0+1+20*i for i in range(int((t1-t0)//20)+1)]; gl=max([0]+[C1((t-q)/3)*C1((q+15-t)/6) for q in pul]); L=stand(t,.7); L['head']=Rx(-12*on)@Rz(5*math.sin(t*.12)*on); L['rightArm']=Rx(-8-6*on)@Rz(3+24*on); L['leftArm']=Rx(-8-6*on)@Rz(-3-24*on); person(s,'friend',FR,166,t,L,h=1.2*gl*abs(math.sin(t*.4)))
        for q in pul: heal(s,(FR[0],0,FR[1]),t-q-2,1,big=1.1,seed=int(q))
SEGS=[dict(v='hero',t0=0,t1=170,label='3  Breeze (hold)',sub='start, hold, let go'),dict(v='slow',t0=12,t1=34,speed=.35,label='Slow: she leans into it'),dict(v='slowout',t0=136,t1=158,speed=.4,label='Slow: letting go'),dict(v='others',t0=10,t1=130,label='What others see',sub='friends +1 a second, enemies slowed'),dict(v='walk',t0=0,t1=124,label='The same while she walks'),dict(v='fp',t0=6,t1=164,label='What she sees'),dict(v='friend',t0=10,t1=96,label='What the healed friend sees')]
def aimc(W,yaw=0.): o=pt(W,WHEEL-[0,0,1]); tg=W['base'][1]+[0,15,-100]; return o,tg-o
def draw(seg,t):
    A=F3(); v=seg['v']; F=A['b' if v=='walk' else 'a']
    if v=='walk':
        c=at(F,t)[0]['base'][1]*[1,0,1]; cam=orbit(c,cam_keys([(0,(-46,150,34,26,22,48)),(124,(-88,160,30,26,30,50))],t)); s=stage_(t,cam,(0,c[2]-40)); world(s); W=put(s,F,t); o,d=aimc(W); breezefx(s,o,d,t,12,104); COST[t]=cost(s); return shoot(s)
    fpv=v in('fp','friend'); ey=np.array([FR[0],26,FR[1]])
    K=dict(hero=[(0,(-40,150,34,26,24,48)),(60,(-72,158,34,24,34,50)),(130,(-112,170,44,22,40,50)),(170,(-128,150,40,24,24,48))],slow=[(12,(-58,100,20,32,10,46)),(34,(-46,104,20,32,14,48))],slowout=[(136,(-40,100,22,33,8,46)),(158,(-24,100,22,33,4,46))]).get(v)
    if K: cam=orbit((0,0,0),cam_keys(K,t))
    elif v=='others': c=np.array([128,34,-150.]); cam=(c,*aim(c,(2,24,-50)),54)
    else: cam=eyecam((0,26,0),0,3) if v=='fp' else eyecam(ey,196,1)
    s=stage_(t,cam,(0,-50),near=8 if fpv else 46); world(s)
    if v=='fp':
        R,p=fpdraw(s,A['fp'],t); o=fpworld(R,p,WHEEL*[1,1,1]+[0,0,0],(0,26,0)); breezefx(s,np.array([7.,20,-26]),np.array([-5.,-4,-70]),t,TB0+2,TB1,fp=True); folk(s,t,TB0,TB1); return look(s,*cam)
    W=put(s,F,t); o,d=aimc(W); breezefx(s,o,d,t,TB0+2,TB1); folk(s,t,TB0,TB1,fpfriend=v=='friend')
    if v=='friend':
        for i in range(5): friendheal(s,ey,196,t-(TB0+3+20*i),seed=i)
        return look(s,*cam)
    COST[t]=cost(s); return shoot(s)
if __name__=='__main__': main(sys.modules['__main__'])
