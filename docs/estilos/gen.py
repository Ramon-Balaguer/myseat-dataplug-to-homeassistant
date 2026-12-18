import math
spd=[62,64,67,70,74,78,81,83,85,86,88,90,91,89,87,86,85,86,87,87]
def path(w,h,vals,pad=4):
    lo,hi=min(vals)-3,max(vals)+3
    pts=[(pad+i*(w-2*pad)/(len(vals)-1), h-pad-(v-lo)/(hi-lo)*(h-2*pad)) for i,v in enumerate(vals)]
    d="M"+" L".join(f"{x:.1f},{y:.1f}" for x,y in pts)
    return d, pts[-1]
D,last=path(340,70,spd)
area=D+f" L{last[0]:.1f},70 L4,70 Z"
BODY='''<div class="phone"><div class="bg"></div>{deco}
<header><div class="brand">DataPlug</div><div class="status"><span class="dot"></span>Conectado al coche</div></header>
<section class="hero">
  <div class="ring"><svg viewBox="0 0 200 200"><circle class="track" cx="100" cy="100" r="86"/><circle class="arc" cx="100" cy="100" r="86" pathLength="100" stroke-dasharray="58 100"/></svg>
    <div class="ring-in"><div class="big">87</div><div class="unit">km/h</div><div class="sub">2.340 rpm</div></div></div>
  <div class="eco"><span>●</span> Conducción eco</div>
</section>
<section class="grid">
  <div class="card c1"><div class="k">Consumo ahora</div><div class="v">6,4<small> L/100</small></div></div>
  <div class="card c2"><div class="k">Combustible</div><div class="v">53<small> L · 88 %</small></div><div class="bar"><i style="width:88%"></i></div></div>
  <div class="card c3"><div class="k">Autonomía</div><div class="v">514<small> km</small></div></div>
  <div class="card c4"><div class="k">Refrigerante</div><div class="v">90<small> °C</small></div></div>
  <div class="card wide"><div class="k">Velocidad · último minuto</div>
    <svg class="spark" viewBox="0 0 340 70" preserveAspectRatio="none"><path class="area" d="{area}"/><path class="line" d="{D}"/><circle class="end" cx="{lx:.1f}" cy="{ly:.1f}" r="4"/></svg></div>
  <div class="card c5"><div class="k">Batería</div><div class="v">14,1<small> V</small></div></div>
  <div class="card c6"><div class="k">Cuentakilómetros</div><div class="v">45.210<small> km</small></div></div>
</section>
<footer><span class="btn">↗ Minigráficas</span><span class="btn">Reconectar MQTT</span></footer>
</div>'''
BASE='''*{box-sizing:border-box;margin:0}body{width:430px;height:900px;font-family:"DejaVu Sans",sans-serif;background:#000}
.phone{position:relative;width:430px;height:900px;overflow:hidden;padding:26px 22px}
.bg{position:absolute;inset:0;z-index:0}.phone>header,.phone>section,.phone>footer{position:relative;z-index:2}.phone>svg{position:absolute}
header{display:flex;justify-content:space-between;align-items:center;margin-bottom:18px}
.brand{font-weight:700;font-size:20px;letter-spacing:.5px}.status{font-size:12.5px;display:flex;align-items:center;gap:7px}
.dot{width:8px;height:8px;border-radius:50%;display:inline-block}
.hero{display:flex;flex-direction:column;align-items:center;margin-bottom:18px}
.ring{position:relative;width:230px;height:230px}.ring svg{width:100%;height:100%;transform:rotate(-90deg)}
.track{fill:none;stroke-width:12}.arc{fill:none;stroke-width:12;stroke-linecap:round}
.ring-in{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center}
.big{font-size:72px;font-weight:700;line-height:1}.unit{font-size:15px;margin-top:2px}.sub{font-size:13px;margin-top:8px}
.eco{margin-top:12px;font-size:13px;padding:6px 14px;border-radius:999px}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}
.card{padding:13px 14px;border-radius:18px}.card.wide{grid-column:1/3}
.k{font-size:11.5px;letter-spacing:.3px;margin-bottom:6px}.v{font-size:26px;font-weight:700}.v small{font-size:12.5px;font-weight:400}
.bar{height:5px;border-radius:3px;margin-top:8px;overflow:hidden}.bar i{display:block;height:100%;border-radius:3px}
.spark{width:100%;height:70px;display:block;margin-top:4px}.line{fill:none;stroke-width:2.5;stroke-linejoin:round;stroke-linecap:round}
footer{display:flex;gap:10px;margin-top:14px}.btn{flex:1;text-align:center;font-size:13px;padding:11px;border-radius:14px}
'''
STYLES={
"1-aurora-glass":("Aurora Glass", '''
.bg{background:radial-gradient(120% 70% at 20% 10%,#5b3fd1 0%,transparent 55%),radial-gradient(90% 60% at 90% 40%,#9b3fc7 0%,transparent 60%),linear-gradient(165deg,#1b1350 0%,#2a1670 45%,#4a1a7a 100%)}
.blob{position:absolute;border-radius:50%;filter:blur(40px);opacity:.55;z-index:1}
.b1{width:260px;height:260px;left:-60px;top:330px;background:#7de2d1}.b2{width:220px;height:220px;right:-70px;top:90px;background:#c9a7ff}.b3{width:200px;height:200px;left:120px;top:720px;background:#f5dfa0;opacity:.35}
.phone{color:rgba(255,255,255,.92)}.status{color:rgba(255,255,255,.75)}.dot{background:#9ff5d8;box-shadow:0 0 10px #9ff5d8}
.ring{filter:drop-shadow(0 0 22px rgba(190,160,255,.55))}.track{stroke:rgba(255,255,255,.14)}.arc{stroke:url(#g)}
.ring::before{content:"";position:absolute;inset:18px;border-radius:50%;background:radial-gradient(circle,rgba(255,255,255,.18),rgba(255,255,255,.04) 70%);backdrop-filter:blur(12px);border:1px solid rgba(255,255,255,.25)}
.sub,.unit{color:rgba(255,255,255,.7)}.eco{background:rgba(159,245,216,.16);border:1px solid rgba(159,245,216,.4);color:#c9fff0}
.card{background:rgba(255,255,255,.10);border:1px solid rgba(255,255,255,.22);backdrop-filter:blur(18px);box-shadow:0 8px 30px rgba(20,0,60,.35)}
.k{color:rgba(255,255,255,.65)}.v small{color:rgba(255,255,255,.7)}
.bar{background:rgba(255,255,255,.15)}.bar i{background:linear-gradient(90deg,#c9a7ff,#9ff5d8)}
.line{stroke:#d9c6ff}.area{fill:url(#ga)}.end{fill:#fff3c4;filter:drop-shadow(0 0 6px #fff3c4)}
.btn{background:rgba(255,255,255,.12);border:1px solid rgba(255,255,255,.25);backdrop-filter:blur(14px)}
''','<div class="blob b1"></div><div class="blob b2"></div><div class="blob b3"></div><svg width="0" height="0"><defs><linearGradient id="g" x1="0" x2="1"><stop offset="0" stop-color="#9ff5d8"/><stop offset=".5" stop-color="#c9a7ff"/><stop offset="1" stop-color="#f5dfa0"/></linearGradient><linearGradient id="ga" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="#c9a7ff" stop-opacity=".45"/><stop offset="1" stop-color="#c9a7ff" stop-opacity="0"/></linearGradient></defs></svg>'),
"2-neon-velocidad":("Neón Velocidad", '''
.bg{background:linear-gradient(180deg,#05060d,#0b0820 60%,#160a2b);}
.lines{position:absolute;inset:0;z-index:1;background:repeating-linear-gradient(100deg,transparent 0 46px,rgba(0,240,255,.07) 46px 48px);transform:skewY(-8deg);opacity:.8}
.phone{color:#e8f7ff}.brand{text-transform:uppercase;letter-spacing:4px;color:#00f0ff;text-shadow:0 0 12px #00f0ff}
.status{color:#9fb6c8}.dot{background:#39ff88;box-shadow:0 0 12px #39ff88}
.track{stroke:#1b2140}.arc{stroke:#ff2bd6;filter:drop-shadow(0 0 8px #ff2bd6)}
.big{color:#fff;text-shadow:0 0 18px #00f0ff,0 0 4px #00f0ff;font-style:italic}.unit,.sub{color:#00f0ff}
.eco{border:1px solid #39ff88;color:#39ff88;box-shadow:0 0 14px rgba(57,255,136,.35) inset}
.card{background:rgba(10,14,35,.85);border:1px solid #20305a;border-radius:6px;clip-path:polygon(0 0,calc(100% - 14px) 0,100% 14px,100% 100%,14px 100%,0 calc(100% - 14px))}
.c1{border-color:#ff2bd6}.k{color:#7f93b5;text-transform:uppercase;letter-spacing:1.5px;font-size:10.5px}.v small{color:#7f93b5}
.bar{background:#1b2140}.bar i{background:linear-gradient(90deg,#00f0ff,#ff2bd6);box-shadow:0 0 8px #ff2bd6}
.line{stroke:#00f0ff;filter:drop-shadow(0 0 5px #00f0ff)}.area{fill:rgba(0,240,255,.08)}.end{fill:#ff2bd6}
.btn{border:1px solid #00f0ff;color:#00f0ff;border-radius:4px;text-transform:uppercase;letter-spacing:1.5px;font-size:11.5px}
''','<div class="lines"></div>'),
"3-cockpit-carbono":("Cockpit Carbono", '''
.bg{background:repeating-linear-gradient(45deg,#161616 0 3px,#1c1c1c 3px 6px),#151515}
.phone{color:#f2f2f2}.brand{color:#fff;font-style:italic}.brand::after{content:" ▮▮";color:#ff3b1f;font-size:12px}
.status{color:#bdbdbd}.dot{background:#ff3b1f;box-shadow:0 0 8px #ff3b1f}
.track{stroke:#2a2a2a;stroke-dasharray:2 3}.arc{stroke:#ff3b1f}
.ring::before{content:"";position:absolute;inset:22px;border-radius:50%;background:radial-gradient(circle,#232323,#121212);border:2px solid #333;box-shadow:inset 0 4px 14px #000}
.big{font-family:"DejaVu Sans Mono",monospace;color:#fff}.unit{color:#ff3b1f;letter-spacing:2px}.sub{color:#bbb;font-family:"DejaVu Sans Mono",monospace}
.eco{background:#1f2a1a;color:#9be36a;border:1px solid #3c5a2a;border-radius:4px}
.card{background:linear-gradient(180deg,#232323,#1a1a1a);border:1px solid #333;border-radius:8px;border-top:2px solid #ff3b1f;box-shadow:0 6px 16px rgba(0,0,0,.6)}
.k{color:#9a9a9a;text-transform:uppercase;font-size:10.5px;letter-spacing:1.5px}.v{font-family:"DejaVu Sans Mono",monospace}.v small{color:#9a9a9a;font-family:"DejaVu Sans",sans-serif}
.bar{background:#2c2c2c}.bar i{background:repeating-linear-gradient(90deg,#ff3b1f 0 8px,transparent 8px 10px)}
.line{stroke:#ff3b1f}.area{fill:rgba(255,59,31,.12)}.end{fill:#fff}
.btn{background:#222;border:1px solid #3a3a3a;border-radius:6px;color:#eee}
''',''),
"4-pista-minimal":("Pista Minimal", '''
.bg{background:#f4f3ef}
.phone{color:#111}.brand{font-size:22px;letter-spacing:-.5px}.status{color:#555}.dot{background:#1e9e4a}
.track{stroke:#e2e0da;stroke-width:6}.arc{stroke:#111;stroke-width:6}
.big{font-size:84px;letter-spacing:-3px}.unit{color:#555}.sub{color:#555}
.eco{background:#ffd400;color:#111;font-weight:700;border-radius:4px}
.card{background:#fff;border-radius:6px;border:1px solid #e4e2dc}
.k{color:#777;font-size:11px}.v{letter-spacing:-.5px}.v small{color:#777}
.bar{background:#eceae4}.bar i{background:#111}
.line{stroke:#111;stroke-width:2}.area{fill:none}.end{fill:#ffd400;stroke:#111;stroke-width:1.5}
.btn{background:#111;color:#fff;border-radius:6px}
''',''),
"5-oceano-fluido":("Océano Fluido", '''
.bg{background:linear-gradient(170deg,#04364a 0%,#06526e 40%,#0a7d8c 75%,#13a3a0 100%)}
.wave{position:absolute;left:-20%;width:140%;height:240px;border-radius:45%;z-index:1;opacity:.25}
.w1{top:520px;background:#7ff0e0;transform:rotate(-6deg)}.w2{top:600px;background:#b8fff3;transform:rotate(4deg);opacity:.15}
.phone{color:#f0fffd}.status{color:#c4efe9}.dot{background:#b8fff3}
.track{stroke:rgba(255,255,255,.18)}.arc{stroke:#b8fff3}
.ring::before{content:"";position:absolute;inset:20px;border-radius:50%;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.2)}
.unit,.sub{color:#c4efe9}.eco{background:rgba(184,255,243,.2);color:#e8fffb;border-radius:999px}
.card{background:rgba(3,40,55,.45);border:1px solid rgba(184,255,243,.22);border-radius:24px}
.k{color:#a7dcd5}.v small{color:#a7dcd5}
.bar{background:rgba(255,255,255,.15)}.bar i{background:#b8fff3}
.line{stroke:#e8fffb}.area{fill:rgba(184,255,243,.18)}.end{fill:#ffe9a8}
.btn{background:rgba(255,255,255,.14);border-radius:999px}
''','<div class="wave w1"></div><div class="wave w2"></div>'),
}
for k,(name,css,deco) in STYLES.items():
    html='<!doctype html><html><head><meta charset="utf-8"><style>'+BASE+css+'</style></head><body>'+BODY.format(deco=deco,area=area,D=D,lx=last[0],ly=last[1])+'</body></html>'
    open(k+'.html','w').write(html)
print("ok")
