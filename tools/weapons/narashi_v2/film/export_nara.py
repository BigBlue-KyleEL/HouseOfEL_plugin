"""Clips -> Bedrock files and .bbmodel sources for Narashi's Sunset Bubbler V2.
python3 export_nara.py check         remakes today's live staff_idle and staff_point with this converter and compares every number
python3 export_nara.py new|today     game files and .bbmodel for the new / for today's staff model, read back and compared with the film's own geometry
python3 export_nara.py effects       every effect model"""
from bedlib import *
import nfx,ride as rd,k4 as K4,k5 as K5,k8 as K8
PACK='/home/claude/in/pack/'; N0='animation.hel_weapons.'
wj=lambda A,p:json.dump({'format_version':'1.8.0','animations':A},open(p,'w'),separators=(',',':'))
def fpat(F,t): W,L=at(F,t); R,p=W['staff']; return R*FS,p*FS,L
def check():
    """read today's two clips into real poses (matrices), send those through this converter, compare the angles, the offsets and where the hands and the staff end up"""
    A=json.load(open(PACK+'animations/hel_weapons_tp.animation.json'))['animations']; pl={b:(p,np.array(o,float),np.zeros(3)) for b,(p,o) in PB.items()}; w=0; w2=0
    for n in('staff_idle','staff_point'):
        c=A[N0+'tp.'+n]['bones']; fr=[]
        for i in range(21): fr.append({b:(Rm(smp(c.get(b,{}).get('rotation'),0)*SG['rotation']),smp(c.get(b,{}).get('position'),0)*SG['position']) for b in PB})
        o=dump(tracks(fr,{},1,True),1.,True,own=True,aimed=n=='staff_point')['bones']; e=0
        for b,q in c.items():
            for k,v in q.items(): 
                mine=o.get(b,{}).get(k,[0,0,0]); d=np.abs(np.array([val(x) for x in v])-np.array([val(x) for x in mine])); d=np.minimum(d,np.abs(d-360)) if k=='rotation' else d; e=max(e,d.max())
                assert ('target_x_rotation' in str(v))==('target_x_rotation' in str(mine)),(n,b,k)
        X=chain(pl,c,0); Y=chain(pl,o,0); p=max(np.abs(X[b][0]-Y[b][0]).max()*30+np.abs(X[b][1]-Y[b][1]).max() for b in PB); print('%-12s numbers differ by at most %.4f, places by at most %.4f units'%(n,e,p)); w=max(w,e)
    return w
