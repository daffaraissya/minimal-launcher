import subprocess,sys,re,time,base64,glob,os,traceback
def adb(*a,b=False):
    r=subprocess.run(['adb',*a],capture_output=True,timeout=90); return r.stdout if b else r.stdout.decode(errors='replace')
def sh(c): return adb('shell',c)
n=0
def shot(name):
    global n; n+=1; time.sleep(1.2); open(f'/tmp/s{n:02d}_{name}.png','wb').write(adb('exec-out','screencap','-p',b=True)); print('shot',name,flush=True)
def nodes():
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        r=[(m[1],m[2],[int(v) for v in re.findall(r'\d+',m[3])]) for m in re.finditer(r'text="([^"]*)".*?content-desc="([^"]*)".*?bounds="([^"]*)"',x)]
        if r: return r
        time.sleep(1)
    return []
def find(t,exact=True,scroll=0):
    for k in range(scroll+1):
        for a,d,b in nodes():
            if (t in(a,d)) if exact else (t in a or t in d): return (b[0]+b[2])//2,(b[1]+b[3])//2
        if k<scroll: sh('input swipe 540 1700 540 900 400')
    raise Exception('not on screen: '+t+' | '+str([a or d for a,d,_ in nodes() if a or d][:40]))
def tap(t,**k): x,y=find(t,**k); sh(f'input tap {x} {y}'); time.sleep(1)
def hold(t,**k): x,y=find(t,**k); sh(f'input swipe {x} {y} {x} {y} 900'); time.sleep(1)
def have(t,exact=False): find(t,exact); print('PASS saw',t,flush=True)
def home(): sh('input keyevent 3'); time.sleep(1.5)
def left(): sh('input swipe 900 1900 150 1900 200'); time.sleep(1.5)
def right(): sh('input swipe 150 1900 900 1900 200'); time.sleep(1.5)
def step(f):
    try: f(); print('PASS',f.__name__,flush=True)
    except Exception as e: print('FAIL',f.__name__,e,flush=True); shot('fail_'+f.__name__); home()
