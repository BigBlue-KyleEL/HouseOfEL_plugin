"""Clips -> Bedrock files and .bbmodel sources for KyutiCorgi's Wind Staff V2. Same rules as the scythe's export_bedrock.py for the body; the staff also carries its own moving parts (wheel, feathers, plumes).
python export_kyuti.py            writes ../pack (game files) and ../models (.bbmodel), then reads the game files back and compares them with the film's own geometry
Coordinates: d = Blockbench style (her right +X, front -Z). Bedrock file: x of points negated, rotation (-x,-y,z), position (-x,y,z)."""
import json,os,sys,uuid,io,base64
from checks import *
from filmcore import corners,FACES
HAND=np.array([6.,15,1]); P0=np.array([0,24.,0]); EYE_=np.array([0,27.4,.7]); # the two player variables an item may read (the game's own player file declares them public; found by the scythe V2 build, live since 2026-12-24)
VI,VT='v.fp_melee_spear_use_attachable_rotation_z','v.fp_melee_spear_attack_attachable_rotation_z'
NOUP=('ready',)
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
            r,q=L.get(n,(np.eye(3),np.zeros(3))); o[s.pre+n]=(s.K@s.m.rest[n]@r@s.K,s.sc*(s.K@np.asarray(q,float)))
        return o
def u_(): return str(uuid.uuid4())
def tracks(fr,rest,L,loop):
    """fr: list over ticks of {bone:(R total,pos)} -> {bone:{rotation:[(t,v)],position:[..]}} as added angles"""
    o={}
    for b in fr[0]:
        pv=None; R=[];P=[]
        for i,f in enumerate(fr): r,p=f[b]; e=near(dec(r),pv); pv=e; R.append((i/20,e-rest.get(b,0))); P.append((i/20,np.array(p,float)))
        k=np.round(R[0][1]/360)*360; R=[(t,v-k) for t,v in R]; o[b]=dict(rotation=R,position=P)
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
SG=dict(rotation=np.array([-1,-1,1.]),position=np.array([-1,1,1.]))
def wrapped(K,tl):
    """rotation keys, every angle kept within about half a turn: where one passes 200 degrees the key jumps by a whole turn (pre / post)"""
    parts=[[K[0]]]; off=np.zeros(3); J=[]
    for t,v in K[1:]:
        w=v+off; parts[-1].append((t,w)); d=np.where(np.abs(w)>200,-360*np.round(w/360),0.)
        if d.any() and t<K[-1][0]+1e-9: off=off+d; J.append((t,w,w+d)); parts.append([(t,w+d)])
    return [thin(p,tl) if len(p)>1 else p for p in parts],J
def dump(tr,L,loop,own=False,tol=(.25,.03),extra=None):
    bn={}
    def num(v,this=True): v=round(float(v),3)+0.; return f'v.is_first_person ? 0 : {v:g}'+(' - this' if this else '') if own else v      # - this only on turns: on positions nobody has seen it work
    for b,c in tr.items():
        e={}
        for (n,K),tl in zip(c.items(),tol):
            K=[(t,v*SG[n]) for t,v in K]
            if all(np.abs(v).max()<2e-3 for _,v in K) and not (own and n=='rotation'): continue
            th=n=='rotation'
            if th and max(np.abs(v).max() for _,v in K)>200:
                P_,J=wrapped(K,tl); o={}
                for q in P_:
                    for t,v in q: o.setdefault(f'{t:.2f}',[]).append([num(x) for x in v])
                e[n]={k:(v[0] if len(v)==1 else {'pre':v[0],'post':v[-1]}) for k,v in o.items()}; continue
            K=thin(K,tl); e[n]=[num(x,th) for x in K[0][1]] if all(np.abs(v-K[0][1]).max()<1e-6 for _,v in K) else {f'{t:.2f}':[num(x,th) for x in v] for t,v in K}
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
    B=[dict(name='held',pivot=[0,24,0],binding=bind)] if bind else []       # one bone holds on to the hand and never moves itself: the game applies a bound bone's own shift twice to its children
    for d in ds:
        for n,(p,o) in d.bones.items():
            b=dict(name=n,pivot=[round(-o[0],4)+0.,round(o[1],4),round(o[2],4)]); 
            if p: b['parent']=p
            elif bind: b['parent']='held'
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
            for (ch,K),tl in zip(c.items(),(.25,.03)):
                if all(np.abs(v).max()<2e-3 for _,v in K): continue
                for t,v in thin(K,tl): ks.append(dict(channel=ch,data_points=[dict(x=str(round(float(v[0]),3)+0.),y=str(round(float(v[1]),3)+0.),z=str(round(float(v[2]),3)+0.))],uuid=u_(),time=round(t,4),color=-1,interpolation='linear'))
            if ks: A[G_[b]['uuid']]=dict(name=b,type='bone',keyframes=ks)
        d['animations'].append(dict(uuid=u_(),name=an,loop='loop' if loop else 'once',override=False,length=round(L,4),snapping=20,selected=False,animators=A))
    json.dump(d,open(path,'w'),separators=(',',':')); return path
