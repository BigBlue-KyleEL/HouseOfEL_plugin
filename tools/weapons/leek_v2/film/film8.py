"""Renders the two approval films of s8.py. Python with numba: film8.py <folder> [1|2|12] ; stills: film8.py <folder> s <film> <seg:tick,...> ..."""
import sys,os,json,time,subprocess; import raster; import numpy as np; import s8; from film import sheet; from multiprocessing import Pool
def caps(folder):
    import glob; return {os.path.basename(f)[:-4]:np.load(f) for f in glob.glob(folder+'/cap_*.npy')}
C=None
def frame(a):
    global C
    d,fi,i,t=a; C=C or caps(d); px=s8.draw((s8.FILM1,s8.FILM2)[fi][i],t); c=C.get('cap_%d_%d'%(fi+1,i))
    if c is not None: h,w=c.shape[:2]; k=c[...,3:]/255.; px[:h,:w]=(px[:h,:w]*(1-k)+c[...,:3]*k).astype(np.uint8)
    return np.ascontiguousarray(px)
if __name__=='__main__':
    d=sys.argv[1]
    if sys.argv[2]=='s':
        fi=int(sys.argv[3])-1; J=[(d,fi,int(x.split(':')[0]),float(t)) for x in sys.argv[5:] for t in x.split(':')[1].split(',')]; sheet([frame(j) for j in J],int(sys.argv[4]),d+'/stills%d.png'%(fi+1),.75); sys.exit()
    fs=[int(c)-1 for c in sys.argv[2]]; J=[(d,fi,i,float(t)) for fi in fs for i,sg in enumerate((s8.FILM1,s8.FILM2)[fi]) for t in np.arange(sg['t0'],sg['t1'],sg.get('speed',1.)/3)]; t0=time.time(); ff=None; cur=-1; NAME=('1 - Stance, slash-throw, shooting behind him','2 - Aura Mode, stance and guard')
    with Pool(int(os.environ.get('JOBS','3'))) as p:
        for k,(j,px) in enumerate(zip(J,p.imap(frame,J,8))):
            if j[1]!=cur:
                if ff: ff.stdin.close(); ff.wait()
                cur=j[1]; ff=subprocess.Popen(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-s','854x480','-r','60','-i','-','-c:v','libx264','-preset','fast','-crf','19','-pix_fmt','yuv420p','-movflags','+faststart',d+'/film%d.mp4'%(cur+1)],stdin=subprocess.PIPE)
            ff.stdin.write(px.tobytes())
            if k%20==19 or k+1==len(J):
                e=time.time()-t0; q=open(d+'/progress.tmp','w'); json.dump(dict(done=k+1,total=len(J),seconds=e,left=e/(k+1)*(len(J)-k-1),what=NAME[cur],ok=k+1==len(J)),q); q.close()
                try: os.replace(d+'/progress.tmp',d+'/progress.json')
                except OSError: pass                              # the page is just reading it
    time.sleep(.3); json.dump(dict(done=len(J),total=len(J),seconds=0,left=0,what='',ok=True),open(d+'/progress.json','w')); ff.stdin.close(); ff.wait(); print('frames',len(J),'seconds',round(time.time()-t0))
