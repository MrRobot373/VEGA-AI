import sys; sys.path.insert(0,'/gem-work/eng'); view=sys.argv[1]; k_=sys.argv[2]; out=sys.argv[3]; A_=sys.argv[:]; sys.argv=['x','none',k_,'0',sys.argv[4] if len(sys.argv)>4 else '4']
exec(open('/gem-work/new.py').read().split("if what=='bonnet':")[0]); import engine
studio('out'); bon=cut(body,flood(body,(0,1.6,1.0),.25),'bonnet'); ring=rim(bon); bpy.context.view_layer.update(); inv=bon.matrix_world.inverted(); dn=(inv.to_3x3()@V((0,0,-1))).normalized()
def top(x,y):
    for f in(1,.97,.93,.88):
        h=bon.ray_cast(inv@V((x*f,1.65+(y-1.65)*f,2)),dn)
        if h[0]: return (bon.matrix_world@h[1]).z
    return .9
# what the model has under its bonnet goes: this takes its place
import re
poly_=[(p.x,p.y) for p in ring]
def within(x,y):
    r=False; j=len(poly_)-1
    for i in range(len(poly_)):
        (a_,b_),(c_,d_)=poly_[i],poly_[j]
        if (b_>y)!=(d_>y) and x<(c_-a_)*(y-b_)/(d_-b_)+a_: r=not r
        j=i
    return r
what_={}
for o in list(bpy.data.objects):
    if o.type!='MESH' or o.name=='bonnet' or o.hide_render or re.search('Tires|Glass|Glow|Chrome',o.data.materials[0].name if o.data.materials else '') or o.name in('Object_192','Object_197','Object_236'): continue
    m_=o.matrix_world; bm=bmesh.new(); bm.from_mesh(o.data); d_=[f for f in bm.faces if (lambda c: .45<c.z<1.02 and 1.05<c.y<2.24 and within(c.x,c.y))(m_@f.calc_center_median())]
    if d_: what_[o.name]=(len(d_),o.data.materials[0].name[:20] if o.data.materials else ''); bmesh.ops.delete(bm,geom=d_,context='FACES'); bm.to_mesh(o.data)
    bm.free()
print('cleared',what_)
if '--ev' in A_:
    import ev; ev.materials(); bay=ev.frunk(ring,top); und=engine.under(None,top); n0=len(engine.ALL); dg=bpy.context.evaluated_depsgraph_get()
    def depth(x,z):
        y=3.4
        for _ in range(12):
            h=s.ray_cast(dg,V((x,y,z)),V((0,-1,0)))
            if not h[0]: return 0
            if not(h[4].name.startswith('badge') or h[4].name=='b' or h[4].name.startswith('b.')): return h[1].y
            y=h[1].y-.0004
        return 0
    ev.nose(s,depth)
else: bay,und=engine.build(ring,top)
import ev as ev_
if '--ev' not in A_: engine.M('capblack','#0c0d0e',.30,.2,coat=.5)
ev_.hubs(s); print('parts',len(bay),len(und),'faces',sum(len(o.data.polygons) for o in bay+und))
if view=='check':
    bpy.context.view_layer.update(); bad={}
    for o in bay:
        for v in list(o.data.vertices)[::3]:
            p=o.matrix_world@v.co; h=bon.ray_cast(inv@V((p.x,p.y,2)),dn)
            if h[0]:
                g=(bon.matrix_world@h[1]).z-p.z
                if g<.004: q=bad.setdefault(o.name.split('.')[0],[0,1,None]); q[0]+=1; (q.__setitem__(1,round(g,3)),q.__setitem__(2,[round(c,2) for c in p])) if g<q[1] else None
    print('through the bonnet',bad); sys.exit()
