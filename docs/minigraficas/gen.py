import math, random
random.seed(4)
def series(base, amp, n=30, noise=0.15):
    return [base + amp*math.sin(i/4.0) + amp*noise*random.uniform(-1,1) for i in range(n)]
DATA=[("Velocidad","km/h",series(78,10),0),("Revoluciones","rpm",series(2300,400),0),
      ("Consumo","L/100",series(7.2,1.6),1),("Acelerador","%",series(28,12),0),
      ("Refrigerante","°C",[60+i*1.1 for i in range(30)],0),("Batería","V",series(14.1,0.08,noise=.5),1)]
ACC="#c9a7ff"; ACC2="#9ff5d8"; GOLD="#f5dfa0"; TXT="rgba(255,255,255,.92)"; TXT2="rgba(255,255,255,.62)"
def fmt(v,dec): return (f"{v:,.{dec}f}").replace(",","X").replace(".",",").replace("X",".")
def pts(vals,w,h,pad=6):
    lo,hi=min(vals),max(vals); hi=hi if hi>lo else lo+1
    return [(pad+i*(w-2*pad)/(len(vals)-1), h-pad-(v-lo)/(hi-lo)*(h-2*pad)) for i,v in enumerate(vals)],lo,hi
def d1(vals,w,h):  # línea con área
    p,_,_=pts(vals,w,h); line="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in p)
    return f'<defs><linearGradient id="a{w}{h}" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="{ACC}" stop-opacity=".55"/><stop offset="1" stop-color="{ACC}" stop-opacity="0"/></linearGradient></defs><path d="{line} L{p[-1][0]:.1f},{h} L{p[0][0]:.1f},{h} Z" fill="url(#a{w}{h})"/><path d="{line}" fill="none" stroke="{ACC}" stroke-width="2.4" stroke-linejoin="round"/><circle cx="{p[-1][0]:.1f}" cy="{p[-1][1]:.1f}" r="4.5" fill="{GOLD}"/>'
def d2(vals,w,h):  # barras
    lo,hi=min(vals),max(vals); hi=hi if hi>lo else lo+1; n=len(vals); bw=(w-12)/n
    out=""
    for i,v in enumerate(vals):
        bh=6+(v-lo)/(hi-lo)*(h-14); x=6+i*bw
        col=GOLD if i==n-1 else ACC
        op=1 if i==n-1 else .35+.6*i/n
        out+=f'<rect x="{x+1:.1f}" y="{h-bh:.1f}" width="{bw-2:.1f}" height="{bh:.1f}" rx="2" fill="{col}" opacity="{op:.2f}"/>'
    return out
def d3(vals,w,h):  # banda mín-máx
    p,lo,hi=pts(vals,w,h,pad=10); line="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in p)
    ytop=min(y for _,y in p); ybot=max(y for _,y in p)
    return (f'<rect x="6" y="{ytop:.1f}" width="{w-12}" height="{ybot-ytop:.1f}" fill="{ACC2}" opacity=".12" rx="4"/>'
            f'<line x1="6" x2="{w-6}" y1="{ytop:.1f}" y2="{ytop:.1f}" stroke="{ACC2}" stroke-dasharray="3 4" opacity=".7"/>'
            f'<line x1="6" x2="{w-6}" y1="{ybot:.1f}" y2="{ybot:.1f}" stroke="{ACC2}" stroke-dasharray="3 4" opacity=".7"/>'
            f'<path d="{line}" fill="none" stroke="#fff" stroke-width="2" stroke-linejoin="round"/>'
            f'<circle cx="{p[-1][0]:.1f}" cy="{p[-1][1]:.1f}" r="4" fill="{ACC2}"/>')
def d4(vals,w,h,lo_hi):  # anillo + tendencia
    lo,hi=lo_hi; v=vals[-1]; f=(v-lo)/(hi-lo) if hi>lo else .5; f=max(.03,min(1,f))
    r=min(w,h)/2-8; cx=r+8; cy=h/2; c=2*math.pi*r
    trend=vals[-1]-vals[-6]; arrow="▲" if trend>0 else "▼"; col=ACC2 if trend>0 else "#ff9db0"
    p,_,_=pts(vals[-15:],w-cx-r-14,h*0.45,pad=2); off_x=cx+r+10; off_y=h*0.5
    spark="M"+" L".join(f"{x+off_x:.1f},{y+off_y:.1f}" for x,y in p)
    return (f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="rgba(255,255,255,.14)" stroke-width="7"/>'
            f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="none" stroke="{ACC}" stroke-width="7" stroke-linecap="round" stroke-dasharray="{c*f:.1f} {c:.1f}" transform="rotate(-90 {cx} {cy})"/>'
            f'<text x="{off_x}" y="{h*0.36:.1f}" font-size="15" fill="{col}">{arrow} {fmt(abs(trend),1)}</text>'
            f'<path d="{spark}" fill="none" stroke="{TXT2}" stroke-width="1.6"/>')
