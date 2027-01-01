"""The sign on the grille: a ring with the car's own letters, instead of the maker's."""
from scene import *
def badge(s,at=(0,.675,-2.306),r=.0745,tilt=22):
    fnt='/gem-work/pushed/ivi2/src/main/res/font/geist_medium.ttf'; chrome=mat('b_chrome',hexc('#d5d8da'),.14,1); silver=mat('b_letters',hexc('#dcdfe1'),.32,.25); face=mat('b_face',(.004,.0045,.005),.18,coat=1); R=Matrix.Translation(P(*at))@Matrix.Rotation(math.radians(-90+tilt),4,'X')@Matrix.Rotation(math.pi,4,'Z'); out=[]
    def lathe(prof,m,seg=96):
        n=len(prof); vs=[(a*math.cos(2*math.pi*i/seg),a*math.sin(2*math.pi*i/seg),z) for i in range(seg) for a,z in prof]; fs=[(i*n+k,((i+1)%seg)*n+k,((i+1)%seg)*n+k+1,i*n+k+1) for i in range(seg) for k in range(n-1)]; me=bpy.data.meshes.new('badge'); me.from_pydata(vs,[],fs); o=bpy.data.objects.new('badge',me); s.collection.objects.link(o); me.materials.append(m)
        b=bmesh.new(); b.from_mesh(me); bmesh.ops.remove_doubles(b,verts=b.verts,dist=1e-6); bmesh.ops.recalc_face_normals(b,faces=b.faces); b.to_mesh(me); b.free(); [setattr(p,'use_smooth',True) for p in me.polygons]; me.set_sharp_from_angle(angle=math.radians(35)); o.matrix_world=R; out.append(o)
    lathe([(r*1.42,-.012),(r*1.42,-.002),(r*1.36,.000),(0,.000)],face); lathe([(r*1.12,-.002),(r*1.12,.006),(r*1.08,.0095),(r*.99,.0095),(r*.95,.006),(r*.95,.0)],chrome); lathe([(r*.955,.001),(r*.6,.0022),(0,.003)],face)
    c=bpy.data.curves.new('b','FONT'); c.body='GMS'; c.font=bpy.data.fonts.load(fnt); c.size=r*.72; c.extrude=.0016; c.bevel_depth=.0005; c.align_x='CENTER'; c.align_y='CENTER'; c.space_character=1.1; o=bpy.data.objects.new('b',c); s.collection.objects.link(o); c.materials.append(silver); o.matrix_world=R@Matrix.Translation((0,0,.0042)); out.append(o); return out
