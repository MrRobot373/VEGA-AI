"""The battery in the floor: a dark car, and what shines through it. usage: cells.py car|case|fill percent samples threads [steps]"""
import sys,json; sys.path[:0]=['/gem-work/eng','/gem-work']; from scene import *
job,k,n,th=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),int(sys.argv[4]); steps=[int(v) for v in sys.argv[5].split(',')] if len(sys.argv)>5 else []
s=load(); surfaces(); fl=floor(s); bpy.context.view_layer.update(); plain(s); s.render.threads=th; import engine,ev; from engine import box,cyl,tube,lathe,slab,rect,mesh,m; from bpy_extras.object_utils import world_to_camera_view as wv
ev.materials(); ev.hubs(s); bpy.context.view_layer.update(); dg=bpy.context.evaluated_depsgraph_get()
def depth(x,z):
    y=3.4
    for _ in range(12):
        h=s.ray_cast(dg,V((x,y,z)),V((0,-1,0)))
        if not h[0]: return 0
        if not(h[4].name.startswith('badge') or h[4].name=='b' or h[4].name.startswith('b.')): return h[1].y
        y=h[1].y-.0004
    return 0
ev.nose(s,depth); ev.exhausts(s); car=[o for o in bpy.data.objects if o.type in('MESH','FONT') and o is not fl]
o=cam(s,(4.9,3.55,-5.0),(-.02,.42,-.02),22.5,shift=.222); bpy.context.view_layer.update()
two=lambda p:(lambda q:(round(q.x*1280,1),round((1-q.y)*720,1)))(wv(s,o,V(p)))
# ---- the pack: tray, frame, two rows of modules, each of prismatic cells
a0=len(engine.ALL); M=engine.M; cellm=M('cell','#dfe6ea',.35); on=M('cellon','#ffffff',.4); X0,X1,Y0,Y1,Z=.055,.560,-.860,.980,.235
slab(rect(-.63,-.93,.63,1.05,.09),[(.02,-.075),(0,-.06),(0,-.006),(.006,.0),(.020,.0)],'alu',(0,0,Z-.025)); slab(rect(-.60,-.90,.60,1.02,.075),[(0,.0),(0,.012),(.006,.014),(.014,.0135)],'trim',(0,0,Z-.025))
for q in(-1,1): box((q*.645,.06,Z-.045),(.030,1.80,.050),'alu',.008); [cyl((q*.645,-.78+i*.21,Z-.017),.008,.008,'steel',seg=6) for i in range(9)]
rows=6; per=10; L=(Y1-Y0)/rows; cells=[]
for q in(-1,1):
    for r in range(rows):
        y0=Y0+r*L+.012; y1=Y0+(r+1)*L-.012; box((q*(X0+X1)/2,(y0+y1)/2,Z+.004),(X1-X0+.012,y1-y0+.010,.030),'plastic',.004)
        for c in range(per):
            y=y0+(c+.5)*(y1-y0)/per; b=box((q*(X0+X1)/2,y,Z+.020),(X1-X0-.012,(y1-y0)/per-.0045,.018),'cell',.0025); cells.append((r*per+c,b))
        for x in(X0+.09,X1-.09): box((q*x,(y0+y1)/2,Z+.0305),(.022,y1-y0-.012,.003),'brass',.001)
box((0,.06,Z+.012),(.070,1.80,.040),'trimlt',.008)     # the middle beam with the cables
# ---- motor at the rear axle, charger above it, cables
mo=(0,-1.225,.335); cyl((.10,mo[1],mo[2]),.118,.27,'alusmooth',(0,90,0),64,.012); [lathe((-.02+i*.030,mo[1],mo[2]),[(.118,-.003),(.124,-.002),(.124,.002),(.118,.003)],'alusmooth',(0,90,0),64) for i in range(9)]; cyl((-.12,mo[1]+.02,mo[2]),.140,.17,'alu',(0,90,0),48,.02); cyl((-.12,mo[1]+.13,mo[2]-.01),.085,.15,'alu',(0,90,0),40,.02); box((.06,mo[1]+.02,mo[2]+.150),(.30,.22,.085),'alusmooth',.014)
for q in(-1,1): cyl((q*.46,mo[1],mo[2]),.019,.46,'steel',(0,90,0),24)
box((-.36,-1.52,.52),(.34,.24,.085),'alusmooth',.012)
CH=[(-.79,-1.36,.862),(-.72,-1.40,.80),(-.60,-1.47,.66),(-.46,-1.52,.565),(-.30,-1.44,.50),(-.16,-1.18,.52),(-.04,-1.00,.40),(0,-.92,.29),(0,-.80,.262)]; DR=[(.0,-.80,.262),(.02,-.93,.29),(.06,-1.02,.40),(.08,-1.12,.475),(.08,-1.225,.44)]
tube(CH,.0145,'orange',n=10,seg=14); tube([V(p)+V((.03,0,.004)) for p in DR],.0135,'orange',n=10,seg=14); tube([V(p)+V((-.012,0,.004)) for p in DR],.0135,'orange',n=10,seg=14); tube([(0,.93,.262),(0,1.06,.30),(.02,1.20,.42),(.05,1.32,.52)],.011,'orange',n=10,seg=12); box((.06,1.40,.56),(.34,.20,.12),'alusmooth',.016)
pack=engine.ALL[a0:]
from engine import spline
if job=='points':
    f=lambda P,n_: [two(p) for p in spline(P,n_)]; print('CHARGE',f(CH,5)); print('DRIVE',f(DR,6)); print('BOX',[two(p) for p in((-.63,-.93,Z),(.63,-.93,Z),(.63,1.05,Z),(-.63,1.05,Z))]); print('PORT',two((-.80,-1.36,.862)),'MOTOR',two((.0,-1.225,.45))); sys.exit()
bn=next(x for x in on.node_tree.nodes if x.type=='BSDF_PRINCIPLED'); bn.inputs['Emission Color'].default_value=(1,1,1,1); bn.inputs['Emission Strength'].default_value=2.2
if job=='car':
    for x in pack: x.hide_render=True
    world(s,(.010,.011,.0125),1.0); A=[area(s,(-4.6,3.2,2.5),(0,.6,0),1.0,7,230),area(s,(0,5.6,3.5),(0,.6,0),7,.6,90),area(s,(6.5,2.0,-1.5),(0,.6,-.3),6,.5,60),area(s,(-2.5,3.8,-6.5),(0,.6,-1),5,.6,110)]; A[1].visible_glossy=False; fl.visible_glossy=True; fl.data.materials[0].node_tree.nodes['Principled BSDF'].inputs['Roughness'].default_value=.95; fl.data.materials[0].node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value=.05
    go(s,'n_pack.png',n,k,view='AgX')
else:
    for x in car+[fl]: x.hide_render=True
    if job=='case': world(s,(.05,.053,.058),1.); A=[area(s,(3,5,-2),(0,.3,0),3,6,300),area(s,(-4,4,1),(0,.3,0),3,6,220)]; [setattr(b,'hide_render',False) for _,b in cells]; go(s,'n_packcase.png',n,k,view='AgX',alpha=True)
    for i in steps:
        world(s,(0,0,0),0); [setattr(x,'hide_render',True) for x in bpy.data.objects if x.type=='LIGHT']; bn.inputs['Emission Strength'].default_value=1.3
        for j,b in cells: b.data.materials.clear(); b.data.materials.append(on if j<rows*per*i/10 else m('hole'))
        go(s,f'n_packfill_{i}.png',n,k,view='AgX')
print('OK')
