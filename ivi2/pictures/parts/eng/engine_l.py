"""The engine bay, modelled from photos of this engine: x to the car's right, y forward, z up, metres."""
import bpy,bmesh,math,random
from mathutils import Vector as V, Matrix
E='/gem-work/eng/'; FONT='/gem-work/pushed/ivi2/src/main/res/font/geist_medium.ttf'
rnd=random.Random(3); ALL=[]; EV=False; Q=.42     # how finely round things are cut, for the browser
def srgb(h): h=h.lstrip('#'); f=lambda v:(v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4); return tuple(f(int(h[i:i+2],16)/255) for i in(0,2,4))
def keep(o): ALL.append(o); return o
# ------------------------------------------------------------------ materials
MATS={}
def M(name,col,rough=.5,metal=0,coat=0,bump=None,emit=None,alpha=1,trans=0,ior=1.45,sheen=0):
    if name in MATS: return MATS[name]
    m=bpy.data.materials.new('E_'+name); m.use_nodes=True; t=m.node_tree; b=next(n for n in t.nodes if n.type=='BSDF_PRINCIPLED'); c=srgb(col)
    b.inputs['Base Color'].default_value=c+(1,); b.inputs['Roughness'].default_value=rough; b.inputs['Metallic'].default_value=metal; b.inputs['Alpha'].default_value=alpha; b.inputs['Coat Weight'].default_value=coat; b.inputs['Transmission Weight'].default_value=trans; b.inputs['IOR'].default_value=ior
    if sheen: b.inputs['Sheen Weight'].default_value=sheen
    if bump:
        kind,scale,power,dist=bump; g=t.nodes.new('ShaderNodeTexCoord'); u=t.nodes.new('ShaderNodeBump'); u.inputs['Strength'].default_value=power; u.inputs['Distance'].default_value=dist
        if kind=='noise': x=t.nodes.new('ShaderNodeTexNoise'); x.inputs['Scale'].default_value=scale; x.inputs['Detail'].default_value=3; t.links.new(g.outputs['Object'],x.inputs['Vector']); h=x.outputs[0]
        elif kind=='foil':
            x=t.nodes.new('ShaderNodeTexVoronoi'); x.feature='F1'; x.inputs['Scale'].default_value=scale; t.links.new(g.outputs['Object'],x.inputs['Vector']); h=x.outputs['Distance']
        else: # a fine diamond weave
            w=[]
            for a in(45,-45):
                mp=t.nodes.new('ShaderNodeMapping'); mp.inputs['Rotation'].default_value=(0,0,math.radians(a)); mp.inputs['Scale'].default_value=(scale,)*3; wv=t.nodes.new('ShaderNodeTexWave'); wv.wave_type='BANDS'; wv.bands_direction='X'; wv.inputs['Scale'].default_value=1; t.links.new(g.outputs['Object'],mp.inputs['Vector']); t.links.new(mp.outputs[0],wv.inputs['Vector']); w.append(wv.outputs[1] if len(wv.outputs)>1 else wv.outputs[0])
            mx=t.nodes.new('ShaderNodeMath'); mx.operation='MAXIMUM'; t.links.new(w[0],mx.inputs[0]); t.links.new(w[1],mx.inputs[1]); h=mx.outputs[0]
        t.links.new(h,u.inputs['Height']); t.links.new(u.outputs[0],b.inputs['Normal'])
    MATS[name]=m; return m
def picture(name,file,rough=.45):
    if name in MATS: return MATS[name]
    m=bpy.data.materials.new('E_'+name); m.use_nodes=True; t=m.node_tree; b=next(n for n in t.nodes if n.type=='BSDF_PRINCIPLED'); i=t.nodes.new('ShaderNodeTexImage'); i.image=bpy.data.images.load(E+file); t.links.new(i.outputs[0],b.inputs['Base Color']); b.inputs['Roughness'].default_value=rough; MATS[name]=m; return m
def materials():
    M('cover','#0e0f10',.42,bump=('noise',1100,.10,.0006)); M('coverhi','#141517',.34,bump=('noise',1100,.08,.0006)); M('weave','#0c0d0e',.30,coat=.25,bump=('weave',88,.9,.0016)); M('plastic','#131415',.50,bump=('noise',900,.14,.0007)); M('plasticlt','#1b1c1d',.55,bump=('noise',900,.16,.0008)); M('airbox','#202021',.58,bump=('noise',900,.16,.0008))
    M('gloss','#101112',.22,coat=.3); M('rubber','#131415',.62,bump=('noise',500,.12,.0008)); M('hose','#18191a',.46,bump=('noise',700,.08,.0006)); M('dark','#0b0c0d',.8); M('felt','#1b1c1d',.95,sheen=.35,bump=('noise',420,.5,.0016)); M('feltlt','#242526',.95,sheen=.35,bump=('noise',420,.5,.0016))
    M('alu','#a9adb0',.42,.95,bump=('noise',260,.35,.0014)); M('alusmooth','#b9bdc0',.26,1); M('steel','#8e9296',.30,1); M('zinc','#c2c5c4',.34,1); M('iron','#5c5550',.62,.8,bump=('noise',180,.5,.002)); M('black','#121314',.38,.35,coat=.4); M('foil','#dfe2e3',.40,.72,bump=('foil',210,.55,.0022)); M('letters','#d9dcde',.34,.25); M('chrome','#d5d8da',.14,1)
    M('tan','#8d7f62',.55); M('yellow','#e8b312',.34,coat=.3); M('red','#b52318',.35); M('blue','#1f78cf',.30,coat=.3); M('white','#dcdcd6',.40); M('bat','#111213',.40,bump=('noise',700,.12,.0006)); M('batlow','#2a2623',.9,bump=('noise',240,.5,.0014)); M('green','#3f9a4e',.5); M('gold','#c79a3a',.35,.9)
    M('tank','#e6e2da',.20); M('coolant','#d8607f',.18); L_=M('ledon','#ffffff',.3); [setattr(i,'default_value',v) for i,v in((next(n for n in L_.node_tree.nodes if n.type=='BSDF_PRINCIPLED').inputs['Emission Color'],(1,.97,.92,1)),(next(n for n in L_.node_tree.nodes if n.type=='BSDF_PRINCIPLED').inputs['Emission Strength'],9))]; L_=M('ledsoft','#d8ffe0',.3); [setattr(i,'default_value',v) for i,v in((next(n for n in L_.node_tree.nodes if n.type=='BSDF_PRINCIPLED').inputs['Emission Color'],(.45,1,.6,1)),(next(n for n in L_.node_tree.nodes if n.type=='BSDF_PRINCIPLED').inputs['Emission Strength'],1.6))]; M('tankopaque','#e2ddd2',.30)
    M('paint','#aeb2b6',.33,.75,coat=1); M('primer','#a4a8ac',.45,.55)
    picture('L_bat','bat.png',.38); picture('L_warn','warn.png'); picture('L_ac','ac.png'); picture('L_wash','wash.png',.3); picture('L_dot','dot.png'); picture('L_air','air.png')
m=lambda n: MATS[n]
# ------------------------------------------------------------------ shapes
def mesh(name,vs,fs,mat,smooth=True,angle=38):
    me=bpy.data.meshes.new(name); me.from_pydata([tuple(v) for v in vs],[],fs); me.update(); o=bpy.data.objects.new(name,me); bpy.context.scene.collection.objects.link(o); me.materials.append(m(mat) if isinstance(mat,str) else mat)
    b=bmesh.new(); b.from_mesh(me); bmesh.ops.recalc_face_normals(b,faces=b.faces); b.to_mesh(me); b.free()
    if smooth:
        for p in me.polygons: p.use_smooth=True
        me.set_sharp_from_angle(angle=math.radians(angle))
    return keep(o)
