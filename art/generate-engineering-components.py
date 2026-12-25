"""Original 32×32 pixel sprites. All geometry authored here, rasterized on integer pixel coords."""
from PIL import Image, ImageDraw
from pathlib import Path
out=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic/textures/item'
D='#20252c'; S='#3e4851'; L='#8c9da1'; HI='#c9d4cd'; C='#ae633d'; CL='#edaa67'; O='#78472d'; G='#305b4b'; GL='#629c78'; B='#1e5963'; BL='#75dddd'; GOLD='#c8a556'
def icon(name,kind):
 im=Image.new('RGBA',(32,32),(0,0,0,0)); d=ImageDraw.Draw(im)
 def poly(pts,c,edge=D):d.polygon(pts,fill=c,outline=edge)
 def r(x,y,w,h,c,edge=None):d.rectangle((x,y,x+w-1,y+h-1),fill=c,outline=edge)
 def line(pts,c,w=1):d.line(pts,fill=c,width=w)
 def oval(x,y,w,h,c,edge=None):d.ellipse((x,y,x+w-1,y+h-1),fill=c,outline=edge)
 def slab(x,y,w,h,s=4,top=S,side=D):
  poly([(x,y),(x+w,y),(x+w+s,y+s),(x+w+s,y+s+h),(x+s,y+s+h),(x,y+h)],side)
  poly([(x,y),(x+w,y),(x+w+s,y+s),(x+s,y+s)],top)
  poly([(x+s,y+s),(x+w+s,y+s),(x+w+s,y+s+h),(x+s,y+s+h)],S)
  line([(x+s+1,y+s+1),(x+w+s-1,y+s+1)],L)
 def contacts(x,y,n,dir=1):
  for i in range(n):
   r(x+i*3 if dir==1 else x,y if dir==1 else y+i*3,2 if dir==1 else 3,3 if dir==1 else 2,GOLD)
 def pcb(x,y,w,h):
  r(x,y,w,h,G,D);r(x+1,y+1,w-2,1,GL);r(x+1,y+h-2,w-2,1,'#183b31')
  for i in (0,1,2):line([(x+3,y+3+i*3),(x+5+i*2,y+3+i*3),(x+5+i*2,y+h-4),(x+w-4,y+h-4)],C)
  for a,b in [(x+2,y+2),(x+w-3,y+2),(x+2,y+h-3),(x+w-3,y+h-3)]:r(a,b,1,1,HI)
 def chip(x,y,w,h,col=S):
  r(x,y,w,h,col,D);r(x+1,y+1,w-2,1,L)
  for yy in range(y+2,y+h-1,3):r(x-2,yy,2,1,GOLD);r(x+w,yy,2,1,GOLD)
  for xx in range(x+2,x+w-1,3):r(xx,y-2,1,2,GOLD);r(xx,y+h,1,2,GOLD)
 def coil(x,y):
  oval(x,y,13,16,D);r(x+2,y+5,9,13,C,D)
  for yy in range(y+7,y+16,3):r(x+2,yy,9,1,CL);r(x+2,yy+1,9,1,O)
  oval(x,y,13,7,S,D);oval(x+4,y+2,5,3,D)
 def prism(x,y,w,h,c):
  poly([(x,y+3),(x+w-4,y),(x+w,y+4),(x+w,y+h),(x+4,y+h+3),(x,y+h-1)],c)
  line([(x+2,y+4),(x+w-4,y+1),(x+w-1,y+4)],HI)
 if kind=='die':
  slab(6,7,17,11,3,GOLD,D);poly([(10,11),(20,9),(24,15),(13,19)],'#69539a');line([(12,13),(19,11),(21,15)],'#aabbe9');line([(14,17),(19,16)],BL)
 elif kind=='cpu':
  chip(6,6,20,20);r(9,9,14,14,GOLD,D);r(11,11,10,10,'#8e938f');r(12,12,8,2,HI);r(13,15,5,5,'#606f73')
 elif kind=='memoryic':
  chip(8,9,16,13,'#273332');r(12,12,8,5,'#495a57');r(19,19,2,1,HI)
 elif kind=='ram':
  pcb(3,10,26,12);contacts(6,21,7)
  for x in (6,13,20):r(x,12,5,7,D);r(x+1,13,3,1,L)
 elif kind=='mother':
  pcb(4,4,24,24);chip(9,8,10,10);r(12,11,4,4,B);r(21,8,4,14,D);r(22,9,1,12,GOLD);r(8,22,10,3,L);r(20,25,5,2,BL)
 elif kind=='fin':
  for k in range(3,-1,-1):poly([(7+k*3,8-k),(10+k*3,6-k),(24+k*2,15+k),(22+k*2,18+k),(7+k*3,12-k)],L);line([(8+k*3,8-k),(10+k*3,7-k),(23+k*2,15+k)],HI)
 elif kind=='cooler':
  slab(4,7,20,14,4,L,D)
  for x in range(7,25,3):line([(x,9),(x+3,12),(x+3,22)],D,2)
  oval(10,9,14,14,D,L);oval(13,12,8,8,S)
  for pts in [[(16,12),(20,15),(17,16)],[(20,17),(16,21),(15,18)],[(14,20),(11,16),(15,16)],[(11,14),(15,11),(16,15)]]:poly(pts,L)
 elif kind=='capacitor':
  r(11,24,1,4,HI);r(20,24,1,4,HI);r(9,8,14,17,B,D);oval(9,5,14,8,S,D);r(11,13,2,10,BL);r(19,12,2,11,L);line([(14,8),(19,8)],HI)
 elif kind=='regulator':
  pcb(4,6,24,20);coil(5,5);chip(20,12,5,9);r(6,21,5,4,B);r(7,22,2,1,BL);contacts(20,25,2)
 elif kind=='rail':
  for q in (0,6):
   poly([(4+q,9-q),(9+q,6-q),(27-q,20-q),(23-q,25-q),(4+q,13-q)],S);line([(6+q,9-q),(9+q,7-q),(26-q,20-q)],L);line([(8+q,11-q),(23-q,22-q)],C)
 elif kind=='driver':
  pcb(4,8,24,17);chip(12,11,10,10);contacts(7,24,6);r(6,10,4,4,BL);line([(24,12),(25,12),(25,21)],BL)
 elif kind=='backlight':
  poly([(4,22),(5,17),(25,5),(29,8),(28,13),(8,25)],S)
  for i in range(6):r(7+i*3,18-i*2,3,3,BL,HI)
  r(6,24,2,3,C);r(9,25,2,2,C)
 elif kind=='cell':
  r(10,9,12,17,B,D);oval(10,6,12,6,L,D);r(14,4,4,4,L,D);r(12,12,2,12,BL);r(19,12,1,11,HI);r(10,25,12,2,S)
 elif kind=='battery':
  slab(4,8,20,15,3,S,D);r(9,14,6,9,B,D);r(17,14,6,9,B,D);r(10,15,4,7,BL);r(18,15,4,7,BL);r(25,15,3,4,C);r(25,20,3,4,GOLD)
 elif kind=='hinge':
  slab(4,11,10,10,3,L,D);slab(18,10,7,10,3,L,D);r(13,8,7,18,C,D);oval(13,5,7,6,CL,D);r(16,7,1,17,HI);r(8,16,2,2,D);r(24,16,2,2,D)
 elif kind=='matrix':
  r(5,5,22,22,'#bbad7b',D)
  for x in (9,15,21):
   for y in (9,15,21):oval(x,y,5,5,C,O);r(x+1,y+1,2,2,GOLD)
  line([(10,11),(24,11),(24,26)],O);line([(10,17),(14,17),(14,25)],O)
 elif kind=='shell':
  poly([(4,12),(8,8),(13,9),(19,9),(24,8),(28,12),(28,22),(25,25),(21,24),(18,20),(13,20),(9,24),(6,25),(4,22)],S)
  line([(5,13),(9,9),(14,10),(19,10),(23,9),(27,13)],L);r(8,13,6,6,D);r(20,13,5,6,D);r(13,16,6,3,B)
 elif kind=='thumb':
  oval(8,16,16,12,S,D);r(13,10,6,11,L,D);oval(7,5,18,12,D,L);oval(10,7,12,7,'#525e66',D);line([(11,9),(20,9)],L)
 elif kind=='pad':
  poly([(4,10),(10,7),(22,7),(28,10),(28,21),(23,25),(19,20),(13,20),(9,25),(4,21)],G)
  chip(13,12,6,6);line([(8,11),(11,14),(11,21)],C);line([(23,11),(20,15),(20,21)],C)
  for x,y in [(8,12),(9,18),(22,12),(24,17)]:oval(x,y,3,3,GOLD,O)
 elif kind=='motor':
  slab(6,9,16,10,4,L,D);r(12,12,4,11,C,D);r(17,12,4,11,D);r(26,13,3,4,L);r(27,10,4,9,C,D);r(8,22,2,5,CL);r(11,22,2,5,D)
 elif kind=='ferrite':
  oval(5,5,22,22,S,D);oval(10,10,12,12,'#273338',D);d.ellipse((13,13,19,19),fill=(0,0,0,0));line([(9,7),(17,6),(22,9)],L);line([(7,18),(9,23),(14,25)],'#303c41')
 elif kind=='filter':
  pcb(4,7,24,18);oval(7,9,13,13,S,D);oval(11,13,5,5,G,D)
  for a,b in [(9,11),(15,10),(17,13),(16,17),(11,18)]:r(a,b,3,2,CL)
  r(21,10,4,10,B,D);r(22,12,2,5,BL)
 elif kind=='rf':
  pcb(5,7,22,19);chip(11,15,10,7);line([(8,9),(8,12),(12,12),(12,9),(16,9),(16,12),(20,12),(20,9),(24,9)],GOLD,2);contacts(8,25,5)
 elif kind=='direction':
  prism(7,6,18,18,L);oval(9,9,14,14,D,B);line([(16,11),(16,21)],HI);line([(11,16),(21,16)],S);poly([(16,11),(18,17),(13,17)],CL);r(24,20,2,2,BL)
 elif kind=='locproc':
  chip(7,7,18,18,B);r(10,10,12,12,D);line([(13,17),(16,12),(19,17),(16,20),(13,17)],BL,2);r(16,15,1,2,HI)
 elif kind=='nav':
  pcb(4,4,24,24);chip(9,9,9,9);r(20,7,5,7,S);oval(20,17,5,5,B,BL);line([(8,22),(19,22),(19,18)],C);r(6,7,3,2,BL);contacts(8,26,4)
 elif kind=='lens':
  oval(6,5,20,22,D,L);oval(9,8,14,16,B,BL);oval(12,10,8,9,'#689d95');line([(11,16),(13,12),(16,11)],HI,2)
 elif kind=='coupler':
  slab(4,10,19,11,4,S,D);oval(7,8,14,17,D,L);oval(10,11,8,10,B,BL);line([(19,12),(24,11),(27,8)],C,2);line([(19,13),(23,13),(28,17)],BL,2)
 elif kind=='switch':
  slab(4,8,20,16,3,L,D)
  for xx in (8,15,22):
   r(xx,13,4,10,D);r(xx+1,11,2,8,S);r(xx,11,4,2,HI);r(xx,24,3,1,C)
 elif kind=='damper':
  poly([(6,9),(10,6),(22,6),(26,10),(26,23),(21,27),(10,27),(6,23)],'#47545b')
  for y in range(10,24,3):
   for x in range(9,24,3):r(x,y,1,1,L if (x+y)%2 else D)
  line([(8,10),(11,8),(22,8),(24,10)],HI)
 else: raise ValueError(kind)
 im.save(out/(name+'.png'),optimize=True)
pairs={
 'cpu_die':'die','cpu_package':'cpu','memory_ic':'memoryic','memory_board':'ram','motherboard':'mother',
 'cooling_fin':'fin','cooling_module':'cooler','power_capacitor':'capacitor','power_regulator':'regulator','chassis_rail':'rail',
 'display_driver':'driver','backlight_strip':'backlight','lithium_cell':'cell','battery_pack':'battery','laptop_hinge':'hinge',
 'input_matrix':'matrix','controller_shell':'shell','thumbstick':'thumb','controller_pcb':'pad','haptic_motor':'motor',
 'ferrite_core':'ferrite','radio_filter':'filter','rf_module':'rf','direction_sensor':'direction','locator_processor':'locproc',
 'navigation_board':'nav','lens_element':'lens','optical_coupler':'coupler','switch_bank':'switch','acoustic_damper':'damper'}
if __name__=='__main__':
 for key,value in pairs.items():icon('cm_'+key,value)
