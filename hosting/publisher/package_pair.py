"""Make a public CloudShell pairing ZIP for the current or a fresh publisher."""
import argparse
import datetime
import json
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import zipfile

HOME = Path.home() / '.boarding-posters'
ACTIVE = HOME / 'publisher'


def openssl(*args, data=None):
    return subprocess.check_output(['openssl', *args], input=data)


def prepare(folder):
    folder.mkdir(mode=0o700, exist_ok=False)
    helper = Path.home() / '.deltadrop/publisher/aws_signing_helper'
    if helper.is_file():
        shutil.copy2(helper, folder / helper.name)
    key = folder / 'client.key'
    issuer = folder / 'issuer.pem'
    uid = secrets.token_hex(8)
    ca = openssl('ecparam', '-name', 'prime256v1', '-genkey', '-noout')
    openssl('req', '-x509', '-new', '-key', '/dev/stdin', '-days', '91', '-sha256',
            '-subj', '/CN=BoardingPosters-Issuer-'+uid, '-addext', 'basicConstraints=critical,CA:TRUE,pathlen:0',
            '-addext', 'keyUsage=critical,keyCertSign,cRLSign', '-addext', 'subjectKeyIdentifier=hash',
            '-out', issuer, data=ca)
    openssl('ecparam', '-name', 'prime256v1', '-genkey', '-noout', '-out', key)
    csr = folder / 'leaf.csr'
    ext = folder / 'leaf.ext'
    ext.write_text('basicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature\n'
                   'extendedKeyUsage=clientAuth\nsubjectKeyIdentifier=hash\nauthorityKeyIdentifier=keyid:always\n')
    openssl('req', '-new', '-key', key, '-subj', '/CN=BoardingPosters-Mac-'+uid, '-out', csr)
    openssl('x509', '-req', '-in', csr, '-CA', issuer, '-CAkey', '/dev/stdin',
            '-set_serial', '0x'+secrets.token_hex(15), '-days', '90', '-sha256', '-extfile', ext,
            '-out', folder/'client.pem', data=ca)
    openssl('verify', '-CAfile', issuer, folder/'client.pem')


def package(folder, output):
    def field(flag):
        return openssl('x509', '-in', folder/'client.pem', '-noout', flag).decode().strip().split('=')[-1].strip()
    expiry = datetime.datetime.strptime(field('-enddate'), '%b %d %H:%M:%S %Y %Z')
    spec = dict(cn=field('-subject'), expiry=expiry.strftime('%Y-%m-%dT%H:%M:%SZ'),
                issuer=(folder/'issuer.pem').read_text())
    with zipfile.ZipFile(output, 'x', zipfile.ZIP_DEFLATED) as z:
        z.write(Path(__file__).with_name('authorize.py'), '__main__.py')
        z.writestr('pair.json', json.dumps(spec))
    if not (folder/'pair.json').exists():
        (folder/'pair.json').write_text(json.dumps(spec))
    print(output, spec['cn'], spec['expiry'])


if __name__ == '__main__':
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    parser.add_argument('--prepare', action='store_true', help='Create a separate 90-day identity in publisher-next')
    args = parser.parse_args()
    if args.output.exists():
        parser.error('Choose a new output path')
    HOME.mkdir(mode=0o700, exist_ok=True)
    folder = ACTIVE
    if args.prepare:
        folder = HOME / 'publisher-next'
        prepare(folder)
    elif not folder.exists():
        prepare(folder)
    package(folder, args.output)
