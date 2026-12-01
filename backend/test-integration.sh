#!/usr/bin/env bash
set -euo pipefail

backend_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
postgres_id=
redis_id=
cleanup() {
    local status=$?
    trap - EXIT
    for container in "$redis_id" "$postgres_id"; do
        if [[ -n "$container" ]]; then
            if ! docker rm -f -v "$container" >/dev/null; then
                printf 'Failed to remove temporary test container: %s\n' "$container" >&2
                status=1
            else
                printf 'Removed temporary test container: %s\n' "${container:0:12}"
            fi
        fi
    done
    exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
export PATH="$JAVA_HOME/bin:$PATH"
export CMS_TEST_DB_NAME="cms_it_$(openssl rand -hex 8)"
export CMS_TEST_DB_PASSWORD="$(openssl rand -hex 24)"
postgres_id="$(docker run -d --label course.test=integration \
    --tmpfs /var/lib/postgresql/data:rw -p 127.0.0.1::5432 \
    -e POSTGRES_DB="$CMS_TEST_DB_NAME" -e POSTGRES_USER=course_test \
    -e POSTGRES_PASSWORD="$CMS_TEST_DB_PASSWORD" postgres:17-alpine)"
redis_id="$(docker run -d --label course.test=integration \
    --tmpfs /data:rw -p 127.0.0.1::6379 redis:8-alpine \
    redis-server --save '' --appendonly no)"

for attempt in $(seq 1 60); do
    if docker exec "$postgres_id" pg_isready -h 127.0.0.1 -U course_test -d "$CMS_TEST_DB_NAME" >/dev/null 2>&1 \
        && [[ "$(docker exec "$redis_id" redis-cli ping 2>/dev/null)" == PONG ]]; then
        break
    fi
    if [[ "$attempt" == 60 ]]; then
        printf 'Temporary PostgreSQL or Redis did not become ready\n' >&2
        docker logs "$postgres_id" >&2
        docker logs "$redis_id" >&2
        exit 1
    fi
    sleep 1
done

for script in "$backend_dir"/../deploy/postgres/schema/*.sql "$backend_dir"/../deploy/postgres/demo/*.sql; do
    docker exec -i "$postgres_id" psql -X -v ON_ERROR_STOP=1 \
        -U course_test -d "$CMS_TEST_DB_NAME" < "$script" >/dev/null
done
postgres_binding="$(docker port "$postgres_id" 5432/tcp)"
redis_binding="$(docker port "$redis_id" 6379/tcp)"
export CMS_TEST_DB_PORT="${postgres_binding##*:}"
export CMS_TEST_REDIS_PORT="${redis_binding##*:}"
printf 'Initialized temporary PostgreSQL %s on %s and Redis on %s\n' \
    "$CMS_TEST_DB_NAME" "$postgres_binding" "$redis_binding"
mvn -B -ntp -f "$backend_dir/pom.xml" "$@" verify
