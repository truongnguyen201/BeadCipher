# source lib.sh: hàm thử trên A03, có khóa dùng chung
export MSYS_NO_PATHCONV=1; A="/c/AndroidStudio/sdk/platform-tools/adb.exe -s R9HT1052DHL"; P=com.sorenstudio.beadcipher; L=/d/MY_APPLICATION/_a03.lock; mkdir -p shots
lock(){ until mkdir $L 2>/dev/null; do sleep 2; done; trap "rmdir $L" EXIT; }
unlock(){ rmdir $L; trap - EXIT; }
s(){ $A exec-out screencap -p > shots/$1.png; }
# Chỉ gửi chạm và phím khi app của mình đang ở trên cùng: chạm mù từng trúng quảng cáo của app khác
mine(){ $A shell dumpsys window | grep mCurrentFocus | grep -q $P || { echo "DUNG: app khac dang o tren cung"; exit 1; }; }
t(){ mine; $A shell input tap $1 $2; }
sw(){ mine; $A shell input swipe $*; }
ty(){ mine; $A shell input text "$1"; }
fresh(){ $A install -r ../app/build/outputs/apk/debug/app-debug.apk | grep -v Performing; $A logcat -c; $A shell "input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; $1 am start -f 0x10008000 -n $P/.MainActivity $2" >/dev/null; }
logs(){ $A logcat -d -s Ring:D AndroidRuntime:E | cut -c32- | grep -v "^ of" | tail -${1:-20}; }
home(){ $A shell "am force-stop $P; input keyevent 3"; }
