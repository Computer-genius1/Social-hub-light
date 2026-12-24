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
def slide(x=None):
    x=x or dump(); m=re.search(r'Slide (\d+) of',x); return int(m[1]) if m else ('viewer' if 'Close picture' in x else None)
def trial(name,dur,y,before=None):
    sh('am force-stop '+P); start(); btn('Start'); time.sleep(1); r=[]
    for k in range(5):
        if before: before()
        a=slide(); sh(f'input swipe 900 {y} 100 {y} {dur}'); time.sleep(2.5); r.append((a,slide()))
    ck(f'{name} {r}',all(isinstance(q,int) and q==p+1 for p,q in r))
def openclose():
    tap(bnd(SH)); sh('input keyevent 4'); time.sleep(1.5)
def rapid():
    b=bnd(SH)
    for i in range(6): sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}')
    time.sleep(2.5)
    if 'Close picture' in dump(): sh('input keyevent 4'); time.sleep(1.5)
def run():
    sh('settings put system accelerometer_rotation 0'); rot(0); sh('input keyevent 82')
    trial('swipe 200ms on picture',200,1200); trial('swipe 400ms on picture',400,1200); trial('swipe 100ms on picture',100,1200)
    trial('swipe 200ms on text',200,330); trial('swipe after open and close',200,1200,openclose); trial('swipe after rapid taps',200,1200,rapid); trial('slow swipe after rapid taps',500,1200,rapid)
    total=0
    for seed in range(1,5):
        sh('am force-stop '+P); start()
        r=sh(f'monkey -p {P} --pct-syskeys 0 --pct-anyevent 0 --pct-majornav 0 --pct-appswitch 5 --pct-touch 45 --pct-motion 35 --pct-rotation 10 --throttle 25 -s {seed} 3000 2>&1')
        ok='Events injected: 3000' in r and P not in ''.join(re.findall(r'// CRASH: .*',r)) and 'NOT RESPONDING' not in r; ck(f'3000 random touches, seed {seed}',ok)
        if not ok: out.append(r[-700:])
try: run()
except Exception as e: out.append('SCRIPT STOPPED '+traceback.format_exc()[-400:])
c=sh('logcat -d | grep -A12 -E "FATAL EXCEPTION|ANR in" | tail -40'); out.append('crash log: '+(c if P in c else 'none for app'))
print(f'::notice title=phone{sys.argv[1]}::'+'%0A'.join(out).replace('\r','').replace('\n','%0A'))