def place(o,at=(0,0,0),rot=(0,0,0)):
    from mathutils import Euler
    o.matrix_world=Matrix.Translation(V(at))@Euler(tuple(math.radians(r) for r in rot)).to_matrix().to_4x4()@o.matrix_world; return o
def box(at,size,mat,bevel=.004,rot=(0,0,0),seg=1,name='box',taper=1.):
    x,y,z=(v/2 for v in size); vs=[V((sx*x*(taper if sz>0 else 1),sy*y*(taper if sz>0 else 1),sz*z)) for sz in(-1,1) for sx,sy in((-1,-1),(1,-1),(1,1),(-1,1))]
    o=mesh(name,vs,[(3,2,1,0),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)],mat,smooth=False)
    if bevel:
        b=bmesh.new(); b.from_mesh(o.data); bmesh.ops.bevel(b,geom=list(b.edges),offset=min(bevel,x*.95,y*.95,z*.95),segments=seg,profile=.5,affect='EDGES'); b.to_mesh(o.data); b.free()
    for p in o.data.polygons: p.use_smooth=True
    o.data.set_sharp_from_angle(angle=math.radians(50)); return place(o,at,rot)
def cyl(at,r,h,mat,rot=(0,0,0),seg=40,bevel=.0015,r2=None,name='cyl'):
    r2=r if r2 is None else r2; b_=min(bevel,h*.45,r*.45); pr=[(0,-h/2),(r-b_,-h/2),(r,-h/2+b_),(r2,h/2-b_),(r2-b_,h/2),(0,h/2)]; return lathe(at,pr,mat,rot,seg,name)
def lathe(at,prof,mat,rot=(0,0,0),seg=48,name='lathe',angle=38):
    seg=seg if seg<=12 else max(12,int(seg*Q))
    vs=[]; fs=[]; n=len(prof)
    for i in range(seg): a=2*math.pi*i/seg; vs+=[V((r*math.cos(a),r*math.sin(a),z)) for r,z in prof]
    for i in range(seg):
        j=(i+1)%seg
        for k in range(n-1): fs.append((i*n+k,j*n+k,j*n+k+1,i*n+k+1))
    o=mesh(name,vs,fs,mat,angle=angle); b=bmesh.new(); b.from_mesh(o.data); bmesh.ops.remove_doubles(b,verts=b.verts,dist=1e-6); b.to_mesh(o.data); b.free(); return place(o,at,rot)
def spline(pts,n,closed=False):
    P=[V(p) for p in pts]; L=len(P); out=[]; segs=L if closed else L-1
    g=lambda i: P[i%L] if closed else (P[i] if 0<=i<L else (P[0]*2-P[1] if i<0 else P[-1]*2-P[-2]))
    for s in range(segs):
        a,b,c,d=g(s-1),g(s),g(s+1),g(s+2)
        for k in range(n): t=k/n; out.append(.5*((2*b)+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3))
    if not closed: out.append(P[-1].copy())
    return out
def tube(pts,r,mat,n=14,seg=16,rf=None,closed=False,name='tube',cap=True,flat=1.):
    fine=rf is not None; n=max(3,int(n*(.62 if fine else Q))); seg=seg if seg<=6 else max(6,int(seg*(.45 if fine else Q)))
    C=spline(pts,n,closed); L=len(C); T=[(C[(i+1)%L]-C[i-1] if closed else C[min(i+1,L-1)]-C[max(i-1,0)]).normalized() for i in range(L)]; up=V((0,0,1)) if abs(T[0].z)<.9 else V((1,0,0)); N=(up-T[0]*up.dot(T[0])).normalized(); vs=[]; fs=[]; d=0
    for i in range(L):
        if i: N=(N-T[i]*N.dot(T[i])).normalized(); d+=(C[i]-C[i-1]).length
        B=T[i].cross(N); q=r*(rf(d,i/(L-1)) if rf else 1); vs+=[C[i]+(N*math.sin(2*math.pi*k/seg)*flat+B*math.cos(2*math.pi*k/seg))*q for k in range(seg)]
    for i in range(L if closed else L-1):
        j=(i+1)%L
        for k in range(seg): fs.append((i*seg+k,i*seg+(k+1)%seg,j*seg+(k+1)%seg,j*seg+k))
    if cap and not closed: fs+=[tuple(range(seg)),tuple(reversed(range((L-1)*seg,L*seg)))]
    return mesh(name,vs,fs,mat,angle=60)
def ribbed(pitch,depth): return lambda d,u: 1+depth*(.5+.5*math.cos(2*math.pi*d/pitch))**1.6
def clamp(at,axis,r,mat='zinc',w=.010):
    z=V(axis).normalized(); o=lathe((0,0,0),[(r-.001,-w/2),(r+.0022,-w/2),(r+.0022,w/2),(r-.001,w/2)],mat,seg=36); s=box((r+.006,0,0),(.012,.012,w*1.1),mat,.002); b=cyl((r+.007,.0,0),.0032,.022,mat,(90,0,0),12,.0006)
    R=z.to_track_quat('Z','Y').to_matrix().to_4x4()
    for x in(o,s,b): x.matrix_world=Matrix.Translation(V(at))@R@x.matrix_world
def rpoly(pts,r,n=3):
    n=min(n,4)
    return _rpoly(pts,r,n)
def _rpoly(pts,r,n=3):
    """A polygon with rounded corners; r: one radius or one for each corner."""
    out=[]; L=len(pts); R=r if isinstance(r,(list,tuple)) else [r]*L
    for i in range(L):
        p=V((*pts[i],0)); a=(V((*pts[i-1],0))-p); b=(V((*pts[(i+1)%L],0))-p); la,lb=a.length,b.length; a.normalize(); b.normalize(); an=a.angle(b); q=min(R[i]/math.tan(an/2),la*.48,lb*.48); s=p+a*q; e=p+b*q
        for k in range(n+1): t=k/n; w=(1-t)**2*s+2*t*(1-t)*p+t*t*e; out.append((w.x,w.y))
    return out
def dense(o,step=.05):
    r=[]; L=len(o)
    for i in range(L):
        a,b=o[i],o[(i+1)%L]; k=max(1,int(math.hypot(b[0]-a[0],b[1]-a[1])/step)); r+=[(a[0]+(b[0]-a[0])*j/k,a[1]+(b[1]-a[1])*j/k) for j in range(k)]
    return r
def inset(o,d):
    L=len(o); a=sum(o[i][0]*o[(i+1)%L][1]-o[(i+1)%L][0]*o[i][1] for i in range(L)); sg=1 if a>0 else -1; r=[]
    for i in range(L):
        x0,y0=o[i-1]; x1,y1=o[(i+1)%L]; dx,dy=x1-x0,y1-y0; l=math.hypot(dx,dy) or 1; r.append((o[i][0]-dy/l*d*sg,o[i][1]+dx/l*d*sg))
    return r
