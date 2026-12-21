#!/usr/bin/env python3
"""Build an Altera launcher variant from a user-supplied Samsung launcher APK."""
import argparse
import hashlib
import json
import os
import pathlib
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET

IDS = {
    'experimental': 'dev.altera.launcher.experimental',
    'universal': 'dev.altera.launcher.universal',
}
ANDROID = '{http://schemas.android.com/apk/res/android}'
ET.register_namespace('android', 'http://schemas.android.com/apk/res/android')


def run(command):
    subprocess.run([str(x) for x in command], check=True)


def patch_application(smali_root, variant):
    app = smali_root / 'com/android/launcher3/LauncherApplication.smali'
    if not app.exists():
        raise RuntimeError('Expected com.android.launcher3.LauncherApplication was not found')
    text = app.read_text(encoding='utf-8')
    attach = '''.method protected attachBaseContext(Landroid/content/Context;)V
    .locals 0
    invoke-super {p0, p1}, Landroid/app/Application;->attachBaseContext(Landroid/content/Context;)V
    return-void
.end method'''
    on_create = '''.method public onCreate()V
    .locals 0
    invoke-super {p0}, Landroid/app/Application;->onCreate()V
    return-void
.end method'''
    if variant == 'universal':
        on_create = '''.method public onCreate()V
    .locals 0
    invoke-super {p0}, Landroid/app/Application;->onCreate()V
    invoke-static {p0}, Ldev/altera/launcher/compat/AlteraFeatureClient;->initialize(Landroid/content/Context;)V
    return-void
.end method'''
    for signature, replacement in (
        ('attachBaseContext(Landroid/content/Context;)V', attach),
        ('onCreate()V', on_create),
    ):
        pattern = re.compile(r'^\.method[^\n]* ' + re.escape(signature) + r'\n.*?^\.end method', re.M | re.S)
        text, count = pattern.subn(replacement, text, count=1)
        if count != 1:
            raise RuntimeError(f'Could not safely patch LauncherApplication.{signature}')
    app.write_text(text, encoding='utf-8')


def wrapper_body(method, is_csc):
    category = '0x1' if is_csc else '0x0'
    if method == 'getBoolean(Ljava/lang/String;)Z':
        return ['    .locals 2', '    const/4 v0, 0x0', f'    const/4 v1, {category}',
                '    invoke-static {p0, v0, v1}, Ldev/altera/launcher/compat/AlteraFeatureClient;->getBoolean(Ljava/lang/String;ZZ)Z',
                '    move-result v0', '    return v0']
    if method == 'getBoolean(Ljava/lang/String;Z)Z':
        return ['    .locals 1', f'    const/4 v0, {category}',
                '    invoke-static {p0, p1, v0}, Ldev/altera/launcher/compat/AlteraFeatureClient;->getBoolean(Ljava/lang/String;ZZ)Z',
                '    move-result v0', '    return v0']
    if method == 'getInt(Ljava/lang/String;)I':
        return ['    .locals 2', '    const/4 v0, 0x0', f'    const/4 v1, {category}',
                '    invoke-static {p0, v0, v1}, Ldev/altera/launcher/compat/AlteraFeatureClient;->getInt(Ljava/lang/String;IZ)I',
                '    move-result v0', '    return v0']
    if method == 'getInt(Ljava/lang/String;I)I':
        return ['    .locals 1', f'    const/4 v0, {category}',
                '    invoke-static {p0, p1, v0}, Ldev/altera/launcher/compat/AlteraFeatureClient;->getInt(Ljava/lang/String;IZ)I',
                '    move-result v0', '    return v0']
    if method == 'getString(Ljava/lang/String;)Ljava/lang/String;':
        return ['    .locals 2', '    const/4 v0, 0x0', f'    const/4 v1, {category}',
                '    invoke-static {p0, v0, v1}, Ldev/altera/launcher/compat/AlteraFeatureClient;->getString(Ljava/lang/String;Ljava/lang/String;Z)Ljava/lang/String;',
                '    move-result-object v0', '    return-object v0']
    if method == 'getString(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;':
        return ['    .locals 1', f'    const/4 v0, {category}',
                '    invoke-static {p0, p1, v0}, Ldev/altera/launcher/compat/AlteraFeatureClient;->getString(Ljava/lang/String;Ljava/lang/String;Z)Ljava/lang/String;',
                '    move-result-object v0', '    return-object v0']
    return None


def patch_feature_wrapper(path, is_csc):
    text = path.read_text(encoding='utf-8')
    pattern = re.compile(r'^(\.method [^\n]+\n)(.*?)(^\.end method)', re.M | re.S)
    count = 0

    def replace(match):
        nonlocal count
        header = match.group(1).rstrip()
        signature = header.split()[-1]
        body = wrapper_body(signature, is_csc)
        if body is None:
            return match.group(0)
        count += 1
        return header + '\n' + '\n'.join(body) + '\n.end method'

    text = pattern.sub(replace, text)
    expected = 6
    if count != expected:
        raise RuntimeError(f'{path.name}: expected to redirect {expected} feature methods, patched {count}')
    path.write_text(text, encoding='utf-8')


