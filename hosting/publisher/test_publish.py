import unittest
from unittest.mock import patch, MagicMock

from botocore.exceptions import ClientError
import publish as p


class PosterTests(unittest.TestCase):
    def setUp(self):
        self.s3 = MagicMock()
        self.s3.get_object.return_value = dict(Body=MagicMock(), ETag='previous')
        self.s3.get_object.return_value['Body'].read.return_value = b'old'
        self.raw, self.files = p.catalog()

    def test_check_only(self):
        with patch.object(p, 'public', return_value=b'old'):
            p.run(self.s3, 'bucket', None)
        self.s3.put_object.assert_not_called()

    def test_changed(self):
        with self.assertRaises(ValueError):
            p.run(self.s3, 'bucket', p.digest(b'other'))
        self.s3.put_object.assert_not_called()

    def test_bad_art(self):
        with patch.object(p, 'public', return_value=b'bad'), self.assertRaises(ValueError):
            p.run(self.s3, 'bucket', p.digest(b'old'))
        self.assertEqual(self.s3.put_object.call_count, 1)
        self.assertIn('IfNoneMatch', self.s3.put_object.call_args.kwargs)

    def test_publish(self):
        verified = set()

        def read(name):
            verified.add(name)
            return self.raw if name == p.INDEX else self.files[name]

        def put(**args):
            key = args['Key']
            if key == p.PREFIX + p.INDEX:
                self.assertEqual(verified, set(self.files))
                self.assertEqual(args['IfMatch'], 'previous')
            else:
                self.assertEqual(args['IfNoneMatch'], '*')
                self.assertIn(key, [p.PREFIX + name for name in self.files])
                if not verified:
                    raise ClientError({'ResponseMetadata': {'HTTPStatusCode': 412}}, 'PutObject')

        self.s3.put_object.side_effect = put
        with patch.object(p, 'public', side_effect=read):
            p.run(self.s3, 'bucket', p.digest(b'old'))
        self.assertIn(p.INDEX, verified)
        self.assertEqual(self.s3.put_object.call_count, len(self.files) + 1)


if __name__ == '__main__':
    unittest.main()
