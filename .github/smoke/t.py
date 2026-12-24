import subprocess as sp,time,re,sys,traceback
P='com.socialhub.light'; out=[]
def sh(c): return sp.run(['adb','shell',c],capture_output=True,text=True).stdout
def dump():
    for _ in range(4):
        sh('uiautomator dump /sdcard/d.xml'); x=sh('cat /sdcard/d.xml')
        if '<node' in x: return x
        time.sleep(1)
    return ''
def ck(n,ok): out.append(('PASS ' if ok else 'FAIL ')+n); print(out[-1],flush=True)
def bnd(p,x=None):
    m=re.search(p+r'[^>]*bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',x or dump()); return tuple(map(int,m.groups())) if m else None
def tap(b): sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5)
def btn(t):
    b=bnd(f'text="{t}"')
    if not b: raise Exception('no button '+t)
    tap(b)
def start(): sh(f'am start -W -n {P}/.MainActivity'); time.sleep(3)
def top(): return sh('dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|ResumedActivity"')
def rot(r): sh(f'settings put system user_rotation {r}'); time.sleep(3)
SH=r'content-desc="[^"]*[Ss]creenshot[^"]*"'
def run():
    sh('settings put system accelerometer_rotation 0'); rot(0); sh('input keyevent 82'); start()
    x=dump(); ck('welcome shows Start and Skip','text="Start"' in x and 'text="Skip"' in x)
    btn('Start')
    for i in range(9): btn('Next')
    x=dump(); ck('all 11 slides reached','Get the full Social Hub' in x and 'text="Next"' not in x)
    rot(1); x=dump(); ck('last slide kept after rotating','Start over' in x and 'text="Next"' not in x); rot(0)
    btn('Start over'); ck('start over returns to first','text="Start"' in dump())
    btn('Skip'); ck('skip goes to last','Start over' in dump())
    b=bnd('text="Get Social Hub for \\$1.99"'); tap(b); time.sleep(2); ck('buy button survives with no Play Store',bool(sh(f'pidof {P}').strip())); print(top())
    sh('am force-stop com.android.browser'); start(); 
    if 'Start over' in dump(): btn('Start over')
    btn('Start'); btn('Next'); sh('input keyevent 4'); time.sleep(1.5); ck('back steps one slide','Seven networks' in dump())
    tap(bnd(SH)); ck('picture open','Close picture' in dump())
    sh('input keyevent 3'); time.sleep(2); sh(f'am kill {P}'); time.sleep(2); dead=not sh(f'pidof {P}').strip(); start(); x=dump()
    ck(f'picture restored after Android closes app (killed={dead})','Close picture' in x)
    tap(bnd('content-desc="Close picture"') or (0,0,2,2)); x=dump(); ck('X closes, same slide','Close picture' not in x and 'Seven networks' in x)
    b=bnd(SH)
    for i in range(6): sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}')
    time.sleep(2)
    if 'Close picture' in dump(): sh('input keyevent 4'); time.sleep(1)
    ck('rapid taps leave app usable','text="Next"' in dump())
    sh('input swipe 900 1000 100 1000 200'); time.sleep(1.5); ck('swipe forward works','Mega Post' in dump())
    rot(1); sh('settings put system font_scale 2.0'); time.sleep(4); x=dump(); n=bnd('text="Next"',x); ck(f'landscape + huge text usable {n}',bool(n) and n[3]-n[1]<240)
    ck('landscape picture visible',bool(bnd(SH,x))); sh('settings put system font_scale 1.0'); rot(0)
    sh('settings put global development_settings_enabled 1'); sh('am force-stop '+P); sh('settings put global debug.force_rtl 1')
    r=sh(f'monkey -p {P} --pct-syskeys 0 --throttle 40 -s 7 6000 2>&1'); ck('6000 random touches, no crash or freeze','Events injected: 6000' in r and 'CRASH' not in r and 'NOT RESPONDING' not in r)
    if 'CRASH' in r: out.append(r[-900:])
    m=sh(f'dumpsys meminfo {P} | grep -E "TOTAL" | head -1'); out.append('memory '+m.strip())
try: run()
except Exception as e: out.append('SCRIPT STOPPED '+traceback.format_exc()[-400:])
c=sh('logcat -d | grep -A12 -E "FATAL EXCEPTION|ANR in" | tail -40'); out.append('crash log: '+(c if P in c else 'none for app'))
print(f'::notice title=phone{sys.argv[1]}::'+'%0A'.join(out).replace('\r','').replace('\n','%0A'))
