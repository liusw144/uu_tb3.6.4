#!/bin/bash

mysqladmin --socket=/tmp/mysql.sock -u"${SPRING_DATASOURCE_USERNAME}" -p"${SPRING_DATASOURCE_PASSWORD}" shutdown
