#!/usr/bin/env python3
"""Offline P2 shipped-recipe check. Run from any directory with Python 3.10+.

Only models the mod's bundled data and the 15 documented Java 1.21.1 vanilla
crafts below: leaves are acquired items/tags, not mining/time/fuel estimates.
Not a replacement for loading registry, recipes and tags in a NeoForge server.
"""
import argparse
import json
import hashlib
from collections import Counter, defaultdict
from dataclasses import dataclass
from fractions import Fraction
from graphlib import CycleError, TopologicalSorter
from pathlib import Path

DATA = Path(__file__).resolve().parents[1] / 'src/main/resources/data/custommusic'
CM, MC, ENG = 'custommusic:', 'minecraft:', 'custommusic:engineering'
COND = 'neoforge:conditions'
SHAPED, SHAPELESS = MC+'crafting_shaped', MC+'crafting_shapeless'
ALTS = {'create_coil': 'coil', 'create_membrane': 'membrane'}
CONTRACT = json.loads((Path(__file__).resolve().parent / 'integrated_recipe_contract.json').read_text())
COMPONENT_ALTS = CONTRACT['componentAliases']
OUTPUT_ALIASES = ALTS | COMPONENT_ALTS
LEGACY_OUTPUTS = set(CONTRACT['oldSha256'])
EXPECTED_GATES = len(CONTRACT['recipeGates'])

# Stable recipe IDs / stations / categories from P1 68077b60ea8ebdddf7b1290947bac0db5f770467.
# Changing these is a planned migration, not a cost adjustment. Task #41 adds the pocket_remote without changing P2 prices.
CATALOGUE = {
    'computers': 'advanced_power_supply control_chipset graphics_processor memory_module multimedia_computer server_storage web_keyboard',
    'radio': 'antenna pocket_remote radio receiver wireless_receiver wireless_transmitter',
    'audio': 'audio_amplifier audio_controller coil concert_speaker create_coil create_membrane dj_controller headphones home_speaker line_array_speaker membrane outdoor_speaker player small_speaker subwoofer wall_speaker writer',
    'cables': 'audio_cable media_cable optical_fiber',
    'tools': 'chassis circuit',
    'video': 'cinema_controller cinema_light cinema_projector display_matrix large_monitor large_tv medium_tv old_tv old_tv_channels projection_screen reinforced_frame small_tv touch_sensor web_display_panel',
    SHAPED: 'disc engineering_table', SHAPELESS: 'guide_book',
}
EXPECTED = {key: group for group, keys in CATALOGUE.items() for key in keys.split()} | {key: doc['category'] for key,doc in CONTRACT['newRecipes'].items()}
# All and only known external inputs to either the P1 or P2 bundled recipes.
# Planks is a vanilla item TAG, not an item. Never treat a new namespace/typo as free.
EXTERNAL = {MC+x for x in (
    'amethyst_shard blaze_rod book comparator copper_block copper_ingot crafting_table diamond '
    'dried_kelp echo_shard ender_pearl glass glass_pane glowstone glowstone_dust gold_ingot iron_block '
    'iron_ingot iron_nugget jukebox lapis_lazuli leather lever lightning_rod nether_star netherite_ingot '
    'netherite_scrap note_block paper phantom_membrane quartz red_dye redstone redstone_block stone_button '
    'string torch white_wool').split()} | {'#minecraft:planks'} | set(CONTRACT['newVanillaInputs'])
# Count per craft, ingredients and multiplicities, taken from 1.21.1 server vanilla recipes.
VANILLA = {
    'copper_block': (1, {'copper_ingot': 9}), 'iron_block': (1, {'iron_ingot': 9}),
    'redstone_block': (1, {'redstone': 9}), 'netherite_ingot': (1, {'netherite_scrap': 4, 'gold_ingot': 4}),
    'glowstone': (1, {'glowstone_dust': 4}), 'lightning_rod': (1, {'copper_ingot': 3}),
    'note_block': (1, {'#planks': 8, 'redstone': 1}), 'jukebox': (1, {'#planks': 8, 'diamond': 1}),
    'crafting_table': (1, {'#planks': 4}), 'glass_pane': (16, {'glass': 6}), 'iron_nugget': (9, {'iron_ingot': 1}),
    'comparator': (1, {'redstone_torch': 3, 'quartz': 1, 'stone': 3}),
    'redstone_torch': (1, {'redstone': 1, 'stick': 1}), 'lever': (1, {'stick': 1, 'cobblestone': 1}),
    'stone_button': (1, {'stone': 1}),
    'clock': (1, {'gold_ingot': 4, 'redstone': 1}), 'compass': (1, {'iron_ingot': 4, 'redstone': 1}),
}


