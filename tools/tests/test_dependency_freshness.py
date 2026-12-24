import unittest

from tools.audit_dependency_freshness import (
    CENTRAL, GOOGLE, latest_stable, repository_order, version_key,
)


class DependencyFreshnessTest(unittest.TestCase):
    def test_ignores_prereleases_and_conflict_placeholders(self):
        self.assertEqual('2.10.0', latest_stable(
            ['2.9.0', '2.10.0', '3.0.0-RC1', '9999.0-empty-to-avoid-conflict-with-guava'], '2.9.0'))

    def test_preserves_published_flavor(self):
        self.assertEqual('33.8.0-jre', latest_stable(
            ['33.8.0-jre', '34.0.0-android', '34.0.0-rc1-jre'], '33.7.0-jre'))

    def test_prefers_declared_repository(self):
        self.assertEqual(GOOGLE, repository_order('androidx.core', '')[0])
        self.assertEqual(CENTRAL, repository_order('example', '')[0])
        self.assertEqual(GOOGLE, repository_order('example', 'pkg:maven/a/b@1?repository_url=https%3A%2F%2Fdl.google.com%2Fdl%2Fandroid%2Fmaven2')[0])

    def test_numeric_order(self):
        self.assertGreater(version_key('2.10.0'), version_key('2.9.9'))


if __name__ == '__main__':
    unittest.main()
