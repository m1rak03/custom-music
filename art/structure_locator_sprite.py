"""Original 32x32 inventory sprite: enamel field compass, telescopic pickup and orange north pointer.
Only writes this one project's item texture. No source artwork or external assets.
"""
from pathlib import Path
from PIL import Image, ImageDraw
img=Image.new("RGBA",(32,32));d=ImageDraw.Draw(img)
outline="#192629";shadow="#354342";body="#68736a";edge="#aeb49d";gold="#ca9260";shine="#f0c895";mint="#6fd9bb"
# Retracted aerial and elbow, wrist loop, chamfered hand-held case
d.rectangle((23,2,25,11),fill=outline);d.rectangle((24,3,24,10),fill=edge)
d.rectangle((22,3,26,4),fill=shadow);d.point((23,3),fill=gold)
d.line([(8,24),(5,26),(5,29),(8,30),(12,27)],fill=outline,width=2)
d.polygon([(7,7),(11,4),(22,4),(26,8),(26,22),(22,27),(10,27),(6,23),(6,10)],fill=outline)
d.polygon([(8,8),(11,6),(21,6),(24,9),(24,22),(21,25),(11,25),(8,22)],fill=body)
d.line([(8,15),(8,9),(11,6),(21,6)],fill=edge);d.line([(24,10),(24,22),(21,25),(15,25)],fill=shadow,width=2)
# Recessed navy glass with separate bezel facets and asymmetric needle
d.polygon([(10,10),(13,8),(20,8),(23,11),(23,17),(20,20),(12,20),(9,17),(9,12)],fill=outline)
d.polygon([(11,11),(13,10),(19,10),(21,12),(21,16),(19,18),(13,18),(11,16)],fill="#20403f")
d.line([(11,12),(13,10),(18,10)],fill="#4f8380")
for p in [(16,10),(20,14),(16,18),(12,14)]:d.point(p,fill=mint)
d.polygon([(19,10),(17,15),(15,14)],fill="#f7ad5c");d.polygon([(14,17),(15,14),(17,15)],fill="#86ad9b")
d.point((16,14),fill="#f5f2d5");d.rectangle((10,22,12,23),fill=outline);d.point((11,22),fill=mint)
d.rectangle((16,21,21,23),fill=shadow);d.line((17,21,20,21),fill=gold);d.point((17,21),fill=shine)
out=Path(__file__).resolve().parents[1]/"src/main/resources/assets/custommusic/textures/item/structure_locator.png"
img.save(out)
