import sys,json; sys.path.insert(0,'/gem-work'); from scene import *
from bpy_extras.object_utils import world_to_camera_view as wv
import numpy as np
what=sys.argv[1]; k=int(sys.argv[2]); only_=[int(x) for x in sys.argv[3].split(',')] if len(sys.argv)>3 else None
n=96 if k==100 else 20
s=load(); surfaces(); s.render.threads=int(sys.argv[4]) if len(sys.argv)>4 else 2
def cut(o,ids,name,layer=True):
    """Takes the faces [ids] out of o into an object of their own."""
    q=o.copy(); q.data=o.data.copy(); q.name=name; bpy.context.scene.collection.objects.link(q); q.matrix_world=o.matrix_world.copy()
    for x,keep in((q,True),(o,False)):
        bm=bmesh.new(); bm.from_mesh(x.data); bm.faces.ensure_lookup_table(); bmesh.ops.delete(bm,geom=[f for f in bm.faces if (f.index in ids)!=keep],context='FACES'); bm.to_mesh(x.data); bm.free()
    return q
def flood(o,p,ang):
    m=o.matrix_world; bm=bmesh.new(); bm.from_mesh(o.data); L=bm.faces.layers.int.new('was')
    bm.faces.ensure_lookup_table()
    for f in bm.faces: f[L]=f.index
    bmesh.ops.remove_doubles(bm,verts=bm.verts,dist=1e-5); bm.normal_update(); bm.faces.ensure_lookup_table(); f=min(bm.faces,key=lambda f:(m@f.calc_center_median()-V(p)).length); seen={f}; st=[f]
    while st:
        f=st.pop()
        for e in f.edges:
            if len(e.link_faces)!=2: continue
            g=e.link_faces[0] if e.link_faces[1] is f else e.link_faces[1]
            if g in seen or f.normal.angle(g.normal,9)>ang: continue
            seen.add(g); st.append(g)
    r={f[L] for f in seen}; bm.free(); return r
def rim(o):
    """The panel's outline as one ring of points, in order."""
    m=o.matrix_world; bm=bmesh.new(); bm.from_mesh(o.data); bmesh.ops.remove_doubles(bm,verts=bm.verts,dist=1e-5); E=[e for e in bm.edges if len(e.link_faces)==1]; nb={}
    for e in E: a,b=e.verts; nb.setdefault(a,[]).append(b); nb.setdefault(b,[]).append(a)
    best=[]; left=set(nb)
    while left:
        a=next(iter(left)); ring=[a]; left.discard(a); 
        while True:
            c=next((x for x in nb[ring[-1]] if x in left),None)
            if c is None: break
            ring.append(c); left.discard(c)
        if len(ring)>len(best): best=ring
    r=[m@v.co for v in best]; bm.free(); return r
def tub(ring,rings,material,name):
    """Walls going down from the outline through [rings] (functions of a point), closed at the end."""
    me=bpy.data.meshes.new(name); vs=[]; fs=[]; n_=len(ring)
    for f in rings: vs+=[f(p) for p in ring]
    for r in range(len(rings)-1):
        for i in range(n_): a=r*n_+i; b=r*n_+(i+1)%n_; fs.append((a,b,b+n_,a+n_))
    fs.append(tuple((len(rings)-1)*n_+i for i in range(n_))); me.from_pydata(vs,[],fs); o=bpy.data.objects.new(name,me); s.collection.objects.link(o); o.data.materials.append(material); return o
def box(name,at,size,m,bevel=.012,rot=(0,0,0),seg=4):
    bpy.ops.mesh.primitive_cube_add(size=1,location=at); o=bpy.context.object; o.name=name; o.scale=size; o.rotation_euler=rot; bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    if bevel: b=o.modifiers.new('b','BEVEL'); b.width=bevel; b.segments=seg; b.limit_method='ANGLE'
    bpy.ops.object.shade_smooth(); o.data.materials.append(m); return o
