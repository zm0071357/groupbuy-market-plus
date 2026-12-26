#!/usr/bin/env bash
# 只产出本地候选制品，不访问制品仓库，不打包实际配置、数据库、日志或测试报告。
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/verify-contracts.sh
python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from xml.etree import ElementTree as xml
import hashlib,io,subprocess
root=Path('.')
version=xml.parse('pom.xml').getroot().findtext('{*}version')
group=xml.parse('pom.xml').getroot().findtext('{*}groupId')
revision=subprocess.check_output(['git','rev-parse','--short=12','HEAD'],text=True).strip()
out=root/'target'/'release'/('groupbuy-sdk-java-'+version+'.zip')
manifest=[]
with ZipFile(out,'w',ZIP_DEFLATED) as archive:
    def put(name,raw):
        archive.writestr(name,raw)
        manifest.append(hashlib.sha256(raw).hexdigest()+'  '+name)
    def add(name,path):
        put(name,Path(path).read_bytes())
    put('REVISION.txt',(revision+'\n').encode())
    put('使用说明.txt',('团一团 Java SDK '+version+'\n'
            'JDK 17 快速演练：在解压目录运行 java -jar demo/groupbuy-sdk-example-'+version+'.jar --spring.profiles.active=offline\n'
            '构建源码：进入 sources/groupbuy-sdk-java 执行 mvn clean install。首次构建需 Maven 依赖源。\n'
            'repository 为本地 Maven 目录结构。正式 SDK 不依赖 demo。\n'
            '核验：在解压目录执行 sha256sum -c SHA256SUMS。\n'
            '本包未发布到远端，隔离商城实际联调待完成。\n').encode())
    add('README.md','README.md')
    add('CHANGELOG.md','CHANGELOG.md')
    for path in sorted(Path('docs').glob('*.md')):
        add(str(path),path)
    for module in ('java','core','client','server','starter','example'):
        artifact='groupbuy-spring-boot-starter' if module=='starter' else 'groupbuy-sdk-'+module
        folder=root if module=='java' else root/artifact
        label=artifact+'-'+version
        base='repository/'+group.replace('.','/')+'/'+artifact+'/'+version+'/'+label
        if module=='example':
            add('demo/'+label+'.jar',folder/'target'/(label+'.jar'))
            add('demo/README.md',folder/'README.md')
        else:
            add(base+'.pom',folder/'pom.xml')
            if module!='java':
                add(base+'.jar',folder/'target'/(label+'.jar'))
                content=io.BytesIO()
                with ZipFile(content,'w',ZIP_DEFLATED) as src:
                    for kind in ('java','resources'):
                        directory=folder/'src'/'main'/kind
                        for path in sorted(directory.rglob('*')):
                            if path.is_file():src.write(path,str(path.relative_to(directory)))
                put(base+'-sources.jar',content.getvalue())
    for filename in subprocess.check_output(['git','ls-files','--cached','--others','--exclude-standard','--','.'],text=True).splitlines():
        path=Path(filename)
        if 'target' not in path.parts and (path.suffix in ('.java','.md','.xml','.sh','.sql','.yml') or path.name.endswith('.imports')):
            add('sources/groupbuy-sdk-java/'+filename,path)
    for path in sorted(Path('../contracts/groupbuy/v1').rglob('*.json')):
        add('sources/'+str(path.relative_to('..')),path)
    for path in sorted(Path('../docs/superpowers').glob('*/2026-12-26-groupbuy-java-sdk*.md')):
        add('sources/'+str(path.relative_to('..')),path)
    add('sources/docs/developer-tools.md','../docs/developer-tools.md')
    add('sources/groupbuy-ops-web/src/views/portal/verify-notification.mjs','../groupbuy-ops-web/src/views/portal/verify-notification.mjs')
    archive.writestr('SHA256SUMS','\n'.join(manifest)+'\n')
with ZipFile(out) as archive:
    assert archive.testzip() is None
    for line in archive.read('SHA256SUMS').decode().splitlines():
        digest,name=line.split('  ',1)
        assert hashlib.sha256(archive.read(name)).hexdigest()==digest
print('本地候选包',out)
PY
