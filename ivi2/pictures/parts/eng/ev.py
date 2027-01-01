"""What makes the car electric: closed nose, no exhausts, a boot under the bonnet, the charge port with its plug, the battery in the floor.
Coordinates as in engine.py: x to the car's right, y forward, z up, metres."""
import bpy,bmesh,math,random
from mathutils import Vector as V, Matrix, Euler
import engine as E
from engine import M,m,mesh,box,cyl,lathe,tube,slab,rect,rpoly,inset,dense,spline,bolt,cable,conduit,words,label,place,keep,ALL,ribbed

def isles(o,near):
    """The loose pieces of [o] of which every corner satisfies [near]."""
    mw=o.matrix_world; bm=bmesh.new(); bm.from_mesh(o.data); pos={}; key=lambda v:tuple(round(c,4) for c in v.co); cand=[v for v in bm.verts if near(mw@v.co)]
    for v in bm.verts: pos.setdefault(key(v),[]).append(v)
    seen=set(); out=[]
    for v0 in cand:
        if v0 in seen: continue
        st=[v0]; seen.add(v0); isle=[]; whole=True
        while st:
            v=st.pop(); isle.append(v); whole=whole and near(mw@v.co)
            for w in [e.other_vert(v) for e in v.link_edges]+pos[key(v)]:
                if w not in seen: seen.add(w); st.append(w)
        if whole: out.append(isle)
    return bm,out
def hubs(s):
    """The maker's sign in the middle of each wheel goes; a plain cap takes its place."""
    for n,y,q in(('Object_192',1.455,1),('Object_197',1.455,-1),('Object_202',-1.225,1),('Object_207',-1.225,-1)):
        o=bpy.data.objects[n]; bm,L=isles(o,lambda p:math.hypot(p.y-y,p.z-.33)<.042); out=[v for l in L for v in l]; xs=[abs((o.matrix_world@v.co).x) for v in out] or [.86]; face=max(xs); print('hub',n,len(L),[len(l) for l in L],'x %.3f..%.3f'%(min(xs),face))
        if out: bmesh.ops.delete(bm,geom=out,context='VERTS'); bm.to_mesh(o.data)
        bm.free(); r=.0335; lathe((q*(face-.010),y,.33),[(r+.002,-.010),(r+.002,.002),(r,.0055),(r-.003,.0070),(r*.6,.0090),(0,.0098)],'capblack',(0,90*q,0),48)
def nose(s,rays):
    """The upper grille closed with a panel in the car's colour; rays(x,z) gives the depth of the nose there."""
    X=[-.487+i*.974/72 for i in range(73)]; top=lambda x:.7015+.012*max(0,(abs(x)-.38)/.12)**2; low=lambda x:.6335; yt={}; yb={}
    for x in X:
        a=max([rays(x+d,top(x)+.006) for d in(-.01,0,.01)]); b=max([rays(x+d,z) for d in(-.012,0,.012) for z in(.624,.628)]); yt[x]=a; yb[x]=b
    for d in(yt,yb):   # behind the sign: straight on from both sides
        g=[x for x in X if .135<abs(x)<.19]; h=lambda x: sum(d[k] for k in g if k>0)/sum(k>0 for k in g); w=h(0); [d.__setitem__(x,w+.006*(1-(x/.15)**2)) for x in X if abs(x)<.14]
    sm=lambda d,x:sum(d[min(X,key=lambda q:abs(q-x-k))] for k in(-.05,-.03,-.015,0,.015,.03,.05))/7
    N=12; vs=[]
    for j in range(N+1):
        t=j/N
        for x in X: z=low(x)+(top(x)-low(x))*t; y=sm(yb,x)+(sm(yt,x)-sm(yb,x))*t+.0060*math.sin(math.pi*t)**.8-.0045-.012*max(0,(abs(x)-.455)/.032)**2-.018*max(0,1-abs(x)/.115); vs.append(V((x,y,z)))
    n=len(X); o=mesh('nose',vs,[(j*n+i,j*n+i+1,(j+1)*n+i+1,(j+1)*n+i) for j in range(N) for i in range(n-1)],'noseq',angle=180)
    # two fine lines across it, and a slim dark joint around
    for t,r in((.0,.0022),(1.,.0022)): tube([vs[int(t*N)*n+i]+V((0,.0005,0)) for i in range(0,n,4)],r,'gloss',n=4,seg=8)
    for q in(0,n-1): tube([vs[j*n+q] for j in range(0,N+1,2)],.0022,'gloss',n=4,seg=8)
    return o
