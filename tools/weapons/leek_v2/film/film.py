"""Film tools: cameras, first person, captions, encoding. A film module gives SEGS and draw(seg,t)."""
import sys,subprocess; from fx import *; from PIL import ImageDraw,ImageFont; from multiprocessing import Pool
FONT='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
def cam_keys(K,t):
    """K: (tick,(angle round him: 0 = in front, + his right; distance; height; look height; look forward; fov))"""
    ts=[k[0] for k in K]; V=np.array([k[1] for k in K],float); return PchipInterpolator(ts,V)(np.clip(t,ts[0],ts[-1])) if len(ts)>1 else V[0]
def orbit(c,k,yaw0=0.):
    a,r,y,ly,lz,f=k; a=(a+yaw0)*D; w=yaw0*D; c=np.asarray(c,float); cam=c+[math.sin(a)*r,y,-math.cos(a)*r]; look=c+[math.sin(w)*lz,ly,-math.cos(w)*lz]; yy,pp=aim(cam,look); return cam,yy,pp,f
def caption(px,lab,sub=''):
    if not lab: return px
    im=Image.fromarray(px); d=ImageDraw.Draw(im); f=ImageFont.truetype(FONT,26); d.rectangle((22,20,30,50),fill=TEAL); 
    for dx,dy,c in((2,2,(6,20,26)),(0,0,(246,255,254))): d.text((40+dx,20+dy),lab,fill=c,font=f)
    if sub:
        g=ImageFont.truetype(FONT,17)
        for dx,dy,c in((1,1,(6,20,26)),(0,0,HI)): d.text((40+dx,54+dy),sub,fill=c,font=g)
    return np.asarray(im)
# ---------------------------------------------------------------- first person: the leek in front of the eye (units of his body, eye at 0,0,0 looking to -z)
FPL=dict(g=(13.5,-13.5,-21),phi=-28,el=66,roll=8); FPA=dict(g=(17,-12.5,-20),phi=-31,el=50,roll=30); FS0=.62; FS=FS0/LS
def fpkeys(n,K,base):
    t=T(n); o={}
    for c in('g','phi','el','roll'):
        k=[q for q in sorted(K) if c in K[q]]; v=np.array([np.atleast_1d(np.asarray((K[q][c] if q in K else base[c]),float)) for q in k]) if k else np.array([np.atleast_1d(np.asarray(base[c],float))]); k=k or [0]; y=PchipInterpolator(k,v,axis=0)(np.clip(t,k[0],k[-1])) if len(k)>1 else np.repeat(v,len(t),0); o[c]=y if c=='g' else y[:,0]
    return o
def fpsolve(c,form,Q=None,loop=False):
    n=len(c['phi']); I=np.repeat(np.eye(3)[None],n,0); Z=np.zeros((n,3)); G=frame(c['phi'],c['el'],c['roll']); W=dict(leek=(G,c['g']),base=(I,Z),root=(I,Z),body=(I,Z-[0,27.4,0]),head=(I,Z-[0,27.4,0])); F=dict(W=W,n=n,form=form,loop=loop,fp=True); lf=flop((G,c['g']),loop); F['leaf']={k:v*.8 for k,v in lf.items()}; F['Q']=Q(F) if Q else None; return F
def fpput(s,F,t,form=None,flash=None,leek=True,quav=True,shift=(0,0,0),crack=0):
    W,lv,q=at(F,t); form=form or F['form']; m=get(form); R,p=W['leek']; p=p+np.asarray(shift,float); n0=len(s.g)
    if leek:
        g=m.geo(m.world(leek_local({k:v for k,v in lv.items() if k in m.bones},t*9),(R,np.zeros(3))),s.tex,.55 if form=='aura' else .0); Q=(g[0]*FS+p).astype(F32); g=(Q,*g[1:])
        if flash: g=(g[0],g[1],np.zeros_like(g[2])+[PI[flash]+.5,.5],np.zeros_like(g[3]),1.)
        s.add(g)
    if crack:
        for i in range(crack): r=rnd(int(t/1.5),i,5); y=r.uniform(0,28); k=np.array([r.uniform(-2,2),y,-2.4]); bolt(s,p+R@k*FS0,p+R@(k+[r.uniform(-3,3),6,0])*FS0,int(t)+i,.3,False)
    if q is not None and quav and q['vis']>.5: g=qgeo(s,q,form,1.25*.72); s.add((g[0]+np.asarray(shift,F32),*g[1:]))
    s.fp+=s.g[n0:]; del s.g[n0:]
def cross(px): cv2.line(px,(633,360),(646,360),(240,250,250),2); cv2.line(px,(640,353),(640,366),(240,250,250),2); return px
# ---------------------------------------------------------------- running a film
_M=None
def _job(a):
    i,seg,t=a; px=_M.draw(seg,t); return np.ascontiguousarray(caption(px,seg.get('label',''),seg.get('sub',''))).tobytes()
def times(seg): 
    sp=seg.get('speed',1.)
    return np.arange(seg['t0'],seg['t1'],sp/3)
def run(mod,out,crf=20,audio=None,mb=22.5):
    global _M; _M=mod; J=[(i,s,float(t)) for i,s in enumerate(mod.SEGS) for t in times(s)]; tmp=out if not audio else out+'.v.mp4'
    ff=subprocess.Popen(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r','60','-i','-','-c:v','libx264','-preset','medium','-crf',str(crf),'-maxrate','%dk'%int(mb*8000/(len(J)/60)-160),'-bufsize','%dk'%int(2.5*mb*8000/(len(J)/60)),'-pix_fmt','yuv420p','-movflags','+faststart',tmp],stdin=subprocess.PIPE)
    with Pool(2) as p:
        for b in p.imap(_job,J,6): ff.stdin.write(b)
    ff.stdin.close(); ff.wait()
    if audio: subprocess.run(['ffmpeg','-y','-v','error','-i',tmp,'-i',audio,'-c:v','copy','-c:a','aac','-b:a','160k','-shortest','-movflags','+faststart',out],check=True); os.remove(tmp)
    print('saved %s %.1f s %.1f MB'%(out,len(J)/60,os.path.getsize(out)/1e6))
def stills(mod,spec,out='/home/claude/ref/st.jpg',cols=4,scale=.5):
    """spec: 'segindex:t,t,t' ..."""
    ims=[]
    for x in spec:
        i,ts=x.split(':')
        for t in ts.split(','): ims.append(caption(mod.draw(mod.SEGS[int(i)],float(t)),mod.SEGS[int(i)].get('label',''),'t=%s'%t))
    sheet(ims,cols,out,scale)
def main(mod):
    a=sys.argv[1:]
    if a[0]=='stills': stills(mod,a[2:],cols=int(a[1]))
    else:
        import sound; wav=a[1]+'.wav'; sound.make(mod,wav); run(mod,a[1],audio=wav); os.remove(wav)
