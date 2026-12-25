"""Bedrock and Blockbench writer. From KyutiCorgi's export_kyuti.py, plus scale tracks (the lantern bubble) and aimed clips."""
import json,os,sys,uuid,io,base64
from checks import *
from filmcore import corners,FACES
HAND=np.array([6.,15,1]); P0=np.array([0,24.,0]); EYE_=np.array([0,27.4,.7]); NOUP=('ready','ride_call','ride_up','ride_idle','ride_fly','ride_fast','ride_left','ride_right','ride_dive','ride_climb','ride_hop','ride_float')
AIMED=('shot_a','shot_b','shot_c','shot_d','gun','gun_end','look_up','big_grow','big_hold','big_send','carry_reel')
NS_=[n for n,_ in FACES]
def dec(m): return np.degrees([np.arctan2(m[2,1],m[2,2]),np.arcsin(np.clip(-m[2,0],-1,1)),np.arctan2(m[1,0],m[0,0])])
def Rm(e): return Rz(e[2])@Ry(e[1])@Rx(e[0])
def near(e,prev):
    if prev is None: return np.array(e,float)
    b=None
    for v in(np.array(e,float),np.array([e[0]+180,180-e[1],e[2]+180])):
        v=prev+((v-prev+180)%360-180)
        if b is None or np.abs(v-prev).sum()<np.abs(b-prev).sum(): b=v
    return b
class D:
    """a model turned into d coordinates: q -> sc*K*q + off; bone names get a prefix"""
    def __init__(s,m,K=(1,1,1),sc=1.,off=(0,0,0),pre=''):
        s.m=m; s.K=np.diag(np.array(K,float)); s.sc=sc; s.off=np.array(off,float); s.pre=pre; s.bones={pre+n:((pre+p) if p else None,s.pt(o)) for n,(p,o) in m.bones.items()}; s.rest={pre+n:dec(s.K@m.rest[n]@s.K) for n in m.bones}; s.cubes=[]
        for b in m.boxes:
            A=np.stack([s.pt(b['a']),s.pt(b['b'])]); a,c=A.min(0),A.max(0); r=b.get('rot'); fc={}
            for f,uv in b['faces'].items():
                Q=np.array([s.pt(q) for q in corners(f,b['a'],b['b'])]); T={(0,0):0,(1,0):1,(0,1):2,(1,1):3}
                for g in NS_:
                    G_=np.array(corners(g,a,c),float); ix=[int(np.argmin(np.linalg.norm(Q-v,axis=1))) for v in G_]
                    if max(np.linalg.norm(Q[i]-v) for i,v in zip(ix,G_))<1e-6 and len(set(ix))==4 and np.abs((np.array(dict(FACES)[g])-s.K@np.array(dict(FACES)[f]))).max()<1e-9:
                        u0,v0,u1,v1=uv; C=[(u0,v0),(u1,v0),(u0,v1),(u1,v1)]; fc[g]=(*C[ix[0]],*C[ix[3]]); assert (C[ix[1]][0],C[ix[2]][1])==(C[ix[3]][0],C[ix[3]][1]) and C[ix[1]][1]==C[ix[0]][1]
            assert len(fc)==len(b['faces']),(b['faces'],fc); s.cubes.append(dict(bone=pre+b['bone'],a=a,b=c,rot=None if r is None else dec(s.K@r@s.K),piv=s.pt(b['piv']) if r is not None else None,faces=fc))
    def pt(s,q): return s.sc*(s.K@np.asarray(q,float))+s.off
    def inner(s,L):
        """film's local pose -> {bone:(total rotation, offset)} without the root"""
        o={}
        for n in s.m.bones:
            r,q=L.get(n,(np.eye(3),np.zeros(3))); r=np.asarray(r,float); z=np.linalg.norm(r,axis=0)
            if np.abs(z-1).max()>1e-6: r=r/z
            o[s.pre+n]=(s.K@s.m.rest[n]@r@s.K,s.sc*(s.K@np.asarray(q,float)),np.where(z<2e-3,0,z))
        return o