def exhausts(s):
    """The pipes go, and the two openings in the bumper are closed with panels that follow it."""
    for n in('Object_244','Object_246'): bpy.data.objects.remove(bpy.data.objects[n])
    bpy.context.view_layer.update(); dg=bpy.context.evaluated_depsgraph_get()
    def back(x,z):
        h=s.ray_cast(dg,V((x,-3.4,z)),V((0,1,0))); return h[1].y if h[0] else None
    for q in(-1,1):
        X=[q*(.384+i*.212/18) for i in range(19)]; Z=[.311+j*.110/10 for j in range(11)]; lip=[]
        for x in X:      # the rim above the opening gives the line of the bumper there
            c=[back(x,z) for z in(.405,.412,.420,.428)]; c=[v for v in c if v is not None]; lip.append(min(c) if c else -2.27)
        lip=[sum(lip[max(0,k-2):k+3])/len(lip[max(0,k-2):k+3]) for k in range(len(lip))]
        vs=[]
        for j,z in enumerate(Z):
            for i,x in enumerate(X): u=abs(i-9)/9; v=j/10; vs.append(V((x,lip[i]+.016+.050*(1-v)**1.6+.030*max(0,u-.72)/.28,z)))
        n=len(X); mesh('blank',vs,[(j*n+i,j*n+i+1,(j+1)*n+i+1,(j+1)*n+i) for j in range(10) for i in range(n-1)],'trim',angle=180)
        # the same fins as beside it run on over the panel
        for k in range(3): z=.326+k*.023; tube([V((x,lip[i]+.012+.050*(1-(z-.311)/.110)**1.6,z)) for i,x in enumerate(X) if 3<=i<=15],.0042,'trimlt',n=3,seg=8)
def materials():
    E.materials(); M('capblack','#0c0d0e',.30,.2,coat=.5); p=M('noseq','#a9adb1',.33,.75,coat=1); b=next(n for n in p.node_tree.nodes if n.type=='BSDF_PRINCIPLED'); b.inputs['Coat Roughness'].default_value=.03
    M('trim','#141517',.62,bump=('noise',1300,.22,.0007)); M('trimlt','#1e2022',.60,bump=('noise',1300,.22,.0007)); M('carpet','#17181a',.98,sheen=.6,bump=('noise',620,.9,.0024)); M('bag','#2b2e31',.86,sheen=.25,bump=('weave',300,.8,.0010)); M('orange','#e8590c',.42,coat=.2); M('led','#ffffff',.3); M('port','#101113',.42,bump=('noise',900,.08,.0006)); M('brass','#caa14b',.30,1); M('hole','#020203',.9); M('blueacc','#2f7fe0',.30,coat=.5)
