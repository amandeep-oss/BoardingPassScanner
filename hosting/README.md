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
