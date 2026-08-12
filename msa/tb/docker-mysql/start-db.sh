#!/bin/bash

set -e

mkdir -p "${MYSQL_DATA}"

if [ ! -d "${MYSQL_DATA}/mysql" ]; then
    mysql_install_db --datadir="${MYSQL_DATA}" --auth-root-authentication-method=normal
fi

mysqld --datadir="${MYSQL_DATA}" --socket=/tmp/mysql.sock --bind-address=127.0.0.1 &

RETRIES="${MYSQL_READY_RETRIES:-300}"
until mysqladmin --socket=/tmp/mysql.sock ping --silent || [ "$RETRIES" -eq 0 ]; do
    echo "Connecting to MySQL, $((RETRIES--)) attempts left..."
    sleep 1
done

mysql --socket=/tmp/mysql.sock -e "CREATE DATABASE IF NOT EXISTS thingsboard CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; ALTER USER 'root'@'localhost' IDENTIFIED BY '${SPRING_DATASOURCE_PASSWORD}'; FLUSH PRIVILEGES;"

echo "MySQL is ready"