# ------------------------------------------------------------------ the boot under the bonnet
def frunk(ring,top,lamp=6.0):
    """Everything technical lies under covers; in the middle a deep tub, lined with carpet."""
    E.EV=True; a0=len(ALL); r=E.shell(ring); E.rear(r)
    # behind the cowl the foil and wiring of the petrol car are hidden by the cover
    E.front(r)
    tubo=rpoly([(-.430,1.500),(.430,1.500),(.405,1.930),(.330,1.985),(-.330,1.985),(-.405,1.930)],[.075,.075,.07,.06,.06,.07],9); T=dense(tubo,.014); L=len(T); face=lambda x,y: min(top(x*.985,y),.985)-.060-.014*max(0,(abs(x)-.42)/.2)
    # the cover: from the tub's lip out to the wings, the cowl and the lock carrier
    c=V((0,1.735,0)); out=[]
    for x,y in T:
        d=V((x,y,0))-c; k=9
        for hx,hy,s_ in((.640,0,'x'),(0,2.045,'f'),(0,1.378,'r')):
            if s_=='x' and abs(d.x)>1e-6: k=min(k,(.640-.10*max(0,(y-1.72)/.35))/abs(d.x))
            if s_=='f' and d.y>1e-6: k=min(k,(hy-c.y)/d.y)
            if s_=='r' and d.y<-1e-6: k=min(k,(hy-c.y)/d.y)
        p=c+d*k; out.append((p.x,p.y))
    for _ in range(5): out=[((out[i-1][0]+2*out[i][0]+out[(i+1)%L][0])/4,(out[i-1][1]+2*out[i][1]+out[(i+1)%L][1])/4) for i in range(L)]
    R=9; vs=[]
    for j in range(R+1):
        t=j/R
        for i in range(L):
            x=T[i][0]+(out[i][0]-T[i][0])*t; y=T[i][1]+(out[i][1]-T[i][1])*t; h=face(x,y)+.0085*math.exp(-((t-.10)/.09)**2)-.030*max(0,t-.86)/.14; vs.append(V((x,y,h)))
    mesh('cover',vs,[(j*L+i,j*L+(i+1)%L,(j+1)*L+(i+1)%L,(j+1)*L+i) for j in range(R) for i in range(L)],'trim',angle=50)
    # seams that part the cover into pieces, and its clips
    def on(x,y,d=.0): return V((x,y,face(x,y)+d))
    for q in(-1,1):
        tube([on(q*(.445+.021*i),1.985+.006*i,.0015) for i in range(8)],.0024,'hole',n=3,seg=6); tube([on(q*(.452+.020*i),1.545-.013*i,.0015) for i in range(9)],.0024,'hole',n=3,seg=6)
        for x,y in((.505,1.60),(.520,1.86),(.470,2.010)): lathe(on(q*x,y,.001),[(.0125,0),(.0125,.0025),(.010,.0045),(0,.0045)],'gloss',seg=24); box(on(q*x,y,.0057),(.012,.0022,.0012),'hole',0)
    for x in(-.22,0,.22): lathe(on(x,1.452,.001),[(.0125,0),(.0125,.0025),(.010,.0045),(0,.0045)],'gloss',seg=24)
    # service lids: washer (blue) in front on the left, brake fluid and 12 V under a lid on the right
    def lid(x0,y0,x1,y1,name=None):
        o=rect(x0,y0,x1,y1,.018); cx,cy=(x0+x1)/2,(y0+y1)/2; slab(o,[(-.003,-.004),(-.003,.0012)],'hole',top=face); slab(o,[(0,-.004),(0,.0035),(.002,.0055),(.006,.0060)],'trimlt',top=face); slab(rect(cx-.030,y1-.014,cx+.030,y1+.004,.006),[(0,-.002),(0,.0062),(.002,.0080)],'trimlt',top=face)
    lid(.470,1.640,.585,1.800); lid(-.590,1.600,-.470,1.740); wx,wy=-.545,1.905; w=on(wx,wy); lathe(w,[(.038,-.02),(.038,.003),(.034,.006),(.031,.004)],'trimlt',seg=48); lathe(w+V((0,0,.002)),[(.0295,0),(.0295,.012),(.026,.016),(.010,.0165),(0,.0165)],'blue',seg=48); label(w+V((0,0,.0190)),(.034,.034),'L_wash')
    # the tub itself: lip, seal, walls, floor
    z=lambda x,y: face(x,y); deep=.262
    def bowl(prof,mat_,name):
        vs=[]; 
        for d,h,flat in prof:
            for x,y in inset(T,d): vs.append(V((x,y,(z(x,y)*(1-flat)+(.865-.0)*flat)+h)))
        P=len(prof); fs=[(j*L+i,j*L+(i+1)%L,(j+1)*L+(i+1)%L,(j+1)*L+i) for j in range(P-1) for i in range(L)]; return vs,fs
    vs,fs=bowl([(-.004,.007,0),(.004,.012,0),(.012,.010,0),(.016,-.004,0),(.018,-.060,0)],'trimlt','lip'); mesh('lip',vs,fs,'trimlt',angle=40)
    seal=[V((x,y,z(x,y)+.0150)) for x,y in inset(T,-.0165)]; tube(seal[::3],.0082,'rubber',n=4,seg=14,closed=True)
    vs,fs=bowl([(.018,-.058,0),(.028,-.120,.4),(.036,-.150,.8),(.040,-.156,.85),(.050,-deep+.030,1),(.078,-deep+.006,1),(.105,-deep,1)],'carpet','walls'); n=len(vs); mesh('walls',vs,fs,'carpet',angle=60)
    fl=[v.copy() for v in vs[-L:]]; mesh('floorpan',fl,[tuple(range(L))],'carpet'); zf=.865-deep
    # a rubber mat with ribs, the car's name in it
    mat_=rect(-.270,1.610,.270,1.870,.03); slab(mat_,[(0,0),(0,.006),(.003,.008),(.008,.0075)],'trimlt',(0,0,zf)); [box((0,1.632+i*.0148,zf+.0088),(.50 if not 5<=i<=10 else .0,.0042,.0025),'trimlt',.001) for i in range(16) if not 5<=i<=10]; [box((q*.195,1.632+i*.0148,zf+.0088),(.11,.0042,.0025),'trimlt',.001) for q in(-1,1) for i in range(5,11)]; words('GMS',(0,1.742,zf+.0080),.105,'steel',.0014)
    # light under the rear lip, release handle that glows, hooks
    a=V((0,1.5315,.842)); box(a,(.230,.010,.017),'gloss',.003); box(a+V((0,.0055,0)),(.206,.003,.009),'ledon',.001)
    for q in(-1,1): [box((q*(.150+i*.040),1.5345,.745),(.007,.006,.085),'trim',.002) for i in range(6)]
    b=V((-.383,1.690,.775)); box(b,(.012,.070,.044),'gloss',.005); box(b+V((.007,0,0)),(.004,.044,.018),'ledsoft',.002)
    for q in(-1,1): h=V((q*.378,1.850,.775)); tube([h+V((0,-.02,0)),h+V((-q*.018,-.018,-.004)),h+V((-q*.020,.0,-.022)),h+V((-q*.018,.018,-.004)),h+V((0,.02,0))],.0035,'steel',n=6,seg=10)
    # the charging cable in its bag, half open, and a warning triangle in its case
    q0=len(ALL); bag=rect(-.155,-.095,.155,.095,.045); slab(bag,[(.012,0),(0,.012),(-.004,.045),(.002,.078),(.014,.090),(.026,.092)],'bag',(0,0,0)); slab(rect(-.120,-.062,.120,.062,.035),[(0,.086),(0,.0935),(.006,.0935),(.010,.060)],'hole')
    for k in range(4): rx=.098-k*.004; ry=.044-k*.003; tube([(rx*math.cos(a),ry*math.sin(a),.082+k*.0115+.003*math.sin(3*a+k)) for a in[2*math.pi*i/20 for i in range(20)]],.0082,'orange' if k%2==0 else 'hose',n=4,seg=12,closed=True)
    tube([(-.150,-.03,.070),(-.120,-.035,.118),(-.02,-.040,.140),(.09,-.036,.122),(.150,-.03,.070)],.011,'bag',n=10,seg=10,flat=.45); box((.06,.093,.05),(.050,.006,.022),'trimlt',.002)
    for o in ALL[q0:]: o.matrix_world=Matrix.Translation(V((-.185,1.665,zf+.010)))@Euler((0,0,math.radians(9))).to_matrix().to_4x4()@o.matrix_world
    box((.235,1.905,zf+.028),(.250,.044,.050),'red',.008,(0,0,-3)); box((.235,1.905,zf+.0545),(.150,.020,.002),'white',.0006,(0,0,-3))
    return ALL[a0:]
