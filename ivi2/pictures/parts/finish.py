# sets the clean closed flap into the first frames
import numpy as np; from PIL import Image; S='/gem-work/shots/'
def put(dst,src,x,y,e=10):
    a=Image.open(S+dst).convert('RGB'); p=Image.open(S+src).convert('RGB'); w,h=p.size; q=np.minimum(np.minimum(np.arange(w),np.arange(w)[::-1])[None,:].repeat(h,0),np.minimum(np.arange(h),np.arange(h)[::-1])[:,None].repeat(w,1)); a.paste(p,(x,y),Image.fromarray((np.clip(q/e,0,1)*255).astype('uint8'))); a.save(S+dst); print(dst,a.size,'<-',src,p.size,(x,y))
k=Image.open(S+'n_port_0.png').width/1280
put('n_port_0.png','t_port_0.png',round(330*k),round(240*k)); put('n_flap_0.png','t_flap_0.png',round(330*k),round(240*k))
