import sys; sys.path.insert(0,'/gem-work'); from lib import *
import mathutils
def inp(n,*names):
    for k in names:
        if k in n.inputs: return n.inputs[k]
def bsdf(m): return next((n for n in m.node_tree.nodes if n.type=='BSDF_PRINCIPLED'),None) if m.use_nodes else None
def unlink(m,i):
    for l in list(m.node_tree.links):
        if l.to_socket==i: m.node_tree.links.remove(l)
def mat(name,color=(0,0,0),rough=.5,metal=0,emit=None,power=0,coat=0,alpha=1,trans=0):
    m=bpy.data.materials.new(name); m.use_nodes=True; b=bsdf(m); c=tuple(color)+(1,)
    b.inputs['Base Color'].default_value=c; b.inputs['Roughness'].default_value=rough; b.inputs['Metallic'].default_value=metal; b.inputs['Alpha'].default_value=alpha
    inp(b,'Coat Weight','Clearcoat').default_value=coat; inp(b,'Transmission Weight','Transmission').default_value=trans
    if emit: inp(b,'Emission Color','Emission').default_value=tuple(emit)+(1,); b.inputs['Emission Strength'].default_value=power
    return m
def hexc(h): h=h.lstrip('#'); f=lambda v:(v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4); return tuple(f(int(h[i:i+2],16)/255) for i in(0,2,4))
def swap(re_,m):
    import re
    for o in bpy.data.objects:
        if o.type!='MESH': continue
        for s in o.material_slots:
            if s.material and re.search(re_,s.material.name): s.material=m
def surfaces():
    import re
    for m in bpy.data.materials:
        b=bsdf(m) if m.use_nodes else None
        if not b: continue
        if re.match('Stitching',m.name): unlink(m,b.inputs['Base Color']); b.inputs['Base Color'].default_value=hexc('#7b8187')+(1,)
        elif re.match('Material_Atlas|Leather',m.name) and 'Taillight' not in m.name:
            i=b.inputs['Base Color']
            if i.is_linked:
                f=i.links[0].from_socket; h=m.node_tree.nodes.new('ShaderNodeHueSaturation'); h.inputs['Saturation'].default_value=0
                m.node_tree.links.new(f,h.inputs['Color']); m.node_tree.links.new(h.outputs['Color'],i)
    paint=mat('paint',hexc('#a9adb1'),.33,.75,coat=1); inp(bsdf(paint),'Coat Roughness','Clearcoat Roughness').default_value=.03; swap('Gris_Franela',paint)
    swap('^Reflector_Orange',mat('amber',(.75,.22,.02),.3))
    for m in bpy.data.materials:      # nothing glows by itself
        b=bsdf(m) if m.use_nodes else None
        if b and m.name.startswith(('Glow','Ambilight','Glass_Red','Material_Atlas')): unlink(m,b.inputs['Emission Strength']); b.inputs['Emission Strength'].default_value=0
def area(s,at,look,w,h,power,color=(1,1,1),name='studio',cam_vis=False):
    l=bpy.data.lights.new(name,'AREA'); l.shape='RECTANGLE'; l.size=w; l.size_y=h; l.energy=power; l.color=color; o=bpy.data.objects.new(name,l); s.collection.objects.link(o); o.location=P(*at); o.rotation_euler=(P(*look)-P(*at)).to_track_quat('-Z','Y').to_euler(); o.visible_camera=cam_vis; return o
def world(s,c,k=1):
    w=bpy.data.worlds.new('w'); s.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=tuple(c)+(1,); w.node_tree.nodes['Background'].inputs[1].default_value=k
def floor(s):
    bpy.ops.mesh.primitive_plane_add(size=60,location=(0,0,0)); o=bpy.context.object; o.name='floor'; m=mat('floor',(.0032,.0036,.004),.36); inp(bsdf(m),'Specular IOR Level','Specular').default_value=.12; o.data.materials.append(m); return o
