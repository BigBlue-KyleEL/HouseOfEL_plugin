"""The drawing part the film scripts ask of core._l (sky and ground, quads), for a PC without the old compiled one. Needs numba
(here: Python 3.12). Import it before anything else of the film: it also fills in what this Python lacks (pictures, cv2's fast paths)."""
import sys, os, types, ctypes, zlib, struct
HERE=os.path.dirname(os.path.abspath(__file__)); _p=list(sys.path); sys.path[:]=[q for q in _p if os.path.abspath(q or '.')!=HERE]
import numba as nb, numpy as np                                   # without this folder: numba must not find its little scipy
sys.path[:]=[HERE]+[q for q in _p if os.path.abspath(q or '.')!=HERE]
try: import PIL
except ImportError:
    P=types.ModuleType('PIL')
    class _Im:
        def __init__(s,a): s.a=np.ascontiguousarray(a)
        def save(s,path,fmt=None,**k):
            h,w=s.a.shape[:2]; raw=b''.join(b'\0'+s.a[y].tobytes() for y in range(h)); c=lambda t,d:struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d)); d=b'\x89PNG\r\n\x1a\n'+c(b'IHDR',struct.pack('>IIBBBBB',w,h,8,{3:2,4:6}[s.a.shape[2]],0,0,0))+c(b'IDAT',zlib.compress(raw,6))+c(b'IEND',b''); (path.write(d) if hasattr(path,'write') else open(path,'wb').write(d))
    P.Image=types.ModuleType('PIL.Image'); P.Image.fromarray=_Im; P.ImageDraw=types.ModuleType('PIL.ImageDraw'); P.ImageFont=types.ModuleType('PIL.ImageFont')
    for n in('Image','ImageDraw','ImageFont'): sys.modules['PIL.'+n]=getattr(P,n)
    sys.modules['PIL']=P
J=nb.njit(cache=True,fastmath=True,nogil=True)
@J
def _back(b,bd,f,cam,fw,rt,up,P,G,M,S,L):
    h,w=bd.shape; gn=G.shape[0]; mn=M.shape[0]; st=P[9]; tt=P[10]; cl=P[11]; cx=P[12]; cz=P[13]
    for y in range(h):
        for x in range(w):
            a=(x+.5-w/2)/f; c=(h/2-y-.5)/f; dx=fw[0]+rt[0]*a+up[0]*c; dy=fw[1]+rt[1]*a+up[1]*c; dz=fw[2]+rt[2]*a+up[2]*c; n=(dx*dx+dy*dy+dz*dz)**.5
            if dy<-1e-4:
                t=-cam[1]/dy; X=cam[0]+dx*t; Z=cam[2]+dz*t; far=t*n
                if t>0 and far<6000:
                    i=int(np.floor(X)); j=int(np.floor(Z)); g=G[j%gn,i%gn]; r0=float(g[0]);r1=float(g[1]);r2=float(g[2])
                    mi=int(np.floor(X-cx+mn/2)); mj=int(np.floor(Z-cz+mn/2)); glow=0.
                    l0=P[6];l1=P[7];l2=P[8]
                    if 0<=mi<mn and 0<=mj<mn:
                        sh=S[mj,mi]/255.; l0*=sh;l1*=sh;l2*=sh
                        if M[mj,mi,3]>0: k=M[mj,mi,3]/255.; r0=r0*(1-k)+M[mj,mi,0]*k; r1=r1*(1-k)+M[mj,mi,1]*k; r2=r2*(1-k)+M[mj,mi,2]*k; glow=.75*k
                    for q in range(L.shape[0]):
                        d=((L[q,0]-X)**2+L[q,1]**2+(L[q,2]-Z)**2)**.5
                        if d<L[q,6]: k=(1-(d/L[q,6])**2)**2*.8; l0+=k*L[q,3]; l1+=k*L[q,4]; l2+=k*L[q,5]
                    l0=max(l0,glow);l1=max(l1,glow);l2=max(l2,glow); k=1-np.exp(-max(0.,far-500)/1500); b[y,x,0]=int(min(255.,(r0*l0)*(1-k)+P[3]*k)); b[y,x,1]=int(min(255.,(r1*l1)*(1-k)+P[4]*k)); b[y,x,2]=int(min(255.,(r2*l2)*(1-k)+P[5]*k)); bd[y,x]=1/t; continue
            k=min(1.,max(0.,dy/n)*1.7)**.6; r0=P[3]*(1-k)+P[0]*k; r1=P[4]*(1-k)+P[1]*k; r2=P[5]*(1-k)+P[2]*k
            if dy>.03*n and cl>0:                                 # flat square clouds
                t=1900/dy; X=(cam[0]+dx*t+tt*2)/260; Z=(cam[2]+dz*t)/260; i=int(np.floor(X)); j=int(np.floor(Z)); v=((i*374761393+j*668265263)&0x7fffffff); v=(v^(v>>13))*1274126177&0x7fffffff
                if (v^(v>>16))%100<9 and t*n<16000: a=cl*(1-t*n/16000)*(1-st*.8); r0=r0*(1-a)+250*a; r1=r1*(1-a)+252*a; r2=r2*(1-a)+255*a
            b[y,x,0]=int(r0); b[y,x,1]=int(r1); b[y,x,2]=int(r2); bd[y,x]=0.
