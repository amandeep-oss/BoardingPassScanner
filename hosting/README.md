# Boarding Pass Scanner privacy policy

The app and Google Play use the same [public policy](https://public-content-hosting.amandeep.ca/apps/boarding-pass-scanner/privacy).
Edit `privacy.html` here. The header uses the rounded Play Store icon. Refresh
`boarding-pass-scanner.webp` from `images/play_store_512_rounded.webp` when the icon changes.

## Publish

Use the existing `public-content-hosting` CloudFormation stack in `us-east-1`.
Run the following from the repository root on the configured Mac. Verify the developer role and target stack first.
The bucket stays private. CloudFront serves the page over HTTPS.

```sh
set -eu
aws --profile mac-developer sts get-caller-identity
stack_output() {
  aws --profile mac-developer cloudformation describe-stacks --region us-east-1 --stack-name public-content-hosting \
    --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue | [0]" --output text
}
bucket=$(stack_output BucketName)
distribution=$(stack_output DistributionId)
prefix=apps/boarding-pass-scanner
aws --profile mac-developer s3 cp hosting/boarding-pass-scanner.webp "s3://$bucket/$prefix/boarding-pass-scanner.webp" \
  --content-type image/webp --cache-control 'public, max-age=300'
aws --profile mac-developer s3 cp hosting/privacy.html "s3://$bucket/$prefix/privacy" \
  --content-type 'text/html; charset=utf-8' --cache-control 'public, max-age=300'
aws --profile mac-developer cloudfront create-invalidation --distribution-id "$distribution" \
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

The script uses the shared `mac-developer` AWS profile in `us-east-1`. It checks
the caller role, resolves the hosting bucket from `public-content-hosting` and
checks the distribution domain. Run from the repository root on the Mac.

```sh
py="$HOME/AndroidStudioProjects/DeltaDrop/.venv/bin/python"
"$py" hosting/publisher/test_publish.py
"$py" hosting/publisher/publish.py
```

The first command simulates publication. The second compares S3 and CloudFront
without writing. Review the live manifest against local changes. Only after
artwork approval and upload authorization, run
`"$py" hosting/publisher/publish.py --publish REVIEWED_MANIFEST_SHA256` with the
reviewed live digest. The script uses create-only artwork writes, verifies public
bytes, updates the manifest against its previous ETag and waits for cache expiry.
If the manifest changes, review it again. Keep these safeguards even though
the shared role has broader permissions.

For authentication issues check the login Keychain and run
`aws --profile mac-developer sts get-caller-identity`. See
`~/.aws/mac-developer/README.txt` for certificate renewal and revocation.
There is no separate poster pairing or ZIP to renew.