def require(condition, why):
    if not condition:
        raise ValueError(why)


def read(path):
    def unique(pairs):
        require(len(dict(pairs)) == len(pairs), f'{path}: duplicate JSON key')
        return dict(pairs)
    return json.loads(path.read_text(encoding='utf-8'), object_pairs_hook=unique)


def integer(n, high=64):
    return type(n) is int and 1 <= n <= high


def options(value):
    items = value if isinstance(value, list) else [value]
    require(items, 'empty ingredient')
    out = []
    for i in items:
        require(isinstance(i, dict) and set(i) in ({'item'}, {'tag'}), f'invalid ingredient: {i}')
        key, ident = next(iter(i.items()))
        require(isinstance(ident, str), 'invalid item/tag ID')
        out.append(('#' if key == 'tag' else '') + ident)
    require(len(set(out)) == len(out), 'duplicate ingredient option')
    return tuple(out)


@dataclass(frozen=True)
class Recipe:
    result: str
    count: int
    group: str
    parts: tuple  # tuple of (any-of tuple of names, count)
    shape: tuple = ()


def parse(name, doc):
    require(name in EXPECTED, f'unexpected recipe {name}')
    group = EXPECTED[name]
    kind = doc.get('type')
    require(kind == (group if group in (SHAPED, SHAPELESS) else ENG), f'{name}: station')
    fields = {'type', 'result'}
    if name in ALTS:
        fields.add(COND)
        require(doc.get(COND) == [{'type': 'neoforge:mod_loaded', 'modid': 'create'}], f'{name}: Create condition')
    result = doc['result']
    require(set(result) == {'id', 'count'} and result['id'] == CM+OUTPUT_ALIASES.get(name, name), f'{name}: output ID')
    limit = 1 if name in {'disc', 'headphones', 'guide_book', 'pocket_remote'} | set(CONTRACT['nonstackable']) else 64
    require(integer(result['count'], limit), f'{name}: output stack')
    shape = ()
    if kind == ENG:
        fields |= {'category', 'materials'}
        require(doc['category'] == group, f'{name}: category')
        mats = doc['materials']
        require(isinstance(mats, list) and 1 <= len(mats) <= 6, f'{name}: material slots')
        require(all(set(m) == {'ingredient', 'count'} and integer(m['count']) for m in mats), f'{name}: material count/schema')
        parts = [(options(m['ingredient']), m['count']) for m in mats]
    elif kind == SHAPED:
        fields |= {'pattern', 'key'}
        rows, keys = doc['pattern'], doc['key']
        require(isinstance(rows, list) and 1 <= len(rows) <= 3 and all(isinstance(r, str) for r in rows)
                and 1 <= len(rows[0]) <= 3 and all(len(r)==len(rows[0]) for r in rows), f'{name}: malformed grid')
        counts = Counter(c for r in rows for c in r if c != ' ')
        require(counts and set(keys)==counts.keys(), f'{name}: symbols and grid differ')
        parts = [(options(keys[c]), n) for c, n in counts.items()]
        shape = tuple(tuple(options(keys[c]) if c != ' ' else () for c in r) for r in rows)
    else:
        fields.add('ingredients')
        values = doc['ingredients']
        require(isinstance(values, list) and 1 <= len(values) <= 9, f'{name}: ingredients')
        parts = list(Counter(options(v) for v in values).items())
    require(set(doc) == fields, f'{name}: unexpected or missing fields: {set(doc)^fields}')
    return Recipe(result['id'], result['count'], group, tuple(parts), shape)


def load_recipes(directory):
    recipes = {}
    for f in sorted(directory.rglob('*.json')):
        key = f.relative_to(directory).with_suffix('').as_posix()
        try:
            raw = read(f)
            if key in CONTRACT['oldSha256']:
                require(hashlib.sha256(f.read_bytes()).hexdigest()==CONTRACT['oldSha256'][key], f'{key}: legacy bytes changed')
            elif key in CONTRACT['newRecipes']:
                require(raw==CONTRACT['newRecipes'][key], f'{key}: reviewed recipe price/schema changed')
            recipes[key] = parse(key, raw)
        except (KeyError, IndexError, TypeError, ValueError) as error:
            raise ValueError(f'{f}: {error}') from error
    return recipes


def order(graph):
    try:
        return list(TopologicalSorter(graph).static_order())
    except CycleError as e:
        raise ValueError(f'dependency cycle: {e.args[1]}') from e


