"""Packs the electric car's pictures (and the petrol car's new fuel flap). usage: pack3.py frunk|port|flap|pack|patch ..."""
import sys,os,numpy as np; from PIL import Image,ImageFilter
sys.argv_=sys.argv[:]; what=sys.argv[1:]; sys.argv=['x']; exec(open('/gem-work/pack2.py').read().split("if 'flap' in what:")[0]); what=sys.argv_[1:]
load=lambda n,size=None: (lambda a: a.resize(size,Image.LANCZOS) if size else a)(Image.open(S+n).convert('RGB'))
if 'frunk' in what: f=fade(850,985); base('frunk',f); strip('frunk',(50,16,876,656),10,2,f,feather=10)
if 'port' in what:
    f=fade(860,1180); base('port',f); strip('port',(330,240,700,470),10,1,f)
if 'plug' in what:
    # the plug's steps show what changes against the open port, so that nothing else moves
    f=fade(860,1180); x0,y0,x1,y1=330,240,760,720; w,h=x1-x0,y1-y0; b=np.asarray(load('n_port_0.png',(1280,720))).astype(float)[y0:y1,x0:x1].copy(); o=np.asarray(load('n_port_10.png',(370,230))).astype(float); b[0:230,0:370]=o; n,cols=8,4; out=np.zeros((h*2,w*cols,4))
    for i in range(1,n+1):
        p=np.asarray(load(f'n_plug_{i}.png',(w,h))).astype(float); d=abs(p-b).max(2); m=Image.fromarray((d>5).astype('uint8')*255).filter(ImageFilter.MedianFilter(5)).filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(2.2)); a=np.asarray(m).astype(float)
        e=np.minimum(np.minimum(np.arange(w),np.arange(w)[::-1])[None,:].repeat(h,0),np.arange(h)[:,None].repeat(w,1)); a=a*np.clip(e/8,0,1); r,c=(i-1)//cols,(i-1)%cols; out[r*h:(r+1)*h,c*w:(c+1)*w,:3]=f(p,(x0,y0,x1,y1)); out[r*h:(r+1)*h,c*w:(c+1)*w,3]=a
    Image.fromarray(out.clip(0,255).astype('uint8'),'RGBA').save(O+'port_plug.webp',quality=84); print('port_plug',os.path.getsize(O+'port_plug.webp'))
    L=np.asarray(load('n_portlight.png',(w,h))).astype(float).max(2); L3=Image.fromarray(L.clip(0,255).astype('uint8')); g=L.copy()
    for r,k in((4,.9),(14,.8),(40,.6)): g+=np.asarray(L3.filter(ImageFilter.GaussianBlur(r))).astype(float)*k
    a=np.zeros((720,1280)); a[y0:y1,x0:x1]=g; Image.fromarray(np.repeat(a.clip(0,255).astype('uint8')[...,None],3,2)).save(O+'port_light.webp',quality=80); print('port_light',os.path.getsize(O+'port_light.webp'))
if 'flap' in what: f=fade(860,1180); base('flap',f); strip('flap',(330,240,700,470),10,1,f)
if 'pack' in what:
    f=fade(850,1000); a=np.asarray(load('n_pack.png',(1280,720))).astype(float); save(f(a,(0,0,1280,720)),'pack',88)
    c=Image.open(S+'n_packcase.png').convert('RGBA'); c=np.asarray(c).astype(float); al=c[...,3:]/255; q=np.concatenate([c[...,:3]*al,c[...,3:]],-1); q=np.stack([np.asarray(Image.fromarray(q[...,i].astype('float32')).resize((1280,720),Image.BOX)) for i in range(4)],-1); q[...,:3]/=np.maximum(q[...,3:]/255,1e-3); Image.fromarray(q.clip(0,255).astype('uint8'),'RGBA').save(O+'pack_case.webp',quality=86); print('pack_case',os.path.getsize(O+'pack_case.webp'))
    x0,y0,x1,y1=180,270,810,575; w,h=x1-x0,y1-y0; out=np.zeros((h*5,w*2,3))
    for i in range(1,11):
        L=np.asarray(load(f'n_packfill_{i}.png',(1280,720))).astype(float).max(2); L3=Image.fromarray(L.clip(0,255).astype('uint8')); g=L*.86
        for r,k in((5,.30),(18,.30)): g+=np.asarray(L3.filter(ImageFilter.GaussianBlur(r))).astype(float)*k
        e=np.minimum(np.minimum(np.arange(w),np.arange(w)[::-1])[None,:].repeat(h,0),np.minimum(np.arange(h),np.arange(h)[::-1])[:,None].repeat(w,1)); g=g[y0:y1,x0:x1]*np.clip(e/14,0,1); r_,c_=(i-1)//2,(i-1)%2; out[r_*h:(r_+1)*h,c_*w:(c_+1)*w]=g[...,None]
    Image.fromarray(out.clip(0,255).astype('uint8')).save(O+'pack_fill.webp',quality=80); print('pack_fill',os.path.getsize(O+'pack_fill.webp'))