# ------------------------------------------------------------------ the charge port
def socket(o,q=-1):
    """A CCS2 socket looking to the side q; o: the middle of its face. Returns the parts, and the light ring apart."""
    a0=len(ALL); R=Matrix.Translation(V(o))@Matrix.Rotation(math.radians(90*q),4,'Y')@Matrix.Rotation(math.radians(90*q),4,'Z') # local: z out of the car, x to the side, y up
    plate=rpoly([(-.052,.052),(.052,.052),(.052,-.020),(.044,-.078),(-.044,-.078),(-.052,-.020)],[.030,.030,.02,.022,.022,.02],7); slab(plate,[(0,-.05),(0,.000),(.002,.003),(.005,.004)],'port')
    flat=[(.0315*math.cos(a),min(.0315*math.sin(a),.0235)) for a in[2*math.pi*i/56 for i in range(56)]]
    def recess(outl,cx,cy,d=.030):
        s_=[(x+cx,y+cy) for x,y in outl]; slab(inset(dense(s_,.004),-.0045),[(0,.002),(0,.0085),(.0015,.0100),(.0045,.0100)],'gloss'); slab(s_,[(0,.0102),(0,.0101)],'hole')
    recess(flat,0,.014); pins=[(-.0085,.0135,.0024),(.0085,.0135,.0024),(-.0165,-.001,.0040),(0,-.0035,.0044),(.0165,-.001,.0040),(-.0095,-.0165,.0040),(.0095,-.0165,.0040)]
    for x,y,r in pins: lathe((x,y+.014,.0103),[(r*1.75,0),(r*1.75,.0040),(r*1.35,.0046),(r*1.05,.0030),(r*1.05,-.001)],'port',seg=24); cyl((x,y+.014,.0112),r*.62,.004,'brass',seg=16,bevel=.0004)
    dc=rpoly([(-.036,.0145),(.036,.0145),(.036,-.0145),(-.036,-.0145)],.0143,8); recess(dc,0,-.0445)
    for x in(-.0195,.0195): lathe((x,-.0445,.0103),[(.0118,0),(.0118,.0045),(.0098,.0052),(.0078,.0035),(.0078,-.001)],'port',seg=32); cyl((x,-.0445,.0115),.0050,.004,'brass',seg=20,bevel=.0004)
    bodyp=ALL[a0:]; a1=len(ALL); ring=inset(dense(plate,.006),-.0045); tube([(x,y,.0030) for x,y in ring][::3],.0026,'led',n=3,seg=10,closed=True); light=ALL[a1:]
    for x in bodyp+light: x.matrix_world=R@x.matrix_world
    return bodyp,light,R