def progression(recipes, stages, create, modern_only=False):
    gates = {g['resultId']: g for g in stages['recipeGates']}
    milestones = {m['id']: m for m in stages['milestones']}
    eng = {k: r for k,r in recipes.items() if r.group not in (SHAPED, SHAPELESS) and (create or k not in ALTS)}
    if modern_only:
        eng = {k:r for k,r in eng.items() if r.result != CM+'multimedia_computer'}
    require(len(stages['recipeGates']) == len(gates) == EXPECTED_GATES and gates == {g['resultId']:g for g in CONTRACT['recipeGates']}, 'gate set')
    require(set(gates)-({CM+'multimedia_computer'} if modern_only else set())=={r.result for r in eng.values()}, 'gate/output coverage')
    require(len(stages['milestones']) == len(milestones) == 30 and stages['schema']==1 and milestones == {m['id']:m for m in CONTRACT['milestones']}, 'milestone set')
    pre = {k: set(m['prerequisites']) for k,m in milestones.items()}
    require(all(p <= milestones.keys() for p in pre.values()), 'unknown milestone prerequisite')
    milestone_order = order(pre)
    # Ignoring item provenance or supplying all mod items initially would hide a softlock.
    items = {r.result for r in recipes.values() if r.group in (SHAPED, SHAPELESS)}
    require(all(all(all(x in EXTERNAL for x in a) for a,n in r.parts)
                for r in recipes.values() if r.result in items), 'bootstrap requires mod items')
    events = {('TABLE_USED', CM+'engineering_table')}
    learned, made, waves = set(), set(), []
    while True:
        events.update(('ITEM_DISCOVERED', i) for i in items)
        if modern_only and {CM+'computer_tower',CM+'computer_monitor'} <= items:
            events.add(('STATION_ASSEMBLED', CM+'computer_tower'))
        for k in milestone_order:
            criteria = milestones[k]['allOf']
            if pre[k] <= learned and all(any((t['kind'], t['subjectId']) in events for t in g['anyOf']) for g in criteria):
                learned.add(k)
        ready = {k for k,r in eng.items() if k not in made and set(gates[r.result]['requires']) <= learned
                 and all(any(i in EXTERNAL or i in items for i in a) for a,n in r.parts)}
        if not ready:
            break
        require(all((gates[eng[k].result]['tier']<=len(waves) if k in COMPONENT_ALTS else gates[eng[k].result]['tier']==len(waves)) for k in ready), f'wave/tier mismatch: {sorted(ready)}')
        made |= ready
        waves.append(len(ready))
        items.update(eng[k].result for k in ready)
    require(made == eng.keys() and len(learned)==30 and len(waves)==5,
            f'Create={create}: blocked recipes {sorted(eng.keys()-made)}, milestones {sorted(milestones.keys()-learned)}, waves {waves}')
    return waves


def routes(recipes, selected):
    """One policy for subcomponents. At each ingredient list use its FIRST option, not 'cheapest'."""
    def mc(k):
        return '#'+MC+k[1:] if k.startswith('#') else MC+k
    ix = {MC+k: (n, [(mc(i), c) for i,c in m.items()]) for k,(n,m) in VANILLA.items()}
    for k in [k for k in recipes if k not in OUTPUT_ALIASES] + list(selected):
        r = recipes[k]
        ix[r.result] = (r.count, [(a[0], n) for a,n in r.parts])
    return ix


def expand(model, target, whole):
    """Aggregate the entire DAG's demand before rounding each recipe to whole crafts."""
    graph = {k: {i for i,c in ins} for k,(out,ins) in model.items()}
    demand = Counter({target: 1})
    leaves, surplus, batches = {}, {}, {}
    for k in reversed(order(graph)):
        if not demand[k]:
            continue
        if k not in model:
            leaves[k] = demand[k]
            continue
        out, ins = model[k]
        n = (demand[k]+out-1)//out if whole else Fraction(demand[k], out)
        if whole and n*out > demand[k]:
            surplus[k] = n*out-demand[k]
        if k.startswith(CM):
            batches[k] = n
        for i,c in ins:
            demand[i] += c*n
    return leaves, surplus, batches


def ledger(recipes):
    """Yield (subcomponent choice, forced root recipe, fractional leaves, first-unit bill)."""
    for policy, chosen in [('base', ()), ('create_coil', ('create_coil',)),
                           ('create_membrane', ('create_membrane',)), ('create_both', tuple(ALTS))]:
        for k,r in recipes.items():
            if k in ALTS and policy == 'base':
                continue
            model = routes(recipes, chosen)
            model[r.result] = (r.count, [(a[0], n) for a,n in r.parts])
            cost = expand(model, r.result, False)[0]
            whole, spare, batches = expand(model, r.result, True)
            require(all(whole.get(i, 0) >= n for i,n in cost.items()), f'{policy}/{k}: marginal exceeds first bill')
            yield policy, k, {'result': r.result, 'root_yield': r.count, 'from_empty_to_one': {
                'leaves': whole, 'surplus': spare, 'batches': batches}, 'marginal_per_unit_exact': {i: str(n) for i,n in cost.items()}}


