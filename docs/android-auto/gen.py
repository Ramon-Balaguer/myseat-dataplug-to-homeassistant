import math, random
random.seed(7)
def series(base, amp, n=30, noise=0.15): return [base + amp*math.sin(i/4.0) + amp*noise*random.uniform(-1,1) for i in range(n)]
DATA=[("Velocidad","km/h",series(78,10),0,(0,200)),("Revoluciones","rpm",series(2300,400),0,(0,6500)),
      ("Consumo (L/100)","L/100",series(7.2,1.6),1,(0,30)),("Acelerador","%",series(28,12),0,(0,100)),
      ("Refrigerante","°C",[60+i*1.1 for i in range(30)],0,(0,130)),("Batería","V",series(14.1,0.08,noise=.5),1,(11,15)),
      ("Catalizador","°C",[200+i*9 for i in range(30)],0,(0,900)),("Combustible","L",[53.4-i*0.01 for i in range(30)],1,(0,60))]
THEMES={
 "aurora":dict(name="Aurora Glass",bg=["#1B1350","#2A1670","#4A1A7A"],card="rgba(255,255,255,.11)",stroke="rgba(255,255,255,.24)",ring=["#9FF5D8","#C9A7FF","#F5DFA0"],track="rgba(255,255,255,.14)",t2="rgba(255,255,255,.66)",up="#9FF5D8",down="#FF9DB0",series="#D9C6FF",end="#FFF3C4",light=False),
 "neon":dict(name="Neón Velocidad",bg=["#05060D","#0B0820","#160A2B"],card="rgba(10,14,35,.85)",stroke="#20305A",ring=["#FF2BD6"],track="#1B2140",t2="#7F93B5",up="#9FF5D8",down="#FF9DB0",series="#00F0FF",end="#FF2BD6",light=False),
 "cockpit":dict(name="Cockpit Carbono",bg=["#151515","#151515"],card="#202020",stroke="#333",ring=["#FF3B1F"],track="#2A2A2A",t2="#9A9A9A",up="#9FF5D8",down="#FF9DB0",series="#FF3B1F",end="#FFFFFF",light=False),
 "pista":dict(name="Pista Minimal",bg=["#F4F3EF","#F4F3EF"],card="#FFFFFF",stroke="#E4E2DC",ring=["#111111"],track="#E2E0DA",t2="#777",up="#1E9E4A",down="#D9342B",series="#111111",end="#FFD400",light=True),
 "oceano":dict(name="Océano Fluido",bg=["#04364A","#06526E","#0A7D8C","#13A3A0"],card="rgba(3,40,55,.45)",stroke="rgba(184,255,243,.22)",ring=["#B8FFF3"],track="rgba(255,255,255,.18)",t2="#A7DCD5",up="#9FF5D8",down="#FF9DB0",series="#E8FFFB",end="#FFE9A8",light=False)}
def fmt(v,dec): return (f"{v:,.{dec}f}").replace(",","X").replace(".",",").replace("X",".")
def grad(id,cols,x2=".3",y2="1"):
    st="".join(f'<stop offset="{i/(len(cols)-1):.2f}" stop-color="{c}"/>' for i,c in enumerate(cols))
    return f'<linearGradient id="{id}" x1="0" y1="0" x2="{x2}" y2="{y2}">{st}</linearGradient>'
def tile(T,key,i,vals,rng,W=240,H=120):
    lo,hi=rng; v=vals[-1]; f=max(.02,min(1,(v-lo)/(hi-lo)))
    s=14; r=(H-20)/2-s/2; cx=12+r+s/2; cy=H/2; C=2*math.pi*r
    ringcol=f"url(#r{key}{i})" if len(T["ring"])>1 else T["ring"][0]
    d=v-vals[-6]; arr="▲" if d>0 else ("▼" if d<0 else "■"); col=T["up"] if d>0 else (T["down"] if d<0 else T["t2"])
    tx=cx+r+s/2+10; slo,shi=min(vals),max(vals); shi=shi if shi>slo else slo+1
    pts=[(tx+k*(W-10-tx)/(len(vals)-1), H-12-(q-slo)/(shi-slo)*(H*0.38)) for k,q in enumerate(vals)]
    path="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in pts)
    return (f'<svg viewBox="0 0 {W} {H}"><defs>{grad("g"+key+str(i),T["bg"])}'+(grad("r"+key+str(i),T["ring"],"1","0") if len(T["ring"])>1 else "")+'</defs>'
            f'<rect width="{W}" height="{H}" rx="16" fill="url(#g{key}{i})"/><rect width="{W}" height="{H}" rx="16" fill="{T["card"]}" stroke="{T["stroke"]}"/>'
            f'<circle cx="{cx:.1f}" cy="{cy}" r="{r:.1f}" fill="none" stroke="{T["track"]}" stroke-width="{s}"/>'
            f'<circle cx="{cx:.1f}" cy="{cy}" r="{r:.1f}" fill="none" stroke="{ringcol}" stroke-width="{s}" stroke-linecap="round" stroke-dasharray="{C*f:.1f} {C:.1f}" transform="rotate(-90 {cx:.1f} {cy})"/>'
            f'<text x="{tx:.1f}" y="{H*0.4:.1f}" font-size="24" fill="{col}">{arr} {fmt(abs(d),1)}</text>'
            f'<path d="{path}" fill="none" stroke="{T["t2"]}" stroke-width="2"/></svg>')