# ---------------------------------------------------------------- reading the game files back, on their own
def val(x): return float(str(x).split(':')[-1].replace('- this','').strip()) if isinstance(x,str) else float(x)
def smp(c,t):
    if c is None: return np.zeros(3)
    if isinstance(c,list): return np.array([val(v) for v in c])
    side=lambda v,w:np.array([val(q) for q in (v[w] if isinstance(v,dict) else v)]); k=sorted((float(a),side(v,'pre'),side(v,'post')) for a,v in c.items())
    if t<=k[0][0]: return k[0][2]
    if t>=k[-1][0]: return k[-1][1]
    i=max(j for j in range(len(k)-1) if k[j][0]<=t); u=(t-k[i][0])/(k[i+1][0]-k[i][0]); return k[i][2]*(1-u)+k[i+1][1]*u
def chain(bones,anim,t):
    """bones {name:(parent,pivot d,rest euler d)} + animation JSON -> d-space frames"""
    W={}
    for n,(p,o,r) in bones.items():
        a=anim.get(n,{}); e=np.asarray(r)+smp(a.get('rotation'),t)*SG['rotation']; q=smp(a.get('position'),t)*SG['position']; R=Rm(e); T_=np.asarray(o,float)+q-R@o; Rp,tp=W[p] if p else (np.eye(3),np.zeros(3)); W[n]=(Rp@R,Rp@T_+tp)
    return W
