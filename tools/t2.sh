# giải mã: gợi ý vài lần, gõ sai, mở bảng mã
. ./lib.sh; lock; fresh "am force-stop $P;"; sleep 3.5; s 1; t 580 928; sleep 3.8; s 2; t 80 1300; sleep .3; s 3; for i in 1 2 3; do t 620 105; sleep .4; done; s 4; t 620 1130; sleep .9; s 5; logs; home; unlock; python sheet.py 1 2 3 4 5
