"""The staff, today's next to the new one, with exactly the same clips. Left = today, right = new."""
from k4 import *
import k1
RI,GY=(lambda:shot_a()),0
def _seqs(): return seq([(ready(),0,1),(k1.idle_twirl(),20),(ready(),118,1),(shot_a(),130),(shot_b(),138),(shot_c(),146),(ready(),160,1),(gold_yes(),172),(ready(),204,1)],230,2.5),fseq([(fidle(),0,1),(fshot_a(),14),(fshot_b(),22),(fshot_c(),30),(fidle(),44,1),(fyes(),56),(fidle(),88,1)],110,2.5)
_F={}
def F_():
    for k in(1,2):
        if k not in _F: STAFF[0]=k; a,b=_seqs(); _F[k]=(solve(a),fpsolve(b))
    return _F
SEGS=[dict(v='turn',t0=0,t1=90,label=''),dict(v='head',t0=0,t1=80,label=''),dict(v='act',t0=18,t1=226,label=''),dict(v='fp',t0=4,t1=100,label='')]
def one_(seg,t,k):
    STAFF[0]=k; A=F_()[k]; v=seg['v']
    if v in('turn','head'):
        s=stage(t,((0,0,0),0,0,40),(0,0),sky=WARM,near=1); m=G('staff'); w=math.sin(t*.13); L={'lantern':(Rx(8*w)@Rz(10*math.sin(t*.13+.6)),np.zeros(3)),'tas0':(Rz(14*math.sin(t*.13+.9)),np.zeros(3)),'tas1':(Rz(12*math.sin(t*.13+.2)),np.zeros(3)),'bub':(np.eye(3)*(1+.12*math.sin(t*.3)),np.zeros(3)),'bubg':(np.eye(3)*1e-3,np.zeros(3)),'crescent':(np.eye(3),np.zeros(3))}
        W=m.world(L,(Ry(t*4 if v=='turn' else 28*math.sin(t*.08)),np.array([0,20.,0]))); g=m.geo(W,s.tex,skip=('bubg',)); s.add(g); s.shadow(g[0]); s.staffn=len(g[0])
        cam=(0,30,-88) if v=='turn' else (0,44,-40); y,p=aim(cam,(0,28.5 if v=='turn' else 40.5,0)); s.cam=(np.array(cam,float),y,p,40); s.eye=np.array(cam,float); return shoot(s,seg,t),len(g[0])
    if v=='fp': s=stage(t,eyecam(EYE,0,4),(0,-100),sky=WARM,near=4); world(s); fpdraw(s,A[1],t); return shoot(s,seg,t),0
    s=stage(t,orbit((0,0,0),cam_keys([(18,(-30,92,20,20,0,46)),(118,(-24,92,20,20,0,46)),(134,(56,104,20,20,14,46)),(160,(50,104,20,20,14,46)),(176,(-24,88,18,22,0,46)),(226,(-20,88,18,22,0,46))],t)),(0,0),sky=WARM,near=20); world(s); put(s,A[0],t)
    for j,(a,b) in enumerate(((130,(0,0,-1.)),(138,(0,0,-1.)),(146,(0,0,-1.)))):
        if a<=t<a+20: shotfx(s,lantern(A[0],a+1.4),server_line(EYE,b),np.array(b),t-a,4,a)
    return shoot(s,seg,t),0
def draw(seg,t):
    ims=[]
    for k in(1,2):
        im,n=one_(seg,t,k); x0=560 if seg['v']=='fp' else 320; im=im[:,x0:x0+640].copy(); im=caption(im,('TODAY','NEW')[k-1],('the staff as it is now','same size and style, slimmer handle')[k-1]); ims.append(np.asarray(im))
    o=np.hstack(ims); o[:,638:642]=(255,246,230); return o
if __name__=='__main__': main(sys.modules['__main__'])
