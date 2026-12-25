"""Original, deterministic cable jacket atlases and two hand/inventory models."""
import json
from pathlib import Path
import struct,zlib
ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic'
def chunk(tag, data):return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data)&0xffffffff)
def material(key,metal):
    # Quiet irregular moulded-rubber highlights instead of a bright continuous stripe.
    # The ends are solid graphite; three tiny dashes distinguish the two cable families.
    rows=[]
    for y in range(32):
        row=bytearray([0])
        for x in range(32):
            tone=(24,27,32,36,39,37,33,30,28,26,25,24,24,23,23,23)[y//2]
            if (x*5+y*3)%41==0:tone+=2
            color=(tone,tone+3,tone+5)
            if y in (10,11) and x in (6,7,8,21,22):color=metal
            row.extend(color)
        rows.append(row)
    png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',32,32,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows),9))+chunk(b'IEND',b'')
    (ROOT/'textures/block'/(key+'_cable_sheathed.png')).write_bytes(png)

def item(key):
    tex=f'custommusic:block/{key}_cable_sheathed'
    els=[]
    def box(name,lo,hi,uv=(0,0,16,16)):
        els.append({'name':name,'from':lo,'to':hi,'faces':{d:{'texture':'#cable','uv':uv} for d in ('north','east','south','west','up','down')}})
    # Wound lead read from the front: a stepped, round silhouette with daylight through it.
    box('crown',[4,13,7],[12,14.5,8.5]);box('upper_left',[2.5,11.5,7],[4,13.75,8.5])
    box('upper_right',[12,11.5,7],[13.5,13.75,8.5]);box('left',[1.25,7,7],[2.75,12,8.5])
    box('right',[13.25,7,7],[14.75,12,8.5]);box('heel_left',[2.5,5.5,7],[4,7.5,8.5])
    box('heel_right',[12,5.5,7],[13.5,7.5,8.5]);box('return',[4,5,7],[12,6.5,8.5])
    box('far_lead',[3.25,2,7.1],[4.45,5.65,8.3]);box('far_boot',[2.9,1.4,6.9],[4.8,3,8.5])
    box('near_lead',[10.6,3.2,7],[12,5.6,8.5]);box('strain_relief',[10.3,2.75,6.9],[12.3,3.65,8.6])
    # A warm metal pin on the audio plug, a broad cool crimp on the media lead.
    accent=(3.05,5.05,3.95,5.45)
    if key=='audio':
        box('boot',[10.1,1.8,6.7],[12.5,2.8,8.8])
        box('connector_tip',[10.85,.2,7.2],[11.75,1.8,8.15],accent)
    else:
        box('boot',[9.65,1.85,6.6],[12.95,2.8,8.9])
        box('connector_tip',[9.95,.8,6.85],[12.65,1.85,8.65],accent)
    obj={'parent':'minecraft:block/block','textures':{'particle':tex,'cable':tex},'elements':els,
        'display':{'gui':{'rotation':[8,168,-12],'scale':[1.04,1.04,1.04]},'ground':{'rotation':[0,0,0],'scale':[.45,.45,.45]}}}
    (ROOT/'models/item'/(key+'_cable.json')).write_text(json.dumps(obj,indent=1,separators=(',',':'))+'\n')
if __name__=='__main__':
    for key,metal in [('audio',(122,86,55)),('media',(59,99,98))]:
        material(key,metal);item(key)
