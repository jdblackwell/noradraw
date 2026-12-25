"""Render original NoraDraw illustrations. Requires rsvg-convert on PATH."""
import json
import math
from pathlib import Path
import subprocess

DEST = Path(__file__).resolve().parents[1] / "app/src/main/assets/pages"
INK = "#392d48"
MINT, TEAL, PINK, GOLD = "#a6dfc7", "#60b7af", "#f39fb4", "#ffd16e"
LILAC, CREAM, BLUE, RUST = "#b5a0df", "#fff1d7", "#a4d5ef", "#e59368"


def shape(tag, attrs, fill):
    return f'<{tag} {attrs} fill="{fill}"/>'


def path(d, color):
    return shape("path", f'd="{d}"', color)


def oval(x, y, rx, ry, color):
    return shape("ellipse", f'cx="{x}" cy="{y}" rx="{rx}" ry="{ry}"', color)


def group(parts, transform):
    return f'<g transform="{transform}">{parts}</g>'


def place(art, x, y, scale=1):
    return group(art, f"translate({x} {y}) scale({scale})")


def star(x, y, r, color=GOLD):
    points = []
    for i in range(10):
        angle = math.pi * i / 5 - math.pi / 2
        radius = r if i % 2 == 0 else r * .49
        points.append(f"{x+math.cos(angle)*radius:.1f},{y+math.sin(angle)*radius:.1f}")
    return shape("polygon", 'points="' + " ".join(points) + '"', color)


def eye(x, y):
    return oval(x, y, 3, 4, INK)


def dragon():
    wing = path("M70 85 Q78 45 110 33 Q107 50 122 55 Q107 58 108 70 Q91 66 82 90Z", LILAC)
    tail = path("M73 100 Q116 123 129 85 Q139 136 71 126Z", MINT)
    body = oval(59, 98, 34, 38, MINT) + oval(55, 108, 21, 25, CREAM)
    horns = path("M30 42 Q22 29 29 15 L43 36Z M60 35 L77 13 Q81 33 70 44Z", GOLD)
    head = path("M22 49 Q20 30 48 31 Q84 27 81 57 Q84 81 58 84 Q36 85 25 73 Q4 74 6 60 Q7 49 22 49Z", MINT)
    return tail + wing + body + horns + head + eye(54, 49) + oval(17, 57, 2, 2, INK) + path("M22 67 Q32 72 39 65", "none") + oval(35, 130, 15, 7, MINT) + oval(75, 129, 15, 7, MINT)


def animal(kind):
    cat = kind in ("cat", "fox")
    fur = {"cat": LILAC, "panda": RUST, "otter": "#b18a73", "fox": RUST, "bear": "#d5a677"}[kind]
    ears = (path("M17 47 L15 13 L39 30Z M55 29 L81 12 L78 48Z", fur) if cat else
            oval(22, 34, 13, 15, fur) + oval(72, 34, 13, 15, fur))
    tail = path("M66 94 Q101 99 91 62 Q126 99 94 115 Q79 120 65 110Z", fur)
    if kind == "panda":
        tail += path("M91 72 L100 73 L105 82 L94 82Z M94 91 L108 91 L106 100 L92 100Z", CREAM)
    face = oval(47, 54, 39, 31, fur)
    if kind in ("fox", "panda"):
        face += path("M11 54 Q24 43 45 64 Q66 41 83 53 Q80 82 48 85 Q18 82 11 54Z", CREAM)
    return (tail + oval(50, 94, 32, 33, fur) + oval(46, 100, 19, 22, CREAM) + ears + face +
            eye(32, 51) + eye(62, 51) + oval(46, 65, 10, 8, CREAM) +
            path("M42 61 Q46 59 51 61 L47 66Z", INK) + oval(28, 121, 13, 6, fur) + oval(68, 121, 13, 6, fur))


def hero(coat, hair):
    boots = path("M24 107 L41 108 L39 146 L19 146Z M47 108 L64 106 L75 145 L54 146Z", LILAC)
    arms = path("M23 70 Q13 73 7 95 L-3 85 Q-11 80 -10 91 Q1 116 12 110 L30 87Z M62 71 L78 79 L88 66 Q94 61 97 68 Q89 96 78 97 L60 90Z", CREAM)
    jacket = path("M27 66 L57 64 Q66 64 69 75 L64 88 L70 112 Q43 119 18 111 L26 87 L17 80Z", coat)
    face = oval(43, 43, 25, 26, CREAM)
    fringe = path("M17 49 Q7 14 39 11 Q73 6 71 47 L61 39 L57 25 Q43 43 22 39Z", hair)
    mic = path("M87 67 L81 51 L86 48 L94 64Z", TEAL) + star(82, 47, 10)
    return (path("M58 23 Q92 -1 86 39 Q81 60 97 59 Q74 77 69 52Z", hair) + boots + arms + jacket +
            star(44, 83, 10) + face + fringe + eye(33, 47) + eye(52, 47) + path("M37 57 Q43 62 49 56", "none") + mic)


def bamboo():
    return path("M39 210 L52 37 L59 36 L47 211Z", TEAL) + path("M52 81 Q26 79 20 56 Q44 55 52 81Z M54 67 Q59 42 84 43 Q77 63 54 67Z M46 143 Q19 140 16 115 Q38 117 46 143Z", MINT)


def house():
    return (path("M8 42 H76 V95 H8Z", RUST) + path("M0 43 L42 5 L85 43 Q79 55 71 45 Q63 57 54 46 Q44 58 36 46 Q25 58 17 46 Q7 55 0 43Z", CREAM) +
            path("M36 95 V75 Q44 60 52 75 V95Z", PINK) + oval(23, 65, 7, 7, GOLD) + oval(64, 64, 7, 7, GOLD))