def slab(outline,prof,mat,at=(0,0,0),rot=(0,0,0),top=None,name='slab',fine=.05):
    """Layers of an outline: prof is a list of (inset, height); the last one is closed. top(x,y): added height, for bent surfaces."""
    if not top and len(prof)>2 and abs(prof[-1][1]-prof[-2][1])<2e-4: prof=prof[:-1]
    o=dense(outline,fine); L=len(o); vs=[]; fs=[]; f=top or (lambda x,y:0)
    for d,z in prof: vs+=[V((x,y,z+f(x,y))) for x,y in inset(o,d)]
    for j in range(len(prof)-1):
        for i in range(L): k=(i+1)%L; fs.append((j*L+i,j*L+k,(j+1)*L+k,(j+1)*L+i))
    last=vs[-L:]; c=sum(last,V((0,0,0)))/L
    if top:
        for q in(.66,.33): vs+=[V((c.x+(p.x-c.x)*q,c.y+(p.y-c.y)*q,prof[-1][1]+f(c.x+(p.x-c.x)*q,c.y+(p.y-c.y)*q))) for p in last]
        for j in range(len(prof)-1,len(prof)+1):
            for i in range(L): k=(i+1)%L; fs.append((j*L+i,j*L+k,(j+1)*L+k,(j+1)*L+i))
        c=V((c.x,c.y,prof[-1][1]+f(c.x,c.y)))
    b=len(vs)-L
    if top: vs.append(c); fs+=[(b+i,b+(i+1)%L,len(vs)-1) for i in range(L)]
    else: fs.append(tuple(b+i for i in range(L)))     # a flat lid is one face: no creases in its shine
    q=mesh(name,vs,fs,mat,angle=32); w=q.modifiers.new('w','WEIGHTED_NORMAL'); w.keep_sharp=True; w.weight=90; return place(q,at,rot)
def rect(x0,y0,x1,y1,r=.01): return rpoly([(x0,y0),(x1,y0),(x1,y1),(x0,y1)],r)
def label(at,size,mat,rot=(0,0,0)):
    """A sticker; read from the front of the car (its right is -x)."""
    w,h=size[0]/2,size[1]/2; o=mesh('label_',[(w,h,0),(-w,h,0),(-w,-h,0),(w,-h,0)],[(0,1,2,3)],mat,smooth=False); u=o.data.uv_layers.new(name='UV')
    P={0:(0,0),1:(1,0),2:(1,1),3:(0,1)}
    for p in o.data.polygons:
        for li in p.loop_indices: u.data[li].uv=P[o.data.loops[li].vertex_index]
        if p.normal.z<0: o.data.flip_normals()
    return place(o,at,rot)
def bolt(at,r=.006,mat='zinc',rot=(0,0,0),washer=True):
    if washer: cyl((0,0,0),r*1.75,.0022,mat,seg=24,bevel=.0005); a=ALL.pop(); place(a,at,rot); ALL.append(a)
    h=cyl((0,0,0),r,.006,mat,seg=6,bevel=.0008); from mathutils import Euler; R=Euler(tuple(math.radians(x) for x in rot)).to_matrix(); place(h,V(at)+R@V((0,0,.004)),rot)
def plug(at,rot=(0,0,0),size=(.030,.022,.020),mat='gloss',lead=None):
    from mathutils import Euler
    R=Euler(tuple(math.radians(x) for x in rot)).to_matrix(); g=[box((0,0,0),size,mat,.0025),box((0,0,size[2]*.5),(size[0]*.6,size[1]*.55,.005),'plastic',.0015),box((size[0]*.5,0,0),(.004,size[1]*1.12,size[2]*1.12),mat,.001)]+[box((-size[0]*.2+i*.008,0,size[2]*.5+.001),(.002,size[1]*.9,.002),mat,0) for i in range(3)]
    for o in g: place(o,at,rot)
    if lead: cable([V(at)-R@V((size[0]*.5,0,0))]+[V(p) for p in lead],.0042,'rubber')
def cable(pts,r=.004,mat='rubber',**k): return tube(pts,r,mat,n=9,seg=9,**k)
def conduit(pts,r=.0085,mat='plastic'): return tube(pts,r,mat,n=44,seg=12,rf=ribbed(.0052,.16))
def words(t,at,size,mat,depth=.0012,rot=(0,0,180)):
    c=bpy.data.curves.new('words','FONT'); c.body=t; c.font=bpy.data.fonts.load(FONT); c.size=size; c.extrude=depth; c.bevel_depth=.0003; c.align_x='CENTER'; c.align_y='CENTER'; c.space_character=1.12; o=bpy.data.objects.new('words',c); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.update()
    me=bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get())); bpy.data.objects.remove(o); q=bpy.data.objects.new('word_',me); bpy.context.scene.collection.objects.link(q); me.materials.clear(); me.materials.append(m(mat)); return keep(place(q,at,rot))

# ------------------------------------------------------------------ the bay itself
def shell(ring):
    """Gutter, inner wings in the car's colour, front and rear walls; from the outline of the bonnet."""
    n=len(ring); o=[(p.x,p.y) for p in ring]; a=sum(o[i][0]*o[(i+1)%n][1]-o[(i+1)%n][0]*o[i][1] for i in range(n)); ring=list(ring) if a>0 else list(reversed(ring)); o=[(p.x,p.y) for p in ring]; z=[p.z for p in ring]
    def band(prof,mat,only=None,name='shell'):
        R=[]
        for d,dz,zabs in prof: q=inset(o,d); R.append([V((x,y,(z[i]+dz) if zabs is None else zabs)) for i,(x,y) in enumerate(q)])
        vs=[p for r in R for p in r]; fs=[(j*n+i,j*n+(i+1)%n,(j+1)*n+(i+1)%n,(j+1)*n+i) for j in range(len(R)-1) for i in range(n) if only is None or only(*o[i])]
        return mesh(name,vs,fs,mat,angle=30)
    side=lambda x,y: abs(x)>.50 and y>1.12 and y<2.14; rest=lambda x,y: not side(x,y)
    band([(0,-.003,None),(.004,-.012,None),(.012,-.020,None),(.030,-.022,None),(.034,-.030,None),(.040,-.055,None)],'paint',side); band([(.040,-.055,None),(.062,-.16,None),(.075,0,.62),(.080,0,.40)],'primer',side)
    band([(0,-.003,None),(.003,-.014,None),(.010,-.024,None),(.030,-.030,None),(.034,-.060,None),(.036,0,.62),(.036,0,.35)],'plastic',rest)
    # floor of the bay, far down: dark
    vs=[V((x,y,.37)) for x,y in inset(o,.03)]; mesh('floor',vs+[V((0,1.65,.37))],[(i,(i+1)%n,n) for i in range(n)],'dark')
    # the rubber seal that the bonnet lies on, and the bolts of the wings
    q=inset(o,.019); S=[V((x,y,z[i]-.017)) for i,(x,y) in enumerate(q)]; [tube(sorted([p for p in S if side(p.x,p.y) and p.x*q>0 and p.y>1.34],key=lambda p:p.y)[::2],.0048,'rubber',n=5,seg=10) for q in(-1,1)]
    q=inset(o,.024)
    for i,(x,y) in enumerate(q):
        if side(x,y) and i%7==3: bolt((x,y,z[i]-.021),.0055,'zinc')
    return ring
def towers():
    for q in(-1,1):
        c=(q*.578,1.40); lathe((*c,0),[(.128,.60),(.122,.76),(.112,.845),(.098,.868),(.074,.874),(.070,.871),(0,.871)],'paint',seg=64); lathe((*c,0),[(.050,.871),(.050,.880),(.044,.888),(.022,.892),(0,.892)],'rubber'); cyl((*c,.894),.013,.010,'zinc',seg=6)
        cyl((*c,.899),.006,.014,'steel',seg=16)
        for j in range(3): a=math.radians(90+120*j); bolt((c[0]+.080*math.cos(a),c[1]+.080*math.sin(a),.8745),.0072)
        cable([(c[0]-q*.09,c[1]+.10,.80),(c[0]-q*.105,c[1]+.03,.862),(c[0]-q*.10,c[1]-.05,.866),(c[0]-q*.06,c[1]-.13,.84)],.0045,'rubber')
