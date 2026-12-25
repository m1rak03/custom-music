"""Silent integration contracts (no game/client data, playback or downloads)."""
import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
CLIENT = ROOT / 'src/main/java/ru/custommusic/client'
def source(name):
    return (CLIENT / (name + '.java')).read_text()

class LocalMixContracts(unittest.TestCase):
    def test_existing_voice_endpoints_opt_in_to_numeric_gain(self):
        for name, gain in {'MusicSound':'sourceGain(djKey(),personal)',
            'DesktopAudio':'roomGain(false)', 'VideoAudio':'roomGain(false)',
            'SharedVideoClient':'roomGain(false)', 'HeadphonesClient':'roomGain(true)',
            'WirelessHeadsetSound':'roomGain(true)'}.items():
            self.assertIn('LocalPlaybackGain.'+gain,source(name), name)
        for name in ('MusicSound', 'DesktopAudio', 'VideoAudio'):
            self.assertIn('LocalZoneAudio.gain(speaker)',source(name), name)
        self.assertIn('silent?0:gain',source('SharedVideoClient'))
    def test_no_transport_or_playback_calls_in_controls(self):
        model=source('LocalMixState')+source('LocalMixScreen')+source('LocalPlaybackGain')
        for forbidden in ('getSoundManager()', 'requestDownload(', 'AudioStream', 'Network.send(',
                          'runLocalVideoScript(', '.play(', 'openStream(', 'setSoundSourceVolume('):
            self.assertNotIn(forbidden,model)
        picker=source('ClientMusic').split('static Map<LocalMixState.Key,LocalMixState.Deck> localMixerDecks(){',1)[1].split('public static int outputCount()',1)[0]
        self.assertIn('PLAYBACK.forEach(',picker); self.assertIn('.isActive(voice)',picker)
        for forbidden in ('CACHE','new MusicSound','requestDownload','getBlockEntity','Files.'):
            self.assertNotIn(forbidden,picker)
        sound=source('MusicSound')
        self.assertIn('file!=null&&radioUrl.isEmpty()',sound)
        self.assertIn('trackId.equals(DiscData.id(',sound)
    def test_every_locale_supplies_all_labels(self):
        base=ROOT/'src/main/resources/assets/custommusic/lang'
        keys=set('quiet dj phones radius here remove empty cross disc unsaved choose'.split())
        for file in base.glob('*.json'):
            d=json.loads(file.read_text())
            self.assertEqual(keys,{k.split('.')[-1] for k in d if k.startswith('localmix.custommusic.')},file)
            self.assertTrue(all(d['localmix.custommusic.'+k].strip() for k in keys))
        self.assertEqual(21,len(list(base.glob('*.json'))))
if __name__ == '__main__':
    unittest.main()
