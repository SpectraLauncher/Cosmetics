"""Draws the sample cosmetics (geometry, animations, textures). Run: python tools/samples.py

Only a stand-in for Blockbench: the files it writes are ordinary Bedrock exports.
"""
import json
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / 'fabric-common/src/main/resources/cosmetics'


class Sheet:
    """Hands out box-UV space and paints it."""

    def __init__(self, size):
        self.size = size
        self.img = Image.new('RGBA', (size, size))
        self.glow = Image.new('RGBA', (size, size))
        self.x = self.y = self.row = 0
        self.rnd = random.Random(7)

    def box(self, w, h, d, colour, glow=False, shade=14, gradient=None):
        uw, uh = 2 * (w + d), h + d
        if self.x + uw > self.size:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        assert self.y + uh <= self.size, 'texture is full'
        u, v = self.x, self.y
        self.x += uw
        self.row = max(self.row, uh)
        for py in range(uh):
            for px in range(uw):
                base = colour
                if gradient and py >= d:
                    t = (py - d) / max(1, h - 1)
                    base = tuple(round(a + (b - a) * t) for a, b in zip(colour, gradient))
                n = self.rnd.randint(-shade, shade)
                lift = 16 if py < d else 0
                c = tuple(max(0, min(255, k + n + lift)) for k in base) + (255,)
                self.img.putpixel((u + px, v + py), c)
                if glow:
                    self.glow.putpixel((u + px, v + py), c)
        return [u, v]

    def dot(self, uv, w, h, d, points, colour):
        """Pixels on the front face (north) of a box."""
        for x, y in points:
            self.img.putpixel((uv[0] + d + x, uv[1] + d + y), colour + (255,))


def write(name, sheet, bones, animations=None, glow=False):
    folder = OUT / name
    folder.mkdir(parents=True, exist_ok=True)
    (folder / 'geometry.json').write_text(json.dumps({
        'format_version': '1.12.0',
        'minecraft:geometry': [{
            'description': {'identifier': f'geometry.{name}', 'texture_width': sheet.size, 'texture_height': sheet.size},
            'bones': bones,
        }],
    }, indent=1), encoding='utf-8')
    if animations:
        (folder / 'triggers.json').write_text(json.dumps(animations.pop('triggers'), indent=1), encoding='utf-8')
        (folder / 'animations.json').write_text(json.dumps({'format_version': '1.8.0', **animations}, indent=1), encoding='utf-8')
    sheet.img.save(folder / 'texture.png')
    if glow:
        sheet.glow.save(folder / 'emissive.png')


def cube(sheet, origin, size, colour, **kw):
    extra = {k: kw.pop(k) for k in ('rotation', 'pivot', 'inflate') if k in kw}
    return {'origin': origin, 'size': size, 'uv': sheet.box(*size, colour, **kw), **extra}


def bone(name, pivot, cubes=(), parent=None, **kw):
    return {'name': name, **({'parent': parent} if parent else {}), 'pivot': pivot, **kw, **({'cubes': list(cubes)} if cubes else {})}


