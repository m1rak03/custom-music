"""Audit the engineering extension and prove the legacy pack has not changed.
Apply with --integrated once locator has been merged. Uses actual recipe assets,
existing gate manifest and old P2 exact floor-price oracle, never registry stubs.
"""
import argparse,json,hashlib
from collections import defaultdict,Counter
from pathlib import Path
from graphlib import TopologicalSorter
import check_recipe_balance as b
ROOT=Path(__file__).resolve().parents[1]
CONTRACT=json.loads((ROOT/'tools/engineering_components.json').read_text())
NEW={x['id'] for x in CONTRACT['components']};ALTS=CONTRACT['alternateRecipes'];CM=b.CM;MC=b.MC
EXTERNAL=set(b.EXTERNAL)|{MC+'compass',MC+'clock'}
# No dependency on Pillow in CI.
def extension(r):
 b.require(r['type']==b.ENG,'component station')
 b.require(set(r)=={'category','type','materials','result'},'component schema')
 b.require(r['category'] in b.CATALOGUE,'unknown category')
 n=r['result']['count'];b.require(b.integer(n),'output count')
 mats=r['materials'];b.require(1<=len(mats)<=6,'slot bound')
 for m in mats:b.require(set(m)=={'ingredient','count'} and b.integer(m['count']),'material bounds')
 return b.Recipe(r['result']['id'],n,r['category'],tuple((b.options(m['ingredient']),m['count']) for m in mats))
