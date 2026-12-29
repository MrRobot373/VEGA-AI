import sys; from scene import *
import numpy as np
s=load(); floor(s); c=cam(s,(1.15,2.15,-3.9),(.02,1.06,-.72),20,shift=.215)
for x in('Object_98','Object_302'): bpy.data.objects[x].hide_viewport=True
for r in named('P_wipers'):
    for o in tree(r): o.hide_viewport=True
bpy.context.view_layer.update(); dg=bpy.context.evaluated_depsgraph_get(); w,h=1280,720; G=np.zeros((h,w),np.uint8); org=c.matrix_world.translation; tr,br,bl,tl=[c.matrix_world@v for v in c.data.view_frame(scene=s)]
for j in range(300,720):
    for i in range(0,1100):
        d=tl+(tr-tl)*((i+.5)/w)+(bl-tl)*((j+.5)/h)-org; hit=s.ray_cast(dg,org,d.normalized())
        if hit[0] and hit[4].name=='Object_236' and hit[1].y>1.15: G[j,i]=255
np.save(S+'shots/hood.npy',G); print('HOOD',(G>0).sum())
