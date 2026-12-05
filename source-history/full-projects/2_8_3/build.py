"""Build BMSCapes with JDK 25 and locally supplied Paper/ItemsAdder jars.

Python 3 standard library only. Compile dependencies stay in build/deps and are
not included in the plugin. The two Mojang library downloads are SHA-1 checked.
"""
from pathlib import Path
import argparse
import hashlib
import json
import os
import subprocess
import urllib.request
import zipfile

ROOT=Path(__file__).resolve().parent
parser=argparse.ArgumentParser()
parser.add_argument('--paper-jar',required=True,type=Path)
parser.add_argument('--itemsadder-jar',required=True,type=Path)
parser.add_argument('--packetevents-jar',required=True,type=Path)
parser.add_argument('--java-home',required=True,type=Path)
parser.add_argument('--deps-dir',type=Path,default=ROOT/'deps',help='Optional reusable compiler dependency cache')
args=parser.parse_args()
build=ROOT/'build';deps=args.deps_dir;classes=build/'classes';testclasses=build/'test-classes'
for p in [deps,classes,testclasses]:p.mkdir(parents=True,exist_ok=True)
with zipfile.ZipFile(args.paper_jar) as z:
    for name in z.namelist():
        if name.startswith('META-INF/libraries/') and name.endswith('.jar'):
            (deps/Path(name).name).write_bytes(z.read(name))
for path,sha in [
    ('org/joml/joml/1.10.8/joml-1.10.8.jar','fc0a71dad90a2cf41d82a76156a0e700af8e4f8d'),
    ('com/google/guava/guava/33.6.0-jre/guava-33.6.0-jre.jar','c376b13067cc99a5774403530953f7b05a91e218'),
]:
    file=deps/Path(path).name
    if not file.exists():file.write_bytes(urllib.request.urlopen('https://libraries.minecraft.net/'+path,timeout=30).read())
    assert hashlib.sha1(file.read_bytes()).hexdigest()==sha,file
cp=os.pathsep.join([str(p.resolve()) for p in deps.glob('*.jar')]+[str(args.itemsadder_jar.resolve()),str(args.packetevents_jar.resolve())])
suffix='.exe' if os.name=='nt' else ''
javac=args.java_home/'bin'/('javac'+suffix);java=args.java_home/'bin'/('java'+suffix)

def run(arguments):
    result=subprocess.run([str(x) for x in arguments],capture_output=True,text=True,encoding='utf-8',errors='replace')
    print(result.stdout,end='');print(result.stderr,end='')
    if result.returncode:raise SystemExit(result.returncode)
    return result.stdout+result.stderr

main=[p for p in (ROOT/'src/main/java').rglob('*.java')]
tests=[p for p in (ROOT/'src/test/java').rglob('*.java')]
run([javac,'--release','25','-encoding','UTF-8','-classpath',cp,'-d',classes,*main])
testcp=str(classes.resolve())+os.pathsep+cp
run([javac,'--release','25','-encoding','UTF-8','-classpath',testcp,'-d',testclasses,*tests])
results=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.CapeLogicTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.WardrobeLogicTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.BackLogicTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.WingPoseTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.BackFacingTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.InventoryVisualLogicTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.BackPoseTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.BackTransportTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.CosmeticsConfigMigrationTest',ROOT/'src/main/resources/cosmetics.yml',ROOT/'src/test/resources/legacy_cosmetics.yml'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.AttachmentPassengersTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.TorsoPoseTest'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.MetalCapePoseTest',ROOT/'src/test/resources/metal_cape_vertices.csv'])
results+=run([java,'-classpath',str(testclasses.resolve())+os.pathsep+testcp,'net.bms.capes.MetalCapeMotionTest',ROOT/'src/test/resources/metal_cape_vertices.csv'])
(build/'test-results.txt').write_text(results,encoding='utf-8')
jar=build/'BMSCapes-2.8.3.jar'
with zipfile.ZipFile(jar,'w',zipfile.ZIP_DEFLATED) as z:
    owners={p.relative_to(ROOT/'src/main/java').with_suffix('').as_posix() for p in main}
    for root in [classes,ROOT/'src/main/resources']:
        for p in sorted(root.rglob('*')):
            if p.is_file():
                name=p.relative_to(root).as_posix()
                if root==classes and name.endswith('.class') and name.split('$',1)[0].removesuffix('.class') not in owners:continue
                z.writestr(name,p.read_bytes())
with zipfile.ZipFile(jar) as z:assert z.testzip() is None
report={'java_home':str(args.java_home),'paper_jar':str(args.paper_jar),
        'itemsadder_jar':str(args.itemsadder_jar),'packetevents_jar':str(args.packetevents_jar),'compile_ok':True,'pure_java_tests':results.strip(),
        'jar':jar.name,'sha256':hashlib.sha256(jar.read_bytes()).hexdigest(),
        'live_server_tested':False,'classes':[p.relative_to(classes).as_posix() for p in classes.rglob('*.class')]}
(build/'BUILD_REPORT.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
print('Plugin:',jar)
