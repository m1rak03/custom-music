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
        for name, gain in {'MusicSound':'roomGain(false)',
            'DesktopAudio':'roomGain(false)', 'VideoAudio':'roomGain(false)',
            'SharedVideoClient':'roomGain(false)'}.items():
            self.assertIn('LocalPlaybackGain.'+gain,source(name), name)
        for name in ('MusicSound', 'DesktopAudio', 'VideoAudio'):
            self.assertIn('LocalZoneAudio.gain(speaker)',source(name), name)
        self.assertIn('silent?0:gain',source('SharedVideoClient'))
    def test_no_transport_or_playback_calls_in_controls(self):
        model=source('LocalMixState')+source('LocalMixScreen')+source('LocalPlaybackGain')
        for forbidden in ('getSoundManager()', 'requestDownload(', 'AudioStream', 'Network.send(',
                          'runLocalVideoScript(', '.play(', 'openStream(', 'setSoundSourceVolume('):
            self.assertNotIn(forbidden,model)
        # The retired DJ path must not enumerate playing tracks or apply a hidden deck multiplier.
        for name in ('LocalMixState','LocalMixScreen','LocalPlaybackGain','ClientMusic','MusicSound','SpeakerScreen'):
            text=source(name)
            for token in ('localMixerDecks(', 'djKey(', 'djDeck(', 'cycleDeck(', 'localDj', 'LocalMixState.Key'):
                self.assertNotIn(token,text,name)
        self.assertIn('roomGain(false)',source('MusicSound'))
        self.assertIn('new LocalMixScreen()',source('LocalPlaybackGain'))
    def test_every_locale_supplies_all_labels(self):
        base=ROOT/'src/main/resources/assets/custommusic/lang'
        keys=set('quiet radius here remove empty unsaved'.split())
        for file in base.glob('*.json'):
            d=json.loads(file.read_text())
            self.assertEqual(keys,{k.split('.')[-1] for k in d if k.startswith('localmix.custommusic.')},file)
            self.assertTrue(all(d['localmix.custommusic.'+k].strip() for k in keys))
        self.assertEqual(21,len(list(base.glob('*.json'))))
if __name__ == '__main__':
    unittest.main()