def detail(T,key):
    vals=DATA[0][2]; W,H=560,330; lo,hi=min(vals)-3,max(vals)+3
    pts=[(16+k*(W-32)/(len(vals)-1), H-34-(q-lo)/(hi-lo)*(H-70)) for k,q in enumerate(vals)]
    path="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in pts)
    grid="".join(f'<line x1="16" x2="{W-60}" y1="{y}" y2="{y}" stroke="{T["track"]}"/>' for y in (50,120,190,260))
    return (f'<svg width="{W}" height="{H}" viewBox="0 0 {W} {H}"><defs>{grad("gd"+key,T["bg"])}</defs><rect width="{W}" height="{H}" rx="18" fill="url(#gd{key})"/>'
            f'<rect width="{W}" height="{H}" rx="18" fill="{T["card"]}" stroke="{T["stroke"]}"/>{grid}'
            f'<path d="{path} L{pts[-1][0]:.1f},{H-34} L16,{H-34} Z" fill="{T["series"]}" opacity=".16"/><path d="{path}" fill="none" stroke="{T["series"]}" stroke-width="3"/>'
            f'<circle cx="{pts[-1][0]:.1f}" cy="{pts[-1][1]:.1f}" r="6" fill="{T["end"]}"/><text x="16" y="{H-10}" fill="{T["t2"]}" font-size="14">21:04:05</text><text x="{W-60}" y="{H-10}" fill="{T["t2"]}" font-size="14" text-anchor="end">21:05:05</text></svg>')
CSS='''*{box-sizing:border-box;margin:0}body{width:1280px;height:720px;background:#000;font-family:"DejaVu Sans",sans-serif;color:#e8eaed;display:flex}
.rail{width:96px;background:#111;display:flex;flex-direction:column;align-items:center;padding:24px 0;gap:30px}.clock{font-size:20px}.ic{width:44px;height:44px;border-radius:50%;background:#202124}.ic.on{background:#8ab4f8}
.main{flex:1;padding:24px 34px;background:#121212}.hdr{display:flex;align-items:center;gap:16px;margin-bottom:16px}.back{font-size:28px;width:40px}.title{font-size:26px;flex:1}
.grid{display:grid;grid-template-columns:repeat(4,1fr);gap:16px}.gi{text-align:center}.gi svg{width:100%;height:auto}.rt{font-size:17px;margin-top:6px}.rx{font-size:14px;color:#9aa0a6;margin-top:2px}
.row{border-bottom:1px solid #2a2a2a;padding:14px 4px}.chip{background:#2d2f31;border-radius:999px;padding:12px 22px;font-size:17px}.chip.pri{background:#8ab4f8;color:#0b1d3a}'''
RAIL='<div class="rail"><div class="clock">9:41</div><div class="ic"></div><div class="ic on"></div><div class="ic"></div><div class="ic"></div></div>'
for key,T in THEMES.items():
    items="".join(f'<div class="gi">{tile(T,key,i,v,rg)}<div class="rt">{n}</div><div class="rx">{fmt(v[-1],dec)} {u}</div></div>' for i,(n,u,v,dec,rg) in enumerate(DATA))
    open(f"minigraficas-{key}.html","w").write(f'<!doctype html><html><head><meta charset="utf-8"><style>{CSS}</style></head><body>{RAIL}<div class="main"><div class="hdr"><div class="back">←</div><div class="title">Último minuto · {T["name"]}</div></div><div class="grid">{items}</div></div></body></html>')
    v=DATA[0][2]
    open(f"detalle-{key}.html","w").write(f'<!doctype html><html><head><meta charset="utf-8"><style>{CSS}.pane{{display:flex;gap:30px}}.left{{flex:1}}</style></head><body>{RAIL}<div class="main"><div class="hdr"><div class="back">←</div><div class="title">Velocidad · {T["name"]}</div></div><div class="pane"><div class="left"><div class="row"><div class="rt">Ahora</div><div class="rx">{fmt(v[-1],0)} km/h</div></div><div class="row"><div class="rt">Último minuto</div><div class="rx">mín {fmt(min(v),0)} · máx {fmt(max(v),0)} km/h</div></div><div style="margin-top:30px;display:flex;gap:14px"><div class="chip pri">1 minuto</div><div class="chip">1 hora</div></div></div>{detail(T,key)}</div></div></body></html>')
print("ok")
