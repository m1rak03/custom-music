"""Asset-only regressions. Run with standard Python 3."""
import unittest, hashlib,json, struct, zlib
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
ASSET=ROOT/'src/main/resources/assets/custommusic'
OLD=json.loads((ROOT/'art/item-refresh-baseline.json').read_text())
def rgba(png):
 chunks={};offset=8;payload=[]
 assert png[:8]==b"\x89PNG\r\n\x1a\n"
 while offset<len(png):
  size,kind=struct.unpack_from(">I4s",png,offset);data=png[offset+8:offset+8+size]
  assert zlib.crc32(kind+data)&0xffffffff==struct.unpack_from(">I",png,offset+8+size)[0]
  if kind==b"IHDR":
   w,h,depth,color,compression,filter_,interlace=struct.unpack(">IIBBBBB",data)
   assert [depth,color,compression,filter_,interlace]==[8,6,0,0,0]
  if kind==b"IDAT":payload.append(data)
  offset+=12+size
 raw=zlib.decompress(b"".join(payload));stride=w*4;prev=[0]*stride;out=[]
 def paeth(a,b,c):
  p=a+b-c;pa,pb,pc=abs(p-a),abs(p-b),abs(p-c)
  return a if pa<=pb and pa<=pc else b if pb<=pc else c
 for y in range(h):
  mode=raw[y*(stride+1)];row=list(raw[y*(stride+1)+1:(y+1)*(stride+1)])
  for i,v in enumerate(row):
   a=row[i-4] if i>=4 else 0;b=prev[i];c=prev[i-4] if i>=4 else 0
   row[i]=(v+(0,a,b,(a+b)//2,paeth(a,b,c))[mode])%256
  out.extend(tuple(row[x:x+4]) for x in range(0,stride,4));prev=row
 return w,h,out

class RefreshedItems(unittest.TestCase):
 def test_original_ids_repainted_and_isolated(self):
  seen=set()
  for name,digest in OLD.items():
   p=ASSET/'textures/item'/f'{name}.png'
   data=p.read_bytes()
   h=hashlib.sha256(data).hexdigest()
   self.assertNotEqual(h,digest,name);self.assertNotIn(h,seen);seen.add(h)
   w,h,pix=rgba(data)
   self.assertEqual((w,h),(32,32))
   opaque=[(i%w,i//w) for i,(*_,a) in enumerate(pix) if a]
   self.assertGreater(len(opaque),80)
   self.assertTrue(all(1<=x<=30 and 1<=y<=30 for x,y in opaque),name)
   self.assertFalse(any(r>180 and b>180 and g<70 and a for r,g,b,a in pix),name)
 def test_model_resolves_own_original_id(self):
  for name in set(OLD)-{'gear'}: # Old unused gear texture retained as art resource.
   m=json.loads((ASSET/'models/item'/f'{name}.json').read_text())
   self.assertEqual(m['textures']['layer0'],'custommusic:item/'+name)
if __name__=='__main__':unittest.main()
