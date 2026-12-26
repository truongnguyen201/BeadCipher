# bash bake.sh: dựng lại ảnh hạt trên A03 rồi đưa vào assets
. ./lib.sh; lock; fresh "" "--ez bake true"; for i in $(seq 40); do $A logcat -d -s Ring:D | grep -q "bake xong" && break; sleep 1; done
mkdir -p ../app/src/main/assets/beads; for n in p0 p1 p2 p3 rest; do $A exec-out run-as $P cat files/bake/$n.png > shots/$n.png; done; $A shell "run-as $P rm -r files/bake; am force-stop $P"; unlock
python -c "
from PIL import Image
for n in ('p0','p1','p2','p3','rest'): Image.open(f'shots/{n}.png').save(f'../app/src/main/assets/beads/{n}.webp',quality=94,method=6)"; ls -la ../app/src/main/assets/beads
