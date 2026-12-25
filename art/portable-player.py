"""Author the portable player's original 32px atlas & Minecraft item mesh.

This is model/UV source, not an in-game screenshot. Run with Python + Pillow
only to regenerate the two committed item assets. No external art or media.
"""
import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/custommusic'
NAME = 'portable_music_player'
im = Image.new('RGBA', (32,32))
d = ImageDraw.Draw(im)
# Dark petrol shell, champagne aluminium rail, mint phosphor LCD and copper keys.
p = {'ink':'#18282c','groove':'#243e41','edge':'#355659','case':'#527674',
     'light':'#71938b','glint':'#a3baab','silver':'#cbb89a','gold':'#e3ae70',
     'copper':'#ad704c','warm':'#82543b','bezel':'#122e31','glass':'#245151',
     'shadow':'#3a6660','mint':'#8bdbb4','pixel':'#d1ecbf','grille':'#475759',
     'grillelow':'#354346','vent':'#17292c','led':'#f6c077','white':'#ece2ba'}
def rect(x0,y0,x1,y1,c): d.rectangle((x0,y0,x1,y1),fill=p[c])
def dot(x,y,c): d.point((x,y),fill=p[c])
def line(a,b,c): d.line((a,b),fill=p[c])

# 20x26 main front: satin casing and inset LCD with a simple play/level glyph.
rect(0,0,19,25,'edge');rect(1,1,18,24,'case');line((0,0),(18,0),'glint')
line((0,1),(0,23),'light');line((18,1),(18,23),'edge');line((1,24),(17,24),'edge')
rect(2,2,17,10,'groove');line((2,10),(17,10),'light')
rect(3,3,16,9,'bezel');rect(4,4,15,8,'glass')
line((4,4),(8,4),'shadow');line((4,8),(14,8),'shadow')
for x,y in [(5,5),(5,6),(5,7),(6,6)]: dot(x,y,'pixel')
for x,height in [(9,1),(11,3),(13,2),(15,1)]:
    rect(x,8-height,x,7,'mint')
# Speaker is set into a dark frame with alternating perforations (not flat black).
rect(2,12,12,23,'edge');rect(2,12,11,22,'grille');line((2,12),(11,12),'glint')
for y in range(14,22,2):
    for x in range(3+(y//2)%2,12,2): dot(x,y,'vent')
line((2,22),(11,22),'grillelow')
# Offset control strip beside the speaker: stop key/level strip with amber marker.
rect(14,13,17,22,'groove');rect(15,14,16,15,'silver');dot(15,14,'white')
for y in (18,20): line((15,y),(16,y),'light')
dot(16,20,'led');rect(2,24,6,24,'copper')
# Side, rear, high and low face material islands. Half units below are texels.
rect(20,0,23,25,'edge');rect(20,0,20,25,'light');rect(23,0,23,25,'groove')
for y in range(3,22,3): dot(22,y,'case')
rect(24,0,31,25,'edge');rect(25,1,30,24,'case');line((25,13),(30,13),'groove')
rect(26,15,29,23,'edge');line((26,2),(26,9),'light')
for x,y in ((25,2),(30,2),(25,23),(30,23)):dot(x,y,'groove')
rect(0,26,19,28,'case');line((0,26),(19,26),'glint');line((0,28),(19,28),'edge')
rect(0,29,19,31,'groove');line((0,29),(19,29),'grillelow')
rect(20,26,23,28,'copper');line((20,26),(23,26),'gold');line((20,28),(23,28),'warm')
rect(24,26,27,28,'groove');line((24,26),(27,26),'silver')
rect(28,26,31,31,'groove')
for x in (28,30):rect(x,26,x,31,'light')
rect(20,29,27,31,'ink');line((21,29),(26,29),'edge')
im.save(ROOT/'textures/item'/f'{NAME}.png',optimize=True)

S=(20,0,24,26); B=(24,0,32,26); T=(0,26,20,29); D=(0,29,20,32)
COPPER=(20,26,24,29); BUTTON=(24,26,28,29); KNURL=(28,26,32,32)
SOCKET=(20,29,28,32)
def block(lo,hi,front,south=B,east=S,west=S,up=T,down=D):
    sides = {'north':front,'south':south,'east':east,'west':west,'up':up,'down':down}
    return {'from':lo,'to':hi,'faces':{
        side:{'uv':[c/2 if c%2 else c//2 for c in coords],'texture':'#atlas'}
        for side,coords in sides.items()}}
def detailed(lo,hi,material):
    return block(lo,hi,*([material]*6))
# Main enclosure, narrowed top/bottom bumpers, raised controls, side gain wheel.
mesh=[
    block([3,2,6],[13,14,9.25],(0,1,20,25)),
    block([3.5,14,6.25],[12.5,14.5,9],(1,0,19,1)),
    block([3.5,1.5,6.25],[12.5,2,9],(1,25,19,26)),
    detailed([4.25,14.5,7],[6.5,15.15,8.5],COPPER),
    detailed([7.15,14.5,7],[9.15,15.1,8.5],BUTTON),
    detailed([10.15,14.5,6.85],[11.75,14.69,8.45],SOCKET),
    detailed([12.95,9.2,6.8],[13.5,11.75,8.5],KNURL)
]
# The north-facing decorated front is rotated toward the GUI and hand camera.
def view(rotation,translation,scale):
    return {'rotation':rotation,'translation':translation,'scale':[scale]*3}
model={'parent':'minecraft:block/block','gui_light':'front','textures':{
    'particle':f'custommusic:item/{NAME}','atlas':f'custommusic:item/{NAME}'},
    'elements':mesh,'display':{
    'gui':view([13,162,0],[0,-0.25,0],1),
    'ground':view([0,0,0],[0,2.5,0],.48),
    'fixed':view([0,180,0],[0,0,0],.92),
    'firstperson_righthand':view([0,158,5],[1.1,1.3,0],.77),
    'firstperson_lefthand':view([0,202,-5],[1.1,1.3,0],.77),
    'thirdperson_righthand':view([0,153,8],[0,3,1],.54),
    'thirdperson_lefthand':view([0,207,-8],[0,3,1],.54)}}
(ROOT/'models/item'/f'{NAME}.json').write_text(json.dumps(model,indent=2)+'\n')