def go(s,out,samples=64,k=100,exposure=0,view='AgX',alpha=False):
    s.cycles.samples=samples; s.render.resolution_percentage=k; s.view_settings.view_transform=view; s.view_settings.look='None'; s.view_settings.exposure=exposure
    s.render.film_transparent=alpha; s.render.image_settings.file_format='PNG'; s.render.image_settings.color_mode='RGBA' if alpha else 'RGB'; s.render.filepath=S+'shots/'+out; bpy.ops.render.render(write_still=True)
def ray(s,cam_pos,at):
    d=(P(*at)-P(*cam_pos)).normalized(); r=s.ray_cast(bpy.context.evaluated_depsgraph_get(),P(*cam_pos),d); return r
def front(x,y,z):
    """In front of the plane of the new sign."""
    a=math.radians(22); return (y-.675)*math.sin(a)+(-z-2.306)*math.cos(a)>-.012
def plain(s):
    """No plate text and no maker's badge: a blank plate and plain caps, as in the app's other pictures."""
    dg=bpy.context.evaluated_depsgraph_get(); black=mat("cap",(.0022,.0022,.0025),.5); dark=mat('plate',hexc('#1d1f22'),.5)
    bpy.ops.mesh.primitive_plane_add(size=1); o=bpy.context.object; o.scale=(.45,.105,1); o.rotation_euler=(math.radians(90),0,0); o.location=P(0,.447,-2.3835); o.data.materials.append(dark)
    # The maker's sign goes with all its rings: every loose piece that lies wholly around the middle of the grille. Paint and bars stay.
    for n_ in('Object_236','Object_238'):
        o=bpy.data.objects[n_]; m=o.matrix_world; bm=bmesh.new(); bm.from_mesh(o.data); far=lambda v:(lambda c:math.hypot(c.x,c.z-.692) if c.y>2.10 else 9)(m@v.co); pos={}; near=[v for v in bm.verts if far(v)<.16]
        for v in near: pos.setdefault(tuple(round(c,4) for c in v.co),[]).append(v)
        seen=set(); gone=[]
        for v0 in near:
            if v0 in seen: continue
            st=[v0]; seen.add(v0); isle=[]; whole=True
            while st:
                v=st.pop(); isle.append(v); whole=whole and far(v)<.135
                for w in [e.other_vert(v) for e in v.link_edges]+pos.get(tuple(round(c,4) for c in v.co),[]):
                    if w not in seen: seen.add(w); st.append(w)
            if whole: gone+=isle
            print('ISLE',n_,len(isle),'whole' if whole else 'stays','reach %.3f'%max(far(v) for v in isle if far(v)<9),'z %.3f'%min(-(m@v.co).y for v in isle))
        if gone: bmesh.ops.delete(bm,geom=gone,context='VERTS'); bm.to_mesh(o.data)
        bm.free()
    trim(lambda x,y,z: x*x+(y-.692)**2<.085**2 and z<-2.24-.0 and front(x,y,z))
    from badge import badge; badge(s)
def named(p): return [o for o in bpy.data.objects if o.name.startswith(p)]
def tree(o): return [o]+list(o.children_recursive)
def show(objs,on):
    for o in objs: o.hide_render=not on
