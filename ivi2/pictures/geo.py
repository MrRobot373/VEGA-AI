from place import WORK, LOOK
import numpy as np,json,math
from PIL import Image,ImageFilter
S=WORK+'shots/'; O=LOOK
j=json.load(open(S+'wipe.json')); G=np.load(S+'wipe_mask.npy')
g=(G==1); rows=np.where(g.sum(1)>30)[0]; L=[];R=[]
for y in np.linspace(rows[0]+1,rows[-1]-1,16).round().astype(int):
    xs=np.where(g[y])[0]; L.append((xs[0]*2,y*2)); R.append((xs[-1]*2+1,y*2))
poly=L+R[::-1]; print('POLY',poly)
for n in 'ab': print(n,[round(x,5) for x in j[n]['h']],j[n]['reach'],j[n]['near'],j[n]['max'])
# hood that lies in front of the parked blades
m=Image.fromarray(((G==2)*255).astype('uint8')).resize((1280,720),Image.BICUBIC).filter(ImageFilter.GaussianBlur(1)); bg=Image.open(S+'wipe_bg.png').convert('RGB')
h=bg.convert('RGBA'); h.putalpha(m); b=m.point(lambda v:255 if v>8 else 0).getbbox(); print('HOOD',b)
top=(b[0],b[1],b[2],min(720,b[1]+190)); print('HOODCROP',top)
h.crop(top).save(O+'wipe_hood.webp',quality=88); bg.save(O+'wipe.webp',quality=86)
for n in 'ab':
    im=Image.open(S+f'wipe_{n}.png'); b=im.getbbox(); b=(b[0]-2,b[1]-2,b[2]+2,b[3]+2); im.crop(b).save(O+f'wipe_{n}.webp',quality=92); print('SPRITE',n,b)
    H=np.array(j[n]['h']).reshape(3,3)
    for a in(0,j['at'],j[n]['max']): p=H@np.array([j[n]['reach']*math.cos(a),j[n]['reach']*math.sin(a),1]); q=H@np.array([0,0,1]); print('  tip at',round(a,2),(p[:2]/p[2]).round(1),'pivot',(q[:2]/q[2]).round(1))