def crown():
    s = Sheet(64)
    gold, gem = (222, 170, 60), (90, 220, 240)
    band = [
        cube(s, [-5, 31, -5], [10, 2, 1], gold), cube(s, [-5, 31, 4], [10, 2, 1], gold),
        cube(s, [-5, 31, -4], [1, 2, 8], gold), cube(s, [4, 31, -4], [1, 2, 8], gold),
    ]
    for x in (-5, -1, 4):
        band.append(cube(s, [x, 33, -5], [1 if x else 2, 2, 1], gold))
        band.append(cube(s, [x, 33, 4], [1, 2, 1], gold))
    shards = [bone(f'shard{i}', [0, 37, 0], [cube(s, [-0.5 + dx, 36, -0.5 + dz], [1, 2, 1], gem, glow=True)], 'ring')
              for i, (dx, dz) in enumerate([(6, 0), (-6, 0), (0, 6), (0, -6)])]
    bones = [
        bone('head', [0, 24, 0]),
        bone('band', [0, 31, 0], band, 'head'),
        bone('gem', [0, 39, 0], [cube(s, [-1.5, 37.5, -1.5], [3, 3, 3], gem, glow=True, rotation=[45, 0, 45], pivot=[0, 39, 0])], 'head'),
        bone('ring', [0, 37, 0], (), 'head'),
        *shards,
    ]
    write('crystal_crown', s, bones, {
        'animations': {
            'idle': {'loop': True, 'animation_length': 4, 'bones': {
                'gem': {'rotation': [0, 'query.anim_time * 90', 0], 'position': [0, 'math.sin(query.anim_time * 180) * 0.8', 0]},
                'ring': {'rotation': [0, 'query.anim_time * -45', 0]},
            }},
            'flare': {'animation_length': 0.8, 'bones': {
                'gem': {'rotation': [0, 'query.anim_time * 720', 0], 'scale': {'0.0': [1, 1, 1], '0.2': [1.8, 1.8, 1.8], '0.8': [1, 1, 1]},
                        'position': {'0.0': [0, 0, 0], '0.2': [0, 3, 0], '0.8': [0, 0, 0]}},
                'ring': {'rotation': [0, 'query.anim_time * 400', 0], 'scale': {'0.0': [1, 1, 1], '0.25': [1.6, 1, 1.6], '0.8': [1, 1, 1]}},
            }},
        },
        'triggers': [
            {'on': 'idle', 'animation': 'idle'},
            {'on': 'swing', 'animation': 'flare', 'priority': 5},
        ],
    }, glow=True)


def wings():
    s = Sheet(128)
    dark, light, spot = (92, 66, 120), (190, 150, 210), (240, 200, 120)
    bones = [bone('body', [0, 24, 0])]
    for side, k in (('left', 1), ('right', -1)):
        def o(x, w):
            return x if k > 0 else -x - w
        bones.append(bone(f'{side}_upper', [k, 21, 2], [
            cube(s, [o(1, 12), 17, 2.5], [12, 9, 1], dark, gradient=light),
            cube(s, [o(3, 8), 26, 2.5], [8, 2, 1], dark),
            cube(s, [o(8, 3), 20, 2.8], [3, 3, 1], spot, glow=True),
        ], 'body', rotation=[0, 0, 0]))
        bones.append(bone(f'{side}_lower', [k, 18, 2], [
            cube(s, [o(1, 8), 9, 2.4], [8, 8, 1], light, gradient=dark),
            cube(s, [o(4, 2), 11, 2.7], [2, 2, 1], spot, glow=True),
        ], 'body'))
    beat = 'math.sin(query.anim_time * (220 + query.modified_move_speed * 500)) * 14 + 44'
    fast = 'math.sin(query.anim_time * 1400) * 26 + 44'

    def flap(expr):
        # Both tips go backwards: the left wing turns one way, the right one the other.
        return {
            'left_upper': {'rotation': [0, f'-({expr})', 0]},
            'right_upper': {'rotation': [0, expr, 0]},
            'left_lower': {'rotation': [0, f'-({expr}) * 0.7', 0]},
            'right_lower': {'rotation': [0, f'({expr}) * 0.7', 0]},
        }
    write('moth_wings', s, bones, {
        'animations': {
            'idle': {'loop': True, 'animation_length': 3600, 'bones': flap(beat.replace('query.modified_move_speed * 500', '0'))},
            'hop': {'animation_length': 0.9, 'bones': flap(fast)},
            'fold': {'animation_length': 0.7, 'bones': {
                b: {'rotation': {'0.0': [0, 0, 0], '0.3': [0, y, 0], '0.7': [0, 0, 0]}}
                for b, y in (('left_upper', -78), ('right_upper', 78), ('left_lower', -70), ('right_lower', 70))
            }},
        },
        'triggers': [
            {'on': 'idle', 'animation': 'idle'},
            {'on': 'jump', 'animation': 'hop', 'priority': 5},
            {'on': 'sneak', 'animation': 'fold', 'priority': 4},
        ],
    }, glow=True)


