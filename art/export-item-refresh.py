"""Export authored atlas to Minecraft item PNG files. Input atlas is retained in project evidence.
The sheet is keyed on magenta for transparent cutouts and exported using nearest-neighbour sampling.
Usage: python3 art/export-item-refresh.py /path/to/generated-atlas.png
"""
from pathlib import Path
from PIL import Image
import sys
rows=[['advanced_power_supply','antenna','chassis','circuit','coil','control_chipset'],
 ['disc','display_matrix','gear','guide_book','membrane','graphics_processor'],
 ['memory_module','optical_fiber','pocket_remote','receiver','reinforced_frame','touch_sensor']]
sheet=Image.open(sys.argv[1]).convert('RGB');assert sheet.size==(1536,1024)
xs=(0,280,520,766,1015,1260,1536);ys=(0,350,636,1024)
out=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic/textures/item'
for row,names in enumerate(rows):
 for col,name in enumerate(names):
  im=sheet.crop((xs[col],ys[row],xs[col+1],ys[row+1])).convert('RGBA')
  def key(px):
   r,g,b,_=px
   if min(r,b)>45 and min(r,b)>g*1.25+15 and abs(r-b)<100:return 0,0,0,0
   return r,g,b,255
  im.putdata([key(px) for px in im.get_flattened_data()])
  bbox=im.getbbox();assert bbox
  im=im.crop(bbox);w,h=im.size
  ratio=29/max(w,h);size=(max(1,round(w*ratio)),max(1,round(h*ratio)))
  im=im.resize(size,resample=Image.Resampling.NEAREST)
  dst=Image.new('RGBA',(32,32));dst.paste(im,((32-im.width)//2,(32-im.height)//2));dst.save(out/(name+'.png'),optimize=True)