def cyl(name,at,r,d,m,rot=(0,0,0),bevel=.004,v=48):
    bpy.ops.mesh.primitive_cylinder_add(radius=r,depth=d,vertices=v,location=at,rotation=rot); o=bpy.context.object; o.name=name; b=o.modifiers.new('b','BEVEL'); b.width=bevel; b.segments=3; b.limit_method='ANGLE'; bpy.ops.object.shade_smooth(); o.data.materials.append(m); return o
def hose(name,pts,r,m):
    c=bpy.data.curves.new(name,'CURVE'); c.dimensions='3D'; c.bevel_depth=r; c.bevel_resolution=6; sp=c.splines.new('BEZIER'); sp.bezier_points.add(len(pts)-1)
    for b,p in zip(sp.bezier_points,pts): b.co=p; b.handle_left_type=b.handle_right_type='AUTO'
    o=bpy.data.objects.new(name,c); s.collection.objects.link(o); c.materials.append(m); return o
def between(o,a,b,r):
    d=b-a; o.matrix_world=Matrix.Translation((a+b)/2)@d.to_track_quat('Z','Y').to_matrix().to_4x4()@Matrix.Diagonal((r,r,d.length,1))
def swing(objs,hinge,axis,a):
    for o in objs:
        m=o.get('m0')
        if m is None: o['m0']=[c for r in o.matrix_world for c in r]; m=o['m0']
        m=Matrix([m[i:i+4] for i in range(0,16,4)]); o.matrix_world=Matrix.Translation(hinge)@Matrix.Rotation(a,4,axis)@Matrix.Translation(-hinge)@m
def lined(o,thick,liner,inset,drop,off):
    """A panel with a real edge, and its inner side in another material."""
    q=o.copy(); q.data=o.data.copy(); q.name=o.name+'_in'; s.collection.objects.link(q); q.data.materials.clear(); q.data.materials.append(liner); q.matrix_world=o.matrix_world.copy()
    P_=[o.matrix_world@V(c) for c in o.bound_box]; mid=sum(P_,V((0,0,0)))/8; q.matrix_world=Matrix.Translation(mid+V(drop))@Matrix.Diagonal((*inset,1))@Matrix.Translation(-mid)@q.matrix_world
    d=o.modifiers.new('s','SOLIDIFY'); d.thickness=thick; d.offset=off; return q
def studio(kind):
    if kind=='out':
        world(s,(.02,.021,.023),.5); floor(s); bpy.context.view_layer.update(); plain(s); blades(); glass('Object_304',(.010,.013,.016),.6,.05)
        for x in('Object_98','Object_302'): bpy.data.objects[x].hide_render=True; bpy.data.objects[x].hide_viewport=True
def frames(name,count,crop,pose):
    """The whole picture with everything shut, then the part of it where something moves, step by step."""
    s.render.resolution_x=1280; s.render.resolution_y=720; x0,y0,x1,y1=crop; todo=only_ if only_ is not None else range(0,count+1)
    for i in todo:
        pose(i/count); full=i==0; s.render.use_border=not full; s.render.use_crop_to_border=True
        s.render.border_min_x=x0/1280; s.render.border_max_x=x1/1280; s.render.border_min_y=1-y1/720; s.render.border_max_y=1-y0/720
        go(s,f'n_{name}_{i}.png',n*2 if full and k==100 else n,k,view='AgX')
    s.render.use_border=False
def caps():
    m=mat('hubcap',(.006,.006,.0065),.45)
    for q in(-1,1):
        for y in(-1.36,1.36): cyl('hub',(q*(.8585 if y<0 else .8615),y,.33),.034,.008,m,(0,math.radians(90),0),.002)
    n_=V((0,-.7413,.6712)); o=cyl('horn',V((.36,.4315,.8103))+n_*.003,.047,.010,m,bevel=.003,v=64); o.rotation_euler=n_.to_track_quat('Z','Y').to_euler()
