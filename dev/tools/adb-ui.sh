#!/bin/bash
# Drive the app on a phone or the emulator by on-screen text, for quick checks (Git Bash).
#   dev/tools/adb-ui.sh SERIAL dump          list texts and where they are
#   dev/tools/adb-ui.sh SERIAL tap "Draw"    tap the element with this exact text or description
#   dev/tools/adb-ui.sh SERIAL shot name     screenshot to name.png
# SERIAL from `adb devices` (emulator-5554, or the phone's serial). Files go to the current folder.
export PYTHONIOENCODING=utf-8
export MSYS_NO_PATHCONV=1
ADB="$LOCALAPPDATA/Android/Sdk/platform-dev/tools/adb.exe"; S=$1; shift
dump(){ "$ADB" -s $S shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; "$ADB" -s $S exec-out cat /sdcard/u.xml > u_$S.xml; }
case $1 in
 dump) dump; python -X utf8 -c "
import re,sys
x=open('u_$S.xml',encoding='utf8').read()
for m in re.finditer(r'(?:text|content-desc)=\"([^\"]+)\"[^>]*?bounds=\"([^\"]+)\"',x): print(m.group(1)[:70],'|',m.group(2))";;
 tap) dump; xy=$(python -X utf8 -c "
import re,sys
x=open('u_$S.xml',encoding='utf8').read(); t=sys.argv[1]
for m in re.finditer(r'<node [^>]*>',x):
  n=m.group(0); g=lambda k:(re.search(k+r'=\"([^\"]*)\"',n) or [0,''])[1]; tx=g(' text'); cd=g('content-desc')
  if t in (tx,cd) and 'bounds' in n:
    a,b,c,d=map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]+)\"',n).group(1))); print((a+c)//2,(b+d)//2); break" "$2"); [ -z "$xy" ] && { echo "NOT FOUND: $2"; exit 1; }; "$ADB" -s $S shell input tap $xy; echo "tapped $2 at $xy";;
 shot) "$ADB" -s $S exec-out screencap -p > $2.png; echo $2.png;;
esac