A=[area(s,(3.6,5.2,.3),(0,.5,0),1.6,10,760),area(s,(-3.8,5,0),(0,.5,0),1,10,430),area(s,(0,4.6,-6),(0,.5,0),7,1.2,420),area(s,(0,4.2,7),(0,.5,0),6,1.6,250),area(s,(9,1.9,-5),(0,.5,0),6,2.5,300)]
A[3].visible_glossy=False; A[4].visible_glossy=False; ANGLE=54
hinge=V((0,1.10,.995))
struts=[]
for q in(-1,1):
    for m_,r_ in((engine.m('gloss'),.0095),(engine.m('chrome'),.0050)):
        bpy.ops.mesh.primitive_cylinder_add(radius=1,depth=1,vertices=32); o=bpy.context.object; o.data.materials.append(m_); [setattr(p_,'use_smooth',True) for p_ in o.data.polygons]; struts.append((o,q,r_))
    for at_,r_ in(((q*.678,1.555,.872),.012),): engine.cyl(at_,r_,.014,'zinc',(0,90,0),24)
def lid(a):
    a=math.radians(a); swing([bon]+und,hinge,'X',a); R_=Matrix.Translation(hinge)@Matrix.Rotation(a,4,'X')@Matrix.Translation(-hinge)
    for o,q,r_ in struts:
        lo=V((q*.668,1.555,.874)); hi=R_@V((q*.612,1.93,.850)); d_=(hi-lo).normalized(); between(o,lo,lo+d_*.235 if r_>.008 else hi,r_); o.hide_render=a==0
def shoot(): return cam(s,(2.05,2.95,-4.75),(-.02,.955,-1.58),21.6,shift=.222)
if view!='frames' or 1==0:
    lid(ANGLE)
    if view=='top':
        for o in[bon]+und: o.hide_render=True
        area(s,(.6,3.2,-2.4),(0,.8,-1.7),1.2,.8,60); cam(s,(.05,3.0,-2.75),(.02,.80,-1.72),26); s.render.resolution_x=1280; s.render.resolution_y=900
    elif view=='right':
        for o in[bon]+und+[q[0] for q in struts]: o.hide_render=True
        area(s,(.6,3.2,-2.4),(0,.8,-1.7),1.2,.8,60); cam(s,(1.1,1.9,-2.7),(.25,.78,-1.65),30)
    else: area(s,(1.2,3.4,-3.4),(0,.8,-1.7),1.4,1.0,85); shoot()
if view=='frames':
    area(s,(1.2,3.4,-3.4),(0,.8,-1.7),1.4,1.0,85); shoot(); X0,Y0,X1,Y1=50,16,876,656
    for i in [int(v) for v in A_[A_.index('--steps')+1].split(',')]:
        t_=i/10; lid(ANGLE*t_); full=i==0; s.render.use_border=not full; s.render.use_crop_to_border=True; s.render.border_min_x=X0/1280; s.render.border_max_x=X1/1280; s.render.border_min_y=1-Y1/720; s.render.border_max_y=1-Y0/720
        go(s,f'n_{"frunk" if "--ev" in A_ else "bonnet"}_{i}.png',int(A_[5]),int(k_),view='AgX')
    print('OK'); sys.exit()
if '--who' in A_:  # who?
    bpy.context.view_layer.update(); dg=bpy.context.evaluated_depsgraph_get(); c_=s.camera; org=c_.matrix_world.translation; tr,br,bl,tl=[c_.matrix_world@v for v in c_.data.view_frame(scene=s)]
    for q_ in A_[A_.index('--who')+1].split(';'):
        px,py=[float(v) for v in q_.split(',')]; px=60+px/1.7; py=190+py/1.7; d=(tl+(tr-tl)*(px/1280)+(bl-tl)*(py/720)-org).normalized(); h=s.ray_cast(dg,org,d); print('AT',q_,h[4].name if h[0] else None,h[4].data.materials[0].name[:24] if h[0] and h[4].data.materials else '',[round(v,3) for v in h[1]])
    sys.exit()
if '--crop' in A_:
    x0,y0,x1,y1=[int(v) for v in A_[A_.index('--crop')+1].split(',')]; s.render.use_border=True; s.render.use_crop_to_border=True; s.render.border_min_x=x0/1280; s.render.border_max_x=x1/1280; s.render.border_min_y=1-y1/720; s.render.border_max_y=1-y0/720
go(s,out,int(A_[5]) if len(A_)>5 else 28,int(k_),view='AgX')