def tail():
    s = Sheet(64)
    fur, pale = (206, 112, 44), (240, 228, 210)
    bones = [
        bone('body', [0, 24, 0]),
        bone('tail1', [0, 13, 2], [cube(s, [-1.5, 11.5, 2], [3, 3, 4], fur)], 'body', rotation=[-28, 0, 0]),
        bone('tail2', [0, 13, 6], [cube(s, [-2, 11, 6], [4, 4, 5], fur)], 'tail1', rotation=[12, 0, 0]),
        bone('tail3', [0, 13, 11], [cube(s, [-1.5, 11.5, 11], [3, 3, 4], pale)], 'tail2', rotation=[14, 0, 0]),
    ]
    wag = 'math.sin(query.life_time * 120 - {lag}) * (9 + query.modified_move_speed * 14)'
    write('fox_tail', s, bones, {
        'animations': {
            'idle': {'loop': True, 'animation_length': 3600, 'bones': {
                f'tail{i}': {'rotation': ['query.modified_move_speed * -14', wag.format(lag=i * 40), 0]} for i in (1, 2, 3)
            }},
            'startle': {'animation_length': 0.6, 'bones': {
                'tail1': {'rotation': {'0.0': [0, 0, 0], '0.1': [-45, 0, 0], '0.6': [0, 0, 0]}},
                'tail2': {'scale': {'0.0': [1, 1, 1], '0.1': [1.5, 1.5, 1.2], '0.6': [1, 1, 1]}},
            }},
        },
        'triggers': [
            {'on': 'idle', 'animation': 'idle'},
            {'on': 'hurt', 'animation': 'startle', 'priority': 9},
            {'on': 'land', 'animation': 'startle', 'priority': 3},
        ],
    })


def wisp():
    s = Sheet(64)
    body, eye, flame = (150, 235, 200), (24, 40, 44), (110, 200, 255)
    head = cube(s, [-3, 0, -3], [6, 6, 6], body, gradient=flame, glow=True)
    s.dot(head['uv'], 6, 6, 6, [(1, 2), (1, 3), (4, 2), (4, 3)], eye)
    for x, y in [(1, 2), (1, 3), (4, 2), (4, 3)]:
        s.glow.putpixel((head['uv'][0] + 6 + x, head['uv'][1] + 6 + y), (0, 0, 0, 255))
    # It hangs on "root": beside the player, not on a limb. Drawn at the origin, moved by its pivot bone.
    def up(c, dx, dy, dz):
        c['origin'] = [c['origin'][0] + dx, c['origin'][1] + dy, c['origin'][2] + dz]
        return c
    at = (14, 30, 0)
    bones = [
        bone('wisp', [14, 33, 0], [up(head, *at)]),
        bone('wisp_tail', [14, 30, 0], [up(cube(s, [-2, -3, -2], [4, 3, 4], flame, glow=True), *at),
                                        up(cube(s, [-1, -5, -1], [2, 2, 2], flame, glow=True), *at)], 'wisp'),
    ]
    write('wisp', s, bones, {
        'animations': {
            'idle': {'loop': True, 'animation_length': 3600, 'bones': {
                'wisp': {'position': ['math.sin(query.life_time * 60) * 1.5', 'math.sin(query.life_time * 110) * 2.5', 'math.cos(query.life_time * 75) * 2'],
                         'rotation': ['query.modified_move_speed * 25', 'math.sin(query.life_time * 50) * 20', 0]},
                'wisp_tail': {'rotation': ['math.sin(query.life_time * 200) * 14', 0, 'math.cos(query.life_time * 160) * 12']},
            }},
            'spin': {'animation_length': 0.9, 'bones': {
                'wisp': {'rotation': {'0.0': [0, 0, 0], '0.9': {'post': [0, 360, 0], 'lerp_mode': 'catmullrom'}},
                         'position': {'0.0': [0, 0, 0], '0.45': [0, 4, 0], '0.9': [0, 0, 0]}},
            }},
        },
        'triggers': [
            {'on': 'idle', 'animation': 'idle'},
            {'on': 'tick', 'animation': 'spin', 'priority': 2, 'chance': 0.006},
        ],
    }, glow=True)


