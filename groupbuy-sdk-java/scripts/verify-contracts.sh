#!/usr/bin/env bash
# 在工作区运行，检查协议内容、实际执行过的报告和可交付制品。不请求远程服务。
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
from hashlib import sha256
from zipfile import ZipFile
from xml.etree import ElementTree as xml
import json, sys

def require(valid, message):
    if not valid:
        sys.exit("检查未通过 " + message)

root = Path("../contracts/groupbuy/v1")
manifest = json.loads((root/"manifest.json").read_text(encoding="utf-8"))
require(manifest["version"] == "v1", "协议版本")
files = {row["file"]:row["sha256"] for row in manifest["files"]}
require(len(files) == len(manifest["files"]), "清单包含重复文件")
require(set(files) == {p.relative_to(root).as_posix() for p in root.rglob("*.json") if p.name != "manifest.json"},
        "协议目录与清单不同步")
caps, events = set(), set()
for name, digest in files.items():
    raw = (root/name).read_bytes()
    require(sha256(raw).hexdigest() == digest, name+" 摘要不一致")
    if name == "paths.json":
        continue
    item = json.loads(raw)
    caps.add(item["id"])
    require({"method","path","request","response","status","failure"}.issubset(item), name+" 字段不完整")
    if name.startswith("notify/"):
        require(json.loads(item["raw"]) == item["request"] and item["response"] == "success", name)
        events.add(item["request"]["type"])
require(caps == {"C%02d"%i for i in range(1,13)} | {"S%02d"%i for i in range(1,7)}, "能力覆盖")
require(events == {"TEAM_COMPLETED","TEAM_TIMEOUT","ORDER_CLOSE_REQUIRED"}, "交易事件")
checks = {
    "sdk-client":["TrialClientTest","TransportPolicyTest","OrderLifecycleTest","AfterSaleAndTeamTest","WorkspaceClientTest"],
    "sdk-server":["ProviderContractTest","MallIsolationTest","NotificationDispatcherTest","SimulationTest"],
    "spring-boot-starter":["ReceiverMvcTest","StarterContextTest"],
    "sdk-example":["FirstTeamTest","ReceiptRecoveryTest","RefundAndVirtualTeamTest","TestOnlyReceiverTest"]
}
total=0
for module, names in checks.items():
    directory = Path("groupbuy-"+module)/"target"/"surefire-reports"
    for name in names:
        matches=list(directory.glob("TEST-*."+name+".xml"))
        require(len(matches)==1,"缺少测试报告 "+name)
        suite=xml.parse(matches[0]).getroot()
        require(int(suite.get("tests",0))>0 and all(int(suite.get(k,0))==0 for k in ["skipped","errors","failures"]),name)
        total += int(suite.get("tests"))
release=Path("target/release")
release.mkdir(parents=True,exist_ok=True)
for module in ["sdk-core","sdk-client","sdk-server","spring-boot-starter"]:
    project = Path("groupbuy-"+module)
    version=xml.parse("pom.xml").getroot().findtext("{*}version")
    jar = project/"target"/(project.name+"-"+version+".jar")
    require(jar.is_file(),"缺少制品 "+str(jar))
    pom=xml.parse(project/"pom.xml").getroot()
    for dep in pom.findall("./{*}dependencies/{*}dependency"):
        artifact=dep.findtext("{*}artifactId")
        if dep.findtext("{*}scope")=="test": continue
        require(not artifact.startswith(("groupbuy-core","groupbuy-ops","groupbuy-sdk-example","mysql","h2","redis","amqp","spring-jdbc")),artifact)
    with ZipFile(jar) as z:
        require(z.testzip() is None,str(jar))
        for path in z.namelist():
            require(not path.startswith(("contracts/","BOOT-INF/","groupbuy/sdk/example","groupbuy/market/","groupbuy/ops/")),path)
            if path.endswith(".class"): require(int.from_bytes(z.read(path)[6:8],"big")<=52, path+" 不是 Java 8 字节码")
        if module=="spring-boot-starter":
            require("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports" in z.namelist(),"自动装配元数据")
    print(sha256(jar.read_bytes()).hexdigest(), jar.name)
print("检查通过，协议样本 %d 项，目标测试 %d 项，公共构件 4 个"%(len(files)-1,total))
PY
