exec(open('G:/CodexWork/dark-lord-keep-v2-cape-20261129/snapshot.py').read().split('manifest={}')[0])
from pathlib import PurePosixPath
root='/plugins/ItemsAdder/contents/bms_metals/';configs=root+'configs/'
for n in ['armor_v2','equipment']:assert p.read(configs+n+'.yml')==(out/(n+'-before.yml')).read_bytes(),n
assert p.download('/plugins/BMSCapes-2.8.1.jar').content==(out/'BMSCapes-before.jar').read_bytes()
# Verify preserved appearance/stat definitions have not changed since snapshot.
assert p.read(configs+'armor.yml')==(out/'armor-before.yml').read_bytes()
for n in ['armor_v2','equipment']:p.write(configs+n+'.yml',(out/(n+'-after.yml')).read_bytes())
manifest=json.loads((out/'backup-manifest.json').read_text());removed=[]
for remote,local in manifest.items():
 stem=PurePosixPath(remote).stem
 if '/resourcepack/' in remote and (stem in {'dark_metal_helmet_2','dark_metal_chestplate_2','dark_metal_leggings_2','dark_metal_boots_2','dark_lord_pauldrons_2','dark_lord_helmet_2','dark_lord_chestplate_2','dark_lord_leggings_2','dark_lord_boots_2'} or '/armor/dark_lord_v2/' in remote):
  assert p.read(remote)==pathlib.Path(local).read_bytes();removed.append(remote)
p.call('POST','/files/delete',json={'root':root+'resourcepack','files':[n.split('/resourcepack/',1)[1] for n in removed]})
(out/'removed-source-paths.json').write_text(json.dumps(removed,indent=2))
def rename(fr,to):p.call('PUT','/files/rename',json={'root':'/','files':[{'from':fr.lstrip('/'),'to':to.lstrip('/')}]})
rename('/plugins/ItemsAdder/output/generated.zip','/plugins/Not Using/generated-before-keep-v2-cape-20261129.zip')
rename('/plugins/ItemsAdder/output/keep-v2-cape-clean.stage','/plugins/ItemsAdder/output/generated.zip')
rename('/plugins/BMSCapes-2.8.1.jar','/plugins/Not Using/BMSCapes-before-keep-v2-cape-20261129.jar.disabled')
rename('/plugins/BMSCapes-2.8.2-capeview.jar.stage','/plugins/BMSCapes-2.8.2-capeview.jar')
print('Retired',len(removed),'V2 clothing source assets. Cape assets and original armor retained.',flush=True)
p.command('minecraft:save-all flush');p.command('minecraft:stop')
print('Backend graceful restart requested',flush=True)