def validate(recipes, stages):
    require(set(recipes)==set(EXPECTED), f'changed catalogue: {sorted(set(recipes)^set(EXPECTED))}')
    outputs = {r.result for r in recipes.values()}
    graph = defaultdict(set)
    signatures = {}
    for k,r in recipes.items():
        if r.group not in (SHAPED, SHAPELESS):
            bag = Counter()
            for opts, n in r.parts:
                bag[tuple(sorted(opts))] += n
            signature = tuple(sorted(bag.items()))
            require(signature not in signatures, f'{k}: same materials as {signatures.get(signature)}')
            signatures[signature] = k
        for opts,n in r.parts:
            for i in opts:
                require(i in outputs or i in EXTERNAL, f'{k}: unknown material {i}')
                if i in outputs:
                    graph[r.result].add(i)
    order(graph)  # all alternatives, including routes not selected in a particular bill
    waves = [progression(recipes, stages, create) for create in (False, True)]
    # Every old and new exact recipe reachable with/without optional Create;
    # neither old computer recipe nor its component alternative is available in station-only branches.
    require(all(sum(row)==len(recipes)-3-(0 if i else len(ALTS)) for i,row in enumerate(waves)), f'changed engineering coverage: {waves}')
    for create in (False,True):
        active=progression(recipes, stages, create, modern_only=True)
        require(sum(active)==sum(waves[int(create)])-2, 'exactly the two historical standalone PC recipes are unavailable')
    # Preserve the explicit wood tag (oak is just one of many valid planks) and both beginner alternatives.
    require((('#minecraft:planks',),4) in recipes['engineering_table'].parts, 'table needs four tagged planks')
    require(set(recipes['guide_book'].parts)=={((MC+'book',),1), ((MC+'red_dye',MC+'redstone'),1)}, 'guide alternatives')
    require(((MC+'string',MC+'dried_kelp'),1) in recipes['audio_cable'].parts, 'cable alternatives')
    require(recipes['disc'].shape == tuple(((MC+i,),) for i in ['iron_ingot','redstone','iron_ingot']), 'disc no longer has unique vertical pattern')
    # Changing a beginner's budget or introducing rare prerequisites must be intentional.
    model = routes(recipes, ())
    for k, expected in {
        'player': {'#minecraft:planks':8, MC+'redstone':1, MC+'iron_ingot':2, MC+'copper_ingot':2},
        'radio': {'#minecraft:planks':2, MC+'copper_ingot':15, MC+'iron_ingot':5, MC+'lapis_lazuli':1,
                  MC+'leather':1, MC+'paper':4, MC+'redstone':4, MC+'string':3},
    }.items():
        require(expand(model, CM+k, True)[0]==expected, f'changed first-unit budget: {k}')
    panel = expand(model, CM+'web_display_panel', True)[0]
    require(panel.get(MC+'diamond') == 1 and MC+'nether_star' not in panel and MC+'netherite_scrap' not in panel,
            'web panel rare-material budget')
    for name in COMPONENT_ALTS:
        recipe = recipes[name]
        for chosen in ((), tuple(ALTS)):
            primary = routes(recipes, chosen)
            substitute = primary | {recipe.result: (recipe.count, [(a[0], n) for a,n in recipe.parts])}
            before = expand(primary, recipe.result, False)[0]
            after = expand(substitute, recipe.result, False)[0]
            for rare in (MC+'diamond', MC+'nether_star', MC+'netherite_scrap'):
                require(after.get(rare,0) >= before.get(rare,0), f'{name}: rare input bypass')
    return waves


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--data', type=Path, default=DATA, help='directory containing recipe/ and progression/')
    cli.add_argument('--ledger', action='store_true', help='emit first-unit and marginal bills as JSON instead of a summary')
    args = cli.parse_args()
    recipes = load_recipes(args.data/'recipe')
    waves = validate(recipes, read(args.data/'progression/stages.json'))
    costs = defaultdict(dict)
    for policy,k,row in ledger(recipes):
        costs[policy][k] = row
    if args.ledger:
        print(json.dumps(costs, sort_keys=True, indent=2))
    else:
        print(f'PASS: {len(recipes)} saved recipe IDs (98 player-facing with Create, 96 without); historical Create absent/present waves {waves}; 30 milestones; '
              f'{sum(map(len,costs.values()))} exact first-unit and marginal bills.')


if __name__ == '__main__':
    main()