def audit(root=ROOT,integrated=False):
 data=root/'src/main/resources/data/custommusic';paths={p.stem:p for p in (data/'recipe').glob('*.json')}
 old=CONTRACT['baselineSha256']
 for id,digest in old.items():b.require(hashlib.sha256(paths[id].read_bytes()).hexdigest()==digest,f'old recipe changed: {id}')
 legacy={k:b.parse(k,b.read(paths[k])) for k in old}
 baseline=b.read(root/'tools/engineering_components.json')['baselineStages']
 stages=b.read(data/'progression/stages.json')
 old_gates={g['resultId']:g for g in baseline['recipeGates']};current_gates={g['resultId']:g for g in stages['recipeGates']}
 b.require(len(stages['recipeGates'])==len(current_gates)<=128,'gate uniqueness/cap')
 b.require(all(current_gates.get(k)==v for k,v in old_gates.items()),'old gates altered')
 old_milestones={m['id']:m for m in baseline['milestones']};cur_milestones={m['id']:m for m in stages['milestones']}
 # R4 may append precisely one new station-assembly alternative per two legacy stages;
 # the legacy computer-discovery path and every original prerequisite stay intact.
 for k,v in old_milestones.items():
  expected=json.loads(json.dumps(v));actual=cur_milestones.get(k)
  if k in ('custommusic:computing','custommusic:wired_media'):
   for group in expected['allOf']:
    if {'kind':'ITEM_DISCOVERED','subjectId':CM+'multimedia_computer'} in group['anyOf']:
     group['anyOf'].append({'kind':'STATION_ASSEMBLED','subjectId':CM+'computer_tower'})
  b.require(actual==v or actual==expected,'old stage changed beyond approved station alternative: '+k)
 # Exact old bytes and old gates above stand independently of the validator's final integrated allowlist.
 # The shared full-pack validator also checks all legacy and new outputs at integration.
 ext={k:extension(b.read(paths[k])) for k in NEW|ALTS.keys()}
 for k in NEW:
  b.require(ext[k].result==CM+k,'item ID mismatch '+k)
  b.require(CM+k in current_gates,'unregistered gate '+k)
 for k,out in ALTS.items():
  b.require(ext[k].result==CM+out and ext[k].count==legacy[out].count and ext[k].group==legacy[out].group,'alternate changed outcome '+k)
 found_consumers=defaultdict(set)
 recipes=dict(legacy)|ext
 extra=set(paths)-recipes.keys()
 # Integrated contracts include only known vanilla additions or an external ID explicitly present in previous recipe set.
 for k in sorted(extra):
  v=b.read(paths[k])
  if v.get('type')==b.ENG:recipes[k]=extension(v)
 results={r.result for r in recipes.values()}
 for k,r in recipes.items():
  for a,n in r.parts:
   for item in a:
    if item.startswith(CM):b.require(item in results,f'unknown ingredient {item} in {k}')
    if item in {CM+i for i in NEW}:found_consumers[item.removeprefix(CM)].add(k)
 # Every component must reach a real old or new functional device; 3 pending locator pieces are checked by --integrated.
 terminals=set(ALTS.values())|set(CONTRACT['expectedConsumerRecipes'])
 dependents={i:set() for i in NEW}
 for i,consumers in found_consumers.items():
  for k in consumers:
   if k in NEW:dependents[i].add(k)
   else:dependents[i].add('device:'+recipes[k].result.removeprefix(CM))
 pending={i for ids in CONTRACT['expectedConsumerRecipes'].values() for i in ids}
 def useful(i,visited):
  if i.startswith('device:'):return True
  if i in visited:return False
  return any(useful(k,visited|{i}) for k in dependents[i]) or (not integrated and i in pending)
 for k in NEW:b.require(useful(k,set()),f'orphan component {k}')
 if integrated:
  for consumer,ids in CONTRACT['expectedConsumerRecipes'].items():
   if consumer=='structure_locator' or consumer in recipes:
    b.require(consumer in recipes,'missing required locator')
    b.require(set(ids)<={i.removeprefix(CM) for a,n in recipes[consumer].parts for i in a},'unused integration components in '+consumer)
 # All alternatives (not just one branch) must be acyclic.
 graph=defaultdict(set)
 for r in recipes.values():graph[r.result]|={i for a,n in r.parts for i in a if i in results}
 list(TopologicalSorter(graph).static_order())
 # Conservative acquisition: include all old/extended items; vanilla known/acquired externally.
 outcomes={}
 for create in (False,True):
  available={r.result for r in recipes.values() if r.group in (b.SHAPED,b.SHAPELESS)}
  learned=set();events={('TABLE_USED',CM+'engineering_table')};crafted=set();waves=[]
  active={k:r for k,r in recipes.items() if r.group not in (b.SHAPED,b.SHAPELESS) and (create or k not in b.ALTS)}
  while True:
   events|={('ITEM_DISCOVERED',id) for id in available}
   changed=True
   while changed:
    changed=False
    for m in stages['milestones']:
     if m['id'] not in learned and set(m['prerequisites'])<=learned and all(any((a['kind'],a['subjectId']) in events for a in c['anyOf']) for c in m['allOf']):
      learned.add(m['id']);changed=True
   ready={k for k,r in active.items() if k not in crafted and r.result in current_gates and set(current_gates[r.result]['requires'])<=learned and all(any(i in available or not i.startswith(CM) for i in a) for a,n in r.parts)}
   if not ready:break
   for k in ready:
    # Alternatives can unlock at result's original tier but become craftable later, never earlier.
    b.require(current_gates[active[k].result]['tier']<=len(waves),'later gate or bypass '+k)
   crafted|=ready;available|={active[k].result for k in ready};waves.append(len(ready))
   b.require(len(waves)<=12,'unexpectedly long progression')
  b.require(crafted==active.keys(),f'blocked recipes: {set(active)-crafted}')
  outcomes[str(create)]=waves
 # Compute real costs for both Create routes. Old recipes stay stable; alternate costs explicit.
 costs={}
 for choose_create in (False,True):
  model=b.routes(legacy, ('create_coil','create_membrane') if choose_create else ())
  for k in NEW:
   r=ext[k];model[r.result]=(r.count,[(a[0],n) for a,n in r.parts])
  rows={}
  for k in NEW:
   whole=b.expand(model,CM+k,True)[0]
   b.require(bool(whole),'free component '+k);rows[k]={'whole':whole,'marginal':{i:str(n) for i,n in b.expand(model,CM+k,False)[0].items()}}
  for k,out in ALTS.items():
   r=ext[k];alternate=model|{CM+out:(r.count,[(a[0],n) for a,n in r.parts])}
   whole=b.expand(alternate,CM+out,True)[0];prior=b.expand(model,CM+out,True)[0]
   b.require(bool(whole),'free alternate '+k)
   marginal=b.expand(alternate,CM+out,False)[0];legacy_cost=b.expand(model,CM+out,False)[0]
   # Keep all old rare resources required. No zero-cost duplicate, no cheap self bypass.
   for rare in (MC+'diamond',MC+'nether_star',MC+'netherite_scrap'):
    b.require(marginal.get(rare,0)>=legacy_cost.get(rare,0),'rare input bypass '+k)
   rows[k]={'whole':whole,'old_whole':prior,'marginal':{i:str(n) for i,n in marginal.items()},'old_marginal':{i:str(n) for i,n in legacy_cost.items()}}
  costs[str(choose_create)]=rows
 assets=root/'src/main/resources/assets/custommusic'
 for k in NEW:
  model=b.read(assets/'models/item'/(k+'.json'));b.require(model['textures']['layer0']==CM+'item/'+k,'model mismatch '+k)
  png=(assets/'textures/item'/(k+'.png')).read_bytes();b.require(png[:8]==b'\x89PNG\r\n\x1a\n' and png[16:24]==bytes([0,0,0,32,0,0,0,32]),'invalid icon '+k)
  for lang in (assets/'lang').glob('*.json'):b.require('item.custommusic.'+k in b.read(lang),'missing translation '+k)
 return {'materials':len(NEW),'legacy':len(old),'alternates':len(ALTS),'gates':len(current_gates),'waves':outcomes,'costs':costs,'consumers':{k:sorted(v) for k,v in found_consumers.items()}}
if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('--integrated',action='store_true');p.add_argument('--ledger',action='store_true');args=p.parse_args()
 report=audit(integrated=args.integrated)
 print(json.dumps(report if args.ledger else {k:v for k,v in report.items() if k not in ('costs','consumers')},indent=2))
