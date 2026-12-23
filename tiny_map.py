"""Look up 1.20.1 yarn(named) <-> intermediary names from the loom-cached tiny v2 mapping.

Usage:
  python tiny_map.py class net/minecraft/client/MinecraftClient
  python tiny_map.py method net/minecraft/client/MinecraftClient doItemUse
  python tiny_map.py field net/minecraft/client/network/ClientPlayerEntity input
  python tiny_map.py i2n net/minecraft/class_310
"""
import os
import re
import sys

TINY = os.path.expanduser(
    '~/.gradle/caches/fabric-loom/1.20.1/net.fabricmc.yarn.1_20_1.1.20.1+build.10-v2/mappings.tiny')


class Map:
    def __init__(self, path=TINY):
        self.n2i = {}      # named class -> intermediary class
        self.i2n = {}
        self.methods = {}  # named class -> [(namedName, intermName, officialDesc, intermDesc)]
        self.fields = {}   # named class -> [(namedName, intermName, officialDesc, intermDesc)]
        self._load(path)

    @staticmethod
    def remap_desc(desc, table):
        return re.sub(r'L([^;]+);', lambda m: 'L' + table.get(m.group(1), m.group(1)) + ';', desc)

    def _load(self, path):
        cur_named = None
        cur_interm = None
        with open(path, encoding='utf-8') as fh:
            for line in fh:
                parts = line.rstrip('\n').split('\t')
                if parts and parts[0] == '':
                    parts = parts[1:]
                if not parts or parts[0] not in ('c', 'm', 'f'):
                    continue
                if parts[0] == 'c':
                    if len(parts) < 4:
                        continue    # doc comment line, keep current class
                    cur_interm = parts[2]
                    cur_named = parts[3]
                    if cur_interm and cur_named:
                        self.n2i[cur_named] = cur_interm
                        self.i2n[cur_interm] = cur_named
                    if cur_named:
                        self.methods[cur_named] = []
                        self.fields[cur_named] = []
                elif parts[0] == 'm' and cur_named and len(parts) >= 5:
                    # m desc officialName intermName namedName
                    desc, interm, named = parts[1], parts[3], parts[4]
                    if interm:
                        self.methods[cur_named].append((named, interm, desc, self.remap_desc(desc, self.n2i)))
                elif parts[0] == 'f' and cur_named and len(parts) >= 5:
                    desc, interm, named = parts[1], parts[3], parts[4]
                    if interm:
                        self.fields[cur_named].append((named, interm, desc, self.remap_desc(desc, self.n2i)))


def main():
    m = Map()
    cmd = sys.argv[1]
    if cmd == 'class':
        cls = sys.argv[2]
        print(cls, '->', m.n2i.get(cls))
        for named, interm, od, iinterm in m.methods.get(cls, []):
            if (len(sys.argv) > 3 and sys.argv[3].lower() in named.lower()) or len(sys.argv) == 3:
                print('  m %-40s %-14s %s  |  %s' % (named, interm, iinterm, od))
        for named, interm, od, iinterm in m.fields.get(cls, []):
            if (len(sys.argv) > 3 and sys.argv[3].lower() in named.lower()) or len(sys.argv) == 3:
                print('  f %-40s %-14s %s  |  %s' % (named, interm, iinterm, od))
    elif cmd == 'method':
        cls, name = sys.argv[2], sys.argv[3]
        for named, interm, od, iinterm in m.methods.get(cls, []):
            if named == name:
                print('%s.%s -> %s.%s  desc %s  (official %s)' % (cls, named, m.n2i.get(cls), interm, iinterm, od))
    elif cmd == 'field':
        cls, name = sys.argv[2], sys.argv[3]
        for named, interm, od, iinterm in m.fields.get(cls, []):
            if named == name:
                print('%s.%s -> %s.%s  desc %s' % (cls, named, m.n2i.get(cls), interm, iinterm))
    elif cmd == 'i2n':
        cls = sys.argv[2]
        n = m.i2n.get(cls)
        print(cls, '->', n)
        if n and len(sys.argv) > 3:
            sub = sys.argv[3]
            for named, interm, od, iinterm in m.methods.get(n, []):
                if sub in interm:
                    print('  %s %s' % (interm, named))
    else:
        print('unknown command', cmd)


if __name__ == '__main__':
    main()