def u_(): return str(uuid.uuid4())
def tracks(fr,rest,L,loop):
    """fr: list over ticks of {bone:(R total,pos)} -> {bone:{rotation:[(t,v)],position:[..]}} as added angles"""
    o={}
    for b in fr[0]:
        pv=None; R=[];P=[]
        for i,f in enumerate(fr): r,p=f[b][:2]; e=near(dec(r),pv); pv=e; R.append((i/20,e-rest.get(b,0))); P.append((i/20,np.array(p,float)))
        k=np.round(R[0][1]/360)*360; R=[(t,v-k) for t,v in R]; o[b]=dict(rotation=R,position=P)
        if len(fr[0][b])>2 and any(np.abs(f[b][2]-1).max()>1e-3 for f in fr): o[b]['scale']=[(i/20,np.array(f[b][2],float)) for i,f in enumerate(fr)]
    return o
def thin(K,tol):
    k=[0];a=0
    while a<len(K)-1:
        b=a+1
        while b+1<len(K):
            t0,v0=K[a];t1,v1=K[b+1]
            if max(np.abs(v0+(v1-v0)*(K[i][0]-t0)/(t1-t0)-K[i][1]).max() for i in range(a+1,b+1))>tol: break
            b+=1
        k.append(b);a=b
    return [K[i] for i in k]
SG=dict(rotation=np.array([-1,-1,1.]),position=np.array([-1,1,1.]),scale=np.ones(3))
def dump(tr,L,loop,own=False,tol=(.25,.03,.01),extra=None,aimed=False):
    bn={}
    def num(v,aim_=False): v=round(float(v),3)+0.; return (f'v.is_first_person ? 0 : ({v:g} + 0.9 * q.target_x_rotation - this)' if aim_ else f'v.is_first_person ? 0 : ({v:g} - this)') if own else v
    row=lambda b,n,v:[num(x,aimed and b=='rightArm' and n=='rotation' and i==0) for i,x in enumerate(v)]
    for b,c in tr.items():
        e={}
        for (n,K),tl in zip(c.items(),tol):
            K=[(t,v*SG[n]) for t,v in K]
            if n!='scale' and all(np.abs(v).max()<2e-3 for _,v in K) and not (own and n=='rotation'): continue
            K=thin(K,tl); e[n]=row(b,n,K[0][1]) if all(np.abs(v-K[0][1]).max()<1e-6 for _,v in K) else {f'{t:.2f}':row(b,n,v) for t,v in K}
        if e: bn[b]=e
    return {'loop':True if loop else 'hold_on_last_frame','animation_length':round(L,4),**(extra or {}),'bones':bn}
PB=dict(root=(None,(0,0,0)),waist=('root',(0,12,0)),body=('waist',(0,24,0)),head=('body',(0,24,0)),rightArm=('body',(5,22,0)),rightItem=('rightArm',(6,15,1)),leftArm=('body',(-5,22,0)),rightLeg=('root',(1.9,12,0)),leftLeg=('root',(-1.9,12,0)))
def body_frames(F):
    n=int(round((F['n']-1)/SR)); o=[]; LL=[]
    for i in range(n+1):
        W,L=at(F,i if i<n or not F['loop'] else 0); LL.append(L); b=W['base']; W={k:(b[0].T@R,b[0].T@(p-b[1])) for k,(R,p) in W.items()}; Rs,ps=W['staff']; W['rightItem']=(Rs,ps-Rs@HAND); f={}
        for k,(pa,pv) in PB.items():
            R,t=W[k]; pv=np.array(pv,float); Rp,tp=W[pa] if pa else (np.eye(3),np.zeros(3)); Rl=Rp.T@R; tl=Rp.T@(t-tp); f[k]=(Rl,tl-pv+Rl@pv)
        o.append(f)
    return o,LL
def fp_frames(F):
    Y=np.diag([-1.,1,-1]); n=int(round((F['n']-1)/SR)); o=[]; LL=[]
    for i in range(n+1): W,L=at(F,i if i<n or not F['loop'] else 0); R,p=W['staff']; LL.append(L); o.append((Y@R@Y,Y@(p*FS)+EYE_-P0))
    return o,LL
