"""Offline regression and mutation tests for the shipped (not generated) P2 recipes."""
import unittest
from dataclasses import replace
from fractions import Fraction

import check_recipe_balance as b


class RecipeBalanceTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.recipes = b.load_recipes(b.DATA / 'recipe')
        cls.stages = b.read(b.DATA / 'progression/stages.json')

    def test_shipped_pack(self):
        b.validate(self.recipes, self.stages)

    def test_retired_pc_recipes_are_not_required_for_survival_progression(self):
        for create in (False,True):
            historical=b.progression(self.recipes,self.stages,create)
            effective=b.progression(self.recipes,self.stages,create,modern_only=True)
            self.assertEqual(sum(historical)-sum(effective),2)
            self.assertEqual(len(effective),5)
            self.assertEqual(sum(effective),95 if create else 93)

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

    def test_schedule_controller_recipe_and_research(self):
        self.assertIn('schedule_controller', self.recipes, 'separate, craftable schedule device')
        controller = self.recipes['schedule_controller']
        self.assertEqual(controller.group, 'tools')
        self.assertEqual(controller.parts, (((b.MC+'clock',),1), ((b.CM+'chassis',),1), ((b.CM+'circuit',),2), ((b.CM+'receiver',),1)))
        gate = next(g for g in self.stages['recipeGates'] if g['resultId']==b.CM+'schedule_controller')
        self.assertEqual((gate['tier'], set(gate['requires'])), (2, {b.CM+x for x in ('radio_parts','electronics','chassis')}))

    def test_pocket_remote_cost_single_item_and_gate(self):
        raw = b.read(b.DATA / 'recipe/pocket_remote.json')
        remote = b.parse('pocket_remote', raw)
        self.assertEqual(remote.count, 1)
        self.assertEqual(remote.parts, (((b.CM+'receiver',),1), ((b.CM+'circuit',),1), ((b.MC+'iron_nugget',),2), ((b.MC+'stone_button',),3)))
        with self.assertRaisesRegex(ValueError, 'stack'):
            b.parse('pocket_remote', {**raw, 'result': {**raw['result'], 'count': 2}})
        gate=next(g for g in self.stages['recipeGates'] if g['resultId']==b.CM+'pocket_remote')
        self.assertEqual(gate['tier'],2)
        self.assertIn(b.CM+'radio_parts',gate['requires'])

    def test_or_branch_does_not_mask_cycle_or_unknown(self):
        coil = self.recipes['coil']
        for ing in ['custommusic:coil', 'custommusic:not_in_p2', '#minecraft:not_a_tag']:
            bad = replace(coil, parts=(((b.MC+'string', ing), 1),))
            with self.subTest(ing=ing), self.assertRaises(ValueError):
                b.validate({**self.recipes, 'coil': bad}, self.stages)

    def test_lost_alternative_rejected(self):
        with self.assertRaises(ValueError):
            b.validate({k: v for k, v in self.recipes.items() if k != 'create_membrane'}, self.stages)

    def test_gate_cannot_unlock_its_own_evidence(self):
        stages = {**self.stages, 'recipeGates': [
            {**g, 'requires': ['custommusic:analog_radio']} if g['resultId']=='custommusic:radio' else g
            for g in self.stages['recipeGates']]}
        with self.assertRaises(ValueError):
            b.validate(self.recipes, stages)

    def test_fraction_and_shared_surplus(self):
        # Two copper coils needed by two branches together: round only after aggregation.
        a, c, d = (b.CM+x for x in ('a', 'c', 'd'))
        model = {a: (1, [(c, 1), (d, 1)]), c: (1, [('coil', 1)]), d: (1, [('coil', 1)]),
                 'coil': (2, [('copper', 3)])}
        self.assertEqual(b.expand(model, a, True)[0], {'copper': 3})
        self.assertEqual(b.expand(model, 'coil', False)[0], {'copper': Fraction(3, 2)})


if __name__ == '__main__':
    unittest.main()
