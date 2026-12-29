from place import WORK, LOOK
import sys,json; from scene import *
from bpy_extras.object_utils import world_to_camera_view as wv
import numpy as np
k=int(sys.argv[-1]); n=160 if k==100 else 48
s=load(); surfaces(); world(s,(.02,.021,.023),.5); fl=floor(s); bpy.context.view_layer.update(); plain(s); blades()
glass('Object_304',(.010,.013,.016),.55,.05)
for x in('Object_98','Object_302'): bpy.data.objects[x].hide_render=True; bpy.data.objects[x].hide_viewport=True
A=[area(s,(3.8,5.2,.6),(0,.5,0),1.4,9,700),area(s,(-3.8,5,1),(0,.5,0),1,9,420),area(s,(0,1.6,-9),(0,.5,0),9,.9,240),area(s,(9,1.9,-5),(0,.5,0),6,2.5,300)]
c=cam(s,(1.15,2.15,-3.9),(.02,1.06,-.72),20,shift=.215); bpy.context.view_layer.update()
def px(v): q=wv(s,c,v); return (q.x*1280,(1-q.y)*720)
W={n_:[o for o in tree(named('P_wipers_1_'+n_)[0]) if o.type=='MESH']+[o for o in bpy.data.objects if o.name.startswith('blade_'+n_)] for n_ in 'ab'}
data={}
def homo(src,dst):
    A=[]
    for (x,y),(u,v) in zip(src,dst): A+= [[x,y,1,0,0,0,-u*x,-u*y,-u],[0,0,0,x,y,1,-v*x,-v*y,-v]]
    h=np.linalg.svd(np.array(A))[2][-1]; return (h/h[8]).reshape(3,3)
for n_ in 'ab':
    r=named('P_wipers_1_'+n_)[0]; piv=r.matrix_world.translation.copy(); p,q=BLADE[n_]; e=(p if (p-piv).length>(q-piv).length else q)-piv; near=(q if (p-piv).length>(q-piv).length else p)-piv
    lift=e.dot(AXIS); o=piv+AXIS*lift; e1=(e-AXIS*lift); L=e1.length; e1=e1/L; e2=AXIS.cross(e1)
    src=[(u,v) for u in(-.1,.2,.5,.8) for v in(-.3,0,.3,.6)]; H=homo(src,[px(o+e1*u+e2*v) for u,v in src])
    data[n_]={'h':H.flatten().tolist(),'reach':L,'near':near.dot(e1),'max':1.38 if n_=='a' else 1.22}
show(sum(W.values(),[]),False); 
if k==100: go(s,'wipe_bg.png',220,k)
else:
    go(s,'wipe_bg.png',n,k); show(sum(W.values(),[]),True)
    for f in(0,1): turn('a',data['a']['max']*f); turn('b',data['b']['max']*f); go(s,f'wipe_t{f}.png',n,k)
# which pixels are glass, which the bonnet in front of the blades
dg=bpy.context.evaluated_depsgraph_get(); w,h=640,360; G=np.zeros((h,w),np.uint8); org=c.matrix_world.translation; fr=[c.matrix_world@v for v in c.data.view_frame(scene=s)]
tr,br,bl,tl=fr
for j in range(h):
    for i in range(w):
        d=tl+(tr-tl)*((i+.5)/w)+(bl-tl)*((j+.5)/h)-org; hit=s.ray_cast(dg,org,d.normalized())
        if hit[0]:
            m=hit[4].name; G[j,i]=1 if m=='Object_304' else 2 if hit[1].z<1.2 and hit[1].y>.9 else 0
np.save(S+'shots/wipe_mask.npy',G); json.dump(data,open(S+'shots/wipe.json','w'))
for o in bpy.data.objects:
    if o.type=='MESH': o.hide_render=True
t0=.75
for n_ in 'ab': turn(n_,t0); show(W[n_],True); go(s,f'wipe_{n_}.png',n,k,alpha=True); show(W[n_],False)
data['at']=t0; json.dump(data,open(S+'shots/wipe.json','w')); print('OK',json.dumps(data)[:300])