def d5(vals,w,h):  # tira de calor / LED
    lo,hi=min(vals),max(vals); hi=hi if hi>lo else lo+1; n=len(vals); bw=(w-12)/n
    def heat(t):
        stops=[(0,(159,245,216)),(.5,(201,167,255)),(1,(245,180,120))]
        for (a,ca),(b,cb) in zip(stops,stops[1:]):
            if t<=b:
                k=(t-a)/(b-a); return "rgb(%d,%d,%d)"%tuple(int(ca[j]+(cb[j]-ca[j])*k) for j in range(3))
        return "rgb(245,180,120)"
    out=""
    for i,v in enumerate(vals):
        t=(v-lo)/(hi-lo); x=6+i*bw
        out+=f'<rect x="{x+1:.1f}" y="{h*0.35:.1f}" width="{bw-2:.1f}" height="{h*0.42:.1f}" rx="2.5" fill="{heat(t)}" opacity="{.45+.55*i/n:.2f}"/>'
    out+=f'<text x="6" y="{h*0.27:.1f}" font-size="11" fill="{TXT2}">frío</text><text x="{w-6}" y="{h*0.27:.1f}" font-size="11" fill="{TXT2}" text-anchor="end">alto</text>'
    return out
DESIGNS=[("1","Línea con área",lambda v,w,h,lh:d1(v,w,h),"Lo clásico: tendencia clara, el punto dorado marca el valor actual."),
         ("2","Barras por segundo",lambda v,w,h,lh:d2(v,w,h),"Cada barra es un instante; la última resaltada. Muy legible de reojo."),
         ("3","Banda mín–máx",lambda v,w,h,lh:d3(v,w,h),"Línea sobre la franja entre el mínimo y el máximo del minuto."),
         ("4","Anillo + tendencia",lambda v,w,h,lh:d4(v,w,h,lh),"Anillo de nivel, flecha de subida/bajada y mini rastro."),
         ("5","Tira de calor",lambda v,w,h,lh:d5(v,w,h),"Bloques coloreados de frío a alto: cambios de un vistazo.")]
RANGES={"Velocidad":(0,140),"Revoluciones":(0,6500),"Consumo":(0,20),"Acelerador":(0,100),"Refrigerante":(0,120),"Batería":(11,15)}
CSS='''*{box-sizing:border-box;margin:0}body{font-family:"DejaVu Sans",sans-serif;color:%s}
.bgp{background:radial-gradient(120%% 70%% at 20%% 10%%,#5b3fd1 0%%,transparent 55%%),radial-gradient(90%% 60%% at 90%% 40%%,#9b3fc7 0%%,transparent 60%%),linear-gradient(165deg,#1b1350,#2a1670 45%%,#4a1a7a)}
.card{background:rgba(255,255,255,.10);border:1px solid rgba(255,255,255,.22);border-radius:16px;padding:10px 12px}
.k{font-size:11px;color:%s}.v{font-size:20px;font-weight:700;margin:2px 0 4px}.v small{font-size:11px;font-weight:400;color:%s}
'''%(TXT,TXT2,TXT2)
# --- móvil: una pantalla por diseño
for num,name,fn,desc in DESIGNS:
    cells=""
    for (n,u,v,dec) in DATA:
        cells+=f'<div class="card"><div class="k">{n}</div><div class="v">{fmt(v[-1],dec)}<small> {u}</small></div><svg width="170" height="64" viewBox="0 0 170 64">{fn(v,170,64,RANGES[n])}</svg></div>'
    html=f'<!doctype html><html><head><meta charset="utf-8"><style>{CSS} body{{width:430px;height:900px}} .wrap{{width:430px;height:900px;padding:28px 18px}} .g{{display:grid;grid-template-columns:1fr 1fr;gap:12px}} h1{{font-size:20px;margin-bottom:4px}} p{{font-size:12.5px;color:{TXT2};margin-bottom:18px}}</style></head><body class="bgp"><div class="wrap"><h1>Último minuto</h1><p>Diseño {num} · {name} — {desc}</p><div class="g">{cells}</div></div></body></html>'
    open(f"movil-{num}.html","w").write(html)