def rear(ring):
    R=sorted([p for p in ring if p.y<1.305 and abs(p.x)<.68],key=lambda p:p.x); yr=lambda x: min(R,key=lambda p:abs(p.x-x)).y; zr=lambda x: min(R,key=lambda p:abs(p.x-x)).z
    X=[-.625+i*1.25/60 for i in range(61)]; sm=lambda f: (lambda x: (f(x-.04)+f(x-.02)+f(x)+f(x+.02)+f(x+.04))/5); yr,zr=sm(yr),sm(zr)
    # the plastic cowl with its slots, a rubber lip, and the bulkhead under it
    prof=[(.012,-.018),(.022,-.020),(.100,-.044),(.108,-.050),(.110,-.074)]; vs=[V((x,yr(x)+d,zr(x)+h)) for d,h in prof for x in X]; n=len(X); mesh('cowl',vs,[(j*n+i,j*n+i+1,(j+1)*n+i+1,(j+1)*n+i) for j in range(len(prof)-1) for i in range(n-1)],'plastic')
    for i in range(110):
        x=-.550+i*.01008
        if abs(x)<.018 or abs(abs(x)-.33)<.010: continue
        box((x,yr(x)+.061,zr(x)-.0285),(.0042,.062,.007),'gloss' if i%2 else 'plastic',0,(-17,0,0))
    tube([(x,yr(x)+.110,zr(x)-.046) for x in X[::3]],.0085,'rubber',n=6,seg=14)
    wall=lambda x: yr(x)+.108
    vs=[V((x,wall(x)-(.02 if z<.7 else 0),z)) for z in(.96,.90,.80,.70,.60,.45,.36) for x in X]; mesh('bulkhead',vs,[(j*n+i,j*n+i+1,(j+1)*n+i+1,(j+1)*n+i) for j in range(6) for i in range(n-1)],'dark')
    if EV: return
    # the heat shield: pressed foil, held by three washers
    A=[-.40+i*.84/70 for i in range(71)]; B=[.70+j*.262/20 for j in range(21)]; k=len(A); w=lambda x,z:.0035*math.sin(x*38+z*21)+.0028*math.sin(x*71-z*47)+.002*math.sin(z*90+x*13)
    vs=[V((x,wall(x)+.014+w(x,z)+max(0,(z-.925))*.9,z)) for z in B for x in A]; mesh('shield',vs,[(j*k+i,j*k+i+1,(j+1)*k+i+1,(j+1)*k+i) for j in range(20) for i in range(k-1)],'foil',angle=180)
    for x in(-.33,.02,.36): cyl((x,wall(x)+.020,.912),.013,.003,'zinc',(90,0,0),24); cyl((x,wall(x)+.024,.912),.005,.006,'zinc',(90,0,0),6)
    # wiring along it, in clips
    for dz,r,mt,ph in((.0,.0095,'tan',0),(.024,.0075,'tan',1),(-.022,.0075,'plastic',2)):
        P=[(x,wall(x)+.050+.006*math.sin(x*9+ph),.862+dz+.008*math.sin(x*7+ph*2)) for x in(-.46,-.36,-.26,-.15,-.04,.07,.18,.30,.42,.50)]; conduit(P,r,mt)
    for x in(-.30,-.10,.11,.33): box((x,wall(x)+.054,.862),(.016,.024,.064),'gloss',.003); box((x,wall(x)+.066,.862),(.010,.006,.040),'plastic',.001)
    plug((-.235,wall(-.235)+.080,.888),(0,0,20),(.060,.036,.034),lead=[(-.18,wall(-.18)+.07,.905),(-.12,wall(-.12)+.05,.90)]); plug((-.235,wall(-.235)+.110,.866),(0,0,20),(.046,.026,.026))
    for y0,x0 in((.05,.14),(.055,.19),(.06,.24)): tube([(x0,wall(x0)+y0,.86),(x0+.03,wall(x0)+y0+.02,.84),(x0+.02,wall(x0)+y0+.05,.80),(x0-.02,wall(x0)+y0+.09,.76)],.0048,'zinc',n=12,seg=10)