def geo_json(ident,ds,tw,th,bind=None,vb=(6,6,(0,1.5,0))):
    B=[]
    for d in ds:
        for n,(p,o) in d.bones.items():
            b=dict(name=n,pivot=[round(-o[0],4)+0.,round(o[1],4),round(o[2],4)]); 
            if p: b['parent']=p
            elif bind: b['binding']=bind
            r=d.rest[n]
            if np.abs(r).max()>1e-6: b['rotation']=[round(float(v),4)+0. for v in r*SG['rotation']]
            cs=[]
            for c in d.cubes:
                if c['bone']!=n: continue
                sz=c['b']-c['a']; uv={}
                for f,(u0,v0,u1,v1) in c['faces'].items():
                    if f in('up','down'): u0,v0,u1,v1=u1,v1,u0,v0
                    uv[f]=dict(uv=[int(u0),int(v0)],uv_size=[int(u1-u0),int(v1-v0)])
                q=dict(origin=[round(float(-c['a'][0]-sz[0]),4)+0.,round(float(c['a'][1]),4),round(float(c['a'][2]),4)],size=[round(float(v),4) for v in sz]); 
                if c['rot'] is not None: q['pivot']=[round(float(-c['piv'][0]),4)+0.,round(float(c['piv'][1]),4),round(float(c['piv'][2]),4)]; q['rotation']=[round(float(v),4)+0. for v in c['rot']*SG['rotation']]
                q['uv']=uv; cs.append(q)
            if cs: b['cubes']=cs
            B.append(b)
    return {'format_version':'1.16.0','minecraft:geometry':[{'description':dict(identifier=ident,texture_width=tw,texture_height=th,visible_bounds_width=vb[0],visible_bounds_height=vb[1],visible_bounds_offset=list(vb[2])),'bones':B}]}
def bb(path,name,parts,anims):
    """parts: [(D, parent bone or None)]; anims: {name:(tracks,length s,loop)}"""
    d=dict(meta=dict(format_version='5.0',model_format='free',box_uv=False),name=name,model_identifier=name.lower().replace(' ','_'),visible_box=[4,6,1.5],variable_placeholders='',elements=[],groups=[],outliner=[],textures=[],animations=[]); G_={}; seen={}
    for D_,att in parts:
        k=id(D_.m)
        if k not in seen:
            seen[k]=len(d['textures']); im=D_.m.tex[0]; f=io.BytesIO(); Image.fromarray(im).save(f,'PNG'); h,w=im.shape[:2]; d['textures'].append(dict(name=D_.m.name+'.png',id=str(seen[k]),uuid=u_(),width=w,height=h,uv_width=w,uv_height=h,source='data:image/png;base64,'+base64.b64encode(f.getvalue()).decode(),mode='bitmap',internal=True)); d.setdefault('resolution',dict(width=w,height=h))
        ti=seen[k]
        for n,(p,o) in D_.bones.items():
            u=u_(); d['groups'].append(dict(name=n,uuid=u,export=True,locked=False,visibility=True,origin=[round(float(v),4) for v in o],rotation=[round(float(v),4)+0. for v in D_.rest[n]],bedrock_binding='',color=ti,children=[],reset=False,shade=True,mirror_uv=False,autouv=0,isOpen=False)); G_[n]=dict(uuid=u,isOpen=False,children=[]); q=p or att; (G_[q]['children'] if q else d['outliner']).append(G_[n])
        for c in D_.cubes:
            u=u_(); d['elements'].append(dict(name=c['bone'],type='cube',**{'from':[round(float(v),4) for v in c['a']],'to':[round(float(v),4) for v in c['b']]},autouv=0,color=ti,origin=[round(float(v),4) for v in c['piv']] if c['rot'] is not None else [0,0,0],rotation=[round(float(v),4)+0. for v in c['rot']] if c['rot'] is not None else [0,0,0],faces={k:dict(uv=[int(v) for v in c['faces'][k]],texture=ti) if k in c['faces'] else dict(uv=[0,0,0,0],texture=None) for k in NS_},uuid=u)); G_[c['bone']]['children'].append(u)
    for an,(tr,L,loop) in anims.items():
        A={}
        for b,c in tr.items():
            ks=[]
            for (ch,K),tl in zip(c.items(),(.25,.03,.01)):
                if ch!='scale' and all(np.abs(v).max()<2e-3 for _,v in K): continue
                for t,v in thin(K,tl): ks.append(dict(channel=ch,data_points=[dict(x=str(round(float(v[0]),3)+0.),y=str(round(float(v[1]),3)+0.),z=str(round(float(v[2]),3)+0.))],uuid=u_(),time=round(t,4),color=-1,interpolation='linear'))
            if ks: A[G_[b]['uuid']]=dict(name=b,type='bone',keyframes=ks)
        d['animations'].append(dict(uuid=u_(),name=an,loop='loop' if loop else 'once',override=False,length=round(L,4),snapping=20,selected=False,animators=A))
    json.dump(d,open(path,'w'),separators=(',',':')); return path
