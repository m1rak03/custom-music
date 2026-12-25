"""Original vanilla-inspired 16px workshop surfaces, doubled only to retain existing 32px PNG formats.
Fixed limited palettes and coarse clusters; no gradients. Engineering table and its notebook are
intentionally not generated or modified. No changes to model UV, runtime controls or existing IDs.
"""
from pathlib import Path
from PIL import Image,ImageDraw

ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic/textures/block'
# Hand-selected coarse tones; only color clusters, not procedural continuous noise.
IRON=(103,104,101); IRON_LIGHT=(144,143,135); IRON_DARK=(74,76,74)
STONE=(65,68,65); STONE_DARK=(48,50,48); DARK=(35,38,37); BLACK=(26,28,28)
COPPER=(181,107,71); COPPER_LIGHT=(210,143,96); COPPER_DARK=(130,76,49)
WOOD=(105,75,49); WOOD_LIGHT=(139,102,64); WOOD_DARK=(78,53,35); WOOD_DEEP=(61,42,30)
TEAL=(77,132,118); SLATE=(78,88,87); IVORY=(181,174,149)
def fresh(c):return Image.new('RGB',(16,16),c)
def rect(im,b,c):ImageDraw.Draw(im).rectangle(b,fill=c)
def line(im,pts,c,w=1):ImageDraw.Draw(im).line(pts,fill=c,width=w)
def pt(im,x,y,c):im.putpixel((x,y),c)
def save(im,n,size=32,mode='RGBA'):
 if size!=16:im=im.resize((size,size),Image.Resampling.NEAREST)
 im.convert(mode).save(ROOT/(n+'.png'),optimize=True)
def clusters(im,arr):
 # Intentional block-like surface variations: each rectangle is 1–4 logical pixels, fixed colors.
 for x,y,X,Y,c in arr:rect(im,(x,y,X,Y),c)
def recess(im,b,fill,high=IRON_LIGHT,border=DARK):
 x,y,X,Y=b;rect(im,b,border)
 if X-x>=2 and Y-y>=2:
  rect(im,(x+1,y+1,X-1,Y-1),fill)
  line(im,[(x+1,Y-1),(x+1,y+1),(X-1,y+1)],high)
def metal():
 # An iron/stone casing like vanilla machine blocks: broad faces with stone chips,
 # copper mounting corners, not a modern micro-bevel frame.
 a=fresh(IRON)
 clusters(a,[(2,2,4,2,(117,116,111)),(8,2,10,3,(110,110,104)),
   (4,5,5,6,(91,93,89)),(10,7,13,8,(94,97,92)),(6,9,8,10,(111,112,105)),
   (2,12,4,13,(97,98,94)),(10,12,12,13,(119,118,111))])
 line(a,[(0,15),(0,0),(15,0)],IRON_LIGHT)
 line(a,[(1,15),(15,15),(15,1)],IRON_DARK)
 for x,y in ((1,1),(14,1),(1,14),(14,14)):
  pt(a,x,y,COPPER);pt(a,x,y+1 if y<8 else y-1,COPPER_DARK)
 save(a,'copper_side')
 # Vanilla-like dark timber boards: offset seams, hand painted wide streaks.
 a=fresh(WOOD)
 for y in (0,4,8,12):
  line(a,[(0,y),(15,y)],WOOD_DARK)
  line(a,[(0,y+1),(15,y+1)],WOOD_LIGHT)
 for y,x in [(0,5),(4,11),(8,4),(12,11)]:
  line(a,[(x,y+1),(x,y+3)],WOOD_DARK)
  line(a,[(2 if x>8 else 9,y+2),(6 if x>8 else 12,y+2)],(117,83,52))
  line(a,[(x+1,y+3),(min(15,x+3),y+3)],(91,62,40))
 save(a,'wood_side')
 # Walnut radio body. Chunkier panels in just four tones, not a detailed gradient.
 a=fresh((101,73,46))
 line(a,[(0,15),(0,0),(15,0)],WOOD_LIGHT);line(a,[(1,15),(15,15),(15,1)],WOOD_DEEP)
 for y in (3,7,11):
  line(a,[(1,y),(14,y)],WOOD_DARK)
  line(a,[(2,y+1),(13,y+1)],(115,82,49))
 for x,y in [(2,2),(13,2),(2,13),(13,13)]:pt(a,x,y,COPPER)
 save(a,'radio_side')