def staffs(which):
    STAFF[0]=2 if which=='new' else 1; OUT='../game/'+('New staff' if which=='new' else 'Old staff'); MD='../models/'+('New staff' if which=='new' else 'Old staff'); st=G('staff')
    tp=D(st,off=P0*0,pre=''); tg=D(st,off=P0,pre='t_'); fg=D(st,K=(-1,1,-1),sc=FS,off=P0,pre='f_'); im=st.tex[0]
    for p in('animations','models','attachables','textures'): os.makedirs(OUT+'/'+p,exist_ok=True)
    os.makedirs(MD,exist_ok=True); BIND="c.is_first_person ? 'body' : q.item_slot_to_bone_name(c.item_slot)"; gid='geometry.hel_weapons.narashi_staff_v2'+('' if which=='new' else '_old')
    json.dump(geo_json(gid,[tg,fg],im.shape[1],im.shape[0],BIND,(8,8,(0,2,0))),open(OUT+'/models/narashi_staff_v2.geo.json','w'),separators=(',',':')); gj=json.load(open(OUT+'/models/narashi_staff_v2.geo.json')); Image.fromarray(im).save(OUT+'/textures/narashi_staff_v2.png')
    AT={};AP={};AF={};BT={};BF={};ids={}; worst=[0,0]; own={'anim_time_update':"c.owning_entity->q.life_time - (c.owning_entity->v.nara_t0 ?? 0)"}
    for k_,k in enumerate(ALL,1):
        f,lp=ALL[k]; F=solve(f(),bool(lp)); fr,LL=body_frames(F); n=len(fr)-1; L=n/20; tr=tracks(fr,{},L,lp); ids[k]=k_; aim_=k in AIMED
        ex={'timeline':{'0.0':f"v.nara_clip = {k_}; v.nara_t0 = q.life_time;",**({} if lp else {f'{L:.2f}':"v.nara_clip = 0; v.nara_t0 = q.life_time;"})}}
        AT[N0+'tp.nara_'+k]=dump(tr,L,lp,own=True,extra=ex,aimed=aim_)
        if k not in NOUP: AT[N0+'tp.nara_'+k+'_up']=dump({b:c for b,c in tr.items() if b not in('root','waist','rightLeg','leftLeg')},L,lp,own=True,extra=ex,aimed=aim_)
        it=tracks([tg.inner(l) for l in LL],tg.rest,L,lp); it.pop('t_staff',None); AP[N0+'nara_staff.parts.'+k]=dump(it,L,lp,extra=own)
        bt=tracks([tp.inner(l) for l in LL],tp.rest,L,lp); bt.pop('staff'); BT['animation.nara.tp.'+k]=({**tr,**bt},L,lp)
        g,l2=FP[k]; H=fpsolve(g(),bool(l2)); ff,FL=fp_frames(H); assert len(ff)==n+1,(k,len(ff),n+1); ft=tracks([{**fg.inner(l),'f_staff':r} for l,r in zip(FL,ff)],fg.rest,L,l2); AF[N0+'nara_staff.fp.'+k]=dump(ft,L,l2,extra=own); BF['animation.nara.fp.'+k]=(ft,L,l2)
        pl={b:(p,np.array(o,float),np.zeros(3)) for b,(p,o) in PB.items()}; vis=lambda Q,U:(Q,U)
        for i in sorted({0,n//4,n//2,3*n//4,n}):
            ta=i if i<n or not lp else 0; W,l=at(F,ta); b0=W['base']; Z=tuple(b for b in('bub','bubg') if np.linalg.norm(np.asarray(l[b][0]))<.02); w=chain(pl,AT[N0+'tp.nara_'+k]['bones'],i/20)['rightItem']
            Q=st.geo(st.world(l,(b0[0].T@W['staff'][0],b0[0].T@(W['staff'][1]-b0[1]))),Tex(),skip=Z); V,U1=verts(gj,AP[N0+'nara_staff.parts.'+k]['bones'],i/20,'t_staff'); m_=np.linalg.norm(V-V[:,:1],axis=(1,2))>1e-3; V=(V[m_]-P0+HAND)@w[0].T+w[1]; e,ok=same(V,U1[m_],Q[0],Q[2]); assert ok,(k,i,len(V),len(Q[0])); worst[0]=max(worst[0],e)
            R,p,l=fpat(H,ta); Z=tuple(b for b in('bub','bubg') if np.linalg.norm(np.asarray(l[b][0]))<.02); Q=st.geo(st.world(l,(R,p)),Tex(),skip=Z); V,U1=verts(gj,AF[N0+'nara_staff.fp.'+k]['bones'],i/20,'f_staff'); m_=np.linalg.norm(V-V[:,:1],axis=(1,2))>1e-3; e,ok=same((V[m_]-EYE_)*[-1,1,-1],U1[m_],Q[0],Q[2]); assert ok; worst[1]=max(worst[1],e)
    print(which,'staff: read back from the game files, largest difference in units: others %.3f, her view %.3f'%tuple(worst))
    H_={N0+'nara_staff.hide_first':{'loop':True,'bones':{'f_staff':{'scale':0}}},N0+'nara_staff.hide_third':{'loop':True,'bones':{'t_staff':{'scale':0}}}}
    if which=='new': wj(AT,'../game/hel_weapons_nara_tp.animation.json')
    wj({**H_,**AP},OUT+'/animations/hel_weapons_nara_staff_parts.animation.json'); wj(AF,OUT+'/animations/hel_weapons_nara_staff_fp.animation.json')
    an={'hide_first':N0+'nara_staff.hide_first','hide_third':N0+'nara_staff.hide_third'}; se=[{'hide_third':'v.fp'},{'hide_first':'!v.fp'}]
    for k in ALL: an['p_'+k]=N0+'nara_staff.parts.'+k; an['f_'+k]=N0+'nara_staff.fp.'+k; c=f'v.clip == {ids[k]}' if k!='ready' else f'(v.clip == 0 || v.clip == {ids[k]})'; se+=[{'p_'+k:f'!v.fp && {c}'},{'f_'+k:f'v.fp && {c}'}]
    json.dump({'format_version':'1.10.0','minecraft:attachable':{'description':dict(identifier='hel_weapons:narashi_staff',materials=dict(default='entity_alphatest',enchanted='entity_alphatest_glint'),textures=dict(default='textures/entity/hel_weapons/narashi/narashi_staff_v2',enchanted='textures/misc/enchanted_item_glint'),geometry=dict(default=gid),animations=an,scripts=dict(pre_animation=['v.fp = c.is_first_person && c.owning_entity->q.is_local_player;','v.clip = c.owning_entity->v.nara_clip ?? 0;'],animate=se),render_controllers=['controller.render.item_default'])}},open(OUT+'/attachables/narashi_staff.json','w'),indent=1)
    bd=D(G('body')); bd.bones['rightItem']=('rightArm',HAND); s2=D(st,off=HAND)
    bb(MD+'/Sunset Bubbler - third person.bbmodel','nara_tp',[(bd,None),(s2,'rightItem')],BT); bb(MD+'/Sunset Bubbler - first person.bbmodel','nara_fp',[(fg,None)],BF); bb(MD+'/Sunset Bubbler - model only.bbmodel','nara_staff',[(tp,None)],{})
    if which=='new': json.dump(dict(ids=ids,ticks={k:round(AT[N0+'tp.nara_'+k]['animation_length']*20) for k in ALL},loop={k:bool(ALL[k][1]) for k in ALL},up=[k for k in ALL if k not in NOUP],aimed=AIMED),open('../out/clips.json','w')); print(len(AT),'body clips,',len(AF),'first person,',len(AP),'part clips')
OPP=dict(north='south',south='north',east='west',west='east',up='down',down='up')
def twosided(d):
    """every sheet also gets a face on its back, with the same picture, for a material that hides backs"""
    for c in d.cubes:
        for f,uv in list(c['faces'].items()):
            g=OPP[f]
            if g in c['faces']: continue
            A=np.array(corners(f,c['a'],c['b']),float); B=np.array(corners(g,c['a'],c['b']),float); u0,v0,u1,v1=uv; C=[(u0,v0),(u1,v0),(u0,v1),(u1,v1)]; ix=[int(np.argmin(np.linalg.norm(A-v,axis=1))) for v in B]; c['faces'][g]=(*C[ix[0]],*C[ix[3]]); assert C[ix[1]]==(C[ix[3]][0],C[ix[0]][1]),(f,uv)
    return d
def effects():
    O='../game/Effects'; M_='../models/Effects'; [os.makedirs(p,exist_ok=True) for p in(O,O+'/models',O+'/textures',O+'/animations',M_)]; T_=[]
    def out(name,m,sc,tex=None,vb=(4,4,(0,0,0)),clips=None,ident=None):
        d=D(m,sc=sc); g=geo_json(ident or 'geometry.hel_weapons.nara.'+name,[d],m.tex[0].shape[1],m.tex[0].shape[0],vb=vb); json.dump(g,open(f'{O}/models/{name}.geo.json','w'),separators=(',',':')); Image.fromarray(m.tex[0]).save(f'{O}/textures/{tex or name}.png'); T_.append((name,len(m.Q))); A={}
        if clips: A=clips(d); wj({N0+k:dump(*v) for k,v in A.items()},f'{O}/animations/{name}.animation.json')
        if name in('bubble','orb','holdball','orb_own','holdball_own','orb_mix','shield','cat','ride_bubble'): json.dump(geo_json('geometry.hel_weapons.nara.'+name+'_2s',[twosided(D(m,sc=sc))],m.tex[0].shape[1],m.tex[0].shape[0],vb=vb),open(f'{O}/models/{name}_2s.geo.json','w'),separators=(',',':'))
        bb(f'{M_}/{name}.bbmodel','nara_'+name,[(d,None)],A)
        V,U1=verts(g,{},0,m.bn[0]) if len(m.bn)==1 else (None,None)
        if V is not None: e,ok=same(V,U1,m.Q*sc,m.U); assert ok and e<.01,(name,e)
    for nm,d,al in(('bubble',6,76),('orb',16,76),('holdball',12,76)):                 # stream bubble, Big Bubble, carry and trap. All 16 units wide = 1 block, like today's
        base=nfx.ball(d,'n',0,al,0); out(nm,base,16.)
        for pal in 'nsgw':
            for fr in range(4): m=nfx.ball(d,pal,fr,al,0); assert np.allclose(m.U,base.U) and np.allclose(m.Q,base.Q); Image.fromarray(m.tex[0]).save(f'{O}/textures/{nm}_{pal}_{fr}.png')
        os.remove(f'{O}/textures/{nm}.png')
    out('orb_own',nfx.ball(16,'n',0,76,.70),16.); out('holdball_own',nfx.ball(12,'n',0,64,.62),16.)
    for lv in range(0,17,2): Image.fromarray(K4.ballmix(16,lv,0).tex[0]).save(f'{O}/textures/orb_mix_{lv:02d}.png')
    out('orb_mix',K4.ballmix(16,8,0),16.); 
    for n in range(1,15): m=K5.shieldball(n,0); Image.fromarray(m.tex[0]).save(f'{O}/textures/shield_{n:02d}.png')
    out('shield',K5.shieldball(14,0),33.6)
    def pop(d_,diam,sp,life,g):
        def f(D_):
            fr=[]; r0=rnd(1,d_,7); m=D_.m; rv=[(r0.uniform(.7,1.25),r0.uniform(-26,26),r0.uniform(-26,26),r0.uniform(-16,16)) for _ in m.bn]; k=.80
            for u in range(int(life)+1):
                L={}; dr=(1-k**u)/(1-k)
                for b,(a,x,y,z) in zip(m.bn,rv): L[b]=(Ry(u*x)@Rx(u*y)@Rz(u*z)*(1-.45*u/life),nrm(m.bones[b][1])*a*sp*.19*dr-np.array([0,.5*g*u*u/diam,0]))
                fr.append(D_.inner(L))
            return {f'nara_pop_{d_}':(tracks(fr,D_.rest,life/20,False),life/20,False)}
        return f
    for nm,d,diam,sp,life,g in(('pop_bubble',6,7.2,1.15,8,.22),('pop_holdball',12,27,1.2,11,.16),('pop_orb',16,44.8,1.5,13,.2)):
        m=nfx.shell(d,'n',0); out(nm,m,16.*1.05,clips=pop(d,diam,sp,life,g))
        for pal in 'nsgw':
            for lv in range(3): 
                t=nfx.shell(d,pal,0).tex[0].copy(); assert np.allclose(nfx.shell(d,pal,0).U,m.U); t[...,3][np.random.default_rng(lv).random(t.shape[:2])<(0,.34,.66)[lv]]=0; Image.fromarray(t).save(f'{O}/textures/{nm}_{pal}_{lv}.png')
    def drift(D_):                                                                                 # the cloud breathes, 6 seconds, loops
        fr=[]
        for u in range(121):
            q=2*math.pi*u/120; L={}
            for i in range(len(rd._cloud())): b=1+.035*math.sin(2*q+i*1.7); L[f'p{i}']=(np.diag([b,1/b,b]),np.array([.8*math.sin(q+i),.7*math.sin(2*q+i*2.1),.8*math.cos(q+i)])*(i>2))
            fr.append(D_.inner(L))
        return {'nara_raft_drift':(tracks(fr,D_.rest,6.,True),6.,True)}
    [out(f'soap_lump_{k}',nfx.soaplump(k,nfx.SOAPA[0]),16.) for k in range(3)]
    out('soap_belt',nfx.soapbelt(nfx.SOAPA[0]),1.)
    out('foam_lump',nfx.lump(0),16.); [out(k,nfx.sign(k),1.) for k in('heart','plus','star','gstar','wstar')]
    out('sunring',K4.sunring(),29.4,vb=(6,3,(0,0,0))); out('ride_bubble',rd.ridemodel(),1.,vb=(5,5,(0,0,0))); out('raft',rd.raftmodel(),1.,vb=(9,4,(0,0,0)),clips=drift); out('cat',K8.catball(),16.)
    for kd in 'nsgw':
        for kp in(100,65,30): Image.fromarray(nfx.bandtex(kd,kp)).save(f'{O}/textures/hoop_{kd}_{kp}.png')
    for kd in 'ng': Image.fromarray(nfx.soaptex(kd,0)).save(f'{O}/textures/ribbon_{kd}.png')
    for i in range(3): Image.fromarray(rd.lifttex(i,100)).save(f'{O}/textures/lift_ribbon_{i}.png')
    json.dump(dict(T_),open('../out/effects.json','w')); print('effects',T_)
if __name__=='__main__':
    a=sys.argv[1]
    if a=='check': sys.exit(0 if check()<.02 else 1)
    effects() if a=='effects' else staffs(a)