# ---------------------------------------------------------------- reading the game files back, on their own
def val(x): return float(str(x).split(':')[-1].strip().strip('()').split(' ')[0]) if isinstance(x,str) else float(x)
def smp(c,t,d=0.):
    if c is None: return np.zeros(3)+d
    if isinstance(c,list): return np.array([val(v) for v in c])
    k=sorted((float(a),np.array([val(q) for q in v])) for a,v in c.items()); 
    if t<=k[0][0]: return k[0][1]
    if t>=k[-1][0]: return k[-1][1]
    i=max(j for j in range(len(k)-1) if k[j][0]<=t); u=(t-k[i][0])/(k[i+1][0]-k[i][0]); return k[i][1]*(1-u)+k[i+1][1]*u
def chain(bones,anim,t):
    """bones {name:(parent,pivot d,rest euler d)} + animation JSON -> d-space frames"""
    W={}
    for n,(p,o,r) in bones.items():
        a=anim.get(n,{}); e=np.asarray(r)+smp(a.get('rotation'),t)*SG['rotation']; q=smp(a.get('position'),t)*SG['position']; R=Rm(e)@np.diag(smp(a.get('scale'),t,1.)); T_=np.asarray(o,float)+q-R@o; Rp,tp=W[p] if p else (np.eye(3),np.zeros(3)); W[n]=(Rp@R,Rp@T_+tp)
    return W
def verts(gj,anim,t,root):
    g=gj['minecraft:geometry'][0]; bones={b['name']:(b.get('parent'),np.array(b['pivot'],float)*SG['position'],np.array(b.get('rotation',[0,0,0]),float)*SG['rotation']) for b in g['bones']}; W=chain(bones,anim,t); V=[];U_=[]
    def under(n): return n==root or (bones[n][0] is not None and under(bones[n][0]))
    for b in g['bones']:
        if not under(b['name']): continue
        for c in b.get('cubes',[]):
            o=np.array(c['origin'],float); z=np.array(c['size'],float); a=np.array([-(o[0]+z[0]),o[1],o[2]]); h=a+z; R=Rm(np.array(c['rotation'])*SG['rotation']) if 'rotation' in c else np.eye(3); pv=np.array(c.get('pivot',[0,0,0]),float)*SG['position']
            for f in NS_:
                if f not in c['uv']: continue
                q=(np.array(corners(f,a,h),float)-pv)@R.T+pv; q=q@W[b['name']][0].T+W[b['name']][1]; u=c['uv'][f]; u0,v0=u['uv']; u1,v1=u0+u['uv_size'][0],v0+u['uv_size'][1]
                if f in('up','down'): u0,v0,u1,v1=u1,v1,u0,v0
                V.append(q); U_.append([(u0,v0),(u1,v0),(u0,v1),(u1,v1)])
    return np.array(V),np.array(U_,float)
def same(V,U_,Q,U2):
    """same corners with the same picture points, whatever the order of faces"""
    a=np.c_[V.reshape(-1,3),U_.reshape(-1,2)*.5]; b=np.c_[Q.reshape(-1,3),U2.reshape(-1,2)*.5]; from scipy.spatial import cKDTree; return max(cKDTree(b).query(a)[0].max(),cKDTree(a).query(b)[0].max()),len(V)==len(Q)
