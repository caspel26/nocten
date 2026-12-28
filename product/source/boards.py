import sys; from shots import run
F=(1920,1080); J=[]
sc=dict(day=('day',dict(biome='Birch Forest')),snow=('snow',dict(place='Snowy Forest')),night=('night',dict(sel=5,place='Lantern Row')),combat=('combat',dict(combat=True,hp=13,effects=[['strength',70],['regen',8]],place='Moss Court')),critical=('combat',dict(combat=True,hp=3,food=5,foodState='full',ghost=6,pulse=.8,effects=[['regen',4]],lore='off',place='Moss Court')),switch=('day',dict(sel=6,sx=31,linesA=0,open=.9)),slot1=('snow',dict(sel=0,place='Snowy Forest')),slot9=('day',dict(sel=8)),server=('night',dict(server=True,hp=17,place='Lantern Row')))
for k,(s,o) in sc.items():
    for h in('arc','thread','crescent'): J.append((f'sc-{k}-{h}',*F,s,dict(o,hud=h),.84))
for l in('inscription','pennant','facet'):
    J+= [(f'lore-compact-{l}',*F,'snow',dict(lore=l),.84),(f'lore-expanded-{l}',*F,'day',dict(lore=l,alt=True),.84),(f'lore-long-{l}',*F,'night',dict(lore=l,sel=1,alt=True),.84),(f'lore-none-{l}',*F,'snow',dict(lore=l,sel=8),.84),(f'lore-combat-{l}',*F,'combat',dict(lore=l,combat=True,hp=13),.84)]
for m in('original','structured'): J.append((f'mode-{m}',*F,'night',dict(mode=m,sel=1),.84))
for n,W,H in(('720',1280,720),('1080',1920,1080),('1440',2560,1440),('21x9',3440,1440)):
    for h in('thread','crescent'): J.append((f'res-{n}-{h}',W,H,'day' if h=='thread' else 'night',dict(hud=h,_full=1),.8))
J+=[('theme-ember',*F,'night',dict(hud='thread',theme='ember'),.84),('theme-tide',*F,'snow',dict(hud='crescent',theme='tide'),.84),('straight-thread',*F,'day',dict(hud='thread',curve=0,sel=3),.84),('straight-crescent',*F,'snow',dict(hud='crescent',curve=0,sel=3),.84),('more-hearts',*F,'combat',dict(hud='crescent',hp=31,max=40,abs=6,hstate='poison',foodState='low',food=9,armorAll=True,lore='off'),.84)]
for k,(s,o) in sc.items(): J.append((f'sc-{k}-knot',*F,s,dict(o,hud='knot'),.84))
for n,W,H in (('720',1280,720),('1080',1920,1080),('1440',2560,1440),('21x9',3440,1440)): J.append((f'res-{n}-knot',W,H,'snow',dict(hud='knot',_full=1),.8))
J+=[(f'knot-{n}',*F,s,dict(o,hud='knot'),.84) for n,s,o in (('expanded','day',dict(alt=True)),('long','night',dict(sel=1,alt=True)),('straight','snow',dict(curve=0,sel=3)),('ember','night',dict(theme='ember')),('stress','combat',dict(hp=31,max=40,abs=6,hstate='poison',foodState='low',food=9,armorAll=True,sel=8,server=True)),('facet','day',dict(lore='facet',alt=True)),('empty','snow',dict(sel=2)))]
if __name__=='__main__':
    f=sys.argv[1:] ; run([j for j in J if not f or any(j[0].startswith(x) for x in f)],'site/img')