if 'patch' in what:
    # what the electric car changes, carried into the older pictures in their own light: new = old x electric / petrol
    def carry(old,new,crop,ev,pet,blur=2.0,q=92):
        x0,y0,x1,y1=crop; w,h=x1-x0,y1-y0; A=np.asarray(Image.open(O+old+'.webp').convert('RGB')).astype(float).copy(); e=np.asarray(load(ev,(w,h))).astype(float); p=np.asarray(load(pet,(w,h))).astype(float); d=abs(e-p).max(2)
        m=np.asarray(Image.fromarray((d>7).astype('uint8')*255).filter(ImageFilter.MedianFilter(3)).filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(1.4))).astype(float)[...,None]/255; edge=np.minimum(np.minimum(np.arange(w),np.arange(w)[::-1])[None,:].repeat(h,0),np.minimum(np.arange(h),np.arange(h)[::-1])[:,None].repeat(w,1)); m=m*np.clip(edge/6,0,1)[...,None]
        o=A[y0:y1,x0:x1]; still=(1-m)*((p.mean(2)>60)&(o.mean(2)>60))[...,None]; bl=lambda v:np.stack([np.asarray(Image.fromarray(v[...,i].astype('float32')).filter(ImageFilter.GaussianBlur(14))) if False else blur_(v[...,i],14) for i in range(v.shape[2])],-1); W=bl(still)+1e-3; gain=(bl(o*still)/W)/np.maximum(bl(p*still)/W,1); gain=np.clip(gain,.4,2.4); A[y0:y1,x0:x1]=o*(1-m)+(e*gain).clip(0,250)*m; Image.fromarray(A.clip(0,255).astype('uint8')).save(O+new+'.webp',quality=q); print(new,'changed',int((m>.5).sum()),'gain %.2f..%.2f'%(gain.min(),gain.max()),os.path.getsize(O+new+'.webp'))
    def blur_(v,r):
        n=int(r*2.5); k=np.exp(-np.arange(-n,n+1)**2/(2*r*r)); k/=k.sum(); v=np.apply_along_axis(lambda x:np.convolve(np.pad(x,n,mode='edge'),k,'valid'),0,v); return np.apply_along_axis(lambda x:np.convolve(np.pad(x,n,mode='edge'),k,'valid'),1,v)
    carry('hero','hero_ev',(600,300,810,400),'d_hero_ev.png','d_hero_pet.png'); carry('rear','rear_ev',(40,395,340,500),'d_rear_ev.png','d_rear_pet.png')
    f_=np.asarray(Image.open(O+'front.webp').convert('RGB')).astype(float).copy(); hub=np.asarray(load('d_front_hub.png',(70,70))).astype(float); yy_,xx_=np.mgrid[0:70,0:70]; m=np.clip((13-np.hypot((xx_-34)*1.5,yy_-33))/3,0,1)[...,None]; f_[410:480,280:350]=f_[410:480,280:350]*(1-m)+hub*m; Image.fromarray(f_.clip(0,255).astype('uint8')).save(O+'front.webp',quality=92)
    n_=np.asarray(load('d_front_ev.png',(510,170))).astype(float); e=np.minimum(np.minimum(np.arange(510),np.arange(510)[::-1])[None,:].repeat(170,0),np.minimum(np.arange(170),np.arange(170)[::-1])[:,None].repeat(510,1)); m=np.clip(e/10,0,1)[...,None]; f_[250:420,330:840]=f_[250:420,330:840]*(1-m)+n_*m; Image.fromarray(f_.clip(0,255).astype('uint8')).save(O+'front_ev.webp',quality=90); print('front_ev')
