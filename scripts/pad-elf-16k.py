#!/usr/bin/env python3
"""Pad ELF64 LE shared objects so every PT_LOAD is 16K-aligned.

Keeps all p_vaddr unchanged (so dynamic entries, relocations, symbol
values and code are untouched); inserts zero padding before LOAD
segments so p_offset == p_vaddr (mod 0x4000), sets p_align=0x4000,
and fixes p_offset of all program headers, sh_offset of all section
headers, and e_shoff by the cumulative inserted amount.
"""
import struct, sys, hashlib

PAGE = 0x4000
PT_LOAD = 1

def process(path_in, path_out):
    data = bytearray(open(path_in, 'rb').read())
    assert data[:4] == b'\x7fELF' and data[4] == 2 and data[5] == 1, "not ELF64 LE"
    e_phoff = struct.unpack_from('<Q', data, 0x20)[0]
    e_shoff = struct.unpack_from('<Q', data, 0x28)[0]
    e_phentsize = struct.unpack_from('<H', data, 0x36)[0]
    e_phnum = struct.unpack_from('<H', data, 0x38)[0]
    e_shentsize = struct.unpack_from('<H', data, 0x3A)[0]
    e_shnum = struct.unpack_from('<H', data, 0x3C)[0]
    assert e_phentsize == 56 and e_shentsize == 64

    phdrs = []
    for i in range(e_phnum):
        off = e_phoff + i * 56
        p_type, p_flags, p_offset, p_vaddr, p_paddr, p_filesz, p_memsz, p_align = \
            struct.unpack_from('<IIQQQQQQ', data, off)
        phdrs.append(dict(i=i, type=p_type, flags=p_flags, offset=p_offset,
                          vaddr=p_vaddr, filesz=p_filesz, memsz=p_memsz, align=p_align))

    loads = sorted([p for p in phdrs if p['type'] == PT_LOAD], key=lambda p: p['offset'])
    # compute insertions: (original_offset, pad_len)
    insertions = []
    cum = 0
    for ld in loads:
        cur = ld['offset'] + cum
        pad = (ld['vaddr'] - cur) % PAGE
        if pad:
            insertions.append((ld['offset'], pad))
            cum += pad
    print(f"{path_in}: insertions={[(hex(o), hex(p)) for o,p in insertions]} total=+{cum}")

    def shift(orig_offset):
        return sum(p for o, p in insertions if orig_offset >= o)

    # sanity: no segment/section straddles an insertion point
    for p in phdrs:
        for o, _ in insertions:
            assert not (p['offset'] < o < p['offset'] + p['filesz']), f"phdr {p['i']} straddles {hex(o)}"

    # build new file with padding inserted
    out = bytearray()
    pos = 0
    for o, pad in insertions:
        out += data[pos:o]
        out += b'\x00' * pad
        pos = o
    out += data[pos:]
    assert len(out) == len(data) + cum

    # fix program headers
    for p in phdrs:
        off = e_phoff + p['i'] * 56
        new_offset = p['offset'] + (shift(p['offset']) if p['offset'] or p['type'] == PT_LOAD else 0)
        # GNU_STACK etc with offset 0: leave 0 unless it is the first LOAD (offset 0, shift 0 anyway)
        struct.pack_into('<Q', out, off + 8, new_offset)
        if p['type'] == PT_LOAD:
            struct.pack_into('<Q', out, off + 48, PAGE)

    # fix section headers
    for i in range(e_shnum):
        off = e_shoff + shift(e_shoff) + i * 64  # headers themselves moved in `out`
        sh_type = struct.unpack_from('<I', out, off + 4)[0]
        sh_offset = struct.unpack_from('<Q', out, off + 24)[0]
        if i == 0:
            continue
        new = sh_offset + shift(sh_offset)
        struct.pack_into('<Q', out, off + 24, new)

    # fix e_shoff
    struct.pack_into('<Q', out, 0x28, e_shoff + shift(e_shoff))

    open(path_out, 'wb').write(out)
    print(f"  {len(data)} -> {len(out)} bytes, sha256={hashlib.sha256(out).hexdigest()}")
    return insertions

if __name__ == '__main__':
    process(sys.argv[1], sys.argv[2])
