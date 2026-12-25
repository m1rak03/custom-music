"""Offline regression and mutation tests for the shipped (not generated) P2 recipes."""
import unittest
from dataclasses import replace
from fractions import Fraction

import check_recipe_balance as b


class RecipeBalanceTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.recipes = b.load_recipes(b.DATA / 'recipe')

    def test_shipped_pack(self):
        b.validate(self.recipes)

    def test_only_requested_retired_outputs_hidden_and_standalone_restored(self):
        for create in (False,True):
            active=b.active_engineering(self.recipes,create)
            self.assertEqual(len(active),89 if create else 87)
            self.assertEqual({k for k,r in self.recipes.items() if r.result==b.CM+'multimedia_computer'}, {'multimedia_computer','component_computer'})
            self.assertTrue(all(r.result not in b.RETIRED_OUTPUTS for r in active.values()))
            self.assertEqual(b.RETIRED_OUTPUTS,{b.CM+x for x in ('computer_tower','computer_monitor','portable_laptop','dj_controller','cinema_light','schedule_controller','wireless_transmitter','wireless_receiver')})
            self.assertNotIn(b.CM+'receiver',b.RETIRED_OUTPUTS)
            reachable=set().union(*b.material_batches(self.recipes,create))
            self.assertEqual(reachable,set(active))
            self.assertTrue({'multimedia_computer','component_computer'}<=reachable)
            self.assertNotIn(b.CM+'multimedia_computer',b.RETIRED_OUTPUTS)
            self.assertTrue({'receiver','headphones','portable_music_player','aurora_console','ember_console','console_gamepad'}<=reachable)
            self.assertTrue({i.removeprefix(b.CM) for i in b.RETIRED_OUTPUTS}.isdisjoint(reachable))

    def test_material_catalogue_has_no_runtime_research_manifest(self):
        self.assertFalse((b.DATA/'progression/stages.json').exists())
        self.assertTrue({'milestones','recipeGates','oldMilestoneIds'}.isdisjoint(b.CONTRACT))

    def test_all_route_bills_and_marginal_create_tradeoff(self):
        records = {(p,k): row for p,k,row in b.ledger(self.recipes)}
        self.assertEqual(len(records), 398)
        copper = b.MC+'copper_ingot'
        for path in [('base', 'coil'), ('create_both', 'create_coil')]:
            self.assertEqual(records[path]['marginal_per_unit_exact'][copper], '3/2')
        self.assertNotIn(b.MC+'string', records['create_both','create_coil']['marginal_per_unit_exact'])
        self.assertEqual(records['create_both','create_membrane']['marginal_per_unit_exact'],
                         {b.MC+'phantom_membrane': '1/4'})

    def test_count_schema_and_nonstackable(self):
        raw = b.read(b.DATA / 'recipe/headphones.json')
        for key, bad in [('count', 0), ('count', 65), ('count', True), ('extra', 1)]:
            doc = {**raw, 'materials': [{**raw['materials'][0], key: bad}]}
            with self.subTest(doc=doc), self.assertRaises(ValueError):
                b.parse('headphones', doc)
        with self.assertRaisesRegex(ValueError, 'stack'):
            b.parse('headphones', {**raw, 'result': {**raw['result'], 'count': 2}})

    def test_retired_schedule_controller_retains_reviewed_historical_recipe(self):
        self.assertIn('schedule_controller', self.recipes, 'historical schedule recipe retained')
        controller = self.recipes['schedule_controller']
        self.assertEqual(controller.group, 'tools')
        self.assertEqual(controller.parts, (((b.MC+'clock',),1), ((b.CM+'chassis',),1), ((b.CM+'circuit',),2), ((b.CM+'receiver',),1)))
        self.assertNotIn('schedule_controller',set().union(*b.material_batches(self.recipes,False)))

    def test_pocket_remote_cost_single_item_and_materials(self):
        raw = b.read(b.DATA / 'recipe/pocket_remote.json')
        remote = b.parse('pocket_remote', raw)
        self.assertEqual(remote.count, 1)
        self.assertEqual(remote.parts, (((b.CM+'receiver',),1), ((b.CM+'circuit',),1), ((b.MC+'iron_nugget',),2), ((b.MC+'stone_button',),3)))
        with self.assertRaisesRegex(ValueError, 'stack'):
            b.parse('pocket_remote', {**raw, 'result': {**raw['result'], 'count': 2}})
        self.assertIn('pocket_remote',set().union(*b.material_batches(self.recipes,False)))

    def test_or_branch_does_not_mask_cycle_or_unknown(self):
        coil = self.recipes['coil']
        for ing in ['custommusic:coil', 'custommusic:not_in_p2', '#minecraft:not_a_tag']:
            bad = replace(coil, parts=(((b.MC+'string', ing), 1),))
            with self.subTest(ing=ing), self.assertRaises(ValueError):
                b.validate({**self.recipes, 'coil': bad})

    def test_lost_alternative_rejected(self):
        with self.assertRaises(ValueError):
            b.validate({k: v for k, v in self.recipes.items() if k != 'create_membrane'})

    def test_retired_output_cannot_be_required_material_for_an_active_recipe(self):
        # These mutants are acyclic with valid material IDs. A raw DAG check or
        # granting retired outputs as starter stock would falsely accept them.
        for item in ('computer_tower','computer_monitor','portable_laptop','dj_controller','cinema_light','schedule_controller','wireless_transmitter','wireless_receiver'):
            bad=replace(self.recipes['headphones'],parts=(((b.CM+item,),1),))
            with self.subTest(item=item), self.assertRaisesRegex(ValueError,'unobtainable materials'):
                b.validate({**self.recipes,'headphones':bad})

    def test_fraction_and_shared_surplus(self):
        # Two copper coils needed by two branches together: round only after aggregation.
        a, c, d = (b.CM+x for x in ('a', 'c', 'd'))
        model = {a: (1, [(c, 1), (d, 1)]), c: (1, [('coil', 1)]), d: (1, [('coil', 1)]),
                 'coil': (2, [('copper', 3)])}
        self.assertEqual(b.expand(model, a, True)[0], {'copper': 3})
        self.assertEqual(b.expand(model, 'coil', False)[0], {'copper': Fraction(3, 2)})


if __name__ == '__main__':
    unittest.main()