def feature_client_smali(destination):
    destination.parent.mkdir(parents=True, exist_ok=True)
    methods = {
        'getBoolean(Ljava/lang/String;ZZ)Z': ('boolean', 'Z', 'putBoolean', 'getBoolean', 'return v0', 'p1'),
        'getInt(Ljava/lang/String;IZ)I': ('int', 'I', 'putInt', 'getInt', 'return v0', 'p1'),
        'getString(Ljava/lang/String;Ljava/lang/String;Z)Ljava/lang/String;': ('string', 'Ljava/lang/String;', 'putString', 'getString', 'return-object v0', 'p1'),
    }
    smali = ['.class public final Ldev/altera/launcher/compat/AlteraFeatureClient;',
             '.super Ljava/lang/Object;', '',
             '.field private static sContext:Landroid/content/Context;', '',
             '.method public static initialize(Landroid/content/Context;)V',
             '    .locals 1',
             '    invoke-virtual {p0}, Landroid/content/Context;->getApplicationContext()Landroid/content/Context;',
             '    move-result-object v0',
             '    if-eqz v0, :use_context',
             '    move-object p0, v0',
             '    :use_context',
             '    sput-object p0, Ldev/altera/launcher/compat/AlteraFeatureClient;->sContext:Landroid/content/Context;',
             '    return-void', '.end method', '']
    for descriptor, (kind, result, put, get, ret, fallback) in methods.items():
        smali += [f'.method public static {descriptor}', '    .locals 6', '    :try_start',
                  '    sget-object v0, Ldev/altera/launcher/compat/AlteraFeatureClient;->sContext:Landroid/content/Context;',
                  '    if-eqz v0, :fallback_value',
                  '    invoke-virtual {v0}, Landroid/content/Context;->getContentResolver()Landroid/content/ContentResolver;',
                  '    move-result-object v1',
                  '    const-string v2, "content://dev.altera.manager.compat"',
                  '    invoke-static {v2}, Landroid/net/Uri;->parse(Ljava/lang/String;)Landroid/net/Uri;',
                  '    move-result-object v2',
                  '    new-instance v3, Landroid/os/Bundle;',
                  '    invoke-direct {v3}, Landroid/os/Bundle;-><init>()V',
                  '    const-string v4, "type"',
                  f'    const-string v5, "{kind}"',
                  '    invoke-virtual {v3, v4, v5}, Landroid/os/Bundle;->putString(Ljava/lang/String;Ljava/lang/String;)V',
                  '    const-string v4, "fallback"',
                  f'    invoke-virtual {{v3, v4, {fallback}}}, Landroid/os/Bundle;->{put}(Ljava/lang/String;{result})V',
                  '    new-instance v4, Ljava/lang/StringBuilder;',
                  '    invoke-direct {v4}, Ljava/lang/StringBuilder;-><init>()V',
                  '    if-eqz p2, :floating_category',
                  '    const-string v5, "csc:"',
                  '    goto :category_ready',
                  '    :floating_category',
                  '    const-string v5, "floating:"',
                  '    :category_ready',
                  '    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;',
                  '    move-result-object v4',
                  '    invoke-virtual {v4, p0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;',
                  '    move-result-object v4',
                  '    invoke-virtual {v4}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;',
                  '    move-result-object v4',
                  '    const-string v5, "feature-default"',
                  '    invoke-virtual {v1, v2, v5, v4, v3}, Landroid/content/ContentResolver;->call(Landroid/net/Uri;Ljava/lang/String;Ljava/lang/String;Landroid/os/Bundle;)Landroid/os/Bundle;',
                  '    move-result-object v0',
                  '    if-eqz v0, :fallback_value',
                  '    const-string v4, "value"',
                  f'    invoke-virtual {{v0, v4, {fallback}}}, Landroid/os/Bundle;->{get}(Ljava/lang/String;{result}){result}',
                  '    move-result' + ('-object' if result.startswith('L') else '') + ' v0',
                  '    :try_end', ret,
                  '    :fallback_value', ret,
                  '    :bridge_error', ret,
                  f'    .catch Ljava/lang/Throwable; {{:try_start .. :try_end}} :bridge_error',
                  '.end method', '']
    destination.write_text('\n'.join(smali), encoding='utf-8')


