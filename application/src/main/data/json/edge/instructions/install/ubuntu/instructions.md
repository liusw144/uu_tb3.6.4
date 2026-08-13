Here is the list of commands, that can be used to quickly install ThingsBoard Edge on Ubuntu Server and connect to the server.

#### Install Java 11 (OpenJDK)
ThingsBoard service is running on Java 11. Follow these instructions to install OpenJDK 11:

```bash
sudo apt update
sudo apt install openjdk-11-jdk
{:copy-code}
```

Please don't forget to configure your operating system to use OpenJDK 11 by default.
You can configure which version is the default using the following command:

```bash
sudo update-alternatives --config java
{:copy-code}
```

You can check the installation using the following command:

```bash
java -version
{:copy-code}
```

Expected command output is:

```text
openjdk version "11.0.xx"
OpenJDK Runtime Environment (...)
OpenJDK 64-Bit Server VM (build ...)
```

#### Configure MySQL 5.7 or 8.x
ThingsBoard Edge supports MySQL 5.7 and 8.x as local storage in this distribution.

```bash
sudo apt update
sudo apt -y install mysql-server
sudo service mysql start
{:copy-code}
```

Create the ThingsBoard Edge database and user:

```bash
sudo mysql -e "CREATE DATABASE IF NOT EXISTS tb_edge CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; CREATE USER IF NOT EXISTS 'tb_edge'@'localhost' IDENTIFIED BY 'PUT_YOUR_MYSQL_PASSWORD_HERE'; GRANT ALL PRIVILEGES ON tb_edge.* TO 'tb_edge'@'localhost'; FLUSH PRIVILEGES;"
{:copy-code}
```

#### Thingsboard Edge service installation
Download installation package:

```bash
wget https://github.com/thingsboard/thingsboard-edge/releases/download/v${TB_EDGE_VERSION}/tb-edge-${TB_EDGE_VERSION}.deb
{:copy-code}
```

Go to the download repository and install ThingsBoard Edge service:

```bash
sudo dpkg -i tb-edge-${TB_EDGE_VERSION}.deb
{:copy-code}
```

#### Configure ThingsBoard Edge
To configure ThingsBoard Edge, you  can use the following command to automatically update the configuration file with specific values:

```bash
sudo sh -c 'cat <<EOL >> /etc/tb-edge/conf/tb-edge.conf
export CLOUD_ROUTING_KEY=${CLOUD_ROUTING_KEY}
export CLOUD_ROUTING_SECRET=${CLOUD_ROUTING_SECRET}
export CLOUD_RPC_HOST=${BASE_URL}
export CLOUD_RPC_PORT=${CLOUD_RPC_PORT}
export CLOUD_RPC_SSL_ENABLED=${CLOUD_RPC_SSL_ENABLED}
EOL'
{:copy-code}
```

##### [Optional] Database Configuration
Configure the MySQL datasource in **/etc/tb-edge/conf/tb-edge.conf**:

```bash
sudo nano /etc/tb-edge/conf/tb-edge.conf
{:copy-code}
```

Please update the following lines in your configuration file. Make sure **to replace**:
- Replace 'tb_edge' with your actual MySQL username if needed;
- Replace 'PUT_YOUR_MYSQL_PASSWORD_HERE' with your actual MySQL password.

```bash
export SPRING_DRIVER_CLASS_NAME=com.mysql.cj.jdbc.Driver
export SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/tb_edge?useSSL=false\&allowPublicKeyRetrieval=true\&useUnicode=true\&characterEncoding=UTF-8\&serverTimezone=UTC
export SPRING_DATASOURCE_USERNAME=tb_edge
export SPRING_DATASOURCE_PASSWORD=PUT_YOUR_MYSQL_PASSWORD_HERE
{:copy-code}
```

##### [Optional] Update bind ports
If ThingsBoard Edge is going to be running on the same machine where ThingsBoard server (cloud) is running, you'll need to update configuration parameters to avoid port collision between ThingsBoard server and ThingsBoard Edge.

Please execute the following command to update ThingsBoard Edge configuration file (**/etc/tb-edge/conf/tb-edge.conf**):

```bash
sudo sh -c 'cat <<EOL >> /etc/tb-edge/conf/tb-edge.conf
export HTTP_BIND_PORT=18080
export MQTT_BIND_PORT=11883
export COAP_BIND_PORT=15683
export LWM2M_ENABLED=false
export SNMP_ENABLED=false
EOL'
{:copy-code}
```

Make sure that ports above (18080, 11883, 15683) are not used by any other application.

#### Run installation script

Once ThingsBoard Edge is installed and configured please execute the following install script:

```bash
sudo /usr/share/tb-edge/bin/install/install.sh
{:copy-code}
```

#### Restart ThingsBoard Edge service

```bash
sudo service tb-edge restart
{:copy-code}
```

#### Open ThingsBoard Edge UI

Once started, you will be able to open **ThingsBoard Edge UI** using the following link http://localhost:8080.

###### NOTE: Edge HTTP bind port update

Use next **ThingsBoard Edge UI** link **http://localhost:18080** if you updated HTTP 8080 bind port to **18080**.
