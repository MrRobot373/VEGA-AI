"""The left rear quarter: fuel flap (petrol) or charge port with its plug (electric).
usage: port.py pet|ev  look|frames  percent samples threads [--steps ..]"""
import sys; sys.path[:0]=['/gem-work/eng','/gem-work']; car,job,k_,n_s,th=sys.argv[1:6]; A_=sys.argv[:]; sys.argv=['x','none',k_,'0',th]
src=open('/gem-work/new.py').read(); exec(src.split("if what=='bonnet':")[0]); import engine, ev
ev.materials(); flap=src.split("elif what=='flap':\n")[1].split("elif what=='glove':")[0]; import textwrap; flap=textwrap.dedent(flap)
head,rest=flap.split("x=mid.x+.062;"); neck,after=rest.split("pad=lined(")
exec(head)
if car=='pet': exec("x=mid.x+.062;"+neck)
exec("pad=lined("+after.split("def pose(t)")[0]); ev.hubs(s)
# the cut follows the body's coarse faces: a rubber edge around lid and opening makes it smooth
rg=[p.copy() for p in ring]; L_=len(rg); per=[0]
for i in range(L_): per.append(per[-1]+(rg[(i+1)%L_]-rg[i]).length)
def along(d):
    d%=per[-1]; i=next(j for j in range(L_) if per[j+1]>=d); u=(d-per[i])/max(1e-9,per[i+1]-per[i]); return rg[i].lerp(rg[(i+1)%L_],u)
even=[along(per[-1]*i/64) for i in range(64)]
for _ in range(3): even=[(even[i-1]+even[i]*2+even[(i+1)%64])/4 for i in range(64)]
n0=len(engine.ALL); engine.tube([p+V((-.0012,0,0)) for p in even],.0040,'gloss',n=3,seg=10,closed=True,name='edge'); lidedge=engine.ALL[n0]; engine.tube([p+V((.0022,(p.y-mid.y)*.018,(p.z-mid.z)*.03)) for p in even],.0042,'rubber',n=3,seg=10,closed=True,name='rim')
for x in list(bpy.data.objects):
    if x.name.startswith('pocket'): x.hide_render=True
def rings(L,mt,name,fan=True):
    """A smooth hollow or lid: rings of the outline, each (scale, how flat, depth)."""
    vs=[]; 
    for k,fl_,d in L: vs+=[V(((p.x*(1-fl_)+mid.x*fl_)+d,mid.y+(p.y-mid.y)*k,mid.z+(p.z-mid.z)*k)) for p in even]
    n=64; fs=[(j*n+i,j*n+(i+1)%n,(j+1)*n+(i+1)%n,(j+1)*n+i) for j in range(len(L)-1) for i in range(n)]
    if fan: fs.append(tuple((len(L)-1)*n+i for i in range(n)))
    return engine.mesh(name,vs,fs,mt,angle=42)
rings([(1.0,0,.002),(.985,0,.010),(.955,.1,.020),(.93,.4,.034),(.90,.8,.052),(.86,1,.072),(.80,1,.078)],'port','hollow')
lining=rings([(.965,0,.0035),(.955,0,.0085),(.925,0,.0105),(.90,.05,.0098)],'port','lining')
stick=engine.label((0,0,0),(.082,.038),engine.picture('L_port','pev.png' if car=='ev' else 'ppet.png')); pts=np.array([list(p) for p in even]); cc=pts.mean(0); Nn=np.linalg.svd(pts-cc)[2][2]; Nn=V(Nn*(1 if Nn[0]>0 else -1)); Uu=(V((0,0,1))-Nn*Nn.z).normalized(); Tt=Uu.cross(Nn)
stick.matrix_world=Matrix.Translation(V(cc)+Nn*.0165+Tt*-.012)@Matrix((( -Tt.x,-Uu.x,Nn.x,0),(-Tt.y,-Uu.y,Nn.y,0),(-Tt.z,-Uu.z,Nn.z,0),(0,0,0,1)))
parts=[fl,arm,lidedge,lining,stick]; pad.hide_render=True; pl=[]; ring_=[]
if car=='ev':
    o=V((mid.x+.040,mid.y-.004,mid.z+.004)); body_,ring_,R=ev.socket(o)
    pl,out=ev.plug(R)
    for x in pl: x.hide_render=True
hubs_=[o for o in engine.ALL if abs(abs(o.matrix_world.translation.x)-.85)<.03 and abs(o.matrix_world.translation.z-.33)<.02]
def pose(t): swing(parts,hinge,'Z',-math.radians(104)*t)
glow=engine.m('led').node_tree.nodes; glow=next(n for n in glow if n.type=='BSDF_PRINCIPLED'); glow.inputs['Emission Color'].default_value=(1,1,1,1)
def crop(x0,y0,x1,y1):
    r=s.render; r.use_border=True; r.use_crop_to_border=True; r.border_min_x=x0/1280; r.border_max_x=x1/1280; r.border_min_y=1-y1/720; r.border_max_y=1-y0/720
name={'pet':'flap','ev':'port'}[car]; k=int(k_); n=int(n_s); base=[x.matrix_world.copy() for x in pl]
def seat(t):   # the plug on its way in: straight out of the socket, 22 cm away at the start
    for x,b in zip(pl,base): x.hide_render=t<=0; x.matrix_world=Matrix.Translation(out*.22*(1-t))@b
if job=='look':
    pose(1.)
    if '--plug' in A_: seat(float(A_[A_.index('--plug')+1]))
    if '--crop' in A_: crop(*[int(v) for v in A_[A_.index('--crop')+1].split(',')])
    glow.inputs['Emission Strength'].default_value=1.2; go(s,f'e_{name}.png',n,k,view='AgX')
else:
    CR=(330,240,700,470)
    for st in A_[A_.index('--steps')+1].split(','):
        if st[0]=='p': i=int(st[1:]); pose(1.); seat(i/8); crop(330,240,760,720); go(s,f'n_plug_{i}.png',n,k,view='AgX')
        elif st=='light':
            # only the ring's own light, for the app to colour
            pose(1.); seat(1.)
            for l in A: l.hide_render=True
            s.world.node_tree.nodes['Background'].inputs[1].default_value=0; glow.inputs['Emission Strength'].default_value=5; crop(330,240,760,720); go(s,'n_portlight.png',n*2,k,view='AgX')
        else:
            i=int(st); pose(i/10); seat(0); crop(*CR); [setattr(o_,'hide_render',(i==0)) for o_ in engine.ALL[n0:] if o_ not in hubs_]
            if i: crop(*CR)
            go(s,f't_{name}_{i}.png',n,k,view='AgX')
print('OK')
