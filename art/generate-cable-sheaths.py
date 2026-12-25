"""Reproducible, original 32x32 indexed material atlas. No source image/import required."""
from pathlib import Path
import struct,zlib
ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic/textures/block'
def chunk(tag, data):return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data)&0xffffffff)
def material(key,metal):
    # U runs along the jacket; V=11 is a single continuous tracer across the entire tile.
    # Soft axial shading and very sparse, low-contrast local seams on the rubber.
    rows=[]
    for y in range(32):
        row=bytearray([0])
        for x in range(32):
            if y==11:color=metal
            else:
                tone=(29,33,38,44,47,45,41,38,35,32,31,30,29,28,27,26)[y//2]
                if x in (4,5,21) and y in (5,6,16,24): tone-=3
                color=(tone,tone+3,tone+6)
            row.extend(color)
        rows.append(row)
    png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',32,32,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows),9))+chunk(b'IEND',b'')
    (ROOT/(key+'_cable_sheathed.png')).write_bytes(png)
if __name__=='__main__':
    material('audio',(128,88,60));material('media',(52,103,103))
