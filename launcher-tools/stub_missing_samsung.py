#!/usr/bin/env python3
"""Generate conservative no-op smali classes for absent Samsung framework APIs."""
import pathlib
import re
import sys

root = pathlib.Path(sys.argv[1])
defined = set()
references = set()
for path in root.rglob('*.smali'):
    text = path.read_text(encoding='utf-8', errors='ignore')
    match = re.search(r'^\.class\s+(?:.*?\s+)?(L[^;]+;)', text, re.M)
    if match:
        defined.add(match.group(1))
    references.update(re.findall(r'L(?:com/samsung|com/sec)/[^;\s]+;', text))

method_ref = re.compile(r'invoke-(\w+)(?:/range)? \{[^}]*\}, (L[^;]+;)->([^\s(]+)\(([^)]*)\)(\S+)')
field_ref = re.compile(r'([si])(?:get|put)[\w-]*\s+[^\n]*?(L[^;]+;)->(\w+):(\S+)')
count = 0
for descriptor in sorted(references - defined):
    methods = set()
    constructors = set()
    fields = set()
    is_interface = False
    for path in root.rglob('*.smali'):
        text = path.read_text(encoding='utf-8', errors='ignore')
        if re.search(r'^\.implements\s+' + re.escape(descriptor) + r'\s*$', text, re.M):
            is_interface = True
        if descriptor not in text:
            continue
        for opcode, target, name, args, result in method_ref.findall(text):
            if target == descriptor and name == '<init>':
                constructors.add(args)
            elif target == descriptor and name != '<clinit>':
                methods.add((name, args, result, opcode.startswith('static')))
        for opcode, target, name, kind in field_ref.findall(text):
            if target == descriptor:
                fields.add((name, kind, opcode == 's'))

    body = [f'.class public {"interface abstract " if is_interface else ""}{descriptor}',
            '.super Ljava/lang/Object;', '']
    for name, kind, static in sorted(fields):
        body.append(f'.field public {"static " if static else ""}{name}:{kind}')
    if not is_interface:
        body += ['', '.method public constructor <init>()V', '    .locals 0',
                 '    invoke-direct {p0}, Ljava/lang/Object;-><init>()V',
                 '    return-void', '.end method', '']
        for args in sorted(constructors):
            if not args:
                continue
            body += [f'.method public constructor <init>({args})V', '    .locals 0',
                     '    invoke-direct {p0}, Ljava/lang/Object;-><init>()V',
                     '    return-void', '.end method', '']
    for name, args, result, static in sorted(methods):
        modifier = 'public abstract ' if is_interface else ('public static ' if static else 'public ')
        body += [f'.method {modifier}{name}({args}){result}']
        if is_interface:
            body += ['.end method', '']
            continue
        body += ['    .locals 2']
        if result == 'V':
            body.append('    return-void')
        elif result in ('J', 'D'):
            body += ['    const-wide/16 v0, 0x0', '    return-wide v0']
        elif result == 'Ljava/lang/String;':
            body += ['    const-string v0, ""', '    return-object v0']
        elif result.startswith(('L', '[')):
            body += ['    const/4 v0, 0x0', '    return-object v0']
        else:
            body += ['    const/4 v0, 0x0', '    return v0']
        body += ['.end method', '']
    rel = pathlib.Path(descriptor[1:-1] + '.smali')
    destination = root / rel
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text('\n'.join(body), encoding='utf-8')
    count += 1
print(f'Generated {count} fallback Samsung API class(es).')