# --- Android Auto
AA_CSS='''*{box-sizing:border-box;margin:0}body{width:1280px;height:720px;background:#000;font-family:"DejaVu Sans",sans-serif;color:#e8eaed;display:flex}
.rail{width:96px;background:#111;display:flex;flex-direction:column;align-items:center;padding:24px 0;gap:30px;color:#9aa0a6;font-size:13px}
.rail .clock{font-size:20px;color:#e8eaed}.rail .ic{width:44px;height:44px;border-radius:50%;background:#202124}.rail .ic.on{background:#8ab4f8}
.main{flex:1;padding:26px 34px;background:#121212}.hdr{display:flex;align-items:center;gap:16px;margin-bottom:18px}
.appicon{width:40px;height:40px;border-radius:50%;background:#1B4F8A;display:flex;align-items:center;justify-content:center;font-size:18px}
.title{font-size:26px;flex:1}.chip{background:#2d2f31;border-radius:999px;padding:12px 22px;font-size:17px;margin-left:10px}.chip.pri{background:#8ab4f8;color:#0b1d3a}
.back{font-size:28px;color:#e8eaed;width:40px}
.row{border-bottom:1px solid #2a2a2a;padding:14px 4px}.rt{font-size:20px}.rx{font-size:16px;color:#9aa0a6;margin-top:3px}
.grid{display:grid;grid-template-columns:repeat(4,1fr);gap:18px}.gi{text-align:center}.gi img,.gi svg{width:100%;height:auto;border-radius:12px;background:#1a1a19}
.gi .rt{font-size:16px;margin-top:8px}.gi .rx{font-size:14px}
'''
RAIL='<div class="rail"><div class="clock">9:41</div><div class="ic"></div><div class="ic on"></div><div class="ic"></div><div class="ic"></div></div>'
rows=[("● Conectado al coche","Última lectura 18/12 21:05"),("Consumo instantáneo (L/100 km)","7,2 L/100km"),("Consumo instantáneo (L/h)","4,8 L/h"),("Combustible en el depósito","53,4 L"),("Autonomía","514 km"),("Temperatura del refrigerante","90 °C")]
lst="".join(f'<div class="row"><div class="rt">{a}</div><div class="rx">{b}</div></div>' for a,b in rows)
open("aa-1-lista.html","w").write(f'<!doctype html><html><head><meta charset="utf-8"><style>{AA_CSS}</style></head><body>{RAIL}<div class="main"><div class="hdr"><div class="appicon">⌁</div><div class="title">DataPlug Bridge</div><div class="chip">Minigráficas</div><div class="chip">Desconectar</div></div>{lst}</div></body></html>')
v=DATA[0][2]
p,_,_=pts(v,560,300,pad=14); line="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in p)
chart=f'<svg width="560" height="330" viewBox="0 0 560 330" style="background:#1a1a19;border-radius:14px"><g stroke="#2e2e2c">'+"".join(f'<line x1="14" x2="546" y1="{y}" y2="{y}"/>' for y in (40,110,180,250))+f'</g><path d="{line}" fill="none" stroke="#3987e5" stroke-width="3"/><circle cx="{p[-1][0]:.1f}" cy="{p[-1][1]:.1f}" r="6" fill="#3987e5"/><text x="14" y="322" fill="#c3c2b7" font-size="14">21:04:05</text><text x="546" y="322" fill="#c3c2b7" font-size="14" text-anchor="end">21:05:05</text></svg>'
open("aa-2-detalle.html","w").write(f'<!doctype html><html><head><meta charset="utf-8"><style>{AA_CSS}.pane{{display:flex;gap:30px}}.left{{flex:1}}</style></head><body>{RAIL}<div class="main"><div class="hdr"><div class="back">←</div><div class="title">Velocidad</div></div><div class="pane"><div class="left"><div class="row"><div class="rt">Ahora</div><div class="rx">{fmt(v[-1],0)} km/h</div></div><div class="row"><div class="rt">Último minuto</div><div class="rx">mín {fmt(min(v),0)} · máx {fmt(max(v),0)} km/h</div></div><div style="margin-top:30px;display:flex;gap:14px"><div class="chip pri" style="margin:0">1 minuto</div><div class="chip" style="margin:0">1 hora</div></div></div>{chart}</div></div></body></html>')
for num,name,fn,desc in DESIGNS:
    items=""
    for (n,u,vals,dec) in DATA+[DATA[0],DATA[1]][:2]:
        items+=f'<div class="gi"><svg viewBox="0 0 240 120"><rect width="240" height="120" fill="#1a1a19"/><g transform="translate(10,14)">{fn(vals,220,92,RANGES[n])}</g></svg><div class="rt">{n}</div><div class="rx">{fmt(vals[-1],dec)} {u}</div></div>'
    open(f"aa-3-minigraficas-{num}.html","w").write(f'<!doctype html><html><head><meta charset="utf-8"><style>{AA_CSS}</style></head><body>{RAIL}<div class="main"><div class="hdr"><div class="back">←</div><div class="title">Último minuto · diseño {num}</div></div><div class="grid">{items}</div></div></body></html>')
print("ok")