caps()
body=bpy.data.objects['Object_236']; ease=lambda t: t
dark=mat('bay',(.010,.0105,.011),.62); plast=mat('plast',(.017,.018,.019),.42); satin=mat('satin',(.028,.029,.031),.30); steel=mat('steel',(.42,.43,.45),.28,1); rubber=mat('hose',(.012,.012,.012),.55); felt=mat('felt',(.02,.02,.021),.95)
if what=='bonnet':
    studio('out'); bon=cut(body,flood(body,(0,1.6,1.0),.25),'bonnet'); ring=rim(bon); mid=V((0,1.62,0))
    f=lambda sx,sy,z: (lambda p: V((p.x*sx,mid.y+(p.y-mid.y)*sy,z if z is not None else p.z-.004)))
    tub(ring,[f(1,1,None),lambda p:V((p.x*.985,mid.y+(p.y-mid.y)*.985,p.z-.045)),f(.955,.965,.70),f(.90,.95,.42)],dark,'bay')
    # what stands in it: plain parts, no maker's names
    c=box('cover',(.0,1.66,.775),(.66,.46,.13),satin,.035)
    for i in range(5): box('rib',(-.20+i*.10,1.66,.842),(.022,.34,.012),plast,.005)
    box('line',(.0,1.462,.838),(.50,.012,.012),steel,.003); cyl('oil',(.235,1.52,.846),.030,.030,plast); cyl('oil2',(.235,1.52,.863),.012,.012,mat('yellow',hexc('#d8a21c'),.4))
    box('airbox',(.50,1.80,.755),(.27,.30,.15),plast,.022); box('airlid',(.50,1.80,.835),(.25,.28,.022),satin,.010); hose('duct',[V((.42,1.70,.80)),V((.34,1.50,.80)),V((.18,1.40,.79))],.040,plast); hose('duct2',[V((.52,1.94,.76)),V((.40,2.03,.75)),V((.18,2.06,.74))],.035,plast)
    box('battery',(-.50,1.78,.745),(.25,.19,.18),mat('case',(.02,.02,.022),.5),.010); box('batlid',(-.50,1.78,.840),(.235,.175,.012),mat('label',hexc('#aeb3b8'),.5),.004); cyl('plus',(-.585,1.84,.856),.018,.030,mat('red',hexc('#b3241c'),.35)); cyl('minus',(-.415,1.84,.853),.014,.024,steel)
    box('fuses',(-.52,1.50,.80),(.17,.24,.10),plast,.014); box('fuselid',(-.52,1.50,.853),(.155,.225,.014),satin,.006)
    tank=mat('tank',hexc('#d9d4cc'),.25); box('coolant',(.555,1.46,.79),(.15,.17,.13),tank,.045,seg=6); cyl('coolcap',(.555,1.46,.872),.032,.034,mat('capb',(.015,.015,.016),.45))
    cyl('washer',(-.60,2.00,.775),.034,.030,mat('blue',hexc('#2a63c9'),.35)); cyl('brake',(.40,1.255,.885),.030,.036,mat('yel',hexc('#d8a21c'),.38)); box('brakebox',(.40,1.255,.845),(.10,.09,.06),tank,.016)
    for q in(-1,1):
        cyl('tower',(q*.565,1.285,.84),.088,.07,mat('t'+str(q),(.05,.052,.055),.45,.4)); cyl('towercap',(q*.565,1.285,.882),.036,.020,steel)
        for j in range(3): a=j*2.094; cyl('nut',(q*.565+.062*math.cos(a),1.285+.062*math.sin(a),.880),.009,.016,steel,v=6,bevel=.001)
    hose('h1',[V((-.20,2.07,.72)),V((-.30,1.95,.76)),V((-.36,1.80,.77)),V((-.30,1.66,.76))],.021,rubber); hose('h2',[V((.55,1.40,.80)),V((.44,1.36,.80)),V((.34,1.45,.78)),V((.30,1.58,.76))],.017,rubber); hose('h3',[V((-.52,1.38,.83)),V((-.34,1.32,.83)),V((-.10,1.36,.82)),V((.10,1.38,.80))],.012,rubber)
    hose('w1',[V((-.585,1.84,.87)),V((-.52,1.70,.885)),V((-.50,1.60,.86))],.009,mat('redw',hexc('#8e1d17'),.5))
    box('slam',(0,2.085,.748),(.92,.055,.035),plast,.010); box('latch',(0,2.085,.772),(.07,.05,.03),steel,.006); box('cowl',(0,1.165,.895),(1.16,.075,.05),plast,.016)
    for i in range(24): box('slot',(-.52+i*.0452,1.165,.922),(.020,.05,.004),dark,0)
    pad=lined(bon,.010,felt,(.90,.86,1),(0,-.01,-.020),-1); hinge=V((0,1.085,.985)); struts=[]
    for q in(-1,1): 
        for m_,r in((plast,.011),(steel,.006)): bpy.ops.mesh.primitive_cylinder_add(radius=1,depth=1,vertices=24); o=bpy.context.object; o.data.materials.append(m_); struts.append((o,q,r))
    A=[area(s,(3.6,5.2,.3),(0,.5,0),1.6,10,760),area(s,(-3.8,5,0),(0,.5,0),1,10,430),area(s,(0,4.6,-6),(0,.5,0),7,1.2,420),area(s,(0,4.2,7),(0,.5,0),6,1.6,250),area(s,(9,1.9,-5),(0,.5,0),6,2.5,300)]
    A[3].visible_glossy=False; A[4].visible_glossy=False
    c=cam(s,(2.75,2.35,-5.0),(.05,.86,-1.30),25,shift=.222)
    def pose(t):
        a=math.radians(56)*t; swing([bon,pad],hinge,'X',a); R=Matrix.Translation(hinge)@Matrix.Rotation(a,4,'X')@Matrix.Translation(-hinge)
        for o,q,r in struts:
            lo=V((q*.665,1.42,.845)); hi=R@V((q*.640,1.86,.872)); d=(hi-lo).normalized(); between(o,lo,lo+d*.26 if r>.01 else hi,r); o.hide_render=t==0
    frames('bonnet',10,(150,0,880,560),pose)
