import subprocess as sp,time,re,sys,traceback
P='com.socialhub.light'; api,part,ver=sys.argv[1:4]; out=[]
def sh(c): return sp.run(['adb','shell',c],capture_output=True,text=True).stdout
def dump():
    for _ in range(4):
        sh('rm -f /sdcard/d.xml; uiautomator dump /sdcard/d.xml'); x=sh('cat /sdcard/d.xml')
        if '<node' in x: return x
        time.sleep(1)
    return ''
def ck(n,ok): out.append(('PASS ' if ok else 'FAIL ')+n); print(out[-1],flush=True)
def bnd(p,x=None):
    m=re.search(p+r'[^>]*bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',x or dump()); return tuple(map(int,m.groups())) if m else None
def tap(b): sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5)
def btn(t):
    b=bnd(f'text="{re.escape(t)}"')
    if not b: raise Exception('no button '+t)
    tap(b)
def fresh(): sh('am force-stop '+P); sh(f'am start -W -n {P}/.MainActivity'); time.sleep(3)
def rot(r): sh(f'settings put system user_rotation {r}'); time.sleep(3)
def shot(n): open(f'shots/{api}-{ver}-{n}.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
SH=r'content-desc="[^"]*[Ss]creenshot[^"]*"'
def slide(x=None):
    m=re.search(r'Slide (\d+) of',x or dump()); return int(m[1]) if m else None
def focused(x):
    m=re.search(r'<node[^>]*focused="true"[^>]*>',x); return m[0] if m else ''
def swipes():
    n=bad=0; where=[]
    end=time.time()+600
    for round in range(7):
        fresh(); a=1
        for k in range(10):
            if time.time()>end: break
            sh('input swipe 900 1200 100 1200 200'); time.sleep(1.5); b=slide(); n+=1
            if b!=a+1: bad+=1; where.append(f'{a}>{b}')
            if b is None: break
            a=b
    ck(f'swipes ignored: {bad} of {n} {where}',bad==0)
TITLES=['Seven networks','Write it once','Pick your networks','Add any website','Keep your','A bedtime','For your eyes','Looks good']
def ui():
    ck('not debuggable',' DEBUGGABLE' not in sh(f'dumpsys package {P} | grep -i flags'))
    ck('version '+ver,f'versionName={ver}' in sh(f'dumpsys package {P}'))
    fresh(); shot('01'); btn('Start')
    for i in range(2,12):
        x=dump(); ck(f'slide {i}',slide(x)==i); shot(f'{i:02}')
        if i<11: btn('Next')
    ck('Next hidden at end','text="Next"' not in dump()); btn('Start over'); ck('start over',slide()==1)
    sh('input keyevent 4'); time.sleep(1); ck('back leaves on slide 1',P not in sh('dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"'))
    fresh(); btn('Start'); btn('Next'); btn('Next')
    tap(bnd(SH)); x=dump(); ck('picture opens','Close picture' in x); shot('viewer')
    rot(1); ck('picture stays after turning','Close picture' in dump()); shot('viewer-land'); rot(0)
    tap(bnd('content-desc="Close picture"')); ck('close button',slide()==4)
    tap(bnd(SH)); sh('input keyevent 4'); time.sleep(1); ck('back closes picture',slide()==4)
    tap(bnd(SH)); lost=0
    for _ in range(6):
        sh('input keyevent 61'); time.sleep(.6)
        if not focused(dump()): lost+=1
    ck(f'keyboard stays on open picture (lost {lost}/6)',lost==0); 
    sh('input keyevent 4'); time.sleep(1); ck('picture closed after keyboard',slide()==4)
    def moves(n,c,want): a=state(); sh('input swipe '+c); time.sleep(1.5); b=state(); ck(f'{n} {a}>{b}',isinstance(a,int) and b==a+want)
    moves('slow short drag stays','700 330 430 330 1200',0); moves('up-down swipe stays','500 1500 520 700 200',0); moves('quick back swipe','200 1200 900 1200 200',-1); moves('quick swipe on text','900 330 200 330 200',1)
    btn('Skip'); btn('Get Social Hub for $1.99'); time.sleep(3); ck('store or message, no crash',not re.search('FATAL EXCEPTION',sh('logcat -d'))); 
    sh('settings put system font_scale 2.0'); rot(1); fresh(); btn('Start'); r=[]
    for t in TITLES[:7]:
        b=bnd(f'text="{t}'); x0,y0=300,700
        for _ in range(2): sh(f'input swipe {x0} 300 {x0} {y0} 300')
        time.sleep(1); c=bnd(f'text="{t}'); r.append(b==c and b is not None)
        for _ in range(2): sh(f'input swipe {x0} {y0} {x0} 200 300')
        time.sleep(.7); btn('Next')
    shot('land-big'); ck(f'landscape slides start at top {r}',all(r)); rot(0)
    for d,f in ((540,1.0),(540,1.3),(420,1.3),(420,2.0)):
        sh(f'settings put system font_scale {f}; wm density {d}'); time.sleep(3); fresh(); btn('Start'); x=dump(); shot(f'narrow-{d}-{f}'); ck(f'narrow {d} {f} next={bnd(chr(116)+"ext="+chr(34)+"Next"+chr(34),x)} dots={slide(x)}',True)
def goto(n):
    fresh()
    for _ in range(n-1): sh('input tap 930 2030' if api=='24' else 'input tap 930 1930'); time.sleep(.8)
    time.sleep(1); g=slide()
    if g!=n: raise Exception(f'wanted slide {n}, on {g}')
def state():
    x=dump(); return 'picture open' if 'Close picture' in x else slide(x)
def back():
    for n in (3,4,5,8,11):
        for y in (330,1200):
            for d in (100,200,400):
                goto(n); sh(f'input swipe 200 {y} 900 {y} {d}'); time.sleep(1.5); s=state(); ck(f'back from {n} y{y} {d}ms > {s}',s==n-1)
def drags():
    goto(4); sh('input swipe 500 1200 506 1204 90'); time.sleep(1.5); s=state(); ck(f'slightly shaky tap opens picture > {s}',s=='picture open')
    for n in (4,5):
        for c,name in (('500 1500 520 700 200','fast up'),('500 700 520 1500 600','slow down'),('700 1200 430 1200 1200','slow short sideways')):
            goto(n); sh('input swipe '+c); time.sleep(1.5); s=state(); ck(f'{name} drag on picture {n} > {s}',s==n)
            if s!=n: continue
            sh('input swipe 200 1200 900 1200 200'); time.sleep(1.5); s=state(); ck(f'then back > {s}',s==n-1)
def monkey():
    for seed in range(11,16):
        fresh()
        r=sh(f'monkey -p {P} --pct-syskeys 0 --pct-anyevent 0 --pct-majornav 0 --pct-appswitch 5 --pct-touch 45 --pct-motion 35 --pct-rotation 10 --throttle 20 -s {seed} 3000 2>&1')
        ok='Events injected: 3000' in r and P not in ''.join(re.findall(r'// CRASH: .*',r)) and 'NOT RESPONDING' not in r; ck(f'3000 random touches seed {seed}',ok)
        if not ok: out.append(r[-500:])
try:
    sh('settings put system accelerometer_rotation 0'); rot(0); sh('input keyevent 82'); globals()[part]()
except Exception: out.append('SCRIPT STOPPED '+traceback.format_exc()[-500:])
c=sh('logcat -d | grep -A12 -E "FATAL EXCEPTION|ANR in" | tail -40'); out.append('crash log: '+(c if P in c else 'none for app'))
msg='%0A'.join(o for o in out if part!='ui' or not re.match(r'PASS slide \d',o)).replace('\r','').replace('\n','%0A')
print(f'::notice title={api} {part} {ver}::'+msg)
