# Boarding Pass Scanner privacy policy

The app and Google Play use the same [public policy](https://public-content-hosting.amandeep.ca/apps/boarding-pass-scanner/privacy).
Edit `privacy.html` here. The header uses the rounded Play Store icon. Refresh
`boarding-pass-scanner.webp` from `images/play_store_512_rounded.webp` when the icon changes.

## Publish

Use the existing `public-content-hosting` CloudFormation stack in `us-east-1`.
Run the following from the repository root in an authenticated AWS CLI session.
The bucket stays private. CloudFront serves the page over HTTPS.

```sh
set -eu
stack_output() {
  aws cloudformation describe-stacks --region us-east-1 --stack-name public-content-hosting \
    --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue | [0]" --output text
}
bucket=$(stack_output BucketName)
distribution=$(stack_output DistributionId)
prefix=apps/boarding-pass-scanner
aws s3 cp hosting/boarding-pass-scanner.webp "s3://$bucket/$prefix/boarding-pass-scanner.webp" \
  --content-type image/webp --cache-control 'public, max-age=300'
aws s3 cp hosting/privacy.html "s3://$bucket/$prefix/privacy" \
  --content-type 'text/html; charset=utf-8' --cache-control 'public, max-age=300'
aws cloudfront create-invalidation --distribution-id "$distribution" \
  --paths "/$prefix/privacy" "/$prefix/boarding-pass-scanner.webp"
```

After invalidation, compare both published files with the repository copies.

```sh
base=https://public-content-hosting.amandeep.ca/apps/boarding-pass-scanner
curl -fsS "$base/privacy" | cmp - hosting/privacy.html
curl -fsS "$base/boarding-pass-scanner.webp" | cmp - hosting/boarding-pass-scanner.webp
```

## Destination posters

For new cities and revisions, follow the [poster design and emulator review guide](../docs/destination-posters.md) before export.

The app reads [the shared manifest](https://public-content-hosting.amandeep.ca/apps/boarding-pass-scanner/posters/manifest.json) and matches IATA codes locally. The airport label database is independent. Keep all poster files here, outside Android resources, including the manifest.

- Export a 1080 × 432 WebP at quality 75 with the city name already rendered. Leave the upper right clear for the animated airport and date stamp. The client accepts files up to 512 KiB.
- Use a lowercase city slug, a dot, the full lowercase SHA-256 of the WebP, and the extension `.webp`. For example, use `shasum -a 256 city.webp` to obtain the digest. Use one file for all airports serving the same city.
- Add or update the slug under `posters` in `posters/manifest.json`. Use uppercase three-letter codes, each in just one entry. Version 1 is the schema version. Keep the manifest under 512 KiB.
- Upload new files and verify their public bytes **before** publishing the manifest. Retain previous files for clients using older catalogs. Never replace different content under the same hash.

Use the [dedicated poster publisher](#dedicated-poster-publisher) for authorized uploads.
It publishes only the files named in the manifest. The directory also contains
historical versions for older clients and linked review records.

The app checks for updates when in use, revalidates after 24 hours with the ETag, and retains a valid previous catalog if a refresh fails. A changed filename selects the new artwork. Only requested artwork is downloaded. The app keeps three decoded images in memory and up to 25 MiB of WebPs in its private cache. Android can reclaim this cache. The pass opens immediately. If the artwork arrives later, the header expands and fades in on the open pass. Closing the pass lets the download finish in the cache.

The current catalog covers 50 cities and 77 airport codes. The date and airport stamp
is drawn on the device. Keep the top-right area clear, especially the region from
750 to 1080 pixels across and the first 225 pixels down. For a new dated scan,
the stamp lands once and requests a system haptic tick. Flight log entries show
the same impression with the artwork, even when the image arrives late.

### Dedicated poster publisher

From hosting/publisher on this Mac, use the Python environment with boto3 at
`~/AndroidStudioProjects/DeltaDrop/.venv/bin/python`. The AWS identity is independent.
Run `python3 package_pair.py ~/Downloads/poster-access.zip` to generate or repackage
the local identity. The ZIP contains the CloudShell setup script and public issuer
metadata. Run `python3 poster-access.zip` in us-east-1 CloudShell, review the scope
and type `authorize`. Save only the final JSON line as
`~/.boarding-posters/publisher/resources.json`. Keep the private directory outside
the repository and protect client.key with mode 600.

Run `publish.py` with the above Python interpreter to verify read access.
Compare the public manifest with the proposed update before running
`publish.py --publish REVIEWED_MANIFEST_SHA256`. This uses a 15-minute session,
verifies immutable files through CloudFront before updating the index and waits
for normal cache expiration. No CloudFront permissions are needed.
Run `test_publish.py` for simulated tests.

Revoke with `python3 poster-access.zip --revoke` in CloudShell and confirm.
The stack boarding-posters-publisher is independent of public-content-hosting.
Access expires after 90 days. To renew, revoke the old pairing, archive its
private directory securely outside the repository, then generate a new pairing.
