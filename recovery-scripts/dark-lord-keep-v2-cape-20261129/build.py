from pathlib import Path,PurePosixPath
import json,zipfile,ast,struct,hashlib,yaml
W=Path('G:/CodexWork/dark-lord-keep-v2-cape-20261129')
archive=W/'Dark-Lord-V2-Clothes-and-Cape-BACKUP-20261129.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
 for f in (W/'backup').rglob('*'):
  if f.is_file():z.write(f,f.relative_to(W/'backup').as_posix())
 for n in ['proxy-pack-before.zip','backend-pack-before.zip','proxy-config-before.toml','inventory-before.txt']:z.write(W/n,n)
 z.writestr('RESTORE-NOTES.txt','Full current V2 before removal: four clothes, display pauldrons, cape, shared atlas, BMSCapes renderer and both live resource packs. Original working armor and updated spears must be preserved when restoring. Do not blindly restore full packs over future updates.')
with zipfile.ZipFile(archive) as z:assert z.testzip() is None
print('PC backup complete',archive,archive.stat().st_size,flush=True)
# Preserve the complete current plugin; add only an owner-view visibility check.
with zipfile.ZipFile(W/'BMSCapes-before.jar') as src,zipfile.ZipFile(W/'BMSCapes-2.8.2-capeview.jar','w',zipfile.ZIP_DEFLATED) as out:
 for i in src.infolist():
  data=src.read(i.filename)
  if i.filename=='net/bms/capes/BMSCapes.class':data=(W/'main-after.class').read_bytes()
  elif i.filename=='plugin.yml':data=data.replace(b'version: 2.8.1-elytra1-torso1',b'version: 2.8.2-capeview')
  out.writestr(i,data)
 out.write(W/'classes/net/bms/capes/CapeOwnerViewGuard.class','net/bms/capes/CapeOwnerViewGuard.class')
fn=next(x for x in ast.parse(Path('G:/CodexWork/dark-lord-restore-investigation-20261129/clean-rollback.py').read_text()).body if isinstance(x,ast.FunctionDef) and x.name=='strip_entries');exec(compile(ast.Module(body=[fn],type_ignores=[]),'strip','exec'))
removed_stems={'dark_metal_helmet_2','dark_metal_chestplate_2','dark_metal_leggings_2','dark_metal_boots_2','dark_lord_pauldrons_2','dark_lord_helmet_2','dark_lord_chestplate_2','dark_lord_leggings_2','dark_lord_boots_2','dark_lord_v2'}
report={}
for label in ['proxy','backend']:
 old=W/(label+'-pack-before.zip');new=W/(label+'-pack-after.zip')
 with zipfile.ZipFile(old) as z:removed={n for n in z.namelist() if '/bms_metals/' in n and PurePosixPath(n).stem in removed_stems}
 strip_entries(old,new,removed)
 with zipfile.ZipFile(old) as a,zipfile.ZipFile(new) as b:
  assert b.testzip() is None
  for n in a.namelist():
   if n not in removed:assert a.read(n)==b.read(n),n
  for n in ['assets/bms_metals/models/item/dark_lord_cape_2.json','assets/bms_metals/models/item/dark_lord_cape_2_held.json','assets/bms_metals/textures/item/fantasy_dark_lord_gray.png']:assert n in b.namelist(),n
 report[label]={'removed':sorted(removed),'sha1':hashlib.sha1(new.read_bytes()).hexdigest(),'bytes':new.stat().st_size}
(W/'pack-validation.json').write_text(json.dumps(report,indent=2))
v2=yaml.safe_load((W/'armor_v2-before.yml').read_text());v2['items']={k:v for k,v in v2['items'].items() if k=='dark_lord_cape_2'};(W/'armor_v2-after.yml').write_text(yaml.safe_dump(v2,sort_keys=False))
eq=yaml.safe_load((W/'equipment-before.yml').read_text());print('equipment root',eq.keys());eq['equipments'].pop('dark_lord_v2',None) if 'equipments' in eq else eq.get('equipment',{}).pop('dark_lord_v2',None)
(W/'equipment-after.yml').write_text(yaml.safe_dump(eq,sort_keys=False))
print('pack removal counts',{k:len(v['removed']) for k,v in report.items()})
