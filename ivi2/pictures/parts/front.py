import sys; sys.path.insert(0,'/gem-work'); from scene import *
k=int(sys.argv[1]); n=200 if k==100 else 48
s=load(); surfaces(); world(s,(.02,.021,.023),.5); fl=floor(s); bpy.context.view_layer.update(); plain(s); blades()
glass('Object_304',(.010,.013,.016),.6,.05)
for x in('Object_98','Object_302'): bpy.data.objects[x].hide_render=True; bpy.data.objects[x].hide_viewport=True
E0=lambda name,col: mat(name,(.02,.02,.02),.4,emit=col,power=0)
def lampmat(m,p): b=bsdf(m); b.inputs['Emission Strength'].default_value=p
drl=E0('drl',(1,.95,.86)); [bpy.data.objects[o.name].data.materials.clear() or o.data.materials.append(drl) for o in list(bpy.data.objects) if o.type=='MESH' and any(m and m.name.startswith('Glow_DRL') for m in o.data.materials)]
amber=bpy.data.materials['amber']; inp(bsdf(amber),'Emission Color').default_value=(1,.32,.02,1)
low=E0('low',(1,.97,.9)); high=E0('high',(.95,.97,1)); fog=E0('fog',(1,.86,.6)); dg=bpy.context.evaluated_depsgraph_get()
def disc(x,y,z,w,h,m,yaw=0,name='disc'):
    bpy.ops.mesh.primitive_plane_add(size=1,location=P(x,y,z)); o=bpy.context.object; o.name=name; o.scale=(w,h,1); o.rotation_euler=(math.radians(90),0,yaw); o.data.materials.append(m); return o
lens=mat('lens',(.55,.57,.6),.08,.2,coat=1); ring=mat('ring',(.45,.46,.48),.2,1); case=mat('case',(.012,.012,.013),.5)
for q in(-1,1):
    disc(q*.665,.688,-1.93,.085,.05,low,q*-.25); disc(q*.54,.676,-2.03,.085,.05,high,q*-.2)
    # a round fog lamp in each lower intake: housing, ring, lens, light
    x,y=q*.688,.415; hit=s.ray_cast(dg,P(x,y,-6),V((0,-1,0))); z=-hit[1].y; print('FOGZ',q,z,hit[4].name)
    yaw=0
    for r,d,off,m in((.046,.03,.0,case),(.043,.010,-.013,ring),(.037,.010,-.0145,lens),(.030,.003,-.0205,fog)):
        bpy.ops.mesh.primitive_cylinder_add(radius=r,depth=d,vertices=64); o=bpy.context.object; o.rotation_euler=(math.radians(90),0,yaw); fwd=V((math.sin(yaw)*-1*-1,math.cos(yaw),0)); fwd=V((0,1,0)); o.location=P(x,y,z+.012)+fwd*(-off); o.data.materials.append(m)
A=[area(s,(3.6,5.2,.3),(0,.5,0),1.6,10,760),area(s,(-3.8,5,0),(0,.5,0),1,10,430),area(s,(0,4.6,-6),(0,.5,0),7,1.2,330),area(s,(0,4.2,7),(0,.5,0),6,1.6,250),area(s,(9,1.9,-5),(0,.5,0),6,2.5,300)]
cam(s,(2.9,1.3,-6.2),(0,.5,-1),25,shift=.236)
go(s,'front.png',n,k)
def spot(x,y,z,tx,ty,tz,ang,power,col,blend=.8):
    l=bpy.data.lights.new('sp','SPOT'); l.spot_size=ang; l.spot_blend=blend; l.energy=power; l.color=col; l.shadow_soft_size=.05; o=bpy.data.objects.new('sp',l); s.collection.objects.link(o); o.location=P(x,y,z); o.rotation_euler=(P(tx,ty,tz)-P(x,y,z)).to_track_quat('-Z','Y').to_euler(); return o
if 'base' in sys.argv: sys.exit()
for a in A: a.hide_render=True
s.world.node_tree.nodes['Background'].inputs[1].default_value=0
def lights(name,mats,spots):
    for m,p in mats: lampmat(m,p)
    L=[spot(*a) for a in spots]; go(s,name,n,k,view='Standard')
    for m,p in mats: lampmat(m,0)
    for o in L: bpy.data.objects.remove(o)
lights('front_drl.png',[(drl,9)],[])
lights('front_low.png',[(drl,9),(low,14)],[(q*.68,.66,-2.25,q*.9,0,-5.4,1.0,900,(1,.95,.86)) for q in(-1,1)])
lights('front_high.png',[(high,26)],[(q*.5,.66,-2.3,q*.5,.0,-9,.75,2600,(.95,.97,1)) for q in(-1,1)])
lights('front_fog.png',[(fog,22)],[(q*.72,.41,-2.22,q*1.5,0,-4.6,2.1,70,(1,.84,.58),1) for q in(-1,1)])
lights('front_hazard.png',[(amber,16)],[(q*.86,.70,-1.9,q*1.8,.3,-2.6,2.2,40,(1,.35,.03),1) for q in(-1,1)])
print('OK')
