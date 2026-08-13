Create docker compose file for ThingsBoard Edge upgrade process:

```bash
> docker-compose-upgrade.yml && nano docker-compose-upgrade.yml
{:copy-code}
```

Add the following lines to the yml file:

```bash
version: '3.8'
services:
  mytbedge:
    restart: on-failure
    image: "thingsboard/tb-edge:${TB_EDGE_VERSION}"
    environment:
      SPRING_DRIVER_CLASS_NAME: com.mysql.cj.jdbc.Driver
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/tb_edge?useSSL=false&allowPublicKeyRetrieval=true&useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC
      SPRING_DATASOURCE_USERNAME: root
      SPRING_DATASOURCE_PASSWORD: root
    volumes:
      - tb-edge-data:/data
      - tb-edge-logs:/var/log/tb-edge
    entrypoint: upgrade-tb-edge.sh
  mysql:
    restart: always
    image: "mysql:${MYSQL_VERSION:-5.7.44}"
    ports:
      - "3306"
    environment:
      MYSQL_DATABASE: tb_edge
      MYSQL_ROOT_PASSWORD: root
    volumes:
      - tb-edge-mysql-data:/var/lib/mysql

volumes:
  tb-edge-data:
    name: tb-edge-data
  tb-edge-logs:
    name: tb-edge-logs
  tb-edge-mysql-data:
    name: tb-edge-mysql-data
{:copy-code}
```

Execute the following command to start upgrade process:

```bash
docker compose -f docker-compose-upgrade.yml up
{:copy-code}
```

Once upgrade process successfully completed, exit from the docker-compose shell by this combination:

```text
Ctrl + C
```

Execute the following command to stop TB Edge upgrade container:

```bash
docker compose -f docker-compose-upgrade.yml stop
{:copy-code}
```
