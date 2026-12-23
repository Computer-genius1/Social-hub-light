import subprocess as sp,time,os,re
os.makedirs('out',exist_ok=True); log=open('out/result.txt','w'); bad=0
def sh(c): return sp.run(['adb','shell',c],capture_output=True,text=True).stdout
def dump():
    for _ in range(4):
        sh('uiautomator dump /sdcard/d.xml'); x=sh('cat /sdcard/d.xml')
        if '<node' in x: return x
        time.sleep(1)
    return ''
def shot(n): open(f'out/{n}.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def ck(n,ok):
    global bad; bad+=not ok; print('PASS' if ok else 'FAIL',n,file=log,flush=True); print('PASS' if ok else 'FAIL',n,flush=True)
def opened(): return 'Close picture' in dump()
def stage(x=None):
    m=re.findall(r'content-desc="[^"]*[Ss]creenshot[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x or dump())
    return [tuple(map(int,b)) for b in m]
def tap(x,y): sh(f'input tap {int(x)} {int(y)}'); time.sleep(1.2)
def start(size,den,font):
    sh('am force-stop com.socialhub.light'); sh(f'wm size {size}'); sh(f'wm density {den}'); sh(f'settings put system font_scale {font}'); time.sleep(3)
    sh('am start -W -n com.socialhub.light/.MainActivity'); time.sleep(3)
def rot(r): sh(f'settings put system user_rotation {r}'); time.sleep(3)
def nxt():
    m=re.search(r'text="(?:Next|Start)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',dump()); a,b,c,d=map(int,m.groups()); tap((a+c)/2,(b+d)/2)
def back(): sh('input keyevent 4'); time.sleep(1)
sh('settings put system accelerometer_rotation 0'); rot(0)
start('1080x2160',420,1.0); nxt(); b=stage()[0]; shot('1-slide')
tap((b[0]+b[2])/2,(b[1]+b[3])/2); ck('tap opens picture',opened()); shot('2-open')
rot(1); ck('picture stays open after rotating',opened()); shot('3-rotated')
rot(0); ck('still open after rotating back',opened())
back(); ck('back closes picture',not opened()); rot(1); ck('closed picture stays closed after rotating',not opened()); rot(0)
nxt(); nxt(); b=stage()[0]; w=b[2]-b[0]; shot('4-pair')
tap(b[0]+w*.8,b[1]+(b[3]-b[1])*.45); ck('back phone opens',opened()); shot('5-back-phone')
back(); sh('input keyevent 61'); 
for i in range(6):
    x=dump(); m=re.search(r'<node[^>]*focused="true"[^>]*>',x)
    if m and 'creenshot' in m[0]: break
    sh('input keyevent 61')
sh('input keyevent 66'); time.sleep(1.2); ck('keyboard opens a picture',opened()); shot('6-keyboard-front'); back()
tap(b[0]+3,b[1]+(b[3]-b[1])*.5); ck('blank space opens nothing',not opened())
start('720x1280',320,2.0); print(sh('wm size'),file=log); nxt()
for i in range(8):
    shot(f'7-large-{i}'); s=stage()
    if not s or s[0][3]-s[0][1]<300:
        for _ in range(3): sh('input swipe 360 800 360 200 300'); time.sleep(.7)
        time.sleep(1); s=stage(); shot(f'7-large-{i}-scrolled')
    ck(f'large text slide {i+2} picture reachable {s}',bool(s) and s[0][3]-s[0][1]>=300)
    m=re.search(r'text="Next"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',dump())
    if i==0: a,b,c2,d=map(int,m.groups()); ck(f'Next on one line {m.groups()}',d-b<130 and c2<=720)
    nxt()
shot('8-large-late'); sh('settings put system font_scale 1.0')
start('1080x2160',420,1.0)
for i in range(10): nxt()
shot('9-last'); x=dump(); ck('last slide shows buy button','Get Social Hub for $1.99' in x and 'Start over' in x)
print('size',sh('wm size'),file=log)
c=sh('logcat -d -b crash'); ck('no crashes','com.socialhub.light' not in c); print(c,file=log)
raise SystemExit(bool(bad))
