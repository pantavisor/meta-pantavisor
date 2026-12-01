#!/bin/sh

SOCKET="/run/pv/services/network-manager.sock"

while true; do
    echo "--- Requesting info from network-manager service via $SOCKET ---"
    if [ -S "$SOCKET" ]; then
        # The server answers with the client and role pv-xconnect named.
        curl -s --unix-socket "$SOCKET" http://localhost/info
    else
        echo "Socket $SOCKET not found!"
    fi
    echo -e "\n"
    sleep 5
done
