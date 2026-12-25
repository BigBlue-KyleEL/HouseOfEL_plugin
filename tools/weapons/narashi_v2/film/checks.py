import sys,io,json
from k8 import *
import k1,k2,k3,k4,k5,k6,k7,k8
ALL={}; FP={}
for m in (k1,k2,k3,k4,k5,k6,k7,k8):
    for k,v in m.CL.items(): ALL[k]=v
    for k,v in m.FPC.items(): FP[k]=v
STRIKE='shot_a shot_b shot_c shot_d gun big_send big_brace gold_yes rain_end shield_ok look_up ride_call ride_hop carry_reel carry_wave trap_laugh boo blow_tip rain_call'.split()
J=[('ready','idle_blow'),('idle_blow','ready'),('idle_twirl','ready'),('idle_shake','ready'),('shot_a','ready'),('shot_b','ready'),('shot_c','ready'),('shot_d','ready'),('gun','gun_end'),('gun_end','ready'),('gun','big_grow'),('big_grow','big_hold'),('big_hold','big_send'),('big_send','ready'),('big_brace','ready'),('gold_yes','ready'),('ready','rain_call'),('rain_call','rain'),('rain_end','ready'),('shield_ok','ready'),('look_up','gun'),('ready','ride_call'),('ride_call','ride_up'),('ride_up','ride_idle'),('ride_idle','ride_fly'),('ride_fly','ride_fast'),('ride_fly','ride_left'),('ride_fly','ride_right'),('ride_fly','ride_dive'),('ride_fly','ride_climb'),('ride_idle','ride_hop'),('ride_hop','ride_float'),('ride_float','ride_land'),('ride_land','ready'),('shot_a','carry_reel'),('carry_reel','carry_idle'),('carry_idle','carry_wave'),('carry_wave','ready'),('gun_end','trap_laugh'),('trap_laugh','ready'),('ready','boo'),('boo','ready'),('gun','blow_tip'),('blow_tip','ready'),('ready','sun_salute'),('sun_salute','ready')]
if __name__=='__main__':
    m=G('staff'); A={}
    print('clip         ticks   lowest body/staff   miss   standing still by accident')
    for k,(f,lp) in ALL.items():
        c=f(); F=solve(c,bool(lp)); n=(len(c['yaw'])-1)/SR; low=[9e9,9e9]; tr={}
        for t in np.arange(0,n+.01,1.):
            W,L=at(F,t)
            for nm in W: tr.setdefault(nm,[]).append(np.r_[np.asarray(W[nm][0]).ravel()*10,np.asarray(W[nm][1])])
            for nm in L: tr.setdefault('L:'+nm,[]).append(np.r_[np.asarray(L[nm][0]).ravel()*10,np.asarray(L[nm][1])])
            g=m.geo(m.world(L,W['staff']),Tex()); low[1]=min(low[1],g[0][...,1].min()); b=G('body'); q=b.geo({x:W[x] for x in b.bn},Tex()); low[0]=min(low[0],q[0][...,1].min())
        fr=[nm for nm,v in tr.items() if np.ptp(np.array(v),0).max()<.05 and nm not in('base','L:bub','L:bubg','L:crescent')]; A[k]=(F,n); print('%-12s %4d  %6.2f %6.2f  %5.2f  %s'%(k,n,low[0],low[1],F['miss'].max(),fr))
    print('joins: largest jump (units) / turn (degrees)')
    for a,b_ in J:
        p=at(A[a][0],0 if ALL[a][1] else A[a][1])[0]; q=at(A[b_][0],0)[0]; dp=dr=0; wb=''
        for nm in p:
            if nm=='base': continue
            d=np.linalg.norm(p[nm][1]-q[nm][1]); r=math.degrees(math.acos(max(-1,min(1,(np.trace(np.asarray(p[nm][0]).T@np.asarray(q[nm][0]))-1)/2))))
            if r>dr: dr=r; wb=nm
            dp=max(dp,d)
        print('  %-11s-> %-11s %5.2f u %6.1f deg %s %s'%(a,b_,dp,dr,wb if dr>1 else '','(strikes on tick 0)' if b_ in STRIKE and dr>5 else '(takes over early)' if ALL[a][1] and dr>5 else '' if dr<5 else '<<<'))
    print('first person: share of the middle fifth of the screen covered by the staff')
    for k,(f,lp) in FP.items():
        F=fpsolve(f(),bool(lp)); n=(F['n']-1)/SR; mx=0;tm=0; assert k in ALL
        if abs(n-A[k][1])>.01: print('LENGTH',k,n,A[k][1])
        for t in np.arange(0,n+.01,2.):
            s=Scene(); fpdraw(s,F,t); im=np.zeros((90,160),np.uint8); f_=45/math.tan(35*D)
            for g in s.fp:
                q=g[0]; z=-q[...,2]; ok=(z>1).all(1); q=q[ok]; z=z[ok]; X=np.stack([80+q[...,0]/z*f_,45-q[...,1]/z*f_],-1).round().astype(np.int32)[:,[0,1,3,2]]
                for p in X: cv2.fillConvexPoly(im,np.ascontiguousarray(np.clip(p,-9999,9999)),1)
            c=im[36:54,64:96].mean()
            if c>mx: mx=c;tm=t
        if mx>0: print('  %-11s %3d%% at %d'%(k,mx*100,tm))
    print('missing first person:',set(ALL)-set(FP))