elif what=='flap':
    studio('out'); poly=[(205,250),(235,190),(275,125),(310,90),(370,70),(700,60),(750,68),(788,90),(795,120),(760,190),(705,290),(668,325),(610,338),(300,348),(245,340),(215,305),(207,280)]
    poly=[(-1.35+(500-x)*.0005,.90+(300-y)*.0005) for x,y in poly]
    def inside(y,z):
        r=False; j=len(poly)-1
        for i in range(len(poly)):
            (a,b),(c_,d)=poly[i],poly[j]
            if (b>z)!=(d>z) and y<(c_-a)*(z-b)/(d-b)+a: r=not r
            j=i
        return r
    m=body.matrix_world; ids={f.index for f in body.data.polygons if (lambda c:c.x<-.7 and inside(c.y,c.z))(m@f.center)}; fl=cut(body,ids,'flap'); ring=rim(fl); print('flap',len(ids),len(ring)); mid=sum(ring,V((0,0,0)))/len(ring)
    f=lambda k_,d:(lambda p: V((p.x+d,mid.y+(p.y-mid.y)*k_,mid.z+(p.z-mid.z)*k_)))
    lip=mat('lip',(.10,.105,.11),.35,.6,coat=.6); tub(ring,[f(1,.001),f(.985,.012),f(.93,.022),f(.90,.10)],lip,'pocket'); 
    pk=tub(ring,[f(.925,.0215),f(.86,.055),f(.80,.095)],plast,'pocket2')
    x=mid.x+.062; cyl('neck',(x+.02,mid.y-.015,mid.z),.052,.05,rubber,(0,math.radians(90),0)); cap=cyl('cap',(x-.016,mid.y-.015,mid.z),.044,.034,satin,(0,math.radians(90),0),.006); box('grip',(x-.040,mid.y-.015,mid.z),(.024,.074,.016),satin,.006)
    for j in range(20): a=j*math.pi/10; box('notch',(x-.016,mid.y-.015+.044*math.cos(a),mid.z+.044*math.sin(a)),(.026,.004,.004),plast,.001,rot=(a,0,0))
    hose('tether',[V((x-.012,mid.y-.055,mid.z-.02)),V((x-.02,mid.y-.095,mid.z-.045)),V((x+.01,mid.y-.105,mid.z-.02))],.0035,rubber)
    pad=lined(fl,.006,plast,(1,.90,.84),(.010,0,0),-1); hinge=V((mid.x-.006,-1.206,mid.z)); arm=box('arm',(mid.x+.028,-1.245,mid.z-.01),(.05,.06,.022),plast,.006)
    A=[area(s,(-3.8,5.0,1.2),(0,.6,.8),1.4,9,620),area(s,(3.8,5,0),(0,.5,0),1,10,300),area(s,(-6,1.8,5.5),(-.6,.7,1.2),4,2.2,330),area(s,(0,4.6,6.5),(0,.6,1),6,1.4,260),area(s,(-2.0,1.25,2.6),(-.85,.94,1.35),.5,.4,9)]
    A[3].visible_glossy=False; A[1].visible_glossy=False
    c=cam(s,(-3.7,1.62,3.7),(-.80,.86,1.12),17.5,shift=.225)
    def pose(t): swing([fl,pad,arm],hinge,'Z',-math.radians(104)*t)
    frames('flap',10,tuple(int(v) for v in (sys.argv[5].split(',') if len(sys.argv)>5 else (0,0,1280,720))),pose)