def verts(gj,anim,t,root):
    g=gj['minecraft:geometry'][0]; bones={b['name']:(b.get('parent'),np.array(b['pivot'],float)*SG['position'],np.array(b.get('rotation',[0,0,0]),float)*SG['rotation']) for b in g['bones']}; W=chain(bones,anim,t); V=[];U_=[]
    def under(n): return n==root or (bones[n][0] is not None and under(bones[n][0]))   # 'held' stands still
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
if __name__=='__main__':
    OUT='../pack'; MD='../models'; st=G('staff'); N0='animation.hel_weapons.'
    tp=D(st,off=P0*0,pre=''); tp_g=D(st,off=P0,pre='t_'); fp_g=D(st,K=(1,1,-1),sc=FS,off=P0,pre='f_'); im=st.tex[0]
    for p in('animations','models','attachables','textures'): os.makedirs(OUT+'/'+p,exist_ok=True)
    os.makedirs(MD,exist_ok=True)
    BIND="c.is_first_person ? 'body' : q.item_slot_to_bone_name(c.item_slot)"
    gj=geo_json('geometry.hel_weapons.kyuti.wind_staff',[tp_g,fp_g],im.shape[1],im.shape[0],BIND,(8,8,(0,2,0))); json.dump(gj,open(OUT+'/models/wind_staff.geo.json','w'),separators=(',',':')); Image.fromarray(im).save(OUT+'/textures/wind_staff.png')
    AT={};AP={};AF={}; BT={};BF={}; ids={}; worst=[0,0]; k_=1
    names=[k for k in ALL]; assert not {k+'_up' for k in names}&set(names)
    for k in names:
        f,lp=ALL[k]; F=solve(f(),bool(lp)); fr,LL=body_frames(F); n=len(fr)-1; L=n/20; tr=tracks(fr,{},L,lp); idl={'timeline':{'0.0':f'{VI} = {k_}; {VT} = q.life_time;'}}; ids[k]=k_
        AT[N0+'tp.kyuti_'+k]=dump(tr,L,lp,own=True,extra=idl)
        if k not in NOUP: AT[N0+'tp.kyuti_'+k+'_up']=dump({b:c for b,c in tr.items() if b not in('root','waist','rightLeg','leftLeg')},L,lp,own=True,extra=idl)
        inn=[tp_g.inner(l) for l in LL]; it=tracks(inn,tp_g.rest,L,lp); it.pop('t_staff',None); AP[N0+'kyuti_staff.parts.'+k]=dump(it,L,lp,extra={'anim_time_update':f'math.mod(v.ct, {L:g})' if lp else 'v.ct'})
        ib=[tp.inner(l) for l in LL]; bt=tracks(ib,tp.rest,L,lp); bt.pop('staff'); BT['animation.kyuti.tp.'+k]=({**{('staff' if b=='rightItem' and 0 else b):c for b,c in tr.items()},**bt},L,lp)
        if k in FP:
            g,l2=FP[k]; H=fpsolve(g(),bool(l2)); ff,FL=fp_frames(H); assert len(ff)==n+1,(k,len(ff),n+1); fi=[{**fp_g.inner(l),'f_staff':r} for l,r in zip(FL,ff)]; ft=tracks(fi,fp_g.rest,L,l2); AF[N0+'kyuti_staff.fp.'+k]=dump(ft,L,l2,extra={'anim_time_update':f'math.mod(v.ct, {L:g})' if lp else 'v.ct'}); BF['animation.kyuti.fp.'+k]=(ft,L,l2)
        # read back
        pl={b:(p,np.array(o,float),np.zeros(3)) for b,(p,o) in PB.items()}
        for i in sorted({0,n//4,n//2,3*n//4,n}):
            ta=min(i,n-1e-6) if lp else i; W,l=at(F,i if i<n or not lp else 0); b0=W['base']; Q=st.geo(st.world(l,(b0[0].T@W['staff'][0],b0[0].T@(W['staff'][1]-b0[1]))),Tex()); w=chain(pl,AT[N0+'tp.kyuti_'+k]['bones'],i/20)['rightItem']; V,U1=verts(gj,AP[N0+'kyuti_staff.parts.'+k]['bones'],i/20,'t_staff'); V=(V-P0+HAND)@w[0].T+w[1]; e,ok=same(V,U1,Q[0],Q[2]); assert ok; worst[0]=max(worst[0],e)
            if k in FP: R,p,l=fpat(H,i if i<n or not lp else 0); Q=st.geo(st.world(l,(R,p)),Tex()); V,U1=verts(gj,AF[N0+'kyuti_staff.fp.'+k]['bones'],i/20,'f_staff'); V=(V-EYE_)*[-1,1,-1]; e,ok=same(V,U1,Q[0],Q[2]); worst[1]=max(worst[1],e)
        k_+=1
    print('read back from the game files, largest difference in model units: others %.3f, her view %.3f'%tuple(worst))
    H_={N0+'kyuti_staff.hide_first':{'loop':True,'bones':{'f_staff':{'scale':0}}},N0+'kyuti_staff.hide_third':{'loop':True,'bones':{'t_staff':{'scale':0}}}}
    wj=lambda A,p:json.dump({'format_version':'1.8.0','animations':A},open(p,'w'),separators=(',',':'))
    wj(AT,OUT+'/animations/hel_weapons_kyuti_tp.animation.json'); wj({**H_,**AP},OUT+'/animations/hel_weapons_kyuti_staff_parts.animation.json'); wj(AF,OUT+'/animations/hel_weapons_kyuti_staff_fp.animation.json')
    an={'hide_first':N0+'kyuti_staff.hide_first','hide_third':N0+'kyuti_staff.hide_third'}; se=[{'hide_third':'v.fp'},{'hide_first':'!v.fp'}]
    for k in names:
        an['p_'+k]=N0+'kyuti_staff.parts.'+k; an['f_'+k]=N0+'kyuti_staff.fp.'+k; c=f'v.clip == {ids[k]}'; se+=[{'p_'+k:f'!v.fp && {c}'},{'f_'+k:f'v.fp && {c}'}]
    ow='c.owning_entity->'; rows=[(ids[k],ALL[k][1],round(AT[N0+'tp.kyuti_'+k]['animation_length'],3)) for k in names]
    ln='0'
    for i_,lp_,L_ in rows: ln=f'(v.id == {i_} ? {999 if lp_ else L_:g} : {ln})'
    PRE=['v.fp = c.is_first_person && c.owning_entity->q.is_local_player;',f'v.id = {ow}{VI} ?? 0; v.t0 = {ow}{VT} ?? 0;',f'v.now = {ow}q.life_time; v.ln = {ln};','v.ok = v.id > 0 && v.now >= v.t0 - 0.1 && v.now - v.t0 < v.ln; v.clip = v.ok ? v.id : 1; v.ct = v.ok ? math.max(0, v.now - v.t0) : v.now;']
    json.dump({'format_version':'1.10.0','minecraft:attachable':{'description':dict(identifier='hel_weapons:kyuti_staff',materials=dict(default='entity_alphatest',enchanted='entity_alphatest_glint'),textures=dict(default='textures/entity/hel_weapons/kyuti/wind_staff',enchanted='textures/misc/enchanted_item_glint'),geometry=dict(default='geometry.hel_weapons.kyuti.wind_staff'),animations=an,scripts=dict(initialize=['v.ct = 0; v.clip = 1;'],pre_animation=PRE,animate=se),render_controllers=['controller.render.item_default'])}},open(OUT+'/attachables/kyuti_staff.json','w'),indent=1)
    os.makedirs(OUT+'/effects',exist_ok=True); import fx
    for nm in('heart','plus','down','downm','leaf','petal','curl','gwing'):
        m=G(nm); d=D(m); ds={}
        if nm=='gwing':
            fr=[]
            for u in range(-22,12):
                o=S1((u+22)/10); back=S1((u+10)/8); clap=S1((u+1.6)/3.4) if u>-1.6 else 0; L={}
                for k,sg in(('r',1),('l',-1)):
                    L['gw_'+k]=(Ry(sg*(-34*back*(1-clap)+112*clap-6*math.sin(u*.4)))@Rz(sg*(26*(1-o)-16*back*(1-clap)+22*clap)),Z3)
                    for i in range(5): L[f'gf_{k}{i}']=(Rz(sg*((1-o)*(-34-10*i)+(6*math.sin(u*.5-i*.6))*(1-clap)-(i-2)*5*back*(1-clap)+(i-2)*4*clap)),Z3)
                fr.append(d.inner(L))
            tr=tracks(fr,d.rest,33/20,False); ds={'animation.hel_weapons.kyuti_great_wings.clap':(tr,33/20,False)}; A={k:dump(*v) for k,v in ds.items()}; k0=list(A)[0]; A[k0]['bones'].setdefault('g',{})['scale']={'0.00':.25,'0.25':.62,'0.50':1.}; wj(A,OUT+'/animations/hel_weapons_kyuti_great_wings.animation.json')
        g=geo_json('geometry.hel_weapons.kyuti.'+('great_wings' if nm=='gwing' else nm),[d],m.tex[0].shape[1],m.tex[0].shape[0],vb=(14,10,(0,4,0)) if nm=='gwing' else (2,2,(0,0,0))); q='great_wings' if nm=='gwing' else nm; json.dump(g,open(OUT+f'/effects/{q}.geo.json','w'),separators=(',',':')); Image.fromarray(m.tex[0]).save(OUT+f'/effects/{q}.png'); bb(MD+('/Great Wings.bbmodel' if nm=='gwing' else f'/Effect - {nm}.bbmodel'),'kyuti_'+q,[(d,None)],ds)
    for i in range(3): Image.fromarray(fx.windtex(i)).save(OUT+f'/effects/wind_ribbon_{i}.png')
    Image.fromarray(fx.cresttex(0)).save(OUT+'/effects/wind_ring.png'); Image.fromarray(sailtex()).save(OUT+'/effects/storm_blade.png')
    for nm in('post','kite'):
        m=G(nm); d=D(m); tr={}
        if nm=='post': fr=[d.inner({**postpose(t)[0],'post':(np.eye(3),np.array([0,postpose(t)[1],0]))}) for t in range(0,int(PT)+1)]; tr=tracks(fr,d.rest,PT/20,False); A={'animation.hel_weapons.kyuti_post.life':(tr,PT/20,False)}
        else:
            fr=[]
            for u in range(0,201): 
                fl=math.sin(2*math.pi*u/20*1.1); L_={'kw_r':(Ry(-16-12*fl)@Rz(8*fl),Z3),'kw_l':(Ry(16+12*fl)@Rz(-8*fl),Z3)}; L_.update({f'kt{i}':(Rz((9+3*i)*math.sin(u*.24-i*.85))@Rx(-14-4*i+6*math.sin(u*.19-i*.7)),Z3) for i in range(6)}); fr.append(d.inner(L_))
            tr=tracks(fr,d.rest,10.,False); A={'animation.hel_weapons.kyuti_kite.fly':(tr,10.,False)}
        g=geo_json('geometry.hel_weapons.kyuti.'+nm,[d],m.tex[0].shape[1],m.tex[0].shape[0]); json.dump(g,open(OUT+f'/models/{nm}.geo.json','w'),separators=(',',':')); Image.fromarray(m.tex[0]).save(OUT+f'/textures/{nm}.png'); wj({k:dump(t,l,lp) for k,(t,l,lp) in A.items()},OUT+f'/animations/hel_weapons_kyuti_{nm}.animation.json'); bb(MD+('/Pinwheel Post.bbmodel' if nm=='post' else '/Sunset Kite.bbmodel'),'kyuti_'+nm,[(d,None)],A)
    bd=D(G('body')); bd.bones['rightItem']=('rightArm',HAND); s2=D(st,off=HAND)
    bb(MD+'/Wind Staff - third person.bbmodel','kyuti_wind_staff_tp',[(bd,None),(s2,'rightItem')],BT); bb(MD+'/Wind Staff - first person.bbmodel','kyuti_wind_staff_fp',[(fp_g,None)],BF); bb(MD+'/Wind Staff - model only.bbmodel','kyuti_wind_staff',[(tp,None)],{})
    json.dump(dict(ids=ids,ticks={k:len(AT[N0+'tp.kyuti_'+k]['bones']) and round(AT[N0+'tp.kyuti_'+k]['animation_length']*20) for k in names},loop={k:bool(ALL[k][1]) for k in names},up=[k for k in names if k not in NOUP]),open('../out/clips.json','w')); print(len(AT),'body clips,',len(AF),'first person,',len(AP),'staff part clips')
