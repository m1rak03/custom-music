"""Original 32×32 pixel materials and voxel model; no externally sourced pixels.
The reference is the user's general concept of two shower wands: one per ear.
"""
from pathlib import Path
import json
from PIL import Image,ImageDraw
base=Path(__file__).resolve().parents[1]/"src/main/resources/assets/custommusic"
folder=base/"textures/item"
def texture(name,fn):
 image=Image.new("RGBA",(32,32));draw=ImageDraw.Draw(image);fn(draw);image.save(folder/f"{name}.png")
def metal(d):
 d.rectangle((0,0,31,31),fill="#8d999c")
 for x in range(32):
  c=["#657276","#819093","#bac6c7","#e0e8e6","#b7c5c6","#91a0a4","#768589","#617074"][(x//4)%8]
  d.line((x,0,x,31),fill=c)
 for y in (0,15,31):d.line((0,y,31,y),fill="#56666a")
def jets(d):
 d.rectangle((0,0,31,31),fill="#8c9da1");d.ellipse((1,1,30,30),fill="#edf2ee",outline="#506269",width=2);d.ellipse((4,4,27,27),fill="#9aafb3",outline="#d5ddda",width=1)
 for yy in (6,10,14,18,22,26):
  for xx in (6,10,14,18,22,26):
   if (xx-15.5)**2+(yy-15.5)**2<100:
    d.rectangle((xx,yy,xx+1,yy+1),fill="#344950");d.point((xx+1,yy+2),fill="#d4dfdc")
 d.ellipse((13,13,18,18),fill="#c4d2d1",outline="#657d82")
def pad(d):
 d.rectangle((0,0,31,31),fill="#253238")
 for r,c in [(15,"#5a6668"),(12,"#3e4c4e"),(10,"#202a2d"),(6,"#313d3e")]:d.ellipse((15-r,15-r,16+r,16+r),fill=c)
def kit(d):
 d.polygon([(7,7),(23,7),(26,10),(26,26),(22,29),(6,26),(4,21),(4,12)],fill="#182c2d")
 d.polygon([(5,13),(9,9),(22,9),(24,11),(24,24),(21,26),(7,24),(6,23)],fill="#796747")
 d.polygon([(8,11),(21,11),(23,13),(23,22),(20,23),(8,22)],fill="#bba27a")
 d.rectangle((10,12,21,20),fill="#223839")
 d.line((10,13,16,13),fill="#f7d0a3");d.rectangle((12,14,17,18),fill="#adbdc0")
 d.line([(27,3),(18,13),(15,15)],fill="#233c40",width=4);d.line([(27,3),(18,13)],fill="#e1dfc7",width=2)
 d.line((11,24,17,25),fill="#deb076")
texture("shower_head_chrome",metal);texture("shower_head_jets",jets);texture("shower_head_pad",pad);texture("headphone_finish",kit)
modeldir=base/"models/item"
orig=json.loads((modeldir/"headphones.json").read_text())
orig["overrides"]=[row for row in orig.get("overrides",[]) if "custommusic:shower_head" not in row.get("predicate",{})]
orig["overrides"].append({"predicate":{"custommusic:shower_head":1},"model":"custommusic:item/headphones_shower"})
(modeldir/"headphones.json").write_text(json.dumps(orig,indent=2)+"\n")
faces=["north","south","west","east","up","down"]
elements=[]
def cube(lo,hi,material="#chrome",overrides=None):
 elements.append({"from":lo,"to":hi,"faces":{face:{"texture":material, **(overrides or {}).get(face,{})} for face in faces}})
# Rounded/octagonal heads. Each uses five contiguous slices, outer jets visible from the side.
for mirror in (False,True):
 def xs(a,b):return (16-b,16-a) if mirror else (a,b)
 outside="east" if mirror else "west";inside="west" if mirror else "east"
 for y0,y1,z0,z1 in [(4,5,6.5,9.5),(5,6,5.5,10.5),(6,9,5,11),(9,10,5.5,10.5),(10,11,6.5,9.5)]:
  a,b=xs(1,3.8);uv=[(z0-5)*16/6,(11-y1)*16/7,(z1-5)*16/6,(11-y0)*16/7]
  last= {"uv":uv};face={outside:{"texture":"#jets",**last},inside:{"texture":"#pad",**last}}
  cube([a,y0,z0],[b,y1,z1],"#chrome",face)
 # Distinct hand-shower stem and darker connector, ending below the ear cup.
 a,b=xs(1.7,3.1);cube([a,.6,7.2],[b,4,8.8]);a,b=xs(1.8,3);cube([a,0,7.35],[b,.6,8.65],"#pad")
 a,b=xs(2.5,4);cube([a,10.8,7.2],[b,14,8.8])
cube([4,13,7],[12,14.4,9]);cube([4,12.7,7.3],[12,13,8.7],"#pad")
model={"parent":"minecraft:block/block","textures":{"chrome":"custommusic:item/shower_head_chrome","jets":"custommusic:item/shower_head_jets","pad":"custommusic:item/shower_head_pad","particle":"custommusic:item/shower_head_chrome"},"elements":elements,"display":orig["display"]}
(modeldir/"headphones_shower.json").write_text(json.dumps(model,indent=2)+"\n")
(modeldir/"headphone_finish.json").write_text('{"parent":"minecraft:item/generated","textures":{"layer0":"custommusic:item/headphone_finish"}}\n')