elif what=='glove':
    world(s,(.05,.053,.058),1); bpy.context.view_layer.update(); X0,X1,Z0,Z1=-.654,-.2176,.624,.8155
    D=[o for o in bpy.data.objects if o.type=='MESH' and o.parent and o.parent.name.startswith('Int#')]
    for o in D:
        mi=o.matrix_world.inverted(); bm=bmesh.new(); bm.from_mesh(o.data)
        near=lambda f:(lambda c: X0-.3<c.x<X1+.3 and .3<c.y<.95 and Z0-.2<c.z<Z1+.2)(o.matrix_world@f.calc_center_median())
        for co,no in((V((X0,0,0)),V((1,0,0))),(V((X1,0,0)),V((1,0,0))),(V((0,0,Z0)),V((0,0,1))),(V((0,0,Z1)),V((0,0,1)))):
            F=[f for f in bm.faces if near(f)]; G=list({v for f in F for v in f.verts})+list({e for f in F for e in f.edges})+F
            if F: bmesh.ops.bisect_plane(bm,geom=G,plane_co=mi@co,plane_no=(mi.to_3x3()@no).normalized(),dist=1e-6)
        bm.to_mesh(o.data); bm.free()
    main=bpy.data.objects['Object_32']; m=main.matrix_world; ids={f.index for f in main.data.polygons if (lambda c: X0<c.x<X1 and Z0<c.z<Z1 and .45<c.y<.80)(m@f.center)}; lid=cut(main,ids,'lid')
    ys=[(lid.matrix_world@v.co).y for v in lid.data.vertices]; print('lid',len(ids),min(ys),max(ys)); rest=[bpy.data.objects[x] for x in lift(lambda x,y,z: X0<x<X1 and Z0<y<Z1 and min(ys)-.05<-z<max(ys)+.05,'lidpart',only={o.name for o in D}-{'lid'})]
    print('with it',[(o.name,o.data.materials[0].name[:20],len(o.data.polygons)) for o in rest])
    ring=rim(lid); mid=sum(ring,V((0,0,0)))/len(ring); f=lambda k_,d:(lambda p: V((mid.x+(p.x-mid.x)*k_,p.y+d,mid.z+(p.z-mid.z)*k_)))
    flock=mat('flock',(.045,.047,.05),.9); tub(ring,[f(1,.002),f(.97,.012),f(.955,.03),f(.94,.27)],flock,'inside')
    low=max((lid.matrix_world@v.co).y for v in lid.data.vertices if (lid.matrix_world@v.co).z<Z0+.006); yb=low+.10; f0=Z0+.012
    pap=mat('pages',hexc('#cfcdc6'),.8); R=math.radians
    box('book',(-.53,yb+.01,f0+.016),(.18,.14,.022),mat('book',hexc('#1c3a5c'),.5),.004,rot=(0,0,R(6))); box('pages',(-.531,yb+.006,f0+.016),(.176,.139,.015),pap,.001,rot=(0,0,R(6))); box('paper',(-.33,yb+.02,f0+.012),(.15,.12,.003),pap,0,rot=(0,0,R(-14))); cyl('torch',(-.32,yb-.02,f0+.030),.015,.14,steel,(0,R(90),R(12))); cyl('torch2',(-.262,yb-.008,f0+.030),.019,.03,plast,(0,R(90),R(12)))
    lamp=mat('lamp',(.9,.9,.9),.4,emit=(1,.93,.82),power=0); ly=min(ys)+.10; box('lamp',(-.436,ly,Z1-.006),(.08,.03,.008),lamp,.003); la=area(s,(-.436,Z1-.014,-ly),(-.436,Z0,-(yb+.02)),.12,.05,0,(1,.92,.80)); la.visible_camera=False
    pad=lined(lid,.012,flock,(.93,1,.90),(0,.020,0),-1); hinge=V((0,low+.004,Z0+.002)); side=[]
    area(s,(-.1,1.30,.05),(-.4,.7,-.7),.9,.5,11); area(s,(-2.4,1.6,-.4),(-.4,.7,-.6),1.2,1.0,70); area(s,(.5,1.28,.3),(-.1,.7,-.7),.6,.4,8); area(s,(-.42,1.02,.12),(-.44,.70,-.70),.35,.2,2.6)
    for r in named('P_back_Passenger'): show(tree(r),False)
    c=cam(s,(-.33,1.02,.27),(-.435,.665,-.68),41,shift=.235)
    def pose(t): swing([lid,pad]+rest+side,hinge,'X',math.radians(50)*t); la.data.energy=1.7*min(1,t*2.2); bsdf(lamp).inputs['Emission Strength'].default_value=9*min(1,t*2.2)
    frames('glove',10,tuple(int(v) for v in (sys.argv[5].split(',') if len(sys.argv)>5 else (0,0,1280,720))),pose)
