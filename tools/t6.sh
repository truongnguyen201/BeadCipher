# hộp hỏi khi bỏ vòng, rồi bỏ thật vòng đầu tiên trong hộp
. ./lib.sh; lock; fresh "am force-stop $P;"; sleep 3; t 130 1230; sleep 2.5; t 620 105; sleep 1; s 1; t 540 1390; sleep 1.5; s 2; logs 3; home; $A shell "pm list packages -f -3 | grep -iE 'crazylabs|honey'; dumpsys package | grep -E 'Package \[|firstInstallTime' | grep -B1 '2026-12-26'" | head -20; unlock; python sheet.py 1 2
