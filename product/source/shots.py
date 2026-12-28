import json,sys,base64,subprocess,time,os
from playwright.sync_api import sync_playwright
def run(jobs,outdir):
    os.makedirs(outdir,exist_ok=True)
    srv=subprocess.Popen(['python3','-m','http.server','8123','-d','/home/claude/work'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL);time.sleep(.6)
    try:
        with sync_playwright() as p:
            b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']);pg=b.new_page();pg.on('console',lambda m:print('console',m.text));pg.on('pageerror',lambda e:print('ERR',e))
            pg.goto('http://localhost:8123/site/harness.html');pg.evaluate('ready')
            for n,W,H,s,o,*r in jobs:
                d=pg.evaluate('([a,b,c,d,q,r])=>shot(a,b,c,d,q,r)',[W,H,s,o,r[0] if r else .9,r[1] if len(r)>1 else None]);open(f'{outdir}/{n}.webp','wb').write(base64.b64decode(d.split(',')[1]))
            b.close()
    finally: srv.kill()
if __name__=='__main__':
    B='Birch Forest'
    J=[('a',1920,1080,'day',dict(hud='thread',lore='pennant',biome=B)),('b',1920,1080,'snow',dict(hud='crescent',lore='pennant',sel=1,alt=True)),('c',1920,1080,'combat',dict(hud='crescent',lore='pennant',combat=True,hp=5,effects=[['strength',70],['regen',8]])),('d',1920,1080,'night',dict(hud='crescent',lore='facet',sel=1,alt=True)),('e',1920,1080,'snow',dict(hud='thread',lore='inscription')),('f',1920,1080,'snow',dict(hud='thread',lore='facet',mode='structured',server=True)),('g',1920,1080,'day',dict(hud='crescent',lore='pennant',sel=8,abs=8,server=True)),('h',1920,1080,'combat',dict(hud='thread',lore='pennant',sel=0,alt=True,mode='original'))]
    run(J,'out/t')
    from PIL import Image
    for j in J: Image.open(f'out/t/{j[0]}.webp').convert('RGB').save(f'out/t/{j[0]}.png')
