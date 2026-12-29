from place import WORK, LOOK
from PIL import Image,ImageFilter,ImageChops,ImageDraw,ImageEnhance,ImageOps
import numpy as np,os
S=WORK+'shots/'; O=LOOK
f=Image.open(S+'front.png').convert('RGB'); a=np.asarray(f).astype(float)
# the studio floor fades into the dark, as in the other pictures
yy,xx=np.mgrid[0:720,0:1280]; car=np.zeros((720,1280)); m=Image.new('L',(1280,720),0); d=ImageDraw.Draw(m)
d.polygon([(34,300),(40,190),(130,120),(230,104),(330,104),(530,112),(600,170),(660,200),(770,260),(812,330),(835,400),(828,470),(700,520),(520,520),(400,540),(300,545),(250,480),(110,420),(60,390)],fill=255)
k=np.asarray(m.filter(ImageFilter.GaussianBlur(16))).astype(float)/255
dark=.20+.0*yy; a=a*(k+(1-k)*dark)[...,None]
Image.fromarray(a.clip(0,255).astype('uint8')).save(O+'front.webp',quality=88)
def bloom(im,r,g): 
    b=np.asarray(im).astype(float); h=np.clip(b-150,0,None)*2.2; h=Image.fromarray(h.clip(0,255).astype('uint8'))
    for rad,w in r: b+=np.asarray(h.filter(ImageFilter.GaussianBlur(rad))).astype(float)*w
    return Image.fromarray((b*g).clip(0,255).astype('uint8'))
for n in('drl','low','high','fog','hazard'):
    im=Image.open(S+f'front_{n}.png').convert('RGB'); im=bloom(im,[(6,.9),(22,.9),(60,.8)] if n!='drl' else [(5,.6),(18,.5)],1.0); im.save(O+f'front_{n}.webp',quality=84)
# ---- the leather of the steering wheel
c=Image.open(O+'cabin.webp').convert('L')
out=[(640,66),(760,75),(900,115),(1010,175),(1110,255),(1195,345),(1250,430),(1290,520),(1315,620),(1318,740),(1315,850),(1290,950),(1245,1040),(1170,1125),(1060,1200),(960,1255),(850,1283),(700,1290),(560,1285),(440,1255),(340,1205),(250,1140),(170,1060),(110,970),(85,890),(65,780),(50,680),(60,560),(85,450),(130,350),(200,255),(290,170),(390,115),(500,78)]
inn=[(640,157),(760,170),(860,205),(950,260),(1010,320),(1055,390),(1110,440),(1150,490),(1185,550),(1180,590),(1195,680),(1190,740),(1205,800),(1195,870),(1150,970),(1090,1050),(1000,1125),(910,1160),(840,1145),(760,1178),(660,1175),(580,1140),(540,1162),(460,1140),(370,1085),(290,1010),(235,910),(200,830),(185,750),(175,690),(180,620),(165,560),(175,500),(215,440),(275,370),(330,290),(420,220),(520,172)]
w=Image.new('L',(3840,2160),0); d=ImageDraw.Draw(w); p=lambda l:[(1110+x,750+y) for x,y in l]; d.polygon(p(out),fill=255); d.polygon(p(inn),fill=0)
w=w.filter(ImageFilter.GaussianBlur(5)).resize((1280,720),Image.LANCZOS); Image.merge('RGB',(w,)*3).save(O+'cabin_wheel.webp',quality=90)
# ---- rear fog lamp: the inner part of the driver's (right) lamp, much brighter than the tail light
r=np.asarray(Image.open(O+'rear.webp').convert('RGB')).astype(float); red=np.clip((r[...,0]-np.maximum(r[...,1],r[...,2]))/110,0,1)
m=Image.new('L',(1280,720),0); d=ImageDraw.Draw(m); d.polygon([(258,322),(352,322),(342,364),(262,364)],fill=255); m=np.asarray(m.filter(ImageFilter.GaussianBlur(2))).astype(float)/255*red
L=np.zeros((720,1280,3)); L[...,0]=255*m; L[...,1]=70*m**2; L[...,2]=48*m**2
base=Image.fromarray(L.clip(0,255).astype('uint8')); acc=L.copy()
for rad,g in((7,1.5),(26,2.3),(70,2.6)): acc+=np.asarray(base.filter(ImageFilter.GaussianBlur(rad))).astype(float)*g
fl=np.zeros((720,1280)); fl[(yy>470)]=1; pool=np.exp(-(((xx-250)/210.)**2+((yy-585)/62.)**2))*fl; acc[...,0]+=118*pool; acc[...,1]+=9*pool; acc[...,2]+=7*pool
Image.fromarray(acc.clip(0,255).astype('uint8')).save(O+'rear_fog.webp',quality=86)
# ---- softer light on the floor from the fog lamps and the indicators
for n in('fog','hazard'):
    q=np.asarray(Image.open(O+f'front_{n}.webp').convert('RGB')).astype(float); s=np.asarray(Image.open(O+f'front_{n}.webp').convert('RGB').filter(ImageFilter.GaussianBlur(46))).astype(float); t=np.clip((yy-545)/40,0,1)[...,None]
    Image.fromarray((q*(1-t)+s*.55*t).clip(0,255).astype('uint8')).save(O+f'front_{n}.webp',quality=84)
# ---- seats from the side
for who,n in(('Driver','side'),('Passenger','sidep')):
    if not os.path.exists(S+f'side_{who}_back.png') or Image.open(S+f'side_{who}_back.png').size[0]!=1280: print('later',who); continue
    I=[Image.open(S+f'side_{who}_{l}.png') for l in('bg','back','base')]
    if who=='Passenger': I=[ImageOps.mirror(i) for i in I]
    b=np.asarray(I[0]).astype(float); al=b[...,3:]/255; ramp=np.clip((900-xx)/210,0,1)[...,None]*np.clip((xx+30)/120,0,1)[...,None]; ramp=ramp*ramp*(3-2*ramp); ramp=ramp*np.clip((735-yy)/90,0,1)[...,None]*np.clip((yy+40)/110,0,1)[...,None]
    ink=np.array([11,12,13.]); g=ink*(1-al*ramp)+b[...,:3]*.62*al*ramp; Image.fromarray(g.clip(0,255).astype('uint8')).save(O+n+'.webp',quality=86)
    for i,l in((1,'back'),(2,'base')): I[i].save(O+f'{n}_{l}.webp',quality=90)