def plug(R,ground=.02):
    """The fast charger's plug with its cable, seated in the socket whose frame is R."""
    a0=len(ALL); head=rpoly([(-.040,.044),(.040,.044),(.042,-.018),(.038,-.066),(-.038,-.066),(-.042,-.018)],[.026,.026,.02,.018,.018,.02],7); slab(head,[(.003,.006),(0,.010),(0,.052),(.004,.060),(.012,.066),(.018,.067)],'gloss'); slab(inset(dense(head),-.002),[(0,.030),(0,.036)],'trimlt')
    # the grip bends down and away from the car
    H=[(0,-.012,.050),(0,-.012,.095),(0,-.020,.135),(0,-.046,.170),(0,-.086,.190),(0,-.130,.198)]; tube(H,.0255,'port',n=12,seg=28,rf=lambda d,u:1.12-.26*math.sin(math.pi*min(1,u*1.05))**1.2); tube([(0,-.040,.166),(0,-.072,.184),(0,-.104,.193)],.0268,'rubber',n=10,seg=28,rf=ribbed(.0085,.05)); box((0,.014,.112),(.022,.012,.034),'orange',.004,(62,0,0)); slab(rect(-.018,-.0045,.018,.0045,.003),[(0,0),(0,.0012)],'white',(0,-.030,.0672))
    C=[(0,-.126,.197),(0,-.175,.202),(0,-.240,.200)]; tube(C,.0205,'rubber',n=10,seg=20,rf=ribbed(.011,.10))
    parts=ALL[a0:]
    for x in parts: x.matrix_world=R@x.matrix_world
    e=R@V((0,-.225,.201)); out=(R.to_3x3()@V((0,0,1))).normalized(); w=[e,e+V((0,0,-.10))+out*.010,e+V((0,0,-.30))+out*.035+V((0,.03,0)),e+V((0,0,-.52))+out*.10+V((0,.10,0)),V((e.x,e.y,ground))+out*.24+V((0,.24,.03)),V((e.x,e.y,ground))+out*.48+V((0,.55,0)),V((e.x,e.y,ground))+out*.80+V((0,1.2,0)),V((e.x,e.y,ground))+out*1.3+V((0,2.6,0))]
    a1=len(ALL); tube(w,.0158,'hose',n=16,seg=20); parts+=ALL[a1:]; return parts,out