def template():
    """An empty cosmetic with a player to model around; the ref_ bones are ignored by the game."""
    folder = Path(__file__).resolve().parent.parent / 'template'
    folder.mkdir(exist_ok=True)
    sheet = Sheet(64)
    img = sheet.img
    shades = {'head': (198, 160, 130), 'body': (90, 150, 160), 'arm': (170, 135, 110), 'leg': (70, 80, 130)}
    corner = {}
    for i, (k, c) in enumerate(shades.items()):
        corner[k] = (56 + i * 2, 62)
        for dx in range(2):
            for dy in range(2):
                img.putpixel((56 + i * 2 + dx, 62 + dy), c + (255,))

    def ref(name, part, pivot, origin, size, shade):
        u, v = corner[shade]
        faces = {f: {'uv': [u, v], 'uv_size': [2, 2]} for f in ('north', 'east', 'south', 'west', 'up', 'down')}
        return [bone(part, pivot), bone(name, pivot, [{'origin': origin, 'size': size, 'uv': faces}], part)]
    bones = [
        *ref('ref_head', 'head', [0, 24, 0], [-4, 24, -4], [8, 8, 8], 'head'),
        *ref('ref_body', 'body', [0, 24, 0], [-4, 12, -2], [8, 12, 4], 'body'),
        *ref('ref_right_arm', 'right_arm', [-5, 22, 0], [-8, 12, -2], [4, 12, 4], 'arm'),
        *ref('ref_left_arm', 'left_arm', [5, 22, 0], [4, 12, -2], [4, 12, 4], 'arm'),
        *ref('ref_right_leg', 'right_leg', [-1.9, 12, 0], [-3.9, 0, -2], [4, 12, 4], 'leg'),
        *ref('ref_left_leg', 'left_leg', [1.9, 12, 0], [-0.1, 0, -2], [4, 12, 4], 'leg'),
        bone('hat', [0, 32, 0], [
            cube(sheet, [-5.5, 31, -5.5], [11, 1, 11], (150, 60, 60)),
            cube(sheet, [-4, 32, -4], [8, 4, 8], (170, 70, 70)),
        ], 'head'),
        bone('glove_right', [-6, 14, 0], [cube(sheet, [-8, 12, -2], [4, 5, 4], (60, 60, 70), inflate=0.35)], 'right_arm'),
        bone('glove_left', [6, 14, 0], [cube(sheet, [4, 12, -2], [4, 5, 4], (60, 60, 70), inflate=0.35)], 'left_arm'),
        bone('boot_right', [-1.9, 2, 0], [cube(sheet, [-3.9, 0, -2], [4, 4, 4], (110, 80, 50), inflate=0.35)], 'right_leg'),
        bone('boot_left', [1.9, 2, 0], [cube(sheet, [-0.1, 0, -2], [4, 4, 4], (110, 80, 50), inflate=0.35)], 'left_leg'),
        bone('backpack', [0, 22, 2.3], [cube(sheet, [-3, 14, 2.3], [6, 8, 3], (70, 130, 80))], 'body'),
    ]
    (folder / 'my_cosmetic.geo.json').write_text(json.dumps({
        'format_version': '1.12.0',
        'minecraft:geometry': [{
            'description': {'identifier': 'geometry.my_cosmetic', 'texture_width': 64, 'texture_height': 64,
                            'visible_bounds_width': 3, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1, 0]},
            'bones': bones}]}, indent=1), encoding='utf-8')
    (folder / 'my_cosmetic.animation.json').write_text(json.dumps({'format_version': '1.8.0', 'animations': {
        'idle': {'loop': True, 'animation_length': 2, 'bones': {'hat': {'position': {'0.0': [0, 0, 0], '1.0': {'post': [0, 1, 0], 'lerp_mode': 'catmullrom'}, '2.0': [0, 0, 0]}}}},
        'jump': {'animation_length': 0.5, 'bones': {'hat': {'position': {'0.0': [0, 0, 0], '0.2': [0, 5, 0], '0.5': [0, 0, 0]}}}},
    }}, indent=1), encoding='utf-8')
    img.save(folder / 'my_cosmetic.png')


if __name__ == '__main__':
    template()
    crown()
    wings()
    tail()
    wisp()
    print('wrote', ', '.join(sorted(p.name for p in OUT.iterdir())))
