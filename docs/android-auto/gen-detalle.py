import math, random
random.seed(11)
vals=[62+18*math.sin(i/6)+6*math.sin(i/2.3)+random.uniform(-2,2) for i in range(60)]
def fmt(v): return str(round(v))
T=dict(bg=["#05060D","#0B0820","#160A2B"],card="rgba(10,14,35,.85)",stroke="#20305A",series="#00F0FF",end="#FF2BD6",t2="#7F93B5",grid="#1B2140")
def chart(W,H,big):
    lo,hi=min(vals)-4,max(vals)+4; pl,pr,pt,pb=24,24,big*1.9+20,44
    pts=[(pl+i*(W-pl-pr)/(len(vals)-1), H-pb-(v-lo)/(hi-lo)*(H-pt-pb)) for i,v in enumerate(vals)]
    path="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in pts)
    grid="".join(f'<line x1="{pl}" x2="{W-pr}" y1="{y:.0f}" y2="{y:.0f}" stroke="{T["grid"]}"/>' for y in [pt+(H-pt-pb)*k/3 for k in range(4)])
    return f'''<svg viewBox="0 0 {W} {H}" width="100%" height="100%"><defs><linearGradient id="bg" x1="0" y1="0" x2=".3" y2="1"><stop offset="0" stop-color="{T["bg"][0]}"/><stop offset=".5" stop-color="{T["bg"][1]}"/><stop offset="1" stop-color="{T["bg"][2]}"/></linearGradient>
<linearGradient id="ar" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{T["series"]}" stop-opacity=".35"/><stop offset="1" stop-color="{T["series"]}" stop-opacity="0"/></linearGradient></defs>
<rect width="{W}" height="{H}" rx="20" fill="url(#bg)"/><rect width="{W}" height="{H}" rx="20" fill="{T["card"]}" stroke="{T["stroke"]}"/>{grid}
<path d="{path} L{pts[-1][0]:.1f},{H-pb} L{pl},{H-pb} Z" fill="url(#ar)"/><path d="{path}" fill="none" stroke="{T["series"]}" stroke-width="4" stroke-linejoin="round" style="filter:drop-shadow(0 0 6px {T["series"]})"/>
<circle cx="{pts[-1][0]:.1f}" cy="{pts[-1][1]:.1f}" r="9" fill="{T["end"]}"/>
<text x="{pl}" y="{big+14}" font-size="{big}" font-weight="700" font-style="italic" fill="#fff" style="filter:drop-shadow(0 0 10px {T["series"]})">{fmt(vals[-1])}<tspan font-size="{big*0.38:.0f}" font-style="normal" fill="{T["series"]}"> km/h</tspan></text>
<text x="{W-pr}" y="{big*0.55:.0f}" font-size="{big*0.3:.0f}" fill="{T["t2"]}" text-anchor="end">máx {fmt(max(vals))}</text>
<text x="{W-pr}" y="{big*0.55+big*0.4:.0f}" font-size="{big*0.3:.0f}" fill="{T["t2"]}" text-anchor="end">mín {fmt(min(vals))}</text>
<text x="{pl}" y="{H-14}" font-size="20" fill="{T["t2"]}">hace 1 min</text><text x="{W-pr}" y="{H-14}" font-size="20" fill="{T["t2"]}" text-anchor="end">ahora</text></svg>'''
CSS='''*{box-sizing:border-box;margin:0}body{width:1280px;height:720px;background:#000;font-family:"DejaVu Sans",sans-serif;color:#e8eaed;display:flex}
.rail{width:96px;background:#111;display:flex;flex-direction:column;align-items:center;padding:24px 0;gap:30px}.clock{font-size:20px}.ic{width:44px;height:44px;border-radius:50%;background:#202124}.ic.on{background:#8ab4f8}
.main{flex:1;padding:22px 28px;background:#121212;display:flex;flex-direction:column}.hdr{display:flex;align-items:center;gap:16px;margin-bottom:14px}.back{font-size:28px;width:40px}.title{font-size:26px;flex:1}
.pane{flex:1;display:flex;gap:24px}.left{width:300px;display:flex;flex-direction:column}.right{flex:1}
.row{border-bottom:1px solid #2a2a2a;padding:14px 4px}.rt{font-size:20px}.rx{font-size:16px;color:#9aa0a6;margin-top:3px}
.chip{background:#2d2f31;border-radius:999px;padding:14px 0;font-size:18px;text-align:center;margin-top:12px}.chip.pri{background:#8ab4f8;color:#0b1d3a}
.lbl{position:absolute;font-size:13px;color:#fbbc04;border:1px dashed #fbbc04;padding:2px 6px;border-radius:4px;background:#000c}'''
RAIL='<div class="rail"><div class="clock">9:41</div><div class="ic"></div><div class="ic on"></div><div class="ic"></div><div class="ic"></div></div>'
def page(name, left, right, note=""):
    return f'<!doctype html><html><head><meta charset="utf-8"><style>{CSS}</style></head><body>{RAIL}<div class="main"><div class="hdr"><div class="back">←</div><div class="title">{name}</div></div><div class="pane"><div class="left">{left}</div><div class="right">{right}</div></div>{note}</div></body></html>'
# ahora (actual)
small=chart(720,400,40)
now_left='<div class="row"><div class="rt">Ahora</div><div class="rx">85 km/h</div></div><div class="row"><div class="rt">Último minuto</div><div class="rx">mín 41 · máx 86 km/h</div></div><div class="chip pri">1 minuto</div><div class="chip">1 hora</div>'
open("detalle-antes.html","w").write(page("Velocidad · ahora",now_left,f'<div style="width:62%;margin:40px auto">{small}</div>'))
# propuesta: gráfica llena la zona de imagen, número en esquina
prop_left='<div class="row"><div class="rt">Velocidad</div><div class="rx">toca para cambiar el periodo</div></div><div class="chip pri">1 minuto</div><div class="chip">1 hora</div>'
open("detalle-propuesta.html","w").write(page("Velocidad",prop_left,f'<div style="width:100%;height:100%">{chart(820,560,96)}</div>'))
print("ok")
