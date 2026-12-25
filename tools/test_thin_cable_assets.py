"""Model/UV regressions for both cable families. No game assets or runtime required."""
import json, struct, unittest, zlib
from pathlib import Path
ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/custommusic'
IDS = ('audio_cable','media_cable')
DIRECTIONS={'north':(0,0),'east':(0,90),'south':(0,180),'west':(0,270),'up':(270,0),'down':(90,0)}
def model(name):
    return json.loads((ASSETS / (name+'.json')).read_text())
class CableAssets(unittest.TestCase):
    def test_exact_width_and_no_gap(self):
        for id in IDS:
            core=model('models/block/'+id)['elements'][0]; arm=model('models/block/'+id+'_arm')['elements'][0]
            self.assertEqual(([6.5]*3,[9.5]*3),(core['from'],core['to']))
            self.assertEqual(([7,7,0],[9,9,6.5]),(arm['from'],arm['to']))
    def test_six_rotations_and_sheath_direction(self):
        for id in IDS:
            parts=model('blockstates/'+id)['multipart']
            self.assertEqual(len(parts),7)
            seen={}
            for part in parts[1:]:
                d, = part['when']; a=part['apply']
                self.assertEqual(part['when'][d],'true'); self.assertFalse(a.get('uvlock', False))
                self.assertEqual(a['model'],'custommusic:block/'+id+'_arm'); seen[d]=(a.get('x',0),a.get('y',0))
            self.assertEqual(DIRECTIONS,seen)
            faces=model('models/block/'+id+'_arm')['elements'][0]['faces']
            for face in ('east','west','up','down'):
                self.assertIn(faces[face].get('rotation',0)%180,(90,) if face in ('up','down') else (0,))
    def test_item_and_new_sheath(self):
        imgs=[]
        for id in IDS:
            name='custommusic:block/'+id+'_sheathed'
            for prefix in ('models/block/'+id,'models/block/'+id+'_arm','models/item/'+id):
                data=model(prefix)
                self.assertEqual(name,data.get('textures',{}).get('cable'))
            item=model('models/item/'+id)
            self.assertTrue(any(max(b-a for a,b in zip(el['from'],el['to']))>=10 for el in item['elements']))
            path=ASSETS/'textures/block'/(id+'_sheathed.png')
            self.assertTrue(path.is_file())
            data=path.read_bytes();self.assertEqual(struct.unpack('>II',data[16:24]),(32,32))
            imgs.append(data)
        self.assertNotEqual(imgs[0],imgs[1])
if __name__=='__main__': unittest.main()
