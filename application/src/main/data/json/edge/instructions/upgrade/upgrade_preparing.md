Here is the list of commands, that can be used to quickly upgrade ThingsBoard Edge on ${OS}

#### Prepare for upgrading ThingsBoard Edge

Stop ThingsBoard Edge service:

```bash
sudo systemctl stop tb-edge
{:copy-code}
```

##### Backup Database
Make a backup of the database before upgrading. **Make sure you have enough space to place a backup of the database.**

Check database size:

```bash
mysql -u root -p -N -e "SELECT ROUND(SUM(data_length + index_length) / 1024 / 1024, 2) FROM information_schema.tables WHERE table_schema='tb_edge';"
{:copy-code}
```

Check free space:

```bash
df -h /
{:copy-code}
```

If there is enough free space - make a backup:

```bash
mysqldump -u root -p --single-transaction --routines --triggers tb_edge > tb_edge.sql.bak
{:copy-code}
```

Check backup file created successfully.