@J
def _quads(v,U,sh,T,tx,off,tw,th,f,px,dp):
    H,W=dp.shape; near=1.5; I=np.array([[0,1,2],[1,3,2]]); A=np.empty((4,5)); B=np.empty((4,5))
    for q in range(v.shape[0]):
        ti=T[q]; w=tw[ti]; h=th[ti]; o=off[ti]; s0=sh[q,0]; s1=sh[q,1]; s2=sh[q,2]; u0=U[q,:,0].min(); u1=U[q,:,0].max()-1e-3; w0=U[q,:,1].min(); w1=U[q,:,1].max()-1e-3
        for tr in range(2):
            n=0
            for e in range(3):
                a=I[tr,e]; c=I[tr,(e+1)%3]; za=v[q,a,2]; zc=v[q,c,2]
                if za>=near:
                    for m in range(3): B[n,m]=v[q,a,m]
                    B[n,3]=U[q,a,0]; B[n,4]=U[q,a,1]; n+=1
                if (za>=near)!=(zc>=near):
                    k=(near-za)/(zc-za)
                    for m in range(3): B[n,m]=v[q,a,m]+(v[q,c,m]-v[q,a,m])*k
                    B[n,3]=U[q,a,0]+(U[q,c,0]-U[q,a,0])*k; B[n,4]=U[q,a,1]+(U[q,c,1]-U[q,a,1])*k; n+=1
            if n<3: continue
            for m in range(n): iz=1/B[m,2]; A[m,0]=B[m,0]*iz*f+W/2; A[m,1]=H/2-B[m,1]*iz*f; A[m,2]=iz; A[m,3]=B[m,3]*iz; A[m,4]=B[m,4]*iz
            for g in range(1,n-1):
                x0,y0=A[0,0],A[0,1]; x1,y1=A[g,0],A[g,1]; x2,y2=A[g+1,0],A[g+1,1]; ar=(x1-x0)*(y2-y0)-(x2-x0)*(y1-y0)
                if abs(ar)<1e-9: continue
                ya=max(0,int(np.ceil(min(y0,y1,y2)-.5))); yb=min(H-1,int(np.floor(max(y0,y1,y2)-.5))); xa=max(0,int(np.ceil(min(x0,x1,x2)-.5))); xb=min(W-1,int(np.floor(max(x0,x1,x2)-.5)))
                for y in range(ya,yb+1):
                    Y=y+.5
                    for x in range(xa,xb+1):
                        X=x+.5; c=((x1-x0)*(Y-y0)-(X-x0)*(y1-y0))/ar; b=((X-x0)*(y2-y0)-(x2-x0)*(Y-y0))/ar; a=1-b-c
                        if a<-1e-7 or b<-1e-7 or c<-1e-7: continue
                        iz=a*A[0,2]+b*A[g,2]+c*A[g+1,2]
                        if iz<=dp[y,x]: continue
                        uu=(a*A[0,3]+b*A[g,3]+c*A[g+1,3])/iz; vv=(a*A[0,4]+b*A[g,4]+c*A[g+1,4])/iz; i=int(min(max(uu,u0),u1)); j=int(min(max(vv,w0),w1)); p=o+((j%h)*w+(i%w))*4
                        if tx[p+3]<128: continue
                        dp[y,x]=iz; px[y,x,0]=int(min(255.,tx[p]*s0)); px[y,x,1]=int(min(255.,tx[p+1]*s1)); px[y,x,2]=int(min(255.,tx[p+2]*s2))