def front(ring):
    F=sorted([p for p in ring if p.y>2.13],key=lambda p:p.x); fy=lambda x: min(F,key=lambda p:abs(p.x-x)).y; X=[-.50+i*1.0/50 for i in range(51)]; n=len(X); sm=lambda x:(fy(x-.03)+fy(x)+fy(x+.03))/3
    top=lambda x,y:-.010*(x/.5)**2+.006*(2.2-y)/.15
    # the big flat cover over the lock carrier, stepped, with its clips
    prof=[(-.030,.736),(-.032,.7525),(-.060,.758),(-.064,.763),(-.128,.766),(-.140,.760),(-.146,.742),(-.150,.70)]; vs=[V((x,sm(x)+d,h-.010*(x/.5)**2)) for d,h in prof for x in X]; mesh('carrier',vs,[(j*n+i,j*n+i+1,(j+1)*n+i+1,(j+1)*n+i) for j in range(len(prof)-1) for i in range(n-1) if not(abs(X[i]+.01)<.075 and 1<=j<=3)],'plasticlt')
    for i in range(22):
        x=-.462+i*.044
        if abs(x)>.10: box((x,sm(x)-.095,.7665-.010*(x/.5)**2),(.004,.052,.004),'plasticlt',.0012)
    for x in(-.44,-.30,-.155,.155,.30,.44): lathe((x,sm(x)-.040,.7575-.010*(x/.5)**2),[(.0115,0),(.0115,.0025),(.009,.0045),(0,.0045)],'gloss',seg=24); box((x,sm(x)-.040,.7622-.010*(x/.5)**2),(.011,.0022,.0014),'dark',0)
    label((.265,sm(.265)-.096,.7705),(.150,.046),'L_warn',(-4,0,0)); label((-.255,sm(-.255)-.096,.7705),(.112,.046),'L_ac',(-4,0,0))
    # the lock: a dark well, two plates, the claw
    box((0,2.150,.728),(.150,.118,.050),'dark',.004); box((0,2.148,.752),(.120,.080,.004),'zinc',.0015); box((0,2.128,.757),(.030,.052,.008),'black',.002); tube([(-.022,2.150,.756),(-.014,2.166,.762),(.004,2.170,.763),(.020,2.160,.760),(.024,2.142,.757)],.0042,'steel',n=8,seg=10); bolt((-.045,2.160,.754),.006); bolt((.045,2.160,.754),.006); cable([(.05,2.13,.755),(.10,2.09,.750),(.20,2.05,.735),(.33,2.02,.735)],.0035,'rubber'); tube([(.012,2.176,.756),(.016,2.196,.757),(.034,2.202,.756)],.0035,'red',n=8,seg=10)
    for q in(-1,1):     # rubber buffers, beams of the headlights, the backs of the headlights
        cyl((q*.475,sm(q*.475)-.052,.770),.0125,.022,'rubber',seg=24,bevel=.004)
        if EV: continue
        a=V((q*.515,2.075,.752)); b=V((q*.668,1.63,.862)); d=(b-a); L=d.length; g=[]
        prof2=[(-.030,-.010),(-.030,.004),(-.024,.008),(-.010,.008),(-.006,.001),(.006,.001),(.010,.008),(.024,.008),(.030,.004),(.030,-.010)]
        vs=[]; K=24
        for i in range(K+1): c=a+d*(i/K); c.z+=.012*math.sin(math.pi*i/K); w=1.25-.35*i/K; s=V((d.y,-d.x,0)).normalized(); vs+=[c+s*px*w+V((0,0,pz)) for px,pz in prof2]
        k=len(prof2); mesh('beam',vs,[(i*k+j,i*k+j+1,(i+1)*k+j+1,(i+1)*k+j) for i in range(K) for j in range(k-1)],'black',angle=30)
        for t in(.10,.34,.60,.88): c=a+d*t; lathe((c.x,c.y,c.z+.012*math.sin(math.pi*t)+.0035),[(.0095,.0),(.0095,.002),(.006,.002),(.006,-.004),(0,-.004)],'dark' if t in(.34,.60) else 'zinc',seg=20)
        slab(rpoly([(-.10,-.13),(.075,-.13),(.09,.10),(-.045,.13)] if q<0 else [(-.075,-.13),(.10,-.13),(.045,.13),(-.09,.10)],.025),[(0,-.18),(0,0),(.006,.008),(.014,.010)],'plastic',(q*.548,1.915,.700)); lathe((q*.545,1.875,.712),[(.044,0),(.044,.018),(.038,.026),(.012,.027),(0,.024)],'gloss'); [box((q*.545,1.875,.738),(.076,.006,.006),'gloss',.002,(0,0,r)) for r in(0,60,120)]
        # the corner between cover, headlight and beam: a ribbed plastic panel, not a hole
        slab(rpoly([(-.115,-.075),(.030,-.095),(.050,.060),(-.040,.085),(-.105,.060)] if q>0 else [(-.030,-.095),(.115,-.075),(.105,.060),(.040,.085),(-.050,.060)],.018),[(0,-.10),(0,-.004),(.004,.002),(.012,.003)],'plastic',(q*.520,2.010,.742)); [box((q*(.445+i*.026),2.010,.7465),(.004,.11,.005),'plastic',.0012,(0,0,q*-12)) for i in range(4)]; bolt((q*.505,1.965,.7475),.006); lathe((q*.470,2.055,.745),[(.012,0),(.012,.003),(.009,.005),(0,.005)],'gloss',seg=24)
        for i in range(5): box((q*(.50+i*.022),1.975,.712),(.005,.09,.010),'plastic',.0015,(0,0,q*-8))
        plug((q*.500,1.835,.725),(0,0,q*40),(.028,.02,.018),lead=[(q*.46,1.80,.70),(q*.44,1.74,.66)])
    if EV: return
    # the wide flat air intake that runs behind the cover to the filter box, and the fans' shroud below
    slab(rpoly([(-.40,-.040),(.36,-.040),(.36,.040),(-.44,.040)],.022),[(0,-.030),(0,0),(.005,.008),(.012,.0105),(.020,.0105)],'plastic',(0,2.028,.735)); [box((-.36+i*.072,2.028,.7462),(.005,.062,.004),'plastic',.0012) for i in range(10)]
    slab(rect(-.46,-.02,.46,.02,.012),[(0,-.30),(0,0),(.004,.004)],'plastic',(0,1.968,.690)); [tube([(cx+.155*math.cos(a),1.955,.50+.155*math.sin(a)) for a in [2*math.pi*i/20 for i in range(20)]],.008,'plastic',n=3,seg=8,closed=True) for cx in(-.20,.20)]
def cover():
    """The engine cover: skirt, raised body, woven inlays, the module with five ribs, a ring where the maker's sign would be."""
    c=(.105,1.655,.868); r=(-5.0,0,0); a0=len(ALL); o=rpoly([(-.298,-.205),(.298,-.205),(.306,.170),(.250,.215),(-.250,.215),(-.306,.170)],[.040,.040,.030,.030,.030,.030])
    slab(o,[(.004,-.120),(0,-.030),(0,-.006),(.003,.000),(.008,.002),(.016,.002)],'cover'); slab(inset(dense(o),.018),[(0,.000),(.0005,.010),(.004,.0145),(.009,.016),(.02,.016)],'cover')
    # front lip: a step lower, as if bent over the edge
    slab(rpoly([(-.268,.150),(.268,.150),(.262,.222),(.215,.236),(-.215,.236),(-.262,.222)],.016),[(.004,-.11),(0,-.040),(0,-.018),(.004,-.013),(.012,-.012)],'cover')
    main=rpoly([(-.128,-.118),(.232,-.118),(.232,.052),(.200,.082),(-.128,.082)],[.010,.010,.010,.010,.006]); slab(main,[(0,.012),(0,.0195),(.0018,.0212),(.004,.0212)],'coverhi'); slab(inset(dense(main),.007),[(0,.018),(0,.0222),(.0015,.0228)],'weave')
    slab(rpoly([(-.150,-.178),(.215,-.178),(.205,-.140),(-.140,-.140)],.007),[(0,.012),(0,.0175),(.0015,.0185)],'weave'); slab(rpoly([(-.205,.100),(.175,.100),(.215,.142),(-.235,.142)],.007),[(0,.012),(0,.0172),(.0015,.0182)],'weave')
    for p in([(-.232,.094),(.182,.094),(.232,.046)],[(-.250,-.128),(.236,-.128)],[(-.225,.148),(.205,.148)]): tube([(x,y,.0165) for x,y in p],.0022,'coverhi',n=6,seg=8)
    side=rpoly([(-.262,-.150),(-.142,-.150),(-.142,.060),(-.170,.082),(-.262,.082)],[.018,.010,.010,.010,.018]); slab(side,[(0,.010),(0,.0225),(.003,.0262),(.008,.0268)],'cover'); [slab(rect(-.236,-.090+i*.027,-.168,-.079+i*.027,.0035),[(0,.024),(0,.0300),(.0018,.0318)],'coverhi') for i in range(5)]; slab(rect(-.225,-.138,-.180,-.112,.012),[(0,.022),(0,.0275),(.002,.0290)],'coverhi')
    lathe((.150,-.018,.0215),[(.0560,0),(.0560,.0030),(.0535,.0052),(.0500,.0052),(.0480,.0025),(.0470,.0005),(0,.0005)],'chrome',seg=80); lathe((.150,-.018,.0215),[(.0472,.0008),(.040,.0022),(.020,.0030),(0,.0032)],'gloss',seg=80); words('GMS',(.150,-.018,.0252),.030,'letters',.0008); words('2.0 T',(-.018,-.018,.0236),.050,'letters',.0016)
    for x,y in((-.272,-.182),(.272,-.182),(-.272,.150),(.272,.150)): lathe((x,y,.0030),[(.011,0),(.011,.004),(.008,.0065),(0,.0065)],'gloss',seg=24)
    from mathutils import Euler
    Q=Matrix.Translation(V(c))@Euler(tuple(math.radians(x) for x in r)).to_matrix().to_4x4()
    for x in ALL[a0:]: x.matrix_world=Q@x.matrix_world
