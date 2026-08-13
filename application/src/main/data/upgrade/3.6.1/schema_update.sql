-- MySQL 5.7/8.x resource migration is performed conditionally by
-- SqlDatabaseUpgradeService because this fork has both pre-3.6.1 and
-- partially migrated schemas carrying the same version label.
SELECT 1