@J
def _poly(m,p,c):
    H,W=m.shape; n=len(p); y0=max(0,p[:,1].min()); y1=min(H-1,p[:,1].max())
    for y in range(y0,y1+1):
        a=1<<30; b=-(1<<30)
        for i in range(n):
            xa,ya=p[i]; xb,yb=p[(i+1)%n]
            if ya==yb:
                if ya==y: a=min(a,xa,xb); b=max(b,xa,xb)
            elif min(ya,yb)<=y<=max(ya,yb): x=int(round(xa+(xb-xa)*(y-ya)/(yb-ya))); a=min(a,x); b=max(b,x)
        for x in range(max(0,a),min(W-1,b)+1): m[y,x]=c
@J
def _half(a):
    h,w=a.shape[0]//2,a.shape[1]//2; o=np.empty((h,w,3),np.uint8)
    for y in range(h):
        for x in range(w):
            for c in range(3): o[y,x,c]=(int(a[2*y,2*x,c])+a[2*y+1,2*x,c]+a[2*y,2*x+1,c]+a[2*y+1,2*x+1,c]+2)>>2
    return o
@J
def _erode(a,r):
    h,w=a.shape; t=np.empty_like(a); o=np.empty_like(a)
    for y in range(h):
        for x in range(w): t[y,x]=a[y,max(0,x-r):x+r+1].min()
    for y in range(h):
        for x in range(w): o[y,x]=t[max(0,y-r):y+r+1,x].min()
    return o
import cv2
_rs=cv2.resize
def resize(a,size,fx=0,fy=0,interpolation=cv2.INTER_LINEAR):
    if size and a.ndim==3 and a.shape[2]==3 and a.dtype==np.uint8 and a.shape[:2]==(size[1]*2,size[0]*2): return _half(a)
    if size and size==(a.shape[1]*2,a.shape[0]*2) and a.shape[0]>200: return np.repeat(np.repeat(a,2,0),2,1)
    return _rs(a,size,fx,fy,interpolation)
cv2.resize=resize; cv2.erode=lambda a,k:_erode(np.ascontiguousarray(a),k.shape[0]//2); cv2.fillConvexPoly=lambda m,p,c:_poly(m,np.asarray(p,np.int64),c)
import core
def _arr(p,t,shape): return np.ctypeslib.as_array(ctypes.cast(p,ctypes.POINTER(t)),shape) if np.prod(shape) else np.zeros(shape,np.dtype(t))
F,B_=ctypes.c_float,ctypes.c_uint8
class Raster:
    def back(s,b,bd,w,h,f,cam,fw,rt,up,P,G,gn,M,S,mn,L,nl): _back(_arr(b,B_,(h,w,3)),_arr(bd,F,(h,w)),f.value,*[_arr(q,F,(3,)) for q in(cam,fw,rt,up)],_arr(P,F,(14,)),_arr(G,B_,(gn,gn,3)),_arr(M,B_,(mn,mn,4)),_arr(S,B_,(mn,mn)),_arr(L,F,(nl,7)))
    def quads(s,n,v,U,sh,T,tx,tw,th,W,H,f,px,dp):
        if not n: return
        T=_arr(T,ctypes.c_int32,(n,)); tw=np.array(list(tw),np.int64); th=np.array(list(th),np.int64); use=np.zeros(len(tw),bool); use[np.unique(T)]=True; off=np.zeros(len(tw),np.int64); o=0; L=[]
        for i in np.nonzero(use)[0]: k=int(tw[i]*th[i]*4); off[i]=o; o+=k; L.append(_arr(tx[i],B_,(k,)))
        _quads(_arr(v,F,(n,4,3)),_arr(U,F,(n,4,2)),_arr(sh,F,(n,3)),T,np.concatenate(L),off,tw,th,f.value,_arr(px,B_,(H,W,3)),_arr(dp,F,(H,W)))
core._l=Raster()
