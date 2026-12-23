"""Check actual purple star pixels in particle-only smoke-test captures.

Counters alone cannot distinguish submitted vertices from a visible texture.
The test presets use an ordinary player without other cosmetic geometry.
"""
import argparse
import json
from PIL import Image

def check(path):
    image = Image.open(path).convert('RGB')
    width, height = image.size
    # Keep game geometry, excluding tutorial notifications and chat.
    region = image.crop((int(width*.15), int(height*.15), int(width*.85), int(height*.95)))
    count = sum(r > 90 and b > 110 and r > g*1.5 and b > g*1.6
                for r, g, b in region.get_flattened_data())
    minimum = max(3, int(15 * width * height / (854*480)))
    if count < minimum: raise AssertionError(f'No visible particle texture: {count} < {minimum}; {path}')
    return count

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('screenshots', nargs='+')
    for path in parser.parse_args().screenshots:
        print(json.dumps({'path':path,'purple_star_pixels':check(path)}))
