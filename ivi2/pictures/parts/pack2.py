import sys,os,json; from PIL import Image,ImageFilter,ImageDraw
import numpy as np
S='/gem-work/shots/'; O='/gem-work/pushed/ivi2/src/main/assets/look/'
INK=np.array([11,12,13.]); yy,xx=np.mgrid[0:720,0:1280]; what=sys.argv[1:]
arr=lambda p: np.asarray(Image.open(p).convert('RGB')).astype(float)
def save(a,n,q=86): Image.fromarray(a.clip(0,255).astype('uint8')).save(O+n+'.webp',quality=q)
def ramp(x0,x1): t=np.clip((x1-xx)/(x1-x0),0,1); t=t*t*(3-2*t); return t[...,None]
def smooth(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
def strip(name,crop,n,cols,light=None,feather=18,q=84):
    """All steps of a moving part in one picture; soft edges, so that a changed light doesn't show a border."""
    x0,y0,x1,y1=crop; w,h=x1-x0,y1-y0; rows=-(-n//cols); out=np.zeros((h*rows,w*cols,4)); ex=np.minimum(np.arange(w),np.arange(w)[::-1])[None,:].repeat(h,0).astype(float); ey=np.minimum(np.arange(h),np.arange(h)[::-1])[:,None].repeat(w,1).astype(float)
    if x0==0: ex=np.where(np.arange(w)[None,:]<w/2,1e9,ex)
    if y0==0: ey=np.where(np.arange(h)[:,None]<h/2,1e9,ey)
    if y1==720: ey=np.where(np.arange(h)[:,None]>=h/2,1e9,ey)
    a=smooth(0,feather,np.minimum(ex,ey))*255
    for i in range(1,n+1):
        p=np.asarray(Image.open(S+f'n_{name}_{i}.png').convert('RGB').resize((w,h),Image.LANCZOS)).astype(float)
        if light is not None: p=light(p,crop)
        r,c=(i-1)//cols,(i-1)%cols; out[r*h:(r+1)*h,c*w:(c+1)*w,:3]=p; out[r*h:(r+1)*h,c*w:(c+1)*w,3]=a
    Image.fromarray(out.clip(0,255).astype('uint8'),'RGBA').save(O+f'{name}_open.webp' if name!='mirD' and name!='mirP' else O+f'{name}.webp',quality=q); print(name,f'Strip({x0}, {y0}, {x1}, {y1}, {n}, {cols})',os.path.getsize(O+(f'{name}_open.webp' if not name.startswith('mir') else f'{name}.webp')))
def fade(x0,x1):
    R=ramp(x0,x1)
    return lambda p,c: INK*(1-R[c[1]:c[3],c[0]:c[2]])+p*R[c[1]:c[3],c[0]:c[2]]
def base(name,f,q=88): save(f(np.asarray(Image.open(S+f'n_{name}_0.png').convert('RGB').resize((1280,720),Image.LANCZOS)).astype(float),(0,0,1280,720)),name,q)
if 'flap' in what: f=fade(860,1180); base('flap',f); strip('flap',(330,240,700,470),10,1,f)
if 'glove' in what: f=fade(780,1120); base('glove',f); strip('glove',(130,170,740,560),10,2,f)
if 'bonnet' in what: f=fade(850,985); base('bonnet',f); strip('bonnet',(50,16,876,656),10,2,f,feather=10)
if 'mirrors' in what:
    # as pack.py darkens the studio floor of the front picture
    m=Image.new('L',(1280,720),0); d=ImageDraw.Draw(m); d.polygon([(34,300),(40,190),(130,120),(230,104),(330,104),(530,112),(600,170),(660,200),(770,260),(812,330),(835,400),(828,470),(700,520),(520,520),(400,540),(300,545),(250,480),(110,420),(60,390)],fill=255)
    k=np.asarray(m.filter(ImageFilter.GaussianBlur(16))).astype(float)/255; k=(k+(1-k)*.20)[...,None]; f=lambda p,c: p*k[c[1]:c[3],c[0]:c[2]]
    strip('mirD',(140,186,268,262),8,1,f,6); strip('mirP',(590,176,680,236),8,1,f,6)
if 'belts' in what:
    f=fade(740,900); a=np.asarray(Image.open(S+'n_belts_0.png').convert('RGB').resize((1280,720),Image.LANCZOS)).astype(float)*.86; save(f(a,(0,0,1280,720)),'belts',88)
    P=np.asarray(Image.open(S+'n_belts_pos.png')).astype(float); P=P[...,:3]/(65535 if P.max()>255 else 255); X=(P[...,0]-.5)/.25; Y=(P[...,1]-.5)/.25; Z=(P[...,2]-.25)/.25
    if '--look' in what: print(X.min(),X.max(),Y.min(),Y.max(),Z.min(),Z.max())
    seat={'D':(X>.12)&(X<.62)&(Y>-.36)&(Y<.62)&(Z>.33),'P':(X<-.12)&(X>-.62)&(Y>-.36)&(Y<.62)&(Z>.33),'RL':(X<-.13)&(X>-.62)&(Y>-1.20)&(Y<-.42)&(Z>.40),'RM':(abs(X)<=.13)&(Y>-1.20)&(Y<-.42)&(Z>.40),'RR':(X>.13)&(X<.62)&(Y>-1.20)&(Y<-.42)&(Z>.40)}
    lum=a.mean(2)
    at={'D':(587,200),'P':(315,200),'RL':(315,520),'RM':(451,560),'RR':(587,520)}
    for n,s in seat.items():
        if n in 'DP': s=s&~((Y>.30)&(Z>.66))
        q=Image.fromarray((s*255).astype('uint8')).filter(ImageFilter.MinFilter(5)); ImageDraw.floodfill(q,at[n],128); s=np.asarray(q.filter(ImageFilter.MaxFilter(3)).point(lambda v:0))*0+np.asarray(Image.fromarray(((np.asarray(q)==128)*255).astype('uint8')).filter(ImageFilter.MaxFilter(5)))>0
        g=np.asarray(Image.fromarray((s*255).astype('uint8')).filter(ImageFilter.MedianFilter(5)).filter(ImageFilter.GaussianBlur(1.6))).astype(float); save(np.repeat(g[...,None],3,2),'belt_'+n,72); y,x=np.where(g>128); print(n,x.min(),y.min(),x.max(),y.max())
if 'lamps' in what:
    r=arr(O+'rear.webp'); red=np.clip((r[...,0]-np.maximum(r[...,1],r[...,2]))/110,0,1)
    def glow(L,rads):
        b=Image.fromarray(L.clip(0,255).astype('uint8')); o=L.copy()
        for rad,g in rads: o+=np.asarray(b.filter(ImageFilter.GaussianBlur(rad))).astype(float)*g
        return o
    def poly(ps):
        m=Image.new('L',(1280*4,720*4),0); d=ImageDraw.Draw(m)
        for p in ps: d.polygon([(x*4,y*4) for x,y in p],fill=255)
        return np.asarray(m.resize((1280,720),Image.LANCZOS)).astype(float)/255
    t=red*(yy>300)*(yy<366)*(xx<356); L=np.zeros((720,1280,3)); L[...,0]=255*t; L[...,1]=42*t**2; L[...,2]=30*t**2; save(glow(L,((5,.8),(20,1.1),(60,.9))),'rear_tail',84)
    fl=(yy>470)*1.
    for n,ps,(cx,cy) in (('R',[[(259,342),(275,342),(279,350),(263,350)],[(275,342),(291,342),(296,350),(281,350)],[(291,342),(309,342),(313,350),(299,350)],[(306,341),(319,329),(339,328),(330,350),(315,350)]],(300,590)),('L',[[(86,318),(100,324),(94,330),(88,329)],[(84,309),(92,315),(88,318),(83,315)]],(40,560))):
        m=poly(ps); L=np.stack([255*m,136*m,18*m],-1); o=glow(L,((5,1.3),(18,2.2),(56,3.0))); p=np.exp(-(((xx-cx)/170.)**2+((yy-cy)/48.)**2))*fl; o+=np.stack([62*p,27*p,3*p],-1); save(o,'rear_turn_'+n,84)
if 'mist' in what:
    rng=np.random.default_rng(4)
    def noise(h,w,s): n=rng.random((max(2,h//s+2),max(2,w//s+2))); return np.asarray(Image.fromarray((n*255).astype('uint8')).resize((w,h),Image.BICUBIC)).astype(float)/255
    def frames(name,mask,crop,d,k=1,n=10,cols=1,dense=.86,soft=.2):
        x0,y0,x1,y1=crop; w,h=int((x1-x0)*k),int((y1-y0)*k); m=np.asarray(Image.fromarray((mask[y0:y1,x0:x1]*255).astype('uint8')).resize((w,h),Image.LANCZOS)).astype(float)/255; D=np.asarray(Image.fromarray((d[y0:y1,x0:x1].clip(0,1)*255).astype('uint8')).resize((w,h),Image.BICUBIC)).astype(float)/255
        D=D+.13*(noise(h,w,int(90*k)+3)-.5)+.05*(noise(h,w,int(26*k)+3)-.5); grain=.90+.10*noise(h,w,2)+.06*(noise(h,w,5)-.5); rows=-(-n//cols); out=np.zeros((h*rows,w*cols,4))
        for i in range(1,n+1):
            f=i/n; a=smooth(-soft,soft*1.3,f*(1+2.3*soft)-soft-D)*(.62+.38*f)*dense*grain*m; r,c=(i-1)//cols,(i-1)%cols; q=out[r*h:(r+1)*h,c*w:(c+1)*w]; edge=smooth(0,.5,a)*(1-smooth(.5,.86,a)); q[...,0]=176+34*edge; q[...,1]=184+32*edge; q[...,2]=190+30*edge; q[...,3]=a*255
        Image.fromarray(out.clip(0,255).astype('uint8'),'RGBA').save(O+name+'.webp',quality=70); print(name,f'Strip({x0}, {y0}, {x1}, {y1}, {n}, {cols}, {k}f)',os.path.getsize(O+name+'.webp'))
    def poly(p,cut=(),blur=1.2):
        m=Image.new('L',(1280,720),0); d=ImageDraw.Draw(m); d.polygon(p,fill=255)
        for c in cut: d.polygon(c,fill=0)
        return np.asarray(m.filter(ImageFilter.GaussianBlur(blur))).astype(float)/255
    ws=poly([(0,0),(926,0),(918,30),(752,286),(728,286),(640,271),(560,268),(470,272),(430,279),(0,281)],[[(18,0),(48,32),(92,52),(134,58),(72,58),(62,70),(68,112),(82,124),(205,131),(322,124),(336,112),(343,70),(332,58),(284,56),(326,50),(384,30),(402,0)]])
    # the vents along the dashboard clear their own piece first, and the clear part grows upward
    d=np.zeros((720,1280)); up=(282-yy)/282.; fan=.10*np.abs(np.sin((xx-40)/118.)); d=1-(up*.92+fan+.06); frames('mist_cabin',ws,(0,0,930,288),d,.5)
    rw=poly([(177,264.5),(210,246),(250,227),(287,211),(345,214),(418,220),(387,242),(350,267),(331,277),(270,273)],blur=.8); v=(yy-(212+(xx-175)*.055))/62.; line=np.cos(v*2*np.pi*7); d=.50+.36*line-.10*np.abs(v-.5); frames('mist_rear',rw,(170,205,426,282),d,soft=.13)
    G=np.load(S+'wipe_mask.npy'); G=np.asarray(Image.fromarray(((G==1)*255).astype('uint8')).resize((1280,720),Image.BILINEAR).filter(ImageFilter.GaussianBlur(1.5))).astype(float)/255; y,x=np.where(G>.5); print('wipe glass',x.min(),y.min(),x.max(),y.max()); t=(y.max()-yy)/(y.max()-y.min()); d=1-(t*.95+.05); frames('mist_wipe',G,(int(x.min())//2*2,int(y.min())//2*2,min(1280,int(x.max())//2*2+2),int(y.max())//2*2+2),d,.5,dense=.7)