if sys.argv[1:]==['show']:
    from PIL import Image
    fs=sorted(glob.glob('/tmp/s*.png')); W=300
    for p in range(0,len(fs),5):
        ims=[Image.open(f).convert('RGB') for f in fs[p:p+5]]; ims=[i.resize((W,i.height*W//i.width)) for i in ims]
        o=Image.new('RGB',(len(ims)*(W+10),ims[0].height),'#777')
        for k,i in enumerate(ims): o.paste(i,(k*(W+10),0))
        o.save('/tmp/o.jpg',quality=72); d=base64.b64encode(open('/tmp/o.jpg','rb').read()).decode()
        print('IMG',p//5,'BEGIN')
        for i in range(0,len(d),4000): print('IMGD',p//5,d[i:i+4000])
    sys.exit()
adb('install','/tmp/one.apk')
sh('cmd package set-home-activity io.github.daffaraissya.minimallauncher/com.minimallauncher.MainActivity'); sh('logcat -c'); home(); time.sleep(4)
def setup():
    shot('setup1')
    for a in ['Phone','Chrome','Maps','Camera','Contacts','Messages','Settings']:
        sh('input swipe 540 900 540 2000 200'); sh('input swipe 540 900 540 2000 200'); time.sleep(.8)
        try: tap(a,scroll=4)
        except Exception as e: print('skip',a)
    shot('picked'); tap('Continue with',exact=False); tap('Chrome',scroll=3); shot('blocksheet'); tap('Always'); shot('setup2')
    tap('Continue with',exact=False); shot('setup3'); tap('Start')
def homepage(): shot('home'); have('Phone')
def blocked(): tap('Chrome'); have('Always blocked'); shot('blocked'); tap('Emergency unlock',exact=False); have('Unlocking in'); tap('Go back'); have('Phone')
def unlock(): tap('Chrome'); tap('Emergency unlock',exact=False); time.sleep(13); print(sh('dumpsys activity activities | grep -m1 topResumed')); home()
def opens(): tap('Settings'); time.sleep(2); print(sh('dumpsys activity activities | grep -m1 topResumed')); home(); shot('home_counts')
def search(): right(); time.sleep(1); shot('search'); sh('input text cam'); time.sleep(1); shot('search_cam'); have('Camera'); home(); have('Phone')
def longpress(): hold('Camera'); shot('menu'); tap('Custom'); shot('custom'); tap('From'); shot('timepicker'); sh('input keyevent 4'); time.sleep(1); tap('Save rule'); hold('Camera'); have('Remove block'); tap('Remove block')
def contacts():
    sh('content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:')
    sh("content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:1 --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Testperson")
    sh("content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:1 --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:5550123 --bind data2:i:2")
    hold('Phone'); shot('contacts'); tap('Add a contact'); time.sleep(6); tap('Testperson',exact=False); time.sleep(2); print('PASS first',[a or d for a,d,_ in nodes() if a or d])
    if '5550123' not in str(nodes()): tap('Add a contact'); time.sleep(6); tap('Testperson',exact=False); time.sleep(2)
    print('PASS log',sh('logcat -d -s addFav')); have('5550123',exact=False); shot('favorite')
    tap('Testperson'); time.sleep(3); print(sh('dumpsys activity activities | grep -m1 topResumed')); home(); hold('Phone'); tap('Remove a contact'); tap('Testperson'); have('Add the people'); sh('input keyevent 4')
def openSettings(): sh('input swipe 900 1500 900 1500 900'); time.sleep(1); have('Weekly summary')
def settings():
    openSettings(); shot('settings'); tap('Distracting apps'); tap('Camera',scroll=3); tap('Settings'); tap('Weekly summary'); shot('week'); home()
def pause(): tap('Camera'); have('Breathe'); shot('pause'); tap('Cancel')
def sources():
    openSettings(); tap('News sources')
    for s in ['Bloomberg Markets','Nikkei Asia','CNA']: tap(s); tap('Remove')
    shot('sources'); home()
def news(): left(); time.sleep(45); shot('news'); home(); openSettings(); tap('News sources'); shot('newsstatus'); print([a for a,_,_ in nodes() if a]); home()
def lock(): sh('input tap 900 1500 & sleep 0.12; input tap 900 1500; wait'); time.sleep(1); shot('lockhelp'); have('Turn on double tap'); home()
def reallock():
    sh('settings put secure enabled_accessibility_services com.minimallauncher/com.minimallauncher.LockService; settings put secure accessibility_enabled 1'); time.sleep(3)
    sh('input tap 900 1500 & sleep 0.12; input tap 900 1500; wait'); time.sleep(3); print(sh('dumpsys power | grep mWakefulness=')); sh('input keyevent 224; wm dismiss-keyguard'); time.sleep(2); home()
def through(): openSettings(); sh('input tap 1000 2250'); time.sleep(1); have('Weekly summary'); home()
def update():
    time.sleep(3); have('Update ready'); shot('update'); openSettings(); have('Ready to install'); tap('Settings') if 0 else home()
    print('PASS install over:',adb('install','-r','/tmp/big.apk').strip()); home(); time.sleep(6); have('Phone'); have('Chrome'); shot('updated')
    if 'Update ready' in str(nodes()): raise Exception('still offers update')
    openSettings(); have('Up to date')
def top(): return sh('dumpsys activity activities | grep -m1 topResumed')
def emergency():
    for i in range(5,0,-1):
        tap('Chrome'); have(f'{i} of 5 left today'); tap('Emergency unlock',exact=False)
        if i==5: shot('wait'); tap('Tap to cancel',exact=False); have('5 of 5 left'); tap('Emergency unlock',exact=False); time.sleep(3); home(); time.sleep(32); print('PASS left early:',top()); assert 'minimallauncher' in top(); tap('Chrome'); have('5 of 5 left'); tap('Emergency unlock',exact=False)
        time.sleep(24); early=top(); time.sleep(12); late=top(); assert 'minimallauncher' in early and 'chrome' in late,(early,late); print('PASS opened after wait',i)
        home()
        if i==5: tap('Chrome'); time.sleep(2); assert 'chrome' in top(); print('PASS free reopen in 5 minutes'); home()
        hold('Chrome'); tap('Always')
    tap('Chrome'); have('No emergency unlocks left today'); shot('none'); home(); openSettings(); tap('Blocked apps'); have('0 left today'); shot('blockedlist'); home()
def back(): sh('input keyevent 4'); have('Phone')
def restart(): sh('am force-stop io.github.daffaraissya.minimallauncher'); home(); time.sleep(3); have('Phone'); shot('restart')
for f in (setup,homepage,emergency,settings,pause,restart,back): step(f)
print('PASS perms:',sh('dumpsys package io.github.daffaraissya.minimallauncher | grep -A6 "requested perm"').split());print('CRASHES:',sh('logcat -d -b crash')[:4000])