elif what=='belts':
    world(s,(.05,.053,.058),1); floor(s); bpy.context.view_layer.update()
    for r in named('P_roof'): show(tree(r),False)
    def up(o): return [o]+([] if o.parent is None else up(o.parent))
    for o in [o for o in bpy.data.objects if o.type=='MESH' and o.name!='floor']:
        N=' '.join(q.name for q in up(o))
        if 'P_seat' in N or 'SW#' in N: continue
        h=1.0 if 'Ext' in N or 'P_window' in N or 'P_door' in N or 'P_mirrors' in N or 'P_wipers' in N or o.name in('Object_304','Object_98','Object_302','Object_300','Object_96') else 1.235
        mi=o.matrix_world.inverted(); bm=bmesh.new(); bm.from_mesh(o.data); bmesh.ops.bisect_plane(bm,geom=list(bm.verts)+list(bm.edges)+list(bm.faces),plane_co=mi@V((0,0,h)),plane_no=(o.matrix_world.to_3x3().transposed()@V((0,0,1))).normalized(),clear_outer=True); bm.to_mesh(o.data); bm.free()
    area(s,(1.8,3.8,-1.2),(0,.6,0),1.6,1.6,170); area(s,(-1.8,3.6,1.0),(0,.6,.2),1.4,1.8,140); area(s,(0,3.8,2.6),(0,.6,.4),2,1,80)
    c=cam(s,(0,5.4,1.55),(0,.62,.20),24.5,shift=.262); bpy.context.view_layer.update()
    go(s,'n_belts_0.png',n*2,k)
    def px(p): v=wv(s,c,V(p)); return [round(v.x*1280,1),round((1-v.y)*720,1)]
    dg=bpy.context.evaluated_depsgraph_get()
    def on(x,y,up=1.22,lift_=.012):
        h=s.ray_cast(dg,V((x,y,up)),V((0,0,-1))); return V((x,y,h[1].z+lift_)) if h[0] else V((x,y,.6))
    B={}
    for i,(cx,q,yb,yf) in enumerate(((.36,1,-.17,.16),(-.36,-1,-.17,.16),(-.36,-1,-.86,-.55),(0,1,-.86,-.55),(.36,1,-.86,-.55))):
        # from the pillar over the outer shoulder, across the chest to the buckle, and over the lap
        a=[(cx+q*.215,yb-.05),(cx+q*.13,yb+.02),(cx+q*.03,yb+.08),(cx-q*.10,yb+.16),(cx-q*.19,yb+.21)]; b=[(cx-q*.19,yb+.21),(cx-q*.05,yb+.27),(cx+q*.08,yb+.27),(cx+q*.20,yb+.20)]
        B[i]={'sash':[px(on(*p)) for p in a],'lap':[px(on(*p)) for p in b],'mid':px(on(cx,yb+.15)),'head':px(on(cx,yb-.02))}
    json.dump(B,open(S+'shots/belts.json','w')); print(json.dumps(B))
    # which part of the picture is which seat
    m=bpy.data.materials.new('who'); m.use_nodes=True; t=m.node_tree; t.nodes.clear(); o=t.nodes.new('ShaderNodeOutputMaterial'); e=t.nodes.new('ShaderNodeEmission'); g=t.nodes.new('ShaderNodeNewGeometry'); t.links.new(g.outputs['Position'],e.inputs[0]); mp=t.nodes.new('ShaderNodeVectorMath'); mp.operation='MULTIPLY_ADD'; mp.inputs[1].default_value=(.25,.25,.25); mp.inputs[2].default_value=(.5,.5,.25); t.links.new(g.outputs['Position'],mp.inputs[0]); t.links.new(mp.outputs[0],e.inputs[0]); t.links.new(e.outputs[0],o.inputs[0])
    s.view_layers[0].material_override=m; s.world.node_tree.nodes['Background'].inputs[1].default_value=0; s.cycles.use_denoising=False; s.view_settings.view_transform='Raw'; s.cycles.samples=16; s.render.resolution_percentage=100; s.render.image_settings.color_depth='16'; s.render.filepath=S+'shots/n_belts_pos.png'; s.display_settings.display_device='sRGB'; bpy.ops.render.render(write_still=True)
elif what=='mirrors':
    # the same picture as front.py, with only the mirrors turning
    studio('out'); ids=[r for r in named('P_mirrors_1')]
    A=[area(s,(3.6,5.2,.3),(0,.5,0),1.6,10,760),area(s,(-3.8,5,0),(0,.5,0),1,10,430),area(s,(0,4.6,-6),(0,.5,0),7,1.2,330),area(s,(0,4.2,7),(0,.5,0),6,1.6,250),area(s,(9,1.9,-5),(0,.5,0),6,2.5,300)]
    cam(s,(2.9,1.3,-6.2),(0,.5,-1),25,shift=.236)
    def pose(t):
        for r in ids: q=1 if r.matrix_world.translation.x>0 or r.get('q')==1 else -1; r['q']=q; swing([r],V((q*.80,.80,1.0)),'Z',-q*math.radians(66)*t)
    who=sys.argv[5]; frames('mir'+who,8,(140,186,268,262) if who=='D' else (590,176,680,236),pose)
print('OK')
