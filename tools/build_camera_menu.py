"""Compile the Blockbench camera-menu manifest into fonts and editable example YAMLs.

Run from the project root: py -3 -B tools/build_camera_menu.py
Artwork lives in design/camera-menu/camera-menu.bbmodel. This tool never redraws it.
"""
from pathlib import Path
import json
import yaml

class MenuDumper(yaml.SafeDumper):
    def ignore_aliases(self, data):
        return True

ROOT=Path(__file__).resolve().parents[1]
manifest=json.loads((ROOT/'design/camera-menu/manifest.json').read_text(encoding='utf-8'))
art={a['id']:a for a in manifest['assets']}
providers=[]
for a in art.values():
    providers.append(dict(type='bitmap',file='dialogmenu_dialogue:camera/'+a['id']+'.png',height=a['rows']*9,ascent=7,chars=[chr(a['glyph'])]))
(ROOT/'resourcepack/assets/dialogmenu_dialogue/font/camera.json').write_text(json.dumps(dict(providers=providers),ensure_ascii=True,separators=(',',':'))+'\n',encoding='utf-8')
materials=['oak','spruce','birch','jungle','acacia','dark_oak','mangrove','cherry','quartz','yellow','crimson','warped']
parts=['roof','main','secondary','accent','flag']
variables=dict(material=['spruce']+[m for m in materials if m!='spruce'],saved=['spruce']+[m for m in materials if m!='spruce'],part=['main','roof','secondary','accent','flag'],scope=['current','all'],status=['preview','applied','discarded','reset','next'],roll=['pending','picked'])

def element(name,actions=None,when=None):
    a=art[name]
    v=dict(Type='sprite',Position=a['position'],Width=a['width'],Rows=a['rows'],Font='dialogmenu_dialogue:camera',Glyph=chr(a['glyph']),Advance=a['advance'])
    if actions:v['Actions']=actions
    if when:v['VisibleWhen']=when
    return v
def copy_choice(source,target):
    # Literal enum assignments remain validated; the branch copies only the matching value.
    return [dict(condition=source+'='+m,actions=['set: '+target+'='+m]) for m in materials]
def page(name):
    e={}
    for y in range(4):
        for x in range(2):e[f'background_{y}_{x}']=element(f'{name}_{y}_{x}')
    e['close']=element('close',['close'])
    for tab in ['info','upgrade','appearance']:e['tab_'+tab]=element('tab_'+tab+('_selected' if tab==name else ''),['page: '+('main' if tab=='appearance' else tab)])
    reset=['set: material=spruce','set: part=main','set: scope=current','set: status=reset','refresh']
    e['reset']=element('reset',reset)
    e['discard']=element('discard',copy_choice('saved','material')+['set: status=discarded','refresh'])
    e['apply']=element('apply',copy_choice('material','saved')+['set: status=applied','refresh'])
    e['back']=element('back',['page: info'])
    e['travel']=element('travel',['message: 演示按钮：可在 YAML 中绑定你的传送指令。','close'])
    e['next']=element('next',['set: status=next','page: info'])
    if name=='appearance':
        for i,scope in enumerate(['current','all']):
            actions=['set: scope='+scope,'set: status=preview','refresh']
            e[f'scope_{i}']=element(f'scope_{i}_0',actions)
            e[f'scope_{i}_selected']=element(f'scope_{i}_1',actions,'scope='+scope)
        for i,part in enumerate(parts):
            actions=['set: part='+part,'set: status=preview','refresh']
            e[f'part_{i}']=element(f'part_{i}_0',actions)
            e[f'part_{i}_selected']=element(f'part_{i}_1',actions,'part='+part)
            e[f'part_title_{i}']=element(f'part_title_{i}',when='part='+part)
        # Existing chance options + return choose one value, including when it was already selected.
        random=['set: roll=pending','set: status=preview']
        for i,m in enumerate(materials[:-1]):
            random += [f'set: roll=picked <chance:{1/(len(materials)-i):.8f}>',dict(condition='roll=picked',actions=[f'set: material={m}','refresh','return'])]
        random += ['set: material=warped','refresh']
        e['random']=element('random',random)
        for i,m in enumerate(materials):
            actions=['set: material='+m,'set: status=preview','refresh']
            e[f'material_{i}']=element(f'material_{i}_0',actions)
            e[f'material_{i}_selected']=element(f'material_{i}_1',actions,'material='+m)
            for col in range(2):e[f'detail_{i}_{col}']=element(f'detail_{i}_{col}',when='material='+m)
    for status in variables['status']:
        for col in range(2):e[f'footer_{status}_{col}']=element(f'footer_{status}_{col}',when='status='+status)
    assert len(e)<=128
    return dict(Title={'appearance':'建筑小屋 · 外观','info':'建筑小屋 · 信息','upgrade':'建筑小屋 · 升级'}[name],Elements=e)

for route in [False,True]:
    camera=dict(Mode='path',Relative=True,Duration=28,Loop=True,Points=[[12,6,0,90,25],[0,7,12,180,30],[-12,6,0,270,25],[0,7,-12,360,30]]) if route else dict(Mode='orbit',Relative=True,Duration=28,Loop=True,Center=[0,0,0],Radius=12,Height=6,StartAngle=0)
    doc=dict(MenuType='dialog',Version=1,Type='canvas',DefaultPage='main',Camera=camera,Skin='stone',Canvas=dict(Width=552,Rows=32,Background='none',HideFocusOutline=True),Variables=variables,Pages=dict(main=page('appearance'),info=page('info'),upgrade=page('upgrade')))
    target=ROOT/('src/main/resources/catalog/menus/demo-camera'+('-path' if route else '')+'.yml')
    text=yaml.dump(doc,Dumper=MenuDumper,allow_unicode=True,sort_keys=False,width=110)
    text=text.replace('MenuType: dialog\n','MenuType: dialog\n# Blockbench GUI / automatic camera example. GUI state lasts only for this menu session.\n# Replace example actions with commands from your building plugin; no building backend is included.\n',1)
    target.write_text(text,encoding='utf-8',newline='\n')
print('Compiled approved camera-menu font and both example menus.')
