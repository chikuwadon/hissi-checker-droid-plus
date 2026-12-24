#!/usr/bin/env python3
"""Compare selected Gradle modules with stable versions in their Maven indexes.

Run after exportResolvedDependencySnapshot. This is an inventory, not an
automatic version selector. Review compatibility and version families before
changing a build dependency.
"""
import argparse
import concurrent.futures
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

CENTRAL = 'https://repo.maven.apache.org/maven2/'
GOOGLE = 'https://dl.google.com/dl/android/maven2/'
PRERELEASE = re.compile(
    r'(?:^|[.\-_+])(?:alpha|beta|rc|snapshot|preview|dev|milestone|eap|canary|nightly|ea|cr\d|m\d|a\d|b\d)',
    re.IGNORECASE)
FLAVOR = re.compile(r'-(jre|android|jdk\d+on)$', re.IGNORECASE)


def version_key(version):
    return tuple((1, int(token)) if token.isdigit() else (0, token.lower())
                 for token in re.findall(r'\d+|[^\d]+', version))


def latest_stable(versions, selected):
    flavor = FLAVOR.search(selected)
    stable = []
    for version in versions:
        if PRERELEASE.search(version) or 'empty-to-avoid-conflict' in version.lower():
            continue
        candidate_flavor = FLAVOR.search(version)
        if bool(flavor) != bool(candidate_flavor):
            continue
        if flavor and flavor.group(1).lower() != candidate_flavor.group(1).lower():
            continue
        stable.append(version)
    return max(stable, key=version_key) if stable else None


def repository_order(group, package_url):
    query = urllib.parse.parse_qs(urllib.parse.urlsplit(package_url).query)
    declared = query.get('repository_url', [''])[0].rstrip('/') + '/'
    if declared == GOOGLE or declared == CENTRAL:
        return [declared, CENTRAL if declared == GOOGLE else GOOGLE]
    if group.startswith(('androidx.', 'com.android.', 'com.google.android.',
                         'com.google.testing.', 'com.google.firebase.', 'com.google.gms.')):
        return [GOOGLE, CENTRAL]
    return [CENTRAL, GOOGLE]


def inspect_module(item):
    coordinate, node = item
    group, artifact, selected = coordinate.split(':', 2)
    path = group.replace('.', '/') + '/' + artifact + '/maven-metadata.xml'
    errors = []
    for root in repository_order(group, node.get('package_url', '')):
        url = root + path
        try:
            request = urllib.request.Request(url, headers={'User-Agent': 'HissiDependencyAudit/1.0'})
            with urllib.request.urlopen(request, timeout=30) as response:
                metadata = ET.fromstring(response.read())
            versions = [v.text for v in metadata.findall('./versioning/versions/version') if v.text]
            latest = latest_stable(versions, selected)
            if PRERELEASE.search(selected):
                status = 'prerelease-selected'
            elif not latest:
                status = 'no-stable-version'
            elif latest == selected:
                status = 'current'
            elif version_key(latest) > version_key(selected):
                status = 'update-available'
            else:
                status = 'selected-ahead-of-index'
            return coordinate, {
                'relationship': node['relationship'], 'latest_stable': latest,
                'status': status, 'metadata_url': url,
                'index_updated': metadata.findtext('./versioning/lastUpdated')
            }
        except (OSError, ValueError, ET.ParseError, urllib.error.URLError) as error:
            errors.append(type(error).__name__)
    return coordinate, {'relationship': node['relationship'], 'latest_stable': None,
                        'status': 'metadata-unavailable', 'errors': errors}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--snapshot', required=True, type=Path)
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    snapshot = json.loads(args.snapshot.read_text(encoding='utf-8'))
    modules = snapshot['manifests']['settings.gradle']['resolved']
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        results = dict(pool.map(inspect_module, sorted(modules.items())))
    output = {'source_sha': snapshot['sha'], 'scanned': snapshot['scanned'],
              'modules': results}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(output, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
    counts = {}
    for result in results.values():
        status = result['status']
        counts[status] = counts.get(status, 0) + 1
    print(f'Checked {len(results)} selected module versions: {counts}')
    return 1 if counts.get('metadata-unavailable') else 0


if __name__ == '__main__':
    sys.exit(main())
