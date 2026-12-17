#!/bin/sh

MAIN_CLASS=com.sangsang.demo.FieldDefaultApp

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
DEPLOY_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
CONF_DIR="$DEPLOY_DIR/conf"
LIB_DIR="$DEPLOY_DIR/lib"
PID_FILE="$DEPLOY_DIR/app.pid"
SERVER_NAME=$(basename "$DEPLOY_DIR")
LOGS_DIR="/logs/web_app/$SERVER_NAME"

if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVA_EXEC="$JAVA_HOME/bin/java"
else
    JAVA_EXEC=java
fi

JAVA_OPTS="-Djava.net.preferIPv4Stack=true -Dlog.home=$LOGS_DIR"
JAVA_MEM_OPTS="-server -Xms128m -Xmx128m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=$LOGS_DIR/dump.hprof"

is_running() {
    [ -f "$PID_FILE" ] || return 1
    PID=$(cat "$PID_FILE")
    [ -n "$PID" ] && kill -0 "$PID" 2>/dev/null
}

start() {
    if is_running; then
        echo "ERROR: The $SERVER_NAME already started!"
        echo "PID: $PID"
        return 1
    fi

    mkdir -p "$LOGS_DIR"

    PROFILE_OPT=""
    if [ -n "$1" ]; then
        PROFILE_OPT="--spring.profiles.active=$1"
    fi

    echo "Starting the $SERVER_NAME ..."
    nohup "$JAVA_EXEC" $JAVA_OPTS $JAVA_MEM_OPTS \
        -classpath "$CONF_DIR:$LIB_DIR/*" \
        "$MAIN_CLASS" $PROFILE_OPT > /dev/null 2>&1 &
    PID=$!
    echo "$PID" > "$PID_FILE"

    sleep 1
    if kill -0 "$PID" 2>/dev/null; then
        echo "OK!"
        echo "PID: $PID"
        return 0
    fi

    rm -f "$PID_FILE"
    echo "ERROR: The $SERVER_NAME failed to start!"
    return 1
}

stop() {
    if ! is_running; then
        rm -f "$PID_FILE"
        echo "ERROR: The $SERVER_NAME is not running!"
        return 1
    fi

    echo "Stopping the $SERVER_NAME ..."
    kill "$PID"

    COUNT=0
    while kill -0 "$PID" 2>/dev/null && [ "$COUNT" -lt 30 ]; do
        sleep 1
        COUNT=$((COUNT + 1))
    done

    if kill -0 "$PID" 2>/dev/null; then
        kill -9 "$PID"
    fi

    rm -f "$PID_FILE"
    echo "OK!"
}

usage() {
    echo "Usage: $0 {start|stop|restart} [dev|prod|test]"
}

case "$1" in
    start)
        start "$2"
        ;;
    stop)
        stop
        ;;
    restart)
        stop
        sleep 2
        start "$2"
        ;;
    *)
        usage
        exit 2
        ;;
esac
