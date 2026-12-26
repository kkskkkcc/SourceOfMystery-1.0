"""Build the wrapping cloud opacity field for the independent orbital weather shell."""
from pathlib import Path
import numpy as np
from scipy.ndimage import map_coordinates
from PIL import Image

out=Path(__file__).resolve().parents[2]/"src/main/resources/assets/sourceofmystery/textures/cinematic/divine"
rng=np.random.default_rng(82793)
n=2048
y,x=np.mgrid[0:n,0:n].astype(np.float32)/n
def noise(x,y,k):
    field=rng.standard_normal((k,k)).astype(np.float32)
    return map_coordinates(field,[y*k,x*k],order=3,mode="grid-wrap")
# Two jet streams and a chain of spiralling low pressure systems over the ocean.
u=x+.019*noise(x,y,7)+.012*noise(x,y,17)
v=y+.019*noise(x,y,8)+.008*noise(x,y,19)+.019*np.sin(x*19)
for cx,cy,rad,spin in [(.58,.37,.11,1),(.70,.43,.083,1),(.39,.54,.068,-1),(.55,.64,.08,-1),(.3,.29,.113,1),(.82,.57,.076,-1),(.48,.32,.065,1)]:
    dx=u-cx
    dy=v-cy
    a=spin*2.1*np.exp(-(dx*dx+dy*dy)/(rad*rad*.26))
    u=cx+np.cos(a)*dx-np.sin(a)*dy
    v=cy+np.cos(a)*dy+np.sin(a)*dx
u+=.009*noise(x,y,39)+.003*noise(x,y,103)
v+=.008*noise(x,y,27)+.003*noise(x,y,124)
f=sum((.88**i)*noise(u,v*1.44,11*2**i) for i in range(7))
f+=.7*noise(x,y,90)+.52*noise(x,y,234)+.26*noise(x,y,670)
f+=.4*np.cos((v-.51)*35)+.36*noise(x,y,90)+.2*noise(x,y,480)
alpha=np.clip((f-.22)*.288,0,.92)
rgba=np.full((n,n,4),255,dtype=np.uint8)
rgba[:,:,3]=(alpha*255).astype(np.uint8)
Image.fromarray(rgba).save(out/'weather_shell.png')
