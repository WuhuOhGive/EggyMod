"""Verify that every game member the mod references really exists in 1.20.1.

The mod is compiled against hand-written stubs of the intermediary classes, so a wrong name or a
wrong descriptor fails only at runtime, in game. This reads the compiled classes, resolves every
`net/minecraft/...` reference through the yarn mappings, and reports anything that cannot be
matched.

Usage:  python check_links.py build/classes [mappings.tiny]
"""

import os
import struct
import sys

DEFAULT_MAPPINGS = r"D:/WorkSpace/MCmods/tmp/yarn/mappings/mappings.tiny"

# Constant pool tags
UTF8, INTEGER, FLOAT, LONG, DOUBLE, CLASS, STRING, FIELDREF, METHODREF = 1, 3, 4, 5, 6, 7, 8, 9, 10
IMETHODREF, NAME_TYPE, METHOD_HANDLE, METHOD_TYPE, DYNAMIC, INVOKE_DYNAMIC, MODULE, PACKAGE = \
    11, 12, 15, 16, 17, 18, 19, 20


def read_class(path):
    """Returns (this_class, refs) where refs is a list of (tag, owner, name, desc)."""
    data = open(path, "rb").read()
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file: " + path)
    pos = 8
    (count,) = struct.unpack_from(">H", data, pos)
    pos += 2

    pool = {}
    index = 1
    while index < count:
        tag = data[pos]
        pos += 1
        if tag == UTF8:
            (length,) = struct.unpack_from(">H", data, pos)
            pos += 2
            pool[index] = ("utf8", data[pos:pos + length].decode("utf-8", "replace"))
            pos += length
        elif tag in (INTEGER, FLOAT):
            pos += 4
        elif tag in (LONG, DOUBLE):
            pos += 8
            index += 1
        elif tag in (CLASS, STRING, METHOD_TYPE, MODULE, PACKAGE):
            pool[index] = ("class",) + struct.unpack_from(">H", data, pos)
            pos += 2
        elif tag in (FIELDREF, METHODREF, IMETHODREF):
            pool[index] = ("ref", tag) + struct.unpack_from(">HH", data, pos)
            pos += 4
        elif tag == NAME_TYPE:
            pool[index] = ("nt",) + struct.unpack_from(">HH", data, pos)
            pos += 4
        elif tag in (METHOD_HANDLE,):
            pos += 3
        elif tag in (DYNAMIC, INVOKE_DYNAMIC):
            pos += 4
        else:
            raise ValueError("unknown constant tag %d in %s" % (tag, path))
        index += 1

    this_index = struct.unpack_from(">H", data, pos + 2)[0]

    def utf(entry):
        return pool[entry][1]

    this_class = utf(pool[this_index][1])
    refs = []
    for entry in pool.values():
        if entry[0] != "ref":
            continue
        tag, class_index, nt_index = entry[1], entry[2], entry[3]
        owner = utf(pool[class_index][1])
        name, desc = utf(pool[nt_index][1]), utf(pool[nt_index][2])
        refs.append((tag, owner, name, desc))
    return this_class, refs


def load_mappings(path):
    """(class -> (name, desc)) sets for methods and fields, keyed by intermediary names."""
    methods = set()
    fields = set()
    current = None
    for line in open(path, encoding="utf-8"):
        if line.startswith("c\t"):
            current = line.split("\t")[1]
        elif line.startswith("\tm\t") and current:
            parts = line[1:].split("\t")
            methods.add((current, parts[2], parts[1]))
        elif line.startswith("\tf\t") and current:
            parts = line[1:].split("\t")
            fields.add((current, parts[2], parts[1]))
    return methods, fields


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "build/classes"
    mappings = sys.argv[2] if len(sys.argv) > 2 else DEFAULT_MAPPINGS
    if not os.path.isdir(root):
        raise SystemExit("no such directory: " + root)
    if not os.path.isfile(mappings):
        raise SystemExit("no such mappings file: " + mappings)

    methods, fields = load_mappings(mappings)
    by_member = {}
    for cls, name, desc in methods:
        by_member.setdefault((name, desc), set()).add(cls)
    for cls, name, desc in fields:
        by_member.setdefault((name, desc), set()).add(cls)

    problems = 0
    checked = 0
    inherited = 0
    for base, _dirs, files in os.walk(root):
        for name in sorted(files):
            if not name.endswith(".class"):
                continue
            path = os.path.join(base, name)
            rel = os.path.relpath(path, root).replace("\\", "/")
            if rel.startswith("com/shiroha/"):
                # Bundled MMD Skin bytecode: already intermediary-remapped, not our stubs' source.
                continue
            this_class, refs = read_class(path)
            for tag, owner, member, desc in refs:
                if not owner.startswith("net/minecraft"):
                    continue
                checked += 1
                key = (member, desc)
                owners = by_member.get(key, set())
                if not owners:
                    problems += 1
                    print("MISSING  %s -> %s.%s%s" % (name, owner, member, desc))
                    continue
                if owner in owners or any(owner.startswith(o + "$") for o in owners):
                    continue
                if member.startswith("method_") or member.startswith("field_"):
                    inherited += 1
                    print("inherited %s.%s%s  (declared in %s)"
                          % (owner, member, desc, ", ".join(sorted(owners))))

    print("\n%d references checked, %d unmatched, %d resolved through a superclass"
          % (checked, problems, inherited))
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