def rename_package_files(decoded, old_id, new_id):
    old_path = old_id.replace('.', '/')
    new_path = new_id.replace('.', '/')
    for file in list(decoded.rglob('*')):
        if not file.is_file() or file.suffix not in ('.smali', '.xml', '.yml', '.txt', '.properties'):
            continue
        try:
            content = file.read_text(encoding='utf-8')
        except UnicodeDecodeError:
            continue
        content = content.replace(old_id, new_id).replace(old_path, new_path)
        file.write_text(content, encoding='utf-8')
    for file in sorted(decoded.rglob('*.smali'), key=lambda p: len(p.parts), reverse=True):
        current = str(file)
        if old_path not in current:
            continue
        target = pathlib.Path(current.replace(old_path, new_path))
        target.parent.mkdir(parents=True, exist_ok=True)
        file.rename(target)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--input', required=True, type=pathlib.Path)
    parser.add_argument('--variant', required=True, choices=IDS)
    parser.add_argument('--output-dir', required=True, type=pathlib.Path)
    parser.add_argument('--apktool-jar', required=True, type=pathlib.Path)
    parser.add_argument('--signer-jar', type=pathlib.Path)
    parser.add_argument('--work-dir', required=True, type=pathlib.Path)
    args = parser.parse_args()
    for required in (args.input, args.apktool_jar):
        if not required.is_file():
            parser.error(f'missing file: {required}')
    if args.signer_jar and not args.signer_jar.is_file():
        parser.error(f'missing file: {args.signer_jar}')

    args.work_dir.mkdir(parents=True, exist_ok=True)
    args.output_dir.mkdir(parents=True, exist_ok=True)
    decoded = args.work_dir / 'decoded'
    run(['java', '-jar', args.apktool_jar, 'd', '-f', args.input, '-o', decoded])
    manifest_path = decoded / 'AndroidManifest.xml'
    tree = ET.parse(manifest_path)
    manifest = tree.getroot()
    old_id = manifest.attrib.get('package')
    if not old_id:
        raise RuntimeError('input manifest has no package ID')
    new_id = IDS[args.variant]
    manifest.attrib['package'] = new_id
    manifest.attrib.pop(ANDROID + 'sharedUserId', None)
    application = manifest.find('application')
    if application is None:
        raise RuntimeError('input manifest has no application element')
    application.attrib[ANDROID + 'label'] = 'Altera ' + ('Experimental' if args.variant == 'experimental' else 'Universal')
    for child in list(application):
        if child.tag == 'meta-data' and child.attrib.get(ANDROID + 'name') in (
            'dev.altera.variant', 'dev.altera.compat.authority'
        ):
            application.remove(child)
    ET.SubElement(application, 'meta-data', {
        ANDROID + 'name': 'dev.altera.variant', ANDROID + 'value': args.variant,
    })
    if args.variant == 'universal':
        ET.SubElement(application, 'meta-data', {
            ANDROID + 'name': 'dev.altera.compat.authority',
            ANDROID + 'value': 'dev.altera.manager.compat',
        })
        queries = manifest.find('queries')
        if queries is None:
            queries = ET.Element('queries')
            manifest.insert(0, queries)
        ET.SubElement(queries, 'provider', {
            ANDROID + 'authorities': 'dev.altera.manager.compat',
        })
    tree.write(manifest_path, encoding='utf-8', xml_declaration=True)

    rename_package_files(decoded, old_id, new_id)
    smali_root = decoded / 'smali'
    patch_application(smali_root, args.variant)
    if args.variant == 'universal':
        feature_root = smali_root / 'com/android/launcher3/features'
        patch_feature_wrapper(feature_root / 'FloatingFeature.smali', False)
        patch_feature_wrapper(feature_root / 'CscFeature.smali', True)
        feature_client_smali(smali_root / 'dev/altera/launcher/compat/AlteraFeatureClient.smali')
    run(['python3', pathlib.Path(__file__).with_name('stub_missing_samsung.py'), smali_root])

    unsigned = args.work_dir / f'Altera-{args.variant}-unsigned.apk'
    run(['java', '-jar', args.apktool_jar, 'b', decoded, '-o', unsigned])
    input_hash = hashlib.sha256(args.input.read_bytes()).hexdigest()
    report = {
        'variant': args.variant,
        'applicationId': new_id,
        'input': args.input.name,
        'inputSha256': input_hash,
        'status': 'buildable experiment; device runtime validation required',
    }
    if args.signer_jar:
        run(['java', '-jar', args.signer_jar, '-a', unsigned, '-o', args.output_dir])
        signed = args.output_dir / f'Altera-{args.variant}-aligned-debugSigned.apk'
        if not signed.is_file():
            raise RuntimeError(f'signer did not produce expected APK: {signed}')
        report['output'] = signed.name
        report['outputSha256'] = hashlib.sha256(signed.read_bytes()).hexdigest()
    else:
        output = args.output_dir / f'Altera-{args.variant}-unsigned.apk'
        shutil.copy2(unsigned, output)
        report['output'] = output.name
        report['outputSha256'] = hashlib.sha256(output.read_bytes()).hexdigest()
    (args.output_dir / f'Altera-{args.variant}-build.json').write_text(
        json.dumps(report, indent=2) + '\n', encoding='utf-8'
    )
    print(json.dumps(report, indent=2))


if __name__ == '__main__':
    main()
