"""Use the mac-developer AWS profile. Check by default, publish against a reviewed catalog hash."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import time
import urllib.request

import boto3
from botocore.exceptions import ClientError

ART = Path(__file__).resolve().parents[1] / 'posters'
PREFIX = 'apps/boarding-pass-scanner/posters/'
BASE = 'https://public-content-hosting.amandeep.ca/' + PREFIX
INDEX = 'manifest.json'


def digest(data):
    return hashlib.sha256(data).hexdigest()


def require(ok, message):
    if not ok:
        raise ValueError(message)


def connect():
    session = boto3.Session(profile_name='mac-developer', region_name='us-east-1')
    identity = session.client('sts').get_caller_identity()
    require(re.fullmatch(r'arn:aws:sts::[0-9]{8}4363:assumed-role/mac-developer-access-Developer-[a-zA-Z0-9]+/[^/]+',
                         identity['Arn']), 'Unexpected Mac developer role')
    stack = session.client('cloudformation').describe_stacks(StackName='public-content-hosting')['Stacks'][0]
    outputs = {o['OutputKey']: o['OutputValue'] for o in stack['Outputs']}
    bucket = outputs['BucketName']
    require(re.fullmatch('public-content-hosting-contentbucket-[a-z0-9]+', bucket), 'Unexpected hosting bucket')
    distribution = session.client('cloudfront').get_distribution(Id=outputs['DistributionId'])['Distribution']
    require('public-content-hosting.amandeep.ca' in distribution['DistributionConfig']['Aliases']['Items'],
            'Unexpected hosting domain')
    return session.client('s3'), bucket


def catalog():
    raw = (ART / INDEX).read_bytes()
    doc = json.loads(raw)
    require(len(raw) <= 524288 and doc['version'] == 1 and doc['posters'], 'Bad catalog')
    codes = set()
    files = {}
    for city, item in doc['posters'].items():
        name = item['file']
        require(re.fullmatch('[a-z0-9-]{1,64}', city) and re.fullmatch(re.escape(city) + r'\.[0-9a-f]{64}\.webp', name), 'Bad filename')
        data = (ART / name).read_bytes()
        require(len(data) <= 524288 and data[8:12] == b'WEBP' and digest(data) == name.split('.')[1], name)
        require(item['airports'], 'No airports')
        for code in item['airports']:
            require(re.fullmatch('[A-Z]{3}', code) and code not in codes, 'Invalid or duplicate airport')
            codes.add(code)
        files[name] = data
    return raw, files


def public(name):
    with urllib.request.urlopen(BASE + name, timeout=25) as response:
        require(response.url == BASE + name, 'Unexpected redirect')
        return response.read(524289)


def run(s3, bucket, expected):
    raw, files = catalog()
    current = s3.get_object(Bucket=bucket, Key=PREFIX + INDEX)
    before = current['Body'].read()
    print('Current S3 manifest SHA-256', digest(before), flush=True)
    if not expected:
        require(public(INDEX) == before, 'CloudFront has a different catalog. Retry after cache expiry.')
        print('Read verified. Local artwork files:', len(files))
        return
    require(before == raw or digest(before) == expected, 'Catalog changed. Review before retrying.')
    for name, data in files.items():
        try:
            s3.put_object(Bucket=bucket, Key=PREFIX + name, Body=data, IfNoneMatch='*',
                          ContentType='image/webp', CacheControl='public, max-age=31536000, immutable')
        except ClientError as e:
            if e.response['ResponseMetadata']['HTTPStatusCode'] != 412:
                raise
        require(public(name) == data, 'Public verification failed for ' + name)
        print('Verified', name.split('.')[0], flush=True)
    if before != raw:
        s3.put_object(Bucket=bucket, Key=PREFIX + INDEX, Body=raw, IfMatch=current['ETag'],
                      ContentType='application/json', CacheControl='public, max-age=300')
    print('Waiting for the public catalog', flush=True)
    for _ in range(35):
        if public(INDEX) == raw:
            print('Public catalog and all referenced posters verified.')
            return
        time.sleep(10)
    raise SystemExit('S3 updated. Public catalog verification pending.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--publish', metavar='REVIEWED_MANIFEST_SHA256')
    args = parser.parse_args()
    run(*connect(), args.publish)