def radio():
 a=fresh(WOOD)
 line(a,[(0,15),(0,0),(15,0)],WOOD_LIGHT);line(a,[(1,15),(15,15),(15,1)],WOOD_DEEP)
 # Hardware static fallback at identical logical coordinates to native dial and button array.
 # No fake tuned frequency, power-on glow or live signal.
 recess(a,(1,0,14,5),STONE_DARK,COPPER_LIGHT,COPPER_DARK)
 rect(a,(2,1,4,1),COPPER)
 line(a,[(2,4),(13,4)],TEAL)
 for x in (3,5,7,9,11,13):pt(a,x,3,IVORY)
 # Rectangles use 16-unit coordinates; 32px radio native zones are exactly doubled.
 for x in (2,11):
  rect(a,(x,6,x+2,8),COPPER_DARK)
  pt(a,x+1,6,COPPER_LIGHT);pt(a,x,7,COPPER);pt(a,x+1,7,IRON_DARK)
  pt(a,x+2,7,COPPER);pt(a,x+1,8,COPPER)
 recess(a,(6,6,9,8),IRON_LIGHT,IRON,DARK)
 for x in (1,5,8,12):
  rect(a,(x,10,x+2,12),WOOD_DEEP)
  rect(a,(x+1,10,x+2,11),STONE)
  pt(a,x+1,11,IRON_LIGHT)
 line(a,[(2,13),(13,13)],WOOD_DARK)
 for x in range(2,14,2):pt(a,x,14,BLACK)
 save(a,'radio_front')
def transport():
 # Player uses the classic wood body timber and iron front plate; visible empty rack,
 # four stationary shadows are covered by the same existing live controls.
 a=fresh(WOOD);line(a,[(0,15),(0,0),(15,0)],WOOD_LIGHT);line(a,[(1,15),(15,15),(15,1)],WOOD_DARK)
 recess(a,(1,2,14,7),STONE_DARK,IRON_DARK)
 for x in range(3,14,2):line(a,[(x,3),(x,6)],SLATE)
 recess(a,(2,8,13,10),BLACK,IRON_LIGHT)
 rect(a,(1,11,14,13),STONE_DARK)
 for x in (3,13):
  pt(a,x-1,12,COPPER_DARK);pt(a,x,11,COPPER);pt(a,x,12,IRON);pt(a,x,13,COPPER_DARK)
 rect(a,(5,11,7,13),STONE);pt(a,6,12,IRON_LIGHT)
 rect(a,(9,11,10,13),STONE);pt(a,9,12,IRON_LIGHT)
 for x in (1,14):pt(a,x,14,COPPER)
 save(a,'player_front')
 # Writer keeps a recognizable iron plate, disc icon and actual tray/status positions.
 a=fresh(IRON)
 clusters(a,[(1,2,2,3,IRON_LIGHT),(13,5,14,6,IRON_DARK),(1,9,2,10,IRON_DARK),(12,13,14,14,(115,117,110))])
 line(a,[(0,15),(0,0),(15,0)],IRON_LIGHT);line(a,[(1,15),(15,15),(15,1)],IRON_DARK)
 recess(a,(3,2,12,6),STONE_DARK,IRON_DARK)
 rect(a,(6,3,9,5),BLACK);rect(a,(7,3,8,5),DARK)
 pt(a,7,4,TEAL);pt(a,8,4,TEAL)
 recess(a,(4,8,11,10),BLACK,IRON_LIGHT)
 rect(a,(6,11,9,13),COPPER_DARK);rect(a,(7,12,8,12),COPPER)
 for x in (2,3,12,13):pt(a,x,12,DARK)
 save(a,'writer_front')
def tiny():
 # A BER multiplies the texture by authoritative controls' tints. Preserve near-white neutrality;
 # use only very sparse non-gradient highlights so the world knobs look vanilla but stay readable.
 a=fresh((244,244,244))
 for x,y,X,Y in [(2,3,5,3),(8,5,10,6),(5,9,7,9),(12,12,13,13),(0,14,2,15)]:
  rect(a,(x,y,X,Y),(239,239,239))
 save(a,'physical_panel_mesh',16,'RGB')
 a=fresh(STONE_DARK)
 clusters(a,[(1,1,4,2,STONE),(5,4,8,5,(57,60,58)),(11,2,12,3,STONE),
  (2,8,4,9,(41,44,43)),(10,10,13,11,(57,61,58)),(4,13,7,14,STONE)])
 save(a,'physical_panel_plate',16,'RGB')
def decks():
 # Default model UV selects two 6x6 logical pixels each: [1:7] and [9:15] × [2:8].
 # Paint each authentic platter independently, based on actual unmodified UV.
 a=fresh(STONE_DARK)
 pattern=[
  '..cc..',
  '.cddc.',
  'cdttdc',
  'cdttdc',
  '.cddc.',
  '..cc..'
 ]
 colors={'.':STONE_DARK,'c':COPPER,'d':DARK,'t':TEAL}
 for start in (1,9):
  for y,row in enumerate(pattern):
   for x,ch in enumerate(row):pt(a,start+x,2+y,colors[ch])
 line(a,[(0,11),(15,11)],IRON_DARK)
 save(a,'dj_disc')
if __name__=='__main__':
 metal();radio();transport();tiny();decks()