def block():
    """What shows around and under the cover: head, block, manifold, pipes, belt side."""
    box((.10,1.64,.70),(.52,.30,.10),'alu',.012); box((.10,1.62,.55),(.46,.28,.24),'iron',.02); [box((-.10+i*.058,1.795,.62),(.008,.03,.16),'alu',.003) for i in range(8)]
    # manifold in front: a plenum, four runners with ribs, throttle at one end
    lathe((.09,1.868,.705),[(0,-.235),(.036,-.235),(.043,-.225),(.043,.215),(.036,.225),(0,.225)],'plastic',(0,90,0),36)
    for i in range(4):
        x=-.07+i*.108; tube([(x,1.868,.735),(x,1.862,.775),(x,1.825,.790),(x,1.785,.768)],.024,'plastic',n=10,seg=16,flat=.85); [box((x-.03+k*.020,1.868,.752),(.0035,.075,.006),'plastic',.001) for k in range(4)]
    for i in range(14): box((-.12+i*.034,1.900,.705),(.0035,.024,.070),'plastic',.001)
    cyl((.335,1.868,.705),.036,.050,'alu',(0,90,0)); cyl((.366,1.868,.705),.040,.014,'plastic',(0,90,0)); box((.345,1.895,.748),(.055,.040,.034),'gloss',.006); plug((.318,1.905,.772),(0,0,90),lead=[(.30,1.94,.76),(.22,1.955,.74),(.10,1.95,.735)])
    # the sensor in the middle, the hose with its green print, the other hoses
    box((.085,1.885,.772),(.030,.026,.030),'gloss',.004); plug((.085,1.885,.796),(0,90,0),(.026,.020,.018)); cable([(.085,1.885,.812),(.10,1.915,.815),(.15,1.935,.785),(.24,1.945,.755)],.0042)
    H=[(.405,1.80,.735),(.35,1.872,.778),(.24,1.905,.792),(.14,1.914,.782),(.02,1.918,.770),(-.10,1.925,.745),(-.17,1.930,.70)]; tube(H,.0145,'hose',n=16); [box((.275-i*.013,1.9035-.0008*i,.8056-.0004*i),(.007,.0016,.0006),'green',0,(0,3,0)) for i in range(6)]
    tube([(-.215,1.80,.80),(-.205,1.86,.785),(-.200,1.905,.74),(-.196,1.93,.66),(-.20,1.94,.56)],.0175,'hose',n=14); clamp((-.203,1.885,.763),(.0,.7,-.7),.0185)
    # dipstick with its yellow loop
    tube([(.442,1.765,.60),(.440,1.770,.70),(.436,1.776,.80)],.0052,'steel',n=8,seg=10); cyl((.435,1.777,.808),.0088,.020,'yellow',(-6,0,0),20); tube([(.435,1.778,.818),(.424,1.779,.832),(.418,1.780,.852),(.428,1.781,.870),(.442,1.781,.872),(.451,1.780,.856),(.446,1.779,.834)],.0042,'yellow',n=8,seg=10,closed=True); box((.435,1.780,.846),(.022,.005,.026),'yellow',.0018)
    # belt side and engine mount on the right
    cyl((.415,1.70,.66),.072,.030,'steel',(0,90,0)); cyl((.420,1.60,.60),.05,.030,'black',(0,90,0)); [tube([(.418,1.70+.074*math.cos(a),.66+.074*math.sin(a)) for a in [2*math.pi*i/16 for i in range(16)]],.005,'rubber',n=3,seg=6,closed=True)]
    slab(rpoly([(-.075,-.055),(.070,-.045),(.080,.050),(-.045,.062)],.02),[(0,-.05),(0,0),(.006,.010),(.016,.012)],'alu',(.462,1.545,.752)); box((.425,1.555,.775),(.075,.040,.026),'black',.006,(0,0,8)); [bolt((.462+dx,1.545+dy,.766),.010,'zinc') for dx,dy in((.045,-.022),(.050,.028),(-.02,.036))]
    # turbo side behind the cover: pipe of bare metal, cooler lines
    tube([(.335,1.455,.800),(.355,1.470,.868),(.395,1.500,.880),(.420,1.560,.858),(.440,1.620,.805),(.452,1.680,.735),(.455,1.74,.66)],.0128,'alusmooth',n=16,seg=20); box((.418,1.555,.862),(.030,.012,.030),'zinc',.003,(20,0,-20)); bolt((.430,1.552,.879),.006)
    lathe((.02,1.445,.775),[(0,-.045),(.045,-.045),(.066,-.030),(.070,0),(.060,.030),(.030,.042),(0,.042)],'iron',(0,90,0)); tube([(.08,1.44,.79),(.14,1.445,.815),(.20,1.45,.80),(.24,1.46,.75)],.020,'iron',n=10); [bolt((.055,1.44+.045*math.cos(a),.775+.045*math.sin(a)),.005,'steel',(0,90,0),False) for a in(0,1.05,2.1,3.14,4.2,5.2)]
def intake():
    """From the turbo over the engine's corner to the filter: the thick ribbed pipe with its clamp."""
    P=[(-.115,1.452,.818),(-.165,1.462,.862),(-.225,1.490,.882),(-.280,1.548,.874),(-.312,1.622,.852),(-.325,1.690,.830),(-.330,1.735,.815)]; wave=ribbed(.0088,.085); tube(P,.0450,'hose',n=40,seg=36,rf=lambda d,u: wave(d,u) if .34<u<.74 else 1.02)
    a=V((-.3255,1.694,.8285)); d=V((-.02,.98,-.20)); clamp(a,d,.0475,'zinc',.012); clamp(a+d*.020,d,.0490,'white',.007); clamp((-.128,1.453,.832),(-.6,.12,.75),.0465)
    tube([(-.327,1.706,.8250),(-.331,1.745,.812),(-.334,1.790,.802),(-.336,1.830,.796)],.0468,'airbox',n=10,seg=36)
def airbox():
    o=rpoly([(-.175,-.128),(.155,-.140),(.168,.118),(-.190,.150)],.030); at=(-.392,1.872,.790); r=(-2.5,0,0); a0=len(ALL)
    slab(o,[(.002,-.045),(0,-.022),(.004,.004),(.012,.013),(.022,.0155),(.03,.0155)],'airbox'); slab(inset(dense(o),-.014),[(0,-.056),(0,-.047),(.003,-.045),(.016,-.045)],'airbox'); slab(inset(dense(o),.006),[(.02,-.26),(0,-.10),(0,-.055)],'plastic')
    for i in range(7): y=-.100+i*.033; box((-.006,y,.0165),(.286,.0042,.0050),'airbox',.0016); box((-.082 if i%2 else -.075,y+.0155,.0172),(.140,.0092,.0068),'airbox',.0030)
    for i in range(12): box((-.170+i*.031,.158-.0024*i*.8,-.058),(.0045,.020,.022),'airbox',.0014)
    for x,y in((-.150,.166),(-.02,.160),(.120,.146),(-.196,.03),(.176,-.02)): cyl((x,y,-.046),.012,.012,'airbox',seg=24); lathe((x,y,-.040),[(.0072,0),(.0072,.005),(.004,.0062),(0,.0045)],'zinc',seg=20); box((x,y,-.0345),(.0085,.0018,.0012),'dark',0)
    for x in(-.08,.06): box((x,.158,-.040),(.028,.012,.034),'zinc',.003)
    slab(rect(-.035,-.030,.035,.030,.006),[(0,.010),(0,.0170),(.001,.0174)],'white',(.105,.085,0)); label((.105,.085,.0178),(.062,.040),'L_air')
    from mathutils import Euler
    Q=Matrix.Translation(V(at))@Euler(tuple(math.radians(x) for x in r)).to_matrix().to_4x4()
    for x in ALL[a0:]: x.matrix_world=Q@x.matrix_world
    tube([(-.225,1.885,.72),(-.195,1.88,.735),(-.170,1.86,.74),(-.150,1.83,.735)],.017,'hose',n=10); clamp((-.215,1.884,.725),(1,-.1,.4),.0178)
