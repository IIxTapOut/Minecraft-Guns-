#!/usr/bin/env python3
"""Writes a 9x6x13 GameTest structure (stone floor, air above) as gzipped NBT."""
import gzip, os, struct

def tag_string(s):
    b = s.encode('utf-8'); return struct.pack('>H', len(b)) + b

def named(tid, name, payload):
    return bytes([tid]) + tag_string(name) + payload

def compound(items):  # items: list of (tid, name, payload)
    return b''.join(named(t, n, p) for t, n, p in items) + b'\x00'

def int_list(vals):
    return bytes([3]) + struct.pack('>i', len(vals)) + b''.join(struct.pack('>i', v) for v in vals)

def compound_list(payloads):
    return bytes([10]) + struct.pack('>i', len(payloads)) + b''.join(payloads)

SX, SY, SZ = 9, 6, 13
palette = [compound([(8, 'Name', tag_string('minecraft:air'))]),
           compound([(8, 'Name', tag_string('minecraft:stone'))])]
blocks = []
for x in range(SX):
    for y in range(SY):
        for z in range(SZ):
            blocks.append(compound([(9, 'pos', int_list([x, y, z])), (3, 'state', struct.pack('>i', 1 if y == 0 else 0))]))
root = compound([
    (3, 'DataVersion', struct.pack('>i', 3955)),
    (9, 'size', int_list([SX, SY, SZ])),
    (9, 'palette', compound_list(palette)),
    (9, 'blocks', compound_list(blocks)),
    (9, 'entities', bytes([10]) + struct.pack('>i', 0)),
])
data = named(10, '', root[:-1] + b'\x00')
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'devtest', 'resources', 'data', 'modernarms', 'structure', 'range.nbt')
with gzip.open(out, 'wb') as f:
    f.write(data)
print(out)
