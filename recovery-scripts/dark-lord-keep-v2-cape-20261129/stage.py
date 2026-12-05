exec(open('G:/CodexWork/dark-lord-keep-v2-cape-20261129/snapshot.py').read().split('manifest={}')[0])
import hashlib,zipfile
f=out/'Dark-Lord-V2-Clothes-and-Cape-BACKUP-20261129.zip'
p.upload_new('/plugins/Not Using',{f.name:f.read_bytes()})
assert hashlib.sha256(p.download('/plugins/Not Using/'+f.name).content).digest()==hashlib.sha256(f.read_bytes()).digest()
print('Server backup uploaded and SHA256 verified',flush=True)
p.upload_new('/plugins/ItemsAdder/output',{'keep-v2-cape-clean.stage':(out/'backend-pack-after.zip').read_bytes()})
assert p.download('/plugins/ItemsAdder/output/keep-v2-cape-clean.stage').content==(out/'backend-pack-after.zip').read_bytes()
p.upload_new('/plugins',{'BMSCapes-2.8.2-capeview.jar.stage':(out/'BMSCapes-2.8.2-capeview.jar').read_bytes()})
assert p.download('/plugins/BMSCapes-2.8.2-capeview.jar.stage').content==(out/'BMSCapes-2.8.2-capeview.jar').read_bytes()
for cmd in json.loads((out/'migration-commands.json').read_text()):p.command(cmd)
p.command('minecraft:data get entity KaiserFahim equipment');p.command('minecraft:data get entity KaiserFahim Inventory')
print('Staged verified files; migrated six V2 clothing copies conditionally',flush=True)
