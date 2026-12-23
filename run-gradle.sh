#!/bin/bash
# Local Android build in this VM: JDK17 + SDK + proxy/IPv6 daemon workarounds.
cd "$(dirname "$0")" || exit 1
source ~/workspace/toolchains/env.sh
export GRADLE_USER_HOME="$PWD/.gradle-home"
# Truststore: JDK cacerts + current egress CA (CA rotates; regenerate when stale)
TS="$PWD/.gradle-home/truststore.jks"
if [ ! -f "$TS" ] || [ /usr/local/share/ca-certificates/hatch-egress-ca.crt -nt "$TS" ]; then
  mkdir -p .gradle-home
  cp "$JAVA_HOME/lib/security/cacerts" "$TS"
  "$JAVA_HOME/bin/keytool" -importcert -noprompt -alias hatch-egress-ca \
    -file /usr/local/share/ca-certificates/hatch-egress-ca.crt \
    -keystore "$TS" -storepass changeit >/dev/null 2>&1 || true
fi
export JAVA_TOOL_OPTIONS="-Djava.net.preferIPv6Addresses=true -Djava.net.preferIPv4Stack=false -Djdk.http.auth.tunneling.disabledSchemes= -Djdk.http.auth.proxying.disabledSchemes= -Djavax.net.ssl.trustStore=$TS -Djavax.net.ssl.trustStorePassword=changeit"
read -r PHOST PPORT PUSER PPASS <<<"$(python3 - <<'PY'
import os, urllib.parse
u = urllib.parse.urlparse(os.environ.get('https_proxy') or os.environ.get('HTTPS_PROXY') or '')
print(u.hostname or '', u.port or '', urllib.parse.unquote(u.username or ''), urllib.parse.unquote(u.password or ''))
PY
)"
ARGS=()
if [ -n "$PHOST" ]; then
  for s in http https; do
    ARGS+=("-D$s.proxyHost=$PHOST" "-D$s.proxyPort=$PPORT" "-D$s.nonProxyHosts=localhost|127.0.0.1|[::1]")
    if [ -n "$PUSER" ]; then ARGS+=("-D$s.proxyUser=$PUSER" "-D$s.proxyPassword=$PPASS"); fi
  done
fi
exec gradle -I ~/workspace/toolchains/proxy.init.gradle "${ARGS[@]}" "$@"
