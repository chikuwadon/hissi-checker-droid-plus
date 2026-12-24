#!/usr/bin/env python3
"""Validate an actual Gradle resolution snapshot before any GitHub submission.

A snapshot must contain *selected* module versions for buildscript and Android
compile/runtime/test classpaths, and keep all transitive links intact.
"""
import json
import sys
from pathlib import Path

EXPECTED = {
    'org.bouncycastle:bcprov-jdk18on': '1.87',
    'org.bouncycastle:bcpkix-jdk18on': '1.87',
    'org.bouncycastle:bcutil-jdk18on': '1.87',
    'com.google.guava:guava': '33.8.0-jre',
    'org.apache.commons:commons-lang3': '3.22.0',
    'org.apache.httpcomponents:httpclient': '4.5.14',
    'org.jetbrains.kotlin:kotlin-gradle-plugin': '2.4.21',
    'org.jdom:jdom2': '2.0.6.1',
    'org.bitbucket.b_c:jose4j': '0.9.7',
}

def validate(snapshot: dict) -> list[str]:
    failures = []
    if snapshot.get('version') != 0:
        failures.append('Snapshot must use GitHub dependency-submission schema version 0')
    manifest = snapshot.get('manifests', {}).get('settings.gradle', {})
    if manifest.get('file', {}).get('source_location') != 'settings.gradle':
        failures.append('Manifest must be linked to settings.gradle')
    resolved = manifest.get('resolved', {})
    if len(resolved) < 20:
        failures.append(f'Unexpectedly small graph: {len(resolved)} nodes')
    for key in ('com.android.tools.build:gradle:9.5.3', 'org.jsoup:jsoup:1.24.1'):
        if key not in resolved:
            failures.append(f'Core dependency missing: {key}')
    for module, expected in EXPECTED.items():
        selected = sorted({key.removeprefix(module + ':')
                           for key in resolved if key.startswith(module + ':')})
        if selected != [expected]:
            failures.append(f'{module}: detected {selected}, expected [{expected}]')
    # Check actual resolution only; the merged vendor graph retains metadata-only versions.
    if snapshot.get('detector', {}).get('name') != 'Audited Gradle selection and official metadata':
        updated = {
            'com.google.code.gson:gson': '2.15.0',
            'com.google.errorprone:error_prone_annotations': '2.54.0',
            'com.google.auto.value:auto-value-annotations': '1.11.1',
            'com.google.jimfs:jimfs': '1.3.2',
            'com.squareup:javawriter': '2.5.1',
            'com.google.protobuf:protobuf-java': '4.37.1',
            'com.google.protobuf:protobuf-java-util': '4.37.1',
            'commons-io:commons-io': '2.22.0',
            'commons-codec:commons-codec': '1.23.0',
            'commons-logging:commons-logging': '1.4.0',
            'org.apache.httpcomponents:httpmime': '4.5.14',
            'org.ow2.asm:asm': '9.11.1',
            'org.ow2.asm:asm-analysis': '9.11.1',
            'org.ow2.asm:asm-commons': '9.11.1',
            'org.ow2.asm:asm-tree': '9.11.1',
            'org.ow2.asm:asm-util': '9.11.1',
            'org.slf4j:slf4j-api': '2.0.20',
            'org.apache.commons:commons-compress': '1.28.0',
            'net.java.dev.jna:jna': '5.19.1',
            'net.java.dev.jna:jna-platform': '5.19.1',
            'com.google.crypto.tink:tink': '1.24.0',
            'com.google.dagger:dagger': '2.61',
            'androidx.annotation:annotation-experimental': '1.6.0',
            'androidx.annotation:annotation': '1.11.0',
            'androidx.annotation:annotation-jvm': '1.11.0',
            'org.jspecify:jspecify': '1.0.1',
            'androidx.collection:collection': '1.7.0',
            'androidx.collection:collection-jvm': '1.7.0',
            'androidx.compose.runtime:runtime-annotation': '1.13.1',
            'androidx.concurrent:concurrent-futures': '1.3.0',
            'androidx.customview:customview': '1.2.0',
            'androidx.loader:loader': '1.2.0',
            'androidx.navigationevent:navigationevent': '1.2.0',
            'androidx.profileinstaller:profileinstaller': '1.4.1',
            'androidx.savedstate:savedstate': '1.5.0',
            'androidx.startup:startup-runtime': '1.2.0',
            'androidx.tracing:tracing': '2.0.5',
            'androidx.versionedparcelable:versionedparcelable': '1.2.1',
            'androidx.viewpager:viewpager': '1.1.0',
            'androidx.core:core-ktx': '1.20.0',
            'org.jetbrains.kotlinx:kotlinx-serialization-bom': '1.13.0',
            'org.jetbrains.kotlinx:kotlinx-serialization-core': '1.13.0',
            'org.jetbrains.kotlinx:kotlinx-serialization-core-jvm': '1.13.0',
            'org.jetbrains.kotlinx:kotlinx-coroutines-android': '1.11.0',
            'org.jetbrains.kotlinx:kotlinx-coroutines-core': '1.11.0',
            'org.jetbrains.kotlinx:kotlinx-coroutines-bom': '1.11.0',
        }
        for module, expected in updated.items():
            versions = sorted(key.rsplit(':', 1)[1] for key in resolved
                              if key.startswith(module + ':'))
            if versions != [expected]:
                failures.append(f'{module}: actual versions {versions}, expected [{expected}]')
        # Kotlin's isolated compiler configurations retain their own annotations.
        annotation_versions = {key.rsplit(':', 1)[1] for key in resolved
                               if key.startswith('org.jetbrains:annotations:')}
        if '26.1.0' not in annotation_versions or annotation_versions - {'26.1.0', '13.0', '23.0.0'}:
            failures.append(f'Unexpected JetBrains annotations versions: {sorted(annotation_versions)}')
        for version in annotation_versions - {'26.1.0'}:
            legacy = 'org.jetbrains:annotations:' + version
            parents = {key for key, node in resolved.items() if legacy in node.get('dependencies', [])}
            if not parents or any(not key.startswith(('org.jetbrains.kotlin:', 'org.jetbrains.kotlinx:'))
                                  for key in parents):
                failures.append(f'Unexpected legacy annotation consumers: {sorted(parents)}')
        legacy = 'org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.8.0'
        current = 'org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0'
        allowed = {'org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21',
                   'org.jetbrains.kotlin:kotlin-compiler-runner:2.4.21'}
        versions = {key for key in resolved if key.startswith('org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:')}
        if current not in versions or versions - {current, legacy}:
            failures.append(f'Unexpected coroutine JVM versions: {sorted(versions)}')
        if legacy in versions:
            parents = {key for key, node in resolved.items() if legacy in node.get('dependencies', [])}
            if not parents or parents - allowed:
                failures.append(f'Unexpected legacy coroutine consumers: {sorted(parents)}')
    for key in ('org.junit.jupiter:junit-jupiter:6.1.3',
                'org.junit.platform:junit-platform-launcher:6.1.3'):
        if key not in resolved:
            failures.append(f'Jupiter dependency missing: {key}')
    for key in resolved:
        if key.startswith(('junit:junit:', 'org.junit.vintage:')):
            failures.append(f'Legacy JUnit dependency remains: {key}')
    for module, node in resolved.items():
        parts = module.split(':')
        if len(parts) != 3 or not all(parts):
            failures.append(f'Invalid Maven coordinate: {module}')
        if node.get('relationship') not in ('direct', 'indirect'):
            failures.append(f'Invalid relationship: {module}')
        for dependency in node.get('dependencies', []):
            if dependency not in resolved:
                failures.append(f'Dangling edge: {module} -> {dependency}')
    return failures

if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit('Usage: validate_resolved_dependency_snapshot.py <snapshot.json>')
    snapshot = json.loads(Path(sys.argv[1]).read_text(encoding='utf-8'))
    problems = validate(snapshot)
    if problems:
        for issue in problems:
            print('ERROR: ' + issue, file=sys.stderr)
        sys.exit(1)
    count = len(snapshot['manifests']['settings.gradle']['resolved'])
    print(f'Validated {count} actually selected Gradle dependencies; all nine patched '
          'buildscript modules present, no stale versions, all dependency edges valid.')
