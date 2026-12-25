import json,pathlib,unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
J=ROOT/'src/main/java/ru/custommusic'
class DualContracts(unittest.TestCase):
 def test_named_mutual_local_invitation(self):
  item=(J/'GamePadItem.java').read_text();entity=(J/'GameConsoleEntity.java').read_text()
  for token in ('!player.isShiftKeyDown()', '!guest.isShiftKeyDown()', 'owner.getItemInHand(hand)!=stack','!c.owns(owner)','second.getMainHandItem()','owner.distanceToSqr(second.position())>16'):
   self.assertIn(token,item)
  for token in ('guestPlayer.equals(p.getUUID())','pad.equals(guestPad)','guestMenu!=null&&guestMenu!=menu','p.containerMenu!=menu','t.remove("GuestPlayer")','t.remove("GuestPad")','if(game!=null)game.partner(false)'):
   self.assertIn(token,entity)
 def test_server_role_and_input(self):
  menu=(J/'GameConsoleMenu.java').read_text();entity=(J/'GameConsoleEntity.java').read_text()
  self.assertIn('if(guest)return switch(action){case 0->c.join(this,server);case 31->{c.leaveGuest(this);yield true;}default->false;};',menu)
  self.assertIn('held==initial',menu)
  self.assertIn('guestInput.accept(pad,nonce,seq,tick,mask)',entity)
  self.assertIn('game.tickTwo(input.mask(now),guestInput.mask(now))',entity)
 def test_all_locales_complete(self):
  locales=list((ROOT/'src/main/resources/assets/custommusic/lang').glob('*.json'));self.assertEqual(len(locales),21)
  for p in locales:
   self.assertEqual({'console.dual.'+key for key in ('invite_hint','invited','join','leave','revoke','owner_controls','guest_controls')},{key for key in json.loads(p.read_text()) if key.startswith('console.dual.')})
if __name__=='__main__':unittest.main()
