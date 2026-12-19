"""Shared by the publishers: secrets from the environment or .env, verified jar bytes, and multipart bodies."""
import hashlib
import json
import os
from pathlib import Path
import uuid

import release_manifest

ROOT = Path(__file__).resolve().parents[1]
USER_AGENT = 'kharitonov-egor/family_tree-publisher'


def secret(name):
    """The environment wins over .env. FAMILYTREE_ENV names the .env file when a worktree has none. None when unset."""
    if os.environ.get(name, '').strip():
        return os.environ[name].strip()
    path = Path(os.environ.get('FAMILYTREE_ENV', ROOT / '.env'))
    if not path.exists():
        return None
    values = dict(line.split('=', 1) for line in path.read_text().splitlines()
                  if '=' in line and not line.lstrip().startswith('#'))
    return values.get(name, '').strip().strip('"').strip("'") or None


def required_secret(name):
    value = secret(name)
    if not value:
        raise SystemExit(f'{name} is not set. Put it in the ignored .env file or in the environment.')
    return value


def verified_jar(manifest_path, item):
    content = (manifest_path.parent / item['filename']).read_bytes()
    if hashlib.sha512(content).hexdigest() != item['sha512']:
        raise SystemExit(f'{item["filename"]} changed after release_manifest.py recorded its SHA-512 in '
                         f'{manifest_path}, so it was not uploaded.')
    return content


def lists_quilt(item, quilt):
    """--quilt covers the Fabric files Quilt can load. A preview such as 26.4-rc-1 counts as its release."""
    return quilt and item['loader'] == 'fabric' and item['minecraft'].split('-')[0] not in release_manifest.NO_QUILT


def changelog(manifest):
    return (ROOT / 'docs/releases' / (manifest['mod_version'] + '.md')).read_text()


def multipart(json_part, metadata, file_part, filename, content):
    """One JSON part and one jar part, the shape all three upload APIs take. Returns the body and its content type."""
    boundary = 'familytree-' + uuid.uuid4().hex
    body = (f'--{boundary}\r\nContent-Disposition: form-data; name="{json_part}"\r\n'
            'Content-Type: application/json\r\n\r\n').encode() + json.dumps(metadata).encode() + b'\r\n'
    body += (f'--{boundary}\r\nContent-Disposition: form-data; name="{file_part}"; filename="{filename}"\r\n'
             'Content-Type: application/java-archive\r\n\r\n').encode() + content
    body += f'\r\n--{boundary}--\r\n'.encode()
    return body, f'multipart/form-data; boundary={boundary}'
