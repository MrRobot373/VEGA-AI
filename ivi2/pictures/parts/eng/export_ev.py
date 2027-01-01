"""The parts under the bonnet and behind the flap, for the laptop page. usage: export_ev.py pet|ev"""
import sys; car=sys.argv[1]; R_='/gem-work/'; sys.path[:0]=[R_+'eng',R_]; import importlib
src=open(R_+'eng/port.py').read().split("\ndef pose(t)")[0]; sys.argv=['x',car,'none','50','1','2']
import engine_l; sys.modules['engine']=engine_l
exec(src)
E=engine_l; port=[o for o in E.ALL]; lid=[lidedge,lining,stick]; hub=[o for o in port if o.name.startswith('lathe') and abs(abs(o.matrix_world.translation.x)-.85)<.03 and abs(o.matrix_world.translation.z-.33)<.02]
plug=pl if car=='ev' else []; led=ring_ if car=='ev' else []; hollow=[o for o in port if o not in lid+plug+led+hub]
if car=='pet': hollow+=[o for o in bpy.data.objects if o.name.split('.')[0] in('neck','cap','grip','notch','tether')]
bon=cut(body,flood(body,(0,1.6,1.0),.25),'bonnet'); ring=rim(bon); bpy.context.view_layer.update(); inv=bon.matrix_world.inverted(); dn=(inv.to_3x3()@V((0,0,-1))).normalized()
def top(x,y):
    for f_ in(1,.97,.93,.88):
        h=bon.ray_cast(inv@V((x*f_,1.65+(y-1.65)*f_,2)),dn)
        if h[0]: return (bon.matrix_world@h[1]).z
    return .9
from badge import badge
n0=len(E.ALL)
if car=='ev': bay=ev.frunk(ring,top); und=E.under(None,top)
else: bay,und=E.build(ring,top); bay=bay[n0:]
nose=[]; rear_=[]
if car=='ev':
    # the nose needs the grille without the maker's sign
    plain(s); [bpy.data.objects.remove(o) for o in list(bpy.data.objects) if o.name.startswith('badge') or o.name=='b' or o.name.startswith('b.')]; bpy.context.view_layer.update(); dg=bpy.context.evaluated_depsgraph_get()
    def depth(x,z): h=s.ray_cast(dg,V((x,3.4,z)),V((0,-1,0))); return h[1].y if h[0] else 0
    n1=len(E.ALL); ev.nose(s,depth); nose=E.ALL[n1:]; n1=len(E.ALL); ev.exhausts(s); rear_=E.ALL[n1:]
bad=badge(s); bpy.context.view_layer.update(); G={'Bay':bay,'Lid':und,'Badge':bad,'Port':hollow,'PortLid':lid,'Ring':led,'Plug':plug,'Nose':nose,'Rear':rear_,'Hubs':hub}; stay={o for l in G.values() for o in l}
for x in stay: x.hide_render=False
for o in list(bpy.data.objects):
    if o not in stay: bpy.data.objects.remove(o)
def group(name,objs):
    root=bpy.data.objects.new(name,None); s.collection.objects.link(root); by={}; dg=bpy.context.evaluated_depsgraph_get()
    for o in objs:
        me=bpy.data.meshes.new_from_object(o.evaluated_get(dg)); M_=o.matrix_world.copy(); word=o.name.startswith(('word_','label_')) or o.type!='MESH'
        q=bpy.data.objects.new(('word_' if word else 'part_')+o.name,me); s.collection.objects.link(q); q.matrix_world=M_; bpy.data.objects.remove(o)
        if word: q.parent=root; continue
        by.setdefault(me.materials[0].name,[]).append(q)
    for m_,l in by.items():
        bpy.ops.object.select_all(action='DESELECT'); [x.select_set(True) for x in l]; bpy.context.view_layer.objects.active=l[0]
        if len(l)>1: bpy.ops.object.join()
        j=bpy.context.view_layer.objects.active; bpy.ops.object.transform_apply(location=True,rotation=True,scale=True); j.name=name+'_'+m_.replace('E_',''); j.parent=root
for n_,l in G.items(): group(n_,l)
print({n_:len(l) for n_,l in G.items()},'triangles',sum(sum(len(p.vertices)-2 for p in o.data.polygons) for o in bpy.data.objects if o.type=='MESH'),'meshes',sum(o.type=='MESH' for o in bpy.data.objects))
bpy.ops.export_scene.gltf(filepath=R_+f"pushed/laptopcar/models/{'electric' if car=='ev' else 'engine'}.glb",export_format='GLB',export_apply=True,export_image_format='JPEG',export_yup=True,export_texcoords=True,export_normals=True,export_materials='EXPORT',export_animations=False,export_lights=False,export_cameras=False)
