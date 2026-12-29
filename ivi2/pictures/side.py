import sys; from scene import *
who=sys.argv[-2]; k=int(sys.argv[-1]); q=1 if who=='Driver' else -1; other='Passenger' if q>0 else 'Driver'
s=load(); surfaces(); world(s,(.03,.031,.034),.6); bpy.context.view_layer.update()
mine=['P_door_Driver','P_door_RearRight'] if q>0 else ['P_door_Passenger','P_door_RearLeft']
for n in mine+['P_window_','P_mirrors','P_roof','P_lights','P_boot','P_wipers']:
    for r in named(n): show(tree(r),False)
for o in bpy.data.objects:
    if o.type=='MESH' and any(m and m.name=='paint' for m in o.data.materials): o.hide_render=True
seat=set(o.name for r in named('P_seat_'+who) for o in tree(r)); back=set(o.name for r in named('P_back_'+who) for o in tree(r)); base=seat-back
rest=lambda: set(o.name for o in bpy.data.objects if o.type=='MESH')-seat
side=lift(lambda x,y,z: .5<q*x<.66 and -.55<z<.0 and .355<y<.57,'sidetrim',only=rest()); base|=set(side); seat|=set(side)
bad=lift(lambda x,y,z: z<-.3,'stray',only=back); [setattr(bpy.data.objects[n],'hide_render',True) for n in bad]
post=mat('post',(.5,.5,.5),.25,1)
for dx in(-.07,.07):
    bpy.ops.mesh.primitive_cylinder_add(radius=.0065,depth=.11,vertices=20); o=bpy.context.object; o.name='post'; o.location=P(q*.36+dx,1.02,.236); o.rotation_euler=(math.radians(-14),0,0); o.data.materials.append(post); back.add(o.name); seat.add(o.name)
print('cut',trim(lambda x,y,z:(q*x>.47 and -.1<z<.75 and y>.2) or (q*x>.6 and y<.36) or z<-1.02 or y<.2 or q*x>.66 or z>1.35 or (y>1.36 and q*x>.3), skip=seat))
for n in('Object_304','Object_98','Object_302','Object_300','Object_96'): 
    if n in bpy.data.objects: bpy.data.objects[n].hide_render=True
area(s,(q*3.6,3.4,-1.9),(0,.7,-.1),2.6,1.6,230); area(s,(q*3.4,1.5,2.6),(q*.3,.7,.2),1.2,2.2,70); area(s,(q*.36,1.34,-.05),(q*.36,.5,-.05),.7,1.0,7); area(s,(q*2.6,.5,-2.6),(0,.6,-.4),1.5,1,45)
c=cam(s,(q*5.6,.98,-.02),(0,.735,-.02),12.4,shift=q*.262); c.data.clip_start=5.6-.70; bpy.context.view_layer.update()
from bpy_extras.object_utils import world_to_camera_view as wv
def px(x,y,z): v=wv(s,c,P(x,y,z)); return (round(v.x*1280,2),round((1-v.y)*720,2))
x=q*.36; print('HINGE',who,px(x,.47,.06),'METRE',px(x,.47,.06),px(x,.47,1.06),px(x,1.47,.06))
def only(names): 
    for o in bpy.data.objects:
        if o.type=='MESH': o['h']=o.get('h',int(o.hide_render)); o.hide_render=bool(o['h']) or (o.name not in names if names is not None else o.name in seat)
rail=lift(lambda x,y,z: y<.365,'rail',only=base-set(side)); base-=set(rail); seat-=set(rail); print('rail',rail)
only(None); go(s,f'side_{who}_bg.png',160 if k==100 else 48,k,alpha=True)
only(base); go(s,f'side_{who}_base.png',160 if k==100 else 48,k,alpha=True)
only(back); go(s,f'side_{who}_back.png',160 if k==100 else 48,k,alpha=True)
