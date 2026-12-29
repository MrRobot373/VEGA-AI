from place import WORK, LOOK
import bpy,math,sys
from mathutils import Vector as V, Matrix
S=WORK
def load(w='hi'):
    bpy.ops.wm.read_factory_settings(use_empty=True); bpy.ops.import_scene.gltf(filepath=S+f'rig_{w}.glb')
    s=bpy.context.scene; s.render.engine='CYCLES'; s.cycles.device='CPU'; s.cycles.use_denoising=True; s.cycles.denoiser='OPENIMAGEDENOISE'; s.render.threads_mode='FIXED'; s.render.threads=4
    s.cycles.max_bounces=8; s.cycles.transparent_max_bounces=16; s.cycles.caustics_reflective=False; s.cycles.caustics_refractive=False
    return s
# model space (three.js, y up, -z front) to Blender
def P(x,y,z): return V((x,-z,y))
def cam(s,pos,at,fov,w=1280,h=720,shift=0,ortho=None):
    c=bpy.data.cameras.new('c'); o=bpy.data.objects.new('c',c); s.collection.objects.link(o); s.camera=o
    o.location=P(*pos); d=P(*at)-P(*pos); o.rotation_euler=d.to_track_quat('-Z','Y').to_euler(); c.sensor_fit='VERTICAL'; c.angle_y=math.radians(fov) if not ortho else c.angle_y
    if ortho: c.type='ORTHO'; c.ortho_scale=ortho
    c.shift_x=shift; c.clip_start=.02; s.render.resolution_x=w; s.render.resolution_y=h; return o
