#!/bin/sh
set -eu

project_dir=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
umask 077
key_dir=$(mktemp -d)
trap 'rm -f "$key_dir/private.pem" "$key_dir/public.pem"; rmdir "$key_dir"' EXIT

openssl genpkey -quiet -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$key_dir/private.pem"
openssl pkey -in "$key_dir/private.pem" -pubout -out "$key_dir/public.pem"

export JWT_PRIVATE_KEY_LOCATION="file://$key_dir/private.pem"
export JWT_PUBLIC_KEY_LOCATION="file://$key_dir/public.pem"
export ARTIST_SETUP_TOKEN="test-only-setup-token"
export QUARKUS_DATASOURCE_DEVSERVICES_ENABLED=true
export QUARKUS_HTTP_HOST=127.0.0.1

unset DB_URL DB_USERNAME DB_PASSWORD
unset QUARKUS_DATASOURCE_JDBC_URL QUARKUS_DATASOURCE_USERNAME QUARKUS_DATASOURCE_PASSWORD
unset MP_JWT_VERIFY_PUBLICKEY MP_JWT_VERIFY_PUBLICKEY_LOCATION
unset SMALLRYE_JWT_SIGN_KEY SMALLRYE_JWT_SIGN_KEY_LOCATION
unset QUARKUS_PROFILE QUARKUS_CONFIG_LOCATIONS SMALLRYE_CONFIG_LOCATIONS
unset QUARKUS_HTTP_TEST_HOST QUARKUS_TEST_INTEGRATION_TEST_PROFILE

cd "$key_dir"
mvn -f "$project_dir/pom.xml" verify -DskipITs=false -Dquarkus.test.integration-test-profile=prod