def battery():
    x,y=-.402,1.560; box((x,y,.700),(.262,.178,.150),'batlow',.010); box((x,y,.812),(.252,.170,.090),'bat',.005); box((x,y,.861),(.258,.176,.012),'bat',.004); label((x-.004,y+.018,.8678),(.196,.108),'L_bat'); [box((x-.105+i*.030,y+.0885,.812),(.004,.004,.080),'bat',.001) for i in range(8)]
    for q,mt in((1,'red'),(-1,'gloss')): cyl((x+q*.098,y-.062,.876),.0095,.020,'zinc',seg=24); box((x+q*.098,y-.060,.882),(.034,.040,.020),mt if q>0 else 'zinc',.005); bolt((x+q*.098,y-.040,.893),.0055)
    tube([(x+.098,y-.075,.885),(x+.115,y-.105,.888),(x+.150,y-.110,.870),(x+.170,y-.07,.80),(x+.165,y-.02,.70)],.0085,'red',n=10); tube([(x-.098,y-.075,.884),(x-.12,y-.10,.882),(x-.15,y-.09,.84),(x-.155,y-.04,.74)],.0085,'rubber',n=10); box((x,y-.088,.880),(.120,.022,.020),'gloss',.004); [bolt((x-.04+i*.04,y-.088,.891),.005,'gold') for i in range(3)]
    box((x,y+.074,.8705),(.270,.020,.008),'alu',.002); [bolt((x+q*.122,y+.074,.8755),.0065) for q in(-1,1)]; tube([(x+.122,y+.090,.875),(x+.124,y+.094,.80),(x+.124,y+.094,.70)],.0045,'zinc',n=6,seg=10)
    # control unit with cooling fins, standing beside the battery
    box((-.560,1.550,.800),(.026,.190,.130),'alu',.004); [box((-.545,1.472+i*.013,.800),(.006,.004,.116),'alu',.001) for i in range(13)]; [plug((-.560,1.505+i*.085,.876),(0,90,0),(.030,.070,.022),lead=[(-.565,1.50+i*.085,.905),(-.590,1.44+i*.06,.895),(-.62,1.40,.86)]) for i in range(2)]
    # fuse box: a tall lid with a rim and clips, a row of relays on its side
    o=rpoly([(-.052,-.120),(.050,-.120),(.046,.122),(-.056,.112)],.024); slab(o,[(.002,-.16),(0,-.020),(.003,.004),(.009,.0085),(.016,.0095)],'plasticlt',(-.632,1.590,.888)); slab(inset(dense(o),.020),[(0,.006),(0,.0115),(.0015,.0125)],'plasticlt',(-.632,1.590,.888)); slab(inset(dense(o),-.006),[(0,-.032),(0,-.022),(.002,-.020),(.008,-.020)],'plastic',(-.632,1.590,.888)); [box((-.632+dx,1.590+dy,.866),(.018,.012,.030),'gloss',.003) for dx,dy in((0,.123),(-.02,-.124),(.055,.02))]
    for i in range(5): box((-.588,1.690+i*.022,.800),(.036,.018,.050),'gloss' if i%2 else 'plastic',.003)
    for k in range(4): conduit([(-.590+k*.006,1.72+k*.012,.79),(-.575+k*.01,1.77+k*.01,.76-k*.01),(-.60,1.82+k*.01,.70),(-.63,1.88,.62)],.0070+.0008*k)
def washer():
    x,y=-.520,2.062; tube([(x+.01,y-.05,.52),(x+.006,y-.02,.62),(x,y-.004,.70),(x,y,.735)],.026,'white',n=8,seg=24); lathe((x,y,.728),[(.030,0),(.033,.003),(.033,.010),(.028,.014)],'white')
    slab(rpoly([(-.036,-.036),(.036,-.036),(.040,.020),(.022,.042),(-.022,.042),(-.040,.020)],.014),[(.001,0),(0,.004),(0,.014),(.004,.020),(.010,.0215)],'blue',(x,y,.742)); lathe((x,y,.7625),[(.0245,0),(.0230,.0022),(.0205,.0022),(.0195,.0008),(0,.0008)],'blue',seg=40); label((x,y,.7640),(.026,.026),'L_wash'); box((x,y-.040,.752),(.030,.012,.012),'blue',.003)
def coolant():
    """The round tank: two halves with a seam, the pink coolant standing in the lower one."""
    c=V((.565,1.655,.795)); R=.088; prof=lambda k: [(R*k*math.cos(a),R*.92*k*math.sin(a)) for a in [math.radians(-88+i*8) for i in range(23)]]
    lathe(c,prof(1.0),'tankopaque',seg=64,angle=180); lathe(c,[(R*1.012*math.cos(a),R*.932*math.sin(a)) for a in [math.radians(-86+i*6) for i in range(14)]],'coolant',seg=64,angle=180)
    lathe(c,[(R*.99,-.005),(R*1.085,-.005),(R*1.085,.005),(R*.99,.005)],'tankopaque',seg=64); [tube([c+V((R*1.004*math.cos(a)*math.cos(e),R*1.004*math.sin(a)*math.cos(e),R*.925*math.sin(e))) for e in [math.radians(6+k*13) for k in range(6)]],.0022,'tankopaque',n=4,seg=6) for a in [math.radians(i*30) for i in range(12)]]
    lathe(c+V((0,0,.074)),[(.030,0),(.030,.012),(.034,.012),(.034,.016)],'tankopaque'); lathe(c+V((0,0,.086)),[(.0335,0),(.0350,.003),(.0350,.017),(.0310,.022),(.012,.0235),(0,.0225)],'gloss',seg=48); [box(c+V((.0352*math.cos(a),.0352*math.sin(a),.0955)),(.0030,.0044,.0150),'gloss',.0008,(0,0,math.degrees(a))) for a in [2*math.pi*i/24 for i in range(24)]]; box(c+V((0,0,.1095)),(.046,.008,.006),'gloss',.002,(0,0,35)); [box(c+V((0,0,.1100)),(.003,.034,.002),'white',.0005,(0,0,r)) for r in(80,125,170)]
    tube([c+V((-.075,.030,.030)),c+V((-.115,.045,.045)),c+V((-.145,.030,.035)),c+V((-.170,-.010,.010)),c+V((-.185,-.05,-.03))],.0098,'hose',n=12); clamp(c+V((-.088,.036,.036)),(-.9,.3,.25),.0105); tube([c+V((.010,.080,-.045)),c+V((.000,.125,-.060)),c+V((-.050,.170,-.085)),c+V((-.13,.20,-.13))],.0155,'hose',n=12); clamp(c+V((.008,.098,-.050)),(0,1,-.3),.0165)
    plug(c+V((-.060,-.070,-.030)),(0,0,45),(.028,.020,.018),lead=[c+V((-.10,-.11,-.02)),c+V((-.09,-.17,.0))])
