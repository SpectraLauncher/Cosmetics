"""Shared checks for the particle resources shipped by every loader family."""

def verify_particles(jar, root):
    for name in ('Particles.class', 'Particles$Emitter.class', 'Particles$Frame.class'):
        jar.getinfo('app/spectra/cosmetics/core/' + name)
    assert 'cosmetics/wisp/particle.json' not in jar.namelist(), 'Wisp must not add an implicit particle effect'
    for cosmetic in ('stardust_aura', 'stardust_trail'):
        for name in ('particle.json', 'particle.png'):
            path = 'cosmetics/' + cosmetic + '/' + name
            assert jar.read(path) == (root / 'fabric-common/src/main/resources' / path).read_bytes(), path
