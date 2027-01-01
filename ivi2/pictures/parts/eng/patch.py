"""Views from outside with the car as it is now. usage: patch.py front|rear|hero pet|ev percent samples threads [--crop x0,y0,x1,y1] [--out name]"""
import sys,json; sys.path[:0]=['/gem-work/eng','/gem-work']; from scene import *
view,car,k,n,th=sys.argv[1],sys.argv[2],int(sys.argv[3]),int(sys.argv[4]),int(sys.argv[5]); A_=sys.argv; import engine,ev
from bpy_extras.object_utils import world_to_camera_view as wv
CAM=json.load(open('/gem-work/eng/cams.json'))
def exact(s,p):
    c=bpy.data.cameras.new('c'); o=bpy.data.objects.new('c',c); s.collection.objects.link(o); s.camera=o; s.render.resolution_x=1280; s.render.resolution_y=720; c.sensor_fit='VERTICAL'; c.clip_start=.05
    x,y,z,yaw,pit,f,cx=p; o.location=(x,y,z); d=V((math.cos(pit)*math.sin(yaw),math.cos(pit)*math.cos(yaw),math.sin(pit))); o.rotation_euler=d.to_track_quat('-Z','Y').to_euler(); c.angle_y=2*math.atan(360/f); bpy.context.view_layer.update(); q=lambda: wv(s,o,V((x,y,z))+d*5).x*1280
    a=q(); c.shift_x=.1; bpy.context.view_layer.update(); b=q(); c.shift_x=(cx-a)/((b-a)/.1); bpy.context.view_layer.update(); return o
if view=='front':     # exactly as the front picture was made, up to its first render
    t=open('/gem-work/front.py').read().split("go(s,'front.png',n,k)\n")[0].split('\n',2)[2]; exec(t)
else:
    s=load(); surfaces(); fl=floor(s); bpy.context.view_layer.update(); plain(s)
s.render.threads=th; ev.materials(); ev.hubs(s)
if car=='ev':
    bpy.context.view_layer.update(); dg=bpy.context.evaluated_depsgraph_get()
    def depth(x,z):
        y=3.4
        for _ in range(12):
            h=s.ray_cast(dg,V((x,y,z)),V((0,-1,0)))
            if not h[0]: return 0
            if not(h[4].name.startswith('badge') or h[4].name=='b' or h[4].name.startswith('b.')): return h[1].y
            y=h[1].y-.0004
        return 0
    ev.nose(s,depth); ev.exhausts(s)
if view=='hero':
    exact(s,CAM['hero_exact']); world(s,(.050,.053,.057),1.0); glass('Object_304',(.010,.013,.016),.6,.05) if 'glass' in globals() else None
    A=[area(s,(3.4,5.6,-1.0),(0,.5,-.3),2.2,8,900),area(s,(-4.2,5.2,-1.5),(0,.5,-.5),1.4,9,620),area(s,(7.5,2.4,-3.0),(0,.6,-.4),7,2.2,520),area(s,(1.5,2.2,-9.0),(0,.6,-1.5),6,2.0,360),area(s,(0,5.4,6.5),(0,.6,0),7,1.6,300)]
    A[2].visible_glossy=True; A[4].visible_glossy=False
if view=='rear':
    exact(s,CAM['rear_exact']); world(s,(.050,.053,.057),1.0); A=[area(s,(3.4,5.6,1.0),(0,.5,.3),2.2,8,900),area(s,(-4.2,5.2,1.5),(0,.5,.5),1.4,9,620),area(s,(7.5,2.4,3.0),(0,.6,.4),7,2.2,520),area(s,(1.5,2.2,9.0),(0,.6,1.5),6,2.0,360)]
if '--crop' in A_:
    x0,y0,x1,y1=[int(v) for v in A_[A_.index('--crop')+1].split(',')]; r=s.render; r.use_border=True; r.use_crop_to_border=True; r.border_min_x=x0/1280; r.border_max_x=x1/1280; r.border_min_y=1-y1/720; r.border_max_y=1-y0/720
go(s,A_[A_.index('--out')+1] if '--out' in A_ else f'p_{view}_{car}.png',n,k,view='AgX')
