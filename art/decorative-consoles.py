"""Original deterministic pixel artwork. No third-party console marks or source assets.
Generates both world/held models, 64×64 face-specific material atlases, and gamepad icon.
"""
from pathlib import Path
from PIL import Image,ImageDraw
import json
ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic'
DESIGNS={
 'aurora':dict(base=(46,53,70),light=(76,91,113),dark=(26,30,44),accent=(190,135,83),bead=(111,141,165),shadow=(42,46,57)),
 'ember':dict(base=(54,47,51),light=(96,78,78),dark=(29,27,32),accent=(151,76,68),bead=(184,122,101),shadow=(44,40,44))}
def tint(c,v):return tuple(max(0,min(255,a+v)) for a in c)
def world(kind,p):
 name=kind+'_console'
 # Each atlas quadrant uses face-local UV space. Text goes only on the intended front.
 atlas=Image.new('RGB',(64,64),p['dark']);d=ImageDraw.Draw(atlas)
 for ox,oy,face in [(0,0,'top'),(32,0,'front'),(0,32,'side'),(32,32,'back')]:
  for y in range(32):
   for x in range(32):
    sh=2 if (x*13+y*17)%23==0 else -2 if (x*7+y*11)%31==0 else 0
    atlas.putpixel((ox+x,oy+y),tint(p['base'],sh))
  def line(points,color,width=1):d.line([(ox+x,oy+y) for x,y in points],fill=color,width=width)
  def rect(a,b,c,e,fill):d.rectangle((ox+a,oy+b,ox+c,oy+e),fill=fill)
  line([(1,30),(1,1),(30,1)],p['light'])
  line([(2,30),(30,30),(30,2)],p['dark'])
  if face=='top':
   # Hairline inset cover. Vents align with top plane, not repeated across unrelated faces.
   rect(3,4,28,27,p['shadow']);rect(4,5,27,26,p['base'])
   if kind=='aurora':
    for x in range(7,16,2):rect(x,8,x,23,p['dark']);rect(x+1,8,x+1,23,p['light'])
    # Original two-line comet mark; not a brand or power indication.
    line([(21,12),(24,15),(21,18)],p['accent'],2);line([(18,15),(24,15)],p['accent'])
   else:
    for x in range(7,25,4):
     for y in range(7,26,4):rect(x,y,x+1,y+1,p['dark'])
   rect(3,4,4,5,p['bead']);rect(27,4,28,5,p['bead'])
  elif face=='front':
   if kind=='aurora':
    rect(3,10,28,24,p['dark']);rect(4,11,27,23,p['shadow'])
    rect(5,14,19,15,(15,18,25));rect(5,16,19,16,p['light'])
    rect(22,12,26,19,p['bead']);rect(23,13,25,18,p['dark'])
    rect(7,20,10,21,(15,18,25));rect(11,20,14,21,(15,18,25))
   else:
    rect(5,5,26,26,p['dark']);rect(6,6,25,25,p['shadow'])
    rect(7,6,8,14,p['accent'])
    for y in range(10,25,3):rect(11,y,24,y+1,p['base'])
    rect(11,6,15,7,p['bead']);rect(21,6,24,8,p['base'])
  elif face=='side':
   if kind=='aurora':
    rect(3,8,27,13,p['dark'])
    for x in range(5,27,3):rect(x,9,x+1,12,p['light'])
    rect(4,22,27,22,p['shadow'])
   else:
    rect(4,6,26,25,p['dark'])
    for y in range(7,26,3):rect(5,y,25,y+1,p['base'])
    rect(3,27,28,28,p['accent'])
  else:
   rect(4,9,28,25,p['dark'])
   rect(7,13,11,19,p['bead']);rect(8,14,10,18,p['shadow'])
   rect(15,13,22,14,p['bead']);rect(15,15,22,18,p['base'])
   rect(24,12,26,21,p['shadow'])
 atlas.save(ROOT/f'textures/block/{name}_body.png')
 # Material atlases for narrow rails, screws, trim, decorative unlit inset.
 for k,col in [('trim',p['accent']),('led',p['dark'])]:
  out=Image.new('RGB',(64,64),col);o=ImageDraw.Draw(out)
  for y in range(64):
   for x in range(64):
    out.putpixel((x,y),tint(col,4 if x%8==0 else (2 if (x+y*3)%13==0 else -3)))
  o.line((0,0,63,0),fill=tint(col,20));o.line((0,63,63,63),fill=tint(col,-10))
  out.save(ROOT/f'textures/block/{name}_{k}.png')
 q={'up':[0,0,8,8],'down':[0,8,8,16],'north':[8,0,16,8],'south':[8,8,16,16],'east':[0,8,8,16],'west':[0,8,8,16]}
 E=[]
 def box(tag,lo,hi,material='body',faces=None):
  E.append(dict(name=tag,**{'from':lo,'to':hi},faces={f:{'texture':'#'+material,'uv':uv} for f,uv in (faces if faces is not None else q if material=='body' else {x:[0,0,16,16] for x in q}).items()}))
 if kind=='aurora':
  box('body',[2,0.45,4],[14,3.48,12])
  box('top',[2.22,3.48,4.22],[13.78,3.92,11.78],faces={**q,'up':q['up']})
  box('lower_trim',[2,0.25,4],[14,.45,12],'trim')
  for x in (2.7,12.0):
   for z in (4.8,10.0):box('foot',[x,0,z],[x+1.3,.25,z+1.2],'led')
 elif kind=='ember':
  box('body',[6,.65,4],[10,12.55,12])
  box('foot',[6,0,4],[10,.65,12],'trim')
  box('crown',[6,12.55,4],[10,13,12])
  box('front_left_rail',[6,2,4],[6.19,11.9,4.025],'trim')
  box('front_right_rail',[9.81,2,4],[10,11.9,4.025],'trim')
  # Thin matte inset at top rear, cap has its own top vent artwork.
  box('cap_pin',[6.45,12.73,4.22],[6.68,13,4.44],'led',faces={'north':[0,0,4,4],'west':[0,0,4,4]})
 model={'parent':'minecraft:block/block','ambientocclusion':True,'textures':{'particle':f'custommusic:block/{name}_body','body':f'custommusic:block/{name}_body','trim':f'custommusic:block/{name}_trim','led':f'custommusic:block/{name}_led'},'elements':E}
 (ROOT/f'models/block/{name}.json').write_text(json.dumps(model,indent=2)+'\n')
 (ROOT/f'models/block/{name}_idle.json').write_text(json.dumps({'parent':f'custommusic:block/{name}'},indent=2)+'\n')
 v={}
 for f,angle in [('north',0),('east',90),('south',180),('west',270)]:
  for lit in ('false','true'):
   v[f'facing={f},lit={lit}']={'model':f'custommusic:block/{name}','y':angle}
 (ROOT/f'blockstates/{name}.json').write_text(json.dumps({'variants':v},indent=2)+'\n')