def lantern(x, y):
    return place(path("M0 0 V13", "none") + oval(0, 29, 15, 19, PINK) +
                 path("M-9 10 H9 V15 H-9Z M-9 44 H9 V49 H-9Z", GOLD), x, y)


def spark(x, y, r):
    return "".join(group(path(f"M0 -8 Q-5 -{r//2} 0 -{r} Q6 -{r//2} 0 -8Z", GOLD if i % 2 else PINK),
                         f"translate({x} {y}) rotate({i*45})") for i in range(8))


def hills():
    return path("M-4 183 Q51 141 116 177 T244 164 V244 H-4Z", MINT)


def stars():
    return star(33, 42, 11) + star(200, 63, 13, PINK) + star(175, 27, 7, LILAC)


def build():
    egg = path("M53 153 L72 164 L85 149 L99 168 L115 154 L129 169 L146 151 L164 163 L181 149 Q183 212 119 216 Q59 214 53 153Z", PINK)
    chest = path("M25 130 Q29 104 51 103 H102 Q119 104 124 126 V160 H25Z", RUST) + path("M25 129 H124 V139 H25Z", GOLD) + path("M68 125 H84 V144 H68Z", GOLD)
    yield "dragons", "Hatchling hello", stars()+place(dragon(),62,54,.95)+egg
    yield "dragons", "The treasure keeper", hills()+stars()+place(dragon(),73,33,1.02)+place(chest,4,38,.96)+star(183,194,13)
    yield "dragons", "Lantern flight", hills()+place(house(),0,143,.92)+place(house(),143,135,1.02)+place(dragon(),54,43,.87)+place(dragon(),146,68,.48)+path("M-3 9 Q108 46 243 6","none")+lantern(32,18)+lantern(116,25)+lantern(201,17)
    yield "heroes", "Star mic solo", stars()+place(hero(PINK,LILAC),55,27,1.23)
    shadow = path("M159 127 Q157 102 179 106 Q189 96 190 85 Q212 108 203 126 L214 134 L196 133 Q182 146 172 133 L159 139Z", LILAC)+eye(178,117)+eye(192,116)
    yield "heroes", "The runaway shadow", hills()+shadow+place(hero(TEAL,LILAC),24,36,1.02)+place(animal("fox"),125,130,.63)+star(129,95,13)
    skyline = "".join(path(f"M{x} 180 V{y} h30 V180Z", BLUE)+oval(x+12,y+13,4,6,GOLD) for x,y in ((0,83),(32,105),(64,88),(157,91),(189,69),(219,98)))
    yield "heroes", "Rooftop encore", skyline+path("M0 173 Q120 159 240 173 V240 H0Z",LILAC)+spark(121,42,27)+place(hero(TEAL,RUST),13,75,.76)+place(hero(PINK,LILAC),83,61,.89)+place(hero(GOLD,TEAL),157,84,.72)
    yield "animals", "Bamboo cuddle", place(animal("panda"),49,42,1.27)+place(bamboo(),25,43,.77)+oval(78,150,11,7,RUST)
    kelp = path("M9 238 Q31 202 12 177 Q43 189 35 221 Q51 191 59 187 Q59 221 40 240Z",TEAL)
    yield "animals", "Otter cove", kelp+place(kelp,164,-1)+place(animal("otter"),27,29,1.02)+place(animal("otter"),127,107,.67)+oval(187,58,9,9,BLUE)+oval(202,42,5,5,BLUE)
    tent = path("M9 180 L98 60 L197 180Z",PINK)+path("M38 180 L98 74 L150 180Z",CREAM)
    yield "animals", "Woodland sleepover", hills()+stars()+tent+place(animal("bear"),45,107,.57)+place(animal("fox"),119,112,.69)+star(116,201,9)
    pumpkin = oval(116,168,67,42,RUST)+oval(116,168,42,42,RUST)+oval(116,168,18,41,GOLD)
    yield "holidays", "Pumpkin kitten", stars()+place(animal("cat"),64,37,1.03)+pumpkin+oval(88,132,12,6,LILAC)+oval(140,132,12,6,LILAC)
    yield "holidays", "Gingerbread lane", hills()+stars()+place(house(),115,59,1.17)+place(house(),12,108,1.16)+place(house(),134,148,.81)
    float_body = path("M12 171 Q113 191 224 168 L210 200 H26Z",PINK)+oval(59,201,12,12,TEAL)+oval(181,201,12,12,TEAL)
    yield "holidays", "Midnight parade", spark(45,40,30)+spark(167,42,34)+star(110,50,11)+place(animal("bear"),20,89,.66)+place(dragon(),86,68,.76)+float_body+star(106,187,9)

if __name__ == "__main__":
    catalog = []
    for i, (theme, title, drawing) in enumerate(build()):
        key = f"{theme}-{i%3+1}"
        catalog.append(dict(id=key, title=title, theme=theme, level=i%3))
        for variant in ("cover", "line"):
            art = drawing
            if variant == "line":
                import re
                art = re.sub(r'fill="(#[0-9a-fA-F]+)"', lambda m: 'fill="#201d25"' if m[1] == INK else 'fill="white"', art)
            bg = "white" if variant == "line" else ["#fff0e9","#f3ebfa","#e7f5ef","#fff3d7"][i//3]
            svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240"><rect width="240" height="240" fill="{bg}"/><g stroke="{INK}" stroke-linejoin="round" stroke-linecap="round" stroke-width="2.2">{art}</g></svg>'
            size = "768" if variant == "line" else "384"
            subprocess.run(["rsvg-convert","-w",size,"-h",size,"-o",str(DEST/f"{key}-{variant}.png")],input=svg.encode(),check=True)
    (DEST/"catalog.json").write_text(json.dumps(catalog, indent=2)+"\n")
