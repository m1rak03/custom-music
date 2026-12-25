"""Static resource regression: existing storage and old saved wireless states resolve model pieces; retained wireless geometry no longer implies functional controls."""
import unittest
import itertools
import json
from pathlib import Path

ASSET=Path(__file__).resolve().parents[1]/'src/main/resources/assets/custommusic'


class EquipmentPanelModels(unittest.TestCase):
    def read(self,relative):
        return json.loads((ASSET / relative).read_bytes())

    def test_every_registered_state_has_exact_pieces(self):
        for dev in ('wireless_transmitter','wireless_receiver','server_storage'):
            parts=self.read(f'blockstates/{dev}.json')['multipart']
            for face,led,step in itertools.product(('north','east','south','west'),range(3),range(1,9)):
                state={'facing':face,'panel_state':str(led),'range_step':str(step)}
                matched=[p['apply'] for p in parts if all(state[k]==v for k,v in p['when'].items())]
                with self.subTest(dev=dev,state=state):
                    self.assertEqual(len(matched),3 if dev=='wireless_transmitter' else 2)
                    self.assertEqual(set(m['y'] for m in matched),{{'north':0,'east':90,'south':180,'west':270}[face]})
                    base=[m for m in matched if m['model'].endswith('/'+dev)]
                    self.assertEqual(len(base),1)
                    self.assertEqual(sum(m['model'].endswith('equipment_panel_led_'+str(led)) for m in matched),1)
                    if dev=='wireless_transmitter':self.assertEqual(sum(m['model'].endswith('equipment_range_'+str(step)) for m in matched),1)
                    for m in matched:self.assertTrue((ASSET/('models/'+m['model'].split(':')[1]+'.json')).exists())
    def test_existing_button_mesh_geometry_is_preserved(self):
        for dev,n in [('wireless_transmitter',3),('wireless_receiver',3),('server_storage',2)]:
            elements=self.read(f'models/block/{dev}.json')['elements']
            body_buttons=elements[1:n+1]
            for i,element in enumerate(body_buttons):
                with self.subTest(dev=dev,button=i):
                    u0,u1=[(1,5),(6,10),(11,15)][i]
                    self.assertEqual((element['from'][:2],element['to'][:2]),([16-u1,2],[16-u0,6]))
    def test_range_gauge_grows_and_is_bounded(self):
        lengths=[]
        for i in range(1,9):
            e=self.read(f'models/block/equipment_range_{i}.json')['elements'][0];lengths.append(round(e['to'][0]-e['from'][0],6))
        self.assertTrue(all(b>a for a,b in zip(lengths,lengths[1:])))
        self.assertLessEqual(lengths[-1],14)


if __name__=='__main__':unittest.main()