def pad():
 # A fictional two-grip gamepad, readable at 32px, with engraved d-pad and two asymmetrical buttons.
 im=Image.new('RGBA',(32,32));d=ImageDraw.Draw(im)
 pts=[(3,11),(6,7),(10,7),(13,10),(19,10),(22,7),(26,7),(29,11),(30,22),(28,26),(24,26),(21,22),(11,22),(8,26),(4,26),(2,22)]
 d.polygon(pts,fill='#181e29',outline='#11161f',width=1)
 d.polygon([(4,12),(7,9),(10,9),(13,12),(19,12),(22,9),(25,9),(28,12),(29,20),(27,23),(24,23),(21,19),(11,19),(8,23),(5,23),(3,20)],fill='#455168')
 d.line([(5,13),(7,10),(10,10),(12,12),(20,12),(22,10),(26,10)],fill='#7b8fa8',width=1)
 d.rectangle((8,12,10,18),fill='#141b27');d.rectangle((6,14,12,16),fill='#141b27')
 d.rectangle((9,13,9,17),fill='#8997a4');d.rectangle((7,15,11,15),fill='#8997a4')
 for x,y,c in [(22,12,'#c4905f'),(25,15,'#89a4a7'),(19,15,'#7085a2'),(22,18,'#9c7762')]:
  d.rectangle((x-1,y-1,x+1,y+1),fill='#222b36');d.point((x,y),fill=c)
 for x,y in ((13,18),(18,18)):
  d.ellipse((x-2,y-2,x+2,y+2),fill='#19212c',outline='#87929a');d.point((x,y-1),fill='#a6adb2')
 d.rectangle((14,13,17,13),fill='#b88b62');d.line((6,24,7,24),fill='#bc8c61');d.line((25,24,26,24),fill='#bc8c61')
 im.save(ROOT/'textures/item/console_gamepad.png')
if __name__=='__main__':
 for k,p in DESIGNS.items():world(k,p)
 pad()
