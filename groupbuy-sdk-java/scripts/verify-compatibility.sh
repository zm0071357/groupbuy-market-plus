#!/usr/bin/env bash
# Maven 在 JDK 17 下运行，独立 JVM 消费已安装的同一份 JAR。
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:?请指定 JDK 17 的 JAVA_HOME}"
: "${JAVA8_HOME:?请指定 JDK 8 的 JAVA8_HOME}"
"$JAVA_HOME/bin/java" -version 2>&1 | grep -q 'version "17\.'
"$JAVA8_HOME/bin/java" -version 2>&1 | grep -q 'version "1\.8\.'
mkdir -p target/compatibility
for row in java-client:2.7.18:8 java-client:2.7.18:17 boot27:2.7.18:8 boot27:2.7.12:17 boot34:3.4.3:17; do
    IFS=: read -r module boot level <<< "$row"
    jvm="$JAVA_HOME/bin/java"
    if [[ "$level" == 8 ]]; then jvm="$JAVA8_HOME/bin/java"; fi
    report="target/compatibility/$module-jdk$level"
    mkdir -p "$report"
    echo "验证 $module，JDK $level，Boot 依赖管理 $boot"
    mvn "$@" -f "compatibility/$module/pom.xml" test "-Djvm=$jvm" "-Dboot.version=$boot" > "$report/build.log" 2>&1 || {
        tail -n 30 "$report/build.log"
        exit 1
    }
    cp "compatibility/$module/target/surefire-reports/TEST-groupbuy.compat.ConsumerTest.xml" "$report/result.xml"
    python3 - "$report/result.xml" "$level" <<'PY'
from xml.etree import ElementTree as xml
import sys
suite=xml.parse(sys.argv[1]).getroot()
props={p.get("name"):p.get("value") for p in suite.findall("./properties/property")}
version=props["java.version"]
expected="1.8." if sys.argv[2]=="8" else "17."
if not version.startswith(expected) or int(suite.get("tests"))<1 or any(int(suite.get(k)) for k in ("errors","failures","skipped")):
    sys.exit("消费工程未在目标 JVM 上完整通过")
print("消费测试通过，Java "+version)
PY
done
