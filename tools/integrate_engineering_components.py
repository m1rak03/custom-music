"""One-time post-merge recipe integration (only newly added devices; refuses unexpected recipes).
Usage: python tools/integrate_engineering_components.py --apply
Run check_engineering_components.py --integrated afterwards.
"""
import json,argparse
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
DIR=ROOT/'src/main/resources/data/custommusic/recipe'
def m(key,n=1):return {'ingredient':{'item':key},'count':n}
C='custommusic:';M='minecraft:'
BEFORE={
'structure_locator':[m(M+'compass'),m(C+'receiver'),m(C+'chassis'),m(C+'display_matrix')],
'portable_laptop':[m(C+'computer_tower'),m(C+'computer_monitor'),m(C+'memory_module'),m(C+'reinforced_frame')],
'aurora_console':[m(C+'chassis'),m(C+'graphics_processor'),m(C+'memory_module',2),m(C+'control_chipset'),m(C+'advanced_power_supply')],
'ember_console':[m(C+'chassis'),m(C+'graphics_processor'),m(C+'memory_module',2),m(C+'control_chipset'),m(C+'reinforced_frame'),m(C+'advanced_power_supply')],
'console_gamepad':[m(C+'circuit'),m(C+'chassis'),m(C+'receiver'),m(M+'copper_ingot',2)],
}
AFTER={
'structure_locator':[m(M+'compass'),m(C+'cm_rf_module'),m(C+'chassis'),m(C+'display_matrix'),m(C+'cm_direction_sensor'),m(C+'cm_navigation_board')],
'portable_laptop':[m(C+'computer_tower'),m(C+'computer_monitor'),m(C+'cm_memory_board'),m(C+'cm_battery_pack'),m(C+'cm_laptop_hinge',2)],
'aurora_console':[m(C+'chassis'),m(C+'graphics_processor'),m(C+'cm_motherboard'),m(C+'control_chipset'),m(C+'cm_cooling_module'),m(C+'advanced_power_supply')],
'ember_console':[m(C+'reinforced_frame'),m(C+'graphics_processor'),m(C+'cm_motherboard'),m(C+'control_chipset'),m(C+'cm_cooling_module'),m(C+'advanced_power_supply')],
'console_gamepad':[m(C+'cm_controller_pcb'),m(C+'cm_controller_shell'),m(C+'receiver'),m(C+'cm_thumbstick',2),m(C+'cm_haptic_motor')],
}
def prepare():
 from check_engineering_components import NEW
 assert all(any(i['ingredient']['item']==C+x for x in NEW) for row in AFTER.values() for i in row if i['ingredient']['item'].startswith(C+'cm_'))
 out={}
 for id,parts in BEFORE.items():
  p=DIR/(id+'.json')
  if not p.exists():continue
  current=json.loads(p.read_text())
  if current['materials']==AFTER[id]:continue
  if current['materials']!=parts or current['result']['id']!=C+id:raise ValueError('Unexpected independent feature recipe; inspect before integration: '+id)
  out[p]=dict(current,materials=AFTER[id])
 return out
if __name__=='__main__':
 cli=argparse.ArgumentParser(description=__doc__);cli.add_argument('--apply',action='store_true');args=cli.parse_args();out=prepare()
 print('Only these new recipes will change:',', '.join(p.stem for p in out) or '(none)')
 if args.apply:
  for p,r in out.items():p.write_text(json.dumps(r,indent=2)+'\n')