def brakes():
    """Reservoir, master cylinder and booster stand at the bulkhead before the driver, who sits on the right."""
    x,y=.415,1.452; lathe((x,y-.060,.800),[(0,-.03),(.105,-.03),(.118,-.015),(.120,.010),(.100,.032),(.040,.040),(0,.040)],'black',(-90,0,0),64); cyl((x,y+.010,.800),.020,.080,'alu',(90,0,0))
    slab(rpoly([(-.052,-.030),(.040,-.036),(.052,.028),(-.040,.036)],.013),[(.006,-.030),(0,-.022),(0,.026),(.005,.034),(.013,.036)],'tankopaque',(x+.01,y+.030,.862)); [box((x-.02+i*.022,y+.064,.858),(.0022,.003,.040),'tankopaque',.0006) for i in range(3)]; lathe((x+.012,y+.030,.898),[(.0215,0),(.0235,.002),(.0235,.013),(.020,.0175),(0,.0175)],'yellow',seg=40); [box((x+.012+.0236*math.cos(a),y+.030+.0236*math.sin(a),.9055),(.0024,.0034,.0110),'yellow',.0006,(0,0,math.degrees(a))) for a in [2*math.pi*i/20 for i in range(20)]]; label((x+.012,y+.030,.9158),(.026,.016),'L_dot')
    for k in range(4): tube([(x-.01+k*.012,y+.05,.79),(x+.03+k*.012,y+.085,.775-k*.006),(x+.07+k*.010,y+.12,.74-k*.008),(x+.085+k*.008,y+.19,.66)],.0030,'zinc',n=10,seg=8)
def odds():
    # air conditioning lines with their caps, conduits along the wings, small cables here and there
    tube([(.52,1.80,.60),(.525,1.79,.72),(.500,1.775,.775),(.455,1.840,.770),(.44,1.93,.70)],.0082,'alusmooth',n=12,seg=14); cyl((.516,1.782,.792),.0095,.022,'gloss',seg=20); tube([(.50,1.84,.60),(.495,1.835,.70),(.475,1.86,.735),(.455,1.93,.72)],.0125,'alusmooth',n=12,seg=14); cyl((.486,1.843,.748),.0095,.022,'blue',seg=20)
    for q in(-1,1): conduit([(q*.655,1.50,.80),(q*.650,1.60,.79),(q*.630,1.70,.765),(q*.605,1.79,.735),(q*.57,1.86,.70)],.0085); [box((q*x,y,z),(.014,.018,.022),'gloss',.003) for x,y,z in((.655,1.545,.80),(.634,1.69,.77))]
    for i in range(10):
        a=V((rnd.uniform(.40,.50),rnd.uniform(1.56,1.76),rnd.uniform(.66,.74))); cable([a,a+V((rnd.uniform(-.03,.05),.05,rnd.uniform(.0,.05))),a+V((rnd.uniform(-.02,.05),.11,rnd.uniform(-.03,.02))),a+V((rnd.uniform(-.02,.03),.18,-.06))],rnd.choice([.003,.0042,.0055]),rnd.choice(['rubber','rubber','plastic','gloss']))
    for i in range(12):
        a=V((rnd.uniform(-.27,-.17),rnd.uniform(1.56,1.72),rnd.uniform(.66,.76))); cable([a,a+V((rnd.uniform(-.05,.05),.05,rnd.uniform(-.02,.03))),a+V((rnd.uniform(-.06,.04),.11,rnd.uniform(-.05,.0))),a+V((rnd.uniform(-.05,.05),.17,-.09))],rnd.choice([.003,.0042,.006]),rnd.choice(['rubber','rubber','plastic','tan']))
    box((-.20,1.60,.62),(.16,.22,.14),'alu',.02); [box((-.27+i*.024,1.60,.695),(.005,.20,.012),'alu',.002) for i in range(7)]; [bolt((-.265+i*.05,1.70,.694),.008) for i in range(4)]
    plug((-.165,1.795,.775),(0,0,-20),(.040,.028,.024),lead=[(-.13,1.83,.77),(-.11,1.90,.745)]); plug((-.235,1.66,.780),(0,0,70),(.034,.024,.022),lead=[(-.235,1.70,.77),(-.225,1.76,.735)])

def under(o_bonnet,top):
    """The bonnet's inner side: pressed frame in the car's colour, sound mat with its quilting and clips, seal, striker."""
    a0=len(ALL); U=lambda d:(lambda x,y: top(x,y)-d)
    def patch(outline,prof,mat,d): # heights go down from the skin
        return slab(outline,[(i,-h) for i,h in prof],mat,top=U(d),fine=.045)
    fr=rpoly([(-.655,1.335),(-.30,1.375),(.30,1.375),(.655,1.335),(.640,1.62),(.560,1.99),(.475,2.115),(.30,2.165),(-.30,2.165),(-.475,2.115),(-.560,1.99),(-.640,1.62)],.05)
    patch(fr,[(-.012,.002),(0,.012),(.010,.020),(.030,.021)],'paint',.0)
    # beads pressed into the frame around the mat
    mat=rpoly([(-.520,1.430),(-.20,1.462),(.20,1.462),(.520,1.430),(.505,1.66),(.440,1.900),(.360,1.985),(.18,2.020),(-.18,2.020),(-.360,1.985),(-.440,1.900),(-.505,1.66)],.035)
    patch(inset(dense(mat),-.022),[(0,.018),(.004,.026),(.012,.027)],'paint',.0); patch(mat,[(0,.022),(.002,.031),(.010,.037),(.022,.0385)],'felt',.0)
    quilts=[rpoly([(-.430,1.500),(-.145,1.525),(-.145,1.690),(-.440,1.690)],.030),rpoly([(.145,1.525),(.430,1.500),(.440,1.690),(.145,1.690)],.030),rpoly([(-.105,1.530),(.105,1.530),(.105,1.690),(-.105,1.690)],.028),rpoly([(-.425,1.735),(-.145,1.735),(-.145,1.955),(-.300,1.935),(-.375,1.880)],.030),rpoly([(.145,1.735),(.425,1.735),(.375,1.880),(.300,1.935),(.145,1.955)],.030),rpoly([(-.105,1.735),(.105,1.735),(.105,1.965),(-.105,1.965)],.028)]
    for q in quilts: patch(q,[(0,.036),(.006,.0405),(.018,.0455),(.034,.0465)],'feltlt',.0)
    def on(x,y,h): return (x,y,top(x,y)-h)
    for x,y in((-.478,1.485),(.478,1.485),(-.485,1.64),(.485,1.64),(-.452,1.80),(.452,1.80),(-.385,1.945),(.385,1.945),(-.125,1.495),(.125,1.495),(-.125,1.995),(.125,1.995),(-.125,1.712),(.125,1.712)): lathe(on(x,y,.0385),[(.0135,0),(.0135,-.003),(.009,-.0055),(0,-.0055)],'gloss',seg=24)
    for y in(2.085,): tube([on(x,y+.03-.10*abs(x)**2.2,.026) for x in(-.44,-.33,-.2,-.07,.07,.2,.33,.44)],.0065,'rubber',n=8,seg=12)
    box(on(0,2.098,.026),(.10,.055,.006),'zinc',.002); tube([on(-.022,2.110,.028),on(-.022,2.112,.060),on(0,2.113,.070),on(.022,2.112,.060),on(.022,2.110,.028)],.0045,'steel',n=8,seg=12); [bolt(on(x,2.092,.030),.006,'zinc',(180,0,0)) for x in(-.036,.036)]
    for q in(-1,1): box(on(q*.560,1.420,.030),(.060,.110,.010),'zinc',.003); [bolt(on(q*.560,y,.036),.007,'zinc',(180,0,0)) for y in(1.39,1.45)]; cable([on(q*.12,1.415,.028),on(q*.22,1.420,.030),on(q*.35,1.412,.030),on(q*.50,1.375,.030)],.0045); box(on(q*.24,1.405,.030),(.030,.018,.012),'gloss',.003)
    return ALL[a0:]
def build(ring,top):
    materials(); r=shell(ring); towers(); rear(r); front(r); cover(); block(); intake(); airbox(); battery(); washer(); coolant(); brakes(); odds(); bay=list(ALL); u=under(None,top); return bay,u
