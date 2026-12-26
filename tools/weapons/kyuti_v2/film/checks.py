import sys,io,contextlib,json
from k8 import *
import k1,k2,k4,k5,k6,k7,k8
ALL={}; FP={}
for m in (k1,k2,k4,k5,k6,k7,k8):
    for k,v in m.CL.items(): ALL[k]=v
    for k,v in m.FPC.items(): FP[k]=v
if __name__=='__main__':
    m=G('staff'); b=G('body'); B={}
    print('clip      ticks  floor(body,staff)  frozen body bones   frozen staff bones  start-gap end-gap')
    def frm(F,t): W,L=at(F,t); return W
    R0=solve(ready(),True); A={}
    for k,(f,lp) in ALL.items():
        c=f(); F=solve(c,bool(lp)); n=(len(c['yaw'])-1)/SR; low=[9e9,9e9]; tr={}
        for t in np.arange(0,n+.01,1.):
            W,L=at(F,t); 
            for nm in W: tr.setdefault(nm,[]).append(np.r_[np.asarray(W[nm][0]).ravel()*10,np.asarray(W[nm][1])])
            for nm in L: tr.setdefault('L:'+nm,[]).append(np.r_[np.asarray(L[nm][0]).ravel()*10,np.asarray(L[nm][1])])
            g=m.geo(m.world(L,W['staff']),Tex()); low[1]=min(low[1],g[0][...,1].min()); s_=Scene(); put(s_,F,t); q=np.concatenate([x[0][...,1].ravel() for x in s_.g]); low[0]=min(low[0],q.min())
        fr=[nm for nm,v in tr.items() if np.ptp(np.array(v),0).max()<.05]
        A[k]=(F,n); print('%-10s %4d  %6.2f %6.2f   %s'%(k,n,low[0],low[1],fr))
    def pose(k,end):
        F,n=A[k]; W,L=at(F,n if end else 0); return W
    J=[('ready','gust_a'),('gust_a','ready'),('gust_b','ready'),('gust_c','ready'),('ready','breeze_in'),('breeze_in','breeze'),('breeze','breeze_out'),('breeze_out','ready'),('ready','clear'),('clear','ready'),('ready','whirl'),('whirl','ready'),('ready','plant'),('plant','ready'),('ready','eye_start'),('eye_start','eye'),('eye','eye_throw'),('eye_throw','ready'),('ready','kite_launch'),('kite_launch','kite'),('kite','kite_end'),('kite_end','ready'),('idle_blow','ready'),('idle_twirl','ready'),('herd','ready'),('peek','ready'),('cheer','ready'),('walk','walk'),('run','run'),('eye','eye'),('kite','kite'),('garden','garden'),('ready','ready'),('breeze','breeze')]
    print('joins: largest jump in position (units) / turn (degrees)')
    for a,b_ in J:
        if a not in A or b_ not in A: print('?',a,b_,list(A)[:3]); continue
        p,q=pose(a,1),pose(b_,0); dp=0;dr=0;wb=''
        for nm in p:
            o=np.array([0,0,0.]); d=np.linalg.norm((np.asarray(p[nm][1])-p['base'][1]*[1,0,1])-(np.asarray(q[nm][1])-q['base'][1]*[1,0,1])); r=math.degrees(math.acos(max(-1,min(1,(np.trace(np.asarray(p[nm][0]).T@np.asarray(q[nm][0]))-1)/2)))); 
            if r>dr: dr=r; wb=nm
            dp=max(dp,d)
        print('  %-11s-> %-11s %5.2f u %6.1f deg %s'%(a,b_,dp,dr,wb if dr>1 else ''))
    print('first person: share of the middle fifth of the screen covered by the staff')
    for k,(f,lp) in FP.items():
        F=fpsolve(f(),bool(lp)); n=(F['n']-1)/SR; mx=0;tm=0
        for t in np.arange(0,n+.01,2.):
            s=Scene(); fpdraw(s,F,t); s.sky=((0,0,255),(0,0,255),(1,1,1),0); im=np.zeros((90,160),np.uint8); f_=45/math.tan(35*D)
            for g in s.fp:
                q=g[0]; z=-q[...,2]; ok=(z>1).all(1); q=q[ok]; z=z[ok]; X=np.stack([80+q[...,0]/z*f_,45-q[...,1]/z*f_],-1).round().astype(np.int32)[:,[0,1,3,2]]
                for p in X: cv2.fillConvexPoly(im,np.ascontiguousarray(np.clip(p,-9999,9999)),1)
            c=im[36:54,64:96].mean(); 
            if c>mx: mx=c;tm=t
        print('  %-11s %3d%% at %d'%(k,mx*100,tm))