AXIS=(P(0,.892,-.452)-P(0,0,0)).normalized()
BLADE={'a':(V((-.708,1.060,.990)),V((-.225,1.203,.980))),'b':(V((-.207,1.202,.986)),V((.425,1.150,.990)))}
def blades():
    """The model's blades are thin lines; these are the flat beam blades a car like this has."""
    beam=mat('beam',(.035,.036,.038),.42,.2); rub=mat('rubber',(.008,.008,.008),.7); arm=mat('arm',(.075,.078,.082),.3,.6)
    for n,(p,q) in BLADE.items():
        root=named('P_wipers_1_'+n)[0]
        for x in tree(root):
            if x.type=='MESH': x.data.materials.clear(); x.data.materials.append(arm)
        d=(q-p); up=AXIS.copy(); side=up.cross(d).normalized(); up=d.cross(side).normalized() if d.cross(side).dot(up)>0 else -d.cross(side).normalized()
        rot=Matrix((d.normalized(),side,up)).transposed().to_4x4()
        for (w,h,lift,m) in ((.019,.009,.012,beam),(.006,.012,.002,rub)):
            bpy.ops.mesh.primitive_cube_add(size=1); o=bpy.context.object; o.name=f'blade_{n}'; b=o.modifiers.new('b','BEVEL'); b.width=.0035; b.segments=3
            o.matrix_world=Matrix.Translation((p+q)/2+up*lift)@rot@Matrix.Diagonal((d.length,w,h,1)); o.data.materials.append(m)
            bpy.context.view_layer.update(); mw=o.matrix_world.copy(); o.parent=root; o.matrix_world=mw
def turn(n,a):
    o=named('P_wipers_1_'+n)[0]; m=o.get('m0'); 
    if m is None: o['m0']=[c for r in o.matrix_world for c in r]; m=o['m0']
    m=Matrix([m[i:i+4] for i in range(0,16,4)]); o.matrix_world=Matrix.Translation(m.translation)@Matrix.Rotation(a,4,AXIS)@Matrix.Translation(-m.translation)@m
def glass(name,color,alpha,spec=0,rough=0):
    """Clear and calm: darkens what is behind it, without the studio lamps' mirror images."""
    m=bpy.data.materials.new('g_'+name); m.use_nodes=True; t=m.node_tree; t.nodes.clear(); o=t.nodes.new('ShaderNodeOutputMaterial'); mx=t.nodes.new('ShaderNodeMixShader'); mx.inputs[0].default_value=alpha
    tr=t.nodes.new('ShaderNodeBsdfTransparent'); d=t.nodes.new('ShaderNodeBsdfDiffuse'); d.inputs[0].default_value=tuple(color)+(1,); t.links.new(tr.outputs[0],mx.inputs[1]); t.links.new(d.outputs[0],mx.inputs[2]); t.links.new(mx.outputs[0],o.inputs[0])
    q=bpy.data.objects[name]; q.data.materials.clear(); q.data.materials.append(m)
import bmesh
def trim(which,skip=()):
    """Deletes the faces whose middle (model space x,y,z; -z front) satisfies [which]."""
    n=0
    for o in list(bpy.data.objects):
        if o.type!='MESH' or o.name in skip or o.hide_render: continue
        m=o.matrix_world; bm=bmesh.new(); bm.from_mesh(o.data); d=[]
        for f in bm.faces:
            c=m@f.calc_center_median()
            if which(c.x,c.z,-c.y): d.append(f)
        if d: bmesh.ops.delete(bm,geom=d,context='FACES'); bm.to_mesh(o.data); n+=len(d)
        bm.free()
    return n
def lift(which,name,only=None,skip=()):
    """Takes faces out into objects of their own; returns their names."""
    out=[]
    for o in list(bpy.data.objects):
        if o.type!='MESH' or o.hide_render or o.name in skip or (only is not None and o.name not in only): continue
        m=o.matrix_world; idx={f.index for f in o.data.polygons if which(*(lambda c:(c.x,c.z,-c.y))(m@f.center))}
        if not idx: continue
        n=o.copy(); n.data=o.data.copy(); n.name=name; bpy.context.scene.collection.objects.link(n); n.matrix_world=m
        for x,keep in((n,True),(o,False)):
            bm=bmesh.new(); bm.from_mesh(x.data); bm.faces.ensure_lookup_table(); bmesh.ops.delete(bm,geom=[f for f in bm.faces if (f.index in idx)!=keep],context='FACES'); bm.to_mesh(x.data); bm.free()
        out.append(n.name)
    return out
