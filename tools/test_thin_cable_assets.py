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
            self.assertEqual(([7.5]*3,[8.5]*3),(core['from'],core['to']))
            self.assertEqual(([7.5,7.5,0],[8.5,8.5,7.5]),(arm['from'],arm['to']))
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
            self.assertGreaterEqual(max(el['to'][0] for el in item['elements'])-min(el['from'][0] for el in item['elements']),10)
            path=ASSETS/'textures/block'/(id+'_sheathed.png')
            self.assertTrue(path.is_file())
            data=path.read_bytes();self.assertEqual(struct.unpack('>II',data[16:24]),(32,32))
            imgs.append(data)
        self.assertNotEqual(imgs[0],imgs[1])
    def test_inventory_loops_have_an_open_center_and_distinct_connectors(self):
        items = [model('models/item/'+id) for id in IDS]
        for item in items:
            els=item['elements']
            self.assertTrue(any(el.get('name')=='connector_tip' for el in els))
            self.assertGreaterEqual(len(els),10)
            self.assertFalse(any(el['from'][0] <= 8 <= el['to'][0] and el['from'][1] <= 10 <= el['to'][1] for el in els))
            for el in els:
                self.assertTrue(all(0 <= a < b <= 16 for a,b in zip(el['from'],el['to'])))
        tips=[next(el for el in i['elements'] if el['name']=='connector_tip') for i in items]
        self.assertNotEqual(tips[0]['from'],tips[1]['from'])
if __name__=='__main__': unittest.main()
